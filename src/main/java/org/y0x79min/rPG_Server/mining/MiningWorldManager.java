package org.y0x79min.rPG_Server.mining;

import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.y0x79min.rPG_Server.RPG_Server;

import java.io.File;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MiningWorldManager implements CommandExecutor, TabCompleter {

    // ===== 하드코딩된 초기화 요일/시간 =====
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final DayOfWeek DEFAULT_RESET_DAY = DayOfWeek.FRIDAY;
    private static final LocalTime DEFAULT_RESET_TIME = LocalTime.of(0, 0);
    private static final Duration PREGEN_BEFORE = Duration.ofMinutes(10);
    private static final Duration OLD_WORLD_KEEP_DURATION = Duration.ofDays(14);

    // 월드 이름 prefix
    private static final String PREFIX_OVER = "Mining_over_";
    private static final String PREFIX_OVER_2 = "Mining_over2_";
    private static final String PREFIX_OVER_3 = "Mining_over3_";
    private static final String PREFIX_NETHER = "Mining_nether_";
    private static final String PREFIX_END = "Mining_end_";
    private static final String PREFIX_ANY = "Mining_";

    private static final DateTimeFormatter NAME_FMT = DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm");
    private static final DateTimeFormatter TITLE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final JavaPlugin plugin;

    // state yml
    private final File stateFile;
    private final YamlConfiguration stateYml;

    // 기본 world 이름 (첫번째 로드된 월드)
    private String mainWorldName;

    // 시간 변수들
    private ZonedDateTime currentWorldTime; // 현재월드시간(활성 기준)
    private ZonedDateTime nextResetTime; // 다음초기화시간
    private DayOfWeek resetDay = DEFAULT_RESET_DAY;
    private LocalTime resetTime = DEFAULT_RESET_TIME;

    public enum MiningWorldType {
        OVERWORLD_1(World.Environment.NORMAL, "오버월드1"),
        OVERWORLD_2(World.Environment.NORMAL, "오버월드2"),
        OVERWORLD_3(World.Environment.NORMAL, "오버월드3"),
        NETHER(World.Environment.NETHER, "네더월드"),
        END(World.Environment.THE_END, "엔더월드");

        private final World.Environment environment;
        private final String displayName;

        MiningWorldType(World.Environment environment, String displayName) {
            this.environment = environment;
            this.displayName = displayName;
        }

        public World.Environment environment() {
            return environment;
        }

        public String displayName() {
            return displayName;
        }
    }

    // 현재 활성 마이닝 월드명(오버월드 1/2/3, 네더, 엔드)
    private String currentOverName;
    private String currentOver2Name;
    private String currentOver3Name;
    private String currentNetherName;
    private String currentEndName;

    // 보스바/태스크
    private BossBar bossBar;
    private int minuteTaskId = -1;

    // 10분전 프리생성 플래그(보조)
    private boolean preGeneratedForNext = false;

    public MiningWorldManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "mining_world_state.yml");
        this.stateYml = YamlConfiguration.loadConfiguration(stateFile);
    }

    // ===== 외부에서 쓰는 getter =====
    public String getMainWorldName() {
        return mainWorldName;
    }

    public ZonedDateTime getCurrentWorldTime() {
        return currentWorldTime;
    }

    public ZonedDateTime getNextResetTime() {
        return nextResetTime;
    }

    public String getCurrentOverWorldName() {
        return currentOverName;
    }

    public String getCurrentOverWorld2Name() {
        return currentOver2Name;
    }

    public String getCurrentOverWorld3Name() {
        return currentOver3Name;
    }

    public String getCurrentNetherWorldName() {
        return currentNetherName;
    }

    public String getCurrentEndWorldName() {
        return currentEndName;
    }

    public DayOfWeek getResetDay() {
        return resetDay;
    }

    public LocalTime getResetTime() {
        return resetTime;
    }

    public String getCurrentMiningWorldName(World.Environment env) {
        return miningWorldNameFor(env);
    }

    public String getCurrentMiningWorldName(MiningWorldType type) {
        return miningWorldNameFor(type);
    }

    public boolean isInCurrentMiningWorld(Player player, World.Environment env) {
        if (player == null || player.getWorld() == null)
            return false;
        String worldName = miningWorldNameFor(env);
        return worldName != null && player.getWorld().getName().equals(worldName);
    }

    public boolean isInCurrentMiningWorld(Player player, MiningWorldType type) {
        if (player == null || player.getWorld() == null || type == null)
            return false;
        String worldName = miningWorldNameFor(type);
        return worldName != null && player.getWorld().getName().equals(worldName);
    }

    public boolean teleportToMiningSpawn(Player player, World.Environment env) {
        return teleportToMiningSpawn(player, miningWorldTypeFor(env));
    }

    public boolean teleportToMiningSpawn(Player player, MiningWorldType type) {
        if (player == null)
            return false;
        if (type == null)
            return false;
        if (RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(player.getUniqueId())) {
            player.sendMessage("§c시련 도전 중에는 이용할 수 없습니다. 철문을 클릭해 나가주세요.");
            return false;
        }

        ensureMiningWorldsExist(currentWorldTime);

        World dest = Bukkit.getWorld(miningWorldNameFor(type));
        if (dest == null) {
            ensureMiningWorldsExist(currentWorldTime);
            dest = Bukkit.getWorld(miningWorldNameFor(type));
        }
        if (dest == null) {
            player.sendMessage("§c마이닝 월드를 찾지 못했습니다.");
            return false;
        }

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .prepareWorldMove(player);
        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(player,
                dest.getSpawnLocation());
        player.sendMessage("§a" + dest.getName() + " 스폰으로 이동했습니다.");
        addBossBar(player);
        if (RPG_Server.getInstance().getQuestManager() != null) {
            RPG_Server.getInstance().getQuestManager().progress(
                    player,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.MINING_WORLD_MOVE);
        }
        return true;
    }

    // ===== enable/disable =====
    public void enable() {
        if (!plugin.getDataFolder().exists())
            plugin.getDataFolder().mkdirs();

        World main = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        this.mainWorldName = (main != null ? main.getName() : "world");

        loadResetSchedule();

        // 시간 계산 + yml last_reset 반영해서 currentWorldTime 결정
        ZonedDateTime previousWorldTime = parseZdt(stateYml.getString("last_reset"));
        recalcTimesOnEnable();
        if (previousWorldTime != null
                && previousWorldTime.isBefore(currentWorldTime)
                && RPG_Server.getInstance().getWorldTravelStore() != null) {
            // 서버가 꺼진 사이 주간 초기화 시각을 지났어도 /sh 기록은 새 회차에 남기지 않는다.
            RPG_Server.getInstance().getWorldTravelStore().clearAllMiningHomes();
        }

        // 현재 월드(오버/네더) 존재 보장
        ensureMiningWorldsExist(currentWorldTime);

        // 보스바 생성
        setupBossBar();

        // 리스너 등록
        Bukkit.getPluginManager().registerEvents(new MiningWorldListener(this), plugin);
        Bukkit.getPluginManager().registerEvents(new MiningPortalListener(this), plugin);
        Bukkit.getPluginManager().registerEvents(new WorldProtectorListener(this, plugin), plugin);

        // 1분 태스크 시작
        startMinuteTask();

        // 온라인 플레이어 보스바 동기화
        syncBossBarPlayers();
    }

    public void disable() {
        if (minuteTaskId != -1) {
            Bukkit.getScheduler().cancelTask(minuteTaskId);
            minuteTaskId = -1;
        }
        if (bossBar != null) {
            bossBar.removeAll();
            bossBar = null;
        }
        saveState();
    }

    // ===== 월드 판별 =====
    public boolean isMiningWorld(World w) {
        return w != null && w.getName().startsWith(PREFIX_ANY);
    }

    public boolean isMiningOverWorld(World w) {
        if (w == null)
            return false;
        String name = w.getName();
        return name.startsWith(PREFIX_OVER)
                || name.startsWith(PREFIX_OVER_2)
                || name.startsWith(PREFIX_OVER_3);
    }

    public boolean isMiningOverWorld2(World w) {
        return w != null && w.getName().startsWith(PREFIX_OVER_2);
    }

    public boolean isMiningOverWorld3(World w) {
        return w != null && w.getName().startsWith(PREFIX_OVER_3);
    }

    public boolean isMiningNetherWorld(World w) {
        return w != null && w.getName().startsWith(PREFIX_NETHER);
    }

    public boolean isMiningEndWorld(World w) {
        return w != null && w.getName().startsWith(PREFIX_END);
    }

    private boolean isVanillaWorld(World w) {
        if (w == null)
            return false;
        String n = w.getName();
        return n.equals(getVanillaOverName()) || n.equals(getVanillaNetherName()) || n.equals(getVanillaEndName());
    }

    // ===== (호환용) 포탈 리스너에서 호출해도 문제 없게 유지 =====
    // 지금은 별도 저장소(월드 이동 저장)가 있으니, 여기선 아무 것도 안 함.
    public void markMiningDim(Player p, boolean nowNether) {
    }

    // ===== “이동 함수” (2개만) =====

    // 일반/섬/기타월드 -> 마이닝월드
    // (별도 월드 이동 저장 리스너가 있으면, 여기서 스폰으로 텔포해도 자동으로 저장좌표로 보정됨)
    public boolean teleportToMining(Player p) {
        if (p == null)
            return false;
        if (RPG_Server.getInstance().getSlotMachineManager() != null
                && RPG_Server.getInstance().getSlotMachineManager().isInSession(p)) {
            p.sendMessage("§c슬롯머신 이용 중에는 야생으로 이동할 수 없습니다.");
            return false;
        }
        if (RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(p.getUniqueId())) {
            p.sendMessage("§c시련의 탑 도전중에는 이용할 수 없습니다. 철 문을 우클릭해 나가주세요");
            return false;
        }
        if (isMiningWorld(p.getWorld())) {
            p.sendMessage("§e이미 마이닝 월드에 있습니다.");
            return false;
        }

        ensureMiningWorldsExist(currentWorldTime);

        Location destLoc = null;
        if (RPG_Server.getInstance().getWorldTravelStore() != null) {
            destLoc = RPG_Server.getInstance().getWorldTravelStore().loadLastMining(
                    p.getUniqueId(),
                    currentOverName,
                    currentOver2Name,
                    currentOver3Name,
                    currentNetherName,
                    currentEndName);
        }

        World.Environment currentEnv = p.getWorld() != null ? p.getWorld().getEnvironment() : World.Environment.NORMAL;
        World dest = destLoc != null && destLoc.getWorld() != null
                ? destLoc.getWorld()
                : Bukkit.getWorld(miningWorldNameFor(currentEnv));
        if (dest == null) {
            ensureMiningWorldsExist(currentWorldTime);
            dest = Bukkit.getWorld(miningWorldNameFor(currentEnv));
        }
        if (dest == null) {
            p.sendMessage("§c마이닝 월드를 찾지 못했습니다.");
            return false;
        }

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .prepareWorldMove(p);
        if (destLoc == null || destLoc.getWorld() == null) {
            destLoc = dest.getSpawnLocation();
        }
        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p, destLoc);
        // p.teleport(dest.getSpawnLocation());
        p.sendMessage("§a마이닝 월드로 이동했습니다.");

        addBossBar(p);
        if (RPG_Server.getInstance().getQuestManager() != null) {
            RPG_Server.getInstance().getQuestManager().progress(
                    p,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.MINING_WORLD_MOVE);
        }
        return true;
    }

    // 마이닝월드/섬/기타월드 -> 일반월드(바닐라)
    // (섬에서 눌러도 "이미 일반 월드" 안 뜨고, 메인 월드로 이동)
    public boolean teleportToMining(Player p, World.Environment targetEnv) {
        return teleportToMining(p, miningWorldTypeFor(targetEnv));
    }

    public boolean teleportToMining(Player p, MiningWorldType targetType) {
        if (p == null)
            return false;
        if (targetType == null)
            return false;
        if (RPG_Server.getInstance().getSlotMachineManager() != null
                && RPG_Server.getInstance().getSlotMachineManager().isInSession(p)) {
            p.sendMessage("§c슬롯머신 이용 중에는 야생으로 이동할 수 없습니다.");
            return false;
        }
        if (RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(p.getUniqueId())) {
            p.sendMessage("§c시련 도전 중에는 이용할 수 없습니다. 철문을 클릭해 나가주세요.");
            return false;
        }
        ensureMiningWorldsExist(currentWorldTime);

        World dest = Bukkit.getWorld(miningWorldNameFor(targetType));
        if (dest == null) {
            ensureMiningWorldsExist(currentWorldTime);
            dest = Bukkit.getWorld(miningWorldNameFor(targetType));
        }
        if (dest == null) {
            p.sendMessage("§c마이닝 월드를 찾지 못했습니다.");
            return false;
        }
        if (p.getWorld() != null && p.getWorld().equals(dest)) {
            p.sendMessage("§e이미 선택한 마이닝 월드에 있습니다.");
            return false;
        }

        Location destLoc = null;
        if (RPG_Server.getInstance().getWorldTravelStore() != null) {
            destLoc = RPG_Server.getInstance().getWorldTravelStore().loadTo(p.getUniqueId(), dest);
        }
        if (destLoc == null || destLoc.getWorld() == null) {
            destLoc = dest.getSpawnLocation();
        }

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .prepareWorldMove(p);
        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p, destLoc);
        p.sendMessage("§a마이닝 월드로 이동했습니다.");

        addBossBar(p);
        if (RPG_Server.getInstance().getQuestManager() != null) {
            RPG_Server.getInstance().getQuestManager().progress(
                    p,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.MINING_WORLD_MOVE);
        }
        return true;
    }

    public boolean teleportToMainFromMining(Player p) {
        if (p == null)
            return false;
        if (RPG_Server.getInstance().getSlotMachineManager() != null
                && RPG_Server.getInstance().getSlotMachineManager().isInSession(p)) {
            p.sendMessage("§c슬롯머신 이용 중에는 이동할 수 없습니다.");
            return false;
        }

        if (RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(p.getUniqueId())) {
            p.sendMessage("§c시련의 탑 도전중에는 이용할 수 없습니다. 철 문을 우클릭해 나가주세요");
            return false;
        }
        if (RPG_Server.getInstance().getBossChallengeManager().isChallenging(p.getUniqueId())) {
            p.sendMessage("§c보스 도전중에는 이용할 수 없습니다. 철 문을 우클릭해 나가주세요");
            return false;
        }
        // 이미 바닐라 월드면 종료
        /*
         * if (isVanillaWorld(p.getWorld())) {
         * p.sendMessage("§e이미 일반 월드에 있습니다.");
         * return false;
         * }
         */

        World dest = Bukkit.getWorld(getVanillaOverName());
        if (dest == null) {
            p.sendMessage("§c복귀할 일반 월드를 찾지 못했습니다.");
            return false;
        }

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .prepareWorldMove(p);

        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                dest.getSpawnLocation());
        // p.teleport(dest.getSpawnLocation());
        p.sendMessage("§a일반 월드로 복귀했습니다.");

        removeBossBar(p);
        return true;
    }

    // ===== join/world change 처리 =====

    public void handlePlayerJoin(Player p) {
        if (p == null)
            return;

        World w = p.getWorld();
        if (!isMiningWorld(w)) {
            removeBossBar(p);
            return;
        }

        // Mining_ 이지만 “현재(currentWorldTime)” 아닌 과거 월드면 현재로 보내기
        if (!isCurrentMiningWorld(w)) {
            teleportToMainFromMining(p);
            return;
        }

        if (isMiningNetherWorld(w)) {
            if (!w.getName().equals(currentNetherName)) {
                World dest = Bukkit.getWorld(currentNetherName);
                if (dest != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(dest));
                    p.sendMessage("§7[§a마이닝 월드§7]§e 새로 초기화된 마이닝 네더 월드로 이동합니다.");
                    // p.teleport(dest.getSpawnLocation());
                }
            }
        } else if (isMiningEndWorld(w)) {
            if (!w.getName().equals(currentEndName)) {
                World dest = Bukkit.getWorld(currentEndName);
                if (dest != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(dest));
                    p.sendMessage("§7[§a마이닝 월드§7] §e새로 초기화된 마이닝 엔드 월드로 이동합니다.");
                    // p.teleport(dest.getSpawnLocation());
                }
            }
        } else {
            String currentOverworldName = currentMiningWorldNameFor(w);
            if (!w.getName().equals(currentOverworldName)) {
                World dest = Bukkit.getWorld(currentOverworldName);
                if (dest != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(dest));
                    p.sendMessage("§7[§a마이닝 월드§7] §e새로 초기화된 마이닝 월드로 이동합니다.");
                    // p.teleport(dest.getSpawnLocation());
                }
            }
        }

        addBossBar(p);
    }

    public void handleWorldChanged(Player p) {
        if (p == null)
            return;
        if (isMiningWorld(p.getWorld()))
            addBossBar(p);
        else
            removeBossBar(p);
    }

    // ===== 마이닝 보관 경고 =====
    public void warnMiningStorage(Player p) {
        if (p == null)
            return;
        if (!isMiningWorld(p.getWorld()))
            return;
        String t = TITLE_FMT.format(nextResetTime.toLocalDateTime());
        p.sendMessage("§e[주의] 해당 월드는 §f" + t + "§e 에 초기화됩니다. 보관에 유의하세요.\n그리고 상자나 화로등 다른유저로부터 보호받지 못 합니다.");
    }

    // ===== 1분 태스크 =====
    private void startMinuteTask() {
        minuteTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, this::minuteTick, 20L, 20L * 60L);
    }

    private void minuteTick() {
        ZonedDateTime now = ZonedDateTime.now(ZONE);

        // 다음초기화시간 도달(또는 지남) 처리
        while (!now.isBefore(nextResetTime)) {
            doResetSwitch();
            now = ZonedDateTime.now(ZONE);
        }

        // 10분 전 프리생성
        Duration left = Duration.between(now, nextResetTime);
        if (!left.isNegative() && left.compareTo(PREGEN_BEFORE) <= 0) {
            if (!preGeneratedForNext) {
                ensureMiningWorldsExist(nextResetTime);
                setPregeneratedForInYml(nextResetTime);
                preGeneratedForNext = true;
            }
        } else {
            preGeneratedForNext = false;
        }

        updateBossBar(now);
        syncBossBarPlayers();
    }

    private void doResetSwitch() {
        String oldOverName = currentOverName;
        String oldOver2Name = currentOver2Name;
        String oldOver3Name = currentOver3Name;
        String oldNetherName = currentNetherName;

        // currentWorldTime -> nextResetTime 로 전환
        currentWorldTime = nextResetTime;
        nextResetTime = nextResetTime.plusWeeks(1);

        currentOverName = makeOverWorldName(currentWorldTime);
        currentOver2Name = makeOverWorld2Name(currentWorldTime);
        currentOver3Name = makeOverWorld3Name(currentWorldTime);
        currentNetherName = makeNetherWorldName(currentWorldTime);
        currentEndName = makeEndWorldName(currentWorldTime);

        // 월드 존재 보장
        ensureMiningWorldsExist(currentWorldTime);
        RPG_Server resetServer = RPG_Server.getInstance();
        if (resetServer != null && resetServer.getFieldBossFinderManager() != null) {
            resetServer.getFieldBossFinderManager().invalidateStructureSearches();
        }

        // yml last_reset 기록
        setLastResetInYml(currentWorldTime);
        deleteFieldBossSavedRegions(oldOverName);
        deleteFieldBossSavedRegions(oldOver2Name);
        deleteFieldBossSavedRegions(oldOver3Name);
        deleteFieldBossSavedRegions(oldNetherName);
        if (resetServer != null && resetServer.getWorldTravelStore() != null) {
            resetServer.getWorldTravelStore().clearAllMiningHomes();
        }

        // 마이닝(오버/네더 포함, 과거 포함)에 있던 유저들을 "새 마이닝"으로 텔포
        World newOver = Bukkit.getWorld(currentOverName);
        World newOver2 = Bukkit.getWorld(currentOver2Name);
        World newOver3 = Bukkit.getWorld(currentOver3Name);
        World newNether = Bukkit.getWorld(currentNetherName);
        World newEnd = Bukkit.getWorld(currentEndName);

        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            if (!isMiningWorld(w))
                continue;

            if (isMiningNetherWorld(w)) {
                if (newNether != null) {

                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(newNether));
                    // p.teleport(newNether.getSpawnLocation());
                }
            } else if (isMiningEndWorld(w)) {
                if (newEnd != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(newEnd));
                    // p.teleport(newEnd.getSpawnLocation());
                }
            } else if (isMiningOverWorld2(w)) {
                if (newOver2 != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(newOver2));
                }
            } else if (isMiningOverWorld3(w)) {
                if (newOver3 != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(newOver3));
                }
            } else {
                if (newOver != null) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            getSafeWorldSpawn(newOver));
                    // p.teleport(newOver.getSpawnLocation());
                }
            }
            addBossBar(p);
        }

        RPG_Server server = RPG_Server.getInstance();
        if (server.getCashShopManager() != null) {
            var result = server.getCashShopManager().resetPeriodIfNeeded(false);
            announceMiningReset(result.weeklyReset(), result.monthlyReset());
        } else {
            announceMiningReset(true, false);
        }

        if (server.getRankingManager() != null) {
            server.getRankingManager().checkWeeklyResetNow();
        }
    }

    private void deleteFieldBossSavedRegions(String worldName) {
        if (worldName == null || worldName.isBlank())
            return;
        RPG_Server server = RPG_Server.getInstance();
        if (server == null || server.getDatabaseManager() == null
                || server.getDatabaseManager().fieldBossFinder() == null) {
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                int count = server.getDatabaseManager().fieldBossFinder().deleteWorld(worldName);
                if (count > 0) {
                    plugin.getLogger().info("[FieldBossFinder] 삭제된 이전 마이닝월드 저장 좌표: "
                            + worldName + " / " + count + "개");
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("[FieldBossFinder] 이전 마이닝월드 저장 좌표 삭제 실패: "
                        + worldName + " - " + ex.getMessage());
            }
        });
    }

    private void announceMiningReset(boolean weeklyShopReset, boolean monthlyShopReset) {
        Bukkit.broadcastMessage("§7[§a마이닝 월드§7] §e마이닝 월드가 초기화되었습니다.");
        Bukkit.broadcastMessage("§7[§a초기화§7] §e랭킹 시스템이 주간 기록으로 정산되고 새 주간 랭킹이 시작됩니다.");
        if (weeklyShopReset) {
            Bukkit.broadcastMessage("§7[§a상점§7] §e주간 상점 구매 제한이 초기화되었습니다.");
        }
        if (monthlyShopReset) {
            Bukkit.broadcastMessage("§7[§a상점§7] §e월간 상점 구매 제한이 초기화되었습니다. §7(매월 1일 00:00)");
        } else {
            Bukkit.broadcastMessage("§7[§a상점§7] §7월간 상점은 매월 1일 00:00에 자동 초기화됩니다.");
        }
        for (World world : Bukkit.getWorlds()) {
            world.setGameRule(GameRule.LOCATOR_BAR, false);
        }
    }

    // ===== 보스바 =====
    private void setupBossBar() {
        bossBar = Bukkit.createBossBar("Mining Reset", BarColor.GREEN, BarStyle.SOLID);
        bossBar.setVisible(true);
    }

    private void updateBossBar(ZonedDateTime now) {
        if (bossBar == null)
            return;

        Duration total = Duration.between(currentWorldTime, nextResetTime);
        Duration left = Duration.between(now, nextResetTime);

        long totalSec = Math.max(1L, total.getSeconds());
        long leftSec = Math.max(0L, left.getSeconds());

        double progress = Math.max(0.0, Math.min(1.0, (double) leftSec / (double) totalSec));

        String nextStr = TITLE_FMT.format(nextResetTime.toLocalDateTime());
        String remainStr = formatRemain(leftSec);

        bossBar.setTitle("§a마이닝월드 초기화 §f" + nextStr + " §7(남은시간: §f" + remainStr + "§7)");
        bossBar.setProgress(progress);
    }

    private String formatRemain(long seconds) {
        long s = Math.max(0, seconds);
        long d = s / 86400;
        s %= 86400;
        long h = s / 3600;
        s %= 3600;
        long m = s / 60;

        if (d > 0)
            return d + "일 " + h + "시간 " + m + "분";
        if (h > 0)
            return h + "시간 " + m + "분";
        return m + "분";
    }

    private void syncBossBarPlayers() {
        if (bossBar == null)
            return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isMiningWorld(p.getWorld()))
                addBossBar(p);
            else
                removeBossBar(p);
        }
    }

    public void addBossBar(Player p) {
        if (bossBar == null || p == null)
            return;
        if (!bossBar.getPlayers().contains(p))
            bossBar.addPlayer(p);
    }

    public void removeBossBar(Player p) {
        if (bossBar == null || p == null)
            return;
        if (bossBar.getPlayers().contains(p))
            bossBar.removePlayer(p);
    }

    // ===== enable 시 시간 계산 로직 =====
    private void recalcTimesOnEnable() {
        ZonedDateTime now = ZonedDateTime.now(ZONE);

        // 계산상 최근 초기화 시간(<= now)
        ZonedDateTime computedLast = computeLatestResetAtOrBefore(now);

        // yml에서 마지막초기화시간 읽기
        ZonedDateTime ymlLast = parseZdt(stateYml.getString("last_reset"));

        if (ymlLast == null || ymlLast.isAfter(now)) {
            currentWorldTime = computedLast;
            setLastResetInYml(currentWorldTime);
        } else {
            if (ymlLast.isBefore(computedLast)) {
                currentWorldTime = computedLast;
                setLastResetInYml(currentWorldTime);
            } else {
                currentWorldTime = ymlLast;
            }
        }

        nextResetTime = computeNextResetAfter(now);

        currentOverName = makeOverWorldName(currentWorldTime);
        currentOver2Name = makeOverWorld2Name(currentWorldTime);
        currentOver3Name = makeOverWorld3Name(currentWorldTime);
        currentNetherName = makeNetherWorldName(currentWorldTime);
        currentEndName = makeEndWorldName(currentWorldTime);
    }

    private ZonedDateTime computeLatestResetAtOrBefore(ZonedDateTime now) {
        ZonedDateTime base = now.with(TemporalAdjusters.previousOrSame(resetDay))
                .withHour(resetTime.getHour())
                .withMinute(resetTime.getMinute())
                .withSecond(0)
                .withNano(0);

        if (base.isAfter(now))
            base = base.minusWeeks(1);
        return base;
    }

    private ZonedDateTime computeNextResetAfter(ZonedDateTime now) {
        ZonedDateTime next = now.with(TemporalAdjusters.nextOrSame(resetDay))
                .withHour(resetTime.getHour())
                .withMinute(resetTime.getMinute())
                .withSecond(0)
                .withNano(0);

        if (!next.isAfter(now))
            next = next.plusWeeks(1);
        return next;
    }

    // ===== 월드 생성/로드 =====
    public void ensureMiningWorldsExist(ZonedDateTime t) {
        boolean createdOver = ensureWorldExists(makeOverWorldName(t), World.Environment.NORMAL);
        boolean createdOver2 = ensureWorldExists(makeOverWorld2Name(t), World.Environment.NORMAL);
        boolean createdOver3 = ensureWorldExists(makeOverWorld3Name(t), World.Environment.NORMAL);
        boolean createdNether = ensureWorldExists(makeNetherWorldName(t), World.Environment.NETHER);
        boolean createdEnd = ensureWorldExists(makeEndWorldName(t), World.Environment.THE_END);

        if ((createdOver || createdOver2 || createdOver3 || createdNether || createdEnd)
                && t.equals(currentWorldTime)) {
            String keepDateSuffix = NAME_FMT.format(t.toLocalDateTime());

            if (RPG_Server.getInstance().getWorldTravelStore() != null) {
                RPG_Server.getInstance().getWorldTravelStore().purgeMiningWorldEntriesExcept(keepDateSuffix);
            }
        }

        purgeOldMiningWorlds(t.minus(OLD_WORLD_KEEP_DURATION));
    }

    private boolean ensureWorldExists(String worldName, World.Environment env) {
        World loaded = Bukkit.getWorld(worldName);
        if (loaded != null) {
            configureMiningWorld(loaded);
            return false;
        }

        File folder = new File(Bukkit.getWorldContainer(), worldName);
        WorldCreator creator = new WorldCreator(worldName);
        creator.environment(env);

        // 폴더 없으면 랜덤 시드로 새 생성
        if (!folder.exists()) {
            long seed = new Random().nextLong();
            creator.seed(seed);
        }

        World world = Bukkit.createWorld(creator);
        if (world != null) {
            configureMiningWorld(world);
            return true;
        }

        return false;
    }

    private void configureMiningWorld(World world) {
        if (world == null)
            return;
        world.setGameRule(GameRule.MOB_GRIEFING, false);
        Location safe = getSafeWorldSpawn(world);
        if (world.getEnvironment() == World.Environment.THE_END) {
            ensureEndSpawnPlatform(safe);
        }
        world.setSpawnLocation(safe);
    }

    private void ensureEndSpawnPlatform(Location center) {
        if (center == null || center.getWorld() == null)
            return;

        World world = center.getWorld();
        int baseX = center.getBlockX();
        int baseY = center.getBlockY();
        int baseZ = center.getBlockZ();

        for (int x = baseX - 2; x <= baseX + 2; x++) {
            for (int z = baseZ - 2; z <= baseZ + 2; z++) {
                world.getBlockAt(x, baseY - 1, z).setType(Material.OBSIDIAN, false);
                world.getBlockAt(x, baseY, z).setType(Material.AIR, false);
                world.getBlockAt(x, baseY + 1, z).setType(Material.AIR, false);
            }
        }
    }

    private Location getSafeWorldSpawn(World world) {
        if (world == null)
            return null;

        Location existing = world.getSpawnLocation();
        Location safe = findSafeLocationNear(world, existing.getBlockX(), existing.getBlockZ(), 64);
        if (safe != null)
            return safe;

        safe = findSafeLocationNear(world, 0, 0, 128);
        if (safe != null)
            return safe;

        if (world.getEnvironment() == World.Environment.NORMAL) {
            return createSurfaceFallbackSpawn(world, existing.getBlockX(), existing.getBlockZ());
        }

        int y = Math.max(world.getMinHeight() + 2, Math.min(world.getMaxHeight() - 2, 80));
        return new Location(world, 0.5, y, 0.5);
    }

    private Location findSafeLocationNear(World world, int centerX, int centerZ, int radius) {
        for (int r = 0; r <= radius; r += 4) {
            for (int dx = -r; dx <= r; dx += 4) {
                for (int dz = -r; dz <= r; dz += 4) {
                    if (r != 0 && Math.abs(dx) != r && Math.abs(dz) != r)
                        continue;
                    Location safe = findSafeColumn(world, centerX + dx, centerZ + dz);
                    if (safe != null)
                        return safe;
                }
            }
        }
        return null;
    }

    private Location findSafeColumn(World world, int x, int z) {
        int minY = world.getMinHeight() + 1;
        int maxY = world.getMaxHeight() - 2;

        if (world.getEnvironment() == World.Environment.NORMAL) {
            return findSurfaceSafeColumn(world, x, z, maxY);
        }

        for (int y = maxY; y >= minY; y--) {
            Location safe = safeIfStandingSpace(world, x, y, z);
            if (safe != null)
                return safe;
        }
        return null;
    }

    private Location findSurfaceSafeColumn(World world, int x, int z, int maxY) {
        int topY = Math.min(maxY, world.getHighestBlockYAt(x, z) + 1);
        return safeIfStandingSpace(world, x, topY, z);
    }

    private Location safeIfStandingSpace(World world, int x, int y, int z) {
        Material ground = world.getBlockAt(x, y - 1, z).getType();
        Material body = world.getBlockAt(x, y, z).getType();
        Material head = world.getBlockAt(x, y + 1, z).getType();

        if (!ground.isSolid() || ground == Material.BEDROCK)
            return null;
        if (!body.isAir() || !head.isAir())
            return null;
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    private Location createSurfaceFallbackSpawn(World world, int x, int z) {
        int y = Math.min(world.getMaxHeight() - 2,
                Math.max(world.getMinHeight() + 2, world.getHighestBlockYAt(x, z) + 1));

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.getBlockAt(x + dx, y - 1, z + dz).setType(Material.GRASS_BLOCK, false);
                world.getBlockAt(x + dx, y, z + dz).setType(Material.AIR, false);
                world.getBlockAt(x + dx, y + 1, z + dz).setType(Material.AIR, false);
            }
        }

        return new Location(world, x + 0.5, y, z + 0.5);
    }

    private void purgeOldMiningWorlds(ZonedDateTime cutoff) {
        File container = Bukkit.getWorldContainer();
        File[] folders = container.listFiles(File::isDirectory);
        if (folders == null)
            return;

        for (File folder : folders) {
            String name = folder.getName();
            ZonedDateTime worldTime = parseMiningWorldTime(name);
            if (worldTime == null || !worldTime.isBefore(cutoff))
                continue;
            if (name.equals(currentOverName)
                    || name.equals(currentOver2Name)
                    || name.equals(currentOver3Name)
                    || name.equals(currentNetherName)
                    || name.equals(currentEndName))
                continue;

            World loaded = Bukkit.getWorld(name);
            if (loaded != null) {
                movePlayersOutOfMiningWorld(loaded);
                if (!Bukkit.unloadWorld(loaded, false)) {
                    plugin.getLogger().warning("Could not unload old mining world: " + name);
                    continue;
                }
            }

            if (!deleteRecursively(folder)) {
                plugin.getLogger().warning("Could not delete old mining world folder: " + folder.getAbsolutePath());
            }
        }
    }

    private void movePlayersOutOfMiningWorld(World oldWorld) {
        World destination = Bukkit.getWorld(currentMiningWorldNameFor(oldWorld));
        if (destination == null)
            destination = Bukkit.getWorld(getVanillaOverName());
        if (destination == null)
            return;

        Location safe = getSafeWorldSpawn(destination);
        for (Player player : new ArrayList<>(oldWorld.getPlayers())) {
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(player, safe);
        }
    }

    private boolean deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                if (!deleteRecursively(child))
                    return false;
            }
        }
        return file.delete();
    }

    private ZonedDateTime parseMiningWorldTime(String worldName) {
        String stamp;
        if (worldName.startsWith(PREFIX_OVER_2)) {
            stamp = worldName.substring(PREFIX_OVER_2.length());
        } else if (worldName.startsWith(PREFIX_OVER_3)) {
            stamp = worldName.substring(PREFIX_OVER_3.length());
        } else if (worldName.startsWith(PREFIX_OVER)) {
            stamp = worldName.substring(PREFIX_OVER.length());
        } else if (worldName.startsWith(PREFIX_NETHER)) {
            stamp = worldName.substring(PREFIX_NETHER.length());
        } else if (worldName.startsWith(PREFIX_END)) {
            stamp = worldName.substring(PREFIX_END.length());
        } else {
            return null;
        }

        try {
            LocalDateTime ldt = LocalDateTime.parse(stamp, NAME_FMT);
            return ldt.atZone(ZONE).withSecond(0).withNano(0);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String makeOverWorldName(ZonedDateTime t) {
        return PREFIX_OVER + NAME_FMT.format(t.toLocalDateTime());
    }

    private String makeOverWorld2Name(ZonedDateTime t) {
        return PREFIX_OVER_2 + NAME_FMT.format(t.toLocalDateTime());
    }

    private String makeOverWorld3Name(ZonedDateTime t) {
        return PREFIX_OVER_3 + NAME_FMT.format(t.toLocalDateTime());
    }

    private String makeNetherWorldName(ZonedDateTime t) {
        return PREFIX_NETHER + NAME_FMT.format(t.toLocalDateTime());
    }

    private String makeEndWorldName(ZonedDateTime t) {
        return PREFIX_END + NAME_FMT.format(t.toLocalDateTime());
    }

    private String miningWorldNameFor(World.Environment env) {
        if (env == World.Environment.NETHER)
            return currentNetherName;
        if (env == World.Environment.THE_END)
            return currentEndName;
        return currentOverName;
    }

    private MiningWorldType miningWorldTypeFor(World.Environment env) {
        if (env == World.Environment.NETHER)
            return MiningWorldType.NETHER;
        if (env == World.Environment.THE_END)
            return MiningWorldType.END;
        return MiningWorldType.OVERWORLD_1;
    }

    private String miningWorldNameFor(MiningWorldType type) {
        if (type == null)
            return null;
        return switch (type) {
            case OVERWORLD_1 -> currentOverName;
            case OVERWORLD_2 -> currentOver2Name;
            case OVERWORLD_3 -> currentOver3Name;
            case NETHER -> currentNetherName;
            case END -> currentEndName;
        };
    }

    private String currentMiningWorldNameFor(World world) {
        if (isMiningNetherWorld(world))
            return currentNetherName;
        if (isMiningEndWorld(world))
            return currentEndName;
        if (isMiningOverWorld2(world))
            return currentOver2Name;
        if (isMiningOverWorld3(world))
            return currentOver3Name;
        return currentOverName;
    }

    public boolean isCurrentMiningWorld(World world) {
        if (world == null)
            return false;
        String name = world.getName();
        return name.equals(currentOverName)
                || name.equals(currentOver2Name)
                || name.equals(currentOver3Name)
                || name.equals(currentNetherName)
                || name.equals(currentEndName);
    }

    private String vanillaWorldNameFor(World.Environment env) {
        if (env == World.Environment.NETHER)
            return getVanillaNetherName();
        if (env == World.Environment.THE_END)
            return getVanillaEndName();
        return getVanillaOverName();
    }

    // ===== 바닐라 월드 이름 =====
    private String getVanillaOverName() {
        return mainWorldName;
    }

    private String getVanillaNetherName() {
        return mainWorldName + "_nether";
    }

    private String getVanillaEndName() {
        return mainWorldName + "_the_end";
    }

    // ===== state yml save/load =====
    private void setLastResetInYml(ZonedDateTime t) {
        stateYml.set("last_reset", DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(t.toLocalDateTime()));
        saveState();
    }

    private void setPregeneratedForInYml(ZonedDateTime t) {
        stateYml.set("pregenerated_for", DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(t.toLocalDateTime()));
        saveState();
    }

    private void loadResetSchedule() {
        String dayName = stateYml.getString("reset.day", DEFAULT_RESET_DAY.name());
        DayOfWeek parsedDay = parseDayOfWeek(dayName);
        resetDay = parsedDay != null ? parsedDay : DEFAULT_RESET_DAY;

        String timeText = stateYml.getString("reset.time", DEFAULT_RESET_TIME.toString());
        try {
            resetTime = LocalTime.parse(timeText).withSecond(0).withNano(0);
        } catch (Exception ignored) {
            resetTime = DEFAULT_RESET_TIME;
        }

        saveResetSchedule();
    }

    private void saveResetSchedule() {
        stateYml.set("reset.day", resetDay.name());
        stateYml.set("reset.time", resetTime.toString());
        saveState();
    }

    private void setResetSchedule(DayOfWeek day, LocalTime time) {
        resetDay = day;
        resetTime = time.withSecond(0).withNano(0);
        saveResetSchedule();
        recalcTimesOnEnable();
        currentEndName = makeEndWorldName(currentWorldTime);
        ensureMiningWorldsExist(currentWorldTime);
        updateBossBar(ZonedDateTime.now(ZONE));
    }

    private DayOfWeek parseDayOfWeek(String raw) {
        if (raw == null)
            return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "mon", "monday", "월", "월요일" -> DayOfWeek.MONDAY;
            case "tue", "tuesday", "화", "화요일" -> DayOfWeek.TUESDAY;
            case "wed", "wednesday", "수", "수요일" -> DayOfWeek.WEDNESDAY;
            case "thu", "thursday", "목", "목요일" -> DayOfWeek.THURSDAY;
            case "fri", "friday", "금", "금요일" -> DayOfWeek.FRIDAY;
            case "sat", "saturday", "토", "토요일" -> DayOfWeek.SATURDAY;
            case "sun", "sunday", "일", "일요일" -> DayOfWeek.SUNDAY;
            default -> {
                try {
                    yield DayOfWeek.valueOf(s.toUpperCase(Locale.ROOT));
                } catch (Exception ignored) {
                    yield null;
                }
            }
        };
    }

    private String formatScheduleDay(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "월요일";
            case TUESDAY -> "화요일";
            case WEDNESDAY -> "수요일";
            case THURSDAY -> "목요일";
            case FRIDAY -> "금요일";
            case SATURDAY -> "토요일";
            case SUNDAY -> "일요일";
        };
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || "info".equalsIgnoreCase(args[0])) {
            sender.sendMessage("§a[MiningWorld] 초기화 일정: §f" + formatScheduleDay(resetDay) + " " + resetTime);
            sender.sendMessage("§a[MiningWorld] 현재 월드 기준: §f" + TITLE_FMT.format(currentWorldTime.toLocalDateTime()));
            sender.sendMessage("§a[MiningWorld] 다음 초기화: §f" + TITLE_FMT.format(nextResetTime.toLocalDateTime()));
            sender.sendMessage("§7현재 월드: " + currentOverName
                    + " / " + currentOver2Name
                    + " / " + currentOver3Name
                    + " / " + currentNetherName
                    + " / " + currentEndName);
            return true;
        }

        if ("set".equalsIgnoreCase(args[0])) {
            if (!sender.isOp() && !sender.hasPermission("rpgserver.miningworld.admin")) {
                sender.sendMessage("§c권한이 없습니다.");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage("§c사용법: /" + label + " set <요일> <HH:mm>");
                return true;
            }

            DayOfWeek day = parseDayOfWeek(args[1]);
            if (day == null) {
                sender.sendMessage("§c요일을 인식하지 못했습니다. 예: 금요일, friday, fri");
                return true;
            }

            LocalTime time;
            try {
                time = LocalTime.parse(args[2]).withSecond(0).withNano(0);
            } catch (Exception ex) {
                sender.sendMessage("§c시간은 HH:mm 형식으로 입력하세요. 예: 00:00");
                return true;
            }

            setResetSchedule(day, time);
            sender.sendMessage("§a마이닝월드 초기화 일정이 §f" + formatScheduleDay(day) + " " + time + "§a 로 변경되었습니다.");
            sender.sendMessage("§a다음 초기화: §f" + TITLE_FMT.format(nextResetTime.toLocalDateTime()));
            return true;
        }

        sender.sendMessage("§c사용법: /" + label + " info | /" + label + " set <요일> <HH:mm>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filterTabs(Arrays.asList("info", "set"), args[0]);
        }
        if (args.length == 2 && "set".equalsIgnoreCase(args[0])) {
            return filterTabs(Arrays.asList("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일"), args[1]);
        }
        if (args.length == 3 && "set".equalsIgnoreCase(args[0])) {
            return filterTabs(Arrays.asList("00:00", "12:00", "20:00"), args[2]);
        }
        return List.of();
    }

    private List<String> filterTabs(List<String> values, String prefix) {
        String p = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(p))
                result.add(value);
        }
        return result;
    }

    private void saveState() {
        try {
            stateYml.save(stateFile);
        } catch (IOException e) {
            plugin.getLogger().severe("mining_world_state.yml 저장 실패: " + e.getMessage());
        }
    }

    private ZonedDateTime parseZdt(String s) {
        if (s == null)
            return null;
        s = s.trim();
        if (s.isEmpty())
            return null;

        DateTimeFormatter[] fmts = new DateTimeFormatter[] {
                DateTimeFormatter.ISO_LOCAL_DATE_TIME, // 2025-12-22T06:00
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"), // 2025-12-22 06:00
                DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm") // 2025_12_22_06_00
        };

        for (DateTimeFormatter f : fmts) {
            try {
                LocalDateTime ldt = LocalDateTime.parse(s, f);
                return ldt.atZone(ZONE).withSecond(0).withNano(0);
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
