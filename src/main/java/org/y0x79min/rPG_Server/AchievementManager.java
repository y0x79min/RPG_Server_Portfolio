package org.y0x79min.rPG_Server;

import com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI;
import com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementFrameType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.util.*;

public class AchievementManager implements Listener {

    public static final String PROGRESS_DONATION = "donation";
    public static final String PROGRESS_MONSTER_KILL = "monsterKill";
    public static final String PROGRESS_TOWER_FLOOR = "towerFloor";
    public static final String PROGRESS_COMPLETE_SOUL = "completeSoul";
    public static final String PROGRESS_WEEKLY_BOSS_KILL = "weeklyBossKill";
    public static final String PROGRESS_BIG_FISH = "bigFish";
    public static final String PROGRESS_FOOD_EAT = "foodEat";
    public static final String PROGRESS_GOLD_BALANCE = "goldBalance";
    public static final String PROGRESS_SLOT_GOLD_SPENT = "slotGoldSpent";
    public static final String PROGRESS_LOG_BROKEN = "logBroken";
    public static final String PROGRESS_ORE_MINED = "oreMined";
    public static final String PROGRESS_VILLAGE_HEAL = "villageHeal";
    public static final String PROGRESS_AFK_TICKET_WIN = "afkTicketWin";
    public static final String PROGRESS_ATTENDANCE_COMPLETE = "attendanceComplete";
    public static final String PROGRESS_ESCAPE_CLEAR = "escapeClear";
    public static final String PROGRESS_HONEY_CLEAR = "honeyClear";
    public static final String PROGRESS_PYRAMID_CLEAR = "pyramidClear";
    public static final String PROGRESS_LUCKY_TICKET_WIN = "luckyTicketWin";
    public static final String PROGRESS_TREASURE_SCORE = "treasureScore";

    private static final UUID SERVER_BUILD_SECRET_NPC = UUID.fromString("19d4d280-456d-4961-a11d-b949ec205546");

    public static class AchievementDefinition {
        private final String id;

        // achievementProgress 안에서 실제로 읽고 쓸 키
        // 기본값은 id 그대로.
        // 후원 업적들은 donation, 헌터 업적들은 monsterKill 같이 공통 키를 사용.
        private final String progressKey;

        private final String name;
        private final String description;

        // 달성만 해도 항상 적용되는 보유효과
        private final BasicStats ownedEffect;

        // 장착했을 때만 적용되는 장착효과
        private final BasicStats equipEffect;

        private final int targetValue;
        private final String progressLabel;
        private final boolean hidden;
        private final boolean equipable;

        public AchievementDefinition(String id,
                String progressKey,
                String name,
                String description,
                BasicStats ownedEffect,
                BasicStats equipEffect,
                int targetValue,
                String progressLabel,
                boolean hidden,
                boolean equipable) {
            this.id = id;
            this.progressKey = (progressKey == null || progressKey.isBlank()) ? id : progressKey;
            this.name = name;
            this.description = description;
            this.ownedEffect = ownedEffect != null ? ownedEffect : new BasicStats();
            this.equipEffect = equipEffect != null ? equipEffect : new BasicStats();
            this.targetValue = Math.max(1, targetValue);
            this.progressLabel = (progressLabel == null || progressLabel.isBlank()) ? "진행도" : progressLabel;
            this.hidden = hidden;
            this.equipable = equipable;
        }

        public String getId() {
            return id;
        }

        public String getProgressKey() {
            return progressKey;
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return description;
        }

        public BasicStats getOwnedEffect() {
            return ownedEffect;
        }

        public BasicStats getEquipEffect() {
            return equipEffect;
        }

        public int getTargetValue() {
            return targetValue;
        }

        public String getProgressLabel() {
            return progressLabel;
        }

        public boolean isHidden() {
            return hidden;
        }

        public boolean isEquipable() {
            return equipable;
        }

        public boolean hasEquipEffect() {
            return !isStatsEmpty(equipEffect);
        }

        public boolean hasOwnedEffect() {
            return !isStatsEmpty(ownedEffect);
        }
    }

    final RPG_Server plugin;
    private final PlayerStateManager stateManager;
    private final PlayerYMLManager ymlManager;

    // 업적 정의: achievementId -> AchievementDefinition
    private final LinkedHashMap<String, AchievementDefinition> achievementDefinitions = new LinkedHashMap<>();

