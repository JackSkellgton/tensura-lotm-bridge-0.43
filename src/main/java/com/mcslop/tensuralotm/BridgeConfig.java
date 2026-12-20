package com.mcslop.tensuralotm;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Settings: config/tensuralotm-common.toml */
public final class BridgeConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // --- Other mods of the pack (each applies only when that mod is installed) ---
    public static final ModConfigSpec.DoubleValue RACE_AFFINITY_DIGESTION;
    public static final ModConfigSpec.BooleanValue NIGHTMARE_ARTIFACTS;
    public static final ModConfigSpec.BooleanValue BOSS_CHARACTERISTICS;
    public static final ModConfigSpec.DoubleValue BOSS_CHARACTERISTIC_CHANCE;
    public static final ModConfigSpec.BooleanValue CORES_FEED_ARTIFACTS;
    public static final ModConfigSpec.BooleanValue ARRODES_KNOWS_TENSURA;
    public static final ModConfigSpec.DoubleValue SILVER_BULLET_DAMAGE;
    public static final ModConfigSpec.DoubleValue DEATH_KNELL_DAMAGE;
    public static final ModConfigSpec.DoubleValue DEATH_KNELL_PHOBIA_HOURS;
    public static final ModConfigSpec.BooleanValue ARRODES_NEEDS_WITNESS;
    public static final ModConfigSpec.BooleanValue ARRODES_LIGHTNING;

    // --- Named followers and awakening ---
    public static final ModConfigSpec.BooleanValue FOLLOWERS_ARE_ANCHORS;
    public static final ModConfigSpec.DoubleValue ANCHOR_STRENGTH;
    public static final ModConfigSpec.DoubleValue ANCHOR_CAP;
    public static final ModConfigSpec.DoubleValue ANCHOR_LOSS;
    public static final ModConfigSpec.BooleanValue FOLLOWERS_PRAY;
    public static final ModConfigSpec.DoubleValue PRAYER_COST;
    public static final ModConfigSpec.IntValue PRAYERS_IGNORED;
    public static final ModConfigSpec.BooleanValue COLOSSUS_REWARD;
    public static final ModConfigSpec.BooleanValue LABYRINTH;
    public static final ModConfigSpec.BooleanValue LABYRINTH_SPARES;
    public static final ModConfigSpec.IntValue LABYRINTH_REST_DAYS;
    public static final ModConfigSpec.IntValue LABYRINTH_SLEEPER;
    public static final ModConfigSpec.DoubleValue LABYRINTH_STRENGTH;
    public static final ModConfigSpec.DoubleValue LABYRINTH_ARTIFACT_CHANCE;
    public static final ModConfigSpec.IntValue COLOSSUS_BEST_SEQUENCE;
    public static final ModConfigSpec.DoubleValue COLOSSUS_ARTIFACT_CHANCE;
    public static final ModConfigSpec.BooleanValue NAMING_STARTS_PATHWAY;
    public static final ModConfigSpec.IntValue NAMING_MIN_SEQUENCE;
    public static final ModConfigSpec.DoubleValue NAMING_SPIRITUALITY;
    public static final ModConfigSpec.DoubleValue NAMING_MAGICULES;
    public static final ModConfigSpec.IntValue NAMED_MAX_SEQUENCE;
    public static final ModConfigSpec.DoubleValue NAMED_GROWTH_MINUTES;
    public static final ModConfigSpec.BooleanValue AWAKENING_IS_RITUAL;
    public static final ModConfigSpec.DoubleValue SUN_BROOCH_DAMAGE;
    public static final ModConfigSpec.DoubleValue SUN_BROOCH_HEAT;
    public static final ModConfigSpec.DoubleValue POISON_BOTTLE_RADIUS;
    public static final ModConfigSpec.DoubleValue POISON_BOTTLE_DAMAGE;
    public static final ModConfigSpec.DoubleValue POISON_BOTTLE_INFECTION;
    public static final ModConfigSpec.DoubleValue SUN_EMBLEM_DAMAGE;
    public static final ModConfigSpec.DoubleValue SUN_EMBLEM_WORSHIP;
    public static final ModConfigSpec.DoubleValue BLOOD_VESSEL_MINUTES;
    public static final ModConfigSpec.DoubleValue BLOOD_VESSEL_VICTIM_MINUTES;
    public static final ModConfigSpec.DoubleValue BLOOD_VESSEL_PRICE;
    public static final ModConfigSpec.DoubleValue BLOOD_VESSEL_SAINT_CHANCE;
    public static final ModConfigSpec.DoubleValue BLOOD_VESSEL_THIRST;
    public static final ModConfigSpec.DoubleValue SELENA_SECONDS;
    public static final ModConfigSpec.DoubleValue SELENA_HEART_POWER;
    public static final ModConfigSpec.IntValue PUPPET_STAGE_SECONDS;
    public static final ModConfigSpec.IntValue PUPPET_HOLD_SECONDS;
    public static final ModConfigSpec.IntValue PUPPET_BERSERK_SECONDS;
    public static final ModConfigSpec.DoubleValue MIRROR_POWER;
    public static final ModConfigSpec.DoubleValue MIRROR_GLIMPSE;
    public static final ModConfigSpec.BooleanValue CASTLE_AURA;
    public static final ModConfigSpec.IntValue CASTLE_AURA_MINUTES;
    public static final ModConfigSpec.BooleanValue CASTLE_CLEANSES;
    public static final ModConfigSpec.DoubleValue CASTLE_FOG;
    public static final ModConfigSpec.BooleanValue CASTLE_SIGHTS;
    public static final ModConfigSpec.BooleanValue CASTLE_DIVINATION;
    public static final ModConfigSpec.DoubleValue CASTLE_DIVINATION_COST;
    public static final ModConfigSpec.IntValue CASTLE_DOOR_SEQUENCE;
    public static final ModConfigSpec.IntValue CASTLE_DOOR_COOLDOWN;
    public static final ModConfigSpec.BooleanValue DOOR_THREADS;
    public static final ModConfigSpec.IntValue DOOR_THREADS_SEQUENCE;
    public static final ModConfigSpec.IntValue DOOR_THREADS_REST;
    public static final ModConfigSpec.BooleanValue COCOONS;
    public static final ModConfigSpec.IntValue COCOON_REST;
    public static final ModConfigSpec.BooleanValue DOOR_MARK;
    public static final ModConfigSpec.BooleanValue LORD_THROUGH_DOOR;
    public static final ModConfigSpec.IntValue DOOR_DREAM_REST;
    public static final ModConfigSpec.DoubleValue DOOR_DREAM_DANGER;
    public static final ModConfigSpec.BooleanValue TIME_STANDS_STILL;
    public static final ModConfigSpec.BooleanValue CASTLE_DIVINATION_LIMITS;
    public static final ModConfigSpec.BooleanValue PATHWAY_AFTER_RACE;
    public static final ModConfigSpec.DoubleValue NAMING_CHANCE;
    public static final ModConfigSpec.DoubleValue CLUB_GATHER_MINUTES;
    public static final ModConfigSpec.IntValue CLUB_FORCE_TRUST;
    public static final ModConfigSpec.BooleanValue CLUB_FLOCKS;
    public static final ModConfigSpec.BooleanValue CLUB;
    public static final ModConfigSpec.IntValue CLUB_MEMBERS;
    public static final ModConfigSpec.IntValue CLUB_COMPANIONS;
    public static final ModConfigSpec.IntValue CLUB_BEST_SEQUENCE;
    public static final ModConfigSpec.IntValue CLUB_ADVANCE_TO;
    public static final ModConfigSpec.DoubleValue CLUB_PULL_COST;
    public static final ModConfigSpec.IntValue CLUB_PULL_SECONDS;
    public static final ModConfigSpec.DoubleValue CLUB_JOB_MINUTES;
    public static final ModConfigSpec.DoubleValue CLUB_REST_MINUTES;
    public static final ModConfigSpec.BooleanValue CLUB_LOSE_CONTROL;
    public static final ModConfigSpec.BooleanValue DEVOUR_CHARACTERISTICS;
    public static final ModConfigSpec.DoubleValue DEVOUR_SANITY;
    public static final ModConfigSpec.BooleanValue LOST_CONTROL_BOSS;
    public static final ModConfigSpec.BooleanValue CUTSCENES;
    public static final ModConfigSpec.BooleanValue DAMAGE_LADDER_ON;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends Number>> DAMAGE_LADDER;
    public static final ModConfigSpec.DoubleValue DAMAGE_LADDER_PLAYERS;
    public static final ModConfigSpec.BooleanValue SIGNATURE_POWERS;
    public static final ModConfigSpec.BooleanValue SIGNATURE_LOOKS;
    public static final ModConfigSpec.BooleanValue HISTORY_REMEMBERS;
    public static final ModConfigSpec.BooleanValue LESSER_POWERS;
    public static final ModConfigSpec.BooleanValue SHARED_ALLEGIANCE;
    public static final ModConfigSpec.BooleanValue SHARED_NATURE;
    public static final ModConfigSpec.BooleanValue CREATURE_RANKS;
    public static final ModConfigSpec.BooleanValue CREATURE_KINDS;
    public static final ModConfigSpec.BooleanValue BRAINS_OBEY;
    public static final ModConfigSpec.BooleanValue FOOLING_FORMS;
    public static final ModConfigSpec.BooleanValue FOOL_PATHWAY;
    public static final ModConfigSpec.BooleanValue DEATH_PATHWAY, ERROR_PATHWAY, EMPEROR_PATHWAY, PRIEST_PATHWAY;
    public static final ModConfigSpec.BooleanValue PROHIBITION_STOPS_SKILLS;
    public static final ModConfigSpec.BooleanValue LAW_REACHES_SKILLS;
    public static final ModConfigSpec.BooleanValue RECORD_SKILLS;
    public static final ModConfigSpec.BooleanValue LUCK_TOUCHES_SKILLS;
    public static final ModConfigSpec.BooleanValue MINDS_BREAK;
    public static final ModConfigSpec.BooleanValue SHARED_SLEEP;
    public static final ModConfigSpec.BooleanValue COPY_ABILITIES;
    public static final ModConfigSpec.BooleanValue REVERSE_CURSES;
    public static final ModConfigSpec.BooleanValue FALSIFIER_HIDES;
    public static final ModConfigSpec.BooleanValue FORESIGHT;
    public static final ModConfigSpec.BooleanValue SINS_FEED;
    public static final ModConfigSpec.BooleanValue LOST_CONTROL_VARIANTS;
    public static final ModConfigSpec.DoubleValue LOST_CONTROL_NPC_CHANCE;
    public static final ModConfigSpec.DoubleValue LOST_CONTROL_HEALTH;
    public static final ModConfigSpec.DoubleValue LOST_CONTROL_DAMAGE;

    // --- Abilities in the Tensura HUD ---
    public static final ModConfigSpec.BooleanValue AUTO_SLOT;
    public static final ModConfigSpec.BooleanValue MIRROR_COOLDOWNS;

    // --- Progression ---
    public static final ModConfigSpec.DoubleValue SEQUENCE_EP_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue SEQUENCE_SPIRITUAL_HEALTH_MULTIPLIER;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SEQUENCE_SKILL_REWARDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PATHWAY_SKILL_REWARDS;
    public static final ModConfigSpec.BooleanValue TENSURA_SKILLS_COUNT_AS_ACTING;
    public static final ModConfigSpec.BooleanValue NPC_TENSURA_SCALING;
    public static final ModConfigSpec.BooleanValue OTHER_PATHWAY_COUNTERS;
    public static final ModConfigSpec.DoubleValue NPC_HEALTH_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue NPC_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue NPC_CAST_TENSURA_SKILLS;
    public static final ModConfigSpec.DoubleValue TENSURA_ACTING_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue SPIRITUALITY_REGEN_PER_100K_EP;

    // --- Shared resources ---
    public static final ModConfigSpec.BooleanValue MERGE_POOLS;
    public static final ModConfigSpec.BooleanValue MAGICULE_FALLBACK;

    // --- LOTM abilities on Tensura beings ---
    public static final ModConfigSpec.BooleanValue SEAL_TENSURA_SKILLS;
    public static final ModConfigSpec.IntValue ULTIMATE_THEFT_MAX_SEQUENCE;
    public static final ModConfigSpec.BooleanValue PIERCE_TENSURA_DEFENSES;
    public static final ModConfigSpec.DoubleValue PIERCE_STRENGTH;
    public static final ModConfigSpec.IntValue HEAL_BLOCK_TICKS;

    // --- Pathway counters to Tensura defences ---
    public static final ModConfigSpec.BooleanValue DOOR_COUNTERS;
    public static final ModConfigSpec.BooleanValue ERROR_COUNTERS;
    public static final ModConfigSpec.BooleanValue FOOL_COUNTERS;
    public static final ModConfigSpec.BooleanValue SEALS_COVER_DEFENCES;
    public static final ModConfigSpec.BooleanValue FOOLING_AFFECTS_TENSURA_SKILLS;
    public static final ModConfigSpec.BooleanValue GRAFT_TENSURA_SKILLS;
    public static final ModConfigSpec.BooleanValue LEND_MARIONETTE_SKILLS;
    public static final ModConfigSpec.BooleanValue COMMAND_BRAIN_MARIONETTES;
    public static final ModConfigSpec.DoubleValue MAGICULES_PER_SPIRITUALITY;

    // --- Combat balance ---
    public static final ModConfigSpec.DoubleValue LOTM_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue TENSURA_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue RANK_GAP_KEEP;
    public static final ModConfigSpec.DoubleValue RANK_GAP_BONUS;
    public static final ModConfigSpec.DoubleValue RANK_GAP_MAX_BOOST;
    public static final ModConfigSpec.DoubleValue RANK_GAP_FLOOR;

    static {
        B.push("hud");
        AUTO_SLOT = B.comment("Put newly gained LOTM abilities into empty Tensura ability slots automatically.")
                .define("autoSlotNewAbilities", true);
        MIRROR_COOLDOWNS = B.comment("Show LOTM ability cooldowns on Tensura's ability slots.")
                .define("mirrorCooldowns", true);
        B.pop();

        B.push("beyonderNpcs");
        NPC_TENSURA_SCALING = B.comment("Beyonder NPCs get the health, attack and armour of a Tensura monster of their rank",
                        "on the shared power ladder (Seq 9 ~ direwolf, 5 ~ Orc Lord, 4 ~ Ifrit, 3 ~ Hinata the Saint, 2-1 Angels",
                        "far above her, 0 a True God) and learn their pathway's Tensura skills.")
                .define("tensuraScaling", true);
        NPC_HEALTH_MULTIPLIER = B.comment("Multiplier on that health.").defineInRange("healthMultiplier", 1.0, 0.1, 10.0);
        NPC_DAMAGE_MULTIPLIER = B.comment("Multiplier on that attack damage.").defineInRange("damageMultiplier", 1.0, 0.1, 10.0);
        NPC_CAST_TENSURA_SKILLS = B.comment("Beyonder NPCs use their Tensura skills in a fight now and then.")
                .define("castTensuraSkills", true);
        B.pop();

        B.push("progression");
        SEQUENCE_EP_MULTIPLIER = B.comment("Beyonder players get the EP of their rank on the shared power ladder as Tensura magicules (60%)",
                        "and aura (40%): Seq 9 1k, 7 8k, 5 50k, 4 120k (Saint), 3 400k, 2 2M (Angel), 1 8M,",
                        "Seq 1 with the Uniqueness 30M (King of Angels), 0 100M (True God). Multiplier on that.")
                .defineInRange("sequenceEpMultiplier", 1.0, 0.0, 10.0);
        SEQUENCE_SPIRITUAL_HEALTH_MULTIPLIER = B.comment("Beyonder players also get extra max spiritual health (SHP) by rank, on top of their race:",
                        "Seq 9 +50, 8 +120, 7 +250, 6 +450, 5 +900, 4 +1800 (Saint), 3 +4000, 2 +9000 (Angel), 1 +15000,",
                        "Seq 1 with the Uniqueness +20000, 0 +30000. Multiplier on that.")
                .defineInRange("sequenceSpiritualHealthMultiplier", 1.0, 0.0, 10.0);
        SEQUENCE_SKILL_REWARDS = B.comment("Tensura skills granted on reaching a Sequence, as \"<sequence>=<skill id>\".",
                        "Granted once the player's Sequence is that number or lower.")
                .defineListAllowEmpty("sequenceSkillRewards", List.of(
                        "8=tensura:magic_sense",
                        "7=tensura:pain_resistance",
                        "6=tensura:thought_acceleration",
                        "5=tensura:spiritual_attack_resistance",
                        "4=tensura:danger_sense",
                        "3=tensura:magic_resistance",
                        "2=tensura:universal_perception",
                        "1=tensura:spiritual_attack_nullification"
                ), () -> "9=tensura:magic_sense", o -> o instanceof String s && s.matches("\\d=[a-z0-9_.-]+:[a-z0-9_/.-]+"));
        PATHWAY_SKILL_REWARDS = B.comment("Tensura skills that match a pathway's Sequence, granted the moment you reach it (and given to",
                        "Beyonder NPCs of that Sequence), as \"<pathway>/<sequence>=<skill id>\". Only your own pathway's entries apply.",
                        "Common and Extra skills, magic and battlewill arts only: Unique, Ultimate and racial skills are skipped.")
                .defineListAllowEmpty("pathwaySkillRewardsV2", com.mcslop.tensuralotm.link.PathwayKinship.DEFAULT_REWARDS,
                        () -> "fool/9=tensura:sage", o -> o instanceof String s && s.matches("[a-z_]+/\\d=[a-z0-9_.-]+:[a-z0-9_/.-]+"));
        TENSURA_SKILLS_COUNT_AS_ACTING = B.comment("Bonus: using one of your pathway's Tensura skills digests a little of your potion.",
                        "It is extra acting, never one of LOTM's required acting tasks.")
                .define("tensuraSkillsActingBonus", true);
        TENSURA_ACTING_MULTIPLIER = B.comment("Multiplier on that bonus digestion.")
                .defineInRange("tensuraActingMultiplier", 1.0, 0.0, 10.0);
        SPIRITUALITY_REGEN_PER_100K_EP = B.comment("Extra LOTM spirituality regenerated per second for every 100,000 Tensura EP.")
                .defineInRange("spiritualityRegenPer100kEP", 2.0, 0.0, 10_000.0);
        B.pop();

        B.push("resources");
        MERGE_POOLS = B.comment("Spirituality and magicules are one pool: spending or regaining either moves both by the",
                        "same fraction of their maximum, so Tensura's magicule bar is also your spirituality.",
                        "Set false to keep them separate (then magiculeFallback applies).")
                .define("mergeSpiritualityAndMagicules", true);
        MAGICULE_FALLBACK = B.comment("Separate pools only: when spirituality is too low to cast a LOTM ability, pay the rest with magicules.")
                .define("magiculeFallback", true);
        MAGICULES_PER_SPIRITUALITY = B.comment("Magicules spent per 1 missing spirituality.")
                .defineInRange("magiculesPerSpirituality", 4.0, 0.01, 10_000.0);
        B.pop();

        B.push("balance");
        LOTM_DAMAGE_MULTIPLIER = B.comment("Multiplier for damage dealt by LOTMCraft damage types.")
                .defineInRange("lotmDamageMultiplier", 1.0, 0.0, 100.0);
        DAMAGE_LADDER_ON = B.comment("Raises a Beyonder's LOTM damage by their Sequence against everything that is no Beyonder, to keep up with Tensura's Unique and Ultimate Skills.")
                .define("damageLadder", true);
        DAMAGE_LADDER = B.comment("The whole factor of each Sequence, from Sequence 0 to Sequence 9. LOTMCraft's own (10 for Sequence 4 and above) is part of it, so less than 10 changes nothing there.")
                .defineList("damageBySequence", com.mcslop.tensuralotm.link.DamageLadder.DEFAULT, () -> 1.0, v -> v instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 10000);
        DAMAGE_LADDER_PLAYERS = B.comment("How much of that extra damage a player who is no Beyonder takes from another player. 0: none, 1: all of it.")
                .defineInRange("damageLadderAgainstPlayers", 0.25, 0.0, 1.0);
        SIGNATURE_POWERS = B.comment("The greatest abilities of the pathways (Sequence 3 and above) do more when a player casts them: fooled enemies hit their own side, Sealing Authority",
                        "shuts every skill in reach away, and so on.")
                .define("signaturePowers", true);
        SIGNATURE_LOOKS = B.comment("The greatest abilities and the Lord of Mysteries' own look like something: a grinning mask, a falling star, chains, a clock on the ground. Off: only",
                        "LOTMCraft's own effects and a few particles.")
                .define("signatureLooks", true);
        HISTORY_REMEMBERS = B.comment("While a Lord of Mysteries is in the world, the bridge remembers for ten minutes which blocks were destroyed (not what somebody mined, no ores) and which",
                        "allies fell, so that the Lord can call them back. Off: the Fog of History and the wishes only bring back nothing.")
                .define("historyRemembers", true);
        LESSER_POWERS = B.comment("Abilities of Sequences 6 to 4 of the Fool, the Sun and Death do more when a player casts them, above all against Tensura's creatures and skills.")
                .define("lesserPowers", true);
        SHARED_ALLEGIANCE = B.comment("Both mods know each other's followers: LOTMCraft's abilities spare whoever you named, summoned or tamed in Tensura, and Tensura's skills spare",
                        "your marionettes, subordinates and allies.")
                .define("sharedAllegiance", true);
        SHARED_NATURE = B.comment("LOTMCraft's purification is holy to Tensura and its attacks on the mind are spiritual, so Tensura's resistances answer them.",
                        "The Sun and the Twilight Giant see Tensura's daemons and undead as evil.")
                .define("sharedNature", true);
        CREATURE_RANKS = B.comment("LOTMCraft's abilities measure the creatures of Tensura and its add-ons by their strength, as a Beyonder of that Sequence, instead of taking them all for ordinary people.")
                .define("creaturesHaveStanding", true);
        CREATURE_KINDS = B.comment("LOTMCraft's abilities know which creatures of Tensura are people, bosses, spirits, animals or of the water, and hit a creature of many parts once.")
                .define("creaturesHaveKinds", true);
        BRAINS_OBEY = B.comment("Tensura's creatures heed whom LOTMCraft's abilities tell them to attack or to leave alone: subordinates, Instigation, charms and the like.")
                .define("tensuraCreaturesObey", true);
        FOOLING_FORMS = B.comment("Fooling has six more forms: loyalty, senses, body, skills, history and time.")
                .define("foolingForms", true);
        FOOL_PATHWAY = B.comment("The Fool pathway has Illusion, Bone Softening and Grand Illusion, Damage Transfer moves the wound to somebody else or into a paper figurine, Flaming Jump reaches",
                        "further and takes your group along, and the paper sword can be thrown. Sequence 2: Wish, Scene from History, Jam Fate. Sequence 1: Threads in Food, Realm of Mysteries, Endless Path. Off: LOTMCraft's own abilities. (Breathing under water is always on either way.)")
                .define("foolPathway", true);
        DEATH_PATHWAY = B.comment("The Death pathway has a messenger of bones that carries items (Sequence 6), Soul Control and the Pale World (Sequence 1) and the Endpoint (Sequence 0).")
                .define("deathPathway", true);
        ERROR_PATHWAY = B.comment("The Error pathway can steal the answer to a prayer (Sequence 5) and years (Sequence 1), and has the Bug (Sequence 0).")
                .define("errorPathway", true);
        EMPEROR_PATHWAY = B.comment("The Black Emperor pathway has an aura of entropy (Sequence 2), and at Sequence 0 the Autocrat's law and a return from death once an hour.")
                .define("blackEmperorPathway", true);
        PRIEST_PATHWAY = B.comment("The Red Priest pathway has Conspiracy (Sequence 6) and the descent beside a soldier (Sequence 2), and the spear of fire carries you out of holds.")
                .define("redPriestPathway", true);
        PROHIBITION_STOPS_SKILLS = B.comment("Where a Justiciar forbids Beyonder abilities, Tensura's skills fail too, and what its creatures cast there does nothing.")
                .define("prohibitionStopsSkills", true);
        LAW_REACHES_SKILLS = B.comment("Law weakens and strengthens Tensura's skills as it does Beyonder abilities, and the Law of Sealing takes away the last skill somebody used.")
                .define("lawReachesSkills", true);
        RECORD_SKILLS = B.comment("Recording and Replicating take Tensura's skills: a recorded one works three times, a replicated one for an hour.")
                .define("recordSkills", true);
        LUCK_TOUCHES_SKILLS = B.comment("The unlucky see their Tensura skills misfire, the lucky sometimes pay nothing for them.")
                .define("luckTouchesSkills", true);
        MINDS_BREAK = B.comment("Creatures that lose their sanity break in stages: below 60% they hesitate, below 35% they attack anyone, below 15% they flee or obey whoever broke them.")
                .define("mindsBreak", true);
        SHARED_SLEEP = B.comment("Whoever one of the two mods puts to sleep is asleep for the other as well.")
                .define("sharedSleep", true);
        COPY_ABILITIES = B.comment("Usurper and Pride take Beyonder abilities that hit their owner, for a while.")
                .define("copyAbilities", true);
        REVERSE_CURSES = B.comment("Reverser turns LOTMCraft's curses, bad luck and weakened powers around, and an enemy's blessings.")
                .define("reverseCurses", true);
        FALSIFIER_HIDES = B.comment("Falsifier hides from divination and spirit vision and shows others a false pathway at Sequence 9.")
                .define("falsifierHides", true);
        FORESIGHT = B.comment("Seer and Tuner warn of Beyonder abilities, bring some luck, and survive a deadly one now and then.")
                .define("foresight", true);
        SINS_FEED = B.comment("Wrath, Lust, Envy, Greed and Sloth make the abilities of the Abyss and the Demoness stronger, for sanity.")
                .define("sinsFeed", true);
        TENSURA_DAMAGE_MULTIPLIER = B.comment("Multiplier for damage dealt by Tensura damage types.")
                .defineInRange("tensuraDamageMultiplier", 1.0, 0.0, 100.0);
        RANK_GAP_KEEP = B.comment("When LOTM damage hits a Tensura being, or Tensura damage hits a Beyonder, the shared power ladder",
                        "decides: for each rank the target stands above the attacker, only this share of the hit lands",
                        "(0.5: one rank up 50%, two 25%, three 12% - a Saint barely scratches an Angel).")
                .defineInRange("rankGapKeepV2", 0.5, 0.05, 1.0);
        RANK_GAP_BONUS = B.comment("Extra damage for each rank the target stands below the attacker.")
                .defineInRange("rankGapBonus", 0.15, 0.0, 2.0);
        RANK_GAP_MAX_BOOST = B.comment("Cap on that extra damage (1.75 = at most +75%).")
                .defineInRange("rankGapMaxBoost", 1.75, 1.0, 10.0);
        RANK_GAP_FLOOR = B.comment("The least share of a hit that always lands, however wide the gap.")
                .defineInRange("rankGapFloor", 0.03, 0.0, 1.0);
        B.pop();

        B.push("targeting");
        SEAL_TENSURA_SKILLS = B.comment("LOTM sealing (Door pathway etc.) also seals the target's Tensura skills (Tensura's Anti-Skill effect).")
                .define("sealTensuraSkills", true);
        ULTIMATE_THEFT_MAX_SEQUENCE = B.comment("Ability Theft can take a Tensura Ultimate skill only at this Sequence or lower.")
                .defineInRange("ultimateTheftMaxSequence", 2, 0, 9);
        FOOLING_AFFECTS_TENSURA_SKILLS = B.comment("Fooled beings (Fool pathway 'Fooling') misfire their Tensura skills: 25% fizzle, otherwise a random skill goes off.")
                .define("foolingAffectsTensuraSkills", true);
        GRAFT_TENSURA_SKILLS = B.comment("Grafting > Abilities also grafts the Tensura skills the grafted being casts onto the other end.")
                .define("graftTensuraSkills", true);
        LEND_MARIONETTE_SKILLS = B.comment("While you control a marionette (Marionette Controlling > Control) you can use its Tensura skills.")
                .define("lendMarionetteSkills", true);
        COMMAND_BRAIN_MARIONETTES = B.comment("Tensura mobs turned into marionettes follow you and fight your enemies (their own AI ignores LOTM's marionette goals).")
                .define("commandTensuraMarionettes", true);
        B.pop();

        B.push("piercing");
        PIERCE_TENSURA_DEFENSES = B.comment("Strong Beyonders cut through Tensura defences: armour, resistances, barriers, dodges, Hinata's fault field and fast regeneration.",
                        "Seq 6: 10%, Seq 5: 20%, Seq 4: 35%, Seq 3: 50%, Seq 2: 70%, Seq 1: 85%, Seq 0: 100% of the hit always lands; less against beings stronger than you.")
                .define("pierceTensuraDefences", true);
        PIERCE_STRENGTH = B.comment("Multiplier on the piercing fractions above.")
                .defineInRange("pierceStrength", 1.0, 0.0, 2.0);
        HEAL_BLOCK_TICKS = B.comment("After a piercing hit, the target's healing is cut by the pierce fraction for this many ticks.")
                .defineInRange("healBlockTicks", 60, 0, 1200);
        B.pop();

        B.push("pathwayCounters");
        DOOR_COUNTERS = B.comment("Door: your damage is space (Tensura severance: passes fault fields, caps max HP and healing),",
                        "opens a way through barriers (Seq 5 and lower) and resistances (Seq 4 and lower; nullifications too at Seq 2),",
                        "cannot be dodged from Seq 5, and spatial wounds cut the target's healing from Seq 4.")
                .define("doorSpaceAuthority", true);
        ERROR_COUNTERS = B.comment("Error: from Seq 6, your hits steal the target's defences one at a time - Hinata's fault field, barriers,",
                        "nullifications, resistances, regeneration - sealing them on the target and lending them to you for a while.",
                        "Ability Theft takes defensive skills first. A found Loophole makes your next hits ignore every defence.")
                .define("errorDefenceTheft", true);
        FOOL_COUNTERS = B.comment("Fool: a fooled Tensura being's defences are fooled too - its barrier, resistance, regeneration and fault-field",
                        "skills stop working while it is fooled, and a Fool Beyonder's hits on it ignore barriers, resistances and dodges.")
                .define("foolFoolsDefences", true);
        SEALS_COVER_DEFENCES = B.comment("LOTM seals that seal all of a target's abilities (Door Sealing, Sealing Authority, Spatial Cage...) also seal its",
                        "Tensura resistances, regeneration and barrier skills, which Tensura's Anti-Skill effect does not cover.")
                .define("sealsCoverDefences", true);
        OTHER_PATHWAY_COUNTERS = B.comment("Every other pathway also gets past Tensura's barriers, resistances, dodges and fault fields",
                        "in its own way as its Sequence rises (e.g. Wheel of Fortune's lucky hits can't be dodged from Seq 7).")
                .define("otherPathwaysCounters", true);
        B.pop();

        B.push("packMods");
        RACE_AFFINITY_DIGESTION = B.comment("Tensura Nightmare: a race kin to your pathway digests its potion this much faster",
                        "(demons - Abyss, fairies - Mother, giants - Twilight Giant, the Origin Dragon - Visionary). 1 turns it off.")
                .defineInRange("raceAffinityDigestion", 1.5, 1.0, 10.0);
        NIGHTMARE_ARTIFACTS = B.comment("Tensura Nightmare: Divine Axe Rhitta and the Dragon Handle are sealed artifacts that drain",
                        "spirituality and sanity while held.")
                .define("nightmareWeaponsAreArtifacts", true);
        BOSS_CHARACTERISTICS = B.comment("Tensura bosses and unique monsters drop a Beyonder characteristic that fits their nature.")
                .define("bossCharacteristicDrops", true);
        BOSS_CHARACTERISTIC_CHANCE = B.comment("Chance for a unique monster that is not a boss to drop one (bosses always do).")
                .defineInRange("uniqueMonsterCharacteristicChance", 0.35, 0.0, 1.0);
        CORES_FEED_ARTIFACTS = B.comment("Magic crystals and monster cores, used from the off hand, mend a held sealed artifact and",
                        "recharge LOTM Mystical Item artifacts; the Sea God Scepter also drinks water magicules.")
                .define("coresFeedArtifacts", true);
        ARRODES_KNOWS_TENSURA = B.comment("LOTM Mystical Item: Arrodes also answers about Tensura - skills, races, bosses, Nightmare weapons.")
                .define("arrodesKnowsTensura", true);
        SILVER_BULLET_DAMAGE = B.comment("Iron's Arms 'n Artifice: extra damage of a Silver Bullet against undead, demons, spirits and",
                        "Beyonders who have lost control, as a fraction of the shot's damage.")
                .defineInRange("silverBulletBonus", 0.75, 0.0, 10.0);
        B.pop();

        B.push("sealedArtifacts");
        DEATH_KNELL_DAMAGE = B.comment("Death Knell: damage of one plain shot. Weakness shots deal 1.6x and pierce armour, lethal",
                        "shots 2.5x, and a fatal shot ends a weak creature outright.")
                .defineInRange("deathKnellDamage", 8.0, 1.0, 200.0);
        DEATH_KNELL_PHOBIA_HOURS = B.comment("Death Knell: how long the phobia and the thirst it leaves last, in in-game hours",
                        "(1000 ticks each; the novel's 6 hours). Beyonders of Sequence 4 or higher suffer a sixth as long, 90% weaker.")
                .defineInRange("deathKnellPhobiaHours", 6.0, 0.0, 240.0);
        ARRODES_NEEDS_WITNESS = B.comment("Arrodes only speaks when someone else is present to witness: another player, a villager",
                        "or other NPC, or a tamed pet (the novel's rule). Her masters (the Fool pathway, the Sefirah Castle's owner) are exempt.")
                .define("arrodesNeedsWitness", true);
        ARRODES_LIGHTNING = B.comment("Arrodes punishes a refused or false answer with a real lightning strike.")
                .define("arrodesLightning", true);
        SUN_BROOCH_DAMAGE = B.comment("Sun Brooch: damage per second to undead, demons and evil spirits within ten blocks of its bearer.")
                .defineInRange("sunBroochDamage", 3.0, 0.0, 1000.0);
        SUN_BROOCH_HEAT = B.comment("Sun Brooch: share of your sanity its heat takes per minute while you carry it (1 is all of it).",
                        "It also stops sanity from healing on its own. Half for a Sun Beyonder, double where it is hot. 0 turns the heat off.")
                .defineInRange("sunBroochHeatPerMinute", 0.012, 0.0, 1.0);
        POISON_BOTTLE_RADIUS = B.comment("Biological Poison Bottle: how far its poison spreads, in blocks.")
                .defineInRange("poisonBottleRadius", 10.0, 2.0, 32.0);
        POISON_BOTTLE_DAMAGE = B.comment("Biological Poison Bottle: multiplier on its damage.")
                .defineInRange("poisonBottleDamage", 1.0, 0.0, 100.0);
        POISON_BOTTLE_INFECTION = B.comment("Biological Poison Bottle: minutes of carrying it closed before the first signs of sickness.",
                        "It grows worse at twice and three times that, and kills from five times on. Immunity or the prophylactic prevents it.")
                .defineInRange("poisonBottleInfectionMinutes", 5.0, 0.1, 10000.0);
        SUN_EMBLEM_DAMAGE = B.comment("Mutated Sun Sacred Emblem: least damage per second to undead, demons and evil spirits within 15 blocks, uncovered.",
                        "Those below Sequence 6 (or its equal) lose a 45th of their health a second if that is more, so none lasts a minute.")
                .defineInRange("sunEmblemDamage", 4.0, 0.0, 1000.0);
        SUN_EMBLEM_WORSHIP = B.comment("Mutated Sun Sacred Emblem: minutes in its light until you start to praise the sun. At twice that your mind frays,",
                        "at three times you can no longer cover it. It wears off as slowly. 0 turns this off.")
                .defineInRange("sunEmblemWorshipMinutes", 3.0, 0.0, 10000.0);
        BLOOD_VESSEL_MINUTES = B.comment("Blood Vessel Thief: minutes you have the stolen power.")
                .defineInRange("bloodVesselMinutes", 10.0, 0.1, 10000.0);
        BLOOD_VESSEL_VICTIM_MINUTES = B.comment("Blood Vessel Thief: minutes the one robbed is without it (60 are three days in the world).",
                        "A mob never gets a Tensura skill back.")
                .defineInRange("bloodVesselVictimMinutes", 60.0, 0.0, 10000.0);
        BLOOD_VESSEL_PRICE = B.comment("Blood Vessel Thief: share of your greatest health one theft costs. Half of it all comes back in an hour without the vessel.")
                .defineInRange("bloodVesselPrice", 0.05, 0.0, 0.6);
        BLOOD_VESSEL_SAINT_CHANCE = B.comment("Blood Vessel Thief: chance that it steals from a Saint (Sequence 4, or their equal). Half of it for every Sequence above that; never from a true god.",
                        "When it fails it still costs half the price. 0: Saints and higher always keep what is theirs.")
                .defineInRange("bloodVesselSaintChance", 0.2, 0.0, 1.0);
        BLOOD_VESSEL_THIRST = B.comment("Blood Vessel Thief: share of your greatest health it takes per minute you carry it. It stops at 0.6, and then takes the rest of you.")
                .defineInRange("bloodVesselThirstPerMinute", 0.003, 0.0, 0.6);
        SELENA_SECONDS = B.comment("Saint Selena's Ashes: seconds the box can stay open before its threads turn to you as well. At twice that they bind you",
                        "and do harm. Half as fast for a Beyonder of the Darkness pathway. 0 turns this off.")
                .defineInRange("selenaAshesSeconds", 30.0, 0.0, 100000.0);
        SELENA_HEART_POWER = B.comment("Saint Selena's Ashes: multiplier on what they do to everything in their threads during the minute after you gave your heart.")
                .defineInRange("selenaAshesHeartPower", 1.0, 0.0, 100.0);
        PUPPET_STAGE_SECONDS = B.comment("Antigonus Family Puppet: seconds somebody in its threads is only slowed, and then as many held still, before it plays them.")
                .defineInRange("antigonusPuppetStageSeconds", 5, 1, 3600);
        PUPPET_HOLD_SECONDS = B.comment("Antigonus Family Puppet: seconds until it lets a player go whom nobody taps. A monster it keeps twice as long, a Saint never more than ten.")
                .defineInRange("antigonusPuppetHoldSeconds", 25, 1, 36000);
        PUPPET_BERSERK_SECONDS = B.comment("Antigonus Family Puppet: seconds it can be out of its case before it goes berserk and takes two at a time. 0: never.")
                .defineInRange("antigonusPuppetBerserkSeconds", 180, 0, 360000);
        MIRROR_POWER = B.comment("Spirit Medium's Mirror: multiplier on the harm it does.")
                .defineInRange("spiritMirrorPower", 1.0, 0.0, 100.0);
        MIRROR_GLIMPSE = B.comment("Spirit Medium's Mirror: chance that whoever holds it up to another catches a glimpse as well.")
                .defineInRange("spiritMirrorGlimpse", 0.15, 0.0, 1.0);
        B.pop();

        B.push("castleAura");
        CASTLE_AURA = B.comment("Things kept in the Sefirah Castle (carried there, in a chest there, or in the Gray Fog Vault) take on its aura:",
                        "they wear out slowly and do not burn, help with divination and against it, and the castle's owner can find them.")
                .define("itemsTakeOnTheCastlesAura", true);
        CASTLE_AURA_MINUTES = B.comment("Minutes in the castle until a thing is steeped in its aura. A third of that for the first effects.")
                .defineInRange("minutes", 60, 1, 1000000);
        CASTLE_CLEANSES = B.comment("A steeped characteristic or sealed artifact loses its corruption, and the artifact one of its negative effects",
                        "(never the last one).")
                .define("castleCleanses", true);
        B.pop();

        B.push("sefirahCastle");
        CASTLE_FOG = B.comment("How thick the gray fog in the Sefirah Castle is. 1 is normal, 0 turns it off. Each player's own setting.")
                .defineInRange("fog", 1.0, 0.0, 2.0);
        CASTLE_SIGHTS = B.comment("The castle's sights: the Door of Light, the crimson stars, the signs on the chairs. Each player's own setting.")
                .define("sights", true);
        CASTLE_DIVINATION = B.comment("Inside the castle its owner divines in any world, farther and about far more than elsewhere (Gray Fog Divination).",
                        "Also answers LOTM's own structure, biome and player divination there, which would only search the empty castle.")
                .define("grayFogDivination", true);
        CASTLE_DIVINATION_LIMITS = B.comment("A weak master gets only haze when they divine what is far above their rank (gods, demigods, the rarest things).",
                        "The same question has the same answer until the next day, or until they have advanced.")
                .define("divinationHasLimits", true);
        CASTLE_DIVINATION_COST = B.comment("Multiplier on the spirituality a divination in the castle costs (10 at 1.0). 0 makes it free.")
                .defineInRange("divinationCost", 1.0, 0.0, 100.0);
        CASTLE_DOOR_SEQUENCE = B.comment("From this Sequence on the Door of Light opens on the place the owner last divined. -1: never.")
                .defineInRange("doorOfLightSequence", 2, -1, 9);
        CASTLE_DOOR_COOLDOWN = B.comment("Seconds the Door of Light rests after someone has gone through.")
                .defineInRange("doorOfLightCooldown", 120, 0, 100000);
        DOOR_THREADS = B.comment("The owner can look through the Door of Light at somebody they have divined, and take hold of their Spirit Body Threads from there.")
                .define("doorOfLightThreads", true);
        DOOR_THREADS_SEQUENCE = B.comment("From this Sequence on.")
                .defineInRange("doorOfLightThreadsSequence", 4, 0, 9);
        DOOR_THREADS_REST = B.comment("Seconds until the threads can be used through the Door again.")
                .defineInRange("doorOfLightThreadsRest", 300, 0, 100000);
        COCOONS = B.comment("When the castle's owner dies, a cocoon before the Door of Light opens and they wake in the castle.")
                .define("cocoons", true);
        COCOON_REST = B.comment("Seconds until the next cocoon is ready (8400: seven Minecraft days).")
                .defineInRange("cocoonRest", 8400, 0, 10000000);
        DOOR_MARK = B.comment("From Sequence 1 the castle's owner carries the mark of the Door on their forehead.")
                .define("doorMark", true);
        LORD_THROUGH_DOOR = B.comment("The Lord of Mysteries returns through the Door of Light: it takes Sequence 0, the whole formula, and a dream behind the Door that must be survived.",
                        "Off: at Sequence 1, the moment the formula is complete.")
                .define("lordThroughTheDoor", true);
        DOOR_DREAM_REST = B.comment("Seconds until the Door lets somebody try again who lost themselves in the dream.")
                .defineInRange("doorDreamRest", 600, 0, 1000000);
        DOOR_DREAM_DANGER = B.comment("How fast the dreamer slips away, and how much the Celestial Worthy's touch costs them. 0.5 is gentle, 2 is cruel.")
                .defineInRange("doorDreamDanger", 1.0, 0.0, 10.0);
        TIME_STANDS_STILL = B.comment("When the Lord of Mysteries wakes, time stands still for the whole server for 7 seconds. Nobody can be hurt in it.")
                .define("returnStopsTime", true);
        B.pop();

        B.push("transmigrator");
        PATHWAY_AFTER_RACE = B.comment("LOTM's choice of a pathway is not shown to a new player when they join, but once they have chosen the race Transmigrator.",
                        "Other races then begin without one. Off: LOTM asks everyone at once, as it does by itself.")
                .define("choosePathwayAfterRace", true);
        B.pop();

        B.push("tarotClub");
        CLUB = B.comment("The castle's owner can pull wandering Beyonders above the gray fog, win them over and lead them as a Tarot Club.")
                .define("tarotClub", true);
        CLUB_MEMBERS = B.comment("How many people can sit at the table besides its owner.").defineInRange("members", 10, 1, 20);
        CLUB_COMPANIONS = B.comment("How many members can walk the world with their leader at once.").defineInRange("companions", 3, 0, 10);
        CLUB_BEST_SEQUENCE = B.comment("The strongest stranger the fog can bring. They are always weaker than the castle's owner.")
                .defineInRange("strongestStranger", 5, 1, 9);
        CLUB_ADVANCE_TO = B.comment("The highest Sequence a member can reach with potions you give them.").defineInRange("advanceTo", 3, 1, 9);
        CLUB_PULL_COST = B.comment("Share of your full spirituality it costs to pull someone above the fog.").defineInRange("pullCost", 0.15, 0.0, 1.0);
        CLUB_PULL_SECONDS = B.comment("Seconds before the fog can bring the next one.").defineInRange("pullCooldown", 300, 0, 100000);
        CLUB_JOB_MINUTES = B.comment("Minutes an ordinary task takes. Harder ones take longer, stronger members are faster.")
                .defineInRange("taskMinutes", 10.0, 0.1, 1000.0);
        CLUB_REST_MINUTES = B.comment("Minutes a member needs to recover after being hurt.").defineInRange("recoveryMinutes", 10.0, 0.0, 1000.0);
        CLUB_GATHER_MINUTES = B.comment("Minutes a gathering lasts if nobody ends it. Leaving the castle ends it too.").defineInRange("gatheringMinutes", 10.0, 0.5, 1000.0);
        CLUB_FORCE_TRUST = B.comment("Trust a member loses when they are called to a second gathering on the same day, twice that if they were on a task or hurt.",
                        "Whoever trusts you fully (100) loses none, ever.").defineInRange("forcedGatheringTrust", 8, 0, 100);
        CLUB_FLOCKS = B.comment("Members win believers for you on their own, and strong ones (Sequence 7 and up) get subordinates who help with their tasks.")
                .define("membersLeadTheirOwn", true);
        CLUB_LOSE_CONTROL = B.comment("A member sent after a characteristic that is far beyond them can lose control, and comes back as a monster.")
                .define("membersCanLoseControl", true);
        B.pop();

        B.push("devouring");
        DEVOUR_CHARACTERISTICS = B.comment("Predator, Gluttony and Gourmet eat a Beyonder characteristic held in the main hand (use Predation) and keep",
                        "one of its abilities as a Tensura skill.")
                .define("predationEatsCharacteristics", true);
        DEVOUR_SANITY = B.comment("Multiplier on the sanity that costs. 0 makes it free.")
                .defineInRange("sanityMultiplier", 1.0, 0.0, 10.0);
        B.pop();

        B.push("followers");
        FOLLOWERS_ARE_ANCHORS = B.comment("Everyone you have named (Tensura's naming) is an anchor of your sanity: each holds part of every",
                        "sanity loss back. In full from Sequence 4, half below that rank.")
                .define("namedFollowersAreAnchors", true);
        ANCHOR_STRENGTH = B.comment("Share of a sanity loss one anchor holds back.").defineInRange("anchorStrength", 0.04, 0.0, 1.0);
        ANCHOR_CAP = B.comment("The most all anchors together hold back.").defineInRange("anchorCap", 0.6, 0.0, 0.95);
        ANCHOR_LOSS = B.comment("Sanity torn away when an anchor dies (1 is all of it).").defineInRange("anchorLossOnDeath", 0.03, 0.0, 1.0);
        FOLLOWERS_PRAY = B.comment("Named followers pray to a namer who has an honorific name (Sequence 3 or higher): in danger and at dawn.",
                        "A Sequence 3 hears them within 4000 blocks, from Sequence 2 everywhere.")
                .define("followersPray", true);
        PRAYER_COST = B.comment("Spirituality an answer costs, as a share of the namer's maximum. Going there costs half as much again.")
                .defineInRange("prayerCost", 0.05, 0.0, 0.6);
        PRAYERS_IGNORED = B.comment("So many calls for help left unanswered, and the follower is no anchor until a prayer of theirs is answered.")
                .defineInRange("prayersIgnoredUntilFaithIsLost", 3, 1, 100);
        NAMING_STARTS_PATHWAY = B.comment("A Beyonder who gives a monster the strongest name starts it on their own pathway at Sequence 9.",
                        "It grows while its namer does, two Sequences behind.")
                .define("namingStartsPathway", true);
        NAMING_CHANCE = B.comment("The chance that the strongest name does start a pathway. Otherwise the follower has only the name, and nothing is paid for a pathway.",
                        "You can raise any follower of yours yourself: right click them with a potion.")
                .defineInRange("namingPathwayChance", 0.5, 0.0, 1.0);
        NAMING_MIN_SEQUENCE = B.comment("The namer must have reached this Sequence (or a lower number).")
                .defineInRange("namingRequiredSequence", 7, 0, 9);
        NAMING_SPIRITUALITY = B.comment("Spirituality it costs, as a share of the namer's maximum.")
                .defineInRange("namingSpiritualityCost", 0.3, 0.0, 1.0);
        NAMING_MAGICULES = B.comment("Extra magicules it costs, as a share of the naming's own cost (only when the pools are separate,",
                        "mergeSpiritualityAndMagicules = false; otherwise the spirituality already comes out of them).")
                .defineInRange("namingExtraMagicules", 0.2, 0.0, 10.0);
        NAMED_MAX_SEQUENCE = B.comment("The highest Sequence (lowest number) a named monster can grow to.")
                .defineInRange("namedMaxSequence", 5, 0, 9);
        NAMED_GROWTH_MINUTES = B.comment("Minutes a named monster needs between two Sequences.")
                .defineInRange("namedGrowthMinutes", 20.0, 0.1, 10_000.0);
        AWAKENING_IS_RITUAL = B.comment("Becoming a True Demon Lord or True Hero digests your potion fully, restores sanity and spirituality,",
                        "and makes your next advancement certain to succeed.")
                .define("awakeningIsRitual", true);
        B.pop();

        B.push("labyrinth");
        LABYRINTH = B.comment("The gates in the ruins lead into the labyrinth.")
                .define("labyrinth", true);
        LABYRINTH_SPARES = B.comment("Whoever dies in the labyrinth wakes at its entrance with everything they carry. Losing control still kills.")
                .define("labyrinthSpares", true);
        LABYRINTH_REST_DAYS = B.comment("Game days after the Sleeper's death until the next visitor finds a new labyrinth.")
                .defineInRange("labyrinthRestDays", 7, 0, 1000);
        LABYRINTH_SLEEPER = B.comment("The Sequence of the Sleeper at the bottom. The reward for its death goes up to the same Sequence.")
                .defineInRange("labyrinthSleeperSequence", 5, 0, 9);
        LABYRINTH_STRENGTH = B.comment("How strong the creatures in the labyrinth are, measured by whoever walks into their room. Not for cultists and the Sleeper:",
                        "they have the strength of their Sequence.")
                .defineInRange("labyrinthStrength", 1.0, 0.1, 100.0);
        LABYRINTH_ARTIFACT_CHANCE = B.comment("The chance of a sealed artifact: half of it in a chest on the fourth floor, twice as much after the Sleeper's death.")
                .defineInRange("labyrinthArtifactChance", 0.1, 0.0, 0.5);
        B.pop();
        B.push("colossus");
        COLOSSUS_REWARD = B.comment("The first victory over the Elemental Colossus also gives the formula of your next potion, or its main",
                        "ingredient if you carry the formula. Without a pathway you find a Sequence 9 formula.")
                .define("colossusReward", true);
        COLOSSUS_BEST_SEQUENCE = B.comment("The highest Sequence (lowest number) it gives a formula or main ingredient for. Beyond it there are only the lesser ingredients.")
                .defineInRange("colossusBestSequence", 5, 0, 9);
        COLOSSUS_ARTIFACT_CHANCE = B.comment("The chance that a sealed artifact lies beside it.")
                .defineInRange("colossusArtifactChance", 0.1, 0.0, 1.0);
        B.pop();

        B.push("losingControl");
        CUTSCENES = B.comment("Losing control (8 s) and opening a Divine Kingdom (10 s) play as a cutscene for the player they happen to. Escape or space skips it.")
                .define("cutscenes", true);
        LOST_CONTROL_BOSS = B.comment("A Beyonder who dies of losing control (no sanity left, a failed potion, too much corruption)",
                        "gets up again as a boss that holds their characteristic. Not on Peaceful.")
                .define("losingControlMakesABoss", true);
        LOST_CONTROL_VARIANTS = B.comment("What it turns into depends on its pathway (Sequence 9-5): a heap of eyes, a beast, worms, a bloom, a hollow thing.",
                        "Off: always the body with limbs out of its back.")
                .define("variants", true);
        LOST_CONTROL_NPC_CHANCE = B.comment("Chance that a Beyonder NPC who loses control becomes one (players always do).")
                .defineInRange("npcChance", 0.5, 0.0, 1.0);
        LOST_CONTROL_HEALTH = B.comment("Its health, as a multiple of a Beyonder NPC of the same Sequence.")
                .defineInRange("healthMultiplier", 2.5, 1.0, 100.0);
        LOST_CONTROL_DAMAGE = B.comment("Its damage, as a multiple of a Beyonder NPC of the same Sequence.")
                .defineInRange("damageMultiplier", 1.2, 1.0, 100.0);
        B.pop();
    }

    public static final ModConfigSpec SPEC = B.build();

    private BridgeConfig() {}
}
