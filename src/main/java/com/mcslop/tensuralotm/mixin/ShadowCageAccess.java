package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.entity.custom.ability_entities.hanged_man_pathway.ShadowCageEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** Whose cage of shadows is it? */
@Mixin(value = ShadowCageEntity.class, remap = false)
public interface ShadowCageAccess {
    @Accessor("ownerUUID")
    UUID tensuralotm$owner();
}
