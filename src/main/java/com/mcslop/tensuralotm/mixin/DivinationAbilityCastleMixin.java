package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CastleDivination;
import de.jakob.lotm.beyonders.abilities.common.DivinationAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * LOTM's structure, biome and player divination look into the dimension the diviner stands in, which in the Sefirah Castle
 * is empty. There its owner gets the castle's own divination instead, at the same subject, looking into the world.
 */
@Mixin(value = DivinationAbility.class, remap = false)
public abstract class DivinationAbilityCastleMixin {
    @Inject(method = "structureDivination", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$places(Level level, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer sp && CastleDivination.open(sp, CastleDivination.Subject.PLACES)) ci.cancel();
    }

    @Inject(method = "biomeDivination", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$lands(Level level, Entity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer sp && CastleDivination.open(sp, CastleDivination.Subject.LANDS)) ci.cancel();
    }

    @Inject(method = "playerDivination", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$people(Level level, LivingEntity entity, CallbackInfo ci) {
        if (entity instanceof ServerPlayer sp && CastleDivination.open(sp, CastleDivination.Subject.PEOPLE)) ci.cancel();
    }
}