    public AchievementManager(RPG_Server plugin,
            PlayerStateManager stateManager,
            PlayerYMLManager ymlManager) {
        this.plugin = plugin;
        this.stateManager = stateManager;
        this.ymlManager = ymlManager;
        Bukkit.getPluginManager().registerEvents(this, plugin);

        // =========================
        // 업적 정의
        // =========================

        // 뉴비
        BasicStats newbieOwned = new BasicStats();
        newbieOwned.setAttack(1);

        BasicStats newbieEquip = new BasicStats();
        newbieEquip.setAttackPercent(10);

        BasicStats no = new BasicStats();

        defineAchievement(
                "FIRST_LOGIN",
                "§a뉴비",
                "서버에 처음 접속했습니다.",
                newbieOwned,
                newbieEquip,
                1,
                "접속",
                false,
                true);

        defineAchievement(
                "Water_pump",
                "물 순환의 비밀",
                "공원의 물이 어떻게 계속 나오는지 깨달았습니다.",
                newbieOwned,
                no,
                1,
                "깨달음",
                true,
                false);

        // =========================
        // 후원 업적
        // progressKey는 모두 donation
        // =========================

        // VIP 브론즈
        BasicStats vip1Owned = new BasicStats();
        vip1Owned.setExpGain(5);

        BasicStats vip1Equip = new BasicStats();
        vip1Equip.setExpGain(5);

        // VIP 실버
        BasicStats vip2Owned = new BasicStats();
        vip2Owned.setExpGain(10);

        BasicStats vip2Equip = new BasicStats();
        vip2Equip.setExpGain(10);

        // VIP 골드
        BasicStats vip3Owned = new BasicStats();
        vip3Owned.setExpGain(15);

        BasicStats vip3Equip = new BasicStats();
        vip3Equip.setExpGain(15);

        // VIP 다이아
        BasicStats vip4Owned = new BasicStats();
        vip4Owned.setExpGain(20);

        BasicStats vip4Equip = new BasicStats();
        vip4Equip.setExpGain(20);

        String bronzeVip = "§6Bronze §cVIP";
        String silverVip = "§fSilver §cVIP";
        String goldVip = "§eGold §cVIP";
        String diamondVip = "§bDiamond §cVIP";

        defineAchievement(
                "VIP_1",
                PROGRESS_DONATION,
                bronzeVip,
                "서버 운영을 후원한 플레이어입니다. (5,000원)",
                vip1Owned,
                vip1Equip,
                5000,
                "후원",
                false,
                true);

        defineAchievement(
                "VIP_2",
                PROGRESS_DONATION,
                silverVip,
                "서버 운영을 후원한 플레이어입니다. (50,000원)",
                vip2Owned,
                vip2Equip,
                50000,
                "후원",
                false,
                true);

        defineAchievement(
                "VIP_3",
                PROGRESS_DONATION,
                goldVip,
                "서버 운영을 후원한 플레이어입니다. (500,000원)",
                vip3Owned,
                vip3Equip,
                500000,
                "후원",
                false,
                true);

        defineAchievement(
                "VIP_4",
                PROGRESS_DONATION,
                diamondVip,
                "서버 운영을 후원한 플레이어입니다. (5,000,000원)",
                vip4Owned,
                vip4Equip,
                5000000,
                "후원",
                false,
                true);

        // =========================
        // 헌터 업적
        // progressKey는 모두 monsterKill
        // =========================

        BasicStats hunter1Owned = new BasicStats();
        hunter1Owned.setAttack(10);

        BasicStats hunter1Equip = new BasicStats();
        hunter1Equip.setMoveSpeed(5);

        BasicStats hunter2Owned = new BasicStats();
        hunter2Owned.setAttack(10);

        BasicStats hunter2Equip = new BasicStats();
        hunter2Equip.setMoveSpeed(7);

        BasicStats hunter3Owned = new BasicStats();
        hunter3Owned.setAttack(10);

        BasicStats hunter3Equip = new BasicStats();
        hunter3Equip.setMoveSpeed(10);

        BasicStats hunter4Owned = new BasicStats();
        hunter4Owned.setAttack(10);

        BasicStats hunter4Equip = new BasicStats();
        hunter4Equip.setMoveSpeed(15);

        defineAchievement(
                "HUNTER_1",
                PROGRESS_MONSTER_KILL,
                "§a초급 헌터",
                "몬스터를 100마리 사냥했습니다.",
                hunter1Owned,
                hunter1Equip,
                100,
                "몬스터 사냥",
                false,
                true);

        defineAchievement(
                "HUNTER_2",
                PROGRESS_MONSTER_KILL,
                "§b중급 헌터",
                "몬스터를 5,000마리 사냥했습니다.",
                hunter2Owned,
                hunter2Equip,
                5000,
                "몬스터 사냥",
                false,
                true);

        defineAchievement(
                "HUNTER_3",
                PROGRESS_MONSTER_KILL,
                "§6상급 헌터",
                "몬스터를 50,000마리 사냥했습니다.",
                hunter3Owned,
                hunter3Equip,
                50000,
                "몬스터 사냥",
                false,
                true);

        defineAchievement(
                "HUNTER_4",
                PROGRESS_MONSTER_KILL,
                "§c§l전설 헌터",
                "몬스터를 5,000,000마리 사냥했습니다.",
                hunter4Owned,
                hunter4Equip,
                5000000,
                "몬스터 사냥",
                false,
                true);

        BasicStats tower1Owned = new BasicStats();
        tower1Owned.setAttack(3);
        BasicStats tower1Equip = new BasicStats();
        tower1Equip.setMaxDamage(3);

        BasicStats tower2Owned = new BasicStats();
        tower2Owned.setAttack(10);
        BasicStats tower2Equip = new BasicStats();
        tower2Equip.setMaxDamage(5);

        BasicStats tower3Owned = new BasicStats();
        tower3Owned.setAttack(15);
        BasicStats tower3Equip = new BasicStats();
        tower3Equip.setMaxDamage(7);

        BasicStats tower4Owned = new BasicStats();
        tower4Owned.setAttack(20);
        BasicStats tower4Equip = new BasicStats();
        tower4Equip.setMaxDamage(10);

        defineAchievement(
                "TOWER_10",
                PROGRESS_TOWER_FLOOR,
                "§a초급 등반가",
                "시련을 겪고도 10층까지 클리어했습니다.",
                tower1Owned,
                tower1Equip,
                10,
                "최고층",
                false,
                true);

        defineAchievement(
                "TOWER_30",
                PROGRESS_TOWER_FLOOR,
                "§b중급 등반가",
                "시련을 겪고도 30층까지 클리어했습니다.",
                tower2Owned,
                tower2Equip,
                30,
                "최고층",
                false,
                true);

        defineAchievement(
                "TOWER_50",
                PROGRESS_TOWER_FLOOR,
                "§6고급 등반가",
                "시련을 겪고도 50층까지 클리어했습니다.",
                tower3Owned,
                tower3Equip,
                50,
                "최고층",
                false,
                true);

        defineAchievement(
                "TOWER_100",
                PROGRESS_TOWER_FLOOR,
                "§c§l전설 등반가",
                "시련을 겪고도 100층까지 클리어했습니다.",
                tower4Owned,
                tower4Equip,
                100,
                "최고층",
                false,
                true);

        BasicStats soulOwned = new BasicStats();
        soulOwned.setAttack(10);
        BasicStats soulFoodEquip = new BasicStats();
        soulFoodEquip.setAttack(10);
        BasicStats soulEaterEquip = new BasicStats();
        soulEaterEquip.setAttack(30);

        defineAchievement(
                "SOUL_GOURMET",
                PROGRESS_COMPLETE_SOUL,
                "§6영혼 미식가",
                "완전체 영혼을 100개 획득했습니다.",
                soulOwned,
                soulFoodEquip,
                100,
                "완전체 영혼 획득",
                false,
                true);

        defineAchievement(
                "SOUL_EATER",
                PROGRESS_COMPLETE_SOUL,
                "§c§l영혼 포식자",
                "완전체 영혼을 1,000개 획득했습니다.",
                soulOwned,
                soulEaterEquip,
                1000,
                "완전체 영혼 획득",
                false,
                true);

        BasicStats weeklyOwned = new BasicStats();
        weeklyOwned.setAttack(10);
        BasicStats weeklyKillerEquip = new BasicStats();
        weeklyKillerEquip.setBossMonsterDamage(10);
        BasicStats weeklySlayerEquip = new BasicStats();
        weeklySlayerEquip.setBossMonsterDamage(30);

        defineAchievement(
                "WEEKLY_BOSS_KILLER",
                PROGRESS_WEEKLY_BOSS_KILL,
                "§6주간보스 킬러",
                "주간보스를 10회 처치했습니다.",
                weeklyOwned,
                weeklyKillerEquip,
                10,
                "주간보스 처치",
                false,
                true);

        defineAchievement(
                "WEEKLY_BOSS_SLAUGHTERER",
                PROGRESS_WEEKLY_BOSS_KILL,
                "§c§l주간보스 학살자",
                "주간보스를 100회 처치했습니다.",
                weeklyOwned,
                weeklySlayerEquip,
                100,
                "주간보스 처치",
                false,
                true);

        BasicStats bigFishOwned = new BasicStats();
        bigFishOwned.setAttack(3);
        bigFishOwned.setMaxMana(50);
        BasicStats bigFishEquip = new BasicStats();
        bigFishEquip.setAccuracy(10);

        defineAchievement(
                "BIG_FISH_500",
                PROGRESS_BIG_FISH,
                "§b강태공",
                "월...월척이다!!",
                bigFishOwned,
                bigFishEquip,
                1,
                "500cm 이상 물고기",
                false,
                true);

        BasicStats foodOwned = new BasicStats();
        foodOwned.setDefense(10);
        BasicStats foodEquip = new BasicStats();
        foodEquip.setMaxHealth(50);

        defineAchievement(
                "FOOD_PIG",
                PROGRESS_FOOD_EAT,
                "§d돼지",
                "나는 잘먹어용",
                foodOwned,
                foodEquip,
                500,
                "음식 섭취",
                true,
                true);

        BasicStats goldRichOwned = new BasicStats();
        goldRichOwned.setNormalMonsterDamage(3);
        BasicStats goldRichEquip = new BasicStats();
        goldRichEquip.setNormalMonsterDamage(5);

        defineAchievement(
                "GOLD_RICH",
                PROGRESS_GOLD_BALANCE,
                "§6자산가",
                "50만 골드 보유",
                goldRichOwned,
                goldRichEquip,
                500000,
                "보유골드",
                false,
                true);

        BasicStats goldWealthyOwned = new BasicStats();
        goldWealthyOwned.setBossMonsterDamage(3);
        BasicStats goldWealthyEquip = new BasicStats();
        goldWealthyEquip.setBossMonsterDamage(5);

        defineAchievement(
                "GOLD_WEALTHY",
                PROGRESS_GOLD_BALANCE,
                "§e재력가",
                "500만 골드 보유",
                goldWealthyOwned,
                goldWealthyEquip,
                5000000,
                "보유골드",
                false,
                true);

        BasicStats buildSecretOwned = new BasicStats();
        buildSecretOwned.setExpGain(3);

        defineAchievement(
                "SERVER_BUILD_SECRET",
                "§6서버 건축의 비밀",
                "서버 건축의 비밀을 알아냈습니다.",
                buildSecretOwned,
                no,
                1,
                "비밀 발견",
                true,
                false);

        BasicStats moonWarmOwned = new BasicStats();
        moonWarmOwned.setAttack(1);
        moonWarmOwned.setHpRegen(5);

        defineAchievement(
                "MOON_TREE_WARM_CAMPFIRE",
                "§6달나무 따듯한 모닥불",
                "달나무 속 따듯한 모닥불에서 휴식",
                moonWarmOwned,
                no,
                1,
                "비밀 발견",
                true,
                false);

        BasicStats moonSoulOwned = new BasicStats();
        moonSoulOwned.setAttack(2);
        moonSoulOwned.setManaRegen(10);

        defineAchievement(
                "MOON_TREE_SOUL_CAMPFIRE",
                "§b달나무 영혼 모닥불",
                "달나무 속 영혼 모닥불에서 휴식",
                moonSoulOwned,
                no,
                1,
                "비밀 발견",
                true,
                false);

        BasicStats moonAirOwned = new BasicStats();
        moonAirOwned.setAttack(3);
        moonAirOwned.setExpGain(5);

        defineAchievement(
                "MOON_TREE_TOP_AIR",
                "§f달나무 윗 공기",
                "달나무의 정기가 충만합니다.",
                moonAirOwned,
                no,
                1,
                "비밀 발견",
                true,
                false);

        BasicStats gamblerOwned = new BasicStats();
        gamblerOwned.setGoldGain(1);
        defineAchievement("GAMBLER", PROGRESS_SLOT_GOLD_SPENT, "§6도박꾼",
                "슬롯머신에 골드 100만 이상 사용", gamblerOwned, no,
                1_000_000, "사용 골드", false, true);

        BasicStats lumberjackOwned = new BasicStats();
        lumberjackOwned.setExtraOreAmountRange(0.2);
        defineAchievement("LUMBERJACK", PROGRESS_LOG_BROKEN, "§a나무꾼",
                "종류와 관계없이 원목 10,000회 벌목", lumberjackOwned, no,
                10_000, "벌목", false, true);

        BasicStats minerOwned = new BasicStats();
        minerOwned.setExtraOreChance(1);
        defineAchievement("MINER", PROGRESS_ORE_MINED, "§7광부",
                "종류와 관계없이 원석 50,000회 채굴", minerOwned, no,
                50_000, "채굴", false, true);

        BasicStats patientOwned = new BasicStats();
        patientOwned.setHpRegen(5);
        defineAchievement("PATIENT", PROGRESS_VILLAGE_HEAL, "§c환자",
                "마을에서 치료 100회 받기", patientOwned, no,
                100, "치료", false, true);

        BasicStats adminAssaulterOwned = new BasicStats();
        adminAssaulterOwned.setAttack(1);
        BasicStats adminAssaulterEquip = new BasicStats();
        adminAssaulterEquip.setAttack(5);
        defineAchievement("ADMIN_ASSAULTER", PROGRESS_AFK_TICKET_WIN, "§4관리자 폭행범",
                "잠수 타격 보상에서 스킬 또는 펫 뽑기권 3회 획득",
                adminAssaulterOwned, adminAssaulterEquip, 3, "당첨", true, true);

        BasicStats attendanceOwned = new BasicStats();
        attendanceOwned.setMoveSpeed(1);
        BasicStats attendanceEquip = new BasicStats();
        attendanceEquip.setMoveSpeed(5);
        defineAchievement("PERFECT_ATTENDANCE", PROGRESS_ATTENDANCE_COMPLETE, "§e개근상",
                "출석 보상의 마지막 일자 달성", attendanceOwned, attendanceEquip,
                1, "완주", false, true);

        BasicStats partyQuestOwned = new BasicStats();
        partyQuestOwned.setAttack(1);
        defineAchievement("ESCAPEE", PROGRESS_ESCAPE_CLEAR, "§f탈옥수",
                "탈옥 파티 퀘스트 30회 클리어", partyQuestOwned, no,
                30, "클리어", false, true);
        defineAchievement("HONEY_BEE", PROGRESS_HONEY_CLEAR, "§e꿀벌",
                "꿀벌 파티 퀘스트 30회 클리어", partyQuestOwned, no,
                30, "클리어", false, true);
        defineAchievement("PYRAMID_ROBBER", PROGRESS_PYRAMID_CLEAR, "§6피라미드 도굴꾼",
                "피라미드 파티 퀘스트 30회 클리어", partyQuestOwned, no,
                30, "클리어", false, true);

        BasicStats luckyOwned = new BasicStats();
        luckyOwned.setLuck(2);
        BasicStats luckyEquip = new BasicStats();
        luckyEquip.setMoveSpeed(3);
        defineAchievement("LUCKY_PERSON", PROGRESS_LUCKY_TICKET_WIN, "§e행운아",
                "지정된 낮은 확률의 획득처에서 스킬 또는 펫 뽑기권 30회 당첨",
                luckyOwned, luckyEquip, 30, "당첨", true, true);

        BasicStats treasureOwned = new BasicStats();
        treasureOwned.setLuck(2);
        BasicStats treasureEquip = new BasicStats();
        treasureEquip.setMoveSpeed(3);
        defineAchievement("TREASURE_HUNTER", PROGRESS_TREASURE_SCORE, "§6보물 사냥꾼",
                "보물상자 개봉 및 보물거미 처치 점수 500 달성",
                treasureOwned, treasureEquip, 500, "보물 점수", true, true);

        // 게임마스터
        BasicStats adminOwned = new BasicStats();
        adminOwned.setExpGain(35);

        BasicStats adminEquip = new BasicStats();
        adminEquip.setMoveSpeed(100);

        defineAchievement(
                "ADMIN",
                "§4§l관리자",
                "이 서버의 관리자",
                adminOwned,
                adminEquip,
                1,
                "관리자",
                true,
                true);
    }

