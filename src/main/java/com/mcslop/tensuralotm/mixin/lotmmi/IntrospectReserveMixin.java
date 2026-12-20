package com.mcslop.tensuralotm.mixin.lotmmi;

import com.Maul.lotmmi.gui.ItemIntrospectMenu;
import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import com.mcslop.tensuralotm.compat.ReserveSoulPacket;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Creeping Hunger's introspect screen gets a "Store in Reserve" button (under Feed Now) for the selected soul, and
 * right-clicking a soul stores it directly: no more /creepinghunger reserve command.
 */
@Mixin(targets = "com.Maul.lotmmi.gui.ItemIntrospectScreen", remap = false)
public abstract class IntrospectReserveMixin extends AbstractContainerScreen<ItemIntrospectMenu> {
    @Shadow private InteractionHand hand;
    @Shadow private List<CreepingHungerItem.SoulSlot> souls;
    @Shadow private CreepingHungerItem.SoulSlot foodSoul;
    @Shadow private int activeSoul;
    @Shadow private int reserveSlotY;
    @Shadow private int[] soulSlotX;
    @Shadow private int soulSlotY;

    private IntrospectReserveMixin(ItemIntrospectMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private void tensuralotm$store(int slot) {
        if (slot < 0 || slot >= souls.size() || foodSoul != null) return;
        PacketDistributor.sendToServer(new ReserveSoulPacket(hand == InteractionHand.MAIN_HAND, slot));
    }

    @Inject(method = "refreshLayout", at = @At("TAIL"), require = 0)
    private void tensuralotm$reserveButton(CallbackInfo ci) {
        int selected = Math.min(Math.max(0, activeSoul), Math.max(0, souls.size() - 1));
        Button store = Button.builder(Component.translatable("tensuralotm.creeping_hunger.store"), b -> tensuralotm$store(selected))
                .bounds(this.leftPos + 28, reserveSlotY + 30 + 28, 70, 12)
                .build();
        store.active = foodSoul == null && !souls.isEmpty();
        store.setTooltip(Tooltip.create(foodSoul != null
                ? Component.translatable("tensuralotm.creeping_hunger.store.full")
                : souls.isEmpty() ? Component.translatable("tensuralotm.creeping_hunger.store.empty")
                : Component.translatable("tensuralotm.creeping_hunger.store.tooltip", souls.get(selected).ownerName())));
        this.addRenderableWidget(store);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void tensuralotm$rightClickStores(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != 1 || soulSlotX == null) return;
        for (int i = 0; i < souls.size() && i < soulSlotX.length; i++) {
            if (mouseX >= soulSlotX[i] && mouseX < soulSlotX[i] + 26 && mouseY >= soulSlotY && mouseY < soulSlotY + 26) {
                tensuralotm$store(i);
                cir.setReturnValue(true);
                return;
            }
        }
    }
}
