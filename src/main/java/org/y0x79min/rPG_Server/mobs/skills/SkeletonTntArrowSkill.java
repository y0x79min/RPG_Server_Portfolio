package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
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
import java.util.concurrent.ThreadLocalRandom;

public class SkeletonTntArrowSkill implements MonsterSkill, Listener {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 6L;   // 5초
    private static final long CAST_TICKS = 20L;
    private static final long PREP_TICKS = 15L;
    private static final long RELEASE_TICK = 15L;

    private static final double TARGET_RANGE = 20.0;
    private static final double ARROW_SPEED = 2.2;
    private static final double EXPLOSION_RADIUS = 3.5;

    private static final long BEEP_TICKS = 20L;            // 기본 1초
    private static final long HIT_FAST_BEEP_TICKS = Math.max(1L, Math.round(BEEP_TICKS * 0.1)); // 직격 시 90% 감소
    private static final long ROOT_MILLIS = 100L;         // 직격 시 1초 속박

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, ArrowBombData> activeBombArrows = new HashMap<>();
    private final Map<UUID, Long> rootedPlayers = new HashMap<>();

    private static class ArrowBombData {
        private final MonsterInstance inst;
        private final Skeleton skeleton;
        private final BlockDisplay tntDisplay;
        private boolean armed;
        private boolean directHit;

        private ArrowBombData(MonsterInstance inst, Skeleton skeleton, BlockDisplay tntDisplay) {
            this.inst = inst;
            this.skeleton = skeleton;
            this.tntDisplay = tntDisplay;
            this.armed = false;
            this.directHit = false;
        }
    }

