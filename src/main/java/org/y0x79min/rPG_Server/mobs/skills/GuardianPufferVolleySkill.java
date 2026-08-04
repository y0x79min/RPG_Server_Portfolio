package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class GuardianPufferVolleySkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 10L * 20L;   // 10초
    private static final long CAST_TICKS = 2L * 20L;        // 총 캐스팅 2초
    private static final long PREP_TICKS = 10L;             // 0.5초
    private static final long FISH_START_DELAY = 4L;        // 0.2초 후 이동
    private static final long FISH_LIFETIME_TICKS = 5L * 20L;

    private static final double CAST_RANGE = 10.0;
    private static final double EXPLOSION_RADIUS = 1.5;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public GuardianPufferVolleySkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "guardian_puffer_volley";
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

        List<Player> targets = getNearbyDamagers(inst, guardian, CAST_RANGE);
        return !targets.isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Guardian guardian)) return;
        if (!(guardian instanceof Mob mob)) return;

        List<Player> targets = getNearbyDamagers(inst, guardian, CAST_RANGE);
        if (targets.isEmpty()) return;

        prevAi.put(guardian.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        guardian.setVelocity(new Vector(0, 0, 0));

        guardian.getWorld().playSound(
                guardian.getLocation(),
                Sound.ENTITY_ELDER_GUARDIAN_CURSE,
                SoundCategory.HOSTILE,
                0.9f,
                1.5f
        );

        new BukkitRunnable() {
            long tick = 0;
            boolean summoned = false;

            @Override
            public void run() {
                if (!isCasterValid(guardian) || !inst.isCasting()) {
                    restoreAI(guardian);
                    cancel();
                    return;
                }

                guardian.setVelocity(new Vector(0, 0, 0));

                if (tick < PREP_TICKS) {
                    spawnPrepParticles(guardian);

                    if (tick % 5L == 0L) {
                        guardian.getWorld().playSound(
                                guardian.getLocation(),
                                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                                SoundCategory.HOSTILE,
                                0.8f,
                                1.35f
                        );
                    }
                }

                if (!summoned && tick >= PREP_TICKS) {
                    summoned = true;

                    List<Player> freshTargets = getNearbyDamagers(inst, guardian, CAST_RANGE);
                    if (!freshTargets.isEmpty()) {
                        spawnPuffers(inst, guardian, freshTargets);
                    }

                    guardian.getWorld().playSound(
                            guardian.getLocation(),
                            Sound.ENTITY_PUFFER_FISH_BLOW_UP,
                            SoundCategory.HOSTILE,
                            1.1f,
                            1.1f
                    );

                    restoreAI(guardian);
                }

                if (tick >= CAST_TICKS) {
                    restoreAI(guardian);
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
        }
    }

    private List<Player> getNearbyDamagers(MonsterInstance inst, Guardian guardian, double range) {
        List<Player> result = new ArrayList<>();

        for (UUID uuid : inst.getDamageByPlayer().keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline() || p.isDead()) continue;
            if (!p.getWorld().equals(guardian.getWorld())) continue;
            if (guardian.getLocation().distanceSquared(p.getLocation()) > range * range) continue;

            result.add(p);
        }

        return result;
    }

    private void spawnPuffers(MonsterInstance inst, Guardian guardian, List<Player> targets) {
        World world = guardian.getWorld();

        for (Player target : targets) {
            for (int i = 0; i < 2; i++) {
                Location spawnLoc = randomSpawnAroundGuardian(guardian);

                PufferFish fish = world.spawn(spawnLoc, PufferFish.class, spawned -> {
                    FieldBossSummonUtil.mark(plugin, spawned);
                    spawned.setSilent(false);
                    spawned.setCollidable(false);
                    spawned.setRemoveWhenFarAway(true);
                    spawned.setVelocity(new Vector(0, 0, 0));

                    if (spawned.getAttribute(Attribute.MAX_HEALTH) != null) {
                        spawned.getAttribute(Attribute.MAX_HEALTH).setBaseValue(1.0);
                    }
                    spawned.setHealth(1.0);
                });

                world.spawnParticle(Particle.BUBBLE_COLUMN_UP, spawnLoc, 10, 0.18, 0.18, 0.18, 0.04);
                world.spawnParticle(Particle.SPLASH, spawnLoc, 6, 0.16, 0.16, 0.16, 0.02);

                startPufferBehavior(inst, guardian, fish, target);
            }
        }
    }

    private void startPufferBehavior(MonsterInstance inst, Guardian guardian, PufferFish fish, Player target) {
        new BukkitRunnable() {
            long tick = 0;
            boolean armed = false;

            @Override
            public void run() {
                if (!fish.isValid() || fish.isDead()) {
                    cancel();
                    return;
                }

                if (!guardian.isValid() || guardian.isDead()) {
                    fish.remove();
                    cancel();
                    return;
                }

                if (tick >= FISH_LIFETIME_TICKS) {
                    fish.remove();
                    cancel();
                    return;
                }

                if (tick < FISH_START_DELAY) {
                    fish.setVelocity(new Vector(0, 0, 0));
                    fish.getWorld().spawnParticle(
                            Particle.BUBBLE,
                            fish.getLocation().clone().add(0, 0.15, 0),
                            3,
                            0.08, 0.08, 0.08,
                            0.01
                    );
                } else {
                    if (target.isOnline() && !target.isDead() && target.getWorld().equals(fish.getWorld())) {
                        double dist = fish.getLocation().distance(target.getLocation());

                        if (dist <= 1.0) {
                            fish.setVelocity(new Vector(0, 0, 0));

                            if (!armed) {
                                armed = true;

                                fish.getWorld().playSound(
                                        fish.getLocation(),
                                        Sound.ENTITY_CREEPER_PRIMED,
                                        SoundCategory.HOSTILE,
                                        0.8f,
                                        1.7f
                                );

                                fish.getWorld().spawnParticle(
                                        Particle.SMOKE,
                                        fish.getLocation().clone().add(0, 0.2, 0),
                                        10,
                                        0.18, 0.18, 0.18,
                                        0.01
                                );

                                new BukkitRunnable() {
                                    @Override
                                    public void run() {
                                        if (!fish.isValid() || fish.isDead()) return;
                                        explodePuffer(inst, guardian, fish);
                                    }
                                }.runTaskLater(plugin, 10L); // 0.3초 뒤 폭발

                                cancel();
                                return;
                            }
                        } else {
                            Vector dir = target.getLocation().clone().add(0, 0.4, 0)
                                    .toVector()
                                    .subtract(fish.getLocation().toVector())
                                    .normalize();

                            double speed = 0.22;
                            fish.setVelocity(dir.multiply(speed));

                            fish.getWorld().spawnParticle(
                                    Particle.BUBBLE,
                                    fish.getLocation().clone().add(0, 0.15, 0),
                                    3,
                                    0.08, 0.08, 0.08,
                                    0.01
                            );
                        }
                    } else {
                        // 타깃 없으면 근처로 둥둥
                        fish.setVelocity(new Vector(0, 0.02, 0));
                    }
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void explodePuffer(MonsterInstance inst, Guardian guardian, PufferFish fish) {
        if (!fish.isValid()) return;

        World world = fish.getWorld();
        Location center = fish.getLocation().clone().add(0, 0.2, 0);

        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.CLOUD, center, 18, 0.25, 0.25, 0.25, 0.05);
        world.spawnParticle(Particle.SPLASH, center, 18, 0.35, 0.35, 0.35, 0.05);
        world.spawnParticle(Particle.BUBBLE_POP, center, 20, 0.35, 0.35, 0.35, 0.03);

        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.9f, 1.4f);

        Collection<Entity> nearby = world.getNearbyEntities(center, EXPLOSION_RADIUS, EXPLOSION_RADIUS, EXPLOSION_RADIUS,
                e -> e instanceof Player);

        for (Entity entity : nearby) {
            Player p = (Player) entity;
            if (!p.isOnline() || p.isDead()) continue;

            double dist = p.getLocation().distance(center);
            if (dist > EXPLOSION_RADIUS) continue;

            double ratio = 1.0 - (dist / EXPLOSION_RADIUS); // 가까울수록 큼
            ratio = Math.max(0.0, Math.min(1.0, ratio));

            double minDmg = inst.getStats().getAttack() * 1.0;
            double maxDmg = inst.getStats().getAttack() * 3.0;
            double damage = minDmg + (maxDmg - minDmg) * ratio;

            damagePlayer(inst, p, damage);

            Vector knock = p.getLocation().toVector().subtract(center.toVector());
            if (knock.lengthSquared() < 0.0001) {
                knock = new Vector(
                        (random.nextDouble() - 0.5) * 0.2,
                        0.2,
                        (random.nextDouble() - 0.5) * 0.2
                );
            }

            knock.normalize().multiply(0.35 + 0.85 * ratio);
            knock.setY(0.18 + 0.28 * ratio);
            p.setVelocity(p.getVelocity().add(knock));
        }

        fish.remove();
    }

    private Location randomSpawnAroundGuardian(Guardian guardian) {
        Location base = guardian.getLocation().clone().add(0, 1.0, 0);

        Vector forward = base.getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        List<Vector> anchors = List.of(
                right.clone(),               // 오른쪽
                right.clone().multiply(-1),  // 왼쪽
                forward.clone().multiply(-1),// 뒤
                new Vector(0, 1, 0)          // 위
        );

        Vector anchor = anchors.get(random.nextInt(anchors.size()));

        double rx = (random.nextDouble() - 0.5) * 0.8;
        double ry = (random.nextDouble() - 0.5) * 0.8;
        double rz = (random.nextDouble() - 0.5) * 0.8;

        return base.clone()
                .add(anchor)
                .add(rx, ry, rz);
    }

    private void spawnPrepParticles(Guardian guardian) {
        World world = guardian.getWorld();
        Location loc = guardian.getLocation().clone().add(0, 0.8, 0);

        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, loc, 8, 0.35, 0.35, 0.35, 0.04);
        world.spawnParticle(Particle.SPLASH, loc, 5, 0.25, 0.25, 0.25, 0.02);
        world.spawnParticle(Particle.GLOW, loc, 3, 0.18, 0.18, 0.18, 0.01);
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
