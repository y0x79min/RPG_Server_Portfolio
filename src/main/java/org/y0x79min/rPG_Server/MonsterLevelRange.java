package org.y0x79min.rPG_Server;

import org.y0x79min.rPG_Server.mobs.MonsterStats;

public final class MonsterLevelRange {
    public static final int PLAYER_OVER_MONSTER_LIMIT = 10;
    public static final int MONSTER_OVER_PLAYER_LIMIT = 20;
    private static final double MAX_HIGHER_LEVEL_EXP_MULTIPLIER = 1.5;

    private MonsterLevelRange() {
    }

    public static boolean isWithin(int playerLevel, int monsterLevel) {
        int diff = monsterLevel - playerLevel;
        return diff >= -PLAYER_OVER_MONSTER_LIMIT && diff <= MONSTER_OVER_PLAYER_LIMIT;
    }

    public static boolean isWithin(PlayerState state, MonsterStats stats) {
        return state != null && stats != null && isWithin(state.getLevel(), stats.getLevel());
    }

    public static boolean isWithin(PlayerState state, int monsterLevel) {
        return state != null && isWithin(state.getLevel(), monsterLevel);
    }

    public static int higherLevelDiff(int playerLevel, int monsterLevel) {
        return Math.max(0, Math.min(MONSTER_OVER_PLAYER_LIMIT, monsterLevel - playerLevel));
    }

    public static double higherLevelExpMultiplier(int playerLevel, int monsterLevel) {
        int diff = higherLevelDiff(playerLevel, monsterLevel);
        if (diff <= 0)
            return 1.0;
        double bonusPerLevel = (MAX_HIGHER_LEVEL_EXP_MULTIPLIER - 1.0) / MONSTER_OVER_PLAYER_LIMIT;
        return 1.0 + diff * bonusPerLevel;
    }
}
