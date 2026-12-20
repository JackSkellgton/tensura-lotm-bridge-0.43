package com.mcslop.tensuralotm.compat.irons;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Klein's revolver: a built-in resource pack, always on and above Iron's own assets, that replaces the model and texture
 * of Iron's Arms 'n Artifice's blackpowder revolver with a black Victorian top-break revolver (blender/klein_revolver.py).
 * It keeps Iron's bones, so its reload, fire and break-open animations play as before. Added only with that mod.
 */
public final class KleinRevolverPack {
    private KleinRevolverPack() {}

    public static void onAddPacks(AddPackFindersEvent event) {
        event.addPackFinders(TensuraLotm.id("resourcepacks/klein_revolver"), PackType.CLIENT_RESOURCES,
                Component.literal("Klein's Revolver"), PackSource.BUILT_IN, true, Pack.Position.TOP);
        // Death Knell is one of Iron's guns here, so its item model hands it to that mod's renderer (blender/death_knell_gun.py)
        event.addPackFinders(TensuraLotm.id("resourcepacks/death_knell_gun"), PackType.CLIENT_RESOURCES,
                Component.literal("Death Knell"), PackSource.BUILT_IN, true, Pack.Position.TOP);
    }
}
