// PlayerState.java
package org.y0x79min.rPG_Server;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

public class PlayerState {

    private final UUID playerId;

    // 메타
    private int level;
    private int exp;

    // 현재 체력/마나 (실제 값)
    private double currentHealth;
    private double currentMana;

    // 최종 18대 스탯
    private final BasicStats stats;

    // 원인별 스탯 리스트
    private final BasicStats weaponStats;       // 무기
    private final BasicStats armorStats;        // 방어구
    private final BasicStats bossSoulStats;     // 보스 영혼
    private final BasicStats buffStats;         // 버프
    private final BasicStats achievementStats;  // 업적

    // 보스 영혼, 버프, 업적 원본 데이터
    private final Map<String, Integer> bossSoulExtraAttack; // 보스이름 -> 추가 공격력
    private final Map<String, ActiveBuff> activeBuffs;      // 버프ID -> 활성 버프 스냅샷
    private final Map<String, Integer> biomeSoulLevels;     // 분류.entry -> 영혼 레벨
    private final Set<String> achievementIds;               // 업적 ID들
    private final Map<String, Integer> achievementProgress; // 업적 현재 진행도
    private final Map<String, Long> achievementAchievedAt;  // 업적 달성 시각(ms)
    private String equippedAchievementId;                   // 채팅 앞머리 장착 업적
    private final Map<String, Integer> lifeSkillLevels;     // 생활스킬 레벨
    private final Map<String, Integer> lifeSkillExp;        // 생활스킬 경험치
    private final Map<String, Integer> gachaSkillLevels;
    private final Map<String, Integer> gachaSkillExp;
    private final Map<String, Boolean> gachaSkillEnabled;
    private final Map<String, Integer> normalSkillLevels;
    private final Map<String, Integer> normalSkillExp;
    private final Map<String, Boolean> normalSkillEnabled;
    private final Map<String, String> skillShortcuts;
    private final Map<String, Integer> petLevels;
    private final Map<String, Integer> petExp;
    private String summonedPetId = "";
    private int petFood;

    private int energyPoints;
    private int farmingPoints;
    private int lumberPoints;
    private int skillDrawTickets;
    private int petDrawTickets;
    private int skillDrawLevel;
    private int skillDrawExp;
    private int petDrawLevel;
    private int petDrawExp;
    private int guaranteedPetAGradeDrawTickets;
    private boolean petDrawLevel5RewardClaimed;
    private int abilityPoints;
    private int abilityLevel;
    private int abilityExp;
    private final EnumMap<EnhanceInfo.Res, Integer> dedicatedEnhanceResources;
    private final List<AbilityLine> abilityLines;
    private int tutorial;
    private int questNumber;
    private int questProgress;
    private String attendanceLastClaimDate = "";
    private int attendanceRewardDay;
    private int attendanceKillCount;
    private boolean attendancePass;
    private String attendanceMonth = "";
    private String attendancePassMonth = "";
    private int attendancePassRewardMultiplier;
    private int attendanceExtraClaimCount;
    private final Set<Integer> attendancePassBonusClaimedDays;
    private int treasureNormalChests;
    private int treasureAdvancedChests;
    private String treasureDailyDate = "";
    private int treasureNormalDailyAcquired;
    private int treasureAdvancedDailyAcquired;
    private long treasurePassExpireAt;
    private String dailyQuestDate = "";
    private int dailyQuestAvailableCount;
    private int dailyQuestCompletedCount;
    private String dailyQuestActiveBossKey = "";
    private int dailyQuestActiveLevel;
    private boolean dailyQuestReadyToClaim;
    private final List<DailyQuestOffer> dailyQuestOffers;
    private final Set<String> dailyQuestExcludedBossKeys;
    private boolean secondJobCompleted;
    private int secondJobQuestStep;
    private int secondJobQuestProgress;
    private boolean thirdJobCompleted;
    private int thirdJobQuestStep;
    private int thirdJobQuestProgress;
    private final Map<String, VoteRewardRecord> voteRewardRecords;
    private final Set<UUID> chatBlockedUuids;
    private final Set<UUID> tradeBlockedUuids;

    // 최종 전투력
    private double finalMinPower;
    private double finalMaxPower;

    //표기 전투력
    private double displayPower;

    // 마지막 피격 시간(ms) - 0이면 아직 안 맞은 상태
    private long lastDamagedAt;

