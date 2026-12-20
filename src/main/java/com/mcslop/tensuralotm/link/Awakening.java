package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.events.custom.StartAdvanceSequencePathwayEvent;
import de.jakob.lotm.util.BeyonderData;
import dev.architectury.event.EventResult;
import io.github.manasmods.tensura.event.TensuraEntityEvents;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * Awakening as a True Demon Lord or True Hero is an advancement ritual on the pathway too: the potion in the Beyonder's
 * body is digested to the last drop, the mind made whole, the spirituality filled, and the world's acknowledgement - a
 * mandate - makes the next advancement certain (a potion that cannot work at all still cannot). The Beyonders they have
 * named advance with them.
 */
public final class Awakening {
    private Awakening() {}

    private static final String MANDATE = "tensuralotm_mandate";

    public static void register() {
        TensuraEntityEvents.AWAKENING_EVENT.register((entity, hero) -> {
            if (entity instanceof ServerPlayer sp && BridgeConfig.AWAKENING_IS_RITUAL.get()) {
                boolean wasHero = awakened(sp, true), wasDemonLord = awakened(sp, false);
                Followers.later(sp.server, () -> {                       // the event comes before Tensura applies it
                    if (!wasHero && awakened(sp, true)) bless(sp, true);
                    else if (!wasDemonLord && awakened(sp, false)) bless(sp, false);
                });
            }
            return EventResult.pass();
        });
        TensuraEntityEvents.ENTER_HARVEST_FESTIVAL_EVENT.register((entity, time, souls) -> {
            if (entity instanceof ServerPlayer sp && BridgeConfig.AWAKENING_IS_RITUAL.get() && BeyonderData.isBeyonder(sp)) {
                sp.sendSystemMessage(Component.translatable("tensuralotm.awakening.festival").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
            return EventResult.pass();
        });
    }

    private static boolean awakened(ServerPlayer sp, boolean hero) {
        var existence = TensuraStorages.getExistenceFrom(sp);
        return hero ? existence.isTrueHero() : existence.isTrueDemonLord();
    }

    /** The part of a player's data that survives death. */
    private static CompoundTag kept(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static int mandates(Player p) {
        return kept(p).getInt(MANDATE);
    }

    private static void bless(ServerPlayer sp, boolean hero) {
        kept(sp).putInt(MANDATE, mandates(sp) + 1);
        boolean beyonder = BeyonderData.isBeyonder(sp);
        com.mcslop.tensuralotm.skill.SkillFx.awakening(sp, hero);
        if (beyonder) {
            BeyonderData.digest(sp, 1f, false);
            sp.getData(ModAttachments.SANITY_COMPONENT).setSanityAndSync(1f, sp);
            BeyonderData.setSpirituality(sp, BeyonderData.getMaxSpirituality(sp));
            Followers.growAll(sp);
        }
        sp.sendSystemMessage(Component.translatable("tensuralotm.awakening." + (hero ? "hero" : "demon_lord") + (beyonder ? "" : ".mortal"))
                .withStyle(ChatFormatting.GOLD));
    }

    /** The mandate is spent on an advancement that could have failed. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAdvance(StartAdvanceSequencePathwayEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || e.isCanceled()) return;
        double chance = e.getFailureChance();
        int left = mandates(sp);
        if (left <= 0 || chance <= 0 || chance >= 1) return;
        kept(sp).putInt(MANDATE, left - 1);
        e.setFailureChance(0.0);
        sp.sendSystemMessage(Component.translatable("tensuralotm.awakening.spent").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
    }
}
