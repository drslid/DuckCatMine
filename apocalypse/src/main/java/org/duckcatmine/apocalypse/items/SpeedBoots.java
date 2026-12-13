package org.duckcatmine.apocalypse.items;

import net.kyori.adventure.text.format.NamedTextColor;

/** A find keeps its original tier in the backpack, in a death bag and after a restart. */
public enum SpeedBoots {
    I("speed_boots", 1, 6, NamedTextColor.GREEN, 0x71CC62),
    II("speed_boots_2", 50, 10, NamedTextColor.AQUA, 0x2BBFEB),
    III("speed_boots_3", 100, 14, NamedTextColor.LIGHT_PURPLE, 0xB969EF),
    IV("speed_boots_4", 150, 18, NamedTextColor.GOLD, 0xFFAF32),
    V("speed_boots_5", 200, 22, NamedTextColor.RED, 0xE64246);

    private final String id;
    private final int unlock;
    final int percent;
    final NamedTextColor color;
    final int dye;

    SpeedBoots(String id, int unlock, int percent, NamedTextColor color, int dye) {
        this.id = id;
        this.unlock = unlock;
        this.percent = percent;
        this.color = color;
        this.dye = dye;
    }

    public String id() { return id; }

    public static SpeedBoots forRank(int rank) {
        SpeedBoots result = I;
        for (SpeedBoots tier : values()) if (rank >= tier.unlock) result = tier;
        return result;
    }

    public static SpeedBoots byId(String id) {
        for (SpeedBoots tier : values()) if (tier.id.equals(id)) return tier;
        return null;
    }
}
