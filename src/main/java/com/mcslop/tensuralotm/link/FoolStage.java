package com.mcslop.tensuralotm.link;

import net.neoforged.neoforge.common.NeoForge;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.events.ProhibitionHandler;
import de.jakob.lotm.beyonders.abilities.sun.notarization.decree.Decrees;
import de.jakob.lotm.beyonders.abilities.death.passives.AbsoluteDeathAbility;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.mixin.FigurineAccess;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.beyonders.abilities.fool.MarionetteControllingAbility;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.entity.ModEntities;
import de.jakob.lotm.entity.custom.AvatarEntity;
import de.jakob.lotm.entity.custom.projectiles.PaperDaggerProjectileEntity;
import de.jakob.lotm.gui.custom.flaming_jump.FlamingJumpMenu;
import de.jakob.lotm.item.ModItems;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * What the Magician and the Bizarro Sorcerer do on their stage: false selves, sounds from nowhere, people nobody sees,
 * bones that slip any bond, wounds that end up on somebody else. The entries of the ability menu are in {@link FoolAbilities}.
 * How long anybody is taken in follows one rule: the weaker for all of it, your equals and betters for half, a boss for a quarter.
 */
public final class FoolStage {
    private FoolStage() {}

    private static final int SECOND = 20;
    private static final String FOOL = "fool", FALSE_SELF = "tensuralotm_false_self", KNOWS = "knows_the_trick", BONELESS = "boneless";
    private static final double EARSHOT = 24;

    private record FalseSelf(ServerLevel level, AvatarEntity body, UUID owner, long since, long until, Map<UUID, Integer> blows) {}

    private record Hidden(ServerLevel level, UUID owner, long since, long until, List<Integer> group) {}

    /** Owner -> the false self that stands for them. */
    private static final Map<UUID, FalseSelf> FALSE = new HashMap<>();
    private static final Map<UUID, Hidden> HIDDEN = new HashMap<>();

    private static long now() {
        return SignaturePowers.now();
    }

    static int sequence(LivingEntity e) {
        return Math.clamp(BeyonderData.getSequence(e), 0, 9);
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.fool." + key, args).withColor(SkillFx.color(FOOL)));
    }

    /** How much of a trick's time it works on this one. */
    public static long fooledFor(LivingEntity mob, LivingEntity fool, long whole) {
        if (PathwayCounters.isTensuraBoss(mob)) return whole / 4;
        return PowerLadder.rank(mob) >= PowerLadder.rank(fool) ? whole / 2 : whole;
    }

    private static boolean takenIn(LivingEntity mob, ServerPlayer fool, long since, long until) {
        return now() <= since + fooledFor(mob, fool, until - since) && !fool.getUUID().equals(SignaturePowers.markedBy(KNOWS, mob));
    }

    @Nullable
    private static ServerPlayer player(ServerLevel level, UUID id) {
        return level.getServer().getPlayerList().getPlayer(id);
    }

    // ---- Sequence 7, Illusion: a false you --------------------------------------------------------------------------------------------
    /** Ticks an illusion lasts. */
    public static int lasts(LivingEntity e) {
        return (15 + 3 * Math.max(0, 7 - sequence(e))) * SECOND;
    }

