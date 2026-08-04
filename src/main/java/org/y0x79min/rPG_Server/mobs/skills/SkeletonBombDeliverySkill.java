package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class SkeletonBombDeliverySkill implements MonsterSkill, Listener {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 10L;   // 10초
    private static final long CAST_TICKS = 20L * 3L;        // 총 3초
    private static final long PREP_TICKS = 20L;             // 준비 1초
    private static final long RELEASE_TICK = 20L;           // 1초 후 전개

    private static final double TRIGGER_RANGE = 13.0;
    private static final int TRACK_LENGTH = 10;
    private static final int TRACK_HALF_WIDTH = 1;          // 총 3칸
    private static final int TRACK_HEIGHT = 3;              // 위 3칸
    private static final double CART_STEP = 0.32;           // 1틱 이동량
    private static final double CART_HIT_RADIUS = 1.2;
    private static final double CART_EXPLOSION_RADIUS = 2.25;
    private static final long MAX_SEQUENCE_TICKS = 20L * 8L;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, DeliverySequence> activeSequences = new HashMap<>();

    public SkeletonBombDeliverySkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
    }

    @Override
    public String getId() {
        return "skeleton_bomb_delivery";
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
        if (!(le instanceof Skeleton skeleton)) return false;
        if (!skeleton.isValid() || skeleton.isDead()) return false;

        LivingEntity target = skeleton.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        if (!player.getWorld().equals(skeleton.getWorld())) return false;

        return skeleton.getLocation().distanceSquared(player.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Skeleton skeleton)) return;
        if (!skeleton.isValid() || skeleton.isDead()) return;

        LivingEntity target = skeleton.getTarget();
        if (!(target instanceof Player)) return;

        cancelCastTask(skeleton.getUniqueId());

        if (skeleton instanceof Mob mob) {
            prevAi.put(skeleton.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        skeleton.setVelocity(new Vector(0, 0, 0));

        World world = skeleton.getWorld();

        BukkitRunnable task = new BukkitRunnable() {
            long tick = 0;
            boolean released = false;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead()) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                skeleton.setVelocity(new Vector(0, 0, 0));

                LivingEntity currentTarget = skeleton.getTarget();
                Player liveTarget = null;
                if (currentTarget instanceof Player p
                        && p.isOnline()
                        && !p.isDead()
                        && p.getGameMode() != GameMode.SPECTATOR
                        && p.getWorld().equals(skeleton.getWorld())) {
                    liveTarget = p;
                }

                if (tick < PREP_TICKS) {
                    playPrepEffect(skeleton, tick);

                    Location loc = skeleton.getLocation().clone();
                    loc.setPitch(-55f);
                    skeleton.teleport(loc);

                    if (tick % 6 == 0) {
                        world.playSound(
                                skeleton.getLocation(),
                                Sound.ENTITY_PARROT_IMITATE_CREEPER,
                                SoundCategory.HOSTILE,
                                0.8f,
                                1.7f
                        );
                    }
                    if (tick % 10 == 0) {
                        world.playSound(
                                skeleton.getLocation(),
                                Sound.ENTITY_ARROW_HIT_PLAYER,
                                SoundCategory.HOSTILE,
                                0.35f,
                                1.9f
                        );
                    }
                }

                if (!released && tick >= RELEASE_TICK) {
                    released = true;

                    if (liveTarget != null) {
                        startBombDelivery(inst, skeleton, liveTarget);
                    }

                    world.playSound(
                            skeleton.getLocation(),
                            Sound.ENTITY_MINECART_RIDING,
                            SoundCategory.HOSTILE,
                            1.2f,
                            0.75f
                    );
                    world.playSound(
                            skeleton.getLocation(),
                            Sound.BLOCK_IRON_TRAPDOOR_OPEN,
                            SoundCategory.HOSTILE,
                            0.85f,
                            0.9f
                    );
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(skeleton);
                    cancel();
                    return;
                }

                tick++;
            }
        };

        int taskId = task.runTaskTimer(plugin, 0L, 1L).getTaskId();
        castTasks.put(skeleton.getUniqueId(), taskId);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 처리 onCastStart 내부 타이머에서 수행
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le == null) return;

        cancelCastTask(le.getUniqueId());

        if (le instanceof Skeleton skeleton) {
            restoreAI(skeleton);
        }
    }

    private void startBombDelivery(MonsterInstance inst, Skeleton skeleton, Player target) {
        UUID casterId = skeleton.getUniqueId();

        DeliverySequence old = activeSequences.remove(casterId);
        if (old != null) {
            old.cleanup(true);
        }

        DeliverySequence seq = new DeliverySequence(plugin, inst, skeleton, target);
        activeSequences.put(casterId, seq);
        seq.start();
    }

    private void playPrepEffect(Skeleton skeleton, long tick) {
        World world = skeleton.getWorld();
        Location head = skeleton.getEyeLocation().clone();

        world.spawnParticle(Particle.CLOUD, head, 3, 0.08, 0.08, 0.08, 0.01);
        world.spawnParticle(Particle.CRIT, head, 2, 0.06, 0.06, 0.06, 0.01);

        if (tick % 4 == 0) {
            Vector dir = skeleton.getLocation().getDirection().clone().normalize();
            Location front = head.clone().add(dir.multiply(0.35));
            world.spawnParticle(Particle.SMOKE, front, 4, 0.06, 0.06, 0.06, 0.015);
        }

        if (tick % 5 == 0) {
            world.playSound(
                    skeleton.getLocation(),
                    Sound.ENTITY_VILLAGER_WORK_CARTOGRAPHER,
                    SoundCategory.HOSTILE,
                    0.5f,
                    1.8f
            );
        }
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castTasks.remove(casterId);
        if (oldTaskId != null) {
            Bukkit.getScheduler().cancelTask(oldTaskId);
        }
    }

    private void restoreAI(Skeleton skeleton) {
        if (!(skeleton instanceof Mob mob)) return;

        Boolean old = prevAi.remove(skeleton.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }

    private static final class BlockKey {
        private final World world;
        private final int x;
        private final int y;
        private final int z;

        private BlockKey(World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private Block getBlock() {
            return world.getBlockAt(x, y, z);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BlockKey other)) return false;
            return x == other.x && y == other.y && z == other.z && Objects.equals(world, other.world);
        }

        @Override
        public int hashCode() {
            return Objects.hash(world, x, y, z);
        }
    }

    private static final class CartLane {
        private final Vector forward;
        private final Vector side;
        private final Location start;
        private final List<BlockDisplay> railDisplays = new ArrayList<>();
        private ExplosiveMinecart cart;
        private boolean exploded = false;

        private CartLane(Vector forward, Vector side, Location start) {
            this.forward = forward;
            this.side = side;
            this.start = start;
        }
    }

    private final class DeliverySequence {
        private final Plugin plugin;
        private final MonsterInstance inst;
        private final Skeleton skeleton;
        private final Player target;
        private final World world;

        private final Map<BlockKey, BlockData> originalBlocks = new LinkedHashMap<>();
        private final List<CartLane> lanes = new ArrayList<>();
        private final List<Entity> spawnedEntities = new ArrayList<>();

        private BukkitRunnable runner;
        private Location center;
        private int baseY;
        private long livedTicks = 0;
        private boolean cleaned = false;

        private DeliverySequence(Plugin plugin, MonsterInstance inst, Skeleton skeleton, Player target) {
            this.plugin = plugin;
            this.inst = inst;
            this.skeleton = skeleton;
            this.target = target;
            this.world = target.getWorld();
        }

        private void start() {
            if (!target.isOnline() || target.isDead()) return;

            this.center = target.getLocation().getBlock().getLocation().clone().add(0.5, 0, 0.5);
            this.baseY = target.getLocation().getBlockY() - 1;

            buildCorridors();
            spawnDisplaysAndCarts();
            playDeployEffects();
            runMovement();
        }

        private void buildCorridors() {
            Vector[] forwards = new Vector[] {
                    new Vector(1, 0, 0),
                    new Vector(-1, 0, 0),
                    new Vector(0, 0, 1),
                    new Vector(0, 0, -1)
            };

            for (Vector forward : forwards) {
                Vector side = perpendicular(forward);
                Location laneStart = center.clone().add(forward.clone().multiply(TRACK_LENGTH));
                CartLane lane = new CartLane(forward.clone(), side, laneStart);
                lanes.add(lane);

                for (int step = 1; step <= TRACK_LENGTH; step++) {
                    Location stepCenter = center.clone().add(forward.clone().multiply(step));

                    for (int w = -TRACK_HALF_WIDTH; w <= TRACK_HALF_WIDTH; w++) {
                        Location floorLoc = stepCenter.clone().add(side.clone().multiply(w));
                        replaceBlock(floorLoc.getBlockX(), baseY, floorLoc.getBlockZ(), Material.ORANGE_TERRACOTTA.createBlockData());
                    }

                    for (int w = -TRACK_HALF_WIDTH; w <= TRACK_HALF_WIDTH; w++) {
                        for (int h = 1; h <= TRACK_HEIGHT; h++) {
                            Location bodyLoc = stepCenter.clone().add(side.clone().multiply(w));
                            Block block = world.getBlockAt(bodyLoc.getBlockX(), baseY + h, bodyLoc.getBlockZ());
                            if (!block.getType().isAir()) {
                                replaceBlock(bodyLoc.getBlockX(), baseY + h, bodyLoc.getBlockZ(), Material.BARRIER.createBlockData());
                            }
                        }
                    }
                }
            }
        }

        private void replaceBlock(int x, int y, int z, BlockData newData) {
            BlockKey key = new BlockKey(world, x, y, z);
            if (!originalBlocks.containsKey(key)) {
                originalBlocks.put(key, key.getBlock().getBlockData().clone());
            }
            key.getBlock().setBlockData(newData, false);
        }

        private void restoreBlocks() {
            for (Map.Entry<BlockKey, BlockData> entry : originalBlocks.entrySet()) {
                Block block = entry.getKey().getBlock();
                block.setBlockData(entry.getValue(), false);
            }
            originalBlocks.clear();
        }

        private void spawnDisplaysAndCarts() {
            BlockData railData = Material.RAIL.createBlockData();

            for (CartLane lane : lanes) {
                for (int step = 1; step <= TRACK_LENGTH; step++) {
                    Location pos = center.clone().add(lane.forward.clone().multiply(step));
                    Location railLoc = pos.clone().add(0, baseY - pos.getY() + 1.02, 0);

                    BlockDisplay rail = world.spawn(railLoc, BlockDisplay.class, display -> {
                        display.setBlock(railData);
                        display.setInterpolationDuration(0);
                        display.setInterpolationDelay(0);
                        display.setPersistent(false);
                        display.setBillboard(Display.Billboard.FIXED);
                        display.setTransformation(new Transformation(
                                new Vector3f(-0.5f, 0f, -0.5f),
                                new Quaternionf(),
                                new Vector3f(1f, 1f, 1f),
                                new Quaternionf()
                        ));
                    });

                    lane.railDisplays.add(rail);
                    spawnedEntities.add(rail);
                }

                Location cartSpawn = lane.start.clone().add(0, baseY - lane.start.getY() + 0.95, 0);
                ExplosiveMinecart cart = world.spawn(cartSpawn, ExplosiveMinecart.class, minecart -> {
                    minecart.setPersistent(false);
                    minecart.setGravity(false);
                    minecart.setInvulnerable(true);
                    minecart.setSilent(true);
                    minecart.setDisplayBlockData(Material.TNT.createBlockData());
                    minecart.setDisplayBlockOffset(5);
                    minecart.setMaxSpeed(0);
                    minecart.setVelocity(new Vector(0, 0, 0));
                });

                lane.cart = cart;
                spawnedEntities.add(cart);
            }
        }

        private void playDeployEffects() {
            world.playSound(center, Sound.ENTITY_MINECART_RIDING, SoundCategory.HOSTILE, 1.2f, 0.7f);
            world.playSound(center, Sound.BLOCK_ANVIL_PLACE, SoundCategory.HOSTILE, 0.7f, 1.35f);
            world.spawnParticle(Particle.BLOCK, center.clone().add(0, 1.0, 0), 40, 1.8, 0.2, 1.8, Material.ORANGE_TERRACOTTA.createBlockData());
            world.spawnParticle(Particle.SMOKE, center.clone().add(0, 1.0, 0), 24, 1.5, 0.2, 1.5, 0.02);
        }

        private void runMovement() {
            runner = new BukkitRunnable() {
                @Override
                public void run() {
                    if (cleaned) {
                        cancel();
                        return;
                    }

                    livedTicks++;

                    if (!skeleton.isValid() || skeleton.isDead()) {
                        cleanup(true);
                        cancel();
                        return;
                    }

                    if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                        explodeRemainingAtCenter();
                        cleanup(true);
                        cancel();
                        return;
                    }

                    int aliveCount = 0;
                    for (CartLane lane : lanes) {
                        if (lane.exploded) continue;
                        if (lane.cart == null || !lane.cart.isValid() || lane.cart.isDead()) {
                            lane.exploded = true;
                            continue;
                        }

                        aliveCount++;

                        Location current = lane.cart.getLocation();
                        Vector toCenter = center.clone().add(0, 0.0, 0).toVector().subtract(current.toVector());
                        double dist = toCenter.length();

                        if (dist <= CART_STEP + 0.15) {
                            explodeLane(lane, current);
                            continue;
                        }

                        Vector move = toCenter.normalize().multiply(CART_STEP);
                        Location next = current.clone().add(move);
                        lane.cart.teleport(next);

                        world.spawnParticle(Particle.SMOKE, next, 2, 0.08, 0.05, 0.08, 0.01);
                        if (livedTicks % 4 == 0) {
                            world.playSound(next, Sound.ENTITY_MINECART_RIDING, SoundCategory.HOSTILE, 0.45f, 0.9f);
                        }

                        if (target.getLocation().distanceSquared(next) <= CART_HIT_RADIUS * CART_HIT_RADIUS) {
                            explodeLane(lane, next);
                        }
                    }

                    if (aliveCount <= 0 || livedTicks >= MAX_SEQUENCE_TICKS) {
                        cleanup(true);
                        cancel();
                    }
                }
            };

            runner.runTaskTimer(plugin, 0L, 1L);
        }

        private void explodeLane(CartLane lane, Location loc) {
            if (lane.exploded) return;
            lane.exploded = true;

            if (lane.cart != null && lane.cart.isValid()) {
                lane.cart.remove();
            }

            world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.1f, 1.0f);
            world.playSound(loc, Sound.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 0.6f, 0.7f);
            world.spawnParticle(Particle.EXPLOSION, loc, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.FLAME, loc, 20, 0.35, 0.35, 0.35, 0.02);
            world.spawnParticle(Particle.SMOKE, loc, 28, 0.45, 0.45, 0.45, 0.03);
            world.spawnParticle(Particle.BLOCK, loc, 18, 0.3, 0.3, 0.3, Material.TNT.createBlockData());

            double damage = inst.getStats().getAttack();

            for (Entity e : world.getNearbyEntities(loc, CART_EXPLOSION_RADIUS, CART_EXPLOSION_RADIUS, CART_EXPLOSION_RADIUS, ent -> ent instanceof Player)) {
                Player player = (Player) e;
                if (!player.isOnline() || player.isDead()) continue;
                if (player.getGameMode() == GameMode.SPECTATOR) continue;

                if (player.getLocation().distanceSquared(loc) <= CART_EXPLOSION_RADIUS * CART_EXPLOSION_RADIUS) {
                    damagePlayer(inst, player, damage);

                    Vector knock = player.getLocation().toVector().subtract(loc.toVector());
                    if (knock.lengthSquared() > 0.0001) {
                        knock.normalize().multiply(0.55).setY(0.25);
                        player.setVelocity(player.getVelocity().add(knock));
                    }
                }
            }

            world.createExplosion(loc.getX(), loc.getY(), loc.getZ(), 0.0f, false, false);
        }

        private void explodeRemainingAtCenter() {
            Location loc = center.clone().add(0, 0.95, 0);
            for (CartLane lane : lanes) {
                if (!lane.exploded) {
                    explodeLane(lane, loc);
                }
            }
        }

        private void cleanup(boolean removeFromActiveMap) {
            if (cleaned) return;
            cleaned = true;

            if (runner != null) {
                runner.cancel();
                runner = null;
            }

            for (Entity entity : spawnedEntities) {
                if (entity != null && entity.isValid()) {
                    entity.remove();
                }
            }
            spawnedEntities.clear();

            restoreBlocks();

            if (removeFromActiveMap) {
                activeSequences.remove(skeleton.getUniqueId());
            }
        }

        private Vector perpendicular(Vector forward) {
            if (Math.abs(forward.getX()) > 0.5) {
                return new Vector(0, 0, 1);
            }
            return new Vector(1, 0, 0);
        }
    }
}
