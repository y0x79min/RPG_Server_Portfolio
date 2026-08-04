package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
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

public class DrownedTriTridentVolleySkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_TICKS = 4L * 20L;
    private static final long PREP_TICKS = 10L; // 0.5초

    private static final long GLOW_SPAWN_TICK = 6L;   // 0.3초
    private static final long SHOT_1_TICK = 30L;      // 1.0초
    private static final long SHOT_2_TICK = 50L;      // 1.5초
    private static final long SHOT_3_TICK = 70L;      // 2.0초

    private static final double CAST_RANGE = 15.0;

    // 실제 비행 속도
    private static final double PROJECTILE_SPEED = 0.75;

    // 최대 비행 거리
    private static final double PROJECTILE_MAX_DISTANCE = 28.0;

    // 플레이어 충돌 반경
    private static final double PROJECTILE_HIT_RADIUS = 0.9;

    // 시각 연출 조절값
    private static final double VISUAL_HEIGHT_OFFSET = 2.15;
    private static final double VISUAL_BACK_OFFSET = 1.60;
    private static final double VISUAL_SIDE_OFFSET = 0.95;

    // display 크기
    private static final Vector3f VISUAL_SCALE = new Vector3f(1.15f, 1.15f, 1.15f);
    private static final Vector3f PROJECTILE_SCALE = new Vector3f(0.95f, 0.95f, 0.95f);

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, BlockDisplay[]> visualTridents = new HashMap<>();

    public DrownedTriTridentVolleySkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "drowned_tri_trident_volley";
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
        if (!(le instanceof Drowned drowned)) return false;
        if (!drowned.isValid() || drowned.isDead()) return false;

        LivingEntity target = drowned.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(drowned.getWorld())) return false;
        return drowned.getLocation().distanceSquared(player.getLocation()) <= (CAST_RANGE * CAST_RANGE);

    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Drowned drowned)) return;
        if (!(drowned instanceof Mob mob)) return;

        LivingEntity target = drowned.getTarget();
        if (!(target instanceof Player player)) return;
        if (!player.isOnline() || player.isDead()) return;

        UUID casterId = drowned.getUniqueId();

        prevAi.put(casterId, mob.hasAI());
        mob.setAI(false);
        drowned.setVelocity(new Vector(0, 0, 0));

        drowned.getWorld().playSound(
                drowned.getLocation(),
                Sound.ITEM_TRIDENT_THUNDER,
                SoundCategory.HOSTILE,
                0.6f,
                1.8f
        );

        new BukkitRunnable() {
            long tick = 0;
            boolean shot1 = false;
            boolean shot2 = false;
            boolean shot3 = false;
            boolean visualsSpawned = false;

            @Override
            public void run() {
                if (!isCasterValid(drowned) || !inst.isCasting()) {
                    cleanupVisuals(drowned);
                    restoreAI(drowned);
                    cancel();
                    return;
                }

                LivingEntity currentTarget = drowned.getTarget();
                if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                    cleanupVisuals(drowned);
                    restoreAI(drowned);
                    cancel();
                    return;
                }

                drowned.setVelocity(new Vector(0, 0, 0));
                lookAtImmediately(drowned, p.getLocation().clone().add(0, 1.0, 0));

                if (tick < PREP_TICKS) {
                    playRaiseHandsPose(drowned);
                    spawnPrepParticles(drowned);

                    if (tick % 5L == 0L) {
                        drowned.getWorld().playSound(
                                drowned.getLocation(),
                                Sound.BLOCK_CONDUIT_AMBIENT_SHORT,
                                SoundCategory.HOSTILE,
                                0.9f,
                                1.5f
                        );
                    }

                    if (!visualsSpawned && tick >= GLOW_SPAWN_TICK) {
                        visualsSpawned = true;
                        spawnBackTridentVisuals(drowned, p);
                        drowned.getWorld().playSound(
                                drowned.getLocation(),
                                Sound.BLOCK_ENCHANTMENT_TABLE_USE,
                                SoundCategory.HOSTILE,
                                0.8f,
                                1.7f
                        );
                    }
                }

                if (!shot1 && tick >= SHOT_1_TICK) {
                    shot1 = true;
                    launchCustomTrident(inst, drowned, p, 0);
                }

                if (!shot2 && tick >= SHOT_2_TICK) {
                    shot2 = true;
                    launchCustomTrident(inst, drowned, p, 1);
                }

                if (!shot3 && tick >= SHOT_3_TICK) {
                    shot3 = true;
                    launchCustomTrident(inst, drowned, p, 2);
                }

                if (tick >= CAST_TICKS - 1) {
                    cleanupVisuals(drowned);
                    restoreAI(drowned);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // onCastStart에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Drowned drowned) {
            cleanupVisuals(drowned);
            restoreAI(drowned);
        }
    }

    private void spawnBackTridentVisuals(Drowned drowned, Player target) {
        World world = drowned.getWorld();
        Location base = drowned.getLocation().clone().add(0, VISUAL_HEIGHT_OFFSET, 0);

        Vector toPlayer = target.getLocation().toVector().subtract(drowned.getLocation().toVector());
        toPlayer.setY(0);
        if (toPlayer.lengthSquared() < 0.0001) {
            toPlayer = drowned.getLocation().getDirection().clone().setY(0);
        }
        if (toPlayer.lengthSquared() < 0.0001) {
            toPlayer = new Vector(0, 0, 1);
        }
        toPlayer.normalize();

        Vector back = toPlayer.clone().multiply(-1);
        Vector right = new Vector(-toPlayer.getZ(), 0, toPlayer.getX()).normalize();

        Location centerLoc = base.clone().add(back.clone().multiply(VISUAL_BACK_OFFSET));
        Location leftLoc = centerLoc.clone().add(right.clone().multiply(-VISUAL_SIDE_OFFSET));
        Location midLoc = centerLoc.clone();
        Location rightLoc = centerLoc.clone().add(right.clone().multiply(VISUAL_SIDE_OFFSET));

        Location[] locs = new Location[]{leftLoc, midLoc, rightLoc};
        BlockDisplay[] displays = new BlockDisplay[3];
        BlockData lanternData = Bukkit.createBlockData(Material.SOUL_LANTERN);

        for (int i = 0; i < 3; i++) {
            final Location loc = locs[i];
            final float yawRad = (float) Math.atan2(-toPlayer.getX(), toPlayer.getZ());

            BlockDisplay display = world.spawn(loc, BlockDisplay.class, d -> {
                d.setBlock(lanternData);
                d.setBillboard(Display.Billboard.FIXED);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowColorOverride(Color.AQUA);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(1);
                d.setTeleportDuration(1);

                applyLanternTransform(d, yawRad, 0f, VISUAL_SCALE);
            });

            displays[i] = display;

            world.spawnParticle(Particle.ELECTRIC_SPARK, loc, 6, 0.08, 0.08, 0.08, 0.02);
            world.spawnParticle(Particle.GLOW, loc, 10, 0.14, 0.14, 0.14, 0.03);
            world.spawnParticle(Particle.END_ROD, loc, 3, 0.08, 0.08, 0.08, 0.01);
        }

        visualTridents.put(drowned.getUniqueId(), displays);
    }

    private void launchCustomTrident(MonsterInstance inst, Drowned drowned, Player target, int idx) {
        BlockDisplay[] visuals = visualTridents.get(drowned.getUniqueId());
        Location spawnLoc;

        if (visuals != null && idx < visuals.length && visuals[idx] != null && visuals[idx].isValid()) {
            spawnLoc = visuals[idx].getLocation().clone().add(0, 0.10, 0);
            visuals[idx].remove();
            visuals[idx] = null;
        } else {
            Vector toPlayer = target.getLocation().toVector().subtract(drowned.getLocation().toVector());
            toPlayer.setY(0);
            if (toPlayer.lengthSquared() < 0.0001) {
                toPlayer = drowned.getLocation().getDirection().clone().setY(0);
            }
            if (toPlayer.lengthSquared() < 0.0001) {
                toPlayer = new Vector(0, 0, 1);
            }
            toPlayer.normalize();

            Vector back = toPlayer.clone().multiply(-VISUAL_BACK_OFFSET);
            spawnLoc = drowned.getLocation().clone().add(0, VISUAL_HEIGHT_OFFSET, 0).add(back);
        }

        Location aim = target.getLocation().clone().add(0, 1.0, 0);
        Vector dir = aim.toVector().subtract(spawnLoc.toVector()).normalize();

        World world = drowned.getWorld();
        BlockData lanternData = Bukkit.createBlockData(Material.SOUL_LANTERN);

        float baseYaw = (float) Math.atan2(-dir.getX(), dir.getZ());

        BlockDisplay projectile = world.spawn(spawnLoc, BlockDisplay.class, display -> {
            display.setBlock(lanternData);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowColorOverride(Color.AQUA);
            display.setBillboard(Display.Billboard.FIXED);
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);

            applyLanternTransform(display, baseYaw, 0f, PROJECTILE_SCALE);
        });

        drowned.swingMainHand();

        world.playSound(spawnLoc, Sound.ITEM_TRIDENT_THROW, SoundCategory.HOSTILE, 1.1f, 0.92f);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, spawnLoc, 12, 0.15, 0.15, 0.15, 0.01);
        world.spawnParticle(Particle.GLOW, spawnLoc, 10, 0.14, 0.14, 0.14, 0.03);
        world.spawnParticle(Particle.WITCH, spawnLoc, 6, 0.12, 0.12, 0.12, 0.02);

        new BukkitRunnable() {
            double traveled = 0.0;
            double spin = 0.0;
            Location current = spawnLoc.clone();

            @Override
            public void run() {
                if (!projectile.isValid()) {
                    cancel();
                    return;
                }
                if (!drowned.isValid() || drowned.isDead()) {
                    projectile.remove();
                    cancel();
                    return;
                }

                Vector step = dir.clone().multiply(PROJECTILE_SPEED);
                current.add(step);
                traveled += PROJECTILE_SPEED;
                spin += Math.toRadians(14.0);

                projectile.teleport(current);
                applyLanternTransform(projectile, baseYaw, (float) spin, PROJECTILE_SCALE);

                world.spawnParticle(Particle.SOUL, current, 2, 0.05, 0.05, 0.05, 0.0);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, current, 1, 0.04, 0.04, 0.04, 0.0);
                world.spawnParticle(Particle.GLOW, current, 1, 0.02, 0.02, 0.02, 0.0);

                Player hit = findHitPlayer(world, current);
                if (hit != null) {
                    damagePlayer(inst, hit, inst.getStats().getAttack() * 3.0);

                    world.playSound(current, Sound.BLOCK_LANTERN_BREAK, SoundCategory.PLAYERS, 1.0f, 1.2f);
                    world.playSound(current, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.8f, 1.1f);
                    world.spawnParticle(Particle.SOUL, current, 20, 0.18, 0.18, 0.18, 0.03);
                    world.spawnParticle(Particle.SOUL_FIRE_FLAME, current, 18, 0.18, 0.18, 0.18, 0.02);
                    world.spawnParticle(Particle.GLOW, current, 12, 0.16, 0.16, 0.16, 0.02);

                    projectile.remove();
                    cancel();
                    return;
                }

                if (traveled >= PROJECTILE_MAX_DISTANCE) {
                    projectile.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Player findHitPlayer(World world, Location loc) {
        for (Entity e : world.getNearbyEntities(
                loc,
                PROJECTILE_HIT_RADIUS,
                PROJECTILE_HIT_RADIUS,
                PROJECTILE_HIT_RADIUS,
                en -> en instanceof Player
        )) {
            Player p = (Player) e;
            if (!p.isOnline() || p.isDead()) continue;
            return p;
        }
        return null;
    }

    private void applyLanternTransform(BlockDisplay display, float yaw, float spinY, Vector3f scale) {
        Quaternionf rotation = new Quaternionf()
                .rotateY(yaw + spinY);

        display.setTransformation(new Transformation(
                new Vector3f(-0.5f, -0.5f, -0.5f),
                rotation,
                scale,
                new Quaternionf()
        ));
    }

    private void spawnPrepParticles(Drowned drowned) {
        World world = drowned.getWorld();
        Location head = drowned.getEyeLocation().clone().add(0, 0.2, 0);

        world.spawnParticle(Particle.GLOW, head, 5, 0.2, 0.25, 0.2, 0.02);
        world.spawnParticle(Particle.ELECTRIC_SPARK, head, 2, 0.1, 0.12, 0.1, 0.01);

        Vector forward = drowned.getLocation().getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.0001) forward = new Vector(0, 0, 1);
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        Location leftHand = drowned.getEyeLocation().clone()
                .add(forward.clone().multiply(0.35))
                .add(right.clone().multiply(-0.45))
                .add(0, -0.15, 0);

        Location rightHand = drowned.getEyeLocation().clone()
                .add(forward.clone().multiply(0.35))
                .add(right.clone().multiply(0.45))
                .add(0, -0.15, 0);

        world.spawnParticle(Particle.SPLASH, leftHand, 4, 0.08, 0.12, 0.08, 0.03);
        world.spawnParticle(Particle.SPLASH, rightHand, 4, 0.08, 0.12, 0.08, 0.03);
        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, drowned.getLocation().clone().add(0, 1.0, 0), 4, 0.25, 0.5, 0.25, 0.02);
    }

    private void playRaiseHandsPose(Drowned drowned) {
        drowned.swingMainHand();
        drowned.swingOffHand();
    }

    private void cleanupVisuals(Drowned drowned) {
        BlockDisplay[] displays = visualTridents.remove(drowned.getUniqueId());
        if (displays == null) return;

        for (BlockDisplay d : displays) {
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
    }

    private void lookAtImmediately(Drowned drowned, Location targetLoc) {
        Location current = drowned.getLocation();
        Vector dir = targetLoc.toVector().subtract(drowned.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();
        double xz = Math.sqrt(x * x + z * z);

        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        current.setYaw(yaw);
        current.setPitch(pitch);
        drowned.teleport(current);
    }

    private boolean isCasterValid(Drowned drowned) {
        return drowned != null && drowned.isValid() && !drowned.isDead();
    }

    private void restoreAI(Drowned drowned) {
        if (!(drowned instanceof Mob mob)) return;

        Boolean old = prevAi.remove(drowned.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }
}
