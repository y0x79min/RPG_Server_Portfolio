package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.HashSet;
import java.util.Set;

public class DoubleShotSkill implements ActiveSkill {

    private static final double BASE_DAMAGE_PERCENT = 110.0;

    @Override
    public String id() {
        return "normal.double_shot";
    }

    @Override
    public String displayName() {
        return "갈래화살";
    }

    @Override
    public double damagePercent(int level) {
        return BASE_DAMAGE_PERCENT+level*2;
    }
        @Override
    public String description(int level) {
        int next = level + 1;
        return "§7전방으로 사거리 §f§l15블럭§7인 화살 §f§l" + arrowCount(level) + "개§7를 발사해"
                + "\n각 화살당 적 §f§l1 마리§7에게 각각 §f§l" + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7화살 개수: §f§l" + arrowCount(next) + "개"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }


    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public int requiredPlayerLevel() {
        return 15;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 9.0 - (safeLevel - 1) * (2.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 50;
    }

    @Override
    public int castDelayTicks(int level) {
        return 4;
    }

    @Override
    public int recoveryTicks(int level) {
        return 6;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        String castKey = manager.nextCastKey(player);

        double totalAngle = spreadAngle(level);
        int arrowCount = arrowCount(level);

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 0.95f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.35f);

        if (arrowCount <= 1) {
            fireOneBranch(manager, player, castKey, 0.0, level);
            return true;
        }

        double startYaw = -totalAngle / 2.0;
        double step = totalAngle / (arrowCount - 1);

        for (int i = 0; i < arrowCount; i++) {
            double yawOffset = startYaw + (step * i);
            fireOneBranch(manager, player, castKey, yawOffset, level);
        }

        return true;
    }

    private void fireOneBranch(SkillSystemManager manager,
                               Player player,
                               String castKey,
                               double yawOffsetDeg,
                               int level) {

        Location base = player.getLocation().clone().add(0, 1.05, 0);
        base.setYaw((float) (base.getYaw() + yawOffsetDeg));
        base.setPitch(player.getLocation().getPitch());

        Vector dir = base.getDirection().normalize();

        final int buildTicks = 10;
        final int fadeTicks = 10;
        final int totalTicks = buildTicks + fadeTicks;

        final double maxDist = 15.0;
        final double stepDist = 0.35;

        final int segmentCount = (int) Math.floor(maxDist / stepDist) + 1;
        final int segmentsPerTick = (int) Math.ceil((double) segmentCount / buildTicks);

        final Set<Integer> branchHit = new HashSet<>();
        final int[] hitStopIndex = {segmentCount - 1};

        for (int tick = 0; tick < totalTicks; tick++) {
            final int currentTick = tick;

            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) return;

                World world = player.getWorld();

                int startIndex;
                int endIndex;

                if (currentTick < buildTicks) {
                    startIndex = 0;
                    endIndex = Math.min(hitStopIndex[0], ((currentTick + 1) * segmentsPerTick) - 1);
                } else {
                    int fadeStep = currentTick - buildTicks + 1;
                    startIndex = Math.min(hitStopIndex[0] + 1, fadeStep * segmentsPerTick);
                    endIndex = hitStopIndex[0];
                }

                if (startIndex > endIndex) return;

                for (int i = startIndex; i <= endIndex; i++) {
                    double d = i * stepDist;
                    Location p = base.clone().add(dir.clone().multiply(d));

                    world.spawnParticle(Particle.CRIT, p, 1, 0.01, 0.01, 0.01, 0.0);
                    if (i % 2 == 0) {
                        world.spawnParticle(Particle.BUBBLE_POP, p, 1, 0.02, 0.02, 0.02, 0.0);
                    }

                    if (i >= hitStopIndex[0]) {
                        break;
                    }

                    for (LivingEntity le : manager.findSkillTargets(player, p, 0.55)) {
                        if (branchHit.contains(le.getEntityId())) continue;
                        branchHit.add(le.getEntityId());

                        double damage = damagePercent(level);

                        manager.applySkillDamage(player, le, damage, castKey, id());

                        le.getWorld().spawnParticle(
                                Particle.CRIT,
                                le.getLocation().add(0, 1.0, 0),
                                12,
                                0.2, 0.2, 0.2,
                                0.0
                        );
                        le.getWorld().playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.9f, 1.2f);

                        hitStopIndex[0] = i;
                        return;
                    }
                }
            }, tick);
        }
    }

    private int arrowCount(int level) {
        return Math.min(5, 3 + (level / 10));
    }

    private double spreadAngle(int level) {
        return Math.min(30.0, 15.0 + ((level / 10) * 5.0));
    }
}
