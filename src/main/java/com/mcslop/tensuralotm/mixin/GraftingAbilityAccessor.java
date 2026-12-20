package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.fool.GraftingAbility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import oshi.util.tuples.Pair;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/** Read access to Grafting's "abilities" links (grafted being -> other end, and who grafted it). */
@Mixin(value = GraftingAbility.class, remap = false)
public interface GraftingAbilityAccessor {
    @Accessor("graftingAbilitiesPairs")
    static List<Pair<UUID, UUID>> tensuralotm$abilityPairs() {
        throw new AssertionError();
    }

    @Accessor("graftingAbilitiesCasters")
    static HashMap<UUID, UUID> tensuralotm$abilityCasters() {
        throw new AssertionError();
    }
}
