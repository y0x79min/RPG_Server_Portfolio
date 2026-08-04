// PlayerInfo.java
package org.y0x79min.rPG_Server.playerinfo;

import java.util.UUID;

public class PlayerInfo {

    private final UUID uuid;

    private String realNickname;
    private String customNickname;
    private long money;
    private long cash;

    private int energyPoints;
    private int skillDrawTickets;

    // ✅ 추가: 펫 뽑기권
    private int petDrawTickets;

    // ✅ 튜토리얼
    private int tutorial;

    // ✅ 출석체크
    // yyyy-MM-dd 형식. 없으면 ""
    private String attendanceLastClaimDate;

    // 이번 달에 마지막으로 받은 출석 일자. 0~28
    private int attendanceRewardDay;

    // 출석 보상용 몬스터 처치 수. 0~50
    private int attendanceKillCount;

    // 출석 패스 영구 보유 여부
    private boolean attendancePass;

    private String attendanceMonth = "";
    private String attendancePassMonth = "";
    private int attendanceExtraClaimCount = 0;

    private String cashNick;
    private final java.util.Set<Integer> attendancePassBonusClaimedDays = new java.util.HashSet<>();


    public PlayerInfo(
            UUID uuid,
            String realNickname,
            String customNickname,
            long money,
            long cash,
            int energyPoints,
            int skillDrawTickets,
            int petDrawTickets,
            int tutorial,
            String attendanceLastClaimDate,
            int attendanceRewardDay,
            int attendanceKillCount,
            boolean attendancePass,
            String cashNick
    ) {
        this.uuid = uuid;
        this.realNickname = realNickname;
        this.customNickname = (customNickname == null || customNickname.trim().isEmpty()) ? null : customNickname.trim();
        this.money = Math.max(0L, money);
        this.cash = Math.max(0L, cash);
        this.energyPoints = Math.max(0, energyPoints);
        this.skillDrawTickets = Math.max(0, skillDrawTickets);
        this.petDrawTickets = Math.max(0, petDrawTickets);
        this.tutorial = tutorial;
        this.attendanceLastClaimDate = attendanceLastClaimDate == null ? "" : attendanceLastClaimDate;
        this.attendanceRewardDay = Math.max(0, Math.min(28, attendanceRewardDay));
        this.attendanceKillCount = Math.max(0, Math.min(50, attendanceKillCount));
        this.attendancePass = attendancePass;
        this.cashNick = normalizeCashNick(cashNick);
    }
    private String normalizeCashNick(String cashNick) {
        if (cashNick == null) return "";
        return cashNick.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public String getCashNick() {
        return cashNick;
    }

    public void setCashNick(String cashNick) {
        this.cashNick = normalizeCashNick(cashNick);
    }
    public String getAttendanceMonth() {
        return attendanceMonth;
    }

    public void setAttendanceMonth(String attendanceMonth) {
        this.attendanceMonth = attendanceMonth == null ? "" : attendanceMonth;
    }

    public String getAttendancePassMonth() {
        return attendancePassMonth;
    }

    public void setAttendancePassMonth(String attendancePassMonth) {
        this.attendancePassMonth = attendancePassMonth == null ? "" : attendancePassMonth;
    }

    public int getAttendanceExtraClaimCount() {
        return attendanceExtraClaimCount;
    }

    public void setAttendanceExtraClaimCount(int attendanceExtraClaimCount) {
        this.attendanceExtraClaimCount = Math.max(0, attendanceExtraClaimCount);
    }

    public boolean isAttendancePassBonusClaimedDay(int day) {
        return attendancePassBonusClaimedDays.contains(day);
    }

    public void setAttendancePassBonusClaimedDay(int day, boolean value) {
        if (day <= 0) return;

        if (value) {
            attendancePassBonusClaimedDays.add(day);
        } else {
            attendancePassBonusClaimedDays.remove(day);
        }
    }

    public void clearAttendancePassBonusClaimedDays() {
        attendancePassBonusClaimedDays.clear();
    }

    public java.util.Set<Integer> getAttendancePassBonusClaimedDays() {
        return attendancePassBonusClaimedDays;
    }

    public void setAttendancePassBonusClaimedDays(java.util.Collection<Integer> days) {
        attendancePassBonusClaimedDays.clear();

        if (days == null) return;

        for (Integer day : days) {
            if (day != null && day > 0) {
                attendancePassBonusClaimedDays.add(day);
            }
        }
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getRealNickname() {
        return realNickname;
    }

    public void setRealNickname(String realNickname) {
        this.realNickname = realNickname;
    }

    public String getCustomNickname() {
        return customNickname;
    }

    public void setCustomNickname(String customNickname) {
        this.customNickname = (customNickname == null || customNickname.trim().isEmpty()) ? null : customNickname.trim();
    }

    public boolean hasCustomNickname() {
        return customNickname != null && !customNickname.isEmpty();
    }

    public String getDisplayNickname() {
        return hasCustomNickname() ? customNickname : realNickname;
    }

    public long getMoney() {
        return money;
    }

    public void setMoney(long money) {
        this.money = Math.max(0L, money);
    }

    public long getCash() {
        return cash;
    }

    public void setCash(long cash) {
        this.cash = Math.max(0L, cash);
    }

    public int getEnergyPoints() {
        return energyPoints;
    }

    public void setEnergyPoints(int energyPoints) {
        this.energyPoints = Math.max(0, energyPoints);
    }

    public int getSkillDrawTickets() {
        return skillDrawTickets;
    }

    public void setSkillDrawTickets(int skillDrawTickets) {
        this.skillDrawTickets = Math.max(0, skillDrawTickets);
    }

    public int getPetDrawTickets() {
        return petDrawTickets;
    }

    public void setPetDrawTickets(int petDrawTickets) {
        this.petDrawTickets = Math.max(0, petDrawTickets);
    }

    public int getTutorial() {
        return tutorial;
    }

    public void setTutorial(int tutorial) {
        this.tutorial = tutorial;
    }

    public boolean isTutorialCompleted() {
        return tutorial == -1;
    }

    public String getAttendanceLastClaimDate() {
        return attendanceLastClaimDate;
    }

    public void setAttendanceLastClaimDate(String attendanceLastClaimDate) {
        this.attendanceLastClaimDate = attendanceLastClaimDate == null ? "" : attendanceLastClaimDate;
    }

    public int getAttendanceRewardDay() {
        return attendanceRewardDay;
    }

    public void setAttendanceRewardDay(int attendanceRewardDay) {
        this.attendanceRewardDay = Math.max(0, Math.min(28, attendanceRewardDay));
    }

    public int getAttendanceKillCount() {
        return attendanceKillCount;
    }

    public void setAttendanceKillCount(int attendanceKillCount) {
        this.attendanceKillCount = Math.max(0, Math.min(50, attendanceKillCount));
    }

    public boolean hasAttendancePass() {
        return attendancePass;
    }

    public void setAttendancePass(boolean attendancePass) {
        this.attendancePass = attendancePass;
    }

    // ===== Money helpers =====
    public void addMoney(long amount) {
        if (amount <= 0) return;
        this.money = Math.max(0L, this.money + amount);
    }

    public boolean takeMoney(long amount) {
        if (amount <= 0) return true;
        if (this.money < amount) return false;
        this.money -= amount;
        return true;
    }

    // ===== Cash helpers =====
    public void addCash(long amount) {
        if (amount <= 0) return;
        this.cash = Math.max(0L, this.cash + amount);
    }

    public boolean takeCash(long amount) {
        if (amount <= 0) return true;
        if (this.cash < amount) return false;
        this.cash -= amount;
        return true;
    }

    // ===== EnergyPoints helpers =====
    public void addEnergyPoints(int amount) {
        if (amount <= 0) return;
        long sum = (long) this.energyPoints + amount;
        this.energyPoints = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }

    public boolean takeEnergyPoints(int amount) {
        if (amount <= 0) return true;
        if (this.energyPoints < amount) return false;
        this.energyPoints -= amount;
        return true;
    }

    // ===== SkillDrawTickets helpers =====
    public void addSkillDrawTickets(int amount) {
        if (amount <= 0) return;
        long sum = (long) this.skillDrawTickets + amount;
        this.skillDrawTickets = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }

    public boolean takeSkillDrawTickets(int amount) {
        if (amount <= 0) return true;
        if (this.skillDrawTickets < amount) return false;
        this.skillDrawTickets -= amount;
        return true;
    }

    // ===== PetDrawTickets helpers =====
    public void addPetDrawTickets(int amount) {
        if (amount <= 0) return;
        long sum = (long) this.petDrawTickets + amount;
        this.petDrawTickets = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, sum));
    }

    public boolean takePetDrawTickets(int amount) {
        if (amount <= 0) return true;
        if (this.petDrawTickets < amount) return false;
        this.petDrawTickets -= amount;
        return true;
    }
}