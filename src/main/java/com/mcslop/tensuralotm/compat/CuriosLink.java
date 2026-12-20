package com.mcslop.tensuralotm.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/**
 * Curios, when installed (only touch this class then). Arrodes' slot itself is data: data/tensuralotm/curios/slots and
 * entities, and the item tag curios:sealed_mirror.
 */
public final class CuriosLink {
    private CuriosLink() {}

    /** The worn stack of this item (the live one, not a copy), or an empty stack. */
    public static ItemStack find(LivingEntity wearer, Item item) {
        return CuriosApi.getCuriosInventory(wearer).flatMap(c -> c.findFirstCurio(item)).map(SlotResult::stack).orElse(ItemStack.EMPTY);
    }
}
