package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which Tensura skills match a LOTM pathway's Sequence (from the novel's descriptions of each Sequence).
 * Only Common and Extra skills, magic and battlewill arts: Unique and Ultimate skills stay rare.
 *  - Reaching a Sequence grants its skills (PlayerLink.grantSequenceRewards); Beyonder NPCs get them too.
 *  - Using one of your pathway's skills is a small extra acting bonus: it digests a little potion directly.
 *    It is not one of LOTM's acting tasks, so it never counts as missed acting and is never required.
 */
public final class PathwayKinship {

    /** Every pathway, Sequence 9 to 0. Format: pathway/sequence=skill. */
    public static final List<String> DEFAULT_REWARDS = build(
            "fool",
            "9:sage,danger_sense", "8:strengthen_body,ultra_instinct,instant_move", "7:flame_manipulation,wind_gust,fire_ball",
            "6:mirage,confusion", "5:sticky_steel_thread,demon_marionette", "4:body_double,shadow_motion",
            "3:thought_communication,weather_manipulation,freeze", "2:law_manipulation,heavenly_eye",
            "1:spatial_manipulation,molecular_manipulation", "0:weather_domination,all_seeing_eye",
            "error",
            "9:analytical_appraisal,strengthen_body", "8:coercion,confusion", "7:thought_acceleration,analyze",
            "6:chant_annulment,magic_jamming", "5:hypnos,sleep_mist", "4:possession_magic,body_double",
            "3:mirage,mental_crush", "2:law_manipulation", "1:ultraspeed_regeneration", "0:heavenly_eye,all_seeing_eye",
            "door",
            "9:mana_manipulation,escape", "8:lightning_manipulation,wind_manipulation,sound_manipulation",
            "7:magic_jamming,clairvoyance", "6:analytical_appraisal,analyze", "5:spatial_motion,teleport,warp_portal",
            "4:spatial_manipulation,spatial_storage,invisible", "3:spatial_domination,dimension_cutter",
            "2:heavenly_eye,magic_space_transform,gate", "1:multilayer_barrier,swipe", "0:all_seeing_eye",
            "visionary",
            "9:snake_eye,analytical_appraisal", "8:telepathy,thought_communication", "7:thought_acceleration,recovery",
            "6:hypnos,confusion", "5:sleep_mist,mirage", "4:dominate,coercion", "3:mental_crush,magic_aura",
            "2:all_seeing_eye", "1:law_manipulation", "0:majesty",
            "sun",
            "9:sound_manipulation,strength_aspectual", "8:light,magic_light_transform", "7:sacred_haki,solar_beam,healing",
            "6:protection,reinforcement", "5:solar_wave,healing_rain", "4:solar_flare,multilayer_barrier",
            "3:majesty,solar_rain", "2:hero_haki", "1:infinite_regeneration", "0:flame_domination",
            "tyrant",
            "9:strength,hydraulic_propulsion,water_blade", "8:strengthen_body,heavy_slash",
            "7:water_manipulation,water_current_control,wind_manipulation", "6:wind_blade,tornado_blade",
            "5:sound_manipulation,water_cutter", "4:lightning_manipulation,thunder_lance,weather_manipulation",
            "3:water_domination,thunder_rain", "2:weather_domination,lightning_domination", "1:black_lightning,thunder_orb",
            "0:wind_domination,megiddo",
            "white_tower",
            "9:sage", "8:thought_acceleration,analyze", "7:sense_heat_source,search_enemy",
            "6:mana_manipulation,fire_ball,icicle_lance", "5:chant_annulment,magic_barrier,thunder",
            "4:clairvoyance,magic_jamming", "3:analytical_appraisal,explosion", "2:all_seeing_eye", "1:heavenly_eye",
            "0:law_manipulation",
            "hanged_man",
            "9:mana_manipulation,curse", "8:sense_soundwave,telepathy", "7:shadow_motion,darkness,formhide",
            "6:corrosion,shadow_bind", "5:create_lesser_undead,possession_magic", "4:magic_darkness_transform,dark_cube",
            "3:darkness_cannon,create_greater_undead", "2:true_darkness,curse_bind", "1:demon_lord_haki", "0:mortal_fear",
            "darkness",
            "9:farsight,strengthen_body", "8:sound_manipulation,sleep_mist", "7:hypnos,darkness", "6:recovery,shadow_bind",
            "5:summon_daemon,shadow_motion", "4:dark_cube,haki", "3:mortal_fear,darkness_cannon",
            "2:invisible,magic_jamming", "1:true_darkness", "0:demon_lord_haki",
            "death",
            "9:corrosion,magic_sense", "8:earth_manipulation,strength", "7:telepathy,possession_magic",
            "6:create_lesser_undead,curse", "5:gate,shadow_bind", "4:self_regeneration,ultraspeed_regeneration",
            "3:create_greater_undead,curse_bind", "2:mortal_fear,death_march_dance", "1:infinite_regeneration", "0:majesty",
            "twilight_giant",
            "9:strength,battlewill,aura_slash", "8:roaring_lion_punch,earthshatter_kick",
            "7:aura_sword,heavy_slash,five_petals_thrust", "6:aura_shield,solar_beam", "5:multilayer_barrier,diamond_path",
            "4:ogre_sword_guillotine,haki", "3:steel_strength,eight_petals_flash", "2:hero_haki,ogre_sword_cannon",
            "1:violent_break", "0:majesty",
            "demoness",
            "9:formhide,poison", "8:coercion,confusion", "7:black_flame,freeze,icicle_lance", "6:hypnos,mirage",
            "5:paralysis,curse,corrosion", "4:mortal_fear,ice_blizzard", "3:ultraspeed_regeneration",
            "2:blizzard,black_lightning", "1:demon_lord_haki", "0:infinite_regeneration",
            "red_priest",
            "9:sense_heat_source,farsight", "8:voice_cannon,coercion", "7:flame_manipulation,fire_ball,fire_bolt",
            "6:thought_acceleration,analytical_appraisal", "5:ogre_flame,five_petals_thrust",
            "4:steel_strength,flame_wall,haki", "3:hellfire,fire_storm", "2:weather_manipulation,weather_domination",
            "1:hero_haki", "0:flame_domination",
            "hermit",
            "9:mana_manipulation,analyze", "8:strength_aspectual,magic_bullet", "7:fire_ball,icicle_lance,wind_cutter",
            "6:chant_annulment,magic_barrier", "5:thunder,clairvoyance", "4:magic_jamming,explosion", "3:heavenly_eye",
            "2:sage,maximum_magic_bullet", "1:chain_explosion", "0:law_manipulation",
            "paragon",
            "9:analytical_appraisal,sage", "8:earth_manipulation,farsight", "7:analyze,snake_eye",
            "6:earth_wall,reinforcement", "5:gravity_manipulation,clairvoyance", "4:molecular_manipulation,acid_shell",
            "3:mana_manipulation,magic_barrier,chain_explosion", "2:reinforced_barrier,gravity_domination",
            "1:solar_flare", "0:law_manipulation",
            "wheel_of_fortune",
            "9:danger_sense,ultra_instinct", "8:thought_acceleration,analyze", "7:escape,protection",
            "6:paralysis,curse", "5:strength_aspectual,agility", "4:curse_bind,confusion",
            "3:spatial_motion,chain_explosion", "2:heavenly_eye", "1:snake_eye,ultraspeed_regeneration",
            "0:law_manipulation",
            "mother",
            "9:earth_manipulation", "8:healing,antidote", "7:recovery,earth_wall,healing_rain", "6:analytical_appraisal,poison",
            "5:earth_spikes,mud_hand", "4:molecular_manipulation,full_recovery", "3:earth_jail,curse",
            "2:earth_domination,earth_storm", "1:infinite_regeneration", "0:magma_surge",
            "moon",
            "9:antidote,poison", "8:summon_hound_dog,coercion", "7:self_regeneration,flight", "6:healing,acid_shell",
            "5:ultraspeed_regeneration,magic_aura", "4:summon_basilisk,curse", "3:summon_daemon,summon_otherworlder",
            "2:full_recovery", "1:majesty", "0:infinite_regeneration",
            "abyss",
            "9:formhide,strength", "8:strengthen_body,poison", "7:heavy_slash,sense_heat_source",
            "6:black_flame,flame_manipulation", "5:coercion,mental_crush", "4:hellfire,corrosion",
            "3:voice_cannon,curse_bind", "2:flame_domination", "1:demon_lord_haki", "0:mortal_fear",
            "chained",
            "9:strength,aura_shield", "8:strengthen_body", "7:godwolf_sense,roaring_lion_punch",
            "6:self_regeneration,corrosion", "5:formhide,shadow_motion", "4:body_double",
            "3:magic_jamming,chant_annulment", "2:curse_bind,mortal_fear", "1:infinite_regeneration", "0:demon_lord_haki",
            "black_emperor",
            "9:coercion,analytical_appraisal", "8:strengthen_body,roaring_lion_punch", "7:confusion,burden",
            "6:corrosion,curse", "5:magic_jamming,confusion", "4:gravity_manipulation,demon_dominate",
            "3:chain_explosion,black_lightning", "2:gravity_domination", "1:law_manipulation", "0:majesty,mortal_fear",
            "justiciar",
            "9:coercion,haki", "8:aura_slash,search_enemy", "7:mental_crush,analyze", "6:earth_lock,chant_annulment",
            "5:aura_sword,sacred_haki", "4:dominate,anti_magic_area", "3:magic_jamming,thunder_lance",
            "2:law_manipulation", "1:hero_haki", "0:majesty");

