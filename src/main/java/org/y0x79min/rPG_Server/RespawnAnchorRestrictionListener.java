package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 리스폰 정박기의 설치와 모든 조합 경로를 차단한다.
 */
public final class RespawnAnchorRestrictionListener implements Listener {

    private static final Component PLACE_BLOCKED_MESSAGE =
            Component.text("리스폰 정박기는 설치할 수 없습니다.", NamedTextColor.RED);
    private static final Component CRAFT_BLOCKED_MESSAGE =
            Component.text("리스폰 정박기는 조합할 수 없습니다.", NamedTextColor.RED);

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRespawnAnchorPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.RESPAWN_ANCHOR) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendActionBar(PLACE_BLOCKED_MESSAGE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPrepareRespawnAnchorCraft(PrepareItemCraftEvent event) {
        if (!isRespawnAnchor(event.getRecipe() != null ? event.getRecipe().getResult() : null)) {
            return;
        }

        event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRespawnAnchorCraft(CraftItemEvent event) {
        if (!isRespawnAnchor(event.getRecipe().getResult())) {
            return;
        }

        event.setCancelled(true);
        event.getWhoClicked().sendActionBar(CRAFT_BLOCKED_MESSAGE);
    }

    private boolean isRespawnAnchor(ItemStack item) {
        return item != null && item.getType() == Material.RESPAWN_ANCHOR;
    }
}
