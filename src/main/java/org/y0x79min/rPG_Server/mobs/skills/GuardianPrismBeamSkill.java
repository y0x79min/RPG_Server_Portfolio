package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class GuardianPrismBeamSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 15L * 20L;  // 15초
    private static final long CAST_TICKS = 5L * 20L;       // 총 캐스팅 5초
    private static final long PREP_TICKS = 1L * 20L;       // 준비 1초
    private static final long FIRE_TICKS = 3L * 20L;       // 발사 3초

    private static final double CAST_RANGE = 10.0;
    private static final double BEAM_RANGE = 10.0;
    private static final double BEAM_RADIUS = 0.5;         // 한 블럭 굵기
    private static final long DAMAGE_INTERVAL_TICKS = 2L;  // 0.1초마다 피해

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<String, Long> lastDamageTick = new HashMap<>();
    private final Map<UUID, Map<Block, BlockData>> replacedBlocks = new HashMap<>();

    public GuardianPrismBeamSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "guardian_prism_beam";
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
        if (!(le instanceof Guardian guardian)) return false;
        if (!guardian.isValid() || guardian.isDead()) return false;

        LivingEntity target = guardian.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(guardian.getWorld())) return false;

        return guardian.getLocation().distanceSquared(player.getLocation()) <= (CAST_RANGE * CAST_RANGE);
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Guardian guardian)) return;
        if (!(guardian instanceof Mob mob)) return;

        LivingEntity t = guardian.getTarget();
        if (!(t instanceof Player player)) return;
        if (!player.isOnline() || player.isDead()) return;

        UUID casterId = guardian.getUniqueId();

        prevAi.put(casterId, mob.hasAI());
        mob.setAI(false);
        guardian.setVelocity(new Vector(0, 0, 0));

        guardian.getWorld().playSound(
                guardian.getLocation(),
                Sound.BLOCK_BEACON_POWER_SELECT,
                SoundCategory.HOSTILE,
                1.0f,
                1.7f
        );

        new BukkitRunnable() {
            long tick = 0;
            Location lockedTargetLoc = null;

            @Override
            public void run() {
                if (!isCasterValid(guardian) || !inst.isCasting()) {
                    restoreAI(guardian);
                    restoreBarrierBlocks(guardian.getUniqueId());
                    cancel();
                    return;
                }

                guardian.setVelocity(new Vector(0, 0, 0));

                // 준비 1초
                if (tick < PREP_TICKS) {
                    LivingEntity currentTarget = guardian.getTarget();
                    if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                        restoreAI(guardian);
                        restoreBarrierBlocks(guardian.getUniqueId());
                        cancel();
                        return;
                    }

                    lookAtImmediately(guardian, p.getLocation().clone().add(0, 1.0, 0));
                    spawnPrepParticles(guardian);

                    if (tick % 5L == 0L) {
                        guardian.getWorld().playSound(
                                guardian.getEyeLocation(),
                                Sound.BLOCK_CONDUIT_AMBIENT_SHORT,
                                SoundCategory.HOSTILE,
                                0.8f,
                                1.4f
                        );
                    }
                }

                // 발사 시작 시 타깃 위치 고정
                if (tick == PREP_TICKS) {
                    LivingEntity currentTarget = guardian.getTarget();
                    if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                        restoreAI(guardian);
                        restoreBarrierBlocks(guardian.getUniqueId());
                        cancel();
                        return;
                    }

                    lockedTargetLoc = p.getLocation().clone().add(0, 1.0, 0);

                    lookAtImmediately(guardian, lockedTargetLoc);

                    guardian.getWorld().playSound(
                            guardian.getEyeLocation(),
                            Sound.ENTITY_GUARDIAN_ATTACK,
                            SoundCategory.HOSTILE,
                            1.4f,
                            0.9f
                    );
                }

                // 3초간 발사
                if (tick >= PREP_TICKS && tick < PREP_TICKS + FIRE_TICKS) {
                    if (lockedTargetLoc == null) {
                        restoreAI(guardian);
                        restoreBarrierBlocks(guardian.getUniqueId());
                        cancel();
                        return;
                    }

                    guardian.setVelocity(new Vector(0, 0, 0));
                    lookAtImmediately(guardian, lockedTargetLoc);
                    fireLockedBeam(inst, guardian, lockedTargetLoc, tick);

                    if (tick % 4L == 0L) {
                        guardian.getWorld().playSound(
                                guardian.getEyeLocation(),
                                Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE,
                                SoundCategory.HOSTILE,
                                0.9f,
                                1.2f
                        );
                    }
                }

                // 발사 끝나면 AI 복구
                if (tick == PREP_TICKS + FIRE_TICKS) {
                    restoreAI(guardian);
                    restoreBarrierBlocks(guardian.getUniqueId());

                    guardian.getWorld().playSound(
                            guardian.getLocation(),
                            Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE,
                            SoundCategory.HOSTILE,
                            0.8f,
                            1.4f
                    );
                }

                // 남은 캐스팅 잠금 시간 연출
                if (tick > PREP_TICKS + FIRE_TICKS && tick < CAST_TICKS) {
                    guardian.getWorld().spawnParticle(
                            Particle.END_ROD,
                            guardian.getLocation().clone().add(0, 1.0, 0),
                            3,
                            0.2, 0.3, 0.2,
                            0.01
                    );
                }

                if (tick >= CAST_TICKS) {
                    restoreAI(guardian);
                    restoreBarrierBlocks(guardian.getUniqueId());
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 동작은 onCastStart에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Guardian guardian) {
            restoreAI(guardian);
            restoreBarrierBlocks(guardian.getUniqueId());

            lastDamageTick.entrySet().removeIf(e -> e.getKey().startsWith(guardian.getUniqueId().toString()));
        }
    }

    private void fireLockedBeam(MonsterInstance inst, Guardian guardian, Location lockedTargetLoc, long tick) {
        World world = guardian.getWorld();
        Location start = guardian.getEyeLocation();
        Vector dir = lockedTargetLoc.toVector().subtract(start.toVector()).normalize();

        replaceCrossedBlocksWithBarrier(guardian.getUniqueId(), start, dir);

        spawnGuardianCoreParticles(guardian);

        for (double d = 0.0; d <= BEAM_RANGE; d += 0.25) {
            Location point = start.clone().add(dir.clone().multiply(d));

            // 버블 광선
            world.spawnParticle(Particle.BUBBLE, point, 6, 0.18, 0.18, 0.18, 0.01);
            world.spawnParticle(Particle.BUBBLE_POP, point, 1, 0.1, 0.1, 0.1, 0.0);
            world.spawnParticle(Particle.SPLASH, point, 1, 0.12, 0.12, 0.12, 0.0);

            // 굵기 보강
            Vector side = getPerpendicular(dir).multiply(BEAM_RADIUS * 0.65);
            world.spawnParticle(Particle.BUBBLE, point.clone().add(side), 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.BUBBLE, point.clone().subtract(side), 1, 0, 0, 0, 0);
        }

        damagePlayersOnBeam(inst, guardian, start, dir);

        if (tick % 5L == 0L) {
            world.spawnParticle(
                    Particle.GLOW,
                    guardian.getEyeLocation(),
                    8,
                    0.15, 0.15, 0.15,
                    0.02
            );
        }
    }

    private void damagePlayersOnBeam(MonsterInstance inst, Guardian guardian, Location start, Vector dir) {
        World world = guardian.getWorld();

        BoundingBox beamBox = BoundingBox.of(
                start.clone().add(dir.clone().multiply(BEAM_RANGE / 2.0)),
                BEAM_RANGE / 2.0 + 1.0,
                2.0,
                BEAM_RANGE / 2.0 + 1.0
        );

        Collection<Entity> nearby = world.getNearbyEntities(beamBox, e -> e instanceof Player);
        for (Entity entity : nearby) {
            Player p = (Player) entity;
            if (!p.isOnline() || p.isDead()) continue;

            double dist = distancePointToSegment(
                    p.getLocation().clone().add(0, 1.0, 0).toVector(),
                    start.toVector(),
                    start.toVector().add(dir.clone().multiply(BEAM_RANGE))
            );

            if (dist <= BEAM_RADIUS + 0.35) {
                applyBeamDamage(inst, guardian, p);
                spawnHitEffect(p.getLocation().clone().add(0, 1.0, 0));
            }
        }
    }

    private void applyBeamDamage(MonsterInstance inst, Guardian guardian, Player player) {
        long now = guardian.getWorld().getGameTime();
        String key = guardian.getUniqueId() + ":" + player.getUniqueId();

        Long last = lastDamageTick.get(key);
        if (last != null && now - last < DAMAGE_INTERVAL_TICKS) {
            return;
        }

        double dmg = inst.getStats().getAttack() / 5.0; // 0.1초당 공격력 1/5
        damagePlayer(inst, player, dmg);

        lastDamageTick.put(key, now);
    }

    private void spawnPrepParticles(Guardian guardian) {
        World world = guardian.getWorld();
        Location eye = guardian.getEyeLocation();

        for (int i = 0; i < 14; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 1.0 + random.nextDouble() * 1.0;
            double height = -0.2 + random.nextDouble() * 1.4;

            Location start = guardian.getLocation().clone().add(
                    Math.cos(angle) * radius,
                    height,
                    Math.sin(angle) * radius
            );

            Vector toEye = eye.toVector().subtract(start.toVector()).multiply(0.18);

            world.spawnParticle(
                    Particle.DUST,
                    start,
                    0,
                    toEye.getX(),
                    toEye.getY(),
                    toEye.getZ(),
                    1.0,
                    new Particle.DustOptions(Color.fromRGB(80, 180, 255), 1.4f)
            );
            world.spawnParticle(Particle.GLOW, start, 1, 0.02, 0.02, 0.02, 0.0);
        }

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                eye,
                3,
                0.08, 0.08, 0.08,
                0.01
        );
    }

    private void spawnGuardianCoreParticles(Guardian guardian) {
        World world = guardian.getWorld();
        Location loc = guardian.getLocation().clone().add(0, 0.7, 0);

        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, loc, 10, 0.35, 0.45, 0.35, 0.05);
        world.spawnParticle(Particle.GLOW_SQUID_INK, loc.clone().add(0, 0.3, 0), 6, 0.2, 0.2, 0.2, 0.01);
        world.spawnParticle(Particle.FALLING_WATER, loc, 6, 0.3, 0.3, 0.3, 0.02);
    }

    private void replaceCrossedBlocksWithBarrier(UUID casterId, Location start, Vector dir) {
        Map<Block, BlockData> changed = replacedBlocks.computeIfAbsent(casterId, k -> new HashMap<>());

        for (double d = 0.0; d <= BEAM_RANGE; d += 0.25) {
            Location point = start.clone().add(dir.clone().multiply(d));

            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        Location check = point.clone().add(ox * 0.45, oy * 0.45, oz * 0.45);
                        Block block = check.getBlock();

                        if (changed.containsKey(block)) continue;
                        if (!shouldTemporarilyReplace(block)) continue;

                        changed.put(block, block.getBlockData().clone());
                        block.setType(Material.BARRIER, false);
                    }
                }
            }
        }
    }

    private boolean shouldTemporarilyReplace(Block block) {
        Material type = block.getType();

        if (type.isAir()) return false;
        if (type == Material.BARRIER) return false;
        if (type == Material.BEDROCK) return false;
        if (type == Material.END_PORTAL_FRAME) return false;
        if (type == Material.COMMAND_BLOCK || type == Material.CHAIN_COMMAND_BLOCK || type == Material.REPEATING_COMMAND_BLOCK) return false;
        if (type == Material.CHEST || type == Material.TRAPPED_CHEST || type == Material.BARREL || type == Material.SHULKER_BOX) return false;
        if (type.name().contains("DOOR")) return false;
        if (type.name().contains("TRAPDOOR")) return false;
        if (type.name().contains("BUTTON")) return false;
        if (type.name().contains("PRESSURE_PLATE")) return false;
        if (type.name().contains("BANNER")) return false;
        if (type.name().contains("SIGN")) return false;

        return block.getType().isSolid();
    }

    private void restoreBarrierBlocks(UUID casterId) {
        Map<Block, BlockData> changed = replacedBlocks.remove(casterId);
        if (changed == null) return;

        for (Map.Entry<Block, BlockData> entry : changed.entrySet()) {
            Block block = entry.getKey();
            if (block == null) continue;
            block.setBlockData(entry.getValue(), false);
        }
    }

    private void spawnHitEffect(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        world.spawnParticle(Particle.SPLASH, loc, 8, 0.15, 0.15, 0.15, 0.02);
        world.spawnParticle(Particle.BUBBLE_POP, loc, 6, 0.18, 0.18, 0.18, 0.01);
        world.playSound(loc, Sound.ENTITY_PLAYER_HURT_DROWN, SoundCategory.PLAYERS, 0.5f, 1.4f);
    }

    private Vector getPerpendicular(Vector dir) {
        Vector up = new Vector(0, 1, 0);
        Vector side = dir.clone().crossProduct(up);
        if (side.lengthSquared() < 0.0001) {
            side = new Vector(1, 0, 0);
        }
        return side.normalize();
    }

    private double distancePointToSegment(Vector point, Vector segStart, Vector segEnd) {
        Vector ab = segEnd.clone().subtract(segStart);
        Vector ap = point.clone().subtract(segStart);

        double abLenSq = ab.lengthSquared();
        if (abLenSq <= 0.000001) return point.distance(segStart);

        double t = ap.dot(ab) / abLenSq;
        t = Math.max(0.0, Math.min(1.0, t));

        Vector closest = segStart.clone().add(ab.multiply(t));
        return point.distance(closest);
    }

    private void lookAtImmediately(Guardian guardian, Location targetLoc) {
        Location current = guardian.getLocation();
        Vector dir = targetLoc.toVector().subtract(guardian.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        current.setYaw(yaw);
        current.setPitch(pitch);
        guardian.teleport(current);
    }

    private boolean isCasterValid(Guardian guardian) {
        return guardian != null && guardian.isValid() && !guardian.isDead();
    }

    private void restoreAI(Guardian guardian) {
        if (!(guardian instanceof Mob mob)) return;

        Boolean old = prevAi.remove(guardian.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }
}
