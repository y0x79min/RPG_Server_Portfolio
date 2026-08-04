package org.y0x79min.rPG_Server.database;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.y0x79min.rPG_Server.RPG_Server;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BossChallengeClearRepository {

    private final DatabaseManager database;
    private final RPG_Server plugin;

    public BossChallengeClearRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS boss_challenge_clears (
                      player_uuid VARCHAR(36) NOT NULL,
                      boss_id VARCHAR(64) NOT NULL,
                      last_clear_at BIGINT NOT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (player_uuid, boss_id),
                      KEY idx_boss_challenge_boss (boss_id),
                      KEY idx_boss_challenge_last_clear (last_clear_at)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS boss_challenge_meta (
                      meta_key VARCHAR(64) NOT NULL PRIMARY KEY,
                      meta_value VARCHAR(255) NOT NULL,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            ensureColumn(st, "boss_challenge_clears", "updated_at",
                    "`updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create boss challenge clear DB schema.", e);
        }
    }

    public Map<String, Long> loadPlayerClears(UUID playerUuid) {
        if (playerUuid == null) {
            return Map.of();
        }

        Map<String, Long> result = new HashMap<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT boss_id, last_clear_at
                     FROM boss_challenge_clears
                     WHERE player_uuid = ?
                     """)) {
            ps.setString(1, playerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long lastClearAt = rs.getLong("last_clear_at");
                    if (lastClearAt > 0L) {
                        result.put(rs.getString("boss_id"), lastClearAt);
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load boss challenge clears.", e);
        }
        return result;
    }

    public Long getLastClear(UUID playerUuid, String bossId) {
        if (playerUuid == null || bossId == null || bossId.isBlank()) {
            return null;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT last_clear_at
                     FROM boss_challenge_clears
                     WHERE player_uuid = ? AND boss_id = ?
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, bossId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                long lastClearAt = rs.getLong(1);
                return lastClearAt > 0L ? lastClearAt : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load boss challenge clear.", e);
        }
    }

    public void markClear(UUID playerUuid, String bossId, long epochMillis) {
        if (playerUuid == null || bossId == null || bossId.isBlank() || epochMillis <= 0L) {
            return;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO boss_challenge_clears (player_uuid, boss_id, last_clear_at)
                     VALUES (?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                       last_clear_at = VALUES(last_clear_at)
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, bossId);
            ps.setLong(3, epochMillis);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to record boss challenge clear.", e);
        }
    }

    public void deleteBossClears(Iterable<String> bossIds) {
        if (bossIds == null) {
            return;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     DELETE FROM boss_challenge_clears
                     WHERE boss_id = ?
                     """)) {
            for (String bossId : bossIds) {
                if (bossId == null || bossId.isBlank()) {
                    continue;
                }
                ps.setString(1, bossId);
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to clear boss challenge records.", e);
        }
    }

    public String getMeta(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT meta_value
                     FROM boss_challenge_meta
                     WHERE meta_key = ?
                     """)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "";
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load boss challenge meta.", e);
        }
    }

    public void setMeta(String key, String value) {
        if (key == null || key.isBlank()) {
            return;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO boss_challenge_meta (meta_key, meta_value)
                     VALUES (?, ?)
                     ON DUPLICATE KEY UPDATE
                       meta_value = VALUES(meta_value)
                     """)) {
            ps.setString(1, key);
            ps.setString(2, value == null ? "" : value);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save boss challenge meta.", e);
        }
    }

    public void migrateLegacyStorage() {
        File file = new File(plugin.getDataFolder(), "boss_clear.yml");
        if (!file.isFile()) {
            return;
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        int migrated = 0;
        ConfigurationSection players = yml.getConfigurationSection("players");
        if (players != null) {
            for (String uuidRaw : players.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(uuidRaw);
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                ConfigurationSection playerSec = players.getConfigurationSection(uuidRaw);
                if (playerSec == null) {
                    continue;
                }
                for (String bossId : playerSec.getKeys(false)) {
                    long lastClear = playerSec.getLong(bossId + ".last_clear", 0L);
                    if (lastClear <= 0L || getLastClear(uuid, bossId) != null) {
                        continue;
                    }
                    markClear(uuid, bossId, lastClear);
                    migrated++;
                }
            }
        }

        String weeklyResetKey = yml.getString("meta.last_weekly_reset_key", "");
        if (weeklyResetKey != null && !weeklyResetKey.isBlank() && getMeta("last_weekly_reset_key").isBlank()) {
            setMeta("last_weekly_reset_key", weeklyResetKey);
        }

        if (migrated > 0) {
            plugin.getLogger().info("Migrated " + migrated + " boss challenge clear records into MariaDB.");
        }
    }

    private void ensureColumn(Statement st, String table, String column, String definition) throws SQLException {
        try (ResultSet rs = st.executeQuery("SHOW COLUMNS FROM `" + table + "` LIKE '" + column + "'")) {
            if (rs.next()) {
                return;
            }
        }
        st.executeUpdate("ALTER TABLE `" + table + "` ADD COLUMN " + definition);
    }
}
