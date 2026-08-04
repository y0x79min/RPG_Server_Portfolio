package org.y0x79min.rPG_Server.database;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.structure.Structure;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.boss.BossRegionType;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class FieldBossFinderRepository {

    private final DatabaseManager database;
    private final RPG_Server plugin;

    public FieldBossFinderRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS field_boss_saved_regions (
                      player_uuid VARCHAR(36) NOT NULL,
                      boss_region_type VARCHAR(64) NOT NULL,
                      structure_key VARCHAR(128) NOT NULL,
                      world_name VARCHAR(128) NOT NULL,
                      x INT NOT NULL,
                      y INT NOT NULL,
                      z INT NOT NULL,
                      region_level INT NOT NULL DEFAULT 1,
                      region_name VARCHAR(64) NOT NULL,
                      boss_name VARCHAR(64) NOT NULL,
                      saved_at BIGINT NOT NULL,
                      active TINYINT NOT NULL DEFAULT 1,
                      invalidated_at BIGINT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (player_uuid, boss_region_type, world_name, x, y, z),
                      KEY idx_field_boss_saved_lookup (player_uuid, boss_region_type, world_name, active),
                      KEY idx_field_boss_saved_world (world_name, active)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS field_boss_scan_passes (
                      player_uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                      pass_until BIGINT NOT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create field boss finder DB schema.", e);
        }
    }

    public void migrateLegacyStorage() {
        int migratedRegions = migrateLegacySavedRegions();
        int migratedPasses = migrateLegacyScanPasses();
        if (migratedRegions > 0 || migratedPasses > 0) {
            plugin.getLogger().info("Migrated " + migratedRegions + " field boss saved regions and "
                    + migratedPasses + " scan passes into MariaDB.");
        }
    }

    public SaveResult saveRegion(RegionSave save) {
        if (save == null || save.playerUuid() == null || save.type() == null
                || save.structureKey() == null || save.worldName() == null || save.worldName().isBlank()) {
            return SaveResult.FAILED;
        }

        try (Connection con = database.getConnection()) {
            con.setAutoCommit(false);
            boolean existingActive = false;
            try (PreparedStatement ps = con.prepareStatement("""
                    SELECT active
                    FROM field_boss_saved_regions
                    WHERE player_uuid = ? AND boss_region_type = ? AND world_name = ? AND x = ? AND y = ? AND z = ?
                    FOR UPDATE
                    """)) {
                bindRegionKey(ps, save);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        existingActive = rs.getInt("active") != 0;
                    }
                }
            }

            try (PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO field_boss_saved_regions
                      (player_uuid, boss_region_type, structure_key, world_name, x, y, z,
                       region_level, region_name, boss_name, saved_at, active, invalidated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, NULL)
                    ON DUPLICATE KEY UPDATE
                      structure_key = VALUES(structure_key),
                      region_level = VALUES(region_level),
                      region_name = VALUES(region_name),
                      boss_name = VALUES(boss_name),
                      saved_at = VALUES(saved_at),
                      active = 1,
                      invalidated_at = NULL
                    """)) {
                ps.setString(1, save.playerUuid().toString());
                ps.setString(2, save.type().name());
                ps.setString(3, save.structureKey());
                ps.setString(4, save.worldName());
                ps.setInt(5, save.x());
                ps.setInt(6, save.y());
                ps.setInt(7, save.z());
                ps.setInt(8, Math.max(1, save.regionLevel()));
                ps.setString(9, save.regionName());
                ps.setString(10, save.bossName());
                ps.setLong(11, save.savedAt());
                ps.executeUpdate();
            }

            con.commit();
            return existingActive ? SaveResult.EXISTING : SaveResult.ADDED;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save field boss region.", e);
        }
    }

    public List<SavedRegion> loadRegions(UUID playerUuid, BossRegionType type, String worldName) {
        List<SavedRegion> out = new ArrayList<>();
        if (playerUuid == null || type == null || worldName == null || worldName.isBlank()) {
            return out;
        }

        try (Connection con = database.getConnection()) {
            deletePlayerOldMiningWorldRegions(con, playerUuid, worldName);

            try (PreparedStatement ps = con.prepareStatement("""
                     SELECT region_level, region_name, boss_name, world_name, x, y, z
                     FROM field_boss_saved_regions
                     WHERE player_uuid = ? AND boss_region_type = ? AND world_name = ? AND active = 1
                     ORDER BY region_level ASC, x ASC, z ASC
                     """)) {
                ps.setString(1, playerUuid.toString());
                ps.setString(2, type.name());
                ps.setString(3, worldName);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new SavedRegion(
                                Math.max(1, rs.getInt("region_level")),
                                rs.getString("region_name"),
                                rs.getString("boss_name"),
                                rs.getString("world_name"),
                                rs.getInt("x"),
                                rs.getInt("y"),
                                rs.getInt("z")));
                    }
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load field boss saved regions.", e);
        }
    }

    public long getPassUntil(UUID playerUuid) {
        if (playerUuid == null) {
            return 0L;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT pass_until
                     FROM field_boss_scan_passes
                     WHERE player_uuid = ?
                     """)) {
            ps.setString(1, playerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0L, rs.getLong("pass_until")) : 0L;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load field boss scan pass.", e);
        }
    }

    public void setPassUntil(UUID playerUuid, long passUntil) {
        if (playerUuid == null) {
            return;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO field_boss_scan_passes (player_uuid, pass_until)
                     VALUES (?, ?)
                     ON DUPLICATE KEY UPDATE pass_until = VALUES(pass_until)
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setLong(2, Math.max(0L, passUntil));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save field boss scan pass.", e);
        }
    }

    public int deleteWorld(String worldName) {
        if (worldName == null || worldName.isBlank()) {
            return 0;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     DELETE FROM field_boss_saved_regions
                     WHERE world_name = ?
                     """)) {
            ps.setString(1, worldName);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete field boss saved regions.", e);
        }
    }

    private void deletePlayerOldMiningWorldRegions(Connection con, UUID playerUuid, String currentWorldName)
            throws SQLException {
        String prefix = miningWorldPrefix(currentWorldName);
        if (prefix == null) {
            return;
        }

        try (PreparedStatement ps = con.prepareStatement("""
                DELETE FROM field_boss_saved_regions
                WHERE player_uuid = ? AND world_name LIKE ? AND world_name <> ?
                """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, prefix + "%");
            ps.setString(3, currentWorldName);
            ps.executeUpdate();
        }
    }

    private String miningWorldPrefix(String worldName) {
        if (worldName == null) {
            return null;
        }
        if (worldName.startsWith("Mining_over_")) {
            return "Mining_over_";
        }
        if (worldName.startsWith("Mining_over2_")) {
            return "Mining_over2_";
        }
        if (worldName.startsWith("Mining_over3_")) {
            return "Mining_over3_";
        }
        if (worldName.startsWith("Mining_nether_")) {
            return "Mining_nether_";
        }
        return null;
    }

    private int migrateLegacySavedRegions() {
        File saveFolder = new File(plugin.getDataFolder(), "보스리전세이브");
        File[] files = saveFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null || files.length == 0) {
            return 0;
        }

        int migrated = 0;
        for (File file : files) {
            String name = file.getName();
            UUID playerUuid;
            try {
                playerUuid = UUID.fromString(name.substring(0, name.length() - 4));
            } catch (IllegalArgumentException ex) {
                continue;
            }

            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection root = yml.getConfigurationSection("saved-regions");
            if (root == null) {
                continue;
            }

            for (String key : root.getKeys(false)) {
                String path = "saved-regions." + key;
                try {
                    BossRegionType type = BossRegionType.valueOf(yml.getString(path + ".boss-region-type", ""));
                    String structureKey = yml.getString(path + ".structure-key", "minecraft:mineshaft");
                    String worldName = yml.getString(path + ".world", "");
                    if (worldName.isBlank()) {
                        continue;
                    }
                    RegionSave save = new RegionSave(
                            playerUuid,
                            type,
                            structureKey,
                            worldName,
                            yml.getInt(path + ".x"),
                            yml.getInt(path + ".y"),
                            yml.getInt(path + ".z"),
                            Math.max(1, yml.getInt(path + ".region-level", 1)),
                            yml.getString(path + ".region-name", type.getDisplayNameKo()),
                            yml.getString(path + ".boss-name", type.getBossTitleKo()),
                            Math.max(0L, yml.getLong(path + ".saved-at", System.currentTimeMillis())));
                    if (insertLegacyRegionIfAbsent(save)) {
                        migrated++;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return migrated;
    }

    private int migrateLegacyScanPasses() {
        File passFile = new File(plugin.getDataFolder(), "field_boss_scan_pass.yml");
        if (!passFile.isFile()) {
            return 0;
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(passFile);
        ConfigurationSection root = yml.getConfigurationSection("players");
        if (root == null) {
            return 0;
        }

        int migrated = 0;
        for (String key : root.getKeys(false)) {
            try {
                UUID playerUuid = UUID.fromString(key);
                long passUntil = yml.getLong("players." + key + ".pass-until", 0L);
                if (passUntil > 0 && mergeLegacyPassUntil(playerUuid, passUntil)) {
                    migrated++;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return migrated;
    }

    /** 레거시 좌표는 현재 DB에 같은 키가 없을 때만 가져온다. */
    private boolean insertLegacyRegionIfAbsent(RegionSave save) {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT IGNORE INTO field_boss_saved_regions
                       (player_uuid, boss_region_type, structure_key, world_name, x, y, z,
                        region_level, region_name, boss_name, saved_at, active, invalidated_at)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, NULL)
                     """)) {
            ps.setString(1, save.playerUuid().toString());
            ps.setString(2, save.type().name());
            ps.setString(3, save.structureKey());
            ps.setString(4, save.worldName());
            ps.setInt(5, save.x());
            ps.setInt(6, save.y());
            ps.setInt(7, save.z());
            ps.setInt(8, Math.max(1, save.regionLevel()));
            ps.setString(9, save.regionName());
            ps.setString(10, save.bossName());
            ps.setLong(11, save.savedAt());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to migrate legacy field boss region.", e);
        }
    }

    /** 레거시 패스가 현재 DB 값보다 더 늦게 만료될 때만 병합한다. */
    private boolean mergeLegacyPassUntil(UUID playerUuid, long passUntil) {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO field_boss_scan_passes (player_uuid, pass_until)
                     VALUES (?, ?)
                     ON DUPLICATE KEY UPDATE
                       pass_until = GREATEST(pass_until, VALUES(pass_until))
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setLong(2, Math.max(0L, passUntil));
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to migrate legacy field boss scan pass.", e);
        }
    }

    private void bindRegionKey(PreparedStatement ps, RegionSave save) throws SQLException {
        ps.setString(1, save.playerUuid().toString());
        ps.setString(2, save.type().name());
        ps.setString(3, save.worldName());
        ps.setInt(4, save.x());
        ps.setInt(5, save.y());
        ps.setInt(6, save.z());
    }

    public enum SaveResult {
        ADDED,
        EXISTING,
        FAILED
    }

    public record RegionSave(
            UUID playerUuid,
            BossRegionType type,
            String structureKey,
            String worldName,
            int x,
            int y,
            int z,
            int regionLevel,
            String regionName,
            String bossName,
            long savedAt) {

        public static RegionSave of(UUID playerUuid, BossRegionType type, Structure structure, String worldName,
                                    int x, int y, int z, int regionLevel) {
            return new RegionSave(
                    playerUuid,
                    type,
                    structure.getKey().asString(),
                    worldName,
                    x,
                    y,
                    z,
                    Math.max(1, regionLevel),
                    type.getDisplayNameKo(),
                    type.getBossTitleKo(),
                    System.currentTimeMillis());
        }
    }

    public record SavedRegion(
            int regionLevel,
            String regionName,
            String bossName,
            String worldName,
            int x,
            int y,
            int z) {
    }
}
