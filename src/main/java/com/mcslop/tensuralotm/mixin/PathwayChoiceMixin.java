package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mcslop.tensuralotm.race.Transmigration;
import de.jakob.lotm.events.PlayerEvents;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** LOTM asks every new player for a pathway the moment they join, over Tensura's race choice. Transmigration asks later. */
@Mixin(value = PlayerEvents.class, remap = false)
public abstract class PathwayChoiceMixin {
    @WrapOperation(method = "onPlayerJoin", at = @At(value = "INVOKE",
            target = "Lde/jakob/lotm/gui/custom/pathway_selection/PathwaySelectionMenu;openWithAllPathways(Lnet/minecraft/server/level/ServerPlayer;)Z"))
    private static boolean tensuralotm$raceFirst(ServerPlayer player, Operation<Boolean> original) {
        return !Transmigration.waits(player) && original.call(player);
    }
}
