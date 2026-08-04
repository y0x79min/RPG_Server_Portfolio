package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

public final class FieldBossSummonUtil {

    public static final String VALUE = "필드보스 소환수";
    private static final String KEY = "field_boss_summon";

    private FieldBossSummonUtil() {
    }

    public static void mark(Plugin plugin, LivingEntity entity) {
        if (plugin == null || entity == null)
            return;
        entity.getPersistentDataContainer().set(
                new NamespacedKey(plugin, KEY),
                PersistentDataType.STRING,
                VALUE);
    }

    public static boolean isMarked(Plugin plugin, LivingEntity entity) {
        if (plugin == null || entity == null)
            return false;
        String value = entity.getPersistentDataContainer().get(
                new NamespacedKey(plugin, KEY),
                PersistentDataType.STRING);
        return VALUE.equals(value);
    }
}
