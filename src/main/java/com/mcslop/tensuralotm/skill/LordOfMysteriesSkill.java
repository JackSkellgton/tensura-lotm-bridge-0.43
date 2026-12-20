package com.mcslop.tensuralotm.skill;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.artifact.SealedBeingItem;
import com.mcslop.tensuralotm.link.Allegiance;
import com.mcslop.tensuralotm.link.FoolingForms;
import com.mcslop.tensuralotm.link.History;
import com.mcslop.tensuralotm.link.LordDoors;
import com.mcslop.tensuralotm.link.LordOfMysteries;
import com.mcslop.tensuralotm.link.LordVisuals;
import com.mcslop.tensuralotm.link.LordWishes;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mcslop.tensuralotm.link.SignaturePowers;
import com.mcslop.tensuralotm.link.TensuraTargets;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import de.jakob.lotm.network.PacketHandler;
import de.jakob.lotm.network.packets.toClient.CameraShakePacket;
import de.jakob.lotm.network.packets.toClient.RingEffectPacket;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.FxHandler;
import de.jakob.lotm.util.scheduling.ServerScheduler;
import dev.architectury.event.EventResult;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.entity.magic.beam.BeamProjectile;
import io.github.manasmods.tensura.entity.magic.breath.BreathEntity;
import io.github.manasmods.tensura.event.TensuraEntityEvents;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import static com.mcslop.tensuralotm.skill.UniquenessSkill.allies;
import static com.mcslop.tensuralotm.skill.UniquenessSkill.effect;
import static com.mcslop.tensuralotm.skill.UniquenessSkill.foes;

/**
 * The authorities of the Lord of Mysteries, a Pillar among the Great Old Ones (wiki: Lord of Mysteries - Symbols,
 * Authorities &amp; Abilities; Klein Moretti's feats after his return). Everything the Fool, Error and Door pathways can do
 * the Lord already has through LOTMCraft (the Sefirah Castle's owner wields all three up to their Sequence). This skill
 * adds what makes the Lord a Great Old One - at a scale no boss withstands:
 *
 *  0. Dominator of the Spirit World - seal it everywhere; every other Beyonder nearby loses their powers.
 *  1. Fog of History - the gray fog swallows the land: lesser beings are returned to history, the rest dull-witted,
 *     their rules malfunctioning, players inexplicably transported to the place they know best.
 *     Sneaking, the Lord calls back out of it instead: what was destroyed here, and the last ally who fell.
 *  2. King of Space-Time: Change - time stops around the Lord: bodies and projectiles hang motionless, nothing heals, changes or
 *     comes back to life, and what was about to be let loose goes off in its owner's hands.
 *  3. King of Space-Time: Star - the place the Lord looks at becomes a star: it draws in, burns, and collapses.
 *  4. Banishment and Seal - starlight falls from the Door of Light; the target is sealed and cast out of the world. A boss near its
 *     end is sealed into a card instead (SealedBeingItem).
 *  5. Grafting - what is done to the Lord is grafted onto whoever did it, or onto the enemy the Lord chose.
 *  6. Marionettes - spirit body threads take every creature around; they fight for the Lord, and the enemies among them for good.
 *  7. Miracle - a wheel of four wishes (LordWishes).
 *  8. Foolishness - whoever opposes the Lord forgets whom they fight.
 *  9. Doors upon Doors - a maze of doors around the enemy (LordDoors).
 * 10. Embodiment of the Sefirah Castle - the Lord manifests the castle: the bluish-black Door of Light stands behind
 *     them, starlight falls on every enemy, nothing reaches the Lord, and whoever flees is drawn back.
 * Passives: a Pillar's body (no blow takes more than a tenth of the Lord), swift Resurrection, Error in every strike,
 * and in the Spirit World the Lord commands its power.
 */