    // 기존 방식 유지용.
    // progressKey를 따로 안 주면 achievementProgress에는 id 그대로 저장됨.
    private void defineAchievement(String id,
            String name,
            String description,
            BasicStats ownedEffect,
            BasicStats equipEffect,
            int targetValue,
            String progressLabel,
            boolean hidden,
            boolean equipable) {
        defineAchievement(
                id,
                id,
                name,
                description,
                ownedEffect,
                equipEffect,
                targetValue,
                progressLabel,
                hidden,
                equipable);
    }

    // 새 방식.
    // VIP_1~VIP_4는 progressKey = donation
    // HUNTER_1~HUNTER_4는 progressKey = monsterKill
    private void defineAchievement(String id,
            String progressKey,
            String name,
            String description,
            BasicStats ownedEffect,
            BasicStats equipEffect,
            int targetValue,
            String progressLabel,
            boolean hidden,
            boolean equipable) {
        achievementDefinitions.put(id, new AchievementDefinition(
                id,
                progressKey,
                name,
                description,
                ownedEffect,
                equipEffect,
                targetValue,
                progressLabel,
                hidden,
                equipable));
    }

    public AchievementDefinition getAchievementDefinition(String id) {
        return achievementDefinitions.get(id);
    }

    public Collection<AchievementDefinition> getAllDefinitions() {
        return achievementDefinitions.values();
    }

