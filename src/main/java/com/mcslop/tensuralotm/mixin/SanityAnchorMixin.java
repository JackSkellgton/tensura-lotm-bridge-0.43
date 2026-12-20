package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.artifact.SunBroochItem;
import com.mcslop.tensuralotm.link.CastleAura;
import com.mcslop.tensuralotm.link.Followers;
import de.jakob.lotm.attachments.SanityComponent;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every sanity loss goes through one of these two: a player's named followers, their anchors, hold part of it back. */
@Mixin(value = SanityComponent.class, remap = false)
public abstract class SanityAnchorMixin {
    @ModifyVariable(method = "increaseSanityAndSync(FLnet/minecraft/world/entity/LivingEntity;Z)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float tensuralotm$anchors(float amount, float original, LivingEntity entity, boolean restoresMind) {
        return Followers.anchored(amount, entity);
    }

    @ModifyVariable(method = "increaseSanityWithSequenceDifference(FLnet/minecraft/world/entity/LivingEntity;II)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float tensuralotm$anchorsAgainstAttack(float amount, float original, LivingEntity entity, int casterSequence, int targetSequence) {
        // only others' attacks come through here: the castle's aura and the Sun Brooch keep part of those off
        return SunBroochItem.steadied(CastleAura.shielded(Followers.anchored(amount, entity), entity), entity);
    }
}
