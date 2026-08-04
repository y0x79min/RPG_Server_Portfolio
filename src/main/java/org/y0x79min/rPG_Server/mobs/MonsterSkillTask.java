package org.y0x79min.rPG_Server.mobs;

import org.bukkit.Bukkit;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.bosschallenge.BossChallengeManager;


import java.util.List;
import java.util.UUID;

/**
 * 몬스터 스킬 틱 처리
 * - 스킬이 하나라도 있는 몬스터만 처리
 * - 캐스팅 중(isCasting == true)이면 다른 스킬 사용 불가
 * - 쿨타임은 MonsterInstance 내부 tick 맵 + MonsterSkill.isReady()로 관리
 */
public class MonsterSkillTask extends BukkitRunnable {

    private final RPG_Server plugin;
    private final MonsterManager monsterManager;

    public MonsterSkillTask(RPG_Server plugin, MonsterManager monsterManager) {
        this.plugin = plugin;
        this.monsterManager = monsterManager;
    }

    @Override
    public void run() {
        long now = Bukkit.getCurrentTick();

        for (MonsterInstance inst : monsterManager.getAll()) {
            LivingEntity entity = inst.getEntity();
            if (!(entity instanceof org.bukkit.entity.LivingEntity living)) continue;

            if (living.isDead()) { continue;}


            List<MonsterSkill> skills = inst.getSkills();
            if (skills == null || skills.isEmpty()) continue;
            // ───── 1) 캐스팅 중이면 끝났는지만 체크 ─────
            if (inst.isCasting()) {
                for (MonsterSkill skill : skills) {
                    if (!skill.canCastWhileCasting()) continue;
                    if (!skill.isReady(inst, now)) continue;
                    if (!skill.shouldCast(inst, now)) continue;
                    skill.onCastStart(inst);
                    skill.cast(inst);
                    inst.setSkillLastCastTick(skill.getId(), now);
                    skill.onCastEnd(inst);
                    break;
                }
                long endTick = inst.getCastingEndTick();
                if (now >= endTick) {
                    // 캐스팅 종료 시점 → 실제 효과 발동
                    String skillId = inst.getCastingSkillId();
                    MonsterSkill skill = findSkillById(skills, skillId);
                    if (skill != null) {
                        // 실제 스킬 효과
                        skill.cast(inst);
                        // 쿨타임 기록
                        inst.setSkillLastCastTick(skill.getId(), now);
                        // 후처리
                        skill.onCastEnd(inst);
                    }

                    // 캐스팅 상태 해제
                    inst.setCasting(false);
                    inst.setCastingSkillId(null);
                    inst.setCastingEndTick(0L);
                }
                // 캐스팅 중에는 다른 스킬 안 씀
                continue;
            }

            // ───── 2) 캐스팅 중이 아니면 새 스킬 시전 여부 판단 ─────
            for (MonsterSkill skill : skills) {
                // 2-1) 쿨타임 체크 (MonsterSkill.isReady 내부에서 inst.getSkillLastCastTick 사용)
                if (!skill.isReady(inst, now)) continue;

                // 2-2) 사거리/확률/상황 체크
                if (!skill.shouldCast(inst, now)) continue;

                long castTicks = skill.getCastTicks();

                if (castTicks <= 0) {
                    // 즉시 시전형
                    skill.onCastStart(inst);
                    skill.cast(inst);
                    inst.setSkillLastCastTick(skill.getId(), now);
                    skill.onCastEnd(inst);
                } else {
                    // 캐스팅형: 현재 스킬/끝나는 틱 저장 + 시작 모션만 실행
                    inst.setCasting(true);
                    inst.setCastingSkillId(skill.getId());
                    inst.setCastingEndTick(now + castTicks);

                    skill.onCastStart(inst);
                    // 실제 cast(inst)는 endTick에서 호출
                }

                // 한 틱에 스킬 하나만
                break;
            }
        }
    }

    private MonsterSkill findSkillById(List<MonsterSkill> list, String id) {
        if (id == null) return null;
        for (MonsterSkill s : list) {
            if (s.getId().equals(id)) return s;
        }
        return null;
    }
}
