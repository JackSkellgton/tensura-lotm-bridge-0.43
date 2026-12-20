package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.LesserPowers;
import com.mcslop.tensuralotm.link.PierceLink;
import de.jakob.lotm.beyonders.abilities.sun.SunPurity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whatever cleanses a being in LOTMCraft also takes Tensura's curses, fears and poisons from it. */
@Mixin(value = SunPurity.class, remap = false)
public abstract class SunPurityMixin {
    /** The Sun knows Tensura's daemons and undead for what they are. */
    @Inject(method = "isEvil", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$daemons(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && PierceLink.isTensuraEvil(entity)) cir.setReturnValue(true);
    }

    @Inject(method = "cleanse", at = @At("HEAD"))
    private static void tensuralotm$purge(LivingEntity target, LivingEntity source, int sequence, CallbackInfo ci) {
        if (target != null) LesserPowers.purge(target);
    }
}
