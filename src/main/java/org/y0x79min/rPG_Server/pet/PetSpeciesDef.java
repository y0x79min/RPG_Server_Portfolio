package org.y0x79min.rPG_Server.pet;

import org.bukkit.entity.EntityType;

import java.util.List;

public record PetSpeciesDef(
        PetGrade grade,
        String id,
        String displayName,
        EntityType type,
        List<PetSkinDef> skins
) {
}
