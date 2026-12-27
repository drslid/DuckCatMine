package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.SublevelEntry;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.ResaleSites.Site;
import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** Private bearings and chart features, in world blocks relative to the viewer. */
record Gps(Integer bed, List<Contact> players, List<Pin> pins, Pin target, float yaw, RoadGuide.Leg road) {
    static final int ORANGE = 0xffaa32, BLUE = 0x4fb4ff, GUIDE = 0xfff45a;
    record Contact(String name, int direction) {}

    Gps(Integer bed, List<Contact> players) { this(bed, players, List.of(), null, 180); }
    Gps(Integer bed, List<Contact> players, List<Pin> pins, Pin target, float yaw) {
        this(bed, players, pins, target, yaw, null);
    }

    Gps following(RoadGuide.Leg leg) {
        return leg == null ? this : new Gps(bed, players, pins, target, yaw, leg);
    }

    int direction(float heading) {
        return road == null ? target.direction(heading) : RadarMath.bearing(road.dx(), road.dz(), heading);
    }

    long metres() { return road == null ? target.metres() : road.metres(); }

    // Five rows of five pixels, also used for the legend on the handheld map.
    enum Icon {
        PLAN(GUIDE, 14,17,14,4,4),
        SOINS(0x64ffad, 4,4,31,4,4), VIVRES(0xaff674, 17,31,14,0,10), EAU(0x52d5ff, 4,14,31,23,14),
        MARCHE(0xffda73, 31,21,31,17,31),
        HABITS(0xff9fdb, 10,31,31,14,14),
        REVENTE(0x74ffac, 14,20,14,5,14),
        ESSENCE(0xffc448, 28,21,31,23,28), POLICE(0x829aff, 31,21,17,14,4),
        CASERNE(0xff8050, 4,6,21,31,14), BARRAGE(0xf5c097, 17,31,21,31,17),
        LABO(0xc69eff, 14,4,10,17,31), METRO(0x3ceae2, 17,27,21,17,17),
        CHASSE(0xf8bd75, 4,14,21,14,4), BIBLIOTHEQUE(0xe4caff, 17,27,21,21,31),
        SERRE(0x79ee87, 7,13,30,20,16), USINE(0xffa66b, 16,21,27,31,21),
        CAMP(0xff9a77, 4,10,10,21,31), ABRI(0x9be5ff, 14,17,31,27,27),
        EGOUT(GpsTerrain.LADDER, 31,17,31,17,31),
        LARGAGE(0xf8ff87, 14,31,10,14,14), EXTRACTION(0x75ffbe, 4,14,21,4,31),
        SAC(0xee92ff, 14,10,31,21,31), AUTO(0x8ddcef, 14,17,31,21,17),
        LIT(ORANGE, 16,24,23,31,17), ALLIE(BLUE, 4,14,4,14,31),
        INFECTE(0xff3b30, 0,14,14,14,0);

        final int color;
        final int[] rows;
        Icon(int color, int... rows) { this.color = color; this.rows = rows; }
        static Icon landmark(String kind) {
            return switch (kind) {
                case "pharmacy", "hospital" -> SOINS;
                case "supermarket", "cafe", "bar", "restaurant", "farm" -> VIVRES;

                case "gas_station" -> ESSENCE;
                case "police" -> POLICE;
                case "fire_station", "firestation" -> CASERNE;
                case "checkpoint" -> BARRAGE;
                case "lab" -> LABO;
                case "hunting" -> CHASSE;
                case "library" -> BIBLIOTHEQUE;
                case "greenhouse" -> SERRE;
                case "factory" -> USINE;
                case "raider_camp" -> CAMP;
                case "bunker" -> ABRI;
                default -> null;
            };
        }
    }

    record Pin(Icon icon, String name, double dx, double dz, int color) {
        Pin(Icon icon, String name, double dx, double dz) { this(icon, name, dx, dz, icon.color); }
        double squared() { return dx * dx + dz * dz; }
        long metres() { return Math.round(Math.sqrt(squared())); }
        int direction(float yaw) { return RadarMath.bearing(dx, dz, yaw); }
    }

    static Pin nearest(List<Pin> pins, Icon icon) {
        if (icon == null) return null;
        return pins.stream().filter(p -> p.icon == icon).min(Comparator.comparingDouble(Pin::squared)).orElse(null);
    }

    static Pin resalePin(Site site, Location at) {
        double dx = site.entryX() + .5 - at.getX(), dz = site.entryZ() + .5 - at.getZ();
        boolean entrance = site.metro() ? !RadarService.metroLevel(at) : dx * dx + dz * dz > 36;
        if (entrance) return new Pin(Icon.REVENTE, "Entrée · " + site.name(), dx, dz);
        Location counter = site.at(at.getWorld());
        return new Pin(Icon.REVENTE, "Receleur · " + site.name(), counter.getX() - at.getX(), counter.getZ() - at.getZ());
    }

