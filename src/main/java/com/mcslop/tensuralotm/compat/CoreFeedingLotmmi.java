package com.mcslop.tensuralotm.compat;

import com.Maul.lotmmi.data.ModDataComponents;
import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import com.Maul.lotmmi.item.custom.ScepterFollowerUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/** The LOTM Mystical Item half of CoreFeeding; loaded only when that mod is installed. */
final class CoreFeedingLotmmi {
    private CoreFeedingLotmmi() {}

    static Component feed(ServerPlayer player, ItemStack held, ItemStack food, int value) {
        String id = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        long now = player.level().getGameTime();
        switch (id) {
            case "lotmmi:creeping_hunger", "lotmmi:awakened_creeping_hunger" -> {
                Long lastFed = held.get(ModDataComponents.LAST_FED_TICK.get());
                if (lastFed == null || lastFed >= now) return null; // not hungry
                // A daemon core or a high quality crystal is a full meal; lesser ones put off the hunger a while.
                long fedTo = value >= 6 ? now : Math.min(now, lastFed + value * (CreepingHungerItem.FEED_INTERVAL_TICKS / 8));
                held.set(ModDataComponents.LAST_FED_TICK.get(), fedTo);
                return Component.translatable("tensuralotm.feed.hunger", held.getHoverName()).withColor(0xB05050);
            }
            case "lotmmi:sea_god_scepter" -> {
                if (!CoreFeeding.isWaterCore(food)) return null;
                for (ScepterFollowerUtil.Follower f : ScepterFollowerUtil.getFollowers(held)) {
                    ScepterFollowerUtil.updateFollower(held, f.withCooldowns(0L, 0L));
                }
                player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 20 * 120, 0));
                player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 20 * 120, 0));
                return Component.translatable("tensuralotm.feed.scepter").withColor(0x3FA9F5);
            }
            default -> {
                return null;
            }
        }
    }
}
