package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.Map;

public class FireEnchantSkill implements ActiveSkill {

    public static final String ID = "normal.wand.second.fire_enchant";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "마법부여: 화염";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활성화하면 마나탄을 빠른 붉은 마나탄으로 강화합니다."
                + "\n§7적중 지점 반경 §f§l3블럭§7의 적 최대 §f§l5마리§7를 공격합니다."
                + "\n§7폭발 피해량: §f§l" + (int) Math.round(damagePercent(level)) + "%"
                + "\n§7적중 시 §f§l30%§7 확률로 화염 상태를 부여합니다."
                + "\n§7화염 피해: §f§l" + (int) Math.round(burnDamagePercent(level))
                + "%§7, 총 §f§l5회"
                + "\n§b추가 MP소비: §f§l10"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초"
                + "\n§c다음레벨:"
                + "\n§7폭발 피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7화염 피해: §f§l" + (int) Math.round(burnDamagePercent(next))
                + "%§7, 총 §f§l5회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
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
        return Map.of("normal.energy_ball", 10);
    }

    @Override
    public int requiredPlayerLevel() {
        return 30;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 3.0;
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

    public double burnDamagePercent(int level) {
        return 30.0 + Math.max(0, level - 1);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
