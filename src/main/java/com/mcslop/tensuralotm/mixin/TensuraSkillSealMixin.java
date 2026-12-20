package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.DefenceSeal;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.TensuraSkill;
import io.github.manasmods.tensura.ability.skill.resist.ResistSkill;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A defence sealed by Door, stolen by Error or fooled by Fool stops interacting: Tensura gates every damage, healing and
 * death hook of a skill on canInteractSkill. ResistSkill overrides it without calling super, so both are covered.
 */
@Mixin(value = {TensuraSkill.class, ResistSkill.class}, remap = false)
public abstract class TensuraSkillSealMixin {
    @Inject(method = "canInteractSkill", at = @At("HEAD"), cancellable = true, require = 1)
    private void tensuralotm$sealed(ManasSkillInstance instance, LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (DefenceSeal.isSealed(entity, instance)) cir.setReturnValue(false);
    }
}