    @EventHandler(ignoreCancelled = true)
    public void onResourceBlockBreak(BlockBreakEvent event) {
        Material type = event.getBlock().getType();
        if (EnhanceInfo.Res.WOOD.matches(type)) {
            addProgressByKey(event.getPlayer(), PROGRESS_LOG_BROKEN, 1);
            return;
        }
        if (type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS) {
            addProgressByKey(event.getPlayer(), PROGRESS_ORE_MINED, 1);
        }
    }

    // 업적 강제 추가 함수
    public void addAchievement(Player player, String achievementId) {
        if (player == null)
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        AchievementDefinition def = achievementDefinitions.get(achievementId);
        if (def == null)
            return;
        if (state.getAchievementIds().contains(achievementId))
            return;

        int before = state.getAchievementProgress().getOrDefault(def.getProgressKey(), 0);
        int after = Math.max(before, def.getTargetValue());
        state.getAchievementProgress().put(def.getProgressKey(), after);

        completeAllReachedAchievements(player, state, def.getProgressKey(), after);
    }

    // 기존 코드 호환용.
    // addProgress(player, "FIRST_LOGIN", 1) 같은 기존 호출은 그대로 사용 가능.
    // 단, 실제 저장 키는 def.getProgressKey() 기준으로 들어감.
    public void addProgress(Player player, String achievementId, int amount) {
        if (player == null)
            return;
        if (amount <= 0)
            return;

        AchievementDefinition def = achievementDefinitions.get(achievementId);
        if (def == null)
            return;

        addProgressByKey(player, def.getProgressKey(), amount);
    }

