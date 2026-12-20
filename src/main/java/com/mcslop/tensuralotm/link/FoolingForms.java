package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.fool.FoolingAbility;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.TensuraSkill;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToIntFunction;

/**
 * Fooling in five forms, under LOTMCraft's own id, so that its wheel, its keys and Tensura's slots all know them. The
 * first is LOTMCraft's own. The others fool one thing each: whom they take for a friend, what they see, what their
 * body takes for healing, and what their own skills do.
 */
public final class FoolingForms extends SelectableAbility {
    public static final String ID = "fooling_ability";
    public static final int PLAIN = 0, LOYALTY = 1, SENSES = 2, BODY = 3, SKILLS = 4, HISTORY = 5, TIME = 6;

    private static final int SECOND = 20;
    private static final int[] LASTS = {0, 12 * SECOND, 10 * SECOND, 10 * SECOND, 15 * SECOND, FoolTales.LASTS, FoolTales.LASTS};
    private static final int PACK = 16;
    private static final double PACK_RADIUS = 24;
    private static final String[] NAMES = {"tensuralotm.fooling.plain", "tensuralotm.fooling.loyalty", "tensuralotm.fooling.senses", "tensuralotm.fooling.body", "tensuralotm.fooling.skills",
            "tensuralotm.fooling.history", "tensuralotm.fooling.time"};
    private static final String DAZED = "dazed", INSIDE_OUT = "inside_out", LURED = "lured", BACKFIRE = "backfire", RECOILED = "recoiled";

    private final FoolingAbility plain;

    public FoolingForms(FoolingAbility plain) {
        super(ID, 5);
        this.plain = plain;
        hasOptimalDistance = plain.hasOptimalDistance;
        canBeShared = plain.canBeShared;
    }

    @Override
    public Map<String, Integer> getRequirements() {
        return plain.getRequirements();
    }

    @Override
    protected float getSpiritualityCost() {
        return plain.getSpiritualityCost();
    }

    @Override
    protected String[] getAllAbilityNames() {
        return NAMES;
    }

    @Override
    public String[] getSequenceDependantAbilityNames(int sequence) {
        return BridgeConfig.FOOLING_FORMS.get() ? NAMES : new String[]{NAMES[PLAIN]};
    }

    /** Whoever is no player keeps to the form LOTMCraft gave them. */
    @Override
    protected int npcSubAbilityCount(LivingEntity entity) {
        return 1;
    }

    @Override
    public boolean shouldUseAbility(LivingEntity entity) {
        return plain.shouldUseAbility(entity);
    }

    @Override
    protected void castSelectedAbility(Level level, LivingEntity entity, int form) {
        if (form == PLAIN || !(entity instanceof Player)) plain.onAbilityUse(level, entity);
        else if (entity instanceof ServerPlayer p && (form == HISTORY || form == TIME)) {
            if (!(form == HISTORY ? FoolTales.history(p) : FoolTales.time(p))) FoolFates.nothingDone(p, this);
        } else if (entity instanceof ServerPlayer p) fool(p, form, null);
    }

    // ---- the forms ------------------------------------------------------------------------------------------------------------------
    private record Turned(ServerLevel level, UUID pack, long until) {}

    private record Elsewhere(ServerLevel level, Vec3 spot, long until) {}

    private static final Map<UUID, Turned> TURNED = new HashMap<>();
    private static final Map<UUID, Elsewhere> ELSEWHERE = new HashMap<>();

