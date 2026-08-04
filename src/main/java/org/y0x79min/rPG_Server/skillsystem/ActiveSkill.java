package org.y0x79min.rPG_Server.skillsystem;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.PlayerState;

public interface ActiveSkill {
    String id();

    String displayName();

    /**
     * 레벨별 설명
     */
    String description(int level);

    /**
     * 기존 호환용
     */
    default String description() {
        return description(1);
    }

    WeaponType weaponType();

    default SkillTier tier() {
        return SkillTier.FIRST;
    }

    default boolean toggleSkill() {
        return false;
    }

    /**
     * 같은 입력 슬롯을 쓰는 다른 무기의 스킬과 쿨타임을 공유하는지 여부.
     */
    default boolean usesSharedShortcutCooldown() {
        return true;
    }

    default List<String> incompatibleToggleSkillIds() {
        return Collections.emptyList();
    }

    default List<String> comboTriggerSkillIds() {
        return Collections.emptyList();
    }

    default double comboWindowSeconds(int level) {
        return 0.0;
    }

    /**
     * 자기 자신을 연계로 다시 사용하는 스킬의 최대 사용 횟수.
     * 일반 연계 스킬은 기본값 1이면 충분합니다.
     */
    default int maxComboCasts(int level) {
        return 1;
    }

    /**
     * 연계 스킬이 직전 스킬의 후딜을 무시하고 발동 가능한지 여부.
     * 기본값은 false라서, 연계 가능 시간은 열리더라도 후딜이 끝난 뒤에만 발동합니다.
     */
    default boolean canActivateComboDuringRecovery() {
        return false;
    }

    default Map<String, Integer> requiredNormalSkillLevels() {
        return Collections.emptyMap();
    }

    default int maxLevel() {
        return 20;
    }

    int requiredPlayerLevel();

    double cooldownSeconds(int level);

    // 플레이어 상태에 따라 쿨타임이 달라지는 강화 스킬용
    default double cooldownSeconds(Player player, PlayerState state, int level) {
        return cooldownSeconds(level);
    }

    double manaCost(int level);

    // 선딜
    int castDelayTicks(int level);

    // 플레이어 상태에 따라 선딜이 달라지는 강화 스킬용
    default int castDelayTicks(Player player, PlayerState state, int level) {
        return castDelayTicks(level);
    }

    // 후딜
    int recoveryTicks(int level);

    // 다른 스킬 후딜 중에도 이 스킬은 바로 사용 가능한지
    boolean canCancelRecovery();

    // 선딜 중 이동 제한
    default boolean lockMovementDuringCast() {
        return true;
    }

    // 후딜 중 이동 제한
    default boolean lockMovementDuringRecovery() {
        return true;
    }

    // 선딜 중 다른 스킬 사용 제한
    default boolean lockSkillUseDuringCast() {
        return true;
    }

    // 후딜 중 다른 스킬 사용 제한
    default boolean lockSkillUseDuringRecovery() {
        return true;
    }

    // 스킬 사용 시작 후 무적 시작 지연(초)
    default double invincibleStartDelaySeconds(int level) {
        return -1.0;
    }

    // 무적 지속 시간(초)
    default double invincibleDurationSeconds(int level) {
        return 0.0;
    }

    /**
     * 제자리 연속 스킬 방지용 위치 저장 타이밍.
     *
     * 기본값은 선딜 + 후딜 종료 1틱 뒤.
     * 투사체처럼 스킬 효과가 더 오래 남는 스킬은 각 스킬 클래스에서 override해서 더 길게 잡으면 됨.
     */
    default int stationaryPositionRecordDelayTicks(int level, int castDelayTicks, int recoveryTicks) {
        return Math.max(1, castDelayTicks + recoveryTicks + 1);
    }

    /**
     * 툴팁/표시용 대표 데미지 계수(%)
     */
    default double damagePercent(int level) {
        return 0.0;
    }

    /**
     * 스킬 사용 직후, 실제 cast 발동 전(선딜 시작 시점)에 실행되는 효과
     * 예: 차징 파티클, 활시위 당기는 소리, 칼에 기 모으는 연출
     */
    default void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
    }

    /**
     * 실제 자원(마나) 소모/쿨타임 적용 전에 발동 가능 조건을 검사합니다.
     */
    default boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level);
}
