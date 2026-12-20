package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mcslop.tensuralotm.link.MarionetteLink;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lends the controlled body's Tensura skills while you are inside it, and takes them back when you leave. */
@Mixin(value = ControllingUtils.class, remap = false)
public abstract class ControllingUtilsMixin {
    @Inject(method = "startControlling", at = @At("RETURN"))
    private static void tensuralotm$lend(ServerPlayer player, LivingEntity target, boolean keepOwnAbilities,
                                         boolean spawnOriginalBody, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) MarionetteLink.lend(player, target);
    }

    /** The body you step into is measured by its pathway alone, or an orc would count as a Beyonder in your hands. */
    @WrapOperation(method = "startControlling", at = @At(value = "INVOKE", target = "Lde/jakob/lotm/util/BeyonderData;getSequence(Lnet/minecraft/world/entity/LivingEntity;)I"))
    private static int tensuralotm$noPathway(LivingEntity target, Operation<Integer> original) {
        return BeyonderData.isBeyonder(target) ? original.call(target) : LOTMCraft.NON_BEYONDER_SEQ;
    }

    @Inject(method = "cancel", at = @At("HEAD"))
    private static void tensuralotm$giveBack(ServerPlayer player, float damage, boolean returnPreviousEntity,
                                             boolean killPreviousEntity, CallbackInfo ci) {
        if (player != null) MarionetteLink.giveBack(player);
    }
}
