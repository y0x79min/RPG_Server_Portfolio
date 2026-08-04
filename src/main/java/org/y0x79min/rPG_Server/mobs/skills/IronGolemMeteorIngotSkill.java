package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class IronGolemMeteorIngotSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 15L * 20L;

    // 이제 이건 "다른 스킬 못 쓰게 하는 시간" 전용
    private static final long CAST_TICKS = 5L * 20L;

    // 실제 AI 끄고 3초 동안 못 움직이게 하는 시간
    private static final long AI_LOCK_TICKS = 3L * 20L;

    private static final long PREP_TICKS = 20L;

    private static final long MARK_2_TICK = 6L;
    private static final long MARK_3_TICK = 12L;

    private static final long DROP_1_TICK = 20L;
    private static final long DROP_2_TICK = 30L;
    private static final long DROP_3_TICK = 40L;

    // 실제 연출 종료 시점
    private static final long SEQUENCE_END_TICK = DROP_3_TICK + 2L;

    private static final double CAST_RANGE = 20.0;
    private static final double WARNING_RADIUS = 1.5;
    private static final double MARK_MIN_DISTANCE = 3.0;
    private static final double MARK_MAX_DISTANCE = 10.0;
    private static final double MARK_MIN_BETWEEN = 3.5;
    private static final double FALL_START_HEIGHT = 20.0;
    private static final int PIN_TICKS = 20;

    private static final Vector3f INGOT_SCALE = new Vector3f(3.0f, 3.0f, 3.0f);

    private static final Particle.DustOptions RED_DUST =
            new Particle.DustOptions(Color.fromRGB(255, 60, 60), 1.7f);

    private static final Particle.DustOptions DARK_RED_DUST =
            new Particle.DustOptions(Color.fromRGB(170, 20, 20), 1.2f);

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, BlockDisplay> activeDisplays = new ConcurrentHashMap<>();

    public IronGolemMeteorIngotSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    public void unregister() {
        cleanupAllDisplays();
    }

    @Override
    public String getId() {
        return "iron_golem_meteor_ingot";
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
        if (!(le instanceof IronGolem golem)) return false;
        if (!golem.isValid() || golem.isDead()) return false;

        return !getEligibleTargets(inst, golem).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof IronGolem golem)) return;
        if (!golem.isValid() || golem.isDead()) return;

        List<Player> initialTargets = getEligibleTargets(inst, golem);
        if (initialTargets.isEmpty()) return;

        prevAi.put(golem.getUniqueId(), golem.hasAI());
        golem.setAI(false);
        golem.setVelocity(new Vector(0, 0, 0));

        Map<UUID, List<Location>> markerMap = new HashMap<>();

        World world = golem.getWorld();
        world.playSound(golem.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.HOSTILE, 1.2f, 0.65f);
        world.playSound(golem.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.HOSTILE, 1.0f, 0.7f);
        world.playSound(golem.getLocation(), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 0.8f, 0.55f);

        new BukkitRunnable() {
            long tick = 0;
            boolean mark1Done = false;
            boolean mark2Done = false;
            boolean mark3Done = false;
            boolean drop1Done = false;
            boolean drop2Done = false;
            boolean drop3Done = false;
            boolean aiRestored = false;

            @Override
            public void run() {
                if (!isCasterValid(golem)) {
                    restoreAI(golem);
                    cancel();
                    return;
                }

                // 3초 동안만 AI 끄고 완전 정지
                if (tick < AI_LOCK_TICKS) {
                    golem.setVelocity(new Vector(0, 0, 0));

                    List<Player> liveTargets = getEligibleTargets(inst, golem);
                    if (liveTargets.isEmpty()) {
                        restoreAI(golem);
                        cancel();
                        return;
                    }

                    Player lookTarget = getClosestPlayer(golem, liveTargets);
                    if (lookTarget != null) {
                        lookAtImmediately(golem, lookTarget.getLocation().clone().add(0, 1.0, 0));
                    }

                    playMeteorPrepEffects(golem, tick);
                } else if (!aiRestored) {
                    // 3초 지나면 다시 움직이게
                    restoreAI(golem);
                    aiRestored = true;
                }

                List<Player> liveTargets = getEligibleTargets(inst, golem);
                if (liveTargets.isEmpty()) {
                    restoreAI(golem);
                    cancel();
                    return;
                }

                if (!mark1Done) {
                    mark1Done = true;
                    for (Player p : liveTargets) {
                        Location firstMark = groundCenter(p.getLocation());
                        List<Location> list = markerMap.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
                        list.add(firstMark);
                        spawnWarningCircle(firstMark, PREP_TICKS + 14L);
                    }
                }

                if (!mark2Done && tick >= MARK_2_TICK) {
                    mark2Done = true;
                    for (Player p : liveTargets) {
                        List<Location> list = markerMap.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
                        if (list.isEmpty()) continue;

                        Location firstMark = list.get(0);
                        Location secondMark = findRandomGroundNearFirstMark(firstMark, null);
                        list.add(secondMark);
                        spawnWarningCircle(secondMark, PREP_TICKS + 8L);
                    }
                }

                if (!mark3Done && tick >= MARK_3_TICK) {
                    mark3Done = true;
                    for (Player p : liveTargets) {
                        List<Location> list = markerMap.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
                        if (list.isEmpty()) continue;

                        Location firstMark = list.get(0);
                        Location secondMark = list.size() >= 2 ? list.get(1) : null;
                        Location thirdMark = findRandomGroundNearFirstMark(firstMark, secondMark);
                        list.add(thirdMark);
                        spawnWarningCircle(thirdMark, PREP_TICKS + 2L);
                    }
                }

                if (!drop1Done && tick >= DROP_1_TICK) {
                    drop1Done = true;
                    spawnAllDrops(inst, golem, markerMap, 0);
                }

                if (!drop2Done && tick >= DROP_2_TICK) {
                    drop2Done = true;
                    spawnAllDrops(inst, golem, markerMap, 1);
                }

                if (!drop3Done && tick >= DROP_3_TICK) {
                    drop3Done = true;
                    spawnAllDrops(inst, golem, markerMap, 2);
                }

                // 연출 끝나면 runnable 종료
                if (tick >= SEQUENCE_END_TICK) {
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

    private void playMeteorPrepEffects(IronGolem golem, long tick) {
        World world = golem.getWorld();
        Location chest = golem.getLocation().clone().add(0, 2.0, 0);
        Location head = golem.getLocation().clone().add(0, 2.9, 0);

        golem.swingMainHand();

        if (tick % 2L == 0L) {
            world.spawnParticle(Particle.ENCHANT, chest, 42, 0.7, 0.9, 0.7, 0.5);
            world.spawnParticle(Particle.ENCHANT, head, 28, 0.45, 0.25, 0.45, 0.2);
            world.spawnParticle(Particle.GLOW, head, 6, 0.18, 0.12, 0.18, 0.01);
        }

        if (tick % 3L == 0L) {
            for (int i = 0; i < 8; i++) {
                double angle = (Math.PI * 2.0 * i / 8.0) + (tick * 0.12);
                double r = 0.6;
                Location l = chest.clone().add(Math.cos(angle) * r, 0.1 + (i % 2) * 0.15, Math.sin(angle) * r);
                world.spawnParticle(Particle.ENCHANT, l, 2, 0.03, 0.03, 0.03, 0.01);
            }
        }

        if (tick % 4L == 0L) {
            for (int i = 0; i < 10; i++) {
                double angle = (Math.PI * 2.0 * i / 10.0) + (tick * 0.08);
                double r = 0.42;
                Location rune = head.clone().add(Math.cos(angle) * r, 0.05, Math.sin(angle) * r);
                world.spawnParticle(Particle.ENCHANT, rune, 1, 0, 0, 0, 0.01);
            }
        }

        if (tick % 5L == 0L) {
            world.playSound(golem.getLocation(), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 0.8f, 0.55f);
            world.playSound(golem.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.HOSTILE, 0.6f, 0.65f);
        }

        if (tick % 10L == 0L) {
            world.playSound(golem.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.HOSTILE, 0.9f, 0.6f);
        }
    }

    private void spawnAllDrops(MonsterInstance inst, IronGolem golem, Map<UUID, List<Location>> markerMap, int index) {
        for (List<Location> marks : markerMap.values()) {
            if (marks.size() <= index) continue;
            spawnFallingIngot(inst, golem, marks.get(index).clone());
        }
    }

    private void spawnFallingIngot(MonsterInstance inst, IronGolem golem, Location impactLoc) {
        World world = impactLoc.getWorld();
        if (world == null) return;

        Vector diagonalOffset = new Vector(-5.5, FALL_START_HEIGHT, 0.0);
        Location startLoc = impactLoc.clone().add(diagonalOffset);

        BlockData ironBlock = Bukkit.createBlockData(Material.IRON_BLOCK);

        BlockDisplay display = world.spawn(startLoc, BlockDisplay.class, d -> {
            d.setBlock(ironBlock);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowColorOverride(Color.fromRGB(220, 220, 220));
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(0);
            d.setTeleportDuration(0);
            applyIngotTransform(d, 0.0f);
        });

        activeDisplays.put(display.getUniqueId(), display);

        world.playSound(startLoc, Sound.BLOCK_ANVIL_PLACE, SoundCategory.HOSTILE, 0.95f, 0.65f);
        world.playSound(startLoc, Sound.ITEM_ARMOR_EQUIP_IRON, SoundCategory.HOSTILE, 1.0f, 0.75f);

        new BukkitRunnable() {
            int tick = 0;
            final int totalTicks = 24;

            @Override
            public void run() {
                if (!golem.isValid() || golem.isDead()) {
                    despawnDisplay(display);
                    cancel();
                    return;
                }

                if (!display.isValid()) {
                    activeDisplays.remove(display.getUniqueId());
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, (double) tick / totalTicks);
                double eased = 1.0 - Math.pow(1.0 - progress, 2.6);

                double x = lerp(startLoc.getX(), impactLoc.getX(), eased);
                double y = lerp(startLoc.getY(), impactLoc.getY(), eased);
                double z = lerp(startLoc.getZ(), impactLoc.getZ(), eased);

                Location current = new Location(world, x, y, z);
                display.teleport(current);

                float extraTilt = (float) Math.toRadians(24.0 * (1.0 - progress));
                applyIngotTransform(display, extraTilt);

                world.spawnParticle(Particle.CLOUD, current, 3, 0.14, 0.14, 0.14, 0.01);
                world.spawnParticle(Particle.CRIT, current, 3, 0.22, 0.22, 0.22, 0.01);

                if (tick % 4 == 0) {
                    world.playSound(current, Sound.BLOCK_CHAIN_FALL, SoundCategory.HOSTILE, 0.35f, 0.75f);
                    world.playSound(current, Sound.BLOCK_METAL_PRESSURE_PLATE_CLICK_ON, SoundCategory.HOSTILE, 0.4f, 0.6f);
                    world.playSound(current, Sound.ITEM_ARMOR_EQUIP_IRON, SoundCategory.HOSTILE, 0.5f, 0.7f);
                }

                if (tick >= totalTicks) {
                    display.teleport(impactLoc.clone());
                    applyIngotTransform(display, 0.0f);
                    onGroundImpact(inst, golem, display, impactLoc.clone());
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void onGroundImpact(MonsterInstance inst, IronGolem golem, BlockDisplay display, Location impactLoc) {
        World world = impactLoc.getWorld();
        if (world == null) {
            despawnDisplay(display);
            return;
        }

        Player directHit = findPlayerInRadius(world, impactLoc, 1.5);
        if (directHit != null) {
            damagePlayer(inst, directHit, inst.getStats().getAttack() * 3.0);
            pinPlayer(directHit);
        }

        world.playSound(impactLoc, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 1.4f, 0.55f);
        world.playSound(impactLoc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.85f, 0.7f);
        world.playSound(impactLoc, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, SoundCategory.HOSTILE, 1.0f, 0.6f);

        world.spawnParticle(Particle.EXPLOSION, impactLoc.clone().add(0, 0.15, 0), 2, 0.15, 0.05, 0.15, 0.0);
        world.spawnParticle(Particle.CLOUD, impactLoc, 65, 1.15, 0.18, 1.15, 0.03);
        world.spawnParticle(Particle.BLOCK, impactLoc, 120, 1.4, 0.18, 1.4, Bukkit.createBlockData(Material.DIRT));
        world.spawnParticle(Particle.BLOCK, impactLoc, 90, 1.2, 0.12, 1.2, Bukkit.createBlockData(Material.COARSE_DIRT));
        world.spawnParticle(Particle.BLOCK, impactLoc, 50, 0.9, 0.08, 0.9, Bukkit.createBlockData(Material.STONE));
        world.spawnParticle(Particle.DUST, impactLoc, 40, 1.0, 0.08, 1.0, 0.01, DARK_RED_DUST);

        despawnDisplay(display);
    }

    private void despawnDisplay(BlockDisplay display) {
        if (display == null) return;

        UUID id = display.getUniqueId();
        activeDisplays.remove(id);

        if (display.isValid()) {
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(0);
            display.setTeleportDuration(0);
            display.remove();
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Entity retry = Bukkit.getEntity(id);
            if (retry != null && retry.isValid()) {
                retry.remove();
            }
            activeDisplays.remove(id);
        }, 1L);
    }

    private void cleanupAllDisplays() {
        for (BlockDisplay display : new ArrayList<>(activeDisplays.values())) {
            despawnDisplay(display);
        }
        activeDisplays.clear();
    }

    private void pinPlayer(Player player) {
        if (!player.isValid() || player.isDead()) return;

        Location base = player.getLocation().clone();
        Location pinned = base.clone().subtract(0, 0.95, 0);
        Location release = base.clone();

        player.teleport(pinned);
        player.setVelocity(new Vector(0, 0, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PIN_TICKS + 4, 10, false, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, PIN_TICKS + 4, 250, false, false, false));

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isValid() || player.isDead()) {
                    cancel();
                    return;
                }

                if (ticks >= PIN_TICKS) {
                    player.teleport(release);
                    cancel();
                    return;
                }

                player.teleport(pinned);
                player.setVelocity(new Vector(0, 0, 0));
                ticks++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnWarningCircle(Location center, long durationTicks) {
        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (center.getWorld() == null) {
                    cancel();
                    return;
                }

                drawCircle(center, WARNING_RADIUS);

                if (tick % 4L == 0L) {
                    center.getWorld().playSound(center, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.HOSTILE, 0.32f, 0.78f);
                }

                if (tick >= durationTicks) {
                    cancel();
                    return;
                }

                tick += 2L;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void drawCircle(Location center, double radius) {
        World world = center.getWorld();
        if (world == null) return;

        Location base = center.clone().add(0, 0.08, 0);

        int points = 32;
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            world.spawnParticle(Particle.DUST, base.clone().add(x, 0, z), 1, 0, 0, 0, 0, RED_DUST);
        }

        for (int i = 0; i < 12; i++) {
            double r = ThreadLocalRandom.current().nextDouble(0.0, radius * 0.85);
            double angle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;
            world.spawnParticle(Particle.DUST, base.clone().add(x, 0.02, z), 1, 0, 0, 0, 0, DARK_RED_DUST);
        }
    }

    private List<Player> getEligibleTargets(MonsterInstance inst, IronGolem golem) {
        Map<UUID, Double> damageMap = inst.getDamageByPlayer();
        if (damageMap == null || damageMap.isEmpty()) return Collections.emptyList();

        List<Player> result = new ArrayList<>();
        for (UUID uuid : damageMap.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline() || p.isDead()) continue;
            if (!p.getWorld().equals(golem.getWorld())) continue;
            if (p.getLocation().distanceSquared(golem.getLocation()) > (CAST_RANGE * CAST_RANGE)) continue;
            result.add(p);
        }
        return result;
    }

    private Player getClosestPlayer(IronGolem golem, List<Player> players) {
        Player best = null;
        double bestDist = Double.MAX_VALUE;

        for (Player p : players) {
            double dist = p.getLocation().distanceSquared(golem.getLocation());
            if (dist < bestDist) {
                bestDist = dist;
                best = p;
            }
        }
        return best;
    }

    private Player findPlayerInRadius(World world, Location center, double radius) {
        for (Entity e : world.getNearbyEntities(center, radius, 2.5, radius, ent -> ent instanceof Player)) {
            Player p = (Player) e;
            if (!p.isOnline() || p.isDead()) continue;
            return p;
        }
        return null;
    }

    private Location findRandomGroundNearFirstMark(Location firstMark, Location otherMark) {
        World world = firstMark.getWorld();
        if (world == null) return firstMark.clone();

        for (int i = 0; i < 30; i++) {
            double angle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
            double dist = ThreadLocalRandom.current().nextDouble(MARK_MIN_DISTANCE, MARK_MAX_DISTANCE);

            double x = firstMark.getX() + Math.cos(angle) * dist;
            double z = firstMark.getZ() + Math.sin(angle) * dist;

            Location grounded = groundCenter(new Location(world, x, firstMark.getY(), z));

            double distFromFirst = grounded.distance(firstMark);
            if (distFromFirst < MARK_MIN_DISTANCE || distFromFirst > MARK_MAX_DISTANCE) continue;
            if (otherMark != null && grounded.distance(otherMark) < MARK_MIN_BETWEEN) continue;

            return grounded;
        }

        double fallbackAngle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
        if (otherMark != null) {
            Vector away = firstMark.toVector().subtract(otherMark.toVector());
            if (away.lengthSquared() > 0.001) {
                fallbackAngle = Math.atan2(away.getZ(), away.getX());
            }
        }

        double x = firstMark.getX() + Math.cos(fallbackAngle) * 6.0;
        double z = firstMark.getZ() + Math.sin(fallbackAngle) * 6.0;
        return groundCenter(new Location(world, x, firstMark.getY(), z));
    }

    private Location groundCenter(Location loc) {
        World world = loc.getWorld();
        if (world == null) return loc.clone();

        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int startY = Math.max(world.getMinHeight() + 1, loc.getBlockY() + 3);
        int minY = Math.max(world.getMinHeight() + 1, loc.getBlockY() - 8);

        for (int y = startY; y >= minY; y--) {
            Block block = world.getBlockAt(bx, y, bz);
            Block above = world.getBlockAt(bx, y + 1, bz);
            if (block.getType().isSolid() && above.getType().isAir()) {
                return new Location(world, bx + 0.5, y + 1.0, bz + 0.5);
            }
        }

        return new Location(world, bx + 0.5, loc.getY(), bz + 0.5);
    }

    private void applyIngotTransform(BlockDisplay display, float extraTilt) {
        Quaternionf rotation = new Quaternionf()
                .rotateZ((float) Math.toRadians(35.0))
                .rotateX((float) Math.toRadians(10.0) + extraTilt);

        display.setTransformation(new Transformation(
                new Vector3f(-0.5f, -0.5f, -0.5f),
                rotation,
                INGOT_SCALE,
                new Quaternionf()
        ));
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

    private double lerp(double a, double b, double t) {
        return a + ((b - a) * t);
    }
}
