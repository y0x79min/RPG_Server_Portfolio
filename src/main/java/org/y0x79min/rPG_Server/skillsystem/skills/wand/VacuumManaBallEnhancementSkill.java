package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

/**
 * 마나 진공탄의 3차 강화 효과를 전담한다.
 *
 * 기존 진공탄 클래스는 진공 폭발이 끝난 뒤 이 클래스만 호출하며,
 * 냉기 파티클·대상 선정·피해·눈 바닥·감속·임시 블록 정리는 모두 여기서 관리한다.
 */
public final class VacuumManaBallEnhancementSkill implements ActiveSkill, Listener {

    public static final String ID = "normal.wand.third.vacuum_mana_ball_enhancement";
    public static final int REQUIRED_PLAYER_LEVEL = 70;
    public static final int REQUIRED_FROST_ENCHANT_LEVEL = 10;

    private static final double EXPLOSION_RADIUS_MULTIPLIER = 1.30;
    private static final int ADDITIONAL_TARGETS = 3;
    private static final int DAMAGE_HITS = 3;
    private static final long FROST_DELAY_TICKS = 14L;
    private static final int DAMAGE_INTERVAL_TICKS = 5;
    // 눈 바닥은 2틱 뒤 생성되어 60틱 유지되므로 눈 내림도 제거 시점까지 이어진다.
    private static final int EFFECT_TICKS = 62;
    private static final int FROST_WAVE_TICKS = 8;

    private static final int SNOW_MAX_DROP = 10;
    private static final long SNOW_PLACEMENT_DELAY_TICKS = 2L;
    private static final int SNOW_LIFETIME_TICKS = 60;
    private static final int SLOWNESS_TICKS = 60;
    // 마나탄 빙결 장판과 같은 포션 방식. Slowness III가 50%에 가장 가까운 단계(45%)다.
    private static final int SLOWNESS_AMPLIFIER = 2;

    private static final Particle.DustOptions SKY_DUST =
            new Particle.DustOptions(Color.fromRGB(105, 220, 255), 1.25f);
    private static final Particle.DustOptions PALE_DUST =
            new Particle.DustOptions(Color.fromRGB(225, 252, 255), 1.05f);
    private static final Particle.DustOptions WHITE_DUST =
            new Particle.DustOptions(Color.WHITE, 0.90f);
    // Paper 26.2의 FLASH 파티클은 org.bukkit.Color 데이터를 반드시 요구한다.
    private static final Color SKY_FLASH_COLOR = Color.fromRGB(105, 220, 255);

    private final Map<SnowBlockKey, TemporarySnow> temporarySnowBlocks = new HashMap<>();
    private long snowGeneration;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "마나 진공탄 강화";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int nextLevel = safeLevel + 1;
        return "§7활성화하면 마나 진공탄의 기존 끌어당김이 끝난 뒤 냉기 폭발을 추가합니다."
                + "\n§7넓어진 범위에서 기존 대상과 적 최대 §f§l" + ADDITIONAL_TARGETS
                + "마리§7를 추가로 공격합니다."
                + "\n§7피해량: §f§l" + format(damagePercent(safeLevel))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§7바닥에 §f§l3초§7 동안 눈을 깔고, 피해받은 적을 §f§l3초§7 동안 느리게 합니다."
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + format(damagePercent(nextLevel))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.THIRD;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(FrostEnchantSkill.ID, REQUIRED_FROST_ENCHANT_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 0.0;
    }

    @Override
    public double manaCost(int level) {
        return 0.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 0;
    }

    @Override
    public int recoveryTicks(int level) {
        return 0;
    }

    @Override
    public boolean canCancelRecovery() {
        return true;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 250.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public boolean isEnabled(PlayerState state) {
        return state != null
                && state.isThirdJobCompleted()
                && state.getLevel() >= REQUIRED_PLAYER_LEVEL
                && state.getNormalSkillLevels().getOrDefault(FrostEnchantSkill.ID, 1)
                        >= REQUIRED_FROST_ENCHANT_LEVEL
                && state.isNormalSkillEnabled(ID);
    }

    public void triggerAfterVacuum(SkillSystemManager manager,
            Player player,
            Location center,
            double originalVacuumRadius,
            List<LivingEntity> originalVacuumTargets,
            String vacuumCastKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        if (manager == null || player == null || center == null || center.getWorld() == null
                || originalVacuumRadius <= 0.0) {
            return;
        }

        PlayerState state = manager.getPlugin().getPlayerStateManager().getState(player.getUniqueId());
        if (!isEnabled(state)) {
            return;
        }

        int level = Math.max(1, state.getNormalSkillLevels().getOrDefault(ID, 1));
        double radius = originalVacuumRadius * EXPLOSION_RADIUS_MULTIPLIER;
        String enhancementCastKey = (vacuumCastKey == null || vacuumCastKey.isBlank()
                ? manager.nextCastKey(player)
                : vacuumCastKey) + ".vacuum_frost";
        List<LivingEntity> priorityTargets = originalVacuumTargets == null
                ? List.of()
                : new ArrayList<>(originalVacuumTargets);

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            if (!player.isOnline() || player.isDead() || center.getWorld() == null
                    || !player.getWorld().equals(center.getWorld())) {
                return;
            }
            triggerFrostExplosion(
                    manager,
                    player,
                    center.clone(),
                    radius,
                    priorityTargets,
                    level,
                    enhancementCastKey,
                    snapshot);
        }, FROST_DELAY_TICKS);

