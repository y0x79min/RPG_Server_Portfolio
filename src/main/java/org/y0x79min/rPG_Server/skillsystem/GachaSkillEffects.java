package org.y0x79min.rPG_Server.skillsystem;

import org.y0x79min.rPG_Server.PlayerState;

public final class GachaSkillEffects {
    private GachaSkillEffects() {
    }

    public static int displayLevel(int level) {
        return Math.max(1, Math.min(10, level));
    }

    public static int nextDisplayLevel(int level) {
        return Math.max(1, Math.min(10, level + 1));
    }

    public static double hpTraining(int level) {
        return 10 + (level - 1) * 2;
    }

    public static double hpRegenTraining(int level) {
        return 2 + (level - 1) * 2;
    }

    public static double strongBodyHealth(int level) {
        return hpTraining(level);
    }

    public static double strongBodyHpRegen(int level) {
        return hpRegenTraining(level);
    }

    public static double strongBodyDefense(int level) {
        return defenseTraining(level);
    }

    public static double mpTraining(int level) {
        return 50 + (level - 1) * 30;
    }

    public static double mpRegenTraining(int level) {
        return 5 + (level - 1) * 3;
    }

    public static double manaResonanceMaxMana(int level) {
        return mpTraining(level);
    }

    public static double manaResonanceManaRegen(int level) {
        return mpRegenTraining(level);
    }

    public static double manaResonanceSkillDamage(double maxMana) {
        return Math.floor(Math.max(0.0, maxMana) / 200.0);
    }

    public static double defenseTraining(int level) {
        return 1 + (level - 1) * 0.2;
    }

    public static double accuracyTraining(int level) {
        return 1 + (level - 1);
    }

    public static double evasionTraining(int level) {
        return 1 + (level - 1);
    }

    public static double attackPercentTraining(int level) {
        return 10 + (level - 1) * 5;
    }

    public static double moveSpeedTraining(int level) {
        return 1 + (level - 1);
    }

    public static double attackSpeedTraining(int level) {
        return 1 + (level - 1);
    }

    public static double attackFlat(int level) {
        return 10 + (level - 1) * 15;
    }

    public static double attackPerPlayerLevel(int level) {
        return 0.6 + (level - 1) * 0.2;
    }

    public static double attackTraining(int level, int playerLevel) {
        return attackFlat(level) + Math.max(1, playerLevel) * attackPerPlayerLevel(level);
    }

    public static double critChance(int level) {
        return 10 + (level - 1) * 3;
    }

    public static double critDamage(int level) {
        return 10 + (level - 1) * 5;
    }

    public static double critOverflowDamagePerFivePercent(int level) {
        return 1 + (level - 1);
    }

    public static double minDamage(int level) {
        return 10 + (level - 1) * 6;
    }

    public static double maxDamage(int level) {
        return 10 + (level - 1) * 5;
    }

    public static double attackPerOverflowMinDamage(int level) {
        return 1 + (level - 1) * 0.1;
    }

    public static double weaponMasteryDamagePercent(int level) {
        return 3 + (level - 1);
    }

    public static double extraOreChance(int level) {
        return 5 * level;
    }

    public static double extraOreAmount(int level) {
        return 0.6 + (level - 1) * 0.2;
    }

    public static double extraOreOverflowAmountPerFivePercent(int level) {
        return 0.1 + (level - 1) * 0.02;
    }

    public static double expFlat(int level) {
        return 10 + (level - 1) * 5;
    }

    public static double expPerPlayerLevel(int level) {
        return 0.2 + (level - 1) * 0.1;
    }

    public static double expTraining(int level, int playerLevel) {
        return expFlat(level) + Math.max(1, playerLevel) * expPerPlayerLevel(level);
    }

    public static double teleportMana(int level) {
        return Math.max(0.0, 10 - (displayLevel(level) - 1));
    }

    public static double teleportRange(int level) {
        return 3.0 + (displayLevel(level) - 1) * 0.5;
    }

    public static double doubleJumpMana(int level) {
        return Math.max(0.0, 10 - (displayLevel(level) - 1));
    }

    public static double weaponMasteryMultiplier(int level) {
        return 1.0 + weaponMasteryDamagePercent(level) / 100.0;
    }

    public static double swordMasterChance(int level) {
        return 30 + (Math.max(1, level) - 1);
    }

    public static int swordMasterShotCount(int level) {
        return (Math.max(1, level) + 1) / 2;
    }

    public static double swordMasterTotalDamagePercent(int level) {
        return 200.0 + Math.max(0, level - 1) * 100.0;
    }

    public static double swordMasterDamagePercent(int level) {
        return swordMasterTotalDamagePercent(level) / swordMasterShotCount(level);
    }

