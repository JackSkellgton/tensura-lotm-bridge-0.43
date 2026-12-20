package com.mcslop.tensuralotm.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Trnightmare sets up its drawing lists (wings, arms, beams) anew for every player and every frame, each with room for thousands of points, even when
 * nothing is drawn: about 16 MB thrown away per frame, which the game must keep clearing up. They begin small here; they grow by themselves when needed.
 */
@Pseudo
@Mixin(targets = {"com.github.hvnbael.trnightmare.client.vfx.VFXHelper$GeometryList", "com.github.hvnbael.trnightmare.client.vfx.VFXHelper$TexturedList"}, remap = false)
public abstract class NightmareLayersMixin {
    /** All of a list's sizes are cut by the same factor, for it grows by doubling them together. */
    @ModifyConstant(method = "<init>", constant = {@Constant(intValue = 12288), @Constant(intValue = 4096), @Constant(intValue = 5120), @Constant(intValue = 1024)}, require = 0)
    private int tensuralotm$beginSmall(int size) {
        return size / 64;
    }
}
