package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Door;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Prepare an upgrade against the revision actually present; retain inventories and player changes. */
final class BuildingUpgrade {
    record Edit(BlueprintCanvas.Pos pos,BlockData before,BlockData after,PlaceType place) {}
    record Batch(List<Edit> edits) {}
    record Plan(List<Batch> batches,int revision,int preserved) {}
    private BuildingUpgrade() {}

    /**
     * Only compare a stable plot. Old civic and commercial buildings have a smooth-stone roof
     * where the modular version has a courtyard, office or open shop. Never load a nearby chunk.
     */
    static boolean previousFacade(World world, Placement p, CityLayout layout) {
        int u = p.width() / 2, v, dy;
        Material marker = Material.SMOOTH_STONE;
        switch (p.kind()) {
            case POLICE -> { v = p.depth() / 2; dy = 5; }
            case SUPERMARKET -> { v = 1; dy = 6; }
            case GAS_STATION -> { u = p.width() - 8; v = p.depth() - 7; dy = 5; }
            // The rear stock barrel belongs to every V3–V5 shop. V6 never reuses this position.
            case SHOP -> { u = p.width() - 2; v = p.depth() - 2; dy = 1; marker = Material.BARREL; }
            case APARTMENT -> { v = p.depth() - 2; dy = 1; marker = Material.LADDER; }
            default -> { return false; }
        }
        Frame frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        int x = frame.worldX(u, v), z = frame.worldZ(u, v);
        return world.isChunkLoaded(x >> 4, z >> 4) && world.getBlockAt(x, p.floorY() + dy, z).getType() == marker
                && (p.kind() == CityLayout.Kind.SHOP || layout.unchangedPlot(p));
    }

