package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CastleAura;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

/** Things steeped in the Sefirah Castle's aura are firmer and tougher, like Klein's cigar case. */
@Mixin(ItemStack.class)
public abstract class ItemDurabilityMixin {
    @ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int tensuralotm$tougher(int amount, int original, ServerLevel level, LivingEntity entity, Consumer<Item> onBreak) {
        return CastleAura.wear((ItemStack) (Object) this, amount, level.getRandom());
    }
}
