package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.TensuraTargets;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.error.StealAuthorityAbility;
import de.jakob.lotm.events.ProhibitionHandler;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/** Steal Authority on a Tensura being takes its highest-tier skill (its "authority"). */
@Mixin(value = StealAuthorityAbility.class, remap = false)
public abstract class StealAuthorityAbilityMixin {
    private static final Random TENSURALOTM_RANDOM = new Random();

    @Inject(method = "onAbilityUse", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$authorityOnTensura(Level level, LivingEntity entity, CallbackInfo ci) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        Ability self = (Ability) (Object) this;
        if (ProhibitionHandler.IsInTheftZone(entity.position(), serverLevel, AbilityUtil.getSeqWithArt(entity, self))) return;
        LivingEntity target = AbilityUtil.getTargetEntity(entity, 60, 2);
        if (TensuraTargets.hasTensuraSkills(target)) {
            TensuraTargets.authorityTheft(entity, target, TENSURALOTM_RANDOM, self);
            ci.cancel();
        }
    }
}
