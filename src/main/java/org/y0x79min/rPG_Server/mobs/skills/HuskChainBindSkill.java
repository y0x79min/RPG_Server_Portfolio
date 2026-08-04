package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.EntityEquipment;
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
import java.util.stream.Collectors;

public class HuskChainBindSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 7L * 20L;
    private static final long CAST_TICKS = 3L * 20L;

    private static final double TRIGGER_RANGE = 10.0;
    private static final int MAX_TARGETS = 2;

    private static final long PREP_TICKS = 10L;              // 0.5초
    private static final long PROJECTILE_LIFE_TICKS = 20L;   // 1초
    private static final long AI_RESTORE_AFTER_FIRE = 20L;   // 발사 후 1초
    private static final int MAX_CHAIN_BLOCKS = 10;

    private static final double DAMAGE_MULTIPLIER = 2.0;
    private static final long ROOT_TICKS = 40L;              // 2초

    private static final double HIT_RADIUS = 0.75;
    private static final double SEGMENT_SPACING = 1.0;

    // 이전보다 절반 속도
    private static final double SEGMENT_MOVE_PER_TICK = 0.35;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, ItemStack> oldMainHand = new HashMap<>();
    private final Map<UUID, ItemStack> oldOffHand = new HashMap<>();

    public HuskChainBindSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "rusted_chain_bind";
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
        if (!(caster instanceof Mob)) return false;
        if (!caster.isValid() || caster.isDead()) return false;

        List<Player> targets = findTargets(inst);
        return !targets.isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Mob mob)) return;
        if (!caster.isValid() || caster.isDead()) return;

        UUID casterId = caster.getUniqueId();

        prevAi.put(casterId, mob.hasAI());
        mob.setAI(false);
        caster.setVelocity(new Vector(0, 0, 0));

        equipChainInBothHands(caster);
        playPrepEffects(caster);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!caster.isValid() || caster.isDead()) {
                restoreHands(caster);
                restoreAI(caster);
                return;
            }

            fireChains(inst);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (caster.isValid() && !caster.isDead()) {
                    restoreAI(caster);
                    restoreHands(caster);
                }
            }, AI_RESTORE_AFTER_FIRE);

        }, PREP_TICKS);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 발사는 onCastStart 내부 스케줄에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null) return;

        restoreHands(caster);
        if (caster instanceof Mob) {
            restoreAI(caster);
        }
    }

    private List<Player> findTargets(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Mob mob)) return Collections.emptyList();

        World world = caster.getWorld();
        Location origin = caster.getLocation();

        List<Player> result = new ArrayList<>(MAX_TARGETS);

        // 1순위: 현재 AI가 쫓고 있는 타깃
        LivingEntity currentTarget = mob.getTarget();
        if (currentTarget instanceof Player currentPlayer) {
            if (isValidSkillTarget(currentPlayer, world, origin)) {
                result.add(currentPlayer);
            }
        }

        // 2순위: 현재 타깃 제외, 자신을 때린 플레이어들 중 가장 가까운 1명
        Optional<Player> nearestOtherDamager = inst.getDamageByPlayer().keySet().stream()
                .map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .filter(Player::isOnline)
                .filter(p -> isValidSkillTarget(p, world, origin))
                .filter(p -> result.stream().noneMatch(existing -> existing.getUniqueId().equals(p.getUniqueId())))
                .min(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(origin)));

        nearestOtherDamager.ifPresent(result::add);

        // 혹시 current target이 없어서 1명도 못 넣었으면, 기존처럼 맞은 플레이어 중 가까운 순으로 보정
        if (result.isEmpty()) {
            return inst.getDamageByPlayer().keySet().stream()
                    .map(Bukkit::getPlayer)
                    .filter(Objects::nonNull)
                    .filter(Player::isOnline)
                    .filter(p -> isValidSkillTarget(p, world, origin))
                    .sorted(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(origin)))
                    .limit(MAX_TARGETS)
                    .collect(Collectors.toList());
        }

        return result;
    }

    private boolean isValidSkillTarget(Player p, World world, Location origin) {
        return !p.isDead()
                && p.getWorld().equals(world)
                && p.getGameMode() != GameMode.SPECTATOR
                && p.getLocation().distanceSquared(origin) <= TRIGGER_RANGE * TRIGGER_RANGE;
    }

    private void playPrepEffects(LivingEntity caster) {
        World world = caster.getWorld();

        world.playSound(caster.getLocation(), Sound.BLOCK_CHAIN_PLACE, SoundCategory.HOSTILE, 1.3f, 0.8f);
        world.playSound(caster.getLocation(), Sound.BLOCK_CHAIN_HIT, SoundCategory.HOSTILE, 1.2f, 0.75f);
        world.playSound(caster.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, SoundCategory.HOSTILE, 1.1f, 0.85f);

        new BukkitRunnable() {
            long t = 0;

            @Override
            public void run() {
                if (!caster.isValid() || caster.isDead()) {
                    cancel();
                    return;
                }

                Location base = caster.getLocation().clone().add(0, 1.0, 0);

                world.spawnParticle(
                        Particle.CRIT,
                        base,
                        6,
                        0.35, 0.45, 0.35,
                        0.02
                );
                world.spawnParticle(
                        Particle.SMOKE,
                        base,
                        4,
                        0.25, 0.25, 0.25,
                        0.005
                );
                world.spawnParticle(
                        Particle.DUST,
                        base,
                        8,
                        0.35, 0.5, 0.35,
                        0,
                        new Particle.DustOptions(Color.fromRGB(158, 112, 74), 1.1f)
                );

                if (t % 3L == 0L) {
                    world.playSound(caster.getLocation(), Sound.BLOCK_CHAIN_STEP, SoundCategory.HOSTILE, 0.9f, 0.7f);
                }

                caster.setVelocity(new Vector(0, 0, 0));

                t++;
                if (t >= PREP_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void fireChains(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!caster.isValid() || caster.isDead()) return;

        List<Player> targets = findTargets(inst);
        if (targets.isEmpty()) return;

        World world = caster.getWorld();

        world.playSound(caster.getLocation(), Sound.BLOCK_CHAIN_BREAK, SoundCategory.HOSTILE, 1.2f, 1.0f);
        world.playSound(caster.getLocation(), Sound.BLOCK_CHAIN_FALL, SoundCategory.HOSTILE, 1.15f, 0.9f);
        world.playSound(caster.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.HOSTILE, 0.9f, 0.75f);

        List<Location> lockedTargetPositions = targets.stream()
                .map(p -> p.getLocation().clone().add(0, 0.9, 0))
                .collect(Collectors.toList());

        for (Location locked : lockedTargetPositions) {
            launchSingleChain(inst, locked);
        }
    }

    private void launchSingleChain(MonsterInstance inst, Location lockedTargetLocation) {
        LivingEntity caster = inst.getEntity();
        if (!caster.isValid() || caster.isDead()) return;

        World world = caster.getWorld();
        Location start = caster.getLocation().clone().add(0, 1.1, 0);

        Vector dir = lockedTargetLocation.toVector().subtract(start.toVector());
        dir.setY(dir.getY() * 0.7);
        if (dir.lengthSquared() < 0.0001) {
            dir = caster.getLocation().getDirection().clone();
        }
        dir.normalize();

        double targetDistance = Math.min(MAX_CHAIN_BLOCKS, start.distance(lockedTargetLocation));
        if (targetDistance < 1.0) targetDistance = 1.0;

        final double maxTravel = targetDistance;
        final double damage = inst.getStats().getAttack() * DAMAGE_MULTIPLIER;

        Set<UUID> hitPlayers = new HashSet<>();
        List<Entity> spawnedSegments = new ArrayList<>();

        Vector finalDir = dir.clone();
        new BukkitRunnable() {
            double headDistance = 0.0;
            double nextSpawnAt = 0.0;
            long lived = 0L;

            @Override
            public void run() {
                if (!caster.isValid() || caster.isDead()) {
                    removeAll(spawnedSegments);
                    cancel();
                    return;
                }

                lived++;

                if (lived % 4L == 1L) {
                    world.playSound(start, Sound.BLOCK_CHAIN_STEP, SoundCategory.HOSTILE, 0.7f, 1.25f);
                }

                headDistance += SEGMENT_MOVE_PER_TICK;
                if (headDistance > maxTravel) headDistance = maxTravel;

                while (nextSpawnAt <= headDistance && nextSpawnAt <= maxTravel) {
                    Location segSpawn = start.clone().add(finalDir.clone().multiply(nextSpawnAt));
                    ItemDisplay segment = spawnChainSegment(segSpawn, finalDir);
                    spawnedSegments.add(segment);
                    nextSpawnAt += SEGMENT_SPACING;
                }

                for (int i = 0; i < spawnedSegments.size(); i++) {
                    Entity e = spawnedSegments.get(i);
                    if (!(e instanceof ItemDisplay disp) || !disp.isValid()) continue;

                    double segmentFront = headDistance - ((spawnedSegments.size() - 1 - i) * SEGMENT_SPACING);
                    if (segmentFront < 0) segmentFront = 0;
                    if (segmentFront > maxTravel) segmentFront = maxTravel;

                    Location moveTo = start.clone().add(finalDir.clone().multiply(segmentFront));
                    moveSegment(disp, moveTo, finalDir);

                    for (Entity near : world.getNearbyEntities(moveTo, HIT_RADIUS, 1.0, HIT_RADIUS, ent -> ent instanceof Player)) {
                        Player p = (Player) near;
                        if (!p.isOnline() || p.isDead()) continue;
                        if (p.getGameMode() == GameMode.SPECTATOR) continue;
                        if (hitPlayers.contains(p.getUniqueId())) continue;

                        hitPlayers.add(p.getUniqueId());

                        damagePlayer(inst, p, damage);
                        applyRoot(p);
                        spawnBindVisual(p);

                        world.playSound(p.getLocation(), Sound.BLOCK_CHAIN_HIT, SoundCategory.PLAYERS, 1.1f, 0.8f);
                        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, SoundCategory.PLAYERS, 0.9f, 0.9f);
                    }
                }

                if (headDistance >= maxTravel || lived >= PROJECTILE_LIFE_TICKS * 2L) {
                    removeAll(spawnedSegments);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private ItemDisplay spawnChainSegment(Location loc, Vector dir) {
        World world = loc.getWorld();
        ItemDisplay disp = (ItemDisplay) world.spawnEntity(loc, EntityType.ITEM_DISPLAY);

        disp.setItemStack(new ItemStack(Material.EXPOSED_COPPER_CHAIN));
        disp.setBillboard(Display.Billboard.FIXED);
        disp.setPersistent(false);
        disp.setGlowing(false);
        disp.setInterpolationDuration(1);
        disp.setInterpolationDelay(0);

        disp.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                chainRotation(dir),
                new Vector3f(1.15f, 1.15f, 1.15f),
                new Quaternionf()
        ));

        return disp;
    }

    private void moveSegment(ItemDisplay disp, Location to, Vector dir) {
        if (!disp.isValid()) return;

        disp.teleport(to);

        disp.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                chainRotation(dir),
                new Vector3f(1.15f, 1.15f, 1.15f),
                new Quaternionf()
        ));

        World w = to.getWorld();
        if (w != null) {
            w.spawnParticle(
                    Particle.DUST,
                    to,
                    2,
                    0.05, 0.05, 0.05,
                    0,
                    new Particle.DustOptions(Color.fromRGB(163, 116, 82), 0.8f)
            );
        }
    }

    /**
     * EXPOSED_COPPER_CHAIN 아이템의 길이축(Y축)을 발사 방향(dir)으로 맞춘다.
     * roll(비틀림)을 최소화해서 조각들이 ////// 처럼 보이지 않고
     * 한 줄 ---------- 로 이어지게 만든다.
     */
    private Quaternionf chainRotation(Vector dir) {
        Vector n = dir.clone();
        if (n.lengthSquared() < 1.0e-6) {
            n = new Vector(0, 1, 0);
        }
        n.normalize();

        return new Quaternionf().rotateTo(
                new Vector3f(0f, 1f, 0f),
                new Vector3f((float) n.getX(), (float) n.getY(), (float) n.getZ())
        );
    }

    private void applyRoot(Player player) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) ROOT_TICKS, 10, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, (int) ROOT_TICKS, 250, false, false, true));
        player.setFreezeTicks((int) ROOT_TICKS + 20);

        new BukkitRunnable() {
            long t = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                player.setVelocity(new Vector(0, Math.min(player.getVelocity().getY(), 0), 0));

                t++;
                if (t >= ROOT_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnBindVisual(Player player) {
        List<ItemDisplay> displays = new ArrayList<>();

        double[] heights = new double[] {0.2, 0.75, 1.25};

        for (double h : heights) {
            displays.addAll(spawnSquareChainLayer(player.getLocation().clone().add(0, h, 0)));
        }

        new BukkitRunnable() {
            long t = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    removeAll(displays);
                    cancel();
                    return;
                }

                Location base = player.getLocation().clone();

                int layerIndex = 0;
                for (double h : heights) {
                    Location center = base.clone().add(0, h, 0);

                    for (int i = 0; i < 4; i++) {
                        int idx = layerIndex * 4 + i;
                        if (idx >= displays.size()) continue;
                        ItemDisplay disp = displays.get(idx);
                        if (disp == null || !disp.isValid()) continue;

                        Location target = squareSegmentLocation(center, i);
                        disp.teleport(target);
                    }

                    layerIndex++;
                }

                if (t % 5L == 0L) {
                    player.getWorld().spawnParticle(
                            Particle.CRIT,
                            base.clone().add(0, 1.0, 0),
                            6,
                            0.35, 0.6, 0.35,
                            0.02
                    );
                }

                t++;
                if (t >= ROOT_TICKS) {
                    removeAll(displays);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private List<ItemDisplay> spawnSquareChainLayer(Location center) {
        List<ItemDisplay> layer = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Location at = squareSegmentLocation(center, i);
            ItemDisplay disp = (ItemDisplay) center.getWorld().spawnEntity(at, EntityType.ITEM_DISPLAY);
            disp.setItemStack(new ItemStack(Material.EXPOSED_COPPER_CHAIN));
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setPersistent(false);
            disp.setGlowing(false);

            Quaternionf rot;
            Vector3f scale;

            if (i == 0 || i == 1) {
                rot = new Quaternionf().rotateY(0f).rotateZ((float) Math.toRadians(90));
                scale = new Vector3f(1.7f, 1.0f, 1.0f);
            } else {
                rot = new Quaternionf().rotateY((float) Math.toRadians(90)).rotateZ((float) Math.toRadians(90));
                scale = new Vector3f(1.7f, 1.0f, 1.0f);
            }

            disp.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    rot,
                    scale,
                    new Quaternionf()
            ));

            layer.add(disp);
        }
        return layer;
    }

    private Location squareSegmentLocation(Location center, int index) {
        double offset = 0.42;

        return switch (index) {
            case 0 -> center.clone().add(0, 0, -offset);
            case 1 -> center.clone().add(0, 0, offset);
            case 2 -> center.clone().add(offset, 0, 0);
            default -> center.clone().add(-offset, 0, 0);
        };
    }

    private void equipChainInBothHands(LivingEntity caster) {
        EntityEquipment eq = caster.getEquipment();
        if (eq == null) return;

        UUID id = caster.getUniqueId();

        oldMainHand.put(id, cloneOrNull(eq.getItemInMainHand()));
        oldOffHand.put(id, cloneOrNull(eq.getItemInOffHand()));

        eq.setItemInMainHand(new ItemStack(Material.EXPOSED_COPPER_CHAIN));
        eq.setItemInOffHand(new ItemStack(Material.EXPOSED_COPPER_CHAIN));
    }

    private void restoreHands(LivingEntity caster) {
        EntityEquipment eq = caster.getEquipment();
        if (eq == null) return;

        UUID id = caster.getUniqueId();

        if (oldMainHand.containsKey(id)) {
            eq.setItemInMainHand(oldMainHand.remove(id));
        }
        if (oldOffHand.containsKey(id)) {
            eq.setItemInOffHand(oldOffHand.remove(id));
        }
    }

    private ItemStack cloneOrNull(ItemStack item) {
        return item == null ? null : item.clone();
    }

    private void restoreAI(LivingEntity caster) {
        if (!(caster instanceof Mob mob)) return;

        Boolean old = prevAi.remove(caster.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }

    private void removeAll(Collection<? extends Entity> entities) {
        for (Entity e : entities) {
            if (e != null && e.isValid()) {
                e.remove();
            }
        }
    }
}
