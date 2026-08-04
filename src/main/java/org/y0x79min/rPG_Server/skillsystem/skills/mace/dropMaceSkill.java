package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class dropMaceSkill implements ActiveSkill {

    private static final double TARGET_RANGE = 3.5;
    private static final double SHOCKWAVE_RADIUS = 2.5;
    private static final int SHOCKWAVE_MAX_TARGETS = 3;

    @Override
    public String id() {
        return "normal.mace_whirl";
    }

    @Override
    public String displayName() {
        return "드랍 메이스";
    }

    @Override
    public String description(int lv) {
        int next = lv + 1;
        return "§7전방 §f§l" + (int) TARGET_RANGE + "블럭§7 지점에 철퇴를 떨어뜨려 직접 타격한 적 §f§l1마리§7에게 §f§l"
                + (int) Math.round(directDamagePercent(lv)) + "%§7의 피해를 주고 충격 지점 반경 §f§l"
                + String.format(java.util.Locale.US, "%.1f", SHOCKWAVE_RADIUS) + "블럭§7 내 적 §f§l최대 "
                + SHOCKWAVE_MAX_TARGETS + "마리§7에게 §f§l"
                + (int) Math.round(shockwaveDamagePercent(lv)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(lv))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(lv))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7직격 피해량: §f§l" + (int) Math.round(directDamagePercent(next)) + "%"
                + "\n§7충격파 피해량: §f§l" + (int) Math.round(shockwaveDamagePercent(next)) + "%";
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
        return 10;
    }

    @Override
    public double cooldownSeconds(int lv) {
        return 3;
    }

    @Override
    public double manaCost(int lv) {
        return 25;
    }

    @Override
    public int castDelayTicks(int lv) {
        return 2; // 0.1초
    }

    @Override
    public int recoveryTicks(int lv) {
        return 30; // 2초
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    // 선딜 중 전부 잠금
    @Override
    public boolean lockMovementDuringCast() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    // 후딜 중 이동 가능, 스킬 사용만 잠금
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
        return directDamagePercent(lv);
    }

    private double directDamagePercent(int lv) {
        return 130.0 + Math.max(0, lv - 1) * 3.0;
    }

    private double shockwaveDamagePercent(int lv) {
        return 70.0 + Math.max(0, lv - 1) * 1.5;
    }

    @Override
    public boolean canActivate(SkillSystemManager m, Player p, PlayerState s, int lv) {
        // 이제 전방에 대상이 없어도 시선 방향 TARGET_RANGE 지점에 철퇴를 떨어뜨릴 수 있음
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead())
            return false;

        LivingEntity target = findFrontTarget(m, p, TARGET_RANGE);

        String key = m.nextCastKey(p);
        p.swingMainHand();

        boolean hasDirectTarget = target != null && target.isValid() && !target.isDead();

        Location ground;
        Location start;
        Location hitPoint;
        Location buried;

        if (hasDirectTarget) {
            ground = target.getLocation().clone();
            ground.setY(target.getLocation().getBlockY());

            start = ground.clone().add(0, target.getHeight() + 2.4, 0);
            hitPoint = target.getLocation().clone().add(0, target.getHeight() * 0.95, 0);
            buried = ground.clone().add(0, -0.08, 0);
        } else {
            ground = getFallbackGroundLocation(p, TARGET_RANGE);

            start = ground.clone().add(0, 3.2, 0);
            hitPoint = ground.clone().add(0, 0.9, 0);
            buried = ground.clone().add(0, -0.08, 0);
        }

        start.setYaw(p.getLocation().getYaw());
        start.setPitch(0);
        hitPoint.setYaw(p.getLocation().getYaw());
        hitPoint.setPitch(0);
        buried.setYaw(p.getLocation().getYaw());
        buried.setPitch(0);

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.9f, 0.65f);

        FakeMaceDisplay mace = spawnFakeMace(start);

        new BukkitRunnable() {
            int tick = 0;
            boolean directHitDone = false;
            boolean shockwaveDone = false;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || !mace.isValid()) {
                    mace.remove();
                    cancel();
                    return;
                }

                // 0~8틱: 위에서 목표 위치까지 낙하
                if (tick <= 8) {
                    double t = tick / 8.0;
                    Location loc = interpolate(start, hitPoint, easeIn(t));

                    mace.teleport(loc);

                    p.getWorld().spawnParticle(
                            Particle.CRIT,
                            loc.clone().add(0, 0.25, 0),
                            5,
                            0.08,
                            0.08,
                            0.08,
                            0.0);

                    // 대상이 있을 때만 1차 직격 데미지
                    if (tick >= 7 && !directHitDone) {
                        directHitDone = true;

                        if (hasDirectTarget && target.isValid() && !target.isDead()) {
                            m.applySkillDamage(p, target, directDamagePercent(lv), key, id());

                            Location hitLoc = target.getLocation().add(0, target.getHeight() * 0.75, 0);
                            p.getWorld().playSound(hitLoc, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
                            p.getWorld().spawnParticle(
                                    Particle.DAMAGE_INDICATOR,
                                    hitLoc,
                                    8,
                                    0.2,
                                    0.2,
                                    0.2,
                                    0.0);
                        }
                    }

                    tick++;
                    return;
                }

                // 9~13틱: 땅에 절반 박히는 연출
                if (tick <= 13) {
                    double t = (tick - 8) / 5.0;
                    Location loc = interpolate(hitPoint, buried, easeOut(t));
                    mace.teleport(loc);

                    if (!shockwaveDone && tick >= 10) {
                        shockwaveDone = true;
                        doShockwave(m, p, hasDirectTarget ? target : null, buried, lv, key);
                    }

                    tick++;
                    return;
                }

                // 박힌 상태 2초 유지
                if (tick <= 33) {
                    mace.teleport(buried);
                    tick++;
                    return;
                }

                mace.remove();
                cancel();
            }
        }.runTaskTimer(m.getPlugin(), 0L, 1L);

        return true;
    }

    private LivingEntity findFrontTarget(SkillSystemManager m, Player p, double range) {
        List<LivingEntity> targets = m.findFrontMonsters(p, range, 5);
        if (targets == null || targets.isEmpty())
            return null;

        return targets.stream()
                .filter(e -> e != null && e.isValid() && !e.isDead())
                .min(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(p.getLocation())))
                .orElse(null);
    }

    private Location getFallbackGroundLocation(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        Location base = eye.clone().add(dir.multiply(range));
        base.setY(p.getLocation().getY());

        Location check = base.clone();

        // 먼저 아래쪽으로 땅 찾기
        for (int i = 0; i < 6; i++) {
            Location below = check.clone().subtract(0, 1, 0);
            if (!below.getBlock().getType().isAir()) {
                return below.getBlock().getLocation().add(0.5, 1.0, 0.5);
            }
            check.subtract(0, 1, 0);
        }

        // 아래에 땅이 없으면 플레이어 높이 기준 시선 방향 지점 사용
        return base;
    }

    private FakeMaceDisplay spawnFakeMace(Location center) {
        BlockData lodestone = Bukkit.createBlockData(Material.LODESTONE);

        BlockData endRod = Bukkit.createBlockData(Material.END_ROD);
        if (endRod instanceof Directional directional) {
            // 위아래 180도 뒤집기
            // 손잡이 튀어나온 쪽 표현용
            directional.setFacing(BlockFace.DOWN);
            endRod = directional;
        }

        BlockDisplay head = (BlockDisplay) center.getWorld().spawnEntity(center, EntityType.BLOCK_DISPLAY);
        head.setBlock(lodestone);
        head.setPersistent(false);
        head.setInterpolationDuration(1);
        head.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
        head.setTransformation(new Transformation(
                // 1.0배 블럭을 중심 정렬하려면 -0.5
                new Vector3f(-0.5f, -0.5f, -0.5f),
                new Quaternionf(),
                // 기존 0.5배 -> 2배 증가 = 1.0배
                new Vector3f(1.0f, 1.0f, 1.0f),
                new Quaternionf()));

        BlockDisplay handle = (BlockDisplay) center.getWorld().spawnEntity(center.clone().add(0, 0.95, 0),
                EntityType.BLOCK_DISPLAY);
        handle.setBlock(endRod);
        handle.setPersistent(false);
        handle.setInterpolationDuration(1);
        handle.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
        handle.setTransformation(new Transformation(
                // 2.0배 블럭을 중심 정렬하려면 -1.0
                new Vector3f(-1.0f, -1.0f, -1.0f),
                new Quaternionf(),
                // 기존 1.0배 -> 2배 증가 = 2.0배
                new Vector3f(2.0f, 2.0f, 2.0f),
                new Quaternionf()));

        return new FakeMaceDisplay(head, handle);
    }

    private void doShockwave(SkillSystemManager m,
            Player p,
            LivingEntity mainTarget,
            Location center,
            int lv,
            String key) {
        p.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.85f);
        p.getWorld().playSound(center, Sound.BLOCK_ANVIL_LAND, 1.0f, 0.75f);
        spawnImpactDustPillar(center, lv);

        p.getWorld().spawnParticle(
                Particle.EXPLOSION,
                center.clone().add(0, 0.15, 0),
                1,
                0.0,
                0.0,
                0.0,
                0.0);

        p.getWorld().spawnParticle(
                Particle.CLOUD,
                center.clone().add(0, 0.1, 0),
                100,
                1.55,
                0.12,
                1.55,
                0.12);

        p.getWorld().spawnParticle(
                Particle.CRIT,
                center.clone().add(0, 0.25, 0),
                55,
                1.35,
                0.2,
                1.35,
                0.04);

        drawGroundShockCircle(center, SHOCKWAVE_RADIUS);

        Set<UUID> damaged = new HashSet<>();

        // 메인 타겟이 있을 때만 우선 충격파 데미지 포함
        if (mainTarget != null && mainTarget.isValid() && !mainTarget.isDead()) {
            m.applySkillDamage(p, mainTarget, shockwaveDamagePercent(lv), key, id());
            damaged.add(mainTarget.getUniqueId());
        }

        List<LivingEntity> targets = m.findSkillTargets(p, center, SHOCKWAVE_RADIUS);
        targets.sort(Comparator.comparingDouble(le -> le.getLocation().distanceSquared(center)));

        for (LivingEntity le : targets) {
            if (damaged.size() >= SHOCKWAVE_MAX_TARGETS)
                break;
            if (le == null || !le.isValid() || le.isDead())
                continue;
            if (damaged.contains(le.getUniqueId()))
                continue;
            if (le.getLocation().distanceSquared(center) > SHOCKWAVE_RADIUS * SHOCKWAVE_RADIUS)
                continue;

            m.applySkillDamage(p, le, shockwaveDamagePercent(lv), key, id());
            damaged.add(le.getUniqueId());
        }
    }

    private void spawnImpactDustPillar(Location center, int lv) {
        if (center.getWorld() == null)
            return;

        BlockData blockData = getImpactBlockData(center);

        int count = Math.min(300, 100 + Math.max(0, lv - 1) * 2);

        center.getWorld().spawnParticle(
                Particle.DUST_PILLAR,
                center.clone().add(0, 1.0, 0),
                count,
                1.1,
                1.1,
                1.1,
                0.1,
                blockData);
    }

    private BlockData getImpactBlockData(Location center) {
        Location check = center.clone().subtract(0, 0.25, 0);

        for (int i = 0; i < 6; i++) {
            Material type = check.getBlock().getType();

            if (!type.isAir()) {
                return check.getBlock().getBlockData();
            }

            check.subtract(0, 1.0, 0);
        }

        return Material.STONE.createBlockData();
    }

    private void drawGroundShockCircle(Location center, double radius) {
        if (center.getWorld() == null)
            return;

        int points = 56;

        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;

            Location loc = center.clone().add(x, 0.08, z);

            center.getWorld().spawnParticle(
                    Particle.CLOUD,
                    loc,
                    2,
                    0.03,
                    0.02,
                    0.03,
                    0.01);

            if (i % 2 == 0) {
                center.getWorld().spawnParticle(
                        Particle.CRIT,
                        loc,
                        1,
                        0.02,
                        0.02,
                        0.02,
                        0.0);
            }
        }

        for (double r = 0.7; r <= radius; r += 0.7) {
            int innerPoints = Math.max(12, (int) (r * 12));
            for (int i = 0; i < innerPoints; i += 2) {
                double a = Math.PI * 2.0 * i / innerPoints;
                double x = Math.cos(a) * r;
                double z = Math.sin(a) * r;

                center.getWorld().spawnParticle(
                        Particle.DUST,
                        center.clone().add(x, 0.06, z),
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        new Particle.DustOptions(Color.fromRGB(130, 130, 130), 1.2f));
            }
        }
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

    private double easeIn(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t;
    }

    private double easeOut(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return 1.0 - Math.pow(1.0 - t, 2.0);
    }

    private static final class FakeMaceDisplay {
        private final BlockDisplay head;
        private final BlockDisplay handle;

        private FakeMaceDisplay(BlockDisplay head, BlockDisplay handle) {
            this.head = head;
            this.handle = handle;
        }

        private boolean isValid() {
            return head != null && head.isValid()
                    && handle != null && handle.isValid();
        }

        private void teleport(Location center) {
            if (center == null)
                return;

            if (head != null && head.isValid()) {
                head.teleport(center);
            }

            if (handle != null && handle.isValid()) {
                handle.teleport(center.clone().add(0, 0.95, 0));
            }
        }

        private void remove() {
            if (head != null && head.isValid()) {
                head.remove();
            }

            if (handle != null && handle.isValid()) {
                handle.remove();
            }
        }
    }
}
