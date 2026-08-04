package org.y0x79min.rPG_Server.worldtravel;

import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class WorldTravelStore {
    private static final String TOWER_WORLD = "InfiniteTowerWorld";
    private static final String BOSS_WORLD = "BossWorld";

    private static final String MINING_OVER_PREFIX = "Mining_over_";
    private static final String MINING_OVER_2_PREFIX = "Mining_over2_";
    private static final String MINING_OVER_3_PREFIX = "Mining_over3_";
    private static final String MINING_NETHER_PREFIX = "Mining_nether_";
    private static final String MINING_END_PREFIX = "Mining_end_";

    private static final double TOWER_EXIT_X = -60;
    private static final double TOWER_EXIT_Y = 38;
    private static final double TOWER_EXIT_Z = 8;

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration yml;

    public WorldTravelStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "world_travel.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public void clearWorldLocation(UUID uuid, World world) {
        if (uuid == null || world == null) return;

        String p = worldPath(uuid, world.getName());

        yml.set(p, null);
        save();
    }

    private String base(UUID uuid) {
        return "players." + uuid;
    }

    private String worldPath(UUID uuid, String worldName) {
        return base(uuid) + ".worlds." + worldName;
    }

    public void saveFrom(UUID uuid, Location from) {
        if (uuid == null || from == null || from.getWorld() == null) return;

        String w = from.getWorld().getName();
        String p = worldPath(uuid, w);
        double x = from.getX();
        double y = from.getY();
        double z = from.getZ();

        if (TOWER_WORLD.equals(w)) {
            w = "world";
            p = worldPath(uuid, w);
            x = TOWER_EXIT_X;
            y = TOWER_EXIT_Y;
            z = TOWER_EXIT_Z;
        }

        yml.set(p + ".x", x);
        yml.set(p + ".y", y);
        yml.set(p + ".z", z);
        yml.set(p + ".yaw", from.getYaw());
        yml.set(p + ".pitch", from.getPitch());

        yml.set(base(uuid) + ".meta.last_from_world", w);
        save();
    }

    public Location loadTo(UUID uuid, World toWorld) {
        if (uuid == null || toWorld == null) return null;

        String p = worldPath(uuid, toWorld.getName());
        if (!yml.contains(p + ".x")) return null;

        double x = yml.getDouble(p + ".x");
        double y = yml.getDouble(p + ".y");
        double z = yml.getDouble(p + ".z");
        float yaw = (float) yml.getDouble(p + ".yaw");
        float pitch = (float) yml.getDouble(p + ".pitch");

        return new Location(toWorld, x, y, z, yaw, pitch);
    }

    public void setLastFromWorld(UUID uuid, String worldName) {
        if (uuid == null || worldName == null || worldName.isBlank()) return;

        yml.set(base(uuid) + ".meta.last_from_world", worldName);
        save();
    }

    public void saveLastMining(UUID uuid, Location from) {
        if (uuid == null || from == null || from.getWorld() == null) return;

        String worldName = from.getWorld().getName();
        String dim = miningDim(worldName);
        if (dim == null) return;

        saveLastMining(uuid, from, dim);
    }

    public void saveLastMiningOver(UUID uuid, Location from) {
        saveLastMining(uuid, from, "over");
    }

    private void saveLastMining(UUID uuid, Location from, String dim) {
        if (uuid == null || from == null || from.getWorld() == null || dim == null) return;

        String worldName = from.getWorld().getName();
        String p = base(uuid) + ".meta.last_mining";

        yml.set(p + ".dim", dim);
        yml.set(p + ".world", worldName);
        yml.set(p + ".x", from.getX());
        yml.set(p + ".y", from.getY());
        yml.set(p + ".z", from.getZ());
        yml.set(p + ".yaw", from.getYaw());
        yml.set(p + ".pitch", from.getPitch());

        save();
    }

    public Location loadLastMining(UUID uuid,
                                   String currentOverWorld,
                                   String currentOverWorld2,
                                   String currentOverWorld3,
                                   String currentNetherWorld,
                                   String currentEndWorld) {
        if (uuid == null) return null;

        String p = base(uuid) + ".meta.last_mining";
        String dim = yml.getString(p + ".dim");
        if (dim == null || !yml.contains(p + ".x")) return null;

        String worldName = switch (dim) {
            case "over2" -> currentOverWorld2;
            case "over3" -> currentOverWorld3;
            case "nether" -> currentNetherWorld;
            case "end" -> currentEndWorld;
            default -> currentOverWorld;
        };

        if (worldName == null || worldName.isBlank()) return null;

        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;

        double x = yml.getDouble(p + ".x");
        double y = yml.getDouble(p + ".y");
        double z = yml.getDouble(p + ".z");
        float yaw = (float) yml.getDouble(p + ".yaw");
        float pitch = (float) yml.getDouble(p + ".pitch");

        return new Location(world, x, y, z, yaw, pitch);
    }

    /**
     * 마이닝월드에서 죽은 정확한 위치 저장.
     *
     * 이 위치는 players.UUID.worlds.Mining_xxx 좌표와 별개다.
     * 즉, 일반 야생 이동 버튼 좌표는 죽으면 삭제하고,
     * "죽은 위치로 가기" 버튼 전용 좌표만 여기 저장한다.
     */
    public void saveMiningDeathLocation(UUID uuid, Location deathLocation) {
        if (uuid == null || deathLocation == null || deathLocation.getWorld() == null) return;

        String worldName = deathLocation.getWorld().getName();
        String dim = miningDim(worldName);
        if (dim == null) return;

        String p = base(uuid) + ".meta.mining_death_location";

        yml.set(p + ".dim", dim);
        yml.set(p + ".world", worldName);
        yml.set(p + ".x", deathLocation.getX());
        yml.set(p + ".y", deathLocation.getY());
        yml.set(p + ".z", deathLocation.getZ());
        yml.set(p + ".yaw", deathLocation.getYaw());
        yml.set(p + ".pitch", deathLocation.getPitch());

        save();
    }

    public boolean hasMiningDeathLocation(UUID uuid) {
        if (uuid == null) return false;

        String p = base(uuid) + ".meta.mining_death_location";
        return yml.contains(p + ".x");
    }

    /**
     * 저장된 마이닝 사망 위치 로드.
     *
     * 우선 저장 당시 월드 이름을 그대로 찾고,
     * 그 월드가 없으면 현재 날짜의 같은 차원 마이닝월드로 대체한다.
     */
    public Location loadMiningDeathLocation(UUID uuid,
                                            String currentOverWorld,
                                            String currentOverWorld2,
                                            String currentOverWorld3,
                                            String currentNetherWorld,
                                            String currentEndWorld) {
        if (uuid == null) return null;

        String p = base(uuid) + ".meta.mining_death_location";
        if (!yml.contains(p + ".x")) return null;

        String dim = yml.getString(p + ".dim");
        String savedWorldName = yml.getString(p + ".world");

        World world = null;

        if (savedWorldName != null && !savedWorldName.isBlank()) {
            world = Bukkit.getWorld(savedWorldName);
        }

        if (world == null) {
            String fallbackWorldName = switch (dim == null ? "over" : dim) {
                case "over2" -> currentOverWorld2;
                case "over3" -> currentOverWorld3;
                case "nether" -> currentNetherWorld;
                case "end" -> currentEndWorld;
                default -> currentOverWorld;
            };

            if (fallbackWorldName == null || fallbackWorldName.isBlank()) return null;
            world = Bukkit.getWorld(fallbackWorldName);
        }

        if (world == null) return null;

        double x = yml.getDouble(p + ".x");
        double y = yml.getDouble(p + ".y");
        double z = yml.getDouble(p + ".z");
        float yaw = (float) yml.getDouble(p + ".yaw");
        float pitch = (float) yml.getDouble(p + ".pitch");

        return new Location(world, x, y, z, yaw, pitch);
    }

    public void clearMiningDeathLocation(UUID uuid) {
        if (uuid == null) return;

        yml.set(base(uuid) + ".meta.mining_death_location", null);
        save();
    }

    private String miningDim(String worldName) {
        if (worldName == null) return null;
        if (worldName.startsWith(MINING_OVER_2_PREFIX)) return "over2";
        if (worldName.startsWith(MINING_OVER_3_PREFIX)) return "over3";
        if (worldName.startsWith(MINING_NETHER_PREFIX)) return "nether";
        if (worldName.startsWith(MINING_END_PREFIX)) return "end";
        if (worldName.startsWith(MINING_OVER_PREFIX)) return "over";
        return null;
    }

    /**
     * keepDateSuffix 예: "2026_04_03_20_00"
     *
     * players.*.worlds 아래에서
     * Mining_over_2026_04_03_20_00
     * Mining_over2_2026_04_03_20_00
     * Mining_over3_2026_04_03_20_00
     * Mining_nether_2026_04_03_20_00
     * Mining_end_2026_04_03_20_00
     * 만 남기고, 나머지 Mining_* 키는 전부 삭제한다.
     */
    public void purgeMiningWorldEntriesExcept(String keepDateSuffix) {
        if (keepDateSuffix == null || keepDateSuffix.isBlank()) return;

        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) return;

        int removed = 0;

        for (String uuidRaw : playersSec.getKeys(false)) {
            ConfigurationSection worldsSec = yml.getConfigurationSection("players." + uuidRaw + ".worlds");
            if (worldsSec == null) continue;

            List<String> toRemove = new ArrayList<>();

            for (String worldName : worldsSec.getKeys(false)) {
                if (!worldName.startsWith("Mining_")) continue;

                boolean keep =
                        worldName.equals("Mining_over_" + keepDateSuffix)
                                || worldName.equals("Mining_over2_" + keepDateSuffix)
                                || worldName.equals("Mining_over3_" + keepDateSuffix)
                                || worldName.equals("Mining_nether_" + keepDateSuffix)
                                || worldName.equals("Mining_end_" + keepDateSuffix);

                if (!keep) {
                    toRemove.add(worldName);
                }
            }

            for (String worldName : toRemove) {
                yml.set("players." + uuidRaw + ".worlds." + worldName, null);
                removed++;
            }
        }

        if (removed > 0) {
            save();
            plugin.getLogger().info("[WorldTravel] 오래된 Mining 월드 이동기록 " + removed + "개 삭제 완료. keep=" + keepDateSuffix);
        }
    }

    public void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("world_travel.yml 저장 실패: " + e.getMessage());
        }
    }


    // =========================================================