    static Pin shopPin(Icon goal, Location at, Location machine, String label) {
        if ((goal != Icon.EAU && goal != Icon.MARCHE) || machine == null || machine.getWorld() != at.getWorld()) return null;
        // A rider can change floors before the next one-second inventory scan.
        if (RadarService.metroLevel(machine) != RadarService.metroLevel(at)) return null;
        var pin = new Pin(goal, label, machine.getX() - at.getX(), machine.getZ() - at.getZ());
        return pin.squared() <= RadarService.SHOP_RADIUS * RadarService.SHOP_RADIUS ? pin : null;
    }

    /** A planned shaft can be absent in an older city or have lost its cover or ladder. */
    static Pin sewerPin(Location at, CityLayout city) {
        var world = at.getWorld();
        return sewerPin(at, city.sewerEntries(), e -> {
            if (!world.isChunkLoaded(e.x() >> 4, e.z() >> 4)
                    || !CityLayout.sewerCover(world.getType(e.x(), Terrain.CITY_Y, e.z()))) return false;
            for (int y = Terrain.CITY_Y - 1; y > CityLayout.SUBLEVEL_Y; y--)
                if (world.getType(e.x(), y, e.z()) != Material.LADDER) return false;
            return true;
        });
    }

    static Pin sewerPin(Location at, List<SublevelEntry> entries, Predicate<SublevelEntry> accessible) {
        Pin nearest = null;
        for (var entry : entries) {
            double dx = entry.x() + .5 - at.getX(), dz = entry.z() + .5 - at.getZ();
            if (nearest != null && dx * dx + dz * dz >= nearest.squared()) continue;
            if (accessible.test(entry)) nearest = new Pin(Icon.EGOUT, "Bouche d'égout", dx, dz);
        }
        return nearest;
    }

    static Gps read(DuckCatApocalypse plugin, Player viewer, Icon goal, boolean handheld, Pin shop, String metroLine) {
        Location at = viewer.getLocation();
        Location bed = plugin.beds().marker(viewer.getUniqueId(), at.getWorld());
        List<Contact> contacts = new ArrayList<>();
        List<Pin> pins = new ArrayList<>();
        if (shop != null) pins.add(shop);
        double x = at.getX(), z = at.getZ();
        if (plugin.scenario().generatedCity()) {
            CityLayout city = CityLayout.of(at.getWorld());
            boolean underground = GpsTerrain.Level.at(at, true) != GpsTerrain.Level.SURFACE;
            if (goal == Icon.EGOUT) {
                Pin sewer = sewerPin(at, city);
                if (sewer != null) pins.add(sewer);
            }
            for (var landmark : city.destinations()) {
                Icon icon = Icon.landmark(landmark.kind());
                if (icon == null || icon != goal && (underground || Math.abs(landmark.x() - x) > 132
                        || Math.abs(landmark.z() - z) > 132)) continue;
                pins.add(new Pin(icon, landmark.label(), landmark.x() + .5 - x, landmark.z() + .5 - z));
            }
            // Distant addresses are immutable. Never probe the terrain for a regional destination.
            Pin closest=null;
            for(var service:city.services().entrances()) {
                double dx=service.x()+.5-x,dz=service.z()+.5-z;
                boolean local=!underground && Math.abs(dx)<=132 && Math.abs(dz)<=132;
                if(!local && goal==null) continue;
                Icon icon=Icon.landmark(service.kind());
                if(icon==null) continue;
                if(local) pins.add(new Pin(icon,service.label(),dx,dz));
                else if(icon==goal && (closest==null || dx*dx+dz*dz<closest.squared()))
                    closest=new Pin(icon,service.label(),dx,dz);
            }
            if(closest!=null) pins.add(closest);
            if (goal == Icon.HABITS || !underground) for (var site : plugin.clothing().sites(city)) {
                double dx = site.entryX() + .5 - x, dz = site.entryZ() + .5 - z;
                if (goal == Icon.HABITS || Math.abs(dx) <= 132 && Math.abs(dz) <= 132)
                    pins.add(new Pin(Icon.HABITS, site.name(), dx, dz));
            }
            metroPins(pins, x, z, underground, goal == Icon.METRO, metroLine, MetroNetwork.stops(city));
            if (goal == Icon.REVENTE || handheld) {
                var site = plugin.resale().nearest(viewer);
                if (site != null) pins.add(resalePin(site, at));
            }
        }
        if (handheld) for (var vehicle : plugin.vehicles().positions(at.getWorld())) {
            if (vehicle.occupied() || vehicle.model().equals("wreck") || Math.abs(at.getY() - vehicle.y()) > 4) continue;
            Pin car = new Pin(Icon.AUTO, vehicle.label(), vehicle.x() + .5 - x, vehicle.z() + .5 - z);
            if (car.squared() <= 24 * 24) pins.add(car);
        }
        for (var drop : plugin.supplyDrops().snapshot())
            pins.add(new Pin(Icon.LARGAGE, Boolean.TRUE.equals(drop.get("landed")) ? "Caisse" : "Parachute",
                    ((Number) drop.get("x")).doubleValue() - x, ((Number) drop.get("z")).doubleValue() - z));
        for (var signal : plugin.extraction().snapshot())
            pins.add(new Pin(Icon.EXTRACTION, signal.label(), signal.x() + .5 - x, signal.z() + .5 - z));
        for (var bag : plugin.bags().list()) {
            if (bag.ownerUuid().equals(viewer.getUniqueId()) && !bag.guarded() && bag.secondsLeft() > 0)
                pins.add(new Pin(Icon.SAC, "Mon sac", bag.x() + .5 - x, bag.z() + .5 - z));
        }
        if (bed != null) pins.add(new Pin(Icon.LIT, "Lit", bed.getX() - x, bed.getZ() - z));
        for (Player other : at.getWorld().getPlayers()) {
            if (other.equals(viewer) || !plugin.sessions().canAssist(other) || !viewer.canSee(other)
                    || other.isInvisible() || other.hasPotionEffect(PotionEffectType.INVISIBILITY)) continue;
            Location pos = other.getLocation();
            Pin pin = new Pin(Icon.ALLIE, other.getName(), pos.getX() - x, pos.getZ() - z);
            pins.add(pin);
            contacts.add(new Contact(other.getName(), pin.direction(at.getYaw())));
        }
        for (var seen : plugin.sightings().snapshot(viewer))
            pins.add(new Pin(Icon.INFECTE, seen.kind(), seen.x() - x, seen.z() - z));
        contacts.sort(Comparator.comparing(Contact::name));
        return new Gps(bed == null ? null : RadarMath.bearing(bed.getX() - x, bed.getZ() - z, at.getYaw()),
                contacts, pins, nearest(pins, goal), at.getYaw());
    }

