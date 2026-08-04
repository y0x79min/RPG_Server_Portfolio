package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.UUID;

public final class OwnedDropUtil {

    private static final String OWNER_TEXT_TAG = "rpg_owner_text_display";
    private static final long DEFAULT_PROTECT_MILLIS = 60_000L;

    private final RPG_Server plugin;

    private final NamespacedKey rewardKey;
    private final NamespacedKey uuidKey;
    private final NamespacedKey dropTimeKey;
    private final NamespacedKey permanentOwnerKey;
    private final NamespacedKey protectMillisKey;

    public OwnedDropUtil(RPG_Server plugin) {
        this.plugin = plugin;
        this.rewardKey = new NamespacedKey(plugin, "mobKillReward");
        this.uuidKey = new NamespacedKey(plugin, "mobKillRewardUuids");
        this.dropTimeKey = new NamespacedKey(plugin, "mobKillRewardDropTime");
        this.permanentOwnerKey = new NamespacedKey(plugin, "permanentOwnerReward");
        this.protectMillisKey = new NamespacedKey(plugin, "mobKillRewardProtectMillis");
    }

    // protectSeconds: 0 = 영구, 1 이상 = 해당 초 동안만 소유권
    public void applyOwner(Item itemEntity, UUID ownerUuid, int protectSeconds) {
        if (itemEntity == null || ownerUuid == null) return;
        if (!itemEntity.isValid() || itemEntity.isDead()) return;

        ItemStack stack = itemEntity.getItemStack();
        tagOwner(stack, ownerUuid, protectSeconds);
        itemEntity.setItemStack(stack);

        itemEntity.customName(null);
        itemEntity.setCustomNameVisible(false);

        attachOwnerTextFromTags(itemEntity);
    }

    // EntityDeathEvent#getDrops()처럼 아직 Item 엔티티가 없을 때 사용
    public void tagOwner(ItemStack stack, UUID ownerUuid, int protectSeconds) {
        if (stack == null || stack.getType().isAir() || ownerUuid == null) return;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;

        long now = System.currentTimeMillis();
        long protectMillis = Math.max(0L, protectSeconds * 1000L);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(rewardKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(uuidKey, PersistentDataType.STRING, ownerUuid.toString());
        pdc.set(dropTimeKey, PersistentDataType.LONG, now);

        if (protectSeconds <= 0) {
            pdc.set(permanentOwnerKey, PersistentDataType.BYTE, (byte) 1);
            pdc.remove(protectMillisKey);
        } else {
            pdc.remove(permanentOwnerKey);
            pdc.set(protectMillisKey, PersistentDataType.LONG, protectMillis);
        }

        stack.setItemMeta(meta);
    }

    // 이미 태그가 붙은 Item 엔티티에 Owner TextDisplay만 부착
    public void attachOwnerTextFromTags(Item itemEntity) {
        if (itemEntity == null || !itemEntity.isValid() || itemEntity.isDead()) return;

        UUID ownerUuid = firstOwnerUuid(itemEntity.getItemStack());
        if (ownerUuid == null) return;

        removeOwnerText(itemEntity);

        TextDisplay display = itemEntity.getWorld().spawn(
                itemEntity.getLocation(),
                TextDisplay.class,
                td -> {
                    td.text(legacy("§7Owner: §f§l" + ownerName(ownerUuid)));
                    td.setBillboard(Display.Billboard.CENTER);
                    td.setSeeThrough(true);
                    td.setShadowed(true);
                    td.setPersistent(false);
                    td.setAlignment(TextDisplay.TextAlignment.CENTER);
                    td.setLineWidth(180);
                    td.addScoreboardTag(OWNER_TEXT_TAG);

                    td.setTransformation(new Transformation(
                            new Vector3f(0f, 0.40f, 0f),
                            new Quaternionf(),
                            new Vector3f(0.25f, 0.25f, 0.25f),
                            new Quaternionf()
                    ));
                }
        );

        if (!itemEntity.addPassenger(display)) {
            display.remove();
            return;
        }

        scheduleOwnerTextCleanup(itemEntity, display);

        if (!isPermanent(itemEntity.getItemStack())) {
            scheduleExpire(itemEntity, protectMillis(itemEntity.getItemStack()));
        }
    }

    public boolean canPickup(Player player, Item itemEntity, boolean clearTagsWhenAllowed) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead()) {
            return false;
        }

