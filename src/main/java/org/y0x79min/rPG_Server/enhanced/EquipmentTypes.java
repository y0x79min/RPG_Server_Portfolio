package org.y0x79min.rPG_Server.enhanced;

import org.bukkit.Material;

public final class EquipmentTypes {

    private EquipmentTypes() {}

    public static boolean isSword(Material type) {
        return switch (type) {
            case WOODEN_SWORD, STONE_SWORD, IRON_SWORD, GOLDEN_SWORD, DIAMOND_SWORD, NETHERITE_SWORD -> true;
            default -> false;
        };
    }

    public static boolean isBow(Material type) {
        return type == Material.BOW || type == Material.CROSSBOW;
    }
    public static boolean isSpear(Material type) {
        return type == Material.TRIDENT || type.name().endsWith("_SPEAR");
    }
    public static boolean isMace(Material type) { return type == Material.MACE; }
    public static boolean isShield(Material type) { return type == Material.SHIELD; }
    public static boolean isPickaxe(Material type) { return type != null && type.name().endsWith("_PICKAXE"); }
    public static boolean isAxe(Material type) { return EnhanceInfo.isAxeMaterial(type); }

    public static boolean isWand(Material type) {
        return type != null && type.name().endsWith("_HOE");
    }

    public static boolean isWeapon(Material type) {
        return isSword(type) || isBow(type) || isWand(type) || isSpear(type) || isMace(type) || isShield(type) || isPickaxe(type) || isAxe(type);
    }

    public static boolean isArmor(Material type) {
        String name = type.name();
        return name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS");
    }
}