// 마이닝 월드별 홈 저장/로드
// /sh, /h 전용
// =========================================================
public void saveMiningHome(UUID uuid, Location loc) {
    if (uuid == null || loc == null || loc.getWorld() == null) return;

    String worldName = loc.getWorld().getName();
    if (miningDim(worldName) == null) return;

    String p = miningHomeWorldPath(uuid, worldName);

    yml.set(p + ".world", worldName);
    yml.set(p + ".x", loc.getX());
    yml.set(p + ".y", loc.getY());
    yml.set(p + ".z", loc.getZ());
    yml.set(p + ".yaw", loc.getYaw());
    yml.set(p + ".pitch", loc.getPitch());

    save();
}

    public Location loadMiningHome(UUID uuid, String currentMiningWorldName) {
        if (uuid == null || currentMiningWorldName == null || currentMiningWorldName.isBlank()) return null;

        String dim = miningDim(currentMiningWorldName);
        if (dim == null) return null;

        String p = miningHomeWorldPath(uuid, currentMiningWorldName);
        if (!yml.contains(p + ".x")) {
            // 기존 차원별 저장 형식과 단일 오버월드 저장 형식을 읽어 데이터 호환을 유지한다.
            p = miningHomeLegacyPath(uuid, dim);
            if (!yml.contains(p + ".x")) {
                if (!"over".equals(dim)) return null;
                p = base(uuid) + ".meta.mining_home";
                if (!yml.contains(p + ".x")) return null;
            }
        }

        String savedWorldName = yml.getString(p + ".world");

        // 날짜까지 포함된 현재 마이닝 오버월드명과 완전히 같아야만 허용
        // 예전 Mining_over_날짜 홈이면 새 월드에서 /h 불가
        if (!currentMiningWorldName.equals(savedWorldName)) {
            return null;
        }

        World world = Bukkit.getWorld(savedWorldName);
        if (world == null) return null;

        double x = yml.getDouble(p + ".x");
        double y = yml.getDouble(p + ".y");
        double z = yml.getDouble(p + ".z");
        float yaw = (float) yml.getDouble(p + ".yaw");
        float pitch = (float) yml.getDouble(p + ".pitch");

        return new Location(world, x, y, z, yaw, pitch);
    }

    public boolean hasMiningHome(UUID uuid) {
        if (uuid == null) return false;
        String p = base(uuid) + ".meta.mining_home";
        return yml.contains(p + ".x")
                || yml.contains(p + ".over.x")
                || yml.contains(p + ".over2.x")
                || yml.contains(p + ".over3.x")
                || yml.contains(p + ".nether.x")
                || yml.contains(p + ".end.x")
                || yml.isConfigurationSection(p + ".worlds");
    }

    public void clearMiningHome(UUID uuid) {
        if (uuid == null) return;
        yml.set(base(uuid) + ".meta.mining_home", null);
        save();
    }

    private String miningHomeLegacyPath(UUID uuid, String dim) {
        return base(uuid) + ".meta.mining_home." + dim;
    }

    private String miningHomeWorldPath(UUID uuid, String worldName) {
        return base(uuid) + ".meta.mining_home.worlds." + worldName;
    }

    public void clearAllMiningHomes() {
        ConfigurationSection playersSec = yml.getConfigurationSection("players");
        if (playersSec == null) return;

        int removed = 0;
        for (String uuidRaw : playersSec.getKeys(false)) {
            String path = "players." + uuidRaw + ".meta.mining_home";
            if (yml.contains(path)) {
                yml.set(path, null);
                removed++;
            }
        }

        if (removed > 0) {
            save();
            plugin.getLogger().info("[WorldTravel] 주간 초기화로 마이닝 홈 " + removed + "명 기록 삭제 완료.");
        }
    }

}
