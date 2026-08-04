package org.y0x79min.rPG_Server.pet;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;

import java.util.function.Consumer;

public record PetSkinDef(
        String id,
        String displayName,
        EntityType type,
        Consumer<Mob> variantApplier
) {
    public void applyVariant(Mob mob) {
        if (variantApplier != null) {
            variantApplier.accept(mob);
        }
    }
}