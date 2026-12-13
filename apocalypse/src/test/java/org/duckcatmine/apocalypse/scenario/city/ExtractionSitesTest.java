package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.junit.jupiter.api.Test;

class ExtractionSitesTest {
    private static final UUID OWNER = new UUID(0, 1);

    @Test
    void civicPadsFollowAllStationRotationsAndLeaveBothBuildingClaimsAndSidewalksFree() {
        Set<BlockFace> fronts = EnumSet.noneOf(BlockFace.class);
        for (long seed = -16; seed < 16; seed++) {
            var city = CityLayout.fresh(seed);
            var sites = city.extractionSites();
            assertEquals(sites, CityLayout.fresh(seed).extractionSites());
            assertEquals(3, sites.size());
            assertEquals(3, sites.stream().map(ExtractionSites.Site::label).distinct().count());
            for (var landmark : city.landmarks()) {
                if (!landmark.kind().equals("police")) continue;
                var p = city.placementsAt(landmark.x(), landmark.z()).getFirst();
                fronts.add(p.front());
                var pad = Civic.extractionSite(p);
                assertTrue(sites.contains(pad));
                assertEquals(landmark.x() + 16 * p.front().getModX(), pad.x());
                assertEquals(landmark.z() + 16 * p.front().getModZ(), pad.z());
                assertEquals(Terrain.CITY_Y + 1, pad.y());
                var building = city.interiorAt(landmark.x(), landmark.z());
                assertEquals("police", building.kind());
                assertFalse(pad.overlaps(new PlacedBlocks.Claim("world", landmark.x(), pad.y(), landmark.z(),
                        OWNER, building, pad.y() + 5)));
                for (int x = pad.x() - 2; x <= pad.x() + 2; x++) for (int z = pad.z() - 2; z <= pad.z() + 2; z++) {
                    assertTrue(city.openGround(x, z));
                    assertTrue(Math.min(CityLayout.roadDistance(x), CityLayout.roadDistance(z)) > CityLayout.ROAD_HALF + 2);
                    assertEquals(CityLayout.Ground.PAVED, city.cell(CityLayout.cellOf(x), CityLayout.cellOf(z)).ground());
                }
            }
        }
        assertEquals(Set.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST), fronts);
    }

    @Test
    void activationTakesHeightIntoAccountAndAcceptsOldPavingOnlyAtStreetLevel() {
        var sites = CityLayout.fresh(4242).extractionSites();
        var roof = sites.stream().filter(s -> s.y() > Terrain.CITY_Y + 1).findFirst().orElseThrow();
        var plaza = sites.stream().filter(s -> s.y() == Terrain.CITY_Y + 1).findFirst().orElseThrow();
        assertEquals(142, roof.x());
        assertEquals(-142, roof.z());
        assertEquals(80, roof.y());
        assertTrue(roof.accepts(Material.WHITE_CONCRETE));
        assertTrue(plaza.accepts(Material.WHITE_CONCRETE));
        assertFalse(plaza.accepts(Material.AIR));
        for (var old : new Material[]{Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS}) {
            assertFalse(roof.accepts(old));
            assertTrue(plaza.accepts(old));
        }
        assertEquals(9, roof.distanceSquared(roof.center(null).add(0, 0, 3)));
        assertTrue(roof.distanceSquared(roof.center(null).subtract(0, 5, 0)) > 9);
    }

    @Test
    void aBeaconEvenOnTheEdgeOfTheExtractionZoneExcludesTheSite() {
        var site = CityLayout.fresh(42).extractionSites().getFirst();
        int edge = site.x() - PlacedBlocks.CLAIM_RADIUS - ExtractionSites.RADIUS;
        assertTrue(site.overlaps(new PlacedBlocks.Claim("world", edge, 65, site.z(), OWNER)));
        assertFalse(site.overlaps(new PlacedBlocks.Claim("world", edge - 1, 65, site.z(), OWNER)));
    }
}
