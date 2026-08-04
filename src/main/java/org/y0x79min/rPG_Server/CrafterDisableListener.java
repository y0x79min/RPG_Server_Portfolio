package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 바닐라 제작기(Crafter)의 모든 사용 경로를 차단한다.
 */
public final class CrafterDisableListener implements Listener {

    private static final Component DISABLED_MESSAGE = Component.text("제작기는 사용할 수 없습니다.");

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null
                || event.getClickedBlock().getType() != Material.CRAFTER) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendActionBar(DISABLED_MESSAGE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterInventoryOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() != InventoryType.CRAFTER) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendActionBar(DISABLED_MESSAGE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterInventoryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getType() == InventoryType.CRAFTER) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getType() == InventoryType.CRAFTER) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterRedstone(BlockRedstoneEvent event) {
        if (event.getBlock().getType() == Material.CRAFTER && event.getNewCurrent() > 0) {
            event.setNewCurrent(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterCraft(CrafterCraftEvent event) {
        event.setResult(new ItemStack(Material.AIR));
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCrafterItemMove(InventoryMoveItemEvent event) {
        if (event.getSource().getType() == InventoryType.CRAFTER
                || event.getDestination().getType() == InventoryType.CRAFTER) {
            event.setCancelled(true);
        }
    }
}
