package org.y0x79min.rPG_Server.island;

import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;
import org.y0x79min.rPG_Server.AdminAccess;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class IslandAccessListener implements Listener {

    private final IslandManager manager;
    private static final double VOID_RETURN_Y = 80.0;

    // 메시지 스팸 방지
    private final ConcurrentHashMap<UUID, Long> lastWarn = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> currentIslandByPlayer = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> lastValidIslandByPlayer = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Long> currentIslandCellByPlayer = new ConcurrentHashMap<>();
    private final BukkitTask voidReturnTask;

    public IslandAccessListener(IslandManager manager) {
        this.manager = manager;
        this.voidReturnTask = Bukkit.getScheduler().runTaskTimer(manager.getPlugin(), this::returnFallenPlayers, 20L, 10L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        manager.ensureIslandOnJoin(e.getPlayer());
        manager.refreshOnlineIslandChunks(e.getPlayer().getUniqueId());
        updateLocationCache(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        UUID playerId = e.getPlayer().getUniqueId();
        clearPlayerCache(playerId);
        manager.releaseOnlineIslandChunks(playerId);
        manager.flushIslandOwner(playerId);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo() == null) return;

        World toW = e.getTo().getWorld();
        if (!manager.isIslandWorld(toW)) {
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> updateLocationCache(e.getPlayer()), 1L);
            return;
        }

        Player p = e.getPlayer();
        if (AdminAccess.isOwnerSpectator(p)) {
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> updateLocationCache(p), 1L);
            return;
        }
        UUID owner = manager.getIslandOwnerAt(e.getTo());

        if (owner == null) {
            if (p.isOp()) {
                Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> updateLocationCache(p), 1L);
                return;
            }
            e.setCancelled(true);
            warnOnce(p, "§c섬 영역이 아닙니다.");
            return;
        }

        // 남의 섬이면 입장 권한 체크
        if (!owner.equals(p.getUniqueId()) && !manager.canEnterIsland(owner, p.getUniqueId())) {
            e.setCancelled(true);
            warnOnce(p, "§c입장 권한이 없습니다.");
            return;
        }

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> updateLocationCache(p), 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChangedWorld(PlayerChangedWorldEvent e) {
        Bukkit.getScheduler().runTask(manager.getPlugin(), () -> updateLocationCache(e.getPlayer()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        Location from = e.getFrom();

        if (to == null) return;

        // 블록 좌표 바뀔 때만 체크
        if (to.getBlockX() == from.getBlockX()
                && to.getBlockY() == from.getBlockY()
                && to.getBlockZ() == from.getBlockZ()) {
            return;
        }

        checkIslandCellChange(e);
    }

    private void checkIslandCellChange(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Location from = e.getFrom();
        Location to = e.getTo();
        if (p == null || to == null) return;
        if (AdminAccess.isOwnerSpectator(p)) return;
        if (!manager.isIslandWorld(to.getWorld())) {
            clearPlayerCache(p.getUniqueId());
            return;
        }

        UUID playerId = p.getUniqueId();
        Long toCell = manager.getIslandCellKeyAt(to);
        Long prevCell = currentIslandCellByPlayer.get(playerId);
        if (Objects.equals(prevCell, toCell)) {
            return;
        }

        UUID toOwner = toCell == null ? null : manager.getIslandOwnerAtCellKey(toCell);
        if (toOwner != null && !toOwner.equals(playerId) && !manager.canEnterIsland(toOwner, playerId)) {
            warnOnce(p, "§c입장 권한이 없습니다.");
            e.setTo(from);
            return;
        }

        if (toCell == null) {
            currentIslandCellByPlayer.remove(playerId);
        } else {
            currentIslandCellByPlayer.put(playerId, toCell);
        }

        if (toOwner == null) {
            currentIslandByPlayer.remove(playerId);
        } else {
            currentIslandByPlayer.put(playerId, toOwner);
            lastValidIslandByPlayer.put(playerId, toOwner);
        }
    }

    public Location checkIslandMove(Player p, Location from, Location to) {
        if (p == null || from == null || to == null) return null;
        if (AdminAccess.isOwnerSpectator(p)) return null;
        World w = to.getWorld();
        if (!manager.isIslandWorld(w)) return null;
        UUID playerId = p.getUniqueId();

        UUID fromOwner = manager.getIslandOwnerAt(from);
        UUID toOwner = manager.getIslandOwnerAt(to);

        // 현재 서 있던 위치가 섬이 아니면 목적지 기준으로만 처리
        if (fromOwner == null) {
            if (toOwner == null) {
                return from;
            }

            if (!toOwner.equals(playerId) && !manager.canEnterIsland(toOwner, playerId)) {
                warnOnce(p, "§c입장 권한이 없습니다.");
                return from;
            }

            if (!manager.isInsideCurrentBorder(toOwner, to.getBlockX(), to.getBlockZ())) {
                warnOnce(p, "§c해당 섬의 현재 크기 밖으로는 이동할 수 없습니다.");
                return from;
            }

            return null;
        }

        // 현재 서 있는 섬 기준으로 border 밖 이동 차단
        if (!manager.isInsideCurrentBorder(fromOwner, to.getBlockX(), to.getBlockZ())) {
            warnOnce(p, "§c해당 섬의 현재 크기 밖으로는 나갈 수 없습니다.");
            return from;
        }

        // 현재 섬 안에서 움직이는 경우면 끝
        if (toOwner != null && toOwner.equals(fromOwner)) {
            return null;
        }

        // border 안에서 다른 섬으로 넘어가는 특이 케이스 대비
        if (toOwner != null && !toOwner.equals(playerId) && !manager.canEnterIsland(toOwner, playerId)) {
            warnOnce(p, "§c입장 권한이 없습니다.");
            return from;
        }

        // owner 없는 곳이면 차단
        if (toOwner == null) {
            return from;
        }

        return null;
    }

    public void refreshLocationCacheForOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            updateLocationCache(player);
        }
    }

    private void updateLocationCache(Player p) {
        if (p == null)
            return;

        UUID playerId = p.getUniqueId();
        if (!manager.isIslandWorld(p.getWorld())) {
            clearPlayerCache(playerId);
            return;
        }

        Long cellKey = manager.getIslandCellKeyAt(p.getLocation());
        UUID owner = cellKey == null ? null : manager.getIslandOwnerAtCellKey(cellKey);

        if (cellKey == null) {
            currentIslandCellByPlayer.remove(playerId);
        } else {
            currentIslandCellByPlayer.put(playerId, cellKey);
        }

        if (owner == null) {
            currentIslandByPlayer.remove(playerId);
        } else {
            currentIslandByPlayer.put(playerId, owner);
            lastValidIslandByPlayer.put(playerId, owner);
        }
    }

    private void returnFallenPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player == null || !player.isOnline())
                continue;
            if (!manager.isIslandWorld(player.getWorld()))
                continue;
            if (player.getLocation().getY() >= VOID_RETURN_Y)
                continue;

            UUID playerId = player.getUniqueId();
            UUID targetOwner = lastValidIslandByPlayer.getOrDefault(playerId, currentIslandByPlayer.get(playerId));
            if (targetOwner != null && manager.canEnterIsland(targetOwner, playerId)) {
                manager.teleportToIsland(player, targetOwner);
            } else {
                manager.teleportToIsland(player, playerId);
            }
        }
    }

    private void clearPlayerCache(UUID playerId) {
        if (playerId == null)
            return;
        currentIslandByPlayer.remove(playerId);
        currentIslandCellByPlayer.remove(playerId);
        lastValidIslandByPlayer.remove(playerId);
        lastWarn.remove(playerId);
    }

    public void shutdown() {
        if (voidReturnTask != null) {
            voidReturnTask.cancel();
        }
        currentIslandByPlayer.clear();
        lastValidIslandByPlayer.clear();
        currentIslandCellByPlayer.clear();
        lastWarn.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        Block piston = e.getBlock();
        World world = piston.getWorld();
        if (!manager.isIslandWorld(world)) return;

        BlockFace dir = e.getDirection();
        List<Block> movedBlocks = e.getBlocks();

        UUID islandOwner = manager.getIslandOwnerAt(piston.getLocation());
        if (islandOwner == null) {
            e.setCancelled(true);
            return;
        }

        if (!manager.isInsideCurrentBorder(islandOwner, piston.getX(), piston.getZ())) {
            e.setCancelled(true);
            return;
        }

        for (Block moved : movedBlocks) {
            Location from = moved.getLocation();
            Location to = from.clone().add(dir.getModX(), dir.getModY(), dir.getModZ());

            if (!manager.isInsideCurrentBorder(islandOwner, to.getBlockX(), to.getBlockZ())) {
                e.setCancelled(true);
                return;
            }

            UUID toOwner = manager.getIslandOwnerAt(to);
            if (toOwner == null || !toOwner.equals(islandOwner)) {
                e.setCancelled(true);
                return;
            }
        }

        Block head = piston.getRelative(dir);
        for (int i = 0; i < movedBlocks.size(); i++) {
            head = head.getRelative(dir);
        }

        if (!manager.isInsideCurrentBorder(islandOwner, head.getX(), head.getZ())) {
            e.setCancelled(true);
            return;
        }

        UUID headOwner = manager.getIslandOwnerAt(head.getLocation());
        if (headOwner == null || !headOwner.equals(islandOwner)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (!e.isSticky()) return;

        Block piston = e.getBlock();
        World world = piston.getWorld();
        if (!manager.isIslandWorld(world)) return;

        UUID islandOwner = manager.getIslandOwnerAt(piston.getLocation());
        if (islandOwner == null) {
            e.setCancelled(true);
            return;
        }

        if (!manager.isInsideCurrentBorder(islandOwner, piston.getX(), piston.getZ())) {
            e.setCancelled(true);
            return;
        }

        BlockFace dir = e.getDirection();
        Location pulledFrom = piston.getRelative(dir, 2).getLocation();
        Location pulledTo = piston.getRelative(dir).getLocation();

        UUID fromOwner = manager.getIslandOwnerAt(pulledFrom);
        if (fromOwner == null || !fromOwner.equals(islandOwner)) {
            e.setCancelled(true);
            return;
        }

        if (!manager.isInsideCurrentBorder(islandOwner, pulledTo.getBlockX(), pulledTo.getBlockZ())) {
            e.setCancelled(true);
            return;
        }

        UUID toOwner = manager.getIslandOwnerAt(pulledTo);
        if (toOwner == null || !toOwner.equals(islandOwner)) {
            e.setCancelled(true);
        }
    }

    private void warnOnce(Player p, String msg) {
        long now = System.currentTimeMillis();
        long last = lastWarn.getOrDefault(p.getUniqueId(), 0L);
        if (now - last < 800) return;
        lastWarn.put(p.getUniqueId(), now);
        p.sendMessage(msg);
    }
}
