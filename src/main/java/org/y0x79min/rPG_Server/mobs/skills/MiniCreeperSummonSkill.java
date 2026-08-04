package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class MiniCreeperSummonSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    public MiniCreeperSummonSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "mini_creeper_summon";
    }

    @Override
    public long getCooldownTicks() {
        return 20L * 7; // 12초 쿨타임 예시 (원하면 조정)
    }

    @Override
    public long getCastTicks() {
        return 40L; // 2초 (0.5 성장 + 1초 홀드 + 0.5 축소)
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Creeper)) return false; // 정글 사원 보스크리퍼용

        // 주변 30블럭 내 플레이어
        List<Player> targets = getNearbyPlayers(caster, 20.0);
        if (targets.isEmpty()) return false;

        return true;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Creeper creep)) return;

        // AI 멈추기
        if (creep instanceof Mob mob) {
            mob.setAI(false);
        }

        AttributeInstance scaleAttr = creep.getAttribute(Attribute.SCALE);
        double baseScale = (scaleAttr != null) ? scaleAttr.getBaseValue() : 1.0;
        double targetScale = baseScale * 1.5;

        long growTicks   = 10L; // 0.5초
        long holdTicks   = 20L; // 1.0초
        long shrinkTicks = 10L; // 0.5초

        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (creep.isDead() || !creep.isValid()) {
                    cancel();
                    return;
                }

                // 캐스팅이 중간에 끊겼으면 원복 후 종료
                if (!inst.isCasting()) {
                    if (scaleAttr != null) scaleAttr.setBaseValue(baseScale);
                    if (creep instanceof Mob m2) m2.setAI(true);
                    cancel();
                    return;
                }

                // 0 ~ growTicks : 서서히 1.5배까지
                if (tick <= growTicks) {
                    double t = (double) tick / (double) growTicks;
                    double s = baseScale + (targetScale - baseScale) * t;
                    if (scaleAttr != null) scaleAttr.setBaseValue(s);
                }
                // growTicks ~ grow+hold : 크기 유지 + 주민 앵그리 파티클
                else if (tick <= growTicks + holdTicks) {
                    if (scaleAttr != null) scaleAttr.setBaseValue(targetScale);
                    spawnAngryParticlesAround(creep);
                }
                // grow+hold ~ grow+hold+shrink : 다시 원래 크기로 축소
                else if (tick <= growTicks + holdTicks + shrinkTicks) {
                    double t = (double) (tick - growTicks - holdTicks) / (double) shrinkTicks;
                    double s = targetScale + (baseScale - targetScale) * t;
                    if (scaleAttr != null) scaleAttr.setBaseValue(s);
                } else {
                    // 끝 – 원본으로 복구 + AI 다시 켜기
                    if (scaleAttr != null) scaleAttr.setBaseValue(baseScale);
                    if (creep instanceof Mob m2) m2.setAI(true);
                    cancel();
                    return;
                }

                // 정확히 "성장 + 홀드" 구간이 끝나는 시점(= 1.5초)에 미니크리퍼 소환
                if (tick == growTicks + holdTicks) {
                    spawnMiniCreepers(inst);
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        // 시작 사운드
        caster.getWorld().playSound(
                caster.getLocation(),
                Sound.ENTITY_WARDEN_SONIC_CHARGE, // 시전 느낌 나는 소리
                SoundCategory.HOSTILE,
                1.0f,
                1.2f
        );
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 효과는 onCastStart 안의 Runnable에서 1.5초 시점에 이미 발동.
        // 여기서는 쿨타임용 로그/사운드 정도만 추가 가능.
        LivingEntity caster = inst.getEntity();
        if (caster == null || !caster.isValid()) return;

        caster.getWorld().playSound(
                caster.getLocation(),
                Sound.ENTITY_CREEPER_PRIMED,
                SoundCategory.HOSTILE,
                1.0f,
                1.0f
        );
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        // 필요하면 시전 종료 이펙트 추가
    }

    // ===== 내부 유틸 =====

    private List<Player> getNearbyPlayers(LivingEntity caster, double radius) {
        List<Player> result = new ArrayList<>();
        for (Player p : caster.getWorld().getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            if (p.getLocation().distanceSquared(caster.getLocation()) <= radius * radius) {
                result.add(p);
            }
        }
        return result;
    }

    /** 주민 앵그리 파티클 2~3개 랜덤 위치에 */
    private void spawnAngryParticlesAround(LivingEntity caster) {
        World w = caster.getWorld();
        Location base = caster.getLocation().add(0, 1.0, 0);
        int count = 2 + random.nextInt(2); // 2~3개

        for (int i = 0; i < count; i++) {
            double rx = (random.nextDouble() - 0.5) * 2.0;
            double rz = (random.nextDouble() - 0.5) * 2.0;
            Location pos = base.clone().add(rx, random.nextDouble() * 0.5, rz);
            w.spawnParticle(Particle.ANGRY_VILLAGER, pos, 1, 0, 0, 0, 0);
        }
    }

    /** 플레이어당 1마리씩 미니크리퍼 소환 */
    private void spawnMiniCreepers(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Creeper)) return;

        List<Player> targets = getNearbyPlayers(caster, 20.0);
        if (targets.isEmpty()) return;


        for (Player target : targets) {
            Location spawnLoc = caster.getLocation().clone().add(0, 0.2, 0);
            Creeper mini = spawnMiniCreeperEntity(spawnLoc, target);

            if (mini == null) continue;


            var speedAttr = mini.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speedAttr != null) {
                speedAttr.setBaseValue(speedAttr.getBaseValue() * 2.0);
            }

            // 스케일 0.5배
            var scaleAttr = mini.getAttribute(Attribute.SCALE);
            if (scaleAttr != null) {
                scaleAttr.setBaseValue(0.5);
            }
            // 3초 뒤에 점화
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (mini == null || mini.isDead() || !mini.isValid()) return;
                mini.setIgnited(true);
            }, 60L);

            // 목표 플레이어로 타겟 설정
            mini.setTarget(target);

            // 신관/폭발 관련 (튜닝)
            mini.setExplosionRadius((int) Math.max(1, mini.getExplosionRadius() * 0.5)); // 반경 0.5배
            mini.setMaxFuseTicks((int) Math.max(1, mini.getMaxFuseTicks()*0.3)); // 30% 시간

            // 소환 사운드
            caster.getWorld().playSound(
                    spawnLoc,
                    Sound.ENTITY_CREEPER_PRIMED,
                    SoundCategory.HOSTILE,
                    0.7f,
                    1.5f
            );
        }
    }

    private Creeper spawnMiniCreeperEntity(Location loc, Player target) {
        return loc.getWorld().spawn(loc, Creeper.class, c -> {
            FieldBossSummonUtil.mark(plugin, c);
            c.setPersistent(false);
            c.setRemoveWhenFarAway(true);
            c.setTarget(target);
        });
    }
}
