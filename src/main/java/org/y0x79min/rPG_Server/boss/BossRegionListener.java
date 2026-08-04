package org.y0x79min.rPG_Server.boss;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * ?뚮젅?댁뼱 ?대룞/?댁옣 媛먯??댁꽌 BossRegionManager???섍린??由ъ뒪??
 * - ?낆옣/?댁옣 Title + 蹂댁뒪 ?뚰솚/蹂댁뒪諛붾뒗 ?꾨? BossRegionManager 履쎌뿉??泥섎━
 * - 援ъ“臾??덉뿉?쒕뒗 BlockPlace/BlockBreak 留됱쓬
 */
public class BossRegionListener implements Listener {

    private static final long STRUCTURE_SCAN_COOLDOWN_TICKS = 20L;

    private final BossRegionManager manager;
    // ?뚮젅?댁뼱 ?꾩옱 Region
    private final Map<UUID, BossRegion> currentRegion = new HashMap<>();
    private final Map<UUID, Set<BossRegion>> currentRegions = new HashMap<>();
    private final Map<UUID, String> lastScannedChunk = new HashMap<>();
    private final Map<UUID, Long> lastStructureScanTick = new HashMap<>();
    private final org.bukkit.plugin.Plugin plugin;

    public BossRegionListener(BossRegionManager manager, org.bukkit.plugin.Plugin plugin) {
        this.manager = manager;
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // ===== ?대룞/?붾젅?ы듃 =====

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        handleMove(e.getPlayer(), e.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        handleMove(e.getPlayer(), e.getTo());
    }
/*
    public void handleMove(Player p, Location to) {
        if (to == null || to.getWorld() == null) return;

        UUID id = p.getUniqueId();
        BossRegion oldRegion = currentRegion.get(id);
        BossRegion newRegion = manager.getRegionByLocation(to);

        if (oldRegion == newRegion) return;

        if (oldRegion != null) {
            manager.handlePlayerLeaveRegion(p, oldRegion);
        }
        if (newRegion != null) {
            manager.handlePlayerEnterRegion(p, newRegion);
        }

        if (newRegion != null) {
            currentRegion.put(id, newRegion);
        } else {
            currentRegion.remove(id);
        }
    }*/
public void handleMove(Player p, Location to) {
    if (to == null || to.getWorld() == null) return;

    UUID id = p.getUniqueId();
    scanMovedChunkIfReady(id, to);

    Set<BossRegion> oldRegions = currentRegions.getOrDefault(id, Collections.emptySet());
    Set<BossRegion> newRegions = manager.getRegionsByLocation(to);

    // 蹂???놁쑝硫??꾨Т寃껊룄 ????
    if (oldRegions.equals(newRegions)) return;

    // ?덉쟾?먮뒗 ?덉뿉 ?덉뿀?붾뜲 吏湲덉? 鍮좎쭊 吏??뱾 = ?댁옣
    for (BossRegion oldRegion : oldRegions) {
        if (!newRegions.contains(oldRegion)) {
            manager.handlePlayerLeaveRegion(p, oldRegion);
        }
    }

    // ?덉쟾?먮뒗 ?놁뿀?붾뜲 吏湲??덈줈 ?ㅼ뼱??吏??뱾 = ?낆옣
    for (BossRegion newRegion : newRegions) {
        if (!oldRegions.contains(newRegion)) {
            manager.handlePlayerEnterRegion(p, newRegion);
        }
    }

    if (newRegions.isEmpty()) {
        currentRegions.remove(id);
    } else {
        currentRegions.put(id, new HashSet<>(newRegions));
    }
}

private void scanMovedChunkIfReady(UUID playerId, Location loc) {
    String chunkKey = chunkKey(loc);
    if (chunkKey == null) return;

    String previousChunkKey = lastScannedChunk.get(playerId);
    if (chunkKey.equals(previousChunkKey)) return;

    long now = Bukkit.getCurrentTick();
    long lastScanTick = lastStructureScanTick.getOrDefault(playerId, Long.MIN_VALUE / 2);
    if (now - lastScanTick < STRUCTURE_SCAN_COOLDOWN_TICKS) return;

    lastScannedChunk.put(playerId, chunkKey);
    lastStructureScanTick.put(playerId, now);
    manager.scanRegionsForChunk(loc);
}

private String chunkKey(Location loc) {
    if (loc == null || loc.getWorld() == null) return null;
    return loc.getWorld().getUID()
            + ":"
            + (loc.getBlockX() >> 4)
            + ":"
            + (loc.getBlockZ() >> 4);
}

/*
    // ===== ?댁옣 =====
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        BossRegion region = currentRegion.remove(id);
        if (region != null) {
            manager.handlePlayerLeaveRegion(p, region);
        }
    }
*/
@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
public void onQuit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    UUID id = p.getUniqueId();

    Set<BossRegion> regions = currentRegions.remove(id);
    lastScannedChunk.remove(id);
    lastStructureScanTick.remove(id);
    if (regions != null) {
        for (BossRegion region : regions) {
            manager.handlePlayerLeaveRegion(p, region);
        }
    }
}
    // ===== 釉붾윮 ?ㅼ튂/?뚭눼 留됯린 =====

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent e) {
        return;/*
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) {
            return; // ?댁쁺???덉쇅
        }
        BossRegion region = manager.getRegionByLocation(e.getBlock().getLocation());
        if (region != null) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar("짠c??吏??뿉?쒕뒗 釉붾윮???ㅼ튂?????놁뒿?덈떎.");
        }*/
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        return;/*
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) {
            return; // ?댁쁺???덉쇅
        }
        BossRegion region = manager.getRegionByLocation(e.getBlock().getLocation());
        if (region != null) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar("짠c??吏??뿉?쒕뒗 釉붾윮???뚭눼?????놁뒿?덈떎.");
        }*/
    }


    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;

            UUID id = p.getUniqueId();

            Set<BossRegion> newRegions = manager.getRegionsByLocation(p.getLocation());
            Set<BossRegion> oldRegions = currentRegions.remove(id);

            if (oldRegions != null) {
                for (BossRegion oldRegion : oldRegions) {
                    if (!newRegions.contains(oldRegion)) {
                        manager.handlePlayerLeaveRegion(p, oldRegion);
                    }
                }
            }

            // 由ъ뒪???꾩튂 湲곗??쇰줈 ?ㅼ떆 媛뺤젣 ?낆옣
            for (BossRegion newRegion : newRegions) {
                manager.handlePlayerEnterRegion(p, newRegion);
            }

            if (!newRegions.isEmpty()) {
                currentRegions.put(id, new HashSet<>(newRegions));
            }
        }, 1L);
    }
}
