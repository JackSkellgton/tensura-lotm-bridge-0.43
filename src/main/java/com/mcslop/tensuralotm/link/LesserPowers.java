package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.mixin.GateOwnerAccess;
import com.mcslop.tensuralotm.mixin.PlannedFormAccess;
import com.mcslop.tensuralotm.mixin.PuppeteeringAccess;
import com.mcslop.tensuralotm.mixin.SoulStoreAccess;
import com.mcslop.tensuralotm.mixin.UndyingSealAccess;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.beyonders.abilities.death.UndyingSealAbility;
import de.jakob.lotm.beyonders.abilities.fool.MarionetteControllingAbility;
import de.jakob.lotm.beyonders.abilities.sun.SunPurity;
import de.jakob.lotm.beyonders.abilities.sun.notarization.decree.Decrees;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.entity.custom.ability_entities.death_pathway.UnderworldGateEntity;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * What the abilities of Sequences 6 to 4 of the Fool, the Sun and Death do beside what LOTMCraft has them do. Smaller
 * than {@link SignaturePowers}, whose marks and clock they share, and made to reach Tensura's creatures and skills.
 */
public final class LesserPowers {
    private LesserPowers() {}

    private static final int SECOND = 20, MINUTE = 1200;
    private static final String FOOL = "fool", SUN = "sun", DEATH = "death";
    private static final int FACE = 10 * SECOND, FACE_REST = 20 * SECOND, STAGE_REST = 3 * SECOND, BLOCK = 15 * SECOND, NOON = 30 * SECOND, SEAL = 10 * MINUTE;
    private static final double NOON_RADIUS = 40, GATE_RADIUS = 8, STRING_REACH = 8;

    private record Strung(long since, int whole) {}

    private record Fallen(ServerLevel level, Mob dead, Vec3 at, long when) {}

    private record Noon(ServerLevel level, Vec3 center, UUID owner, long until) {}

    private static final Map<UUID, ResourceLocation> LAST_SKILL = new HashMap<>();
    /** Caster and target -> since when the threads pull. */
    private static final Map<String, Strung> STRUNG = new HashMap<>();
    private static final List<Fallen> FALLEN = new ArrayList<>();
    private static final List<Noon> NOONS = new ArrayList<>();
    private static final Map<UUID, Long> WEARING = new HashMap<>();              // the Fool whose face they wear -> until when
    /** Their marionettes at the moment of the swap: LOTMCraft finds them by walking through every creature of every world. */
    private static final Map<UUID, List<LivingEntity>> FACES_OF = new HashMap<>();
    private static final Map<String, Long> READY = new HashMap<>();
    private static final Map<UUID, String> GREETED = new HashMap<>();

    private static long now() {
        return SignaturePowers.now();
    }

    private static boolean on(@Nullable LivingEntity e) {
        return e instanceof ServerPlayer p && BridgeConfig.LESSER_POWERS.get() && BeyonderData.isBeyonder(p);
    }

    private static void say(LivingEntity to, String pathway, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.lesser." + key, args).withColor(SkillFx.color(pathway)));
    }

    private static boolean rested(ServerPlayer p, String what, int ticks) {
        String key = p.getUUID() + what;
        if (READY.getOrDefault(key, 0L) > now()) return false;
        READY.put(key, now() + ticks);
        return true;
    }

    /** Those far above you are not taken in. */
    private static boolean seesThrough(LivingEntity e, ServerPlayer p) {
        return PathwayCounters.isTensuraBoss(e) || PowerLadder.rank(e) > PowerLadder.rank(p) + 1;
    }

