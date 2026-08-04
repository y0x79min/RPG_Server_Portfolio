package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class EasySkeletonKingTntCartSkill implements MonsterSkill, Listener {
    private static final long COOLDOWN_TICKS = 20L * 2L;
    private static final long CAST_TICKS = 20L;
    private static final double TRIGGER_RANGE = 50.0;
    private static final double CART_STEP = 1.28;
    private static final double HIT_RADIUS = 1.25;
    private static final double EXPLOSION_RADIUS = 2.5;
    private static final int MAX_SCAN = 32;
    private static final long CART_START_DELAY_TICKS = 5L;

    private final Plugin plugin;
    private final double maxHealthDamage;
    private final Random random = new Random();
    private final Set<UUID> activeCarts = ConcurrentHashMap.newKeySet();

    public EasySkeletonKingTntCartSkill(Plugin plugin, double maxHealthDamage) {
        this.plugin = plugin;
        this.maxHealthDamage = Math.max(0.0, maxHealthDamage);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public String getId() {
        return "easy_skeleton_king_tnt_cart";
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
        if (!(caster instanceof Skeleton skeleton) || !skeleton.isValid() || skeleton.isDead())
            return false;
        return !findTargets(skeleton).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Skeleton skeleton))
            return;
        List<Player> targets = findTargets(skeleton);
        if (targets.isEmpty())
            return;
        Player target = targets.get(0);
        lookAt(skeleton, target.getLocation().add(0, 1.0, 0));
        skeleton.swingMainHand();
        skeleton.getWorld().playSound(skeleton.getLocation(), Sound.ENTITY_MINECART_RIDING, SoundCategory.HOSTILE, 1.0f, 0.75f);
        skeleton.getWorld().playSound(skeleton.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.HOSTILE, 0.8f, 0.9f);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Skeleton skeleton) || !skeleton.isValid() || skeleton.isDead())
            return;
        List<Player> targets = findTargets(skeleton);
        if (targets.isEmpty())
            return;

        World world = skeleton.getWorld();
        for (Player target : targets) {
            boolean alongX = random.nextBoolean();
            TrackLine line = buildTrackLine(target.getLocation(), alongX);
            if (line == null || line.points().size() < 3)
                continue;

            List<Entity> spawned = new ArrayList<>();
            spawnTrackDisplays(world, line, spawned);
            Bukkit.getScheduler().runTaskLater(plugin, () -> startCartMovement(inst, skeleton, world, line, spawned), CART_START_DELAY_TICKS);
        }
    }

    private void startCartMovement(MonsterInstance inst, Skeleton skeleton, World world, TrackLine line, List<Entity> spawned) {
        if (!skeleton.isValid() || skeleton.isDead()) {
            cleanup(spawned);
            return;
        }

        boolean fromStart = random.nextBoolean();
        Location start = cartLocation(fromStart ? line.points().get(0) : line.points().get(line.points().size() - 1), line.baseY());
        Location end = cartLocation(fromStart ? line.points().get(line.points().size() - 1) : line.points().get(0), line.baseY());

        ExplosiveMinecart cart = world.spawn(start, ExplosiveMinecart.class, minecart -> {
            minecart.setPersistent(false);
            minecart.setGravity(false);
            minecart.setInvulnerable(true);
            minecart.setSilent(true);
            minecart.setDisplayBlockData(Material.TNT.createBlockData());
            minecart.setDisplayBlockOffset(5);
            minecart.setMaxSpeed(0.0);
            minecart.setVelocity(new Vector(0, 0, 0));
        });
        activeCarts.add(cart.getUniqueId());
        spawned.add(cart);

        world.playSound(start, Sound.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 0.9f, 1.4f);
        world.spawnParticle(Particle.SMOKE, start, 24, 0.35, 0.2, 0.35, 0.02);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead() || !cart.isValid() || cart.isDead()) {
                    cleanup(spawned);
                    cancel();
                    return;
                }

                Location current = cart.getLocation();
                Vector toEnd = end.toVector().subtract(current.toVector());
                if (toEnd.length() <= CART_STEP + 0.15) {
                    cleanup(spawned);
                    cancel();
                    return;
                }

                Location next = current.clone().add(toEnd.normalize().multiply(CART_STEP));
                next.setY(line.baseY() - 0.05);
                cart.teleport(next);
                world.spawnParticle(Particle.SMOKE, next, 2, 0.08, 0.05, 0.08, 0.01);
                if (ticks % 3 == 0) {
                    world.playSound(next, Sound.ENTITY_MINECART_RIDING, SoundCategory.HOSTILE, 0.45f, 1.1f);
                }

                Player hit = findHitPlayer(world, next);
                if (hit != null) {
                    explode(inst, world, next);
                    cleanup(spawned);
                    cancel();
                    return;
                }

                ticks++;
                if (ticks > 120) {
                    cleanup(spawned);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCartDamage(EntityDamageEvent event) {
        if (activeCarts.contains(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private Player findTarget(Skeleton skeleton) {
        List<Player> targets = findTargets(skeleton);
        return targets.isEmpty() ? null : targets.get(0);
    }

    private List<Player> findTargets(Skeleton skeleton) {
        List<Player> targets = new ArrayList<>();
        double maxDistSq = TRIGGER_RANGE * TRIGGER_RANGE;
        for (Player player : skeleton.getWorld().getPlayers()) {
            if (!isValidTarget(player))
                continue;
            double distSq = player.getLocation().distanceSquared(skeleton.getLocation());
            if (distSq > maxDistSq)
                continue;
            targets.add(player);
        }
        targets.sort((a, b) -> Double.compare(
                a.getLocation().distanceSquared(skeleton.getLocation()),
                b.getLocation().distanceSquared(skeleton.getLocation())
        ));
        return targets;
    }

    private boolean isValidTarget(Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR;
    }

    private TrackLine buildTrackLine(Location center, boolean alongX) {
        World world = center.getWorld();
        if (world == null)
            return null;

        Location baseGround = findGround(world, center.getBlockX(), center.getBlockY(), center.getBlockZ());
        if (baseGround == null)
            return null;

        List<Location> negative = new ArrayList<>();
        List<Location> positive = new ArrayList<>();
        int baseX = baseGround.getBlockX();
        int baseY = baseGround.getBlockY();
        int baseZ = baseGround.getBlockZ();

        for (int i = 0; i <= MAX_SCAN; i++) {
            int x = baseX + (alongX ? i : 0);
            int z = baseZ + (alongX ? 0 : i);
            if (!isTrackCellClear(world, x, baseY, z))
                break;
            positive.add(new Location(world, x, baseY, z));
        }
        for (int i = 1; i <= MAX_SCAN; i++) {
            int x = baseX - (alongX ? i : 0);
            int z = baseZ - (alongX ? 0 : i);
            if (!isTrackCellClear(world, x, baseY, z))
                break;
            negative.add(new Location(world, x, baseY, z));
        }

        List<Location> points = new ArrayList<>();
        for (int i = negative.size() - 1; i >= 0; i--) {
            points.add(negative.get(i));
        }
        points.addAll(positive);
        return new TrackLine(points, alongX, baseY);
    }

    private Location findGround(World world, int x, int baseY, int z) {
        int minY = Math.max(world.getMinHeight() + 1, baseY - 6);
        int maxY = Math.min(world.getMaxHeight() - 2, baseY + 6);
        for (int y = maxY; y >= minY; y--) {
            Block ground = world.getBlockAt(x, y - 1, z);
            Block body = world.getBlockAt(x, y, z);
            Block head = world.getBlockAt(x, y + 1, z);
            if (ground.getType().isSolid() && body.isPassable() && head.isPassable()) {
                return new Location(world, x, y, z);
            }
        }
        return null;
    }

    private boolean isTrackCellClear(World world, int x, int baseY, int z) {
        Block ground = world.getBlockAt(x, baseY - 1, z);
        if (!ground.getType().isSolid())
            return false;
        for (int y = baseY; y <= baseY + 2; y++) {
            if (!world.getBlockAt(x, y, z).isPassable())
                return false;
        }
        return true;
    }

    private void spawnTrackDisplays(World world, TrackLine line, List<Entity> spawned) {
        BlockData railData = Material.RAIL.createBlockData();
        Quaternionf railRotation = line.alongX()
                ? new Quaternionf().rotateY((float) Math.toRadians(90.0))
                : new Quaternionf();
        for (Location point : line.points()) {
            Location loc = point.clone().add(0.5, line.baseY() - point.getY() + 0.02, 0.5);
            BlockDisplay rail = world.spawn(loc, BlockDisplay.class, display -> {
                display.setBlock(railData);
                display.setBillboard(Display.Billboard.FIXED);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setPersistent(false);
                display.setTransformation(new Transformation(
                        new Vector3f(-0.5f, 0f, -0.5f),
                        railRotation,
                        new Vector3f(1f, 1f, 1f),
                        new Quaternionf()));
            });
            spawned.add(rail);
        }
    }

    private Location cartLocation(Location point, int baseY) {
        return point.clone().add(0.5, baseY - point.getY() - 0.05, 0.5);
    }

    private Player findHitPlayer(World world, Location loc) {
        for (Entity entity : world.getNearbyEntities(loc, HIT_RADIUS, HIT_RADIUS, HIT_RADIUS, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!isValidTarget(player))
                continue;
            if (player.getLocation().distanceSquared(loc) <= HIT_RADIUS * HIT_RADIUS)
                return player;
        }
        return null;
    }

    private void explode(MonsterInstance inst, World world, Location loc) {
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.25f, 0.9f);
        world.playSound(loc, Sound.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 0.7f, 0.7f);
        world.spawnParticle(Particle.EXPLOSION, loc, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.FLAME, loc, 28, 0.45, 0.45, 0.45, 0.04);
        world.spawnParticle(Particle.SMOKE, loc, 36, 0.5, 0.5, 0.5, 0.03);
        world.spawnParticle(Particle.BLOCK, loc, 20, 0.35, 0.35, 0.35, Material.TNT.createBlockData());

        for (Entity entity : world.getNearbyEntities(loc, EXPLOSION_RADIUS, EXPLOSION_RADIUS, EXPLOSION_RADIUS, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!isValidTarget(player))
                continue;
            if (player.getLocation().distanceSquared(loc) > EXPLOSION_RADIUS * EXPLOSION_RADIUS)
                continue;
            damagePlayerMaxHealth(inst, player, maxHealthDamage);
        }
        world.createExplosion(loc.getX(), loc.getY(), loc.getZ(), 0.0f, false, false);
    }

    private void cleanup(List<Entity> spawned) {
        for (Entity entity : spawned) {
            if (entity == null)
                continue;
            activeCarts.remove(entity.getUniqueId());
            if (entity.isValid())
                entity.remove();
        }
    }

    private void lookAt(Skeleton skeleton, Location target) {
        Vector dir = target.toVector().subtract(skeleton.getEyeLocation().toVector());
        if (dir.lengthSquared() <= 0.0001)
            return;
        Location loc = skeleton.getLocation();
        loc.setDirection(dir.normalize());
        skeleton.teleport(loc);
    }

    private record TrackLine(List<Location> points, boolean alongX, int baseY) {
    }
}
