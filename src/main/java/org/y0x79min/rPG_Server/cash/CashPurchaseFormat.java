package org.y0x79min.rPG_Server.cash;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Locale;

public final class CashPurchaseFormat {

    public static final String CASH_ICON = "§a💵";

    private CashPurchaseFormat() {
    }

    public static String formatCash(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    public static String cashInfo(long have, long price, String actionWord, String resultText) {
        long after = have - price;

        return "\n\n§f§l가격: §a§l" + formatCash(price) + CASH_ICON
                + "\n§7현재 보유 캐시: §a" + formatCash(have) + CASH_ICON
                + "\n§7구매시 보유 캐시: " + afterCashColor(after) + formatCash(after) + CASH_ICON
                + (after < 0
                ? "\n\n§c캐시가 모자랍니다."
                : "\n\n§7※" + actionWord + " 버튼을 누르면 캐시가 차감" + resultText);
    }

    public static String buyLabel(long price) {
        return "§f§l구매 [ §a§l-" + formatCash(price) + CASH_ICON + " §f§l]";
    }

    public static String notEnoughLabel(long price) {
        return "§c§l캐시부족 §f§l[ §a§l-" + formatCash(price) + CASH_ICON + " §f§l]";
    }

    public static Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private static String afterCashColor(long afterCash) {
        return afterCash < 0 ? "§c§l" : "§2§l";
    }
}
