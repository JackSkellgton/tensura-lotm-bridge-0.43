package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.Allegiance;
import io.github.manasmods.tensura.ability.skill.unique.CommanderSkill;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.UUID;

/** Commander inspires whoever follows you, marionettes and LOTMCraft's subordinates too. */
@Mixin(value = CommanderSkill.class, remap = false)
public abstract class CommanderFollowersMixin {
    @Redirect(method = "onTick", at = @At(value = "INVOKE", target = "Lio/github/manasmods/tensura/util/SubordinateHelper;getSubordinateOwnerUUID(Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/UUID;"))
    private UUID tensuralotm$whose(LivingEntity follower) {
        UUID own = SubordinateHelper.getSubordinateOwnerUUID(follower);
        return own == null ? Allegiance.followed(follower) : own;
    }
}
