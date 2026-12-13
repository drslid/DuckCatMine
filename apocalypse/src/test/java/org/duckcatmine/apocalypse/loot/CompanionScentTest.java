package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

class CompanionScentTest {
    private final Location dog = new Location(null, -16.5, 65.5, -31.5);

    @Test
    void checksNearestEligibleStorageAcrossFloorsBeforeReplayingDistantBuildings() {
        Location downstairs = dog.clone().subtract(0, 9, 0);
        Location searched = dog.clone().subtract(1, 0, 0);
        Location eligible = dog.clone().add(3, 0, 4);
        List<Location> inspected = new ArrayList<>();
        Location result = SearchService.closest(dog, List.of(downstairs, eligible, searched), spot -> {
            inspected.add(spot);
            return !spot.equals(searched);
        });
        assertEquals(eligible, result);
        assertEquals(List.of(searched, eligible), inspected);
    }

    @Test
    void scentIsSphericalAndNeverValidatesAnOutOfRangeContainer() {
        Location edge = dog.clone().add(0, 0, SearchService.SCENT_RADIUS);
        Location corner = edge.clone().subtract(1, 0, 0);
        assertEquals(edge, SearchService.closest(dog, List.of(corner, edge), spot -> true));
        assertNull(SearchService.closest(dog, List.of(corner), spot -> {
            throw new AssertionError("Beyond scent radius");
        }));
        assertNull(SearchService.closest(dog, List.of(edge), spot -> false));
    }

    @Test
    void equidistantContainersDoNotFlipWhenChunksReloadInADifferentOrder() {
        Location left = dog.clone().subtract(4, 0, 0);
        Location right = dog.clone().add(4, 0, 0);
        assertEquals(left, SearchService.closest(dog, List.of(right, left), spot -> true));
        assertEquals(left, SearchService.closest(dog, List.of(left, right), spot -> true));
    }
}
