package com.mcslop.tensuralotm.compat;

import com.mcslop.tensuralotm.link.PathwayKinship;
import com.mcslop.tensuralotm.link.PowerLadder;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Reads the "soul" of a non-Beyonder (vanilla or Tensura) in LOTM terms, for things that only understand Beyonders
 * (Creeping Hunger). In the novels almost no creature is a Beyonder: only one that ate Beyonder ingredients, was born of
 * a Beyonder bloodline or became a mystical creature. So:
 *  - Each species has a lore profile (PROFILES): how often one of them carries Beyonder characteristics, and which
 *    pathway(s) fit what it is. Undead lean Chained (Lunatic, very rarely an actual Sequence 6 Zombie) or Death (Corpse
 *    Collector); night hunters like the direwolf lean Darkness (Sleepless, rarely Nightmare) or Chained (Werewolf);
 *    endermen Door; witches Demoness or Moon (Apothecary); daemons Abyss; sea monsters Tyrant; dwarves Paragon...
 *  - Most individuals have no soul worth grazing. Which ones do is fixed per individual (rolled from its UUID).
 *  - A being whose EP alone puts it at Sequence 5 or above on the power ladder always has one (Hinata, Gazel, an Orc
 *    Disaster, a Greater Daemon...), and its Sequence is never weaker than its EP says.
 *  - A species without a profile reads by the Tensura skills it shares with a pathway (PathwayKinship, two or more);
 *    with none it has no soul, unless it is strong and undead (Death).
 */
public final class TensuraSouls {
    private static final List<String> PATHWAYS = List.of("fool", "error", "door", "visionary", "sun", "tyrant", "white_tower",
            "hanged_man", "darkness", "death", "twilight_giant", "demoness", "red_priest", "hermit", "paragon",
            "wheel_of_fortune", "mother", "moon", "abyss", "chained", "black_emperor", "justiciar");
    /** At this Sequence (by EP) or stronger a being always reads as having a soul. */
    private static final int ALWAYS_SOUL_SEQUENCE = 5;

    /** One pathway a species may carry: usual Sequence, and a rare stronger one. */
    record Line(String pathway, int weight, int sequence, int rareSequence, double rareChance) {}

    /** Share of the species that carries Beyonder characteristics at all, and the pathways that fit it. */
    record Profile(double soulChance, List<Line> lines) {}

    private static final Map<String, Profile> PROFILES = new HashMap<>();

    private static void p(String ids, double chance, Line... lines) {
        for (String id : ids.split(" ")) PROFILES.put(id.contains(":") ? id : "minecraft:" + id, new Profile(chance, List.of(lines)));
    }

    private static Line l(String pathway, int weight, int seq, int rare, double rareChance) {
        return new Line(pathway, weight, seq, rare, rareChance);
    }

    private static Line l(String pathway, int weight, int seq) {
        return new Line(pathway, weight, seq, seq, 0);
    }

