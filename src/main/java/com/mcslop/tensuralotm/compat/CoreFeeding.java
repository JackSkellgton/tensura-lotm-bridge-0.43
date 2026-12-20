package com.mcslop.tensuralotm.compat;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.beyonders.artifacts.ArtifactDurability;
import de.jakob.lotm.beyonders.artifacts.ArtifactInfluenceHandler;
import de.jakob.lotm.data.ModDataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Sealed artifacts feed on Tensura's magic: sneak-use a held artifact with a magic crystal or monster core in the off
 * hand and the off-hand item is consumed.
 *  - A LOTM sealed artifact is mended (its durability restored).
 *  - LOTM Mystical Item's Creeping Hunger eats the core as a meal; the Sea God Scepter drinks a water element core,
 *    which readies all its followers' blessings and attacks and gives its bearer the sea's favour (CoreFeedingLotmmi).
 */
public final class CoreFeeding {
    private CoreFeeding() {}

    /** How much magic an item holds, 0 if it is not food for artifacts. */
    public static int value(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("tensura")) return 0;
        return switch (id.getPath()) {
            case "low_quality_magic_crystal" -> 1;
            case "medium_quality_magic_crystal" -> 3;
            case "high_quality_magic_crystal" -> 8;
            case "slime_core" -> 2;
            case "daemon_core" -> 6;
            case "warp_core", "element_core_earth", "element_core_fire", "element_core_space", "element_core_water",
                 "element_core_wind" -> 4;
            default -> 0;
        };
    }

    public static boolean isWaterCore(ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("tensura:element_core_water");
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!player.isShiftKeyDown() || !BridgeConfig.CORES_FEED_ARTIFACTS.get()) return;
        ItemStack food = player.getOffhandItem();
        int value = value(food);
        if (value <= 0) return;

        Component fed = feed(player, player.getMainHandItem(), food, value);
        if (fed == null) return;
        if (!player.isCreative()) food.shrink(1);
        player.displayClientMessage(fed, true);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 0.6f);
        level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 30, 0.4, 0.5, 0.4, 0.6);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Feeds the held artifact; the message to show, or null if it does not eat this. Public for the game test. */
    public static Component feed(ServerPlayer player, ItemStack held, ItemStack food, int value) {
        if (ArtifactInfluenceHandler.isArtifact(held)) {
            int max = ArtifactDurability.max(held);
            int now = ArtifactDurability.get(held);
            if (now >= max) return null;
            int mended = Math.min(max, now + value * 25);
            held.set(ModDataComponents.SEALED_ARTIFACT_DURABILITY, mended);
            return Component.translatable("tensuralotm.feed.mended", held.getHoverName(), mended, max).withColor(0xC9A0FF);
        }
        if (ModList.get().isLoaded("lotmmi")) return CoreFeedingLotmmi.feed(player, held, food, value);
        return null;
    }
}
