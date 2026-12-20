package com.mcslop.tensuralotm.compat;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.race.api.ManasRaceInstance;
import io.github.manasmods.manascore.race.api.RaceAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;

/**
 * Tensura Nightmare and the Beyonder world.
 *  - Race affinity: a Nightmare race digests the potion of its kindred pathway faster. Demons lean to the Abyss,
 *    fairies to the Mother, giants to the Twilight Giant, the Origin Dragon to the Visionary (dragons of the mind).
 *  - Its legendary weapons are treated as sealed artifacts: each has a grade, drains spirituality and wears down the
 *    wielder's sanity while held, and Arrodes can identify them (ArrodesTensura).
 * Only ids are read, so nothing here needs Tensura Nightmare's classes; without the mod nothing matches.
 */
public final class NightmareLink {
    private NightmareLink() {}

    public static final String MOD = "trnightmare";

    /** A Nightmare weapon read as a sealed artifact: its pathway, Sequence, grade and the note Arrodes gives. */
    public record Artifact(String name, String pathway, int sequence, int grade, String note) {}

    public static final Map<String, Artifact> ARTIFACTS = Map.of(
            MOD + ":divine_axe_rhitta", new Artifact("Divine Axe Rhitta", "sun", 2, 0,
                    "an axe that drinks the noon sun; it grows heavier and hungrier as the light fades"),
            MOD + ":dragon_seal", new Artifact("Dragon Handle", "abyss", 2, 0,
                    "a demon's blade; the darkness sleeping in its hilt whispers to whoever grips it"));

    /** The pathway a Nightmare race is kin to, or null. */
    public static String affinity(ResourceLocation race) {
        if (race == null || !MOD.equals(race.getNamespace())) return null;
        String p = race.getPath();
        if (p.contains("demon") || p.equals("ten_commandments") || p.equals("hell_rizer") || p.equals("knight_black")) return "abyss";
        if (p.contains("fairy") || p.contains("tree") || p.contains("druid")) return "mother";
        if (p.contains("giant") || p.equals("one_eyed_god") || p.equals("god_of_earth") || p.equals("big_cutie")
                || p.contains("earthshaker") || p.contains("fang_of_earth")) return "twilight_giant";
        if (p.contains("dragon")) return "visionary";
        return null;
    }

    /** Words in a race or creature id that mark a being of darkness. */
    private static final java.util.List<String> UNHOLY = java.util.List.of("demon", "daemon", "devil", "vampire", "ghost", "spirit",
            "wraith", "lich", "undead", "skeleton", "zombie", "ghoul", "wight", "specter", "spectre", "shade", "revenant");

    /**
     * True if silver bites this being: undead, demons, spirits, players of a demon race, and Beyonders who have lost
     * control (corrupted, or with almost no sanity left). Used by the Silver Bullet (Iron's) and Death Knell's silver rounds.
     */
    public static boolean unholy(net.minecraft.world.entity.Entity e) {
        if (!(e instanceof net.minecraft.world.entity.LivingEntity living)) return false;
        if (living instanceof com.mcslop.tensuralotm.lostcontrol.LostControlEntity) return true;
        if (living.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)) return true;
        if (unholyId(BuiltInRegistries.ENTITY_TYPE.getKey(living.getType()))) return true;
        if (living instanceof Player p) {
            ResourceLocation race = raceOf(p);
            if (race != null && (unholyId(race) || "abyss".equals(affinity(race)))) return true;
        }
        if (BeyonderData.isBeyonder(living)) {
            if (de.jakob.lotm.beyonders.corruption.ability.CorruptionDamageBonus.isCorrupted(living)) return true;
            return living.getData(ModAttachments.SANITY_COMPONENT).getSanity() < 0.25f;   // barely human any more
        }
        return false;
    }

    /** A player born of darkness: a demon or undead race. The Sun Brooch burns them. */
    public static boolean bornOfDarkness(Player p) {
        ResourceLocation race = raceOf(p);
        if (race == null) return false;
        String path = race.getPath();
        return "abyss".equals(affinity(race)) || !path.contains("spirit") && unholyId(race);
    }

    private static boolean unholyId(ResourceLocation id) {
        String path = id.getPath();
        for (String w : UNHOLY) if (path.contains(w)) return true;
        return false;
    }

    public static ResourceLocation raceOf(Player player) {
        try {
            return RaceAPI.getRaceFrom(player).getRace().map(ManasRaceInstance::getRaceId).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** True when the player's race is kin to the pathway they walk. */
    public static boolean hasAffinity(Player player) {
        String kin = affinity(raceOf(player));
        return kin != null && BeyonderData.isBeyonder(player) && kin.equals(BeyonderData.getPathway(player));
    }

    /** Digestion through BeyonderData.digest (DigestAffinityMixin): kin races digest faster. */
    public static float scaleDigestion(Player player, float amount) {
        if (amount <= 0 || player.level().isClientSide() || !hasAffinity(player)) return amount;
        return amount * BridgeConfig.RACE_AFFINITY_DIGESTION.get().floatValue();
    }

    public static Artifact artifact(ItemStack stack) {
        if (stack.isEmpty()) return null;
        return ARTIFACTS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** Every five seconds a held Nightmare weapon takes its price. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0 || player.isCreative()) return;
        if (!BridgeConfig.NIGHTMARE_ARTIFACTS.get()) return;
        for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            Artifact artifact = artifact(stack);
            if (artifact != null) pay(player, artifact);
        }
    }

    /** Public for the game test. */
    public static void pay(ServerPlayer player, Artifact artifact) {
        ServerLevel level = player.serverLevel();
        boolean kin = BeyonderData.isBeyonder(player) && artifact.pathway().equals(BeyonderData.getPathway(player));
        int seq = BeyonderData.isBeyonder(player) ? BeyonderData.getSequence(player) : 10;
        // The further the wielder is below the artifact, the higher the price; kin pathways pay half.
        float weight = seq <= artifact.sequence() ? 0.1f : Math.max(0.25f, (seq - artifact.sequence()) / 8f) * (kin ? 0.5f : 1f);

        if (BeyonderData.isBeyonder(player)) {
            BeyonderData.reduceSpirituality(player, BeyonderData.getMaxSpirituality(player) * 0.04f * weight);
        } else {
            player.causeFoodExhaustion(6f * weight);
        }
        player.getData(ModAttachments.SANITY_COMPONENT).decreaseSanityAndSync(0.012f * weight, player);

        if ("sun".equals(artifact.pathway())) {
            if (level.isDay() && level.canSeeSky(player.blockPosition())) {
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 110, 1, true, false, true));
            } else {
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 110, 0, true, false, true));
            }
            level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.2, player.getZ(), 6, 0.3, 0.4, 0.3, 0.01);
        } else {
            if (player.getRandom().nextFloat() < 0.25f * weight + 0.05f) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, true, false, true));
                player.displayClientMessage(Component.translatable("tensuralotm.nightmare.whisper")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
                level.playSound(null, player.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 0.25f, 0.6f);
            }
            level.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.2, player.getZ(), 4, 0.3, 0.4, 0.3, 0.01);
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        Artifact artifact = artifact(event.getItemStack());
        if (artifact == null) return;
        event.getToolTip().add(Component.translatable("tensuralotm.nightmare.artifact", artifact.grade(),
                artifact.sequence(), Component.translatable("lotm.pathway." + artifact.pathway())).withStyle(ChatFormatting.GOLD));
        event.getToolTip().add(Component.translatable("tensuralotm.nightmare.artifact_price").withStyle(ChatFormatting.DARK_RED));
    }
}
