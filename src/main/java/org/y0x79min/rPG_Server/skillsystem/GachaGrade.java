package org.y0x79min.rPG_Server.skillsystem;

import org.bukkit.Sound;

public enum GachaGrade {
    C("C", "§f", Sound.BLOCK_NOTE_BLOCK_HAT),
    B("B", "§b", Sound.BLOCK_NOTE_BLOCK_BELL),
    A("A", "§6", Sound.ENTITY_PLAYER_LEVELUP),
    S("S", "§c§l", Sound.ENTITY_WITHER_SPAWN);

    private final String displayName;
    private final String colorCode;
    private final Sound sound;

    GachaGrade(String displayName, String colorCode, Sound sound) {
        this.displayName = displayName;
        this.colorCode = colorCode;
        this.sound = sound;
    }

    public String displayName() {
        return displayName;
    }

    public String colorCode() {
        return colorCode;
    }

    public Sound sound() {
        return sound;
    }
}