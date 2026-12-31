package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.junit.jupiter.api.Test;

class FurniturePlanTest {
    @Test void itemDisplayCompensatesClientHalfTurnBeforeFacingTheUser() {
        for (var face : List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST)) {
            var decor = new FurniturePlan.Decor("microwave", face);
            var pose = HomeFurniture.pose(decor);
            // The door is at +Z in pack coordinates. Its normal must point to the working tile.
            var door = new org.joml.Vector3f(0,0,1).rotateY((float) Math.PI)
                    .rotate(pose.getRightRotation()).mul(pose.getScale()).rotate(pose.getLeftRotation());
            assertEquals(face.getModX(), door.x, .0001, face.name());
            assertEquals(face.getModZ(), door.z, .0001, face.name());
            assertEquals(0, door.y, .0001);
            assertEquals(0, pose.getTranslation().lengthSquared());
        }
    }

    @Test void neitherBathroomNorLoungeFurnitureCountsAsFloorSpace() {
        for (String id : List.of("sofa","table","toilet","shower","bin"))
            assertTrue(new FurniturePlan.Decor(id,BlockFace.WEST).floorStanding(), id);
        for (String id : List.of("tv","radio","sink","toaster","microwave","coffee"))
            assertFalse(new FurniturePlan.Decor(id,BlockFace.SOUTH).floorStanding(), id);
        for (String id : List.of("microwave","toaster","coffee","sink","shower","toilet"))
            assertTrue(new FurniturePlan.Decor(id,BlockFace.NORTH).needsFront(), id);
    }
    @Test void nestedFramesRotatePositionAndFaceAtChunkBoundaries() {
        var result = new ArrayList<String>();
        Canvas probe = new Canvas() {
            @Override public void set(int x,int y,int z,BlockData data) {}
            @Override public void container(int x,int y,int z,BlockData data,PlaceType place) {}
            @Override public void fill(int x,int y,int z,int i,int j,int k,BlockData data) {}
            @Override public void decor(int x,int y,int z,String model,BlockFace facing) {
                result.add(x + "/" + y + "/" + z + "/" + facing + "/" + new FurniturePlan.Decor(model,facing).yaw());
            }
        };
        for (var front : List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST))
            new Frame(probe,-18,-20,11,14,front).sub(1,2,6,7).decor(1,67,2,"microwave",BlockFace.SOUTH);
        assertEquals(List.of("-16/67/-16/SOUTH/0.0","-9/67/-18/WEST/90.0",
                "-10/67/-11/NORTH/180.0","-14/67/-12/EAST/-90.0"),result);
    }

    @Test void noSubstitutionOfCupboardsForAppliancesOrLootForFood() {
        assertTrue(Kitchen.accepts("toaster",Material.BREAD,null));
        assertTrue(Kitchen.accepts("microwave",Material.COOKED_BEEF,ItemRegistry.RATION));
        assertFalse(Kitchen.accepts("coffee",Material.BREAD,null));
        assertFalse(Kitchen.accepts("toaster",Material.BREAD,ItemRegistry.RATION));
        assertFalse(Kitchen.accepts("microwave",Material.COOKED_BEEF,null));
        assertFalse(Kitchen.accepts("microwave",Material.BREAD,ItemRegistry.RATION));
    }
}
