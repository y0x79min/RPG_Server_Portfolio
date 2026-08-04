package org.y0x79min.rPG_Server.database;

import org.y0x79min.rPG_Server.RPG_Server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ReferralRepository {

    private final DatabaseManager database;
    @SuppressWarnings("unused")
    private final RPG_Server plugin;

    public ReferralRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS promotional_referrals (
                      referrer_uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                      promoter_uuid VARCHAR(36) NOT NULL,
                      beginner_bonus_paid TINYINT NOT NULL DEFAULT 0,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      KEY idx_promotional_referrals_promoter (promoter_uuid),
                      KEY idx_promotional_referrals_bonus (referrer_uuid, beginner_bonus_paid)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create promotional referral DB schema.", e);
        }
    }

    public Optional<ReferralRecord> findByReferrer(UUID referrerUuid) {
        if (referrerUuid == null) {
            return Optional.empty();
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT referrer_uuid, promoter_uuid, beginner_bonus_paid
                     FROM promotional_referrals
                     WHERE referrer_uuid = ?
                     """)) {
            ps.setString(1, referrerUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(readRecord(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load promotional referral.", e);
        }
    }

    public List<ReferralRecord> findByPromoter(UUID promoterUuid) {
        List<ReferralRecord> out = new ArrayList<>();
        if (promoterUuid == null) {
            return out;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT referrer_uuid, promoter_uuid, beginner_bonus_paid
                     FROM promotional_referrals
                     WHERE promoter_uuid = ?
                     ORDER BY created_at ASC
                     """)) {
            ps.setString(1, promoterUuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(readRecord(rs));
                }
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load promoter referral list.", e);
        }
    }

    public boolean createReferral(UUID referrerUuid, UUID promoterUuid, boolean beginnerBonusPaid) {
        if (referrerUuid == null || promoterUuid == null || referrerUuid.equals(promoterUuid)) {
            return false;
        }

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT IGNORE INTO promotional_referrals
                       (referrer_uuid, promoter_uuid, beginner_bonus_paid)
                     VALUES (?, ?, ?)
                     """)) {
            ps.setString(1, referrerUuid.toString());
            ps.setString(2, promoterUuid.toString());
            ps.setInt(3, beginnerBonusPaid ? 1 : 0);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create promotional referral.", e);
        }
    }

    public Optional<UUID> markBeginnerBonusPaid(UUID referrerUuid) {
        if (referrerUuid == null) {
            return Optional.empty();
        }

        try (Connection con = database.getConnection()) {
            con.setAutoCommit(false);
            UUID promoterUuid = null;
            try (PreparedStatement ps = con.prepareStatement("""
                    SELECT promoter_uuid
                    FROM promotional_referrals
                    WHERE referrer_uuid = ? AND beginner_bonus_paid = 0
                    FOR UPDATE
                    """)) {
                ps.setString(1, referrerUuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        promoterUuid = UUID.fromString(rs.getString("promoter_uuid"));
                    }
                }
            }

            if (promoterUuid == null) {
                con.rollback();
                return Optional.empty();
            }

            try (PreparedStatement ps = con.prepareStatement("""
                    UPDATE promotional_referrals
                    SET beginner_bonus_paid = 1
                    WHERE referrer_uuid = ? AND beginner_bonus_paid = 0
                    """)) {
                ps.setString(1, referrerUuid.toString());
                ps.executeUpdate();
            }

            con.commit();
            return Optional.of(promoterUuid);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to mark promotional referral beginner bonus.", e);
        }
    }

    private ReferralRecord readRecord(ResultSet rs) throws SQLException {
        return new ReferralRecord(
                UUID.fromString(rs.getString("referrer_uuid")),
                UUID.fromString(rs.getString("promoter_uuid")),
                rs.getInt("beginner_bonus_paid") != 0);
    }

    public record ReferralRecord(UUID referrerUuid, UUID promoterUuid, boolean beginnerBonusPaid) {
    }
}