        ItemStack stack = itemEntity.getItemStack();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return true;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(rewardKey, PersistentDataType.BYTE)) return true;

        String raw = pdc.get(uuidKey, PersistentDataType.STRING);
        boolean owner = isOwner(raw, player.getUniqueId());

        if (owner) {
            if (clearTagsWhenAllowed) {
                clearOwnerTags(itemEntity);
            }
            return true;
        }

        if (pdc.has(permanentOwnerKey, PersistentDataType.BYTE)) {
            player.sendTitle(
                    "",
                    "§7소유권 아이템입니다. §f" + ownerName(raw) + "§7님의 아이템이며 §c시간이 지나도 획득할 수 없습니다.",
                    0,
                    20,
                    10
            );
            return false;
        }

        long dropTime = getLong(pdc, dropTimeKey, 0L);
        long protectMillis = getLong(pdc, protectMillisKey, DEFAULT_PROTECT_MILLIS);
        long elapsed = System.currentTimeMillis() - dropTime;

        if (elapsed < protectMillis) {
            long remainMillis = protectMillis - elapsed;
            int remainSec = Math.max(1, (int) Math.ceil(remainMillis / 1000.0));

            player.sendTitle(
                    "",
                    "§7소유 권한이 §f" + ownerName(raw) + "§7에게 있습니다. §e" + remainSec + "초§7뒤에 소유 권한이 사라집니다.",
                    0,
                    20,
                    10
            );
            return false;
        }

        if (clearTagsWhenAllowed) {
            clearOwnerTags(itemEntity);
        }

        return true;
    }

    public boolean isOwned(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;

        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(rewardKey, PersistentDataType.BYTE);
    }

    public void clearOwnerTags(Item itemEntity) {
        if (itemEntity == null || !itemEntity.isValid() || itemEntity.isDead()) return;

        ItemStack stack = itemEntity.getItemStack();
        clearOwnerTags(stack);
        itemEntity.setItemStack(stack);

        removeOwnerText(itemEntity);
    }

    public void clearOwnerTags(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(rewardKey);
        pdc.remove(uuidKey);
        pdc.remove(dropTimeKey);
        pdc.remove(permanentOwnerKey);
        pdc.remove(protectMillisKey);

        stack.setItemMeta(meta);
    }

    public void removeOwnerText(Item itemEntity) {
        if (itemEntity == null) return;

        for (Entity passenger : itemEntity.getPassengers()) {
            if (passenger instanceof TextDisplay && passenger.getScoreboardTags().contains(OWNER_TEXT_TAG)) {
                passenger.remove();
            }
        }
    }

    private void scheduleOwnerTextCleanup(Item itemEntity, TextDisplay display) {
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                if (display == null || !display.isValid() || display.isDead()) {
                    cancel();
                    return;
                }

                if (itemEntity == null || !itemEntity.isValid() || itemEntity.isDead()) {
                    display.remove();
                    cancel();
                    return;
                }

                if (!itemEntity.getPassengers().contains(display) || !isOwned(itemEntity.getItemStack())) {
                    display.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    private void scheduleExpire(Item itemEntity, long protectMillis) {
        long ticks = Math.max(1L, protectMillis / 50L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (itemEntity == null || !itemEntity.isValid() || itemEntity.isDead()) return;

            ItemStack stack = itemEntity.getItemStack();
            if (!isOwned(stack)) {
                removeOwnerText(itemEntity);
                return;
            }

            if (isPermanent(stack)) return;

            ItemMeta meta = stack.getItemMeta();
            if (meta == null) return;

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            long dropTime = getLong(pdc, dropTimeKey, 0L);
            long realProtectMillis = getLong(pdc, protectMillisKey, DEFAULT_PROTECT_MILLIS);

            if (System.currentTimeMillis() - dropTime < realProtectMillis) return;

            clearOwnerTags(itemEntity);
        }, ticks);
    }

    private boolean isPermanent(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;

        return meta.getPersistentDataContainer().has(permanentOwnerKey, PersistentDataType.BYTE);
    }

    private long protectMillis(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return DEFAULT_PROTECT_MILLIS;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return DEFAULT_PROTECT_MILLIS;

        return getLong(meta.getPersistentDataContainer(), protectMillisKey, DEFAULT_PROTECT_MILLIS);
    }

    private UUID firstOwnerUuid(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return null;

        String raw = meta.getPersistentDataContainer().get(uuidKey, PersistentDataType.STRING);
        return firstOwnerUuid(raw);
    }

    private UUID firstOwnerUuid(String raw) {
        if (raw == null || raw.isBlank()) return null;

        for (String part : raw.split(",")) {
            if (part == null || part.isBlank()) continue;

            try {
                return UUID.fromString(part.trim());
            } catch (IllegalArgumentException ignored) {
            }
        }

        return null;
    }

    private boolean isOwner(String raw, UUID playerUuid) {
        if (raw == null || raw.isBlank() || playerUuid == null) return false;
        return Arrays.asList(raw.split(",")).contains(playerUuid.toString());
    }

    private String ownerName(String raw) {
        return ownerName(firstOwnerUuid(raw));
    }

    private String ownerName(UUID ownerUuid) {
        if (ownerUuid == null) return "[이름미정]";

        try {
            if (plugin.getPlayerInfoManager() != null) {
                String custom = plugin.getPlayerInfoManager().getCustomNickname(ownerUuid);
                if (custom != null && !custom.trim().isEmpty()) {
                    return custom.trim();
                }
            }
        } catch (Exception ignored) {
        }

        OfflinePlayer offline = Bukkit.getOfflinePlayer(ownerUuid);
        String name = offline.getName();
        return name == null || name.isBlank() ? "[이름미정]" : name;
    }

    private long getLong(PersistentDataContainer pdc, NamespacedKey key, long def) {
        Long value = pdc.get(key, PersistentDataType.LONG);
        return value == null ? def : value;
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }
}
