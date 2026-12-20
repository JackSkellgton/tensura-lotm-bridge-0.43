package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.TensuraTargets;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.error.handler.TheftHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/** LOTM's theft only knows Beyonders; Tensura beings are routed to {@link TensuraTargets} instead of being refused. */
@Mixin(value = TheftHandler.class, remap = false)
public abstract class TheftHandlerMixin {

    @Inject(method = "performAbilityTheft(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/Random;ZLde/jakob/lotm/beyonders/abilities/core/Ability;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$theftOnTensura(Level level, LivingEntity entity, LivingEntity target, Random random,
                                                   boolean isLoopHole, Ability skill, boolean propagate,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (TensuraTargets.hasTensuraSkills(target)) {
            cir.setReturnValue(TensuraTargets.abilityTheft(entity, target, random, isLoopHole, skill));
        }
    }

    @Inject(method = "performSpiritualityTheft", at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$magiculeTheft(LivingEntity entity, LivingEntity target, Random random, Ability skill, CallbackInfo ci) {
        if (TensuraTargets.hasMagicules(target)) {
            TensuraTargets.spiritualityTheft(entity, target, skill);
            ci.cancel();
        }
    }
}