    public static double swordMasterRange(int level) {
        return 5 + (level - 1) * 0.5;
    }

    public static int swordMasterMaxTargets() {
        return 10;
    }

    public static double fairyArrowChance(int level) {
        return 20 + (Math.max(1, level) - 1);
    }

    public static double fairyArrowDamagePercent(int level) {
        return 50 + (level - 1) * 5;
    }

    public static int fairyArrowBounceCount(int level) {
        return Math.max(0, level);
    }

    public static int fairyArrowSearchRange() {
        return 20;
    }

    public static double chainLightningTriggerChance(int level) {
        return 5 + (level - 1) * 0.5;
    }

    public static double chainLightningContinueChance(int level) {
        return 50 + (level - 1) * 2;
    }

    public static int chainLightningMaxStrikes(int level) {
        return 3 + Math.max(0, level - 1);
    }

    public static double chainLightningDamagePercent(int level, int strikeIndex) {
        int safeStrikeIndex = Math.max(1, strikeIndex);
        double firstStrikePercent = 100.0 + (level - 1) * 10.0;
        return firstStrikePercent * Math.pow(1.10, safeStrikeIndex - 1);
    }

    public static void applyPassiveBonus(PlayerState state, String id, int level) {
        switch (id) {
            case "gacha.c.strong_body" -> {
                state.setMaxHealth(state.getMaxHealth() + strongBodyHealth(level));
                state.setHpRegen(state.getHpRegen() + strongBodyHpRegen(level));
                state.setDefense(state.getDefense() + strongBodyDefense(level));
            }
            case "gacha.b.mana_resonance" -> {
                state.setMaxMana(state.getMaxMana() + manaResonanceMaxMana(level));
                state.setManaRegen(state.getManaRegen() + manaResonanceManaRegen(level));
                state.setSkillAttackDamage(state.getSkillAttackDamage() + manaResonanceSkillDamage(state.getMaxMana()));
            }
            case "gacha.c.accuracy" ->
                state.setAccuracy(state.getAccuracy() + accuracyTraining(level));
            case "gacha.c.evasion" ->
                state.setEvasion(state.getEvasion() + evasionTraining(level));
            case "gacha.c.attackPercent" ->
                state.setAttackPercent(state.getAttackPercent() + attackPercentTraining(level));
            case "gacha.c.moveSpeed" ->
                state.setMoveSpeed(state.getMoveSpeed() + moveSpeedTraining(level));
            case "gacha.c.attackSpeed" ->
                state.setAttackSpeed(state.getAttackSpeed() + attackSpeedTraining(level));
            case "gacha.a.attack" ->
                state.setAttack(state.getAttack() + attackTraining(level, state.getLevel()));
            case "gacha.a.crit" ->
                applyCritTraining(state, level);
            case "gacha.a.Damage" ->
                applyDamageTraining(state, level);
            case "gacha.a.extraOre" ->
                applyExtraOreTraining(state, level);
            case "gacha.a.exp" ->
                state.setExpGain(state.getExpGain() + expTraining(level, state.getLevel()));
            default -> {
            }
        }
    }

    private static void applyCritTraining(PlayerState state, int level) {
        double beforeCritChance = state.getCritChance();
        double afterCritChance = beforeCritChance + critChance(level);
        double overflowCritChance = Math.max(0.0, afterCritChance - 100.0);
        double overflowCritDamageAdd = Math.floor(overflowCritChance / 5.0) * critOverflowDamagePerFivePercent(level);

        state.setCritChance(afterCritChance);
        state.setCritDamage(state.getCritDamage() + critDamage(level) + overflowCritDamageAdd);
    }

    private static void applyDamageTraining(PlayerState state, int level) {
        double finalMinDamage = state.getMinDamage() + minDamage(level);
        double finalMaxDamage = state.getMaxDamage() + maxDamage(level);
        double overflowMinDamage = Math.max(0.0, finalMinDamage - finalMaxDamage);
        double attackAdd = overflowMinDamage * attackPerOverflowMinDamage(level);

        state.setMinDamage(finalMinDamage);
        state.setMaxDamage(finalMaxDamage);

        if (attackAdd > 0.0) {
            state.setAttack(state.getAttack() + attackAdd);
        }
    }

    private static void applyExtraOreTraining(PlayerState state, int level) {
        double finalChance = state.getExtraOreChance() + extraOreChance(level);
        double overflowChance = Math.max(0.0, finalChance - 100.0);
        double overflowAmountAdd = Math.floor(overflowChance / 5.0) * extraOreOverflowAmountPerFivePercent(level);

        state.setExtraOreChance(finalChance);
        state.setExtraOreAmountRange(state.getExtraOreAmountRange() + extraOreAmount(level) + overflowAmountAdd);
    }
}
