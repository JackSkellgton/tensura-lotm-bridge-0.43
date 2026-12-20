package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.function.Supplier;

/**
 * NeoForge builds mods in parallel, and every Tensura add-on (this one too) registers its races and skills with ManasCore's
 * one registrar while that happens. Architectury keeps those in plain hash maps, so two at once could lose an entry, and the
 * game then stopped with "Value missing: ...@manascore_race:races". One at a time, nothing gets lost.
 */
@Mixin(targets = "dev.architectury.registry.registries.forge.RegistrarManagerImpl$RegistrarImpl", remap = false)
public abstract class RegistrarLockMixin {
    @Unique private static final Object tensuralotm$LOCK = new Object();

    @WrapMethod(method = "register")
    private RegistrySupplier<?> tensuralotm$oneAtATime(ResourceLocation id, Supplier<?> supplier, Operation<RegistrySupplier<?>> original) {
        synchronized (tensuralotm$LOCK) {
            return original.call(id, supplier);
        }
    }
}
