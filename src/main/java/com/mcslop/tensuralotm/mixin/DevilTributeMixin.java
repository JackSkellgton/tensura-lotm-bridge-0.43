package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CreatureRanks;
import de.jakob.lotm.beyonders.abilities.abyss.DevilWorship.DevilWorshipAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Devils take Tensura's people as tribute too, each counted as a villager is. */
@Mixin(value = DevilWorshipAbility.Events.class, remap = false)
public abstract class DevilTributeMixin {
    @Inject(method = "getKillsForFull", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$people(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() == 0 && CreatureRanks.is(entity, CreatureRanks.PEOPLE)) cir.setReturnValue(DevilWorshipAbility.VILLAGER_KILLS_FOR_FULL);
    }
}
