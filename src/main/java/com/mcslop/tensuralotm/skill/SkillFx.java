package com.mcslop.tensuralotm.skill;

import de.jakob.lotm.network.PacketHandler;
import de.jakob.lotm.network.packets.toClient.CameraShakePacket;
import de.jakob.lotm.network.packets.toClient.RingEffectPacket;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.data.PathwayInfos;
import de.jakob.lotm.util.helper.FxHandler;
import de.jakob.lotm.util.scheduling.ServerScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * How the bridge's own powers look and sound. The pictures are LOTMCraft's effects, played by name; only ones that end by
 * themselves are used. Everything here is for show: nothing is hurt, moved or changed. (The Lord of Mysteries' authorities
 * keep theirs in LordOfMysteriesSkill; a LOTM ability cast as a Tensura skill brings its own.)
 */
public final class SkillFx {
    private SkillFx() {}

    /** Creatures that get an effect of their own in one cast; a crowd beyond that would only cost frames. */
    private static final int CROWD = 14;

    private record Voice(SoundEvent sound, float volume, float pitch) {}

    /**
     * @param wave  rolls out from the caster's feet, {@code size} times its authored size per 16 blocks of reach
     * @param body  on the caster
     * @param foe   on each enemy
     * @param ally  on each ally, or null
     * @param shake how hard the ground shakes
     */
    private record Look(String wave, double size, String body, String foe, String ally, float shake, Voice... voices) {}

    private static Voice voice(SoundEvent sound, double volume, double pitch) {
        return new Voice(sound, (float) volume, (float) pitch);
    }

    private static final Map<String, Look> AUTHORITY = Map.ofEntries(
            Map.entry("fool", new Look("deceit_wave", 0.9, "hermit_fade", "deceit_threads", null, 0,
                    voice(SoundEvents.ILLUSIONER_PREPARE_MIRROR, 2, 0.6), voice(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2, 0.5))),
            Map.entry("error", new Look("force_claim", 1.4, "time_loophole", "authority_theft", null, 0,
                    voice(SoundEvents.BELL_RESONATE, 1.6, 1.9), voice(SoundEvents.ENDER_EYE_DEATH, 2, 0.6))),
            Map.entry("door", new Look("hermit_star_dome_form", 2, "teleport_depart", "teleport_depart", null, 0.4f,
                    voice(SoundEvents.PORTAL_TRIGGER, 0.6, 1.7), voice(SoundEvents.IRON_DOOR_OPEN, 2, 0.5))),
            Map.entry("visionary", new Look("dream_arrive", 2.2, "hermit_secret_voice", "frenzy_mark", null, 0,
                    voice(SoundEvents.ELDER_GUARDIAN_CURSE, 0.8, 1.6), voice(SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 2, 0.5))),
            Map.entry("sun", new Look("light_of_holiness", 1, "solar_form_ignite", "purification_strike", "healing", 0.5f,
                    voice(SoundEvents.BEACON_ACTIVATE, 2, 1.5), voice(SoundEvents.FIRECHARGE_USE, 2, 0.6))),
            Map.entry("tyrant", new Look("hermit_storm", 1.8, "wind_boost", "hermit_thunder_strike", null, 1.6f,
                    voice(SoundEvents.TRIDENT_THUNDER.value(), 3, 0.7), voice(SoundEvents.LIGHTNING_BOLT_THUNDER, 3, 0.8))),
            Map.entry("darkness", new Look("darkness_birth", 2.6, "shadow_lurk_exit", "shadow_lurk_enter", null, 0.4f,
                    voice(SoundEvents.WARDEN_HEARTBEAT, 3, 0.6), voice(SoundEvents.SCULK_SHRIEKER_SHRIEK, 1, 0.5))),
            Map.entry("wheel_of_fortune", new Look("fate_threads", 2, "light_cone_dice", "fate_steal", null, 0,
                    voice(SoundEvents.NOTE_BLOCK_CHIME.value(), 2, 0.6), voice(SoundEvents.ENCHANTMENT_TABLE_USE, 2, 0.7))),
            Map.entry("abyss", new Look("abyss_pillars", 0.45, "depravation_burst", "poison_threads_hit_black", null, 1,
                    voice(SoundEvents.WITHER_AMBIENT, 1.5, 0.5), voice(SoundEvents.SOUL_ESCAPE.value(), 3, 0.5))),
            Map.entry("mother", new Look("burst_of_plants", 2.4, "nature_emerge", "plant_ensnare", "giving_life", 0.4f,
                    voice(SoundEvents.ROOTED_DIRT_BREAK, 3, 0.5), voice(SoundEvents.BEE_LOOP, 1.5, 0.6))),
            Map.entry("demoness", new Look("black_flame_wave", 2, "headless_bride_curse", "soul_rip", null, 0.5f,
                    voice(SoundEvents.WITCH_CELEBRATE, 1.5, 0.6), voice(SoundEvents.GLASS_BREAK, 2, 0.5))),
            Map.entry("red_priest", new Look("flame_wave_red", 2.2, "sword_eruption_red", "fire_raven_burst_crimson", "holy_song_blessed_courage", 1,
                    voice(SoundEvents.RAID_HORN.value(), 24, 0.9), voice(SoundEvents.BLAZE_SHOOT, 2, 0.5))),
            Map.entry("justiciar", new Look("jurisdiction_establish", 1.2, "notary_decree", "trial_mark", null, 0.8f,
                    voice(SoundEvents.BELL_BLOCK, 3, 0.5), voice(SoundEvents.ANVIL_LAND, 1, 0.5))));

