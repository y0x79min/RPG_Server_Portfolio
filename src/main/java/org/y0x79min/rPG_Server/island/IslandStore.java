package org.y0x79min.rPG_Server.island;

import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.database.IslandDataRepository;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class IslandStore {

    private final IslandDataRepository repository;

    private final Map<UUID, IslandData> islandsByOwner = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> ownerByIndex = new ConcurrentHashMap<>();
    private final Set<Integer> missingIndices = ConcurrentHashMap.newKeySet();

    private final Set<UUID> dirtyStateOwners = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtySpawnOwners = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtyPermissionOwners = ConcurrentHashMap.newKeySet();

    public IslandStore(Plugin plugin) {
        if (!(plugin instanceof RPG_Server rpg) || rpg.getDatabaseManager() == null) {
            throw new IllegalStateException("DatabaseManager is required for Island storage.");
        }
        this.repository = rpg.getDatabaseManager().islands();
    }

    public void reload() {
        save();
        islandsByOwner.clear();
        ownerByIndex.clear();
        missingIndices.clear();
        dirtyStateOwners.clear();
        dirtySpawnOwners.clear();
        dirtyPermissionOwners.clear();
    }

    public void save() {
        flushDirty(null);
    }

    public void flushOwner(UUID owner) {
        flushDirty(owner);
    }

    public YamlConfiguration getYaml() {
        return null;
    }

    public int getCreatedCount() {
        return repository.getCreatedCount();
    }

    public void preloadForPlayer(UUID playerId) {
        if (playerId == null) return;
        preloadForPlayers(Set.of(playerId));
    }

    public void preloadForPlayers(Collection<UUID> playerIds) {
        if (playerIds == null || playerIds.isEmpty()) return;
        Set<UUID> uniquePlayers = new LinkedHashSet<>(playerIds);
        Set<UUID> ownersToLoad = new LinkedHashSet<>();
        uniquePlayers.remove(null);
        ownersToLoad.addAll(uniquePlayers);

        Set<UUID> permissionOwnersToLoad = repository.getBuildPermissionOwnersForUsers(uniquePlayers);
        ownersToLoad.addAll(permissionOwnersToLoad);

        for (IslandDataRepository.IslandRow row : repository.loadIslandRows(ownersToLoad).values()) {
            cacheRow(row);
        }

        for (UUID owner : permissionOwnersToLoad) {
            ensurePermissionsLoaded(owner);
        }
    }

    public void ensureDefaults(UUID owner) {
        if (owner == null) return;
        if (!islandsByOwner.containsKey(owner)) {
            repository.ensureDefaults(owner);
            loadIsland(owner);
        }
    }

    public boolean hasIsland(UUID owner) {
        IslandData data = loadIsland(owner);
        return data != null && data.index >= 0;
    }

    public Set<UUID> getAllOwners() {
        Set<UUID> owners = new LinkedHashSet<>(repository.getAllOwners());
        owners.addAll(ownerByIndex.values());
        owners.removeIf(owner -> getIndex(owner) < 0);
        return owners;
    }

    public int getIndex(UUID owner) {
        IslandData data = loadIsland(owner);
        return data == null ? -1 : data.index;
    }

    public void setIndex(UUID owner, int index) {
        if (owner == null) return;
        repository.setIndex(owner, index, null);
        IslandData data = getOrCreateCached(owner);
        if (data.index >= 0) {
            ownerByIndex.remove(data.index, owner);
        }
        data.index = index;
        if (index >= 0) {
            ownerByIndex.put(index, owner);
            missingIndices.remove(index);
        }
    }

    public UUID getOwnerByIndex(int index) {
        if (index < 0) return null;
        UUID cached = ownerByIndex.get(index);
        if (cached != null) return cached;
        if (missingIndices.contains(index)) return null;

        IslandDataRepository.IslandRow row = repository.loadIslandRowByIndex(index);
        if (row == null || row.index() < 0) {
            missingIndices.add(index);
            return null;
        }

        cacheRow(row);
        return row.owner();
    }

    public int allocateIndexIfAbsent(UUID owner, String ownerNameIfAny) {
        if (owner == null) return -1;
        int index = repository.allocateIndexIfAbsent(owner, ownerNameIfAny);
        IslandDataRepository.IslandRow row = repository.loadIslandRow(owner);
        if (row != null) {
            cacheRow(row);
        } else {
            IslandData data = getOrCreateCached(owner);
            data.index = index;
            if (index >= 0) {
                ownerByIndex.put(index, owner);
                missingIndices.remove(index);
            }
        }
        return index;
    }

    public int getVisibility(UUID owner) {
        IslandData data = loadIsland(owner);
        return data == null ? 0 : data.visibility;
    }

    public void setVisibility(UUID owner, int mode0to4) {
        IslandData data = getOrCreateCached(owner);
        data.visibility = Math.max(0, Math.min(4, mode0to4));
        dirtyStateOwners.add(owner);
    }

    public int getBorderStage(UUID owner) {
        IslandData data = loadIsland(owner);
        return data == null ? 1 : Math.max(1, data.borderStage);
    }

    public void setBorderStage(UUID owner, int stage) {
        IslandData data = getOrCreateCached(owner);
        data.borderStage = Math.max(1, stage);
        dirtyStateOwners.add(owner);
    }

    public int getBuildHeightStage(UUID owner) {
        IslandData data = loadIsland(owner);
        return data == null ? 1 : Math.max(1, data.heightStage);
    }

    public void setBuildHeightStage(UUID owner, int stage) {
        IslandData data = getOrCreateCached(owner);
        data.heightStage = Math.max(1, stage);
        dirtyStateOwners.add(owner);
    }

    public Location getSpawn(UUID owner, org.bukkit.World world) {
        if (owner == null || world == null) return null;
        IslandData data = loadIsland(owner);
        if (data == null || data.spawn == null) return null;
        IslandDataRepository.IslandSpawn spawn = data.spawn;
        return new Location(world, spawn.x(), spawn.y(), spawn.z(), spawn.yaw(), spawn.pitch());
    }

    public void setSpawn(UUID owner, Location location) {
        if (owner == null || location == null) return;
        IslandData data = getOrCreateCached(owner);
        data.spawn = new IslandDataRepository.IslandSpawn(
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch());
        dirtySpawnOwners.add(owner);
    }

    public int getWhitelistPerm(UUID owner, UUID user) {
        if (owner == null || user == null) return -1;
        IslandData data = loadIsland(owner);
        if (data == null) return -1;
        ensurePermissionsLoaded(owner);
        return data.whitelist.getOrDefault(user, -1);
    }

    public void setWhitelistPerm(UUID owner, UUID user, int perm) {
        if (owner == null || user == null) return;
        IslandData data = getOrCreateCached(owner);
        ensurePermissionsLoaded(owner);
        data.whitelist.put(user, Math.max(0, perm));
        data.blacklist.remove(user);
        dirtyPermissionOwners.add(owner);
    }

    public void removeWhitelist(UUID owner, UUID user) {
        if (owner == null || user == null) return;
        IslandData data = loadIsland(owner);
        if (data == null) return;
        ensurePermissionsLoaded(owner);
        data.whitelist.remove(user);
        dirtyPermissionOwners.add(owner);
    }

    public boolean isWhitelisted(UUID owner, UUID user) {
        return getWhitelistPerm(owner, user) >= 0;
    }

    public Map<UUID, Integer> getWhitelistAll(UUID owner) {
        IslandData data = loadIsland(owner);
        if (data == null) return Collections.emptyMap();
        ensurePermissionsLoaded(owner);
        return new LinkedHashMap<>(data.whitelist);
    }

    public boolean isBlacklisted(UUID owner, UUID user) {
        if (owner == null || user == null) return false;
        IslandData data = loadIsland(owner);
        if (data == null) return false;
        ensurePermissionsLoaded(owner);
        return data.blacklist.contains(user);
    }

    public void addBlacklist(UUID owner, UUID user) {
        if (owner == null || user == null) return;
        IslandData data = getOrCreateCached(owner);
        ensurePermissionsLoaded(owner);
        data.blacklist.add(user);
        data.whitelist.remove(user);
        dirtyPermissionOwners.add(owner);
    }

    public void removeBlacklist(UUID owner, UUID user) {
        if (owner == null || user == null) return;
        IslandData data = loadIsland(owner);
        if (data == null) return;
        ensurePermissionsLoaded(owner);
        data.blacklist.remove(user);
        dirtyPermissionOwners.add(owner);
    }

    public Set<UUID> getBlacklistAll(UUID owner) {
        IslandData data = loadIsland(owner);
        if (data == null) return Collections.emptySet();
        ensurePermissionsLoaded(owner);
        return new LinkedHashSet<>(data.blacklist);
    }

    public Set<UUID> getWorkerOwners() {
        return repository.getWorkerOwners();
    }

    public YamlConfiguration loadWorker(UUID owner, IslandWorkerManager.WorkerType type) {
        return repository.loadWorker(owner, type);
    }

    public void saveWorker(UUID owner, IslandWorkerManager.WorkerType type, YamlConfiguration cfg) {
        repository.saveWorker(owner, type, cfg);
    }

    private IslandData loadIsland(UUID owner) {
        if (owner == null) return null;
        IslandData cached = islandsByOwner.get(owner);
        if (cached != null) return cached;

        IslandDataRepository.IslandRow row = repository.loadIslandRow(owner);
        return row == null ? null : cacheRow(row);
    }

    private IslandData getOrCreateCached(UUID owner) {
        IslandData data = loadIsland(owner);
        if (data != null) return data;

        repository.ensureDefaults(owner);
        data = new IslandData(owner);
        islandsByOwner.put(owner, data);
        return data;
    }

    private IslandData cacheRow(IslandDataRepository.IslandRow row) {
        if (row == null || row.owner() == null) return null;

        IslandData data = islandsByOwner.computeIfAbsent(row.owner(), IslandData::new);
        if (data.index >= 0) {
            ownerByIndex.remove(data.index, row.owner());
        }
        data.index = row.index();
        data.ownerName = row.ownerName();
        data.visibility = Math.max(0, Math.min(4, row.visibility()));
        data.borderStage = Math.max(1, row.borderStage());
        data.heightStage = Math.max(1, row.heightStage());
        data.spawn = row.spawn();
        if (data.index >= 0) {
            ownerByIndex.put(data.index, row.owner());
            missingIndices.remove(data.index);
        }
        return data;
    }

    private void ensurePermissionsLoaded(UUID owner) {
        IslandData data = islandsByOwner.get(owner);
        if (data == null || data.permissionsLoaded) return;
        data.whitelist.clear();
        data.whitelist.putAll(repository.getWhitelistAll(owner));
        data.blacklist.clear();
        data.blacklist.addAll(repository.getBlacklistAll(owner));
        data.permissionsLoaded = true;
    }

    private void flushDirty(UUID onlyOwner) {
        flushState(onlyOwner);
        flushSpawns(onlyOwner);
        flushPermissions(onlyOwner);
    }

    private void flushState(UUID onlyOwner) {
        Set<UUID> targets = takeDirtySnapshot(dirtyStateOwners, onlyOwner);
        for (UUID owner : targets) {
            IslandData data = islandsByOwner.get(owner);
            if (data == null) continue;
            repository.saveIslandState(owner, data.visibility, data.borderStage, data.heightStage);
        }
    }

    private void flushSpawns(UUID onlyOwner) {
        Set<UUID> targets = takeDirtySnapshot(dirtySpawnOwners, onlyOwner);
        for (UUID owner : targets) {
            IslandData data = islandsByOwner.get(owner);
            repository.setSpawn(owner, data == null ? null : data.spawn);
        }
    }

    private void flushPermissions(UUID onlyOwner) {
        Set<UUID> targets = takeDirtySnapshot(dirtyPermissionOwners, onlyOwner);
        for (UUID owner : targets) {
            IslandData data = islandsByOwner.get(owner);
            if (data == null) continue;
            repository.replacePermissions(owner, new HashMap<>(data.whitelist), new HashSet<>(data.blacklist));
        }
    }

    private Set<UUID> takeDirtySnapshot(Set<UUID> source, UUID onlyOwner) {
        if (onlyOwner != null) {
            if (!source.remove(onlyOwner)) return Collections.emptySet();
            return Set.of(onlyOwner);
        }
        Set<UUID> snapshot = new LinkedHashSet<>(source);
        source.removeAll(snapshot);
        return snapshot;
    }

    private static final class IslandData {
        private final UUID owner;
        private int index = -1;
        private String ownerName;
        private int visibility = 0;
        private int borderStage = 1;
        private int heightStage = 1;
        private IslandDataRepository.IslandSpawn spawn;
        private boolean permissionsLoaded;
        private final Map<UUID, Integer> whitelist = new ConcurrentHashMap<>();
        private final Set<UUID> blacklist = ConcurrentHashMap.newKeySet();

        private IslandData(UUID owner) {
            this.owner = owner;
        }
    }
}
