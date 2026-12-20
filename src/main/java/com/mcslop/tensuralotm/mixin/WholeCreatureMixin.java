package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mcslop.tensuralotm.link.CreatureRanks;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.entity.multipart.LivingMultipartBody;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashSet;
import java.util.List;

/** Whoever aims at a coil of the tempest serpent means the serpent, and an ability that strikes all around strikes it once. Strong creatures resist by their standing. */
@Mixin(value = AbilityUtil.class, remap = false)
public abstract class WholeCreatureMixin {
    @Inject(method = "getTargetEntityInternal", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$aimAtTheWhole(CallbackInfoReturnable<LivingEntity> cir) {
        LivingEntity target = cir.getReturnValue();
        if (target == null) return;
        LivingEntity whole = CreatureRanks.whole(target);
        if (whole != target) cir.setReturnValue(whole);
    }

    @Inject(method = "getNearbyEntitiesInternal", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$oneOfEach(LivingEntity exclude, net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 center, double radius,
                                              boolean allowCreativeMode, boolean includeAllEntities, boolean allowAllies, CallbackInfoReturnable<List<Entity>> cir) {
        List<Entity> found = cir.getReturnValue();
        boolean parts = false;
        for (Entity e : found) if (e instanceof LivingMultipartBody) parts = true;
        if (!parts) return;
        LinkedHashSet<Entity> each = new LinkedHashSet<>();
        for (Entity e : found) {
            Entity whole = e instanceof LivingEntity living ? CreatureRanks.whole(living) : e;
            if (whole != exclude) each.add(whole);
        }
        cir.setReturnValue(List.copyOf(each));
    }

    @WrapOperation(method = {
            "getSequenceResistanceFactor(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)D",
            "getSequenceFailureChance(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)D"
    }, at = @At(value = "INVOKE", ordinal = 0, target = "Lde/jakob/lotm/util/BeyonderData;isBeyonder(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean tensuralotm$resists(LivingEntity opponent, Operation<Boolean> original) {
        return original.call(opponent) || CreatureRanks.ranked(opponent);
    }
}
