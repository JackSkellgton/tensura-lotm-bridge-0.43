package com.mcslop.tensuralotm.mixin.guild;

import com.google.gson.JsonElement;
import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * Tensura Guild keeps its own commissions in code and drops all of them the moment any guild task JSON exists. The
 * bridge adds the Beyonder churches' bounties as JSON (data/tensuralotm/guild_tasks), so after loading, the guild's
 * built-in commissions are put back beside them.
 */
@Mixin(targets = "com.tensura_guild.data.GuildTaskDefinitions", remap = false)
public abstract class GuildTaskMergeMixin {
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"), require = 0)
    private void tensuralotm$keepDefaults(Map<ResourceLocation, JsonElement> loaded, ResourceManager manager, ProfilerFiller profiler,
                                          CallbackInfo ci) {
        try {
            Class<?> owner = ((Object) this).getClass();
            Field defaults = owner.getDeclaredField("DEFAULT_TASKS");
            Field tasks = owner.getDeclaredField("TASKS");
            defaults.setAccessible(true);
            tasks.setAccessible(true);
            Map<?, ?> builtIn = (Map<?, ?>) defaults.get(null);
            Map<?, ?> current = (Map<?, ?>) tasks.get(null);
            if (current == builtIn) return;
            long ours = current.keySet().stream()
                    .filter(k -> k instanceof ResourceLocation id && id.getNamespace().equals(TensuraLotm.MODID)).count();
            TensuraLotm.LOGGER.info("Guild commissions: {} Beyonder church bounties among {} from data packs", ours, current.size());
            // A modpack that ships its own commission files chose its list; only a bare install, where the bounties are the
            // only files, would otherwise lose the guild's built-in commissions.
            if (ours < current.size()) return;
            Map<Object, Object> merged = new HashMap<>(builtIn);
            merged.putAll(current);
            tasks.set(null, Map.copyOf(merged));
            TensuraLotm.LOGGER.info("Guild commissions: kept the {} built-in ones beside the bounties", builtIn.size());
        } catch (ReflectiveOperationException | RuntimeException e) {
            TensuraLotm.LOGGER.warn("Could not keep Tensura Guild's built-in commissions", e);
        }
    }
}
