package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.FoolTales;
import de.jakob.lotm.entity.custom.ability_entities.TimeChangeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A Fool who fooled time is let go by every field, before anybody's next tick. */
@Mixin(TimeChangeEntity.class)
public abstract class TimeFieldMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void tensuralotm$fooled(CallbackInfo ci) {
        if (!((TimeChangeEntity) (Object) this).level().isClientSide()) FoolTales.runOn();
    }
}
