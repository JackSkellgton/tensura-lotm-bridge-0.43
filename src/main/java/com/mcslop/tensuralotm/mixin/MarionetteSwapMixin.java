package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.LesserPowers;
import de.jakob.lotm.beyonders.abilities.fool.MarionetteControllingAbility;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every swap with a marionette goes through here, wanted or brought on by a blow. */
@Mixin(value = MarionetteControllingAbility.class, remap = false)
public abstract class MarionetteSwapMixin {
    @Inject(method = "swapWithMarionette", at = @At("TAIL"))
    private static void tensuralotm$whichOneIsMe(ServerLevel level, ServerPlayer player, LivingEntity marionette, CallbackInfo ci) {
        LesserPowers.swapped(player);
    }
}