    // ---- Uniqueness ------------------------------------------------------------------------------------------------------

    /** A Uniqueness' authority goes out: the wave, then each enemy struck as it reaches them, then the allies. */
    static void authority(ServerPlayer p, String pathway, double radius, List<LivingEntity> foes, List<LivingEntity> allies) {
        Look look = AUTHORITY.get(pathway);
        if (look == null) return;
        ServerLevel level = p.serverLevel();
        play(level, look.wave, p.position().add(0, 0.1, 0), look.size * radius / 16);
        FxHandler.playOnBody(level, look.body, p);
        wave(level, p.position(), radius, 24, color(pathway));
        voices(level, p.position(), look.voices);
        if (look.shake > 0) shake(level, p.position(), radius + 16, look.shake, 14);
        Vec3 from = p.position();
        for (LivingEntity f : some(foes)) {
            Vec3 at = f.position();                                  // some are gone from there by the time the wave arrives
            double scale = FxHandler.bodyScale(f);
            boolean atFeet = look.foe.equals("plant_ensnare") || look.foe.equals("hermit_thunder_strike") || look.foe.startsWith("teleport") || look.foe.startsWith("shadow");
            double up = atFeet ? 0.05 : look.foe.endsWith("_mark") ? f.getBbHeight() : f.getBbHeight() * 0.5;
            after(level, (int) (from.distanceTo(at) / radius * 10), () -> FxHandler.play(level, look.foe, at.add(0, up, 0), scale));
        }
        if (look.ally != null) for (LivingEntity a : some(allies)) FxHandler.playOnBody(level, look.ally, a);
    }

    /** Where the Door's exiles come out. */
    static void arrival(ServerLevel level, LivingEntity e) {
        FxHandler.play(level, "teleport_arrive", e.position(), FxHandler.bodyScale(e));
        sound(level, e.position(), SoundEvents.ENDERMAN_TELEPORT, 1, 0.5);
    }

