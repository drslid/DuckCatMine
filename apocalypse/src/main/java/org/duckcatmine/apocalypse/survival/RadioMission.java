package org.duckcatmine.apocalypse.survival;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Landmark;

/** Les voix de la ligne 7. The route follows the generated street plan, never the player's mutable position. */
public final class RadioMission {
    public static final int REWARD = 150;
    static final int RANGE = 16;
    static final int HOLD_MS = 3000;

    record Message(String kind, String title, String text) {}

    static final List<Message> STORY = List.of(
            new Message("pharmacy", "06 h 12 · La première course",
                    "Ici Jeanne, bus 7. J’ai pris les derniers patients de la pharmacie. Un petit garçon refuse de monter sans sa mère. Elle travaille aux caisses du supermarché."),
            new Message("supermarket", "06 h 29 · Caisse quatre",
                    "La caissière a laissé son tablier sur le tapis. Dans la poche, un ticket de bus plié en bateau. Le petit en a un pareil. Prochain arrêt, la station-service."),
            new Message("gas_station", "06 h 51 · Deux coups courts",
                    "Le réservoir est vide. J’ai donné mon sifflet au petit. Deux coups courts. Quelqu’un vient de répondre derrière les pompes. Refuge, vous me recevez ?"),
            new Message("refuge", "07 h 38 · Terminus",
                    "Ici le refuge. Jeanne, on les a retrouvés. Mère et fils sont entrés à pied, chacun avec son bateau en papier. On garde le portail ouvert pour toi."));

    public static final int STEPS = STORY.size();

    private RadioMission() {}

    static List<Landmark> route(CityLayout layout, int homeX, int homeZ) {
        var stops = new ArrayList<Landmark>();
        int x = homeX, z = homeZ;
        for (Message message : STORY) {
            Landmark stop = message.kind().equals("refuge") ? new Landmark("refuge", "Refuge", homeX, homeZ)
                    : layout.nearest(message.kind(), x, z);
            if (stop == null) return List.of();
            stops.add(stop);
            x = stop.x();
            z = stop.z();
        }
        return List.copyOf(stops);
    }

    /** Losing the carrier or releasing sneak drops the partial recording, never a saved message. */
    static final class Tuning {
        private long since = -1;

        int listen(long now, boolean inRange, boolean sneaking) {
            if (!inRange || !sneaking) {
                since = -1;
                return 0;
            }
            if (since < 0 || since > now) since = now;
            return (int) Math.min(HOLD_MS, now - since);
        }
    }

    public static int read(Connection c, String run) throws SQLException {
        String value = Store.meta(c, "radio:line7:" + run);
        if (value == null) return 0;
        for (int step = 0; step <= STEPS; step++) {
            if (Integer.toString(step).equals(value)) return step;
        }
        throw new SQLException("Progression radio illisible pour la vie " + run);
    }

    /** Store the checkpoint and award together on the database's single transaction thread. */
    public static boolean record(Connection c, UUID player, String run, int expected) throws SQLException {
        if (expected < 0 || expected >= STEPS || read(c, run) != expected) return false;
        var life = Store.run(c, run);
        if (life == null || !life.alive() || !life.player().equals(player)) return false;
        var profile = Store.player(c, player);
        if (profile == null || !run.equals(profile.currentRun())) return false;
        Store.putMeta(c, "radio:line7:" + run, Integer.toString(expected + 1));
        if (expected + 1 == STEPS) Store.addPoints(c, run, player, REWARD);
        return true;
    }
}
