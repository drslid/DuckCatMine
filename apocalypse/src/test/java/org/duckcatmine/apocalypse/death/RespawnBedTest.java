package org.duckcatmine.apocalypse.death;

import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RespawnBedTest {
    @Test
    void immediateRespawnStopsThePendingRoomSearchBeforeFallback() {
        var request = new CompletableFuture<Location>();
        var released = request.thenApply(room -> room == null);
        assertNull(DeathService.takeReadyBed(request));
        assertTrue(released.getNow(false));
        assertFalse(request.complete(new Location(null, 10, 70, 30)));
        assertNull(request.getNow(null));
    }

    @Test
    void readyBedroomSurvivesHandoffAndFailedLookupsAllowFallback() {
        Location room = new Location(null, 13, 69, -11);
        assertSame(room, DeathService.takeReadyBed(CompletableFuture.completedFuture(room)));
        assertNull(DeathService.takeReadyBed(null));
        assertNull(DeathService.takeReadyBed(CompletableFuture.failedFuture(new IllegalStateException())));
    }
}
