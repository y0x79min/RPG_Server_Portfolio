package org.y0x79min.rPG_Server.infinite;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

public class InfiniteTowerDataStore {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final RPG_Server plugin;

    public InfiniteTowerDataStore(RPG_Server plugin) {
        this.plugin = plugin;
        createSchema();
        migrateLegacyStorage();
    }

    public synchronized PlayerTowerData load(UUID uuid) {
        try (Connection con = plugin.getDatabaseManager().getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT last_date, today_best, week_perfect, unclaimed_dedicated_resource_amount,
                            unclaimed_money, unclaimed_exp, unclaimed_energy,
                            unclaimed_skill_draw_tickets, unclaimed_pet_draw_tickets,
                            unclaimed_ability_points, pass_purchase_at
                     FROM infinite_tower_players
                     WHERE player_uuid = ?
                     """)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                PlayerTowerData data;
                if (rs.next()) {
                    data = new PlayerTowerData(
                            uuid,
                            rs.getString("last_date"),
                            Math.max(0, rs.getInt("today_best")),
                            Math.max(0, rs.getInt("week_perfect")),
                            Math.max(0, rs.getInt("unclaimed_dedicated_resource_amount")),
                            Math.max(0L, rs.getLong("unclaimed_money")),
                            Math.max(0, rs.getInt("unclaimed_exp")),
                            Math.max(0, rs.getInt("unclaimed_energy")),
                            Math.max(0, rs.getInt("unclaimed_skill_draw_tickets")),
                            Math.max(0, rs.getInt("unclaimed_pet_draw_tickets")),
                            Math.max(0, rs.getInt("unclaimed_ability_points")),
                            Math.max(0L, rs.getLong("pass_purchase_at")));
                } else {
                    data = new PlayerTowerData(uuid, LocalDate.now(KST).toString(), 0, 0, 0,
                            0L, 0, 0, 0, 0, 0, 0L);
                }
                data.applyDailyResetIfNeeded();
                save(data);
                return data;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load infinite tower data.", e);
        }
    }

    public synchronized void save(PlayerTowerData data) {
        if (data == null || data.uuid() == null) {
            return;
        }

        try (Connection con = plugin.getDatabaseManager().getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO infinite_tower_players
                       (player_uuid, last_date, today_best, week_perfect,
                        unclaimed_dedicated_resource_amount, unclaimed_money, unclaimed_exp,
                        unclaimed_energy, unclaimed_skill_draw_tickets, unclaimed_pet_draw_tickets,
                        unclaimed_ability_points, pass_purchase_at)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                       last_date = VALUES(last_date),
                       today_best = VALUES(today_best),
                       week_perfect = VALUES(week_perfect),
                       unclaimed_dedicated_resource_amount = VALUES(unclaimed_dedicated_resource_amount),
                       unclaimed_money = VALUES(unclaimed_money),
                       unclaimed_exp = VALUES(unclaimed_exp),
                       unclaimed_energy = VALUES(unclaimed_energy),
                       unclaimed_skill_draw_tickets = VALUES(unclaimed_skill_draw_tickets),
                       unclaimed_pet_draw_tickets = VALUES(unclaimed_pet_draw_tickets),
                       unclaimed_ability_points = VALUES(unclaimed_ability_points),
                       pass_purchase_at = VALUES(pass_purchase_at)
                     """)) {
            ps.setString(1, data.uuid().toString());
            ps.setString(2, data.lastDate());
            ps.setInt(3, Math.max(0, data.todayBestFloor()));
            ps.setInt(4, Math.max(0, data.weekPerfectFloor()));
            ps.setInt(5, Math.max(0, data.unclaimedDedicatedResourceAmount()));
            ps.setLong(6, Math.max(0L, data.unclaimedMoney()));
            ps.setInt(7, Math.max(0, data.unclaimedExp()));
            ps.setInt(8, Math.max(0, data.unclaimedEnergy()));
            ps.setInt(9, Math.max(0, data.unclaimedSkillDrawTickets()));
            ps.setInt(10, Math.max(0, data.unclaimedPetDrawTickets()));
            ps.setInt(11, Math.max(0, data.unclaimedAbilityPoints()));
            ps.setLong(12, Math.max(0L, data.passPurchaseAt()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save infinite tower data.", e);
        }
    }

    private void createSchema() {
        try (Connection con = plugin.getDatabaseManager().getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS infinite_tower_players (
                      player_uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                      last_date DATE NOT NULL,
                      today_best INT NOT NULL DEFAULT 0,
                      week_perfect INT NOT NULL DEFAULT 0,
                      unclaimed_dedicated_resource_amount INT NOT NULL DEFAULT 0,
                      unclaimed_money BIGINT NOT NULL DEFAULT 0,
                      unclaimed_exp INT NOT NULL DEFAULT 0,
                      unclaimed_energy INT NOT NULL DEFAULT 0,
                      unclaimed_skill_draw_tickets INT NOT NULL DEFAULT 0,
                      unclaimed_pet_draw_tickets INT NOT NULL DEFAULT 0,
                      unclaimed_ability_points INT NOT NULL DEFAULT 0,
                      pass_purchase_at BIGINT NOT NULL DEFAULT 0,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            ensureColumn(st, "week_perfect", "`week_perfect` INT NOT NULL DEFAULT 0");
            ensureColumn(st, "unclaimed_dedicated_resource_amount",
                    "`unclaimed_dedicated_resource_amount` INT NOT NULL DEFAULT 0");
            ensureColumn(st, "updated_at",
                    "`updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create infinite tower DB schema.", e);
        }
    }

    private void migrateLegacyStorage() {
        File file = new File(plugin.getDataFolder(), "infinite_tower.yml");
        if (!file.isFile()) {
            return;
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yml.getConfigurationSection("players");
        if (players == null) {
            return;
        }

        int migrated = 0;
        for (String key : players.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(key);
            } catch (IllegalArgumentException ignored) {
                continue;
            }

            if (exists(uuid)) {
                continue;
            }

            String root = "players." + key;
            String date = yml.getString(root + ".last_date", LocalDate.now(KST).toString());
            int resourceAmount = legacyResourceAmount(yml, root);
            PlayerTowerData data = new PlayerTowerData(
                    uuid,
                    date,
                    yml.getInt(root + ".today_best", 0),
                    0,
                    resourceAmount,
                    yml.getLong(root + ".unclaimed_money", 0L),
                    yml.getInt(root + ".unclaimed_exp", 0),
                    yml.getInt(root + ".unclaimed_energy", 0),
                    yml.getInt(root + ".unclaimed_skill_draw_tickets", 0),
                    yml.getInt(root + ".unclaimed_pet_draw_tickets", 0),
                    yml.getInt(root + ".unclaimed_ability_points", 0),
                    yml.getLong(root + ".pass_purchase_at", 0L));
            save(data);
            migrated++;
        }

        if (migrated > 0) {
            plugin.getLogger().info("Migrated " + migrated + " infinite tower records into MariaDB.");
        }
    }

    private boolean exists(UUID uuid) {
        try (Connection con = plugin.getDatabaseManager().getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT 1 FROM infinite_tower_players WHERE player_uuid = ?
                     """)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to check infinite tower data.", e);
        }
    }

    private int legacyResourceAmount(YamlConfiguration yml, String root) {
        int max = 0;
        int min = Integer.MAX_VALUE;
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int value = Math.max(0, yml.getInt(root + ".unclaimed_dedicated_resources." + res.name(), 0));
            max = Math.max(max, value);
            min = Math.min(min, value);
        }
        if (min != Integer.MAX_VALUE && min != max) {
            plugin.getLogger().warning("infinite_tower.yml has mismatched dedicated resource amounts at " + root
                    + ". Migrating with max amount " + max + ".");
        }
        return max;
    }

    private void ensureColumn(Statement st, String column, String definition) throws SQLException {
        try (ResultSet rs = st.executeQuery("SHOW COLUMNS FROM `infinite_tower_players` LIKE '" + column + "'")) {
            if (rs.next()) {
                return;
            }
        }
        st.executeUpdate("ALTER TABLE `infinite_tower_players` ADD COLUMN " + definition);
    }
}
