// PlayerInfoManager.java
package org.y0x79min.rPG_Server.playerinfo;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.ScoreboardManager;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerInfoManager implements Listener {

    private final RPG_Server plugin;
    private final PlayerInfoYml yml;
    private final NicknameDialog nicknameDialog;
    private final PlayerNameDisplayUtil nameDisplayUtil;

    // 온라인 유저 캐시 (uuid -> PlayerInfo)
    private final Map<UUID, PlayerInfo> online = new ConcurrentHashMap<>();

    // 수정된 유저(저장 필요)
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();

    // 자동 저장 태스크
    private int autosaveTaskId = -1;
    private static final long AUTOSAVE_PERIOD_TICKS = 20L * 60L; // 60초

    public PlayerInfoManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.yml = new PlayerInfoYml(plugin);
        this.nicknameDialog = new NicknameDialog(plugin, this);

        this.nameDisplayUtil = new PlayerNameDisplayUtil(plugin, this);
        this.nameDisplayUtil.cleanupOldDisplaysInWorlds();

        Bukkit.getPluginManager().registerEvents(this, plugin);

        // 주기적 저장
        autosaveTaskId = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::flushDirty,
                AUTOSAVE_PERIOD_TICKS,
                AUTOSAVE_PERIOD_TICKS).getTaskId();
    }

    public PlayerNameDisplayUtil getNameDisplayUtil() {
        return nameDisplayUtil;
    }

    public void shutdown() {
        if (autosaveTaskId != -1) {
            Bukkit.getScheduler().cancelTask(autosaveTaskId);
            autosaveTaskId = -1;
        }

        saveAllOnline();

        if (nameDisplayUtil != null) {
            nameDisplayUtil.removeAll();
        }
    }

    public PlayerInfoYml getYml() {
        return yml;
    }

    public PlayerInfo getOnlineInfo(UUID uuid) {
        return online.get(uuid);
    }

    // 온라인은 캐시, 오프라인은 yml에서 1회 로드
    public PlayerInfo getOrLoad(UUID uuid) {
        PlayerInfo cached = online.get(uuid);
        if (cached != null)
            return cached;
        if (!yml.hasPlayer(uuid))
            return null;
        return yml.load(uuid);
    }

    // ===== 닉네임 =====
    public String getCustomNickname(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getCustomNickname();
        return yml.getCustomNickname(uuid);
    }

    public String getCustomNickname(Player p) {
        return getCustomNickname(p.getUniqueId());
    }

    public String getRealNickname(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getRealNickname();
        return yml.getRealNickname(uuid);
    }

    public String getCashNick(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getCashNick();

        if (!yml.hasPlayer(uuid))
            return "";
        return yml.getCashNick(uuid);
    }

    public String getCashNick(Player p) {
        return getCashNick(p.getUniqueId());
    }

    public UUID getUuidByCashNick(String cashNick) {
        return yml.findUuidByCashNick(cashNick);
    }

    public boolean isCashNickTaken(String cashNick, UUID excludeUuid) {
        return yml.isCashNickTaken(cashNick, excludeUuid);
    }

    public String getRealNickname(Player p) {
        return getRealNickname(p.getUniqueId());
    }

    public String getDisplayNickname(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getDisplayNickname();
        String cn = yml.getCustomNickname(uuid);
        return (cn != null) ? cn : yml.getRealNickname(uuid);
    }

    public String getDisplayNickname(Player p) {
        return getDisplayNickname(p.getUniqueId());
    }

    // ===== 역방향 유틸 =====
    public UUID getUuidByCustomNickname(String customNickname) {
        return yml.findUuidByCustomNickname(customNickname);
    }

    public UUID getUuidByRealNickname(String realNickname) {
        return yml.findUuidByRealNickname(realNickname);
    }

    public Player getOnlinePlayerByCustomNickname(String customNickname) {
        UUID uuid = getUuidByCustomNickname(customNickname);
        return uuid == null ? null : Bukkit.getPlayer(uuid);
    }

    public Player getOnlinePlayerByRealNickname(String realNickname) {
        UUID uuid = getUuidByRealNickname(realNickname);
        return uuid == null ? null : Bukkit.getPlayer(uuid);
    }

    public String getCustomNicknameByRealNickname(String realNickname) {
        return yml.findCustomNicknameByRealNickname(realNickname);
    }

    public String getRealNicknameByCustomNickname(String customNickname) {
        return yml.findRealNicknameByCustomNickname(customNickname);
    }

    // =========================================================
    // money / cash / energyPoints : 온라인은 캐시만 수정 + dirty 마킹
    // =========================================================

    private void markDirty(UUID uuid) {
        if (uuid != null)
            dirty.add(uuid);
    }

    private PlayerState getAccountState(UUID uuid) {
        if (uuid == null || plugin.getPlayerStateManager() == null)
            return null;

        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        if (state != null)
            return state;

        if (!yml.hasPlayer(uuid))
            return null;
        return plugin.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
    }

    private void saveAccountState(UUID uuid, PlayerState state) {
        if (uuid == null || state == null || plugin.getPlayerStateManager() == null)
            return;
        plugin.getPlayerStateManager().getYmlManager().save(uuid, state);
    }

    private void syncGoldBalanceAchievement(UUID uuid, long money) {
        if (uuid == null || plugin.getPlayerStateManager() == null)
            return;
        AchievementManager achievementManager = plugin.getPlayerStateManager().getAchievementManager();
        if (achievementManager == null)
            return;
        achievementManager.setProgressValue(
                uuid,
                AchievementManager.PROGRESS_GOLD_BALANCE,
                money > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, money));
    }

    public long getMoney(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getMoney();
        if (!yml.hasPlayer(uuid))
            return 0L;
        return yml.getMoney(uuid);
    }

    public long getCash(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null)
            return info.getCash();
        if (!yml.hasPlayer(uuid))
            return 0L;
        return yml.getCash(uuid);
    }

    // ✅ 에너지 포인트 조회
    public int getEnergyPoints(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getEnergyPoints();
    }

    public int getSkillDrawTickets(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getSkillDrawTickets();
    }

    public int getPetDrawTickets(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getPetDrawTickets();
    }

    public int getAbilityPoints(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getAbilityPoints();
    }

    public int getDedicatedEnhanceResource(UUID uuid, EnhanceInfo.Res res) {
        PlayerState state = getAccountState(uuid);
        return DedicatedEnhanceResource.get(state, res);
    }

    public int getTutorial(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getTutorial();
    }

    public int getTutorial(Player p) {
        return getTutorial(p.getUniqueId());
    }

    public void setTutorial(UUID uuid, int tutorial) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setTutorial(tutorial);
        saveAccountState(uuid, state);
    }

    public void setTutorial(Player p, int tutorial) {
        setTutorial(p.getUniqueId(), tutorial);
    }

    public long getMoney(Player p) {
        return getMoney(p.getUniqueId());
    }

    public long getCash(Player p) {
        return getCash(p.getUniqueId());
    }

    public int getEnergyPoints(Player p) {
        return getEnergyPoints(p.getUniqueId());
    }

    public int getSkillDrawTickets(Player p) {
        return getSkillDrawTickets(p.getUniqueId());
    }

    public int getAbilityPoints(Player p) {
        return getAbilityPoints(p.getUniqueId());
    }

    public boolean addMoney(UUID uuid, long amount) {
        if (amount <= 0)
            return false;

        PlayerState accountState = getAccountState(uuid);
        double goldGainPercent = accountState == null ? 100.0 : accountState.getGoldGain();
        goldGainPercent = Math.max(0.0, Math.min(200.0, goldGainPercent));
        double calculated = Math.floor(amount * (goldGainPercent / 100.0));
        amount = calculated >= Long.MAX_VALUE ? Long.MAX_VALUE : (long) calculated;
        if (amount <= 0)
            return false;

        PlayerInfo info = online.get(uuid);
        if (info != null) {
            info.addMoney(amount);
            markDirty(uuid);
            syncGoldBalanceAchievement(uuid, info.getMoney());
            Player p = Bukkit.getPlayer(uuid);
            if (p != null)
                RPG_Server.getInstance().getPlayerStateManager().getScoreboardManager().updateMoneyLine(p);
            return true;
        }

        // 오프라인(최소 I/O)
        if (!yml.hasPlayer(uuid))
            return false;
        PlayerInfo pi = yml.load(uuid);
        pi.addMoney(amount);
        yml.save(pi);
        syncGoldBalanceAchievement(uuid, pi.getMoney());
        Player p = Bukkit.getPlayer(uuid);
        if (p != null)
            RPG_Server.getInstance().getPlayerStateManager().getScoreboardManager().updateMoneyLine(p);
        return true;
    }

    public boolean takeMoney(UUID uuid, long amount) {
        if (amount <= 0)
            return true;

        PlayerInfo info = online.get(uuid);
        if (info != null) {
            boolean ok = info.takeMoney(amount);
            if (ok) {
                markDirty(uuid);
                syncGoldBalanceAchievement(uuid, info.getMoney());
            }

            Player p = Bukkit.getPlayer(uuid);
            if (p != null)
                RPG_Server.getInstance().getPlayerStateManager().getScoreboardManager().updateMoneyLine(p);
            return ok;
        }

        // 오프라인(최소 I/O)
        if (!yml.hasPlayer(uuid))
            return false;
        PlayerInfo pi = yml.load(uuid);
        boolean ok = pi.takeMoney(amount);
        if (ok) {
            yml.save(pi);
            syncGoldBalanceAchievement(uuid, pi.getMoney());
        }

        Player p = Bukkit.getPlayer(uuid);
        if (p != null)
            RPG_Server.getInstance().getPlayerStateManager().getScoreboardManager().updateMoneyLine(p);
        return ok;
    }

    public boolean addCash(UUID uuid, long amount) {
        if (amount <= 0)
            return false;

        PlayerInfo info = online.get(uuid);
        if (info != null) {
            info.addCash(amount);
            markDirty(uuid);
            saveOnline(uuid); // 캐시 충전은 즉시 저장
            return true;
        }

        // 오프라인(최소 I/O)
        if (!yml.hasPlayer(uuid))
            return false;
        PlayerInfo pi = yml.load(uuid);
        pi.addCash(amount);
        yml.save(pi);
        return true;
    }

    public boolean takeCash(UUID uuid, long amount) {
        return takeCash(uuid, amount, null);
    }

    public boolean takeCash(UUID uuid, long amount, String logItem) {
        if (amount <= 0)
            return true;

        PlayerInfo info = online.get(uuid);
        if (info != null) {
            boolean ok = info.takeCash(amount);
            if (ok) {
                markDirty(uuid);
                logCashSpend(uuid, logItem, amount, info.getCash());
            }
            return ok;
        }

        // 오프라인(최소 I/O)
        if (!yml.hasPlayer(uuid))
            return false;
        PlayerInfo pi = yml.load(uuid);
        boolean ok = pi.takeCash(amount);
        if (ok) {
            yml.save(pi);
            logCashSpend(uuid, logItem, amount, pi.getCash());
        }
        return ok;
    }

    private void logCashSpend(UUID uuid, String item, long price, long afterCash) {
        if (uuid == null || item == null || item.isBlank() || plugin.getGameLogManager() == null)
            return;

        Player player = Bukkit.getPlayer(uuid);
        String playerName = player != null ? player.getName() : yml.getRealNickname(uuid);
        if (playerName == null || playerName.isBlank())
            playerName = yml.getCustomNickname(uuid);

        plugin.getGameLogManager().cashSpend(uuid, playerName, item, price, afterCash);
    }

    // ✅ 에너지 포인트 추가/사용(제거)
    public boolean addEnergyPoints(UUID uuid, int amount) {
        if (amount <= 0)
            return false;

        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        state.addEnergyPoints(amount);
        saveAccountState(uuid, state);
        return true;
    }

    public boolean takeEnergyPoints(UUID uuid, int amount) {
        if (amount <= 0)
            return true;

        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = state.takeEnergyPoints(amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean addSkillDrawTickets(UUID uuid, int amount) {
        if (amount <= 0)
            return false;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        state.addSkillDrawTickets(amount);
        saveAccountState(uuid, state);
        return true;
    }

    public boolean takeSkillDrawTickets(UUID uuid, int amount) {
        if (amount <= 0)
            return true;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = state.takeSkillDrawTickets(amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean addMoney(Player p, long amount) {
        return addMoney(p.getUniqueId(), amount);
    }

    public boolean takeMoney(Player p, long amount) {
        return takeMoney(p.getUniqueId(), amount);
    }

    public boolean addCash(Player p, long amount) {
        return addCash(p.getUniqueId(), amount);
    }

    public boolean takeCash(Player p, long amount) {
        return takeCash(p.getUniqueId(), amount);
    }

    public boolean takeCash(Player p, long amount, String logItem) {
        return takeCash(p.getUniqueId(), amount, logItem);
    }

    public boolean addEnergyPoints(Player p, int amount) {
        return addEnergyPoints(p.getUniqueId(), amount);
    }

    public boolean takeEnergyPoints(Player p, int amount) {
        return takeEnergyPoints(p.getUniqueId(), amount);
    }

    public boolean addSkillDrawTickets(Player p, int amount) {
        return addSkillDrawTickets(p.getUniqueId(), amount);
    }

    public boolean takeSkillDrawTickets(Player p, int amount) {
        return takeSkillDrawTickets(p.getUniqueId(), amount);
    }

    public int getPetDrawTickets(Player p) {
        return getPetDrawTickets(p.getUniqueId());
    }

    // ===== 닉네임 세팅/중복 =====
    public boolean isCustomNicknameTaken(String nickname, UUID excludeUuid) {
        return yml.isCustomNicknameTaken(nickname, excludeUuid);
    }

    public boolean addPetDrawTickets(UUID uuid, int amount) {
        if (amount <= 0)
            return false;

        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        state.addPetDrawTickets(amount);
        saveAccountState(uuid, state);
        return true;
    }

    public boolean addPetDrawTickets(Player p, int amount) {
        return addPetDrawTickets(p.getUniqueId(), amount);
    }

    public boolean takePetDrawTickets(Player p, int amount) {
        return takePetDrawTickets(p.getUniqueId(), amount);
    }

    public boolean takePetDrawTickets(UUID uuid, int amount) {
        if (amount <= 0)
            return true;

        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = state.takePetDrawTickets(amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean addAbilityPoints(UUID uuid, int amount) {
        if (amount <= 0)
            return false;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        state.addAbilityPoints(amount);
        saveAccountState(uuid, state);
        return true;
    }

    public boolean addAbilityPoints(Player p, int amount) {
        return addAbilityPoints(p.getUniqueId(), amount);
    }

    public boolean takeAbilityPoints(UUID uuid, int amount) {
        if (amount <= 0)
            return true;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = state.takeAbilityPoints(amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean takeAbilityPoints(Player p, int amount) {
        return takeAbilityPoints(p.getUniqueId(), amount);
    }

    public boolean addDedicatedEnhanceResource(UUID uuid, EnhanceInfo.Res res, int amount) {
        if (amount <= 0)
            return false;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = DedicatedEnhanceResource.add(state, res, amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean addDedicatedEnhanceResource(Player p, EnhanceInfo.Res res, int amount) {
        return p != null && addDedicatedEnhanceResource(p.getUniqueId(), res, amount);
    }

    public boolean takeDedicatedEnhanceResource(UUID uuid, EnhanceInfo.Res res, int amount) {
        if (amount <= 0)
            return true;
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return false;
        boolean ok = DedicatedEnhanceResource.take(state, res, amount);
        if (ok)
            saveAccountState(uuid, state);
        return ok;
    }

    public boolean takeDedicatedEnhanceResource(Player p, EnhanceInfo.Res res, int amount) {
        return p != null && takeDedicatedEnhanceResource(p.getUniqueId(), res, amount);
    }

    public void setCustomNickname(UUID uuid, String nickname) {
        PlayerInfo info = online.get(uuid);
        if (info != null) {
            info.setCustomNickname(nickname);
            markDirty(uuid);

            updateIslandDisplayNameCache(uuid, getDisplayNickname(uuid));

            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                plugin.getPlayerStateManager().refreshTabName(p);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!p.isOnline())
                        return;
                    nameDisplayUtil.createOrUpdate(p);
                    plugin.getPlayerStateManager().refreshTabName(p);
                }, 20L);
            }

            return;
        }

        PlayerInfo save = yml.load(uuid);
        save.setCustomNickname(nickname);
        yml.save(save);

        updateIslandDisplayNameCache(uuid, getDisplayNickname(uuid));
    }

    private void updateIslandDisplayNameCache(UUID uuid, String displayName) {
        if (uuid == null)
            return;

        if (plugin.getIslandManager() == null)
            return;
        if (plugin.getIslandManager().getDialogs() == null)
            return;

        plugin.getIslandManager().getDialogs().updateDisplayNameCache(uuid, displayName);
    }

    public void clearCustomNickname(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info != null) {
            info.setCustomNickname(null);
            markDirty(uuid);
            yml.clearCustomNickname(uuid);

            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                plugin.getPlayerStateManager().refreshTabName(p);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!p.isOnline())
                        return;
                    nameDisplayUtil.createOrUpdate(p);
                    plugin.getPlayerStateManager().refreshTabName(p);
                }, 20L);
            }

            return;
        }

        yml.clearCustomNickname(uuid);
    }

    public void resetNicknameAndOpenDialog(Player p) {
        clearCustomNickname(p.getUniqueId());
        nicknameDialog.showIfNeeded(p);
    }

    public NicknameDialog getNicknameDialog() {
        return nicknameDialog;
    }

    // ===== Attendance =====
    public String getAttendanceLastClaimDate(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? "" : state.getAttendanceLastClaimDate();
    }

    public String getAttendanceLastClaimDate(Player p) {
        return getAttendanceLastClaimDate(p.getUniqueId());
    }

    public void setAttendanceLastClaimDate(UUID uuid, String date) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendanceLastClaimDate(date);
        saveAccountState(uuid, state);
    }

    public void setAttendanceLastClaimDate(Player p, String date) {
        setAttendanceLastClaimDate(p.getUniqueId(), date);
    }

    public int getAttendanceRewardDay(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getAttendanceRewardDay();
    }

    public int getAttendanceRewardDay(Player p) {
        return getAttendanceRewardDay(p.getUniqueId());
    }

    public void setAttendanceRewardDay(UUID uuid, int day) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendanceRewardDay(day);
        saveAccountState(uuid, state);
    }

    public void setAttendanceRewardDay(Player p, int day) {
        setAttendanceRewardDay(p.getUniqueId(), day);
    }

    public int getAttendanceKillCount(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getAttendanceKillCount();
    }

    public int getAttendanceKillCount(Player p) {
        return getAttendanceKillCount(p.getUniqueId());
    }

    public void setAttendanceKillCount(UUID uuid, int count) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendanceKillCount(count);
        saveAccountState(uuid, state);
    }

    public void setAttendanceKillCount(Player p, int count) {
        setAttendanceKillCount(p.getUniqueId(), count);
    }

    public boolean hasAttendancePass(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state != null && state.hasAttendancePass();
    }

    public boolean hasAttendancePass(Player p) {
        return hasAttendancePass(p.getUniqueId());
    }

    public void setAttendancePass(UUID uuid, boolean value) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendancePass(value);
        saveAccountState(uuid, state);
    }

    public void setAttendancePass(Player p, boolean value) {
        setAttendancePass(p.getUniqueId(), value);
    }

    // =========================================================
    // 저장 로직
    // =========================================================

    private void flushDirty() {
        for (UUID uuid : dirty.toArray(new UUID[0])) {
            dirty.remove(uuid);
            saveOnline(uuid);
        }
    }

    public void saveOnline(UUID uuid) {
        PlayerInfo info = online.get(uuid);
        if (info == null)
            return;
        yml.save(info);
    }

    public void saveAllOnline() {
        for (UUID uuid : online.keySet()) {
            yml.save(online.get(uuid));
        }
        dirty.clear();
    }

    public void syncOnlinePlayersToDatabase() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            yml.ensureDefaults(uuid, p.getName());

            PlayerInfo info = online.get(uuid);
            if (info == null) {
                info = yml.load(uuid);
                if (info != null) {
                    online.put(uuid, info);
                }
            }

            if (info != null) {
                info.setRealNickname(p.getName());
                yml.save(info);
                syncGoldBalanceAchievement(uuid, info.getMoney());
            }
        }
        dirty.clear();
    }

    // ===== 이벤트 =====
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        yml.ensureDefaults(uuid, p.getName());

        PlayerInfo info = yml.load(uuid);
        info.setRealNickname(p.getName());
        online.put(uuid, info);
        syncGoldBalanceAchievement(uuid, info.getMoney());

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                nameDisplayUtil.createOrUpdate(p);
            }
        }, 1L);

        if (!info.hasCustomNickname()) {
            Bukkit.getScheduler().runTask(plugin, () -> nicknameDialog.showIfNeeded(p));
        }
        if (!info.hasCustomNickname()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline())
                    return;
                nicknameDialog.showIfNeeded(p);
            }, 10L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        saveOnline(uuid);

        nameDisplayUtil.remove(p);

        online.remove(uuid);
        dirty.remove(uuid);
    }

    public String getAttendanceMonth(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? "" : state.getAttendanceMonth();
    }

    public void setAttendanceMonth(UUID uuid, String month) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendanceMonth(month);
        saveAccountState(uuid, state);
    }

    public String getAttendancePassMonth(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? "" : state.getAttendancePassMonth();
    }

    public void setAttendancePassMonth(UUID uuid, String month) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendancePassMonth(month);
        saveAccountState(uuid, state);
    }

    public int getAttendancePassRewardMultiplier(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getAttendancePassRewardMultiplier();
    }

    public void setAttendancePassRewardMultiplier(UUID uuid, int multiplier) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendancePassRewardMultiplier(multiplier);
        saveAccountState(uuid, state);
    }

    public int getAttendanceExtraClaimCount(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        return state == null ? 0 : state.getAttendanceExtraClaimCount();
    }

    public void setAttendanceExtraClaimCount(UUID uuid, int count) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendanceExtraClaimCount(count);
        saveAccountState(uuid, state);
    }

    public boolean isAttendancePassBonusClaimedDay(UUID uuid, int day) {
        PlayerState state = getAccountState(uuid);
        return state != null && state.isAttendancePassBonusClaimedDay(day);
    }

    public void setAttendancePassBonusClaimedDay(UUID uuid, int day, boolean value) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.setAttendancePassBonusClaimedDay(day, value);
        saveAccountState(uuid, state);
    }

    public void clearAttendancePassBonusClaimedDays(UUID uuid) {
        PlayerState state = getAccountState(uuid);
        if (state == null)
            return;
        state.clearAttendancePassBonusClaimedDays();
        saveAccountState(uuid, state);
    }
}
