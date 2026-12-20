package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CreatureRanks;
import io.github.manasmods.tensura.data.TensuraEntityTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * LOTMCraft's lists of what is a person, a boss, a spirit, an animal or a creature of the water name only its own and
 * Minecraft's. Each target has only some of these methods, so none is required here; the game tests check every one.
 */
@Mixin(remap = false, targets = {
        "de.jakob.lotm.beyonders.abilities.mother.MotherUtil",
        "de.jakob.lotm.beyonders.abilities.sun.justice.JusticePrinciple",
        "de.jakob.lotm.beyonders.abilities.death.handlers.SpiritHandler",
        "de.jakob.lotm.beyonders.abilities.tyrant.WaterAuthorityAbility",
        "de.jakob.lotm.beyonders.abilities.error.parasitism.ParasiteRules",
        "de.jakob.lotm.beyonders.abilities.demoness.common.CharmStacks",
        "de.jakob.lotm.beyonders.abilities.demoness.common.Enthrallment",
        "de.jakob.lotm.beyonders.abilities.abyss.DevilWorship.DevilWorshipAbility"
})
public abstract class CreatureKindsMixin {
    @Inject(method = "isBoss", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$boss(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CreatureRanks.is(entity, TensuraEntityTags.HERO_BOSS)) cir.setReturnValue(true);
    }

    @Inject(method = {"isHumanoid", "isPerson", "isValidTribute"}, at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$person(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CreatureRanks.is(entity, CreatureRanks.PEOPLE)) cir.setReturnValue(true);
    }

    @Inject(method = "isCapturableSpirit", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$spirit(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CreatureRanks.is(entity, CreatureRanks.CAPTURABLE)) cir.setReturnValue(true);
    }

    @Inject(method = "getSequenceOfSpirit", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$spiritStanding(Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() == 10 && entity instanceof LivingEntity living) cir.setReturnValue(CreatureRanks.sequence(living));
    }

    @Inject(method = "isAquatic", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$water(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CreatureRanks.is(entity, EntityTypeTags.AQUATIC)) cir.setReturnValue(true);
    }

    /** Orcs, daemons and spirits can be tamed in Tensura, which made them "animals". */
    @Inject(method = "isAnimal", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$noAnimal(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && CreatureRanks.is(entity, CreatureRanks.NOT_ANIMALS)) cir.setReturnValue(false);
    }

    /** Whom Tensura's own charms cannot win, the Demoness' cannot enthral. */
    @Inject(method = "canBeEnthralled", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tensuralotm$beyondCharm(LivingEntity target, int casterSeq, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && CreatureRanks.is(target, TensuraEntityTags.NO_CHARM)) cir.setReturnValue(false);
    }

    @Inject(method = "tryEnthrall", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$beyondBonds(LivingEntity master, LivingEntity target, int sequence, int cap, CallbackInfo ci) {
        if (CreatureRanks.is(target, TensuraEntityTags.NO_CHARM)) ci.cancel();
    }
}
