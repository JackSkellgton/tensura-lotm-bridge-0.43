package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.AbilityCast;
import com.mcslop.tensuralotm.skill.BridgeSkills;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.SanityComponent;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.beyonders.abilities.paragon.handler.KnowledgeModifications;
import de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.TensuraSkill;
import io.github.manasmods.tensura.registry.sound.TensuraSoundEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Predator, Gluttony and Gourmet eat a Beyonder characteristic: hold it in the main hand and use Predation. The skill analyses it
 * as it would any being it ate, and one ability of that pathway and Sequence stays behind as a Tensura skill.
 * <p>
 * It is cast at the characteristic's Sequence. A Beyonder pays for it in spirituality, anyone else in magicules. No potion was
 * drunk, so it digests nothing and gives no Sequence, but whoever it belonged to is still in there: eating costs sanity, more for a
 * lower Sequence number, much more for one beyond the eater's own rank, and more for every power already devoured. If it would take
 * all the sanity there is left, the first use only warns. A corrupted characteristic passes its corruption on.
 */
public final class DevouredPowers {
    private DevouredPowers() {}

    /** On the skill instance: the characteristic's Sequence + 1. */
    public static final String TAG = "tensuralotm_devoured";
    private static final String PATHWAY = "tensuralotm_devoured_pathway";
    private static final int COLOR = 0x5b8fb9;
    private static final long WARNING_TICKS = 200;
    private static final Map<UUID, Long> WARNED = new ConcurrentHashMap<>();

    /** Makes this skill work as a devoured one does, at that strength. */
    static void stamp(ManasSkillInstance skill, String pathway, int sequence) {
        CompoundTag tag = skill.getOrCreateTag();
        tag.putBoolean("NoMagiculeCost", true);
        tag.putInt(TAG, sequence + 1);
        tag.putString(PATHWAY, pathway);
    }

    public static boolean isDevoured(ManasSkillInstance instance) {
        return instance != null && instance.getTag() != null && instance.getTag().getInt(TAG) > 0;
    }

    public static List<ManasSkillInstance> devoured(LivingEntity e) {
        var storage = SkillAPI.getSkillsFrom(e);
        if (storage == null) return List.of();
        return storage.getLearnedSkills().stream().filter(DevouredPowers::isDevoured).toList();
    }

    /** Presses of a devoured ability its eater does not have by nature. */
    public static boolean cast(ServerPlayer player, ManasSkillInstance instance, Ability ability, int sub) {
        CompoundTag tag = instance.getTag();
        String id = ability.getId();
        return AbilityCast.cast(player, ability, tag.getString(PATHWAY), tag.getInt(TAG) - 1, sub,
                p -> devoured(p).stream().anyMatch(i -> i.getSkill() instanceof LotmAbilitySkill s && s.getAbilityId().equals(id)));
    }

