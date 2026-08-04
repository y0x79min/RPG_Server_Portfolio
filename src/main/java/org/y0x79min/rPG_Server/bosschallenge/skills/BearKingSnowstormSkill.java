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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class BearKingSnowstormSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 5L * 20L;
    private static final long WARNING_TICKS = 2L * 20L;
    private static final long STORM_TICKS = 2L * 20L;
    private static final long TOTAL_WARNING_TICKS = WARNING_TICKS + STORM_TICKS;
    private static final long DAMAGE_INTERVAL_TICKS = 10L;
    private static final double BASE_WARNING_RADIUS = 4.0;

    private final Plugin plugin;
    private final Set<UUID> members;
    private final double radiusMultiplier;
    private final double warningRadius;
    private final double damageMultiplier;
    private final int maxTargets;
    private final Random random = new Random();

    public BearKingSnowstormSkill(Plugin plugin, Collection<UUID> members) {
        this(plugin, members, 1.0, 1.0, Integer.MAX_VALUE);
    }

    public BearKingSnowstormSkill(Plugin plugin, Collection<UUID> members,
            double radiusMultiplier, double damageMultiplier) {
        this(plugin, members, radiusMultiplier, damageMultiplier, Integer.MAX_VALUE);
    }

    public BearKingSnowstormSkill(Plugin plugin, Collection<UUID> members,
            double radiusMultiplier, double damageMultiplier, int maxTargets) {
        this.plugin = plugin;
        this.members = Set.copyOf(members);
        this.radiusMultiplier = Math.max(0.1, radiusMultiplier);
        this.warningRadius = BASE_WARNING_RADIUS * this.radiusMultiplier;
        this.damageMultiplier = Math.max(0.0, damageMultiplier);
        this.maxTargets = Math.max(1, maxTargets);
    }

    @Override
    public String getId() {
        return "bear_king_snowstorm";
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
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        return inst.getEntity() instanceof PolarBear bear
                && bear.isValid()
                && !bear.isDead()
                && !onlineMembers(bear.getWorld()).isEmpty()
                && random.nextDouble() <= 0.12;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof PolarBear bear) || !bear.isValid() || bear.isDead())
            return;

        List<Player> targets = onlineMembers(bear.getWorld());
        java.util.Collections.shuffle(targets, random);

        List<Location> zones = new ArrayList<>();
        int targetCount = Math.min(maxTargets, targets.size());
        for (int i = 0; i < targetCount; i++)
            zones.add(groundLocation(targets.get(i).getLocation()));
        if (zones.isEmpty())
            return;

        List<BlockDisplay> warningMarks = new ArrayList<>();
        for (Location zone : zones)
            warningMarks.add(showWarning(zone));

        Bukkit.getScheduler().runTaskLater(plugin,
                () -> startSnowfall(inst, bear, zones, warningMarks), WARNING_TICKS);
    }

    private BlockDisplay showWarning(Location center) {
        World world = center.getWorld();
        if (world == null)
            return null;
        BlockData glass = Material.LIGHT_BLUE_STAINED_GLASS.createBlockData();
        BlockDisplay mark = (BlockDisplay) world.spawnEntity(center.clone().add(0.0, 0.03, 0.0),
                EntityType.BLOCK_DISPLAY);
        mark.setBlock(glass);
        mark.setBillboard(Display.Billboard.FIXED);
        mark.setPersistent(false);
        mark.setBrightness(new Display.Brightness(15, 15));
        mark.setGlowColorOverride(Color.fromRGB(80, 220, 255));
        mark.setGlowing(true);
        mark.setTransformation(new Transformation(
                new Vector3f((float) -warningRadius, 0.0f, (float) -warningRadius),
                new Quaternionf(),
                new Vector3f((float) (warningRadius * 2.0), 0.035f, (float) (warningRadius * 2.0)),
                new Quaternionf()));

        Particle.DustOptions warning = new Particle.DustOptions(Color.fromRGB(125, 220, 255), 1.15f);
        int initialRingParticles = scaledRingParticleCount(72);
        for (int i = 0; i < initialRingParticles; i++) {
            double angle = Math.PI * 2.0 * i / initialRingParticles;
            Location at = center.clone().add(Math.cos(angle) * warningRadius, 0.12,
                    Math.sin(angle) * warningRadius);
            world.spawnParticle(Particle.DUST, at, 1, 0.02, 0.02, 0.02, 0.0, warning);
        }
        world.playSound(center, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 0.65f, 1.6f);
        new BukkitRunnable() {
            long tick;

            @Override
            public void run() {
                if (tick >= TOTAL_WARNING_TICKS) {
                    cancel();
                    return;
                }
                if (tick % 5L == 0L) {
                    int pulseRingParticles = scaledRingParticleCount(32);
                    for (int i = 0; i < pulseRingParticles; i++) {
                        double angle = Math.PI * 2.0 * i / pulseRingParticles;
                        Location at = center.clone().add(Math.cos(angle) * warningRadius, 0.1,
                                Math.sin(angle) * warningRadius);
                        world.spawnParticle(Particle.DUST, at, 1, 0.01, 0.01, 0.01, 0.0, warning);
                    }
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return mark;
    }

    private void startSnowfall(MonsterInstance inst, PolarBear bear, List<Location> zones,
            List<BlockDisplay> warningMarks) {
        new BukkitRunnable() {
            long tick;

            @Override
            public void run() {
                if (!bear.isValid() || bear.isDead()) {
                    removeWarningMarks(warningMarks);
                    cancel();
                    return;
                }
                for (Location zone : zones) {
                    spawnSnowColumn(zone, tick);
                    if (tick % DAMAGE_INTERVAL_TICKS == 0L)
                        damageZone(inst, bear, zone);
                }
                if (tick >= STORM_TICKS) {
                    removeWarningMarks(warningMarks);
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnSnowColumn(Location center, long tick) {
        World world = center.getWorld();
        if (world == null)
            return;
        int snowfallParticles = Math.max(18, (int) Math.round(18.0 * radiusMultiplier * radiusMultiplier));
        for (int i = 0; i < snowfallParticles; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = Math.sqrt(random.nextDouble()) * warningRadius;
            double particleY = 0.25 + random.nextDouble() * 10.0;
            Location at = center.clone().add(Math.cos(angle) * radius, particleY, Math.sin(angle) * radius);
            world.spawnParticle(Particle.ITEM, at, 1, 0.04, 0.08, 0.04, 0.02,
                    new ItemStack(Material.SNOWBALL));
            world.spawnParticle(Particle.SNOWFLAKE, at, 2, 0.12, 0.2, 0.12, 0.03);
        }
        if (tick % 10L == 0L)
            world.playSound(center, Sound.BLOCK_POWDER_SNOW_BREAK, SoundCategory.HOSTILE, 0.55f, 1.25f);
    }

    private void removeWarningMarks(List<BlockDisplay> warningMarks) {
        for (BlockDisplay mark : warningMarks) {
            if (mark != null && mark.isValid())
                mark.remove();
        }
        warningMarks.clear();
    }

    private void damageZone(MonsterInstance inst, PolarBear bear, Location center) {
        double radiusSquared = warningRadius * warningRadius;
        for (Player player : onlineMembers(bear.getWorld())) {
            double dx = player.getLocation().getX() - center.getX();
            double dz = player.getLocation().getZ() - center.getZ();
            if (dx * dx + dz * dz > radiusSquared)
                continue;
            damagePlayer(inst, player, inst.getStats().getAttack() * damageMultiplier);
            player.getWorld().spawnParticle(Particle.SNOWFLAKE,
                    player.getLocation().add(0.0, 1.0, 0.0), 28, 0.4, 0.6, 0.4, 0.08);
        }
    }

    private int scaledRingParticleCount(int baseCount) {
        return Math.max(baseCount, (int) Math.round(baseCount * radiusMultiplier));
    }

    private Location groundLocation(Location source) {
        World world = source.getWorld();
        if (world == null)
            return source.clone();
        int x = source.getBlockX();
        int z = source.getBlockZ();
        int startY = source.getBlockY() + 3;
        for (int y = startY; y >= startY - 8; y--) {
            if (world.getBlockAt(x, y - 1, z).getType().isSolid())
                return new Location(world, x + 0.5, y, z + 0.5);
        }
        return source.clone();
    }

    private List<Player> onlineMembers(World world) {
        List<Player> players = new ArrayList<>();
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR && player.getWorld().equals(world))
                players.add(player);
        }
        return players;
    }
}
