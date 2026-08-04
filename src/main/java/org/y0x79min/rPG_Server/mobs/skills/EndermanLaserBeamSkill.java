package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class EndermanLaserBeamSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L; // 10초
    private static final long CAST_TICKS = 8L * 20L;      // 총 캐스팅 8초

    private static final long PREP_TICKS = 2L * 20L;      // 준비 2초
    private static final long FIRE_TICKS = 3L * 20L;      // 발사 3초
    private static final long END_DELAY_TICKS = CAST_TICKS - PREP_TICKS - FIRE_TICKS; // 남은 3초

    private static final double CAST_RANGE = 15.0;
    private static final double BEAM_RANGE = 24.0;
    private static final double HIT_RADIUS = 0.9;

    // 틱당 최대 회전량(도)
    private static final float MAX_YAW_CHANGE_PER_TICK = 3f;
    private static final float MAX_PITCH_CHANGE_PER_TICK = 3f;

    // 4틱마다 피해
    private static final long DAMAGE_INTERVAL_TICKS = 8L;

    // 기존: 2틱마다 공격력 / 10
    // 변경: 4틱마다 공격력 / 5
    // 결과적으로 초당 총 피해량은 기존과 같고, 1회 피해량만 2배
    private static final double BEAM_DAMAGE_DIVISOR = 2.5;

    // 진짜 발사 시작 5틱 전 플레이어 위치를 첫 발사 방향으로 저장
    private static final long AIM_LOCK_BEFORE_FIRE_TICKS = 15L;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Long> lastDamageTick = new HashMap<>();
    private final Random random = new Random();

    public EndermanLaserBeamSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "enderman_laser_beam";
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
        if (!(le instanceof Enderman enderman)) return false;
        if (le.isDead() || !le.isValid()) return false;

        LivingEntity target = enderman.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(le.getWorld())) return false;

        return le.getLocation().distanceSquared(player.getLocation()) <= (CAST_RANGE * CAST_RANGE);
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Enderman enderman)) return;
        if (!(enderman instanceof Mob mob)) return;

        LivingEntity target = enderman.getTarget();
        if (!(target instanceof Player player)) return;
        if (!player.isOnline() || player.isDead()) return;

        UUID casterId = enderman.getUniqueId();

        prevAi.put(casterId, mob.hasAI());
        mob.setAI(false);
        enderman.setVelocity(new Vector(0, 0, 0));

        enderman.getWorld().playSound(
                enderman.getLocation(),
                Sound.ENTITY_WARDEN_SONIC_CHARGE,
                SoundCategory.HOSTILE,
                1.0f,
                1.4f
        );

        new BukkitRunnable() {
            long tick = 0;

            // 발사 시작 5틱 전 저장되는 위치.
            // 이 위치는 "발사 첫 틱 방향" 잡는 용도로만 사용.
            Location lockedFireTargetLoc = null;

            @Override
            public void run() {
                if (!isCasterValid(enderman) || !inst.isCasting()) {
                    restoreAI(enderman);
                    cancel();
                    return;
                }

                LivingEntity currentTarget = enderman.getTarget();
                if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                    restoreAI(enderman);
                    cancel();
                    return;
                }

                // 준비동작 2초
                if (tick < PREP_TICKS) {
                    enderman.setVelocity(new Vector(0, 0, 0));

                    // 진짜 발사 시작 5틱 전의 플레이어 위치 저장.
                    // 저장만 하고, 준비 중 시선은 계속 현재 플레이어를 따라감.
                    if (tick == PREP_TICKS - AIM_LOCK_BEFORE_FIRE_TICKS) {
                        lockedFireTargetLoc = p.getLocation().clone().add(0, 1.0, 0);
                    }

                    // 준비 중에는 계속 현재 플레이어를 바라봄
                    lookAtImmediately(enderman, p.getLocation().clone().add(0, 1.0, 0));
                    spawnPrepParticles(enderman);

                    if (tick % 10L == 0L) {
                        enderman.getWorld().playSound(
                                enderman.getLocation(),
                                Sound.BLOCK_BEACON_AMBIENT,
                                SoundCategory.HOSTILE,
                                0.6f,
                                1.8f
                        );
                    }
                }

                // 준비 끝나는 순간 발사 시작
                else if (tick == PREP_TICKS) {
                    // 혹시 5틱 전 저장이 실패했으면 현재 위치로 fallback
                    if (lockedFireTargetLoc == null) {
                        lockedFireTargetLoc = p.getLocation().clone().add(0, 1.0, 0);
                    }

                    // 발사 첫 틱 방향은 5틱 전 플레이어 위치로 즉시 조준
                    lookAtImmediately(enderman, lockedFireTargetLoc);

                    enderman.getWorld().playSound(
                            enderman.getLocation(),
                            Sound.ENTITY_GUARDIAN_ATTACK,
                            SoundCategory.HOSTILE,
                            1.3f,
                            0.8f
                    );
                    // 발사 동안도 이동 막아야 빔이 안정적이라 그대로 AI off 유지
                }

                // 3초간 레이저 발사
                if (tick >= PREP_TICKS && tick < PREP_TICKS + FIRE_TICKS) {
                    enderman.setVelocity(new Vector(0, 0, 0));

                    // 발사 첫 틱은 위에서 lockedFireTargetLoc로 이미 방향 잡음.
                    // 그 다음 틱부터는 현재 목표 플레이어를 따라 제한 회전.
                    if (tick > PREP_TICKS) {
                        updateFacingLimited(enderman, p.getLocation().clone().add(0, 1.0, 0));
                    }

                    fireBeam(inst, enderman, tick);
                }

                // 발사 끝난 뒤 남은 캐스팅 시간
                if (tick >= PREP_TICKS + FIRE_TICKS) {
                    restoreAI(enderman);

                    if (tick % 10L == 0L) {
                        enderman.getWorld().spawnParticle(
                                Particle.PORTAL,
                                enderman.getLocation().clone().add(0, 1.1, 0),
                                14,
                                0.35, 0.45, 0.35,
                                0.05
                        );
                    }
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(enderman);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 동작은 onCastStart에서 시간대로 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Enderman enderman) {
            restoreAI(enderman);
            lastDamageTick.remove(enderman.getUniqueId());
        }
    }

    private void fireBeam(MonsterInstance inst, Enderman caster, long tick) {
        World world = caster.getWorld();
        Location eye = caster.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        Particle.DustOptions purpleMain = new Particle.DustOptions(Color.fromRGB(170, 60, 255), 1.8f);
        Particle.DustOptions purpleSub = new Particle.DustOptions(Color.fromRGB(230, 120, 255), 1.1f);

        LivingEntity fixedHit = null;

        for (double d = 0.0; d <= BEAM_RANGE; d += 0.35) {
            Location point = eye.clone().add(dir.clone().multiply(d));

            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, purpleMain);
            world.spawnParticle(Particle.DUST, point, 1, 0.03, 0.03, 0.03, 0.0, purpleSub);
            world.spawnParticle(Particle.PORTAL, point, 1, 0.02, 0.02, 0.02, 0.0);

            if (d > 0.6) {
                Collection<Entity> nearby = world.getNearbyEntities(
                        point, HIT_RADIUS, HIT_RADIUS, HIT_RADIUS,
                        e -> e instanceof Player && !e.getUniqueId().equals(caster.getUniqueId())
                );

                for (Entity e : nearby) {
                    Player p = (Player) e;
                    if (!p.isOnline() || p.isDead()) continue;

                    fixedHit = p;
                    applyBeamDamage(inst, caster, p);
                    spawnHitEffect(p.getLocation().clone().add(0, 1.0, 0));
                    break;
                }

                if (fixedHit != null) {
                    break;
                }
            }
        }

        if (tick % 4L == 0L) {
            world.playSound(
                    eye,
                    Sound.BLOCK_BEACON_POWER_SELECT,
                    SoundCategory.HOSTILE,
                    0.45f,
                    1.7f
            );
        }
    }

    private void applyBeamDamage(MonsterInstance inst, Enderman caster, Player player) {
        long now = caster.getWorld().getGameTime();
        String key = caster.getUniqueId() + ":" + player.getUniqueId();
        long hashed = key.hashCode();

        Long last = lastDamageTick.get(new UUID(0L, hashed));
        if (last != null && now - last < DAMAGE_INTERVAL_TICKS) {
            return;
        }

        double dmg = inst.getStats().getAttack() / BEAM_DAMAGE_DIVISOR;
        damagePlayer(inst, player, dmg);

        lastDamageTick.put(new UUID(0L, hashed), now);
    }

    private void spawnPrepParticles(Enderman caster) {
        World world = caster.getWorld();
        Location handBase = getHandLocation(caster);

        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 1.0 + random.nextDouble() * 1.2;
            double height = 0.2 + random.nextDouble() * 1.8;

            Location start = caster.getLocation().clone().add(
                    Math.cos(angle) * radius,
                    height,
                    Math.sin(angle) * radius
            );

            Vector toHand = handBase.toVector().subtract(start.toVector()).multiply(0.22);

            world.spawnParticle(
                    Particle.DUST,
                    start,
                    0,
                    toHand.getX(),
                    toHand.getY(),
                    toHand.getZ(),
                    1.0,
                    new Particle.DustOptions(Color.fromRGB(170, 60, 255), 1.4f)
            );

            world.spawnParticle(
                    Particle.PORTAL,
                    start,
                    1,
                    0.03, 0.03, 0.03,
                    0.02
            );
        }

        world.spawnParticle(
                Particle.DUST,
                handBase,
                4,
                0.08, 0.08, 0.08,
                0.0,
                new Particle.DustOptions(Color.fromRGB(220, 120, 255), 1.8f)
        );
    }

    private Location getHandLocation(Enderman caster) {
        Location eye = caster.getEyeLocation();
        Vector forward = eye.getDirection().normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        return eye.clone()
                .add(forward.clone().multiply(0.55))
                .add(right.multiply(0.28))
                .add(0, -0.45, 0);
    }

    private void spawnHitEffect(Location loc) {
        World w = loc.getWorld();
        if (w == null) return;

        w.spawnParticle(
                Particle.DUST,
                loc,
                12,
                0.18, 0.18, 0.18,
                0.0,
                new Particle.DustOptions(Color.fromRGB(255, 120, 255), 1.6f)
        );
        w.spawnParticle(Particle.CRIT, loc, 5, 0.15, 0.15, 0.15, 0.0);
    }

    private void updateFacingLimited(Enderman caster, Location targetLoc) {
        Location current = caster.getLocation();
        Vector dir = targetLoc.toVector().subtract(caster.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float targetPitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        float newYaw = rotateTowards(current.getYaw(), targetYaw, MAX_YAW_CHANGE_PER_TICK);
        float newPitch = rotateTowards(current.getPitch(), targetPitch, MAX_PITCH_CHANGE_PER_TICK);

        current.setYaw(newYaw);
        current.setPitch(newPitch);
        caster.teleport(current);
    }

    private void lookAtImmediately(Enderman caster, Location targetLoc) {
        Location current = caster.getLocation();
        Vector dir = targetLoc.toVector().subtract(caster.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        current.setYaw(yaw);
        current.setPitch(pitch);
        caster.teleport(current);
    }

    private float rotateTowards(float current, float target, float maxChange) {
        float diff = wrapAngle(target - current);
        if (diff > maxChange) diff = maxChange;
        if (diff < -maxChange) diff = -maxChange;
        return current + diff;
    }

    private float wrapAngle(float angle) {
        while (angle <= -180.0f) angle += 360.0f;
        while (angle > 180.0f) angle -= 360.0f;
        return angle;
    }

    private boolean isCasterValid(Enderman caster) {
        return caster != null && caster.isValid() && !caster.isDead();
    }

    private void restoreAI(Enderman enderman) {
        if (!(enderman instanceof Mob mob)) return;

        Boolean old = prevAi.remove(enderman.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }
}