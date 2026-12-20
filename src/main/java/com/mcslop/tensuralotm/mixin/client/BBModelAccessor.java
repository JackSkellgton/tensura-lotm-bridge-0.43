package com.mcslop.tensuralotm.mixin.client;

import de.jakob.lotm.rendering.bbmodel.BBModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the posed bones of a LOTMCraft Blockbench model, so things can be attached to its mythical-creature forms. */
@Mixin(value = BBModel.class, remap = false)
public interface BBModelAccessor {
    @Accessor("parents")
    int[] tensuralotm$parents();

    @Accessor("origins")
    float[] tensuralotm$origins();

    @Accessor("restRotations")
    float[] tensuralotm$restRotations();

    @Accessor("rotation")
    float[] tensuralotm$rotation();

    @Accessor("position")
    float[] tensuralotm$position();

    @Accessor("scale")
    float[] tensuralotm$scale();
}
