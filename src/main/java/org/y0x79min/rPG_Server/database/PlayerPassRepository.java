package org.y0x79min.rPG_Server.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

public final class PlayerPassRepository {

    private final DatabaseManager database;

    public PlayerPassRepository(DatabaseManager database) {
        this.database = database;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS player_passes (
                      uuid VARCHAR(36) NOT NULL,
                      pass_id VARCHAR(64) NOT NULL,
                      purchased_at BIGINT NOT NULL,
                      expires_at BIGINT NOT NULL,
                      PRIMARY KEY (uuid, pass_id),
                      KEY idx_player_passes_expire (expires_at)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create player pass schema.", e);
        }
    }

    public long loadExpiresAt(UUID uuid, String passId) {
        if (uuid == null || passId == null || passId.isBlank())
            return 0L;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT expires_at FROM player_passes WHERE uuid = ? AND pass_id = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, passId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0L, rs.getLong(1)) : 0L;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load player pass.", e);
        }
    }

    public void save(UUID uuid, String passId, long purchasedAt, long expiresAt) {
        if (uuid == null || passId == null || passId.isBlank())
            throw new IllegalArgumentException("uuid/passId is required");
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO player_passes (uuid, pass_id, purchased_at, expires_at)
                     VALUES (?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                       purchased_at = VALUES(purchased_at),
                       expires_at = VALUES(expires_at)
                     """)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, passId);
            ps.setLong(3, purchasedAt);
            ps.setLong(4, expiresAt);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save player pass.", e);
        }
    }
}