    /** Where this player looks, on the ground, no further than that. */
    private static Vec3 spot(ServerPlayer p, double reach) {
        Vec3 eye = p.getEyePosition();
        HitResult hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getType() == HitResult.Type.MISS ? hit.getLocation() : hit.getLocation().subtract(p.getLookAngle().scale(0.6));
        BlockHitResult down = p.level().clip(new ClipContext(at, at.subtract(0, 24, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return down.getType() == HitResult.Type.MISS ? p.position() : down.getLocation();
    }

    public static AvatarEntity falseSelf(ServerPlayer p) {
        AvatarEntity body = falseSelf(p, spot(p, 16), lasts(p));
        say(p, "false_self");
        return body;
    }

    public static boolean hasFalseSelf(ServerPlayer p) {
        FalseSelf f = FALSE.get(p.getUUID());
        return f != null && f.until >= now() && f.level == p.level() && f.body.isAlive();
    }

    static AvatarEntity falseSelf(ServerPlayer p, Vec3 at, int ticks) {
        end(FALSE.remove(p.getUUID()));
        ServerLevel level = p.serverLevel();
        AvatarEntity body = new AvatarEntity(ModEntities.AVATAR.get(), level, p.getUUID(), "none", 5);
        body.getPersistentData().putBoolean(FALSE_SELF, true);
        body.moveTo(at.x, at.y, at.z, p.getYRot(), 0);
        body.setYHeadRot(p.getYHeadRot());
        body.setCustomName(p.getDisplayName());
        body.setCustomNameVisible(true);
        level.addFreshEntity(body);
        body.removeFreeWill();                                                           // it looks alive, and does nothing
        body.goalSelector.addGoal(0, new FloatGoal(body));
        body.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(body, 1));
        body.goalSelector.addGoal(8, new RandomLookAroundGoal(body));
        FalseSelf f = new FalseSelf(level, body, p.getUUID(), now(), now() + ticks, new HashMap<>());
        FALSE.put(p.getUUID(), f);
        wearFace(f);
        SignaturePowers.later(2, () -> wearFace(f));                                       // those near learn of it a tick after it is there
        PowerLooks.mist(body);
        level.playSound(null, body.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1, 1);
        lure(f);
        return body;
    }

    private static void wearFace(FalseSelf f) {
        if (f.body.isAlive()) PacketDistributor.sendToPlayersTrackingEntity(f.body, new LesserPowers.Face(f.body.getId(), f.owner, 60));
    }

    private static void end(@Nullable FalseSelf f) {
        if (f == null || f.body.isRemoved()) return;
        PowerLooks.mist(f.body);
        f.level.playSound(null, f.body.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.8f);
        f.body.discard();
    }

    /** The false self this enemy takes for the player, or null. */
    @Nullable
    private static FalseSelf takenFor(LivingEntity mob, LivingEntity player) {
        FalseSelf f = FALSE.isEmpty() ? null : FALSE.get(player.getUUID());
        return f != null && player instanceof ServerPlayer p && f.body.isAlive() && f.level == mob.level() && f.body != mob && f.body.distanceTo(mob) < 32
                && !Allegiance.sameSide(p, mob) && takenIn(mob, p, f.since, f.until) ? f : null;
    }

    private static void lure(FalseSelf f) {
        ServerPlayer p = player(f.level, f.owner);
        if (p == null) return;
        for (Mob m : f.level.getEntitiesOfClass(Mob.class, f.body.getBoundingBox().inflate(32), m -> m.getTarget() == p || m.getTarget() == f.body)) {
            boolean taken = takenFor(m, p) != null;
            if (taken == (m.getTarget() == f.body)) continue;
            MarionetteLink.clearTarget(m);
            if (taken) MarionetteLink.setTarget(m, f.body);
        }
    }

    // ---- Sequence 7, Illusion: a false sound ---------------------------------------------------------------------------------------------
    /** @return how many turned their heads */
    public static int falseSound(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 at = spot(p, 32);
        SoundEvent[] sounds = {SoundEvents.CREEPER_PRIMED, SoundEvents.PLAYER_HURT, SoundEvents.GLASS_BREAK, SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value()};
        level.playSound(null, at.x, at.y + 1, at.z, sounds[p.getRandom().nextInt(sounds.length)], SoundSource.PLAYERS, 2, 1);
        int n = 0;
        for (Mob m : level.getEntitiesOfClass(Mob.class, AABB.ofSize(at, EARSHOT * 2, EARSHOT * 2, EARSHOT * 2), m -> m.isAlive() && !m.isNoAi())) {
            if (m instanceof AvatarEntity || Allegiance.sameSide(p, m) || p.getUUID().equals(SignaturePowers.markedBy(KNOWS, m))) continue;
            FoolingForms.lure(level, m, p, at, (int) fooledFor(m, p, 8 * SECOND));
            n++;
        }
        say(p, "false_sound", n);
        return n;
    }

    // ---- Sequence 7, Illusion: nothing to see; Sequence 4, Grand Illusion -----------------------------------------------------------------
    /** Somebody on your side you look at, or yourself. */
    public static LivingEntity nothingToSee(ServerPlayer p) {
        LivingEntity looked = friend(p, 16);
        hide(p, List.of(looked), lasts(p));
        say(p, looked == p ? "hidden.self" : "hidden.other", looked.getName());
        return looked;
    }

    private static LivingEntity friend(ServerPlayer p, int reach) {
        LivingEntity looked = AbilityUtil.getTargetEntity(p, reach, 1.5f, true, true);
        return looked != null && looked != p && looked.isAlive() && Allegiance.sameSide(p, looked) ? looked : p;
    }

    /** You and everyone of yours nearby go unseen, and a false you stays behind. @return how many are hidden */
    public static int grandIllusion(ServerPlayer p) {
        int ticks = (30 + 5 * Math.max(0, 4 - sequence(p))) * SECOND;
        List<LivingEntity> group = group(p, 16, 16);
        hide(p, group, ticks);
        falseSelf(p, p.position(), ticks);
        forget();                                                                          // and those who lost you find the false one
        PowerLooks.mist(p.serverLevel(), p.position().add(0, 1, 0), 4.5);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, SoundSource.PLAYERS, 1.5f, 0.7f);
        say(p, "grand_illusion", group.size());
        return group.size();
    }

    private static List<LivingEntity> group(ServerPlayer p, double radius, int most) {
        List<LivingEntity> out = new ArrayList<>(p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
                e -> e != p && e.isAlive() && !e.isSpectator() && !(e instanceof AvatarEntity) && Allegiance.sameSide(p, e)));
        out.sort(Comparator.comparingDouble(p::distanceToSqr));
        if (out.size() > most) out = new ArrayList<>(out.subList(0, most));
        out.addFirst(p);
        return out;
    }

