package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.LordOfMysteries;
import de.jakob.lotm.entity.custom.uniqueness.UniquenessEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Sefirah Castle's owner may take in the Fool's, the Error's and the Door's Uniquenesses together (see
 * LordOfMysteries): touching one of the other two accommodates it instead of striking them, and an accommodated
 * Uniqueness counts as held, so LOTMCraft does not spawn it again.
 */
@Mixin(value = UniquenessEntity.class, remap = false)
public class UniquenessEntityMixin {
    @Inject(method = "handleEntityContact", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$accommodate(LivingEntity entity, String pathway, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player && LordOfMysteries.canAccommodate(player, pathway)) {
            LordOfMysteries.accommodate(player, pathway);
            ((UniquenessEntity) (Object) this).discard();
            ci.cancel();
        }
    }

    @Inject(method = "anyPlayerHoldsUniqueness", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$accommodated(ServerLevel level, String pathway, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && pathway != null && LordOfMysteries.anyoneAccommodated(level.getServer(), pathway.toLowerCase())) {
            cir.setReturnValue(true);
        }
    }
}
