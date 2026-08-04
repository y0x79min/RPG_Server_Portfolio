package org.y0x79min.rPG_Server.mobs;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

public class MonsterNameUtil {

    private static final int TOTAL_BARS = 20;

    public static void updateHpBar(LivingEntity entity, MonsterStats stats) {
        if(entity.getType()== EntityType.TROPICAL_FISH) return;
        double maxHp = stats.getMaxHp();
        double curHp = stats.getCurrentHp();

        double ratio = (maxHp > 0) ? (curHp / maxHp) : 0.0;
        if (ratio < 0) ratio = 0;
        if (ratio > 1) ratio = 1;

        int greenBars = (int) Math.round(ratio * TOTAL_BARS);
        if (greenBars < 0) greenBars = 0;
        if (greenBars > TOTAL_BARS) greenBars = TOTAL_BARS;
        int redBars = TOTAL_BARS - greenBars;

        Component bar = Component.empty();
        for (int i = 0; i < greenBars; i++) {
            bar = bar.append(Component.text("|", NamedTextColor.GREEN));
        }
        for (int i = 0; i < redBars; i++) {
            bar = bar.append(Component.text("|", NamedTextColor.RED));
        }

        Component name;
        if (stats.isBoss()) {
            Component levelPart = Component.text("§l§4👑§f[§6Lv." + stats.getLevel() + "§f] ") ;
            name = levelPart.append(bar);
        } else {
            Component levelPart = Component.text("[Lv." + stats.getLevel() + "] ",
                    NamedTextColor.GOLD);
            name = levelPart.append(bar);
        }

        entity.customName(name);
        entity.setCustomNameVisible(true);
    }
}
