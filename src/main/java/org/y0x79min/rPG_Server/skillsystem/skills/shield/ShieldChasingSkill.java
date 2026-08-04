package org.y0x79min.rPG_Server.skillsystem.skills.shield;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class ShieldChasingSkill implements ActiveSkill {

    public static final String ID = "normal.shield.second.shield_chasing";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "쉴드 체이싱";
    }

    @Override
    public String description(int level) {
        int lv = Math.max(1, level);
        int next = lv + 1;
        return "§7활성화 상태에서 §f§l패링 성공§7 시 들고 있는 방패 2개가\n"
                + "§7반경 §f§l10칸§7 안의 적을 추격합니다.\n"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(lv)) + "%"
                + "\n§7튕김 횟수: §f§l" + bounceCount(lv) + "회"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(lv)) + "초 §7/ §bMP소비: §f§l"
                + (int) Math.round(manaCost(lv))
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7튕김 횟수: §f§l" + bounceCount(next) + "회"
                + "\n§7쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SHIELD;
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
        return Map.of("normal.shield_parry", 10);
    }

    @Override
    public int requiredPlayerLevel() {
        return 30;
    }

    @Override
    public double cooldownSeconds(int level) {
        double value = 10.0 - Math.min(9, Math.max(1, level) - 1) * (5.0 / 9.0);
        return Math.max(5.0, value);
    }

    @Override
    public double manaCost(int level) {
        return 10.0;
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
        int safeLevel = Math.min(20, Math.max(1, level));
        return 100.0 + (safeLevel - 1) * (100.0 / 19.0);
    }

    public int bounceCount(int level) {
        return level >= 10 ? 2 : 1;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
