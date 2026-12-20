package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.BridgeSkills;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.manascore.skill.impl.SkillStorage;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ability.AbilitySlot;
import io.github.manasmods.tensura.storage.ability.IAbility;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Map;

/**
 * Per-player server logic, run on a slow tick:
 *  - keeps the player's Tensura skill list in step with the LOTM abilities they actually have
 *  - drops new abilities into empty Tensura slots
 *  - links progression: lower Sequence = more magicules/aura and Tensura skill rewards; EP feeds spirituality
 */
public final class PlayerLink {
    private static final ResourceLocation MAGICULE_BONUS = TensuraLotm.id("sequence_magicule_bonus");
    private static final ResourceLocation AURA_BONUS = TensuraLotm.id("sequence_aura_bonus");
    private static final ResourceLocation SPIRIT_BONUS = TensuraLotm.id("sequence_spiritual_health_bonus");
    private static final ResourceLocation SPIRIT_REGEN_BONUS = TensuraLotm.id("sequence_spiritual_regen_bonus");
    private static final String REWARDS_TAG = "tensuralotm_rewards";
    private static final String SLOTS_TAG = "tensuralotm_slots";
    private static final String UNIQUE_RECALLED_TAG = "tensuralotm_uniques_recalled";
    /** Unique skills 0.5.0 gave as Sequence rewards. */
    private static final java.util.List<String> RECALLED_UNIQUES = java.util.List.of("tensura:falsifier", "tensura:usurper",
            "tensura:bewilder", "tensura:analyst", "tensura:envy", "tensura:greed", "tensura:great_sage", "tensura:traveler",
            "tensura:infinity_prison", "tensura:severer", "tensura:seer", "tensura:creator", "tensura:possession",
            "tensura:charm", "tensura:water_breathing");
    private static final int SLOT_COUNT = 3;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        ResourceLink.syncPool(player);
        int t = player.tickCount;
        if (t % 20 == 0) {
            applySequenceBonuses(player);
            ResourceLink.regenSpiritualityFromEP(player);
        }
        if (t % 20 == 3) watch(player);
        boolean changed = CHANGED_UNTIL.getOrDefault(player.getUUID(), 0) > t;
        if (t % 2 == 0) syncAbilitySkills(player, t / 2 % PARTS, PARTS, changed ? -1 : t / (2 * PARTS) % SWEEPS);
        if (t % 40 == 7) syncAuthorities(player);
        if (t % (changed ? 40 : 400) == 7) grantSequenceRewards(player);
    }

    // ---- how often to look ---------------------------------------------------------------------
    // Asking LOTM whether the player has each of its 400 abilities was the bridge's one real cost: a millisecond every two seconds
    // for every player. So the abilities are asked about in parts, the ones the player has every two seconds and the rest every
    // sixteen; only when something about the player changed are all of them looked at again at once.
    private static final int PARTS = 20, SWEEPS = 8;
    private static final Map<java.util.UUID, Integer> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<java.util.UUID, Integer> CHANGED_UNTIL = new java.util.concurrent.ConcurrentHashMap<>();

    /** Notices a new pathway, Sequence or body. */
    private static void watch(ServerPlayer player) {
        int now = java.util.Objects.hash(player.getId(), BeyonderData.getPathway(player, true), BeyonderData.getSequence(player, false, true),
                PowerLadder.hasUniqueness(player), ParasiteCompat.isAway(player), player.gameMode.getGameModeForPlayer(),
                de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils.isControlling(player));
        Integer before = KNOWN.put(player.getUUID(), now);
        if (before == null || before != now) CHANGED_UNTIL.put(player.getUUID(), player.tickCount + 100);
    }

    /** Runs every periodic step immediately (used by game tests and commands). */
    public static void syncNow(ServerPlayer player) {
        applySequenceBonuses(player);
        syncAbilitySkills(player, 0, 1, -1);
        syncAuthorities(player);
        grantSequenceRewards(player);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        for (String key : new String[]{REWARDS_TAG, SLOTS_TAG}) {
            if (old.contains(key)) event.getEntity().getPersistentData().put(key, old.get(key).copy());
        }
        ResourceLink.forget(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ResourceLink.forget(event.getEntity().getUUID());
        KNOWN.remove(event.getEntity().getUUID());
        CHANGED_UNTIL.remove(event.getEntity().getUUID());
        com.mcslop.tensuralotm.skill.LotmPassiveSkill.forget(event.getEntity().getUUID());
    }

    // ---- Abilities -> Tensura skills -----------------------------------------------------------

    /**
     * One part of the abilities and passives: learned when LOTM gives them, forgotten when it takes them.
     *
     * @param sweep which eighth of the skills the player does not have is asked about this time, -1 for all of them
     */
    private static void syncAbilitySkills(ServerPlayer player, int part, int parts, int sweep) {
        SkillStorage skills = SkillAPI.getSkillsFrom(player);
        if (skills == null) return;
        // Inside a parasite host LOTM swaps which abilities you have for a while; forgetting them then would
        // empty your Tensura slots and scramble them when you come back, so only add while away.
        // Same while inside a marionette's body (Marionette Controlling > Control).
        boolean away = ParasiteCompat.isAway(player) || player.isSpectator()
                || de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils.isControlling(player);
        List<LotmAbilitySkill> abilities = BridgeSkills.abilityList();
        for (int i = part; i < abilities.size(); i += parts) {
            LotmAbilitySkill skill = abilities.get(i);
            Ability ability = skill.ability();
            if (ability == null) continue;
            boolean learned = skills.getSkill(skill).isPresent();
            if (!learned && sweep >= 0 && i / parts % SWEEPS != sweep) continue;
            boolean has = ability.hasAbility(player, true);
            if (has && !learned) {
                // a potion's ability is the Beyonder's own: learning it costs no magicules (Tensura charges for new skills)
                io.github.manasmods.manascore.skill.api.ManasSkillInstance instance = skill.createDefaultInstance();
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                if (skills.learnSkill(instance, null)) placeInSlot(player, skill);
            } else if (!has && learned && !away && !DevouredPowers.isDevoured(skills.getSkill(skill).orElse(null))) {
                rememberSlot(player, skill);
                skills.forgetSkill(skill);
            }
        }
        // Fool/Door/Error passives: toggle skills in Tensura's menu, on when gained
        List<com.mcslop.tensuralotm.skill.LotmPassiveSkill> passives = BridgeSkills.passiveList();
        for (int i = part; i < passives.size(); i += parts) {
            com.mcslop.tensuralotm.skill.LotmPassiveSkill skill = passives.get(i);
            java.util.Optional<io.github.manasmods.manascore.skill.api.ManasSkillInstance> learned = skills.getSkill(skill);
            if (learned.isEmpty() && sweep >= 0 && i / parts % SWEEPS != sweep) continue;
            boolean has = skill.wouldApply(player);
            if (has && learned.isEmpty()) {
                io.github.manasmods.manascore.skill.api.ManasSkillInstance instance = skill.createDefaultInstance();
                instance.setToggled(true);
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                skills.learnSkill(instance, null);
                learned = skills.getSkill(skill);
            } else if (!has && learned.isPresent() && !away) {
                skills.forgetSkill(skill);
                learned = java.util.Optional.empty();
            }
            // until 0.37 and 0.38 these were buttons, and buttons are never "on"
            if ((skill.getPassiveId().equals(FoolAbilities.WATER) || skill.getPassiveId().equals(FoolAbilities.SOFTENING)) && learned.isPresent() && !learned.get().getOrCreateTag().getBoolean("IsPassive")) {
                learned.get().getOrCreateTag().putBoolean("IsPassive", true);
                learned.get().setToggled(true);
                learned.get().markDirty();
            }
            skill.syncSwitch(player, learned.orElse(null));
        }
    }

    /** What the bridge itself gives: the authorities of a Uniqueness, of the Lord of Mysteries and of the Sefirah Castle. */
    private static void syncAuthorities(ServerPlayer player) {
        SkillStorage skills = SkillAPI.getSkillsFrom(player);
        if (skills == null) return;
        // A held Uniqueness: its authority
        for (com.mcslop.tensuralotm.skill.UniquenessSkill skill : BridgeSkills.uniqueness()) {
            boolean has = skill.deserves(player);
            boolean learned = skills.getSkill(skill).isPresent();
            if (has && !learned) {
                io.github.manasmods.manascore.skill.api.ManasSkillInstance instance = skill.createDefaultInstance();
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                skills.learnSkill(instance, null);
            } else if (!has && learned) {
                skills.forgetSkill(skill);
            }
        }
        // The Lord of Mysteries' authorities
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill lord = BridgeSkills.lordOfMysteries();
        if (lord != null) {
            boolean has = lord.deserves(player);
            boolean learned = skills.getSkill(lord).isPresent();
            if (has && !learned) {
                io.github.manasmods.manascore.skill.api.ManasSkillInstance instance = lord.createDefaultInstance();
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                skills.learnSkill(instance, null);
            } else if (!has && learned) {
                skills.forgetSkill(lord);
            }
        }
        // Sefirah Castle owner's powers
        for (com.mcslop.tensuralotm.skill.SefirahSkill skill : BridgeSkills.sefirah()) {
            boolean has = skill.deserves(player);
            boolean learned = skills.getSkill(skill).isPresent();
            if (has && !learned) {
                io.github.manasmods.manascore.skill.api.ManasSkillInstance instance = skill.createDefaultInstance();
                if (skill.kind().toggle) instance.setToggled(true);
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                skills.learnSkill(instance, null);
            } else if (!has && learned) {
                skills.forgetSkill(skill);
            }
        }
    }

    /** Before a skill is forgotten, note which of the 3 slots it was in so it goes back there if regained. */
    private static void rememberSlot(ServerPlayer player, LotmAbilitySkill skill) {
        IAbility abilities = TensuraStorages.getAbilityFrom(player);
        if (abilities == null) return;
        List<AbilitySlot> slots = abilities.getAbilitySlots();
        for (int i = 0; i < Math.min(SLOT_COUNT, slots.size()); i++) {
            AbilitySlot slot = slots.get(i);
            if (slot != null && slot.getSkill() == skill) {
                CompoundTag data = player.getPersistentData();
                CompoundTag remembered = data.getCompound(SLOTS_TAG);
                remembered.putInt(skill.getAbilityId(), i);
                data.put(SLOTS_TAG, remembered);
                return;
            }
        }
    }

    private static void placeInSlot(ServerPlayer player, LotmAbilitySkill skill) {
        IAbility abilities = TensuraStorages.getAbilityFrom(player);
        if (abilities == null || abilities.isAbilityInPresets(skill)) return;
        List<AbilitySlot> slots = abilities.getAbilitySlots();

        CompoundTag data = player.getPersistentData();
        CompoundTag remembered = data.getCompound(SLOTS_TAG);
        if (remembered.contains(skill.getAbilityId())) {
            int i = remembered.getInt(skill.getAbilityId());
            remembered.remove(skill.getAbilityId());
            data.put(SLOTS_TAG, remembered);
            if (i >= 0 && i < Math.min(SLOT_COUNT, slots.size()) && (slots.get(i) == null || slots.get(i).isEmpty())) {
                abilities.setAbilitySlot(i, skill, 0);
                abilities.markDirty();
                return;
            }
        }

        if (!BridgeConfig.AUTO_SLOT.get()) return;
        for (int i = 0; i < Math.min(SLOT_COUNT, slots.size()); i++) {
            AbilitySlot slot = slots.get(i);
            if (slot == null || slot.isEmpty()) {
                abilities.setAbilitySlot(i, skill, 0);
                abilities.markDirty();
                return;
            }
        }
    }

    // ---- Progression ---------------------------------------------------------------------------

    /** Sequence 9 = 0 steps ... Sequence 0 = 9 steps; non-Beyonders get nothing. */
    private static int sequenceSteps(ServerPlayer player) {
        if (!BeyonderData.isBeyonder(player)) return 0;
        int seq = BeyonderData.getSequence(player);
        return seq < 0 || seq > 9 ? 0 : 9 - seq;
    }

    /** A Beyonder stands at the EP of their rank on the shared power ladder (see PowerLadder). */
    public static double sequenceEp(ServerPlayer player) {
        if (!BeyonderData.isBeyonder(player)) return 0;
        return PowerLadder.epOfSequence(BeyonderData.getSequence(player), PowerLadder.hasUniqueness(player))
                * BridgeConfig.SEQUENCE_EP_MULTIPLIER.get();
    }

    private static void applySequenceBonuses(ServerPlayer player) {
        double ep = sequenceEp(player);
        double magicules = most(player, TensuraAttributes.MAX_MAGICULE), aura = most(player, TensuraAttributes.MAX_AURA);
        setBonus(player, TensuraAttributes.MAX_MAGICULE, MAGICULE_BONUS, ep * 0.6);
        setBonus(player, TensuraAttributes.MAX_AURA, AURA_BONUS, ep * 0.4);
        goWithTheRank(player, magicules - most(player, TensuraAttributes.MAX_MAGICULE), aura - most(player, TensuraAttributes.MAX_AURA));
        double shp = sequenceSpiritualHealth(player);
        setBonus(player, TensuraAttributes.MAX_SPIRITUAL_HEALTH, SPIRIT_BONUS, shp);
        // Regain about 1% of the bonus per second so a drained soul recovers within a couple of minutes.
        setBonus(player, TensuraAttributes.SPIRITUAL_HEALTH_REGENERATION, SPIRIT_REGEN_BONUS, shp / 100.0);
    }

    private static double most(ServerPlayer player, Holder<Attribute> attribute) {
        return player.getAttribute(attribute) == null ? 0 : player.getAttributeValue(attribute);
    }

    /** Who falls in rank loses the energy that came with it. Left behind, Tensura takes it for an overdose, and they die of Magicule Poison on the spot. */
    private static void goWithTheRank(ServerPlayer player, double magicules, double aura) {
        if (magicules <= 0 && aura <= 0) return;
        var existence = TensuraStorages.getExistenceFrom(player);
        if (existence == null) return;
        double m = existence.getMagicule(), a = existence.getAura();
        double fullM = most(player, TensuraAttributes.MAX_MAGICULE), fullA = most(player, TensuraAttributes.MAX_AURA);
        if (magicules > 0 && m > fullM) existence.setMagicule(Math.max(fullM, m - magicules));
        if (aura > 0 && a > fullA) existence.setAura(Math.max(fullA, a - aura));
        existence.markDirty();
    }

    /** Extra max spiritual health of this Beyonder's rank (see PowerLadder.SPIRITUAL_HEALTH_AT_RANK). */
    public static double sequenceSpiritualHealth(ServerPlayer player) {
        if (!BeyonderData.isBeyonder(player)) return 0;
        return PowerLadder.spiritualHealthOfSequence(BeyonderData.getSequence(player), PowerLadder.hasUniqueness(player))
                * BridgeConfig.SEQUENCE_SPIRITUAL_HEALTH_MULTIPLIER.get();
    }

    private static void setBonus(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) return;
        AttributeModifier current = inst.getModifier(id);
        if (amount <= 0) {
            if (current != null) inst.removeModifier(id);
            return;
        }
        if (current == null || current.amount() != amount) {
            inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void grantSequenceRewards(ServerPlayer player) {
        if (!BeyonderData.isBeyonder(player)) return;
        int seq = BeyonderData.getSequence(player);
        CompoundTag data = player.getPersistentData();
        ListTag given = data.getList(REWARDS_TAG, Tag.TAG_STRING);
        SkillStorage skills = SkillAPI.getSkillsFrom(player);
        if (skills == null) return;

        // Every Beyonder's Sequence rewards, then the Tensura skills that match your own pathway's Sequences
        java.util.List<java.util.Map.Entry<Integer, String>> due = new java.util.ArrayList<>();
        for (String entry : BridgeConfig.SEQUENCE_SKILL_REWARDS.get()) {
            int eq = entry.indexOf('=');
            if (eq < 1) continue;
            try {
                due.add(java.util.Map.entry(Integer.parseInt(entry.substring(0, eq)), entry.substring(eq + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        String pathway = BeyonderData.getPathway(player);
        for (com.mcslop.tensuralotm.link.PathwayKinship.Reward r : com.mcslop.tensuralotm.link.PathwayKinship.rewards()) {
            if (r.pathway().equals(pathway)) due.add(java.util.Map.entry(r.sequence(), r.skill()));
        }

        boolean changed = false;
        for (java.util.Map.Entry<Integer, String> e : due) {
            int needed = e.getKey();
            String skillId = e.getValue();
            if (seq > needed || given.contains(StringTag.valueOf(skillId))) continue;
            ResourceLocation rl = ResourceLocation.tryParse(skillId);
            ManasSkill reward = rl == null ? null : SkillAPI.getSkillRegistry().get(rl);
            if (reward != null && !com.mcslop.tensuralotm.link.PathwayKinship.grantable(reward)) {
                TensuraLotm.LOGGER.warn("Skipping Unique/Ultimate/racial skill in the skill rewards: {}", skillId);
                continue;
            }
            if (reward == null) {
                TensuraLotm.LOGGER.warn("Unknown Tensura skill in the skill rewards: {}", skillId);
            } else if (skills.getSkill(reward).isEmpty()) {
                // Same as Tensura's /ability grant: a gift, so no magicule acquisition cost
                ManasSkillInstance instance = reward.createDefaultInstance();
                instance.getOrCreateTag().putBoolean("NoMagiculeCost", true);
                SkillHelper.learnSkill(player, instance, -1, null);
            }
            given.add(StringTag.valueOf(skillId));
            changed = true;
        }
        // 0.5.0 handed out some Unique skills for a Sequence; take back the ones it gave
        if (!data.getBoolean(UNIQUE_RECALLED_TAG)) {
            for (String old : RECALLED_UNIQUES) {
                if (!given.contains(StringTag.valueOf(old))) continue;
                ManasSkill s = com.mcslop.tensuralotm.link.PathwayKinship.skill(old);
                if (s != null && skills.getSkill(s).isPresent()) skills.forgetSkill(s);
                given.remove(StringTag.valueOf(old));
                changed = true;
            }
            data.putBoolean(UNIQUE_RECALLED_TAG, true);
        }
        if (changed) data.put(REWARDS_TAG, given);
    }

    private PlayerLink() {}
}
