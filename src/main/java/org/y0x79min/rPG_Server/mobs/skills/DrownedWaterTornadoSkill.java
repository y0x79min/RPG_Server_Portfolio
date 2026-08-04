package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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

public class DrownedWaterTornadoSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 12L * 20L;
    private static final long CAST_TICKS = 3L * 20L;
    private static final long PREP_TICKS = 20L; // 1초

    private static final double CAST_RANGE = 15.0;
    private static final double TORNADO_TRAVEL_RANGE = 20.0;
    private static final double TORNADO_MOVE_SPEED = 0.55;
    private static final double TORNADO_HIT_RADIUS = 1.2;

    public static final double SPREAD_ANGLE_DEGREES = 30.0;

    // 점적석 3개 생성 위치
    private static final double FRONT_OFFSET = 2.2;
    private static final double SIDE_OFFSET = 1.7;
    private static final double DISPLAY_Y_OFFSET = 1.0;

    // 점적석 크기
    private static final Vector3f DRIPSTONE_SCALE = new Vector3f(2f, 2.5f, 2f);

    // 겹쳐놓을 보조 점적석 회전값
    private static final float CROSS_EXTRA_Y_DEG = 90f;

    // 토네이도처럼 보이게 공전시키는 값
    private static final double ORBIT_RADIUS = 0;
    private static final double ORBIT_Y_WAVE = 0;
    private static final float TILT_DEGREE = 0f;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public DrownedWaterTornadoSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "drowned_water_tornado";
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

        prevAi.put(drowned.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        drowned.setVelocity(new Vector(0, 0, 0));

        drowned.getWorld().playSound(
                drowned.getLocation(),
                Sound.BLOCK_CONDUIT_ACTIVATE,
                SoundCategory.HOSTILE,
                1.0f,
                0.9f
        );

        new BukkitRunnable() {
            long tick = 0;
            TornadoVisual left = null;
            TornadoVisual mid = null;
            TornadoVisual right = null;
            boolean fired = false;

            @Override
            public void run() {
                if (!isCasterValid(drowned) || !inst.isCasting()) {
                    removeVisual(left);
                    removeVisual(mid);
                    removeVisual(right);
                    restoreAI(drowned);
                    cancel();
                    return;
                }

                LivingEntity currentTarget = drowned.getTarget();
                if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                    removeVisual(left);
                    removeVisual(mid);
                    removeVisual(right);
                    restoreAI(drowned);
                    cancel();
                    return;
                }

                drowned.setVelocity(new Vector(0, 0, 0));

                if (tick < PREP_TICKS) {
                    rotateCasterDuringPrep(drowned, tick);

                    if (left == null) {
                        TornadoVisual[] visuals = createFrontTornadoVisuals(drowned, p);
                        left = visuals[0];
                        mid = visuals[1];
                        right = visuals[2];
                    }

                    updateTornadoVisual(left, drowned, p, -1, tick);
                    updateTornadoVisual(mid, drowned, p, 0, tick);
                    updateTornadoVisual(right, drowned, p, 1, tick);

                    renderCasterBubbleTornado(drowned.getWorld(), drowned.getLocation().clone().add(0, 0.15, 0), tick);

                    if (tick % 4L == 0L) {
                        drowned.getWorld().playSound(
                                drowned.getLocation(),
                                Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE,
                                SoundCategory.HOSTILE,
                                0.8f,
                                0.8f + (float) (Math.min(1.0, tick / 14.0) * 0.8f)
                        );
                    }
                }

                if (!fired && tick >= PREP_TICKS) {
                    fired = true;

                    LivingEntity t = drowned.getTarget();
                    if (t instanceof Player targetPlayer && targetPlayer.isOnline() && !targetPlayer.isDead()) {
                        fireTornado(inst, drowned, left, targetPlayer, -SPREAD_ANGLE_DEGREES);
                        fireTornado(inst, drowned, mid, targetPlayer, 0.0);
                        fireTornado(inst, drowned, right, targetPlayer, SPREAD_ANGLE_DEGREES);

                        drowned.getWorld().playSound(
                                drowned.getLocation(),
                                Sound.ENTITY_DROWNED_SHOOT,
                                SoundCategory.HOSTILE,
                                1.1f,
                                0.8f
                        );
                        drowned.getWorld().playSound(
                                drowned.getLocation(),
                                Sound.ITEM_TRIDENT_RIPTIDE_3,
                                SoundCategory.HOSTILE,
                                0.9f,
                                0.9f
                        );
                    }

                    restoreAI(drowned);
                }

                if (tick >= CAST_TICKS - 1) {
                    removeVisual(left);
                    removeVisual(mid);
                    removeVisual(right);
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
        // onCastStart 내부 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Drowned drowned) {
            restoreAI(drowned);
        }
    }

    private TornadoVisual[] createFrontTornadoVisuals(Drowned drowned, Player target) {
        TornadoVisual left = new TornadoVisual(
                spawnDripstoneVisualPair(drowned.getWorld(), getFrontTornadoBase(drowned, target, -1).add(0, DISPLAY_Y_OFFSET, 0), -1),
                -1,
                0.0
        );
        TornadoVisual mid = new TornadoVisual(
                spawnDripstoneVisualPair(drowned.getWorld(), getFrontTornadoBase(drowned, target, 0).add(0, DISPLAY_Y_OFFSET, 0), 0),
                0,
                120.0
        );
        TornadoVisual right = new TornadoVisual(
                spawnDripstoneVisualPair(drowned.getWorld(), getFrontTornadoBase(drowned, target, 1).add(0, DISPLAY_Y_OFFSET, 0), 1),
                1,
                240.0
        );
        return new TornadoVisual[]{left, mid, right};
    }

    private ItemDisplay createSingleDripstoneDisplay(World world, Location loc) {
        return world.spawn(loc, ItemDisplay.class, spawned -> {
            spawned.setItemStack(new ItemStack(Material.POINTED_DRIPSTONE));
            spawned.setBillboard(Display.Billboard.FIXED);
            spawned.setInterpolationDelay(0);
            spawned.setInterpolationDuration(1);
            spawned.setTeleportDuration(1);
            spawned.setBrightness(new Display.Brightness(15, 15));
            spawned.setGlowing(true);
        });
    }

    private DisplayPair spawnDripstoneVisualPair(World world, Location loc, int slot) {
        ItemDisplay main = createSingleDripstoneDisplay(world, loc);
        ItemDisplay cross = createSingleDripstoneDisplay(world, loc);

        applyDripstoneTornadoTransform(main, 0.0, slot, 0f);
        applyDripstoneTornadoTransform(cross, 0.0, slot, CROSS_EXTRA_Y_DEG);

        return new DisplayPair(main, cross);
    }

    private void updateTornadoVisual(TornadoVisual visual, Drowned drowned, Player target, int slot, long tick) {
        if (visual == null || visual.displays == null) return;

        Location center = getFrontTornadoBase(drowned, target, slot).add(0, DISPLAY_Y_OFFSET, 0);
        visual.centerLocation = center.clone();

        visual.spinDeg += (slot == 0 ? 55.0 : 65.0);

        Location orbitLoc = getOrbitLocation(center, visual.spinDeg, visual.phaseOffsetDeg);

        teleportIfValid(visual.displays.main, orbitLoc);
        teleportIfValid(visual.displays.cross, orbitLoc);

        applyDripstoneTornadoTransform(visual.displays.main, visual.spinDeg + visual.phaseOffsetDeg, slot, 0f);
        applyDripstoneTornadoTransform(visual.displays.cross, visual.spinDeg + visual.phaseOffsetDeg, slot, CROSS_EXTRA_Y_DEG);
    }

    private Location getOrbitLocation(Location center, double spinDeg, double phaseOffsetDeg) {
        double rad = Math.toRadians(spinDeg + phaseOffsetDeg);

        double x = Math.cos(rad) * ORBIT_RADIUS;
        double z = Math.sin(rad) * ORBIT_RADIUS;
        double y = Math.sin(rad * 1.8) * ORBIT_Y_WAVE;

        return center.clone().add(x, y, z);
    }

    private void applyDripstoneTornadoTransform(ItemDisplay display, double spinDeg, int slot, float extraYDeg) {
        if (display == null || !display.isValid()) return;

        float sideTilt = (slot < 0 ? -TILT_DEGREE : slot > 0 ? TILT_DEGREE : 0f);

        Quaternionf rotation = new Quaternionf()
                .rotateY((float) Math.toRadians(spinDeg))
                .rotateY((float) Math.toRadians(extraYDeg));

        if (sideTilt != 0f) {
            rotation.rotateZ((float) Math.toRadians(sideTilt));
        }

        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                rotation,
                DRIPSTONE_SCALE,
                new Quaternionf()
        ));
    }

    private Location getFrontTornadoBase(Drowned drowned, Player target, int slot) {
        Location base = drowned.getLocation().clone().add(0, 0.05, 0);

        Vector toPlayer = target.getLocation().toVector().subtract(drowned.getLocation().toVector());
        toPlayer.setY(0);

        if (toPlayer.lengthSquared() < 0.0001) {
            toPlayer = drowned.getLocation().getDirection().clone().setY(0);
        }
        if (toPlayer.lengthSquared() < 0.0001) {
            toPlayer = new Vector(0, 0, 1);
        }
        toPlayer.normalize();

        Vector right = new Vector(-toPlayer.getZ(), 0, toPlayer.getX()).normalize();

        return base
                .add(toPlayer.clone().multiply(FRONT_OFFSET))
                .add(right.clone().multiply(slot * SIDE_OFFSET));
    }

    private void fireTornado(MonsterInstance inst, Drowned drowned, TornadoVisual visual, Player target, double angleOffsetDeg) {
        if (visual == null || visual.displays == null) return;
        if (!isValid(visual.displays.main) && !isValid(visual.displays.cross)) return;

        DisplayPair projectilePair = visual.displays;
        visual.displays = null;

        int slot = visual.slot;

        Location center = visual.centerLocation != null
                ? visual.centerLocation.clone()
                : getFrontTornadoBase(drowned, target, slot).add(0, DISPLAY_Y_OFFSET, 0);

        Location firstDisplayLoc = getOrbitLocation(center, visual.spinDeg, visual.phaseOffsetDeg);

        teleportIfValid(projectilePair.main, firstDisplayLoc);
        teleportIfValid(projectilePair.cross, firstDisplayLoc);

        Vector centerDir = target.getLocation().clone().add(0, 0.8, 0).toVector().subtract(center.toVector()).normalize();
        Vector dir = rotateYawKeepY(centerDir, angleOffsetDeg).normalize();

        new BukkitRunnable() {
            double traveled = 0;
            Location currentCenter = center.clone();
            boolean attached = false;
            Player attachedPlayer = null;
            long attachedTick = 0;
            double spinDeg = visual.spinDeg;

            @Override
            public void run() {
                if (!isValid(projectilePair.main) && !isValid(projectilePair.cross)) {
                    cancel();
                    return;
                }

                if (!drowned.isValid() || drowned.isDead()) {
                    removePair(projectilePair);
                    cancel();
                    return;
                }

                World world = drowned.getWorld();

                if (!attached) {
                    currentCenter.add(dir.clone().multiply(TORNADO_MOVE_SPEED));
                    traveled += TORNADO_MOVE_SPEED;
                    spinDeg += 66.0;

                    Location displayLoc = getOrbitLocation(currentCenter, spinDeg, visual.phaseOffsetDeg);
                    teleportIfValid(projectilePair.main, displayLoc);
                    teleportIfValid(projectilePair.cross, displayLoc);

                    applyDripstoneTornadoTransform(projectilePair.main, spinDeg + visual.phaseOffsetDeg, slot, 0f);
                    applyDripstoneTornadoTransform(projectilePair.cross, spinDeg + visual.phaseOffsetDeg, slot, CROSS_EXTRA_Y_DEG);

                    renderFlyingTornado(world, currentCenter);

                    Player hit = findHitPlayer(world, currentCenter);
                    if (hit != null) {
                        attached = true;
                        attachedPlayer = hit;
                        attachedTick = 0;

                        world.playSound(currentCenter, Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundCategory.HOSTILE, 1.1f, 0.75f);
                        world.playSound(currentCenter, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.HOSTILE, 0.8f, 0.85f);
                    }

                    if (traveled >= TORNADO_TRAVEL_RANGE) {
                        world.spawnParticle(Particle.SPLASH, currentCenter, 18, 0.35, 0.5, 0.35, 0.08);
                        removePair(projectilePair);
                        cancel();
                    }
                    return;
                }

                if (attachedPlayer == null || !attachedPlayer.isOnline() || attachedPlayer.isDead()) {
                    removePair(projectilePair);
                    cancel();
                    return;
                }

                attachedTick++;
                spinDeg += 52.0;

                currentCenter = attachedPlayer.getLocation().clone().add(0, 1.0, 0);

                Location displayLoc = getOrbitLocation(currentCenter, spinDeg, visual.phaseOffsetDeg);
                teleportIfValid(projectilePair.main, displayLoc);
                teleportIfValid(projectilePair.cross, displayLoc);

                applyDripstoneTornadoTransform(projectilePair.main, spinDeg + visual.phaseOffsetDeg, slot, 0f);
                applyDripstoneTornadoTransform(projectilePair.cross, spinDeg + visual.phaseOffsetDeg, slot, CROSS_EXTRA_Y_DEG);

                renderAttachedTornado(world, currentCenter, attachedTick);

                attachedPlayer.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 15, 9, false, false, true));
                attachedPlayer.setWalkSpeed(0.02f);

                Location l = attachedPlayer.getLocation();
                l.setYaw(l.getYaw() + 30f);
                attachedPlayer.teleport(l);

                if (attachedTick % 10L == 0L) {
                    double damage = inst.getStats().getAttack() * 0.5;
                    damagePlayer(inst, attachedPlayer, damage);
                }

                if (attachedTick >= 60L) {
                    removePair(projectilePair);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void renderCasterBubbleTornado(World world, Location base, long tick) {
        double radius = 1.1;
        double height = 2.0;

        for (double y = 0.1; y <= height; y += 0.20) {
            double r = 0.25 + (radius * (y / height));
            double angle = Math.toRadians(tick * 32 + y * 85);

            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;

            Location p = base.clone().add(x, y, z);
            world.spawnParticle(Particle.SPLASH, p, 1, 0.0, 0.0, 0.0, 0.0);
            world.spawnParticle(Particle.BUBBLE, p, 1, 0.0, 0.0, 0.0, 0.0);
        }

        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, base.clone().add(0, 0.95, 0), 4, 0.18, 0.55, 0.18, 0.01);
    }

    private void renderFlyingTornado(World world, Location base) {
        double radius = 0.9;
        double height = 1.6;

        for (double y = 0.1; y <= height; y += 0.22) {
            double r = 0.25 + (radius * (y / height));
            double angle = Math.toRadians((System.currentTimeMillis() % 100000L) * 0.45 + y * 70);

            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;

            Location p = base.clone().add(x, y - 0.7, z);
            world.spawnParticle(Particle.SPLASH, p, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.BUBBLE, p, 1, 0, 0, 0, 0);
        }

        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, base.clone().add(0, 0.15, 0), 4, 0.15, 0.45, 0.15, 0.01);
    }

    private void renderAttachedTornado(World world, Location playerLoc, long tick) {
        Location base = playerLoc.clone();

        double radius = 1.25;
        double height = 2.1;

        for (double y = 0.1; y <= height; y += 0.18) {
            double r = 0.3 + (radius * (y / height));
            double angle = Math.toRadians(tick * 35 + y * 90);

            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;

            Location p = base.clone().add(x, y - 0.8, z);
            world.spawnParticle(Particle.SPLASH, p, 1, 0.0, 0.0, 0.0, 0.0);
            world.spawnParticle(Particle.BUBBLE, p, 1, 0.0, 0.0, 0.0, 0.0);
        }

        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, base.clone().add(0, 0.1, 0), 6, 0.18, 0.6, 0.18, 0.02);
        world.spawnParticle(Particle.SPLASH, base.clone().add(0, -0.7, 0), 6, 0.3, 0.2, 0.3, 0.04);
    }

    private Player findHitPlayer(World world, Location loc) {
        for (Entity e : world.getNearbyEntities(loc, TORNADO_HIT_RADIUS, 1.5, TORNADO_HIT_RADIUS, en -> en instanceof Player)) {
            Player p = (Player) e;
            if (p.isOnline() && !p.isDead()) {
                return p;
            }
        }
        return null;
    }

    private void rotateCasterDuringPrep(Drowned drowned, long tick) {
        Location loc = drowned.getLocation().clone();

        float speed;
        if (tick < 14L) {
            speed = 4f + (tick * 2.2f);
        } else {
            speed = 36f;
        }

        loc.setYaw(loc.getYaw() + speed);
        drowned.teleport(loc);

        drowned.getWorld().spawnParticle(
                Particle.SPLASH,
                drowned.getLocation().clone().add(0, 1.0, 0),
                2,
                0.25, 0.35, 0.25,
                0.02
        );
    }

    private Vector rotateYawKeepY(Vector vec, double degrees) {
        double rad = Math.toRadians(degrees);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double x = vec.getX() * cos - vec.getZ() * sin;
        double z = vec.getX() * sin + vec.getZ() * cos;

        return new Vector(x, vec.getY(), z);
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

    private void removeVisual(TornadoVisual visual) {
        if (visual == null || visual.displays == null) return;
        removePair(visual.displays);
        visual.displays = null;
    }

    private boolean isValid(ItemDisplay display) {
        return display != null && display.isValid();
    }

    private void teleportIfValid(ItemDisplay display, Location loc) {
        if (isValid(display)) {
            display.teleport(loc);
        }
    }

    private void removePair(DisplayPair pair) {
        if (pair == null) return;

        if (isValid(pair.main)) {
            pair.main.remove();
        }
        if (isValid(pair.cross)) {
            pair.cross.remove();
        }
    }

    private static class DisplayPair {
        private ItemDisplay main;
        private ItemDisplay cross;

        private DisplayPair(ItemDisplay main, ItemDisplay cross) {
            this.main = main;
            this.cross = cross;
        }
    }

    private static class TornadoVisual {
        private DisplayPair displays;
        private Location centerLocation;
        private double spinDeg;
        private final int slot;
        private final double phaseOffsetDeg;

        private TornadoVisual(DisplayPair displays, int slot, double phaseOffsetDeg) {
            this.displays = displays;
            this.slot = slot;
            this.phaseOffsetDeg = phaseOffsetDeg;
            this.spinDeg = 0.0;
        }
    }
}