    /** @return how many were taken in */
    public static int fool(ServerPlayer p, int form, @Nullable LivingEntity given) {
        ServerLevel level = p.serverLevel();
        LivingEntity aimed = given != null ? given : SignaturePowers.target(p, null);
        List<LivingEntity> victims = new ArrayList<>();
        if (form == LOYALTY || form == SENSES) {
            Vec3 middle = aimed == null ? p.position() : aimed.position();
            victims.addAll(UniquenessSkill.foes(p, 48));
            if (aimed != null) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, aimed.getBoundingBox().inflate(PACK_RADIUS), e -> e.getType() == aimed.getType() && !(e instanceof Player)))
                if (!victims.contains(e) && !Allegiance.sameSide(p, e)) victims.add(e);                                 // peaceful ones of the same kind too
            if (aimed != null && !victims.contains(aimed)) victims.add(aimed);
            victims.removeIf(e -> e.position().distanceTo(middle) > PACK_RADIUS);
            victims.sort(Comparator.comparingDouble(e -> e.distanceToSqr(middle)));
            if (victims.size() > PACK) victims = new ArrayList<>(victims.subList(0, PACK));
        } else if (aimed != null) victims.add(aimed);
        victims.removeIf(e -> e == p || !e.isAlive() || PowerLadder.rank(e) > PowerLadder.rank(p) + 1);
        if (form == LOYALTY) victims.removeIf(e -> e instanceof Player);                                                  // nobody else moves a player's hand
        if (victims.isEmpty() || form == LOYALTY && victims.size() < 2) {
            say(p, victims.isEmpty() ? "nobody" : "alone");
            return 0;
        }
        UUID pack = UUID.randomUUID();
        for (LivingEntity v : victims) {
            int ticks = BeyonderData.getPathway(v).equals("visionary") && BeyonderData.getSequence(v) <= 0 ? LASTS[form] * 2 / 5 : LASTS[form];
            switch (form) {
                case LOYALTY -> TURNED.put(v.getUUID(), new Turned(level, pack, SignaturePowers.now() + ticks));
                case SENSES -> daze(p, v, ticks);
                case BODY -> {
                    SignaturePowers.mark("reversed", v, p, ticks, 0);
                    SignaturePowers.mark(INSIDE_OUT, v, p, ticks, 0);
                }
                case SKILLS -> SignaturePowers.mark(BACKFIRE, v, p, ticks, 0);
                default -> {
                }
            }
            PowerLooks.on(v, PowerLooks.Kind.FOOLED, ticks, 1);
        }
        if (form == LOYALTY) turn();
        level.playSound(null, p.blockPosition(), ModSounds.FOOL_MASK.get(), SoundSource.PLAYERS, 1.5f, 1);
        level.playSound(null, victims.getFirst().blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.2f, 0.7f);
        say(p, NAMES[form].substring(NAMES[form].lastIndexOf('.') + 1) + ".done", victims.size() == 1 ? victims.getFirst().getName() : victims.size());
        return victims.size();
    }

    /** The Lord's Foolishness: all of it at once, for everyone given. */
    public static void foolish(ServerPlayer p, List<LivingEntity> victims, ToIntFunction<LivingEntity> ticks) {
        UUID pack = UUID.randomUUID();
        for (LivingEntity v : victims) {
            int lasts = ticks.applyAsInt(v);
            if (!(v instanceof Player)) TURNED.put(v.getUUID(), new Turned(p.serverLevel(), pack, SignaturePowers.now() + lasts));
            daze(p, v, v instanceof Player ? lasts / 2 : lasts);
            SignaturePowers.mark(BACKFIRE, v, p, v instanceof Player ? lasts / 2 : lasts, 0);
        }
        turn();
    }

    /** Each of them thinks that another one of them has struck it. */
    static void odds(ServerPlayer p, List<LivingEntity> them, ToIntFunction<LivingEntity> ticks) {
        UUID pack = UUID.randomUUID();
        for (LivingEntity v : them) TURNED.put(v.getUUID(), new Turned(p.serverLevel(), pack, SignaturePowers.now() + ticks.applyAsInt(v)));
        turn();
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.fooling." + key, args).withColor(SkillFx.color("fool")));
    }

    // ---- friends taken for foes ----------------------------------------------------------------------------------------------------
    /** Were these two told that the other is an enemy? */
    public static boolean atOdds(LivingEntity a, LivingEntity b) {
        if (TURNED.isEmpty() || a == b) return false;
        Turned x = TURNED.get(a.getUUID()), y = TURNED.get(b.getUUID());
        return x != null && y != null && x.pack.equals(y.pack) && x.until >= SignaturePowers.now();
    }

    @Nullable
    private static LivingEntity companion(LivingEntity e) {
        Turned t = TURNED.get(e.getUUID());
        if (t == null) return null;
        LivingEntity best = null;
        for (Map.Entry<UUID, Turned> o : TURNED.entrySet()) {
            if (!o.getValue().pack.equals(t.pack) || o.getKey().equals(e.getUUID())) continue;
            if (t.level.getEntity(o.getKey()) instanceof LivingEntity other && other.isAlive() && (best == null || e.distanceToSqr(other) < e.distanceToSqr(best))) best = other;
        }
        return best;
    }

    private static void turn() {
        TURNED.values().removeIf(t -> t.until < SignaturePowers.now());
        for (Map.Entry<UUID, Turned> one : List.copyOf(TURNED.entrySet())) {
            if (!(one.getValue().level.getEntity(one.getKey()) instanceof Mob m) || !m.isAlive()) continue;
            LivingEntity at = m.getTarget();
            if (at != null && at.isAlive() && atOdds(m, at)) continue;
            LivingEntity other = companion(m);
            if (other != null) MarionetteLink.setTarget(m, other);
        }
    }

    // ---- an empty spot ---------------------------------------------------------------------------------------------------------------
    private static void daze(ServerPlayer p, LivingEntity v, int ticks) {
        SignaturePowers.mark(DAZED, v, p, ticks, 0);
        if (v instanceof ServerPlayer other) {                                                                             // to them, everything wears the Fool's face
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, other.getBoundingBox().inflate(48), e -> !(e instanceof Player)))
                PacketDistributor.sendToPlayer(other, new LesserPowers.Face(e.getId(), p.getUUID(), ticks));
            return;
        }
        double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2), far = 6 + ThreadLocalRandom.current().nextDouble(6);
        ELSEWHERE.put(v.getUUID(), new Elsewhere(p.serverLevel(), p.position().add(Math.cos(angle) * far, 0, Math.sin(angle) * far), SignaturePowers.now() + ticks));
        if (v instanceof Mob m && m.getTarget() != null && fooledAbout(m, m.getTarget())) MarionetteLink.clearTarget(m);
    }

    /** A sound from over there: it goes to look, and has no eyes for anybody else on the way. */
    static void lure(ServerLevel level, Mob m, ServerPlayer p, Vec3 spot, int ticks) {
        SignaturePowers.mark(LURED, m, p, ticks, 0);
        ELSEWHERE.put(m.getUUID(), new Elsewhere(level, spot, SignaturePowers.now() + ticks));
        MarionetteLink.clearTarget(m);
        m.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.25);
    }

    private static boolean lured(LivingEntity e) {
        return ELSEWHERE.containsKey(e.getUUID()) && SignaturePowers.isMarked(LURED, e);
    }

    /** A blow brings it back to its senses. */
    static void wake(LivingEntity e) {
        if (!ELSEWHERE.isEmpty() && lured(e)) ELSEWHERE.remove(e.getUUID());
    }

    /** Does this one see the Fool, or somebody on the Fool's side, where they are not? */
    private static boolean fooledAbout(LivingEntity v, LivingEntity other) {
        UUID fool = SignaturePowers.markedBy(DAZED, v);
        if (fool == null || v == other) return false;
        return other.getUUID().equals(fool) || v.level() instanceof ServerLevel level && level.getPlayerByUUID(fool) instanceof ServerPlayer p && Allegiance.sameSide(p, other);
    }

    private static void wander() {
        ELSEWHERE.values().removeIf(w -> w.until < SignaturePowers.now());
        for (Map.Entry<UUID, Elsewhere> one : ELSEWHERE.entrySet()) {
            Elsewhere w = one.getValue();
            if (!(w.level.getEntity(one.getKey()) instanceof Mob m) || !m.isAlive()) continue;
            if (m.getTarget() != null && m.getTarget().isAlive()) {
                if (!lured(m) && !fooledAbout(m, m.getTarget())) continue;                                                              // it has a real fight
                MarionetteLink.clearTarget(m);
            }
            m.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            m.lookAt(EntityAnchorArgument.Anchor.EYES, w.spot.add(0, 1.6, 0));
            if (m.position().distanceTo(w.spot) > 2.5) m.getNavigation().moveTo(w.spot.x, w.spot.y, w.spot.z, 1.25);
            else {
                m.getNavigation().stop();
                m.swing(InteractionHand.MAIN_HAND, true);
                PowerLooks.mist(w.level, w.spot.add(0, 1, 0), 0.6);
            }
        }
    }

    // ---- what their skills do ----------------------------------------------------------------------------------------------------------
    /** A Tensura skill is pressed by somebody whose skills are fooled. @return whether it turned on them instead of going off */
    public static boolean backfires(LivingEntity e, ManasSkillInstance i, int mode) {
        UUID fool = SignaturePowers.markedBy(BACKFIRE, e);
        if (fool == null || i.getSkill() instanceof LotmAbilitySkill || mode >= i.getModes() || i.onCoolDown(mode) || !i.canActivateSkill(e, mode)) return false;
        if (e.getRandom().nextBoolean()) {
            i.setCoolDown(Math.max(i.getCoolDown(mode), 5), mode);
            i.markDirty();
            recoil(e, fool);
            return true;
        }
        if (i.getSkill() instanceof TensuraSkill s) {                                                                      // it goes off, and is paid for twice
            EnergyHelper.isOutOfMagiculeConsuming(e, s.getMagiculeCost(e, i, mode));
            EnergyHelper.isOutOfAuraConsuming(e, s.getAuraCost(e, i, mode));
        }
        return false;
    }

    /** Tensura's creatures never press a skill. What tells theirs from a blow is how it arrives. */
    static boolean isSkill(DamageSource source, LivingEntity by) {
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        return source.getDirectEntity() != by || t.tensura$getAbilityInstance() != null || t.tensura$getMagicType() != null || t.tensura$getElement() != null;
    }

    private static void recoil(LivingEntity e, UUID fool) {
        if (!(e.level() instanceof ServerLevel level) || SignaturePowers.isMarked(RECOILED, e)) return;                  // a volley is one spell, not ten
        SignaturePowers.mark(RECOILED, e, e, SECOND / 2, 0);
        ServerPlayer p = SignaturePowers.owner(level, fool);
        SignaturePowers.strike(p == null ? e : p, e, SignaturePowers.share(e, 0.08));
        PowerLooks.mist(e);
        level.playSound(null, e.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1, 0.6f);
        say(e, "backfired");
    }

    @SubscribeEvent
    public static void onAbility(AbilityUsedEvent event) {
        LivingEntity e = event.getEntity();
        UUID fool = e == null ? null : SignaturePowers.markedBy(BACKFIRE, e);
        if (fool == null) return;
        BeyonderData.reduceSpirituality(e, BeyonderData.getSpirituality(e) * 0.1f);
        if (e.getRandom().nextBoolean()) recoil(e, fool);
    }

    // ---- events ----------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity(), next = event.getNewAboutToBeSetTarget();
        if (next == null || mob.level().isClientSide()) return;
        if (TURNED.containsKey(mob.getUUID()) && !atOdds(mob, next) && companion(mob) != null || !ELSEWHERE.isEmpty() && lured(mob) || fooledAbout(mob, next)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (!(on.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == on) return;
        UUID fool = by instanceof Player ? null : SignaturePowers.markedBy(BACKFIRE, by);
        if (fool != null && isSkill(event.getSource(), by) && by.getRandom().nextBoolean()) {
            event.setCanceled(true);
            recoil(by, fool);
        } else if (atOdds(by, on)) {
            float least = SignaturePowers.share(on, PowerLadder.rank(on) > PowerLadder.rank(by) + 1 ? 0.01 : 0.06);        // they mean it
            if (event.getAmount() < least) event.setAmount(least);
        } else if (fooledAbout(by, on)) {
            event.setCanceled(true);
            PowerLooks.mist(level, on.getBoundingBox().getCenter(), 0.6);
        } else if (SignaturePowers.markedBy(INSIDE_OUT, by) != null) {                                                      // the hand that should harm heals
            float amount = Math.min(event.getAmount(), on.getMaxHealth() * 0.1f);
            event.setCanceled(true);
            if (on.isAlive()) on.setHealth(Math.min(on.getMaxHealth(), on.getHealth() + amount));
            level.sendParticles(ParticleTypes.HEART, on.getX(), on.getY(0.9), on.getZ(), 3, 0.3, 0.3, 0.3, 0);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = SignaturePowers.now();
        if (now % 10 == 0) {
            if (!TURNED.isEmpty()) turn();
            if (!ELSEWHERE.isEmpty()) wander();
        }
        if (now % SECOND != 0) return;
        for (UUID id : SignaturePowers.allMarked(INSIDE_OUT)) {                                                            // the body mends itself, and so undoes itself
            for (ServerLevel level : event.getServer().getAllLevels()) {
                if (!(level.getEntity(id) instanceof LivingEntity e) || !e.isAlive()) continue;
                UUID fool = SignaturePowers.markedBy(INSIDE_OUT, e);
                ServerPlayer p = fool == null ? null : SignaturePowers.owner(level, fool);
                if (p != null) SignaturePowers.strike(p, e, SignaturePowers.share(e, 0.02));
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TURNED.clear();
        ELSEWHERE.clear();
    }
}