public class LordOfMysteriesSkill extends Skill {
    private static final ResourceKey<Level> SPIRIT_WORLD = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("lotmcraft", "spirit_world"));
    private static final String[] MODES = {"seal_spirit_world", "fog_of_history", "change", "star", "banishment",
            "grafting", "marionettes", "miracle", "foolishness", "doors", "sefirah_castle"};
    /** In seconds. The wishes rest each on their own. */
    private static final int[] COOLDOWNS = {180, 75, 40, 25, 20, 45, 60, 0, 60, 45, 120};
    private static final long RESURRECTION_TICKS = 20L * 60;

    /** Who sealed the Spirit World, and until which game time. */
    private static volatile UUID sealedBy;
    private static volatile long sealedUntil;
    private static final Map<UUID, Long> RESURRECTION_READY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GRAFTING_UNTIL = new ConcurrentHashMap<>();
    /** The enemy who receives what is done to the Lord. */
    private static final Map<UUID, LivingEntity> GRAFTED_ON = new ConcurrentHashMap<>();
    /** Whom the manifested castle has seen. */
    private static final Map<UUID, Set<UUID>> BEACON = new ConcurrentHashMap<>();
    /** How far behind the Lord the manifested Door stands. */
    public static final double DOOR_BEHIND = 6;
    private static final Map<UUID, Long> CASTLE_UNTIL = new ConcurrentHashMap<>();
    /** Entities held in stopped time, with where they stand and until when. */
    private static final Map<Entity, Frozen> FROZEN = new ConcurrentHashMap<>();
    /** Marionettes: the creature and whose threads hold it. */
    private static final Map<Mob, Marionette> MARIONETTES = new ConcurrentHashMap<>();

    /** @param lord who stopped time, or null for one merely bound by threads */
    private record Frozen(Vec3 pos, Vec3 motion, long until, boolean noAi, boolean noGravity, @Nullable ServerPlayer lord) {}

    private record Marionette(UUID lord, long until) {}

    public LordOfMysteriesSkill() {
        super(SkillType.ULTIMATE);
    }

    public boolean deserves(ServerPlayer player) {
        return LordOfMysteries.isLord(player);
    }

    @Override
    public int getModes(ManasSkillInstance instance) {
        return MODES.length;
    }

    @Override
    public int nextMode(LivingEntity entity, ManasSkillInstance instance, int mode, boolean reverse) {
        return Math.floorMod(mode + (reverse ? -1 : 1), MODES.length);
    }

    @Override
    public String getModeId(ManasSkillInstance instance, int mode) {
        return MODES[Math.floorMod(mode, MODES.length)];
    }

    @Override
    public Component getModeName(ManasSkillInstance instance, int mode) {
        return Component.translatable("tensuralotm.lord_of_mysteries.mode." + getModeId(instance, mode));
    }

    @Override
    public boolean canBeToggled(ManasSkillInstance instance, LivingEntity entity) {
        return false;
    }

    @Override
    public double getMagiculeCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public double getAuraCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public void onPressed(ManasSkillInstance instance, LivingEntity entity, int keyNumber, int mode) {
        if (!(entity instanceof ServerPlayer p) || !LordOfMysteries.isLord(p)) return;
        mode = Math.floorMod(mode, MODES.length);
        if (instance.onCoolDown(mode)) return;
        boolean used = switch (mode) {
            case 0 -> sealSpiritWorld(p);
            case 1 -> fogOfHistory(p);
            case 2 -> change(p);
            case 3 -> star(p);
            case 4 -> banish(p);
            case 5 -> grafting(p);
            case 6 -> marionettes(p);
            case 7 -> {
                LordWishes.open(p);
                yield false;
            }
            case 8 -> foolishness(p);
            case 9 -> doors(p);
            default -> sefirahCastle(p);
        };
        if (used) instance.setCoolDown(COOLDOWNS[mode], mode);
        instance.markDirty();
    }

    // ---- 0. Dominator of the Spirit World ----------------------------------------------------------------------------

    /**
     * Seals the Spirit World for three minutes across the whole universe: no other creature may enter it, whoever is
     * inside is cast out, and every Beyonder within 128 blocks finds the powers that lean on it dead (sealed 30 s). Within
     * that distance nobody but the Lord's own side steps through space either, and no spirit answers a call.
     */
    public static boolean sealSpiritWorld(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        sealedBy = p.getUUID();
        sealedUntil = p.server.overworld().getGameTime() + 20L * 180;
        ServerLevel spirit = p.server.getLevel(SPIRIT_WORLD);
        int cast = 0;
        if (spirit != null) {
            ServerLevel overworld = p.server.overworld();
            for (ServerPlayer other : List.copyOf(spirit.players())) {
                if (other == p) continue;
                int x = other.getBlockX(), z = other.getBlockZ();
                overworld.getChunk(x >> 4, z >> 4);
                int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                other.teleportTo(overworld, x + 0.5, y + 1, z + 0.5, other.getYRot(), other.getXRot());
                other.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.spirit_world_sealed").withColor(0x8a8f9c), false);
                cast++;
            }
        }
        List<LivingEntity> friends = allies(p, 128);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(128))) {
            if (e == p || !BeyonderData.isBeyonder(e) || friends.contains(e)) continue;
            AbilityUtil.sealAllTargetAbilities(p, e, "lord_of_mysteries_spirit_seal", 600);
            FxHandler.playOnBody(level, "sealing_effect", e);
            cast++;
        }
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            other.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.seal_felt").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);
            PacketHandler.sendToPlayer(other, new CameraShakePacket(other.level() == level ? 1.2f : 0.4f, 30));
        }
        // a seal closes over the sky: the sigil circle under the Lord, a gray dome sweeping outwards
        FxHandler.play(level, "sealing_effect", p.position().add(0, 0.1, 0), 6);
        FxHandler.playOnBody(level, "spirit_vision", p);
        ringWave(level, p.position(), 96, 0.55f, 0.6f, 0.75f, 60);
        for (int i = 0; i < 4; i++) {
            int d = i * 6;
            ServerScheduler.scheduleDelayed(d + 1, () -> PowerLooks.mist(level, p.position().add(0, 1, 0), 5 + d * 0.25), level);
        }
        sound(level, p, SoundEvents.END_PORTAL_SPAWN, 0.5f);
        sound(level, p, SoundEvents.BEACON_DEACTIVATE, 0.3f);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.seal_spirit_world", cast).withColor(0xa9b8ff));
        return true;
    }

    public static boolean spiritWorldSealedAgainst(Entity e) {
        return sealedBy != null && !sealedBy.equals(e.getUUID()) && e.level().getServer() != null
                && e.level().getServer().overworld().getGameTime() < sealedUntil;
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (event.getDimension().equals(SPIRIT_WORLD) && spiritWorldSealedAgainst(event.getEntity())) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer sp) {
                AbilityUtil.sendActionBar(sp, Component.translatable("tensuralotm.lord_of_mysteries.spirit_world_sealed").withColor(0x8a8f9c));
            }
        }
    }

    private static final double SHUT = 128;

    /** Is space shut to this one, by a Lord near enough to hold it? */
    public static boolean spaceShut(Entity e) {
        if (!(e.level() instanceof ServerLevel level) || !spiritWorldSealedAgainst(e)) return false;
        return level.getPlayerByUUID(sealedBy) instanceof ServerPlayer lord && lord.distanceTo(e) <= SHUT && !(e instanceof LivingEntity l && Allegiance.sameSide(l, lord));
    }

    /** Tensura's ways through space ask these first. */
    public static void register() {
        TensuraEntityEvents.INSTANT_TRANSMISSION_EVENT.register((target, warper, to, how) -> refused(target, warper));
        TensuraEntityEvents.DIMENSION_TRAVEL_EVENT.register((target, warper, to) -> refused(target, warper));
    }

    private static EventResult refused(Entity target, @Nullable Entity warper) {
        Entity who = warper == null ? target : warper;
        if (who.level().isClientSide() || !spaceShut(who)) return EventResult.pass();
        if (who instanceof ServerPlayer sp) AbilityUtil.sendActionBar(sp, Component.translatable("tensuralotm.lord_of_mysteries.space_shut").withColor(0x8a8f9c));
        return EventResult.interruptFalse();
    }

    @SubscribeEvent
    public static void onEnderStep(EntityTeleportEvent.EnderEntity event) {
        if (spaceShut(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPearl(EntityTeleportEvent.EnderPearl event) {
        if (spaceShut(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onChorus(EntityTeleportEvent.ChorusFruit event) {
        if (spaceShut(event.getEntity())) event.setCanceled(true);
    }

    private static final Set<String> SPIRITS = Set.of("ifrit", "ifrit_clone", "sylphide", "undine", "war_gnome", "aqua_frog", "beast_gnome", "feathered_serpent", "salamander", "winged_cat");

    /** No spirit answers a call while the Lord holds its world shut. Those that were here before may stay. */
    @SubscribeEvent
    public static void onSpiritCalled(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || sealedBy == null || !(event.getEntity() instanceof Mob m) || !(event.getLevel() instanceof ServerLevel level)) return;
        ResourceLocation id = EntityType.getKey(m.getType());
        if (!id.getNamespace().equals("tensura") || !SPIRITS.contains(id.getPath()) || !spaceShut(m)) return;
        event.setCanceled(true);
        PowerLooks.mist(m);
    }

    // ---- 1. Fog of History -----------------------------------------------------------------------------------------

    /**
     * The Fog of History spreads 64 blocks around the Lord in a rolling wave. Within it lesser creatures are returned
     * to history (killed), bosses are eaten away (40% of their life) and every survivor turns dull-witted - fooled,
     * stunned, mad, their powers and skills sealed, forgetting whom they hunted. Players caught in it are inexplicably
     * transported to the place they know most intimately (their spawn point).
     */
    public static boolean fogOfHistory(ServerPlayer p) {
        if (p.isShiftKeyDown()) return recall(p);
        ServerLevel level = p.serverLevel();
        Vec3 c = p.position();
        List<LivingEntity> foes = foes(p, 64);
        ringWave(level, c, 64, 0.75f, 0.75f, 0.8f, 50);
        PowerLooks.at(level, c, PowerLooks.Kind.FOG_BANK, 60, 0, 62);
        for (int i = 0; i < 8; i++) {
            ServerScheduler.scheduleDelayed(i * 3 + 1, () -> {
                level.playSound(null, BlockPos.containing(c), SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), SoundSource.PLAYERS, 1.5f, 0.5f);
            }, level);
        }
        PacketHandler.sendToAllPlayersInSameLevel(new CameraShakePacket(0.8f, 40), level);
        sound(level, p, SoundEvents.ELDER_GUARDIAN_CURSE, 0.4f);
        int erased = 0;
        for (LivingEntity f : foes) {
            int delay = (int) Math.min(24, f.distanceTo(p) / 8 * 3) + 2;           // the fog reaches them as it rolls out
            ServerScheduler.scheduleDelayed(delay, () -> swallowedByFog(p, f), level);
            if (!isBoss(f) && !(f instanceof Player)) erased++;
        }
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.fog_of_history", foes.size(), erased).withColor(0xbbbabb));
        return true;
    }

    /** Out of the fog again: what was destroyed within 24 blocks these ten minutes, and the last of the Lord's side who fell. */
    public static boolean recall(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int blocks = History.rebuild(level, p.position(), 24);
        List<Component> back = History.bringBack(p, 1);
        if (blocks == 0 && back.isEmpty()) {
            AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.history_empty").withColor(0xbbbabb));
            return false;
        }
        PowerLooks.at(level, p.position(), PowerLooks.Kind.FOG_BANK, 50, 0, -26);                 // this time it rolls in
        sound(level, p, SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), 0.8f);
        AbilityUtil.sendActionBar(p, (back.isEmpty() ? Component.translatable("tensuralotm.lord_of_mysteries.recalled", blocks)
                : Component.translatable("tensuralotm.lord_of_mysteries.recalled_ally", blocks, back.getFirst())).withColor(0xbbbabb));
        return true;
    }

    private static void swallowedByFog(ServerPlayer p, LivingEntity f) {
        if (!f.isAlive()) return;
        ServerLevel level = (ServerLevel) f.level();
        PowerLooks.mist(f);
        if (f instanceof ServerPlayer target) {
            dullWitted(p, f, 400);
            BlockPos respawn = target.getRespawnPosition();
            ServerLevel home = p.server.getLevel(target.getRespawnDimension());
            if (home == null || respawn == null) home = p.server.overworld();
            BlockPos at = respawn != null ? respawn : home.getSharedSpawnPos();
            FxHandler.playOnBody(level, "teleport_depart", target);
            target.teleportTo(home, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, target.getYRot(), target.getXRot());
            return;
        }
        if (!isBoss(f)) {
            FxHandler.playOnBody(level, "teleport_depart", f);
            erase(f, p, 1f, 1e6f);                                                // returned to the Historical Void
            return;
        }
        erase(f, p, 0.4f, 200);
        dullWitted(p, f, 400);
    }

    private static void dullWitted(ServerPlayer p, LivingEntity f, int ticks) {
        var fooling = f.getData(ModAttachments.FOOLING_COMPONENT);
        fooling.setTicksRemaining(Math.max(fooling.getTicksRemaining(), ticks));
        fooling.applyStun(ticks / 4);
        effect(f, TensuraMobEffects.getReference(TensuraMobEffects.INSANITY), ticks, 2);
        effect(f, TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL), ticks, 0);
        effect(f, MobEffects.BLINDNESS, ticks / 2, 0);
        effect(f, MobEffects.MOVEMENT_SLOWDOWN, ticks, 3);
        effect(f, MobEffects.WEAKNESS, ticks, 4);
        if (BeyonderData.isBeyonder(f)) AbilityUtil.sealAllTargetAbilities(p, f, "lord_of_mysteries", ticks);
        if (f instanceof Mob m) m.setTarget(null);
    }

    // ---- 2. King of Space-Time: Change -------------------------------------------------------------------------

    /**
     * Time stops for 12 s within 48 blocks: every enemy and every projectile hangs exactly where it is, unable to move,
     * act, fall, heal, change its shape or come back from death; the Lord's own time is pushed into acceleration. A skill used
     * in the last three seconds, a drawn bow or a lit creeper goes off in its owner's hands, and when time goes on, every
     * projectile flies back to whoever sent it.
     */
    public static boolean change(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        long until = level.getGameTime() + 240;
        List<LivingEntity> foes = foes(p, 48);
        FxHandler.play(level, "time_clock_summon", p.position().add(0, 2.5, 0), 3);
        FxHandler.play(level, "time_clock_stop", p.position().add(0, 2.5, 0), 4);
        ringWave(level, p.position(), 48, 0.55f, 0.65f, 1f, 20);
        PacketHandler.sendToAllPlayersInSameLevel(new CameraShakePacket(0.5f, 10), level);
        for (LivingEntity f : foes) {
            if (SignaturePowers.recentUses(f, 60) > 0 || f.isUsingItem() || f instanceof Creeper c && c.getSwellDir() > 0) backInTheirHands(p, f);
            freeze(f, until, p);
            SignaturePowers.mark("unhealing", f, p, 240, 0);
            FxHandler.playOnBody(level, "time_clock_stop", f);
            effect(f, TensuraMobEffects.getReference(TensuraMobEffects.PARALYSIS), 240, 0);
            effect(f, MobEffects.DIG_SLOWDOWN, 240, 9);
        }
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(48))) {
            if (proj.getOwner() == p || proj.getOwner() instanceof LivingEntity by && Allegiance.sameSide(by, p)) continue;
            if ((proj instanceof BeamProjectile || proj instanceof BreathEntity) && proj.getOwner() instanceof LivingEntity by) {      // it hangs on its owner's lips
                proj.discard();
                backInTheirHands(p, by);
            } else freeze(proj, until, p);
        }
        effect(p, MobEffects.MOVEMENT_SPEED, 240, 4);
        effect(p, MobEffects.DIG_SPEED, 240, 4);
        sound(level, p, SoundEvents.BELL_RESONATE, 0.4f);
        sound(level, p, SoundEvents.BEACON_POWER_SELECT, 0.5f);
        sound(level, p, ModSounds.TIME_CLOCK.get(), 0.8f);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.change", foes.size()).withColor(0xa9b8ff));
        return true;
    }

    /** What they were about to let loose. */
    private static void backInTheirHands(ServerPlayer p, LivingEntity f) {
        f.stopUsingItem();
        if (f instanceof Creeper c) c.setSwellDir(-1);
        ServerLevel level = p.serverLevel();
        PowerLooks.mist(f);
        sound(level, f.position(), SoundEvents.ILLUSIONER_CAST_SPELL, 0.6f);
        erase(f, p, isBoss(f) ? 0.06f : 0.15f, 40);
    }

    /** Is this one held in time the Lord has stopped? */
    public static boolean stopped(Entity e) {
        Frozen f = FROZEN.isEmpty() ? null : FROZEN.get(e);
        return f != null && f.lord() != null;
    }

    /** Nothing in it goes on: no cast, no healing, no second shape. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFrozenTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob m && m.isAlive() && stopped(m)) event.setCanceled(true);
    }

    /** Whoever dies while time stands still does not come back: there is no moment after in which they could. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onFrozenDeath(LivingDeathEvent event) {
        if (!event.isCanceled() || !(event.getEntity() instanceof Mob m) || !stopped(m)) return;
        m.setHealth(0);
        event.setCanceled(false);
    }

    private static void freeze(Entity e, long until, @Nullable ServerPlayer lord) {
        Frozen old = FROZEN.get(e);
        boolean noAi = old != null ? old.noAi() : e instanceof Mob m && m.isNoAi();
        boolean noGravity = old != null ? old.noGravity() : e.isNoGravity();
        Vec3 motion = old != null ? old.motion() : e.getDeltaMovement();
        FROZEN.put(e, new Frozen(e.position(), motion, until, noAi, noGravity, old != null && lord == null ? old.lord() : lord));
        if (e instanceof Mob m) m.setNoAi(true);
        e.setNoGravity(true);
        e.setDeltaMovement(Vec3.ZERO);
    }

    private static void thaw(Entity e, Frozen f) {
        if (e instanceof Mob m) m.setNoAi(f.noAi());
        e.setNoGravity(f.noGravity());
        if (e instanceof Projectile shot) {
            Vec3 motion = f.motion();
            if (f.lord() != null && f.lord().isAlive() && shot.getOwner() instanceof LivingEntity by && by.isAlive() && by != f.lord() && by.level() == e.level()) {
                motion = by.getBoundingBox().getCenter().subtract(e.position()).normalize().scale(Math.max(1.2, motion.length()));
                shot.setOwner(f.lord());
            }
            e.setDeltaMovement(motion);
        }
        e.hurtMarked = true;
    }

    // ---- 3. King of Space-Time: Star -----------------------------------------------------------------------------------

    private static final double STAR = 14;

    /**
     * The place the Lord looks at (up to 96 blocks) becomes a star: for three seconds it drags in everything within 14 blocks
     * and burns it (every half second 3% of its life and 15 more), then it collapses - 60% of each victim's life and 300 more,
     * through any armour or barrier. The ground is left as it was.
     */
    public static boolean star(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 aim = aimPoint(p, 96), c = aim.add(0, 1.5, 0);
        SkillFx.star(level, c.add(0, 2.5, 0), 63);
        sound(level, c, ModSounds.STAR_BIRTH.get(), 1);
        List<LivingEntity> friends = allies(p, 256);
        for (int t = 0; t < 60; t += 2) {
            int tick = t;
            ServerScheduler.scheduleDelayed(t + 1, () -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(STAR))) {
                    if (e == p || friends.contains(e) || e.distanceToSqr(c) > STAR * STAR) continue;
                    Vec3 way = c.subtract(e.getBoundingBox().getCenter());
                    double hold = isBoss(e) ? 0.12 : 0.3 + tick * 0.004;
                    e.setDeltaMovement(e.getDeltaMovement().scale(0.45).add(way.length() < 1 ? Vec3.ZERO : way.normalize().scale(hold)));
                    e.hurtMarked = true;
                    if (tick % 10 != 0) continue;
                    e.igniteForSeconds(6);
                    erase(e, p, isBoss(e) ? 0.015f : 0.03f, 15);
                }
            }, level);
        }
        ServerScheduler.scheduleDelayed(64, () -> {
            ringWave(level, aim, 22, 1f, 0.75f, 0.4f, 14);
            PacketHandler.sendToNearbyPlayers(new CameraShakePacket(2.5f, 25), level, c, 64);
            sound(level, c, ModSounds.STAR_COLLAPSE.get(), 1);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(STAR))) {
                if (e == p || friends.contains(e) || e.distanceToSqr(c) > STAR * STAR) continue;
                erase(e, p, 0.6f, 300);
            }
        }, level);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.star").withColor(0xffc98a));
        return true;
    }

    // ---- 4. Banishment and Seal -----------------------------------------------------------------------------------

    /**
     * The Lord raises the star-studded cane; starlight falls from the Door of Light onto the one looked at (else the
     * nearest enemy). It is sealed - powers, skills and one stolen ability gone for a minute - and banished: a creature
     * is cast out of this world entirely, a player is thrown thousands of blocks away. A boss loses half its life to the seal,
     * though never all of it; one with no more than a fifth left is sealed into a card the Lord keeps.
     */
    public static boolean banish(ServerPlayer p) {
        LivingEntity target = lookedAt(p, 96);
        if (target == null) {
            target = foes(p, 48).stream().min((a, b) -> Double.compare(a.distanceTo(p), b.distanceTo(p))).orElse(null);
        }
        if (target == null) return false;
        LivingEntity t = target;
        ServerLevel level = p.serverLevel();
        FxHandler.play(level, "hermit_star_pillar", t.position(), Math.max(1.5, t.getBbHeight()));
        FxHandler.play(level, "sealing_effect", t.position().add(0, 0.1, 0), Math.max(2, t.getBbWidth() * 2));
        sound(level, t.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f);
        sound(level, p, SoundEvents.BEACON_ACTIVATE, 0.6f);
        if (BeyonderData.isBeyonder(t)) AbilityUtil.sealAllTargetAbilities(p, t, "lord_of_mysteries_seal", 1200);
        effect(t, TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL), 1200, 0);
        boolean kept = canBeKept(t);
        List<ManasSkillInstance> skills = TensuraTargets.stealableSkills(t, 1);
        if (!kept && !skills.isEmpty()) TensuraTargets.takeSkill(p, t, skills.get(ThreadLocalRandom.current().nextInt(skills.size())), 1200);
        ServerScheduler.scheduleDelayed(20, () -> {
            if (!t.isAlive()) return;
            FxHandler.playOnBody(level, "teleport_depart", t);
            PacketHandler.sendToNearbyPlayers(new CameraShakePacket(1.5f, 15), level, t.position(), 48);
            sound(level, t.position(), SoundEvents.ENDERMAN_TELEPORT, 0.4f);
            if (t instanceof ServerPlayer away) {
                castAway(away);
            } else if (canBeKept(t) && !SealedBeingItem.seal(p, (Mob) t).isEmpty()) {
                SealedBeingItem.lend(p);
                sound(level, t.position(), ModSounds.SEAL_CHAINS.get(), 0.7f);
                AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.kept", t.getName()).withColor(0xa9b8ff));
            } else if (isBoss(t)) {
                erase(t, p, 0, Math.min(t.getMaxHealth() * 0.5f + 500, t.getHealth() - t.getMaxHealth() * 0.1f));
                if (t instanceof Mob m) m.setTarget(null);
            } else {
                erase(t, p, 1f, 1e6f);
            }
        }, level);
        SkillFx.chained(level, t);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.banishment", t.getName()).withColor(0xa9b8ff));
        return true;
    }

    private static boolean canBeKept(LivingEntity t) {
        return t instanceof Mob m && isBoss(m) && m.getHealth() <= m.getMaxHealth() * 0.2f && SealedBeingItem.canHold(m);
    }

    // ---- 5. Grafting --------------------------------------------------------------------------------------------------

    /**
     * For 30 s anything done to the Lord is grafted onto whoever did it - three times over - and the Lord is untouched
     * (as Klein grafted the Final Judgement meant for him onto the Supernova Dominator). An enemy looked at while casting
     * receives all of it, whoever did it, for as long as they live.
     */
    public static boolean grafting(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        GRAFTING_UNTIL.put(p.getUUID(), level.getGameTime() + 600);
        LivingEntity chosen = lookedAt(p, 64);
        if (chosen != null && (Allegiance.sameSide(chosen, p) || chosen instanceof Player other && !p.canHarmPlayer(other))) chosen = null;
        if (chosen == null) GRAFTED_ON.remove(p.getUUID());
        else GRAFTED_ON.put(p.getUUID(), chosen);
        PowerLooks.on(p, PowerLooks.Kind.THREAD, 40, 1, chosen == null ? List.of() : List.of(chosen));
        sound(level, p, ModSounds.GRAFT_THREAD.get(), 1);
        sound(level, p, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 0.6f);
        AbilityUtil.sendActionBar(p, (chosen == null ? Component.translatable("tensuralotm.lord_of_mysteries.used.grafting")
                : Component.translatable("tensuralotm.lord_of_mysteries.grafted_on", chosen.getName())).withColor(0xbfa3ff));
        return true;
    }

    // ---- 6. Marionettes ---------------------------------------------------------------------------------------------

    private static final int MOST_MARIONETTES = 32;

    /** An enemy, no boss and nobody else's: it stays a marionette, as if the Lord had turned it one thread at a time. */
    private static boolean forGood(ServerPlayer p, Mob m) {
        if (isBoss(m) || Allegiance.master(m) != null || p.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).getMarionettes().size() >= MOST_MARIONETTES) return false;
        if (!MarionetteUtils.turnEntityIntoMarionette(m, p)) return false;
        m.setPersistenceRequired();
        return true;
    }

    /**
     * Spirit body threads leap from the Lord to every creature within 48 blocks. Enemies stay marionettes for good, up to 32 of
     * them, and stand in the Lord's list; the others are for a minute, bosses half as long, and all turn on the Lord's
     * enemies. Enemy players are bound in place for 6 s.
     */
    public static boolean marionettes(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        int taken = 0;
        List<LivingEntity> friends = allies(p, 48), foes = foes(p, 48);
        int stay = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48))) {
            if (e == p || !e.isAlive() || Allegiance.sameSide(e, p) || friends.contains(e) || e.distanceTo(p) > 48) continue;
            if (e instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())) continue;
            if (e instanceof Mob m && foes.contains(m) && forGood(p, m)) {
                stay++;
            } else if (e instanceof Mob m) {
                MARIONETTES.put(m, new Marionette(p.getUUID(), now + (isBoss(m) ? 600 : 1200)));
                m.setTarget(null);
            } else if (e instanceof Player other && !other.isCreative() && !other.isSpectator()) {
                freeze(e, now + 120, null);
            } else {
                continue;
            }
            threads(level, p, e);
            FxHandler.playOnBody(level, "thread_binding", e);
            taken++;
        }
        FxHandler.playOnBody(level, "thread_cocoon_weave", p);
        sound(level, p, SoundEvents.WARDEN_HEARTBEAT, 0.5f);
        sound(level, p, SoundEvents.CHAIN_PLACE, 0.5f);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.marionettes", taken, stay).withColor(0xbfa3ff));
        return true;
    }

    /** Is this creature one of the Lord's marionettes? */
    public static boolean isMarionette(Mob m) {
        return MARIONETTES.containsKey(m);
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob m)) return;
        Marionette puppet = MARIONETTES.get(m);
        if (puppet == null || !(event.getNewAboutToBeSetTarget() instanceof LivingEntity target)) return;
        boolean friendOfLord = target.getUUID().equals(puppet.lord())
                || (target instanceof Mob other && MARIONETTES.containsKey(other))
                || (target instanceof Player pl && m.getServer() != null && m.getServer().getPlayerList().getPlayer(puppet.lord()) instanceof ServerPlayer lord
                && allies(lord, 256).contains(pl));
        if (friendOfLord) event.setCanceled(true);
    }

    // ---- 7. Miracle: LordWishes ----------------------------------------------------------------------------------------

    public static void resetResurrection(ServerPlayer p) {
        RESURRECTION_READY.remove(p.getUUID());
    }

    // ---- 8. Foolishness ----------------------------------------------------------------------------------------------

    /**
     * Every enemy within 48 blocks turns foolish for 40 s, a boss for 10: they forget whom they fight and take each other for
     * it, strike at where the Lord is not, and their skills go wrong in their hands.
     */
    public static boolean foolishness(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<LivingEntity> foes = foes(p, 48);
        if (foes.isEmpty()) {
            AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.nobody").withColor(0x8a8f9c));
            return false;
        }
        FoolingForms.foolish(p, foes, f -> isBoss(f) ? 200 : 800);
        for (LivingEntity f : foes) PowerLooks.on(f, PowerLooks.Kind.FOOLED, isBoss(f) ? 200 : 260, 1);
        ringWave(level, p.position(), 48, 0.7f, 0.5f, 1f, 24);
        sound(level, p, ModSounds.FOOL_MASK.get(), 0.8f);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.foolishness", foes.size()).withColor(0xbfa3ff));
        return true;
    }

    // ---- 9. Doors upon Doors: LordDoors -------------------------------------------------------------------------------

    /** Around the enemy looked at, else the nearest, else the place looked at. */
    public static boolean doors(ServerPlayer p) {
        LivingEntity t = lookedAt(p, 96);
        if (t == null || !foes(p, 96).contains(t)) t = foes(p, 32).stream().min((a, b) -> Double.compare(a.distanceTo(p), b.distanceTo(p))).orElse(null);
        int in = LordDoors.open(p, t == null ? aimPoint(p, 48).subtract(0, 1.5, 0) : t.position());
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.doors", in).withColor(0x5d6fd6));
        return true;
    }

    // ---- 10. Embodiment of the Sefirah Castle ------------------------------------------------------------------------

    /**
     * The Lord manifests the Sefirah Castle for 30 s: a towering bluish-black Door of Light stands behind them, gray-white
     * fog pours from it, the Lord takes no harm at all, and every second starlight falls from the Door onto every enemy
     * within 48 blocks (8% of their life and 60 more). Whoever is within 20 blocks is dragged to the Door, and who is dragged
     * into it is banished; the greatest are thrown back instead. The Lord's own side may step through it (sneaking) and is
     * received in the castle. Beacon of Destiny: whom the Door has seen comes back to it, however they fled.
     */
    public static boolean sefirahCastle(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        CASTLE_UNTIL.put(p.getUUID(), level.getGameTime() + 600);
        BEACON.put(p.getUUID(), ConcurrentHashMap.newKeySet());
        LordVisuals.manifest(p, 600);
        FxHandler.playOnBody(level, "sefirah_player", p);
        FxHandler.play(level, "sefirah_castle_particles", p.position(), 3);
        FxHandler.play(level, "divine_kingdom_rise", p.position(), 2);
        ringWave(level, p.position(), 48, 0.25f, 0.32f, 0.85f, 30);
        PacketHandler.sendToAllPlayersInSameLevel(new CameraShakePacket(1.8f, 40), level);
        sound(level, p, SoundEvents.END_PORTAL_SPAWN, 0.6f);
        sound(level, p, SoundEvents.WITHER_SPAWN, 0.4f);
        for (ServerPlayer other : level.players()) {
            if (other != p && other.distanceTo(p) < 160) {
                other.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.castle_manifest").withColor(0x5d6fd6), true);
            }
        }
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.used.sefirah_castle").withColor(0x5d6fd6));
        return true;
    }

    public static boolean castleManifest(ServerPlayer p) {
        return CASTLE_UNTIL.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime();
    }

    // ---- passives and the ongoing authorities ------------------------------------------------------------------------

    /** The manifested castle; Grafting; a Pillar's body; Resurrection. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !LordOfMysteries.isLord(p)) return;
        DamageSource src = event.getSource();
        ServerLevel level = p.serverLevel();
        if (castleManifest(p)) {
            event.setNewDamage(0);
            PowerLooks.mist(level, p.position().add(0, 1, 0), 1.4);
            return;
        }
        if (GRAFTING_UNTIL.getOrDefault(p.getUUID(), 0L) > level.getGameTime()) {
            float taken = event.getNewDamage();
            event.setNewDamage(0);
            LivingEntity chosen = GRAFTED_ON.get(p.getUUID());
            boolean receives = chosen != null && chosen.isAlive() && !chosen.isRemoved() && chosen.level() == level;
            if ((taken > 0 || src.getEntity() != null) && (receives ? chosen : src.getEntity()) instanceof LivingEntity attacker && attacker != p && attacker.isAlive()) {
                PowerLooks.on(p, PowerLooks.Kind.THREAD, 26, 1, List.of(attacker));
                sound(level, attacker.position(), ModSounds.GRAFT_THREAD.get(), 1.2f);
                FxHandler.playOnBody(level, "thread_shot_hit", attacker);
                sound(level, attacker.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4f);
                ServerScheduler.scheduleDelayed(1, () -> erase(attacker, p, 0f, Math.max(10, taken * 3)), level);
            }
            return;
        }
        // a Pillar's will and body: no single blow takes more than a tenth of the Lord
        event.setNewDamage(Math.min(event.getNewDamage(), p.getMaxHealth() * 0.1f));
        if (event.getNewDamage() < p.getHealth()) return;
        long now = level.getGameTime();
        if (RESURRECTION_READY.getOrDefault(p.getUUID(), 0L) > now) return;
        RESURRECTION_READY.put(p.getUUID(), now + RESURRECTION_TICKS);
        event.setNewDamage(0);
        p.setHealth(p.getMaxHealth());
        effect(p, MobEffects.DAMAGE_RESISTANCE, 100, 4);
        FxHandler.play(level, "miracle_manifest", p.position(), 1.5);
        FxHandler.playOnBody(level, "flesh_revive", p);
        PowerLooks.mist(level, p.position().add(0, 1, 0), 2.6);
        PowerLooks.blessed(p);
        sound(level, p, SoundEvents.TOTEM_USE, 0.6f);
        p.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.resurrected").withColor(0xffe9a8), false);
    }

    /** Error in every strike: the Lord's blows exploit a loophole - 3% of the target's life on top, through anything. */
    @SubscribeEvent
    public static void onLordHits(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getSource().getDirectEntity() != p) return;
        if (event.getEntity() == p || event.getSource().is(DamageTypes.MAGIC) || !LordOfMysteries.isLord(p)) return;
        LivingEntity t = event.getEntity();
        ServerScheduler.scheduleDelayed(1, () -> {
            if (t.isAlive()) erase(t, p, 0.03f, 0);
        }, p.serverLevel());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        // stopped time
        FROZEN.entrySet().removeIf(entry -> {
            Entity e = entry.getKey();
            Frozen f = entry.getValue();
            if (e.isRemoved() || e.level().getGameTime() >= f.until() || com.mcslop.tensuralotm.link.FoolTales.outOfTime(e)) {
                if (!e.isRemoved()) thaw(e, f);
                return true;
            }
            if (e instanceof ServerPlayer sp) sp.teleportTo(f.pos().x, f.pos().y, f.pos().z);
            else e.setPos(f.pos());
            e.setDeltaMovement(Vec3.ZERO);
            e.hurtMarked = true;
            e.invulnerableTime = 0;                                            // which would not run out either
            if (e.tickCount % 10 == 0 && e.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ENCHANT, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 4, 0.3, 0.5, 0.3, 0.2);
            }
            return false;
        });
        // marionettes hunt the Lord's enemies
        MARIONETTES.entrySet().removeIf(entry -> {
            Mob m = entry.getKey();
            Marionette puppet = entry.getValue();
            if (!m.isAlive() || m.level().getGameTime() >= puppet.until()) {
                if (m.isAlive()) m.setTarget(null);
                return true;
            }
            if (m.tickCount % 20 != 0) return false;
            ServerPlayer lord = m.getServer() == null ? null : m.getServer().getPlayerList().getPlayer(puppet.lord());
            if (lord == null || lord.level() != m.level()) return false;
            LivingEntity current = m.getTarget();
            if (current == null || !current.isAlive() || current == lord) {
                LivingEntity prey = null;
                double best = 32 * 32;
                for (LivingEntity f : foes(lord, 48)) {
                    if (f == m || f instanceof Mob other && MARIONETTES.containsKey(other)) continue;
                    double d = f.distanceToSqr(m);
                    if (d < best) {
                        best = d;
                        prey = f;
                    }
                }
                m.setTarget(prey);
            }
            if (m.level() instanceof ServerLevel sl) threads(sl, lord, m);
            return false;
        });
    }

    /** The manifested castle's starlight; the Lord's command of the Spirit World. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (castleManifest(p) && LordOfMysteries.isLord(p)) {
            ServerLevel level = p.serverLevel();
            Vec3 back = p.position().add(Vec3.directionFromRotation(0, p.yBodyRot).scale(-DOOR_BEHIND));
            if (p.tickCount % 2 == 0) atTheDoor(p, level, back);
            if (p.tickCount % 10 == 0) beacon(p, level, back);
            if (p.tickCount % 20 == 0) {
                PowerLooks.mist(level, new Vec3(back.x, p.getY() + 2.5, back.z), 2.6);
            }
            if (p.tickCount % 20 == 0) {
                boolean first = CASTLE_UNTIL.get(p.getUUID()) - level.getGameTime() > 500;
                for (LivingEntity f : foes(p, 48)) {
                    if (first && !isBoss(f) && f.distanceTo(p) < 20) continue;             // for five seconds those belong to the Door
                    FxHandler.play(level, "hermit_star_pillar", f.position(), Math.max(1, f.getBbHeight() * 0.7));
                    erase(f, p, 0.08f, 60);
                    if (f.isAlive() && isBoss(f) && f.distanceTo(p) < 8) {
                        Vec3 away = f.position().subtract(p.position()).normalize().scale(2.5);
                        f.push(away.x, 0.7, away.z);
                        f.hurtMarked = true;
                    }
                }
                sound(level, p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f);
            }
        }
        if (p.tickCount % 40 != 0) return;
        if (!p.level().dimension().equals(SPIRIT_WORLD) || !LordOfMysteries.isLord(p)) return;
        effect(p, MobEffects.DAMAGE_BOOST, 60, 4);
        effect(p, MobEffects.DAMAGE_RESISTANCE, 60, 3);
        effect(p, MobEffects.REGENERATION, 60, 3);
        effect(p, MobEffects.MOVEMENT_SPEED, 60, 2);
    }

    /** Whom the Door has seen comes back to it. */
    private static void beacon(ServerPlayer p, ServerLevel level, Vec3 door) {
        Set<UUID> seen = BEACON.computeIfAbsent(p.getUUID(), k -> ConcurrentHashMap.newKeySet());
        for (UUID id : seen) {
            if (!(level.getEntity(id) instanceof LivingEntity f) || !f.isAlive() || f.distanceTo(p) <= 48 || f.distanceTo(p) > 256) continue;
            double turn = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            FxHandler.playOnBody(level, "teleport_depart", f);
            f.teleportTo(door.x + Math.cos(turn) * 4, p.getY() + 0.2, door.z + Math.sin(turn) * 4);
            f.setDeltaMovement(Vec3.ZERO);
            PowerLooks.mist(f);
            sound(level, f.position(), ModSounds.DOOR_STEP.get(), 0.8f);
            if (f instanceof ServerPlayer sp) AbilityUtil.sendActionBar(sp, Component.translatable("tensuralotm.lord_of_mysteries.drawn_back").withColor(0x5d6fd6));
        }
        for (LivingEntity f : foes(p, 48)) seen.add(f.getUUID());
    }

    /** The manifested Door draws the Lord's enemies in, and lets the Lord's own through. */
    private static void atTheDoor(ServerPlayer p, ServerLevel level, Vec3 door) {
        for (LivingEntity f : foes(p, 20)) {
            if (isBoss(f)) continue;
            Vec3 way = door.add(0, 0.4, 0).subtract(f.position());
            if (way.horizontalDistance() < 2.6 && Math.abs(way.y) < 8) {             // it towers: nobody floats past above it
                FxHandler.playOnBody(level, "teleport_depart", f);
                sound(level, f.position(), SoundEvents.ENDERMAN_TELEPORT, 0.4f);
                if (f instanceof ServerPlayer sp) castAway(sp);
                else erase(f, p, 1f, 1e6f);
                continue;
            }
            Vec3 to = way.normalize(), from = f.position().subtract(p.position()).multiply(1, 0, 1);
            if (from.length() < 3 && from.dot(to) < 0.5) {                     // the Lord is in their way: around them
                Vec3 side = new Vec3(-to.z, 0, to.x);
                double which = from.dot(side);
                to = to.add(side.scale(Math.abs(which) < 0.05 ? (f.getId() % 2 == 0 ? 1.4 : -1.4) : Math.signum(which) * 1.4)).normalize();
            }
            if (f instanceof Mob m) m.getNavigation().stop();
            Vec3 pull = to.scale(0.42);
            f.setDeltaMovement(pull.x, way.y < -1 ? Math.min(-0.1, pull.y) : Math.max(0.09, pull.y), pull.z);        // off their feet, whatever they want themselves
            f.hurtMarked = true;
        }
        if (p.tickCount % 10 != 0) return;
        for (ServerPlayer ally : List.copyOf(level.players())) {
            if (ally == p || ally.isSpectator() || !ally.isShiftKeyDown() || ally.position().distanceTo(door) > 3.5
                    || !com.mcslop.tensuralotm.link.Allegiance.sameSide(ally, p)) continue;
            sound(level, ally.position(), SoundEvents.ENDERMAN_TELEPORT, 0.6f);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.teleportToSefirot(ally, "sefirah_castle", true);
        }
    }

    /** A player is thrown thousands of blocks away. */
    public static void castAway(ServerPlayer t) {
        ServerLevel level = t.serverLevel();
        double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2), dist = 3000 + ThreadLocalRandom.current().nextDouble(2000);
        int x = (int) (t.getX() + Math.cos(angle) * dist), z = (int) (t.getZ() + Math.sin(angle) * dist);
        level.getChunk(x >> 4, z >> 4);
        t.teleportTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z + 0.5);
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    /** Bosses: the boss tag, or anything with the life of one. */
    public static boolean isBoss(LivingEntity e) {
        return e.getType().is(Tags.EntityTypes.BOSSES) || e.getMaxHealth() >= 300;
    }

    private static float exactly = -1;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onErased(LivingDamageEvent.Pre event) {
        if (exactly >= 0 && event.getSource().is(DamageTypes.MAGIC)) event.setNewDamage(Math.min(event.getNewDamage(), exactly));
    }

    /**
     * Damage no armour, barrier, resistance or per-hit cap can stop - the Lord's authority acting on the target's
     * existence. {@code fraction} of the target's maximum life plus {@code flat}; credited to the Lord (loot and
     * experience drop as for a kill). A boss loses exactly that much: what else makes the Lord's blows heavier does not count.
     */
    public static void erase(LivingEntity t, ServerPlayer lord, float fraction, float flat) {
        if (!t.isAlive() || t == lord) return;
        float amount = t.getMaxHealth() * fraction + flat;
        if (amount <= 0) return;
        float before = t.getHealth();
        DamageSource src = lord.damageSources().source(DamageTypes.MAGIC, lord);
        t.invulnerableTime = 0;
        t.setLastHurtByPlayer(lord);
        exactly = isBoss(t) ? amount : -1;
        try {
            t.hurt(src, amount);
        } finally {
            exactly = -1;
        }
        if (!t.isAlive()) return;
        float wanted = before - amount;
        if (t.getHealth() > wanted) {                                   // resisted or capped: the authority does not care
            if (wanted <= 0) {
                t.setHealth(0);
                t.die(src);
            } else {
                t.setHealth(wanted);
            }
        }
    }

    private static Vec3 aimPoint(ServerPlayer p, double range) {
        LivingEntity target = lookedAt(p, range);
        if (target != null) return target.position().add(0, target.getBbHeight() / 2, 0);
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getViewVector(1).scale(range));
        HitResult hit = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().add(0, 1.5, 0);
    }

    public static LivingEntity lookedAt(Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1).scale(range));
        AABB box = player.getBoundingBox().expandTowards(player.getViewVector(1).scale(range)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> e instanceof LivingEntity && e != player && !e.isSpectator(), range * range);
        Entity e = hit == null ? null : hit.getEntity();
        return e instanceof LivingEntity living ? living : null;
    }

    private static void ringWave(ServerLevel level, Vec3 c, float radius, float r, float g, float b, int ticks) {
        PacketHandler.sendToNearbyPlayers(new RingEffectPacket(c.x, c.y + 0.2, c.z, radius, ticks, r, g, b, 0.85f,
                1.4f, 1.8f, radius / ticks, true, true), level, c, 160);
    }

    /** Spirit body threads between the Lord and a creature. */
    private static void threads(ServerLevel level, ServerPlayer lord, Entity e) {
        PowerLooks.on(e, PowerLooks.Kind.THREAD, 26, 1, List.of(lord));
    }

    private static void sound(ServerLevel level, Entity at, SoundEvent s, float pitch) {
        sound(level, at.position(), s, pitch);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float pitch) {
        level.playSound(null, BlockPos.containing(at), s, SoundSource.PLAYERS, 3f, pitch);
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable("tensuralotm.lord_of_mysteries.skill");
    }

    @Override
    public MutableComponent getColoredName() {
        return getName().withColor(0xa9b8ff);
    }

    @Override
    public MutableComponent getSkillDescription() {
        return Component.translatable("tensuralotm.lord_of_mysteries.skill.description");
    }

    @Override
    public ResourceLocation getSkillIcon() {
        return com.mcslop.tensuralotm.TensuraLotm.id("textures/skill/lord_of_mysteries.png");
    }
}
