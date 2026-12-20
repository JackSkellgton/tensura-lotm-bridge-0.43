package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.compat.CuriosLink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Arrodes floating at her holder's shoulder (client/ArrodesRender draws her). She floats
 *  - while worn in her Curios slot, unless told to rest there;
 *  - while anywhere in the inventory, once told to follow (so it works without Curios too);
 * and never while she is in a hand. The wish is kept on the mirror itself. Afloat she hears questions as if she were held:
 * from her screen, or a chat line that begins with her name.
 */
public final class ArrodesCompanion {
    private ArrodesCompanion() {}

    private static final String REST = "Resting", FOLLOW = "Following";
    private static final boolean CURIOS = ModList.get().isLoaded("curios");
    /** Server side: what the clients were last told. */
    private static final Map<UUID, Integer> SHOWN = new ConcurrentHashMap<>();

    private static boolean flag(ItemStack stack, String key) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean(key);
    }

    private static void flag(ItemStack stack, String key, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            if (on) t.putBoolean(key, true);
            else t.remove(key);
        });
    }

    private static ItemStack worn(ServerPlayer sp) {
        return CURIOS ? CuriosLink.find(sp, ArtifactItems.ARRODES.get()) : ItemStack.EMPTY;
    }

    /** The mirror that floats beside this player now, or an empty stack. */
    public static ItemStack floating(ServerPlayer sp) {
        if (ArrodesItem.inHand(sp) || sp.isSpectator() || !sp.isAlive()) return ItemStack.EMPTY;
        ItemStack worn = worn(sp);
        if (!worn.isEmpty() && !flag(worn, REST)) return worn;
        for (ItemStack s : sp.getInventory().items) {
            if (s.getItem() instanceof ArrodesItem && flag(s, FOLLOW)) return s;
        }
        return ItemStack.EMPTY;
    }

    /** The Mystical Item cycle keys, and the button on her screen: follow, or rest. */
    public static void toggle(ServerPlayer sp) {
        ItemStack worn = worn(sp);
        ItemStack mirror = ItemStack.EMPTY;
        String key = FOLLOW;
        boolean follows;
        if (ArrodesItem.inHand(sp)) {
            mirror = sp.getMainHandItem().getItem() instanceof ArrodesItem ? sp.getMainHandItem() : sp.getOffhandItem();
        } else if (!worn.isEmpty()) {
            mirror = worn;
            key = REST;
        } else {
            for (ItemStack s : sp.getInventory().items) {
                if (s.getItem() instanceof ArrodesItem && (mirror.isEmpty() || flag(s, FOLLOW))) mirror = s;
            }
        }
        if (mirror.isEmpty()) return;
        if (key.equals(REST)) {
            follows = flag(mirror, REST);
            flag(mirror, REST, !follows);
        } else {
            follows = !flag(mirror, FOLLOW);
            flag(mirror, FOLLOW, follows);
        }
        boolean held = ArrodesItem.inHand(sp);
        sp.displayClientMessage(Component.translatable("tensuralotm.arrodes." + (follows ? held ? "will_follow" : "follows" : "rests"),
                Component.keybind(net.neoforged.fml.ModList.get().isLoaded("lotmmi") ? "key.lotmmi.item_introspect" : "key.tensuralotm.introspect"))
                .withStyle(ChatFormatting.AQUA), true);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, follows ? 1.4f : 0.9f);
        update(sp);
    }

    /** She says something: her ring flares for whoever sees her. */
    static void speaks(ServerPlayer sp) {
        if (SHOWN.getOrDefault(sp.getUUID(), ArtifactNet.AWAY) == ArtifactNet.AWAY) return;
        ArtifactNet.look(sp, ArtifactNet.SPEAKS);
    }

    static void update(ServerPlayer sp) {
        int state = floating(sp).isEmpty() ? ArtifactNet.AWAY : ArrodesItem.listening(sp) ? ArtifactNet.LISTENING : ArtifactNet.IDLE;
        Integer old = state == ArtifactNet.AWAY ? SHOWN.remove(sp.getUUID()) : SHOWN.put(sp.getUUID(), state);
        if ((old == null ? ArtifactNet.AWAY : old) != state) {
            ArtifactNet.look(sp, state);
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer sp && sp.tickCount % 10 == 0) update(sp);
    }

    @SubscribeEvent
    public static void onTracked(PlayerEvent.StartTracking e) {
        if (!(e.getTarget() instanceof ServerPlayer seen) || !(e.getEntity() instanceof ServerPlayer viewer)) return;
        // also when she is gone: the viewer may remember her from before they lost sight of her holder
        int state = SHOWN.getOrDefault(seen.getUUID(), ArtifactNet.AWAY);
        if (viewer.connection.hasChannel(ArtifactNet.Look.TYPE)) PacketDistributor.sendToPlayer(viewer, new ArtifactNet.Look(seen.getId(), state));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        SHOWN.remove(e.getEntity().getUUID());
    }
}
