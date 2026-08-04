package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class WitchFrogSummonSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 20L * 10L; // 10초
    private static final long CAST_TICKS = 20L;           // 1초
    private static final double PLAYER_SEARCH_RANGE = 20.0;
    private static final int FROGS_PER_PLAYER = 3;

    public WitchFrogSummonSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "witch_frog_summon";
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
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (witch.isDead() || !witch.isValid()) return false;

        LivingEntity target = getCurrentTarget(witch);
        if (!(target instanceof Player player)) return false;
        if (!isValidPlayer(player)) return false;

        return !getNearbyPlayers(witch, PLAYER_SEARCH_RANGE).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        if (witch instanceof Mob mob) {
            mob.setAI(false);
        }
        witch.setVelocity(new Vector(0, 0, 0));

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead()) {
                    cancel();
                    return;
                }

                spawnAngerCastParticles(witch);

                if (tick % 5 == 0) {
                    witch.getWorld().playSound(
                            witch.getLocation(),
                            Sound.ENTITY_VILLAGER_NO,
                            SoundCategory.HOSTILE,
                            0.9f,
                            0.75f
                    );
                    witch.getWorld().playSound(
                            witch.getLocation(),
                            Sound.ENTITY_WITCH_AMBIENT,
                            SoundCategory.HOSTILE,
                            0.8f,
                            1.15f
                    );
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        List<Player> players = getNearbyPlayers(witch, PLAYER_SEARCH_RANGE);
        if (players.isEmpty()) return;

        for (Player player : players) {
            for (int i = 0; i < FROGS_PER_PLAYER; i++) {
                Location spawnLoc = findSpawnAroundWitch(witch, 4);
                if (spawnLoc == null) {
                    spawnLoc = witch.getLocation().clone().add(0, 0.2, 0);
                }

                Frog frog = spawnAttackFrog(
                        spawnLoc.clone().add(0.5, 0.0, 0.5),
                        player,
                        witch,
                        inst
                );

                if (frog != null) {
                    startFrogAttackLoop(frog, player, witch, inst);
                }
            }
        }

        witch.getWorld().playSound(
                witch.getLocation(),
                Sound.ENTITY_FROG_STEP,
                SoundCategory.HOSTILE,
                1.0f,
                0.85f
        );
        witch.getWorld().playSound(
                witch.getLocation(),
                Sound.ENTITY_SLIME_JUMP,
                SoundCategory.HOSTILE,
                1.0f,
                0.8f
        );
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster instanceof Mob mob && caster.isValid() && !caster.isDead()) {
            mob.setAI(true);
        }
    }

    private Frog spawnAttackFrog(Location loc, Player target, Witch owner, MonsterInstance inst) {
        World world = loc.getWorld();
        if (world == null) return null;

        Frog frog = world.spawn(loc, Frog.class, f -> {
            FieldBossSummonUtil.mark(plugin, f);
            f.setPersistent(false);
            f.setRemoveWhenFarAway(true);

            Frog.Variant[] variants = Frog.Variant.values();
            f.setVariant(variants[random.nextInt(variants.length)]);

            if (f instanceof Mob mob) {
                mob.setTarget(target);
            }

            // 혀 공격 모션용
            try {
                f.setTongueTarget(target);
            } catch (Throwable ignored) {
            }
        });

        AttributeInstance move = frog.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) {
            move.setBaseValue(move.getBaseValue() * 1.8);
        }

        AttributeInstance hp = frog.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            double newHp = Math.max(12.0, hp.getBaseValue() * 2.5);
            hp.setBaseValue(newHp);
            frog.setHealth(newHp);
        }

        world.spawnParticle(
                Particle.ITEM_SLIME,
                frog.getLocation().clone().add(0, 0.25, 0),
                12,
                0.25, 0.15, 0.25,
                0.0
        );

        world.playSound(
                frog.getLocation(),
                Sound.ENTITY_FROG_STEP,
                SoundCategory.HOSTILE,
                0.9f,
                0.85f
        );

        return frog;
    }

    private void startFrogAttackLoop(Frog frog, Player target, Witch owner, MonsterInstance inst) {
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!frog.isValid() || frog.isDead()) {
                    cancel();
                    return;
                }

                if (!owner.isValid() || owner.isDead()) {
                    frog.remove();
                    cancel();
                    return;
                }

                if (!target.isValid() || target.isDead() || !target.isOnline()) {
                    frog.remove();
                    cancel();
                    return;
                }

                if (frog instanceof Mob mob) {
                    mob.setTarget(target);
                }

                double distSq = frog.getLocation().distanceSquared(target.getLocation());

                // 플레이어 추적 점프
                if (distSq > 2.25) {
                    Vector dir = target.getLocation().toVector().subtract(frog.getLocation().toVector());
                    dir.setY(0);

                    if (dir.lengthSquared() > 0.0001) {
                        dir.normalize().multiply(0.26 + (random.nextDouble() * 0.06));

                        Vector vel = frog.getVelocity();
                        vel.setX(dir.getX());
                        vel.setZ(dir.getZ());

                        if (frog.isOnGround() && tick % 10 == 0) {
                            vel.setY(0.42);
                            frog.getWorld().playSound(
                                    frog.getLocation(),
                                    Sound.ENTITY_FROG_LONG_JUMP,
                                    SoundCategory.HOSTILE,
                                    0.7f,
                                    1.05f
                            );
                        }

                        frog.setVelocity(vel);
                    }
                }

                // 혀 공격 모션 + 데미지
                if (distSq <= 16.0 && tick % 20 == 0) {
                    try {
                        frog.setTongueTarget(target);
                    } catch (Throwable ignored) {
                    }

                    frog.getWorld().playSound(
                            frog.getLocation(),
                            Sound.ENTITY_FROG_TONGUE,
                            SoundCategory.HOSTILE,
                            1.0f,
                            1.0f
                    );

                    drawTongueLine(
                            frog.getLocation().clone().add(0, 0.45, 0),
                            target.getLocation().clone().add(0, 1.0, 0)
                    );

                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!frog.isValid() || frog.isDead()) return;
                        if (!target.isValid() || target.isDead()) return;

                        if (frog.getLocation().distanceSquared(target.getLocation()) <= 16.0) {
                            double damage = Math.max(1.0, inst.getStats().getAttack() * 0.35);
                            damagePlayer(inst, target, damage);

                            Vector pull = frog.getLocation().toVector().subtract(target.getLocation().toVector());
                            if (pull.lengthSquared() > 0.0001) {
                                pull.normalize().multiply(0.35);
                                pull.setY(0.12);
                                target.setVelocity(target.getVelocity().add(pull));
                            }

                            target.getWorld().spawnParticle(
                                    Particle.ITEM_SLIME,
                                    target.getLocation().clone().add(0, 1.0, 0),
                                    10,
                                    0.2, 0.2, 0.2,
                                    0.0
                            );
                        }
                    }, 5L);
                }

                // 마녀랑 너무 멀어지면 제거
                if (frog.getLocation().distanceSquared(owner.getLocation()) > 40.0 * 40.0) {
                    frog.remove();
                    cancel();
                    return;
                }

                tick++;
                if (tick >= 20 * 20) { // 20초 후 제거
                    frog.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void drawTongueLine(Location from, Location to) {
        World world = from.getWorld();
        if (world == null) return;

        Vector diff = to.toVector().subtract(from.toVector());
        double len = diff.length();
        if (len <= 0.01) return;

        diff.normalize();

        for (double d = 0; d <= len; d += 0.35) {
            Location p = from.clone().add(diff.clone().multiply(d));
            world.spawnParticle(Particle.ITEM_SLIME, p, 1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    private void spawnAngerCastParticles(Witch witch) {
        World w = witch.getWorld();
        Location center = witch.getLocation().clone().add(0, 1.1, 0);

        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 0.7 + random.nextDouble() * 0.8;

            Location p = center.clone().add(
                    Math.cos(angle) * radius,
                    random.nextDouble() * 0.8,
                    Math.sin(angle) * radius
            );

            w.spawnParticle(Particle.ANGRY_VILLAGER, p, 1, 0, 0, 0, 0);
            w.spawnParticle(Particle.SMOKE, p, 1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    private List<Player> getNearbyPlayers(Witch witch, double range) {
        List<Player> result = new ArrayList<>();

        for (Player p : witch.getWorld().getPlayers()) {
            if (!isValidPlayer(p)) continue;
            if (p.getLocation().distanceSquared(witch.getLocation()) <= range * range) {
                result.add(p);
            }
        }

        return result;
    }

    private Location findSpawnAroundWitch(Witch witch, int radius) {
        World world = witch.getWorld();
        int baseY = witch.getLocation().getBlockY();

        for (int i = 0; i < 40; i++) {
            int x = witch.getLocation().getBlockX() + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            int z = witch.getLocation().getBlockZ() + ThreadLocalRandom.current().nextInt(-radius, radius + 1);

            int minY = Math.max(world.getMinHeight() + 1, baseY - 6);
            int maxY = Math.min(world.getMaxHeight() - 2, baseY + 6);

            for (int y = maxY; y >= minY; y--) {
                Block ground = world.getBlockAt(x, y - 1, z);
                Block air1 = world.getBlockAt(x, y, z);
                Block air2 = world.getBlockAt(x, y + 1, z);

                if (!ground.getType().isAir()
                        && ground.getType().isSolid()
                        && air1.getType().isAir()
                        && air2.getType().isAir()) {
                    return new Location(world, x, y, z);
                }
            }
        }

        return null;
    }

    private LivingEntity getCurrentTarget(Witch witch) {
        if (!(witch instanceof Mob mob)) return null;
        return mob.getTarget();
    }

    private boolean isValidPlayer(Player p) {
        return p != null
                && p.isOnline()
                && !p.isDead()
                && p.getGameMode() != GameMode.SPECTATOR;
    }
}