    static void metroPins(List<Pin> pins, double x, double z, boolean underground, boolean guiding, String line) {
        metroPins(pins,x,z,underground,guiding,line,MetroNetwork.STOPS);
    }

    static void metroPins(List<Pin> pins,double x,double z,boolean underground,boolean guiding,String line, List<MetroNetwork.Stop> stops) {
        for (var station : stops) {
            if (guiding && line != null && !line.equals(station.line())) continue;
            // République has two platforms but just one street entrance.
            if (!underground && station.sharedEntry() && !station.line().equals("M1") && (!guiding || line == null)) continue;
            int sx = underground ? station.x() : station.entryX(), sz = underground ? station.z() : station.entryZ();
            if (!guiding && (Math.abs(sx - x) > 132 || Math.abs(sz - z) > 132)) continue;
            String label = underground ? station.line() + " · " + station.name() : station.accessLabel();
            pins.add(new Pin(Icon.METRO, label, sx + .5 - x, sz + .5 - z, MetroNetwork.color(station.line())));
        }
    }

    Component text(boolean compact) {
        return text(compact, false);
    }

    Component text(boolean compact, boolean bearingsOnly) {
        var line = Component.text().append(Component.text("GPS", NamedTextColor.GRAY));
        if (bed != null) line.append(Component.text("  " + RadarMath.symbol(bed) + " Lit", TextColor.color(ORANGE)));
        if (compact && (bearingsOnly || target != null || players.stream().mapToInt(p -> p.name().length() + 5).sum() > 22)) {
            players.stream().map(p -> RadarMath.symbol(p.direction())).distinct()
                    .forEach(arrow -> line.append(Component.text(" " + arrow, TextColor.color(BLUE))));
        } else {
            for (Contact p : players)
                line.append(Component.text("  " + RadarMath.symbol(p.direction()) + " " + p.name(), TextColor.color(BLUE)));
        }
        if (target != null) line.append(Component.text("  " + RadarMath.symbol(direction(yaw))
                + (bearingsOnly ? "" : (road == null ? " " : " Route · ") + target.name)
                + " " + metres() + " m", TextColor.color(GUIDE)));
        Pin infected = nearest(pins, Icon.INFECTE);
        if (infected != null) {
            long count = pins.stream().filter(pin -> pin.icon == Icon.INFECTE).count();
            line.append(Component.text("  " + RadarMath.symbol(infected.direction(yaw)) + " " + count
                    + (count > 1 ? " vus" : " vu"), TextColor.color(Icon.INFECTE.color)));
        }
        return line.build();
    }
}