    // 새 공통 진행도 증가 함수.
    // 후원: addProgressByKey(player, AchievementManager.PROGRESS_DONATION, amount)
    // 몬스터킬: addProgressByKey(player, AchievementManager.PROGRESS_MONSTER_KILL, 1)
    public void addProgressByKey(Player player, String progressKey, int amount) {
        if (player == null)
            return;
        if (progressKey == null || progressKey.isBlank())
            return;
        if (amount <= 0)
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        int before = state.getAchievementProgress().getOrDefault(progressKey, 0);

        int after;
        if ((long) before + amount > Integer.MAX_VALUE) {
            after = Integer.MAX_VALUE;
        } else {
            after = before + amount;
        }

        state.getAchievementProgress().put(progressKey, after);

        boolean completedAny = completeAllReachedAchievements(player, state, progressKey, after);

        if (!completedAny) {
            ymlManager.save(player, state);
        }
    }

    public void setProgressAtLeast(Player player, String progressKey, int value) {
        if (player == null)
            return;
        if (progressKey == null || progressKey.isBlank())
            return;
        if (value <= 0)
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        int before = state.getAchievementProgress().getOrDefault(progressKey, 0);
        if (value <= before)
            return;

        state.getAchievementProgress().put(progressKey, value);

        boolean completedAny = completeAllReachedAchievements(player, state, progressKey, value);
        if (!completedAny) {
            ymlManager.save(player, state);
        }
    }

