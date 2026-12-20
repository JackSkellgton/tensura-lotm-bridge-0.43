package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.justiciar.ProhibitionAbility;
import de.jakob.lotm.events.ProhibitionHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** LOTMCraft's own question whether a prohibition holds here for somebody of this Sequence. */
@Mixin(value = ProhibitionHandler.class, remap = false)
public interface ProhibitionAccess {
    @Invoker("isInZone")
    static boolean tensuralotm$holds(Vec3 pos, ServerLevel level, ProhibitionAbility.ProhibitionType type, int sequence) {
        throw new AssertionError();
    }
}