    static {
        // ---- the undead: the Chained (Lunatic; its Sequence 6 is literally "Zombie") and Death (Corpse Collector, Gravedigger)
        p("zombie husk zombie_villager", 0.25, l("chained", 7, 8, 6, 0.04), l("death", 3, 9, 8, 0.1));
        p("drowned", 0.2, l("chained", 5, 8, 6, 0.03), l("tyrant", 5, 9));
        p("zombified_piglin zoglin", 0.15, l("chained", 1, 8, 6, 0.03));
        p("zombie_horse skeleton_horse", 0.05, l("death", 1, 9));
        p("skeleton stray bogged", 0.25, l("death", 1, 9, 8, 0.1));
        p("wither_skeleton", 0.5, l("death", 1, 8, 7, 0.1));
        p("phantom", 0.3, l("darkness", 1, 9, 7, 0.05));                  // they come for those who do not sleep
        p("vex", 0.4, l("chained", 1, 5));                                 // a bound spirit: Wraith
        p("ghast", 0.5, l("death", 1, 7));                                 // a wailing spirit: Spirit Medium
        p("wither", 1.0, l("death", 1, 6, 5, 0.25));                       // Spirit Guide, rarely Gatekeeper
        // ---- night hunters and beasts
        p("tensura:direwolf", 0.3, l("darkness", 6, 9, 7, 0.05), l("chained", 4, 8, 7, 0.05)); // Sleepless/Nightmare, Werewolf
        p("wolf", 0.05, l("darkness", 1, 9), l("chained", 1, 8, 7, 0.02));
        p("tensura:barghest", 0.5, l("death", 1, 8, 7, 0.1));             // the black dog that foretells death
        p("tensura:hound_dog", 0.15, l("red_priest", 1, 9));                // Hunter
        p("tensura:blade_tiger tensura:horned_bear tensura:giant_bear", 0.2, l("red_priest", 1, 9, 7, 0.05));
        p("ravager hoglin", 0.1, l("red_priest", 1, 9));
        p("bat tensura:giant_bat", 0.03, l("darkness", 1, 9));
        p("tensura:one_eyed_owl", 0.2, l("white_tower", 1, 9, 8, 0.1));    // Reader, Student of Ratiocination
        p("warden", 1.0, l("darkness", 1, 7, 5, 0.2));                     // blind guardian of the deep dark: Nightwatcher
        // ---- poison, webs and petrification: the Demoness
        p("spider cave_spider tensura:black_spider", 0.1, l("demoness", 1, 9, 8, 0.05));
        p("tensura:knight_spider", 0.3, l("demoness", 1, 9, 7, 0.05));
        p("tensura:evil_centipede", 0.4, l("demoness", 1, 8, 6, 0.05));
        p("tensura:basilisk", 0.6, l("demoness", 1, 7, 5, 0.1));           // petrifying gaze
        p("witch", 0.6, l("demoness", 6, 8, 7, 0.15), l("moon", 4, 9, 8, 0.2)); // Instigator/Witch, Apothecary
        // ---- illagers and villagers
        p("evoker", 0.6, l("hermit", 1, 7, 6, 0.1));                       // Warlock
        p("illusioner", 0.6, l("fool", 1, 7), l("visionary", 1, 7));       // Magician, Hypnotist
        p("vindicator pillager", 0.1, l("red_priest", 1, 9, 8, 0.1));      // Hunter, Provoker
        p("villager wandering_trader", 0.02, l("paragon", 1, 9), l("white_tower", 1, 9), l("black_emperor", 1, 9), l("sun", 1, 9));
        // ---- fire, the End, the Nether, the sea
        p("blaze magma_cube tensura:salamander", 0.2, l("red_priest", 1, 7));  // Pyromaniac
        p("creeper", 0.05, l("red_priest", 1, 7));
        p("enderman endermite shulker", 0.15, l("door", 1, 9, 5, 0.03));   // Apprentice, rarely a Traveler
        p("ender_dragon", 1.0, l("door", 1, 5));
        p("piglin", 0.1, l("black_emperor", 1, 8, 7, 0.1));                 // Barbarian, Briber (gold)
        p("piglin_brute", 0.3, l("twilight_giant", 1, 9, 8, 0.2));
        p("guardian", 0.1, l("tyrant", 1, 9, 8, 0.1));                     // Sailor, Folk of Rage
        p("elder_guardian", 1.0, l("tyrant", 1, 6, 5, 0.2));                // Wind-blessed, Ocean Songster
        p("tensura:megalodon tensura:tempest_serpent tensura:giant_cod tensura:giant_salmon tensura:landfish", 0.3, l("tyrant", 1, 8, 7, 0.1));
        p("tensura:charybdis", 1.0, l("tyrant", 1, 4));                     // a calamity of the sea
        p("tensura:lizardman", 0.15, l("tyrant", 1, 9, 8, 0.1));
        p("iron_golem", 0.15, l("wheel_of_fortune", 1, 8));                // Robot
        p("tensura:elemental_colossus", 0.6, l("paragon", 1, 7));
        p("slime tensura:metal_slime", 0.03, l("wheel_of_fortune", 1, 9)); // Monster
        p("tensura:supermassive_slime", 0.5, l("wheel_of_fortune", 1, 9, 7, 0.1));
        // ---- Tensura's peoples and monsters
        p("tensura:goblin", 0.05, l("red_priest", 1, 9), l("twilight_giant", 1, 9));
        p("tensura:orc", 0.1, l("twilight_giant", 1, 9), l("abyss", 1, 9));
        p("tensura:orc_lord tensura:orc_disaster", 1.0, l("abyss", 1, 5));  // the Starved: desire, gluttony
        p("tensura:dwarf", 0.2, l("paragon", 6, 9, 7, 0.1), l("twilight_giant", 4, 9));  // Savant, Artisan; warriors
        p("tensura:lesser_daemon", 0.6, l("abyss", 1, 8));                  // Unwinged Angel
        p("tensura:greater_daemon", 1.0, l("abyss", 1, 7, 6, 0.2));         // Devil, Desire Apostle
        p("tensura:arch_daemon", 1.0, l("abyss", 1, 5));                     // Demon
        p("tensura:ifrit", 1.0, l("red_priest", 1, 5));
        p("tensura:sylphide tensura:undine", 1.0, l("tyrant", 1, 5));        // wind and water spirits
        p("tensura:war_gnome tensura:beast_gnome", 0.8, l("mother", 1, 6)); // earth spirits: Druid
        p("tensura:phantaspore tensura:hell_caterpillar tensura:hell_moth", 0.1, l("mother", 1, 9));
        p("tensura:unicorn tensura:pegacorn tensura:pegasus", 0.2, l("sun", 1, 9, 8, 0.1));
        p("tensura:feathered_serpent tensura:dragon_peacock", 0.3, l("visionary", 1, 8));
        p("tensura:armorsaurus", 0.3, l("twilight_giant", 1, 8));
        p("tensura:army_wasp tensura:giant_ant", 0.03, l("demoness", 1, 9));
        // named characters (strong enough to always have a soul; their EP sets the Sequence)
        p("tensura:hinata_sakaguchi", 1.0, l("sun", 1, 9));                // the Holy Church's Saint
        p("tensura:gazel_dwargo", 1.0, l("twilight_giant", 1, 9));          // the Hero King
        p("tensura:shizu", 1.0, l("red_priest", 1, 9));                     // Ifrit's flames
        p("tensura:shogo_taguchi", 1.0, l("red_priest", 1, 9));             // a berserker
        p("tensura:kyoya_tachibana", 1.0, l("twilight_giant", 1, 9));       // a swordsman
        p("tensura:kirara_mizutani", 1.0, l("demoness", 1, 9));             // a temptress
        p("tensura:mai_furuki", 1.0, l("door", 1, 9));                      // instant movement
        p("tensura:falmuth_knight tensura:folgen", 1.0, l("justiciar", 1, 9));
        // passive animals have no profile and no kinship: no soul
    }