    /**
     * Only close intact, original façade windows. Openings, old breaches and player-built
     * replacements stay as they are. Validate the entire batch before charging for a level.
     */
    static String fortify(DuckCatApocalypse plugin, World world, CityLayout.Placement p, UUID owner) {
        var layout = CityLayout.of(world);
        int revision = previousFacade(world, p, layout) ? 3 : Structures.CURRENT;
        BlueprintCanvas plan = reference(p, layout, revision);
        var face = BuildingPower.envelope(p, revision);
        Frame frame = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        Map<Block, BlockData> changes = new LinkedHashMap<>();
        for (int u = face.left(); u <= face.right(); u++) for (int v = face.front(); v <= face.back(); v++) {
            if (!face.column(u, v)) continue;
            int x = frame.worldX(u, v), z = frame.worldZ(u, v);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) return "Approche-toi de la façade avant de lancer les travaux.";
            for (int dy = 1; dy <= face.height(); dy++) {
                if (!face.course(dy)) continue;
                var at = new BlueprintCanvas.Pos(x, p.floorY() + dy, z);
                var original = plan.blocks.get(at);
                if (original == null || original.getMaterial() != Material.GLASS_PANE) continue;
                Block block = world.getBlockAt(x, at.y(), z);
                if (block.getType() != Material.GLASS_PANE || ((Waterlogged) block.getBlockData()).isWaterlogged()
                        || plugin.placed().get(block) != null || plugin.siege().hasDamage(block)
                        || plugin.renovator().protectedArea(world, x, z) || !world.getWorldBorder().isInside(block.getLocation())) continue;
                for (var claim : plugin.placed().claimsAt(block.getLocation())) {
                    if (claim.owner() != null && !owner.equals(claim.owner()) && !plugin.teams().sameTeam(owner, claim.owner()))
                        return "Une autre équipe possède une partie de la façade.";
                }
                // Fences have a taller collision box than panes. Never build through an occupant.
                if (!world.getNearbyEntities(new org.bukkit.util.BoundingBox(x, at.y(), z, x + 1, at.y() + 1.5, z + 1),
                        e -> e instanceof org.bukkit.entity.LivingEntity).isEmpty()) return "Quelqu’un occupe une fenêtre.";
                var fence = B.pane(Material.DARK_OAK_FENCE, ((MultipleFacing) original).hasFace(BlockFace.EAST));
                plan.blocks.put(at, fence);
                changes.put(block, fence);
            }
        }
        // The caller only consumes a level-I kit on success. Never sell an empty batch.
        if (changes.isEmpty()) return "Aucune fenêtre intacte à barricader. Kit conservé.";
        // The access graph is defined for the same building set as the renovation tool.
        if (AccessKit.eligible(p.kind())) {
            try { AccessAudit.verify(p, plan); }
            catch (IllegalStateException inaccessible) { return "Le plan de barricadage bloque un accès."; }
        }
        var board = new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, -1);
        changes.forEach((block, fence) -> {
            block.setBlockData(fence, false);
            plugin.placed().put(block, board);
        });
        return null;
    }

    static Plan prepare(DuckCatApocalypse plugin,World world,CityLayout.Placement p,CityLayout layout) {
        // V5 only changes furniture on existing procedural plots. The modular houses
        // have moved since V3 and remain ineligible for in-place renovations.
        // V6 reserves and specialised premises belong to new terrain. Recognise them without
        // replacing an old shop, refilling a looted cellar or downgrading an existing venue.
        int latest = HomeInteriors.supports(p) ? 5 : 4;
        int inspect = p.kind() == CityLayout.Kind.SHOP ? Structures.CURRENT : latest;
        var versions = new ArrayList<BlueprintCanvas>(inspect);
        for (int i = 1; i <= inspect; i++) versions.add(reference(p, layout, i));
        int revision = closestRevision(versions, at -> {
            if (!world.isChunkLoaded(at.x() >> 4, at.z() >> 4))
                throw new IllegalStateException("Plan précédent hors des tronçons chargés");
            return world.getBlockAt(at.x(), at.y(), at.z()).getBlockData();
        });
        if (revision >= latest) return new Plan(List.of(), revision, 0);
        BlueprintCanvas before = versions.get(revision - 1), next = versions.get(latest - 1);
        if (revision < 4) extendApproach(before,next,p,layout,revision);
        Map<BlueprintCanvas.Pos,Edit> edits=new LinkedHashMap<>();
        BlueprintCanvas effective=new BlueprintCanvas();
        Set<BlueprintCanvas.Pos> points=new HashSet<>(before.blocks.keySet());points.addAll(next.blocks.keySet());
        int preserved=0;
        for(var at:points) {
            var block=world.getBlockAt(at.x(),at.y(),at.z());
            BlockData actual=block.getBlockData(),expected=before.blocks.get(at),after=next.blocks.get(at);
            effective.blocks.put(at,actual);
            if(block.getState(false) instanceof Container) effective.containers.put(at,before.containers.getOrDefault(at,PlaceType.HOUSE));
            if(after==null || actual.equals(after)) continue;
            if(expected==null || !actual.equals(expected) || block.getState(false) instanceof TileState
                    || plugin.placed().get(block)!=null || plugin.siege().hasDamage(block)) { preserved++;continue; }
            edits.put(at,new Edit(at,actual,after,next.containers.get(at)));
        }
        // A changed open flag is normal gameplay. Handle both halves as one atomic edit, preserving the user's open state.
        Set<BlueprintCanvas.Pos> doors=new HashSet<>();
        for(var at:points) {
            BlockData old=before.blocks.get(at),after=next.blocks.get(at);
            Door door=old instanceof Door beforeDoor?beforeDoor:after instanceof Door afterDoor?afterDoor:null;
            if(door==null) continue;
            var lower=door.getHalf()==org.bukkit.block.data.Bisected.Half.BOTTOM?at:new BlueprintCanvas.Pos(at.x(),at.y()-1,at.z());
            doors.add(lower);
        }
        for(var lower:doors) {
            var upper=new BlueprintCanvas.Pos(lower.x(),lower.y()+1,lower.z());
            var oldLow=before.blocks.get(lower);var oldHigh=before.blocks.get(upper);
            var actualLow=world.getBlockAt(lower.x(),lower.y(),lower.z()).getBlockData();
            var actualHigh=world.getBlockAt(upper.x(),upper.y(),upper.z()).getBlockData();
            if(oldLow instanceof Door && oldHigh instanceof Door && doorIdentity(actualLow,oldLow) && doorIdentity(actualHigh,oldHigh)) {
                boolean open=((Door)actualLow).isOpen();
                for(var point:List.of(lower,upper)) {
                    var after=next.blocks.get(point);var actual=world.getBlockAt(point.x(),point.y(),point.z()).getBlockData();
                    if(after==null) continue;
                    after=after.clone();
                    if(after instanceof Door d) { d.setOpen(open);d.setHinge(((Door)actualLow).getHinge()); }
                    if(!after.equals(actual)) edits.put(point,new Edit(point,actual,after,next.containers.get(point)));
                    else edits.remove(point);
                }
            } else if(edits.containsKey(lower)!=edits.containsKey(upper)) {
                // Never leave half a door when a player's edit prevents updating its counterpart.
                edits.remove(lower);edits.remove(upper);
            }
        }
        for(var edit:edits.values()) {
            effective.blocks.put(edit.pos(),edit.after());
            if(edit.place()!=null) effective.containers.put(edit.pos(),edit.place());
            else effective.containers.remove(edit.pos());
        }
        AccessAudit.verify(p,effective);
        List<Batch> batches=new ArrayList<>();Set<BlueprintCanvas.Pos> used=new HashSet<>();
        for(var lower:doors) {
            var upper=new BlueprintCanvas.Pos(lower.x(),lower.y()+1,lower.z());
            List<Edit> pair=new ArrayList<>();
            for(var point:List.of(lower,upper)) if(edits.containsKey(point)) { pair.add(edits.get(point));used.add(point); }
            if(!pair.isEmpty()) batches.add(new Batch(List.copyOf(pair)));
        }
        for(var edit:edits.values()) if(!used.contains(edit.pos())) batches.add(new Batch(List.of(edit)));
        return new Plan(List.copyOf(batches),revision,preserved);
    }

    /** A missing wall is not evidence for a newer layout. Ignore air and prefer the newest plan on ties. */
    static int closestRevision(List<BlueprintCanvas> references, java.util.function.Function<Pos, BlockData> read) {
        Set<Pos> points = new HashSet<>();
        for (var plan : references) points.addAll(plan.blocks.keySet());
        int[] scores = new int[references.size()];
        for (var at : points) {
            BlockData actual = read.apply(at);
            if (actual == null || actual.getMaterial().isAir()) continue;
            for (int i = 0; i < references.size(); i++)
                if (actual.equals(references.get(i).blocks.get(at))) scores[i]++;
        }
        int best = 0;
        for (int i = 1; i < scores.length; i++) if (scores[i] >= scores[best]) best = i;
        return best + 1;
    }
    private static boolean doorIdentity(BlockData actual,BlockData expected) {
        if(!(actual instanceof Door a) || !(expected instanceof Door e)) return false;
        return a.getMaterial()==e.getMaterial() && a.getFacing()==e.getFacing() && a.getHalf()==e.getHalf();
    }
    static int apply(DuckCatApocalypse plugin,World world,Batch batch,List<RenovationAreas.Area> excluded) {
        for(var edit:batch.edits()) {
            var p=edit.pos();
            if(!world.isChunkLoaded(p.x()>>4,p.z()>>4) || excluded.stream().anyMatch(a->a.contains(world.getName(),p.x(),p.z()))) return 0;
            var block=world.getBlockAt(p.x(),p.y(),p.z());
            if(block.getState(false) instanceof TileState || plugin.placed().get(block)!=null
                    || plugin.siege().hasDamage(block) || !block.getBlockData().equals(edit.before())) return 0;
        }
        for(var edit:batch.edits()) {
            var p=edit.pos();var block=world.getBlockAt(p.x(),p.y(),p.z());block.setBlockData(edit.after(),false);
            if(edit.place()!=null && block.getState() instanceof TileState tile) {
                tile.getPersistentDataContainer().set(plugin.keys().searchPlace,PersistentDataType.STRING,edit.place().id());tile.update(true,false);
            }
        }
        return batch.edits().size();
    }
    static BlueprintCanvas reference(CityLayout.Placement p,CityLayout layout,int revision) {
        BlueprintCanvas result=new BlueprintCanvas();Structures.renderRevision(p,result,layout,revision);return result;
    }
    private static void extendApproach(BlueprintCanvas before,BlueprintCanvas next,CityLayout.Placement p,CityLayout layout,int revision) {
        Set<BlueprintCanvas.Pos> outside=new HashSet<>();
        for(var at:next.blocks.keySet()) if(at.x()<p.minX() || at.x()>p.maxX() || at.z()<p.minZ() || at.z()>p.maxZ()) {
            var terrain=layout.approachTerrain(at.x(),at.y(),at.z());
            if(terrain!=null) { before.blocks.put(at,terrain);outside.add(at); }
        }
        if(outside.isEmpty()) return;
        Canvas slice=new Canvas() {
            @Override public void set(int x,int y,int z,BlockData data) { var at=new BlueprintCanvas.Pos(x,y,z);if(outside.contains(at)) before.blocks.put(at,data); }
            @Override public void fill(int x1,int y1,int z1,int x2,int y2,int z2,BlockData data) {
                int ax=Math.min(x1,x2),bx=Math.max(x1,x2),ay=Math.min(y1,y2),by=Math.max(y1,y2),az=Math.min(z1,z2),bz=Math.max(z1,z2);
                for(var at:outside) if(at.x()>=ax && at.x()<=bx && at.y()>=ay && at.y()<=by && at.z()>=az && at.z()<=bz) before.blocks.put(at,data);
            }
            @Override public void container(int x,int y,int z,BlockData data,PlaceType place) { set(x,y,z,data); }
        };
        for(var neighbour:layout.placementsAt((p.minX()+p.maxX())/2,(p.minZ()+p.maxZ())/2)) Structures.renderRevision(neighbour,slice,layout,revision);
    }
}
