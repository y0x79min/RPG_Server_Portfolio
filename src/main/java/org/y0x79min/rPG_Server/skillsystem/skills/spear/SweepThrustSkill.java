package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.concurrent.ThreadLocalRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SweepThrustSkill implements ActiveSkill {
    public static final String ID = "normal.spear_sweep_thrust";
    public static final double DASH_TARGET_RANGE = 10.4;

    private static final double TARGET_BACK_DISTANCE = 2.6;

    private final Map<UUID, UUID> preparedTargets = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "돌격 찌르기";
    }

    @Override
    public String description(int lv) {
        int next = lv + 1;
        return "§7활성화 중 좌클릭 시 조준선에 잡힌 적 §f§l1마리§7를 추격해 §f§l" + (int) Math.round(damagePercent(lv))
                + "%§7의 피해를 주고 이어서 같은 적 §f§l1마리§7에게 추가로 §f§l" + (int) Math.round(damagePercent2(lv)) + "%§7의 피해를 줍니다."
                + "\n§7적을 공중으로 띄웁니다. 보스 몬스터에게는 §f§l30%§7 확률로 적용됩니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(lv))
                + "초"
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7추가피해량: §f§l" + (int) Math.round(damagePercent2(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.FIRST;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public int requiredPlayerLevel() {
        return 10;
    }

    @Override
    public double cooldownSeconds(int lv) {
        int safeLevel = Math.max(1, lv);
        if (safeLevel >= 10)
            return 3.0;
        return 5.0 - (2.0 * (safeLevel - 1) / 9.0);
    }

    @Override
    public double manaCost(int lv) {
        return 0;
    }

    @Override
    public int castDelayTicks(int lv) {
        return 4; // 0.2초
    }

    @Override
    public int recoveryTicks(int lv) {
        return 2;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int lv) {
        return 75.0 + Math.max(0, lv - 1) * 1.5;
    }

    public double damagePercent2(int lv) {
        return 75.0 + Math.max(0, lv - 1) * 1.5;
    }

    @Override
    public double invincibleStartDelaySeconds(int level) {
        return 0.0;
    }

    @Override
    public double invincibleDurationSeconds(int level) {
        return 0.3;
    }

    @Override
    public boolean canActivate(SkillSystemManager m, Player p, PlayerState s, int lv) {
        LivingEntity target = preparedTarget(m, p);
        if (target == null) {
            target = findDashTarget(m, p, DASH_TARGET_RANGE);
        }
        if (target != null)
            return true;
        p.sendActionBar("§c전방 8칸 내 대상이 없습니다.");
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
        return false;
    }

    @Override
    public boolean cast(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead())
            return false;

        LivingEntity target = consumePreparedTarget(m, p);
        if (target == null) {
            target = findDashTarget(m, p, DASH_TARGET_RANGE);
        }
        if (target == null)
            return false;
        final LivingEntity dashTarget = target;

        Vector lookDir = p.getLocation().getDirection();
        if (lookDir.lengthSquared() < 0.0001)
            return false;
        lookDir.normalize();

        Location start = p.getLocation().clone();
        Location destination = findDestinationInFrontOfTarget(p, dashTarget, lookDir);

        if (destination == null) {
            p.sendActionBar("§c돌진할 위치가 없습니다.");
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
            return false;
        }

        start.setYaw(p.getLocation().getYaw());
        start.setPitch(p.getLocation().getPitch());

        destination.setYaw(p.getLocation().getYaw());
        destination.setPitch(p.getLocation().getPitch());

        String key = m.nextCastKey(p);

        p.getWorld().playSound(start, Sound.ENTITY_ARROW_SHOOT, 0.9f, 1.45f);
        p.getWorld().playSound(start, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 1.25f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }

                if (!dashTarget.isValid() || dashTarget.isDead()) {
                    cancel();
                    return;
                }

                // 1틱째: 중간 지점
                if (tick == 0) {
                    Location mid = interpolate(start, destination, 0.5);
                    mid.setYaw(start.getYaw());
                    mid.setPitch(start.getPitch());

                    p.teleport(mid);
                    p.setFallDistance(0f);

                    spawnDashTrail(p, mid, lookDir);
                    tick++;
                    return;
                }

                // 2틱째: 목적지 도착 + 공격
                if (tick == 1) {
                    p.teleport(destination);
                    p.setFallDistance(0f);

                    spawnDashTrail(p, destination, lookDir);
                    doImpact(m, p, dashTarget, lv, key, lookDir);

                    cancel();
                    return;
                }

                cancel();
            }
        }.runTaskTimer(m.getPlugin(), 0L, 1L);

        return true;
    }

    public LivingEntity findCrosshairTarget(SkillSystemManager m, Player p, double range) {
        if (p == null || !p.isOnline() || p.isDead() || p.getWorld() == null)
            return null;

        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        if (dir.lengthSquared() < 0.0001)
            return null;
        dir.normalize();

        var result = p.getWorld().rayTraceEntities(
                eye,
                dir,
                range,
                0.45,
                entity -> entity instanceof LivingEntity le && m.isValidSkillTarget(p, le));
        if (result == null || !(result.getHitEntity() instanceof LivingEntity target))
            return null;
        return target;
    }

    public void prepareTarget(Player player, LivingEntity target) {
        if (player == null || target == null) {
            return;
        }
        preparedTargets.put(player.getUniqueId(), target.getUniqueId());
    }

    public void clearPreparedTarget(Player player) {
        if (player != null) {
            preparedTargets.remove(player.getUniqueId());
        }
    }

    private LivingEntity consumePreparedTarget(SkillSystemManager m, Player p) {
        LivingEntity target = preparedTarget(m, p);
        clearPreparedTarget(p);
        return target;
    }

    private LivingEntity preparedTarget(SkillSystemManager m, Player p) {
        UUID targetId = preparedTargets.get(p.getUniqueId());
        if (targetId == null)
            return null;
        Entity entity = Bukkit.getEntity(targetId);
        if (!(entity instanceof LivingEntity target))
            return null;
        if (!target.isValid() || target.isDead() || target.getHealth() <= 0.0)
            return null;
        if (target.getWorld() != p.getWorld())
            return null;
        if (!m.isValidSkillTarget(p, target))
            return null;
        return target;
    }

    private LivingEntity findDashTarget(SkillSystemManager m, Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (Entity ent : p.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(ent instanceof LivingEntity le))
                continue;
            if (!m.isValidSkillTarget(p, le))
                continue;

            Location center = le.getLocation().add(0, le.getHeight() * 0.5, 0);
            Vector to = center.toVector().subtract(eye.toVector());

            double dist = to.length();
            if (dist <= 0.001 || dist > range)
                continue;

            Vector toNorm = to.clone().normalize();
            double dot = toNorm.dot(dir);

            // 전방 약 35도 안쪽
            if (dot < 0.82)
                continue;

            double distSq = center.distanceSquared(eye);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = le;
            }
        }

        return best;
    }

    private Location findDestinationInFrontOfTarget(Player p, LivingEntity target, Vector lookDir) {
        Vector flatDir = lookDir.clone().setY(0);

        if (flatDir.lengthSquared() < 0.0001) {
            flatDir = target.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        }

        if (flatDir.lengthSquared() < 0.0001)
            return null;
        flatDir.normalize();

        // 바라보는 방향 기준으로 대상보다 1칸 앞
        Location base = target.getLocation().clone().subtract(flatDir.multiply(TARGET_BACK_DISTANCE));
        base.setYaw(p.getLocation().getYaw());
        base.setPitch(p.getLocation().getPitch());

        Location safe = findSafeStandLocation(base);
        if (safe == null)
            return null;

        safe.setYaw(p.getLocation().getYaw());
        safe.setPitch(p.getLocation().getPitch());
        return safe;
    }

    private Location findSafeStandLocation(Location base) {
        if (base.getWorld() == null)
            return null;

        int y = base.getBlockY();

        // 대상 앞 위치가 살짝 공중/계단/낮은 턱일 수 있으니 위아래 보정
        for (int dy = 1; dy >= -2; dy--) {
            Location candidate = new Location(
                    base.getWorld(),
                    base.getX(),
                    y + dy,
                    base.getZ(),
                    base.getYaw(),
                    base.getPitch());

            if (canStandAt(candidate)) {
                return candidate;
            }
        }

        return null;
    }

    private boolean canStandAt(Location loc) {
        if (loc.getWorld() == null)
            return false;

        Block feet = loc.getBlock();
        Block head = loc.clone().add(0, 1, 0).getBlock();

        return feet.isPassable() && head.isPassable();
    }

    private void doImpact(SkillSystemManager m, Player p, LivingEntity target, int lv, String key, Vector dir) {
        if (!target.isValid() || target.isDead())
            return;

        Location hitLoc = target.getLocation().add(0, target.getHeight() * 0.55, 0);

        p.getWorld().playSound(hitLoc, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.75f);
        p.getWorld().playSound(hitLoc, Sound.ENTITY_IRON_GOLEM_ATTACK, 0.8f, 1.25f);

        p.getWorld().spawnParticle(Particle.CRIT, hitLoc, 22, 0.25, 0.3, 0.25, 0.05);
        p.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, hitLoc, 8, 0.2, 0.2, 0.2, 0.0);
        p.getWorld().spawnParticle(Particle.END_ROD, hitLoc, 10, 0.2, 0.2, 0.2, 0.03);

        m.applySkillDamage(p, target, damagePercent(lv), key, id());
        if (target.isValid() && !target.isDead()) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!target.isValid() || target.isDead())
                        return;
                    m.applySkillDamage(p, target, damagePercent2(lv), key, id());
                    launchTargetIfAllowed(m, target, dir);
                }
            }.runTaskLater(m.getPlugin(), 2L);
        }
        launchTargetIfAllowed(m, target, dir);
    }

    private void launchTargetIfAllowed(SkillSystemManager m, LivingEntity target, Vector dir) {
        if (m.isBossMonster(target) && ThreadLocalRandom.current().nextDouble() >= 0.30)
            return;
        // 적띄워올리기
        Vector upward = new Vector(0, 0.33, 0);
        target.setVelocity(target.getVelocity().add(upward));
        Vector tinyPush = dir.clone().setY(0);
        if (tinyPush.lengthSquared() > 0.0001) {
            tinyPush.normalize().multiply(0.08);
            target.setVelocity(target.getVelocity().add(tinyPush));
        }
    }

    private void spawnDashTrail(Player p, Location loc, Vector dir) {
        Location center = loc.clone().add(0, 1.0, 0);

        p.getWorld().spawnParticle(Particle.CLOUD, loc.clone().add(0, 0.1, 0), 12, 0.25, 0.08, 0.25, 0.03);
        p.getWorld().spawnParticle(Particle.CRIT, center, 8, 0.2, 0.2, 0.2, 0.0);

        for (int i = 1; i <= 4; i++) {
            Location trail = center.clone().subtract(dir.clone().multiply(i * 0.45));
            p.getWorld().spawnParticle(Particle.END_ROD, trail, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    private Location interpolate(Location from, Location to, double t) {
        double x = from.getX() + (to.getX() - from.getX()) * t;
        double y = from.getY() + (to.getY() - from.getY()) * t;
        double z = from.getZ() + (to.getZ() - from.getZ()) * t;

        return new Location(from.getWorld(), x, y, z, from.getYaw(), from.getPitch());
    }
}
