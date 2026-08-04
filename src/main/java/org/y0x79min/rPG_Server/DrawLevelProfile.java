package org.y0x79min.rPG_Server;

import java.util.Locale;

public final class DrawLevelProfile {
    public static final int MAX_LEVEL = 7;

    private static final Entry[] ENTRIES = {
            new Entry(1, 90.0, 9.9, 0.1, 0.0, 10),
            new Entry(2, 85.0, 14.8, 0.2, 0.0, 30),
            new Entry(3, 80.0, 19.6, 0.4, 0.0, 60),
            new Entry(4, 75.0, 24.0, 0.8, 0.2, 100),
            new Entry(5, 70.0, 28.0, 1.6, 0.4, 500),
            new Entry(6, 65.0, 32.8, 2.5, 0.6, 1000),
            new Entry(7, 58.5, 36.5, 4.0, 1.0, 0)
    };

    private DrawLevelProfile() {
    }

    public static Entry entry(int level) {
        int clamped = Math.max(1, Math.min(MAX_LEVEL, level));
        return ENTRIES[clamped - 1];
    }

    public static int nextExp(int level) {
        return entry(level).nextExp();
    }

    public static Progress addExp(int level, int exp, int amount) {
        int lv = Math.max(1, Math.min(MAX_LEVEL, level));
        int currentExp = Math.max(0, exp);
        boolean levelUp = false;

        if (amount <= 0 || lv >= MAX_LEVEL) {
            return new Progress(lv, lv >= MAX_LEVEL ? 0 : currentExp, false);
        }

        currentExp += amount;
        while (lv < MAX_LEVEL) {
            int need = nextExp(lv);
            if (currentExp < need)
                break;
            currentExp -= need;
            lv++;
            levelUp = true;
        }

        if (lv >= MAX_LEVEL) {
            lv = MAX_LEVEL;
            currentExp = 0;
        }

        return new Progress(lv, currentExp, levelUp);
    }

    public static String progressText(int level, int exp) {
        int lv = Math.max(1, Math.min(MAX_LEVEL, level));
        if (lv >= MAX_LEVEL)
            return "MAX";
        return Math.max(0, exp) + "/" + nextExp(lv);
    }

    public static String tooltip(int level) {
        Entry e = entry(level);
        return "§f" + e.level() + "레벨 확률"
                + "\n§7C급 §a" + format(e.c()) + "%"
                + "\n§7B급 §b" + format(e.b()) + "%"
                + "\n§7A급 §d" + format(e.a()) + "%"
                + "\n§7S급 §6" + format(e.s()) + "%"
                + "\n§7다음 레벨 경험치통 §f" + expRequirementText(e.level());
    }

    private static String expRequirementText(int level) {
        Entry e = entry(level);
        return e.nextExp() <= 0 ? "MAX" : String.valueOf(e.nextExp());
    }

    private static String format(double value) {
        return String.format(Locale.US, "%.1f", value);
    }

    public record Entry(int level, double c, double b, double a, double s, int nextExp) {
    }

    public record Progress(int level, int exp, boolean levelUp) {
    }
}
