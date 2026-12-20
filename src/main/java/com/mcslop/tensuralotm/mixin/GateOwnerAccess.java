package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.entity.custom.ability_entities.death_pathway.UnderworldGateEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** Whose Door to the Underworld this is. */
@Mixin(value = UnderworldGateEntity.class, remap = false)
public interface GateOwnerAccess {
    @Accessor("ownerUUID")
    UUID tensuralotm$owner();
}
