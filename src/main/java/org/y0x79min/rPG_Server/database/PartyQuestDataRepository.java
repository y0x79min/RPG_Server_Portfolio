package org.y0x79min.rPG_Server.database;

import org.y0x79min.rPG_Server.RPG_Server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

public final class PartyQuestDataRepository {

    private final DatabaseManager database;

    public PartyQuestDataRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS party_quest_daily_clears (
                      player_uuid VARCHAR(36) NOT NULL,
                      quest_id VARCHAR(64) NOT NULL,
                      clear_date DATE NOT NULL,
                      clear_count INT NOT NULL DEFAULT 0,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (player_uuid, quest_id, clear_date),
                      KEY idx_party_quest_daily_date (clear_date),
                      KEY idx_party_quest_daily_quest (quest_id)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            ensureColumn(st, "clear_count", "`clear_count` INT NOT NULL DEFAULT 0");
            ensureColumn(st, "updated_at", "`updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create party quest DB schema.", e);
        }
    }

    public int getClearCount(UUID playerUuid, String questId, String dateText) {
        if (playerUuid == null || questId == null || questId.isBlank() || dateText == null || dateText.isBlank()) {
            return 0;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT clear_count
                     FROM party_quest_daily_clears
                     WHERE player_uuid = ? AND quest_id = ? AND clear_date = ?
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, questId);
            ps.setString(3, dateText);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0, rs.getInt(1)) : 0;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load party quest daily clear count.", e);
        }
    }

    public boolean tryAddClear(UUID playerUuid, String questId, String dateText, int limit) {
        if (playerUuid == null || questId == null || questId.isBlank() || dateText == null || dateText.isBlank()) {
            return false;
        }
        if (limit <= 0) {
            return false;
        }

        try (Connection con = database.getConnection()) {
            con.setAutoCommit(false);
            int current;
            boolean exists;
            try (PreparedStatement ps = con.prepareStatement("""
                    SELECT clear_count
                    FROM party_quest_daily_clears
                    WHERE player_uuid = ? AND quest_id = ? AND clear_date = ?
                    FOR UPDATE
                    """)) {
                ps.setString(1, playerUuid.toString());
                ps.setString(2, questId);
                ps.setString(3, dateText);
                try (ResultSet rs = ps.executeQuery()) {
                    exists = rs.next();
                    current = exists ? Math.max(0, rs.getInt(1)) : 0;
                }
            }

            if (current >= limit) {
                con.rollback();
                return false;
            }

            if (exists) {
                try (PreparedStatement ps = con.prepareStatement("""
                        UPDATE party_quest_daily_clears
                        SET clear_count = clear_count + 1
                        WHERE player_uuid = ? AND quest_id = ? AND clear_date = ?
                        """)) {
                    ps.setString(1, playerUuid.toString());
                    ps.setString(2, questId);
                    ps.setString(3, dateText);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = con.prepareStatement("""
                        INSERT INTO party_quest_daily_clears (player_uuid, quest_id, clear_date, clear_count)
                        VALUES (?, ?, ?, 1)
                        """)) {
                    ps.setString(1, playerUuid.toString());
                    ps.setString(2, questId);
                    ps.setString(3, dateText);
                    ps.executeUpdate();
                }
            }

            con.commit();
            return true;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to record party quest daily clear.", e);
        }
    }

    private void ensureColumn(Statement st, String column, String definition) throws SQLException {
        try (ResultSet rs = st.executeQuery("SHOW COLUMNS FROM `party_quest_daily_clears` LIKE '" + column + "'")) {
            if (rs.next()) {
                return;
            }
        }
        st.executeUpdate("ALTER TABLE `party_quest_daily_clears` ADD COLUMN " + definition);
    }
}
