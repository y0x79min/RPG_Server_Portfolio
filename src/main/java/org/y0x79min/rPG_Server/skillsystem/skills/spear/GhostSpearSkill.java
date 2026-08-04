package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class GhostSpearSkill implements ActiveSkill {

    public static final String ID = "normal.spear.second.ghost_spear";
    public static final String REQUIRED_SKILL_ID = WindPiercingStrikeSkill.ID;
    public static final int REQUIRED_SKILL_LEVEL = 5;
    public static final int REQUIRED_LEVEL = 40;
    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "고스트 스피어";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int next = safeLevel + 1;
        return "§7활성화하고 창 또는 삼지창을 들면 머리 위에 고스트 스피어 §f§l3개§7가 생성됩니다."
                + "\n§7적에게 평타 또는 스킬 피해를 주면 고스트 스피어 하나가 발사됩니다."
                + "\n§7각 고스트 스피어는 서로 독립된 쿨타임을 가집니다."
                + "\n\n§7피해량: §f§l" + (int) Math.round(damagePercent(safeLevel)) + "%"
                + "\n§e슬롯별 쿨타임: §f§l"
                + String.format(Locale.US, "%.1f", cooldownSeconds(safeLevel)) + "초"
                + "\n\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7슬롯별 쿨타임: §f§l"
                + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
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
        return Map.of(REQUIRED_SKILL_ID, REQUIRED_SKILL_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 10.0 - (safeLevel - 1) * (4.0 / 9.0);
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
        return 200.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
