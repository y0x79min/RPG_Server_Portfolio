package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CreakingEyeblossomSnareSkill implements MonsterSkill, Listener {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 5L;   // 5초
    private static final long CAST_TICKS = 60L;            // 1초 캐스팅 락
    private static final long DEPLOY_DELAY_TICKS = 16L;    // 0.8초, 여기만 바꾸면 됨

    private static final double TRIGGER_PLAYER_RANGE = 10.0;      // 발동 시점 기준 플레이어 수집 범위
    private static final double RANDOM_FLOWER_RADIUS = 10.0;       // 고정 위치 기준 랜덤 꽃 반경
    private static final int FLOWERS_PER_PLAYER = 4;              // 1고정 + 3랜덤
    private static final long FLOWER_LIFETIME_TICKS = 20L * 4L;   // 4초 유지

    private static final long LOOK_UP_TICKS = 20L * 1L;           // 3초간 하늘 보기
    private static final float FORCED_LOOK_UP_PITCH = -90.0f;     // 하늘

    private static final int Y_SEARCH_UP = 4;
    private static final int Y_SEARCH_DOWN = 2;

    private static final Material FLOWER_MATERIAL = Material.OPEN_EYEBLOSSOM;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, CastSequence> activeByCaster = new HashMap<>();
    private final Map<UUID, Long> forcedLookUntil = new HashMap<>();

    public CreakingEyeblossomSnareSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
        forcedLookUntil.clear();

        for (CastSequence seq : activeByCaster.values()) {
            seq.cleanup(true);
        }
        activeByCaster.clear();
        prevAi.clear();
    }

    @Override
    public String getId() {
        return "creaking_eyeblossom_snare";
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
        if (ThreadLocalRandom.current().nextDouble() > 0.20) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creaking creaking)) return false;
        if (!isCasterValid(creaking)) return false;

        LivingEntity target = getCurrentTarget(creaking);
        return target instanceof Player player && isValidPlayer(creaking, player);
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creaking creaking)) return;
        if (!isCasterValid(creaking)) return;

        LivingEntity targetEntity = getCurrentTarget(creaking);
        if (!(targetEntity instanceof Player target)) return;
        if (!isValidPlayer(creaking, target)) return;

        CastSequence old = activeByCaster.remove(creaking.getUniqueId());
        if (old != null) {
            old.cleanup(true);
        }

        lockCaster(creaking);
        faceTargetFlat(creaking, target.getLocation().clone().add(0, 1.0, 0));

        CastSequence seq = new CastSequence(inst, creaking, target);
        activeByCaster.put(creaking.getUniqueId(), seq);
        seq.start();
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creaking creaking)) return;

        CastSequence seq = activeByCaster.get(creaking.getUniqueId());
        if (seq != null) {
            seq.onCastWindowEnded();
        } else {
            restoreCaster(creaking);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Long until = forcedLookUntil.get(player.getUniqueId());
        if (until == null) return;

        long now = player.getWorld().getGameTime();
        if (now >= until) {
            forcedLookUntil.remove(player.getUniqueId());
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;

        if (to.getPitch() != FORCED_LOOK_UP_PITCH) {
            Location fixed = to.clone();
            fixed.setPitch(FORCED_LOOK_UP_PITCH);
            event.setTo(fixed);
        }
    }

    private void forceLookUp(Player player) {
        if (player == null || !player.isOnline() || player.isDead()) return;

        long until = player.getWorld().getGameTime() + LOOK_UP_TICKS;
        forcedLookUntil.put(player.getUniqueId(), until);

        try {
            player.setRotation(player.getLocation().getYaw(), FORCED_LOOK_UP_PITCH);
        } catch (Throwable ignored) {
            try {
                Location loc = player.getLocation().clone();
                loc.setPitch(FORCED_LOOK_UP_PITCH);
                player.teleport(loc);
            } catch (Throwable ignored2) {
            }
        }
    }

    private final class CastSequence {
        private final MonsterInstance inst;
        private final Creaking real;
        private final Player mainTarget;
        private final World world;

        private final List<PlayerSnapshot> snapshots = new ArrayList<>();
        private final List<FlowerTrap> traps = new ArrayList<>();

        private BukkitTask windupParticleTask;
        private BukkitTask deployTask;
        private BukkitTask flowerExpireTask;
        private BukkitTask trapCheckTask;

        private boolean deployed = false;
        private boolean cleaned = false;
        private boolean castWindowEnded = false;

        private CastSequence(MonsterInstance inst, Creaking real, Player mainTarget) {
            this.inst = inst;
            this.real = real;
            this.mainTarget = mainTarget;
            this.world = real.getWorld();
        }

        private void start() {
            captureNearbyPlayers();

            playWindupEffects();

            deployTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (cleaned) return;
                if (!isCasterValid(real)) {
                    cleanup(true);
                    return;
                }

                deployFlowers();
            }, DEPLOY_DELAY_TICKS);
        }

        private void onCastWindowEnded() {
            castWindowEnded = true;
            if (isCasterValid(real)) {
                restoreCaster(real);
            }

            if (deployed) {
                activeByCaster.remove(real.getUniqueId());
            }
        }

        private void captureNearbyPlayers() {
            snapshots.clear();

            Location center = real.getLocation();
            double maxDistSq = TRIGGER_PLAYER_RANGE * TRIGGER_PLAYER_RANGE;

            for (Player player : world.getPlayers()) {
                if (!isValidPlayer(real, player)) continue;
                if (player.getLocation().distanceSquared(center) > maxDistSq) continue;

                snapshots.add(new PlayerSnapshot(
                        player.getUniqueId(),
                        player.getLocation().clone()
                ));
            }
        }

        private void playWindupEffects() {
            world.playSound(real.getLocation(), Sound.ITEM_BONE_MEAL_USE, SoundCategory.HOSTILE, 1.0f, 0.9f);
            world.playSound(real.getLocation(), Sound.BLOCK_MOSS_BREAK, SoundCategory.HOSTILE, 0.8f, 1.4f);

            windupParticleTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (cleaned) return;
                if (!isCasterValid(real)) return;

                Location head = real.getLocation().clone().add(0, 1.9, 0);

                world.spawnParticle(Particle.HAPPY_VILLAGER, head, 8, 0.22, 0.16, 0.22, 0.02);
                world.spawnParticle(Particle.WAX_ON, head, 4, 0.18, 0.12, 0.18, 0.01);
                world.spawnParticle(Particle.COMPOSTER, head, 5, 0.24, 0.14, 0.24, 0.01);
            }, 0L, 1L);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (windupParticleTask != null) {
                    windupParticleTask.cancel();
                    windupParticleTask = null;
                }
            }, 10L); // 0.5초
        }

        private void deployFlowers() {
            if (deployed) return;
            deployed = true;

            if (!snapshots.isEmpty()) {
                world.playSound(real.getLocation(), Sound.BLOCK_GRASS_PLACE, SoundCategory.HOSTILE, 1.0f, 1.1f);
                world.playSound(real.getLocation(), Sound.BLOCK_AZALEA_LEAVES_PLACE, SoundCategory.HOSTILE, 0.9f, 1.15f);
            }

            for (PlayerSnapshot snapshot : snapshots) {
                spawnGuaranteedFlower(snapshot.lockedLocation);

                for (int i = 1; i < FLOWERS_PER_PLAYER; i++) {
                    spawnRandomFlowerAround(snapshot.lockedLocation);
                }
            }

            if (!traps.isEmpty()) {
                startTrapDetection();

                flowerExpireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    cleanup(false);
                }, FLOWER_LIFETIME_TICKS);
            }

            if (castWindowEnded) {
                activeByCaster.remove(real.getUniqueId());
            }
        }

        private void startTrapDetection() {
            if (trapCheckTask != null) {
                trapCheckTask.cancel();
            }

            trapCheckTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (cleaned) return;

                Iterator<FlowerTrap> iterator = traps.iterator();
                while (iterator.hasNext()) {
                    FlowerTrap trap = iterator.next();

                    if (!trap.active) {
                        iterator.remove();
                        continue;
                    }

                    Player victim = findTriggeredPlayer(trap);
                    if (victim == null) continue;

                    triggerTrap(trap, victim);
                    iterator.remove();
                }
            }, 0L, 1L);
        }

        private Player findTriggeredPlayer(FlowerTrap trap) {
            for (Player player : world.getPlayers()) {
                if (!isValidPlayer(real, player)) continue;

                Location feet = player.getLocation();
                int px = feet.getBlockX();
                int py = feet.getBlockY();
                int pz = feet.getBlockZ();

                if (px == trap.x && py == trap.y && pz == trap.z) {
                    return player;
                }
            }
            return null;
        }

        private void triggerTrap(FlowerTrap trap, Player victim) {
            if (!trap.active) return;
            trap.active = false;

            restoreTrapBlock(trap);

            Location hitLoc = new Location(world, trap.x + 0.5, trap.y + 0.15, trap.z + 0.5);

            world.spawnParticle(Particle.SPORE_BLOSSOM_AIR, hitLoc, 12, 0.2, 0.15, 0.2, 0.01);
            world.spawnParticle(Particle.HAPPY_VILLAGER, hitLoc, 10, 0.2, 0.15, 0.2, 0.02);
            world.playSound(hitLoc, Sound.BLOCK_BIG_DRIPLEAF_TILT_DOWN, SoundCategory.HOSTILE, 1.0f, 0.85f);
            world.playSound(hitLoc, Sound.BLOCK_SPORE_BLOSSOM_BREAK, SoundCategory.HOSTILE, 0.7f, 1.2f);

            double damage = getSkillDamage(inst);
            damagePlayer(inst, victim, damage);

            forceLookUp(victim);
        }

        private double getSkillDamage(MonsterInstance inst) {
            try {
                double atk = inst.getStats().getAttack();
                return Math.max(1.0, atk);
            } catch (Throwable ignored) {
                return 1.0;
            }
        }

        private void spawnGuaranteedFlower(Location locked) {
            Location place = findFlowerPlacement(locked);
            if (place == null) return;

            placeFlower(place);
        }

        private void spawnRandomFlowerAround(Location locked) {
            for (int i = 0; i < 12; i++) {
                double angle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
                double radius = ThreadLocalRandom.current().nextDouble(1.0, RANDOM_FLOWER_RADIUS);

                double x = locked.getX() + Math.cos(angle) * radius;
                double z = locked.getZ() + Math.sin(angle) * radius;

                Location candidate = findFlowerPlacement(new Location(world, x, locked.getY(), z));
                if (candidate == null) continue;

                if (isTooCloseToExistingTrap(candidate, 1.25)) continue;

                placeFlower(candidate);
                return;
            }
        }

        private boolean isTooCloseToExistingTrap(Location loc, double minDist) {
            double minDistSq = minDist * minDist;

            for (FlowerTrap trap : traps) {
                if (!trap.active) continue;

                double dx = (trap.x + 0.5) - loc.getX();
                double dz = (trap.z + 0.5) - loc.getZ();
                double distSq = dx * dx + dz * dz;

                if (distSq < minDistSq) {
                    return true;
                }
            }
            return false;
        }

        private Location findFlowerPlacement(Location preferred) {
            int bx = preferred.getBlockX();
            int bz = preferred.getBlockZ();
            int baseY = preferred.getBlockY();

            int minWorldY = world.getMinHeight() + 1;
            int maxWorldY = world.getMaxHeight() - 2;

            Location same = tryFlowerAt(bx, baseY, bz);
            if (same != null) return same;

            for (int dy = 1; dy <= Y_SEARCH_UP; dy++) {
                int y = baseY + dy;
                if (y < minWorldY || y > maxWorldY) continue;

                Location up = tryFlowerAt(bx, y, bz);
                if (up != null) return up;
            }

            for (int dy = 1; dy <= Y_SEARCH_DOWN; dy++) {
                int y = baseY - dy;
                if (y < minWorldY || y > maxWorldY) continue;

                Location down = tryFlowerAt(bx, y, bz);
                if (down != null) return down;
            }

            return null;
        }

        private Location tryFlowerAt(int bx, int y, int bz) {
            Block ground = world.getBlockAt(bx, y - 1, bz);
            Block feet = world.getBlockAt(bx, y, bz);

            if (!ground.getType().isSolid()) return null;
            if (!isReplaceable(feet)) return null;

            return new Location(world, bx + 0.5, y, bz + 0.5);
        }

        private boolean isReplaceable(Block block) {
            Material type = block.getType();

            if (type.isAir()) return true;
            if (type == Material.SHORT_GRASS) return true;
            if (type == Material.TALL_GRASS) return true;
            if (type == Material.FERN) return true;
            if (type == Material.LARGE_FERN) return true;
            if (type == Material.VINE) return true;

            return false;
        }

        private void placeFlower(Location loc) {
            int bx = loc.getBlockX();
            int by = loc.getBlockY();
            int bz = loc.getBlockZ();

            Block block = world.getBlockAt(bx, by, bz);
            Material oldType = block.getType();
            BlockData oldData = block.getBlockData().clone();

            block.setType(FLOWER_MATERIAL, false);

            FlowerTrap trap = new FlowerTrap(bx, by, bz, oldType, oldData);
            traps.add(trap);

            Location fx = new Location(world, bx + 0.5, by + 0.2, bz + 0.5);
            world.spawnParticle(Particle.HAPPY_VILLAGER, fx, 6, 0.16, 0.06, 0.16, 0.01);
            world.spawnParticle(Particle.COMPOSTER, fx, 4, 0.14, 0.05, 0.14, 0.01);

            world.playSound(block.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.NEUTRAL, 0.9f, 1.15f);
        }

        private void restoreTrapBlock(FlowerTrap trap) {
            Block block = world.getBlockAt(trap.x, trap.y, trap.z);
            if (block.getType() == FLOWER_MATERIAL) {
                block.setBlockData(trap.oldData.clone(), false);
            }
        }

        private void cleanup(boolean restoreCasterAlso) {
            if (cleaned) return;
            cleaned = true;

            if (windupParticleTask != null) windupParticleTask.cancel();
            if (deployTask != null) deployTask.cancel();
            if (flowerExpireTask != null) flowerExpireTask.cancel();
            if (trapCheckTask != null) trapCheckTask.cancel();

            for (FlowerTrap trap : traps) {
                if (trap.active) {
                    restoreTrapBlock(trap);
                    trap.active = false;
                }
            }
            traps.clear();

            if (restoreCasterAlso && isCasterValid(real)) {
                restoreCaster(real);
            }

            if (!deployed || castWindowEnded) {
                activeByCaster.remove(real.getUniqueId());
            }
        }
    }

    private LivingEntity getCurrentTarget(Creaking creaking) {
        if (creaking instanceof Mob mob) {
            return mob.getTarget();
        }
        return null;
    }

    private boolean isCasterValid(Creaking creaking) {
        return creaking != null && creaking.isValid() && !creaking.isDead();
    }

    private boolean isValidPlayer(Creaking creaking, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(creaking.getWorld());
    }

    private void lockCaster(Creaking creaking) {
        if (!(creaking instanceof Mob mob)) return;

        UUID id = creaking.getUniqueId();
        prevAi.put(id, mob.hasAI());

        mob.setAI(false);
        mob.setAware(false);
        creaking.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(Creaking creaking) {
        if (!(creaking instanceof Mob mob)) return;

        UUID id = creaking.getUniqueId();
        Boolean oldAi = prevAi.remove(id);

        mob.setAI(oldAi != null ? oldAi : true);
        mob.setAware(true);
        creaking.setVelocity(new Vector(0, 0, 0));
    }

    private void faceTargetFlat(LivingEntity caster, Location target) {
        Location loc = caster.getLocation().clone();
        loc.setYaw(computeYawTowards(loc, target));
        loc.setPitch(0.0f);
        caster.teleport(loc);
    }

    private float computeYawTowards(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static final class PlayerSnapshot {
        private final UUID playerId;
        private final Location lockedLocation;

        private PlayerSnapshot(UUID playerId, Location lockedLocation) {
            this.playerId = playerId;
            this.lockedLocation = lockedLocation;
        }
    }

    private static final class FlowerTrap {
        private final int x;
        private final int y;
        private final int z;
        private final Material oldType;
        private final BlockData oldData;

        private boolean active = true;

        private FlowerTrap(int x, int y, int z, Material oldType, BlockData oldData) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.oldType = oldType;
            this.oldData = oldData;
        }
    }
}
