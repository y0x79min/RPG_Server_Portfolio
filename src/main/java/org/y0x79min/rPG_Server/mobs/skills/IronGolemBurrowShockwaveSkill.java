package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class IronGolemBurrowShockwaveSkill implements MonsterSkill, Listener {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_TICKS = 80L;
    private static final long PREP_TICKS = 20L;

    private static final double CAST_RANGE = 15.0;
    private static final double MIN_SHOCKWAVE_DISTANCE = 10.0;
    private static final long ATTACKER_MEMORY_MILLIS = 20_000L;

    private static final double SHOCKWAVE_SPACING = 1.5;
    private static final long SHOCKWAVE_STEP_DELAY = 3L;
    private static final double HIT_RADIUS = 1.4;
    private static final double HIT_HEIGHT = 2.5;

    private static final double LAUNCH_HORIZONTAL = 0.35;
    private static final double LAUNCH_VERTICAL = 1.9;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> recentAttackers = new HashMap<>();

    public IronGolemBurrowShockwaveSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
    }

    @Override
    public String getId() {
        return "iron_golem_burrow_shockwave";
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
        if (ThreadLocalRandom.current().nextDouble() > 0.10)
            return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof IronGolem golem))
            return false;
        if (!golem.isValid() || golem.isDead())
            return false;

        return getFarthestEligibleTarget(golem) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof IronGolem golem))
            return;
        if (!golem.isValid() || golem.isDead())
            return;

        Player initialTarget = getFarthestEligibleTarget(golem);
        if (initialTarget == null)
            return;

        prevAi.put(golem.getUniqueId(), golem.hasAI());
        golem.setAI(false);

        World world = golem.getWorld();

        new BukkitRunnable() {
            long tick = 0;
            Location lockedTargetLoc = null;

            @Override
            public void run() {
                if (!isCasterValid(golem) || !inst.isCasting()) {
                    restoreAI(golem);
                    cancel();
                    return;
                }

                Player currentTarget = getFarthestEligibleTarget(golem);
                if (currentTarget != null) {
                    lookAtImmediately(golem, currentTarget.getLocation().clone().add(0, 1.0, 0));
                }

                // 발사 10틱 전 타겟 위치 고정
                if (tick == 10L) {
                    Player lockTarget = getFarthestEligibleTarget(golem);
                    if (lockTarget != null) {
                        lockedTargetLoc = groundCenter(lockTarget.getLocation());
                    }
                }

                playShockwavePrepEffects(golem, tick);

                if (tick == 0L || tick == 10L || tick == 20L) {
                    Vector v = golem.getVelocity().clone();
                    v.setX(0.0);
                    v.setZ(0.0);
                    v.setY(0.72);
                    golem.setVelocity(v);

                    Location feet = groundCenter(golem.getLocation());
                    world.playSound(feet, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.35f, 0.55f);
                }

                if (tick == 5L || tick == 15L || tick == 25L) {
                    Location feet = groundCenter(golem.getLocation());

                    world.spawnParticle(Particle.BLOCK, feet, 25, 0.6, 0.08, 0.6,
                            Bukkit.createBlockData(Material.COARSE_DIRT));
                    world.spawnParticle(Particle.EXPLOSION, feet.clone().add(0, 0.15, 0), 2, 0.2, 0.05, 0.2, 0.0);
                    world.spawnParticle(Particle.CLOUD, feet.clone().add(0, 0.2, 0), 10, 0.35, 0.08, 0.35, 0.015);
                }

                if (tick >= PREP_TICKS - 1) {
                    if (lockedTargetLoc != null) {
                        releaseShockwave(inst, golem, lockedTargetLoc);
                    }

                    restoreAI(golem);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof IronGolem golem) {
            restoreAI(golem);
        }
    }

    @EventHandler
    public void onGolemDamaged(EntityDamageByEntityEvent e) {

        if (!(e.getEntity() instanceof IronGolem golem))
            return;

        Player attacker = extractPlayerDamager(e.getDamager());
        if (attacker == null || !attacker.isOnline() || attacker.isDead())
            return;

        recentAttackers
                .computeIfAbsent(golem.getUniqueId(), k -> new HashMap<>())
                .put(attacker.getUniqueId(), System.currentTimeMillis());
    }

    private void playShockwavePrepEffects(IronGolem golem, long tick) {
        World world = golem.getWorld();
        Location feet = groundCenter(golem.getLocation());
        Location chest = golem.getLocation().clone().add(0, 1.4, 0);

        if (tick % 2L == 0L) {
            world.spawnParticle(Particle.BLOCK, feet.clone().add(0, 0.08, 0), 14, 0.5, 0.06, 0.5,
                    Bukkit.createBlockData(Material.COARSE_DIRT));
            world.spawnParticle(Particle.CLOUD, feet.clone().add(0, 0.15, 0), 6, 0.25, 0.08, 0.25, 0.01);
        }

        if (tick % 3L == 0L) {
            world.spawnParticle(Particle.CRIT, chest, 6, 0.28, 0.3, 0.28, 0.01);
            world.spawnParticle(Particle.ANGRY_VILLAGER, chest, 1, 0.1, 0.15, 0.1, 0);
        }

        if (tick % 4L == 0L) {
            world.spawnParticle(Particle.EXPLOSION, feet.clone().add(0, 0.12, 0), 1, 0.12, 0.04, 0.12, 0.0);
        }

        Vector forward = golem.getLocation().getDirection().clone().setY(0);
        if (forward.lengthSquared() < 0.0001)
            forward = new Vector(0, 0, 1);
        forward.normalize();

        Location front = feet.clone().add(forward.multiply(1.2));
        if (tick % 4L == 0L) {
            world.spawnParticle(Particle.BLOCK, front.clone().add(0, 0.08, 0), 10, 0.22, 0.04, 0.22,
                    Bukkit.createBlockData(Material.COARSE_DIRT));
        }
    }

    private void releaseShockwave(MonsterInstance inst, IronGolem golem, Location targetSnapshot) {
        World world = golem.getWorld();
        Location start = groundCenter(golem.getLocation());

        Vector flat = targetSnapshot.toVector().subtract(start.toVector());
        flat.setY(0);

        if (flat.lengthSquared() < 0.0001) {
            flat = golem.getLocation().getDirection().clone().setY(0);
        }
        if (flat.lengthSquared() < 0.0001) {
            flat = new Vector(0, 0, 1);
        }

        double rawDistance = flat.length();
        double totalDistance = Math.max(MIN_SHOCKWAVE_DISTANCE, Math.min(CAST_RANGE, rawDistance));
        Vector dir = flat.clone().normalize();

        int steps = Math.max(1, (int) Math.floor(totalDistance / SHOCKWAVE_SPACING));
        Set<UUID> alreadyHit = new HashSet<>();

        world.playSound(start, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.7f, 0.95f);

        for (int i = 1; i <= steps; i++) {
            int stepIndex = i;

            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!isCasterValid(golem))
                        return;

                    Location shockLoc = groundCenter(
                            start.clone().add(dir.clone().multiply(stepIndex * SHOCKWAVE_SPACING)));
                    spawnShockwaveBurst(world, shockLoc, stepIndex == 1, stepIndex == steps);
                    damagePlayersAtShockwave(inst, golem, shockLoc, dir, alreadyHit);
                }
            }.runTaskLater(plugin, stepIndex * SHOCKWAVE_STEP_DELAY);
        }
    }

    private void spawnShockwaveBurst(World world, Location loc, boolean first, boolean last) {
        Location base = loc.clone().add(0, 0.08, 0);

        world.playSound(base, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.15f, first ? 0.60f : 0.72f);
        world.playSound(base, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, last ? 0.85f : 0.6f,
                last ? 0.85f : 1.05f);

        world.spawnParticle(Particle.BLOCK, base, 80, 0.75, 0.08, 0.75, Bukkit.createBlockData(Material.COARSE_DIRT));
        world.spawnParticle(Particle.CLOUD, base.clone().add(0, 0.25, 0), 24, 0.55, 0.25, 0.55, 0.03);
        world.spawnParticle(Particle.EXPLOSION, base.clone().add(0, 0.15, 0), 2, 0.2, 0.08, 0.2, 0.0);

        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, base.clone().add(0, 0.45, 0), 18, 0.28, 0.45, 0.28, 0.015);
        world.spawnParticle(Particle.CLOUD, base.clone().add(0, 0.95, 0), 16, 0.32, 0.9, 0.32, 0.018);
        world.spawnParticle(Particle.CRIT, base.clone().add(0, 1.1, 0), 24, 0.4, 1.15, 0.4, 0.05);
        world.spawnParticle(Particle.CRIT, base.clone().add(0, 2.1, 0), 18, 0.28, 0.8, 0.28, 0.03);

        for (int j = 0; j < 34; j++) {
            double ox = ThreadLocalRandom.current().nextDouble(-0.75, 0.75);
            double oz = ThreadLocalRandom.current().nextDouble(-0.75, 0.75);
            double oy = ThreadLocalRandom.current().nextDouble(0.15, 3.2);

            world.spawnParticle(
                    Particle.BLOCK,
                    base.clone().add(ox, oy, oz),
                    1,
                    0, 0, 0, 0,
                    Bukkit.createBlockData(Material.COARSE_DIRT));
        }

        for (int j = 0; j < 20; j++) {
            double angle = (Math.PI * 2.0 * j) / 20.0;
            double radius = 0.9 + ThreadLocalRandom.current().nextDouble(0.0, 0.6);
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = ThreadLocalRandom.current().nextDouble(0.1, 0.45);

            world.spawnParticle(Particle.BLOCK, base.clone().add(x, y, z), 1, 0, 0, 0, 0,
                    Bukkit.createBlockData(Material.COARSE_DIRT));
        }

        if (last) {
            world.spawnParticle(Particle.EXPLOSION, base.clone().add(0, 0.25, 0), 3, 0.25, 0.12, 0.25, 0.0);
            world.spawnParticle(Particle.CLOUD, base.clone().add(0, 1.15, 0), 20, 0.38, 1.15, 0.38, 0.02);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, base.clone().add(0, 0.7, 0), 14, 0.22, 0.8, 0.22, 0.012);
        }
    }

    private void damagePlayersAtShockwave(MonsterInstance inst, IronGolem golem, Location center, Vector dir,
            Set<UUID> alreadyHit) {
        World world = center.getWorld();
        if (world == null)
            return;

        double damage = inst.getStats().getAttack() * 3.0;

        for (Entity e : world.getNearbyEntities(center, HIT_RADIUS, HIT_HEIGHT, HIT_RADIUS,
                ent -> ent instanceof Player)) {
            Player p = (Player) e;
            if (!p.isOnline() || p.isDead())
                continue;
            if (!alreadyHit.add(p.getUniqueId()))
                continue;

            damagePlayer(inst, p, damage);

            Vector launchDir = dir.clone().normalize().multiply(LAUNCH_HORIZONTAL);
            launchDir.setY(LAUNCH_VERTICAL);
            p.setVelocity(launchDir);

            world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS, 1.0f, 0.9f);
            world.spawnParticle(Particle.EXPLOSION, p.getLocation().clone().add(0, 0.8, 0), 1, 0.15, 0.15, 0.15, 0);
        }
    }

    private Player getFarthestEligibleTarget(IronGolem golem) {
        cleanupOldAttackers(golem.getUniqueId());

        Map<UUID, Long> attackers = recentAttackers.get(golem.getUniqueId());
        if (attackers == null || attackers.isEmpty())
            return null;

        Player farthest = null;
        double farthestDist = -1.0;

        for (UUID uuid : attackers.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline() || p.isDead())
                continue;
            if (!p.getWorld().equals(golem.getWorld()))
                continue;

            double dist = p.getLocation().distanceSquared(golem.getLocation());
            if (dist > (CAST_RANGE * CAST_RANGE))
                continue;

            if (dist > farthestDist) {
                farthestDist = dist;
                farthest = p;
            }
        }

        return farthest;
    }

    private void cleanupOldAttackers(UUID golemId) {
        Map<UUID, Long> attackers = recentAttackers.get(golemId);
        if (attackers == null)
            return;

        long now = System.currentTimeMillis();
        attackers.entrySet().removeIf(e -> now - e.getValue() > ATTACKER_MEMORY_MILLIS);

        if (attackers.isEmpty()) {
            recentAttackers.remove(golemId);
        }
    }

    private Player extractPlayerDamager(Entity damager) {
        if (damager instanceof Player p)
            return p;

        if (damager instanceof Projectile projectile) {
            Object shooter = projectile.getShooter();
            if (shooter instanceof Player p)
                return p;
        }

        return null;
    }

    private Location groundCenter(Location loc) {
        World world = loc.getWorld();
        if (world == null)
            return loc.clone();

        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int startY = Math.max(world.getMinHeight() + 1, loc.getBlockY() + 3);
        int minY = Math.max(world.getMinHeight() + 1, loc.getBlockY() - 10);

        for (int y = startY; y >= minY; y--) {
            Block block = world.getBlockAt(bx, y, bz);
            Block above = world.getBlockAt(bx, y + 1, bz);
            if (block.getType().isSolid() && above.getType().isAir()) {
                return new Location(world, bx + 0.5, y + 1.0, bz + 0.5);
            }
        }

        return new Location(world, bx + 0.5, loc.getY(), bz + 0.5);
    }

    private void lookAtImmediately(IronGolem golem, Location targetLoc) {
        Location current = golem.getLocation();
        Vector dir = targetLoc.toVector().subtract(golem.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();
        double xz = Math.sqrt(x * x + z * z);

        current.setYaw((float) Math.toDegrees(Math.atan2(-x, z)));
        current.setPitch((float) Math.toDegrees(-Math.atan2(y, xz)));
        golem.teleport(current);
    }

    private boolean isCasterValid(IronGolem golem) {
        return golem.isValid() && !golem.isDead();
    }

    private void restoreAI(IronGolem golem) {
        Boolean old = prevAi.remove(golem.getUniqueId());
        golem.setAI(old == null || old);
    }
}