    /** A non-Beyonder with Beyonder characteristics: its species' lore chance, or EP alone. */
    public static boolean hasSoul(LivingEntity e) {
        if (e == null || e instanceof Player || BeyonderData.isBeyonder(e)) return false;
        if (ladderSequence(e) <= ALWAYS_SOUL_SEQUENCE) return pathway(e) != null;
        Profile profile = profile(e);
        if (profile != null) return roll(e, 1).nextDouble() < profile.soulChance();
        return ladderSequence(e) <= 9 && kinship(e) != null;
    }

    public static double ep(LivingEntity e) {
        IExistence existence = TensuraStorages.getExistenceFrom(e);
        return existence == null ? 0 : existence.getEP();
    }

    private static int ladderSequence(LivingEntity e) {
        return PowerLadder.sequenceOfEp(ep(e));
    }

    /** The soul's Sequence: its species' usual (or rare) one, never weaker than its EP. 10 = too weak. */
    public static int sequence(LivingEntity e) {
        int ladder = ladderSequence(e);
        Line line = line(e);
        if (line == null) return ladder;
        int seq = roll(e, 3).nextDouble() < line.rareChance() ? line.rareSequence() : line.sequence();
        return Math.min(seq, ladder);
    }

    /** The pathway its soul belongs to, or null if it has none. */
    public static String pathway(LivingEntity e) {
        Line line = line(e);
        if (line != null) return line.pathway();
        String kin = kinship(e);
        if (kin != null) return kin;
        return e.getType().is(EntityTypeTags.UNDEAD) ? "death" : null;
    }

    private static Profile profile(LivingEntity e) {
        return PROFILES.get(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
    }

    private static Line line(LivingEntity e) {
        Profile profile = profile(e);
        if (profile == null || profile.lines().isEmpty()) return null;
        int total = profile.lines().stream().mapToInt(Line::weight).sum();
        int pick = roll(e, 2).nextInt(total);
        for (Line line : profile.lines()) {
            pick -= line.weight();
            if (pick < 0) return line;
        }
        return profile.lines().get(0);
    }

    /** Fixed per individual, so the same mob always reads the same. */
    private static Random roll(LivingEntity e, int salt) {
        return new Random(e.getUUID().getMostSignificantBits() * 31 + e.getUUID().getLeastSignificantBits() + salt * 0x9E3779B97F4A7C15L);
    }

    /** The pathway whose Tensura skills the being shares most (two or more of them). */
    private static String kinship(LivingEntity e) {
        Set<String> own = new HashSet<>();
        var storage = SkillAPI.getSkillsFrom(e);
        if (storage != null) {
            for (ManasSkillInstance inst : storage.getLearnedSkills()) {
                if (!(inst.getSkill() instanceof LotmAbilitySkill)) own.add(inst.getSkillId().toString());
            }
        }
        String best = null;
        int bestCount = 1;
        for (String pathway : PATHWAYS) {
            int count = 0;
            for (PathwayKinship.Reward r : PathwayKinship.rewardsFor(pathway, 0)) {
                if (own.contains(r.skill())) count++;
            }
            if (count > bestCount) {
                best = pathway;
                bestCount = count;
            }
        }
        return best;
    }

    // What Creeping Hunger sees: a Beyonder as LOTM reads it, anything else as above.
    public static boolean isBeyonder(LivingEntity e) {
        return BeyonderData.isBeyonder(e) || hasSoul(e);
    }

    public static String getPathway(LivingEntity e) {
        if (BeyonderData.isBeyonder(e)) return BeyonderData.getPathway(e);
        String pathway = pathway(e);
        return pathway == null ? "none" : pathway;
    }

    public static int getSequence(LivingEntity e) {
        return BeyonderData.isBeyonder(e) ? BeyonderData.getSequence(e) : Math.min(9, sequence(e));
    }

    /** How a being reads, as text (tests, logs). */
    public static String describe(LivingEntity e) {
        return hasSoul(e) ? getPathway(e) + " " + getSequence(e) : "no soul";
    }

    private TensuraSouls() {}
}
