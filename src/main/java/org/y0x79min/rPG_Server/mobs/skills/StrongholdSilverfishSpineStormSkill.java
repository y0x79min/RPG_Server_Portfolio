package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class StrongholdSilverfishSpineStormSkill implements MonsterSkill {

    private final Plugin plugin;
    private final long cooldownTicks;
    private final String id;
    private final double attackRadius;
    private final Location castCenter;
    private final long damageReductionTicks;
    private final long barrageTicks;
    private final long actionTicks;
    private final long castLockTicks;

    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_LOCK_TICKS = 8L * 20L;

    private static final long SWELL_TICKS = 60L;      // 3초
    private static final long BARRAGE_TICKS = 60L;    // 3초
    private static final long RECOVER_TICKS = 20L;    // 1초
    private static final long ACTION_TICKS = SWELL_TICKS + BARRAGE_TICKS + RECOVER_TICKS;

    private static final double MAX_SCALE_MULTIPLIER = 1.3;
    private static final double ATTACK_RADIUS = 10.0;
    private static final double DAMAGE_PER_HIT_MULTIPLIER = 0.25; // 0.1초당 공격력의 1/4
    private static final long DAMAGE_INTERVAL = 2L;               // 0.1초

    private static final int RODS_PER_WAVE = 12;
    private static final int ROD_LIFE_TICKS = 9;
    private static final double ROD_SPEED_PER_TICK = 1.18;
    private static final double ROD_START_OFFSET = 0.42;
    private static final float ROD_VISUAL_SCALE = 0.65f;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Float> prevYaw = new HashMap<>();
    private final Map<UUID, Float> prevPitch = new HashMap<>();
    private final Map<UUID, Double> prevScale = new HashMap<>();
    private final Map<UUID, Double> prevDefense = new HashMap<>();
    private final Map<UUID, Integer> activeTasks = new HashMap<>();

    public StrongholdSilverfishSpineStormSkill(Plugin plugin) {
        this(plugin, COOLDOWN_TICKS, "stronghold_silverfish_spine_storm", ATTACK_RADIUS, null, 0L);
    }

    public StrongholdSilverfishSpineStormSkill(Plugin plugin,
                                               long cooldownTicks,
                                               String id,
                                               double attackRadius,
                                               Location castCenter,
                                               long damageReductionTicks) {
        this(plugin, cooldownTicks, id, attackRadius, castCenter, damageReductionTicks, BARRAGE_TICKS);
    }

    public StrongholdSilverfishSpineStormSkill(Plugin plugin,
                                               long cooldownTicks,
                                               String id,
                                               double attackRadius,
                                               Location castCenter,
                                               long damageReductionTicks,
                                               long barrageTicks) {
        this.plugin = plugin;
        this.cooldownTicks = Math.max(0L, cooldownTicks);
        this.id = id == null || id.isBlank() ? "stronghold_silverfish_spine_storm" : id;
        this.attackRadius = Math.max(1.0, attackRadius);
        this.castCenter = castCenter == null ? null : castCenter.clone();
        this.damageReductionTicks = Math.max(0L, damageReductionTicks);
        this.barrageTicks = Math.max(1L, barrageTicks);
        this.actionTicks = SWELL_TICKS + this.barrageTicks + RECOVER_TICKS;
        this.castLockTicks = Math.max(CAST_LOCK_TICKS, this.actionTicks);
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public long getCooldownTicks() {
        return cooldownTicks;
    }

    @Override
    public long getCastTicks() {
        return castLockTicks;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Silverfish silverfish)) return false;
        if (silverfish.isDead() || !silverfish.isValid()) return false;

        LivingEntity target = silverfish.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(silverfish.getWorld())) return false;

        return ThreadLocalRandom.current().nextDouble() < 0.10;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Silverfish silverfish)) return;
        if (!(silverfish instanceof Mob mob)) return;
        final UUID casterId = silverfish.getUniqueId();
        cancelActiveTask(casterId);

        LivingEntity currentTarget = silverfish.getTarget();
        if (!(currentTarget instanceof Player target)) return;
        if (!target.isOnline() || target.isDead()) return;

        rememberState(silverfish);
        activateDamageReduction(silverfish);

        mob.setAI(false);
        silverfish.setVelocity(new Vector(0, 0, 0));
        silverfish.setFallDistance(0f);

        final UUID lockedTargetId = target.getUniqueId();
        final World world = silverfish.getWorld();
        if (castCenter != null && castCenter.getWorld() != null && castCenter.getWorld().equals(world)) {
            Location center = castCenter.clone();
            center.setYaw(silverfish.getLocation().getYaw());
            center.setPitch(0f);
            teleportWithRotation(silverfish, center);
        }
        final Location baseLoc = silverfish.getLocation().clone();
        final float startYaw = normalizeYaw(baseLoc.getYaw() + 180f);
        final double baseScale = getEntityScale(silverfish);
        final double maxScale = baseScale * MAX_SCALE_MULTIPLIER;

        Location start = baseLoc.clone();
        start.setYaw(startYaw);
        start.setPitch(0f);
        teleportWithRotation(silverfish, start);

        // 몸집 커지기 시작하는 순간 방어력 5배
        applyDefenseBuff(inst, silverfish);

        world.playSound(start, Sound.ENTITY_SILVERFISH_HURT, SoundCategory.HOSTILE, 1.2f, 0.75f);
        world.playSound(start, Sound.ENTITY_PUFFER_FISH_BLOW_UP, SoundCategory.HOSTILE, 0.95f, 0.85f);
        world.playSound(start, Sound.ENTITY_BREEZE_INHALE, SoundCategory.HOSTILE, 1.0f, 0.9f);

        BukkitTask task = new BukkitRunnable() {
            long tick = 0L;

            @Override
            public void run() {
                if (!isValidCaster(silverfish)) {
                    restoreSilverfishState(silverfish, inst);
                    cancel();
                    return;
                }

                Player lockedTarget = Bukkit.getPlayer(lockedTargetId);
                if (lockedTarget != null && lockedTarget.isOnline() && !lockedTarget.isDead() && lockedTarget.getWorld().equals(world)) {
                    mob.setTarget(lockedTarget);
                }

                silverfish.setVelocity(new Vector(0, 0, 0));
                silverfish.setFallDistance(0f);

                // 1초간 부풀리기
                if (tick < SWELL_TICKS) {
                    double progress = (tick + 1.0) / (double) SWELL_TICKS;
                    double eased = easeOutCubic(progress);
                    double scale = lerp(baseScale, maxScale, eased);
                    setEntityScale(silverfish, scale);

                    Location loc = silverfish.getLocation().clone();
                    loc.setYaw(startYaw);
                    loc.setPitch(0f);
                    teleportWithRotation(silverfish, loc);

                    spawnChargeParticles(world, silverfish, progress);

                    if (tick % 4L == 0L) {
                        world.playSound(loc, Sound.ENTITY_BREEZE_INHALE, SoundCategory.HOSTILE, 0.65f, (float) (0.85f + (progress * 0.3f)));
                    }
                    if (tick % 6L == 0L) {
                        world.playSound(loc, Sound.ENTITY_SILVERFISH_STEP, SoundCategory.HOSTILE, 0.45f, 0.6f);
                    }
                }

                // 3초간 회전하며 등/양옆/위쪽으로 난사
                else if (tick < SWELL_TICKS + barrageTicks) {
                    long localTick = tick - SWELL_TICKS;
                    double progress = (localTick + 1.0) / (double) barrageTicks;
                    float yaw = normalizeYaw(startYaw + (float) (progress * 360.0));

                    Location loc = silverfish.getLocation().clone();
                    loc.setYaw(yaw);
                    loc.setPitch(0f);
                    teleportWithRotation(silverfish, loc);
                    setEntityScale(silverfish, maxScale);

                    spawnSpinBodyParticles(world, silverfish);

                    if (localTick == 0L) {
                        world.playSound(loc, Sound.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 1.25f, 0.72f);
                        world.playSound(loc, Sound.ENTITY_ARROW_SHOOT, SoundCategory.HOSTILE, 1.1f, 0.55f);
                    }

                    if (tick % DAMAGE_INTERVAL == 0L) {
                        Vector forward = getForwardDirection(yaw);

                        spawnSpineVolleyDisplays(world, silverfish, forward);
                        damagePlayersInZone(inst, silverfish, forward);

                        world.playSound(loc, Sound.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 0.32f, 1.55f);
                    }
                }

                // 1초간 원래 크기로 복구
                else if (tick < actionTicks) {
                    long localTick = tick - SWELL_TICKS - barrageTicks;
                    double progress = (localTick + 1.0) / (double) RECOVER_TICKS;
                    double eased = easeInOutCubic(progress);
                    double scale = lerp(maxScale, baseScale, eased);
                    setEntityScale(silverfish, scale);

                    Location loc = silverfish.getLocation().clone();
                    teleportWithRotation(silverfish, loc);
                    spawnRecoverParticles(world, silverfish, progress);

                    if (localTick == 0L) {
                        world.playSound(loc, Sound.ENTITY_PUFFER_FISH_BLOW_OUT, SoundCategory.HOSTILE, 1.0f, 0.9f);
                        world.playSound(loc, Sound.ENTITY_BREEZE_INHALE, SoundCategory.HOSTILE, 0.6f, 1.8f);
                    }
                }

                else {
                    // 몸집 원복 끝났으니 방어력도 원복
                    restoreSilverfishState(silverfish, inst);

                    Player p = Bukkit.getPlayer(lockedTargetId);
                    if (p != null && p.isOnline() && !p.isDead() && p.getWorld().equals(world)) {
                        mob.setTarget(p);
                    }

                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
        activeTasks.put(casterId, task.getTaskId());
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 시간 처리형
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Silverfish silverfish) {
            restoreSilverfishState(silverfish, inst);
        }
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Silverfish silverfish) {
            cancelActiveTask(silverfish.getUniqueId());
            restoreSilverfishState(silverfish, inst);
        }
    }

    private void cancelActiveTask(UUID casterId) {
        Integer taskId = activeTasks.remove(casterId);
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
    }

    private void applyDefenseBuff(MonsterInstance inst, Silverfish silverfish) {
        UUID id = silverfish.getUniqueId();
        if (prevDefense.containsKey(id)) return;

        double originalDefense = inst.getStats().getDefense();
        prevDefense.put(id, originalDefense);
        inst.getStats().setDefense(originalDefense * 5.0);
    }

    private void restoreDefense(MonsterInstance inst, Silverfish silverfish) {
        UUID id = silverfish.getUniqueId();
        Double originalDefense = prevDefense.remove(id);
        if (originalDefense != null) {
            inst.getStats().setDefense(originalDefense);
        }
    }

    private void damagePlayersInZone(MonsterInstance inst, Silverfish silverfish, Vector forward) {
        World world = silverfish.getWorld();
        Location center = silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.45, 0);

        for (Entity entity : world.getNearbyEntities(center, attackRadius, attackRadius, attackRadius, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!player.isOnline() || player.isDead()) continue;
            if (!isInSpineZone(center, player, forward)) continue;

            player.setNoDamageTicks(0);
            damagePlayer(inst, player, inst.getStats().getAttack() * DAMAGE_PER_HIT_MULTIPLIER);
            player.setNoDamageTicks(0);
        }
    }

    private boolean isInSpineZone(Location center, Player player, Vector forward) {
        Location playerCenter = player.getLocation().clone().add(0, player.getHeight() * 0.5, 0);
        Vector rel = playerCenter.toVector().subtract(center.toVector());
        double dist = rel.length();
        if (dist <= 0.0001 || dist > attackRadius) return false;

        Vector dir = rel.clone().normalize();

        // 아래쪽 제외 + 정면 제외
        if (dir.getY() < -0.15) return false;
        return forward.dot(dir) <= 0.15;
    }

    private void spawnChargeParticles(World world, Silverfish silverfish, double progress) {
        BoundingBox box = silverfish.getBoundingBox();
        double countMul = 1.0 + (progress * 0.8);

        for (int i = 0; i < (int) (12 * countMul); i++) {
            Location p = randomPointInBox(world, box, 0.08);
            world.spawnParticle(Particle.ANGRY_VILLAGER, p, 1, 0.02, 0.02, 0.02, 0.0);
        }

        world.spawnParticle(Particle.CLOUD, silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.45, 0), 3, 0.18, 0.12, 0.18, 0.005);
        world.spawnParticle(Particle.POOF, silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.55, 0), 2, 0.15, 0.10, 0.15, 0.005);
    }

    private void spawnSpinBodyParticles(World world, Silverfish silverfish) {
        BoundingBox box = silverfish.getBoundingBox();
        for (int i = 0; i < 8; i++) {
            Location p = randomPointInBox(world, box, 0.03);
            world.spawnParticle(Particle.ANGRY_VILLAGER, p, 1, 0.0, 0.0, 0.0, 0.0);
        }

        world.spawnParticle(Particle.POOF, silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.55, 0), 1, 0.08, 0.08, 0.08, 0.0);
    }

    private void spawnSpineVolleyDisplays(World world, Silverfish silverfish, Vector forward) {
        Location center = silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.50, 0);

        for (int i = 0; i < RODS_PER_WAVE; i++) {
            Vector dir = randomSpineDirection(forward);
            Location start = center.clone().add(dir.clone().multiply(ROD_START_OFFSET));
            spawnSingleRodDisplay(world, start, dir);
        }
    }

    private void spawnSingleRodDisplay(World world, Location start, Vector dir) {
        final Vector moveDir = dir.clone().normalize();
        final Location spawnLoc = start.clone();

        ItemDisplay rod = world.spawn(spawnLoc, ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.BREEZE_ROD));
            display.setBillboard(Display.Billboard.FIXED);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);
            display.setShadowRadius(0f);
            display.setViewRange(24f);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setDisplayWidth(0.65f);
            display.setDisplayHeight(0.65f);
            display.setTransformation(createRodTransformation(moveDir));
        });

        new BukkitRunnable() {
            int lived = 0;
            final Location loc = spawnLoc.clone();

            @Override
            public void run() {
                if (!rod.isValid()) {
                    cancel();
                    return;
                }

                loc.add(moveDir.clone().multiply(ROD_SPEED_PER_TICK));
                rod.teleport(loc);

                if (ThreadLocalRandom.current().nextDouble() < 0.38) {
                    world.spawnParticle(Particle.POOF, loc, 1, 0.02, 0.02, 0.02, 0.0);
                }

                lived++;
                if (lived >= ROD_LIFE_TICKS) {
                    rod.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Transformation createRodTransformation(Vector dir) {
        Vector3f direction = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (direction.lengthSquared() < 1.0e-6f) {
            direction.set(0f, 0f, 1f);
        }
        direction.normalize();

        Quaternionf alignToDirection = new Quaternionf().rotateTo(new Vector3f(0f, 1f, 0f), direction);

        return new Transformation(
                new Vector3f(0f, 0f, 0f),
                alignToDirection,
                new Vector3f(ROD_VISUAL_SCALE, ROD_VISUAL_SCALE, ROD_VISUAL_SCALE),
                new Quaternionf()
        );
    }

    private void spawnRecoverParticles(World world, Silverfish silverfish, double progress) {
        Location center = silverfish.getLocation().clone().add(0, silverfish.getHeight() * 0.45, 0);
        double spread = 0.16 - (progress * 0.06);

        world.spawnParticle(Particle.CLOUD, center, 4, spread, 0.10, spread, 0.004);
        world.spawnParticle(Particle.POOF, center, 2, spread, 0.08, spread, 0.003);
    }

    private Vector randomSpineDirection(Vector forward) {
        for (int i = 0; i < 32; i++) {
            Vector dir = new Vector(
                    ThreadLocalRandom.current().nextDouble(-1.0, 1.0),
                    ThreadLocalRandom.current().nextDouble(-0.05, 1.0),
                    ThreadLocalRandom.current().nextDouble(-1.0, 1.0)
            );

            if (dir.lengthSquared() < 0.0001) continue;
            dir.normalize();

            if (dir.getY() >= -0.10 && forward.dot(dir) <= 0.15) {
                return dir;
            }
        }

        return forward.clone().multiply(-1).add(new Vector(0, 0.35, 0)).normalize();
    }

    private Location randomPointInBox(World world, BoundingBox box, double extraY) {
        double x = ThreadLocalRandom.current().nextDouble(box.getMinX(), box.getMaxX());
        double y = ThreadLocalRandom.current().nextDouble(box.getMinY(), box.getMaxY() + extraY);
        double z = ThreadLocalRandom.current().nextDouble(box.getMinZ(), box.getMaxZ());
        return new Location(world, x, y, z);
    }

    private void rememberState(Silverfish silverfish) {
        UUID id = silverfish.getUniqueId();
        prevAi.put(id, silverfish.hasAI());
        prevYaw.put(id, silverfish.getLocation().getYaw());
        prevPitch.put(id, silverfish.getLocation().getPitch());
        prevScale.put(id, getEntityScale(silverfish));
    }

    private void activateDamageReduction(Silverfish silverfish) {
        if (damageReductionTicks <= 0L || !(plugin instanceof RPG_Server rpg)) {
            return;
        }
        if (rpg.getBossChallengeManager() != null) {
            rpg.getBossChallengeManager().activateBigBugDamageReduction(silverfish.getUniqueId(), damageReductionTicks);
        }
    }

    private void restoreSilverfishState(Silverfish silverfish, MonsterInstance inst) {
        UUID id = silverfish.getUniqueId();

        Boolean oldAi = prevAi.remove(id);
        silverfish.setAI(oldAi == null || oldAi);

        Double oldScale = prevScale.remove(id);
        if (oldScale != null) {
            setEntityScale(silverfish, oldScale);
        }

        Float yaw = prevYaw.remove(id);
        Float pitch = prevPitch.remove(id);
        if (yaw != null && pitch != null && silverfish.isValid() && !silverfish.isDead()) {
            Location loc = silverfish.getLocation().clone();
            loc.setYaw(yaw);
            loc.setPitch(pitch);
            teleportWithRotation(silverfish, loc);
        }

        restoreDefense(inst, silverfish);

        silverfish.setVelocity(new Vector(0, 0, 0));
        silverfish.setFallDistance(0f);
    }

    private boolean isValidCaster(Silverfish silverfish) {
        return silverfish != null && silverfish.isValid() && !silverfish.isDead();
    }

    private void teleportWithRotation(LivingEntity entity, Location loc) {
        entity.setRotation(loc.getYaw(), loc.getPitch());
        entity.teleport(loc);
        entity.setRotation(loc.getYaw(), loc.getPitch());
    }

    private double getEntityScale(LivingEntity entity) {
        AttributeInstance attribute = entity.getAttribute(Attribute.SCALE);
        if (attribute == null) return 1.0;
        return attribute.getBaseValue();
    }

    private void setEntityScale(LivingEntity entity, double scale) {
        AttributeInstance attribute = entity.getAttribute(Attribute.SCALE);
        if (attribute != null) {
            attribute.setBaseValue(scale);
        }
    }

    private Vector getForwardDirection(float yaw) {
        double rad = Math.toRadians(yaw);
        return new Vector(-Math.sin(rad), 0.0, Math.cos(rad)).normalize();
    }

    private float normalizeYaw(float yaw) {
        while (yaw <= -180f) yaw += 360f;
        while (yaw > 180f) yaw -= 360f;
        return yaw;
    }

    private double lerp(double start, double end, double t) {
        return start + ((end - start) * t);
    }

    private double easeOutCubic(double t) {
        return 1.0 - Math.pow(1.0 - t, 3.0);
    }

    private double easeInOutCubic(double t) {
        return t < 0.5
                ? 4.0 * t * t * t
                : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
    }
}
