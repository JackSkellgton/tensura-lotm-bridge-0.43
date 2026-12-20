package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CreatureRanks;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Asked for the Sequence of a creature of Tensura, LOTMCraft hears the one its strength amounts to. The version that reads the saved data is left alone. */
@Mixin(value = BeyonderData.class, remap = false)
public abstract class CreatureRankMixin {
    @Inject(method = "getSequence(Lnet/minecraft/world/entity/LivingEntity;)I", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$standing(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() != LOTMCraft.NON_BEYONDER_SEQ) return;
        int seq = CreatureRanks.sequence(entity);
        if (seq != LOTMCraft.NON_BEYONDER_SEQ) cir.setReturnValue(seq);
    }
}
