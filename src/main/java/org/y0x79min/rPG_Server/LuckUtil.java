package org.y0x79min.rPG_Server;

import java.util.concurrent.ThreadLocalRandom;

/** 행운 스탯의 확률 배율을 한 곳에서 계산한다. */
public final class LuckUtil {
    private LuckUtil() {
    }

    public static double multiplier(PlayerState state) {
        double luck = state == null ? 0.0 : state.getLuck();
        luck = Math.max(0.0, Math.min(100.0, luck));
        return 1.0 + luck * 0.003;
    }

    public static double boostProbability(PlayerState state, double probability) {
        return Math.max(0.0, Math.min(1.0, probability * multiplier(state)));
    }

    public static double boostPercent(PlayerState state, double percent) {
        return Math.max(0.0, Math.min(100.0, percent * multiplier(state)));
    }

    public static boolean rollProbability(PlayerState state, double probability) {
        return ThreadLocalRandom.current().nextDouble() < boostProbability(state, probability);
    }

    public static boolean rollPercent(PlayerState state, double percent) {
        return ThreadLocalRandom.current().nextDouble(100.0) < boostPercent(state, percent);
    }
}
