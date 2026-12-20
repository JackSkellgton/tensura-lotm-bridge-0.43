package com.mcslop.tensuralotm.mixin.lotmmi;

import com.mcslop.tensuralotm.compat.TensuraSouls;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Creeping Hunger (LOTM Mystical Item) only grazed Beyonders: Tensura monsters had "no soul worth grazing". Now it
 * reads a Tensura being's soul too (TensuraSouls), so grazing, the reserve and the Awakened choice all work on them.
 */
@Mixin(targets = {"com.Maul.lotmmi.item.custom.CreepingHungerItem", "com.Maul.lotmmi.item.custom.AwakenedCreepingHungerItem"}, remap = false)
public abstract class CreepingHungerSoulMixin {
    @Redirect(method = {"grazeSoul", "feedSoul"}, require = 0,
            at = @At(value = "INVOKE", target = "Lde/jakob/lotm/util/BeyonderData;isBeyonder(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean tensuralotm$isBeyonder(LivingEntity e) {
        return TensuraSouls.isBeyonder(e);
    }

    @Redirect(method = {"grazeSoul", "feedSoul"}, require = 0,
            at = @At(value = "INVOKE", target = "Lde/jakob/lotm/util/BeyonderData;getPathway(Lnet/minecraft/world/entity/LivingEntity;)Ljava/lang/String;"))
    private static String tensuralotm$pathway(LivingEntity e) {
        return TensuraSouls.getPathway(e);
    }

    @Redirect(method = {"grazeSoul", "feedSoul"}, require = 0,
            at = @At(value = "INVOKE", target = "Lde/jakob/lotm/util/BeyonderData;getSequence(Lnet/minecraft/world/entity/LivingEntity;)I"))
    private static int tensuralotm$sequence(LivingEntity e) {
        return TensuraSouls.getSequence(e);
    }

}
