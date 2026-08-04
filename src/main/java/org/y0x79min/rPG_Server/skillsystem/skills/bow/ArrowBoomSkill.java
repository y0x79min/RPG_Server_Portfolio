package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class ArrowBoomSkill implements ActiveSkill {

    public static final String ID = "normal.bow.second.arrow_boom";

    public static final double PARTICLE_RADIUS = 5.0;
    public static final double DAMAGE_RADIUS = 5.0;
    public static final int MAX_TARGETS = 7;

    private static final int REQUIRED_PLAYER_LEVEL = 40;
    private static final int REQUIRED_STORM_POEM_LEVEL = 5;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "에로우 붐";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활성화하면 화살이 벽이나 적에게 꽂히는 순간 폭발합니다."
                + "\n§7반경 §f§l" + String.format(Locale.US, "%.1f", DAMAGE_RADIUS)
                + "칸§7의 적 최대 §f§l" + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level)) + "%"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level)) + "초"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(StormPoemSkill.ID, REQUIRED_STORM_POEM_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int lv = Math.max(1, level);
        if (lv >= 10) {
            return 10.0;
        }
        double progress = (lv - 1) / 9.0;
        return 15.0 - (5.0 * progress);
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
        return 400.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
