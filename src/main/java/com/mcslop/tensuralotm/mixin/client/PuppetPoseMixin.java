package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.MysticalBeings;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever hangs in the Antigonus Family Puppet's threads moves in jerks, elbows lifted: "like doing the robot dance". */
@Mixin(HumanoidModel.class)
public abstract class PuppetPoseMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void tensuralotm$jerks(LivingEntity e, float walk, float walkAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        boolean held = MysticalBeings.inStrings(e);
        if (!held) {
            if (head.zRot != 0 && tensuralotm$tilted) head.zRot = hat.zRot = 0;       // the next one drawn with this model holds its head straight
            tensuralotm$tilted = false;
            return;
        }
        tensuralotm$tilted = true;
        int beat = Mth.floor((age + e.getId() * 7) / 9);                  // it holds a pose, and then is in the next
        rightArm.xRot = beat % 2 == 0 ? -1.57f : -0.35f;
        leftArm.xRot = beat % 2 == 0 ? -0.35f : -1.57f;
        rightArm.yRot = leftArm.yRot = 0;
        rightArm.zRot = beat % 4 < 2 ? 0.75f : 0.30f;
        leftArm.zRot = beat % 4 < 2 ? -0.30f : -0.75f;
        rightLeg.xRot = Math.round(rightLeg.xRot / 0.5f) * 0.5f;
        leftLeg.xRot = Math.round(leftLeg.xRot / 0.5f) * 0.5f;
        head.zRot = 0.30f * Mth.sin(beat * 2.1f);
        head.yRot = Math.round(head.yRot / 0.5f) * 0.5f;
        hat.copyFrom(head);
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean tensuralotm$tilted;
}
