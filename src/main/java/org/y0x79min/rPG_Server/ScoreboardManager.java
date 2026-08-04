package org.y0x79min.rPG_Server;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.y0x79min.rPG_Server.skillsystem.SkillShortcut;
import org.y0x79min.rPG_Server.skillsystem.SkillShortcutSlot;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ScoreboardManager {

    private static final String OBJECTIVE_NAME = "rpg_stats";
    private static final int MAX_QUEST_LINES = 20;

    private static final String LINE_LEVEL = "level";
    private static final String LINE_TOP_SPACER = "top_spacer";
    private static final String LINE_POWER = "power";
    private static final String LINE_MONEY = "money";
    private static final String LINE_EMPTY_QUEST_SPACER = "empty_quest_spacer";
    private static final String LINE_COOLDOWN_MAIN = "cooldown_main";
    private static final String LINE_COOLDOWN_SHIFT = "cooldown_shift";
    private static final String LINE_COOLDOWN_KEYS = "cooldown_keys";
    private static final String LINE_SKILL_SPACER = "skill_spacer";
    private static final String LINE_QUEST_SPACER = "quest_spacer";

    private static final Map<String, Integer> LINE_SLOTS = createLineSlots();

    private final RPG_Server plugin;
    private final PlayerStateManager stateManager;
    private final Map<UUID, BoardSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, EnumMap<CooldownRow, Long>> cooldownRowUntil = new ConcurrentHashMap<>();
    private final Map<UUID, EnumMap<CooldownRow, BukkitTask>> cooldownRowTasks = new ConcurrentHashMap<>();

    public ScoreboardManager(RPG_Server plugin, PlayerStateManager stateManager) {
        this.plugin = plugin;
        this.stateManager = stateManager;
    }

    public void setup(Player player, PlayerState state) {
        setup(player, state, true);
    }

    private void setup(Player player, PlayerState state, boolean scheduleSecondSetup) {
        if (player == null || state == null || !player.isOnline())
            return;

        org.bukkit.scoreboard.ScoreboardManager mgr = Bukkit.getScoreboardManager();
        if (mgr == null)
            return;

        Scoreboard board = player.getScoreboard();
        Objective obj = board.getObjective(OBJECTIVE_NAME);
        boolean needSetScoreboard = false;

        // 리로드 후 온라인 플레이어는 이전 Scoreboard 객체를 그대로 들고 있을 수 있다.
        // 그 보드에 우리 Objective가 이미 있으면 새 보드로 갈아엎지 말고 그대로 재사용한다.
        // 그래야 glow_* 팀 같은 발광 색 팀도 불필요하게 초기화되지 않는다.
        if (obj == null) {
            board = mgr.getNewScoreboard();
            obj = board.registerNewObjective(
                    OBJECTIVE_NAME,
                    "dummy",
                    scoreboardTitle(player));
            needSetScoreboard = true;
        } else {
            obj.setDisplayName(scoreboardTitle(player));
        }

        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        obj.numberFormat(NumberFormat.blank());

        BoardSession session = new BoardSession(board, obj);
        sessions.put(player.getUniqueId(), session);
        applyLayout(player, state, session);

        if (needSetScoreboard || player.getScoreboard() != board) {
            player.setScoreboard(board);
        }

        refreshGlowTeams(player);

        if (scheduleSecondSetup) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                PlayerState liveState = stateManager.getState(player.getUniqueId());
                if (player.isOnline() && liveState != null) {
                    setup(player, liveState, false);
                }
            }, 10L);
        }
    }

    public void clear(Player player) {
        if (player == null)
            return;
        UUID uuid = player.getUniqueId();
        sessions.remove(uuid);
        cooldownRowUntil.remove(uuid);
        EnumMap<CooldownRow, BukkitTask> tasks = cooldownRowTasks.remove(uuid);
        if (tasks != null) {
            tasks.values().forEach(BukkitTask::cancel);
        }
    }

    public void update(Player player, PlayerState state) {
        BoardSession session = ensureSession(player, state);
        if (session == null)
            return;
        applyLayout(player, state, session);
    }

    public void updateLevelExpLine(Player player, PlayerState state) {
        BoardSession session = sessionOrRestore(player, state);
        if (session == null)
            return;
        setLine(session, LINE_LEVEL, 30, levelLine(state));
    }

    public void updatePowerLine(Player player, PlayerState state) {
        BoardSession session = sessionOrRestore(player, state);
        if (session == null)
            return;
        setLine(session, LINE_POWER, currentScore(session, LINE_POWER, 28), powerLine(state));
    }

    public void updateMoneyLine(Player player) {
        BoardSession session = sessionOrRestore(player);
        if (session == null)
            return;
        setLine(session, LINE_MONEY, currentScore(session, LINE_MONEY, 27), moneyLine(player));
    }

    public void updateQuestLines(Player player, PlayerState state) {
        BoardSession session = sessionOrRestore(player, state);
        if (session == null)
            return;
        applyLayout(player, state, session);
    }

    public void updateCooldownRows(Player player) {
        BoardSession session = sessionOrRestore(player);
        if (session == null)
            return;
        updateCooldownRow(player, session, CooldownRow.MAIN);
        updateCooldownRow(player, session, CooldownRow.SHIFT);
        updateCooldownRow(player, session, CooldownRow.KEYS);
    }

    public void updateCooldownRowForSlot(Player player, SkillShortcutSlot slot) {
        CooldownRow row = rowOf(slot);
        if (row == null) {
            updateCooldownRows(player);
            return;
        }
        BoardSession session = sessionOrRestore(player);
        if (session != null) {
            updateCooldownRow(player, session, row);
        }
    }

    public void startCooldownTicker(UUID uuid, SkillShortcutSlot slot, long untilMillis) {
        if (uuid == null || slot == null)
            return;

        CooldownRow row = rowOf(slot);
        if (row == null)
            return;

        cooldownRowUntil.computeIfAbsent(uuid, ignored -> new EnumMap<>(CooldownRow.class))
                .merge(row, untilMillis, Math::max);

        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            updateCooldownRowForSlot(player, slot);
        }

        EnumMap<CooldownRow, BukkitTask> tasks = cooldownRowTasks.computeIfAbsent(uuid,
                ignored -> new EnumMap<>(CooldownRow.class));
        BukkitTask existing = tasks.get(row);
        if (existing != null && !existing.isCancelled())
            return;

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tickCooldownRow(uuid, row), 20L, 20L);
        tasks.put(row, task);
    }

    private void tickCooldownRow(UUID uuid, CooldownRow row) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            stopCooldownTicker(uuid, row);
            return;
        }

        BoardSession session = sessionOrRestore(player);
        if (session != null) {
            updateCooldownRow(player, session, row);
        }

        long until = cooldownRowUntil.getOrDefault(uuid, new EnumMap<>(CooldownRow.class)).getOrDefault(row, 0L);
        if (System.currentTimeMillis() >= until && !hasRowCooldown(player, row)) {
            stopCooldownTicker(uuid, row);
        }
    }

    private void stopCooldownTicker(UUID uuid, CooldownRow row) {
        EnumMap<CooldownRow, BukkitTask> tasks = cooldownRowTasks.get(uuid);
        if (tasks != null) {
            BukkitTask task = tasks.remove(row);
            if (task != null)
                task.cancel();
            if (tasks.isEmpty())
                cooldownRowTasks.remove(uuid);
        }

        EnumMap<CooldownRow, Long> untilMap = cooldownRowUntil.get(uuid);
        if (untilMap != null) {
            untilMap.remove(row);
            if (untilMap.isEmpty())
                cooldownRowUntil.remove(uuid);
        }
    }

    private BoardSession ensureSession(Player player, PlayerState state) {
        if (player == null || state == null || !player.isOnline())
            return null;

        BoardSession session = sessions.get(player.getUniqueId());
        if (session == null || player.getScoreboard() != session.board
                || session.board.getObjective(OBJECTIVE_NAME) == null) {
            setup(player, state, false);
            session = sessions.get(player.getUniqueId());
        }
        return session;
    }

    private BoardSession ensureSession(Player player) {
        if (player == null || !player.isOnline())
            return null;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return null;

        return ensureSession(player, state);
    }

    private BoardSession existingSession(Player player) {
        if (player == null || !player.isOnline())
            return null;
        BoardSession session = sessions.get(player.getUniqueId());
        if (session == null || player.getScoreboard() != session.board
                || session.board.getObjective(OBJECTIVE_NAME) == null) {
            return null;
        }
        return session;
    }

    private BoardSession sessionOrRestore(Player player) {
        if (player == null || !player.isOnline())
            return null;

        BoardSession session = existingSession(player);
        if (session != null)
            return session;

        return ensureSession(player);
    }

    private BoardSession sessionOrRestore(Player player, PlayerState state) {
        if (player == null || state == null || !player.isOnline())
            return null;

        BoardSession session = existingSession(player);
        if (session != null)
            return session;

        return ensureSession(player, state);
    }

    private void applyLayout(Player player, PlayerState state, BoardSession session) {
        List<String> questLines = questLines(player, state);
        boolean longQuest = questLines.size() >= 9;
        Set<String> activeKeys = new HashSet<>();

        int score = 30;
        score = addLine(session, activeKeys, LINE_LEVEL, score, levelLine(state));

        if (!longQuest) {
            score = addLine(session, activeKeys, LINE_TOP_SPACER, score, "");
        }

        score = addLine(session, activeKeys, LINE_POWER, score, powerLine(state));
        score = addLine(session, activeKeys, LINE_MONEY, score, moneyLine(player));

        if (questLines.isEmpty()) {
            score = addLine(session, activeKeys, LINE_EMPTY_QUEST_SPACER, score, "");
        }

        score = addLine(session, activeKeys, LINE_COOLDOWN_MAIN, score,
                buildCooldownRow(player, plugin.getSkillSystemManager(), SkillShortcut.L, SkillShortcut.R, false));
        score = addLine(session, activeKeys, LINE_COOLDOWN_SHIFT, score,
                buildCooldownRow(player, plugin.getSkillSystemManager(), SkillShortcut.SL, SkillShortcut.SR, true));
        score = addLine(session, activeKeys, LINE_COOLDOWN_KEYS, score,
                buildCooldownRow(player, plugin.getSkillSystemManager(), SkillShortcut.Q, SkillShortcut.F, false)
                        + ChatColor.RESET + "§r§0");

        if (!longQuest && score >= 1) {
            score = addLine(session, activeKeys, LINE_SKILL_SPACER, score, "");
        }

        if (!questLines.isEmpty() && questLines.size() <= 4 && score >= 1) {
            score = addLine(session, activeKeys, LINE_QUEST_SPACER, score, "");
        }

        for (int i = 0; i < questLines.size() && i < MAX_QUEST_LINES && score >= 1; i++) {
            score = addLine(session, activeKeys, questLineKey(i), score,
                    questLines.get(i) + ChatColor.RESET + uniqueSuffix(20 + i));
        }

        hideInactiveLines(session, activeKeys);
    }

    private int addLine(BoardSession session, Set<String> activeKeys, String key, int score, String text) {
        setLine(session, key, score, text);
        activeKeys.add(key);
        return score - 1;
    }

    private void setLine(BoardSession session, String key, int score, String text) {
        Integer slot = LINE_SLOTS.get(key);
        if (slot == null)
            return;

        String entry = entry(slot);
        Team team = session.teams.computeIfAbsent(key, ignored -> {
            Team created = session.board.getTeam(teamName(slot));
            if (created == null) {
                created = session.board.registerNewTeam(teamName(slot));
            }
            created.addEntry(entry);
            return created;
        });

        String safeText = text == null ? "" : text;
        if (!safeText.equals(session.texts.get(key))) {
            applyTeamText(team, safeText);
            session.texts.put(key, safeText);
        }

        Integer oldScore = session.scores.get(key);
        if (oldScore == null || oldScore != score || !session.visible.contains(key)) {
            session.objective.getScore(entry).setScore(score);
            session.scores.put(key, score);
            session.visible.add(key);
        }
    }

    private void hideInactiveLines(BoardSession session, Set<String> activeKeys) {
        Set<String> toHide = new HashSet<>(session.visible);
        toHide.removeAll(activeKeys);
        for (String key : toHide) {
            Integer slot = LINE_SLOTS.get(key);
            if (slot != null) {
                session.board.resetScores(entry(slot));
            }
            session.visible.remove(key);
            session.scores.remove(key);
            session.texts.remove(key);
        }
    }

    private void applyTeamText(Team team, String text) {
        String prefix = text;
        String suffix = "";

        if (prefix.length() > 64) {
            int cut = safeCutIndex(text, 64);
            prefix = text.substring(0, cut);
            suffix = ChatColor.getLastColors(prefix) + text.substring(cut);
            if (suffix.length() > 64) {
                suffix = suffix.substring(0, safeCutIndex(suffix, 64));
            }
        }

        team.setPrefix(prefix);
        team.setSuffix(suffix);
    }

    private int safeCutIndex(String text, int maxLength) {
        int cut = Math.min(text.length(), maxLength);
        if (cut <= 0)
            return 0;

        // 색코드 '§' 한 글자만 잘리는 경우 방지
        if (text.charAt(cut - 1) == ChatColor.COLOR_CHAR) {
            cut--;
        }

        // 이모지/특수문자 surrogate pair 중간에서 잘리는 경우 방지
        if (cut > 0 && Character.isHighSurrogate(text.charAt(cut - 1))) {
            cut--;
        }

        return Math.max(0, cut);
    }

    private void updateCooldownRow(Player player, BoardSession session, CooldownRow row) {
        SkillSystemManager skillManager = plugin.getSkillSystemManager();
        switch (row) {
            case MAIN -> setLine(session, LINE_COOLDOWN_MAIN, currentScore(session, LINE_COOLDOWN_MAIN, 26),
                    buildCooldownRow(player, skillManager, SkillShortcut.L, SkillShortcut.R, false));
            case SHIFT -> setLine(session, LINE_COOLDOWN_SHIFT, currentScore(session, LINE_COOLDOWN_SHIFT, 25),
                    buildCooldownRow(player, skillManager, SkillShortcut.SL, SkillShortcut.SR, true));
            case KEYS -> setLine(session, LINE_COOLDOWN_KEYS, currentScore(session, LINE_COOLDOWN_KEYS, 24),
                    buildCooldownRow(player, skillManager, SkillShortcut.Q, SkillShortcut.F, false)
                            + ChatColor.RESET + "§r§0");
        }
    }

    private boolean hasRowCooldown(Player player, CooldownRow row) {
        SkillShortcut[] slots = switch (row) {
            case MAIN -> new SkillShortcut[] { SkillShortcut.L, SkillShortcut.R };
            case SHIFT -> new SkillShortcut[] { SkillShortcut.SL, SkillShortcut.SR };
            case KEYS -> new SkillShortcut[] { SkillShortcut.Q, SkillShortcut.F };
        };
        SkillSystemManager skillManager = plugin.getSkillSystemManager();
        if (skillManager == null)
            return false;
        for (SkillShortcut slot : slots) {
            if (skillManager.getRemainingComboMillis(player, slot) > 0L
                    || skillManager.getRemainingCooldownMillis(player, slot) > 0L) {
                return true;
            }
        }
        return false;
    }

    private List<String> questLines(Player player, PlayerState state) {
        List<String> questLines = new ArrayList<>();
        QuestManager questManager = plugin.getQuestManager();
        if (questManager != null) {
            questLines.addAll(questManager.getScoreboardLines(player, state));
        }
        if (plugin.getDailyQuestManager() != null) {
            List<String> dailyQuestLines = plugin.getDailyQuestManager().getScoreboardLines(player, state);
            if (!questLines.isEmpty() && !dailyQuestLines.isEmpty()) {
                questLines.add("§8 ");
            }
            questLines.addAll(dailyQuestLines);
        }
        return questLines;
    }

    private String levelLine(PlayerState state) {
        return ChatColor.AQUA + "LV." + state.getLevel() + " §o("
                + String.format(java.util.Locale.US, "%.2f", stateManager.getCurrentExpPercent(state)) + "%)";
    }

    private String powerLine(PlayerState state) {
        return ChatColor.RED + "🗡 " + (int) state.getDisplayPower();
    }

    private String moneyLine(Player player) {
        return ChatColor.YELLOW + "💰 " + plugin.getPlayerInfoManager().getMoney(player);
    }

    private String scoreboardTitle(Player player) {
        String nickname = plugin.getPlayerInfoManager().getCustomNickname(player);
        if (nickname == null || nickname.isBlank()) {
            nickname = player.getName();
        }
        return ChatColor.GOLD.toString() + ChatColor.BOLD + nickname;
    }

    private String buildCooldownRow(Player player,
            SkillSystemManager skillManager,
            SkillShortcut left,
            SkillShortcut right,
            boolean secondRow) {
        return formatSlot(player, skillManager, left)
                + ChatColor.WHITE + "  "
                + formatSlot(player, skillManager, right)
                + (secondRow ? ChatColor.RESET + "§r" : "");
    }

    private String formatSlot(Player player, SkillSystemManager skillManager, SkillShortcut slot) {
        if (skillManager == null) {
            return ChatColor.WHITE + "[" + ChatColor.DARK_GRAY + slot.display() + ChatColor.WHITE + "]";
        }

        long comboRemain = skillManager.getRemainingComboMillis(player, slot);
        String comboText = skillManager.getRemainingComboText(player, slot);
        long remain = skillManager.getRemainingCooldownMillis(player, slot);
        String remainText = skillManager.getRemainingCooldownText(player, slot);
        String display = skillManager.getShortcutDisplay(player, slot);

        if (comboRemain > 0L) {
            return ChatColor.WHITE + "[" + ChatColor.BLUE + display + ChatColor.WHITE + "]"
                    + ChatColor.BLUE + comboText;
        }

        if (remain > 0L) {
            return ChatColor.WHITE + "[" + ChatColor.RED + display + ChatColor.WHITE + "]"
                    + ChatColor.RED + remainText;
        }

        if (skillManager.isScoreboardSlotActive(player, slot)) {
            return ChatColor.WHITE + "[" + ChatColor.GREEN + display + ChatColor.WHITE + "]";
        }

        return ChatColor.WHITE + "[" + ChatColor.DARK_GRAY + display + ChatColor.WHITE + "]";
    }

    private int currentScore(BoardSession session, String key, int fallback) {
        return session.scores.getOrDefault(key, fallback);
    }

    private void refreshGlowTeams(Player player) {
        if (plugin.getBiomeSoulManager() != null) {
            plugin.getBiomeSoulManager().refreshGlowFor(player);
        }
        if (plugin.getBossRegionManager() != null) {
            plugin.getBossRegionManager().refreshGlowFor(player);
        }
        if (plugin.getPetSystemManager() != null) {
            plugin.getPetSystemManager().refreshGlowFor(player);
        }
        if (plugin.getVanillaTreasureSpiderManager() != null) {
            plugin.getVanillaTreasureSpiderManager().refreshGlowFor(player);
        }
        if (plugin.getPartyQuestManager() != null) {
            plugin.getPartyQuestManager().refreshGlowFor(player);
        }
        if (plugin.getBossChallengeManager() != null) {
            plugin.getBossChallengeManager().refreshGlowFor(player);
        }
    }

    private static CooldownRow rowOf(SkillShortcutSlot slot) {
        if (slot == null)
            return null;
        return switch (slot) {
            case LEFT_CLICK, RIGHT_CLICK -> CooldownRow.MAIN;
            case SHIFT_LEFT_CLICK, SHIFT_RIGHT_CLICK -> CooldownRow.SHIFT;
            case DROP_KEY, SWAP_HAND_KEY -> CooldownRow.KEYS;
        };
    }

    private static String questLineKey(int index) {
        return "quest_" + index;
    }

    private static String teamName(int slot) {
        return "rpgsb" + slot;
    }

    private static String entry(int slot) {
        return "§" + Integer.toHexString(slot % 16) + "§" + Integer.toHexString((slot / 16) % 16);
    }

    private static Map<String, Integer> createLineSlots() {
        Map<String, Integer> slots = new HashMap<>();
        slots.put(LINE_LEVEL, 0);
        slots.put(LINE_TOP_SPACER, 1);
        slots.put(LINE_POWER, 2);
        slots.put(LINE_MONEY, 3);
        slots.put(LINE_EMPTY_QUEST_SPACER, 4);
        slots.put(LINE_COOLDOWN_MAIN, 5);
        slots.put(LINE_COOLDOWN_SHIFT, 6);
        slots.put(LINE_COOLDOWN_KEYS, 7);
        slots.put(LINE_SKILL_SPACER, 8);
        slots.put(LINE_QUEST_SPACER, 9);
        for (int i = 0; i < MAX_QUEST_LINES; i++) {
            slots.put(questLineKey(i), 10 + i);
        }
        return slots;
    }

    private String uniqueSuffix(int i) {
        return switch (i % 10) {
            case 0 -> "§0";
            case 1 -> "§1";
            case 2 -> "§2";
            case 3 -> "§3";
            case 4 -> "§4";
            case 5 -> "§5";
            case 6 -> "§6";
            case 7 -> "§7";
            case 8 -> "§8";
            default -> "§9";
        };
    }

    private enum CooldownRow {
        MAIN,
        SHIFT,
        KEYS
    }

    private record BoardSession(
            Scoreboard board,
            Objective objective,
            Map<String, Team> teams,
            Map<String, String> texts,
            Map<String, Integer> scores,
            Set<String> visible) {

        private BoardSession(Scoreboard board, Objective objective) {
            this(board, objective, new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashSet<>());
        }
    }
}
