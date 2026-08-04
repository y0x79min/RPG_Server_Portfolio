package org.y0x79min.rPG_Server.mining;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class MiningWorldListener implements Listener {

    private final MiningWorldManager manager;

    public MiningWorldListener(MiningWorldManager manager) {
        this.manager = manager;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        manager.handlePlayerJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        // 나갈 때 보스바 정리(선택)
        manager.removeBossBar(e.getPlayer());
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent e) {
        manager.handleWorldChanged(e.getPlayer());
    }

    // 마이닝월드에서 보관 설치 경고
    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!manager.isMiningWorld(p.getWorld())) return;

        Block b = e.getBlockPlaced();
        if (b.getState() instanceof Container) {
            manager.warnMiningStorage(p);
        }
    }

    // 마이닝월드에서 보관 오픈 경고
    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!manager.isMiningWorld(p.getWorld())) return;

        // 컨테이너류 인벤토리면 경고(상자/통/셔커 등 대부분 포함)
        Object holder = e.getInventory().getHolder();
        if (holder instanceof Container) {
            manager.warnMiningStorage(p);
        } else {
            // 일부는 holder가 BlockState가 아닐 수 있어서, 최소한 상자류 재질도 한 번 더 방어
            Material type = e.getInventory().getType().getDefaultTitle().toString().isEmpty() ? null : null;
            // 위는 Paper/버전에 따라 다르니, holder 기반 경고로 충분합니다.
        }
    }
}
