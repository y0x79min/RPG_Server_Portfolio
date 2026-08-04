package org.y0x79min.rPG_Server.mobs;

import org.y0x79min.rPG_Server.PlayerState;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 플레이어/펫이 커스텀 몬스터에게 주는 데미지의 공통 계산기.
 *
 * <p>실제 HP 차감, 사운드, 플로팅 데미지 표시는 호출자가 담당하고,
 * 이 클래스는 miss/critical/final damage 산출만 담당한다.</p>
 */
public final class PlayerMonsterDamageCalculator {

    private PlayerMonsterDamageCalculator() {
    }

    public static Result calculate(PlayerState state, MonsterStats monsterStats, Options options) {
        if (state == null || monsterStats == null || options == null) {
            return Result.noDamage(false, false);
        }

        // 옵션에서 직접 넘긴 스탯이 있으면 그 값을 사용하고, 없으면 플레이어 최종 스탯을 사용
        double min = options.minOverride() != null ? options.minOverride() : state.getFinalMinPower();
        double max = options.maxOverride() != null ? options.maxOverride() : state.getFinalMaxPower();
        double critChance = options.critChanceOverride() != null ? options.critChanceOverride() : state.getCritChance();
        double critDamage = options.critDamageOverride() != null ? options.critDamageOverride() : state.getCritDamage();
        double acc = options.accuracyOverride() != null ? options.accuracyOverride() : state.getAccuracy();

        // 최소/최대 데미지 값이 잘못 들어왔을 때 계산이 꼬이지 않도록 보정
        if (max < min) max = min;
        if (min < 0.0) min = 0.0;
        if (max < 0.0) max = 0.0;

        // 몬스터 레벨과 플레이어 레벨 가져오기
        int mobLevel = monsterStats.getLevel();
        int playerLevel = state.getLevel();

        // 몬스터 레벨을 회피 수치처럼 사용해서 플레이어 명중과 비교
        double eva = monsterStats.getEvasion();

        // 몬스터 회피가 플레이어 명중보다 높을수록 빗나갈 확률 증가
        double diff = eva - acc;
        double missChance = Math.max(0.0, diff * 1.0);

        // 빗나갈 확률은 최대 90%까지만 적용
        missChance = Math.min(90.0, missChance);

        // 빗나감 확률 판정에 성공하면 데미지 없이 miss 결과 반환
        if (ThreadLocalRandom.current().nextDouble(100.0) < missChance) {
            return Result.noDamage(true, false);
        }

        // 최소 데미지와 최대 데미지 사이의 랜덤 데미지 계산
        double dmg = min;
        if (max > min) {
            dmg = ThreadLocalRandom.current().nextDouble(min, max);
        }

        // 공격/스킬 자체 배율 적용
        dmg *= (options.percent() / 100.0);

        // 치명타 계산 전에 먼저 적용되는 선배율 적용
        dmg *= options.preCriticalMultiplier();

        // 치명타 확률 판정 후 성공하면 치명타 데미지 배율 적용
        boolean critical = false;
        if (ThreadLocalRandom.current().nextDouble(100.0) < critChance) {
            critical = true;
            dmg *= (critDamage / 100.0);
        }

        // 기본공격 피해 증가 또는 스킬공격 피해 증가 적용
        dmg *= (options.attackDamagePercent(state) / 100.0);

        // 보스 몬스터면 보스 피해 증가, 일반 몬스터면 일반 몬스터 피해 증가 적용
        if (monsterStats.isBoss()) {
            dmg *= (state.getBossMonsterDamage() / 100.0);
        } else {
            dmg *= (state.getNormalMonsterDamage() / 100.0);
        }

        // 몬스터와 플레이어의 레벨 차이 계산
        int lvDiff = mobLevel - playerLevel;

        // 몬스터 기본 방어력 가져오기
        double def = monsterStats.getDefense();

        // 플레이어가 몬스터보다 레벨이 높으면 레벨 차이에 따라 몬스터 방어력 감소
        if (lvDiff < 0) {
            int defPERdiff = lvDiff * -options.lowerLevelDefenseReductionPerLevel();

            // 방어력 감소량은 설정된 최대치까지만 적용
            if (defPERdiff > options.lowerLevelDefenseReductionCap()) {
                defPERdiff = options.lowerLevelDefenseReductionCap();
            }

            // 계산된 비율만큼 몬스터 방어력 감소
            def *= (100.0 - defPERdiff) / 100.0;
        }

        // 플레이어 명중이 몬스터 회피보다 높은 만큼 방어력 관통처럼 적용
        double accAdv = Math.max(0.0, acc - eva);

        // 몬스터 방어력에서 명중 우위 값을 뺀 실질 방어력 계산
        double effDef = def - accAdv;
        if (effDef < 0.0) effDef = 0.0;

        // 실질 방어력에 따른 최종 데미지 감소 적용
        dmg = dmg / (1.0 + effDef / 100.0);

        // 몬스터가 플레이어보다 레벨이 높으면 레벨 차이에 따라 데미지 감소
        if (lvDiff > 0) {
            int cappedDiff = Math.min(99, lvDiff);

            // 레벨 차이 1당 2%씩 감소, 최대 99레벨 차이까지만 계산
            double mul = 1.0 - (0.02 * cappedDiff);

            // 데미지가 완전히 0이 되지 않도록 최소 1%는 보장
            if (mul < 0.01) mul = 0.01;

            // 레벨 차이 데미지 감소 적용
            dmg *= mul;
        }

        // 모든 계산 이후 마지막 최종 배율 적용
        dmg *= options.finalMultiplier();

        // 음수 데미지가 나오지 않도록 보정해서 결과 반환
        return new Result(false, critical, Math.max(0.0, dmg));
    }