    // ---- eating ---------------------------------------------------------------------------------------------------------
    /** SkillCastLink: true if this press ate the characteristic in the hand (or warned), so the skill itself does not go off. */
    public static boolean onPress(ServerPlayer player, ManasSkillInstance instance, int mode) {
        if (!BridgeConfig.DEVOUR_CHARACTERISTICS.get() || player.isShiftKeyDown()) return false;
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof BeyonderCharacteristicItem) || !isPredation(instance, mode)) return false;
        if (instance.getMastery() < 0 || instance.onCoolDown(mode) || !instance.canActivateSkill(player, mode)) return false;
        LotmAbilitySkill learned = eat(player, held);
        if (learned != null) {
            instance.addMasteryPoint(player);
            instance.setCoolDown(5, mode);
            instance.markDirty();
            StolenSkills.slot(player, learned, "tensuralotm.devour");      // last: its message goes where the mastery's does
        }
        return true;
    }

    private static boolean isPredation(ManasSkillInstance instance, int mode) {
        return instance.getSkill() instanceof TensuraSkill skill && instance.getSkillId().getNamespace().equals("tensura")
                && mode >= 0 && mode < instance.getModes() && "predator.predation".equals(skill.getModeId(instance, mode));
    }

    /** Sanity a characteristic of this Sequence would take from this eater (1 is all of it). */
    public static float price(ServerPlayer player, int sequence) {
        int rank = PowerLadder.equivalentSequence(player);
        double loss = 0.08 + 0.03 * (9 - sequence) + 0.15 * Math.max(0, rank - sequence) + 0.04 * devoured(player).stream().filter(i -> !i.isTemporarySkill()).count();
        return (float) Math.min(1, loss * BridgeConfig.DEVOUR_SANITY.get());
    }

    /** What could still be learned from this characteristic, the abilities of its own Sequence first. */
    public static List<LotmAbilitySkill> lessons(ServerPlayer player, String pathway, int sequence) {
        var storage = SkillAPI.getSkillsFrom(player);
        List<Ability> abilities = new ArrayList<>(LOTMCraft.abilityHandler.getByPathwayAndSequence(pathway, sequence));
        abilities.sort(Comparator.comparing(Ability::getId));
        List<LotmAbilitySkill> own = new ArrayList<>(), weaker = new ArrayList<>();
        for (Ability a : abilities) {
            // what LOTM never lets out of its owner, what runs on spirituality alone, and what is held to cast stay out
            if (!a.canBeCopied || a.cannotBeStolen || !a.canBeUsedInArtifact || a instanceof ToggleAbility || a.hasHold()) continue;
            if (KnowledgeModifications.abilityBlocked(a.getId()) || AbilityCast.forms(player, a) == 0) continue;
            LotmAbilitySkill skill = BridgeSkills.forAbility(a.getId());
            if (skill == null || storage.getSkill(skill).isPresent()) continue;
            (a.getRequirements().get(pathway) == sequence ? own : weaker).add(skill);
        }
        return own.isEmpty() ? weaker : own;
    }

    /** Eats one characteristic of this stack. Returns what was learned, or null (and says why) if it did not happen. */
    public static LotmAbilitySkill eat(ServerPlayer player, ItemStack stack) {
        BeyonderCharacteristicItem characteristic = (BeyonderCharacteristicItem) stack.getItem();
        String pathway = characteristic.getPathway();
        int sequence = characteristic.getSequence();
        List<LotmAbilitySkill> lessons = lessons(player, pathway, sequence);
        if (lessons.isEmpty()) {
            say(player, Component.translatable("tensuralotm.devour.nothing"));
            return null;
        }
        SanityComponent sanity = player.getData(ModAttachments.SANITY_COMPONENT);
        float price = player.hasInfiniteMaterials() ? 0 : price(player, sequence);
        long now = player.level().getGameTime();
        if (price >= sanity.getSanity() && now - WARNED.getOrDefault(player.getUUID(), -WARNING_TICKS - 1) > WARNING_TICKS) {
            WARNED.put(player.getUUID(), now);
            say(player, Component.translatable("tensuralotm.devour.warning").withColor(0xb03030));
            return null;
        }
        WARNED.remove(player.getUUID());

        LotmAbilitySkill skill = lessons.get(player.getRandom().nextInt(lessons.size()));
        ManasSkillInstance learned = skill.createDefaultInstance();
        stamp(learned, pathway, sequence);
        if (!SkillAPI.getSkillsFrom(player).learnSkill(learned, null)) return null;

        CorruptedCharacteristics.absorb(player, stack);
        Component name = stack.getHoverName().copy();
        stack.shrink(1);
        player.swing(InteractionHand.MAIN_HAND, true);
        com.mcslop.tensuralotm.skill.SkillFx.devour(player, pathway);
        player.serverLevel().sendParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 1.1, player.getZ(), 25, 0.35, 0.5, 0.35, 0.03);
        player.level().playSound(null, player.blockPosition(), TensuraSoundEvents.EATER.get(), SoundSource.PLAYERS, 1f, 0.8f);
        player.sendSystemMessage(Component.translatable("tensuralotm.devour.eaten", name, skill.getColoredName()).withColor(COLOR));
        if (price > 0) sanity.increaseSanityAndSyncIgnoreSequence(-price, player);
        return skill;
    }

    private static void say(ServerPlayer player, Component text) {
        AbilityUtil.sendActionBar(player, text);
    }
}
