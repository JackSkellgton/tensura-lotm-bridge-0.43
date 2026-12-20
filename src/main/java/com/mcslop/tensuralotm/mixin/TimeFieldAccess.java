package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.entity.custom.ability_entities.TimeChangeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/** Whom LOTMCraft's fields of changed time hold. */
@Mixin(value = TimeChangeEntity.class, remap = false)
public interface TimeFieldAccess {
    @Accessor("controlledEntities")
    static Map<UUID, Float> tensuralotm$held() {
        throw new AssertionError();
    }

    @Accessor("tickAccumulators")
    static Map<UUID, Float> tensuralotm$saved() {
        throw new AssertionError();
    }

    @Accessor("partialEntryTick")
    static Map<UUID, Long> tensuralotm$entered() {
        throw new AssertionError();
    }
}
