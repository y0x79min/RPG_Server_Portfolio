package org.y0x79min.rPG_Server.database;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.island.IslandWorkerManager;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class IslandDataRepository {

    private final DatabaseManager database;
    private final RPG_Server plugin;

    public IslandDataRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS islands (
                      owner_uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                      island_index INT NULL UNIQUE,
                      owner_name VARCHAR(64) NULL,
                      visibility TINYINT NOT NULL DEFAULT 0,
                      border_stage INT NOT NULL DEFAULT 1,
                      height_stage INT NOT NULL DEFAULT 1,
                      spawn_x DOUBLE NULL,
                      spawn_y DOUBLE NULL,
                      spawn_z DOUBLE NULL,
                      spawn_yaw FLOAT NULL,
                      spawn_pitch FLOAT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      KEY idx_islands_index (island_index)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS island_permissions (
                      owner_uuid VARCHAR(36) NOT NULL,
                      user_uuid VARCHAR(36) NOT NULL,
                      list_type VARCHAR(16) NOT NULL,
                      perm INT NOT NULL DEFAULT 0,
                      PRIMARY KEY (owner_uuid, user_uuid, list_type),
                      KEY idx_island_permissions_user (user_uuid)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS island_workers (
                      owner_uuid VARCHAR(36) NOT NULL,
                      worker_type VARCHAR(16) NOT NULL,
                      purchased BOOLEAN NOT NULL DEFAULT FALSE,
                      summoned BOOLEAN NOT NULL DEFAULT FALSE,
                      harvest_speed_level INT NOT NULL DEFAULT 1,
                      harvest_speed_exp INT NOT NULL DEFAULT 0,
                      storage_size_level INT NOT NULL DEFAULT 1,
                      storage_size_exp INT NOT NULL DEFAULT 0,
                      care_level INT NOT NULL DEFAULT 1,
                      care_exp INT NOT NULL DEFAULT 0,
                      efficiency_level INT NOT NULL DEFAULT 1,
                      efficiency_exp INT NOT NULL DEFAULT 0,
                      saplings LONGTEXT NULL,
                      growing_crops LONGTEXT NULL,
                      grown_trees LONGTEXT NULL,
                      grown_crops LONGTEXT NULL,
                      storage_items LONGTEXT NULL,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (owner_uuid, worker_type)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create island DB schema.", e);
        }
    }

    public void migrateLegacyIslands() {
        if (countIslands() > 0) {
            return;
        }

        File file = new File(plugin.getDataFolder(), "islands.yml");
        if (!file.isFile()) {
            return;
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection islands = yml.getConfigurationSection("islands");
        if (islands == null) {
            return;
        }

        int migrated = 0;
        for (String key : islands.getKeys(false)) {
            UUID owner = parseUuid(key).orElse(null);
            if (owner == null) continue;

            String root = "islands." + owner;
            if (!yml.isSet(root + ".index")) continue;

            ensureDefaults(owner);
            setIndex(owner, yml.getInt(root + ".index", -1), yml.getString(root + ".owner_name", null));
            setVisibility(owner, yml.getInt(root + ".visibility", 0));
            setBorderStage(owner, yml.getInt(root + ".border_stage", 1));
            setBuildHeightStage(owner, yml.getInt(root + ".height_stage",
                    yml.getInt(root + ".build_height_stage", 1)));

            ConfigurationSection whitelist = yml.getConfigurationSection(root + ".whitelist");
            if (whitelist != null) {
                for (String rawUser : whitelist.getKeys(false)) {
                    UUID user = parseUuid(rawUser).orElse(null);
                    if (user != null) setWhitelistPerm(owner, user, whitelist.getInt(rawUser, 0));
                }
            }

            ConfigurationSection blacklist = yml.getConfigurationSection(root + ".blacklist");
            if (blacklist != null) {
                for (String rawUser : blacklist.getKeys(false)) {
                    UUID user = parseUuid(rawUser).orElse(null);
                    if (user != null && blacklist.getBoolean(rawUser, false)) addBlacklist(owner, user);
                }
            }

            migrateWorker(yml, owner, IslandWorkerManager.WorkerType.LUMBERJACK);
            migrateWorker(yml, owner, IslandWorkerManager.WorkerType.FARMER);
            migrated++;
        }

        plugin.getLogger().info("Migrated " + migrated + " legacy islands into MariaDB.");
    }

    public int getCreatedCount() {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COALESCE(MAX(island_index) + 1, 0) FROM islands");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Math.max(0, rs.getInt(1)) : 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read island count.", e);
        }
    }

    public void ensureDefaults(UUID owner) {
        if (owner == null) return;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO islands (owner_uuid, visibility, border_stage, height_stage)
                     VALUES (?, 0, 1, 1)
                     ON DUPLICATE KEY UPDATE owner_uuid = VALUES(owner_uuid)
                     """)) {
            ps.setString(1, owner.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure island defaults.", e);
        }
    }

    public boolean hasIsland(UUID owner) {
        if (owner == null) return false;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT island_index FROM islands WHERE owner_uuid = ?")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getObject(1) != null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to check island.", e);
        }
    }

    public Set<UUID> getAllOwners() {
        Set<UUID> out = new LinkedHashSet<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT owner_uuid FROM islands WHERE island_index IS NOT NULL");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) parseUuid(rs.getString(1)).ifPresent(out::add);
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list island owners.", e);
        }
    }

    public IslandRow loadIslandRow(UUID owner) {
        if (owner == null) return null;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT owner_uuid, island_index, owner_name, visibility, border_stage, height_stage,
                            spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch
                     FROM islands
                     WHERE owner_uuid = ?
                     """)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readIslandRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load island row.", e);
        }
    }

    public IslandRow loadIslandRowByIndex(int index) {
        if (index < 0) return null;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT owner_uuid, island_index, owner_name, visibility, border_stage, height_stage,
                            spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch
                     FROM islands
                     WHERE island_index = ?
                     """)) {
            ps.setInt(1, index);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readIslandRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load island row by index.", e);
        }
    }

    public Map<UUID, IslandRow> loadIslandRows(Collection<UUID> owners) {
        List<UUID> ownerList = distinctUuidList(owners);
        if (ownerList.isEmpty()) return Collections.emptyMap();

        String placeholders = String.join(",", Collections.nCopies(ownerList.size(), "?"));
        String sql = """
                SELECT owner_uuid, island_index, owner_name, visibility, border_stage, height_stage,
                       spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch
                FROM islands
                WHERE owner_uuid IN (%s)
                """.formatted(placeholders);

        Map<UUID, IslandRow> out = new LinkedHashMap<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < ownerList.size(); i++) {
                ps.setString(i + 1, ownerList.get(i).toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    IslandRow row = readIslandRow(rs);
                    if (row != null) out.put(row.owner(), row);
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load island rows.", e);
        }
    }

    public Set<UUID> getBuildPermissionOwnersForUser(UUID user) {
        if (user == null) return Collections.emptySet();
        Set<UUID> out = new LinkedHashSet<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT owner_uuid FROM island_permissions
                     WHERE user_uuid = ? AND list_type = 'WHITELIST' AND (perm & 3) <> 0
                     """)) {
            ps.setString(1, user.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) parseUuid(rs.getString(1)).ifPresent(out::add);
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load related island owners.", e);
        }
    }

    public Set<UUID> getBuildPermissionOwnersForUsers(Collection<UUID> users) {
        List<UUID> userList = distinctUuidList(users);
        if (userList.isEmpty()) return Collections.emptySet();

        String placeholders = String.join(",", Collections.nCopies(userList.size(), "?"));
        String sql = """
                SELECT DISTINCT owner_uuid FROM island_permissions
                WHERE user_uuid IN (%s) AND list_type = 'WHITELIST' AND (perm & 3) <> 0
                """.formatted(placeholders);

        Set<UUID> out = new LinkedHashSet<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < userList.size(); i++) {
                ps.setString(i + 1, userList.get(i).toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) parseUuid(rs.getString(1)).ifPresent(out::add);
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load related island owners.", e);
        }
    }

    public int getIndex(UUID owner) {
        Integer v = getInt(owner, "island_index");
        return v == null ? -1 : v;
    }

    public void setIndex(UUID owner, int index, String ownerName) {
        if (owner == null) return;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     UPDATE islands SET island_index = ?, owner_name = COALESCE(?, owner_name)
                     WHERE owner_uuid = ?
                     """)) {
            ps.setInt(1, index);
            ps.setString(2, blankToNull(ownerName));
            ps.setString(3, owner.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to set island index.", e);
        }
    }

    public UUID getOwnerByIndex(int index) {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT owner_uuid FROM islands WHERE island_index = ?")) {
            ps.setInt(1, index);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? parseUuid(rs.getString(1)).orElse(null) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read island owner by index.", e);
        }
    }

    public int allocateIndexIfAbsent(UUID owner, String ownerName) {
        if (owner == null) return -1;
        ensureDefaults(owner);

        int current = getIndex(owner);
        if (current >= 0) return current;

        try (Connection con = database.getConnection()) {
            con.setAutoCommit(false);
            try {
                int next;
                try (PreparedStatement lock = con.prepareStatement(
                        "SELECT COALESCE(MAX(island_index) + 1, 0) FROM islands");
                     ResultSet rs = lock.executeQuery()) {
                    next = rs.next() ? Math.max(0, rs.getInt(1)) : 0;
                }
                try (PreparedStatement ps = con.prepareStatement("""
                        UPDATE islands SET island_index = ?, owner_name = COALESCE(?, owner_name)
                        WHERE owner_uuid = ? AND island_index IS NULL
                        """)) {
                    ps.setInt(1, next);
                    ps.setString(2, blankToNull(ownerName));
                    ps.setString(3, owner.toString());
                    ps.executeUpdate();
                }
                con.commit();
                return getIndex(owner);
            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to allocate island index.", e);
        }
    }

    public int getVisibility(UUID owner) {
        return valueOrDefault(getInt(owner, "visibility"), 0);
    }

    public void setVisibility(UUID owner, int mode) {
        updateInt(owner, "visibility", Math.max(0, Math.min(4, mode)));
    }

    public int getBorderStage(UUID owner) {
        return Math.max(1, valueOrDefault(getInt(owner, "border_stage"), 1));
    }

    public void setBorderStage(UUID owner, int stage) {
        updateInt(owner, "border_stage", Math.max(1, stage));
    }

    public int getBuildHeightStage(UUID owner) {
        return Math.max(1, valueOrDefault(getInt(owner, "height_stage"), 1));
    }

    public void setBuildHeightStage(UUID owner, int stage) {
        updateInt(owner, "height_stage", Math.max(1, stage));
    }

    public void saveIslandState(UUID owner, int visibility, int borderStage, int heightStage) {
        if (owner == null) return;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     UPDATE islands
                     SET visibility = ?, border_stage = ?, height_stage = ?
                     WHERE owner_uuid = ?
                     """)) {
            ps.setInt(1, Math.max(0, Math.min(4, visibility)));
            ps.setInt(2, Math.max(1, borderStage));
            ps.setInt(3, Math.max(1, heightStage));
            ps.setString(4, owner.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save island state.", e);
        }
    }

    public IslandSpawn getSpawn(UUID owner) {
        if (owner == null) return null;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT spawn_x, spawn_y, spawn_z, spawn_yaw, spawn_pitch
                     FROM islands
                     WHERE owner_uuid = ?
                     """)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Double x = getNullableDouble(rs, "spawn_x");
                Double y = getNullableDouble(rs, "spawn_y");
                Double z = getNullableDouble(rs, "spawn_z");
                Float yaw = getNullableFloat(rs, "spawn_yaw");
                Float pitch = getNullableFloat(rs, "spawn_pitch");
                if (x == null || y == null || z == null) return null;
                return new IslandSpawn(x, y, z, yaw == null ? 180f : yaw, pitch == null ? 0f : pitch);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read island spawn.", e);
        }
    }

    public void setSpawn(UUID owner, IslandSpawn spawn) {
        if (owner == null) return;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     UPDATE islands
                     SET spawn_x = ?, spawn_y = ?, spawn_z = ?, spawn_yaw = ?, spawn_pitch = ?
                     WHERE owner_uuid = ?
                     """)) {
            if (spawn == null) {
                ps.setNull(1, java.sql.Types.DOUBLE);
                ps.setNull(2, java.sql.Types.DOUBLE);
                ps.setNull(3, java.sql.Types.DOUBLE);
                ps.setNull(4, java.sql.Types.FLOAT);
                ps.setNull(5, java.sql.Types.FLOAT);
            } else {
                ps.setDouble(1, spawn.x());
                ps.setDouble(2, spawn.y());
                ps.setDouble(3, spawn.z());
                ps.setFloat(4, spawn.yaw());
                ps.setFloat(5, spawn.pitch());
            }
            ps.setString(6, owner.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update island spawn.", e);
        }
    }

    public int getWhitelistPerm(UUID owner, UUID user) {
        Integer value = getPermission(owner, user, "WHITELIST");
        return value == null ? -1 : value;
    }

    public void setWhitelistPerm(UUID owner, UUID user, int perm) {
        setPermission(owner, user, "WHITELIST", Math.max(0, perm));
    }

    public void removeWhitelist(UUID owner, UUID user) {
        removePermission(owner, user, "WHITELIST");
    }

    public boolean isWhitelisted(UUID owner, UUID user) {
        return getWhitelistPerm(owner, user) >= 0;
    }

    public Map<UUID, Integer> getWhitelistAll(UUID owner) {
        if (owner == null) return Collections.emptyMap();
        Map<UUID, Integer> out = new LinkedHashMap<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT user_uuid, perm FROM island_permissions
                     WHERE owner_uuid = ? AND list_type = 'WHITELIST'
                     ORDER BY user_uuid
                     """)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID user = parseUuid(rs.getString(1)).orElse(null);
                    if (user != null) out.put(user, rs.getInt(2));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read whitelist.", e);
        }
    }

    public boolean isBlacklisted(UUID owner, UUID user) {
        return getPermission(owner, user, "BLACKLIST") != null;
    }

    public void addBlacklist(UUID owner, UUID user) {
        setPermission(owner, user, "BLACKLIST", 0);
    }

    public void removeBlacklist(UUID owner, UUID user) {
        removePermission(owner, user, "BLACKLIST");
    }

    public Set<UUID> getBlacklistAll(UUID owner) {
        if (owner == null) return Collections.emptySet();
        Set<UUID> out = new LinkedHashSet<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT user_uuid FROM island_permissions
                     WHERE owner_uuid = ? AND list_type = 'BLACKLIST'
                     ORDER BY user_uuid
                     """)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) parseUuid(rs.getString(1)).ifPresent(out::add);
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read blacklist.", e);
        }
    }

    public void replacePermissions(UUID owner, Map<UUID, Integer> whitelist, Set<UUID> blacklist) {
        if (owner == null) return;
        ensureDefaults(owner);

        try (Connection con = database.getConnection()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement del = con.prepareStatement("""
                        DELETE FROM island_permissions
                        WHERE owner_uuid = ? AND list_type IN ('WHITELIST', 'BLACKLIST')
                        """)) {
                    del.setString(1, owner.toString());
                    del.executeUpdate();
                }

                try (PreparedStatement ins = con.prepareStatement("""
                        INSERT INTO island_permissions (owner_uuid, user_uuid, list_type, perm)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    if (whitelist != null) {
                        for (Map.Entry<UUID, Integer> entry : whitelist.entrySet()) {
                            if (entry.getKey() == null) continue;
                            ins.setString(1, owner.toString());
                            ins.setString(2, entry.getKey().toString());
                            ins.setString(3, "WHITELIST");
                            ins.setInt(4, Math.max(0, entry.getValue() == null ? 0 : entry.getValue()));
                            ins.addBatch();
                        }
                    }
                    if (blacklist != null) {
                        for (UUID user : blacklist) {
                            if (user == null) continue;
                            ins.setString(1, owner.toString());
                            ins.setString(2, user.toString());
                            ins.setString(3, "BLACKLIST");
                            ins.setInt(4, 0);
                            ins.addBatch();
                        }
                    }
                    ins.executeBatch();
                }
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to replace island permissions.", e);
        }
    }

    public Set<UUID> getWorkerOwners() {
        Set<UUID> out = new LinkedHashSet<>(getAllOwners());
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT DISTINCT owner_uuid FROM island_workers");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) parseUuid(rs.getString(1)).ifPresent(out::add);
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list island worker owners.", e);
        }
    }

    public YamlConfiguration loadWorker(UUID owner, IslandWorkerManager.WorkerType type) {
        YamlConfiguration cfg = new YamlConfiguration();
        if (owner == null || type == null) return cfg;

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM island_workers WHERE owner_uuid = ? AND worker_type = ?")) {
            ps.setString(1, owner.toString());
            ps.setString(2, type.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return cfg;

                cfg.set("purchased", rs.getBoolean("purchased"));
                cfg.set("summoned", rs.getBoolean("summoned"));
                cfg.set("stats.harvestSpeed.level", rs.getInt("harvest_speed_level"));
                cfg.set("stats.harvestSpeed.exp", rs.getInt("harvest_speed_exp"));
                cfg.set("stats.storageSize.level", rs.getInt("storage_size_level"));
                cfg.set("stats.storageSize.exp", rs.getInt("storage_size_exp"));
                cfg.set("stats.care.level", rs.getInt("care_level"));
                cfg.set("stats.care.exp", rs.getInt("care_exp"));
                cfg.set("stats.efficiency.level", rs.getInt("efficiency_level"));
                cfg.set("stats.efficiency.exp", rs.getInt("efficiency_exp"));
                applyFragment(cfg, "saplings", rs.getString("saplings"));
                applyFragment(cfg, "growingCrops", rs.getString("growing_crops"));
                applyFragment(cfg, "grownTrees", rs.getString("grown_trees"));
                applyFragment(cfg, "grownCrops", rs.getString("grown_crops"));
                applyFragment(cfg, "storageItems", rs.getString("storage_items"));
                return cfg;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load island worker.", e);
        }
    }

    public void saveWorker(UUID owner, IslandWorkerManager.WorkerType type, YamlConfiguration cfg) {
        if (owner == null || type == null || cfg == null) return;
        ensureDefaults(owner);

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO island_workers (
                       owner_uuid, worker_type, purchased, summoned,
                       harvest_speed_level, harvest_speed_exp,
                       storage_size_level, storage_size_exp,
                       care_level, care_exp,
                       efficiency_level, efficiency_exp,
                       saplings, growing_crops, grown_trees, grown_crops, storage_items
                     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                       purchased = VALUES(purchased),
                       summoned = VALUES(summoned),
                       harvest_speed_level = VALUES(harvest_speed_level),
                       harvest_speed_exp = VALUES(harvest_speed_exp),
                       storage_size_level = VALUES(storage_size_level),
                       storage_size_exp = VALUES(storage_size_exp),
                       care_level = VALUES(care_level),
                       care_exp = VALUES(care_exp),
                       efficiency_level = VALUES(efficiency_level),
                       efficiency_exp = VALUES(efficiency_exp),
                       saplings = VALUES(saplings),
                       growing_crops = VALUES(growing_crops),
                       grown_trees = VALUES(grown_trees),
                       grown_crops = VALUES(grown_crops),
                       storage_items = VALUES(storage_items)
                     """)) {
            int i = 1;
            ps.setString(i++, owner.toString());
            ps.setString(i++, type.name());
            ps.setBoolean(i++, cfg.getBoolean("purchased", false));
            ps.setBoolean(i++, cfg.getBoolean("summoned", false));
            ps.setInt(i++, cfg.getInt("stats.harvestSpeed.level", 1));
            ps.setInt(i++, cfg.getInt("stats.harvestSpeed.exp", 0));
            ps.setInt(i++, cfg.getInt("stats.storageSize.level", 1));
            ps.setInt(i++, cfg.getInt("stats.storageSize.exp", 0));
            ps.setInt(i++, cfg.getInt("stats.care.level", 1));
            ps.setInt(i++, cfg.getInt("stats.care.exp", 0));
            ps.setInt(i++, cfg.getInt("stats.efficiency.level", 1));
            ps.setInt(i++, cfg.getInt("stats.efficiency.exp", 0));
            ps.setString(i++, fragment(cfg, "saplings"));
            ps.setString(i++, fragment(cfg, "growingCrops"));
            ps.setString(i++, fragment(cfg, "grownTrees"));
            ps.setString(i++, fragment(cfg, "grownCrops"));
            ps.setString(i, fragment(cfg, "storageItems"));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save island worker.", e);
        }
    }

    private void migrateWorker(YamlConfiguration yml, UUID owner, IslandWorkerManager.WorkerType type) {
        String root = "islands." + owner + ".workers." + type.name().toLowerCase();
        if (!yml.isConfigurationSection(root)) return;

        YamlConfiguration cfg = new YamlConfiguration();
        ConfigurationSection section = yml.getConfigurationSection(root);
        for (String key : section.getKeys(false)) {
            cfg.set(key, section.get(key));
        }
        saveWorker(owner, type, cfg);
    }

    private Integer getInt(UUID owner, String column) {
        if (owner == null) return null;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT `" + column + "` FROM islands WHERE owner_uuid = ?")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                int value = rs.getInt(1);
                return rs.wasNull() ? null : value;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read island " + column + ".", e);
        }
    }

    private IslandRow readIslandRow(ResultSet rs) throws SQLException {
        UUID owner = parseUuid(rs.getString("owner_uuid")).orElse(null);
        if (owner == null) return null;

        int index = rs.getInt("island_index");
        if (rs.wasNull()) index = -1;

        Double x = getNullableDouble(rs, "spawn_x");
        Double y = getNullableDouble(rs, "spawn_y");
        Double z = getNullableDouble(rs, "spawn_z");
        Float yaw = getNullableFloat(rs, "spawn_yaw");
        Float pitch = getNullableFloat(rs, "spawn_pitch");
        IslandSpawn spawn = x == null || y == null || z == null
                ? null
                : new IslandSpawn(x, y, z, yaw == null ? 180f : yaw, pitch == null ? 0f : pitch);

        return new IslandRow(
                owner,
                index,
                rs.getString("owner_name"),
                rs.getInt("visibility"),
                rs.getInt("border_stage"),
                rs.getInt("height_stage"),
                spawn);
    }

    private Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }

    private Float getNullableFloat(ResultSet rs, String column) throws SQLException {
        float value = rs.getFloat(column);
        return rs.wasNull() ? null : value;
    }

    private void updateInt(UUID owner, String column, int value) {
        if (owner == null) return;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE islands SET `" + column + "` = ? WHERE owner_uuid = ?")) {
            ps.setInt(1, value);
            ps.setString(2, owner.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update island " + column + ".", e);
        }
    }

    private Integer getPermission(UUID owner, UUID user, String listType) {
        if (owner == null || user == null) return null;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT perm FROM island_permissions
                     WHERE owner_uuid = ? AND user_uuid = ? AND list_type = ?
                     """)) {
            ps.setString(1, owner.toString());
            ps.setString(2, user.toString());
            ps.setString(3, listType);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read island permission.", e);
        }
    }

    private void setPermission(UUID owner, UUID user, String listType, int perm) {
        if (owner == null || user == null) return;
        ensureDefaults(owner);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO island_permissions (owner_uuid, user_uuid, list_type, perm)
                     VALUES (?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE perm = VALUES(perm)
                     """)) {
            ps.setString(1, owner.toString());
            ps.setString(2, user.toString());
            ps.setString(3, listType);
            ps.setInt(4, perm);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save island permission.", e);
        }
    }

    private void removePermission(UUID owner, UUID user, String listType) {
        if (owner == null || user == null) return;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     DELETE FROM island_permissions
                     WHERE owner_uuid = ? AND user_uuid = ? AND list_type = ?
                     """)) {
            ps.setString(1, owner.toString());
            ps.setString(2, user.toString());
            ps.setString(3, listType);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to remove island permission.", e);
        }
    }

    private int countIslands() {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM islands WHERE island_index IS NOT NULL");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to count islands.", e);
        }
    }

    private String fragment(YamlConfiguration cfg, String key) {
        if (cfg == null || !cfg.isSet(key)) return null;
        YamlConfiguration out = new YamlConfiguration();
        out.set(key, cfg.get(key));
        return out.saveToString();
    }

    private void applyFragment(YamlConfiguration target, String key, String value) {
        if (value == null || value.isBlank()) return;
        YamlConfiguration one = new YamlConfiguration();
        try {
            one.loadFromString(value);
            if (one.isSet(key)) target.set(key, one.get(key));
        } catch (InvalidConfigurationException e) {
            plugin.getLogger().warning("Invalid island worker fragment " + key + ": " + e.getMessage());
        }
    }

    private Optional<UUID> parseUuid(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    private List<UUID> distinctUuidList(Collection<UUID> values) {
        if (values == null || values.isEmpty()) return Collections.emptyList();
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private int valueOrDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record IslandSpawn(double x, double y, double z, float yaw, float pitch) {
    }

    public record IslandRow(
            UUID owner,
            int index,
            String ownerName,
            int visibility,
            int borderStage,
            int heightStage,
            IslandSpawn spawn) {
    }
}
