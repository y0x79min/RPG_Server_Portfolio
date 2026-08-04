package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;

public class ZombieKingPickaxeThrowSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 16L;   // 16초
    private static final long CAST_TICKS = 6L;              // 0.3초
    private static final double TRIGGER_RANGE = 30.0;       // 타깃 탐색 범위
    private static final double BACKSTEP_DISTANCE = 8.0;    // 뒤로 점프 거리
    private static final double MAX_TRAVEL = 28.0;          // 곡괭이 최대 비행거리
    private static final long THROW_GAP_TICKS = 10L;        // 0.5초 간격
    private static final int THROW_COUNT = 5;              // 10번 발사
    private static final double HIT_RADIUS = 1.1;           // 충돌 판정
    private static final double DISPLAY_SCALE = 3.6;        // 기존보다 2배
    private static final double PICKAXE_SPEED = 0.95;       // 곡괭이 속도
    private static final double BACKSTEP_SPEED_PER_TICK = 1.6;

    private final Set<UUID> movementLocked = new HashSet<>();
    private final Map<UUID, List<Integer>> castTasks = new HashMap<>();
    private final Map<UUID, List<UUID>> activeDisplays = new HashMap<>();

    public ZombieKingPickaxeThrowSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "mineshaft_pickaxe_throw";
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
        if (Math.random() < 0.90) return false;

        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (zombie.isDead() || !zombie.isValid()) return false;

        Player target = getFarthestPlayer(zombie, TRIGGER_RANGE);
        return target != null;
    }

    private Player getFarthestPlayer(LivingEntity caster, double range) {
        Player farthest = null;
        double best = -1.0;
        double maxDistSq = range * range;

        for (Player p : caster.getWorld().getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;

            double distSq = p.getLocation().distanceSquared(caster.getLocation());
            if (distSq > maxDistSq) continue;

            if (distSq > best) {
                best = distSq;
                farthest = p;
            }
        }
        return farthest;
    }

    private void lockMovement(Zombie zombie) {
        if (movementLocked.add(zombie.getUniqueId())) {
            zombie.setAI(false);
            zombie.setVelocity(new Vector(0, 0, 0));
        }
    }

    private void unlockMovement(Zombie zombie) {
        if (movementLocked.remove(zombie.getUniqueId())) {
            if (zombie.isValid() && !zombie.isDead()) {
                zombie.setAI(true);
            }
        }
    }

    private void faceTarget(LivingEntity caster, Location targetLoc) {
        Location loc = caster.getLocation();
        Vector dir = targetLoc.toVector().subtract(loc.toVector());
        dir.setY(0);
        if (dir.lengthSquared() <= 0.0001) return;

        dir.normalize();
        loc.setDirection(dir);
        caster.setRotation(loc.getYaw(), loc.getPitch());
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        UUID casterId = zombie.getUniqueId();
        lockMovement(zombie);

        List<Integer> oldTasks = castTasks.remove(casterId);
        if (oldTasks != null) {
            for (int id : oldTasks) Bukkit.getScheduler().cancelTask(id);
        }

        List<Integer> tasks = new ArrayList<>();
        castTasks.put(casterId, tasks);

        Player target = getFarthestPlayer(zombie, TRIGGER_RANGE);
        if (target != null) {
            faceTarget(zombie, target.getLocation());
        }

        World world = zombie.getWorld();
        Location now = zombie.getLocation().clone().add(0, 1.2, 0);

        world.playSound(zombie.getLocation(), Sound.ENTITY_WITHER_AMBIENT, SoundCategory.HOSTILE, 1.0f, 1.35f);
        world.playSound(zombie.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.HOSTILE, 0.8f, 0.8f);

        world.spawnParticle(Particle.ANGRY_VILLAGER, zombie.getLocation().clone().add(0, 2.1, 0), 2, 0.15, 0.05, 0.15, 0.0);
        world.spawnParticle(Particle.LARGE_SMOKE, now, 10, 0.35, 0.2, 0.35, 0.02);
        world.spawnParticle(Particle.FLAME, now, 14, 0.4, 0.3, 0.4, 0.02);
        world.spawnParticle(Particle.CRIT, now, 18, 0.45, 0.35, 0.45, 0.08);
        world.spawnParticle(
                Particle.DUST,
                now,
                12,
                0.35, 0.25, 0.35,
                0.0,
                new Particle.DustOptions(Color.fromRGB(255, 170, 40), 1.5f)
        );
        world.playSound(zombie.getLocation(), Sound.ENTITY_BLAZE_SHOOT, SoundCategory.HOSTILE, 0.9f, 1.15f);
        world.playSound(zombie.getLocation(), Sound.BLOCK_CHAIN_FALL, SoundCategory.HOSTILE, 0.7f, 0.9f);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        // 발동과 동시에 뒤로 8칸 점프
        Player target = getFarthestPlayer(zombie, TRIGGER_RANGE);
        if (target == null || !target.getWorld().equals(zombie.getWorld())) {
            unlockMovement(zombie);
            return;
        }

        faceTarget(zombie, target.getLocation());

        Vector away = zombie.getLocation().toVector().subtract(target.getLocation().toVector());
        away.setY(0);
        if (away.lengthSquared() <= 0.0001) {
            away = zombie.getLocation().getDirection().clone().multiply(-1);
            away.setY(0);
        }
        away.normalize();

        World world = zombie.getWorld();
        Location start = zombie.getLocation().clone();

        world.spawnParticle(Particle.CLOUD, start.clone().add(0, 0.15, 0), 24, 0.4, 0.05, 0.4, 0.10);
        world.spawnParticle(Particle.SMOKE, start.clone().add(0, 0.15, 0), 16, 0.35, 0.05, 0.35, 0.05);
        world.playSound(start, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, SoundCategory.HOSTILE, 1.0f, 0.85f);
        world.playSound(start, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.7f, 0.7f);

        zombie.setAI(true);
        Vector knock = away.clone().multiply(1.35);
        knock.setY(0.22);
        zombie.setVelocity(knock);

        // 0.3초 후 발사 시작
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!zombie.isValid() || zombie.isDead()) {
                unlockMovement(zombie);
                return;
            }

            zombie.setAI(false);
            new BukkitRunnable() {
                int fired = 0;

                @Override
                public void run() {
                    if (!zombie.isValid() || zombie.isDead()) {
                        unlockMovement(zombie);
                        cancel();
                        return;
                    }

                    Player liveTarget = getFarthestPlayer(zombie, TRIGGER_RANGE);
                    if (liveTarget == null || !liveTarget.getWorld().equals(zombie.getWorld())) {
                        unlockMovement(zombie);
                        cancel();
                        return;
                    }

                    if (fired >= THROW_COUNT) {
                        unlockMovement(zombie);
                        cancel();
                        return;
                    }

                    Location throwStart = zombie.getLocation().clone().add(0, 1.25, 0);
                    Location targetLoc = liveTarget.getLocation().clone().add(0, 1.0, 0);

                    faceTarget(zombie, targetLoc);

                    Vector dir = targetLoc.toVector().subtract(throwStart.toVector());
                    if (dir.lengthSquared() <= 0.0001) {
                        fired++;
                        return;
                    }
                    dir.normalize();

                    World throwWorld = zombie.getWorld();
                    throwWorld.playSound(throwStart, Sound.ITEM_TRIDENT_THROW, SoundCategory.HOSTILE, 1.0f, 0.75f);
                    throwWorld.playSound(throwStart, Sound.BLOCK_ANVIL_PLACE, SoundCategory.HOSTILE, 0.65f, 1.8f);
                    throwWorld.spawnParticle(Particle.FLAME, throwStart, 8, 0.12, 0.12, 0.12, 0.015);
                    throwWorld.spawnParticle(Particle.CRIT, throwStart, 14, 0.18, 0.18, 0.18, 0.06);
                    throwWorld.spawnParticle(Particle.SMOKE, throwStart, 7, 0.12, 0.12, 0.12, 0.02);

                    spawnFlyingPickaxe(inst, throwStart, dir);

                    fired++;
                }
            }.runTaskTimer(plugin, 0L, THROW_GAP_TICKS);
        }, 6L);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null) return;

        List<Integer> tasks = castTasks.remove(caster.getUniqueId());
        if (tasks != null) {
            for (int id : tasks) Bukkit.getScheduler().cancelTask(id);
        }

    }



    private void spawnFlyingPickaxe(MonsterInstance inst, Location start, Vector dir) {
        LivingEntity caster = inst.getEntity();
        World w = start.getWorld();
        if (w == null) return;

        ItemDisplay display = (ItemDisplay) w.spawnEntity(start, EntityType.ITEM_DISPLAY);
        display.setItemStack(new ItemStack(Material.IRON_PICKAXE));
        display.setBillboard(Display.Billboard.FIXED);
        display.setPersistent(false);
        display.setGlowing(true);
        display.setInterpolationDuration(1);
        display.setInterpolationDelay(0);

        UUID casterId = caster.getUniqueId();
        activeDisplays.computeIfAbsent(casterId, k -> new ArrayList<>()).add(display.getUniqueId());

        double damage = inst.getStats().getAttack() * 5.0;
        Vector velocity = dir.clone().multiply(PICKAXE_SPEED);

        new BukkitRunnable() {
            double traveled = 0.0;
            double spin = 0.0;

            @Override
            public void run() {
                if (!display.isValid() || caster.isDead() || !caster.isValid()) {
                    removeDisplay(casterId, display);
                    cancel();
                    return;
                }

                Location current = display.getLocation().clone().add(velocity);
                display.teleport(current);

                traveled += PICKAXE_SPEED;
                spin += Math.toRadians(42.0);

                Transformation tf = new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateZ((float) spin).rotateY((float) spin * 0.35f),
                        new Vector3f((float) DISPLAY_SCALE, (float) DISPLAY_SCALE, (float) DISPLAY_SCALE),
                        new Quaternionf()
                );
                display.setTransformation(tf);

                w.spawnParticle(Particle.CRIT, current.clone().add(0, 0.15, 0), 3, 0.07, 0.07, 0.07, 0.0);
                w.spawnParticle(Particle.SMOKE, current.clone().add(0, 0.15, 0), 1, 0.03, 0.03, 0.03, 0.0);
                w.spawnParticle(
                        Particle.DUST,
                        current.clone().add(0, 0.15, 0),
                        2,
                        0.05, 0.05, 0.05,
                        0.0,
                        new Particle.DustOptions(Color.fromRGB(255, 200, 80), 1.2f)
                );

                Collection<Entity> hit = w.getNearbyEntities(
                        current,
                        HIT_RADIUS, HIT_RADIUS, HIT_RADIUS,
                        e -> e instanceof Player
                );

                for (Entity e : hit) {
                    Player p = (Player) e;
                    if (!p.isOnline() || p.isDead()) continue;

                    damagePlayer(inst, p, damage);
                    w.playSound(current, Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 1.0f, 0.85f);
                    w.playSound(current, Sound.ITEM_SHIELD_BREAK, SoundCategory.PLAYERS, 0.8f, 1.3f);
                    w.spawnParticle(Particle.SWEEP_ATTACK, current, 1, 0, 0, 0, 0);
                    w.spawnParticle(Particle.CRIT, current, 12, 0.15, 0.15, 0.15, 0.08);

                    removeDisplay(casterId, display);
                    cancel();
                    return;
                }

                if (traveled >= MAX_TRAVEL) {
                    w.spawnParticle(Particle.SMOKE, current, 5, 0.08, 0.08, 0.08, 0.02);
                    removeDisplay(casterId, display);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void removeDisplay(UUID casterId, Entity display) {
        List<UUID> list = activeDisplays.get(casterId);
        if (list != null) {
            list.remove(display.getUniqueId());
            if (list.isEmpty()) {
                activeDisplays.remove(casterId);
            }
        }

        if (display != null && display.isValid()) {
            display.remove();
        }
    }
}
