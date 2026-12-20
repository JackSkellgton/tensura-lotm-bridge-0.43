package com.mcslop.tensuralotm.race;

import com.mcslop.tensuralotm.TensuraLotm;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.race.api.ManasRace;
import io.github.manasmods.manascore.race.impl.RaceRegistry;

/** The Gray Fog race line (see GrayFogRace), registered in ManasCore's race registry like Tensura's own races. */
public final class GrayFogRaces {
    private GrayFogRaces() {}

    public static final RegistrySupplier<ManasRace> TRANSMIGRATOR =
            RaceRegistry.RACES.register(TensuraLotm.id("transmigrator"), () -> new GrayFogRace(GrayFogRace.Tier.TRANSMIGRATOR));
    public static final RegistrySupplier<ManasRace> GRAY_FOG_LORD =
            RaceRegistry.RACES.register(TensuraLotm.id("gray_fog_lord"), () -> new GrayFogRace(GrayFogRace.Tier.GRAY_FOG_LORD));
    public static final RegistrySupplier<ManasRace> LORD_OF_MYSTERIES =
            RaceRegistry.RACES.register(TensuraLotm.id("lord_of_mysteries"), () -> new GrayFogRace(GrayFogRace.Tier.LORD_OF_MYSTERIES));

    /** Loads the class, so the races are registered before the registry closes. */
    public static void init() {}
}
