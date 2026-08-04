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
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;

final class PoisonWitchMistUtil {
    private static final long DAMAGE_INTERVAL_TICKS = 20L;
    private static final long PARTICLE_INTERVAL_TICKS = 20L;
    private static final Random RANDOM = new Random();

    private PoisonWitchMistUtil() {
    }

    static void castMist(Plugin plugin, MonsterInstance inst, LivingEntity caster, Location center,
            int widthBlocks, int depthBlocks, int durationSeconds, double maxHealthDamage,
            Collection<UUID> members, boolean warning) {
        if (plugin == null || inst == null || caster == null || center == null || center.getWorld() == null)
            return;
        Location ground = groundLocation(center).add(0.0, 0.03, 0.0);
        List<BlockDisplay> marks = warning ? showWarning(ground, widthBlocks, depthBlocks) : new ArrayList<>();
        long delay = warning ? 20L : 0L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> startMist(plugin, inst, caster, ground,
                widthBlocks, depthBlocks, durationSeconds, maxHealthDamage, members, marks), delay);
    }

    private static List<BlockDisplay> showWarning(Location center, int widthBlocks, int depthBlocks) {
        List<BlockDisplay> marks = new ArrayList<>();
        World world = center.getWorld();
        if (world == null)
            return marks;
        BlockData glass = Material.GREEN_STAINED_GLASS.createBlockData();
        BlockDisplay mark = world.spawn(center.clone(), BlockDisplay.class, display -> {
            display.setBlock(glass);
            display.setBillboard(Display.Billboard.FIXED);
            display.setPersistent(false);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(80, 255, 90));
            display.setTransformation(new Transformation(
                    new Vector3f(-widthBlocks / 2.0f, 0.0f, -depthBlocks / 2.0f),
                    new Quaternionf(),
                    new Vector3f(widthBlocks, 0.04f, depthBlocks),
                    new Quaternionf()));
        });
        marks.add(mark);
        world.playSound(center, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 0.65f, 1.45f);
        return marks;
    }

    private static void startMist(Plugin plugin, MonsterInstance inst, LivingEntity caster, Location center,
            int widthBlocks, int depthBlocks, int durationSeconds, double maxHealthDamage,
            Collection<UUID> members, List<BlockDisplay> marks) {
        World world = center.getWorld();
        if (world == null)
            return;
        long durationTicks = Math.max(1, durationSeconds) * 20L;
        new BukkitRunnable() {
            long tick;

            @Override
            public void run() {
                if (!caster.isValid() || caster.isDead()) {
                    removeMarks(marks);
                    cancel();
                    return;
                }
                if (tick % PARTICLE_INTERVAL_TICKS == 0L) {
                    spawnMistParticles(center, widthBlocks, depthBlocks);
                    world.playSound(center, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, SoundCategory.HOSTILE, 0.45f, 0.65f);
                }
                if (tick % DAMAGE_INTERVAL_TICKS == 0L) {
                    damagePlayers(inst, center, widthBlocks, depthBlocks, maxHealthDamage, members);
                }
                tick++;
                if (tick >= durationTicks) {
                    removeMarks(marks);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static void spawnMistParticles(Location center, int widthBlocks, int depthBlocks) {
        World world = center.getWorld();
        if (world == null)
            return;
        int count = Math.max(24, widthBlocks * depthBlocks * 2);
        Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(50, 220, 55), 1.4f);
        for (int i = 0; i < count; i++) {
            double x = (RANDOM.nextDouble() - 0.5) * widthBlocks;
            double z = (RANDOM.nextDouble() - 0.5) * depthBlocks;
            double y = 0.35 + RANDOM.nextDouble() * 5.0;
            Location at = center.clone().add(x, y, z);
            world.spawnParticle(Particle.DUST, at, 1, 0.08, 0.12, 0.08, 0.0, green);
            world.spawnParticle(Particle.SPORE_BLOSSOM_AIR, at, 1, 0.18, 0.16, 0.18, 0.01);
        }
    }

    private static void damagePlayers(MonsterInstance inst, Location center, int widthBlocks, int depthBlocks,
            double maxHealthDamage, Collection<UUID> members) {
        World world = center.getWorld();
        if (world == null)
            return;
        double halfW = widthBlocks / 2.0;
        double halfD = depthBlocks / 2.0;
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline() || player.isDead()
                    || player.getGameMode() == GameMode.SPECTATOR || !player.getWorld().equals(world))
                continue;
            Location p = player.getLocation();
            if (Math.abs(p.getX() - center.getX()) > halfW || Math.abs(p.getZ() - center.getZ()) > halfD)
                continue;
            if (p.getY() - center.getY() > 1.2)
                continue;
            inst.getEntity().getWorld().spawnParticle(Particle.SPORE_BLOSSOM_AIR,
                    player.getLocation().add(0.0, 1.0, 0.0), 10, 0.25, 0.35, 0.25, 0.02);
            org.y0x79min.rPG_Server.RPG_Server.getInstance()
                    .getPlayerStateManager()
                    .applyMonsterSkillFixedMaxHealthDamage(player, inst, maxHealthDamage);
        }
    }

    private static void removeMarks(List<BlockDisplay> marks) {
        for (BlockDisplay mark : marks) {
            if (mark != null && mark.isValid())
                mark.remove();
        }
        marks.clear();
    }

    static Location groundLocation(Location source) {
        World world = source.getWorld();
        if (world == null)
            return source.clone();
        int x = source.getBlockX();
        int z = source.getBlockZ();
        int startY = source.getBlockY() + 4;
        int minY = Math.max(world.getMinHeight() + 1, source.getBlockY() - 10);
        for (int y = startY; y >= minY; y--) {
            if (world.getBlockAt(x, y - 1, z).getType().isSolid()
                    && !world.getBlockAt(x, y, z).getType().isSolid()) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return source.clone();
    }
}
