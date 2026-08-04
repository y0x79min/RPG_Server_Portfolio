package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class PolarBearThunderFieldSkill implements MonsterSkill {

    private final Plugin plugin;
    private final long cooldownTicks;
    private final long castTicks;
    private final long auraDurationTicks;
    private final double damageMultiplier;
    private final Set<UUID> allowedTargets;

    private static final long DEFAULT_COOLDOWN_TICKS = 15L * 20L;
    private static final long DEFAULT_CAST_TICKS = 8L * 20L;
    private static final double CAST_RANGE = 10.0;

    // 실제 준비동작은 0.5초만
    private static final long PREPARE_TICKS = 15L;

    private static final double AURA_RADIUS = 3.5;
    private static final double AURA_Y = 1.0;
    private static final double AURA_PATHFIND_SPEED_MULTIPLIER = 1.3;
    private static final long DEFAULT_AURA_DURATION_TICKS = 8L * 20L;
    private static final long AURA_DAMAGE_INTERVAL_TICKS = 20L;

    // 시작 번개 갈래
    private static final int STRIKE_BRANCH_COUNT = 10;
    private static final double STRIKE_BRANCH_RANGE = 10.0;
    private static final double STRIKE_BRANCH_HIT_RADIUS = 0.75; // 유지
    private static final long STRIKE_SLOW_TICKS = 50L; // 유지
    private static final int STRIKE_SLOW_AMPLIFIER = 2; // 유지

    // 데미지 틱마다 나가는 파티클 전용 번개 갈래
    private static final int PULSE_STRIKE_BRANCH_COUNT = 10;
    private static final double PULSE_STRIKE_BRANCH_RANGE = 8.0;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<String, Long> auraLastDamageTick = new HashMap<>();
    private final Set<String> strikeAlreadyHit = new HashSet<>(); // 유지
    private static final Set<UUID> ACTIVE_AURAS = new HashSet<>();

    private static final Particle.DustOptions SOFT_YELLOW =
            new Particle.DustOptions(Color.fromRGB(255, 245, 170), 1.2f);
    private static final Particle.DustOptions PALE_YELLOW =
            new Particle.DustOptions(Color.fromRGB(255, 250, 210), 1.0f);
    private static final Particle.DustOptions BRIGHT_WHITE_YELLOW =
            new Particle.DustOptions(Color.fromRGB(255, 255, 235), 1.0f);

    public PolarBearThunderFieldSkill(Plugin plugin) {
        this(plugin, DEFAULT_COOLDOWN_TICKS, DEFAULT_CAST_TICKS, DEFAULT_AURA_DURATION_TICKS, 1.0, null);
    }

    public PolarBearThunderFieldSkill(Plugin plugin, long cooldownTicks, long auraDurationTicks,
            double damageMultiplier, Collection<UUID> allowedTargets) {
        this(plugin, cooldownTicks, PREPARE_TICKS + auraDurationTicks, auraDurationTicks, damageMultiplier,
                allowedTargets);
    }

    private PolarBearThunderFieldSkill(Plugin plugin, long cooldownTicks, long castTicks, long auraDurationTicks,
            double damageMultiplier, Collection<UUID> allowedTargets) {
        this.plugin = plugin;
        this.cooldownTicks = Math.max(1L, cooldownTicks);
        this.castTicks = Math.max(PREPARE_TICKS, castTicks);
        this.auraDurationTicks = Math.max(1L, auraDurationTicks);
        this.damageMultiplier = Math.max(0.0, damageMultiplier);
        this.allowedTargets = allowedTargets == null ? null : Set.copyOf(allowedTargets);
    }

    public static boolean isAuraActive(UUID entityId) {
        return entityId != null && ACTIVE_AURAS.contains(entityId);
    }

    @Override
    public String getId() {
        return "polar_bear_thunder_field";
    }

    @Override
    public long getCooldownTicks() {
        return cooldownTicks;
    }

    @Override
    public long getCastTicks() {
        return castTicks;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof PolarBear bear)) return false;
        if (bear.isDead() || !bear.isValid()) return false;

        Player player = findNearestTarget(bear);
        if (player == null) return false;
        bear.setTarget(player);

        return bear.getLocation().distanceSquared(player.getLocation()) <= CAST_RANGE * CAST_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof PolarBear bear)) return;
        if (!(bear instanceof Mob mob)) return;

        Player player = findNearestTarget(bear);
        if (player == null) return;
        bear.setTarget(player);

        prevAi.put(bear.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        bear.setVelocity(new Vector(0, 0, 0));
        bear.setStanding(true);

        World world = bear.getWorld();
        world.playSound(bear.getLocation(), Sound.ENTITY_POLAR_BEAR_WARNING, SoundCategory.HOSTILE, 1.35f, 0.9f);

        new BukkitRunnable() {
            long tick = 0;
            boolean released = false;

            @Override
            public void run() {
                if (!isValidCaster(bear)) {
                    restoreBearState(bear);
                    cancel();
                    return;
                }

                Player p = findNearestTarget(bear);
                if (p == null) {
                    restoreBearState(bear);
                    cancel();
                    return;
                }
                bear.setTarget(p);

                if (tick < PREPARE_TICKS) {
                    lookAtImmediately(bear, p.getLocation().clone().add(0, 1.0, 0));
                    bear.setVelocity(new Vector(0, 0, 0));
                    bear.setStanding(true);
                    spawnPrepareEffect(bear);

                    if (tick % 5L == 0L) {
                        world.playSound(
                                bear.getLocation(),
                                Sound.BLOCK_ENCHANTMENT_TABLE_USE,
                                SoundCategory.HOSTILE,
                                0.85f,
                                1.12f
                        );
                    }
                }

                if (!released && tick >= PREPARE_TICKS) {
                    released = true;

                    Location strikeLoc = bear.getLocation().clone();
                    world.strikeLightningEffect(strikeLoc);
                    world.playSound(strikeLoc, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.HOSTILE, 1.2f, 1.0f);
                    world.playSound(strikeLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.HOSTILE, 0.7f, 1.3f);

                    // 시작할 때 번개갈래 파티클만
                    spawnStrikeBranches(bear, strikeLoc.clone().add(0, AURA_Y, 0), STRIKE_BRANCH_COUNT, STRIKE_BRANCH_RANGE);
                    startThunderAura(inst, bear);

                    bear.setStanding(false);
                    restoreAI(bear);

                    cancel();
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 캐스팅 시간은 프레임워크에서 다른 스킬 락 용도
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof PolarBear bear) {
            restoreBearState(bear);
        }
    }

    private void spawnPrepareEffect(PolarBear bear) {
        World world = bear.getWorld();
        Location center = bear.getLocation().clone().add(0, 1.2, 0);

        world.spawnParticle(
                Particle.ITEM,
                center,
                8,
                0.42, 0.55, 0.42,
                0.01,
                new ItemStack(Material.ENCHANTED_BOOK)
        );

        world.spawnParticle(
                Particle.ENCHANT,
                center,
                24,
                0.7, 0.8, 0.7,
                0.35
        );

        world.spawnParticle(
                Particle.DUST,
                center,
                5,
                0.25, 0.35, 0.25,
                0.0,
                SOFT_YELLOW
        );

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                center,
                6,
                0.35, 0.35, 0.35,
                0.01
        );
    }

    private void spawnStrikeBranches(PolarBear bear, Location center, int branchCount, double branchRange) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        World world = bear.getWorld();

        for (int i = 0; i < branchCount; i++) {
            double angle = (Math.PI * 2.0 / branchCount) * i + random.nextDouble(-0.35, 0.35);
            double range = random.nextDouble(Math.max(2.5, branchRange * 0.45), branchRange);

            Vector dir = new Vector(Math.cos(angle), 0, Math.sin(angle));
            Location current = center.clone();

            for (int step = 0; step < 10; step++) {
                double forward = range / 10.0;
                double sideOffset = random.nextDouble(-0.35, 0.35);
                double yOffset = random.nextDouble(-0.08, 0.18);

                Vector side = new Vector(-dir.getZ(), 0, dir.getX()).multiply(sideOffset);
                current.add(dir.clone().multiply(forward)).add(side).add(0, yOffset, 0);

                world.spawnParticle(Particle.ELECTRIC_SPARK, current, 3, 0.04, 0.07, 0.04, 0.0);
                world.spawnParticle(Particle.END_ROD, current, 1, 0.01, 0.02, 0.01, 0.0);
                world.spawnParticle(Particle.DUST, current, 2, 0.03, 0.04, 0.03, 0.0, PALE_YELLOW);

                if (step % 2 == 0) {
                    world.spawnParticle(Particle.DUST, current, 1, 0.02, 0.03, 0.02, 0.0, BRIGHT_WHITE_YELLOW);
                }

                spawnBranchGlitchEffect(world, current, random);
            }
        }
    }

    private void spawnBranchGlitchEffect(World world, Location loc, ThreadLocalRandom random) {
        for (int j = 0; j < 3; j++) {
            Location glitch = loc.clone().add(
                    random.nextDouble(-0.18, 0.18),
                    random.nextDouble(-0.08, 0.12),
                    random.nextDouble(-0.18, 0.18)
            );

            world.spawnParticle(
                    Particle.DUST,
                    glitch,
                    1,
                    0.01, 0.01, 0.01,
                    0.0,
                    SOFT_YELLOW
            );
        }

        if (random.nextDouble() < 0.55) {
            Location flash = loc.clone().add(
                    random.nextDouble(-0.08, 0.08),
                    random.nextDouble(-0.04, 0.08),
                    random.nextDouble(-0.08, 0.08)
            );

            world.spawnParticle(
                    Particle.DUST,
                    flash,
                    1,
                    0.0, 0.0, 0.0,
                    0.0,
                    BRIGHT_WHITE_YELLOW
            );
        }

        if (random.nextDouble() < 0.35) {
            world.spawnParticle(
                    Particle.WAX_ON,
                    loc,
                    1,
                    0.03, 0.03, 0.03,
                    0.0
            );
        }
    }

    private void startThunderAura(MonsterInstance inst, PolarBear bear) {
        ACTIVE_AURAS.add(bear.getUniqueId());

        new BukkitRunnable() {
            long tick = 0;
            double rotation = 0.0;
            final List<Double> orbitSeeds = createOrbitSeeds();

            @Override
            public void run() {
                if (!isValidCaster(bear)) {
                    finishAura(bear);
                    cancel();
                    return;
                }

                Player nearest = findNearestTarget(bear);
                if (nearest != null) {
                    bear.setTarget(nearest);
                    bear.getPathfinder().moveTo(nearest, AURA_PATHFIND_SPEED_MULTIPLIER);
                }

                World world = bear.getWorld();
                Location center = bear.getLocation().clone().add(0, AURA_Y, 0);

                spawnChaoticAura(world, center, rotation, orbitSeeds);

                // 데미지 틱마다 파티클 전용 번개갈래 추가 출력
                if (tick % AURA_DAMAGE_INTERVAL_TICKS == 0L) {
                    spawnPulseStrikeBranchesGlitchOnly(bear, center.clone(), PULSE_STRIKE_BRANCH_COUNT, PULSE_STRIKE_BRANCH_RANGE);

                }

                damagePlayersInAura(inst, bear, center);

                if (tick % 8L == 0L) {
                    world.playSound(
                            bear.getLocation(),
                            Sound.BLOCK_BEACON_POWER_SELECT,
                            SoundCategory.HOSTILE,
                            0.55f,
                            1.75f
                    );
                }

                rotation += 0.26;

                if (tick >= auraDurationTicks - 1) {
                    finishAura(bear);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private List<Double> createOrbitSeeds() {
        List<Double> list = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 16; i++) {
            list.add(random.nextDouble(0, Math.PI * 2.0));
        }
        return list;
    }

    private void spawnChaoticAura(World world, Location center, double rotation, List<Double> orbitSeeds) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        world.spawnParticle(Particle.ELECTRIC_SPARK, center, 10, 0.55, 0.18, 0.55, 0.03);
        world.spawnParticle(Particle.DUST, center, 6, 0.45, 0.16, 0.45, 0.0, SOFT_YELLOW);
        world.spawnParticle(Particle.DUST, center, 3, 0.35, 0.12, 0.35, 0.0, BRIGHT_WHITE_YELLOW);

        for (int i = 0; i < orbitSeeds.size(); i++) {
            double seed = orbitSeeds.get(i);
            double radius = 0.25 + (i % 5) * 0.55 + random.nextDouble(-0.18, 0.22);
            radius = Math.max(0.1, Math.min(AURA_RADIUS, radius));

            double angle = seed + rotation * (0.85 + (i % 3) * 0.18);
            double x = Math.cos(angle) * radius + random.nextDouble(-0.16, 0.16);
            double z = Math.sin(angle) * radius + random.nextDouble(-0.16, 0.16);
            double y = random.nextDouble(-0.1, 0.28);

            Location loc = center.clone().add(x, y, z);

            world.spawnParticle(Particle.ELECTRIC_SPARK, loc, 2, 0.03, 0.05, 0.03, 0.0);
            world.spawnParticle(Particle.DUST, loc, 2, 0.02, 0.03, 0.02, 0.0, PALE_YELLOW);

            if (i % 4 == 0) {
                world.spawnParticle(Particle.END_ROD, loc, 1, 0.01, 0.02, 0.01, 0.0);
            }
        }

        for (int b = 0; b < 3; b++) {
            double angle = rotation + (Math.PI * 2.0 / 3.0) * b + random.nextDouble(-0.5, 0.5);
            drawShortJaggedArc(world, center, angle, random.nextDouble(1.5, 3.0));
        }
    }

    private void drawShortJaggedArc(World world, Location center, double angle, double range) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector dir = new Vector(Math.cos(angle), 0, Math.sin(angle));
        Location current = center.clone();

        for (int i = 0; i < 6; i++) {
            double forward = range / 6.0;
            double sideOffset = random.nextDouble(-0.22, 0.22);
            double yOffset = random.nextDouble(-0.08, 0.12);

            Vector side = new Vector(-dir.getZ(), 0, dir.getX()).multiply(sideOffset);
            current.add(dir.clone().multiply(forward)).add(side).add(0, yOffset, 0);

            world.spawnParticle(Particle.ELECTRIC_SPARK, current, 2, 0.03, 0.05, 0.03, 0.0);
            world.spawnParticle(Particle.DUST, current, 1, 0.02, 0.03, 0.02, 0.0, SOFT_YELLOW);
        }
    }
    private void spawnPulseStrikeBranchesGlitchOnly(PolarBear bear, Location center, int branchCount, double branchRange) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        World world = bear.getWorld();

        for (int i = 0; i < branchCount; i++) {
            double yaw = (Math.PI * 2.0 / branchCount) * i + random.nextDouble(-0.35, 0.35);

            // 옆으로만 안 퍼지게 위쪽 방향도 섞기
            double upward = random.nextDouble(0.45, 0.65);

            Vector dir = new Vector(
                    Math.cos(yaw),
                    upward,
                    Math.sin(yaw)
            ).normalize();

            double range = random.nextDouble(Math.max(2.5, branchRange * 0.45), branchRange);
            Location current = center.clone();

            for (int step = 0; step < 10; step++) {
                double forward = range / 10.0;

                // 살짝 글리치처럼 흔들림
                Vector jitter = new Vector(
                        random.nextDouble(-0.18, 0.18),
                        random.nextDouble(-0.10, 0.14),
                        random.nextDouble(-0.18, 0.18)
                );

                current.add(dir.clone().multiply(forward)).add(jitter);

                // glow 느낌 파티클 한 종류만
                world.spawnParticle(
                        Particle.GLOW,
                        current,
                        2,
                        0.04, 0.04, 0.04,
                        0.0
                );
            }
        }
    }

    private void damagePlayersInAura(MonsterInstance inst, PolarBear bear, Location center) {
        World world = bear.getWorld();

        Collection<Entity> nearby = world.getNearbyEntities(
                center,
                AURA_RADIUS,
                1.5,
                AURA_RADIUS,
                e -> e instanceof Player
        );

        long now = world.getGameTime();

        for (Entity e : nearby) {
            Player p = (Player) e;
            if (!isAllowedTarget(bear, p)) continue;

            double dx = p.getLocation().getX() - center.getX();
            double dz = p.getLocation().getZ() - center.getZ();
            double flatDistSq = dx * dx + dz * dz;
            if (flatDistSq > AURA_RADIUS * AURA_RADIUS) continue;

            String key = bear.getUniqueId() + ":" + p.getUniqueId();
            Long last = auraLastDamageTick.get(key);
            if (last != null && now - last < AURA_DAMAGE_INTERVAL_TICKS) continue;

            double damage = inst.getStats().getAttack() * damageMultiplier;
            damagePlayer(inst, p, damage);

            world.spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    p.getLocation().clone().add(0, 1.0, 0),
                    20,
                    0.2, 0.3, 0.2,
                    0.04
            );
            world.spawnParticle(
                    Particle.DUST,
                    p.getLocation().clone().add(0, 1.0, 0),
                    8,
                    0.12, 0.18, 0.12,
                    0.0,
                    SOFT_YELLOW
            );

            world.playSound(
                    p.getLocation(),
                    Sound.ENTITY_LIGHTNING_BOLT_IMPACT,
                    SoundCategory.HOSTILE,
                    0.5f,
                    1.45f
            );

            auraLastDamageTick.put(key, now);
        }
    }

    private Player findNearestTarget(PolarBear bear) {
        Player nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Player player : bear.getWorld().getPlayers()) {
            if (!isAllowedTarget(bear, player))
                continue;
            double distance = player.getLocation().distanceSquared(bear.getLocation());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = player;
            }
        }
        return nearest;
    }

    private boolean isAllowedTarget(PolarBear bear, Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld().equals(bear.getWorld())
                && (allowedTargets == null || allowedTargets.contains(player.getUniqueId()));
    }

    private void finishAura(PolarBear bear) {
        ACTIVE_AURAS.remove(bear.getUniqueId());
        auraLastDamageTick.keySet().removeIf(key -> key.startsWith(bear.getUniqueId() + ":"));
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        LivingEntity entity = inst.getEntity();
        if (entity instanceof PolarBear bear) {
            finishAura(bear);
            restoreBearState(bear);
        }
    }

    private boolean isValidCaster(PolarBear bear) {
        return bear != null && bear.isValid() && !bear.isDead();
    }

    private void restoreBearState(PolarBear bear) {
        bear.setStanding(false);
        restoreAI(bear);
    }

    private void restoreAI(PolarBear bear) {
        if (!(bear instanceof Mob mob)) return;

        Boolean old = prevAi.remove(bear.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }

    private void lookAtImmediately(PolarBear bear, Location targetLoc) {
        Location current = bear.getLocation();
        Vector dir = targetLoc.toVector().subtract(bear.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        current.setYaw(yaw);
        current.setPitch(pitch);
        bear.teleport(current);
    }
}