    // ---- the casts ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUsed(AbilityUsedEvent event) {
        Ability a = event.getAbility();
        if (a == null || !on(event.getEntity())) return;
        ServerPlayer p = (ServerPlayer) event.getEntity();
        int mode = SignaturePowers.form(p, a);
        try {
            cast(p, a, mode, event.getAbilityTarget(), event.getPosition());
        } catch (RuntimeException ex) {
            TensuraLotm.LOGGER.error("The power beside {} failed", a.getId(), ex);
        }
    }

    public static void cast(ServerPlayer p, Ability a, int mode, @Nullable LivingEntity given, @Nullable Vec3 at) {
        switch (a.getId()) {
            case "notary_debuff_ability" -> {
                if (mode == 0) sayItIsNot(p, given);
            }
            case "light_of_holiness_ability" -> free(p, at == null ? p.position() : at);
            case "unshadowed_domain_ability" -> {
                NOONS.removeIf(n -> n.owner.equals(p.getUUID()));
                NOONS.add(new Noon(p.serverLevel(), p.position(), p.getUUID(), now() + NOON));
                say(p, SUN, "unshadowed_domain_ability");
            }
            case "restruction_ability" -> {
                if (mode == 0) getUp(p);
            }
            case "undying_seal_ability" -> {
                if (!sealed(p)) return;                                              // undone by somebody's purification
                UndyingSealAccess.tensuralotm$sealed().put(p.getUUID(), p.level().getGameTime() + SEAL);
                say(p, DEATH, "undying_seal_ability", SEAL / MINUTE);
            }
            default -> {
                if (a.getRequirements().containsKey(FOOL)) wholeStage(p, a, mode, given);
            }
        }
    }

    // ---- Fool 6: a face among their own --------------------------------------------------------------------------------------------
    /** The kind of creature this player looks like, or null. */
    @Nullable
    private static ResourceLocation worn(Player p) {
        if (!p.hasData(ModAttachments.SHAPE_SHIFT)) return null;
        String shape = p.getData(ModAttachments.SHAPE_SHIFT).getShape();
        if (shape == null || shape.isEmpty() || shape.startsWith("player:")) return null;
        String[] parts = shape.split(":");
        ResourceLocation id = parts.length < 2 ? null : ResourceLocation.tryBuild(parts[0], parts[1]);
        return id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id) ? id : null;
    }

    /** An orc and an Orc Lord, a zombie and a zombie villager: the name of the one is in the name of the other. */
    public static boolean kin(ResourceLocation worn, LivingEntity e) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (id.equals(worn)) return true;
        if (!id.getNamespace().equals(worn.getNamespace())) return false;
        String a = "_" + id.getPath() + "_", b = "_" + worn.getPath() + "_";
        return a.contains(b) || b.contains(a);
    }

    private static boolean taken(LivingEntity mob, LivingEntity target) {
        if (!(target instanceof ServerPlayer p) || !on(p) || mob instanceof Player || SignaturePowers.isMarked("unmasked", p)) return false;
        ResourceLocation worn = worn(p);
        return worn != null && kin(worn, mob) && !seesThrough(mob, p);
    }

    private static void mingle(ServerPlayer p) {
        ResourceLocation worn = worn(p);
        if (worn == null) {
            GREETED.remove(p.getUUID());
            return;
        }
        for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.isAlive() && kin(worn, m))) {
            if (!taken(m, p)) continue;
            if (m.getTarget() == p) MarionetteLink.clearTarget(m);
            if (!worn.toString().equals(GREETED.put(p.getUUID(), worn.toString()))) say(p, FOOL, "shape_shifting_ability", m.getType().getDescription());
        }
    }

    // ---- Fool 5: strings on the hand ----------------------------------------------------------------------------------------------
    private static void pull(MinecraftServer server) {
        if (!(LOTMCraft.abilityHandler.getById("puppeteering_ability") instanceof PuppeteeringAccess threads)) return;
        Set<String> still = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            LivingEntity one = threads.tensuralotm$single().get(p.getUUID());
            if (one != null) pull(p, one, threads, 1, still);
            Set<UUID> many = threads.tensuralotm$mass().get(p.getUUID());
            if (many != null) for (UUID id : List.copyOf(many)) if (p.serverLevel().getEntity(id) instanceof LivingEntity e && e != one) pull(p, e, threads, 8, still);
        }
        STRUNG.keySet().retainAll(still);
    }

    private static void pull(ServerPlayer p, LivingEntity puppet, PuppeteeringAccess threads, int times, Set<String> still) {
        if (!on(p) || !puppet.isAlive() || !(puppet instanceof Mob m) || m.level() != p.level()) return;
        String key = p.getUUID() + "/" + m.getUUID();
        still.add(key);
        Strung s = STRUNG.computeIfAbsent(key, k -> new Strung(now(), Math.max(SECOND, threads.tensuralotm$time(p, m, times))));
        if (now() - s.since < s.whole / 2) return;
        if (!SignaturePowers.isMarked("strung", m)) say(p, FOOL, "puppeteering_ability", m.getName());
        SignaturePowers.mark("strung", m, p, SECOND, 0);
        if (now() % SECOND == 0) raiseHand(p, m);
    }

    /** It strikes the nearest of its own. Its feet are bound by the threads, so its blow reaches further than its arm. */
    public static boolean raiseHand(ServerPlayer p, Mob puppet) {
        LivingEntity own = puppet.level().getEntitiesOfClass(LivingEntity.class, puppet.getBoundingBox().inflate(STRING_REACH), e -> e != puppet && e != p && e.isAlive()
                        && !(e instanceof Player) && !Allegiance.sameSide(p, e) && (e.getType() == puppet.getType() || e instanceof Enemy))
                .stream().min(Comparator.comparingDouble(puppet::distanceToSqr)).orElse(null);
        if (own == null) return false;
        puppet.lookAt(EntityAnchorArgument.Anchor.EYES, own.getEyePosition());
        puppet.swing(InteractionHand.MAIN_HAND, true);
        float arm = puppet.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? (float) puppet.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2;
        boolean above = PowerLadder.rank(own) > PowerLadder.rank(puppet) + 1;
        SignaturePowers.strike(p, own, above ? arm : Math.max(arm, own.getMaxHealth() * 0.06f));
        ServerLevel level = (ServerLevel) puppet.level();
        Vec3 from = puppet.getEyePosition(), d = own.getBoundingBox().getCenter().subtract(from);
        for (int i = 1; i <= 8; i++) level.sendParticles(ParticleTypes.CRIT, from.x + d.x * i / 8, from.y + d.y * i / 8, from.z + d.z * i / 8, 1, 0.02, 0.02, 0.02, 0);
        level.playSound(null, own.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 0.8f, 0.7f);
        return true;
    }

    // ---- Fool 4: the whole stage -------------------------------------------------------------------------------------------------
    private static List<LivingEntity> marionettes(ServerPlayer p) {
        List<LivingEntity> out = new ArrayList<>(MarionetteControllingAbility.getMarionettesOfPlayerInAllLevelsOrderedById(p));
        out.removeIf(m -> m == null || !m.isAlive() || m instanceof Phantom || m instanceof Player);
        return out;
    }

    /** Every marionette that holds a Worm of Spirit does what its master does. */
    public static int wholeStage(ServerPlayer p, Ability a, int mode, @Nullable LivingEntity given) {
        if (BeyonderData.getSequence(p) > 4 || !BeyonderData.getPathway(p).equals(FOOL)) return 0;
        if (!a.canBeUsedByNPC || a instanceof ToggleAbility) return 0;
        List<LivingEntity> cast = marionettes(p);
        cast.removeIf(m -> m.level() != p.level() || m.distanceTo(p) > 64 || !m.getData(ModAttachments.MARIONETTE_COMPONENT.get()).hasWorm());
        if (cast.isEmpty() || !rested(p, "stage", STAGE_REST)) return 0;
        cast.sort(Comparator.comparingDouble(p::distanceToSqr));
        LivingEntity aimed = given != null ? given : AbilityUtil.getTargetEntity(p, 48, 2);
        LivingEntity at = aimed == null || aimed == p || Allegiance.sameSide(p, aimed) ? null : aimed;
        int n = Math.min(5, cast.size());
        for (int i = 0; i < n; i++) {
            LivingEntity m = cast.get(i);
            SignaturePowers.later(2 + 3 * i, () -> {                                      // one after the other, not all in one tick
                if (!m.isAlive() || !(m.level() instanceof ServerLevel level)) return;
                if (at != null && at.isAlive() && at.level() == level) {
                    if (m instanceof Mob mob) MarionetteLink.setTarget(mob, at);
                    m.lookAt(EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
                } else {
                    m.setYRot(p.getYRot());
                    m.setYHeadRot(p.getYHeadRot());
                    m.setXRot(p.getXRot());
                }
                if (a instanceof SelectableAbility s) ((PlannedFormAccess) s).tensuralotm$planned().put(m.getUUID(), mode);       // the same form, not any
                a.useAbility(level, m, false, false, false, false);
                com.mcslop.tensuralotm.link.PowerLooks.mist(m);
            });
        }
        say(p, FOOL, "whole_stage", n);
        return n;
    }

    // ---- Fool 4: which one is me? --------------------------------------------------------------------------------------------------
    /** A player has just changed places with one of their marionettes. */
    public static void swapped(ServerPlayer p) {
        if (!on(p) || BeyonderData.getSequence(p) > 4 || !rested(p, "face", FACE_REST)) return;
        WEARING.put(p.getUUID(), now() + FACE);
        SignaturePowers.later(3, () -> {                                                  // once both stand where they should
            List<LivingEntity> faces = marionettes(p);
            FACES_OF.put(p.getUUID(), faces);
            showFaces(p, faces);
            for (LivingEntity f : faces) {
                for (Mob m : f.level().getEntitiesOfClass(Mob.class, f.getBoundingBox().inflate(48), m -> m.getTarget() == p)) {
                    LivingEntity instead = decoy(p, m);
                    if (instead == null) continue;
                    MarionetteLink.clearTarget(m);
                    MarionetteLink.setTarget(m, instead);
                }
                com.mcslop.tensuralotm.link.PowerLooks.mist(f);
            }
            if (!faces.isEmpty()) say(p, FOOL, "which_one", faces.size());
        });
    }

    /** Which of the marionettes this enemy takes for the Fool; null if it knows. */
    @Nullable
    private static LivingEntity decoy(ServerPlayer p, Mob enemy) {
        if (WEARING.getOrDefault(p.getUUID(), 0L) < now() || SignaturePowers.isMarked("knows", enemy) || seesThrough(enemy, p) || Allegiance.sameSide(p, enemy)) return null;
        return FACES_OF.getOrDefault(p.getUUID(), List.of()).stream().filter(m -> m != enemy && m.isAlive() && m.level() == enemy.level() && m.distanceTo(enemy) < 48).min(Comparator.comparingDouble(enemy::distanceToSqr)).orElse(null);
    }

    private static void showFaces(ServerPlayer p, List<LivingEntity> faces) {
        int left = (int) (WEARING.getOrDefault(p.getUUID(), 0L) - now());
        if (left > 0) for (LivingEntity f : faces) PacketDistributor.sendToPlayersTrackingEntity(f, new Face(f.getId(), p.getUUID(), Math.min(left, 30)));
    }

    /** On the client: entity id -> whose face it wears, and until when. */
    public record Borrowed(UUID of, long until) {}

    public static final Map<Integer, Borrowed> FACES = new ConcurrentHashMap<>();

    public record Face(int entity, UUID of, int ticks) implements CustomPacketPayload {
        public static final Type<Face> TYPE = new Type<>(TensuraLotm.id("borrowed_face"));
        public static final StreamCodec<FriendlyByteBuf, Face> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Face::entity, UUIDUtil.STREAM_CODEC, Face::of,
                ByteBufCodecs.VAR_INT, Face::ticks, Face::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(Face.TYPE, Face.CODEC, LesserPowers::onFace);
    }

    private static void onFace(Face face, IPayloadContext context) {
        context.enqueueWork(() -> {
            long now = System.currentTimeMillis();
            FACES.values().removeIf(b -> b.until < now);                                  // of those that are no longer drawn
            FACES.put(face.entity(), new Borrowed(face.of(), now + face.ticks() * 50L));
        });
    }

    // ---- Sun 6: God says it's not effective ----------------------------------------------------------------------------------------
    /** Every Tensura skill press, so that it can be taken back. */
    public static void pressed(LivingEntity e, ManasSkillInstance i) {
        if (!(i.getSkill() instanceof LotmAbilitySkill)) LAST_SKILL.put(e.getUUID(), i.getSkillId());
    }

    public static int sayItIsNot(ServerPlayer p, @Nullable LivingEntity given) {
        List<LivingEntity> at = new ArrayList<>();
        if (given != null) at.add(given);
        else if (BeyonderData.getSequence(p) <= 4) at.addAll(Decrees.cone(p, 20));
        else {
            LivingEntity t = AbilityUtil.getTargetEntity(p, 20, 2);
            if (t != null) at.add(t);
        }
        Component name = null;
        int n = 0;
        for (LivingEntity t : at) {
            if (t == p || Allegiance.sameSide(p, t) || PowerLadder.rank(t) > PowerLadder.rank(p) + 2) continue;
            Component denied = deny(t);
            if (denied == null) continue;
            name = denied;
            n++;
            say(t, SUN, "denied", denied);
        }
        if (n == 1) say(p, SUN, "notary_debuff_ability", name);
        else if (n > 1) say(p, SUN, "notary_debuff_ability.many", n);
        return n;
    }

    /** The last skill it used, or else the best of its defences, does nothing for a while. */
    @Nullable
    private static Component deny(LivingEntity t) {
        var storage = SkillAPI.getSkillsFrom(t);
        if (storage == null) return null;
        ResourceLocation last = LAST_SKILL.get(t.getUUID());
        ManasSkillInstance what = last == null ? null : storage.getLearnedSkills().stream().filter(i -> last.equals(i.getSkillId())).findFirst().orElse(null);
        if (what == null) what = DefenceSeal.defensiveSkills(t).stream().filter(i -> !DefenceSeal.isSealed(t, i)).findFirst().orElse(null);
        if (what == null) return null;
        for (int mode = 0; mode < Math.max(1, what.getModes()); mode++) what.setCoolDown(Math.max(what.getCoolDown(mode), BLOCK / SECOND), mode);
        what.markDirty();
        DefenceSeal.seal(t, what.getSkillId(), BLOCK);
        com.mcslop.tensuralotm.link.PowerLooks.blessed(t);
        return what.getSkill().getName();
    }

    // ---- Sun 5: what holiness frees from -------------------------------------------------------------------------------------------
    @Nullable
    private static List<Holder<MobEffect>> ailments;

    /** What Tensura does to body and mind that the Sun burns away. Also called wherever LOTMCraft itself cleanses somebody. */
    public static int purge(LivingEntity e) {
        if (e.level().isClientSide() || !BridgeConfig.LESSER_POWERS.get()) return 0;
        if (ailments == null) {
            ailments = Stream.of(TensuraMobEffects.CURSE, TensuraMobEffects.FEAR, TensuraMobEffects.INSANITY, TensuraMobEffects.MIND_CONTROL, TensuraMobEffects.HYPNOSIS,
                    TensuraMobEffects.CONFUSION, TensuraMobEffects.FATAL_POISON, TensuraMobEffects.MAGICULE_POISON, TensuraMobEffects.CORROSION, TensuraMobEffects.INFECTION,
                    TensuraMobEffects.SOUL_DRAIN, TensuraMobEffects.OPPRESSION, TensuraMobEffects.PETRIFICATION, TensuraMobEffects.PARALYSIS).map(TensuraMobEffects::getReference).toList();
        }
        int n = 0;
        for (Holder<MobEffect> a : ailments) {
            MobEffectInstance i = e.getEffect(a);
            if (i != null && !i.isInfiniteDuration() && e.removeEffect(a)) n++;
        }
        return n;
    }

    /** @return how many friends stood in the light */
    public static int free(ServerPlayer p, Vec3 at) {
        int n = 0;
        for (LivingEntity a : UniquenessSkill.allies(p, 96)) {
            if (a.position().distanceTo(at) > 8) continue;
            SunPurity.purify(a, p, 5 * SECOND);                                          // LOTMCraft's own curses
            purge(a);
            n++;
            com.mcslop.tensuralotm.link.PowerLooks.blessed(a);
        }
        if (n > 0) say(p, SUN, "light_of_holiness_ability", n);
        return n;
    }

    // ---- Sun 4: no shadow to hide in ---------------------------------------------------------------------------------------------
    private static boolean hides(Holder<MobEffect> e) {
        return e.is(MobEffects.INVISIBILITY) || e.value() == ModEffects.CONCEALMENT.value() || e.value() == TensuraMobEffects.PRESENCE_CONCEALMENT.get()
                || e.value() == TensuraMobEffects.SHADOW_STEP.get();
    }

    private static boolean inTheLight(LivingEntity e) {
        for (Noon n : NOONS) {
            if (n.until < now() || n.level != e.level() || e.position().distanceTo(n.center) > NOON_RADIUS || n.owner.equals(e.getUUID())) continue;
            if (n.level.getServer().getPlayerList().getPlayer(n.owner) instanceof ServerPlayer p && Allegiance.sameSide(p, e)) continue;
            return true;
        }
        return false;
    }

    private static void shine() {
        NOONS.removeIf(n -> n.until < now());
        for (Noon n : NOONS) {
            for (LivingEntity e : n.level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(n.center, NOON_RADIUS * 2, NOON_RADIUS * 2, NOON_RADIUS * 2), LivingEntity::isAlive)) {
                if (e.isSpectator() || !inTheLight(e)) continue;
                for (MobEffectInstance i : List.copyOf(e.getActiveEffects())) if (hides(i.getEffect())) e.removeEffect(i.getEffect());
                if (now() % SECOND == 0 && BeyonderData.isBeyonder(e)) Decrees.seal(e, Decrees.HIDING, SECOND + 5);
            }
        }
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (!NOONS.isEmpty() && event.getEffectInstance() != null && !event.getEntity().level().isClientSide() && hides(event.getEffectInstance().getEffect()) && inTheLight(event.getEntity())) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    // ---- Death 6 and 5: those who have just died ---------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob dead) || !(dead.level() instanceof ServerLevel level) || !BridgeConfig.LESSER_POWERS.get()) return;
        LAST_SKILL.remove(dead.getUUID());
        if (dead instanceof LostControlEntity || BeyonderData.isBeyonder(dead) || Allegiance.master(dead) != null || PathwayCounters.isTensuraBoss(dead)) return;
        if (atTheDoor(level, dead)) return;
        FALLEN.add(new Fallen(level, dead, dead.position(), now()));
        if (FALLEN.size() > 48) FALLEN.remove(0);
    }

    /** Creatures that died near you in the last half minute get up as what they were. */
    public static int getUp(ServerPlayer p) {
        int most = Math.min(8, 9 - BeyonderData.getSequence(p)), n = 0;
        double rank = PowerLadder.rank(p);
        for (int i = FALLEN.size() - 1; i >= 0 && n < most && SignaturePowers.risenOf(p) + n < 12; i--) {
            Fallen f = FALLEN.get(i);
            if (f.level != p.level() || f.when < now() - 30 * SECOND || f.at.distanceTo(p.position()) > 24 || PowerLadder.rank(f.dead) > rank) continue;
            FALLEN.remove(i);
            SignaturePowers.later(10 + 4 * n, () -> SignaturePowers.raise(f.level, f.dead, p.getUUID()));
            n++;
        }
        if (n > 0) say(p, DEATH, "restruction_ability", n);
        return n;
    }

    /** Whoever dies before the open Door to the Underworld goes through it, into its owner's keeping. */
    private static boolean atTheDoor(ServerLevel level, Mob dead) {
        for (UnderworldGateEntity gate : level.getEntitiesOfClass(UnderworldGateEntity.class, dead.getBoundingBox().inflate(GATE_RADIUS))) {
            UUID owner = ((GateOwnerAccess) gate).tensuralotm$owner();
            ServerPlayer p = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
            if (p != null && on(p) && keep(p, dead)) return true;
        }
        return false;
    }

    private static boolean keep(ServerPlayer p, Mob dead) {
        int seq = SoulStoreAccess.tensuralotm$sequence(p);
        if (seq < 0 || PowerLadder.rank(dead) > PowerLadder.rank(p)) return false;
        if (SoulStoreAccess.tensuralotm$souls(p).size() >= SoulStoreAccess.tensuralotm$most(seq)) {     // it would push out the oldest
            say(p, DEATH, "door_full");
            return false;
        }
        SoulStoreAccess.tensuralotm$add(p, SoulStoreAccess.tensuralotm$soul(dead));
        ServerLevel level = (ServerLevel) dead.level();
        level.sendParticles(ParticleTypes.SCULK_SOUL, dead.getX(), dead.getY(0.5), dead.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
        level.playSound(null, dead.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2, 0.7f);
        say(p, DEATH, "door_to_the_underworld_ability", dead.getName());
        return true;
    }

    // ---- Death 4: the seal upon the artifacts --------------------------------------------------------------------------------------
    /** No Sealed Artifact may take its price from this player now. */
    public static boolean sealed(Player p) {
        return UndyingSealAbility.isSealed(p.getUUID(), p.level().getGameTime());
    }

    // ---- hits and eyes -----------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity hit = event.getEntity();
        if (hit.level().isClientSide() || !(event.getSource().getEntity() instanceof LivingEntity by) || by == hit) return;
        if (!(by instanceof Player) && SignaturePowers.isMarked("strung", hit)) {
            event.setCanceled(true);                                                       // a blow would tear the threads
            return;
        }
        if (!(by instanceof ServerPlayer p) || !on(p)) return;
        ResourceLocation worn = worn(p);
        if (worn != null && kin(worn, hit)) {
            if (!SignaturePowers.isMarked("unmasked", p)) say(p, FOOL, "unmasked");
            SignaturePowers.mark("unmasked", p, p, 30 * SECOND, 0);
        }
        if (WEARING.containsKey(p.getUUID())) SignaturePowers.mark("knows", hit, p, FACE, 0);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !(event.getNewAboutToBeSetTarget() instanceof ServerPlayer p) || !on(p)) return;
        if (taken(mob, p)) {
            event.setNewAboutToBeSetTarget(null);
            return;
        }
        LivingEntity instead = WEARING.isEmpty() ? null : decoy(p, mob);
        if (instead != null && instead != mob) event.setNewAboutToBeSetTarget(instead);
    }

    // ---- time --------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = now();
        if (now % 5 != 0) return;
        if (!NOONS.isEmpty()) shine();
        if (now % 10 != 0 || !BridgeConfig.LESSER_POWERS.get()) return;
        pull(event.getServer());
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) if (on(p)) mingle(p);
        if (now % SECOND != 0) return;
        FALLEN.removeIf(f -> f.when < now - 30 * SECOND);
        WEARING.values().removeIf(until -> until < now);
        READY.values().removeIf(until -> until < now);
        FACES_OF.keySet().retainAll(WEARING.keySet());
        for (UUID id : WEARING.keySet()) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
            if (p != null) showFaces(p, FACES_OF.getOrDefault(id, List.of()));
        }
        if (now % MINUTE == 0 && LAST_SKILL.size() > 512) LAST_SKILL.clear();               // creatures that went without dying
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_SKILL.remove(id);
        WEARING.remove(id);
        GREETED.remove(id);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LAST_SKILL.clear();
        STRUNG.clear();
        FALLEN.clear();
        NOONS.clear();
        WEARING.clear();
        FACES_OF.clear();
        READY.clear();
        GREETED.clear();
    }
}
