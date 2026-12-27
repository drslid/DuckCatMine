package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class GarageClearanceTest {
    @Test void rearWheelAndTruckOverhangAreNotFreeSpaceAcrossAChunkSeam() {
        for (var model : new VehicleModel[]{VehicleModel.MOTORBIKE,VehicleModel.TRUCK}) {
            for (float yaw : new float[]{0,90,180,270}) {
                int reach = model == VehicleModel.TRUCK ? 3 : 1;
                int x = -16 + (int)Math.round(Math.sin(Math.toRadians(yaw))*reach);
                int z = -16 - (int)Math.round(Math.cos(Math.toRadians(yaw))*reach);
                assertFalse(VehicleHull.clear(model,-15.5,-15.5,yaw,(i,j) -> i!=x || j!=z));
                assertTrue(VehicleHull.clear(model,-15.5,-15.5,yaw,(i,j) -> i!=-12 || j!=-12));
            }
        }
    }

    @Test void intactOldCarRequiresWheelsGlassAndAnExactRoof() {
        long seed = 1L << 30;
        assertEquals(Material.COAL_BLOCK,VehicleService.legacyCell(Material.WHITE_CONCRETE,false,seed,0,0));
        assertEquals(Material.TINTED_GLASS,VehicleService.legacyCell(Material.WHITE_CONCRETE,false,seed,1,1));
        assertEquals(Material.AIR,VehicleService.legacyCell(Material.WHITE_CONCRETE,false,seed,3,2));
        assertEquals(Material.BLACKSTONE,VehicleService.legacyCell(Material.WHITE_CONCRETE,true,0,0,0));
        assertEquals(Material.AIR,VehicleService.legacyCell(Material.WHITE_CONCRETE,true,0,2,1));
    }
}
