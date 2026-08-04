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

public class HuskSandstormSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_TICKS = 3L * 20L;
    private static final long GROW_TICKS = 26L;
    private static final long FIRST_FIRE_TICKS = 30L;
    private static final long DIAGONAL_DELAY_TICKS = 10L;
    private static final long AI_RESTORE_DELAY_TICKS = 6L;

    private static final double CAST_RANGE = 15.0;
    private static final double TORNADO_TRAVEL_RANGE = 10.0;

    private static final double TORNADO_INITIAL_MOVE_SPEED = 0.34;
    private static final double TORNADO_MIN_MOVE_SPEED = 0.10;
    private static final double TORNADO_MOVE_DECAY = 0.97;

    private static final double TORNADO_HIT_RADIUS = 1.2;
    private static final double DISPLAY_Y_OFFSET = 0.5;

    private static final Vector3f DRIPSTONE_START_SCALE = new Vector3f(0.1f, 0.25f, 0.1f);
    private static final Vector3f DRIPSTONE_FINAL_SCALE = new Vector3f(2f, 4f, 2f);

    private static final float CROSS_EXTRA_Y_DEG = 90f;
    private static final float TILT_DEGREE = 0f;
    private static final double TORNADO_SPIN_DEG_PER_TICK = 26.0;

    private static final double CARDINAL_OFFSET = 2.2;
    private static final double DIAGONAL_OFFSET = 2.0;

    private static final double PREP_SAND_MAX_RADIUS = 3.0;
    private static final double EXTRA_FALLING_DUST_Y = 1.0;

    private static final BlockData SAND_BLOCK = Material.SAND.createBlockData();

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public HuskSandstormSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "husk_sandstorm";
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
        if (!(le instanceof Husk husk)) return false;
        if (!husk.isValid() || husk.isDead()) return false;

        LivingEntity target = husk.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(husk.getWorld())) return false;

        return husk.getLocation().distanceSquared(player.getLocation()) <= (CAST_RANGE * CAST_RANGE);
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Husk husk)) return;
        if (!(husk instanceof Mob mob)) return;

        LivingEntity target = husk.getTarget();
        if (!(target instanceof Player player)) return;
        if (!player.isOnline() || player.isDead()) return;

        prevAi.put(husk.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        husk.setVelocity(new Vector(0, 0, 0));

        Vector castForward = husk.getLocation().getDirection().clone().setY(0);
        if (castForward.lengthSquared() < 0.0001) {
            castForward = new Vector(0, 0, 1);
        }
        castForward.normalize();

        Vector castRight = new Vector(-castForward.getZ(), 0, castForward.getX()).normalize();

        husk.getWorld().playSound(
                husk.getLocation(),
                Sound.ENTITY_HUSK_AMBIENT,
                SoundCategory.HOSTILE,
                1.0f,
                0.8f
        );
        husk.getWorld().playSound(
                husk.getLocation(),
                Sound.BLOCK_SAND_BREAK,
                SoundCategory.HOSTILE,
                1.0f,
                0.7f
        );

        final Vector finalCastForward = castForward.clone();
        final Vector finalCastRight = castRight.clone();

        new BukkitRunnable() {
            long tick = 0;

            TornadoVisual front = null;
            TornadoVisual back = null;
            TornadoVisual right = null;
            TornadoVisual left = null;
            TornadoVisual frontRight = null;
            TornadoVisual frontLeft = null;
            TornadoVisual backRight = null;
            TornadoVisual backLeft = null;

            boolean firedCardinal = false;
            boolean firedDiagonal = false;
            long diagonalFireTick = -1L;

            @Override
            public void run() {
                if (!isCasterValid(husk) || !inst.isCasting()) {
                    removeVisual(front);
                    removeVisual(back);
                    removeVisual(right);
                    removeVisual(left);
                    removeVisual(frontRight);
                    removeVisual(frontLeft);
                    removeVisual(backRight);
                    removeVisual(backLeft);
                    restoreAI(husk);
                    cancel();
                    return;
                }

                LivingEntity currentTarget = husk.getTarget();
                if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                    removeVisual(front);
                    removeVisual(back);
                    removeVisual(right);
                    removeVisual(left);
                    removeVisual(frontRight);
                    removeVisual(frontLeft);
                    removeVisual(backRight);
                    removeVisual(backLeft);
                    restoreAI(husk);
                    cancel();
                    return;
                }

                husk.setVelocity(new Vector(0, 0, 0));

                if (front == null) {
                    TornadoVisual[] visuals = createEightDirectionVisuals(husk, finalCastForward, finalCastRight);
                    front = visuals[0];
                    back = visuals[1];
                    right = visuals[2];
                    left = visuals[3];
                    frontRight = visuals[4];
                    frontLeft = visuals[5];
                    backRight = visuals[6];
                    backLeft = visuals[7];
                }

                rotateCasterDuringPrep(husk);
                renderCasterSandstorm(husk.getWorld(), husk.getLocation().clone().add(0, 0.15, 0), tick);

                if (!firedCardinal) {
                    updateTornadoVisual(front, tick);
                    updateTornadoVisual(back, tick);
                    updateTornadoVisual(right, tick);
                    updateTornadoVisual(left, tick);
                }

                if (!firedDiagonal) {
                    updateTornadoVisual(frontRight, tick);
                    updateTornadoVisual(frontLeft, tick);
                    updateTornadoVisual(backRight, tick);
                    updateTornadoVisual(backLeft, tick);
                }

                if (tick <= FIRST_FIRE_TICKS + DIAGONAL_DELAY_TICKS && tick % 4L == 0L) {
                    husk.getWorld().playSound(
                            husk.getLocation(),
                            Sound.BLOCK_SAND_FALL,
                            SoundCategory.HOSTILE,
                            0.8f,
                            0.8f + (float) (Math.min(1.0, tick / 18.0) * 0.35f)
                    );
                }

                if (!firedCardinal && tick >= FIRST_FIRE_TICKS) {
                    firedCardinal = true;

                    fireTornado(inst, husk, front, StormSlot.FRONT, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, back, StormSlot.BACK, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, right, StormSlot.RIGHT, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, left, StormSlot.LEFT, finalCastForward, finalCastRight);

                    husk.getWorld().playSound(
                            husk.getLocation(),
                            Sound.ENTITY_HUSK_HURT,
                            SoundCategory.HOSTILE,
                            1.1f,
                            0.7f
                    );
                    husk.getWorld().playSound(
                            husk.getLocation(),
                            Sound.BLOCK_SAND_BREAK,
                            SoundCategory.HOSTILE,
                            1.0f,
                            0.6f
                    );
                }

                if (!firedDiagonal && tick >= FIRST_FIRE_TICKS + DIAGONAL_DELAY_TICKS) {
                    firedDiagonal = true;
                    diagonalFireTick = tick;

                    fireTornado(inst, husk, frontRight, StormSlot.FRONT_RIGHT, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, frontLeft, StormSlot.FRONT_LEFT, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, backRight, StormSlot.BACK_RIGHT, finalCastForward, finalCastRight);
                    fireTornado(inst, husk, backLeft, StormSlot.BACK_LEFT, finalCastForward, finalCastRight);

                    husk.getWorld().playSound(
                            husk.getLocation(),
                            Sound.ENTITY_HUSK_STEP,
                            SoundCategory.HOSTILE,
                            1.0f,
                            0.7f
                    );
                    husk.getWorld().playSound(
                            husk.getLocation(),
                            Sound.BLOCK_SAND_FALL,
                            SoundCategory.HOSTILE,
                            1.0f,
                            0.55f
                    );
                }

                if (firedDiagonal && diagonalFireTick >= 0L && tick >= diagonalFireTick + AI_RESTORE_DELAY_TICKS) {
                    restoreAI(husk);
                }

                if (tick >= CAST_TICKS - 1) {
                    removeVisual(front);
                    removeVisual(back);
                    removeVisual(right);
                    removeVisual(left);
                    removeVisual(frontRight);
                    removeVisual(frontLeft);
                    removeVisual(backRight);
                    removeVisual(backLeft);
                    restoreAI(husk);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Husk husk) {
            restoreAI(husk);
        }
    }

    private TornadoVisual[] createEightDirectionVisuals(Husk husk, Vector fixedForward, Vector fixedRight) {
        TornadoVisual front = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.FRONT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), -1),
                getStormBase(husk, StormSlot.FRONT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                -1,
                0.0
        );
        TornadoVisual back = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.BACK, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), 1),
                getStormBase(husk, StormSlot.BACK, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                1,
                45.0
        );
        TornadoVisual right = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), 1),
                getStormBase(husk, StormSlot.RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                1,
                90.0
        );
        TornadoVisual left = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), -1),
                getStormBase(husk, StormSlot.LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                -1,
                135.0
        );
        TornadoVisual frontRight = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.FRONT_RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), 1),
                getStormBase(husk, StormSlot.FRONT_RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                1,
                180.0
        );
        TornadoVisual frontLeft = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.FRONT_LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), -1),
                getStormBase(husk, StormSlot.FRONT_LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                -1,
                225.0
        );
        TornadoVisual backRight = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.BACK_RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), 1),
                getStormBase(husk, StormSlot.BACK_RIGHT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                1,
                270.0
        );
        TornadoVisual backLeft = new TornadoVisual(
                spawnDripstoneVisualPair(husk.getWorld(), getStormBase(husk, StormSlot.BACK_LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0), -1),
                getStormBase(husk, StormSlot.BACK_LEFT, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0),
                -1,
                315.0
        );

        return new TornadoVisual[]{
                front, back, right, left,
                frontRight, frontLeft, backRight, backLeft
        };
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

        applyDripstoneTransform(main, 0.0, slot, 0f, DRIPSTONE_START_SCALE);
        applyDripstoneTransform(cross, 0.0, slot, CROSS_EXTRA_Y_DEG, DRIPSTONE_START_SCALE);

        return new DisplayPair(main, cross);
    }

    private void updateTornadoVisual(TornadoVisual visual, long tick) {
        if (visual == null || visual.displays == null || visual.centerLocation == null) return;

        visual.spinDeg += TORNADO_SPIN_DEG_PER_TICK;

        teleportIfValid(visual.displays.main, visual.centerLocation);
        teleportIfValid(visual.displays.cross, visual.centerLocation);

        Vector3f scale = getPrepScale(tick);

        applyDripstoneTransform(visual.displays.main, visual.spinDeg + visual.phaseOffsetDeg, visual.slot, 0f, scale);
        applyDripstoneTransform(visual.displays.cross, visual.spinDeg + visual.phaseOffsetDeg, visual.slot, CROSS_EXTRA_Y_DEG, scale);

        renderPrepSandBurst(visual.centerLocation.getWorld(), visual.centerLocation);
    }

    private void applyDripstoneTransform(ItemDisplay display, double spinDeg, int slot, float extraYDeg, Vector3f scale) {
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
                new Vector3f(scale),
                new Quaternionf()
        ));
    }

    private Vector3f getPrepScale(long tick) {
        if (tick >= GROW_TICKS) {
            return new Vector3f(DRIPSTONE_FINAL_SCALE);
        }

        float t = Math.max(0f, Math.min(1f, tick / (float) GROW_TICKS));
        float eased = (float) Math.pow(t, 2.35);

        float x = lerp(DRIPSTONE_START_SCALE.x, DRIPSTONE_FINAL_SCALE.x, eased);
        float y = lerp(DRIPSTONE_START_SCALE.y, DRIPSTONE_FINAL_SCALE.y, eased);
        float z = lerp(DRIPSTONE_START_SCALE.z, DRIPSTONE_FINAL_SCALE.z, eased);

        return new Vector3f(x, y, z);
    }

    private float lerp(float a, float b, float t) {
        return a + ((b - a) * t);
    }

    private Location getStormBase(Husk husk, StormSlot slot, Vector fixedForward, Vector fixedRight) {
        Location base = husk.getLocation().clone().add(0, 0.05, 0);

        Vector forward = fixedForward.clone().setY(0);
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize();

        Vector right = fixedRight.clone().setY(0);
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(-forward.getZ(), 0, forward.getX());
        }
        right.normalize();

        return switch (slot) {
            case FRONT -> base.clone().add(forward.clone().multiply(CARDINAL_OFFSET));
            case BACK -> base.clone().add(forward.clone().multiply(-CARDINAL_OFFSET));
            case RIGHT -> base.clone().add(right.clone().multiply(CARDINAL_OFFSET));
            case LEFT -> base.clone().add(right.clone().multiply(-CARDINAL_OFFSET));
            case FRONT_RIGHT -> base.clone()
                    .add(forward.clone().multiply(DIAGONAL_OFFSET))
                    .add(right.clone().multiply(DIAGONAL_OFFSET));
            case FRONT_LEFT -> base.clone()
                    .add(forward.clone().multiply(DIAGONAL_OFFSET))
                    .add(right.clone().multiply(-DIAGONAL_OFFSET));
            case BACK_RIGHT -> base.clone()
                    .add(forward.clone().multiply(-DIAGONAL_OFFSET))
                    .add(right.clone().multiply(DIAGONAL_OFFSET));
            case BACK_LEFT -> base.clone()
                    .add(forward.clone().multiply(-DIAGONAL_OFFSET))
                    .add(right.clone().multiply(-DIAGONAL_OFFSET));
        };
    }

    private Vector getStormDirection(StormSlot slot, Vector fixedForward, Vector fixedRight) {
        Vector forward = fixedForward.clone().setY(0);
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize();

        Vector right = fixedRight.clone().setY(0);
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(-forward.getZ(), 0, forward.getX());
        }
        right.normalize();

        return switch (slot) {
            case FRONT -> forward.clone();
            case BACK -> forward.clone().multiply(-1);
            case RIGHT -> right.clone();
            case LEFT -> right.clone().multiply(-1);
            case FRONT_RIGHT -> forward.clone().add(right.clone()).normalize();
            case FRONT_LEFT -> forward.clone().subtract(right.clone()).normalize();
            case BACK_RIGHT -> forward.clone().multiply(-1).add(right.clone()).normalize();
            case BACK_LEFT -> forward.clone().multiply(-1).subtract(right.clone()).normalize();
        };
    }

    private void fireTornado(MonsterInstance inst, Husk husk, TornadoVisual visual, StormSlot slotType,
                             Vector fixedForward, Vector fixedRight) {
        if (visual == null || visual.displays == null) return;
        if (!isValid(visual.displays.main) && !isValid(visual.displays.cross)) return;

        DisplayPair projectilePair = visual.displays;
        visual.displays = null;

        int slot = visual.slot;
        final Location[] currentCenter = {visual.centerLocation != null
                ? visual.centerLocation.clone()
                : getStormBase(husk, slotType, fixedForward, fixedRight).add(0, DISPLAY_Y_OFFSET, 0)};

        teleportIfValid(projectilePair.main, currentCenter[0]);
        teleportIfValid(projectilePair.cross, currentCenter[0]);

        Vector dir = getStormDirection(slotType, fixedForward, fixedRight).normalize();

        new BukkitRunnable() {
            double traveled = 0.0;
            double currentMoveSpeed = TORNADO_INITIAL_MOVE_SPEED;

            boolean attached = false;
            Player attachedPlayer = null;
            long attachedTick = 0;
            double spinDeg = visual.spinDeg;

            long flySoundTick = 0;

            @Override
            public void run() {
                if (!isValid(projectilePair.main) && !isValid(projectilePair.cross)) {
                    cancel();
                    return;
                }

                if (!husk.isValid() || husk.isDead()) {
                    removePair(projectilePair);
                    cancel();
                    return;
                }

                World world = husk.getWorld();

                if (!attached) {
                    double remaining = TORNADO_TRAVEL_RANGE - traveled;
                    if (remaining <= 0.0001) {
                        world.spawnParticle(Particle.BLOCK, currentCenter[0], 18, 0.35, 0.5, 0.35, 0.08, SAND_BLOCK);
                        spawnExtraFallingDust(world, currentCenter[0], 12, 0.35, 0.45, 0.35, 0.01);
                        removePair(projectilePair);
                        cancel();
                        return;
                    }

                    double moveThisTick = Math.min(currentMoveSpeed, remaining);

                    currentCenter[0].add(dir.clone().multiply(moveThisTick));
                    traveled += moveThisTick;

                    currentMoveSpeed *= TORNADO_MOVE_DECAY;
                    if (currentMoveSpeed < TORNADO_MIN_MOVE_SPEED) {
                        currentMoveSpeed = TORNADO_MIN_MOVE_SPEED;
                    }

                    spinDeg += TORNADO_SPIN_DEG_PER_TICK;

                    teleportIfValid(projectilePair.main, currentCenter[0]);
                    teleportIfValid(projectilePair.cross, currentCenter[0]);

                    applyDripstoneTransform(projectilePair.main, spinDeg + visual.phaseOffsetDeg, slot, 0f, DRIPSTONE_FINAL_SCALE);
                    applyDripstoneTransform(projectilePair.cross, spinDeg + visual.phaseOffsetDeg, slot, CROSS_EXTRA_Y_DEG, DRIPSTONE_FINAL_SCALE);

                    renderFlyingSandstorm(world, currentCenter[0], dir);

                    if (flySoundTick % 8L == 0L) {
                        world.playSound(
                                currentCenter[0],
                                Sound.ENTITY_BREEZE_WIND_BURST,
                                SoundCategory.HOSTILE,
                                0.3f,
                                0.4f
                        );
                    }
                    flySoundTick++;

                    Player hit = findHitPlayer(world, currentCenter[0]);
                    if (hit != null) {
                        attached = true;
                        attachedPlayer = hit;
                        attachedTick = 0;

                        world.playSound(currentCenter[0], Sound.BLOCK_SAND_BREAK, SoundCategory.HOSTILE, 1.1f, 0.75f);
                        world.playSound(currentCenter[0], Sound.ENTITY_HUSK_STEP, SoundCategory.HOSTILE, 0.8f, 0.85f);
                    }

                    if (traveled >= TORNADO_TRAVEL_RANGE - 0.0001) {
                        world.spawnParticle(Particle.BLOCK, currentCenter[0], 18, 0.35, 0.5, 0.35, 0.08, SAND_BLOCK);
                        spawnExtraFallingDust(world, currentCenter[0], 12, 0.35, 0.45, 0.35, 0.01);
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
                spinDeg += TORNADO_SPIN_DEG_PER_TICK;

                currentCenter[0] = attachedPlayer.getLocation().clone().add(0, 1.0, 0);

                teleportIfValid(projectilePair.main, currentCenter[0]);
                teleportIfValid(projectilePair.cross, currentCenter[0]);

                applyDripstoneTransform(projectilePair.main, spinDeg + visual.phaseOffsetDeg, slot, 0f, DRIPSTONE_FINAL_SCALE);
                applyDripstoneTransform(projectilePair.cross, spinDeg + visual.phaseOffsetDeg, slot, CROSS_EXTRA_Y_DEG, DRIPSTONE_FINAL_SCALE);

                renderAttachedSandstorm(world, currentCenter[0], attachedTick);

                Location l = attachedPlayer.getLocation().clone();
                l.setYaw(l.getYaw() + 30f);
                attachedPlayer.teleport(l);

                if (attachedTick % 3L == 0L) {
                    double damage = inst.getStats().getAttack() * 0.3;
                    damagePlayer(inst, attachedPlayer, damage);
                }

                if (attachedTick >= 30L) {
                    removePair(projectilePair);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void renderCasterSandstorm(World world, Location base, long tick) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        if (tick % 4L == 0L) {
            for (int i = 0; i < 2; i++) {
                double angle = random.nextDouble(Math.PI * 2.0);
                double radius = 0.2 + random.nextDouble(0.6);

                double x = Math.cos(angle) * radius;
                double z = Math.sin(angle) * radius;
                double y = 0.25 + random.nextDouble(1.2);

                Location smokeLoc = base.clone().add(x, y, z);

                world.spawnParticle(
                        Particle.CAMPFIRE_COSY_SMOKE,
                        smokeLoc,
                        1,
                        0.0, 0.0, 0.0, 0.0
                );
                spawnExtraFallingDust(world, smokeLoc, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }

        for (int i = 0; i < 42; i++) {
            double radius = random.nextDouble(PREP_SAND_MAX_RADIUS);
            double distanceFactor = 1.0 - (radius / PREP_SAND_MAX_RADIUS);
            double spawnChance = 0.18 + (distanceFactor * 0.82);

            if (random.nextDouble() > spawnChance) continue;

            double baseAngle = random.nextDouble(Math.PI * 2.0);
            double angularSpeed = 0.18 + ((PREP_SAND_MAX_RADIUS - radius) * 0.18);
            double orbitAngle = baseAngle + (tick * angularSpeed);

            double x = Math.cos(orbitAngle) * radius;
            double z = Math.sin(orbitAngle) * radius;

            double y = 0.08 + random.nextDouble(1.85);
            Location p = base.clone().add(x, y, z);

            world.spawnParticle(
                    Particle.BLOCK,
                    p,
                    1,
                    0.0, 0.0, 0.0, 0.0,
                    SAND_BLOCK
            );
            spawnExtraFallingDust(world, p, 1, 0.0, 0.0, 0.0, 0.0);
        }

        Location center = base.clone().add(0, 0.15, 0);
        world.spawnParticle(Particle.BLOCK, center, 5, 0.12, 0.08, 0.12, 0.01, SAND_BLOCK);
        spawnExtraFallingDust(world, center, 4, 0.12, 0.08, 0.12, 0.01);
    }

    private void renderPrepSandBurst(World world, Location center) {
        Location p = center.clone().add(0, 0.18, 0);
        world.spawnParticle(
                Particle.BLOCK,
                p,
                2,
                0.10, 0.12, 0.10,
                0.01,
                SAND_BLOCK
        );
        spawnExtraFallingDust(world, p, 2, 0.10, 0.12, 0.10, 0.01);
    }

    private void renderFlyingSandstorm(World world, Location base, Vector dir) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        double radius = 0.9;
        double height = 1.6;

        Vector horizontalDir = dir.clone().setY(0).normalize();
        if (horizontalDir.lengthSquared() < 0.0001) {
            horizontalDir = new Vector(0, 0, 1);
        }
        Vector horizontalRight = new Vector(-horizontalDir.getZ(), 0, horizontalDir.getX()).normalize();

        for (double y = 0.1; y <= height; y += 0.22) {
            double r = 0.25 + (radius * (y / height));
            double angle = Math.toRadians((System.currentTimeMillis() % 100000L) * 0.18 + y * 55);

            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;

            Location p = base.clone().add(x, y - 0.7, z);
            world.spawnParticle(Particle.BLOCK, p, 1, 0, 0, 0, 0, SAND_BLOCK);
            spawnExtraFallingDust(world, p, 1, 0.0, 0.0, 0.0, 0.0);

            double heightFactor = y / height;
            double sideAmount = 0.08 + (0.32 * heightFactor);
            double forwardJitter = 0.02 + (0.08 * heightFactor);

            double sideRandom = (random.nextDouble() - 0.5) * 2.0 * sideAmount;
            double forwardRandom = (random.nextDouble() - 0.5) * 2.0 * forwardJitter;

            Location dustP = p.clone()
                    .add(horizontalRight.clone().multiply(sideRandom))
                    .add(horizontalDir.clone().multiply(forwardRandom));

            world.spawnParticle(
                    Particle.BLOCK,
                    dustP,
                    1,
                    0.0, 0.0, 0.0, 0.0,
                    SAND_BLOCK
            );
            spawnExtraFallingDust(world, dustP, 1, 0.0, 0.0, 0.0, 0.0);
        }

        Vector tailDir = dir.clone().multiply(-1).normalize();
        for (int i = 1; i <= 6; i++) {
            double step = i * 0.26;
            double spread = i * 0.015;
            Location tail = base.clone().add(tailDir.clone().multiply(step)).add(0, -0.12, 0);

            world.spawnParticle(
                    Particle.CAMPFIRE_COSY_SMOKE,
                    tail,
                    1,
                    spread, 0.05 + spread, spread,
                    0.0
            );
            spawnExtraFallingDust(world, tail, 1, spread, 0.05 + spread, spread, 0.0);
        }
    }

    private void renderAttachedSandstorm(World world, Location playerLoc, long tick) {
        Location base = playerLoc.clone();

        double radius = 1.25;
        double height = 2.1;

        for (double y = 0.1; y <= height; y += 0.18) {
            double r = 0.3 + (radius * (y / height));
            double angle = Math.toRadians(tick * 24 + y * 65);

            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;

            Location p = base.clone().add(x, y - 0.8, z);
            world.spawnParticle(Particle.BLOCK, p, 1, 0.0, 0.0, 0.0, 0.0, SAND_BLOCK);
            spawnExtraFallingDust(world, p, 1, 0.0, 0.0, 0.0, 0.0);
        }

        Location upper = base.clone().add(0, 0.1, 0);
        world.spawnParticle(Particle.BLOCK, upper, 6, 0.18, 0.6, 0.18, 0.02, SAND_BLOCK);
        spawnExtraFallingDust(world, upper, 5, 0.18, 0.6, 0.18, 0.02);

        Location lower = base.clone().add(0, -0.7, 0);
        world.spawnParticle(Particle.BLOCK, lower, 6, 0.3, 0.2, 0.3, 0.04, SAND_BLOCK);
        spawnExtraFallingDust(world, lower, 5, 0.3, 0.2, 0.3, 0.04);
    }

    private void spawnExtraFallingDust(World world, Location origin, int count,
                                       double offsetX, double offsetY, double offsetZ, double extra) {
        world.spawnParticle(
                Particle.FALLING_DUST,
                origin.clone().add(0, EXTRA_FALLING_DUST_Y, 0),
                count,
                offsetX, offsetY, offsetZ,
                extra,
                SAND_BLOCK
        );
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

    private void rotateCasterDuringPrep(Husk husk) {
        Location loc = husk.getLocation().clone();
        loc.setYaw(loc.getYaw() + 54f);
        husk.teleport(loc);
    }

    private boolean isCasterValid(Husk husk) {
        return husk != null && husk.isValid() && !husk.isDead();
    }

    private void restoreAI(Husk husk) {
        if (!(husk instanceof Mob mob)) return;

        Boolean old = prevAi.remove(husk.getUniqueId());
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

    private enum StormSlot {
        FRONT,
        BACK,
        RIGHT,
        LEFT,
        FRONT_RIGHT,
        FRONT_LEFT,
        BACK_RIGHT,
        BACK_LEFT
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

        private TornadoVisual(DisplayPair displays, Location centerLocation, int slot, double phaseOffsetDeg) {
            this.displays = displays;
            this.centerLocation = centerLocation;
            this.slot = slot;
            this.phaseOffsetDeg = phaseOffsetDeg;
            this.spinDeg = 0.0;
        }
    }
}
