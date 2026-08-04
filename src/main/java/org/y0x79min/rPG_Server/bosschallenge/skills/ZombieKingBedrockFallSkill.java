package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ZombieKingBedrockFallSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 20L * 3L + 15L;
    private static final long CAST_TICKS = 0L;
    private static final double TRIGGER_RANGE = 50.0;
    private static final double MARK_RANDOM_RADIUS = 3.0;
    private static final int MARK_COUNT = 3;
    private static final long MARK_INTERVAL_TICKS = 20L;
    private static final long FALL_DELAY_TICKS = 12L;
    private static final int FALL_TICKS = 20;
    private static final double FALL_START_HEIGHT = 20.0;
    private static final double HIT_RADIUS_XZ = 0.95;
    private static final double HIT_RADIUS_Y = 1.25;
    private final Plugin plugin;
    private final Random random = new Random();
    private final double maxHealthDamage;

    public ZombieKingBedrockFallSkill(Plugin plugin, double maxHealthDamage) {
        this.plugin = plugin;
        this.maxHealthDamage = Math.max(0.0, maxHealthDamage);
    }

    @Override
    public String getId() {
        return "zombie_king_bedrock_fall";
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
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (zombie.isDead() || !zombie.isValid()) return false;

        return !findTargets(zombie).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        for (int i = 0; i < MARK_COUNT; i++) {
            long delay = i * MARK_INTERVAL_TICKS;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player target : findTargets(zombie)) {
                    spawnOneMark(inst, zombie, target);
                }
            }, delay);
        }
    }

    private void spawnOneMark(MonsterInstance inst, Zombie zombie, Player target) {
        if (!zombie.isValid() || zombie.isDead()) return;
        if (!isValidTarget(zombie, target)) return;
        if (target.getLocation().distanceSquared(zombie.getLocation()) > TRIGGER_RANGE * TRIGGER_RANGE) return;

        Location ground = findRandomGroundNear(target.getLocation(), MARK_RANDOM_RADIUS);
        if (ground == null) return;

        World world = ground.getWorld();
        if (world == null) return;

        BlockDisplay mark = spawnWarningMark(world, ground);

        world.playSound(ground.clone().add(0.5, 0.2, 0.5), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 0.45f, 0.55f);
        world.playSound(ground.clone().add(0.5, 0.2, 0.5), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.HOSTILE, 0.35f, 0.75f);

        Bukkit.getScheduler().runTaskLater(plugin, () -> spawnFallingBedrock(inst, zombie, ground, mark), FALL_DELAY_TICKS);
    }

    private BlockDisplay spawnWarningMark(World world, Location ground) {
        Location loc = ground.clone().add(0.5, 0.03, 0.5);
        BlockData data = Material.RED_STAINED_GLASS.createBlockData();

        BlockDisplay mark = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        mark.setBlock(data);
        mark.setBillboard(Display.Billboard.FIXED);
        mark.setPersistent(false);
        mark.setBrightness(new Display.Brightness(15, 15));
        mark.setGlowColorOverride(Color.RED);
        mark.setGlowing(true);
        mark.setTransformation(new Transformation(
                new Vector3f(-1.1f, 0f, -1.1f),
                new Quaternionf(),
                new Vector3f(2.2f, 0.035f, 2.2f),
                new Quaternionf()
        ));
        spawnWarningLine(world, ground);

        return mark;
    }

    private void spawnWarningLine(World world, Location ground) {
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 35, 35), 1.05f);
        Location base = ground.clone().add(0.5, 0.2, 0.5);
        for (double y = 0.0; y <= 2.0; y += 0.18) {
            world.spawnParticle(Particle.DUST, base.clone().add(0, y, 0), 2, 0.015, 0.015, 0.015, 0.0, dust);
        }
    }

    private void spawnFallingBedrock(MonsterInstance inst, Zombie zombie, Location ground, BlockDisplay mark) {
        World world = ground.getWorld();
        if (world == null) {
            remove(mark);
            return;
        }

        Location start = ground.clone().add(0.5, FALL_START_HEIGHT, 0.5);
        Location impact = ground.clone().add(0.5, 0.65, 0.5);

        BlockDisplay rock = (BlockDisplay) world.spawnEntity(start, EntityType.BLOCK_DISPLAY);
        rock.setBlock(Material.BEDROCK.createBlockData());
        rock.setBillboard(Display.Billboard.FIXED);
        rock.setPersistent(false);
        rock.setBrightness(new Display.Brightness(15, 15));
        rock.setGlowColorOverride(Color.fromRGB(255, 55, 55));
        rock.setGlowing(true);
        rock.setTransformation(new Transformation(
                new Vector3f(-0.6f, -0.6f, -0.6f),
                new Quaternionf(),
                new Vector3f(1.2f, 1.2f, 1.2f),
                new Quaternionf()
        ));

        world.playSound(start, Sound.BLOCK_CHAIN_FALL, SoundCategory.HOSTILE, 0.7f, 0.55f);
        world.playSound(start, Sound.BLOCK_ANVIL_PLACE, SoundCategory.HOSTILE, 0.45f, 0.65f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!rock.isValid() || !zombie.isValid() || zombie.isDead()) {
                    remove(mark);
                    remove(rock);
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, tick / (double) FALL_TICKS);
                double eased = progress * progress;
                double y = start.getY() + ((impact.getY() - start.getY()) * eased);
                Location current = new Location(world, impact.getX(), y, impact.getZ());
                rock.teleport(current);

                if (tick % 4 == 0) {
                    world.playSound(current, Sound.BLOCK_CHAIN_FALL, SoundCategory.HOSTILE, 0.35f, 0.75f);
                    world.spawnParticle(Particle.SMOKE, current, 4, 0.18, 0.18, 0.18, 0.01);
                    world.spawnParticle(Particle.DUST, current, 4, 0.14, 0.14, 0.14, 0.0,
                            new Particle.DustOptions(Color.fromRGB(255, 60, 60), 1.0f));
                }

                Player hit = findHitPlayer(world, current);
                if (hit != null) {
                    damagePlayerMaxHealth(inst, hit, maxHealthDamage);
                    world.playSound(current, Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 1.0f, 0.75f);
                    world.playSound(current, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.9f, 0.65f);
                    world.spawnParticle(Particle.BLOCK, current, 35, 0.35, 0.25, 0.35, Material.BEDROCK.createBlockData());
                    remove(mark);
                    remove(rock);
                    cancel();
                    return;
                }

                if (tick >= FALL_TICKS) {
                    rock.teleport(impact);
                    world.playSound(impact, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 1.1f, 0.55f);
                    world.playSound(impact, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 0.7f, 0.7f);
                    world.spawnParticle(Particle.BLOCK, impact, 28, 0.3, 0.12, 0.3, Material.BEDROCK.createBlockData());
                    remove(mark);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> remove(rock), 2L);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Player findTarget(Zombie zombie) {
        List<Player> candidates = findTargets(zombie);
        if (candidates.isEmpty()) return null;
        return candidates.get(random.nextInt(candidates.size()));
    }

    private List<Player> findTargets(Zombie zombie) {
        List<Player> candidates = new ArrayList<>();
        double maxDistSq = TRIGGER_RANGE * TRIGGER_RANGE;

        for (Player player : zombie.getWorld().getPlayers()) {
            if (!isValidTarget(zombie, player)) continue;
            if (player.getLocation().distanceSquared(zombie.getLocation()) > maxDistSq) continue;
            candidates.add(player);
        }
        return candidates;
    }

    private boolean isValidTarget(Zombie zombie, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(zombie.getWorld());
    }

    private Location findRandomGroundNear(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) return null;

        for (int i = 0; i < 35; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = random.nextDouble() * radius;
            int x = (int) Math.floor(center.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(center.getZ() + Math.sin(angle) * dist);

            Location ground = findGround(world, x, center.getBlockY(), z);
            if (ground != null) return ground;
        }

        return findGround(world, center.getBlockX(), center.getBlockY(), center.getBlockZ());
    }

    private Location findGround(World world, int x, int baseY, int z) {
        int minY = Math.max(world.getMinHeight() + 1, baseY - 6);
        int maxY = Math.min(world.getMaxHeight() - 2, baseY + 6);

        for (int y = maxY; y >= minY; y--) {
            Block ground = world.getBlockAt(x, y - 1, z);
            Block body = world.getBlockAt(x, y, z);
            Block head = world.getBlockAt(x, y + 1, z);

            if (ground.getType().isSolid() && body.getType().isAir() && head.getType().isAir()) {
                return new Location(world, x, y, z);
            }
        }

        return null;
    }

    private Player findHitPlayer(World world, Location current) {
        for (Entity entity : world.getNearbyEntities(
                current,
                HIT_RADIUS_XZ, HIT_RADIUS_Y, HIT_RADIUS_XZ,
                e -> e instanceof Player
        )) {
            Player player = (Player) entity;
            if (!player.isOnline() || player.isDead()) continue;
            if (player.getGameMode() == GameMode.SPECTATOR) continue;
            return player;
        }

        return null;
    }

    private void remove(Entity entity) {
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
    }
}
