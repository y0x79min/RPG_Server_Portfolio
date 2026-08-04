package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class WitchGlowSquidSummonSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 30L * 20L; // 20초
    private static final long CAST_TICKS = 20L;           // 1초
    private static final double TRIGGER_RANGE = 30.0;
    private static final double SUMMON_RANGE = 10.0;

    private final Map<UUID, Integer> castTaskIds = new HashMap<>();

    public WitchGlowSquidSummonSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "witch_glow_squid_summon";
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
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return false;
        if (witch.isDead() || !witch.isValid()) return false;

        LivingEntity target = getCurrentTarget(witch);
        if (!(target instanceof Player player)) return false;
        if (!isValidPlayer(player)) return false;

        return player.getLocation().distanceSquared(witch.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        UUID casterId = witch.getUniqueId();
        cancelCastTask(casterId);

        if (witch instanceof Mob mob) {
            mob.setAI(false);
            mob.setVelocity(new Vector(0, 0, 0));
        }

        BukkitRunnable task = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead()) {
                    cancel();
                    return;
                }

                Location center = witch.getLocation().clone().add(0, 1.1, 0);
                spawnEnchantOrbit(witch.getWorld(), center, tick);

                if (tick % 5 == 0) {
                    witch.getWorld().playSound(
                            witch.getLocation(),
                            Sound.BLOCK_ENCHANTMENT_TABLE_USE,
                            SoundCategory.HOSTILE,
                            0.9f,
                            0.85f + (random.nextFloat() * 0.3f)
                    );
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        };

        castTaskIds.put(casterId, task.runTaskTimer(plugin, 0L, 1L).getTaskId());

        witch.getWorld().playSound(
                witch.getLocation(),
                Sound.ENTITY_WITCH_CELEBRATE,
                SoundCategory.HOSTILE,
                1.0f,
                0.9f
        );
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        cancelCastTask(witch.getUniqueId());

        int count = 1 + random.nextInt(3);
        List<Location> spawnLocs = findSpawnLocations(witch.getLocation(), SUMMON_RANGE, count);

        for (Location loc : spawnLocs) {
            spawnGlowSquid(inst, loc.clone().add(0.5, 0.0, 0.5), witch);
        }

        witch.getWorld().playSound(
                witch.getLocation(),
                Sound.ENTITY_GLOW_SQUID_SQUIRT,
                SoundCategory.HOSTILE,
                1.0f,
                0.8f
        );
        witch.getWorld().playSound(
                witch.getLocation(),
                Sound.ENTITY_ENDERMAN_TELEPORT,
                SoundCategory.HOSTILE,
                0.7f,
                1.6f
        );
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null) return;

        cancelCastTask(caster.getUniqueId());

        if (caster instanceof Mob mob && caster.isValid() && !caster.isDead()) {
            mob.setAI(true);
        }
    }

    private void spawnGlowSquid(MonsterInstance inst, Location loc, Witch owner) {
        World world = loc.getWorld();
        if (world == null) return;

        GlowSquid squid = world.spawn(loc, GlowSquid.class, s -> {
            FieldBossSummonUtil.mark(plugin, s);
            s.setPersistent(false);
            s.setRemoveWhenFarAway(true);
            s.setSilent(false);
            s.setCanPickupItems(false);
        });

        // 발광 효과 20초
        squid.addPotionEffect(new PotionEffect(
                PotionEffectType.GLOWING,
                60 * 20,
                0,
                false,
                false,
                true
        ));

        world.spawnParticle(Particle.GLOW, squid.getLocation().clone().add(0, 0.8, 0), 35, 0.35, 0.45, 0.35, 0.01);
        world.spawnParticle(Particle.WITCH, squid.getLocation().clone().add(0, 0.8, 0), 15, 0.3, 0.4, 0.3, 0.0);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!squid.isValid() || squid.isDead()) return;
            multiplyEntityHealthAndTrySyncStats(inst, squid, 5.0);
        }, 5L);

        // 마녀가 사라지면 오징어도 삭제
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!squid.isValid() || squid.isDead()) {
                    cancel();
                    return;
                }

                if (owner == null || !owner.isValid() || owner.isDead()) {
                    squid.remove();
                    cancel();
                    return;
                }

                tick++;
                if (tick >= 20 * 60) { // 20초 후 삭제
                    squid.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void multiplyEntityHealthAndTrySyncStats(MonsterInstance inst, LivingEntity entity, double multiplier) {
        AttributeInstance maxHp = entity.getAttribute(Attribute.MAX_HEALTH);
        if (maxHp != null) {
            double oldMax = Math.max(1.0, maxHp.getBaseValue());
            double newMax = oldMax * multiplier;
            maxHp.setBaseValue(newMax);
            entity.setHealth(Math.min(newMax, newMax));
        }

        // MonsterStats 구조가 정확히 안 보여서 stats 쪽도 있으면 같이 반영 시도
        try {
            Object stats = inst.getStats();
            Method getCurrent = stats.getClass().getMethod("getCurrentHealth");
            Method getMax = stats.getClass().getMethod("getMaxHealth");
            Method setCurrent = stats.getClass().getMethod("setCurrentHealth", double.class);
            Method setMax = stats.getClass().getMethod("setMaxHealth", double.class);

            double cur = ((Number) getCurrent.invoke(stats)).doubleValue();
            double max = ((Number) getMax.invoke(stats)).doubleValue();

            setCurrent.invoke(stats, cur * multiplier);
            setMax.invoke(stats, max * multiplier);
        } catch (Exception ignored) {
        }
    }

    private void spawnEnchantOrbit(World world, Location center, int tick) {
        for (int i = 0; i < 6; i++) {
            double angle = (tick * 0.28) + (Math.PI * 2 * i / 6.0);
            double radius = 0.9 + (0.15 * Math.sin((tick + i) * 0.35));
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.15 + (0.35 * Math.sin((tick + i * 2) * 0.22));

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.ENCHANT, p, 3, 0.04, 0.04, 0.04, 0.0);
            world.spawnParticle(Particle.WITCH, p, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    private List<Location> findSpawnLocations(Location center, double radius, int count) {
        List<Location> result = new ArrayList<>();
        Set<String> used = new HashSet<>();

        for (int i = 0; i < 80 && result.size() < count; i++) {
            Location found = findValidGroundAround(center, (int) Math.ceil(radius));
            if (found == null) continue;

            String key = found.getBlockX() + ":" + found.getBlockY() + ":" + found.getBlockZ();
            if (used.add(key)) {
                result.add(found);
            }
        }

        return result;
    }

    private Location findValidGroundAround(Location center, int radius) {
        World world = center.getWorld();
        if (world == null) return null;

        int baseY = center.getBlockY();

        for (int i = 0; i < 50; i++) {
            int x = center.getBlockX() + random.nextInt(radius * 2 + 1) - radius;
            int z = center.getBlockZ() + random.nextInt(radius * 2 + 1) - radius;

            int minY = Math.max(world.getMinHeight() + 1, baseY - 8);
            int maxY = Math.min(world.getMaxHeight() - 2, baseY + 8);

            for (int y = maxY; y >= minY; y--) {
                Material ground = world.getBlockAt(x, y - 1, z).getType();
                Material air1 = world.getBlockAt(x, y, z).getType();
                Material air2 = world.getBlockAt(x, y + 1, z).getType();

                if (!ground.isAir() && ground.isSolid() && air1.isAir() && air2.isAir()) {
                    return new Location(world, x, y, z);
                }
            }
        }

        return null;
    }

    private LivingEntity getCurrentTarget(Witch witch) {
        if (!(witch instanceof Mob mob)) return null;
        return mob.getTarget();
    }

    private boolean isValidPlayer(Player p) {
        return p != null
                && p.isOnline()
                && !p.isDead()
                && p.getGameMode() != GameMode.SPECTATOR;
    }

    private void cancelCastTask(UUID casterId) {
        Integer taskId = castTaskIds.remove(casterId);
        if (taskId != null) Bukkit.getScheduler().cancelTask(taskId);
    }
}
