package com.mcslop.tensuralotm.mixin;

import io.github.manasmods.tensura.ability.SkillUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The two spirit worlds. Tensura has no Spirit World dimension: "spiritual world" is a rule that holds in its
 * Underworld (Hell), the Labyrinth and boss arenas - spirit bodies are tangible there, spirit races are freed of their
 * EP limit, spirits are born in spirit form, and possession / reincarnation do not work. LOTMCraft has a real Spirit
 * World dimension, with the Sefirah Castle above it. They stay two places, but LOTM's Spirit World and the castle above
 * the gray fog now follow Tensura's spiritual-world rules too.
 */
@Mixin(value = SkillUtils.class, remap = false)
public class SpiritualWorldMixin {
    @Inject(method = "inSpiritualWorld", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$lotmSpiritWorld(ResourceKey<Level> dimension, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && dimension != null && "lotmcraft".equals(dimension.location().getNamespace())) {
            String path = dimension.location().getPath();
            if (path.equals("spirit_world") || path.equals("sefirah_castle")) cir.setReturnValue(true);
        }
    }
}