    public void setProgressValue(Player player, String progressKey, int value) {
        if (player == null)
            return;
        if (progressKey == null || progressKey.isBlank())
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        int after = Math.max(0, value);
        int before = state.getAchievementProgress().getOrDefault(progressKey, 0);
        if (before == after)
            return;

        state.getAchievementProgress().put(progressKey, after);

        boolean completedAny = completeAllReachedAchievements(player, state, progressKey, after);
        if (!completedAny) {
            ymlManager.save(player, state);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodEat(PlayerItemConsumeEvent e) {
        ItemStack item = e.getItem();
        if (item == null || !item.getType().isEdible())
            return;
        addProgressByKey(e.getPlayer(), PROGRESS_FOOD_EAT, 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSecretNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!SERVER_BUILD_SECRET_NPC.equals(e.getRightClicked().getUniqueId()))
            return;
        addAchievement(e.getPlayer(), "SERVER_BUILD_SECRET");
    }

    @EventHandler(ignoreCancelled = true)
    public void onSecretLocationMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        Location from = e.getFrom();
        if (to == null)
            return;
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        if (!"world".equalsIgnoreCase(to.getWorld().getName()))
            return;

        Player player = e.getPlayer();
        if (isNearSecretLocation(to, 101.5, 50.0, 10.45, 2.0, 2.0)) {
            addAchievement(player, "MOON_TREE_WARM_CAMPFIRE");
        }
        if (isNearSecretLocation(to, 102.5, 70.0, 10.45, 2.0, 2.0)) {
            addAchievement(player, "MOON_TREE_SOUL_CAMPFIRE");
        }
        if (isNearSecretLocation(to, 95.5, 170.0, 13.5, 0.5, 1.0)) {
            addAchievement(player, "MOON_TREE_TOP_AIR");
        }
    }

    private boolean isNearSecretLocation(Location loc, double x, double y, double z, double xzTolerance,
            double yTolerance) {
        return Math.abs(loc.getX() - x) <= xzTolerance
                && Math.abs(loc.getZ() - z) <= xzTolerance
                && Math.abs(loc.getY() - y) <= yTolerance;
    }

    private boolean completeAllReachedAchievements(Player player, PlayerState state, String progressKey,
            int progressValue) {
        boolean completedAny = false;

        for (AchievementDefinition def : achievementDefinitions.values()) {
            if (def == null)
                continue;
            if (!progressKey.equals(def.getProgressKey()))
                continue;
            if (state.getAchievementIds().contains(def.getId()))
                continue;

            if (progressValue >= def.getTargetValue()) {
                completeAchievement(player, state, def);
                completedAny = true;
            }
        }

        return completedAny;
    }

    public void setEquippedAchievement(Player player, String achievementId) {
        if (player == null)
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        if (achievementId == null || achievementId.isBlank()) {
            state.setEquippedAchievementId(null);
            ymlManager.save(player, state);
            stateManager.recalcAll(player);
            refreshCustomNameDisplay(player);
            return;
        }

        if (!state.getAchievementIds().contains(achievementId))
            return;

        AchievementDefinition def = achievementDefinitions.get(achievementId);
        if (def == null)
            return;
        if (!def.isEquipable())
            return;

        state.setEquippedAchievementId(achievementId);
        ymlManager.save(player, state);
        stateManager.recalcAll(player);
        refreshCustomNameDisplay(player);

        if ("HUNTER_1".equals(achievementId) && plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.HUNTER_1_EQUIP);
        }
    }

