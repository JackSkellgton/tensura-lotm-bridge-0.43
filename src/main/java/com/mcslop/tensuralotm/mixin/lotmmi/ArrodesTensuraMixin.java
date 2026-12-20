package com.mcslop.tensuralotm.mixin.lotmmi;

import com.Maul.lotmmi.arrodes.ArrodesParser;
import com.mcslop.tensuralotm.compat.ArrodesTensura;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Arrodes answers Tensura questions (skills, race, EP, bosses, Nightmare weapons) before her own parser (ArrodesTensura). */
@Mixin(value = ArrodesParser.class, remap = false)
public abstract class ArrodesTensuraMixin {
    @Inject(method = "parse", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$tensuraAnswers(ServerPlayer player, String text, boolean owner,
                                                   CallbackInfoReturnable<ArrodesParser.Result> cir) {
        java.util.List<String> lines = ArrodesTensura.answer(player, text);
        if (lines != null) cir.setReturnValue(new ArrodesParser.Result(ArrodesParser.Kind.ANSWER, lines));
    }
}
