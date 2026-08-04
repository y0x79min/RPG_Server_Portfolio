package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.*;

public class HomingEnergyShotSkill implements ActiveSkill {

    private static final Color HOMING_MAIN_COLOR = Color.fromRGB(186, 120, 255);
    private static final Color HOMING_HIT_COLOR = Color.fromRGB(220, 170, 255);
    private static final double HOMING_HIT_RADIUS = 1.3;

    @Override
    public String id() {
        return "normal.homing_energy_shot";
    }

    @Override
    public String displayName() {
        return "마나 유도탄";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7차징 후 범위 §f§l10블럭§7 내 적을 추적하는 유도탄을 발사해 적 §f§l최대 " + targetCount(level) + "마리§7에게 각각 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7타겟 수: §f§l" + targetCount(next) + "마리"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초"
                + "\n§7MP소비: §f§l" + (int) Math.round(manaCost(next));
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
    }

    @Override
    public int requiredPlayerLevel() {
        return 15;
    }

    @Override
    public double cooldownSeconds(int level) {
        return Math.max(8, 13 - ((level - 1) * (5.0 / 9.0)));
    }

    @Override
    public double manaCost(int level) {
        return 50;
    }

    @Override
    public int castDelayTicks(int level) {
        return 20;
    }

    @Override
    public int recoveryTicks(int level) {
        return 2;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 200.0 + (Math.max(0, level - 1) * 3.0);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (!pickTargets(manager, player, targetCount(level)).isEmpty())
            return true;

        player.sendActionBar("§c주변에 유도할 대상이 없습니다.");
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
        return false;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.5f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }
                if (tick >= castDelayTicks(level)) {
                    cancel();
                    return;
                }

                Location eye = player.getEyeLocation();
                Vector dir = eye.getDirection().normalize();

                Vector right = new Vector(-dir.getZ(), 0, dir.getX());
                if (right.lengthSquared() < 0.0001) {
                    right = new Vector(1, 0, 0);
                } else {
                    right.normalize();
                }

                Location center = eye.clone()
                        .add(dir.clone().multiply(0.72))
                        .add(right.clone().multiply(0.48)) // 오른쪽 좀 많이
                        .add(0, -0.42, 0); // 아래쪽

                double progress = (tick + 1) / (double) castDelayTicks(level);
                double radius = 0.12 + (0.18 * progress);

