package org.y0x79min.rPG_Server.skillsystem;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public enum WeaponType {
    SWORD("검", 1.0),
    BOW("활", 0.10),
    WAND("완드", 0.50),
    SPEAR("창/삼지창", 1.0),
    MACE("철퇴", 1.0),
    SHIELD("방패", 1.0),
    PICKAXE("곡괭이", 1.0);

    private final String displayNameKo;
    private final double meleeDamageMultiplier;

    WeaponType(String displayNameKo, double meleeDamageMultiplier) {
        this.displayNameKo = displayNameKo;
        this.meleeDamageMultiplier = meleeDamageMultiplier;
    }

    public String displayNameKo() {
        return displayNameKo;
    }

    public double meleeDamageMultiplier() {
        return meleeDamageMultiplier;
    }

    public static WeaponType fromItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        Material type = item.getType();
        String name = type.name();
        if (name.endsWith("_SWORD")) return SWORD;
        if (type == Material.BOW || type == Material.CROSSBOW) return BOW;
        if (name.endsWith("_HOE")) return WAND;
        if (name.endsWith("_SPEAR") || type == Material.TRIDENT) return SPEAR;
        if (type == Material.MACE) return MACE;
        if (name.endsWith("_PICKAXE")) return PICKAXE;
        if (type == Material.SHIELD) return SHIELD;
        return null;
    }
}
