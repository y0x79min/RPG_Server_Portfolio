package org.y0x79min.rPG_Server.skillsystem;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * 플레이어에게 passenger로 붙는 스킬 디스플레이를 그룹/슬롯 단위로 관리한다.
 */
public final class PlayerRideDisplayManager {

    private static final String MANAGED_TAG = "rpg_player_ride_display";

    private final Plugin plugin;
    private final Map<UUID, Map<String, Map<String, Entity>>> displays = new ConcurrentHashMap<>();

    public PlayerRideDisplayManager(Plugin plugin) {
        this.plugin = plugin;
        cleanupOrphans();
    }

    public <T extends Entity> T spawn(Player player, String groupId, String displayId, Class<T> type,
            Consumer<T> initializer) {
        if (player == null || !player.isOnline() || groupId == null || displayId == null || type == null)
            return null;

        remove(player.getUniqueId(), groupId, displayId);

        T display = player.getWorld().spawn(player.getLocation(), type, entity -> {
            entity.setPersistent(false);
            entity.addScoreboardTag(MANAGED_TAG);
            entity.addScoreboardTag(MANAGED_TAG + ":" + groupId);
            if (initializer != null)
                initializer.accept(entity);
        });

        displays.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(groupId, ignored -> new ConcurrentHashMap<>())
                .put(displayId, display);
        ensurePassenger(player, display);
        return display;
    }

    public Entity get(UUID playerId, String groupId, String displayId) {
        Map<String, Map<String, Entity>> playerGroups = displays.get(playerId);
        if (playerGroups == null)
            return null;
        Map<String, Entity> group = playerGroups.get(groupId);
        if (group == null)
            return null;

        Entity display = group.get(displayId);
        if (!isAlive(display)) {
            group.remove(displayId);
            cleanupEmptyMaps(playerId, groupId);
            return null;
        }
        return display;
    }

    public boolean has(UUID playerId, String groupId, String displayId) {
        return get(playerId, groupId, displayId) != null;
    }

    public void ensurePassenger(Player player, Entity display) {
        if (player == null || !player.isOnline() || !isAlive(display))
            return;
        if (display.getWorld() != player.getWorld())
            return;
        if (display.getVehicle() == player)
            return;

        Entity oldVehicle = display.getVehicle();
        if (oldVehicle != null)
            oldVehicle.removePassenger(display);
        player.addPassenger(display);
    }

    public void remove(UUID playerId, String groupId, String displayId) {
        Map<String, Map<String, Entity>> playerGroups = displays.get(playerId);
        if (playerGroups == null)
            return;
        Map<String, Entity> group = playerGroups.get(groupId);
        if (group == null)
            return;

        removeEntity(group.remove(displayId));
        cleanupEmptyMaps(playerId, groupId);
    }

    public void removeGroup(UUID playerId, String groupId) {
        Map<String, Map<String, Entity>> playerGroups = displays.get(playerId);
        if (playerGroups == null)
            return;
        Map<String, Entity> group = playerGroups.remove(groupId);
        if (group != null) {
            for (Entity display : new ArrayList<>(group.values()))
                removeEntity(display);
            group.clear();
        }
        if (playerGroups.isEmpty())
            displays.remove(playerId);
    }

    public void removePlayer(UUID playerId) {
        Map<String, Map<String, Entity>> playerGroups = displays.remove(playerId);
        if (playerGroups == null)
            return;
        for (Map<String, Entity> group : playerGroups.values()) {
            for (Entity display : new ArrayList<>(group.values()))
                removeEntity(display);
            group.clear();
        }
    }

    public void removeAll() {
        for (UUID playerId : new ArrayList<>(displays.keySet()))
            removePlayer(playerId);
        cleanupOrphans();
    }

    public boolean isManaged(Entity entity) {
        return entity != null && entity.getScoreboardTags().contains(MANAGED_TAG);
    }

    private void cleanupEmptyMaps(UUID playerId, String groupId) {
        Map<String, Map<String, Entity>> playerGroups = displays.get(playerId);
        if (playerGroups == null)
            return;
        Map<String, Entity> group = playerGroups.get(groupId);
        if (group != null && group.isEmpty())
            playerGroups.remove(groupId);
        if (playerGroups.isEmpty())
            displays.remove(playerId);
    }

    private boolean isAlive(Entity entity) {
        return entity != null && entity.isValid() && !entity.isDead();
    }

    private void removeEntity(Entity entity) {
        if (entity == null)
            return;
        Entity vehicle = entity.getVehicle();
        if (vehicle != null)
            vehicle.removePassenger(entity);
        if (entity.isValid() && !entity.isDead())
            entity.remove();
    }

    private void cleanupOrphans() {
        if (plugin == null || !plugin.isEnabled())
            return;
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isManaged(entity))
                    entity.remove();
            }
        }
    }
}
