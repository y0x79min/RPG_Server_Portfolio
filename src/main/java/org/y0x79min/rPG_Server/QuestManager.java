package org.y0x79min.rPG_Server;

import com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI;
import com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementFrameType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.y0x79min.rPG_Server.bosschallenge.BossChallengeManager;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class QuestManager implements Listener {

    private static final String PREFIX = "§7[§6퀘스트§7]§f ";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DESCRIPTION_WRAP_WIDTH = 20;

    private final RPG_Server plugin;
    private final Map<Integer, Quest> quests = new LinkedHashMap<>();
    private final java.util.Set<UUID> completing = ConcurrentHashMap.newKeySet();

    public QuestManager(RPG_Server plugin) {
        this.plugin = plugin;
        registerQuests();
    }

    public enum QuestAction {
        MINING_WORLD_MOVE,
        RESOURCE_ENHANCE,
        HOSTILE_MONSTER_KILL,
        MINING_HOME_SET,
        MINING_HOME_USE,
        ENERGY_ENHANCE,
        BOSS_SOUL_GAIN,
        SKILL_DRAW,
        PET_DRAW,
        PET_SUMMON,
        PET_RIDE,
        PET_SKILL_ATTACK,
        DIAMOND_RESOURCE_ENHANCE,
        NETHER_RESOURCE_ENHANCE,
        TOWER_FLOOR_VISIT,
        TOWER_FLOOR_2_REACHED,
        FIELD_BOSS_DAMAGE,
        TOWER_FLOOR_CLEAR,
        BOSS_CHALLENGE_CLEAR_OR_VIEW,
        EQUIPMENT_REPAIR,
        FARM_OAK_SAPLING,
        VISIT_OTHER_FARM,
        FARM_PUBLIC,
        RESOURCE_FIREWORK_STAGE,
        TRADE_REQUEST,
        FISH_SELL_30_TROPICAL,
        ATTENDANCE_CLAIM,
        NORMAL_TREASURE_OPEN,
        HUNTER_1_EQUIP,
        LEVEL_REACHED,
        ABILITY_RESET,
        SKILL_USE,
        NORMAL_SKILL_LEVEL_2,
        VOTE_REWARD
    }

    private enum ProgressMode {
        STORED,
        PLAYER_LEVEL
    }

    private record Reward(long gold, int exp, int energy, int skillTickets, int petTickets, int abilityPoints,
            String display) {
        void give(RPG_Server plugin, Player player) {
            if (gold > 0)
                plugin.getPlayerInfoManager().addMoney(player, gold);
            if (energy > 0)
                plugin.getPlayerInfoManager().addEnergyPoints(player, energy);
            if (skillTickets > 0)
                plugin.getPlayerInfoManager().addSkillDrawTickets(player, skillTickets);
            if (petTickets > 0)
                plugin.getPlayerInfoManager().addPetDrawTickets(player, petTickets);
            if (abilityPoints > 0)
                plugin.getPlayerInfoManager().addAbilityPoints(player, abilityPoints);
            if (exp > 0)
                plugin.getPlayerStateManager().addExp(player, exp);
        }
    }

    private record Quest(
            int number,
            String name,
            String actionText,
            QuestAction action,
            int target,
            List<String> description,
            Reward reward,
            int nextNumber,
            ProgressMode progressMode) {
    }

    private void registerQuests() {
        quest(1, "초보자 퀘스트: 야생 이동", "야생 이동", QuestAction.MINING_WORLD_MOVE, 1,
                "통합메뉴 -> 야생이동 -> 오버월드1·2·3 중 하나",
                reward(100, 100, 0, 0, 0, "§f100§e💰§f, 100exp"), 2);
        quest(2, "초보자 퀘스트: 장비 자원 강화", "아무 장비 자원 강화", QuestAction.RESOURCE_ENHANCE, 3, null,
                reward(200, 100, 0, 0, 0, "§f200§e💰§f, 100exp"), 3);
        quest(3, "초보자 퀘스트: 몬스터 사냥", "적대적 몬스터 사냥", QuestAction.HOSTILE_MONSTER_KILL, 5, null,
                reward(0, 100, 1, 0, 0, "§f에너지 1§e⚡§f, 100exp"), 4);
        quest(4, "초보자 퀘스트: 셋 홈 사용하기", "/sh 명령어 사용", QuestAction.MINING_HOME_SET, 1,
                "/sh 명령어를 실행한 위치를 저장해둡니다.",
                reward(0, 50, 0, 0, 0, "§f50exp"), 5);
        quest(5, "초보자 퀘스트: 홈 사용하기", "/h 명령어 사용", QuestAction.MINING_HOME_USE, 1,
                "/h 명령어 사용시 셋 홈으로 저장된 위치로 이동합니다.",
                reward(0, 50, 0, 0, 0, "§f50exp"), 6);
        quest(6, "초보자 퀘스트: 장비 에너지 강화", "아무 장비 에너지 강화", QuestAction.ENERGY_ENHANCE, 1, null,
                reward(0, 100, 0, 1, 0, "§f스킬뽑기권 1§c📖, 100exp"), 7);
        quest(7, "초보자 퀘스트: 스킬 뽑기", "스킬 뽑기", QuestAction.SKILL_DRAW, 1,
                "위치: 마을의 지붕에 책이 있는 건물로 가서 스킬을 뽑으세요.",
                reward(0, 100, 0, 0, 1, "§f펫뽑기권 1§e🐤§f, 100exp"), 8);
        quest(8, "초보자 퀘스트: 펫 뽑기", "펫 뽑기", QuestAction.PET_DRAW, 1,
                "위치: 마을의 지붕에 뼈다귀가 있는 건물",
                reward(0, 100, 0, 0, 0, "§f100exp"), 9);
        quest(9, "초보자 퀘스트: 펫 소환", "획득한 펫을 소환하기", QuestAction.PET_SUMMON, 1,
                "통합메뉴→펫관리→보유 펫클릭→소환",
                reward(0, 100, 0, 0, 0, "§f100exp"), 10);
        quest(10, "초보자 퀘스트: 펫 라이딩", "펫을 우클릭해 라이딩 하기", QuestAction.PET_RIDE, 1, null,
                reward(0, 100, 0, 0, 0, "§f100exp"), 11);
        quest(11, "초보자 퀘스트: 펫과 싸우기", "펫 스킬 [침 뱉기]로 공격", QuestAction.PET_SKILL_ATTACK, 1,
                "펫 스킬은 플레이어의 직접 타격 시 발동",
                reward(0, 100, 0, 0, 0, "§f100exp"), 12);
        quest(12, "초보자 퀘스트: 장비 자원 강화 중급", "다이아 강화 1회하기", QuestAction.DIAMOND_RESOURCE_ENHANCE, 1, null,
                reward(0, 200, 0, 0, 0, "§f200exp"), 13);
        quest(13, "초보자 퀘스트: 시련의 탑1", "시련의 탑 1층 구경하기", QuestAction.TOWER_FLOOR_VISIT, 1,
                "위치: 마을 중앙 다리 건너서 중앙 높은 탑",
                reward(0, 100, 0, 0, 0, "§f100exp"), 14);
        quest(14, "초보자 퀘스트: 보스 챌린지", "이지 좀비킹 구경", QuestAction.BOSS_CHALLENGE_CLEAR_OR_VIEW, 1,
                "위치: 마을 강 건너서 왼쪽 해골 성",
                reward(0, 100, 0, 0, 0, "§f100exp"), 15);
        quest(15, "초보자 퀘스트: 내구도 수리", "내구도 수리하기", QuestAction.EQUIPMENT_REPAIR, 1,
                "마을 나무에서 나와 바로 왼쪽 건물에서 수리가능",
                reward(100, 100, 0, 0, 0, "§f100§e💰§f, 100exp"), 16);
        quest(16, "초보자 퀘스트: 장비 자원 강화 심화", "아무 장비 자원 강화", QuestAction.RESOURCE_ENHANCE, 10, null,
                reward(200, 300, 0, 0, 0, "§f200§e💰§f, 300exp"), 17);
        quest(17, "초보자 퀘스트: 팜 꾸미기", "내 팜에서 참나무 묘목 심기", QuestAction.FARM_OAK_SAPLING, 1,
                "통합메뉴→내 팜으로 이동",
                reward(0, 100, 0, 0, 0, "§f100exp"), 18);
        quest(18, "초보자 퀘스트: 팜 놀러가기", "다른 유저 팜 이동", QuestAction.VISIT_OTHER_FARM, 1,
                "통합메뉴→다른 유저 팜 이동",
                reward(0, 100, 0, 0, 0, "§f100exp"), 19);
        quest(19, "초보자 퀘스트: 팜 공개 하기", "내 팜을 모든 유저에게 공개", QuestAction.FARM_PUBLIC, 1,
                "통합메뉴→내 팜 관리→팜 공개 범위 설정을 모든 유저에게 공개\n화이트리스트 유저가 아니면 내 팜을 훼손하지 못합니다.",
                reward(0, 200, 0, 0, 0, "§f100exp"), 20);
        quest(20, "초보자 퀘스트: 자원 폭죽", "자원 폭죽 경험하기", QuestAction.RESOURCE_FIREWORK_STAGE, 4,
                "레벨범위 몬스터 사냥시 일정확률로 자원이 엄청 드랍되는 폭죽이 터집니다",
                reward(500, 200, 0, 0, 0, "§f500§e💰§f, 100exp"), 21);
        quest(21, "초보자 퀘스트: 낚시", "등급 무관 30cm 이상 열대어 판매", QuestAction.FISH_SELL_30_TROPICAL, 1,
                "마을 폭포 부근 건물의 npc 우클릭해 열대어 판매 가능",
                reward(500, 200, 0, 0, 0, "§f500§e💰§f, 100exp"), 22);
        quest(22, "초보자 퀘스트: 출석체크", "이번달 출석 일자", QuestAction.ATTENDANCE_CLAIM, 1,
                "통합메뉴→출석체크",
                reward(1000, 300, 0, 0, 0, "§f1000§e💰§f, 100exp"), 23);
        quest(23, "초보자 퀘스트: 시련의 탑1 클리어", "시련의 탑 2층 도달", QuestAction.TOWER_FLOOR_2_REACHED, 1,
                "1층을 클리어하면 2층으로 이동합니다.",
                reward(0, 500, 0, 0, 0, "§f500exp"), 24);
        quest(24, "초보자 퀘스트: 장비 자원강화 마무리", "네더강화하기", QuestAction.NETHER_RESOURCE_ENHANCE, 1,
                "시련의탑 보상으로 네더로 장비강화 하라고해",
                reward(0, 500, 0, 0, 0, "§f300exp"), 25);
        quest(25, "초보자 퀘스트: 몬스터 사냥 심화", "적대적 몬스터 사냥", QuestAction.HOSTILE_MONSTER_KILL, 30, null,
                reward(0, 500, 0, 0, 0, "§f300exp"), 26);
        quest(26, "초보자 퀘스트: 일반 보물상자", "일반 보물상자 1회 오픈", QuestAction.NORMAL_TREASURE_OPEN, 1,
                "통합메뉴 - 보물상자 이벤트 - 일반 보물상자 오픈 또는 10회오픈",
                reward(0, 500, 0, 0, 0, "§f300exp"), 27);
        quest(27, "초보자 퀘스트: 초급 헌터", "초급 헌터 업적 장착하기", QuestAction.HUNTER_1_EQUIP, 1,
                "통합메뉴→업적→달성한 업적에서 장착",
                reward(0, 500, 0, 0, 0, "§f300exp"), 28);
        quest(28, "초보자 퀘스트: 필드 보스", "필드 보스에게 피해입히기", QuestAction.FIELD_BOSS_DAMAGE, 1,
                "통합메뉴에서 보스 스탯을 보면 보스위치를 알수있습니다.",
                reward(0, 500, 0, 0, 0, "§f300exp"), 29);
        quest(29, "초보자 퀘스트: 10레벨 달성", "레벨 달성", QuestAction.LEVEL_REACHED, 10, null,
                reward(0, 300, 0, 0, 0, "§f300exp"), 30, ProgressMode.PLAYER_LEVEL);
        quest(30, "초보자 퀘스트: 스킬 써보기", "스킬 1회 사용", QuestAction.SKILL_USE, 1,
                "무기 우클릭 → 스킬관리",
                reward(0, 100, 0, 0, 0, 10, "§f100exp, AP 10§3🥇"), 31);
        quest(31, "초보자 퀘스트: 어빌리티 재설정", "어빌리티 재설정 1회", QuestAction.ABILITY_RESET, 1,
                "통합메뉴→어빌리티 관리→재설정",
                reward(0, 300, 0, 0, 0, 10, "§f300exp, AP 10§3🥇"), 32);
        quest(32, "초보자 퀘스트: 스킬 레벨 업", "뽑기 스킬 제외 스킬 2레벨 달성", QuestAction.NORMAL_SKILL_LEVEL_2, 1,
                "레벨 범위 몬스터에게 스킬로 공격시 1회 한정 스킬 경험치가 1 오릅니다.",
                reward(100, 300, 0, 0, 0, "§f100§e💰§f, 300exp"), 33);
        quest(33, "초보자 퀘스트: 보스 영혼 획득", "보스영혼 획득하기", QuestAction.BOSS_SOUL_GAIN, 1,
                "통합메뉴에서 보스 스탯을 보면 위치 확인 가능 합니다.",
                reward(0, 300, 0, 0, 0, "§f300exp"), 35);
        quest(35, "초보자 퀘스트: 교환", "마을에서 다른유저와 교환신청 하기", QuestAction.TRADE_REQUEST, 1,
                "다른 유저 우클릭 후 아래 교환버튼",
                reward(500, 200, 0, 0, 0, "§f500§e💰§f, 200exp"), 36);
        quest(36, "초보자 퀘스트: 추천 이벤트", "추천 이벤트 1회하기", QuestAction.VOTE_REWARD, 1,
                "통합메뉴→추천 이벤트에서 서버 추천을 진행하세요.",
                reward(0, 500, 0, 1, 1, "§f스킬뽑기권 1§c📖§f, 펫뽑기권 1§e🐤§f, 500exp"), 100);
    }

    private Reward reward(long gold, int exp, int energy, int skillTickets, int petTickets, String display) {
        return reward(gold, exp, energy, skillTickets, petTickets, 0, display);
    }

    private Reward reward(long gold, int exp, int energy, int skillTickets, int petTickets, int abilityPoints,
            String display) {
        return new Reward(gold, exp, energy, skillTickets, petTickets, abilityPoints, display);
    }

    private void quest(int number, String name, String actionText, QuestAction action, int target,
            String description, Reward reward, int nextNumber) {
        quest(number, name, actionText, action, target, description, reward, nextNumber, ProgressMode.STORED);
    }

    private void quest(int number, String name, String actionText, QuestAction action, int target,
            String description, Reward reward, int nextNumber, ProgressMode progressMode) {
        List<String> desc = description == null || description.isBlank()
                ? List.of()
                : Arrays.stream(description.split("\\R")).filter(s -> !s.isBlank()).toList();
        quests.put(number, new Quest(number, name, actionText, action, Math.max(1, target), desc, reward, nextNumber,
                progressMode));
    }

    public List<String> getScoreboardLines(Player player, PlayerState state) {
        Quest quest = currentQuest(state);
        if (quest == null)
            return List.of();

        List<String> lines = new ArrayList<>();
        lines.add("§6§l" + quest.name());
        lines.add("§7" + quest.actionText() + ": " + currentDisplayAmount(player, state, quest) + "/" + quest.target());
        for (String desc : quest.description()) {
            for (String wrapped : wrapDescription(desc, DESCRIPTION_WRAP_WIDTH)) {
                lines.add("§8" + wrapped);
            }
        }
        lines.add("§8보상: " + quest.reward().display());
        return lines;
    }

    private List<String> wrapDescription(String text, int width) {
        if (text == null || text.isBlank())
            return List.of();
        if (width <= 0)
            return List.of(text);

        List<String> wrapped = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int visible = 0;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);

            if (ch == '§' && i + 1 < text.length()) {
                line.append(ch).append(text.charAt(++i));
                continue;
            }

            line.append(ch);
            visible++;

            if (visible >= width) {
                wrapped.add(line.toString());
                line.setLength(0);
                visible = 0;
            }
        }

        if (!line.isEmpty()) {
            wrapped.add(line.toString());
        }
        return wrapped;
    }

    public void startFirstQuestAfterTutorial(Player player) {
        if (player == null)
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || state.getQuestNumber() > 0)
            return;

        startQuest(player, 1);
        player.sendMessage(PREFIX + "초보자 퀘스트를 완료해보세요!");
    }

    public void startQuest(Player player, int number) {
        if (player == null || number <= 0)
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        state.setQuestNumber(number);
        state.setQuestProgress(0);
        save(player, state);
        announceNewQuest(player, quests.get(number));
        updateScoreboard(player, state);
        checkAutoComplete(player);
    }

    public boolean isCurrentQuest(Player player, QuestAction action) {
        if (player == null || action == null)
            return false;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        Quest quest = currentQuest(state);
        return quest != null && quest.action() == action;
    }

    public void progress(Player player, QuestAction action) {
        progress(player, action, 1);
    }

    public void progress(Player player, QuestAction action, int amount) {
        if (player == null || action == null || amount <= 0)
            return;
        if (completing.contains(player.getUniqueId()))
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        Quest quest = currentQuest(state);
        if (quest == null || quest.action() != action)
            return;

        int next = Math.min(quest.target(), state.getQuestProgress() + amount);
        state.setQuestProgress(next);
        save(player, state);
        updateScoreboard(player, state);

        if (next >= quest.target()) {
            completeQuest(player, state, quest);
        }
    }

    public void setProgressAtLeast(Player player, QuestAction action, int amount) {
        if (player == null || action == null || amount <= 0)
            return;
        if (completing.contains(player.getUniqueId()))
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        Quest quest = currentQuest(state);
        if (quest == null || quest.action() != action)
            return;

        int next = Math.min(quest.target(), Math.max(state.getQuestProgress(), amount));
        state.setQuestProgress(next);
        save(player, state);
        updateScoreboard(player, state);

        if (next >= quest.target()) {
            completeQuest(player, state, quest);
        }
    }

    public void onNormalSkillUsed(Player player, int requiredPlayerLevel) {
        progress(player, QuestAction.SKILL_USE);
        checkAutoComplete(player);
    }

    public void onNormalSkillExpChanged(Player player) {
        checkAutoComplete(player);
    }

    public void checkAutoComplete(Player player) {
        if (player == null || completing.contains(player.getUniqueId()))
            return;

        for (int i = 0; i < 8; i++) {
            PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
            Quest quest = currentQuest(state);
            if (state == null || quest == null)
                return;

            int beforeNumber = state.getQuestNumber();
            boolean completed = tryAutoComplete(player, state, quest);
            if (!completed || state.getQuestNumber() == beforeNumber)
                return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player player = event.getPlayer();
            if (!player.isOnline())
                return;
            PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
            if (state == null)
                return;
            migrateRemovedQuestNumbers(player, state);
            if (state.getTutorial() == -1 && state.getQuestNumber() == 0) {
                startFirstQuestAfterTutorial(player);
                return;
            }
            checkAutoComplete(player);
        }, 20L);
    }

    private void migrateRemovedQuestNumbers(Player player, PlayerState state) {
        if (player == null || state == null)
            return;

        int number = state.getQuestNumber();
        if (number != 34)
            return;

        state.setQuestNumber(32);
        state.setQuestProgress(0);
        save(player, state);
        announceNewQuest(player, quests.get(32));
        updateScoreboard(player, state);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIslandOakSapling(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.OAK_SAPLING)
            return;
        if (plugin.getIslandManager() == null)
            return;
        if (!plugin.getIslandManager().isIslandWorld(event.getBlockPlaced().getWorld()))
            return;

        UUID owner = plugin.getIslandManager().getIslandOwnerAt(event.getBlockPlaced().getLocation());
        if (owner == null || !owner.equals(event.getPlayer().getUniqueId()))
            return;
        progress(event.getPlayer(), QuestAction.FARM_OAK_SAPLING);
    }

    private boolean tryAutoComplete(Player player, PlayerState state, Quest quest) {
        return switch (quest.action()) {
            case ATTENDANCE_CLAIM -> {
                if (hasClaimedAttendanceToday(state)) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            case LEVEL_REACHED -> {
                if (state.getLevel() >= quest.target()) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            case NORMAL_SKILL_LEVEL_2 -> {
                if (hasAnyNormalSkillLevelAtLeast(state, 2)) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            case BOSS_CHALLENGE_CLEAR_OR_VIEW -> {
                BossChallengeManager boss = plugin.getBossChallengeManager();
                if (boss != null && boss.hasClearedEasyZombieKing(player.getUniqueId())) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            case HUNTER_1_EQUIP -> {
                if (plugin.getPlayerStateManager().getAchievementManager().isAchievementEquipped(player, "HUNTER_1")) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            case NORMAL_TREASURE_OPEN -> {
                if (hasOpenedNormalTreasureToday(state)) {
                    completeQuest(player, state, quest);
                    yield true;
                }
                yield false;
            }
            default -> false;
        };
    }

    private void completeQuest(Player player, PlayerState state, Quest quest) {
        if (player == null || state == null || quest == null)
            return;
        UUID uuid = player.getUniqueId();
        if (!completing.add(uuid))
            return;

        try {
            showToast(player, quest.name() + "\n완료!");
            player.sendMessage(PREFIX + "§a" + quest.name() + "§f 완료!");
            player.sendMessage(PREFIX + "보상 획득: " + quest.reward().display());
            quest.reward().give(plugin, player);

            state.setQuestNumber(quest.nextNumber());
            state.setQuestProgress(0);
            save(player, state);
            if (quest.nextNumber() >= 100 && plugin.getPromotionalReferralManager() != null) {
                plugin.getPromotionalReferralManager().onBeginnerQuestCompleted(uuid);
            }

            Quest next = quests.get(quest.nextNumber());
            if (next != null) {
                announceNewQuest(player, next);
            } else {
                player.sendMessage(PREFIX + "현재 진행 가능한 초보자 퀘스트를 모두 완료했습니다.");
            }

            updateScoreboard(player, state);
        } finally {
            completing.remove(uuid);
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                checkAutoComplete(player);
        });
    }

    private void announceNewQuest(Player player, Quest quest) {
        if (player == null || quest == null)
            return;
        player.sendMessage(PREFIX + "새 퀘스트: §6" + quest.name());
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.45f);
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

        player.sendTitle("§6§l퀘스트", "§f" + text.replace("\n", " "), 5, 45, 10);
    }

    private Quest currentQuest(PlayerState state) {
        if (state == null)
            return null;
        if (state.getQuestNumber() <= 0)
            return null;
        return quests.get(state.getQuestNumber());
    }

    private int currentDisplayAmount(Player player, PlayerState state, Quest quest) {
        if (quest.progressMode() == ProgressMode.PLAYER_LEVEL) {
            return Math.min(quest.target(), Math.max(0, state.getLevel()));
        }
        if (quest.action() == QuestAction.NORMAL_SKILL_LEVEL_2 && hasAnyNormalSkillLevelAtLeast(state, 2)) {
            return 1;
        }
        if (quest.action() == QuestAction.ATTENDANCE_CLAIM && hasClaimedAttendanceToday(state)) {
            return 1;
        }
        if (quest.action() == QuestAction.BOSS_CHALLENGE_CLEAR_OR_VIEW) {
            BossChallengeManager boss = plugin.getBossChallengeManager();
            if (boss != null && player != null && boss.hasClearedEasyZombieKing(player.getUniqueId())) {
                return 1;
            }
        }
        if (quest.action() == QuestAction.HUNTER_1_EQUIP
                && player != null
                && plugin.getPlayerStateManager().getAchievementManager().isAchievementEquipped(player, "HUNTER_1")) {
            return 1;
        }
        if (quest.action() == QuestAction.NORMAL_TREASURE_OPEN && hasOpenedNormalTreasureToday(state)) {
            return 1;
        }
        return Math.min(quest.target(), Math.max(0, state.getQuestProgress()));
    }

    private boolean hasAnyNormalSkillLevelAtLeast(PlayerState state, int level) {
        if (state == null)
            return false;
        return state.getNormalSkillLevels().values().stream().anyMatch(v -> v != null && v >= level);
    }

    private boolean hasClaimedAttendanceToday(PlayerState state) {
        if (state == null)
            return false;
        String today = LocalDate.now(KST).toString();
        return today.equals(state.getAttendanceLastClaimDate());
    }

    private boolean hasOpenedNormalTreasureToday(PlayerState state) {
        if (state == null)
            return false;
        return state.getTreasureNormalDailyAcquired() > state.getTreasureNormalChests();
    }

    private void save(Player player, PlayerState state) {
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
    }

    private void updateScoreboard(Player player, PlayerState state) {
        plugin.getPlayerStateManager().getScoreboardManager().updateQuestLines(player, state);
    }
}
