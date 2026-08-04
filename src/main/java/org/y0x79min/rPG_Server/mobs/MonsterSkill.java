package org.y0x79min.rPG_Server.mobs;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.RPG_Server;

/**
 * 몬스터 스킬 인터페이스 + 쿨타임/캐스팅 지원
 */
public interface MonsterSkill {

    /** 스킬 고유 ID (쿨타임/저장용 키) */
    String getId();

    /** 스킬 쿨타임 (틱) */
    long getCooldownTicks();

    /** 캐스팅 시간 (틱) – 이 시간 동안 다른 스킬 못 씀 */
    long getCastTicks();

    default boolean canCastWhileCasting() {
        return false;
    }

    /** 지금 이 스킬을 쓸 수 있는지(쿨타임 기준) */
    default boolean isReady(MonsterInstance inst, long nowTick) {
        long last = inst.getSkillLastCastTick(getId());
        if (last < 0) return true;
        return nowTick - last >= getCooldownTicks();
    }

    /** 이 틱에 실제로 캐스팅을 시작할지 여부 (사거리, 랜덤확률 등) */
    boolean shouldCast(MonsterInstance inst, long nowTick);

    /** 캐스팅 시작 시 호출 (시전 모션 등) */
    void onCastStart(MonsterInstance inst);

    /** 캐스팅 끝난 시점에 호출 (실제 효과 발동 / 쿨타임 기록) */
    void cast(MonsterInstance inst);

    /** 캐스팅 끝나고 후처리 (옵션) */
    default void onCastEnd(MonsterInstance inst) {}

    /** 몬스터 사망/강제 제거 시 남은 시각 효과 정리 (옵션) */
    default void cleanup(MonsterInstance inst) {}

    default boolean damagePlayer(MonsterInstance inst, Player target, double damage) {
        return RPG_Server.getInstance().getPlayerStateManager().applyMonsterSkillDamage(target, inst, damage);
    }

    default boolean damagePlayerMaxHealth(MonsterInstance inst, Player target, double maxHealthPercent) {
        return RPG_Server.getInstance().getPlayerStateManager().applyMonsterSkillMaxHealthDamage(target, inst, maxHealthPercent);
    }

    default boolean damagePlayerFixedMaxHealth(MonsterInstance inst, Player target, double maxHealthPercent) {
        return RPG_Server.getInstance().getPlayerStateManager().applyMonsterSkillFixedMaxHealthDamage(target, inst, maxHealthPercent);
    }
}
