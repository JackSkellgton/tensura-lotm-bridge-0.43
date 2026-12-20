package com.mcslop.tensuralotm.skill;

import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Registers one Tensura skill per LOTMCraft ability: tensuralotm:&lt;lotm ability id&gt;.
 * LOTMCraft builds its ability list in its mod constructor, which runs before any RegisterEvent,
 * so every ability (including ones added in future LOTM updates) gets a skill automatically.
 */
public final class BridgeSkills {
    private static final Map<String, LotmAbilitySkill> BY_ABILITY = new HashMap<>();
    private static final java.util.List<SefirahSkill> SEFIRAH = new java.util.ArrayList<>();
    private static final java.util.List<UniquenessSkill> UNIQUENESS = new java.util.ArrayList<>();
    private static final Map<String, LotmPassiveSkill> BY_PASSIVE = new java.util.LinkedHashMap<>();
    private static LordOfMysteriesSkill lordOfMysteries;

    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(SkillAPI.getSkillRegistryKey())) return;
        if (LOTMCraft.abilityHandler == null) {
            TensuraLotm.LOGGER.error("LOTMCraft ability handler missing; no LOTM skills registered");
            return;
        }
        event.register(SkillAPI.getSkillRegistryKey(), helper -> {
            for (Ability ability : LOTMCraft.abilityHandler.getAllAbilitiesOrdered()) {
                String id = ability.getId();
                if (!ResourceLocation.isValidPath(id) || BY_ABILITY.containsKey(id)) continue;
                LotmAbilitySkill skill = new LotmAbilitySkill(id, LotmAbilitySkill.tierFor(ability));
                helper.register(TensuraLotm.id(id), skill);
                BY_ABILITY.put(id, skill);
            }
            java.util.List<de.jakob.lotm.beyonders.abilities.core.PassiveAbility> passives =
                    new java.util.ArrayList<>(de.jakob.lotm.beyonders.abilities.core.PassiveAbilityHandler.passiveAbilities);
            passives.sort(java.util.Comparator.comparing(de.jakob.lotm.beyonders.abilities.core.PassiveAbility::getId));
            for (de.jakob.lotm.beyonders.abilities.core.PassiveAbility passive : passives) {
                String id = passive.getId();
                if (!ResourceLocation.isValidPath(id) || BY_PASSIVE.containsKey(id)) continue;
                String path = BY_ABILITY.containsKey(id) ? "passive_" + id : id;
                LotmPassiveSkill skill = new LotmPassiveSkill(id);
                helper.register(TensuraLotm.id(path), skill);
                BY_PASSIVE.put(id, skill);
            }
            TensuraLotm.LOGGER.info("Registered {} LOTM passives as Tensura toggle skills", BY_PASSIVE.size());
            for (SefirahSkill.Kind kind : SefirahSkill.Kind.values()) {
                SefirahSkill skill = new SefirahSkill(kind);
                helper.register(TensuraLotm.id(kind.id), skill);
                SEFIRAH.add(skill);
            }
            for (String pathway : new java.util.TreeSet<>(UniquenessSkill.PATHWAYS)) {
                UniquenessSkill skill = new UniquenessSkill(pathway);
                helper.register(TensuraLotm.id(pathway + "_uniqueness"), skill);
                UNIQUENESS.add(skill);
            }
            lordOfMysteries = new LordOfMysteriesSkill();
            helper.register(TensuraLotm.id("lord_of_mysteries"), lordOfMysteries);
            long ultimate = BY_ABILITY.values().stream().filter(s -> s.getType() == io.github.manasmods.tensura.ability.skill.Skill.SkillType.ULTIMATE).count();
            TensuraLotm.LOGGER.info("Registered {} LOTM abilities as Tensura skills ({} Unique, {} Ultimate)",
                    BY_ABILITY.size(), BY_ABILITY.size() - ultimate, ultimate);
        });
    }

    public static LotmAbilitySkill forAbility(String abilityId) {
        return BY_ABILITY.get(abilityId);
    }

    public static java.util.List<UniquenessSkill> uniqueness() {
        return Collections.unmodifiableList(UNIQUENESS);
    }

    /** The Lord of Mysteries' own authorities (null before skills are registered). */
    public static LordOfMysteriesSkill lordOfMysteries() {
        return lordOfMysteries;
    }

    public static java.util.List<SefirahSkill> sefirah() {
        return Collections.unmodifiableList(SEFIRAH);
    }

    public static Map<String, LotmPassiveSkill> passives() {
        return Collections.unmodifiableMap(BY_PASSIVE);
    }

    private static java.util.List<LotmAbilitySkill> abilityList;
    private static java.util.List<LotmPassiveSkill> passiveList;

    /** The abilities by place, to walk through them in parts (registration is over when anyone asks). */
    public static java.util.List<LotmAbilitySkill> abilityList() {
        if (abilityList == null) abilityList = java.util.List.copyOf(BY_ABILITY.values());
        return abilityList;
    }

    public static java.util.List<LotmPassiveSkill> passiveList() {
        if (passiveList == null) passiveList = java.util.List.copyOf(BY_PASSIVE.values());
        return passiveList;
    }

    public static Map<String, LotmAbilitySkill> all() {
        return Collections.unmodifiableMap(BY_ABILITY);
    }

    private BridgeSkills() {}
}