    private static void hide(ServerPlayer p, List<LivingEntity> whom, int ticks) {
        ServerLevel level = p.serverLevel();
        List<Integer> ids = new ArrayList<>(whom.stream().map(LivingEntity::getId).toList());
        if (!ids.contains(p.getId())) ids.add(p.getId());
        for (LivingEntity e : whom) {
            HIDDEN.put(e.getUUID(), new Hidden(level, p.getUUID(), now(), now() + ticks, ids));
            PowerLooks.mist(e);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.8f, 1.3f);
        forget();
        show();
    }

    public static boolean isHidden(LivingEntity e) {
        Hidden h = HIDDEN.isEmpty() ? null : HIDDEN.get(e.getUUID());
        return h != null && h.until >= now();
    }

    /** Is this one hidden from the eyes of that one? */
    public static boolean hiddenFrom(LivingEntity eyes, LivingEntity e) {
        Hidden h = HIDDEN.isEmpty() ? null : HIDDEN.get(e.getUUID());
        if (h == null || h.until < now() || h.level != e.level() || h.group.contains(eyes.getId())) return false;
        ServerPlayer p = player(h.level, h.owner);
        return p != null && !Allegiance.sameSide(p, eyes) && takenIn(eyes, p, h.since, h.until);
    }

    /** Whoever strikes is seen. */
    private static void reveal(LivingEntity e) {
        Hidden h = HIDDEN.remove(e.getUUID());
        if (h == null) return;
        PowerLooks.veil(e, 0, List.of());
        PowerLooks.mist(e);
        if (e instanceof Player) say(e, "revealed");
    }

    /** Enemies lose those they can no longer see. */
    private static void forget() {
        for (Map.Entry<UUID, Hidden> one : List.copyOf(HIDDEN.entrySet())) {
            if (!(one.getValue().level.getEntity(one.getKey()) instanceof LivingEntity e)) continue;
            for (Mob m : one.getValue().level.getEntitiesOfClass(Mob.class, e.getBoundingBox().inflate(48), m -> m.getTarget() == e)) {
                if (!hiddenFrom(m, e)) continue;
                MarionetteLink.clearTarget(m);
            }
        }
    }

    /** Tells the players whom not to see: all but the group itself and those who see through it. */
    private static void show() {
        for (Map.Entry<UUID, Hidden> one : HIDDEN.entrySet()) {
            Hidden h = one.getValue();
            if (!(h.level.getEntity(one.getKey()) instanceof LivingEntity e)) continue;
            List<Integer> see = new ArrayList<>(h.group);
            for (ServerPlayer other : h.level.players()) if (!see.contains(other.getId()) && !hiddenFrom(other, e)) see.add(other.getId());
            PowerLooks.veil(e, (int) Math.min(3 * SECOND, h.until - now()), see);
        }
    }

    // ---- Sequence 7: Bone Softening --------------------------------------------------------------------------------------------------------
    @Nullable
    private static List<Holder<MobEffect>> bonds;

