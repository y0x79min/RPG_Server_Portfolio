package org.y0x79min.rPG_Server.database;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.slotmachine.SlotMachineLogic;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SlotMachineRepository {

    private final DatabaseManager database;
    private final RPG_Server plugin;

    public SlotMachineRepository(DatabaseManager database, RPG_Server plugin) {
        this.database = database;
        this.plugin = plugin;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS slot_machines (
                      id INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                      name VARCHAR(64) NOT NULL,
                      type VARCHAR(16) NOT NULL DEFAULT 'RESOURCE',
                      world VARCHAR(64) NOT NULL,
                      x INT NOT NULL,
                      y INT NOT NULL,
                      z INT NOT NULL,
                      facing VARCHAR(16) NOT NULL,
                      last_board VARCHAR(32) NOT NULL DEFAULT '',
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      KEY idx_slot_machines_world_pos (world, x, y, z)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            st.executeUpdate("""
                    ALTER TABLE slot_machines
                    ADD COLUMN IF NOT EXISTS type VARCHAR(16) NOT NULL DEFAULT 'RESOURCE' AFTER name
                    """);
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS slot_machine_players (
                      uuid VARCHAR(36) NOT NULL,
                      type VARCHAR(16) NOT NULL DEFAULT 'RESOURCE',
                      reward_level INT NOT NULL DEFAULT 1,
                      next_decay_at BIGINT NOT NULL DEFAULT 0,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (uuid, type)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            ensurePlayerStateTypeSchema(con);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create slot machine DB schema.", e);
        }
    }

    private void ensurePlayerStateTypeSchema(Connection con) throws SQLException {
        if (hasColumn(con, "slot_machine_players", "type") && primaryKeyContainsColumn(con, "slot_machine_players",
                "type")) {
            return;
        }

        try (Statement st = con.createStatement()) {
            st.executeUpdate("DROP TABLE IF EXISTS slot_machine_players_migrated");
            st.executeUpdate("""
                    CREATE TABLE slot_machine_players_migrated (
                      uuid VARCHAR(36) NOT NULL,
                      type VARCHAR(16) NOT NULL DEFAULT 'RESOURCE',
                      reward_level INT NOT NULL DEFAULT 1,
                      next_decay_at BIGINT NOT NULL DEFAULT 0,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (uuid, type)
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);

            if (hasColumn(con, "slot_machine_players", "type")) {
                st.executeUpdate("""
                        INSERT INTO slot_machine_players_migrated (uuid, type, reward_level, next_decay_at, updated_at)
                        SELECT uuid, COALESCE(NULLIF(type, ''), 'RESOURCE'), reward_level, next_decay_at, updated_at
                        FROM slot_machine_players
                        ON DUPLICATE KEY UPDATE
                          reward_level = VALUES(reward_level),
                          next_decay_at = VALUES(next_decay_at),
                          updated_at = VALUES(updated_at)
                        """);
            } else {
                st.executeUpdate("""
                        INSERT INTO slot_machine_players_migrated (uuid, type, reward_level, next_decay_at, updated_at)
                        SELECT uuid, 'RESOURCE', reward_level, next_decay_at, updated_at
                        FROM slot_machine_players
                        ON DUPLICATE KEY UPDATE
                          reward_level = VALUES(reward_level),
                          next_decay_at = VALUES(next_decay_at),
                          updated_at = VALUES(updated_at)
                        """);
            }

            st.executeUpdate("DROP TABLE IF EXISTS slot_machine_players_backup");
            st.executeUpdate("""
                    RENAME TABLE slot_machine_players TO slot_machine_players_backup,
                                 slot_machine_players_migrated TO slot_machine_players
                    """);
            st.executeUpdate("DROP TABLE slot_machine_players_backup");
        }
    }

    private boolean hasColumn(Connection con, String table, String column) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SHOW COLUMNS FROM " + table + " LIKE ?")) {
            ps.setString(1, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean primaryKeyContainsColumn(Connection con, String table, String column) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SHOW KEYS FROM " + table + " WHERE Key_name = 'PRIMARY' AND Column_name = ?")) {
            ps.setString(1, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public int insertMachine(String name, SlotMachineLogic.MachineType type, Location base, BlockFace facing,
            String board) {
        try (Connection con = database.getConnection()) {
            int id = nextAvailableMachineId(con);
            try (PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO slot_machines (id, name, type, world, x, y, z, facing, last_board)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)) {
                ps.setInt(1, id);
                ps.setString(2, name);
                ps.setString(3, (type == null ? SlotMachineLogic.MachineType.RESOURCE : type).name());
                ps.setString(4, base.getWorld().getName());
                ps.setInt(5, base.getBlockX());
                ps.setInt(6, base.getBlockY());
                ps.setInt(7, base.getBlockZ());
                ps.setString(8, facing.name());
                ps.setString(9, board);
                ps.executeUpdate();
            }
            return id;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to insert slot machine.", e);
        }
    }

    private int nextAvailableMachineId(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT id FROM slot_machines ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            int expected = 1;
            while (rs.next()) {
                int id = rs.getInt("id");
                if (id > expected) {
                    return expected;
                }
                if (id == expected) {
                    expected++;
                }
            }
            return expected;
        }
    }

    public boolean deleteMachine(int id) {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM slot_machines WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete slot machine.", e);
        }
    }

    public List<MachineRecord> loadMachines() {
        List<MachineRecord> machines = new ArrayList<>();
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT id, name, type, world, x, y, z, facing, last_board
                     FROM slot_machines
                     ORDER BY id
                     """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                World world = Bukkit.getWorld(rs.getString("world"));
                if (world == null) {
                    plugin.getLogger().warning("슬롯머신 월드를 찾을 수 없어 로드 건너뜀: " + rs.getString("world"));
                    continue;
                }
                BlockFace facing;
                try {
                    facing = BlockFace.valueOf(rs.getString("facing"));
                } catch (IllegalArgumentException ex) {
                    facing = BlockFace.NORTH;
                }
                Location base = new Location(world, rs.getInt("x"), rs.getInt("y"), rs.getInt("z"));
                SlotMachineLogic.MachineType type;
                try {
                    type = SlotMachineLogic.MachineType.valueOf(rs.getString("type"));
                } catch (IllegalArgumentException | NullPointerException ex) {
                    type = SlotMachineLogic.MachineType.RESOURCE;
                }
                machines.add(new MachineRecord(rs.getInt("id"), rs.getString("name"), type, base, facing,
                        rs.getString("last_board")));
            }
            return machines;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load slot machines.", e);
        }
    }

    public void saveLastBoard(int id, String board) {
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE slot_machines SET last_board = ? WHERE id = ?")) {
            ps.setString(1, board);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save slot machine board.", e);
        }
    }

    public SlotMachineLogic.PlayerSlotState loadPlayerState(UUID uuid, SlotMachineLogic.MachineType type) {
        if (uuid == null) {
            return new SlotMachineLogic.PlayerSlotState(1, 0L);
        }
        SlotMachineLogic.MachineType safeType = type == null ? SlotMachineLogic.MachineType.RESOURCE : type;
        try (Connection con = database.getConnection();
             PreparedStatement insert = con.prepareStatement("""
                     INSERT INTO slot_machine_players (uuid, type, reward_level, next_decay_at)
                     VALUES (?, ?, 1, 0)
                     ON DUPLICATE KEY UPDATE uuid = VALUES(uuid), type = VALUES(type)
                     """);
             PreparedStatement select = con.prepareStatement("""
                     SELECT reward_level, next_decay_at
                     FROM slot_machine_players
                     WHERE uuid = ? AND type = ?
                     """)) {
            insert.setString(1, uuid.toString());
            insert.setString(2, safeType.name());
            insert.executeUpdate();
            select.setString(1, uuid.toString());
            select.setString(2, safeType.name());
            try (ResultSet rs = select.executeQuery()) {
                if (rs.next()) {
                    return new SlotMachineLogic.PlayerSlotState(rs.getInt("reward_level"), rs.getLong("next_decay_at"));
                }
            }
            return new SlotMachineLogic.PlayerSlotState(1, 0L);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load slot player state.", e);
        }
    }

    public void savePlayerState(UUID uuid, SlotMachineLogic.MachineType type, SlotMachineLogic.PlayerSlotState state) {
        if (uuid == null || state == null) {
            return;
        }
        SlotMachineLogic.MachineType safeType = type == null ? SlotMachineLogic.MachineType.RESOURCE : type;
        try (Connection con = database.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT INTO slot_machine_players (uuid, type, reward_level, next_decay_at)
                     VALUES (?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                       reward_level = VALUES(reward_level),
                       next_decay_at = VALUES(next_decay_at)
                     """)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, safeType.name());
            ps.setInt(3, state.level());
            ps.setLong(4, state.nextDecayAtMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save slot player state.", e);
        }
    }

    public record MachineRecord(int id, String name, SlotMachineLogic.MachineType type, Location base,
                                BlockFace facing, String lastBoard) {
    }
}
