package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class TrailRuinsPhantomCavalrySkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 12L;
    private static final long CAST_TICKS = 20L * 3L;
    private static final long PREP_TICKS = 20L;
    private static final long RELEASE_TICK = 20L;

    private static final double TRIGGER_RANGE = 10.0; // 수정
    private static final int LANE_COUNT = 3;
    private static final double LANE_SPACING = 1.5;
    private static final double CHARGE_LENGTH = 12.0;
    private static final double STEP_PER_TICK = 0.7;
    private static final double HIT_RADIUS = 1.1;
    private static final long WAVE_INTERVAL_TICKS = 6L;
    private static final int WAVES = 3;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, ChargeSequence> activeSequences = new HashMap<>();

    public TrailRuinsPhantomCavalrySkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "trail_ruins_phantom_cavalry";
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
        if (ThreadLocalRandom.current().nextDouble() > 0.10) return false;

        LivingEntity le = inst.getEntity();
        if (!(le instanceof SkeletonHorse horse)) return false;
        if (!horse.isValid() || horse.isDead()) return false;

        Player nearest = getNearestPlayer(horse, TRIGGER_RANGE);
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

        Player player = getNearestPlayer(horse, TRIGGER_RANGE);
        if (player == null) return;

        if (horse instanceof Mob mob) {
            mob.setTarget(player);
        }

        cancelCastTask(horse.getUniqueId());

        if (horse instanceof Mob mob) {
            prevAi.put(horse.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        horse.setVelocity(new Vector(0, 0, 0));

        World world = horse.getWorld();

        BukkitRunnable task = new BukkitRunnable() {
            long tick = 0;
            boolean released = false;

            @Override
            public void run() {
                if (!horse.isValid() || horse.isDead()) {
                    restoreAI(horse);
                    cancel();
                    return;
                }

                horse.setVelocity(new Vector(0, 0, 0));

                Player liveTarget = getNearestPlayer(horse, TRIGGER_RANGE);
                if (liveTarget != null) {
                    if (horse instanceof Mob mob) mob.setTarget(liveTarget);
                    faceTarget(horse, liveTarget.getLocation());
                }

                if (tick < PREP_TICKS) {
                    playPrepEffect(horse, tick);

                    if (tick % 5 == 0) {
                        world.playSound(horse.getLocation(), Sound.ENTITY_SKELETON_HORSE_AMBIENT_WATER, SoundCategory.HOSTILE, 0.95f, 0.8f);
                    }
                    if (tick % 7 == 0) {
                        world.playSound(horse.getLocation(), Sound.ENTITY_HORSE_GALLOP, SoundCategory.HOSTILE, 0.85f, 1.55f);
                    }
                }

                if (!released && tick >= RELEASE_TICK) {
                    released = true;
                    if (liveTarget != null) startChargeSequence(inst, horse, liveTarget);

                    world.playSound(horse.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, SoundCategory.HOSTILE, 1.0f, 1.15f);
                    world.playSound(horse.getLocation(), Sound.ENTITY_ZOMBIE_HORSE_AMBIENT, SoundCategory.HOSTILE, 0.9f, 1.55f);
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(horse);
                    cancel();
                    return;
                }

                tick++;
            }
        };

        int taskId = task.runTaskTimer(plugin, 0L, 1L).getTaskId();
        castTasks.put(horse.getUniqueId(), taskId);
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le == null) return;

        cancelCastTask(le.getUniqueId());

        if (le instanceof SkeletonHorse horse) {
            restoreAI(horse);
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

    private void startChargeSequence(MonsterInstance inst, SkeletonHorse horse, Player target) {
        UUID casterId = horse.getUniqueId();

        ChargeSequence old = activeSequences.remove(casterId);
        if (old != null) old.cancel();

        ChargeSequence seq = new ChargeSequence(inst, horse, target);
        activeSequences.put(casterId, seq);
        seq.start();
    }

    private void playPrepEffect(SkeletonHorse horse, long tick) {
        World world = horse.getWorld();
        Location loc = horse.getLocation().clone().add(0, 1.0, 0);

        world.spawnParticle(Particle.SOUL_FIRE_FLAME, loc, 10, 0.35, 0.45, 0.35, 0.01);
        world.spawnParticle(Particle.WITCH, loc, 5, 0.2, 0.35, 0.2, 0.01);
        world.spawnParticle(Particle.SMOKE, loc, 8, 0.35, 0.25, 0.35, 0.015);
    }

    private void faceTarget(SkeletonHorse horse, Location targetLoc) {
        Vector dir = targetLoc.toVector().subtract(horse.getLocation().toVector());
        dir.setY(0);
        if (dir.lengthSquared() <= 0.0001) return;
        dir.normalize();

        Location loc = horse.getLocation().clone();
        loc.setDirection(dir);
        horse.teleport(loc);
    }

    private Vector getRight(Vector forward) {
        Vector flat = forward.clone().setY(0);
        if (flat.lengthSquared() <= 0.0001) flat = new Vector(0, 0, 1);
        flat.normalize();
        return new Vector(-flat.getZ(), 0, flat.getX()).normalize();
    }

    private double getSkillDamage(MonsterInstance inst) {
        try {
            return Math.max(1.0, inst.getStats().getAttack() * 0.9);
        } catch (Exception e) {
            return 8.0;
        }
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castTasks.remove(casterId);
        if (oldTaskId != null) Bukkit.getScheduler().cancelTask(oldTaskId);
    }

    private void restoreAI(SkeletonHorse horse) {
        Boolean oldAi = prevAi.remove(horse.getUniqueId());
        if (oldAi != null && horse.isValid() && !horse.isDead()) {
            horse.setAI(oldAi);
        }
    }

    private final class ChargeSequence {
        private final MonsterInstance inst;
        private final SkeletonHorse caster;
        private final Player target;
        private int taskId = -1;

        private ChargeSequence(MonsterInstance inst, SkeletonHorse caster, Player target) {
            this.inst = inst;
            this.caster = caster;
            this.target = target;
        }

        void start() {
            World world = caster.getWorld();

            Location casterLoc = caster.getLocation().clone();
            Vector forward = target.getLocation().toVector().subtract(casterLoc.toVector()).setY(0);
            if (forward.lengthSquared() <= 0.0001) forward = casterLoc.getDirection().clone().setY(0);
            if (forward.lengthSquared() <= 0.0001) forward = new Vector(0, 0, 1);
            forward.normalize();

            Vector right = getRight(forward);

            Vector finalForward = forward;
            BukkitRunnable run = new BukkitRunnable() {
                int wave = 0;
                long waitTick = 0;

                @Override
                public void run() {
                    if (!caster.isValid() || caster.isDead()) {
                        cancel();
                        return;
                    }

                    if (wave >= WAVES) {
                        activeSequences.remove(caster.getUniqueId());
                        cancel();
                        return;
                    }

                    if (waitTick > 0) {
                        waitTick--;
                        return;
                    }

                    for (int lane = 0; lane < LANE_COUNT; lane++) {
                        double offsetIndex = lane - (LANE_COUNT - 1) / 2.0;
                        Vector laneOffset = right.clone().multiply(offsetIndex * LANE_SPACING);

                        Location start = casterLoc.clone()
                                .add(laneOffset)
                                .add(finalForward.clone().multiply(-1.8 - (wave * 0.55)))
                                .add(0, 0.1, 0);

                        launchSinglePhantomCharge(inst, caster, start, finalForward.clone(), wave);
                    }

                    world.playSound(caster.getLocation(), Sound.ENTITY_HORSE_GALLOP, SoundCategory.HOSTILE, 1.15f, 1.15f + (wave * 0.08f));
                    world.playSound(caster.getLocation(), Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.55f, 1.75f);

                    wave++;
                    waitTick = WAVE_INTERVAL_TICKS;
                }
            };

            taskId = run.runTaskTimer(plugin, 0L, 1L).getTaskId();
        }

        void cancel() {
            if (taskId != -1) Bukkit.getScheduler().cancelTask(taskId);
        }
    }

    private void launchSinglePhantomCharge(MonsterInstance inst, SkeletonHorse caster, Location start, Vector forward, int wave) {
        World world = caster.getWorld();
        double damage = getSkillDamage(inst) * (1.0 + wave * 0.08);

        BukkitRunnable run = new BukkitRunnable() {
            double moved = 0.0;
            final Set<UUID> hitPlayers = new HashSet<>();

            @Override
            public void run() {
                if (!caster.isValid() || caster.isDead()) {
                    cancel();
                    return;
                }

                if (moved >= CHARGE_LENGTH) {
                    cancel();
                    return;
                }

                Location pos = start.clone().add(forward.clone().multiply(moved)).add(0, 0.4, 0);

                world.spawnParticle(Particle.SOUL_FIRE_FLAME, pos, 8, 0.22, 0.35, 0.22, 0.01);
                world.spawnParticle(Particle.CLOUD, pos, 6, 0.18, 0.25, 0.18, 0.01);
                world.spawnParticle(Particle.SMOKE, pos, 4, 0.15, 0.2, 0.15, 0.01);

                for (Player player : world.getPlayers()) {
                    if (!isValidPlayer(player)) continue;
                    if (hitPlayers.contains(player.getUniqueId())) continue;

                    Location pl = player.getLocation().clone().add(0, 0.7, 0);
                    if (pl.distanceSquared(pos) > HIT_RADIUS * HIT_RADIUS) continue;

                    hitPlayers.add(player.getUniqueId());
                    damagePlayer(inst, player, damage);

                    Vector knock = forward.clone().multiply(1.0).setY(0.22);
                    player.setVelocity(player.getVelocity().add(knock));
                }

                moved += STEP_PER_TICK;
            }
        };

        run.runTaskTimer(plugin, 0L, 1L);
    }
}