    private static List<String> build(String... parts) {
        List<String> out = new ArrayList<>();
        String pathway = null;
        for (String part : parts) {
            int colon = part.indexOf(':');
            if (colon < 0) {
                pathway = part;
                continue;
            }
            String seq = part.substring(0, colon);
            for (String skill : part.substring(colon + 1).split(",")) out.add(pathway + "/" + seq + "=tensura:" + skill);
        }
        return List.copyOf(out);
    }

    public record Reward(String pathway, int sequence, String skill) {}

    public static List<Reward> rewards() {
        List<Reward> out = new ArrayList<>();
        for (String entry : BridgeConfig.PATHWAY_SKILL_REWARDS.get()) {
            int slash = entry.indexOf('/'), eq = entry.indexOf('=');
            if (slash < 1 || eq < slash + 2) continue;
            try {
                out.add(new Reward(entry.substring(0, slash), Integer.parseInt(entry.substring(slash + 1, eq)), entry.substring(eq + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** Rewards for one pathway up to (and including) this Sequence. */
    public static List<Reward> rewardsFor(String pathway, int sequence) {
        List<Reward> out = new ArrayList<>();
        for (Reward r : rewards()) {
            if (r.pathway().equals(pathway) && sequence <= r.sequence()) out.add(r);
        }
        return out;
    }

    /** Unique, Ultimate and racial (Intrinsic) skills are never handed out for a Sequence. */
    public static boolean grantable(ManasSkill skill) {
        if (!(skill instanceof Skill s)) return true; // magic, battlewill arts, resistances
        return switch (s.getType()) {
            case UNIQUE, ULTIMATE, INTRINSIC -> false;
            default -> true;
        };
    }

    public static ManasSkill skill(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : SkillAPI.getSkillRegistry().get(rl);
    }

    // ---- Acting bonus ---------------------------------------------------------------------------

    /** Digestion for using a skill of your current Sequence, and of an earlier Sequence of your pathway. */
    private static final float CURRENT_AMOUNT = 0.006f;
    private static final float EARLIER_AMOUNT = 0.0025f;
    private static final long COOLDOWN_TICKS = 20 * 20;
    private static final Map<UUID, Map<String, Long>> COOLDOWNS = new ConcurrentHashMap<>();

    /** A Tensura skill was used: if it is one of your pathway's, digest a little. Returns the amount digested. */
    public static float onSkillUsed(Player player, ResourceLocation skill) {
        if (skill == null || player.level().isClientSide() || !BeyonderData.isBeyonder(player)) return 0;
        if (!BridgeConfig.TENSURA_SKILLS_COUNT_AS_ACTING.get()) return 0;
        String pathway = BeyonderData.getPathway(player);
        int seq = BeyonderData.getSequence(player);
        String id = skill.toString();
        float amount = 0;
        for (Reward r : rewardsFor(pathway, seq)) {
            if (!r.skill().equals(id)) continue;
            amount = Math.max(amount, r.sequence() == seq ? CURRENT_AMOUNT : EARLIER_AMOUNT);
        }
        if (amount <= 0) return 0;
        long now = player.level().getGameTime();
        Map<String, Long> cds = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
        Long until = cds.get(id);
        if (until != null && until > now) return 0;
        cds.put(id, now + COOLDOWN_TICKS);
        amount *= BridgeConfig.TENSURA_ACTING_MULTIPLIER.get().floatValue();
        BeyonderData.digest(player, amount, true);
        return amount;
    }

    public static void forget(UUID player) {
        COOLDOWNS.remove(player);
    }

    /** Every Tensura skill any pathway is given, for tests. */
    public static Set<String> allSkills() {
        Set<String> out = new LinkedHashSet<>();
        for (Reward r : rewards()) out.add(r.skill());
        return out;
    }

    /** True if this being would get the skill from its pathway (used for NPC grants and tests). */
    public static boolean isPathwaySkill(LivingEntity entity, String id) {
        if (!BeyonderData.isBeyonder(entity)) return false;
        for (Reward r : rewardsFor(BeyonderData.getPathway(entity), BeyonderData.getSequence(entity))) {
            if (r.skill().equals(id)) return true;
        }
        return false;
    }

    private PathwayKinship() {}
}
