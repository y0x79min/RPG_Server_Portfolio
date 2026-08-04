package org.y0x79min.rPG_Server.database;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class PlayerDataRepository {

    private static final List<String> STATE_TEXT_COLUMNS = List.of(
            "bossSouls",
            "biomeSouls",
            "buffs",
            "achievements",
            "achievementProgress",
            "achievementCompletedAt",
            "lifeSkills",
            "gachaSkills",
            "normalSkills",
            "skillShortcuts",
            "petSkills",
            "islandPoints",
            "skillDraw",
            "petDraw",
            "ability",
            "dedicatedEnhanceResources",
            "quest",
            "attendance",
            "treasureEvent",
            "dailyQuest",
            "secondJob",
            "thirdJob",
            "blocks",
            "voteRewards"
    );

    private final DatabaseManager database;
    private final RPG_Server plugin;

    public PlayerDataRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        List<String> statements = new ArrayList<>();
        statements.add("""
                CREATE TABLE IF NOT EXISTS players (
                  uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                  realNick VARCHAR(64) NULL,
                  money BIGINT NOT NULL DEFAULT 0,
                  cash BIGINT NOT NULL DEFAULT 0,
                  cashNick VARCHAR(16) NULL,
                  customNick VARCHAR(64) NULL,
                  level INT NOT NULL DEFAULT 1,
                  exp INT NOT NULL DEFAULT 0,
                  currentHealth DOUBLE NOT NULL DEFAULT -1,
                  currentMana DOUBLE NOT NULL DEFAULT -1,
                  equippedAchievement VARCHAR(128) NULL,
                  petFood INT NOT NULL DEFAULT 0,
                  petSummoned VARCHAR(128) NULL,
                  energyPoints INT NOT NULL DEFAULT 0,
                  skillDrawTickets INT NOT NULL DEFAULT 0,
                  petDrawTickets INT NOT NULL DEFAULT 0,
                  tutorial INT NOT NULL DEFAULT 0,
                  bossSouls LONGTEXT NULL,
                  biomeSouls LONGTEXT NULL,
                  buffs LONGTEXT NULL,
                  achievements LONGTEXT NULL,
                  achievementProgress LONGTEXT NULL,
                  achievementCompletedAt LONGTEXT NULL,
                  lifeSkills LONGTEXT NULL,
                  gachaSkills LONGTEXT NULL,
                  normalSkills LONGTEXT NULL,
                  skillShortcuts LONGTEXT NULL,
                  petSkills LONGTEXT NULL,
                  islandPoints LONGTEXT NULL,
                  skillDraw LONGTEXT NULL,
                  petDraw LONGTEXT NULL,
                  ability LONGTEXT NULL,
                  dedicatedEnhanceResources LONGTEXT NULL,
                  quest LONGTEXT NULL,
                  attendance LONGTEXT NULL,
                  treasureEvent LONGTEXT NULL,
                  dailyQuest LONGTEXT NULL,
                  secondJob LONGTEXT NULL,
                  thirdJob LONGTEXT NULL,
                  blocks LONGTEXT NULL,
                  voteRewards LONGTEXT NULL,
                  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                  UNIQUE KEY uk_players_cashNick (cashNick),
                  KEY idx_players_realNick (realNick),
                  KEY idx_players_customNick (customNick)
                ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                """);

        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            for (String sql : statements) {
                st.executeUpdate(sql);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create player DB schema.", e);
        }
    }

    public void migrateLegacyPlayers() {
        if (countPlayers() > 0) {
            return;
        }

        File dataFolder = plugin.getDataFolder();
        File playerInfoFile = new File(dataFolder, "playerInfo.yml");
        File playersDir = new File(dataFolder, "players");

        YamlConfiguration playerInfo = YamlConfiguration.loadConfiguration(playerInfoFile);
        Set<UUID> uuids = new LinkedHashSet<>();

        if (playerInfo.isConfigurationSection("players")) {
            for (String key : playerInfo.getConfigurationSection("players").getKeys(false)) {
                parseUuid(key).ifPresent(uuids::add);
            }
        }

        File[] playerFiles = playersDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (playerFiles != null) {
            for (File file : playerFiles) {
                String name = file.getName();
                parseUuid(name.substring(0, name.length() - 4)).ifPresent(uuids::add);
            }
        }

        if (uuids.isEmpty()) {
            return;
        }

        int migrated = 0;
        for (UUID uuid : uuids) {
            ensurePlayerRow(uuid);

            String base = "players." + uuid;
            if (playerInfo.isConfigurationSection(base)) {
                String realNick = playerInfo.getString(base + ".realNickname", null);
                String customNick = playerInfo.getString(base + ".customNickname", null);
                long money = playerInfo.getLong(base + ".money", 0L);
                long cash = playerInfo.getLong(base + ".cash", 0L);
                String cashNick = playerInfo.getString(base + ".cashNick", null);
                savePlayerInfo(new PlayerInfo(uuid, realNick, customNick, money, cash,
                        0, 0, 0, 0, "", 0, 0, false, cashNick));
            }

            File stateFile = new File(playersDir, uuid + ".yml");
            if (stateFile.isFile()) {
                saveStateConfig(uuid, YamlConfiguration.loadConfiguration(stateFile));
            }
            migrated++;
        }

        plugin.getLogger().info("Migrated " + migrated + " legacy player YAML records into MariaDB.");
    }

    public boolean hasPlayer(UUID uuid) {
        if (uuid == null) return false;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT 1 FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to check player row.", e);
        }
    }

    public void ensurePlayerRow(UUID uuid) {
        if (uuid == null) return;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO players (uuid, level, exp, currentHealth, currentMana)
                     VALUES (?, 1, 0, -1, -1)
                     ON DUPLICATE KEY UPDATE uuid = VALUES(uuid)
                     """)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure player row.", e);
        }
    }

    public void ensureDefaults(UUID uuid, String realNick, String cashNick) {
        if (uuid == null) return;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO players (uuid, realNick, money, cash, cashNick, customNick, level, exp, currentHealth, currentMana)
                     VALUES (?, ?, 0, 0, ?, NULL, 1, 0, -1, -1)
                     ON DUPLICATE KEY UPDATE
                       realNick = VALUES(realNick),
                       money = money,
                       cash = cash,
                       cashNick = COALESCE(NULLIF(cashNick, ''), VALUES(cashNick)),
                       customNick = customNick
                     """)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, realNick);
            ps.setString(3, cashNick);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to ensure player defaults.", e);
        }
    }

    public Optional<YamlConfiguration> loadStateConfig(UUID uuid) {
        if (uuid == null) return Optional.empty();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }

                YamlConfiguration cfg = new YamlConfiguration();
                cfg.set("level", rs.getInt("level"));
                cfg.set("exp", rs.getInt("exp"));
                cfg.set("currentHealth", rs.getDouble("currentHealth"));
                cfg.set("currentMana", rs.getDouble("currentMana"));
                cfg.set("equippedAchievement", rs.getString("equippedAchievement"));
                cfg.set("petFood", rs.getInt("petFood"));
                cfg.set("petSummoned", rs.getString("petSummoned"));
                cfg.set("energyPoints", rs.getInt("energyPoints"));
                cfg.set("skillDrawTickets", rs.getInt("skillDrawTickets"));
                cfg.set("petDrawTickets", rs.getInt("petDrawTickets"));
                cfg.set("tutorial", rs.getInt("tutorial"));

                for (String column : STATE_TEXT_COLUMNS) {
                    applyFragment(cfg, column, rs.getString(column));
                }
                return Optional.of(cfg);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load player state.", e);
        }
    }

    public void saveStateConfig(UUID uuid, YamlConfiguration cfg) {
        if (uuid == null || cfg == null) return;
        ensurePlayerRow(uuid);

        StringBuilder sql = new StringBuilder("""
                UPDATE players SET
                  level = ?,
                  exp = ?,
                  currentHealth = ?,
                  currentMana = ?,
                  equippedAchievement = ?,
                  petFood = ?,
                  petSummoned = ?,
                  energyPoints = ?,
                  skillDrawTickets = ?,
                  petDrawTickets = ?,
                  tutorial = ?
                """);
        for (String column : STATE_TEXT_COLUMNS) {
            sql.append(", `").append(column).append("` = ?");
        }
        sql.append(" WHERE uuid = ?");

        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setInt(i++, cfg.getInt("level", 1));
            ps.setInt(i++, cfg.getInt("exp", 0));
            ps.setDouble(i++, cfg.getDouble("currentHealth", -1));
            ps.setDouble(i++, cfg.getDouble("currentMana", -1));
            ps.setString(i++, blankToNull(cfg.getString("equippedAchievement", null)));
            ps.setInt(i++, cfg.getInt("petFood", 0));
            ps.setString(i++, blankToNull(cfg.getString("petSummoned", "")));
            ps.setInt(i++, cfg.getInt("energyPoints", 0));
            ps.setInt(i++, cfg.getInt("skillDrawTickets", 0));
            ps.setInt(i++, cfg.getInt("petDrawTickets", 0));
            ps.setInt(i++, cfg.getInt("tutorial", 0));
            for (String column : STATE_TEXT_COLUMNS) {
                ps.setString(i++, fragment(cfg, column));
            }
            ps.setString(i, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save player state.", e);
        }
    }

    public PlayerInfo loadPlayerInfo(UUID uuid) {
        if (uuid == null) return null;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT realNick, customNick, money, cash, cashNick
                     FROM players
                     WHERE uuid = ?
                     """)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new PlayerInfo(
                        uuid,
                        rs.getString("realNick"),
                        rs.getString("customNick"),
                        Math.max(0L, rs.getLong("money")),
                        Math.max(0L, rs.getLong("cash")),
                        0, 0, 0, 0, "", 0, 0, false,
                        rs.getString("cashNick")
                );
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load player info.", e);
        }
    }

    public void savePlayerInfo(PlayerInfo info) {
        if (info == null || info.getUuid() == null) return;
        ensurePlayerRow(info.getUuid());
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     UPDATE players
                     SET realNick = ?, money = ?, cash = ?, customNick = ?, cashNick = ?
                     WHERE uuid = ?
                     """)) {
            ps.setString(1, blankToNull(info.getRealNickname()));
            ps.setLong(2, Math.max(0L, info.getMoney()));
            ps.setLong(3, Math.max(0L, info.getCash()));
            ps.setString(4, blankToNull(info.getCustomNickname()));
            ps.setString(5, blankToNull(normalizeCashNick(info.getCashNick())));
            ps.setString(6, info.getUuid().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save player info.", e);
        }
    }

    public Set<UUID> getAllUuids() {
        Set<UUID> out = new HashSet<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT uuid FROM players");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                parseUuid(rs.getString("uuid")).ifPresent(out::add);
            }
            return out;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list player UUIDs.", e);
        }
    }

    public UUID findUuidByCashNick(String cashNick) {
        String target = normalizeCashNick(cashNick);
        if (target.isBlank()) return null;
        return findUuidByColumn("cashNick", target, true);
    }

    public UUID findUuidByCustomNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) return null;
        return findUuidByColumn("customNick", nickname.trim(), false);
    }

    public UUID findUuidByRealNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) return null;
        return findUuidByColumn("realNick", nickname.trim(), false);
    }

    public boolean isCashNickTaken(String cashNick, UUID excludeUuid) {
        UUID found = findUuidByCashNick(cashNick);
        return found != null && !found.equals(excludeUuid);
    }

    public boolean isCustomNicknameTaken(String nickname, UUID excludeUuid) {
        UUID found = findUuidByCustomNickname(nickname);
        return found != null && !found.equals(excludeUuid);
    }

    public void setMoney(UUID uuid, long money) {
        updateLong(uuid, "money", money);
    }

    public long getMoney(UUID uuid) {
        return getLong(uuid, "money");
    }

    public void setCash(UUID uuid, long cash) {
        updateLong(uuid, "cash", cash);
    }

    public long getCash(UUID uuid) {
        return getLong(uuid, "cash");
    }

    public void setCashNick(UUID uuid, String cashNick) {
        updateString(uuid, "cashNick", normalizeCashNick(cashNick));
    }

    public String getCashNick(UUID uuid) {
        return getString(uuid, "cashNick");
    }

    public void setCustomNickname(UUID uuid, String customNick) {
        updateString(uuid, "customNick", blankToNull(customNick));
    }

    public String getCustomNickname(UUID uuid) {
        return getString(uuid, "customNick");
    }

    public String getRealNickname(UUID uuid) {
        return getString(uuid, "realNick");
    }

    private int countPlayers() {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM players");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to count player rows.", e);
        }
    }

    private UUID findUuidByColumn(String column, String value, boolean exactCase) {
        String sql = exactCase
                ? "SELECT uuid FROM players WHERE `" + column + "` = ? LIMIT 1"
                : "SELECT uuid FROM players WHERE LOWER(`" + column + "`) = LOWER(?) LIMIT 1";
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return parseUuid(rs.getString("uuid")).orElse(null);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to find player by " + column + ".", e);
        }
    }

    private void updateLong(UUID uuid, String column, long value) {
        if (uuid == null) return;
        ensurePlayerRow(uuid);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE players SET `" + column + "` = ? WHERE uuid = ?")) {
            ps.setLong(1, Math.max(0L, value));
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update " + column + ".", e);
        }
    }

    private long getLong(UUID uuid, String column) {
        if (uuid == null) return 0L;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT `" + column + "` FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0L, rs.getLong(1)) : 0L;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read " + column + ".", e);
        }
    }

    private void updateString(UUID uuid, String column, String value) {
        if (uuid == null) return;
        ensurePlayerRow(uuid);
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE players SET `" + column + "` = ? WHERE uuid = ?")) {
            ps.setString(1, blankToNull(value));
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update " + column + ".", e);
        }
    }

    private String getString(UUID uuid, String column) {
        if (uuid == null) return null;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT `" + column + "` FROM players WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to read " + column + ".", e);
        }
    }

    private String fragment(YamlConfiguration cfg, String key) {
        if (cfg == null || !cfg.isSet(key)) {
            return null;
        }
        YamlConfiguration out = new YamlConfiguration();
        out.set(key, cfg.get(key));
        return out.saveToString();
    }

    private void applyFragment(YamlConfiguration target, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        YamlConfiguration one = new YamlConfiguration();
        try {
            one.loadFromString(value);
            if (one.isSet(key)) {
                target.set(key, one.get(key));
            }
        } catch (InvalidConfigurationException e) {
            plugin.getLogger().warning("Invalid YAML fragment in players." + key + ": " + e.getMessage());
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

    private String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeCashNick(String cashNick) {
        if (cashNick == null) return "";
        return cashNick.trim().toUpperCase(Locale.ROOT);
    }
}
