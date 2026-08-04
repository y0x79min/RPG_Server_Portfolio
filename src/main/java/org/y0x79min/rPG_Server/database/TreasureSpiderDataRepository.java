package org.y0x79min.rPG_Server.database;

import org.y0x79min.rPG_Server.RPG_Server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class TreasureSpiderDataRepository {

    private final DatabaseManager database;

    public TreasureSpiderDataRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasure_spider_daily_claims (
                      player_uuid VARCHAR(36) NOT NULL,
                      chest_group VARCHAR(64) NOT NULL,
                      claim_date DATE NOT NULL,
                      claim_count INT NOT NULL DEFAULT 1,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (player_uuid, chest_group, claim_date),
                      KEY idx_treasure_spider_claim_date (claim_date)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            ensureColumn(st, "claim_count", "`claim_count` INT NOT NULL DEFAULT 1");
            ensureColumn(st, "updated_at", "`updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create treasure spider DB schema.", e);
        }
    }

    public boolean tryClaimToday(UUID playerUuid, String chestGroup, String dateText, int limit) {
        if (playerUuid == null || chestGroup == null || chestGroup.isBlank() || dateText == null || dateText.isBlank()) {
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
                    SELECT claim_count
                    FROM treasure_spider_daily_claims
                    WHERE player_uuid = ? AND chest_group = ? AND claim_date = ?
                    FOR UPDATE
                    """)) {
                ps.setString(1, playerUuid.toString());
                ps.setString(2, chestGroup);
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

            if (!exists) {
                try (PreparedStatement ps = con.prepareStatement("""
                        INSERT INTO treasure_spider_daily_claims (player_uuid, chest_group, claim_date, claim_count)
                        VALUES (?, ?, ?, 1)
                        """)) {
                    ps.setString(1, playerUuid.toString());
                    ps.setString(2, chestGroup);
                    ps.setString(3, dateText);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = con.prepareStatement("""
                        UPDATE treasure_spider_daily_claims
                        SET claim_count = claim_count + 1
                        WHERE player_uuid = ? AND chest_group = ? AND claim_date = ?
                        """)) {
                    ps.setString(1, playerUuid.toString());
                    ps.setString(2, chestGroup);
                    ps.setString(3, dateText);
                    ps.executeUpdate();
                }
            }
            con.commit();
            return true;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to claim treasure spider daily limit.", e);
        }
    }

    public Map<String, Integer> getClaimCounts(UUID playerUuid, String dateText) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (playerUuid == null || dateText == null || dateText.isBlank()) {
            return out;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT chest_group, claim_count
                     FROM treasure_spider_daily_claims
                     WHERE player_uuid = ? AND claim_date = ?
                     """)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, dateText);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.put(rs.getString("chest_group"), Math.max(0, rs.getInt("claim_count")));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load treasure spider daily claims.", e);
        }
    }

    private void ensureColumn(Statement st, String column, String definition) throws SQLException {
        try (ResultSet rs = st.executeQuery("SHOW COLUMNS FROM `treasure_spider_daily_claims` LIKE '" + column + "'")) {
            if (rs.next()) {
                return;
            }
        }
        st.executeUpdate("ALTER TABLE `treasure_spider_daily_claims` ADD COLUMN " + definition);
    }
}
