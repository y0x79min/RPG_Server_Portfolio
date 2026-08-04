package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.mobs.TrainingBotManager;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class EntityRightClickBlockListener implements Listener {

    public static final String CITIZENS_NPC_TAG = "CITIZENS_NPC";

    private final Plugin plugin;
    private final Set<UUID> suppressRightClickUse = ConcurrentHashMap.newKeySet();

    public EntityRightClickBlockListener(Plugin plugin) {
        this.plugin = plugin;
    }

    private boolean isBlockedRightClickTarget(Entity clicked) {
        return clicked.getScoreboardTags().contains(CITIZENS_NPC_TAG);
    }

    private boolean isCustomFishBucket(ItemStack item) {
        if (item == null) return false;
        if (item.getType() != Material.TROPICAL_FISH_BUCKET) return false;
        if (!item.hasItemMeta()) return false;

        // FishingSystemManager 쪽 커스텀 PDC 키 기준
        return item.getItemMeta().getPersistentDataContainer().has(
                new org.bukkit.NamespacedKey(plugin, "fishing_rank"),
                org.bukkit.persistence.PersistentDataType.STRING
        ) && item.getItemMeta().getPersistentDataContainer().has(
                new org.bukkit.NamespacedKey(plugin, "fishing_size"),
                org.bukkit.persistence.PersistentDataType.INTEGER
        );
    }

    private void suppressUseForOneTick(Player player) {
        UUID uuid = player.getUniqueId();
        suppressRightClickUse.add(uuid);

        player.clearActiveItem();

        Bukkit.getScheduler().runTask(plugin, () -> {
            suppressRightClickUse.remove(uuid);

            if (player.isOnline()) {
                player.clearActiveItem();
            }
        });
    }

    private void blockEntityRightClickUse(Player player, Entity clicked, Cancellable event) {
        if (TrainingBotManager.isTrainingTarget(clicked))
            return;

        ItemStack hand = player.getInventory().getItemInMainHand();

        // 1. NPC는 기존처럼 막기
        if (isBlockedRightClickTarget(clicked)) {
            event.setCancelled(true);
            player.clearActiveItem();
            suppressUseForOneTick(player);
            return;
        }

        // 2. 커스텀 열대어 양동이로 엔티티 우클릭도 막기
        if (isCustomFishBucket(hand)) {
            event.setCancelled(true);
            suppressUseForOneTick(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        blockEntityRightClickUse(e.getPlayer(), e.getRightClicked(), e);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent e) {
        blockEntityRightClickUse(e.getPlayer(), e.getRightClicked(), e);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent e) {
        Action action = e.getAction();
        boolean rightClick = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!rightClick)
            return;

        if (action == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType() == Material.BREWING_STAND) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("양조기는 사용할 수 없습니다."));
            return;
        }

        ItemStack used = e.getItem();
        if (used != null && (used.getType() == Material.WRITABLE_BOOK || used.getType() == Material.WRITTEN_BOOK)) {
            e.setCancelled(true);
            e.getPlayer().clearActiveItem();
            e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("책은 사용할 수 없습니다."));
            return;
        }

        if (suppressRightClickUse.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            e.getPlayer().clearActiveItem();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBrewingInventoryOpen(InventoryOpenEvent e) {
        if (e.getInventory().getType() != org.bukkit.event.inventory.InventoryType.BREWING)
            return;
        e.setCancelled(true);
        if (e.getPlayer() instanceof Player player) {
            player.sendActionBar(net.kyori.adventure.text.Component.text("양조기는 사용할 수 없습니다."));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onEditBook(PlayerEditBookEvent e) {
        e.setCancelled(true);
        e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text("책은 작성할 수 없습니다."));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!suppressRightClickUse.contains(e.getPlayer().getUniqueId())) return;

        e.setCancelled(true);
        e.getPlayer().clearActiveItem();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!suppressRightClickUse.contains(e.getPlayer().getUniqueId())) return;

        e.setCancelled(true);
        e.getPlayer().clearActiveItem();
    }
}
