package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.fool.PaperFigurineSubstituteAbility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.HashMap;
import java.util.UUID;

/** How many paper figurines stand ready for whom. */
@Mixin(value = PaperFigurineSubstituteAbility.class, remap = false)
public interface FigurineAccess {
    @Accessor("figurineNumbers")
    static HashMap<UUID, Integer> tensuralotm$stock() {
        throw new AssertionError();
    }
}
