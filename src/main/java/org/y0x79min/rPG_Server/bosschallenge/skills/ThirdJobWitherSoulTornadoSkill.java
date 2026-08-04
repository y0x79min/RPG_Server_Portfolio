package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class ThirdJobWitherSoulTornadoSkill implements MonsterSkill {
    private static final int TORNADO_START_TICK = 15;
    private static final int DAMAGE_TICK = 18;
    private static final int END_TICK = 26;

    private static final double MARK_RANDOM_RADIUS = 3.0;
    private static final int MARK_COUNT = 3;
    private static final double MIN_MARK_DISTANCE_SQ = 2.25;

    private final Plugin plugin;

    public ThirdJobWitherSoulTornadoSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "third_job_wither_soul_tornado";
    }

    @Override
    public long getCooldownTicks() {
        return 3L * 20L;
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
        return inst.getEntity() instanceof Wither wither && target(wither) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    private void playTornadoStartSound(World world, List<Location> centers) {
        for (Location center : centers) {
            world.playSound(center, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.9f, 0.55f);
            world.playSound(center, Sound.BLOCK_SOUL_SAND_BREAK, SoundCategory.HOSTILE, 0.75f, 0.6f);
            world.playSound(center, Sound.ENTITY_PHANTOM_FLAP, SoundCategory.HOSTILE, 0.65f, 0.45f);
        }
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;

        Player player = target(wither);
        if (player == null)
            return;

        wither.setTarget(player);

        List<Location> centers = pickCenters(player);
        if (centers.isEmpty())
            return;

        World world = wither.getWorld();
        List<BlockDisplay> warnings = new ArrayList<>();

        for (Location center : centers) {
            BlockDisplay display = spawnWarning(center);
            if (display != null)
                warnings.add(display);
        }

        world.playSound(player.getLocation(), Sound.BLOCK_SOUL_SAND_PLACE, SoundCategory.HOSTILE, 0.8f, 0.7f);

        new BukkitRunnable() {
            int tick = 0;
            boolean damaged = false;

            @Override
            public void run() {
                if (wither.isDead() || !wither.isValid()) {
                    cleanup();
                    cancel();
                    return;
                }

                if (tick == TORNADO_START_TICK) {
                    playTornadoStartSound(world, centers);
                }

                if (tick >= TORNADO_START_TICK) {
                    int tornadoTick = tick - TORNADO_START_TICK;
                    for (Location center : centers) {
                        spawnTornado(center, tornadoTick);
                    }
                }

                if (!damaged && tick >= DAMAGE_TICK) {
                    damaged = true;

                    for (Player p : world.getPlayers()) {
                        if (!p.isOnline() || p.isDead())
                            continue;

                        if (insideAny(p, centers)) {
                            damagePlayer(inst, p, inst.getStats().getAttack() * 5.0);
                        }
                    }
                }

                if (tick++ >= END_TICK) {
                    cleanup();
                    cancel();
                }
            }

            private void cleanup() {
                for (BlockDisplay warning : warnings) {
                    if (warning.isValid())
                        warning.remove();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private List<Location> pickCenters(Player player) {
        List<Location> out = new ArrayList<>();
        Location base = player.getLocation();

        for (int tries = 0; tries < 40 && out.size() < MARK_COUNT; tries++) {
            Location ground = findRandomGroundNear(base, MARK_RANDOM_RADIUS);
            if (ground == null)
                continue;

            boolean overlap = false;
            for (Location other : out) {
                double dx = ground.getX() - other.getX();
                double dz = ground.getZ() - other.getZ();

                if (dx * dx + dz * dz < MIN_MARK_DISTANCE_SQ) {
                    overlap = true;
                    break;
                }
            }

            if (!overlap)
                out.add(ground);
        }

        return out;
    }

    private Location findRandomGroundNear(Location center, double radius) {
        World world = center.getWorld();
        if (world == null)
            return null;

        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < 35; i++) {
            double angle = random.nextDouble(Math.PI * 2.0);
            double dist = random.nextDouble(radius);

            int x = (int) Math.floor(center.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(center.getZ() + Math.sin(angle) * dist);

            Location ground = findGround(world, x, center.getBlockY(), z);
            if (ground != null)
                return ground;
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
                Location loc = new Location(world, x + 0.5, y + 0.03, z + 0.5);
                loc.setYaw(0f);
                loc.setPitch(0f);
                return loc;
            }
        }

        return null;
    }

    private BlockDisplay spawnWarning(Location center) {
        World world = center.getWorld();
        if (world == null)
            return null;

        Location loc = center.clone();
        loc.setYaw(0f);
        loc.setPitch(0f);

        return world.spawn(loc, BlockDisplay.class, display -> {
            display.setBlock(Material.BLUE_STAINED_GLASS.createBlockData());
            display.setBillboard(Display.Billboard.FIXED);
            display.setPersistent(false);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowing(true);
            display.setGlowColorOverride(Color.AQUA);
            display.setTransformation(new Transformation(
                    new Vector3f(-0.75f, 0f, -0.75f),
                    new Quaternionf(),
                    new Vector3f(1.5f, 0.04f, 1.5f),
                    new Quaternionf()));
        });
    }

    private void spawnTornado(Location center, int tick) {
        World world = center.getWorld();
        if (world == null)
            return;

        for (double y = 0.0; y <= 4.0; y += 0.35) {
            double angle = tick * 0.45 + y * 2.2;
            double radius = 0.25 + y * 0.11;
            Location p = center.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);

            world.spawnParticle(Particle.SOUL, p, 1, 0.02, 0.02, 0.02, 0.0);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, p, 1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    private boolean insideAny(Player player, List<Location> centers) {
        Location loc = player.getLocation();

        for (Location center : centers) {
            if (!loc.getWorld().equals(center.getWorld()))
                continue;

            if (Math.abs(loc.getY() - center.getY()) > 4.2)
                continue;

            double dx = loc.getX() - center.getX();
            double dz = loc.getZ() - center.getZ();

            if (Math.abs(dx) <= 0.75 && Math.abs(dz) <= 0.75)
                return true;
        }

        return false;
    }

    private Player target(Wither wither) {
        LivingEntity target = wither.getTarget();

        if (target instanceof Player player
                && player.isOnline()
                && !player.isDead()
                && player.getWorld().equals(wither.getWorld())) {
            return player;
        }

        return wither.getWorld()
                .getNearbyPlayers(wither.getLocation(), 45.0)
                .stream()
                .filter(p -> !p.isDead())
                .findFirst()
                .orElse(null);
    }
}