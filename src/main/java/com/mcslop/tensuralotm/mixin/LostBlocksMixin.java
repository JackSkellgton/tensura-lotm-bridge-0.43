package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.History;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a Lord of Mysteries is in the world, history remembers what is destroyed. */
@Mixin(Level.class)
public abstract class LostBlocksMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"))
    private void tensuralotm$remember(BlockPos at, BlockState to, int flags, int depth, CallbackInfoReturnable<Boolean> cir) {
        if (History.watching() && (Object) this instanceof ServerLevel level) History.changing(level, at, to, flags);
    }
}