    public PlayerState(UUID playerId) {
        this.playerId = playerId;
        this.level = 1;
        this.exp = 0;

        this.stats = new BasicStats();
        this.weaponStats = new BasicStats();
        this.armorStats = new BasicStats();
        this.bossSoulStats = new BasicStats();
        this.buffStats = new BasicStats();
        this.achievementStats = new BasicStats();

        // 기본값 세팅 (초기 최종 스탯)
        stats.setAttack(0);
        stats.setAttackPercent(100);
        stats.setCritChance(10);
        stats.setCritDamage(130);
        stats.setMinDamage(50);
        stats.setMaxDamage(100);
        stats.setMoveSpeed(100);
        stats.setAttackSpeed(100);
        stats.setMaxHealth(20);
        stats.setDefense(0);

        stats.setHpRegen(0);             // 레벨 적용시 level/10으로 들어감
        stats.setMaxMana(20);
        stats.setManaRegen(0);
        stats.setExpGain(100);           // 경험치 100% 기본
        stats.setExtraOreChance(1);      // 추가 광물 1%
        stats.setExtraOreAmountRange(1); // 추가 광물 개수 범위 1
        stats.setAccuracy(0);
        stats.setEvasion(0);

        stats.setNormalMonsterDamage(100);
        stats.setBossMonsterDamage(100);
        stats.setBasicAttackDamage(100);
        stats.setSkillAttackDamage(100);
        stats.setPetDamagePercent(100);
        stats.setPetSkillCooldownReduction(0);
        stats.setGoldGain(100);
        stats.setLuck(0);
        stats.setSkillCooldownReductionSeconds(0);

        this.currentHealth = stats.getMaxHealth();
        this.currentMana = stats.getMaxMana();

        this.bossSoulExtraAttack = new HashMap<>();
        this.activeBuffs = new HashMap<>();
        this.biomeSoulLevels = new HashMap<>();
        this.achievementIds = new HashSet<>();
        this.achievementProgress = new HashMap<>();
        this.achievementAchievedAt = new HashMap<>();
        this.equippedAchievementId = null;
        this.lifeSkillLevels = new HashMap<>();
        this.lifeSkillExp = new HashMap<>();
        this.lifeSkillLevels.put("fishing_bite_speed", 1);
        this.lifeSkillLevels.put("fishing_big_size", 1);
        this.lifeSkillLevels.put("fishing_rank_up", 1);
        this.lifeSkillLevels.put("fishing_energy_rate", 1);
        this.lifeSkillLevels.put("fishing_resource_rate", 1);
        this.lifeSkillExp.put("fishing_bite_speed", 0);
        this.lifeSkillExp.put("fishing_big_size", 0);
        this.lifeSkillExp.put("fishing_rank_up", 0);
        this.lifeSkillExp.put("fishing_energy_rate", 0);
        this.lifeSkillExp.put("fishing_resource_rate", 0);
        this.gachaSkillLevels = new HashMap<>();
        this.gachaSkillExp = new HashMap<>();
        this.gachaSkillEnabled = new HashMap<>();
        this.normalSkillLevels = new HashMap<>();
        this.normalSkillExp = new HashMap<>();
        this.normalSkillEnabled = new HashMap<>();
        this.skillShortcuts = new HashMap<>();
        this.petLevels = new HashMap<>();
        this.petExp = new HashMap<>();
        this.petFood = 0;
        this.energyPoints = 0;
        this.farmingPoints = 0;
        this.lumberPoints = 0;
        this.skillDrawTickets = 0;
        this.petDrawTickets = 0;
        this.skillDrawLevel = 1;
        this.skillDrawExp = 0;
        this.petDrawLevel = 1;
        this.petDrawExp = 0;
        this.guaranteedPetAGradeDrawTickets = 0;
        this.petDrawLevel5RewardClaimed = false;
        this.abilityPoints = 0;
        this.abilityLevel = 1;
        this.abilityExp = 0;
        this.dedicatedEnhanceResources = DedicatedEnhanceResource.newMap();
        this.abilityLines = new ArrayList<>();
        this.tutorial = 0;
        this.questNumber = 0;
        this.questProgress = 0;
        this.attendanceLastClaimDate = "";
        this.attendanceRewardDay = 0;
        this.attendanceKillCount = 0;
        this.attendancePass = false;
        this.attendanceMonth = "";
        this.attendancePassMonth = "";
        this.attendancePassRewardMultiplier = 0;
        this.attendanceExtraClaimCount = 0;
        this.attendancePassBonusClaimedDays = new HashSet<>();
        this.treasureNormalChests = 0;
        this.treasureAdvancedChests = 0;
        this.treasureDailyDate = "";
        this.treasureNormalDailyAcquired = 0;
        this.treasureAdvancedDailyAcquired = 0;
        this.treasurePassExpireAt = 0L;
        this.dailyQuestDate = "";
        this.dailyQuestAvailableCount = 2;
        this.dailyQuestCompletedCount = 0;
        this.dailyQuestActiveBossKey = "";
        this.dailyQuestActiveLevel = 0;
        this.dailyQuestReadyToClaim = false;
        this.dailyQuestOffers = new ArrayList<>();
        this.dailyQuestExcludedBossKeys = new HashSet<>();
        this.secondJobCompleted = false;
        this.secondJobQuestStep = 0;
        this.secondJobQuestProgress = 0;
        this.thirdJobCompleted = false;
        this.thirdJobQuestStep = 0;
        this.thirdJobQuestProgress = 0;
        this.voteRewardRecords = new HashMap<>();
        this.chatBlockedUuids = new HashSet<>();
        this.tradeBlockedUuids = new HashSet<>();

        this.finalMinPower = 0;
        this.finalMaxPower = 0;
        this.displayPower = 0;
        this.lastDamagedAt = 0L;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getSummonedPetId() {
        return summonedPetId == null ? "" : summonedPetId;
    }

    public void setSummonedPetId(String summonedPetId) {
        this.summonedPetId = summonedPetId == null ? "" : summonedPetId;
    }

    // --- 메타 값 ---
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = Math.max(1, level); }

