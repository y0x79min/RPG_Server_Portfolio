package org.y0x79min.rPG_Server.mobs;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.*;

/**
 * 몬스터 상태(스탯, 데미지 기록, 스킬 등)
 */
public class MonsterInstance {

    private final LivingEntity entity;
    private final MonsterStats stats;

    // 이미 있던 필드들...
    private final Map<UUID, Double> damageByPlayer = new HashMap<>();

    // 스킬들
    private final List<MonsterSkill> skills = new ArrayList<>();
    private final Map<String, Long> skillLastCastTick = new HashMap<>();

    // 피격 무적 관련
    private long lastHitTick;

    // ★ 캐스팅 락 관련
    private boolean casting;
    private long castingEndTick;
    private MonsterSkill castingSkill;
    private String castingSkillId;

    public MonsterInstance(LivingEntity entity, MonsterStats stats) {
        this.entity = entity;
        this.stats = stats;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public MonsterStats getStats() {
        return stats;
    }

    public Map<UUID, Double> getDamageByPlayer() {
        return damageByPlayer;
    }

    public long getLastHitTick() {
        return lastHitTick;
    }

    public void setLastHitTick(long lastHitTick) {
        this.lastHitTick = lastHitTick;
    }

    // ===== 스킬 관련 =====

    public void addSkill(MonsterSkill skill) {
        skills.add(skill);
    }

    public List<MonsterSkill> getSkills() {
        return Collections.unmodifiableList(skills);
    }

    public long getSkillLastCastTick(String skillId) {
        return skillLastCastTick.getOrDefault(skillId, -1L);
    }

    public void setSkillLastCastTick(String skillId, long tick) {
        skillLastCastTick.put(skillId, tick);
    }


    public void setCasting(boolean casting) {
        this.casting = casting;
    }

    public long getCastingEndTick() {
        return castingEndTick;
    }

    public void setCastingEndTick(long castingEndTick) {
        this.castingEndTick = castingEndTick;
    }

    public String getCastingSkillId() {
        return castingSkillId;
    }

    public void setCastingSkillId(String castingSkillId) {
        this.castingSkillId = castingSkillId;
    }
    // ===== 캐스팅 락 =====

    /** 현재 캐스팅 중인지 */
    public boolean isCasting() {
        return casting;
    }
    /** Player 기반 기록 */
    public void addDamageCapped(UUID uuid, double rawDamage, double remainingHpBeforeHit) {
        if (uuid == null) return;
        if (rawDamage <= 0) return;

        double rem = Math.max(0.0, remainingHpBeforeHit);
        double applied = Math.min(rawDamage, rem);
        if (applied <= 0) return;

        damageByPlayer.merge(uuid, applied, Double::sum);
    }

    /**
     * 스킬 캐스팅 시작 시도
     * @return true면 캐스팅 시작 성공, false면 실패 (쿨타임/기존 캐스팅 등)
     */
    public boolean startCasting(MonsterSkill skill, Plugin plugin) {
        if (isCasting()) return false;

        long now = Bukkit.getCurrentTick();
        if (!skill.isReady(this, now)) return false;

        this.casting = true;
        this.castingEndTick = now + skill.getCastTicks();
        this.castingSkill = skill;

        // 시전 시작 모션
        skill.onCastStart(this);

        // 캐스팅 종료 시점에 cast + onCastEnd
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (entity.isDead() || !entity.isValid()) {
                casting = false;
                castingSkill = null;
                return;
            }
            // 이미 다른 스킬로 바뀌었거나, 중간에 풀렸으면 무시
            if (!isCasting() || castingSkill != skill) {
                return;
            }

            // 실제 발동 + 쿨타임 기록
            skill.cast(this);
            setSkillLastCastTick(skill.getId(), Bukkit.getCurrentTick());

            casting = false;
            castingSkill = null;

            skill.onCastEnd(this);
        }, skill.getCastTicks());

        return true;
    }
}
