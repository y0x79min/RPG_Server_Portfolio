package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class WitherSkeletonSoulBarrageSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 12L * 20L;
    private static final long CAST_TICKS = 72L;
    private static final double TRIGGER_RANGE = 10.0;
    private static final double TARGET_RANGE = 15.0;
    private static final int MAX_TARGETS = 3;

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public WitherSkeletonSoulBarrageSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "wither_skeleton_soul_barrage";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return CAST_TICKS;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        LivingEntity caster = inst.getEntity();
        return caster instanceof WitherSkeleton
                && NetherBossSkillUtil.nearestPlayer(caster, TRIGGER_RANGE) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof WitherSkeleton skeleton)) {
            return;
        }
        NetherBossSkillUtil.lock(prevAi, skeleton);
        World world = skeleton.getWorld();
        double damage = inst.getStats().getAttack() * 2.0;

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead() || !inst.isCasting()) {
                    NetherBossSkillUtil.restore(prevAi, skeleton);
                    cancel();
                    return;
                }

                skeleton.setVelocity(new Vector(0, 0, 0));
                Location focus = skeleton.getLocation().clone().add(0, skeleton.getHeight() + 1.5, 0);

                if (tick < 20) {
                    castGather(world, focus, tick);
                    if (tick % 5 == 0) {
                        world.playSound(focus, Sound.PARTICLE_SOUL_ESCAPE, SoundCategory.HOSTILE, 0.7f, 0.75f);
                    }
                }

                if (tick == 30 || tick == 50 || tick == 70) {
                    List<Location> fixed = NetherBossSkillUtil.nearbyPlayers(skeleton, TARGET_RANGE, MAX_TARGETS)
                            .stream()
                            .map(player -> player.getLocation().clone())
                            .toList();
                    for (Location targetLoc : fixed) {
                        fireSoulBolt(inst, skeleton, focus.clone(), targetLoc, damage);
                    }
                }

                tick++;
                if (tick > CAST_TICKS) {
                    NetherBossSkillUtil.restore(prevAi, skeleton);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        NetherBossSkillUtil.restore(prevAi, inst.getEntity());
    }

    private void castGather(World world, Location focus, int tick) {
        double progress = Math.min(1.0, tick / 20.0);
        double radius = 5.0 * (1.0 - progress);
        float size = (float) (0.35 + progress * 0.8);
        Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(105, 55, 180), size);
        for (int i = 0; i < 12; i++) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2.0);
            double y = ThreadLocalRandom.current().nextDouble(-1.5, 1.5);
            Location from = focus.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            Vector step = focus.toVector().subtract(from.toVector()).multiply(0.16);
            world.spawnParticle(Particle.SOUL, from, 1, step.getX(), step.getY(), step.getZ(), 0.18);
            world.spawnParticle(Particle.DUST, from, 1, 0, 0, 0, 0, purple);
        }
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, focus, 3, 0.28, 0.28, 0.28, 0.02);
    }

    private void fireSoulBolt(MonsterInstance inst, WitherSkeleton skeleton, Location start, Location targetLoc,
            double damage) {
        World world = skeleton.getWorld();
        Location end = targetLoc.clone().add(0, 1.0, 0);
        Vector dir = end.toVector().subtract(start.toVector());
        int steps = Math.max(5, (int) (dir.length() * 2.0));
        Vector step = dir.multiply(1.0 / steps);

        world.playSound(start, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.9f, 1.2f);
        new BukkitRunnable() {
            int i = 0;
            Location loc = start.clone();

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead()) {
                    cancel();
                    return;
                }
                loc.add(step);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 3, 0.05, 0.05, 0.05, 0.01);
                world.spawnParticle(Particle.SOUL, loc, 2, 0.08, 0.08, 0.08, 0.01);
                if (++i >= steps) {
                    impact(inst, skeleton, targetLoc, damage);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void impact(MonsterInstance inst, WitherSkeleton skeleton, Location loc, double damage) {
        World world = skeleton.getWorld();
        world.spawnParticle(Particle.SONIC_BOOM, loc.clone().add(0, 1.0, 0), 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.SOUL, loc.clone().add(0, 1.0, 0), 20, 0.45, 0.6, 0.45, 0.04);
        world.playSound(loc, Sound.ENTITY_WITHER_HURT, SoundCategory.HOSTILE, 0.75f, 1.55f);
        for (Player player : NetherBossSkillUtil.nearbyPlayers(skeleton, TARGET_RANGE, MAX_TARGETS)) {
            if (player.getLocation().distanceSquared(loc) <= 1.4 * 1.4) {
                damagePlayer(inst, player, damage);
            }
        }
    }
}
