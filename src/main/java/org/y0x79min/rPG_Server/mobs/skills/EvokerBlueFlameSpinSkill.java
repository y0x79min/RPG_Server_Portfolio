package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class EvokerBlueFlameSpinSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L; // 10초
    private static final long CAST_TICKS = 3L * 20L;      // 3초

    private static final long PREP_TICKS = 20L;           // 1초 준비
    private static final long SPREAD_TICKS = 20L;         // 1초 살포

    private static final double TRIGGER_RANGE = 10.0;
    private static final double FLAME_RANGE = 5.0;
    private static final double HIT_RADIUS = 0.9;
    private static final long DAMAGE_INTERVAL_TICKS = 2L; // 0.1초

    // 준비 1초 동안만 정확히 한 바퀴
    private static final float PREP_ROTATE_PER_TICK = 18.0f; // 20틱 * 18도 = 360도

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Long> lastDamageTick = new HashMap<>();

    public EvokerBlueFlameSpinSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "evoker_blue_flame_spin";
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
        if (!(le instanceof Evoker evoker)) return false;
        if (evoker.isDead() || !evoker.isValid()) return false;

        LivingEntity target = evoker.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!isValidTargetPlayer(evoker, player)) return false;

        for (Player p : evoker.getWorld().getPlayers()) {
            if (!isValidTargetPlayer(evoker, p)) continue;
            if (p.getLocation().distanceSquared(evoker.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Evoker evoker)) return;
        if (evoker.isDead() || !evoker.isValid()) return;

        lockCaster(evoker);

        World world = evoker.getWorld();

        world.playSound(
                evoker.getLocation(),
                Sound.ENTITY_EVOKER_PREPARE_ATTACK,
                SoundCategory.HOSTILE,
                1.0f,
                0.9f
        );
        world.playSound(
                evoker.getLocation(),
                Sound.BLOCK_SOUL_SAND_BREAK,
                SoundCategory.HOSTILE,
                0.8f,
                0.7f
        );

        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (!isCasterValid(evoker) || !inst.isCasting()) {
                    restoreCaster(evoker);
                    cancel();
                    return;
                }

                evoker.setVelocity(new Vector(0, 0, 0));

                LivingEntity currentTarget = evoker.getTarget();
                if (currentTarget instanceof Player p && isValidTargetPlayer(evoker, p)) {
                    faceTargetFlat(evoker, p.getLocation().clone().add(0, 1.0, 0));
                }

                // 준비 1초: 몸 주변 파란 불 + 한 바퀴 회전
                if (tick < PREP_TICKS) {
                    rotateBy(evoker, PREP_ROTATE_PER_TICK);
                    spawnBodyPrepEffect(evoker, tick);

                    if (tick % 6L == 0L) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.BLOCK_CAMPFIRE_CRACKLE,
                                SoundCategory.HOSTILE,
                                0.45f,
                                0.55f
                        );
                    }
                }
                // 다음 1초: 회전 없이 범위 살포 + 도트딜
                else if (tick < PREP_TICKS + SPREAD_TICKS) {
                    if (tick == PREP_TICKS) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.ENTITY_BLAZE_SHOOT,
                                SoundCategory.HOSTILE,
                                1.0f,
                                0.6f
                        );
                        world.playSound(
                                evoker.getLocation(),
                                Sound.ITEM_FIRECHARGE_USE,
                                SoundCategory.HOSTILE,
                                0.8f,
                                0.7f
                        );
                    }

                    spawnSpreadEffect(evoker, tick - PREP_TICKS);
                    applyFlameDamage(inst, evoker);
                }
                // 마지막 1초: 여운
                else {
                    spawnEndEffect(evoker);

                    if (tick % 10L == 0L) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.BLOCK_SOUL_SOIL_STEP,
                                SoundCategory.HOSTILE,
                                0.5f,
                                0.8f
                        );
                    }
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreCaster(evoker);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 동작은 onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Evoker evoker) {
            restoreCaster(evoker);
        }
    }

    private void spawnBodyPrepEffect(Evoker evoker, long tick) {
        World world = evoker.getWorld();
        Location center = evoker.getLocation().clone().add(0, 1.0, 0);

        Particle.DustOptions blueMain = new Particle.DustOptions(Color.fromRGB(70, 170, 255), 1.5f);
        Particle.DustOptions blueSub = new Particle.DustOptions(Color.fromRGB(120, 220, 255), 1.0f);

        for (int i = 0; i < 12; i++) {
            double angle = (tick * 0.22) + (Math.PI * 2 * i / 12.0);
            double radius = 0.85;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.15 + 0.25 * Math.sin((tick + i) * 0.35);

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, blueMain);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, p, 1, 0.02, 0.02, 0.02, 0.001);
        }

        world.spawnParticle(Particle.DUST, center, 3, 0.18, 0.3, 0.18, 0.0, blueSub);
        world.spawnParticle(Particle.SOUL, center, 2, 0.15, 0.25, 0.15, 0.01);
    }

    private void spawnSpreadEffect(Evoker evoker, long spreadTick) {
        World world = evoker.getWorld();
        Location center = evoker.getLocation().clone().add(0, 0.15, 0);

        Particle.DustOptions blueMain = new Particle.DustOptions(Color.fromRGB(60, 160, 255), 1.6f);
        Particle.DustOptions blueSub = new Particle.DustOptions(Color.fromRGB(140, 240, 255), 1.0f);

        double radius = Math.min(FLAME_RANGE, 1.0 + spreadTick * 0.20);

        for (int i = 0; i < 24; i++) {
            double angle = (Math.PI * 2 * i / 24.0) + (spreadTick * 0.18);
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;

            Location p = center.clone().add(x, 0, z);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, p, 2, 0.08, 0.06, 0.08, 0.005);
            world.spawnParticle(Particle.DUST, p, 1, 0.03, 0.03, 0.03, 0.0, blueMain);
            world.spawnParticle(Particle.DUST, p, 1, 0.02, 0.02, 0.02, 0.0, blueSub);
        }

        world.spawnParticle(Particle.SOUL, center.clone().add(0, 0.4, 0), 5, radius * 0.12, 0.2, radius * 0.12, 0.01);
    }

    private void spawnEndEffect(Evoker evoker) {
        World world = evoker.getWorld();
        Location center = evoker.getLocation().clone().add(0, 0.9, 0);

        world.spawnParticle(Particle.SOUL, center, 4, 0.35, 0.3, 0.35, 0.01);
        world.spawnParticle(
                Particle.DUST,
                center,
                4,
                0.25, 0.25, 0.25,
                0.0,
                new Particle.DustOptions(Color.fromRGB(80, 170, 255), 1.0f)
        );
    }

    private void applyFlameDamage(MonsterInstance inst, Evoker evoker) {
        long now = evoker.getWorld().getGameTime();
        double dmg = inst.getStats().getAttack() * 0.2;

        for (Player p : evoker.getWorld().getPlayers()) {
            if (!isValidTargetPlayer(evoker, p)) continue;
            if (p.getLocation().distanceSquared(evoker.getLocation()) > FLAME_RANGE * FLAME_RANGE) continue;

            UUID key = makePairKey(evoker.getUniqueId(), p.getUniqueId());
            Long last = lastDamageTick.get(key);
            if (last != null && now - last < DAMAGE_INTERVAL_TICKS) continue;

            Location playerMid = p.getLocation().clone().add(0, 0.9, 0);
            Location center = evoker.getLocation().clone().add(0, 0.6, 0);
            if (playerMid.distanceSquared(center) <= (FLAME_RANGE + HIT_RADIUS) * (FLAME_RANGE + HIT_RADIUS)) {
                damagePlayer(inst, p, dmg);
                lastDamageTick.put(key, now);

                evoker.getWorld().spawnParticle(
                        Particle.SOUL_FIRE_FLAME,
                        p.getLocation().clone().add(0, 1.0, 0),
                        5,
                        0.2, 0.3, 0.2,
                        0.01
                );
            }
        }
    }

    private UUID makePairKey(UUID caster, UUID target) {
        return new UUID(
                caster.getMostSignificantBits() ^ target.getMostSignificantBits(),
                caster.getLeastSignificantBits() ^ target.getLeastSignificantBits()
        );
    }

    private void rotateBy(Evoker evoker, float yawPerTick) {
        Location loc = evoker.getLocation();
        loc.setYaw(loc.getYaw() + yawPerTick);
        evoker.teleport(loc);
    }

    private void faceTargetFlat(LivingEntity caster, Location target) {
        Location loc = caster.getLocation();
        Vector dir = target.toVector().subtract(loc.toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.0001) return;

        loc.setYaw((float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ())));
        caster.teleport(loc);
    }

    private boolean isValidTargetPlayer(Evoker evoker, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(evoker.getWorld());
    }

    private void lockCaster(Evoker evoker) {
        if (evoker instanceof Mob mob) {
            prevAi.put(evoker.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        evoker.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(Evoker evoker) {
        if (!(evoker instanceof Mob mob)) return;

        Boolean old = prevAi.remove(evoker.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }

    private boolean isCasterValid(Evoker evoker) {
        return evoker != null && evoker.isValid() && !evoker.isDead();
    }
}
