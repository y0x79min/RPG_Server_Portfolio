package org.y0x79min.rPG_Server.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.y0x79min.rPG_Server.RPG_Server;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

public final class DatabaseManager {

    private static final String HOST = "<DB_HOST>";
    private static final int PORT = 3306;
    private static final String DRIVER_CLASS = "org.mariadb.jdbc.Driver";
    private static final String MARIADB_QUIT_PACKET_CLASS = "org.mariadb.jdbc.message.client.QuitPacket";
    private static final String PREFIX = "§f[§a달숲 서버§f] ";
    private static final String MIGRATION_LEGACY_PLAYERS = "legacy_players_yaml_v1";
    private static final String MIGRATION_LEGACY_ISLANDS = "legacy_islands_yaml_v1";
    private static final String MIGRATION_LEGACY_FIELD_BOSS = "legacy_field_boss_yaml_v1";
    private static final String MIGRATION_LEGACY_BOSS_CHALLENGE = "legacy_boss_challenge_yaml_v1";

    private final RPG_Server plugin;
    private HikariDataSource dataSource;
    private PlayerDataRepository players;
    private IslandDataRepository islands;
    private TreasureSpiderDataRepository treasureSpiders;
    private PartyQuestDataRepository partyQuests;
    private FieldBossFinderRepository fieldBossFinder;
    private SlotMachineRepository slotMachines;
    private ReferralRepository referrals;
    private BossChallengeClearRepository bossChallengeClears;
    private PlayerPassRepository playerPasses;
    private SulfurTrainingCubeRepository sulfurTrainingCubes;

