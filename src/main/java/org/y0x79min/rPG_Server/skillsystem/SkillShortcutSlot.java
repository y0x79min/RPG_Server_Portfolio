package org.y0x79min.rPG_Server.skillsystem;

import java.util.Locale;

public enum SkillShortcutSlot {
    LEFT_CLICK("left_click"),
    RIGHT_CLICK("right_click"),
    SHIFT_LEFT_CLICK("shift_left_click"),
    SHIFT_RIGHT_CLICK("shift_right_click"),
    DROP_KEY("drop_key"),
    SWAP_HAND_KEY("swap_hand_key");

    private final String keyName;

    SkillShortcutSlot(String keyName) {
        this.keyName = keyName;
    }

    public String key(WeaponType weaponType) {
        return weaponType.name().toLowerCase(Locale.ROOT) + "." + keyName;
    }

}