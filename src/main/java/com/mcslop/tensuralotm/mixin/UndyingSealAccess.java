package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.death.UndyingSealAbility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Until which game time nobody's artifacts take their price. */
@Mixin(value = UndyingSealAbility.class, remap = false)
public interface UndyingSealAccess {
    @Accessor("sealedPlayers")
    static ConcurrentHashMap<UUID, Long> tensuralotm$sealed() {
        throw new AssertionError();
    }
}
