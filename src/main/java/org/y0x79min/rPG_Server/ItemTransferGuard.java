package org.y0x79min.rPG_Server;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

public final class ItemTransferGuard {

    private ItemTransferGuard() {
    }

    public static boolean isRestrictedTransferItem(RPG_Server plugin, ItemStack item) {
        return isRestrictedTransferItem(plugin, item, 0);
    }

    public static boolean isDirectRestrictedTransferItem(RPG_Server plugin, ItemStack item) {
        if (plugin == null || isEmpty(item) || !item.hasItemMeta())
            return false;

        if (SecondJobQuestManager.isQuestItem(plugin, item))
            return true;

        if (hasOwnerTag(plugin, item))
            return true;

        return hasPositiveResourceEnhancement(item);
    }

    public static boolean isBundle(ItemStack item) {
        return !isEmpty(item) && item.getItemMeta() instanceof BundleMeta;
    }

    private static boolean isRestrictedTransferItem(RPG_Server plugin, ItemStack item, int depth) {
        if (plugin == null || isEmpty(item))
            return false;

        if (isDirectRestrictedTransferItem(plugin, item))
            return true;

        if (depth >= 8)
            return false;

        if (!(item.getItemMeta() instanceof BundleMeta bundleMeta))
            return false;

        for (ItemStack bundled : bundleMeta.getItems()) {
            if (isRestrictedTransferItem(plugin, bundled, depth + 1))
                return true;
        }

        return false;
    }

    private static boolean hasOwnerTag(RPG_Server plugin, ItemStack item) {
        if (EnhanceInfo.hasOwnerTag(item))
            return true;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String owner = pdc.get(new NamespacedKey(plugin, "enh_owner_uuid"), PersistentDataType.STRING);
        return owner != null && !owner.isBlank();
    }

    private static boolean hasPositiveResourceEnhancement(ItemStack item) {
        if (!isEnhancedProtectedItem(item))
            return false;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null)
            return true;

        return EnhanceInfo.totalResourceLevel(item, profile) > 0;
    }

    private static boolean isEnhancedProtectedItem(ItemStack item) {
        if (isEmpty(item) || !item.hasItemMeta())
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (pdc.isEmpty())
            return false;

        for (NamespacedKey key : pdc.getKeys()) {
            if (key.getKey().toLowerCase().startsWith("enh_"))
                return true;
        }

        return false;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