    private static List<Holder<MobEffect>> bonds() {
        if (bonds == null) {
            bonds = new ArrayList<>(Stream.of(TensuraMobEffects.WEBBED, TensuraMobEffects.MOVEMENT_INTERFERENCE, TensuraMobEffects.PARALYSIS).map(TensuraMobEffects::getReference).toList());
            bonds.add(MobEffects.MOVEMENT_SLOWDOWN);
        }
        return bonds;
    }

    /** When somebody may slip free, or use up a figurine, again. */
    private static final Map<UUID, Long> FREE_AGAIN = new HashMap<>(), PAPER_AGAIN = new HashMap<>();
    private static final int[] BONES_REST = {3, 4, 5, 6, 7, 8, 10, 12}, PAPER_REST = {10, 12, 15, 17, 20};

    private static boolean rests(Map<UUID, Long> until, ServerPlayer p) {
        Long again = until.get(p.getUUID());
        if (again == null) return false;
        if (again - now() > 60 * SECOND) until.remove(p.getUUID());                                // another world, another clock
        return again > now();
    }

    private static void rest(Map<UUID, Long> until, ServerPlayer p, int seconds) {
        until.put(p.getUUID(), now() + (long) seconds * SECOND);
    }

    /** Whether something really holds them: not just the slowness of some cold or mud. Who sneaks in a web wants to be there. */
    static boolean held(ServerPlayer p) {
        for (Holder<MobEffect> b : bonds()) {
            MobEffectInstance i = p.getEffect(b);
            if (i != null && (b != MobEffects.MOVEMENT_SLOWDOWN || i.getAmplifier() >= 5)) return true;
        }
        MobEffectInstance sleep = p.getEffect(ModEffects.ASLEEP);
        if (sleep != null && sleep.getAmplifier() >= 10) return true;                              // the hold of a Darkness Beyonder's hair
        if (p.getVehicle() instanceof LivingEntity holder && !Allegiance.sameSide(p, holder)) return true;
        return !p.isShiftKeyDown() && !p.isSpectator() && stuck(p.serverLevel(), p.getBoundingBox());
    }

    /** Bone Softening by itself: the 5 seconds in which nothing binds, then a rest. */
    public static boolean slipFree(ServerPlayer p) {
        if (!p.isAlive() || rests(FREE_AGAIN, p) || !held(p)) return false;
        rest(FREE_AGAIN, p, 5 + BONES_REST[Math.min(7, sequence(p))]);
        soften(p);
        return true;
    }

