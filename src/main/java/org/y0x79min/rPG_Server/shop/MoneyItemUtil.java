package org.y0x79min.rPG_Server.shop;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MoneyItemUtil {

    private final NamespacedKey KEY_MONEY;

    // ✅ 상점 결과로 나온 돈만 자동 환전하기 위한 태그
    private final NamespacedKey KEY_SHOP_RESULT;
    private final NamespacedKey KEY_SHOP_SESSION;
    private final NamespacedKey KEY_SHOP_INPUT;

    public MoneyItemUtil(Plugin plugin) {
        this.KEY_MONEY = new NamespacedKey(plugin, "money");
        this.KEY_SHOP_RESULT = new NamespacedKey(plugin, "shop_result_money");
        this.KEY_SHOP_SESSION = new NamespacedKey(plugin, "shop_session");
        this.KEY_SHOP_INPUT = new NamespacedKey(plugin, "shop_input_money");
    }

    public boolean isMoney(ItemStack it) {
        if (it == null || it.getType() == Material.AIR) return false;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return false;
        return meta.getPersistentDataContainer().has(KEY_MONEY, PersistentDataType.LONG);
    }

    public long getMoneyPrice(ItemStack it) {
        if (!isMoney(it)) return 0L;
        ItemMeta meta = it.getItemMeta();
        Long v = meta.getPersistentDataContainer().get(KEY_MONEY, PersistentDataType.LONG);
        return v == null ? 0L : v;
    }

    // ===== 일반 돈(발급용) =====
    public ItemStack makeSlimeMoney(long price, int amount) {
        ItemStack it = new ItemStack(Material.SLIME_BALL, Math.max(1, amount));
        applyMoneyMeta(it, price, false, 0, 0, null);
        return it;
    }

    // ===== 판매상점 결과(자동 환전 대상) =====
    public ItemStack makeSlimeMoneyShop(long price, int amount, UUID sessionId) {
        ItemStack it = new ItemStack(Material.SLIME_BALL, Math.max(1, amount));
        applyMoneyMeta(it, price, false, 0, 0, sessionId);
        return it;
    }

    public ItemStack makeMagmaSpecialMoneyShop(long specialPrice, int amount, int pct, long originalPrice, UUID sessionId) {
        ItemStack it = new ItemStack(Material.MAGMA_CREAM, Math.max(1, amount));
        applyMoneyMeta(it, specialPrice, true, pct, originalPrice, sessionId);
        return it;
    }

    public ItemStack makeSlimeMoneyShopInput(long price, int amount, UUID sessionId) {
        ItemStack it = new ItemStack(Material.SLIME_BALL, Math.max(1, amount));
        applyMoneyMeta(it, price, false, 0, 0, null);

        ItemMeta meta = it.getItemMeta();
        if (meta != null && sessionId != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(KEY_SHOP_INPUT, PersistentDataType.BYTE, (byte) 1);
            pdc.set(KEY_SHOP_SESSION, PersistentDataType.STRING, sessionId.toString());
            it.setItemMeta(meta);
        }
        return it;
    }

    public boolean isShopResultMoney(ItemStack it, UUID sessionId) {
        if (!isMoney(it)) return false;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        Byte b = pdc.get(KEY_SHOP_RESULT, PersistentDataType.BYTE);
        if (b == null || b != (byte) 1) return false;

        String sid = pdc.get(KEY_SHOP_SESSION, PersistentDataType.STRING);
        return sid != null && sessionId != null && sid.equals(sessionId.toString());
    }

    public boolean isShopInputMoney(ItemStack it, UUID sessionId) {
        if (!isMoney(it)) return false;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        Byte b = pdc.get(KEY_SHOP_INPUT, PersistentDataType.BYTE);
        if (b == null || b != (byte) 1) return false;

        String sid = pdc.get(KEY_SHOP_SESSION, PersistentDataType.STRING);
        return sid != null && sessionId != null && sid.equals(sessionId.toString());
    }

    private void applyMoneyMeta(ItemStack it, long price, boolean special, int pct, long originalPrice, UUID sessionId) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return;

        meta.displayName(Component.text("골드 " + price + "💰"));

        List<Component> lore = new ArrayList<>();
        if (!special) {
            lore.add(Component.text("골드 " + price + "💰"));
        } else {
            lore.add(Component.text("특가! " + pct + "%"));
            lore.add(Component.text("골드 " + originalPrice + "💰 -> " + price + "💰"));
        }
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_MONEY, PersistentDataType.LONG, price);

        // ✅ sessionId가 있으면 “상점 결과돈”
        if (sessionId != null) {
            pdc.set(KEY_SHOP_RESULT, PersistentDataType.BYTE, (byte) 1);
            pdc.set(KEY_SHOP_SESSION, PersistentDataType.STRING, sessionId.toString());
        }

        it.setItemMeta(meta);
    }
}
