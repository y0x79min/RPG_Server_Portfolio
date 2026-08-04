package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import java.util.Locale;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class StormPoemSkill implements ActiveSkill {

    public static final String ID = "normal.bow.second.storm_poem";

    public static int maxDamageHits(int level) {
        int safeLevel = Math.max(1, level);
        return Math.min(15, 10 + safeLevel / 2);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "에로우 레인";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활 공격이 땅이나 적에게 꽂히면 그 위치에 화살비가 쏟아집니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 최대 §f§l" + maxDamageHits(level) + "회"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level)) + "초"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7최대 피해 횟수: §f§l" + maxDamageHits(next) + "번"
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
        return Map.of("normal.piercing_shot", 10);
    }

    @Override
    public int requiredPlayerLevel() {
        return 30;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 10.0 - (safeLevel - 1) * (3.0 / 9.0);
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
        return 50.0 + Math.max(0, level - 1);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }
}
