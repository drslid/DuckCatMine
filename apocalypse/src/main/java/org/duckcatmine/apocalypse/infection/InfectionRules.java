package org.duckcatmine.apocalypse.infection;

public final class InfectionRules {
    private static final int[] WARNINGS = {5, 10, 30};

    private InfectionRules() {
    }

    public enum Stage {
        INCUBATION("Incubation"),
        FEVER("Fièvre"),
        COUGH("Toux"),
        HALLUCINATIONS("Hallucinations"),
        TERMINAL("Zombification");

        private final String label;
        Stage(String label) { this.label = label; }
    }

    /** Use the interval recorded with this infection, even after a configuration change or a restart. */
    public static int percent(long startedAt, long deadline, long now) {
        if (now >= deadline) return 100;
        if (now <= startedAt) return 0;
        // The configured duration is at most ten minutes. Do not round a curable infection up to 100.
        return (int) ((now - startedAt) * 100 / (deadline - startedAt));
    }

    public static Stage stage(int percent) {
        if (percent >= 100) return Stage.TERMINAL;
        if (percent >= 80) return Stage.HALLUCINATIONS;
        if (percent >= 50) return Stage.COUGH;
        if (percent >= 25) return Stage.FEVER;
        return Stage.INCUBATION;
    }

    /** A pack response can arrive between the last symptom update and the death tick. */
    static Stage visibleStage(int shownPercent, long deadline, long now) {
        if (shownPercent < 0) return Stage.INCUBATION;
        return now >= deadline ? Stage.TERMINAL : stage(shownPercent);
    }

    public static String stageLabel(int percent) { return stage(percent).label; }

    /** Health or absorption actually lost: a cancelled hit or a full shield block never infects. */
    public static boolean reachedPlayer(double finalDamage, double absorbed) {
        return finalDamage > 0 || absorbed > 0;
    }

    public static boolean bites(double chance, double roll) {
        return chance >= 1.0 || roll < chance;
    }

    public static boolean contaminatedDrink(double multiplier, double roll) {
        return bites(Math.clamp(.35 * multiplier, 0, 1), roll);
    }

    /** Administration must complete strictly before the deadline. */
    public static boolean curable(long now, long deadline) {
        return now < deadline;
    }

    /** A returning player can have crossed several warnings. Only play the most urgent one. */
    public static int crossedWarning(long previousRemaining, long remaining) {
        for (int seconds : WARNINGS) {
            long threshold = seconds * 1000L;
            if (previousRemaining > threshold && remaining <= threshold) return seconds;
        }
        return 0;
    }
}