    private void refreshCustomNameDisplay(Player player) {
        if (player == null || !player.isOnline())
            return;

        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;

            try {
                if (plugin.getPlayerInfoManager().getNameDisplayUtil() != null) {
                    plugin.getPlayerInfoManager().getNameDisplayUtil().refresh(player);
                }
            } catch (Exception ignored) {
            }
        });
    }

    public void validateEquippedAchievement(Player player) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        String equippedId = state.getEquippedAchievementId();
        if (equippedId == null || equippedId.isBlank())
            return;

        AchievementDefinition def = achievementDefinitions.get(equippedId);
        if (def == null || !def.isEquipable() || !state.getAchievementIds().contains(equippedId)) {
            state.setEquippedAchievementId(null);
            ymlManager.save(player, state);
        }
    }

    public AchievementDefinition getEquippedAchievement(Player player) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return null;

        String equippedId = state.getEquippedAchievementId();
        if (equippedId == null || equippedId.isBlank())
            return null;

        AchievementDefinition def = achievementDefinitions.get(equippedId);
        if (def == null || !def.isEquipable())
            return null;
        if (!state.getAchievementIds().contains(equippedId))
            return null;

        return def;
    }

    public boolean isAchievementEquipped(Player player, String achievementId) {
        if (achievementId == null || achievementId.isBlank())
            return false;
        AchievementDefinition equipped = getEquippedAchievement(player);
        return equipped != null && achievementId.equals(equipped.getId());
    }

    public int getCurrentProgress(Player player, String achievementId) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return 0;

        AchievementDefinition def = achievementDefinitions.get(achievementId);
        if (def == null)
            return 0;

        int progress = state.getAchievementProgress().getOrDefault(def.getProgressKey(), 0);
        return Math.min(progress, def.getTargetValue());
    }

    public List<AchievementDefinition> getCompletedAchievements(Player player) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        List<AchievementDefinition> out = new ArrayList<>();
        if (state == null)
            return out;

        for (String id : state.getAchievementIds()) {
            AchievementDefinition def = achievementDefinitions.get(id);
            if (def != null)
                out.add(def);
        }
        return out;
    }

    public List<AchievementDefinition> getVisibleUncompletedAchievements(Player player) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        List<AchievementDefinition> out = new ArrayList<>();
        if (state == null)
            return out;

        for (AchievementDefinition def : achievementDefinitions.values()) {
            if (state.getAchievementIds().contains(def.getId()))
                continue;
            if (def.isHidden())
                continue;
            out.add(def);
        }

        return out;
    }

    private void completeAchievement(Player player, PlayerState state, AchievementDefinition def) {
        String achievementId = def.getId();
        if (state.getAchievementIds().contains(achievementId))
            return;

        state.getAchievementIds().add(achievementId);

        int before = state.getAchievementProgress().getOrDefault(def.getProgressKey(), 0);
        int after = Math.max(before, def.getTargetValue());
        state.getAchievementProgress().put(def.getProgressKey(), after);

        state.getAchievementAchievedAt().put(achievementId, System.currentTimeMillis());

        ymlManager.save(player, state);
        stateManager.recalcAll(player);

        showToast(player, def.getName() + "\n달성!");
        player.sendMessage("§8[§6업적§8] §7: §f" + def.getName() + " §a달성!");
    }

    private void showToast(Player player, String text) {
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("UltimateAdvancementAPI")) {
                UltimateAdvancementAPI.getInstance(plugin).displayCustomToast(
                        player,
                        new ItemStack(Material.WRITABLE_BOOK),
                        text,
                        AdvancementFrameType.TASK);
                return;
            }
        } catch (Throwable ignored) {
        }

        player.sendTitle("§6§l업적", "§f" + text.replace("\n", " "), 5, 45, 10);
    }

    // 달성만 해도 항상 적용되는 총 보유효과
    public BasicStats getTotalOwnedAchievementEffect(Player player) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        BasicStats total = new BasicStats();
        if (state == null)
            return total;

        for (String id : state.getAchievementIds()) {
            AchievementDefinition def = achievementDefinitions.get(id);
            if (def != null && def.getOwnedEffect() != null) {
                total.add(def.getOwnedEffect());
            }
        }

        return total;
    }

    // 현재 장착 중인 업적의 장착효과
    public BasicStats getEquippedAchievementEffect(Player player) {
        BasicStats total = new BasicStats();

        AchievementDefinition equipped = getEquippedAchievement(player);
        if (equipped == null)
            return total;

        if (equipped.getEquipEffect() != null) {
            total.add(equipped.getEquipEffect());
        }

        return total;
    }

    // 기존 코드 호환용: 보유효과 + 장착효과 둘 다 합산 반환
    public BasicStats getTotalAchievementEffect(Player player) {
        BasicStats total = new BasicStats();
        total.add(getTotalOwnedAchievementEffect(player));
        total.add(getEquippedAchievementEffect(player));
        return total;
    }

    public String buildOwnedEffectLore(AchievementDefinition def) {
        if (def == null || !def.hasOwnedEffect()) {
            return "보유효과: 없음";
        }

        return "보유효과: " + formatStats(def.getOwnedEffect());
    }

    public String buildEquipEffectLore(AchievementDefinition def) {
        if (def == null || !def.hasEquipEffect()) {
            return "장착효과: 없음";
        }

        return "장착효과: " + formatStats(def.getEquipEffect());
    }

    private static boolean isStatsEmpty(BasicStats stats) {
        if (stats == null)
            return true;

        return stats.getAttack() == 0
                && stats.getAttackPercent() == 0
                && stats.getCritChance() == 0
                && stats.getCritDamage() == 0
                && stats.getMinDamage() == 0
                && stats.getMaxDamage() == 0
                && stats.getMoveSpeed() == 0
                && stats.getAttackSpeed() == 0
                && stats.getMaxHealth() == 0
                && stats.getDefense() == 0
                && stats.getHpRegen() == 0
                && stats.getMaxMana() == 0
                && stats.getManaRegen() == 0
                && stats.getExpGain() == 0
                && stats.getExtraOreChance() == 0
                && stats.getExtraOreAmountRange() == 0
                && stats.getAccuracy() == 0
                && stats.getEvasion() == 0
                && stats.getNormalMonsterDamage() == 0
                && stats.getBossMonsterDamage() == 0
                && stats.getBasicAttackDamage() == 0
                && stats.getSkillAttackDamage() == 0
                && stats.getPetDamagePercent() == 0
                && stats.getPetSkillCooldownReduction() == 0
                && stats.getGoldGain() == 0
                && stats.getLuck() == 0
                && stats.getSkillCooldownReductionSeconds() == 0;
    }

    private static String formatStats(BasicStats stats) {
        List<String> parts = new ArrayList<>();

        if (stats.getAttack() != 0)
            parts.add("공격력 +" + trimDouble(stats.getAttack()));
        if (stats.getAttackPercent() != 0)
            parts.add("공격력퍼센트 +" + trimDouble(stats.getAttackPercent()));
        if (stats.getCritChance() != 0)
            parts.add("치명타확률 +" + trimDouble(stats.getCritChance()));
        if (stats.getCritDamage() != 0)
            parts.add("치명타피해 +" + trimDouble(stats.getCritDamage()));
        if (stats.getMinDamage() != 0)
            parts.add("최소데미지 +" + trimDouble(stats.getMinDamage()));
        if (stats.getMaxDamage() != 0)
            parts.add("최대데미지 +" + trimDouble(stats.getMaxDamage()));
        if (stats.getMoveSpeed() != 0)
            parts.add("이동속도 +" + trimDouble(stats.getMoveSpeed()));
        if (stats.getAttackSpeed() != 0)
            parts.add("공격속도 +" + trimDouble(stats.getAttackSpeed()));
        if (stats.getMaxHealth() != 0)
            parts.add("최대체력 +" + trimDouble(stats.getMaxHealth()));
        if (stats.getDefense() != 0)
            parts.add("방어력 +" + trimDouble(stats.getDefense()));
        if (stats.getHpRegen() != 0)
            parts.add("체력재생 +" + trimDouble(stats.getHpRegen()));
        if (stats.getMaxMana() != 0)
            parts.add("최대마나 +" + trimDouble(stats.getMaxMana()));
        if (stats.getManaRegen() != 0)
            parts.add("마나재생 +" + trimDouble(stats.getManaRegen()));
        if (stats.getExpGain() != 0)
            parts.add("경험치 +" + trimDouble(stats.getExpGain()));
        if (stats.getExtraOreChance() != 0)
            parts.add("추가광물확률 +" + trimDouble(stats.getExtraOreChance()));
        if (stats.getExtraOreAmountRange() != 0)
            parts.add("추가광물량 +" + trimDouble(stats.getExtraOreAmountRange()));
        if (stats.getAccuracy() != 0)
            parts.add("명중 +" + trimDouble(stats.getAccuracy()));
        if (stats.getEvasion() != 0)
            parts.add("회피 +" + trimDouble(stats.getEvasion()));
        if (stats.getNormalMonsterDamage() != 0)
            parts.add("일반몬스터데미지 +" + trimDouble(stats.getNormalMonsterDamage()) + "%");
        if (stats.getBossMonsterDamage() != 0)
            parts.add("보스몬스터데미지 +" + trimDouble(stats.getBossMonsterDamage()) + "%");
        if (stats.getBasicAttackDamage() != 0)
            parts.add("기본공격데미지 +" + trimDouble(stats.getBasicAttackDamage()) + "%");
        if (stats.getSkillAttackDamage() != 0)
            parts.add("스킬공격데미지 +" + trimDouble(stats.getSkillAttackDamage()) + "%");
        if (stats.getPetDamagePercent() != 0)
            parts.add("펫데미지 +" + trimDouble(stats.getPetDamagePercent()) + "%");
        if (stats.getPetSkillCooldownReduction() != 0)
            parts.add("펫스킬쿨타임감소 +" + trimDouble(stats.getPetSkillCooldownReduction()) + "%");
        if (stats.getGoldGain() != 0)
            parts.add("골드획득량 +" + trimDouble(stats.getGoldGain()) + "%");
        if (stats.getLuck() != 0)
            parts.add("행운 +" + trimDouble(stats.getLuck()));
        if (stats.getSkillCooldownReductionSeconds() != 0)
            parts.add("스킬쿨타임감소 +" + trimDouble(stats.getSkillCooldownReductionSeconds()) + "초");

        if (parts.isEmpty())
            return "없음";
        return String.join(", ", parts);
    }

    private static String trimDouble(double value) {
        if (Math.floor(value) == value) {
            return String.valueOf((long) value);
        }

        return String.valueOf(value);
    }

    public void addProgressByKey(UUID uuid, String progressKey, int amount) {
        if (uuid == null)
            return;
        if (progressKey == null || progressKey.isBlank())
            return;
        if (amount <= 0)
            return;

        Player online = plugin.getServer().getPlayer(uuid);

        if (online != null && online.isOnline()) {
            addProgressByKey(online, progressKey, amount);
            return;
        }

        PlayerState state = ymlManager.loadOrCreate(uuid);
        if (state == null)
            return;

        int before = state.getAchievementProgress().getOrDefault(progressKey, 0);

        int after;
        if ((long) before + amount > Integer.MAX_VALUE) {
            after = Integer.MAX_VALUE;
        } else {
            after = before + amount;
        }

        state.getAchievementProgress().put(progressKey, after);

        completeAllReachedAchievementsOffline(state, progressKey, after);

        ymlManager.save(uuid, state);
    }

    public void setProgressValue(UUID uuid, String progressKey, int value) {
        if (uuid == null)
            return;
        if (progressKey == null || progressKey.isBlank())
            return;

        Player online = plugin.getServer().getPlayer(uuid);
        if (online != null && online.isOnline()) {
            setProgressValue(online, progressKey, value);
            return;
        }

        PlayerState state = ymlManager.loadOrCreate(uuid);
        if (state == null)
            return;

        int after = Math.max(0, value);
        int before = state.getAchievementProgress().getOrDefault(progressKey, 0);
        if (before == after)
            return;

        state.getAchievementProgress().put(progressKey, after);
        completeAllReachedAchievementsOffline(state, progressKey, after);
        ymlManager.save(uuid, state);
    }

    private boolean completeAllReachedAchievementsOffline(PlayerState state, String progressKey, int progressValue) {
        boolean completedAny = false;

        for (AchievementDefinition def : achievementDefinitions.values()) {
            if (def == null)
                continue;
            if (!progressKey.equals(def.getProgressKey()))
                continue;
            if (state.getAchievementIds().contains(def.getId()))
                continue;

            if (progressValue >= def.getTargetValue()) {
                state.getAchievementIds().add(def.getId());

                int before = state.getAchievementProgress().getOrDefault(def.getProgressKey(), 0);
                int after = Math.max(before, def.getTargetValue());
                state.getAchievementProgress().put(def.getProgressKey(), after);

                state.getAchievementAchievedAt().put(def.getId(), System.currentTimeMillis());
                completedAny = true;
            }
        }

        return completedAny;
    }

}
