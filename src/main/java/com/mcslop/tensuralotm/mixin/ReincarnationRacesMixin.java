package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.race.GrayFogRaces;
import io.github.manasmods.manascore.race.api.ManasRace;
import io.github.manasmods.tensura.menu.ReincarnationMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Offer the Transmigrator (Gray Fog line) in Tensura's race choice, both when first choosing a race (pool 0) and when
 * reincarnating (pool 1), next to whatever the config lists. The mastered pool (2) is left as configured.
 */
@Mixin(value = ReincarnationMenu.class, remap = false)
public abstract class ReincarnationRacesMixin {
    @Shadow private int racePool;

    @Inject(method = "getRacePool", at = @At("RETURN"), cancellable = true)
    private void tensuralotm$addTransmigrator(CallbackInfoReturnable<List<ManasRace>> cir) {
        if (racePool != 0 && racePool != 1) return;
        if (!GrayFogRaces.TRANSMIGRATOR.isPresent()) return;
        ManasRace race = GrayFogRaces.TRANSMIGRATOR.get();
        List<ManasRace> pool = cir.getReturnValue();
        if (pool.contains(race)) return;
        List<ManasRace> withIt = new ArrayList<>(pool);
        withIt.add(race);
        cir.setReturnValue(withIt);
    }
}
