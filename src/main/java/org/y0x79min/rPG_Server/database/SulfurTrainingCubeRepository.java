package org.y0x79min.rPG_Server.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class SulfurTrainingCubeRepository {

    private final DatabaseManager database;

    public SulfurTrainingCubeRepository(DatabaseManager database) {
        this.database = database;
    }

    public void createSchema() {
        try (Connection con = database.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS sulfur_training_cubes (
                      cube_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL PRIMARY KEY,
                      world VARCHAR(64) NOT NULL,
                      x DOUBLE NOT NULL,
                      y DOUBLE NOT NULL,
                      z DOUBLE NOT NULL,
                      yaw FLOAT NOT NULL DEFAULT 0,
                      pitch FLOAT NOT NULL DEFAULT 0,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create sulfur training cube DB schema.", e);
        }
    }

    public boolean insert(SpawnRecord record) {
        try (Connection con = database.getConnection();
                PreparedStatement ps = con.prepareStatement("""
                        INSERT IGNORE INTO sulfur_training_cubes
                          (cube_id, world, x, y, z, yaw, pitch)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """)) {
            ps.setString(1, record.id());
            ps.setString(2, record.worldName());
            ps.setDouble(3, record.x());
            ps.setDouble(4, record.y());
            ps.setDouble(5, record.z());
            ps.setFloat(6, record.yaw());
            ps.setFloat(7, record.pitch());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to insert sulfur training cube: " + record.id(), e);
        }
    }

    public boolean delete(String id) {
        try (Connection con = database.getConnection();
                PreparedStatement ps = con.prepareStatement(
                        "DELETE FROM sulfur_training_cubes WHERE cube_id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete sulfur training cube: " + id, e);
        }
    }

    public List<SpawnRecord> loadAll() {
        List<SpawnRecord> records = new ArrayList<>();
        try (Connection con = database.getConnection();
                PreparedStatement ps = con.prepareStatement("""
                        SELECT cube_id, world, x, y, z, yaw, pitch
                        FROM sulfur_training_cubes
                        ORDER BY cube_id
                        """);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                records.add(new SpawnRecord(
                        rs.getString("cube_id"),
                        rs.getString("world"),
                        rs.getDouble("x"),
                        rs.getDouble("y"),
                        rs.getDouble("z"),
                        rs.getFloat("yaw"),
                        rs.getFloat("pitch")));
            }
            return records;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load sulfur training cubes.", e);
        }
    }

    public record SpawnRecord(
            String id,
            String worldName,
            double x,
            double y,
            double z,
            float yaw,
            float pitch) {
    }
}
