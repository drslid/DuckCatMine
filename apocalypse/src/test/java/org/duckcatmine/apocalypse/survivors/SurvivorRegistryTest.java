package org.duckcatmine.apocalypse.survivors;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import org.duckcatmine.apocalypse.survivors.SurvivorService.Info;
import org.junit.jupiter.api.Test;

class SurvivorRegistryTest {
    @Test void onlyPendingRadioCallsExpireEvenWithAnUnloadedNpc() {
        Info sos = new Info("id", "Lou", "cook", null, "idle", 8, 64, 10, 4_000);
        assertFalse(sos.expired(3_999));
        assertTrue(sos.expired(4_000));
        Info companion = new Info("id", "Lou", "cook", "owner", "infected", 8, 64, 10, 4_000);
        assertFalse(companion.expired(8_000));
    }

    @Test void olderSnapshotsCanStillBeRead() {
        var gson = new Gson();
        Info previous = gson.fromJson("""
                {"id":"id","name":"Lou","role":"cook","state":"idle","x":8,"y":64,"z":10}
                """, Info.class);
        assertEquals(0, previous.expiresAt());
        assertEquals(previous, gson.fromJson(gson.toJson(previous), Info.class));
    }
}