    /** Godhood: the holder's mythical form stands behind them for a moment. */
    static void godhood(ServerPlayer p, String pathway, double radius, List<LivingEntity> feared) {
        ServerLevel level = p.serverLevel();
        FxHandler.playAtFeet(level, "mythical_form_" + pathway, p, 1.6);
        FxHandler.playOnBody(level, "awe", p);
        wave(level, p.position(), radius, 30, color(pathway));
        after(level, 8, () -> wave(level, p.position(), radius, 30, 0xffe9a8));
        shake(level, p.position(), radius + 8, 1.4f, 25);
        sound(level, p.position(), SoundEvents.WARDEN_ROAR, 2, 0.8);
        sound(level, p.position(), SoundEvents.BELL_RESONATE, 2, 0.5);
        for (LivingEntity f : some(feared)) FxHandler.playOnEntity(level, "awe_mark", f, 0.4, FxHandler.bodyScale(f));
    }

    static void relic(ServerPlayer p, String pathway, boolean shown) {
        ServerLevel level = p.serverLevel();
        FxHandler.playOnBody(level, shown ? "miracle_effect" : "hermit_fade", p);
        wave(level, p.position(), 3, 12, color(pathway));
        sound(level, p.position(), shown ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.BEACON_DEACTIVATE, 1, 1.5);
    }

    /** A killing blow breaks on the Uniqueness. */
    static void indestructible(ServerPlayer p, String pathway) {
        ServerLevel level = p.serverLevel();
        FxHandler.playOnBody(level, "hermit_amber_shatter", p);
        if (AUTHORITY.containsKey(pathway)) FxHandler.playAtFeet(level, "mythical_form_" + pathway, p);
        wave(level, p.position(), 10, 14, color(pathway));
        shake(level, p.position(), 24, 2f, 15);
        sound(level, p.position(), SoundEvents.TOTEM_USE, 1.5, 0.7);
        sound(level, p.position(), SoundEvents.SHIELD_BREAK, 2, 0.5);
    }

    // ---- Sefirah Castle ----------------------------------------------------------------------------------------------------
    private static final int FOG = 0xb4b9c8, CRIMSON = 0xc0302b;

