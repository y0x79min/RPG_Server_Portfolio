package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class EasySkeletonKingTripleTntArrowSkill implements MonsterSkill, Listener {
    private static final long COOLDOWN_TICKS = 20L * 6L;
    private static final long CAST_TICKS = 50L;
    private static final long RELEASE_TICK = 15L;
    private static final long REPEAT_FIRE_DELAY_TICKS = 15L;
    private static final long FINAL_RELEASE_TICK = RELEASE_TICK + REPEAT_FIRE_DELAY_TICKS * 2L;
    private static final double TARGET_RANGE = 50.0;
    private static final double ARROW_SPEED = 2.35;
    private static final double EXPLOSION_RADIUS = 3.5;
    private static final long EXPLODE_TICKS = 20L;
    private static final long DIRECT_HIT_EXPLODE_TICKS = 2L;

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, ArrowBombData> activeBombArrows = new HashMap<>();

    public EasySkeletonKingTripleTntArrowSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public String getId() {
        return "easy_skeleton_king_triple_tnt_arrow";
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
        if (!(caster instanceof Skeleton skeleton) || !skeleton.isValid() || skeleton.isDead())
            return false;
        return findTarget(skeleton) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Skeleton skeleton))
            return;

        UUID casterId = skeleton.getUniqueId();
        cancelCastTask(casterId);
        if (skeleton instanceof Mob mob) {
            prevAi.put(casterId, mob.hasAI());
            mob.setAI(false);
        }
        skeleton.setVelocity(new Vector(0, 0, 0));
        Location[] lockedTargetLoc = new Location[] { captureTargetLocation(skeleton) };

        BukkitRunnable task = new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead() || !inst.isCasting()) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                skeleton.setVelocity(new Vector(0, 0, 0));
                if (lockedTargetLoc[0] != null) {
                    lookAt(skeleton, lockedTargetLoc[0]);
                }

                if (tick < FINAL_RELEASE_TICK) {
                    spawnPrepEffect(skeleton, tick);
                    if (tick % 5 == 0) {
                        skeleton.getWorld().playSound(skeleton.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, SoundCategory.HOSTILE, 0.9f, 0.9f + tick * 0.015f);
                    }
                    if (tick % 8 == 0) {
                        skeleton.swingMainHand();
                    }
                }

                if (tick == RELEASE_TICK
                        || tick == RELEASE_TICK + REPEAT_FIRE_DELAY_TICKS
                        || tick == RELEASE_TICK + REPEAT_FIRE_DELAY_TICKS * 2) {
                    if (lockedTargetLoc[0] != null) {
                        launchTntArrow(inst, skeleton, lockedTargetLoc[0]);
                    }
                    skeleton.swingMainHand();
                    skeleton.getWorld().playSound(skeleton.getLocation(), Sound.ENTITY_ARROW_SHOOT, SoundCategory.HOSTILE, 1.15f, 0.8f);
                    skeleton.getWorld().playSound(skeleton.getLocation(), Sound.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 0.75f, 1.5f);
                    if (tick < FINAL_RELEASE_TICK) {
                        lockedTargetLoc[0] = captureTargetLocation(skeleton);
                        if (lockedTargetLoc[0] != null) {
                            lookAt(skeleton, lockedTargetLoc[0]);
                        }
                    }
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }
                tick++;
            }
        };
        castTasks.put(casterId, task.runTaskTimer(plugin, 0L, 1L).getTaskId());
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null)
            return;
        cancelCastTask(caster.getUniqueId());
        if (caster instanceof Skeleton skeleton) {
            restoreAI(skeleton);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow))
            return;
        ArrowBombData data = activeBombArrows.get(arrow.getUniqueId());
        if (data == null || data.armed)
            return;
        data.armed = true;
        startBeepAndExplode(data.inst, data.skeleton, arrow, data.tntDisplay, event.getHitEntity() instanceof Player);
    }

    private Player findTarget(Skeleton skeleton) {
        Player best = null;
        double bestSq = TARGET_RANGE * TARGET_RANGE;
        for (Player player : skeleton.getWorld().getPlayers()) {
            if (!isValidTarget(player))
                continue;
            double distSq = player.getLocation().distanceSquared(skeleton.getLocation());
            if (distSq > bestSq)
                continue;
            best = player;
            bestSq = distSq;
        }
        return best;
    }

    private Location captureTargetLocation(Skeleton skeleton) {
        Player target = findTarget(skeleton);
        return target == null ? null : target.getLocation().clone().add(0, 1.0, 0);
    }

    private boolean isValidTarget(Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR;
    }

    private void spawnPrepEffect(Skeleton skeleton, long tick) {
        World world = skeleton.getWorld();
        Vector dir = skeleton.getLocation().getDirection().normalize();
        Location hand = skeleton.getEyeLocation().clone().add(dir.multiply(0.65)).add(0, -0.15, 0);
        spawnAttachedTntVisual(world, hand, 0.42f);
        world.spawnParticle(Particle.SMOKE, hand, 2, 0.03, 0.03, 0.03, 0.005);
        world.spawnParticle(Particle.FLAME, hand, 1, 0.02, 0.02, 0.02, 0.001);
        if (tick % 4 == 0) {
            world.spawnParticle(Particle.CRIT, hand.clone().add(skeleton.getLocation().getDirection().multiply(0.2)), 4, 0.05, 0.05, 0.05, 0.02);
        }
    }

    private void launchTntArrow(MonsterInstance inst, Skeleton skeleton, Location targetLoc) {
        World world = skeleton.getWorld();
        Location start = skeleton.getEyeLocation().clone().add(skeleton.getLocation().getDirection().normalize().multiply(0.7));
        Vector velocity = targetLoc.toVector().subtract(start.toVector());
        if (velocity.lengthSquared() <= 0.0001)
            return;
        velocity.normalize().multiply(ARROW_SPEED);

        Arrow arrow = world.spawnArrow(start, velocity, (float) ARROW_SPEED, 0.0f);
        arrow.setShooter(skeleton);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(0.0);
        arrow.setCritical(false);
        arrow.setPersistent(false);

        BlockDisplay tntDisplay = (BlockDisplay) world.spawnEntity(start, EntityType.BLOCK_DISPLAY);
        tntDisplay.setBlock(Material.TNT.createBlockData());
        tntDisplay.setBillboard(Display.Billboard.FIXED);
        tntDisplay.setPersistent(false);
        tntDisplay.setGlowing(true);
        tntDisplay.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(),
                new Vector3f(0.45f, 0.45f, 0.45f),
                new Quaternionf()));

        activeBombArrows.put(arrow.getUniqueId(), new ArrowBombData(inst, skeleton, tntDisplay));
        new BukkitRunnable() {
            @Override
            public void run() {
                ArrowBombData data = activeBombArrows.get(arrow.getUniqueId());
                if (data == null || data.armed) {
                    cancel();
                    return;
                }
                if (!arrow.isValid() || arrow.isDead()) {
                    cleanupArrowBomb(arrow, tntDisplay);
                    cancel();
                    return;
                }
                Location arrowLoc = arrow.getLocation();
                Vector dir = arrow.getVelocity().clone();
                if (dir.lengthSquared() > 0.0001) {
                    dir.normalize();
                } else {
                    dir = arrowLoc.getDirection();
                }
                if (tntDisplay.isValid()) {
                    tntDisplay.teleport(arrowLoc.clone().add(dir.multiply(-0.18)));
                }
                world.spawnParticle(Particle.SMOKE, arrowLoc, 1, 0.02, 0.02, 0.02, 0.0);
                if (arrow.isInBlock() || arrow.getVelocity().lengthSquared() < 0.0025) {
                    data.armed = true;
                    startBeepAndExplode(data.inst, data.skeleton, arrow, data.tntDisplay, false);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startBeepAndExplode(MonsterInstance inst, Skeleton skeleton, Arrow arrow, BlockDisplay tntDisplay, boolean directHit) {
        World world = arrow.getWorld();
        Location stuckLoc = arrow.getLocation().clone();
        arrow.setVelocity(new Vector(0, 0, 0));
        long explodeTicks = directHit ? DIRECT_HIT_EXPLODE_TICKS : EXPLODE_TICKS;

        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead()) {
                    cleanupArrowBomb(arrow, tntDisplay);
                    cancel();
                    return;
                }
                Location base = arrow.isValid() && !arrow.isDead() ? arrow.getLocation().clone() : stuckLoc.clone();
                if (tntDisplay.isValid()) {
                    tntDisplay.teleport(base);
                }
                if (tick % 5 == 0) {
                    world.playSound(base, Sound.UI_BUTTON_CLICK, SoundCategory.HOSTILE, 0.9f, 1.8f);
                    world.playSound(base, Sound.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 0.6f, 1.6f + (float) tick * 0.01f);
                }
                world.spawnParticle(Particle.SMOKE, base, 3, 0.08, 0.08, 0.08, 0.01);
                world.spawnParticle(Particle.FLAME, base, 1, 0.04, 0.04, 0.04, 0.0);
                if (tick >= explodeTicks) {
                    explode(inst, world, base);
                    cleanupArrowBomb(arrow, tntDisplay);
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void explode(MonsterInstance inst, World world, Location loc) {
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.35f, 0.9f);
        world.playSound(loc, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, SoundCategory.HOSTILE, 0.9f, 1.1f);
        world.spawnParticle(Particle.EXPLOSION, loc, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.FLAME, loc, 30, 0.45, 0.45, 0.45, 0.05);
        world.spawnParticle(Particle.SMOKE, loc, 40, 0.55, 0.55, 0.55, 0.05);
        world.spawnParticle(Particle.BLOCK, loc, 25, 0.45, 0.45, 0.45, Material.TNT.createBlockData());

        double maxDamage = inst.getStats().getAttack() * 3.0;
        for (Entity entity : world.getNearbyEntities(loc, EXPLOSION_RADIUS, EXPLOSION_RADIUS, EXPLOSION_RADIUS, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!isValidTarget(player))
                continue;
            double distance = player.getLocation().distance(loc);
            if (distance > EXPLOSION_RADIUS)
                continue;
            double ratio = Math.max(0.0, 1.0 - distance / EXPLOSION_RADIUS);
            if (ratio > 0.0) {
                damagePlayer(inst, player, maxDamage * ratio);
            }
        }
        world.createExplosion(loc.getX(), loc.getY(), loc.getZ(), 0.0f, false, false);
    }

    private void spawnAttachedTntVisual(World world, Location loc, float scale) {
        BlockDisplay display = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        display.setBlock(Material.TNT.createBlockData());
        display.setBillboard(Display.Billboard.FIXED);
        display.setPersistent(false);
        display.setGlowing(true);
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(),
                new Vector3f(scale, scale, scale),
                new Quaternionf()));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (display.isValid())
                display.remove();
        }, 2L);
    }

    private void cleanupArrowBomb(Arrow arrow, BlockDisplay tntDisplay) {
        if (arrow != null) {
            activeBombArrows.remove(arrow.getUniqueId());
            if (arrow.isValid())
                arrow.remove();
        }
        if (tntDisplay != null && tntDisplay.isValid()) {
            tntDisplay.remove();
        }
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castTasks.remove(casterId);
        if (oldTaskId != null) {
            Bukkit.getScheduler().cancelTask(oldTaskId);
        }
    }

    private void restoreAI(Skeleton skeleton) {
        if (!(skeleton instanceof Mob mob))
            return;
        Boolean old = prevAi.remove(skeleton.getUniqueId());
        mob.setAI(old == null || old);
    }

    private void lookAt(Skeleton skeleton, Location target) {
        Vector dir = target.toVector().subtract(skeleton.getEyeLocation().toVector());
        if (dir.lengthSquared() <= 0.0001)
            return;
        Location loc = skeleton.getLocation();
        loc.setDirection(dir.normalize());
        skeleton.teleport(loc);
    }

    private static final class ArrowBombData {
        private final MonsterInstance inst;
        private final Skeleton skeleton;
        private final BlockDisplay tntDisplay;
        private boolean armed;

        private ArrowBombData(MonsterInstance inst, Skeleton skeleton, BlockDisplay tntDisplay) {
            this.inst = inst;
            this.skeleton = skeleton;
            this.tntDisplay = tntDisplay;
        }
    }
}
