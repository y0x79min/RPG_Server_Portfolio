package org.y0x79min.rPG_Server.mobs;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MonsterManager {

    public static final String CUSTOM_MONSTER_TAG = "rpg_custom_mob";

    private final Map<UUID, MonsterInstance> instances = new ConcurrentHashMap<>();

    public MonsterInstance createInstance(LivingEntity entity, MonsterStats stats) {
        entity.addScoreboardTag(CUSTOM_MONSTER_TAG);
        if (stats != null && stats.isBoss()) {
            AttributeInstance knockbackResistance = entity.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
            if (knockbackResistance != null) {
                knockbackResistance.setBaseValue(1.0);
            }
        }

        MonsterInstance inst = new MonsterInstance(entity, stats);
        instances.put(entity.getUniqueId(), inst);

        return inst;
    }

    public MonsterInstance getInstance(Entity e) {
        return instances.get(e.getUniqueId());
    }

    public void removeInstance(Entity e) {
        if (e == null) return;
        MonsterInstance removed = instances.remove(e.getUniqueId());
        if (removed == null)
            return;
        for (MonsterSkill skill : removed.getSkills()) {
            try {
                skill.cleanup(removed);
            } catch (Exception ignored) {
            }
        }
    }

    public Collection<MonsterInstance> getAll() {
        return new ArrayList<>(instances.values());
    }
}