                world.spawnParticle(Particle.DUST, center, 3, radius, radius, radius, 0.0,
                        new Particle.DustOptions(HOMING_MAIN_COLOR, 1.25f + (float) progress * 0.7f));
                world.spawnParticle(Particle.ENCHANT, center, 5, radius, radius, radius, 0.02);
                world.spawnParticle(Particle.WITCH, center, 1, radius * 0.35, radius * 0.35, radius * 0.35, 0.0);

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        String castKey = manager.nextCastKey(player);
        int shotCount = targetCount(level);
        List<LivingEntity> targets = pickTargets(manager, player, shotCount);
        if (targets.isEmpty())
            return true;
        SkillSystemManager.SkillDamageSnapshot damageSnapshot = manager.createSkillDamageSnapshot(player);

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 1.5f);

        for (int i = 0; i < shotCount; i++) {
            LivingEntity target = targets.get(i % targets.size());
            launchOne(manager, player, target, castKey, level, i * 2L, i, shotCount, damageSnapshot);
        }

        return true;
    }

    private int targetCount(int level) {
        return Math.min(5, 3 + (level / 5));
    }

    private List<LivingEntity> pickTargets(SkillSystemManager manager, Player player, int maxTargets) {
        Location origin = player.getLocation();

        List<LivingEntity> candidates = new ArrayList<>(
                manager.findSkillTargets(player, origin, 10.0));

        candidates.sort(Comparator.comparingDouble(le -> le.getLocation().distanceSquared(origin)));

        if (candidates.size() > maxTargets) {
            return new ArrayList<>(candidates.subList(0, maxTargets));
        }

        return candidates;
    }

    private void launchOne(SkillSystemManager manager,
            Player player,
            LivingEntity target,
            String castKey,
            int level,
            long delayTicks,
            int shotIndex,
            int shotCount,
            SkillSystemManager.SkillDamageSnapshot damageSnapshot) {
        new BukkitRunnable() {
            Location pos;
            Vector vel;
            int lived;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !target.isValid() || target.isDead()) {
                    cancel();
                    return;
                }

                if (lived == 0) {
                    Location eye = player.getEyeLocation();
                    Vector dir = eye.getDirection().normalize();

                    Vector right = new Vector(-dir.getZ(), 0, dir.getX());
                    if (right.lengthSquared() < 0.0001) {
                        right = new Vector(1, 0, 0);
                    } else {
                        right.normalize();
                    }

                    Vector up = new Vector(0, 1, 0);

                    pos = eye.clone()
                            .add(dir.clone().multiply(0.72))
                            .add(right.clone().multiply(0.28))
                            .add(0, -0.42, 0);

                    double spreadDeg = 140.0;
                    double angleDeg;

                    if (shotCount <= 1) {
                        angleDeg = 90.0;
                    } else {
                        angleDeg = 90.0 - (spreadDeg / 2.0) + ((spreadDeg / (shotCount - 1)) * shotIndex);
                    }

                    double angleRad = Math.toRadians(angleDeg);

                    Vector arcDir = right.clone().multiply(Math.cos(angleRad))
                            .add(up.clone().multiply(Math.sin(angleRad)))
                            .normalize();

                    Vector targetDir = target.getLocation().add(0, target.getHeight() * 0.55, 0)
                            .toVector()
                            .subtract(pos.toVector())
                            .normalize();

                    vel = dir.clone().multiply(0.22)
                            .add(arcDir.multiply(0.55))
                            .add(targetDir.multiply(0.12))
                            .normalize()
                            .multiply(0.48);
                }

                lived++;
                if (lived > 45) {
                    cancel();
                    return;
                }

                Vector previousPos = pos.toVector();
                Vector targetPoint = target.getLocation().add(0, target.getHeight() * 0.55, 0).toVector();

                Vector toward = targetPoint.clone()
                        .subtract(pos.toVector())
                        .normalize();

                double progress = Math.min(1.0, lived / 22.0);

                double homingPower = 0.045 + (progress * 0.095);
                double arcLift = 0.035 * (1.0 - progress) - 0.018 * progress;
                double distanceToTarget = pos.toVector().distance(targetPoint);
                if (distanceToTarget < 3.0) {
                    homingPower += 0.16 * (1.0 - (distanceToTarget / 3.0));
                    arcLift = Math.min(arcLift, 0.0);
                }

                vel.multiply(0.91)
                        .add(toward.multiply(homingPower))
                        .add(new Vector(0, arcLift, 0));

                if (vel.lengthSquared() > 0.0001) {
                    vel.normalize().multiply(0.48);
                }

                pos.add(vel);
                Vector currentPos = pos.toVector();

                World world = pos.getWorld();
                if (world == null) {
                    cancel();
                    return;
                }

                world.spawnParticle(Particle.DUST, pos, 4, 0.09, 0.09, 0.09, 0.0,
                        new Particle.DustOptions(HOMING_MAIN_COLOR, 1.1f));
                world.spawnParticle(Particle.ENCHANT, pos, 2, 0.03, 0.03, 0.03, 0.01);
                world.spawnParticle(Particle.WITCH, pos, 1, 0.02, 0.02, 0.02, 0.0);

                targetPoint = target.getLocation().add(0, target.getHeight() * 0.55, 0).toVector();
                if (currentPos.distanceSquared(targetPoint) <= HOMING_HIT_RADIUS * HOMING_HIT_RADIUS
                        || distanceSquaredPointToSegment(targetPoint, previousPos, currentPos) <= HOMING_HIT_RADIUS
                                * HOMING_HIT_RADIUS) {
                    double percent = damagePercent(level);

                    manager.applySkillDamage(player, target, percent, castKey, id(), damageSnapshot);

                    world.playSound(target.getLocation(), Sound.ENTITY_ALLAY_HURT, 0.75f, 1.7f);
                    world.spawnParticle(Particle.DUST,
                            target.getLocation().add(0, target.getHeight() * 0.55, 0),
                            18,
                            0.18, 0.18, 0.18,
                            0.0,
                            new Particle.DustOptions(HOMING_HIT_COLOR, 1.35f));
                    world.spawnParticle(Particle.WITCH,
                            target.getLocation().add(0, target.getHeight() * 0.55, 0),
                            8,
                            0.15, 0.15, 0.15,
                            0.0);

                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), delayTicks, 1L);
    }

    private double distanceSquaredPointToSegment(Vector point, Vector start, Vector end) {
        Vector segment = end.clone().subtract(start);
        double lengthSq = segment.lengthSquared();
        if (lengthSq < 0.000001) {
            return point.distanceSquared(start);
        }

        double t = point.clone().subtract(start).dot(segment) / lengthSq;
        t = Math.max(0.0, Math.min(1.0, t));
        Vector closest = start.clone().add(segment.multiply(t));
        return point.distanceSquared(closest);
    }

}
