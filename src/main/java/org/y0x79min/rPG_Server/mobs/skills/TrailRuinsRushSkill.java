package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.SkeletonHorse;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class TrailRuinsRushSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 35L; // 1초
    private static final long CAST_TICKS = 30L;      // 매우 짧게
    private static final double SEARCH_RANGE = 30.0;
    private static final double RUSH_SPEED = 1.15;
    private static final double HIT_RADIUS = 1.6;
    private static final double DAMAGE_SCALE = 1;
    private static final double HIT_UPWARD = 0.18;

    public TrailRuinsRushSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "trail_ruins_rush";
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
        LivingEntity le = inst.getEntity();
        if (!(le instanceof SkeletonHorse horse)) return false;
        if (!horse.isValid() || horse.isDead()) return false;

        Player nearest = getNearestPlayer(horse, SEARCH_RANGE);
        if (nearest == null) return false;

        if (horse instanceof Mob mob) {
            mob.setTarget(nearest);
        }
        return true;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof SkeletonHorse horse)) return;
        if (!horse.isValid() || horse.isDead()) return;

        Player nearest = getNearestPlayer(horse, SEARCH_RANGE);
        if (nearest == null) return;

        if (horse instanceof Mob mob) {
            mob.setTarget(nearest);
        }

        Vector dir = nearest.getLocation().toVector().subtract(horse.getLocation().toVector());
        dir.setY(0);

        if (dir.lengthSquared() <= 0.0001) return;
        dir.normalize();

        Location loc = horse.getLocation().clone();
        loc.setDirection(dir);
        horse.teleport(loc);

        Vector vel = dir.multiply(RUSH_SPEED);
        vel.setY(Math.max(horse.getVelocity().getY(), 0.08));
        horse.setVelocity(vel);

        World world = horse.getWorld();
        world.playSound(horse.getLocation(), Sound.ENTITY_HORSE_GALLOP, SoundCategory.HOSTILE, 0.9f, 1.35f);
        world.playSound(horse.getLocation(), Sound.ENTITY_ZOMBIE_HORSE_AMBIENT, SoundCategory.HOSTILE, 0.7f, 1.7f);

        startRushTrail(inst, horse, dir.clone());
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private void startRushTrail(MonsterInstance inst, SkeletonHorse horse, Vector dir) {
        Set<UUID> hitPlayers = new HashSet<>();

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!horse.isValid() || horse.isDead()) {
                    cancel();
                    return;
                }

                World world = horse.getWorld();
                Location loc = horse.getLocation().clone().add(0, 0.3, 0);

                world.spawnParticle(Particle.CLOUD, loc, 6, 0.25, 0.1, 0.25, 0.01);
                world.spawnParticle(Particle.SMOKE, loc, 4, 0.18, 0.1, 0.18, 0.01);
                world.spawnParticle(Particle.BLOCK, loc, 8, 0.3, 0.12, 0.3, 0.01, Bukkit.createBlockData(Material.SUSPICIOUS_GRAVEL));

                for (Player player : world.getPlayers()) {
                    if (!isValidPlayer(player)) continue;
                    if (hitPlayers.contains(player.getUniqueId())) continue;

                    if (player.getLocation().distanceSquared(horse.getLocation()) <= HIT_RADIUS * HIT_RADIUS) {
                        hitPlayers.add(player.getUniqueId());

                        double damage = getRushDamage(inst);
                        damagePlayer(inst, player, damage);

                        Vector knock = dir.clone().multiply(0.75).setY(HIT_UPWARD);
                        player.setVelocity(player.getVelocity().add(knock));

                        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.HOSTILE, 0.85f, 1.2f);
                    }
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private double getRushDamage(MonsterInstance inst) {
        try {
            return Math.max(1.0, inst.getStats().getAttack() * DAMAGE_SCALE);
        } catch (Exception e) {
            return 5.0;
        }
    }

    private Player getNearestPlayer(SkeletonHorse horse, double range) {
        Player nearest = null;
        double best = range * range;

        for (Player p : horse.getWorld().getPlayers()) {
            if (!isValidPlayer(p)) continue;
            double dist = p.getLocation().distanceSquared(horse.getLocation());
            if (dist <= best) {
                best = dist;
                nearest = p;
            }
        }
        return nearest;
    }

    private boolean isValidPlayer(Player p) {
        return p != null && p.isOnline() && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR;
    }
}
