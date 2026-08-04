package org.y0x79min.rPG_Server.infinite;

import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.UUID;

public class PlayerTowerData {
    public static final long PASS_DURATION_MILLIS = 30L * 24L * 60L * 60L * 1000L;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final WeekFields WEEK_FIELDS = WeekFields.of(DayOfWeek.MONDAY, 1);

    private final UUID uuid;
    private String lastDate;
    private int todayBestFloor;
    private int weekPerfectFloor;
    private int unclaimedDedicatedResourceAmount;
    private long unclaimedMoney;
    private int unclaimedExp;
    private int unclaimedEnergy;
    private int unclaimedSkillDrawTickets;
    private int unclaimedPetDrawTickets;
    private int unclaimedAbilityPoints;
    private long passPurchaseAt;

    public PlayerTowerData(UUID uuid, String lastDate, int todayBestFloor,
            int weekPerfectFloor, int unclaimedDedicatedResourceAmount,
            long unclaimedMoney, int unclaimedExp, int unclaimedEnergy,
            int unclaimedSkillDrawTickets, int unclaimedPetDrawTickets,
            int unclaimedAbilityPoints, long passPurchaseAt) {
        this.uuid = uuid;
        this.lastDate = lastDate == null || lastDate.isBlank() ? todayText() : lastDate;
        this.todayBestFloor = todayBestFloor;
        this.weekPerfectFloor = Math.max(0, weekPerfectFloor);
        this.unclaimedDedicatedResourceAmount = Math.max(0, unclaimedDedicatedResourceAmount);
        this.unclaimedMoney = Math.max(0L, unclaimedMoney);
        this.unclaimedExp = Math.max(0, unclaimedExp);
        this.unclaimedEnergy = Math.max(0, unclaimedEnergy);
        this.unclaimedSkillDrawTickets = Math.max(0, unclaimedSkillDrawTickets);
        this.unclaimedPetDrawTickets = Math.max(0, unclaimedPetDrawTickets);
        this.unclaimedAbilityPoints = Math.max(0, unclaimedAbilityPoints);
        this.passPurchaseAt = Math.max(0L, passPurchaseAt);
    }

    public void applyDailyResetIfNeeded() {
        String today = todayText();
        if (!today.equals(lastDate)) {
            if (!sameWeek(lastDate, today)) {
                weekPerfectFloor = 0;
            }
            lastDate = today;
            todayBestFloor = 0;
        }
    }

    public boolean onFloorCleared(int floor) {
        applyDailyResetIfNeeded();
        if (floor <= todayBestFloor)
            return false;

        todayBestFloor = floor;
        addFloorReward(floor);
        return true;
    }

    public void grantDailyRewardsUpTo(int floor) {
        applyDailyResetIfNeeded();
        int target = Math.max(0, floor);
        while (todayBestFloor < target) {
            todayBestFloor++;
            addFloorReward(todayBestFloor);
        }
    }

    private void addFloorReward(int floor) {
        int dedicatedResourceReward = dedicatedResourceRewardPerType(floor);
        if (dedicatedResourceReward > 0) {
            unclaimedDedicatedResourceAmount = safeAdd(unclaimedDedicatedResourceAmount, dedicatedResourceReward);
        }

        unclaimedMoney += (long) floor * 10L;
        unclaimedExp += expReward(floor);

        if (floor % 5 == 0) {
            unclaimedEnergy += 1;
            unclaimedAbilityPoints += floor;
        }

        if (floor % 10 == 0) {
            int ticketAmount = floor / 10;
            unclaimedSkillDrawTickets += 1;
            unclaimedPetDrawTickets += 1;
        }
    }

    private int dedicatedResourceRewardPerType(int floor) {
        if (floor <= 0)
            return 0;

        return ((floor / 10) + 1) * 5;
    }

    private int expReward(int floor) {
        if (floor <= 0)
            return 0;

        // 1~4층: 50
        // 5~9층: 100
        // 10~14층: 150
        // 15~19층: 200
        // ...
        // 50층: 550
        return ((floor / 5) + 1) * 50;
    }

