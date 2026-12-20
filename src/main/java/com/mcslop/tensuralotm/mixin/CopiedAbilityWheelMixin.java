package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.StolenSkills;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.CopiedAbilityHelper;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * LOTM's stolen/copied ability wheel only lists LOTM abilities. With none, it opened as an empty screen (just the
 * mouse cursor); now it says so instead, and names the stolen Tensura skills, which are used from Tensura's slots.
 */
@Mixin(value = CopiedAbilityHelper.class, remap = false)
public abstract class CopiedAbilityWheelMixin {
    @Inject(method = "openCopiedAbilityWheel", at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$notEmpty(ServerPlayer player, CallbackInfo ci) {
        if (!player.getData(ModAttachments.COPIED_ABILITY_COMPONENT).getAbilities().isEmpty()) return;
        AbilityUtil.sendActionBar(player, StolenSkills.emptyWheelMessage(player));
        ci.cancel();
    }
}
