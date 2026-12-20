package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.death.InternalUnderworldAbility;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** The souls a Gatekeeper keeps within: LOTMCraft's own store, its own limits. */
@Mixin(value = InternalUnderworldAbility.class, remap = false)
public interface SoulStoreAccess {
    @Invoker("buildSoulData")
    static CompoundTag tensuralotm$soul(LivingEntity entity) {
        throw new AssertionError();
    }

    @Invoker("addStoredSoul")
    static void tensuralotm$add(ServerPlayer player, CompoundTag soul) {
        throw new AssertionError();
    }

    @Invoker("getStoredSouls")
    static List<CompoundTag> tensuralotm$souls(ServerPlayer player) {
        throw new AssertionError();
    }

    @Invoker("getMaxSouls")
    static int tensuralotm$most(int sequence) {
        throw new AssertionError();
    }

    @Invoker("effectiveSeq")
    static int tensuralotm$sequence(LivingEntity e) {
        throw new AssertionError();
    }
}