        if (manager.getPlugin().getQuestManager() != null) {
            manager.getPlugin().getQuestManager().onNormalSkillUsed(player, requiredPlayerLevel());
        }
    }

    private void triggerFrostExplosion(SkillSystemManager manager,
            Player player,
            Location center,
            double radius,
            List<LivingEntity> originalTargets,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }

        List<LivingEntity> targets = selectExplosionTargets(manager, player, center, radius, originalTargets);
        Set<SnowBlockKey> snowField = new LinkedHashSet<>();
        double percent = damagePercent(level);

        // 공통 스킬 넉백 키를 미리 소모해 냉기 폭발 3타에는 넉백이 전혀 발생하지 않게 한다.
        for (LivingEntity target : targets) {
            manager.tryConsumeSkillHitKnockback(castKey, target);
        }

        world.playSound(center, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1.05f, 0.72f);
        world.playSound(center, Sound.ENTITY_PLAYER_HURT_FREEZE, SoundCategory.PLAYERS, 0.82f, 0.82f);
        world.playSound(center, Sound.BLOCK_CONDUIT_DEACTIVATE, SoundCategory.PLAYERS, 0.70f, 1.70f);
        spawnInitialOutwardBurst(world, center, radius);

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            if (!player.isOnline() || player.isDead() || center.getWorld() == null
                    || !player.getWorld().equals(center.getWorld())) {
                return;
            }
            snowField.addAll(placeTemporarySnowField(manager, center, radius));
        }, SNOW_PLACEMENT_DELAY_TICKS);

        new BukkitRunnable() {
            int tick;
            int hitIndex;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || center.getWorld() == null
                        || !player.getWorld().equals(center.getWorld())) {
                    cancel();
                    return;
                }

                spawnFrostWave(world, center, radius, tick);
                spawnSnowfall(world, center, radius);

                if (tick % DAMAGE_INTERVAL_TICKS == 0 && hitIndex < DAMAGE_HITS) {
                    for (LivingEntity target : targets) {
                        if (!isLiveTargetInWorld(target, world)) {
                            continue;
                        }
                        manager.applySkillDamage(player, target, percent, castKey, ID, snapshot);
                        spawnTargetFrostHit(target, hitIndex);
                        if (isStandingOnTemporarySnow(target, snowField)) {
                            target.addPotionEffect(new PotionEffect(
                                    PotionEffectType.SLOWNESS,
                                    SLOWNESS_TICKS,
                                    SLOWNESS_AMPLIFIER,
                                    false,
                                    false,
                                    true));
                        }
                    }
                    hitIndex++;
                }

                tick++;
                if (tick >= EFFECT_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private List<LivingEntity> selectExplosionTargets(SkillSystemManager manager,
            Player player,
            Location center,
            double radius,
            List<LivingEntity> originalTargets) {
        LinkedHashMap<UUID, LivingEntity> selected = new LinkedHashMap<>();

        // 진공탄에 이미 맞은 대상은 현재 위치와 관계없이 가장 먼저 보장한다.
        for (LivingEntity target : originalTargets) {
            if (isLiveTargetInWorld(target, center.getWorld()) && manager.isValidSkillTarget(player, target)) {
                selected.putIfAbsent(target.getUniqueId(), target);
            }
        }

        List<LivingEntity> expandedCandidates = new ArrayList<>(manager.findSkillTargets(player, center, radius));
        expandedCandidates.sort(Comparator.comparingDouble(target ->
                target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0).distanceSquared(center)));

        int addedTargets = 0;
        for (LivingEntity target : expandedCandidates) {
            if (selected.containsKey(target.getUniqueId())) {
                continue;
            }
            selected.put(target.getUniqueId(), target);
            addedTargets++;
            if (addedTargets >= ADDITIONAL_TARGETS) {
                break;
            }
        }

        return new ArrayList<>(selected.values());
    }

    private Set<SnowBlockKey> placeTemporarySnowField(SkillSystemManager manager,
            Location center,
            double radius) {
        World world = center.getWorld();
        if (world == null) {
            return Set.of();
        }

        long generation = ++snowGeneration;
        Set<SnowBlockKey> placed = new LinkedHashSet<>();
        int horizontalRadius = (int) Math.ceil(radius);
        double radiusSquared = radius * radius;

        for (int dx = -horizontalRadius; dx <= horizontalRadius; dx++) {
            for (int dz = -horizontalRadius; dz <= horizontalRadius; dz++) {
                if ((dx * dx) + (dz * dz) > radiusSquared) {
                    continue;
                }

                int x = center.getBlockX() + dx;
                int z = center.getBlockZ() + dz;
                Block snowBlock = findSnowPlacementBlock(world, x, z, center.getBlockY());
                if (snowBlock == null) {
                    continue;
                }

                SnowBlockKey key = SnowBlockKey.of(snowBlock);
                TemporarySnow previous = temporarySnowBlocks.get(key);
                if (previous != null && snowBlock.getType() == Material.SNOW) {
                    temporarySnowBlocks.put(key, new TemporarySnow(generation, previous.originalData()));
                    placed.add(key);
                    continue;
                }
                if (!snowBlock.getType().isAir()) {
                    continue;
                }

                BlockData originalData = snowBlock.getBlockData().clone();
                Snow snow = (Snow) Material.SNOW.createBlockData();
                snow.setLayers(1);
                snowBlock.setBlockData(snow, false);
                temporarySnowBlocks.put(key, new TemporarySnow(generation, originalData));
                placed.add(key);
            }
        }

        Bukkit.getScheduler().runTaskLater(
                manager.getPlugin(),
                () -> removeSnowGeneration(generation, placed),
                SNOW_LIFETIME_TICKS);
        return placed;
    }

    private Block findSnowPlacementBlock(World world, int x, int z, int centerY) {
        int startY = Math.min(world.getMaxHeight() - 2, centerY);
        int minY = Math.max(world.getMinHeight(), startY - SNOW_MAX_DROP);

        for (int supportY = startY; supportY >= minY; supportY--) {
            Block support = world.getBlockAt(x, supportY, z);
            if (!support.getType().isSolid()) {
                continue;
            }

            Block above = world.getBlockAt(x, supportY + 1, z);
            SnowBlockKey aboveKey = SnowBlockKey.of(above);
            if (above.getType().isAir()
                    || (above.getType() == Material.SNOW && temporarySnowBlocks.containsKey(aboveKey))) {
                return above;
            }
            return null;
        }
        return null;
    }

    private void removeSnowGeneration(long generation, Set<SnowBlockKey> keys) {
        for (SnowBlockKey key : keys) {
            TemporarySnow snow = temporarySnowBlocks.get(key);
            if (snow == null || snow.generation() != generation) {
                continue;
            }

            Block block = key.resolve();
            if (block != null && block.getType() == Material.SNOW) {
                block.setBlockData(snow.originalData().clone(), false);
            }
            temporarySnowBlocks.remove(key);
        }
    }

    private boolean isStandingOnTemporarySnow(LivingEntity target, Set<SnowBlockKey> snowField) {
        Location feet = target.getLocation();
        SnowBlockKey feetKey = SnowBlockKey.of(feet.getBlock());
        if (snowField.contains(feetKey) && temporarySnowBlocks.containsKey(feetKey)) {
            return true;
        }

        Block below = feet.clone().subtract(0.0, 1.0, 0.0).getBlock();
        SnowBlockKey belowKey = SnowBlockKey.of(below);
        return snowField.contains(belowKey) && temporarySnowBlocks.containsKey(belowKey);
    }

    private void spawnInitialOutwardBurst(World world, Location center, double radius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int streams = 72;

        for (int i = 0; i < streams; i++) {
            double angle = Math.PI * 2.0 * i / streams;
            double horizontalSpeed = 0.20 + random.nextDouble(0.04, 0.15);
            double ySpeed = random.nextDouble(0.015, 0.095);
            Vector outward = new Vector(
                    Math.cos(angle) * horizontalSpeed,
                    ySpeed,
                    Math.sin(angle) * horizontalSpeed);
            Location origin = center.clone().add(0.0, random.nextDouble(0.15, 0.65), 0.0);
            Particle.DustOptions dust = i % 3 == 0 ? PALE_DUST : SKY_DUST;
            world.spawnParticle(
                    Particle.DUST,
                    origin,
                    0,
                    outward.getX(),
                    outward.getY(),
                    outward.getZ(),
                    1.0,
                    dust,
                    true);

            if (i % 4 == 0) {
                world.spawnParticle(
                        Particle.SNOWFLAKE,
                        origin,
                        0,
                        outward.getX() * 0.75,
                        outward.getY(),
                        outward.getZ() * 0.75,
                        1.0);
            }
        }

        world.spawnParticle(Particle.CLOUD, center.clone().add(0.0, 0.35, 0.0),
                32, 0.48, 0.22, 0.48, 0.035);
    }

    private void spawnFrostWave(World world, Location center, double radius, int tick) {
        if (tick > FROST_WAVE_TICKS) {
            return;
        }

        double progress = (tick + 1) / (double) (FROST_WAVE_TICKS + 1);
        double currentRadius = radius * progress;
        if (tick == 0 || tick == FROST_WAVE_TICKS / 2 || tick == FROST_WAVE_TICKS) {
            spawnSkyWaveFlashes(world, center, currentRadius, tick);
        }

        int points = 44;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points + tick * 0.045;
            double y = 0.18 + Math.sin(angle * 3.0 + tick * 0.35) * 0.12;
            Location point = center.clone().add(
                    Math.cos(angle) * currentRadius,
                    y,
                    Math.sin(angle) * currentRadius);
            world.spawnParticle(
                    Particle.DUST,
                    point,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    i % 4 == 0 ? WHITE_DUST : (i % 2 == 0 ? PALE_DUST : SKY_DUST),
                    true);

            if ((i + tick) % 6 == 0) {
                world.spawnParticle(Particle.SNOWFLAKE, point, 1, 0.04, 0.06, 0.04, 0.018);
            }
        }
    }

    private void spawnSkyWaveFlashes(World world, Location center, double currentRadius, int tick) {
        for (int i = 0; i < 4; i++) {
            double angle = tick * 0.18 + i * (Math.PI * 0.5);
            Location flash = center.clone().add(
                    Math.cos(angle) * currentRadius,
                    0.28,
                    Math.sin(angle) * currentRadius);
            world.spawnParticle(
                    Particle.FLASH,
                    flash,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    SKY_FLASH_COLOR,
                    true);
            world.spawnParticle(Particle.DUST, flash, 16, 0.16, 0.12, 0.16, 0.0, SKY_DUST, true);
            world.spawnParticle(Particle.DUST, flash, 8, 0.10, 0.08, 0.10, 0.0, PALE_DUST, true);
        }
    }

    private void spawnSnowfall(World world, Location center, double radius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 14; i++) {
            double distance = Math.sqrt(random.nextDouble()) * radius;
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            Location snow = center.clone().add(
                    Math.cos(angle) * distance,
                    random.nextDouble(0.8, 3.8),
                    Math.sin(angle) * distance);
            world.spawnParticle(Particle.SNOWFLAKE, snow, 1, 0.05, 0.12, 0.05, 0.018);
            if (i % 4 == 0) {
                world.spawnParticle(Particle.DUST, snow, 1, 0.03, 0.05, 0.03, 0.0, PALE_DUST, true);
            }
        }
    }

    private void spawnTargetFrostHit(LivingEntity target, int hitIndex) {
        Location hit = target.getLocation().add(0.0, target.getHeight() * 0.50, 0.0);
        World world = hit.getWorld();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.SNOWFLAKE, hit, 12, 0.24, 0.30, 0.24, 0.045);
        world.spawnParticle(Particle.DUST, hit, 10, 0.22, 0.28, 0.22, 0.0,
                hitIndex % 2 == 0 ? SKY_DUST : PALE_DUST, true);
        world.playSound(hit, Sound.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.PLAYERS,
                0.45f, 1.45f + hitIndex * 0.10f);
    }

    private boolean isLiveTargetInWorld(LivingEntity target, World world) {
        return target != null
                && world != null
                && target.isValid()
                && !target.isDead()
                && target.getWorld().equals(world);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporarySnowBreak(BlockBreakEvent event) {
        SnowBlockKey key = SnowBlockKey.of(event.getBlock());
        if (event.getBlock().getType() == Material.SNOW && temporarySnowBlocks.containsKey(key)) {
            event.setCancelled(true);
        }
    }

    public void shutdown() {
        for (Map.Entry<SnowBlockKey, TemporarySnow> entry : new ArrayList<>(temporarySnowBlocks.entrySet())) {
            Block block = entry.getKey().resolve();
            if (block != null && block.getType() == Material.SNOW) {
                block.setBlockData(entry.getValue().originalData().clone(), false);
            }
        }
        temporarySnowBlocks.clear();
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    private record TemporarySnow(long generation, BlockData originalData) {
    }

    private record SnowBlockKey(UUID worldId, int x, int y, int z) {

        private static SnowBlockKey of(Block block) {
            return new SnowBlockKey(
                    block.getWorld().getUID(),
                    block.getX(),
                    block.getY(),
                    block.getZ());
        }

        private Block resolve() {
            World world = Bukkit.getWorld(worldId);
            return world == null ? null : world.getBlockAt(x, y, z);
        }
    }
}
