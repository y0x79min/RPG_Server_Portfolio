package org.y0x79min.rPG_Server.mobs.skills;

import com.destroystokyo.paper.entity.Pathfinder;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.boss.BossRegion;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.mobs.MonsterStats;

import java.util.*;

public class PathFailBlinkHealSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random rnd = new Random();

    private static final long COOLDOWN_TICKS = 10L * 20L; // 3초
    private static final long CAST_TICKS     = 0L;       // 즉발

    private static final double HEAL_RATIO   = 0.05;     // 최대체력 10%

    // shouldCast에서 뽑은 타겟을 cast에서 그대로 쓰기 위해 저장
    private final Map<UUID, UUID> chosenTarget = new HashMap<>();

    public PathFailBlinkHealSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "path_fail_blink_heal";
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
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Mob mob)) return false;
        if (le.isDead() || !le.isValid()) return false;
        if (isAirborne(mob)) return false;
        // 현재 보스가 속한 던전(Region)
        BossRegion region = RPG_Server.getInstance().getBossRegionManager().getRegionByBossUuid(le.getUniqueId());
        if (region == null) return false;

        Set<UUID> inside = region.getPlayersInside();

        // 0) 현재 타겟이 플레이어면 우선
        Player target = null;
        LivingEntity cur = mob.getTarget();
        if (cur instanceof Player tp) {
            UUID tid = tp.getUniqueId();
            if (inside.contains(tid)
                    && inst.getDamageByPlayer().containsKey(tid)
                    && tp.isOnline() && !tp.isDead()
                    && tp.getWorld() == le.getWorld()
                    && region.contains(tp.getLocation())) {
                target = tp;
            }
        }

        // 1) 없으면 (데미지 준 유저 & 던전 안) 중 랜덤
        if (target == null) {
            List<Player> candidates = new ArrayList<>();
            for (UUID pid : inst.getDamageByPlayer().keySet()) {
                if (!inside.contains(pid)) continue;
                Player p = Bukkit.getPlayer(pid);
                if (p == null || !p.isOnline() || p.isDead()) continue;
                if (p.getWorld() != le.getWorld()) continue;
                if (!region.contains(p.getLocation())) continue;
                candidates.add(p);
            }
            if (candidates.isEmpty()) return false;
            target = candidates.get(rnd.nextInt(candidates.size()));
        }

        // ✅ “플레이어까지 갈 수 없으면”만 발동
        if (!canReachTarget(mob, target)) {
            chosenTarget.put(le.getUniqueId(), target.getUniqueId());
            return true;
        }

        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        // 없음(즉발)
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Mob mob)) return;
        if (le.isDead() || !le.isValid()) return;

        UUID bossId = le.getUniqueId();
        UUID tid = chosenTarget.remove(bossId);
        if (tid == null) return;

        Player target = Bukkit.getPlayer(tid);
        if (target == null || !target.isOnline() || target.isDead()) return;
        if (target.getWorld() != le.getWorld()) return;

        // 던전 안에 있는지 재확인
        BossRegion region = RPG_Server.getInstance().getBossRegionManager().getRegionByBossUuid(bossId);
        if (region == null || !region.contains(target.getLocation())) return;

        // ✅ 이제는 도달 가능해졌으면 스킬 취소
        if (canReachTarget(mob, target)) return;

        Location from = le.getLocation().clone();
        Location to = target.getLocation().clone();
        to.setY(to.getY() + 0.05);

        spawnFx(from);
        le.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
        spawnFx(to);

        // 커스텀 HP 10% 회복
        MonsterStats stats = inst.getStats();
        double max = stats.getMaxHp();
        double curHp = stats.getCurrentHp();
        stats.setCurrentHp(Math.min(max, curHp + (max * HEAL_RATIO)));

        MonsterNameUtil.updateHpBar(le, stats);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le != null) chosenTarget.remove(le.getUniqueId());
    }

    // ✅ 사용자가 원하는 "딱 이 조건"
    private boolean canReachTarget(Mob mob, LivingEntity target) {
        Pathfinder.PathResult path = mob.getPathfinder().findPath(target);
        return path != null && path.canReachFinalPoint();
    }

    private void spawnFx(Location loc) {
        if (loc.getWorld() == null) return;

        Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(60, 255, 60), 1.8f);
        loc.getWorld().spawnParticle(
                Particle.DUST,
                loc.clone().add(0, 1.0, 0),
                25,
                0.6, 0.4, 0.6,
                0.0,
                green
        );
        loc.getWorld().playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.7f, 1.2f);
    }
    private boolean isAirborne(LivingEntity e) {
        // 바닥에 붙어있지 않으면(점프/낙하/넉백으로 뜸)
        if (!e.isOnGround()) return true;

        // 혹시 모를 미세 떠있음 보정(반블록/계단 등은 isOnGround가 애매할 수 있어 추가)
        if (e.getVelocity().getY() > 0.08) return true; // 위로 튐(피격/점프)
        if (e.getVelocity().getY() < -0.20) return true; // 낙하
        return false;
    }
}
