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
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PointedDripstone;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.Collection;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class BigBugDripstoneSpikeSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 2L * 20L;
    private static final long WARNING_TICKS = 20L;
    private static final int RISE_TICKS = 5;
    private static final double RANDOM_RADIUS = 3.0;
    private static final double HIT_HALF_SIZE = 1.1;

    private final Plugin plugin;
    private final Collection<UUID> members;
    private final boolean hard;
    private final Random random = new Random();

    public BigBugDripstoneSpikeSkill(Plugin plugin, Collection<UUID> members, boolean hard) {
        this.plugin = plugin;
        this.members = members;
        this.hard = hard;
    }

    @Override
    public String getId() {
        return hard ? "hard_big_bug_dripstone_spike" : "easy_big_bug_dripstone_spike";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return 0L;
    }

    @Override
    public boolean canCastWhileCasting() {
        return true;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        return inst.getEntity() instanceof Silverfish silverfish
                && silverfish.isValid()
                && !silverfish.isDead()
                && !livingTargets(silverfish).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Silverfish silverfish) || !silverfish.isValid() || silverfish.isDead())
            return;

        for (Player target : livingTargets(silverfish)) {
            Location ground = findRandomGroundNear(target.getLocation());
            if (ground != null) {
                spawnSpike(inst, silverfish, ground);
            }
        }
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private void spawnSpike(MonsterInstance inst, Silverfish silverfish, Location ground) {
        World world = ground.getWorld();
        if (world == null)
            return;

        java.util.List<BlockDisplay> warnings = spawnWarningMark(world, ground);
        Location center = ground.clone().add(0.5, 0.08, 0.5);
        world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.HOSTILE, 0.75f, 0.7f);
        world.playSound(center, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.HOSTILE, 0.9f, 0.55f);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (BlockDisplay warning : warnings) {
                remove(warning);
            }
            if (!silverfish.isValid() || silverfish.isDead()) {
                return;
            }
            riseSpikeAndDamage(inst, silverfish, ground);
        }, WARNING_TICKS);
    }

    private java.util.List<BlockDisplay> spawnWarningMark(World world, Location ground) {
        java.util.List<BlockDisplay> marks = new java.util.ArrayList<>();
        BlockDisplay mark = (BlockDisplay) world.spawnEntity(ground.clone().add(0.5, 0.035, 0.5),
                EntityType.BLOCK_DISPLAY);
        mark.setBlock(Material.RED_STAINED_GLASS.createBlockData());
        mark.setBillboard(Display.Billboard.FIXED);
        mark.setPersistent(false);
        mark.setGlowing(true);
        mark.setGlowColorOverride(Color.RED);
        mark.setBrightness(new Display.Brightness(15, 15));
        mark.setTransformation(new Transformation(
                new Vector3f(-1.0f, 0.0f, -1.0f),
                new Quaternionf(),
                new Vector3f(2.0f, 0.035f, 2.0f),
                new Quaternionf()));
        marks.add(mark);

        BlockDisplay column = (BlockDisplay) world.spawnEntity(ground.clone().add(0.5, 0.08, 0.5),
                EntityType.BLOCK_DISPLAY);
        column.setBlock(Material.RED_STAINED_GLASS.createBlockData());
        column.setBillboard(Display.Billboard.FIXED);
        column.setPersistent(false);
        column.setGlowing(true);
        column.setGlowColorOverride(Color.RED);
        column.setBrightness(new Display.Brightness(15, 15));
        column.setTransformation(new Transformation(
                new Vector3f(-1.0f, 0.0f, -1.0f),
                new Quaternionf(),
                new Vector3f(2.0f, 2.8f, 2.0f),
                new Quaternionf()));
        marks.add(column);

        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 35, 35), 1.25f);
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2.0 * i / 48.0;
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            world.spawnParticle(Particle.DUST, ground.clone().add(0.5 + x, 0.12, 0.5 + z), 1,
                    0.0, 0.0, 0.0, 0.0, dust);
        }
        return marks;
    }

    private void riseSpikeAndDamage(MonsterInstance inst, Silverfish silverfish, Location ground) {
        World world = ground.getWorld();
        if (world == null)
            return;

        BlockDisplay spike = (BlockDisplay) world.spawnEntity(ground.clone().add(0.5, 0.05, 0.5),
                EntityType.BLOCK_DISPLAY);
        spike.setBlock(dripstoneData());
        spike.setBillboard(Display.Billboard.FIXED);
        spike.setPersistent(false);
        spike.setGlowing(true);
        spike.setGlowColorOverride(Color.fromRGB(255, 230, 120));
        spike.setBrightness(new Display.Brightness(15, 15));

        Set<UUID> hit = new HashSet<>();
        world.playSound(ground.clone().add(0.5, 0.2, 0.5), Sound.BLOCK_POINTED_DRIPSTONE_PLACE,
                SoundCategory.HOSTILE, 1.2f, 0.6f);
        world.playSound(ground.clone().add(0.5, 0.2, 0.5), Sound.BLOCK_STONE_BREAK,
                SoundCategory.HOSTILE, 1.0f, 0.75f);

        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!spike.isValid() || !silverfish.isValid() || silverfish.isDead()) {
                    remove(spike);
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, (tick + 1.0) / RISE_TICKS);
                spike.setTransformation(new Transformation(
                        new Vector3f(-1.0f, (float) (-1.8 + progress * 1.8), -1.0f),
                        new Quaternionf(),
                        new Vector3f(2.0f, 2.0f, 2.0f),
                        new Quaternionf()));

                Location center = ground.clone().add(0.5, 0.6 + progress, 0.5);
                world.spawnParticle(Particle.BLOCK, center, 18, 0.7, 0.35, 0.7, 0.08,
                        Material.POINTED_DRIPSTONE.createBlockData());
                world.spawnParticle(Particle.CRIT, center, 8, 0.45, 0.35, 0.45, 0.05);
                damagePlayers(inst, world, ground, hit);

                tick++;
                if (tick >= RISE_TICKS) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> remove(spike), 20L);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void damagePlayers(MonsterInstance inst, World world, Location ground, Set<UUID> hit) {
        Location center = ground.clone().add(0.5, 1.0, 0.5);
        for (Entity entity : world.getNearbyEntities(center, 1.5, 2.5, 1.5, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!isValidTarget(world, player) || hit.contains(player.getUniqueId()))
                continue;
            Location p = player.getLocation();
            if (Math.abs(p.getX() - center.getX()) > HIT_HALF_SIZE
                    || Math.abs(p.getZ() - center.getZ()) > HIT_HALF_SIZE)
                continue;
            hit.add(player.getUniqueId());
            damagePlayerMaxHealth(inst, player, hard ? 1.0 : 0.5);
            player.setNoDamageTicks(0);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS,
                    1.0f, 0.65f);
        }
    }

    private BlockData dripstoneData() {
        BlockData data = Material.POINTED_DRIPSTONE.createBlockData();
        if (data instanceof PointedDripstone dripstone) {
            dripstone.setVerticalDirection(BlockFace.UP);
            dripstone.setThickness(PointedDripstone.Thickness.TIP_MERGE);
        }
        return data;
    }

    private Collection<Player> livingTargets(Silverfish silverfish) {
        java.util.List<Player> targets = new java.util.ArrayList<>();
        World world = silverfish.getWorld();
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (isValidTarget(world, player)) {
                targets.add(player);
            }
        }
        return targets;
    }

    private boolean isValidTarget(World world, Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld().equals(world);
    }

    private Location findRandomGroundNear(Location center) {
        World world = center.getWorld();
        if (world == null)
            return null;

        for (int i = 0; i < 35; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = random.nextDouble() * RANDOM_RADIUS;
            int x = (int) Math.floor(center.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(center.getZ() + Math.sin(angle) * dist);
            Location ground = findGround(world, x, center.getBlockY(), z);
            if (ground != null) {
                return ground;
            }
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

    private void remove(Entity entity) {
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
    }
}
