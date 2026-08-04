package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 덩쿨 스킬
 * - 캐스팅 3초(60틱), 쿨타임 7초(140틱)
 * - 0.5초(10틱) 후 + / X 8방향으로 10칸까지 확장, 1칸당 0.2초(4틱)
 * - 확장 "되는 순간" 접촉한 플레이어만 Slow IV 5초 + 공격력*0.3 데미지
 * - 끝까지 퍼진 뒤 0.3초(6틱) 후 전부 제거
 */
public class VineSpreadSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 5L * 20L; // 7초
    private static final long CAST_TICKS     = 3L * 20L; // 3초

    private static final int RANGE_BLOCKS = 30;
    private static final int LENGTH_BLOCKS = 10;

    private static final long PRE_DELAY = 10L;      // 0.5초
    private static final long STEP_PERIOD = 1L;     // 0.05초(1칸당)
    private static final long DESPAWN_DELAY = 4L;   // 0.3초

    // 캐스팅 중 스폰된 디스플레이들(정리용)
    private final Map<UUID, List<UUID>> spawnedDisplays = new HashMap<>();
    // AI 원복용
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public VineSpreadSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "vine_spread";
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
        if (!(le instanceof Creeper)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (le.isDead() || !le.isValid()) return false;

        // 근처에 플레이어가 있을 때만
        World w = le.getWorld();
        Location c = le.getLocation();
        for (Player p : w.getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            if (p.getLocation().distanceSquared(c) <= (double) RANGE_BLOCKS * RANGE_BLOCKS) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creeper)) return;

        // 캐스팅 동안 움직임 봉인(AI off)
        if (le instanceof Mob mob) {
            prevAi.put(le.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        le.setVelocity(new Vector(0, 0, 0));

        // 초록 파티클 "뿜!"(0.5초 동안 틱마다 조금씩)
        World w = le.getWorld();
        Location origin = le.getLocation().clone();
        Particle.DustOptions greenDust = new Particle.DustOptions(Color.fromRGB(60, 255, 60), 2.0f);

        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                if (le.isDead() || !le.isValid()) { cancel(); return; }
                Location l = le.getLocation().clone().add(0, 0.8, 0);
                w.spawnParticle(Particle.DUST, l, 18, 0.8, 0.4, 0.8, 0.0, greenDust);
                t++;
                if (t >= PRE_DELAY) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);

        // 0.5초 뒤 확장 시작
        Bukkit.getScheduler().runTaskLater(plugin, () -> startSpread(inst, origin), PRE_DELAY);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 발동은 onCastStart에서 타이밍대로 진행 (여긴 쿨타임 기록 타이밍용으로 비워둠)
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Mob mob) {
            Boolean old = prevAi.remove(le.getUniqueId());
            if (old != null) mob.setAI(old);
            else mob.setAI(true);
        }
    }

    private void startSpread(MonsterInstance inst, Location snap) {
        LivingEntity le = inst.getEntity();
        if (le.isDead() || !le.isValid()) return;

        World w = le.getWorld();

        // 바닥 기준: 현재 위치의 블록Y + 0.5
        Location base = le.getLocation().clone();
        base.setY(base.getBlockY() + 0.2);

        UUID casterId = le.getUniqueId();
        spawnedDisplays.putIfAbsent(casterId, new ArrayList<>());

        // 8방향 (+ / X)
        Vector[] dirs = new Vector[] {
                new Vector( 1, 0,  0),
                new Vector(-1, 0,  0),
                new Vector( 0, 0,  1),
                new Vector( 0, 0, -1),
                new Vector( 1, 0,  1),
                new Vector( 1, 0, -1),
                new Vector(-1, 0,  1),
                new Vector(-1, 0, -1)
        };

        final double dmg = inst.getStats().getAttack() * 0.3;

        new BukkitRunnable() {
            int step = 1;

            @Override
            public void run() {
                if (le.isDead() || !le.isValid()) {
                    cleanupAll(casterId);
                    cancel();
                    return;
                }

                // 스텝마다 8방향 한 칸씩 생성 + "그 순간" 접촉 판정
                for (Vector d : dirs) {
                    Vector dn = d.clone().normalize();
                    Location pos = base.clone().add(dn.getX() * step, 0, dn.getZ() * step);

                    // 덩쿨 디스플레이(눕히기)
                    UUID dispId = spawnVineDisplay(w, pos);
                    spawnedDisplays.get(casterId).add(dispId);

                    // 확장되는 순간 접촉한 플레이어만 효과
                    applyHitboxNow(inst, le, pos, dmg);
                }

                if (step >= LENGTH_BLOCKS) {
                    // 끝까지 퍼진 뒤 0.3초 후 전부 제거
                    Bukkit.getScheduler().runTaskLater(plugin, () -> cleanupAll(casterId), DESPAWN_DELAY);
                    cancel();
                    return;
                }

                step++;
            }
        }.runTaskTimer(plugin, 0L, STEP_PERIOD);
    }

    private void applyHitboxNow(MonsterInstance inst, LivingEntity caster, Location pos, double dmg) {
        World w = pos.getWorld();
        if (w == null) return;

        // "닿으면" 판정(확장 순간만)
        Collection<Entity> nearby = w.getNearbyEntities(pos, 0.7, 1.2, 0.7, e -> e instanceof Player);
        for (Entity e : nearby) {
            Player p = (Player) e;
            if (!p.isOnline() || p.isDead()) continue;

            // Slow IV 5초 (amp=3)
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 5 * 20, 3, false, true, true));

            // 데미지
            damagePlayer(inst, p, dmg);
        }
    }

    private UUID spawnVineDisplay(World w, Location at) {
        Location loc = at.clone();

        ItemDisplay disp = (ItemDisplay) w.spawnEntity(loc, EntityType.ITEM_DISPLAY);
        disp.setItemStack(new ItemStack(Material.VINE));
        disp.setBillboard(Display.Billboard.FIXED);

        // 눕히기(90도 회전)
        Transformation tf = new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf().rotateX((float) Math.toRadians(90)),
                new Vector3f(1.0f, 1.0f, 1.0f),
                new Quaternionf()
        );
        disp.setTransformation(tf);

        disp.setPersistent(false);
        disp.setGlowing(false);
        return disp.getUniqueId();
    }

    private void cleanupAll(UUID casterId) {
        List<UUID> list = spawnedDisplays.remove(casterId);
        if (list == null) return;

        for (UUID id : list) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) e.remove();
        }
    }
}