    public int getExp() { return exp; }
    public void setExp(int exp) { this.exp = Math.max(0, exp); }

    public double getCurrentHealth() { return currentHealth; }
    public void setCurrentHealth(double currentHealth) {
        double max = stats.getMaxHealth();
        if (max <= 0) max = 1;
        if (currentHealth > max) currentHealth = max;
        if (currentHealth < 0) currentHealth = 0;
        this.currentHealth = currentHealth;
    }

    public double getCurrentMana() { return currentMana; }
    public void setCurrentMana(double currentMana) {
        double max = stats.getMaxMana();
        if (max <= 0) max = 1;
        if (currentMana > max) currentMana = max;
        if (currentMana < 0) currentMana = 0;
        this.currentMana = currentMana;
    }

    public long getLastDamagedAt() { return lastDamagedAt; }
    public void setLastDamagedAt(long lastDamagedAt) { this.lastDamagedAt = lastDamagedAt; }

    // --- 최종 스탯 / 세부 스탯 ---
    public BasicStats getStats() { return stats; }
    public BasicStats getWeaponStats() { return weaponStats; }
    public BasicStats getArmorStats() { return armorStats; }
    public BasicStats getBossSoulStats() { return bossSoulStats; }
    public BasicStats getBuffStats() { return buffStats; }
    public BasicStats getAchievementStats() { return achievementStats; }

