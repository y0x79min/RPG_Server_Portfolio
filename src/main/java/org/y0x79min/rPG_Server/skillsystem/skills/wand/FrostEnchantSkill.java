package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class FrostEnchantSkill implements ActiveSkill {

    public static final String ID = "normal.wand.third.frost_enchant";
    public static final int REQUIRED_PLAYER_LEVEL = 60;
    public static final int REQUIRED_METEOR_LEVEL = 10;
    public static final double EXTRA_MANA_COST = 10.0;
    public static final double FIELD_RADIUS = 3.0;
    public static final int FIELD_TICKS = 40;
    public static final int DAMAGE_HITS = 5;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "마법부여: 빙결";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활성화하면 마나탄을 빙결 마나탄으로 강화합니다."
                + "\n§7적중하거나 사거리 끝에 도달하면 반경 §f§l" + format1(FIELD_RADIUS)
                + "블럭§7에 냉기 장판을 생성합니다."
                + "\n§7최대 §f§l7마리§7를 공격하고 §f§l2초§7 동안 §f§l30%§7 느리게 합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§b추가 MP소비: §f§l" + (int) Math.round(EXTRA_MANA_COST)
                + "\n§e쿨타임: §f§l" + format1(cooldownSeconds(level)) + "초"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§e쿨타임: §f§l" + format1(cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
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
        return Map.of(MeteorSkill.ID, REQUIRED_METEOR_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return new FireEnchantSkill().cooldownSeconds(level) * 1.5;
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
    public double damagePercent(int level) {
        return 80.0 + Math.max(0, level - 1) * 4.0;
    }

    public static double fieldRadius(int level) {
        int safeLevel = Math.max(1, level);
        if (safeLevel <= 10) {
            return 3.0 + (safeLevel - 1) * (1.0 / 9.0);
        }
        int cappedLevel = Math.min(20, safeLevel);
        return 4.0 + (cappedLevel - 10) * (0.5 / 10.0);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    private static String format1(double value) {
        return String.format(Locale.US, "%.1f", value);
    }
}