    static void veil(ServerPlayer p, boolean on) {
        ServerLevel level = p.serverLevel();
        FxHandler.playOnBody(level, on ? "hermit_star_form" : "hermit_star_fade", p);
        fog(level, p.position(), on ? 70 : 30, 1.1);
        wave(level, p.position(), 4, 20, FOG);
        sound(level, p.position(), on ? SoundEvents.SOUL_ESCAPE.value() : SoundEvents.FIRE_EXTINGUISH, 1.5, on ? 0.6 : 0.5);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5, on ? 0.6 : 1.2);
    }

    /** Somebody reached for the veiled one's luck and found fog. */
    static void veilHeld(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) return;
        FxHandler.playOnBody(level, "hermit_barrier_ripple", target);
        fog(level, target.position(), 16, 0.7);
        sound(level, target.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1.5, 0.5);
    }

    static void vault(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 ahead = p.getEyePosition().add(p.getLookAngle().scale(1.6)).subtract(0, 0.4, 0);
        FxHandler.play(level, "hermit_retrieve", ahead, 1);
        fog(level, ahead.subtract(0, 1, 0), 30, 0.5);
        sound(level, p.position(), SoundEvents.ENDER_CHEST_OPEN, 0.8, 0.5);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.5, 0.5);
    }

    /** The gift goes up into the fog and comes down to whoever it was meant for. */
    static void bestow(ServerPlayer from, LivingEntity to) {
        ServerLevel level = from.serverLevel();
        FxHandler.playOnBody(level, "hermit_retrieve", from);
        if (to.level() == level) FxHandler.playBeam(level, "gift_beam", FxHandler.chest(from), FxHandler.chest(to));
        if (!(to.level() instanceof ServerLevel there)) return;
        after(there, 6, () -> {
            FxHandler.play(there, "sacrifice_return", to.position(), FxHandler.bodyScale(to));
            FxHandler.playOnBody(there, "gift", to);
            fog(there, to.position(), 40, 0.8);
            sound(there, to.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.6);
            sound(there, to.position(), SoundEvents.BEACON_POWER_SELECT, 0.6, 1.8);
        });
    }

    /** An astral projection rises from the one looked at. Only the gazer sees it: the gaze is secret. */
    static void gaze(ServerPlayer p, LivingEntity target, boolean hidden) {
        FxHandler.playAtHeadFor(p, "hermit_sigil_white", p);
        FxHandler.playFor(p, hidden ? "hermit_barrier_ripple" : "hermit_portrait", target.position().add(0, target.getBbHeight() * (hidden ? 0.5 : 1.25), 0), FxHandler.bodyScale(target));
        PathwayInfos info = BeyonderData.isBeyonder(target) && !hidden ? BeyonderData.pathwayInfos.get(BeyonderData.getPathway(target)) : null;
        PacketHandler.sendToPlayer(p, ring(target.position(), 2.2, 24, info == null ? FOG : info.color()));
        heard(p, hidden ? SoundEvents.SHIELD_BLOCK : SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, hidden ? 0.5f : 0.7f);
        heard(p, SoundEvents.SPYGLASS_USE, 1.5f, 0.5f);
    }

    /** Crimson Stars: a star map turns at the owner's feet, and a red beam points to each person found. */
    static void stars(ServerPlayer p, List<ServerPlayer> found) {
        FxHandler.playFor(p, "hermit_scrying", p.position().add(0, 0.1, 0), 1.6);
        FxHandler.playFor(p, "aura_sense_pulse", p.position(), 1);
        PacketHandler.sendToPlayer(p, ring(p.position(), 40, 50, CRIMSON));
        heard(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 2, 0.5f);
        heard(p, SoundEvents.RESPAWN_ANCHOR_AMBIENT, 1.5f, 1.6f);
        Vec3 eye = p.getEyePosition();
        for (ServerPlayer other : found.subList(0, Math.min(8, found.size()))) {
            Vec3 way = other.getEyePosition().subtract(eye);
            Vec3 dir = way.normalize();
            for (int i = 4; i < Math.min(28, way.length()); i++) {
                Vec3 at = eye.add(dir.scale(i));
                p.serverLevel().sendParticles(p, i % 4 == 0 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.END_ROD, true, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.001);
            }
        }
    }

    static void kingdom(ServerPlayer p, double radius) {
        ServerLevel level = p.serverLevel();
        Vec3 c = p.position();
        FxHandler.play(level, "divine_kingdom_rise", c.add(0, 0.05, 0), radius / 20);
        FxHandler.playOnBody(level, "miracle_invoke", p);
        for (int i = 0; i < 3; i++) after(level, i * 8, () -> wave(level, c, radius, 30, FOG));
        fog(level, c, 160, radius / 3);
        shake(level, c, radius + 16, 1f, 30);
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 2, 0.5);
        sound(level, c, SoundEvents.END_PORTAL_SPAWN, 0.6, 1.6);
        sound(level, c, SoundEvents.BELL_RESONATE, 2, 0.6);
    }

    /** Every two seconds while the kingdom stands: its edge, and fog lying on its floor. */
    static void kingdomStands(ServerLevel level, Vec3 c, double radius) {
        PacketHandler.sendToNearbyPlayers(ring(c, radius, 40, FOG), level, c, 64);
        fog(level, c, 40, radius / 2.5);
    }

    static void kingdomFalls(ServerLevel level, Vec3 c, double radius) {
        FxHandler.play(level, "hermit_star_dome_fade", c, radius / 6);
        sound(level, c, SoundEvents.BEACON_DEACTIVATE, 2, 0.5);
    }

    // ---- the rest -----------------------------------------------------------------------------------------------------------

    /** A passive switched on or off in the skill menu: a glimmer in its pathway's colour, for its owner's eyes. */
    static void passive(ServerPlayer p, boolean on) {
        FxHandler.playFor(p, on ? "hermit_sigil_violet" : "hermit_fade", p.position().add(0, 1, 0), 0.8);
        PacketHandler.sendToPlayer(p, ring(p.position(), 2, 14, BeyonderData.isBeyonder(p) ? color(BeyonderData.getPathway(p)) : 0xa080d0));
        heard(p, on ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_FALL, 0.9f, on ? 1.4f : 0.7f);
    }

    /** Predator swallows a characteristic. */
    public static void devour(ServerPlayer p, String pathway) {
        ServerLevel level = p.serverLevel();
        FxHandler.playAtFeet(level, "devour_engulf", p);
        wave(level, p.position(), 5, 16, color(pathway));
        after(level, 12, () -> {
            FxHandler.play(level, "devour_absorb", p.position(), FxHandler.bodyScale(p));
            FxHandler.playOnBody(level, "characteristic_theft", p);
            sound(level, p.position(), SoundEvents.SOUL_ESCAPE.value(), 2, 0.6);
        });
    }

    /** A skill is torn out of its owner and crosses over to the thief. */
    public static void theft(LivingEntity thief, LivingEntity victim) {
        if (!(thief.level() instanceof ServerLevel level) || victim.level() != level) return;
        FxHandler.playOnEntity(level, "characteristic_theft", victim, victim.getBbHeight() * 0.5 - victim.getEyeHeight(), FxHandler.bodyScale(victim));
        FxHandler.playBeam(level, "gift_beam", FxHandler.chest(victim), FxHandler.chest(thief));
        sound(level, victim.position(), SoundEvents.ENDER_EYE_DEATH, 1.2, 0.8);
    }

    /** The World's Voice names a hero or a demon lord. */
    public static void awakening(ServerPlayer p, boolean hero) {
        ServerLevel level = p.serverLevel();
        int colour = hero ? 0xffe08a : 0x9a2be0;
        FxHandler.play(level, hero ? "light_of_holiness" : "darkness_birth", p.position().add(0, hero ? 2 : 0.1, 0), hero ? 1 : 2);
        FxHandler.playAtFeet(level, hero ? "holy_oath_start" : "depravation_burst", p);
        for (int i = 0; i < 4; i++) after(level, i * 10, () -> wave(level, p.position(), 32, 30, colour));
        shake(level, p.position(), 64, 1.6f, 40);
        sound(level, p.position(), hero ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.WITHER_SPAWN, hero ? 3 : 1, hero ? 0.8 : 0.7);
        sound(level, p.position(), SoundEvents.BELL_RESONATE, 3, 0.5);
    }

    /** Waking as one of the gray fog's line. */
    public static void grayFog(ServerPlayer p, int tier) {
        ServerLevel level = p.serverLevel();
        FxHandler.play(level, tier == 0 ? "dream_arrive" : "divine_kingdom_rise", p.position().add(0, 0.1, 0), tier == 0 ? 1.2 : 0.8);
        FxHandler.playOnBody(level, "hermit_star_form", p);
        fog(level, p.position(), 120, 3);
        wave(level, p.position(), 12 + 8 * tier, 40, FOG);
        sound(level, p.position(), SoundEvents.BELL_RESONATE, 2, 0.5);
        sound(level, p.position(), SoundEvents.SOUL_ESCAPE.value(), 3, 0.5);
    }

    /** A named follower starts on the pathway, or takes a step along it. */
    public static void follower(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        FxHandler.playOnBody(level, "hermit_insight_crit", e);
        FxHandler.playAtFeet(level, "nature_merge", e);
        wave(level, e.position(), 4, 18, color(BeyonderData.getPathway(e)));
    }

    // ---- tools -------------------------------------------------------------------------------------------------------------
    private static List<LivingEntity> some(List<LivingEntity> all) {
        return all.size() <= CROWD ? all : all.subList(0, CROWD);
    }

    private static void after(ServerLevel level, int ticks, Runnable show) {
        if (ticks <= 0) show.run();
        else ServerScheduler.scheduleDelayed(ticks, show, level);
    }

    private static void play(ServerLevel level, String fx, Vec3 at, double scale) {
        FxHandler.play(level, fx, at, scale);
    }

    public static int color(String pathway) {
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        return info == null ? 0xffe9a8 : info.color();
    }

    private static RingEffectPacket ring(Vec3 c, double radius, int ticks, int rgb) {
        return new RingEffectPacket(c.x, c.y + 0.2, c.z, (float) radius, ticks, (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f,
                0.8f, 0.9f, 1.1f, (float) (radius / ticks), true, true);
    }

    private static void wave(ServerLevel level, Vec3 c, double radius, int ticks, int rgb) {
        PacketHandler.sendToNearbyPlayers(ring(c, radius, ticks, rgb), level, c, 96);
    }

    private static void shake(ServerLevel level, Vec3 c, double range, float strength, int ticks) {
        PacketHandler.sendToNearbyPlayers(new CameraShakePacket(strength, ticks), level, c, range);
    }

    private static void fog(ServerLevel level, Vec3 c, int n, double spread) {
        level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + 0.6, c.z, n, spread, 0.4, spread, 0.01);
        level.sendParticles(ParticleTypes.WHITE_ASH, c.x, c.y + 1, c.z, n, spread, 0.8, spread, 0.01);
    }

    private static void voices(ServerLevel level, Vec3 at, Voice... voices) {
        for (Voice v : voices) sound(level, at, v.sound, v.volume, v.pitch);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, double volume, double pitch) {
        level.playSound(null, BlockPos.containing(at), s, SoundSource.PLAYERS, (float) volume, (float) pitch);
    }

    /** Heard by this player alone. */
    private static void heard(Player p, SoundEvent s, float volume, float pitch) {
        p.playNotifySound(s, SoundSource.PLAYERS, volume, pitch);
    }

    /** Chains out of the ground hold somebody: LOTMCraft's own, that fall off by themselves. */
    public static void chained(ServerLevel level, LivingEntity e) {
        FxHandler.playOnBody(level, "steel_chains_cast", e);
        FxHandler.playAtFeet(level, "steel_chains", e);
    }

    /** A crown of light for as long as it lasts. */
    public static void sunlit(ServerLevel level, LivingEntity e, int ticks) {
        FxHandler.playOnBody(level, "praise_the_sun", e);
        java.util.UUID crown = FxHandler.playOnBody(level, "holiness_authority", e);
        after(level, ticks, () -> FxHandler.cancelOnEntity(level, crown));
    }

    /** A star is born, and falls in on itself after {@code ticks}. */
    public static void star(ServerLevel level, net.minecraft.world.phys.Vec3 at, int ticks) {
        java.util.UUID sun = FxHandler.playCancellable(level, "flaring_sun", at, 2.2);
        after(level, ticks, () -> {
            FxHandler.cancel(level, sun);
            FxHandler.play(level, "black_hole_collapse", at, 1.8);
        });
    }

    /** A figure of paper takes the harm upon itself, and falls to scraps. */
    public static void paper(ServerLevel level, LivingEntity e, net.minecraft.world.phys.Vec3 at) {
        FxHandler.play(level, "paper_substitute", at.subtract(0, 1.2, 0), 1);
        FxHandler.playOnBody(level, "paper_substitute_arrive", e);
    }

    /** Whatever guarded somebody breaks like glass. */
    public static void shattered(ServerLevel level, LivingEntity e) {
        FxHandler.playOnBody(level, "sealing_effect", e);
    }

    /** Light falls from above onto somebody. */
    public static void judged(ServerLevel level, LivingEntity e) {
        FxHandler.play(level, "hermit_star_pillar", e.position(), Math.max(1, e.getBbHeight() * 0.7));
    }
}
