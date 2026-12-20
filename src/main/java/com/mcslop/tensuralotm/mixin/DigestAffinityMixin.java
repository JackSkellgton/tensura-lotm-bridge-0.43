package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.compat.NightmareLink;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** All potion digestion passes through BeyonderData.digest: a race kin to the pathway digests it faster (NightmareLink). */
@Mixin(value = BeyonderData.class, remap = false)
public abstract class DigestAffinityMixin {
    @ModifyVariable(method = "digest(Lnet/minecraft/world/entity/player/Player;FZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static float tensuralotm$raceAffinity(float amount, Player player, float original, boolean accountForDigestionRate) {
        return NightmareLink.scaleDigestion(player, amount);
    }
}
