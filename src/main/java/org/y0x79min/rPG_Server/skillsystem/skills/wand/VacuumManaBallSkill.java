package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class VacuumManaBallSkill implements ActiveSkill {

    private static final String ID = "normal.vacuum_mana_ball";

    private static final double PROJECTILE_RANGE = 8.5; // 마나탄 15칸의 70%
    private static final double PROJECTILE_SPEED = 0.90; // 마나탄 0.45의 2배
    private static final double PROJECTILE_HIT_RADIUS = 1.45;

    private static final double MAX_VACUUM_RADIUS = 7.0;
    private static final double MIN_VACUUM_RADIUS_RATIO = 0.60;
    private static final int VACUUM_MAX_TARGETS = 8;

    private static final Color MAIN_COLOR = Color.fromRGB(186, 120, 255);
    private static final Color SUB_COLOR = Color.fromRGB(220, 170, 255);
    private static final Color DARK_CORE_COLOR = Color.fromRGB(115, 65, 185);
    private static final Color SKY_DUST_COLOR = Color.fromRGB(186, 120, 255);
    private static final Color PALE_PURPLE_DUST_COLOR = Color.fromRGB(220, 170, 255);

    private static final double BASE_FIRST_HIT_DAMAGE_PERCENT = 100.0;
    private static final double BASE_VACUUM_DAMAGE_PERCENT = 250.0;
    private static final double DAMAGE_INCREASE_PER_LEVEL = 5.0;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "마나 진공탄";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7빠른 마나 진공탄을 발사합니다."
                + "\n§7사거리: §f§l" + format1(PROJECTILE_RANGE) + "블럭"
                + "\n§7직격 피해량: §f§l" + (int) Math.round(firstHitDamagePercent(level)) + "%"
                + "\n§7반경 §f§l" + format1(vacuumRadius(level)) + "블럭§7의 적 최대 §f§l"
                + VACUUM_MAX_TARGETS + "마리§7를 끌어당깁니다."
                + "\n§7폭발 피해량: §f§l" + (int) Math.round(vacuumDamagePercent(level)) + "%"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l"
                + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7직격 피해: §f§l" + (int) Math.round(firstHitDamagePercent(next)) + "%"
                + "\n§7진공 폭발 피해: §f§l" + (int) Math.round(vacuumDamagePercent(next)) + "%"
                + "\n§7진공 범위: §f§l" + format1(vacuumRadius(next)) + "블럭"
                + "\n§7쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    private double firstHitDamagePercent(int level) {
        return BASE_FIRST_HIT_DAMAGE_PERCENT + Math.max(0, level - 1) * 5;
    }

    private double vacuumDamagePercent(int level) {
        return BASE_VACUUM_DAMAGE_PERCENT + Math.max(0, level - 1) * DAMAGE_INCREASE_PER_LEVEL;
    }

    private double vacuumRadius(int level) {
        int lv = Math.max(1, level);

        if (lv >= 10) {
            return MAX_VACUUM_RADIUS;
        }

        double minRadius = MAX_VACUUM_RADIUS * MIN_VACUUM_RADIUS_RATIO;

        // 1레벨 60% -> 10레벨 100%
        double progress = (lv - 1) / 9.0;

        return minRadius + ((MAX_VACUUM_RADIUS - minRadius) * progress);
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
    }

    @Override
    public int requiredPlayerLevel() {
        return 22;
    }

    @Override
    public double cooldownSeconds(int level) {
        return Math.max(8, 13 - ((level - 1) * (5.0 / 9.0)));
    }

    @Override
    public double manaCost(int level) {
        return 100.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 10;
    }

    @Override
    public int recoveryTicks(int level) {
        return 5;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return true;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int level) {
        return vacuumDamagePercent(level);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        World world = player.getWorld();

        world.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.75f, 1.75f);
        world.playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, SoundCategory.PLAYERS, 0.55f,
                1.35f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                int maxTick = castDelayTicks(level);
                if (tick >= maxTick) {
                    cancel();
                    return;
                }

                Location center = getCastPoint(player);
                double progress = (tick + 1) / (double) maxTick;

                spawnConcentrationParticles(world, center, player, progress, tick);

                if (tick == 4) {
                    world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.65f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (!player.isOnline() || player.isDead())
            return false;

        Location eye = player.getEyeLocation().clone();
        Vector direction = eye.getDirection();

        if (direction.lengthSquared() < 0.0001) {
            direction = new Vector(0.0, 0.0, 1.0);
        }

        direction.normalize();

        Location start = getCastPoint(player);
        World world = player.getWorld();

        String castKey = manager.nextCastKey(player);
        SkillSystemManager.SkillDamageSnapshot damageSnapshot = manager.createSkillDamageSnapshot(player);

        world.playSound(start, Sound.ENTITY_BREEZE_SHOOT, SoundCategory.PLAYERS, 1.0f, 0.65f);
        world.playSound(start, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.75f, 1.5f);

        Vector finalDirection = direction;

        new BukkitRunnable() {
            double traveled = 0.0;
            boolean hit = false;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || hit) {
                    cancel();
                    return;
                }

                traveled += PROJECTILE_SPEED;
                double currentTravel = Math.min(traveled, PROJECTILE_RANGE);
                Location pos = start.clone().add(finalDirection.clone().multiply(currentTravel));

                if (traveled > PROJECTILE_RANGE) {
                    triggerVacuumExplosion(manager, player, null, pos, castKey, damageSnapshot, level);
                    cancel();
                    return;
                }

                spawnProjectileBall(world, pos, finalDirection, currentTravel);

                LivingEntity target = findProjectileHitTarget(manager, pos, player);
                if (target == null) {
                    return;
                }

                hit = true;

                Location impactCenter = pos.clone();

                manager.applySkillDamage(
                        player,
                        target,
                        firstHitDamagePercent(level),
                        castKey,
                        id(),
                        damageSnapshot);

                spawnDirectHitEffect(world, target);
                triggerVacuumExplosion(manager, player, target, impactCenter, castKey, damageSnapshot, level);

                cancel();
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private Location getCastPoint(Player player) {
        Location eye = player.getEyeLocation().clone();

        Vector aimDir = eye.getDirection();
        if (aimDir.lengthSquared() < 0.0001) {
            aimDir = new Vector(0.0, 0.0, 1.0);
        }
        aimDir.normalize();

        Vector flatForward = player.getLocation().getDirection().clone().setY(0.0);
        if (flatForward.lengthSquared() < 0.0001) {
            flatForward = new Vector(0.0, 0.0, 1.0);
        }
        flatForward.normalize();

        Vector right = new Vector(-flatForward.getZ(), 0.0, flatForward.getX()).normalize();

        return eye
                .add(aimDir.clone().multiply(0.55))
                .add(right.clone().multiply(0.55));
    }

    private void spawnConcentrationParticles(World world, Location center, Player player, double progress, int tick) {
        Particle.DustOptions mainDust = new Particle.DustOptions(MAIN_COLOR, 1.25f + (float) progress * 0.7f);

        Particle.DustOptions subDust = new Particle.DustOptions(SUB_COLOR, 1.05f + (float) progress * 0.45f);

        // 마나 유도탄 차징처럼 작게 압축되는 형태
        double radius = 0.12 + (0.18 * progress);

        world.spawnParticle(
                Particle.DUST,
                center,
                3,
                radius,
                radius,
                radius,
                0.0,
                mainDust);

        world.spawnParticle(
                Particle.DUST,
                center,
                2,
                radius * 0.75,
                radius * 0.75,
                radius * 0.75,
                0.0,
                subDust);

        world.spawnParticle(
                Particle.ENCHANT,
                center,
                5,
                radius,
                radius,
                radius,
                0.02);

        // 진공 느낌용 작은 중심 코어. 크기 작게 유지해서 시야 안 가리게 함.
        if (tick % 2 == 0) {
            world.spawnParticle(
                    Particle.END_ROD,
                    center,
                    1,
                    radius * 0.35,
                    radius * 0.35,
                    radius * 0.35,
                    0.006);
        }
    }

    private void spawnProjectileBall(World world, Location center, Vector direction, double traveled) {
        Particle.DustOptions mainDust = new Particle.DustOptions(MAIN_COLOR, 1.65f);
        Particle.DustOptions subDust = new Particle.DustOptions(SUB_COLOR, 1.25f);
        Particle.DustOptions coreDust = new Particle.DustOptions(DARK_CORE_COLOR, 1.1f);

        // 마나탄보다 약 2배 크게 보이는 구형 코어
        double radius = 0.42;
        int points = 18;

        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            double b = Math.sin((traveled * 0.9) + i) * 0.65;

            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;
            double y = Math.sin(b) * radius * 0.65;

            Location p = center.clone().add(x, y, z);

            world.spawnParticle(
                    Particle.DUST,
                    p,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    i % 3 == 0 ? subDust : mainDust);
        }

        world.spawnParticle(
                Particle.DUST,
                center,
                5,
                0.16,
                0.16,
                0.16,
                0.0,
                coreDust);

        world.spawnParticle(
                Particle.ENCHANT,
                center,
                5,
                0.22,
                0.22,
                0.22,
                0.025);

        world.spawnParticle(
                Particle.END_ROD,
                center.clone().subtract(direction.clone().multiply(0.35)),
                2,
                0.08,
                0.08,
                0.08,
                0.012);
    }

    private LivingEntity findProjectileHitTarget(SkillSystemManager manager, Location pos, Player player) {
        List<LivingEntity> candidates = manager.findSkillTargets(player, pos, PROJECTILE_HIT_RADIUS);
        if (candidates.isEmpty())
            return null;

        candidates.sort(Comparator
                .comparingDouble(le -> le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0).distanceSquared(pos)));

        return candidates.get(0);
    }

    private void spawnDirectHitEffect(World world, LivingEntity target) {
        Location hit = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);

        world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.8f, 1.45f);
        world.playSound(hit, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.65f, 1.7f);

        world.spawnParticle(
                Particle.DUST,
                hit,
                18,
                0.22,
                0.22,
                0.22,
                0.0,
                new Particle.DustOptions(SUB_COLOR, 1.45f));

        world.spawnParticle(
                Particle.END_ROD,
                hit,
                12,
                0.24,
                0.24,
                0.24,
                0.02);
    }

    private void triggerVacuumExplosion(SkillSystemManager manager,
            Player player,
            LivingEntity firstTarget,
            Location center,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot damageSnapshot,
            int level) {
        World world = center.getWorld();
        if (world == null)
            return;

        double radius = vacuumRadius(level);

        world.playSound(center, Sound.BLOCK_CONDUIT_ACTIVATE, SoundCategory.PLAYERS, 1.1f, 1.6f);
        world.playSound(center, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.75f, 1.65f);
        world.playSound(center, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.85f, 0.65f);

        List<LivingEntity> targets = pickVacuumTargets(manager, player, center, firstTarget, radius);

        for (LivingEntity target : targets) {
            manager.applySkillDamage(
                    player,
                    target,
                    vacuumDamagePercent(level),
                    castKey,
                    id(),
                    damageSnapshot);

            if (firstTarget == null || !target.getUniqueId().equals(firstTarget.getUniqueId())) {
                pullTargetToCenter(manager, target, center, radius);
            }
        }

        startVacuumParticleAnimation(manager, world, center, radius);

        ActiveSkill enhancementRaw = manager.getActiveSkill(VacuumManaBallEnhancementSkill.ID);
        if (enhancementRaw instanceof VacuumManaBallEnhancementSkill enhancement) {
            enhancement.triggerAfterVacuum(
                    manager,
                    player,
                    center,
                    radius,
                    targets,
                    castKey,
                    damageSnapshot);
        }
    }

    private List<LivingEntity> pickVacuumTargets(SkillSystemManager manager,
            Player player,
            Location center,
            LivingEntity firstTarget,
            double radius) {
        List<LivingEntity> candidates = new ArrayList<>(manager.findSkillTargets(player, center, radius));
        candidates.sort(Comparator
                .comparingDouble(le -> le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0).distanceSquared(center)));

        List<LivingEntity> result = new ArrayList<>();
        Set<UUID> added = new HashSet<>();

        if (firstTarget != null && firstTarget.isValid() && !firstTarget.isDead()) {
            result.add(firstTarget);
            added.add(firstTarget.getUniqueId());
        }

        for (LivingEntity le : candidates) {
            if (result.size() >= VACUUM_MAX_TARGETS)
                break;
            if (added.contains(le.getUniqueId()))
                continue;

            result.add(le);
            added.add(le.getUniqueId());
        }

        return result;
    }

    private void pullTargetToCenter(SkillSystemManager manager, LivingEntity target, Location center, double radius) {
        if (target == null || !target.isValid() || target.isDead())
            return;
        if (manager.isBossMonster(target))
            return;

        Location body = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
        Vector toCenter = center.toVector().subtract(body.toVector());

        double distance = toCenter.length();
        if (distance < 0.15)
            return;

        double distanceRatio = Math.min(1.0, distance / radius);

        // 멀수록 강하게 빨려들어오게 함
        double strength = 0.45 + (distanceRatio * 1.25);

        Vector pull = toCenter.normalize().multiply(strength);

        // 바닥에 걸리지 않게 살짝 띄움
        pull.setY(Math.max(pull.getY(), 0.16 + distanceRatio * 0.16));

        target.setVelocity(pull);
    }

    private void startVacuumParticleAnimation(SkillSystemManager manager, World world, Location center, double radius) {
        Particle.DustOptions whiteDust = new Particle.DustOptions(Color.WHITE, 1.15f);
        Particle.DustOptions blueDust = new Particle.DustOptions(SUB_COLOR, 1.05f);
        Particle.DustOptions skyDust = new Particle.DustOptions(SKY_DUST_COLOR, 1.18f);
        Particle.DustOptions purpleDust = new Particle.DustOptions(PALE_PURPLE_DUST_COLOR, 1.08f);

        new BukkitRunnable() {
            int tick = 0;
            final int maxTick = 12;

            @Override
            public void run() {
                if (tick > maxTick) {
                    spawnVacuumCollapseCore(world, center);
                    cancel();
                    return;
                }

                double progress = tick / (double) maxTick;
                double currentRadius = radius * (1.0 - progress);

                spawnVacuumSphereFrame(world, center, currentRadius, whiteDust, blueDust, skyDust, purpleDust, tick);
                spawnVacuumSpiral(world, center, currentRadius, progress, tick);
                spawnInwardDustStreams(world, center, currentRadius, progress, skyDust, purpleDust, tick);

                if (tick == 4 || tick == 8) {
                    world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.55f, 1.85f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void spawnVacuumSphereFrame(World world,
            Location center,
            double radius,
            Particle.DustOptions whiteDust,
            Particle.DustOptions blueDust,
            Particle.DustOptions skyDust,
            Particle.DustOptions purpleDust,
            int tick) {
        if (radius <= 0.05)
            return;

        int rings = 5;
        int pointsPerRing = 24;

        for (int ring = 1; ring < rings; ring++) {
            double theta = Math.PI * ring / rings;
            double y = Math.cos(theta) * radius;
            double ringRadius = Math.sin(theta) * radius;

            for (int i = 0; i < pointsPerRing; i++) {
                if ((i + tick + ring) % 2 != 0)
                    continue;

                double phi = Math.PI * 2.0 * i / pointsPerRing;

                double x = Math.cos(phi) * ringRadius;
                double z = Math.sin(phi) * ringRadius;

                Location p = center.clone().add(x, y, z);

                world.spawnParticle(
                        Particle.DUST,
                        p,
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        (i + ring) % 3 == 0 ? blueDust : whiteDust);
            }
        }

        // 수평 테두리
        for (int i = 0; i < 36; i++) {
            if ((i + tick) % 2 != 0)
                continue;

            double a = Math.PI * 2.0 * i / 36.0;
            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;

            world.spawnParticle(
                    Particle.DUST,
                    center.clone().add(x, 0.0, z),
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    i % 4 == 0 ? purpleDust : skyDust);
        }
    }

    private void spawnVacuumSpiral(World world, Location center, double radius, double progress, int tick) {
        if (radius <= 0.05)
            return;

        Particle.DustOptions coreDust = new Particle.DustOptions(MAIN_COLOR, 1.2f);

        for (int i = 0; i < 18; i++) {
            double angle = tick * 0.65 + i * (Math.PI * 2.0 / 18.0);
            double spiralRadius = radius * (0.25 + 0.75 * (i / 18.0));

            double y = Math.sin(angle * 1.7) * radius * 0.25;

            Location p = center.clone().add(
                    Math.cos(angle) * spiralRadius,
                    y,
                    Math.sin(angle) * spiralRadius);

            // 실제로 중심으로 모이는 느낌을 위해 매 틱 radius 자체가 줄어듦
            world.spawnParticle(
                    Particle.DUST,
                    p,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    coreDust);

            if (i % 4 == 0) {
                world.spawnParticle(
                        Particle.ENCHANT,
                        p,
                        1,
                        0.03,
                        0.03,
                        0.03,
                        0.02);
            }
        }
    }

    private void spawnMovingDustToward(World world,
            Location from,
            Location to,
            Particle.DustOptions dust,
            double speed) {
        Vector velocity = to.toVector().subtract(from.toVector());

        if (velocity.lengthSquared() < 0.0001)
            return;

        velocity.normalize().multiply(speed);

        world.spawnParticle(
                Particle.DUST,
                from,
                0, // 중요: 0이면 offset이 퍼짐이 아니라 이동 벡터처럼 작동
                velocity.getX(),
                velocity.getY(),
                velocity.getZ(),
                1.0,
                dust);
    }

    private void spawnInwardDustStreams(World world,
            Location center,
            double radius,
            double progress,
            Particle.DustOptions skyDust,
            Particle.DustOptions purpleDust,
            int tick) {
        if (radius <= 0.05)
            return;

        int streams = 28;

        for (int i = 0; i < streams; i++) {
            double angle = tick * 0.36 + i * (Math.PI * 2.0 / streams);
            double heightWave = Math.sin(angle * 1.8 + tick * 0.22) * 0.45;
            double startRadius = radius * (0.65 + 0.35 * ((i % 5) / 4.0));

            Location outer = center.clone().add(
                    Math.cos(angle) * startRadius,
                    heightWave,
                    Math.sin(angle) * startRadius);

            Location inner = center.clone().add(
                    Math.cos(angle + tick * 0.08) * 0.15,
                    heightWave * 0.08,
                    Math.sin(angle + tick * 0.08) * 0.15);

            Particle.DustOptions dust = i % 3 == 0 ? purpleDust : skyDust;

            // 숫자 키우면 더 빨리 중심으로 빨려감
            spawnMovingDustToward(world, outer, inner, dust, 0.65);
        }
    }

    private void spawnVacuumCollapseCore(World world, Location center) {
        world.playSound(center, Sound.BLOCK_CONDUIT_DEACTIVATE, SoundCategory.PLAYERS, 0.9f, 1.45f);
        world.playSound(center, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.55f, 0.8f);

        world.spawnParticle(
                Particle.DUST,
                center,
                70,
                0.35,
                0.35,
                0.35,
                0.0,
                new Particle.DustOptions(Color.WHITE, 1.45f));

        world.spawnParticle(
                Particle.DUST,
                center,
                42,
                0.42,
                0.42,
                0.42,
                0.0,
                new Particle.DustOptions(SKY_DUST_COLOR, 1.35f));

        world.spawnParticle(
                Particle.DUST,
                center,
                36,
                0.34,
                0.34,
                0.34,
                0.0,
                new Particle.DustOptions(PALE_PURPLE_DUST_COLOR, 1.22f));

        world.spawnParticle(
                Particle.ENCHANT,
                center,
                35,
                0.45,
                0.45,
                0.45,
                0.05);
    }

    private Location interpolate(Location from, Location to, double progress) {
        double t = Math.max(0.0, Math.min(1.0, progress));

        double x = from.getX() + (to.getX() - from.getX()) * t;
        double y = from.getY() + (to.getY() - from.getY()) * t;
        double z = from.getZ() + (to.getZ() - from.getZ()) * t;

        return new Location(from.getWorld(), x, y, z, from.getYaw(), from.getPitch());
    }

    private String format1(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001) {
            return String.valueOf((int) Math.round(value));
        }

        return String.format(Locale.US, "%.1f", value);
    }
}