    private int safeAdd(int current, int add) {
        long next = (long) Math.max(0, current) + Math.max(0, add);
        return next > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) next;
    }

    private static String todayText() {
        return LocalDate.now(KST).toString();
    }

    private static boolean sameWeek(String a, String b) {
        try {
            LocalDate left = LocalDate.parse(a);
            LocalDate right = LocalDate.parse(b);
            return left.get(WEEK_FIELDS.weekBasedYear()) == right.get(WEEK_FIELDS.weekBasedYear())
                    && left.get(WEEK_FIELDS.weekOfWeekBasedYear()) == right.get(WEEK_FIELDS.weekOfWeekBasedYear());
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean isPassActiveNow() {
        return getPassRemainingMillis() > 0;
    }

    public long getPassRemainingMillis() {
        if (passPurchaseAt <= 0L)
            return 0L;
        long left = (passPurchaseAt + PASS_DURATION_MILLIS) - System.currentTimeMillis();
        return Math.max(0L, left);
    }

    public UUID uuid() {
        return uuid;
    }

    public String lastDate() {
        return lastDate;
    }

    public int todayBestFloor() {
        return todayBestFloor;
    }

    public int weekPerfectFloor() {
        return weekPerfectFloor;
    }

    public void setWeekPerfectFloor(int weekPerfectFloor) {
        this.weekPerfectFloor = Math.max(0, weekPerfectFloor);
    }

    public void recordPerfectFloor(int floor) {
        weekPerfectFloor = Math.max(weekPerfectFloor, Math.max(0, floor));
    }

    public int unclaimedDedicatedResourceAmount() {
        return unclaimedDedicatedResourceAmount;
    }

    public void setUnclaimedDedicatedResourceAmount(int amount) {
        this.unclaimedDedicatedResourceAmount = Math.max(0, amount);
    }

    public void addUnclaimedDedicatedResourceAmount(int amount) {
        this.unclaimedDedicatedResourceAmount = safeAdd(unclaimedDedicatedResourceAmount, amount);
    }

    public long unclaimedMoney() {
        return unclaimedMoney;
    }

    public void setUnclaimedMoney(long unclaimedMoney) {
        this.unclaimedMoney = Math.max(0L, unclaimedMoney);
    }

    public int unclaimedExp() {
        return unclaimedExp;
    }

    public void setUnclaimedExp(int unclaimedExp) {
        this.unclaimedExp = Math.max(0, unclaimedExp);
    }

    public int unclaimedEnergy() {
        return unclaimedEnergy;
    }

    public void setUnclaimedEnergy(int unclaimedEnergy) {
        this.unclaimedEnergy = Math.max(0, unclaimedEnergy);
    }

    public int unclaimedSkillDrawTickets() {
        return unclaimedSkillDrawTickets;
    }

    public void setUnclaimedSkillDrawTickets(int unclaimedSkillDrawTickets) {
        this.unclaimedSkillDrawTickets = Math.max(0, unclaimedSkillDrawTickets);
    }

    public int unclaimedPetDrawTickets() {
        return unclaimedPetDrawTickets;
    }

    public void setUnclaimedPetDrawTickets(int unclaimedPetDrawTickets) {
        this.unclaimedPetDrawTickets = Math.max(0, unclaimedPetDrawTickets);
    }

    public int unclaimedAbilityPoints() {
        return unclaimedAbilityPoints;
    }

    public void setUnclaimedAbilityPoints(int unclaimedAbilityPoints) {
        this.unclaimedAbilityPoints = Math.max(0, unclaimedAbilityPoints);
    }

    public long passPurchaseAt() {
        return passPurchaseAt;
    }

    public void setPassPurchaseAt(long passPurchaseAt) {
        this.passPurchaseAt = Math.max(0L, passPurchaseAt);
    }
}
