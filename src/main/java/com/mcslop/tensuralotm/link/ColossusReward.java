package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.club.ClubJobs;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.beyonders.potions.PotionRecipeItem;
import de.jakob.lotm.beyonders.potions.PotionRecipeItemHandler;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The first victory over the Elemental Colossus, the labyrinth's guardian, also pays a Beyonder: the formula of their next
 * potion, or its main ingredient if they carry the formula already. Past colossusBestSequence it only gives the lesser
 * ingredients. Whoever walks no pathway finds a Sequence 9 formula. Rarely a sealed artifact lies beside it.
 */
public final class ColossusReward {
    private ColossusReward() {}

    /** On the player, kept through death: they have had theirs. Tensura's own mark is taken back when they fight it again. */
    private static final String REWARDED = "tensuralotm_colossus_rewarded";

    private static final ResourceLocation COLOSSUS = ResourceLocation.parse("tensura:elemental_colossus");

    private static final List<Supplier<? extends Item>> ARTIFACTS = List.of(ArtifactItems.SUN_BROOCH, ArtifactItems.POISON_BOTTLE,
            ArtifactItems.SUN_EMBLEM, ArtifactItems.BLOOD_VESSEL, ArtifactItems.SELENA_ASHES);

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity colossus = e.getEntity();
        if (colossus.level().isClientSide() || !COLOSSUS.equals(BuiltInRegistries.ENTITY_TYPE.getKey(colossus.getType()))
                || colossus instanceof TamableAnimal t && t.isTame()) return;
        LivingEntity by = e.getSource().getEntity() instanceof LivingEntity l && l != colossus ? l : colossus.getLastHurtByMob();
        if (by == null) return;
        if (!(by instanceof ServerPlayer)) by = SubordinateHelper.getSubordinateOwner(by);      // a follower's victory is its master's
        if (!(by instanceof ServerPlayer winner)) return;
        // Tensura marks the winner in its own handler of this death
        Followers.later(winner.server, () -> {
            if (TensuraStorages.getSpiritFrom(winner).isColossusWon()) reward(winner, winner.getRandom());
        });
    }

    /** @return what they were given; empty if they have had it before */
    public static List<ItemStack> reward(ServerPlayer p, RandomSource random) {
        CompoundTag data = p.getPersistentData(), kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!BridgeConfig.COLOSSUS_REWARD.get() || kept.getBoolean(REWARDED)) return List.of();
        List<ItemStack> out = find(p, random, BridgeConfig.COLOSSUS_BEST_SEQUENCE.get(), BridgeConfig.COLOSSUS_ARTIFACT_CHANCE.get());
        if (out.isEmpty()) return out;
        kept.putBoolean(REWARDED, true);
        data.put(Player.PERSISTED_NBT_TAG, kept);
        p.sendSystemMessage(Component.translatable("tensuralotm.colossus.reward").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        give(p, out);
        return out;
    }

    public static void give(ServerPlayer p, List<ItemStack> what) {
        for (ItemStack s : what) {
            p.sendSystemMessage(Component.literal("  ").append(s.getDisplayName()).append(s.getCount() > 1 ? " x" + s.getCount() : ""));
            ItemStack give = s.copy();
            if (!p.getInventory().add(give)) p.drop(give, false);
        }
    }

    public static ItemStack artifact(RandomSource random) {
        return new ItemStack(ARTIFACTS.get(random.nextInt(ARTIFACTS.size())).get());
    }

    /** What helps them on: {@code best} is the highest Sequence it gives a formula or main ingredient for. */
    public static List<ItemStack> find(ServerPlayer p, RandomSource random, int best, double artifactChance) {
        boolean beyonder = BeyonderData.isBeyonder(p);
        List<String> all = BeyonderData.implementedPathways;
        String pathway = beyonder ? BeyonderData.getPathway(p) : all.get(random.nextInt(all.size()));
        int next = beyonder ? BeyonderData.getSequence(p) - 1 : 9;
        List<ItemStack> out = new ArrayList<>();
        PotionRecipe recipe = next < 0 ? null : ClubJobs.recipe(pathway, next);
        if (recipe != null) {
            PotionRecipeItem formula = PotionRecipeItemHandler.selectRecipeOfPathwayAndSequence(pathway, next);
            if (next < best) {
                for (ItemStack s : recipe.supplementaryIngredients()) if (!s.isEmpty()) out.add(s.copy());
            } else if (formula != null && !p.getInventory().contains(s -> s.is(formula))) {
                out.add(new ItemStack(formula));
            } else {
                out.add(recipe.mainIngredient().copy());
            }
        }
        // A god has no next potion: for them it is always an artifact
        if (out.isEmpty() || random.nextDouble() < artifactChance) out.add(artifact(random));
        return out;
    }
}
