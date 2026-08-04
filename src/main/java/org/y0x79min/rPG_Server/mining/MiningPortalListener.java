package org.y0x79min.rPG_Server.mining;

import org.bukkit.Location;
import org.bukkit.PortalType;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public class MiningPortalListener implements Listener {

    private final MiningWorldManager manager;

    public MiningPortalListener(MiningWorldManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player player = e.getPlayer();
        World fromWorld = player.getWorld();
        if (!manager.isMiningWorld(fromWorld)) return;

        e.setCancelled(true);
        player.sendMessage("§c마이닝 월드에서는 포탈 이동을 사용할 수 없습니다. 통합 메뉴의 야생 이동을 이용해 주세요.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortalTeleport(PlayerTeleportEvent e) {
        Player player = e.getPlayer();
        World fromWorld = e.getFrom().getWorld();
        if (!manager.isMiningWorld(fromWorld)) return;
        if (e.getCause() != PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
                && e.getCause() != PlayerTeleportEvent.TeleportCause.END_PORTAL) {
            return;
        }

        e.setCancelled(true);
        player.sendMessage("§c마이닝 월드에서는 포탈 이동을 사용할 수 없습니다. 통합 메뉴의 야생 이동을 이용해 주세요.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent e) {
        Entity entity = e.getEntity();
        if (!(entity instanceof Enemy)) return;
        if (e.getPortalType() != PortalType.ENDER) return;

        Location from = e.getFrom();
        World fromWorld = from.getWorld();
        if (!manager.isMiningEndWorld(fromWorld)) return;

        Location to = e.getTo();
        World toWorld = to == null ? null : to.getWorld();
        if (toWorld == null || !manager.isMiningWorld(toWorld)) {
            e.setCancelled(true);
        }
    }
}
