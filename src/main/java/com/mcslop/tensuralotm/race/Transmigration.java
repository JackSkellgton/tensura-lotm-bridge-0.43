package com.mcslop.tensuralotm.race;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.gamerule.ModGameRules;
import de.jakob.lotm.gui.custom.pathway_selection.PathwaySelectionMenu;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.race.api.RaceAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How a Transmigrator begins: no pathway and no castle, only a silver plate covered in symbols nobody can read. LOTM's
 * choice of a pathway, which it puts in front of every new player, waits for this race to be chosen; its characteristic and
 * formula are what they have to become a Beyonder with. The plate leads above the gray fog, whatever pathway it will be.
 */
public final class Transmigration {
    private Transmigration() {}

    private static final String DATA = "tensuralotm_transmigration", PLATE = "plate", BOUND = "bound";
    private static final String CASTLE = "sefirah_castle";
    /** Players to be asked for their pathway, and their age in ticks from when on: their race screen has to close first. */
    private static final Map<UUID, Integer> ASK = new ConcurrentHashMap<>();

    /** Kept over death, like everything under this tag. */
    private static CompoundTag data(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA);
    }

    private static void mark(Player p, String what, boolean on) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG), mine = kept.getCompound(DATA);
        mine.putBoolean(what, on);
        kept.put(DATA, mine);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    /** Has the plate led them to the castle? */
    public static boolean bound(Player p) {
        return data(p).getBoolean(BOUND);
    }

    public static boolean isTransmigrator(Player p) {
        return RaceAPI.getRaceFrom(p).getRace().map(r -> r.getRace() instanceof GrayFogRace).orElse(false);
    }

    /** Is LOTM's choice of a pathway not to be shown to them now? */
    public static boolean waits(ServerPlayer p) {
        return BridgeConfig.PATHWAY_AFTER_RACE.get() && !isTransmigrator(p);
    }

    /** They still have a pathway to choose. */
    public static boolean mayChoose(ServerPlayer p) {
        return !BeyonderData.isBeyonder(p) && !p.getData(ModAttachments.BOOK_COMPONENT).isHasReceivedNewPlayerPerks()
                && p.serverLevel().getGameRules().getBoolean(ModGameRules.SPAWN_WITH_STARTING_CHARACTERISTIC);
    }

    /** The race has just been chosen. */
    static void begin(ServerPlayer p) {
        if (!data(p).getBoolean(PLATE)) {
            mark(p, PLATE, true);
            ItemStack plate = new ItemStack(ArtifactItems.SILVER_PLATE.get());
            if (!p.getInventory().add(plate)) p.drop(plate, false);
            p.sendSystemMessage(Component.translatable("tensuralotm.race.transmigrator.awaken").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            p.sendSystemMessage(Component.translatable("tensuralotm.silver_plate.found").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        if (mayChoose(p)) ASK.put(p.getUUID(), p.tickCount + 20);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (ASK.isEmpty() || !(e.getEntity() instanceof ServerPlayer p)) return;
        Integer at = ASK.get(p.getUUID());
        if (at == null || p.tickCount < at && at - p.tickCount < 100) return;
        if (!mayChoose(p)) {
            ASK.remove(p.getUUID());
        } else if (p.isAlive() && p.containerMenu == p.inventoryMenu) {
            ASK.remove(p.getUUID());
            PathwaySelectionMenu.openWithAllPathways(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        ASK.remove(e.getEntity().getUUID());
    }

    /** The silver plate in use: the way to the castle, then the choice of a pathway if it is still open, then simply there and back. */
    public static void usePlate(ServerPlayer p) {
        String owned = SefirahHandler.getClaimedSefirot(p);
        if (CASTLE.equals(owned)) {
            if (mayChoose(p)) PathwaySelectionMenu.openWithAllPathways(p);
            else SefirahHandler.handleSefirotKey(p);
            return;
        }
        if (owned != null && !owned.isEmpty()) {
            p.displayClientMessage(Component.translatable("tensuralotm.silver_plate.other").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        boolean before = bound(p);
        mark(p, BOUND, true);
        if (!BeyonderData.playerMap.contains(p)) BeyonderData.playerMap.put(p);      // LOTM writes the castle's owner into this record
        if (!SefirahHandler.claimSefirot(p, CASTLE, true)) {
            mark(p, BOUND, before);
            p.displayClientMessage(Component.translatable("tensuralotm.silver_plate.taken").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        p.sendSystemMessage(Component.translatable("tensuralotm.race.transmigrator.castle").withStyle(ChatFormatting.DARK_PURPLE));
        if (p.connection != null) com.mcslop.tensuralotm.skill.SkillFx.grayFog(p, 0);
        SefirahHandler.teleportToOwnSefirot(p, true);                 // not its key: that takes the first ten seconds in a world for combat
    }
}
