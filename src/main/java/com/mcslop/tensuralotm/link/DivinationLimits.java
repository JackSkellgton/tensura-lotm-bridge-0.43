package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.link.CastleDivination.Subject;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.beyonders.artifacts.SealedArtifactData;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * Above the gray fog nothing interferes, but a weak diviner still cannot see everything: in the novel Klein often got
 * nothing but haze there, because he knew too little or because what he asked about stood too high. So every question has a
 * Sequence from which its answer is certain. Below it the fog may show it, show it only vaguely, or show nothing. The same
 * question keeps its answer for the day, so asking again does not help; knowing more does (an ingredient of the potion one
 * asks about, say), and so does advancing.
 */
public final class DivinationLimits {
    private DivinationLimits() {}

    public enum Sight { CLEAR, VAGUE, HAZE }

    /** How surely someone of this Sequence (10: no Beyonder) sees what is certain only from {@code needed} on. */
    public static double certainty(int sequence, int needed) {
        return switch (Math.max(0, sequence - needed)) {
            case 0 -> 1;
            case 1 -> 0.6;
            case 2 -> 0.3;
            case 3 -> 0.1;
            default -> 0;
        };
    }

    public static Sight sight(ServerPlayer sp, Subject subject, ServerLevel world, String key) {
        if (!BridgeConfig.CASTLE_DIVINATION_LIMITS.get() || sp.isCreative()) return Sight.CLEAR;
        int mine = BeyonderData.isBeyonder(sp) ? BeyonderData.getSequence(sp) : 10, needed = needed(sp, subject, world, key);
        double sure = certainty(mine, needed);
        if (sure >= 1) return Sight.CLEAR;
        long day = sp.server.overworld().getDayTime() / 24000;
        double roll = RandomSource.create(Objects.hash(sp.getUUID(), subject, key, mine, needed, day) * 2862933555777941757L).nextDouble();
        return roll < sure ? Sight.CLEAR : mine - needed <= 4 && roll < sure + 0.35 ? Sight.VAGUE : Sight.HAZE;
    }

    /** The Sequence from which the answer is certain, 9 for what anyone can be shown. */
    public static int needed(ServerPlayer sp, Subject subject, ServerLevel world, String key) {
        int needed = switch (subject) {
            case PLACES -> place(key);
            case VEINS -> vein(key);
            case BEINGS -> {
                LivingEntity sought = CastleDivination.nearest(sp, world, key);
                yield sought == null ? 9 : PowerLadder.equivalentSequence(sought) + 2;
            }
            case PEOPLE -> person(sp, key);
            case POWERS -> power(sp, key);
            case POTIONS -> potion(sp, key);
            case OBJECT -> object(key.equals("off") ? sp.getOffhandItem() : sp.getMainHandItem());
            case LANDS, FATE -> 9;
        };
        return Math.max(0, Math.min(9, needed));
    }

    private static int place(String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null || key.contains("village")) return 9;
        if (id.getNamespace().equals("lotmcraft")) return 6;
        for (String rare : new String[]{"ancient_city", "stronghold", "end_city", "mansion", "trial", "monument"}) if (id.getPath().contains(rare)) return 7;
        return id.getNamespace().equals("minecraft") ? 9 : 8;
    }

    private static int vein(String key) {
        for (String rare : new String[]{"diamond", "emerald", "ancient_debris"}) if (key.contains(rare)) return 7;
        return key.startsWith("minecraft:") ? 9 : 8;
    }

    /** One's own followers are never out of sight. Who stands far above the diviner is. */
    private static int person(ServerPlayer sp, String key) {
        if (!key.startsWith("player:")) return 9;
        try {
            ServerPlayer target = sp.server.getPlayerList().getPlayer(java.util.UUID.fromString(key.substring(7)));
            return target == null || !BeyonderData.isBeyonder(target) ? 9 : BeyonderData.getSequence(target) + 2;
        } catch (IllegalArgumentException ex) {
            return 9;
        }
    }

    /** Things of true gods; what one holds oneself is no riddle. */
    private static int power(ServerPlayer sp, String key) {
        String what = key.substring(key.indexOf(':') + 1);
        if (key.startsWith("sefirah:")) return what.equals(de.jakob.lotm.beyonders.sefirah.SefirahHandler.getClaimedSefirot(sp)) ? 9 : 3;
        return UniquenessSkill.holds(sp, what) ? 9 : 4;
    }

    /** One's own pathway is nearer than the others, and a formula is easier to see with part of it at hand. */
    private static int potion(ServerPlayer sp, String key) {
        PotionRecipe recipe = CastleDivination.recipe(sp, key);
        if (recipe == null) return 9;
        boolean own = BeyonderData.isBeyonder(sp) && BeyonderData.getPathway(sp).equals(recipe.potion().getPathway());
        boolean part = sp.getInventory().hasAnyMatching(s -> !s.isEmpty() && (s.is(recipe.mainIngredient().getItem())
                || recipe.supplementaryIngredients().stream().anyMatch(i -> !i.isEmpty() && s.is(i.getItem()))));
        return recipe.potion().getSequence() + 1 + (own ? 1 : 0) + (part ? 1 : 0);
    }

    private static int object(ItemStack stack) {
        SealedArtifactData artifact = stack.get(ModDataComponents.SEALED_ARTIFACT_DATA);
        if (artifact != null) return artifact.sequence() + 3;
        if (stack.getItem() instanceof BeyonderCharacteristicItem c) return c.getSequence() + 3;
        NightmareLink.Artifact weapon = NightmareLink.artifact(stack);
        return weapon != null ? weapon.sequence() + 3 : 9;
    }
}
