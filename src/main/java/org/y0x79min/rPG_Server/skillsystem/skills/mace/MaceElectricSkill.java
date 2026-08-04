package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class MaceElectricSkill implements ActiveSkill {

    public static final String ID = "normal.mace.third.electric_mace";
    public static final int REQUIRED_PLAYER_LEVEL = 60;
    public static final int REQUIRED_FALLING_ENHANCEMENT_LEVEL = 10;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "로테이션 메이스: 전기 부여";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int next = safeLevel + 1;
        return "§7활성화하면 로테이션 메이스에 전기를 부여합니다."
                + "\n§7피해 반경과 공전 반경이 §f§l30%§7 증가하고 적을 끌어당깁니다."
                + "\n§7추가 피해량: §f§l"
                + format1(rotationLightningDamagePercent(safeLevel))
                + "%§7, 최대 §f§l10마리"
                + "\n§c다음레벨:"
                + "\n§7추가 피해량: §f§l"
                + format1(rotationLightningDamagePercent(next)) + "%";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.MACE;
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
        return Map.of(FallingEnhancementSkill.ID, REQUIRED_FALLING_ENHANCEMENT_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 0.0;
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
        return rotationLightningDamagePercent(level);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public static double rotationLightningDamagePercent(int level) {
        return (100.0 + Math.max(0, level - 1) * 2.0) * 0.75;
    }

    private static String format1(double value) {
        return value == Math.rint(value)
                ? Integer.toString((int) Math.round(value))
                : String.format(Locale.US, "%.1f", value);
    }
}
