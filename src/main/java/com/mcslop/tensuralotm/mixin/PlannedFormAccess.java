package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.HashMap;
import java.util.UUID;

/** Which form of an ability a creature is about to use; without it, it takes any. */
@Mixin(value = SelectableAbility.class, remap = false)
public interface PlannedFormAccess {
    @Accessor("npcPlannedSubAbility")
    HashMap<UUID, Integer> tensuralotm$planned();
}