    public DatabaseManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void initialize() {
        DatabaseProfile profile = profileForServerPort(Bukkit.getPort());

        sendInfo("§eMariaDB 연결 시도 §7| §fDB: §b" + profile.database()
                + " §7| §fMC포트: §b" + Bukkit.getPort()
                + " §7| §fDB포트: §b" + PORT);

        try {
            Class.forName(DRIVER_CLASS, true, plugin.getClass().getClassLoader());
            Class.forName(MARIADB_QUIT_PACKET_CLASS, true, plugin.getClass().getClassLoader());

            HikariConfig config = new HikariConfig();
            config.setDriverClassName(DRIVER_CLASS);
            config.setJdbcUrl("jdbc:mariadb://" + HOST + ":" + PORT + "/" + profile.database()
                    + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Seoul");
            config.setUsername(profile.user());
            config.setPassword(profile.password());
            config.setPoolName("RPGServer-" + profile.database());
            config.setMaximumPoolSize(10);
            config.setMinimumIdle(2);
            config.setConnectionTimeout(10000L);
            config.setValidationTimeout(3000L);
            config.setLeakDetectionThreshold(30000L);

            dataSource = new HikariDataSource(config);
            players = new PlayerDataRepository(this, plugin);
            islands = new IslandDataRepository(this, plugin);
            treasureSpiders = new TreasureSpiderDataRepository(this, plugin);
            partyQuests = new PartyQuestDataRepository(this, plugin);
            fieldBossFinder = new FieldBossFinderRepository(this, plugin);
            slotMachines = new SlotMachineRepository(this, plugin);
            referrals = new ReferralRepository(this, plugin);
            bossChallengeClears = new BossChallengeClearRepository(this, plugin);
            playerPasses = new PlayerPassRepository(this);
            sulfurTrainingCubes = new SulfurTrainingCubeRepository(this);

            createDataMigrationSchema();
            prepareLegacyDataMigration(MIGRATION_LEGACY_PLAYERS, "players");
            prepareLegacyDataMigration(MIGRATION_LEGACY_ISLANDS, "islands");
            prepareLegacyDataMigration(MIGRATION_LEGACY_FIELD_BOSS, "field_boss_scan_passes");
            prepareLegacyDataMigration(MIGRATION_LEGACY_BOSS_CHALLENGE, "boss_challenge_clears");

            players.createSchema();
            islands.createSchema();
            treasureSpiders.createSchema();
            partyQuests.createSchema();
            fieldBossFinder.createSchema();
            slotMachines.createSchema();
            referrals.createSchema();
            bossChallengeClears.createSchema();
            playerPasses.createSchema();
            sulfurTrainingCubes.createSchema();
            runLegacyDataMigration(MIGRATION_LEGACY_PLAYERS, players::migrateLegacyPlayers);
            runLegacyDataMigration(MIGRATION_LEGACY_ISLANDS, islands::migrateLegacyIslands);
            runLegacyDataMigration(MIGRATION_LEGACY_FIELD_BOSS, fieldBossFinder::migrateLegacyStorage);
            runLegacyDataMigration(MIGRATION_LEGACY_BOSS_CHALLENGE, bossChallengeClears::migrateLegacyStorage);

            sendInfo("§aMariaDB 연결 활성화 완료 §7| §f사용 DB: §b" + profile.database());
        } catch (ClassNotFoundException e) {
            sendError("§cMariaDB JDBC 드라이버를 찾지 못했습니다. §7(클래스: " + DRIVER_CLASS + ")");
            throw new RuntimeException("MariaDB JDBC driver is missing.", e);
        } catch (RuntimeException e) {
            sendError("§cMariaDB 연결/마이그레이션 실패 §7| §fDB: §b" + profile.database()
                    + " §7| §f사유: §c" + rootMessage(e));
            shutdown();
            throw e;
        }
    }

    public Connection getConnection() throws SQLException {
        if (dataSource == null) {
            throw new SQLException("Database is not initialized.");
        }
        return dataSource.getConnection();
    }

    private void createDataMigrationSchema() {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS rpg_data_migrations (
                      migration_key VARCHAR(128) NOT NULL PRIMARY KEY,
                      status VARCHAR(16) NOT NULL,
                      started_at BIGINT NULL,
                      completed_at BIGINT NULL,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create data migration schema.", e);
        }
    }

    /**
     * 대상 테이블이 이 버전 배포 전에 이미 있었다면 레거시 이전이 끝난 서버로 본다.
     * 신규 DB에서만 PENDING을 기록해 스키마 생성 후 YML을 한 번 가져온다.
     */
    private void prepareLegacyDataMigration(String migrationKey, String targetTable) {
        try (Connection con = getConnection()) {
            if (migrationStatus(con, migrationKey) != null) {
                return;
            }

            boolean existingInstallation = tableExists(con, targetTable);
            String status = existingInstallation ? "COMPLETE" : "PENDING";
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO rpg_data_migrations
                      (migration_key, status, started_at, completed_at)
                    VALUES (?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE migration_key = VALUES(migration_key)
                    """)) {
                ps.setString(1, migrationKey);
                ps.setString(2, status);
                if (existingInstallation) {
                    ps.setNull(3, java.sql.Types.BIGINT);
                    ps.setLong(4, now);
                } else {
                    ps.setLong(3, now);
                    ps.setNull(4, java.sql.Types.BIGINT);
                }
                ps.executeUpdate();
            }

            if (existingInstallation) {
                plugin.getLogger().info("Legacy data migration already completed: " + migrationKey);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to prepare data migration: " + migrationKey, e);
        }
    }

    private void runLegacyDataMigration(String migrationKey, Runnable migration) {
        String status;
        try (Connection con = getConnection()) {
            status = migrationStatus(con, migrationKey);
            if ("COMPLETE".equals(status)) {
                return;
            }
            try (PreparedStatement ps = con.prepareStatement("""
                    UPDATE rpg_data_migrations
                    SET status = 'RUNNING', started_at = ?, completed_at = NULL
                    WHERE migration_key = ?
                    """)) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setString(2, migrationKey);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to start data migration: " + migrationKey, e);
        }

        migration.run();

        try (Connection con = getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     UPDATE rpg_data_migrations
                     SET status = 'COMPLETE', completed_at = ?
                     WHERE migration_key = ?
                     """)) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, migrationKey);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to complete data migration: " + migrationKey, e);
        }
    }

    private String migrationStatus(Connection con, String migrationKey) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("""
                SELECT status FROM rpg_data_migrations WHERE migration_key = ?
                """)) {
            ps.setString(1, migrationKey);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("status") : null;
            }
        }
    }

    private boolean tableExists(Connection con, String tableName) throws SQLException {
        try (java.sql.ResultSet rs = con.getMetaData().getTables(con.getCatalog(), null, tableName, new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    public PlayerDataRepository players() {
        return players;
    }

    public IslandDataRepository islands() {
        return islands;
    }

    public TreasureSpiderDataRepository treasureSpiders() {
        return treasureSpiders;
    }

    public PartyQuestDataRepository partyQuests() {
        return partyQuests;
    }

    public FieldBossFinderRepository fieldBossFinder() {
        return fieldBossFinder;
    }

    public SlotMachineRepository slotMachines() {
        return slotMachines;
    }

    public ReferralRepository referrals() {
        return referrals;
    }

    public BossChallengeClearRepository bossChallengeClears() {
        return bossChallengeClears;
    }

    public PlayerPassRepository playerPasses() {
        return playerPasses;
    }

    public SulfurTrainingCubeRepository sulfurTrainingCubes() {
        return sulfurTrainingCubes;
    }

    public void shutdown() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
            sendInfo("§eMariaDB 연결 비활성화 완료");
        }
    }

    private DatabaseProfile profileForServerPort(int serverPort) {
        if (serverPort == 25565) {
            return new DatabaseProfile("<DB_NAME>", "<DB_USER>", "<DB_PASSWORD>");
        }
        if (serverPort == 25566) {
            return new DatabaseProfile("<DB_NAME>", "<DB_USER>", "<DB_PASSWORD>");
        }

        sendWarn("§e알 수 없는 서버 포트 §b" + serverPort + "§e 입니다. 테스트 DB를 사용합니다.");
        return new DatabaseProfile("<DB_NAME>", "<DB_USER>", "<DB_PASSWORD>");
    }

    private void sendInfo(String message) {
        console().sendMessage(PREFIX + message);
    }

    private void sendWarn(String message) {
        console().sendMessage(PREFIX + message);
    }

    private void sendError(String message) {
        console().sendMessage(PREFIX + message);
    }

    private ConsoleCommandSender console() {
        return Bukkit.getConsoleSender();
    }

    private String rootMessage(Throwable throwable) {
        Throwable cur = throwable;
        while (cur.getCause() != null) {
            cur = cur.getCause();
        }
        String message = cur.getMessage();
        return message == null || message.isBlank() ? cur.getClass().getSimpleName() : message;
    }

    private record DatabaseProfile(String database, String user, String password) {
    }
}
