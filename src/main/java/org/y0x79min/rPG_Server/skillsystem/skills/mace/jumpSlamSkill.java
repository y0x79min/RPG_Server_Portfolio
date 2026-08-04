package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class jumpSlamSkill implements ActiveSkill {

    private static final int MAX_TARGETS = 5;

    private final Map<UUID, Location> slamStartLocations = new ConcurrentHashMap<>();
    private final Set<UUID> slamFallDamageWaiting = ConcurrentHashMap.newKeySet();

    @Override
    public String id() {
        return "normal.mace_leap_slam";
    }

    @Override
    public String displayName() {
        return "점프 슬래시";
    }

    @Override
    public String description(int lv) {
        int next = lv + 1;
        return "§7도약 후 착지 지점의 반경 §f§l4블럭§7 및 전방 §f§l12블럭§7 부채꼴 범위에 있는 적 §f§l최대 "
                + MAX_TARGETS + "마리§7에게 §f§l"
                + (int) Math.round(damagePercent(lv)) + "%§7의 피해를 주고 띄워올립니다."
                + "\n이후 낙하한 적은 추가로 §f§l" + 100 + "%§7의 피해를 입습니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(lv))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(lv))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(next));
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.MACE;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.FIRST;
    }

    @Override
    public int requiredPlayerLevel() {
        return 15;
    }

    @Override
    public double cooldownSeconds(int lv) {
        return Math.max(6, 10 - ((lv - 1) * (4.0 / 9.0)));
    }

    @Override
    public double manaCost(int lv) {
        return 40;
    }

    @Override
    public int castDelayTicks(int lv) {
        return 6;
    }

    @Override
    public int recoveryTicks(int lv) {
        return 4;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int lv) {
        return 300.0 + Math.max(0, lv - 1) * 8.0;
    }

    @Override
    public void onCastStart(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead())
            return;

        Location base = p.getLocation().clone();
        slamStartLocations.put(p.getUniqueId(), base);

        Location up = findUpLocation(base, 5);
        double height = Math.max(1.0, up.getY() - base.getY());

        p.setFallDistance(0f);

        Vector velocity = p.getVelocity();
        velocity.setY(Math.min(1.35, 0.65 + height * 0.14));
        p.setVelocity(velocity);

        p.getWorld().playSound(base, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.65f);
        p.getWorld().spawnParticle(
                Particle.CLOUD,
                base.clone().add(0, 0.2, 0),
                18,
                0.35,
                0.05,
                0.35,
                0.02);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead())
            return false;

        Location base = slamStartLocations.remove(p.getUniqueId());
        if (base == null) {
            base = p.getLocation().clone();
        }

        Location current = p.getLocation().clone();

        base.setYaw(p.getLocation().getYaw());
        base.setPitch(p.getLocation().getPitch());

        String key = m.nextCastKey(p);

        p.setFallDistance(0f);
        p.setVelocity(new Vector(0, -0.75, 0));

        Location finalBase = base;

        new BukkitRunnable() {
            int tick = 0;
            final int downTicks = 3;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }

                if (tick <= downTicks) {
                    double t = tick / (double) downTicks;

                    Location mid = interpolate(current, finalBase, t);
                    mid.setYaw(finalBase.getYaw());
                    mid.setPitch(finalBase.getPitch());

                    p.teleport(mid);
                    p.setFallDistance(0f);

                    p.getWorld().spawnParticle(
                            Particle.CRIT,
                            mid.clone().add(0, 0.8, 0),
                            8,
                            0.18,
                            0.18,
                            0.18,
                            0.0);

                    tick++;
                    return;
                }

                Location land = finalBase.clone();
                land.setYaw(p.getLocation().getYaw());
                land.setPitch(p.getLocation().getPitch());

                p.teleport(land);
                p.setFallDistance(0f);
                p.setVelocity(new Vector(0, 0, 0));

                doSlam(m, p, land, lv, key);

                cancel();
            }
        }.runTaskTimer(m.getPlugin(), 0L, 1L);

        return true;
    }

    private void doSlam(SkillSystemManager m, Player p, Location base, int lv, String key) {
        final double aroundRadius = 3.5;
        final double coneRange = 8.0;
        final double coneAngle = 30.0;

        p.getWorld().playSound(base, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.8f);
        p.getWorld().playSound(base, Sound.BLOCK_ANVIL_LAND, 0.8f, 0.8f);

        p.getWorld().spawnParticle(
                Particle.EXPLOSION,
                base.clone().add(0, 0.2, 0),
                1);

        p.getWorld().spawnParticle(
                Particle.CLOUD,
                base.clone().add(0, 0.1, 0),
                65,
                1.8,
                0.1,
                1.8,
                0.08);

        p.getWorld().spawnParticle(
                Particle.CRIT,
                base.clone().add(0, 0.3, 0),
                50,
                1.6,
                0.2,
                1.6,
                0.02);

        drawShockWave(p, base, coneRange, coneAngle);

        spawnGroundBlockBurst(p, base, aroundRadius, coneRange, coneAngle);

        // 전방 부채꼴 파티클 쇼크웨이브 3번. 데미지 없음.
        spawnForwardConeShockwaveFx(m, p, base, aroundRadius, coneRange, coneAngle);

        List<LivingEntity> all = m.findSkillTargets(p, base, coneRange);
        all.sort(Comparator.comparingDouble(le -> le.getLocation().distanceSquared(base)));

        Set<LivingEntity> targets = new LinkedHashSet<>();

        for (LivingEntity le : all) {
            if (le == null || !le.isValid() || le.isDead())
                continue;

            if (le.getLocation().distanceSquared(base) <= aroundRadius * aroundRadius) {
                targets.add(le);
                if (targets.size() >= MAX_TARGETS)
                    break;
            }
        }

        for (LivingEntity le : all) {
            if (targets.size() >= MAX_TARGETS)
                break;
            if (le == null || !le.isValid() || le.isDead())
                continue;

            if (le.getLocation().distanceSquared(base) > coneRange * coneRange)
                continue;

            if (isInFrontCone(p, le, coneAngle)) {
                targets.add(le);
            }
        }

        int hit = 0;
        for (LivingEntity le : targets) {
            if (le == null || !le.isValid() || le.isDead())
                continue;

            m.applySkillDamage(p, le, damagePercent(lv), key, id());

            if (!m.isBossMonster(le)) {
                launchMonsterAndApplyFallDamage(m, p, le, key);
            }

            if (++hit >= MAX_TARGETS) {
                break;
            }
        }
    }

    private void spawnForwardConeShockwaveFx(SkillSystemManager m,
            Player p,
            Location base,
            double aroundRadius,
            double coneRange,
            double coneAngleDeg) {
        for (int wave = 0; wave < 3; wave++) {
            final int waveIndex = wave;

            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!p.isOnline() || p.isDead())
                        return;
                    if (base.getWorld() == null)
                        return;

                    spawnOneForwardConeShockwaveFx(p, base, aroundRadius, coneRange, coneAngleDeg, waveIndex);
                }
            }.runTaskLater(m.getPlugin(), wave * 4L);
        }
    }

    private void spawnOneForwardConeShockwaveFx(Player p,
            Location base,
            double aroundRadius,
            double coneRange,
            double coneAngleDeg,
            int waveIndex) {
        Vector forward = p.getLocation().getDirection().setY(0);

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }

        forward.normalize();

        double baseYaw = Math.atan2(forward.getZ(), forward.getX());

        base.getWorld().playSound(base, Sound.BLOCK_ROOTED_DIRT_BREAK, 1.15f, 0.62f + waveIndex * 0.12f);
        base.getWorld().playSound(base, Sound.ENTITY_GENERIC_EXPLODE, 0.45f, 1.25f - waveIndex * 0.1f);

        Set<String> spawned = new LinkedHashSet<>();

        for (double r = aroundRadius + 0.4; r <= coneRange; r += 0.85) {
            double ratio = Math.max(0.0, Math.min(1.0, r / coneRange));

            double height = 1.05 + ratio * 1.25;
            double thickness = 0.12 + ratio * 0.34;

            for (double a = -coneAngleDeg / 2.0; a <= coneAngleDeg / 2.0; a += 7.5) {
                double rad = baseYaw + Math.toRadians(a);

                double x = Math.cos(rad) * r;
                double z = Math.sin(rad) * r;

                Location loc = base.clone().add(x, 0, z);
                spawnOneRisingConePillar(loc, spawned, height, thickness, ratio, waveIndex);
            }
        }
    }

    private void spawnOneRisingConePillar(Location loc,
            Set<String> spawned,
            double height,
            double thickness,
            double ratio,
            int waveIndex) {
        if (loc == null || loc.getWorld() == null)
            return;

        Location ground = findGroundBlockLocation(loc);
        if (ground == null)
            return;

        String key = ground.getBlockX() + "," + ground.getBlockY() + "," + ground.getBlockZ();
        if (!spawned.add(key))
            return;

        Block block = ground.getBlock();
        Material type = block.getType();

        if (type.isAir() || !type.isSolid())
            return;

        BlockData data = block.getBlockData();

        Location base = ground.clone().add(0.5, 1.05, 0.5);

        int blockCount = 4 + (int) Math.round(ratio * 8.0);
        int dustCount = 2 + (int) Math.round(ratio * 4.0);
        int smokeCount = 1 + (int) Math.round(ratio * 3.0);

        loc.getWorld().spawnParticle(
                Particle.BLOCK,
                base,
                blockCount,
                thickness,
                0.08,
                thickness,
                0.16 + ratio * 0.08,
                data);

        loc.getWorld().spawnParticle(
                Particle.DUST_PILLAR,
                base.clone().add(0, height * 0.35, 0),
                dustCount,
                thickness * 0.65,
                height * 0.35,
                thickness * 0.65,
                0.05,
                data);

        loc.getWorld().spawnParticle(
                Particle.CLOUD,
                base.clone().add(0, height * 0.55, 0),
                smokeCount,
                thickness * 0.75,
                height * 0.22,
                thickness * 0.75,
                0.01 + ratio * 0.015);

        int flyingPieces = 2 + (int) Math.round(ratio * 4.0);
        for (int i = 0; i < flyingPieces; i++) {
            double ox = ThreadLocalRandom.current().nextDouble(-thickness, thickness);
            double oz = ThreadLocalRandom.current().nextDouble(-thickness, thickness);
            double oy = ThreadLocalRandom.current().nextDouble(0.15, height);

            loc.getWorld().spawnParticle(
                    Particle.BLOCK,
                    base.clone().add(ox, oy, oz),
                    1,
                    0,
                    0,
                    0,
                    0,
                    data);
        }

        if (waveIndex == 2 && ratio > 0.75) {
            loc.getWorld().spawnParticle(
                    Particle.EXPLOSION,
                    base.clone().add(0, 0.15, 0),
                    1,
                    0.08,
                    0.03,
                    0.08,
                    0.0);
        }
    }

    private void launchMonsterAndApplyFallDamage(SkillSystemManager m,
            Player p,
            LivingEntity le,
            String key) {
        if (le == null || !le.isValid() || le.isDead())
            return;
        if (m.isBossMonster(le))
            return;

        UUID uuid = le.getUniqueId();

        if (!slamFallDamageWaiting.add(uuid))
            return;

        le.setFallDistance(0f);

        Vector v = le.getVelocity();
        v.setY(0.85);
        le.setVelocity(v);

        le.getWorld().spawnParticle(
                Particle.CLOUD,
                le.getLocation().add(0, 0.2, 0),
                12,
                0.25,
                0.08,
                0.25,
                0.04);

        le.getWorld().playSound(
                le.getLocation(),
                Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK,
                0.7f,
                0.9f);

        new BukkitRunnable() {
            int tick = 0;
            boolean wasAirborne = false;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    slamFallDamageWaiting.remove(uuid);
                    cancel();
                    return;
                }

                if (!le.isValid() || le.isDead()) {
                    slamFallDamageWaiting.remove(uuid);
                    cancel();
                    return;
                }

                if (m.isBossMonster(le)) {
                    slamFallDamageWaiting.remove(uuid);
                    cancel();
                    return;
                }

                if (tick++ > 80) {
                    slamFallDamageWaiting.remove(uuid);
                    cancel();
                    return;
                }

                if (tick < 4) {
                    return;
                }

                if (!le.isOnGround()) {
                    wasAirborne = true;
                    return;
                }

                if (!wasAirborne) {
                    return;
                }

                slamFallDamageWaiting.remove(uuid);

                Location land = le.getLocation();

                m.applySkillDamage(p, le, 100.0, key, id() + ".fall");

                le.setFallDistance(0f);

                le.getWorld().playSound(
                        land,
                        Sound.BLOCK_ANVIL_LAND,
                        0.7f,
                        1.25f);

                le.getWorld().spawnParticle(
                        Particle.BLOCK,
                        land.clone().add(0, 0.15, 0),
                        24,
                        0.35,
                        0.08,
                        0.35,
                        0.12,
                        getGroundBlockData(land));

                le.getWorld().spawnParticle(
                        Particle.CRIT,
                        land.clone().add(0, 0.35, 0),
                        18,
                        0.35,
                        0.16,
                        0.35,
                        0.04);

                cancel();
            }
        }.runTaskTimer(m.getPlugin(), 1L, 1L);
    }

    private org.bukkit.block.data.BlockData getGroundBlockData(Location loc) {
        Location ground = findGroundBlockLocation(loc);

        if (ground != null && ground.getBlock().getType().isSolid()) {
            return ground.getBlock().getBlockData();
        }

        return org.bukkit.Material.STONE.createBlockData();
    }

    private void drawShockWave(Player p, Location base, double range, double angleDeg) {
        Vector forward = p.getLocation().getDirection().setY(0);

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }

        forward.normalize();

        double baseYaw = Math.atan2(forward.getZ(), forward.getX());

        for (double r = 1.0; r <= range; r += 0.7) {
            for (double a = -angleDeg / 2.0; a <= angleDeg / 2.0; a += 10.0) {
                double rad = baseYaw + Math.toRadians(a);

                double x = Math.cos(rad) * r;
                double z = Math.sin(rad) * r;

                Location loc = base.clone().add(x, 0.15, z);

                base.getWorld().spawnParticle(
                        Particle.CRIT,
                        loc,
                        1,
                        0.02,
                        0.02,
                        0.02,
                        0.0);

                if (((int) r) % 2 == 0) {
                    base.getWorld().spawnParticle(
                            Particle.CLOUD,
                            loc,
                            1,
                            0.02,
                            0.02,
                            0.02,
                            0.0);
                }
            }
        }
    }

    private void spawnGroundBlockBurst(Player p,
            Location base,
            double aroundRadius,
            double coneRange,
            double coneAngleDeg) {
        if (base == null || base.getWorld() == null)
            return;

        Vector forward = p.getLocation().getDirection().setY(0);

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        }

        forward.normalize();

        double baseYaw = Math.atan2(forward.getZ(), forward.getX());

        Set<String> spawned = new LinkedHashSet<>();

        for (double r = 0.8; r <= aroundRadius; r += 0.75) {
            int points = Math.max(12, (int) Math.ceil(r * 10.0));

            for (int i = 0; i < points; i++) {
                if (i % 2 != 0)
                    continue;

                double a = Math.PI * 2.0 * i / points;
                double x = Math.cos(a) * r;
                double z = Math.sin(a) * r;

                Location loc = base.clone().add(x, 0, z);
                spawnOneGroundBurstParticle(loc, spawned);
            }
        }

        for (double r = aroundRadius + 0.5; r <= coneRange; r += 0.85) {
            for (double a = -coneAngleDeg / 2.0; a <= coneAngleDeg / 2.0; a += 8.0) {
                double rad = baseYaw + Math.toRadians(a);

                double x = Math.cos(rad) * r;
                double z = Math.sin(rad) * r;

                Location loc = base.clone().add(x, 0, z);
                spawnOneGroundBurstParticle(loc, spawned);
            }
        }
    }

    private void spawnOneGroundBurstParticle(Location loc, Set<String> spawned) {
        if (loc == null || loc.getWorld() == null)
            return;

        Location ground = findGroundBlockLocation(loc);
        if (ground == null)
            return;

        String key = ground.getBlockX() + "," + ground.getBlockY() + "," + ground.getBlockZ();
        if (!spawned.add(key))
            return;

        Block block = ground.getBlock();
        Material type = block.getType();

        if (type.isAir() || !type.isSolid())
            return;

        BlockData data = block.getBlockData();

        Location particleLoc = ground.clone().add(0.5, 1.05, 0.5);

        loc.getWorld().spawnParticle(
                Particle.BLOCK,
                particleLoc,
                10,
                0.22,
                0.08,
                0.22,
                0.18,
                data);

        loc.getWorld().spawnParticle(
                Particle.DUST_PILLAR,
                particleLoc.clone().add(0, 0.15, 0),
                3,
                0.12,
                0.2,
                0.12,
                0.08,
                data);
    }

    private Location findGroundBlockLocation(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return null;

        Location check = loc.clone();

        for (int i = 0; i < 5; i++) {
            Block block = check.getBlock();

            if (!block.getType().isAir() && block.getType().isSolid()) {
                return block.getLocation();
            }

            check.subtract(0, 1.0, 0);
        }

        return null;
    }

    private Location findUpLocation(Location base, int maxUp) {
        Location up = base.clone();

        for (int i = 0; i < maxUp; i++) {
            Block feet = up.clone().add(0, 1, 0).getBlock();
            Block head = up.clone().add(0, 2, 0).getBlock();

            if (!feet.isPassable() || !head.isPassable()) {
                break;
            }

            up.add(0, 1, 0);
        }

        return up;
    }

    private Location interpolate(Location from, Location to, double t) {
        double x = from.getX() + (to.getX() - from.getX()) * t;
        double y = from.getY() + (to.getY() - from.getY()) * t;
        double z = from.getZ() + (to.getZ() - from.getZ()) * t;

        return new Location(
                from.getWorld(),
                x,
                y,
                z,
                from.getYaw(),
                from.getPitch());
    }

    private boolean isInFrontCone(Player p, LivingEntity target, double totalAngleDeg) {
        Vector dir = p.getLocation().getDirection().setY(0);

        if (dir.lengthSquared() < 0.0001) {
            return true;
        }

        dir.normalize();

        Vector to = target.getLocation()
                .toVector()
                .subtract(p.getLocation().toVector())
                .setY(0);

        if (to.lengthSquared() < 0.0001) {
            return true;
        }

        to.normalize();

        double dot = Math.max(-1.0, Math.min(1.0, dir.dot(to)));
        double ang = Math.toDegrees(Math.acos(dot));

        return ang <= totalAngleDeg / 2.0;
    }
}