    public record Result(boolean missed, boolean critical, double damage) {
        private static Result noDamage(boolean missed, boolean critical) {
            return new Result(missed, critical, 0.0);
        }
    }

    public record Options(
            DamageStat damageStat,
            double percent,
            double preCriticalMultiplier,
            double finalMultiplier,
            int lowerLevelDefenseReductionPerLevel,
            int lowerLevelDefenseReductionCap,
            Double minOverride,
            Double maxOverride,
            Double critChanceOverride,
            Double critDamageOverride,
            Double accuracyOverride
    ) {
        public Options {
            if (damageStat == null) damageStat = DamageStat.BASIC_ATTACK;
            if (percent < 0.0) percent = 0.0;
            if (preCriticalMultiplier < 0.0) preCriticalMultiplier = 0.0;
            if (finalMultiplier < 0.0) finalMultiplier = 0.0;
            if (lowerLevelDefenseReductionPerLevel < 0) lowerLevelDefenseReductionPerLevel = 0;
            if (lowerLevelDefenseReductionCap < 0) lowerLevelDefenseReductionCap = 0;
            if (lowerLevelDefenseReductionCap > 100) lowerLevelDefenseReductionCap = 100;
        }

        public static Builder builder(DamageStat damageStat) {
            return new Builder(damageStat);
        }

        private double attackDamagePercent(PlayerState state) {
            return switch (damageStat) {
                case BASIC_ATTACK -> state.getBasicAttackDamage();
                case SKILL_ATTACK -> state.getSkillAttackDamage();
            };
        }
    }

    public enum DamageStat {
        BASIC_ATTACK,
        SKILL_ATTACK
    }

    public static final class Builder {
        private final DamageStat damageStat;
        private double percent = 100.0;
        private double preCriticalMultiplier = 1.0;
        private double finalMultiplier = 1.0;
        private int lowerLevelDefenseReductionPerLevel = 3;
        private int lowerLevelDefenseReductionCap = 100;
        private Double minOverride;
        private Double maxOverride;
        private Double critChanceOverride;
        private Double critDamageOverride;
        private Double accuracyOverride;

        private Builder(DamageStat damageStat) {
            this.damageStat = damageStat;
        }

        public Builder percent(double percent) {
            this.percent = percent;
            return this;
        }

        public Builder preCriticalMultiplier(double preCriticalMultiplier) {
            this.preCriticalMultiplier = preCriticalMultiplier;
            return this;
        }

        public Builder finalMultiplier(double finalMultiplier) {
            this.finalMultiplier = finalMultiplier;
            return this;
        }

        public Builder lowerLevelDefenseReduction(int perLevel, int cap) {
            this.lowerLevelDefenseReductionPerLevel = perLevel;
            this.lowerLevelDefenseReductionCap = cap;
            return this;
        }

        public Builder statOverrides(Double min, Double max, Double critChance, Double critDamage, Double accuracy) {
            this.minOverride = min;
            this.maxOverride = max;
            this.critChanceOverride = critChance;
            this.critDamageOverride = critDamage;
            this.accuracyOverride = accuracy;
            return this;
        }

        public Options build() {
            return new Options(
                    damageStat,
                    percent,
                    preCriticalMultiplier,
                    finalMultiplier,
                    lowerLevelDefenseReductionPerLevel,
                    lowerLevelDefenseReductionCap,
                    minOverride,
                    maxOverride,
                    critChanceOverride,
                    critDamageOverride,
                    accuracyOverride
            );
        }
    }
}
