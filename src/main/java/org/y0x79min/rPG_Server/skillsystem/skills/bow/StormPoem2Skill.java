package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class StormPoem2Skill implements ActiveSkill {

    public static final String ID = "normal.bow.third.storm_poem2";
    public static final int REQUIRED_PLAYER_LEVEL = 60;
    public static final int REQUIRED_BACKSTEP_SHOT_LEVEL = 10;
    public static final int TOTAL_ARROWS = 4;
    public static final long SHOT_INTERVAL_TICKS = 3L;
    public static final int OVERHEAT_TOTAL_ARROWS = 30;
    public static final long OVERHEAT_SHOT_INTERVAL_TICKS = 2L;
    public static final double OVERHEAT_COOLDOWN_SECONDS = 20.0;
    public static final double OVERHEAT_BASE_DAMAGE_PERCENT = 20.0;
    public static final double OVERHEAT_DAMAGE_PERCENT_PER_LEVEL = 1.0;

    public static double stormDamagePercent(int level) {
        int safe = Math.max(1, level);
        return 50.0 + (safe - 1) * 2.0;
    }

    public static double overheatDamagePercent(int level) {
        return OVERHEAT_BASE_DAMAGE_PERCENT
                + Math.max(0, level - 1) * OVERHEAT_DAMAGE_PERCENT_PER_LEVEL;
    }

    @Override
    public double damagePercent(int level) {
        return stormDamagePercent(level);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "폭풍의시";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활성화하면 활 공격 시 화살을 §f§l" + TOTAL_ARROWS + "발§7 연속 발사합니다."
                + "\n§7화살 피해량: §f§l" + formatPercent(damagePercent(level)) + "%"
                + "\n§c과열모드§7에서는 §f§l" + OVERHEAT_TOTAL_ARROWS + "발§7을 난사합니다."
                + "\n§7과열 화살 피해량: §f§l" + formatPercent(overheatDamagePercent(level)) + "%"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §c과열 쿨타임: §f§l"
                + String.format(Locale.US, "%.1f", overheatCooldownSeconds()) + "초"
                + "\n§c다음레벨:"
                + "\n§7화살 피해량: §f§l" + formatPercent(damagePercent(next)) + "%"
                + "\n§7과열 화살 피해량: §f§l" + formatPercent(overheatDamagePercent(next)) + "%";
    }

    private static String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.THIRD;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(BackstepShotSkill.ID, REQUIRED_BACKSTEP_SHOT_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 1.0;
    }

    public static double overheatCooldownSeconds() {
        return OVERHEAT_COOLDOWN_SECONDS;
    }

    @Override
    public double manaCost(int level) {
        return 0.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 0;
    }

    @Override
    public int recoveryTicks(int level) {
        return 0;
    }

    @Override
    public boolean canCancelRecovery() {
        return true;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return false;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