    public Map<String, Integer> getBossSoulExtraAttack() { return bossSoulExtraAttack; }
    public Map<String, ActiveBuff> getActiveBuffs() { return activeBuffs; }
    public Map<String, Integer> getBiomeSoulLevels() { return biomeSoulLevels; }
    public Set<String> getAchievementIds() { return achievementIds; }
    public Map<String, Integer> getAchievementProgress() { return achievementProgress; }
    public Map<String, Long> getAchievementAchievedAt() { return achievementAchievedAt; }
    public String getEquippedAchievementId() { return equippedAchievementId; }
    public Map<String, Integer> getLifeSkillLevels() { return lifeSkillLevels; }
    public Map<String, Integer> getLifeSkillExp() { return lifeSkillExp; }
    public Map<String, Integer> getGachaSkillLevels() { return gachaSkillLevels; }
    public Map<String, Integer> getGachaSkillExp() { return gachaSkillExp; }
    public Map<String, Boolean> getGachaSkillEnabled() { return gachaSkillEnabled; }
    public boolean isGachaSkillEnabled(String id) { return gachaSkillEnabled.getOrDefault(id, true); }
    public Map<String, Integer> getNormalSkillLevels() { return normalSkillLevels; }
    public Map<String, Integer> getNormalSkillExp() { return normalSkillExp; }
    public Map<String, Boolean> getNormalSkillEnabled() { return normalSkillEnabled; }
    public boolean isNormalSkillEnabled(String id) { return normalSkillEnabled.getOrDefault(id, false); }
    public Map<String, String> getSkillShortcuts() { return skillShortcuts; }
    public Map<String, Integer> getPetLevels() { return petLevels; }
    public Map<String, Integer> getPetExp() { return petExp; }
    public int getPetFood() { return petFood; }
    public void setPetFood(int petFood) { this.petFood = Math.max(0, petFood); }
    public int getEnergyPoints() { return energyPoints; }
    public void setEnergyPoints(int energyPoints) { this.energyPoints = Math.max(0, energyPoints); }
    public void addEnergyPoints(int amount) {
        if (amount <= 0) return;
        long sum = (long) energyPoints + amount;
        energyPoints = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeEnergyPoints(int amount) {
        if (amount <= 0) return true;
        if (energyPoints < amount) return false;
        energyPoints -= amount;
        return true;
    }
    public int getFarmingPoints() { return farmingPoints; }
    public void setFarmingPoints(int farmingPoints) { this.farmingPoints = Math.max(0, farmingPoints); }
    public void addFarmingPoints(int amount) {
        if (amount <= 0) return;
        long sum = (long) farmingPoints + amount;
        farmingPoints = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeFarmingPoints(int amount) {
        if (amount <= 0) return true;
        if (farmingPoints < amount) return false;
        farmingPoints -= amount;
        return true;
    }
    public int getLumberPoints() { return lumberPoints; }
    public void setLumberPoints(int lumberPoints) { this.lumberPoints = Math.max(0, lumberPoints); }
    public void addLumberPoints(int amount) {
        if (amount <= 0) return;
        long sum = (long) lumberPoints + amount;
        lumberPoints = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeLumberPoints(int amount) {
        if (amount <= 0) return true;
        if (lumberPoints < amount) return false;
        lumberPoints -= amount;
        return true;
    }
    public int getSkillDrawTickets() { return skillDrawTickets; }
    public void setSkillDrawTickets(int skillDrawTickets) { this.skillDrawTickets = Math.max(0, skillDrawTickets); }
    public void addSkillDrawTickets(int amount) {
        if (amount <= 0) return;
        long sum = (long) skillDrawTickets + amount;
        skillDrawTickets = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeSkillDrawTickets(int amount) {
        if (amount <= 0) return true;
        if (skillDrawTickets < amount) return false;
        skillDrawTickets -= amount;
        return true;
    }
    public int getPetDrawTickets() { return petDrawTickets; }
    public void setPetDrawTickets(int petDrawTickets) { this.petDrawTickets = Math.max(0, petDrawTickets); }
    public void addPetDrawTickets(int amount) {
        if (amount <= 0) return;
        long sum = (long) petDrawTickets + amount;
        petDrawTickets = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takePetDrawTickets(int amount) {
        if (amount <= 0) return true;
        if (petDrawTickets < amount) return false;
        petDrawTickets -= amount;
        return true;
    }
    public int getSkillDrawLevel() { return skillDrawLevel; }
    public void setSkillDrawLevel(int skillDrawLevel) {
        this.skillDrawLevel = Math.max(1, Math.min(DrawLevelProfile.MAX_LEVEL, skillDrawLevel));
        if (this.skillDrawLevel >= DrawLevelProfile.MAX_LEVEL) this.skillDrawExp = 0;
    }
    public int getSkillDrawExp() { return skillDrawExp; }
    public void setSkillDrawExp(int skillDrawExp) {
        this.skillDrawExp = Math.max(0, skillDrawExp);
        if (this.skillDrawLevel >= DrawLevelProfile.MAX_LEVEL) this.skillDrawExp = 0;
    }
    public int getPetDrawLevel() { return petDrawLevel; }
    public void setPetDrawLevel(int petDrawLevel) {
        this.petDrawLevel = Math.max(1, Math.min(PetDrawLevelProfile.MAX_LEVEL, petDrawLevel));
        if (this.petDrawLevel >= PetDrawLevelProfile.MAX_LEVEL) this.petDrawExp = 0;
    }
    public int getPetDrawExp() { return petDrawExp; }
    public void setPetDrawExp(int petDrawExp) {
        this.petDrawExp = Math.max(0, petDrawExp);
        if (this.petDrawLevel >= PetDrawLevelProfile.MAX_LEVEL) this.petDrawExp = 0;
    }
    public boolean addSkillDrawExp(int amount) {
        DrawLevelProfile.Progress progress = DrawLevelProfile.addExp(skillDrawLevel, skillDrawExp, amount);
        skillDrawLevel = progress.level();
        skillDrawExp = progress.exp();
        return progress.levelUp();
    }
    public boolean addPetDrawExp(int amount) {
        PetDrawLevelProfile.Progress progress = PetDrawLevelProfile.addExp(petDrawLevel, petDrawExp, amount);
        petDrawLevel = progress.level();
        petDrawExp = progress.exp();
        return progress.levelUp();
    }
    public int getGuaranteedPetAGradeDrawTickets() { return guaranteedPetAGradeDrawTickets; }
    public void setGuaranteedPetAGradeDrawTickets(int amount) { this.guaranteedPetAGradeDrawTickets = Math.max(0, amount); }
    public void addGuaranteedPetAGradeDrawTickets(int amount) {
        if (amount <= 0) return;
        long sum = (long) guaranteedPetAGradeDrawTickets + amount;
        guaranteedPetAGradeDrawTickets = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeGuaranteedPetAGradeDrawTicket() {
        if (guaranteedPetAGradeDrawTickets <= 0) return false;
        guaranteedPetAGradeDrawTickets--;
        return true;
    }
    public boolean isPetDrawLevel5RewardClaimed() { return petDrawLevel5RewardClaimed; }
    public void setPetDrawLevel5RewardClaimed(boolean petDrawLevel5RewardClaimed) {
        this.petDrawLevel5RewardClaimed = petDrawLevel5RewardClaimed;
    }
    public int getAbilityPoints() { return abilityPoints; }
    public void setAbilityPoints(int abilityPoints) { this.abilityPoints = Math.max(0, abilityPoints); }
    public void addAbilityPoints(int amount) {
        if (amount <= 0) return;
        long sum = (long) abilityPoints + amount;
        abilityPoints = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeAbilityPoints(int amount) {
        if (amount <= 0) return true;
        if (abilityPoints < amount) return false;
        abilityPoints -= amount;
        return true;
    }
    public EnumMap<EnhanceInfo.Res, Integer> getDedicatedEnhanceResources() {
        return dedicatedEnhanceResources;
    }
    public int getAbilityLevel() { return abilityLevel; }
    public void setAbilityLevel(int abilityLevel) {
        this.abilityLevel = Math.max(1, Math.min(6, abilityLevel));
        if (this.abilityLevel >= 6) this.abilityExp = 0;
    }
    public int getAbilityExp() { return abilityExp; }
    public void setAbilityExp(int abilityExp) {
        this.abilityExp = Math.max(0, abilityExp);
        if (this.abilityLevel >= 6) this.abilityExp = 0;
    }
    public List<AbilityLine> getAbilityLines() { return abilityLines; }
    public int getLockedAbilityLineCount() {
        int count = 0;
        for (AbilityLine line : abilityLines) {
            if (line != null && line.isLocked()) count++;
        }
        return count;
    }
    public static class AbilityLine {
        private String statId;
        private double value;
        private int level;
        private int chance;
        private boolean locked;

        public AbilityLine(String statId, double value, int level, int chance, boolean locked) {
            this.statId = statId == null ? "" : statId;
            this.value = value;
            this.level = Math.max(1, Math.min(6, level));
            this.chance = Math.max(1, Math.min(3, chance));
            this.locked = locked;
        }

        public String getStatId() { return statId == null ? "" : statId; }
        public void setStatId(String statId) { this.statId = statId == null ? "" : statId; }
        public double getValue() { return value; }
        public void setValue(double value) { this.value = value; }
        public int getLevel() { return level; }
        public void setLevel(int level) { this.level = Math.max(1, Math.min(6, level)); }
        public int getChance() { return chance; }
        public void setChance(int chance) { this.chance = Math.max(1, Math.min(3, chance)); }
        public boolean isLocked() { return locked; }
        public void setLocked(boolean locked) { this.locked = locked; }
    }
    public int getTutorial() { return tutorial; }
    public void setTutorial(int tutorial) { this.tutorial = tutorial; }
    public int getQuestNumber() { return questNumber; }
    public void setQuestNumber(int questNumber) { this.questNumber = Math.max(0, questNumber); }
    public int getQuestProgress() { return questProgress; }
    public void setQuestProgress(int questProgress) { this.questProgress = Math.max(0, questProgress); }
    public String getAttendanceLastClaimDate() { return attendanceLastClaimDate; }
    public void setAttendanceLastClaimDate(String attendanceLastClaimDate) {
        this.attendanceLastClaimDate = attendanceLastClaimDate == null ? "" : attendanceLastClaimDate;
    }
    public int getAttendanceRewardDay() { return attendanceRewardDay; }
    public void setAttendanceRewardDay(int attendanceRewardDay) {
        this.attendanceRewardDay = Math.max(0, Math.min(28, attendanceRewardDay));
    }
    public int getAttendanceKillCount() { return attendanceKillCount; }
    public void setAttendanceKillCount(int attendanceKillCount) {
        this.attendanceKillCount = Math.max(0, Math.min(50, attendanceKillCount));
    }
    public boolean hasAttendancePass() { return attendancePass; }
    public void setAttendancePass(boolean attendancePass) { this.attendancePass = attendancePass; }
    public String getAttendanceMonth() { return attendanceMonth; }
    public void setAttendanceMonth(String attendanceMonth) {
        this.attendanceMonth = attendanceMonth == null ? "" : attendanceMonth;
    }
    public String getAttendancePassMonth() { return attendancePassMonth; }
    public void setAttendancePassMonth(String attendancePassMonth) {
        this.attendancePassMonth = attendancePassMonth == null ? "" : attendancePassMonth;
    }
    public int getAttendancePassRewardMultiplier() { return attendancePassRewardMultiplier; }
    public void setAttendancePassRewardMultiplier(int attendancePassRewardMultiplier) {
        this.attendancePassRewardMultiplier = switch (attendancePassRewardMultiplier) {
            case 2, 3 -> attendancePassRewardMultiplier;
            default -> 0;
        };
    }
    public int getAttendanceExtraClaimCount() { return attendanceExtraClaimCount; }
    public void setAttendanceExtraClaimCount(int attendanceExtraClaimCount) {
        this.attendanceExtraClaimCount = Math.max(0, attendanceExtraClaimCount);
    }
    public Set<Integer> getAttendancePassBonusClaimedDays() { return attendancePassBonusClaimedDays; }
    public void setAttendancePassBonusClaimedDays(java.util.Collection<Integer> days) {
        attendancePassBonusClaimedDays.clear();
        if (days == null) return;
        for (Integer day : days) {
            if (day != null && day > 0 && day <= 28) {
                attendancePassBonusClaimedDays.add(day);
            }
        }
    }
    public boolean isAttendancePassBonusClaimedDay(int day) {
        return attendancePassBonusClaimedDays.contains(day);
    }
    public void setAttendancePassBonusClaimedDay(int day, boolean value) {
        if (day <= 0 || day > 28) return;
        if (value) {
            attendancePassBonusClaimedDays.add(day);
        } else {
            attendancePassBonusClaimedDays.remove(day);
        }
    }
    public void clearAttendancePassBonusClaimedDays() {
        attendancePassBonusClaimedDays.clear();
    }
    public int getTreasureNormalChests() { return treasureNormalChests; }
    public void setTreasureNormalChests(int treasureNormalChests) {
        this.treasureNormalChests = Math.max(0, treasureNormalChests);
    }
    public void addTreasureNormalChests(int amount) {
        if (amount <= 0) return;
        long sum = (long) treasureNormalChests + amount;
        treasureNormalChests = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeTreasureNormalChests(int amount) {
        if (amount <= 0) return true;
        if (treasureNormalChests < amount) return false;
        treasureNormalChests -= amount;
        return true;
    }
    public int getTreasureAdvancedChests() { return treasureAdvancedChests; }
    public void setTreasureAdvancedChests(int treasureAdvancedChests) {
        this.treasureAdvancedChests = Math.max(0, treasureAdvancedChests);
    }
    public void addTreasureAdvancedChests(int amount) {
        if (amount <= 0) return;
        long sum = (long) treasureAdvancedChests + amount;
        treasureAdvancedChests = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public boolean takeTreasureAdvancedChests(int amount) {
        if (amount <= 0) return true;
        if (treasureAdvancedChests < amount) return false;
        treasureAdvancedChests -= amount;
        return true;
    }
    public String getTreasureDailyDate() { return treasureDailyDate; }
    public void setTreasureDailyDate(String treasureDailyDate) {
        this.treasureDailyDate = treasureDailyDate == null ? "" : treasureDailyDate;
    }
    public int getTreasureNormalDailyAcquired() { return treasureNormalDailyAcquired; }
    public void setTreasureNormalDailyAcquired(int treasureNormalDailyAcquired) {
        this.treasureNormalDailyAcquired = Math.max(0, treasureNormalDailyAcquired);
    }
    public int getTreasureAdvancedDailyAcquired() { return treasureAdvancedDailyAcquired; }
    public void setTreasureAdvancedDailyAcquired(int treasureAdvancedDailyAcquired) {
        this.treasureAdvancedDailyAcquired = Math.max(0, treasureAdvancedDailyAcquired);
    }
    public long getTreasurePassExpireAt() { return treasurePassExpireAt; }
    public void setTreasurePassExpireAt(long treasurePassExpireAt) {
        this.treasurePassExpireAt = Math.max(0L, treasurePassExpireAt);
    }
    public String getDailyQuestDate() { return dailyQuestDate; }
    public void setDailyQuestDate(String dailyQuestDate) {
        this.dailyQuestDate = dailyQuestDate == null ? "" : dailyQuestDate;
    }
    public int getDailyQuestAvailableCount() { return dailyQuestAvailableCount; }
    public void setDailyQuestAvailableCount(int dailyQuestAvailableCount) {
        this.dailyQuestAvailableCount = Math.max(0, dailyQuestAvailableCount);
    }
    public void addDailyQuestAvailableCount(int amount) {
        if (amount <= 0) return;
        long sum = (long) dailyQuestAvailableCount + amount;
        dailyQuestAvailableCount = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }
    public int getDailyQuestCompletedCount() { return dailyQuestCompletedCount; }
    public void setDailyQuestCompletedCount(int dailyQuestCompletedCount) {
        this.dailyQuestCompletedCount = Math.max(0, dailyQuestCompletedCount);
    }
    public String getDailyQuestActiveBossKey() { return dailyQuestActiveBossKey == null ? "" : dailyQuestActiveBossKey; }
    public void setDailyQuestActiveBossKey(String dailyQuestActiveBossKey) {
        this.dailyQuestActiveBossKey = dailyQuestActiveBossKey == null ? "" : dailyQuestActiveBossKey;
    }
    public int getDailyQuestActiveLevel() { return dailyQuestActiveLevel; }
    public void setDailyQuestActiveLevel(int dailyQuestActiveLevel) {
        this.dailyQuestActiveLevel = Math.max(0, dailyQuestActiveLevel);
    }
    public boolean isDailyQuestReadyToClaim() { return dailyQuestReadyToClaim; }
    public void setDailyQuestReadyToClaim(boolean dailyQuestReadyToClaim) {
        this.dailyQuestReadyToClaim = dailyQuestReadyToClaim;
    }
    public List<DailyQuestOffer> getDailyQuestOffers() { return dailyQuestOffers; }
    public Set<String> getDailyQuestExcludedBossKeys() { return dailyQuestExcludedBossKeys; }
    public boolean isSecondJobCompleted() { return secondJobCompleted; }
    public void setSecondJobCompleted(boolean secondJobCompleted) { this.secondJobCompleted = secondJobCompleted; }
    public int getSecondJobQuestStep() { return secondJobQuestStep; }
    public void setSecondJobQuestStep(int secondJobQuestStep) {
        this.secondJobQuestStep = Math.max(0, secondJobQuestStep);
    }
    public int getSecondJobQuestProgress() { return secondJobQuestProgress; }
    public void setSecondJobQuestProgress(int secondJobQuestProgress) {
        this.secondJobQuestProgress = Math.max(0, secondJobQuestProgress);
    }
    public boolean isThirdJobCompleted() { return thirdJobCompleted; }
    public void setThirdJobCompleted(boolean thirdJobCompleted) { this.thirdJobCompleted = thirdJobCompleted; }
    public int getThirdJobQuestStep() { return thirdJobQuestStep; }
    public void setThirdJobQuestStep(int thirdJobQuestStep) {
        this.thirdJobQuestStep = Math.max(0, thirdJobQuestStep);
    }
    public int getThirdJobQuestProgress() { return thirdJobQuestProgress; }
    public void setThirdJobQuestProgress(int thirdJobQuestProgress) {
        this.thirdJobQuestProgress = Math.max(0, thirdJobQuestProgress);
    }
    public Map<String, VoteRewardRecord> getVoteRewardRecords() { return voteRewardRecords; }
    public Set<UUID> getChatBlockedUuids() { return chatBlockedUuids; }
    public Set<UUID> getTradeBlockedUuids() { return tradeBlockedUuids; }
    public boolean isChatBlocked(UUID uuid) { return uuid != null && chatBlockedUuids.contains(uuid); }
    public boolean isTradeBlocked(UUID uuid) { return uuid != null && tradeBlockedUuids.contains(uuid); }
    public boolean addChatBlock(UUID uuid) { return uuid != null && chatBlockedUuids.add(uuid); }
    public boolean removeChatBlock(UUID uuid) { return uuid != null && chatBlockedUuids.remove(uuid); }
    public boolean addTradeBlock(UUID uuid) { return uuid != null && tradeBlockedUuids.add(uuid); }
    public boolean removeTradeBlock(UUID uuid) { return uuid != null && tradeBlockedUuids.remove(uuid); }
    public void setChatBlockedUuids(Collection<UUID> uuids) {
        chatBlockedUuids.clear();
        if (uuids != null) chatBlockedUuids.addAll(uuids);
    }
    public void setTradeBlockedUuids(Collection<UUID> uuids) {
        tradeBlockedUuids.clear();
        if (uuids != null) tradeBlockedUuids.addAll(uuids);
    }
    public VoteRewardRecord getVoteRewardRecord(String serviceKey) {
        if (serviceKey == null || serviceKey.isBlank()) return null;
        return voteRewardRecords.get(serviceKey);
    }
    public void setVoteRewardRecord(String serviceKey, String serviceName, String lastRewardDate, String lastRewardAt) {
        if (serviceKey == null || serviceKey.isBlank()) return;
        voteRewardRecords.put(serviceKey, new VoteRewardRecord(serviceName, lastRewardDate, lastRewardAt));
    }
    public void setDailyQuestExcludedBossKeys(Collection<String> bossKeys) {
        dailyQuestExcludedBossKeys.clear();
        if (bossKeys == null) return;
        for (String key : bossKeys) {
            if (key != null && !key.isBlank()) {
                dailyQuestExcludedBossKeys.add(key);
            }
        }
    }
    public void clearDailyQuestProgress() {
        dailyQuestAvailableCount = 2;
        dailyQuestCompletedCount = 0;
        dailyQuestActiveBossKey = "";
        dailyQuestActiveLevel = 0;
        dailyQuestReadyToClaim = false;
        dailyQuestOffers.clear();
        dailyQuestExcludedBossKeys.clear();
    }
    public void setEquippedAchievementId(String equippedAchievementId) {
        this.equippedAchievementId = equippedAchievementId;
    }

    public static class DailyQuestOffer {
        private String bossKey;
        private int level;

        public DailyQuestOffer(String bossKey, int level) {
            this.bossKey = bossKey == null ? "" : bossKey;
            this.level = Math.max(1, level);
        }

        public String getBossKey() { return bossKey == null ? "" : bossKey; }
        public void setBossKey(String bossKey) { this.bossKey = bossKey == null ? "" : bossKey; }
        public int getLevel() { return level; }
        public void setLevel(int level) { this.level = Math.max(1, level); }
    }

    public static class VoteRewardRecord {
        private String serviceName;
        private String lastRewardDate;
        private String lastRewardAt;

        public VoteRewardRecord(String serviceName, String lastRewardDate, String lastRewardAt) {
            this.serviceName = serviceName == null ? "" : serviceName;
            this.lastRewardDate = lastRewardDate == null ? "" : lastRewardDate;
            this.lastRewardAt = lastRewardAt == null ? "" : lastRewardAt;
        }

        public String getServiceName() { return serviceName == null ? "" : serviceName; }
        public void setServiceName(String serviceName) { this.serviceName = serviceName == null ? "" : serviceName; }
        public String getLastRewardDate() { return lastRewardDate == null ? "" : lastRewardDate; }
        public void setLastRewardDate(String lastRewardDate) { this.lastRewardDate = lastRewardDate == null ? "" : lastRewardDate; }
        public String getLastRewardAt() { return lastRewardAt == null ? "" : lastRewardAt; }
        public void setLastRewardAt(String lastRewardAt) { this.lastRewardAt = lastRewardAt == null ? "" : lastRewardAt; }
    }

    public double getFinalMinPower() { return finalMinPower; }
    public void setFinalMinPower(double finalMinPower) { this.finalMinPower = finalMinPower; }

    public double getFinalMaxPower() { return finalMaxPower; }
    public void setFinalMaxPower(double finalMaxPower) { this.finalMaxPower = finalMaxPower; }

    public double getDisplayPower() { return displayPower; }
    public void setDisplayPower(double displayPower) { this.displayPower = displayPower; }

    // --- 편의용 래퍼 (기존 코드 호환용) ---

    public double getAttack() { return stats.getAttack(); }
    public void setAttack(double v) { stats.setAttack(v); }

    public double getAttackPercent() { return stats.getAttackPercent(); }
    public void setAttackPercent(double v) { stats.setAttackPercent(v); }

    public double getCritChance() { return stats.getCritChance(); }
    public void setCritChance(double v) { stats.setCritChance(v); }

    public double getCritDamage() { return stats.getCritDamage(); }
    public void setCritDamage(double v) { stats.setCritDamage(v); }

    public double getMinDamage() { return stats.getMinDamage(); }
    public void setMinDamage(double v) { stats.setMinDamage(v); }

    public double getMaxDamage() { return stats.getMaxDamage(); }
    public void setMaxDamage(double v) { stats.setMaxDamage(v); }

    public double getMoveSpeed() { return stats.getMoveSpeed(); }
    public void setMoveSpeed(double v) { stats.setMoveSpeed(v); }

    public double getAttackSpeed() { return stats.getAttackSpeed(); }
    public void setAttackSpeed(double v) { stats.setAttackSpeed(v); }

    public double getMaxHealth() { return stats.getMaxHealth(); }
    public void setMaxHealth(double v) { stats.setMaxHealth(v); }

    public double getDefense() { return stats.getDefense(); }
    public void setDefense(double v) { stats.setDefense(v); }

    public double getHpRegen() { return stats.getHpRegen(); }
    public void setHpRegen(double v) { stats.setHpRegen(v); }

    public double getMaxMana() { return stats.getMaxMana(); }
    public void setMaxMana(double v) { stats.setMaxMana(v); }

    public double getManaRegen() { return stats.getManaRegen(); }
    public void setManaRegen(double v) { stats.setManaRegen(v); }

    public double getExpGain() { return stats.getExpGain(); }
    public void setExpGain(double v) { stats.setExpGain(v); }

    public double getExtraOreChance() { return stats.getExtraOreChance(); }
    public void setExtraOreChance(double v) { stats.setExtraOreChance(v); }

    public double getExtraOreAmountRange() { return stats.getExtraOreAmountRange(); }
    public void setExtraOreAmountRange(double v) { stats.setExtraOreAmountRange(v); }

    public double getAccuracy() { return stats.getAccuracy(); }
    public void setAccuracy(double v) { stats.setAccuracy(v); }

    public double getEvasion() { return stats.getEvasion(); }
    public void setEvasion(double v) { stats.setEvasion(v); }

    public double getNormalMonsterDamage() { return stats.getNormalMonsterDamage(); }
    public void setNormalMonsterDamage(double v) { stats.setNormalMonsterDamage(v); }

    public double getBossMonsterDamage() { return stats.getBossMonsterDamage(); }
    public void setBossMonsterDamage(double v) { stats.setBossMonsterDamage(v); }

    public double getBasicAttackDamage() { return stats.getBasicAttackDamage(); }
    public void setBasicAttackDamage(double v) { stats.setBasicAttackDamage(v); }

    public double getSkillAttackDamage() { return stats.getSkillAttackDamage(); }
    public void setSkillAttackDamage(double v) { stats.setSkillAttackDamage(v); }

    public double getPetDamagePercent() { return stats.getPetDamagePercent(); }
    public void setPetDamagePercent(double v) { stats.setPetDamagePercent(v); }

    public double getPetSkillCooldownReduction() { return stats.getPetSkillCooldownReduction(); }
    public void setPetSkillCooldownReduction(double v) { stats.setPetSkillCooldownReduction(v); }

    public double getGoldGain() { return stats.getGoldGain(); }
    public void setGoldGain(double v) { stats.setGoldGain(v); }

    public double getLuck() { return stats.getLuck(); }
    public void setLuck(double v) { stats.setLuck(v); }

    public double getSkillCooldownReductionSeconds() { return stats.getSkillCooldownReductionSeconds(); }
    public void setSkillCooldownReductionSeconds(double v) { stats.setSkillCooldownReductionSeconds(v); }


    // PlayerState.java

    public void setCurrentHealthRaw(double currentHealth) {
        this.currentHealth = currentHealth;
    }
    private final Map<String, String> bossSoulStatTypeByRegion = new HashMap<>();

    public Map<String, String> getBossSoulStatTypeByRegion() {
        return bossSoulStatTypeByRegion;
    }
    public void setCurrentManaRaw(double currentMana) {
        this.currentMana = currentMana;
    }

}
