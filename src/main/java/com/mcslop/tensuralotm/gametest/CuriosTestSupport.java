package com.mcslop.tensuralotm.gametest;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;

/** Game test steps that touch Curios classes; only called when that mod is loaded. */
final class CuriosTestSupport {
    private CuriosTestSupport() {}

    /** Puts the stack in the Sealed Mirror slot: "ok", or what is wrong with the slot. */
    static String wear(ServerPlayer p, ItemStack stack) {
        var inventory = CuriosApi.getCuriosInventory(p).orElse(null);
        if (inventory == null) return "no curios inventory";
        var slot = inventory.getStacksHandler("sealed_mirror").orElse(null);
        if (slot == null || slot.getSlots() != 1) return "no sealed_mirror slot among " + inventory.getCurios().keySet();
        if (!CuriosApi.getItemStackSlots(stack, p).containsKey("sealed_mirror")) return "she does not fit the slot";
        inventory.setEquippedCurio("sealed_mirror", 0, stack);
        return "ok";
    }
}