    /** LOTMCraft's own holds let go by themselves when they hear the word "escape". */
    /** Whatever holds this one lets go, and nothing else happens. */
    static void unbind(ServerPlayer p) {
        MobEffectInstance grip = p.getEffect(ModEffects.ASLEEP);
        if (grip != null && grip.getAmplifier() >= 10) p.removeEffect(ModEffects.ASLEEP);
        if (p.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.WEBBED))) p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.SILENCE));
        for (Holder<MobEffect> b : bonds()) p.removeEffect(b);
    }

    public static void soften(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        NeoForge.EVENT_BUS.post(new AbilityUsedEvent(level, p.position(), p, null, new String[]{"escape"}, 4, SECOND));
        MobEffectInstance grip = p.getEffect(ModEffects.ASLEEP);
        if (grip != null && grip.getAmplifier() >= 10) p.removeEffect(ModEffects.ASLEEP);
        if (p.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.WEBBED))) p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.SILENCE));   // the web over the mouth
        for (Holder<MobEffect> b : bonds()) p.removeEffect(b);
        SignaturePowers.mark(BONELESS, p, p, 5 * SECOND, 0);
        if (p.getVehicle() instanceof LivingEntity holder && !Allegiance.sameSide(p, holder)) p.stopRiding();
        level.sendParticles(ParticleTypes.ITEM_SLIME, p.getX(), p.getY(0.5), p.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
        level.playSound(null, p.blockPosition(), SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 1.2f, 0.6f);
        if (stuck(level, p.getBoundingBox())) slip(level, p);
        say(p, "bone_softening");
    }

    private static boolean stuck(ServerLevel level, AABB box) {
        return level.getBlockStates(box).anyMatch(s -> BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("web"));
    }

    /** Out of the web: the nearest free place, rather where you look. */
    private static void slip(ServerLevel level, ServerPlayer p) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        BlockPos from = p.blockPosition();
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos b : BlockPos.betweenClosed(from.offset(-6, -2, -6), from.offset(6, 3, 6))) {
            Vec3 at = Vec3.atBottomCenterOf(b);
            Vec3 way = at.subtract(p.position());
            double cost = way.length() - way.dot(look) * 0.5;
            if (cost >= least || !level.getBlockState(b.below()).blocksMotion()) continue;
            AABB box = p.getBoundingBox().move(way);
            if (!level.noCollision(p, box) || stuck(level, box) || !reaches(level, p, at)) continue;
            least = cost;
            best = at;
        }
        if (best != null) p.teleportTo(best.x, best.y, best.z);
    }

    /** It slips through bonds, not through walls. */
    private static boolean reaches(ServerLevel level, ServerPlayer p, Vec3 at) {
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, at.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS || BuiltInRegistries.BLOCK.getKey(level.getBlockState(hit.getBlockPos()).getBlock()).getPath().contains("web");
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        LivingEntity e = event.getEntity();
        if (event.getEffectInstance() == null || e.level().isClientSide() || !SignaturePowers.isMarked(BONELESS, e)) return;
        for (Holder<MobEffect> b : bonds()) if (event.getEffectInstance().getEffect().value() == b.value()) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    // ---- Damage Transfer: the wound goes to somebody else ------------------------------------------------------------------------------------
    /** @return how much was taken off the wounded, or -1 if there was no wound */
    public static float moveWound(ServerPlayer p, LivingEntity wounded) {
        float lost = wounded.getMaxHealth() - wounded.getHealth();
        if (lost <= 0) {
            AbilityUtil.sendActionBar(p, Component.translatable("ability.lotmcraft.damage_transfer.no_damage").withColor(SkillFx.color(FOOL)));
            return -1;
        }
        float amount = lost * Math.min(1, 0.5f + 0.1f * Math.max(0, 7 - sequence(p)));
        ServerLevel level = p.serverLevel();
        level.playSound(null, wounded.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6f, 0.1f);

        LivingEntity aimed = SignaturePowers.target(p, null);
        if (aimed != null && (aimed == wounded || aimed.distanceTo(p) > 24 || Allegiance.sameSide(p, aimed))) aimed = null;
        LivingEntity puppet = aimed != null ? null : MarionetteControllingAbility.getMarionettesOfPlayerInAllLevelsOrderedById(p).stream()
                .filter(m -> m != null && m != wounded && m.isAlive() && m.level() == level && m.distanceTo(p) < 64 && m.getHealth() > 1)
                .max(Comparator.comparingDouble(LivingEntity::getHealth)).orElse(null);
        if (puppet != null) {
            amount = Math.min(amount, puppet.getHealth() - 1);
            puppet.setHealth(puppet.getHealth() - amount);
            return moved(p, wounded, puppet, amount);
        }
        LivingEntity enemy = aimed != null ? aimed : UniquenessSkill.foes(p, 16).stream().filter(e -> e != wounded && !Allegiance.sameSide(p, e) && !(e instanceof AvatarEntity))
                .min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        if (enemy == null) {                                                                  // to a place of your own where it does less harm
            float mend = lost / 4;
            wounded.setHealth(wounded.getHealth() + mend);
            say(p, "wound.nobody");
            return mend;
        }
        if (PathwayCounters.isTensuraBoss(enemy)) amount = Math.min(amount, enemy.getMaxHealth() * 0.05f);
        else if (PowerLadder.rank(enemy) >= PowerLadder.rank(p)) amount /= 2;
        float before = enemy.getHealth();
        SignaturePowers.strike(p, enemy, amount);
        return moved(p, wounded, enemy, Math.min(amount, Math.max(0, before - enemy.getHealth())));
    }

    private static float moved(ServerPlayer p, LivingEntity wounded, LivingEntity bearer, float amount) {
        if (amount <= 0) {
            say(p, "wound.refused", bearer.getName());
            return 0;
        }
        wounded.setHealth(Math.min(wounded.getMaxHealth(), wounded.getHealth() + amount));
        PowerLooks.on(wounded, PowerLooks.Kind.THREAD, SECOND, 1, List.of(bearer));
        ((ServerLevel) bearer.level()).sendParticles(ParticleTypes.DAMAGE_INDICATOR, bearer.getX(), bearer.getY(0.6), bearer.getZ(), 8, 0.3, 0.4, 0.3, 0.1);
        bearer.level().playSound(null, bearer.blockPosition(), ModSounds.GRAFT_THREAD.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        say(p, "wound.moved", Math.round(amount), bearer.getName());
        return amount;
    }

    // ---- Sequence 4: a paper scapegoat ----------------------------------------------------------------------------------------------------------
    @Nullable
    private static List<Holder<MobEffect>> graveIlls;

    private static List<Holder<MobEffect>> graveIlls() {
        if (graveIlls == null) {
            graveIlls = new ArrayList<>(Stream.of(TensuraMobEffects.CURSE, TensuraMobEffects.FATAL_POISON, TensuraMobEffects.MAGICULE_POISON, TensuraMobEffects.CORROSION, TensuraMobEffects.INFECTION,
                    TensuraMobEffects.PETRIFICATION, TensuraMobEffects.SOUL_DRAIN, TensuraMobEffects.BLACK_BURN, TensuraMobEffects.DISINTEGRATING).map(TensuraMobEffects::getReference).toList());
            graveIlls.addAll(List.of(MobEffects.POISON, MobEffects.WITHER, ModEffects.PLAGUE, ModEffects.DISEASE, ModEffects.CORRODED, ModEffects.PETRIFICATION));
        }
        return graveIlls;
    }

    /** Where LOTMCraft lets no substitute stand in, none does here. */
    private static boolean noSubstitute(ServerPlayer p) {
        return AbsoluteDeathAbility.isEffectedByAbsoluteDeath(p) || Decrees.substitutesForbidden(p) || ProhibitionHandler.isInStandInsZone(p.position(), p.serverLevel(), sequence(p));
    }

    /** The paper goes by itself, but only when it is worth it: below two fifths of one's health, or for an ill that would last. */
    /** How whole the soul is, 0 to 1: without one left, Tensura lets people die mad, however sound the body is. */
    private static double soul(ServerPlayer p) {
        var existence = io.github.manasmods.tensura.storage.TensuraStorages.getExistenceFrom(p);
        var most = p.getAttribute(io.github.manasmods.tensura.registry.attribute.TensuraAttributes.MAX_SPIRITUAL_HEALTH);
        return existence == null || most == null || most.getValue() <= 0 ? 1 : Math.max(0, Math.min(1, existence.getSpiritualHealth() / most.getValue()));
    }

    /** The most of it somebody had since it last grew. A soul that has only just grown is far from full, and that is no wound. */
    private record Soul(double most, double whole) {}

    private static final Map<UUID, Soul> SOULS = new HashMap<>();

    private static boolean soulStruck(ServerPlayer p) {
        double now = soul(p), most = p.getAttributeValue(io.github.manasmods.tensura.registry.attribute.TensuraAttributes.MAX_SPIRITUAL_HEALTH);
        Soul was = SOULS.get(p.getUUID());
        if (was == null || was.most != most || now > was.whole) SOULS.put(p.getUUID(), was = new Soul(most, now));
        return now < 0.4 && was.whole >= 0.6;
    }

    public static boolean needPaper(ServerPlayer p) {
        if (!p.isAlive() || p.isCreative() || p.isSpectator() || rests(PAPER_AGAIN, p)) return false;
        boolean wounded = p.getHealth() < p.getMaxHealth() * 0.4f || soulStruck(p);
        if (!wounded) {
            boolean ill = false;
            for (Holder<MobEffect> one : graveIlls()) {
                MobEffectInstance i = p.getEffect(one);
                if (i != null && !i.isInfiniteDuration() && i.getDuration() > 3 * SECOND) ill = true;
            }
            if (!ill) return false;
        }
        if (figurine(p) < 0 || noSubstitute(p) || !scapegoat(p)) return false;
        rest(PAPER_AGAIN, p, PAPER_REST[Math.min(4, sequence(p))]);
        return true;
    }

    private static int figurine(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModItems.PAPER_FIGURINE_SUBSTITUTE.get())) return i;
        return -1;
    }

    /** Wounds, poison and curses pass into a paper figurine, which crumbles. */
    public static boolean scapegoat(ServerPlayer p) {
        List<MobEffectInstance> ills = p.getActiveEffects().stream().filter(i -> !i.getEffect().value().isBeneficial() && !i.isInfiniteDuration()).toList();
        float lost = p.getMaxHealth() - p.getHealth();
        int slot = figurine(p);
        double soul = soul(p);
        if (slot < 0 || lost <= 0 && ills.isEmpty() && !p.isOnFire() && soul >= 1) return false;
        p.getInventory().removeItem(slot, 1);
        FigurineAccess.tensuralotm$stock().computeIfPresent(p.getUUID(), (id, n) -> Math.max(0, n - 1));   // it can no longer take a blow as well
        int n = 0;
        for (MobEffectInstance i : ills) if (p.removeEffect(i.getEffect())) n++;
        lost = p.getMaxHealth() - p.getHealth();                                               // measured again: a curse takes a fifth of what one can have at all
        float share = Math.min(1, 0.5f + 0.1f * Math.max(0, 4 - sequence(p)));
        p.setHealth(p.getHealth() + lost * share);
        if (soul < 1) {                                                                       // what strikes the soul strikes paper too
            var existence = io.github.manasmods.tensura.storage.TensuraStorages.getExistenceFrom(p);
            existence.setSpiritualHealth(p.getAttributeValue(io.github.manasmods.tensura.registry.attribute.TensuraAttributes.MAX_SPIRITUAL_HEALTH) * (soul + (1 - soul) * share));
            existence.markDirty();
        }
        p.clearFire();
        ServerLevel level = p.serverLevel();
        Vec3 at = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(0.8)).add(0, 1.2, 0);
        com.mcslop.tensuralotm.skill.SkillFx.paper(level, p, at);
        level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.5f, 0.7f);
        level.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5f, 1.4f);
        say(p, "scapegoat", n);
        return true;
    }

    // ---- Flaming Jump: the group comes along ---------------------------------------------------------------------------------------------------------
    /** Whoever of yours would jump with you: none before Sequence 4. */
    public static List<LivingEntity> passengers(ServerPlayer p) {
        if (!BridgeConfig.FOOL_PATHWAY.get() || sequence(p) > 4) return List.of();
        List<LivingEntity> out = group(p, 6, 8);
        out.remove(p);
        return out;
    }

    public static void follow(ServerPlayer p, List<LivingEntity> who) {
        int i = 0;
        for (LivingEntity e : who) {
            if (!e.isAlive() || e.level() != p.level()) continue;
            double angle = Math.PI * 2 * i++ / Math.max(1, who.size());
            Vec3 beside = p.position().add(Math.cos(angle) * 1.5, 0, Math.sin(angle) * 1.5);
            if (!p.level().noCollision(e, e.getBoundingBox().move(beside.subtract(e.position())))) beside = p.position();
            e.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 3 * SECOND, 0, false, false, false));
            e.teleportTo(beside.x, beside.y, beside.z);
            e.resetFallDistance();
            e.clearFire();
            p.serverLevel().sendParticles(ParticleTypes.FLAME, beside.x, beside.y + 1, beside.z, 20, 0.3, 0.6, 0.3, 0.03);
        }
    }

    /** The far jump goes over LOTMCraft's map. It closes the map and then jumps, all in one tick. */
    @SubscribeEvent
    public static void onMapClosed(PlayerContainerEvent.Close event) {
        if (!(event.getContainer() instanceof FlamingJumpMenu menu) || !(event.getEntity() instanceof ServerPlayer p)) return;
        List<LivingEntity> who = passengers(p);
        if (who.isEmpty()) return;
        Vec3 from = p.position();
        SignaturePowers.later(1, () -> {
            if (p.position().distanceTo(from) > 3 && menu.getFireLocations().stream().anyMatch(f -> Vec3.atBottomCenterOf(f).distanceTo(p.position()) < 2)) follow(p, who);
        });
    }

    // ---- the paper weapon flies ------------------------------------------------------------------------------------------------------------------------
    /** Thrown, it leaves no paper behind. */
    private static final class Thrown extends PaperDaggerProjectileEntity {
        private final ServerPlayer by;
        private final float harm;

        private Thrown(ServerLevel level, ServerPlayer by, float harm) {
            super(level, by, harm);
            this.by = by;
            this.harm = harm;
        }

        @Override
        protected void onHitEntity(EntityHitResult hit) {
            discard();
            if (hit.getEntity() instanceof LivingEntity e) e.hurt(ModDamageTypes.source(level(), ModDamageTypes.IMPACT, by), harm);
        }

        @Override
        protected void onHitBlock(BlockHitResult hit) {
            discard();
        }
    }

    @SubscribeEvent
    public static void onThrow(PlayerInteractEvent.RightClickItem event) {
        Player who = event.getEntity();
        ItemStack sword = event.getItemStack();
        if (event.getHand() != InteractionHand.MAIN_HAND || !sword.is(ModItems.PAPER_SWORD.get()) || !BridgeConfig.FOOL_PATHWAY.get()) return;
        if (!BeyonderData.getPathway(who).equals(FOOL) || BeyonderData.getSequence(who) > 7 || who.getCooldowns().isOnCooldown(sword.getItem())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (who instanceof ServerPlayer p) throwSword(p, sword);
    }

    public static PaperDaggerProjectileEntity throwSword(ServerPlayer p, ItemStack sword) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Thrown t = new Thrown(level, p, 7 + Math.max(0, 7 - sequence(p)));
        Vec3 from = p.getEyePosition().add(look).subtract(0, 0.2, 0);
        t.setPos(from.x, from.y, from.z);
        t.shoot(look.x, look.y, look.z, 1.8f, 0);
        level.addFreshEntity(t);
        level.playSound(null, p.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1, 0.8f);
        p.getCooldowns().addCooldown(sword.getItem(), SECOND / 2);
        sword.hurtAndBreak(3, p, EquipmentSlot.MAINHAND);
        return t;
    }

    // ---- eyes and blows ----------------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity(), next = event.getNewAboutToBeSetTarget();
        if (next == null || mob.level().isClientSide() || HIDDEN.isEmpty() && FALSE.isEmpty()) return;
        FalseSelf f = takenFor(mob, next);
        if (f != null) event.setNewAboutToBeSetTarget(f.body);
        else if (hiddenFrom(mob, next)) event.setNewAboutToBeSetTarget(null);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (on.level().isClientSide()) return;
        LivingEntity by = event.getSource().getEntity() instanceof LivingEntity l ? l : null;
        if (on instanceof AvatarEntity body && on.getPersistentData().getBoolean(FALSE_SELF)) {
            event.setCanceled(true);
            if (by != null) pierce(body, by);
            return;
        }
        if (by == null || by == on) return;
        if (!HIDDEN.isEmpty() && HIDDEN.containsKey(by.getUUID())) reveal(by);
        FoolingForms.wake(on);
        if (FALSE.containsKey(by.getUUID())) SignaturePowers.mark(KNOWS, on, by, 20 * SECOND, 0);
    }

    /** The blow goes through it. The weak need three to understand, others one. */
    private static void pierce(AvatarEntity body, LivingEntity by) {
        FalseSelf f = FALSE.values().stream().filter(x -> x.body == body).findFirst().orElse(null);
        ServerPlayer p = f == null ? null : player(f.level, f.owner);
        if (p == null || by == p) return;
        PowerLooks.mist(f.level, body.getBoundingBox().getCenter(), 0.6);
        int blows = f.blows.merge(by.getUUID(), 1, Integer::sum);
        if (by instanceof Player) {
            FALSE.remove(f.owner);
            end(f);
            return;
        }
        if (blows < (PathwayCounters.isTensuraBoss(by) || PowerLadder.rank(by) >= PowerLadder.rank(p) ? 1 : 3)) return;
        SignaturePowers.mark(KNOWS, by, p, 20 * SECOND, 0);
        if (by instanceof Mob m && m.getTarget() == body) MarionetteLink.clearTarget(m);
    }

    /** One that was saved with the world has nobody left whom it stands for. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof AvatarEntity && event.getEntity().getPersistentData().getBoolean(FALSE_SELF)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (now() % 10 != 0 || FALSE.isEmpty() && HIDDEN.isEmpty()) return;
        for (FalseSelf f : List.copyOf(FALSE.values())) {
            if (f.until < now() || f.body.isRemoved() || player(f.level, f.owner) == null) {
                FALSE.remove(f.owner);
                end(f);
            } else {
                lure(f);
                if (now() % SECOND == 0) wearFace(f);
            }
        }
        HIDDEN.values().removeIf(h -> h.until < now());
        forget();
        if (now() % SECOND == 0) show();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        FALSE.clear();
        HIDDEN.clear();
        FREE_AGAIN.clear();
        PAPER_AGAIN.clear();
        SOULS.clear();
    }
}
