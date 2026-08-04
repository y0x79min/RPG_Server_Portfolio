package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class PiercingShotSkill implements ActiveSkill {

    public static final String ID = "normal.piercing_shot";

    private static final int BASE_BUILD_TICKS = 5;
    private static final int BASE_FADE_TICKS = 5;
    private static final double MAX_DISTANCE = 20.0;
    private static final double STEP = 0.5;
    private static final int BASE_MAX_HITS = 3;
    private static final double BASE_HIT_RADIUS = 1.2;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "관통샷";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7전방으로 사거리§f§l20블럭§7인 관통 화살을 발사해"
                + "\n경로상의 적 §f§l최대 3마리§7에게 각각 §f§l" + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public int requiredPlayerLevel() {
        return 10;
    }

    @Override
    public double cooldownSeconds(int level) {
        return Math.max(3.0, 5.0 - (2.0 * Math.max(0, level - 1) / 9.0));
    }

    @Override
    public double manaCost(int level) {
        return 30.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 5;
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
        return 120 + (4 * Math.max(0, level - 1));
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        int totalTicks = castDelayTicks(level);
        if (totalTicks <= 0) {
            return;
        }

        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 5.9f, 1.25f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }

                if (tick >= totalTicks) {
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

                Vector up = new Vector(0, 1, 0);

                Location bowPoint = eye.clone()
                        .add(dir.clone().multiply(0.55))
                        .add(right.clone().multiply(0.22))
                        .add(0, -0.18, 0);

                double progress = (tick + 1) / (double) totalTicks;

                double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2.0);
                double radius = 0.55 - (0.28 * progress);
                double forward = 1.15 - (0.75 * progress);
                double vertical = ThreadLocalRandom.current().nextDouble(-0.18, 0.18);

                Vector offset = right.clone().multiply(Math.cos(angle) * radius)
                        .add(up.clone().multiply(Math.sin(angle) * 0.18 + vertical))
                        .add(dir.clone().multiply(forward));

                Location start = bowPoint.clone().add(offset);

                double t = 0.25 + 0.22 + (progress * 0.18);
                if (t > 1.0) {
                    t = 1.0;
                }

                Location point = lerp(start, bowPoint, t);
                world.spawnParticle(Particle.GLOW, point, 1, 0.01, 0.01, 0.01, 0.0);

                if (tick == Math.max(1, totalTicks / 2)) {
                    world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 0.75f, 1.35f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private Location lerp(Location from, Location to, double t) {
        return from.clone().add(
                to.toVector().subtract(from.toVector()).multiply(t));
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        Location start = player.getEyeLocation().clone();
        Vector dir = start.getDirection().normalize();

        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        start.add(right.clone().multiply(0.22));
        start.add(0, -0.18, 0);

        final int buildTicks = BASE_BUILD_TICKS;
        final int fadeTicks = BASE_FADE_TICKS;
        final int totalTicks = buildTicks + fadeTicks;

        final int segmentCount = (int) Math.floor(MAX_DISTANCE / STEP) + 1;
        final int segmentsPerTick = (int) Math.ceil((double) segmentCount / buildTicks);

        launchPiercingLine(
                manager,
                player,
                start,
                dir,
                level,
                BASE_MAX_HITS,
                BASE_HIT_RADIUS,
                manager.nextCastKey(player),
                buildTicks,
                totalTicks,
                segmentCount,
                segmentsPerTick);

        return true;
    }

    private void launchPiercingLine(
            SkillSystemManager manager,
            Player player,
            Location start,
            Vector dir,
            int level,
            int maxHits,
            double hitRadius,
            String castKey,
            int buildTicks,
            int totalTicks,
            int segmentCount,
            int segmentsPerTick) {
        Set<Integer> hit = new HashSet<>();

        for (int tick = 0; tick <= totalTicks; tick++) {
            final int currentTick = tick;

            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline()) {
                    return;
                }

                if (hit.size() >= maxHits) {
                    return;
                }

                World world = player.getWorld();

                if (currentTick == 0) {
                    world.playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.1f);
                }

                if (currentTick >= totalTicks) {
                    return;
                }

                int startIndex;
                int endIndex;

                if (currentTick < buildTicks) {
                    startIndex = 0;
                    endIndex = Math.min(segmentCount - 1, ((currentTick + 1) * segmentsPerTick) - 1);
                } else {
                    int fadeStep = currentTick - buildTicks + 1;
                    startIndex = Math.min(segmentCount - 1, fadeStep * segmentsPerTick);
                    endIndex = segmentCount - 1;
                }

                if (startIndex > endIndex) {
                    return;
                }

                for (int i = startIndex; i <= endIndex; i++) {
                    double d = i * STEP;
                    Location p = start.clone().add(dir.clone().multiply(d));

                    spawnBaseTrailFx(world, p);

                    for (LivingEntity le : manager.findSkillTargets(player, p, hitRadius)) {
                        if (hit.size() >= maxHits) {
                            break;
                        }

                        if (hit.contains(le.getEntityId())) {
                            continue;
                        }

                        hit.add(le.getEntityId());

                        double percent = damagePercent(level);
                        manager.applySkillDamage(player, le, percent, castKey, id());

                        spawnHitFx(le);
                    }

                    if (hit.size() >= maxHits) {
                        break;
                    }
                }
            }, tick);
        }
    }

    private void spawnBaseTrailFx(World world, Location p) {
        world.spawnParticle(Particle.BUBBLE_POP, p, 1, 0.03, 0.03, 0.03, 0.0);
        world.spawnParticle(Particle.BUBBLE_POP, p, 1, 0.02, 0.02, 0.02, 0.0);
        world.spawnParticle(Particle.BUBBLE_POP, p, 1, 0.04, 0.04, 0.04, 0.0);
    }

    private void spawnHitFx(LivingEntity le) {
        Location loc = le.getLocation().add(0, 1.0, 0);
        World world = le.getWorld();

        world.spawnParticle(Particle.CRIT, loc, 8, 0.25, 0.25, 0.25, 0.0);
        world.playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, 1.1f);
    }
}
