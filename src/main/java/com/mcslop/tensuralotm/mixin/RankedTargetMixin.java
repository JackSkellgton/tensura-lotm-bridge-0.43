package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mcslop.tensuralotm.link.CreatureRanks;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * These abilities ask "is it a Beyonder?" before they compare Sequences, and let everything else fall at once. A strong
 * creature of Tensura is compared like a Beyonder of its standing.
 */
@Mixin(remap = false, targets = {
        "de.jakob.lotm.beyonders.abilities.abyss.AbyssSeeds.ColdBloodedSeedAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.AbyssSeeds.DefilingSeedAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.AbyssSeeds.MaliceSeedAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.DemonOfTheMindAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.FearAuraAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.MonarchOfTheSinfulAbility",
        "de.jakob.lotm.beyonders.abilities.abyss.passives.DevilBloodlines.DevilBloodlineAbilites.Curseling.BloodlineDesireSymbiosisAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.MagnifyAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.MajesticAuraAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.CorrosionAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.DisorderAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.DistortionAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.handlers.SealEvents",
        "de.jakob.lotm.beyonders.abilities.black_emperor.handlers.AuthoritySupport",
        "de.jakob.lotm.beyonders.abilities.black_emperor.BestowmentAbility",
        "de.jakob.lotm.beyonders.abilities.black_emperor.BribeAbility",
        "de.jakob.lotm.beyonders.abilities.darkness.ConcealmentAbility",
        "de.jakob.lotm.beyonders.abilities.darkness.MidnightPoemAbility",
        "de.jakob.lotm.beyonders.abilities.darkness.RequiemAbility",
        "de.jakob.lotm.beyonders.abilities.demoness.ThreadManipulationAbility",
        "de.jakob.lotm.beyonders.abilities.demoness.common.DemonessUtil",
        "de.jakob.lotm.beyonders.abilities.demoness.common.CharmStacks",
        "de.jakob.lotm.beyonders.abilities.demoness.common.Enthrallment",
        "de.jakob.lotm.beyonders.abilities.error.ErrorEloquenceAbility",
        "de.jakob.lotm.beyonders.abilities.mother.CreatureCommandingAbility",
        "de.jakob.lotm.beyonders.abilities.mother.PlantControllingAbility",
        "de.jakob.lotm.beyonders.abilities.mother.trial.DeathTrial",
        "de.jakob.lotm.beyonders.abilities.mother.passives.MutationPassiveAbility",
        "de.jakob.lotm.beyonders.abilities.red_priest.ChainOfCommandAbility",
        "de.jakob.lotm.beyonders.abilities.red_priest.ConqueringAbility"
})
public abstract class RankedTargetMixin {
    @WrapOperation(method = {
            "plant", "power", "plantSeed", "plantFromPassive", "calculateSeedDamage", "seqOf", "isImmune", "execution", "cantMagnify",
            "isWeakerBy2", "canCorrode", "canDistort", "resists", "canBestow", "apply", "concealThoughts", "lambda$pacify$10", "soothOne",
            "binding", "outclasses", "sequenceOf", "canBeEnthralled", "tryEnthrall", "getPersuasionChance", "creatureSequence", "entrap",
            "ensnareTicks", "potency", "isShielded", "mutate", "invite", "conquestChance",
            // the per-second looks around of Demon of the Mind and Fear Aura, the casting of the Curseling's bond, the growth of cold blood
            "tick", "onAbilityUse", "onServerTick"
    }, at = @At(value = "INVOKE", target = "Lde/jakob/lotm/util/BeyonderData;isBeyonder(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean tensuralotm$ranked(LivingEntity entity, Operation<Boolean> original) {
        return original.call(entity) || CreatureRanks.ranked(entity);
    }
}
