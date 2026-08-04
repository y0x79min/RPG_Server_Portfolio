package org.y0x79min.rPG_Server.skillsystem.skills.shield;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class ParrySkill implements ActiveSkill {

    public static final int MAX_TARGETS = 6;

    @Override
    public String id() {
        return "normal.shield_parry";
    }

    @Override
    public String displayName() {
        return "패링";
    }

    @Override
    public String description(int lv) {
        int next = lv + 1;
        return "§7사용 후 §f§l0.25초§7 내 피격 시 피해를 무효화하고 반경 §f§l"
                + String.format(java.util.Locale.US, "%.1f", parryRadius(lv)) + "칸§7의 적 최대 §f§l"
                + MAX_TARGETS + "마리§7에게 §f§l"
                + (int) Math.round(damagePercent(lv)) + "%§7의 피해를 반격합니다."
                + "\n§7패링 성공 시 §f§l0.5초§7 동안 무적이 되고, 쿨타임이 §f§l1.0초§7로 조정됩니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(lv))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(lv))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7피해범위: §f§l" + String.format(java.util.Locale.US, "%.1f", parryRadius(next)) + "칸";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SHIELD;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.FIRST;
    }

    @Override
    public int requiredPlayerLevel() {
        return 10;
    }

    @Override
    public double cooldownSeconds(int lv) {
        return 3;
    }

    @Override
    public double manaCost(int lv) {
        return 80;
    }

    @Override
    public int castDelayTicks(int lv) {
        return 0;
    }

    @Override
    public int recoveryTicks(int lv) {
        return 10;
    }

    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public boolean canCancelRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int lv) {
        return 300.0 + Math.max(0, lv - 1) * 5.0;
    }

    private double parryRadius(int lv) {
        return Math.min(8.0, 5.0 + Math.max(0, lv - 1) * 0.1);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead())
            return false;

        double radius = parryRadius(lv);

        p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.8f, 1.35f);

        m.activateParryWindow(
                p,
                5,
                radius,
                damagePercent(lv),
                id());

        return true;
    }
}