    public SkeletonTntArrowSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
    }

    @Override
    public String getId() {
        return "skeleton_tnt_arrow";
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
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Skeleton skeleton)) return false;
        if (skeleton.isDead() || !skeleton.isValid()) return false;

        LivingEntity target = skeleton.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        if (!player.getWorld().equals(skeleton.getWorld())) return false;

        return skeleton.getLocation().distanceSquared(player.getLocation()) <= TARGET_RANGE * TARGET_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Skeleton skeleton)) return;
        if (skeleton.isDead() || !skeleton.isValid()) return;

        LivingEntity target = skeleton.getTarget();
        if (!(target instanceof Player)) return;
        Location lockedTargetLoc = target.getLocation().clone().add(0, 1.0, 0);

        UUID casterId = skeleton.getUniqueId();
        cancelCastTask(casterId);

        if (skeleton instanceof Mob mob) {
            prevAi.put(casterId, mob.hasAI());
            mob.setAI(false);
        }
        skeleton.setVelocity(new Vector(0, 0, 0));

        World world = skeleton.getWorld();

        BukkitRunnable task = new BukkitRunnable() {
            long tick = 0;
            boolean fired = false;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead()) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                skeleton.setVelocity(new Vector(0, 0, 0));

                lookAt(skeleton, lockedTargetLoc);

                if (tick < PREP_TICKS) {
                    spawnPrepEffect(skeleton, tick);

                    if (tick % 5 == 0) {
                        world.playSound(
                                skeleton.getLocation(),
                                Sound.ITEM_CROSSBOW_LOADING_START,
                                SoundCategory.HOSTILE,
                                0.9f,
                                0.9f + (tick * 0.015f)
                        );
                    }

                    if (tick % 8 == 0) {
                        skeleton.swingMainHand();
                    }
                }

                if (!fired && tick >= RELEASE_TICK) {
                    fired = true;

                    launchTntArrow(inst, skeleton, lockedTargetLoc);

                    world.playSound(
                            skeleton.getLocation(),
                            Sound.ENTITY_ARROW_SHOOT,
                            SoundCategory.HOSTILE,
                            1.1f,
                            0.8f
                    );
                    world.playSound(
                            skeleton.getLocation(),
                            Sound.ENTITY_TNT_PRIMED,
                            SoundCategory.HOSTILE,
                            0.8f,
                            1.5f
                    );
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                tick++;
            }
        };

        int taskId = task.runTaskTimer(plugin, 0L, 1L).getTaskId();
        castTasks.put(casterId, taskId);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 발사는 onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le == null) return;

        cancelCastTask(le.getUniqueId());

        if (le instanceof Skeleton skeleton) {
            restoreAI(skeleton);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) return;

        ArrowBombData data = activeBombArrows.get(arrow.getUniqueId());
        if (data == null) return;
        if (data.armed) return;

        if (event.getHitEntity() instanceof Player player) {
            if (isBlockingWithShield(player)) {
                deflectArrow(player, arrow, data.tntDisplay);
                activeBombArrows.remove(arrow.getUniqueId());
                return;
            }

            data.directHit = true;
            rootedPlayers.put(player.getUniqueId(), System.currentTimeMillis() + ROOT_MILLIS);
            data.armed = true;
            startBeepAndExplode(data.inst, data.skeleton, arrow, data.tntDisplay, true);
            return;
        }

        if (event.getHitBlock() != null) {
            data.armed = true;
            startBeepAndExplode(data.inst, data.skeleton, arrow, data.tntDisplay, false);
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        Long until = rootedPlayers.get(player.getUniqueId());
        if (until == null) return;

        long now = System.currentTimeMillis();
        if (now >= until) {
            rootedPlayers.remove(player.getUniqueId());
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;

        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location locked = from.clone();
            locked.setYaw(to.getYaw());
            locked.setPitch(to.getPitch());
            event.setTo(locked);
        }
    }

    private void spawnPrepEffect(Skeleton skeleton, long tick) {
        World world = skeleton.getWorld();
        Location hand = skeleton.getEyeLocation().clone()
                .add(skeleton.getLocation().getDirection().normalize().multiply(0.65))
                .add(0, -0.15, 0);

        spawnAttachedTntVisual(world, hand, 0.45f);

        world.spawnParticle(Particle.SMOKE, hand, 2, 0.03, 0.03, 0.03, 0.005);
        world.spawnParticle(Particle.FLAME, hand, 1, 0.02, 0.02, 0.02, 0.001);

        if (tick % 4 == 0) {
            Location front = hand.clone().add(skeleton.getLocation().getDirection().normalize().multiply(0.2));
            world.spawnParticle(Particle.CRIT, front, 4, 0.05, 0.05, 0.05, 0.02);
        }
    }

    private void launchTntArrow(MonsterInstance inst, Skeleton skeleton, Location targetLoc) {
        World world = skeleton.getWorld();
        Location start = skeleton.getEyeLocation().clone()
                .add(skeleton.getLocation().getDirection().normalize().multiply(0.7));

        Vector velocity = targetLoc.toVector().subtract(start.toVector());
        if (velocity.lengthSquared() <= 0.0001) return;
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
                new Quaternionf()
        ));

        ArrowBombData data = new ArrowBombData(inst, skeleton, tntDisplay);
        activeBombArrows.put(arrow.getUniqueId(), data);

        new BukkitRunnable() {
            @Override
            public void run() {
                ArrowBombData currentData = activeBombArrows.get(arrow.getUniqueId());

                if (currentData == null || currentData.armed) {
                    cancel();
                    return;
                }

                if (!arrow.isValid() || arrow.isDead()) {
                    if (tntDisplay.isValid()) tntDisplay.remove();
                    activeBombArrows.remove(arrow.getUniqueId());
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

                Location tntLoc = arrowLoc.clone().add(dir.multiply(-0.18));
                if (tntDisplay.isValid()) {
                    tntDisplay.teleport(tntLoc);
                }

                world.spawnParticle(Particle.SMOKE, arrowLoc, 1, 0.02, 0.02, 0.02, 0.0);

                boolean stuck = arrow.isInBlock() || arrow.getVelocity().lengthSquared() < 0.0025;
                if (stuck) {
                    currentData.armed = true;
                    startBeepAndExplode(currentData.inst, currentData.skeleton, arrow, currentData.tntDisplay, false);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startBeepAndExplode(MonsterInstance inst, Skeleton skeleton, Arrow arrow, BlockDisplay tntDisplay, boolean fastExplode) {
        World world = arrow.getWorld();
        Location stuckLoc = arrow.getLocation().clone();
        long explodeTicks = fastExplode ? HIT_FAST_BEEP_TICKS : BEEP_TICKS;

        arrow.setVelocity(new Vector(0, 0, 0));

        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead()) {
                    cleanupArrowBomb(arrow, tntDisplay);
                    cancel();
                    return;
                }

                Location base;
                if (arrow.isValid() && !arrow.isDead()) {
                    base = arrow.getLocation().clone();
                } else {
                    base = stuckLoc.clone();
                }

                if (tntDisplay.isValid()) {
                    tntDisplay.teleport(base);
                }

                if (tick % (fastExplode ? 2 : 5) == 0) {
                    world.playSound(
                            base,
                            Sound.UI_BUTTON_CLICK,
                            SoundCategory.HOSTILE,
                            0.9f,
                            fastExplode ? 2.0f : 1.8f
                    );
                    world.playSound(
                            base,
                            Sound.ENTITY_TNT_PRIMED,
                            SoundCategory.HOSTILE,
                            0.6f,
                            fastExplode ? 1.95f : (1.6f + (float) (tick * 0.01))
                    );
                }

                world.spawnParticle(Particle.SMOKE, base, 3, 0.08, 0.08, 0.08, 0.01);
                world.spawnParticle(Particle.FLAME, base, 1, 0.04, 0.04, 0.04, 0.0);

                if (tick >= explodeTicks) {
                    explode(inst, skeleton, base);
                    cleanupArrowBomb(arrow, tntDisplay);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void explode(MonsterInstance inst, Skeleton skeleton, Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        world.playSound(
                loc,
                Sound.ENTITY_GENERIC_EXPLODE,
                SoundCategory.HOSTILE,
                1.35f,
                0.9f
        );
        world.playSound(
                loc,
                Sound.ENTITY_DRAGON_FIREBALL_EXPLODE,
                SoundCategory.HOSTILE,
                0.9f,
                1.1f
        );

        world.spawnParticle(Particle.EXPLOSION, loc, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.FLAME, loc, 30, 0.45, 0.45, 0.45, 0.05);
        world.spawnParticle(Particle.SMOKE, loc, 40, 0.55, 0.55, 0.55, 0.05);
        world.spawnParticle(Particle.BLOCK, loc, 25, 0.45, 0.45, 0.45, Material.TNT.createBlockData());

        double maxDamage = inst.getStats().getAttack() * 3.0;

        for (Entity e : world.getNearbyEntities(
                loc,
                EXPLOSION_RADIUS,
                EXPLOSION_RADIUS,
                EXPLOSION_RADIUS,
                ent -> ent instanceof Player
        )) {
            Player player = (Player) e;
            if (!player.isOnline() || player.isDead()) continue;
            if (player.getGameMode() == GameMode.SPECTATOR) continue;

            double distance = player.getLocation().distance(loc);
            if (distance > EXPLOSION_RADIUS) continue;

            double ratio = 1.0 - (distance / EXPLOSION_RADIUS);
            ratio = Math.max(0.0, Math.min(1.0, ratio));

            double damage = maxDamage * ratio;
            if (damage > 0.0) {
                damagePlayer(inst, player, damage);
            }

            Vector knock = player.getLocation().toVector().subtract(loc.toVector());
            if (knock.lengthSquared() > 0.0001 && ratio > 0.0) {
                double horizontal = 0.8 * ratio;
                double vertical = 0.35 * ratio;
                knock.normalize().multiply(horizontal).setY(vertical);
                player.setVelocity(player.getVelocity().add(knock));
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
                new Quaternionf()
        ));

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (display.isValid()) display.remove();
        }, 2L);
    }

    private boolean isBlockingWithShield(Player player) {
        if (!player.isBlocking()) return false;

        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();

        return isShield(main) || isShield(off);
    }

    private boolean isShield(ItemStack item) {
        return item != null && item.getType() == Material.SHIELD;
    }

    private void deflectArrow(Player player, Arrow arrow, BlockDisplay tntDisplay) {
        World world = player.getWorld();

        world.playSound(
                player.getLocation(),
                Sound.ITEM_SHIELD_BLOCK,
                SoundCategory.PLAYERS,
                1.0f,
                0.9f
        );
        world.playSound(
                player.getLocation(),
                Sound.ENTITY_ARROW_HIT_PLAYER,
                SoundCategory.PLAYERS,
                0.8f,
                1.2f
        );

        world.spawnParticle(
                Particle.CRIT,
                arrow.getLocation(),
                10,
                0.12, 0.12, 0.12,
                0.08
        );

        Vector playerFacing = player.getLocation().getDirection().clone();
        if (playerFacing.lengthSquared() <= 0.0001) {
            playerFacing = new Vector(0, 0, 1);
        }
        playerFacing.normalize();

        Vector deflect = playerFacing.multiply(0.9).setY(0.2);

        arrow.setVelocity(deflect);
        arrow.setTicksLived(1);

        if (tntDisplay != null && tntDisplay.isValid()) {
            new BukkitRunnable() {
                int life = 0;

                @Override
                public void run() {
                    if (!arrow.isValid() || arrow.isDead() || !tntDisplay.isValid()) {
                        if (tntDisplay.isValid()) tntDisplay.remove();
                        cancel();
                        return;
                    }

                    Vector dir = arrow.getVelocity().clone();
                    if (dir.lengthSquared() > 0.0001) {
                        dir.normalize();
                    } else {
                        dir = arrow.getLocation().getDirection();
                    }

                    Location tntLoc = arrow.getLocation().clone().add(dir.multiply(-0.18));
                    tntDisplay.teleport(tntLoc);

                    life++;
                    if (life >= 12) {
                        tntDisplay.remove();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (arrow.isValid()) arrow.remove();
            if (tntDisplay != null && tntDisplay.isValid()) tntDisplay.remove();
        }, 12L);
    }

    private void cleanupArrowBomb(Arrow arrow, BlockDisplay tntDisplay) {
        if (arrow != null) {
            activeBombArrows.remove(arrow.getUniqueId());
            if (arrow.isValid()) arrow.remove();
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
        if (!(skeleton instanceof Mob mob)) return;

        Boolean old = prevAi.remove(skeleton.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }

    private void lookAt(Skeleton skeleton, Location target) {
        Vector dir = target.toVector().subtract(skeleton.getEyeLocation().toVector());
        if (dir.lengthSquared() <= 0.0001) {
            return;
        }
        Location loc = skeleton.getLocation().clone();
        loc.setDirection(dir.normalize());
        skeleton.teleport(loc);
    }
}
