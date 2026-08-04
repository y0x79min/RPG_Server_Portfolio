package org.y0x79min.rPG_Server.playerinfo;

import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.database.PlayerDataRepository;

import java.security.SecureRandom;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class PlayerInfoYml {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String CASH_NICK_LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private final Plugin plugin;
    private final PlayerDataRepository repository;

    public PlayerInfoYml(Plugin plugin) {
        this.plugin = plugin;
        if (!(plugin instanceof RPG_Server rpg) || rpg.getDatabaseManager() == null) {
            throw new IllegalStateException("DatabaseManager is required for PlayerInfo storage.");
        }
        this.repository = rpg.getDatabaseManager().players();
    }

    public void reload() {
    }

    public void save() {
    }

    public boolean hasPlayer(UUID uuid) {
        return repository.hasPlayer(uuid);
    }

    public void ensureDefaults(UUID uuid, String realNickname) {
        if (uuid == null) return;

        String cashNick = getCashNick(uuid);
        if (cashNick == null || cashNick.isBlank()) {
            cashNick = generateUniqueCashNick(uuid);
        }
        repository.ensureDefaults(uuid, realNickname, cashNick);
    }

    public PlayerInfo load(UUID uuid) {
        PlayerInfo info = repository.loadPlayerInfo(uuid);
        if (info == null) {
            repository.ensureDefaults(uuid, "Unknown", generateUniqueCashNick(uuid));
            info = repository.loadPlayerInfo(uuid);
        }

        if (info == null) {
            return null;
        }

        String cashNick = normalizeCashNick(info.getCashNick());
        if (cashNick.isBlank()) {
            cashNick = generateUniqueCashNick(uuid);
            info.setCashNick(cashNick);
            repository.savePlayerInfo(info);
        } else if (!cashNick.equals(info.getCashNick())) {
            info.setCashNick(cashNick);
            repository.savePlayerInfo(info);
        }

        return info;
    }

    public void save(PlayerInfo info) {
        if (info == null) return;
        String cashNick = normalizeCashNick(info.getCashNick());
        if (cashNick.isBlank()) {
            cashNick = generateUniqueCashNick(info.getUuid());
            info.setCashNick(cashNick);
        }
        repository.savePlayerInfo(info);
    }

    public String getCashNick(UUID uuid) {
        String value = repository.getCashNick(uuid);
        return value == null ? "" : normalizeCashNick(value);
    }

    public void setCashNick(UUID uuid, String cashNick) {
        repository.setCashNick(uuid, normalizeCashNick(cashNick));
    }

    public String regenerateCashNick(UUID uuid) {
        String newCashNick = generateUniqueCashNick(uuid);
        setCashNick(uuid, newCashNick);
        return newCashNick;
    }

    public UUID findUuidByCashNick(String cashNick) {
        return repository.findUuidByCashNick(cashNick);
    }

    public boolean isCashNickTaken(String cashNick, UUID excludeUuid) {
        return repository.isCashNickTaken(cashNick, excludeUuid);
    }

    public String generateUniqueCashNick(UUID excludeUuid) {
        for (int i = 0; i < 5000; i++) {
            String nick = randomCashNick();
            if (!isCashNickTaken(nick, excludeUuid)) {
                return nick;
            }
        }
        throw new IllegalStateException("cashNick 생성 실패: 중복이 너무 많습니다.");
    }

    private String randomCashNick() {
        char a = CASH_NICK_LETTERS.charAt(RANDOM.nextInt(CASH_NICK_LETTERS.length()));
        char b = CASH_NICK_LETTERS.charAt(RANDOM.nextInt(CASH_NICK_LETTERS.length()));
        char c = CASH_NICK_LETTERS.charAt(RANDOM.nextInt(CASH_NICK_LETTERS.length()));
        int n1 = RANDOM.nextInt(10);
        int n2 = RANDOM.nextInt(10);
        return "" + a + b + c + n1 + n2;
    }

    private String normalizeCashNick(String cashNick) {
        if (cashNick == null) return "";
        return cashNick.trim().toUpperCase(Locale.ROOT);
    }

    public void clearCustomNickname(UUID uuid) {
        repository.setCustomNickname(uuid, null);
    }

    public String getCustomNickname(UUID uuid) {
        String value = repository.getCustomNickname(uuid);
        if (value == null) return null;
        value = value.trim();
        return value.isEmpty() ? null : value;
    }

    public String getRealNickname(UUID uuid) {
        return repository.getRealNickname(uuid);
    }

    public boolean isCustomNicknameTaken(String nickname, UUID excludeUuid) {
        return repository.isCustomNicknameTaken(nickname, excludeUuid);
    }

    public UUID findUuidByCustomNickname(String nickname) {
        return repository.findUuidByCustomNickname(nickname);
    }

    public UUID findUuidByRealNickname(String realNickname) {
        return repository.findUuidByRealNickname(realNickname);
    }

    public String findCustomNicknameByRealNickname(String realNickname) {
        UUID uuid = findUuidByRealNickname(realNickname);
        return uuid == null ? null : getCustomNickname(uuid);
    }

    public String findRealNicknameByCustomNickname(String customNickname) {
        UUID uuid = findUuidByCustomNickname(customNickname);
        return uuid == null ? null : getRealNickname(uuid);
    }

    public long getMoney(UUID uuid) {
        return repository.getMoney(uuid);
    }

    public void setMoney(UUID uuid, long money) {
        repository.setMoney(uuid, Math.max(0L, money));
    }

    public long getCash(UUID uuid) {
        return repository.getCash(uuid);
    }

    public void setCash(UUID uuid, long cash) {
        repository.setCash(uuid, Math.max(0L, cash));
    }

    public int getEnergyPoints(UUID uuid) {
        return loadStateInt(uuid, "energyPoints", 0);
    }

    public void setEnergyPoints(UUID uuid, int energyPoints) {
        setStateInt(uuid, "energyPoints", Math.max(0, energyPoints));
    }

    public int getSkillDrawTickets(UUID uuid) {
        return loadStateInt(uuid, "skillDrawTickets", 0);
    }

    public void setSkillDrawTickets(UUID uuid, int amount) {
        setStateInt(uuid, "skillDrawTickets", Math.max(0, amount));
    }

    public int getPetDrawTickets(UUID uuid) {
        return loadStateInt(uuid, "petDrawTickets", 0);
    }

    public void setPetDrawTickets(UUID uuid, int amount) {
        setStateInt(uuid, "petDrawTickets", Math.max(0, amount));
    }

    public void addPetDrawTickets(UUID uuid, int amount) {
        if (amount <= 0) return;
        setPetDrawTickets(uuid, getPetDrawTickets(uuid) + amount);
    }

    public boolean takePetDrawTickets(UUID uuid, int amount) {
        if (amount <= 0) return true;
        int current = getPetDrawTickets(uuid);
        if (current < amount) return false;
        setPetDrawTickets(uuid, current - amount);
        return true;
    }

    public Set<UUID> getAllUuids() {
        return repository.getAllUuids();
    }

    public boolean hasTutorial(UUID uuid) {
        return repository.loadStateConfig(uuid).map(cfg -> cfg.isSet("tutorial")).orElse(false);
    }

    public int getTutorial(UUID uuid) {
        return loadStateInt(uuid, "tutorial", 0);
    }

    public void setTutorial(UUID uuid, int tutorial) {
        setStateInt(uuid, "tutorial", tutorial);
    }

    public void ensureTutorial(UUID uuid) {
        repository.ensurePlayerRow(uuid);
    }

    public String getAttendanceLastClaimDate(UUID uuid) {
        return loadStateString(uuid, "attendance.lastClaimDate", "");
    }

    public void setAttendanceLastClaimDate(UUID uuid, String date) {
        setStateValue(uuid, "attendance.lastClaimDate", date == null ? "" : date);
    }

    public int getAttendanceRewardDay(UUID uuid) {
        return loadStateInt(uuid, "attendance.rewardDay", 0);
    }

    public void setAttendanceRewardDay(UUID uuid, int day) {
        setStateInt(uuid, "attendance.rewardDay", Math.max(0, Math.min(28, day)));
    }

    public int getAttendanceKillCount(UUID uuid) {
        return loadStateInt(uuid, "attendance.killCount", 0);
    }

    public void setAttendanceKillCount(UUID uuid, int count) {
        setStateInt(uuid, "attendance.killCount", Math.max(0, Math.min(50, count)));
    }

    public boolean hasAttendancePass(UUID uuid) {
        return loadStateBoolean(uuid, "attendance.pass", false);
    }

    public void setAttendancePass(UUID uuid, boolean value) {
        setStateValue(uuid, "attendance.pass", value);
    }

    public String getAttendanceMonth(UUID uuid) {
        return loadStateString(uuid, "attendance.month", "");
    }

    public void setAttendanceMonth(UUID uuid, String month) {
        setStateValue(uuid, "attendance.month", month == null ? "" : month);
    }

    public String getAttendancePassMonth(UUID uuid) {
        return loadStateString(uuid, "attendance.passMonth", "");
    }

    public void setAttendancePassMonth(UUID uuid, String month) {
        setStateValue(uuid, "attendance.passMonth", month == null ? "" : month);
    }

    public int getAttendanceExtraClaimCount(UUID uuid) {
        return loadStateInt(uuid, "attendance.extraClaimCount", 0);
    }

    public void setAttendanceExtraClaimCount(UUID uuid, int count) {
        setStateInt(uuid, "attendance.extraClaimCount", Math.max(0, count));
    }

    public List<Integer> getAttendancePassBonusClaimedDays(UUID uuid) {
        return repository.loadStateConfig(uuid)
                .map(cfg -> cfg.getIntegerList("attendance.passBonusClaimedDays"))
                .orElse(Collections.emptyList());
    }

    public void setAttendancePassBonusClaimedDays(UUID uuid, Collection<Integer> days) {
        java.util.ArrayList<Integer> clean = new java.util.ArrayList<>();
        if (days != null) {
            for (Integer day : days) {
                if (day != null && day > 0 && day <= 28 && !clean.contains(day)) {
                    clean.add(day);
                }
            }
        }
        setStateValue(uuid, "attendance.passBonusClaimedDays", clean);
    }

    public boolean isAttendancePassBonusClaimedDay(UUID uuid, int day) {
        return getAttendancePassBonusClaimedDays(uuid).contains(day);
    }

    public void setAttendancePassBonusClaimedDay(UUID uuid, int day, boolean value) {
        if (day <= 0 || day > 28) return;
        java.util.ArrayList<Integer> days = new java.util.ArrayList<>(getAttendancePassBonusClaimedDays(uuid));
        if (value) {
            if (!days.contains(day)) days.add(day);
        } else {
            days.remove(Integer.valueOf(day));
        }
        setAttendancePassBonusClaimedDays(uuid, days);
    }

    public void clearAttendancePassBonusClaimedDays(UUID uuid) {
        setAttendancePassBonusClaimedDays(uuid, Collections.emptyList());
    }

    private int loadStateInt(UUID uuid, String path, int fallback) {
        return repository.loadStateConfig(uuid).map(cfg -> cfg.getInt(path, fallback)).orElse(fallback);
    }

    private boolean loadStateBoolean(UUID uuid, String path, boolean fallback) {
        return repository.loadStateConfig(uuid).map(cfg -> cfg.getBoolean(path, fallback)).orElse(fallback);
    }

    private String loadStateString(UUID uuid, String path, String fallback) {
        return repository.loadStateConfig(uuid).map(cfg -> cfg.getString(path, fallback)).orElse(fallback);
    }

    private void setStateInt(UUID uuid, String path, int value) {
        setStateValue(uuid, path, value);
    }

    private void setStateValue(UUID uuid, String path, Object value) {
        if (uuid == null) return;
        org.bukkit.configuration.file.YamlConfiguration cfg = repository.loadStateConfig(uuid)
                .orElseGet(org.bukkit.configuration.file.YamlConfiguration::new);
        cfg.set(path, value);
        repository.saveStateConfig(uuid, cfg);
    }
}
