package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class MineshaftPickaxeThrowSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();
    private final Set<UUID> movementLocked = new HashSet<>();
    private static final long COOLDOWN_TICKS = 20L * 10L; // 10초
    private static final long CAST_TICKS = 20L;           // 1초
    private static final double TRIGGER_RANGE = 20.0;     // 발동 범위
    private static final double MAX_TRAVEL = 20.0;        // 곡괭이 최대 비행거리
    private static final long THROW_INTERVAL = 10L;        // 0.3초
    private static final double HIT_RADIUS = 0.9;         // 충돌 판정
    private static final double DISPLAY_SCALE = 1.8;      // 곡괭이 크게

    // 캐스팅 중 생성한 anger 파티클 예약용 추적
    private final Map<UUID, List<Integer>> castTasks = new HashMap<>();
    // 날아가는 곡괭이 정리용
    private final Map<UUID, List<UUID>> activeDisplays = new HashMap<>();

    public MineshaftPickaxeThrowSkill(Plugin plugin) {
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
    private Player getCurrentTargetPlayer(Zombie zombie) {
        LivingEntity target = zombie.getTarget();
        if (!(target instanceof Player player)) return null;
        if (!player.isOnline() || player.isDead()) return null;
        if (!player.getWorld().equals(zombie.getWorld())) return null;
        return player;
    }
    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (caster.isDead() || !caster.isValid()) return false;
        Player target = getCurrentTargetPlayer(zombie);
        if (target == null) return false;

        return caster.getLocation().distanceSquared(target.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE;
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
    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        UUID casterId = zombie.getUniqueId();
        lockMovement(zombie);
        List<Integer> oldTasks = castTasks.remove(casterId);
        if (oldTasks != null) {
            for (int id : oldTasks) {
                Bukkit.getScheduler().cancelTask(id);
            }
        }

        List<Integer> tasks = new ArrayList<>();
        castTasks.put(casterId, tasks);

        // 캐스팅 시작 느낌
        zombie.getWorld().playSound(
                zombie.getLocation(),
                Sound.ENTITY_BLAZE_AMBIENT,
                SoundCategory.HOSTILE,
                1.0f,
                0.8f
        );

        for (long delay : new long[]{1L, 10L, 20L}) {
            int taskId = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!zombie.isValid() || zombie.isDead()) return;

                Location pos = zombie.getLocation().clone().add(0, 1.2, 0);
                World world = zombie.getWorld();

                // 기존 경고 파티클
                world.spawnParticle(
                        Particle.ANGRY_VILLAGER,
                        zombie.getLocation().clone().add(0, 2.2, 0),
                        1,
                        0.0, 0.0, 0.0,
                        0.0
                );

                // 불꽃 파티클
                world.spawnParticle(
                        Particle.FLAME,
                        pos,
                        12,
                        0.45, 0.35, 0.45,
                        0.01
                );

                // 약간의 연기
                world.spawnParticle(
                        Particle.SMOKE,
                        pos.clone().add(0, 0.2, 0),
                        6,
                        0.35, 0.25, 0.35,
                        0.01
                );

                // 경고 소리
                world.playSound(
                        zombie.getLocation(),
                        Sound.ENTITY_BLAZE_SHOOT,
                        SoundCategory.HOSTILE,
                        0.8f,
                        1.2f
                );
            }, delay).getTaskId();

            tasks.add(taskId);
        }
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (caster.isDead() || !caster.isValid()) return;

        for (long delay : new long[]{0L, 10L, 20L}) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (zombie.isDead() || !zombie.isValid()) return;

                Player target = getCurrentTargetPlayer(zombie);
                if (target == null) return;

                if (zombie.getLocation().distanceSquared(target.getLocation()) > TRIGGER_RANGE * TRIGGER_RANGE) {
                    return;
                }

                Location start = zombie.getLocation().clone().add(0, 1.15, 0);
                Location targetLoc = target.getLocation().clone().add(0, 1.0, 0);

                Vector dir = targetLoc.toVector().subtract(start.toVector());
                if (dir.lengthSquared() <= 0.0001) return;
                dir.normalize();

                zombie.getWorld().playSound(
                        start,
                        Sound.BLOCK_ANVIL_LAND,
                        SoundCategory.HOSTILE,
                        0.7f,
                        1.8f
                );

                spawnFlyingPickaxe(inst, start, dir);
            }, delay);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            unlockMovement(zombie);
        }, 45L);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null) return;

        List<Integer> tasks = castTasks.remove(caster.getUniqueId());
        if (tasks != null) {
            for (int id : tasks) {
                Bukkit.getScheduler().cancelTask(id);
            }
        }

        if (caster instanceof Zombie zombie) {
            unlockMovement(zombie);
        }
    }

    private Player getNearestPlayer(LivingEntity caster, double range) {
        Player nearest = null;
        double best = range * range;

        for (Player p : caster.getWorld().getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;

            double dist = p.getLocation().distanceSquared(caster.getLocation());
            if (dist <= best) {
                best = dist;
                nearest = p;
            }
        }
        return nearest;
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

        UUID casterId = caster.getUniqueId();
        activeDisplays.computeIfAbsent(casterId, k -> new ArrayList<>()).add(display.getUniqueId());

        double damage = inst.getStats().getAttack() * 2.0;
        double speedPerTick = 0.8; // 적당히 빠르게
        Vector velocity = dir.clone().multiply(speedPerTick);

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

                Location current = display.getLocation().clone();
                current.add(velocity);
                display.teleport(current);

                traveled += speedPerTick;
                spin += Math.toRadians(35.0);

                // 회전 + 크게 보이게
                Transformation tf = new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf().rotateZ((float) spin),
                        new Vector3f((float) DISPLAY_SCALE, (float) DISPLAY_SCALE, (float) DISPLAY_SCALE),
                        new Quaternionf()
                );
                display.setTransformation(tf);

                // 궤적 파티클
                w.spawnParticle(
                        Particle.CRIT,
                        current.clone().add(0, 0.15, 0),
                        2,
                        0.05, 0.05, 0.05,
                        0.0
                );

                // 벽 무시하고 플레이어만 충돌 판정
                Collection<Entity> hit = w.getNearbyEntities(
                        current,
                        HIT_RADIUS, HIT_RADIUS, HIT_RADIUS,
                        e -> e instanceof Player
                );

                for (Entity e : hit) {
                    Player p = (Player) e;
                    if (!p.isOnline() || p.isDead()) continue;

                    damagePlayer(inst, p, damage);
                    w.playSound(current, Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 1.0f, 0.9f);
                    w.spawnParticle(Particle.SWEEP_ATTACK, current, 1, 0, 0, 0, 0);

                    removeDisplay(casterId, display);
                    cancel();
                    return;
                }

                if (traveled >= MAX_TRAVEL) {
                    removeDisplay(casterId, display);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, THROW_INTERVAL, 1L);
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
