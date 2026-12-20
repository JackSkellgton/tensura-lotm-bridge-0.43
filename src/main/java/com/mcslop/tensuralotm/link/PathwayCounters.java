package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.error.handler.LoopholeHandler;
import de.jakob.lotm.beyonders.abilities.error.handler.TheftHandler;
import de.jakob.lotm.events.custom.AbilitySealedEvent;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.ability.magic.Element;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How the Door, Error and Fool pathways get past Tensura's defences, in Tensura's own terms.
 *
 * Door - space authority. A Door Beyonder's attacks are spatial: Tensura space-element damage, which Tensura itself
 *   treats as severance (passes Hinata's and Spatial Domination's fault fields, caps max HP and healing). From Seq 5
 *   they open a door through barriers and can't be dodged, from Seq 4 through resistances, and at authority level
 *   (Seq 2 and lower) through nullifications and immunities.
 * Error - theft. From Seq 6 an Error Beyonder's hits steal the target's defences one at a time (fault field, barrier,
 *   nullification, resistance, regeneration): sealed on the target and lent to the thief. A found loophole makes the
 *   thief's hits ignore every defence.
 * Fool - fooling. While a Tensura being is fooled, its defences are fooled too and stop working. A Fool Beyonder's own
 *   hits fool barriers (Seq 4), dodges (Seq 3), resistances (Seq 2) and nullifications (Seq 1) into not being there.
 */
public final class PathwayCounters {
    private static final ResourceLocation SPACE_DESTRUCTION = ResourceLocation.fromNamespaceAndPath("lotmcraft", "space_destruction");
    private static final Set<String> BOSSES = Set.of("hinata_sakaguchi", "gazel_dwargo", "mai_furuki", "akash");
    private static final int ERROR_COLOR = 0x6d32a8;

    /** What a hit gets through. barrier/resist are Tensura bypass levels; floor is the share of the hit that always lands. */
    public record Counter(boolean space, float barrier, float resist, boolean dodge, boolean faultField, float floor, boolean uncancel) {
        static final Counter NONE = new Counter(false, 0, 0, false, false, 0, false);
        static final Counter SPACE = new Counter(true, 0, 0, false, true, 0, false);

        Counter with(Counter o) {
            return new Counter(space || o.space, Math.max(barrier, o.barrier), Math.max(resist, o.resist), dodge || o.dodge,
                    faultField || o.faultField, Math.max(floor, o.floor), uncancel || o.uncancel);
        }

        boolean any() {
            return space || barrier > 0 || resist > 0 || dodge || faultField || floor > 0 || uncancel;
        }
    }

    /** Next game time an Error Beyonder may steal from a target again: target -> time. */
    private static final Map<UUID, Long> THEFT_READY = new ConcurrentHashMap<>();

    // ---- What a hit gets through -----------------------------------------------------------------

    public static Counter counter(DamageSource source, LivingEntity target) {
        if (target == null || target.level().isClientSide()) return Counter.NONE;
        Counter c = Counter.NONE;
        boolean fooled = BridgeConfig.FOOL_COUNTERS.get() && isFooled(target);
        if (fooled) {
            // A fooled being's defences don't believe the attack is there.
            c = c.with(new Counter(false, 2f, 1f, true, true, 0f, false));
        }
        if (isSpaceDestruction(source) && BridgeConfig.DOOR_COUNTERS.get()) c = c.with(Counter.SPACE);
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == target || !BeyonderData.isBeyonder(attacker)) return c;

        String pathway = BeyonderData.getPathway(attacker);
        int seq = BeyonderData.getSequence(attacker);
        if (seq < 0 || seq > 9) return c;
        boolean beyonderTarget = BeyonderData.isBeyonder(target);

        if ("door".equals(pathway) && BridgeConfig.DOOR_COUNTERS.get()) {
            c = c.with(door(seq, beyonderTarget));
        } else if ("error".equals(pathway) && BridgeConfig.ERROR_COUNTERS.get()) {
            if (LoopholeHandler.isLoopholeFound(target, attacker)) c = c.with(everything(beyonderTarget, 1f));
        } else if ("fool".equals(pathway) && BridgeConfig.FOOL_COUNTERS.get()) {
            c = c.with(fooled && seq <= 4 ? everything(beyonderTarget, 0.75f) : fool(seq, beyonderTarget));
        } else if (BridgeConfig.OTHER_PATHWAY_COUNTERS.get()) {
            Profile profile = PROFILES.get(pathway);
            if (profile != null) c = c.with(profile.at(seq, beyonderTarget));
        }
        return c;
    }

    /**
     * The other pathways, each in its own way. Every number is the highest Sequence (weakest) that gets it:
     * barrier bypass 1/2/3, resistance bypass 1/2, ignoring dodges, ignoring fault fields, and authority (part of the hit
     * always lands on non-Beyonders, and it can't be cancelled). -1 = never.
     */
    record Profile(int barrier1, int barrier2, int barrier3, int resist1, int resist2, int dodge, int faultField, int authority) {
        Counter at(int seq, boolean beyonderTarget) {
            float barrier = seq <= barrier3 ? 3f : seq <= barrier2 ? 2f : seq <= barrier1 ? 1f : 0f;
            float resist = seq <= resist2 ? 2f : seq <= resist1 ? 1f : 0f;
            boolean auth = seq <= authority && !beyonderTarget;
            float floor = !auth ? 0f : seq == 0 ? 1f : 0.5f;
            return new Counter(false, barrier, resist, seq <= dodge, seq <= faultField, floor, auth);
        }
    }

    static final Map<String, Profile> PROFILES = Map.ofEntries(
            // Manipulators read the mind before it moves; Discerners see through everything
            Map.entry("visionary", new Profile(4, 2, 1, 3, 1, 5, 2, 1)),
            // Holy light burns through barriers from the Unshadowed on
            Map.entry("sun", new Profile(5, 3, 1, 4, 2, 3, 2, 1)),
            // Calamities: lightning too fast to dodge, storms that break barriers
            Map.entry("tyrant", new Profile(4, 3, 2, 3, 2, 4, 2, 1)),
            // Knowledge of weaknesses: resistances first; the Prophet foresees dodges
            Map.entry("white_tower", new Profile(4, 2, 1, 5, 3, 4, 3, 1)),
            // Corruption and shadow
            Map.entry("hanged_man", new Profile(5, 3, 1, 4, 2, 3, 2, 1)),
            // Nightmares and concealment: you never see it coming
            Map.entry("darkness", new Profile(4, 2, 1, 3, 1, 5, 2, 1)),
            // Death's authority comes early
            Map.entry("death", new Profile(5, 3, 1, 4, 2, 4, 2, 2)),
            // Dawn Paladins, Guardians and Silver Knights smash barriers
            Map.entry("twilight_giant", new Profile(6, 4, 2, 5, 3, 3, 2, 1)),
            // Curses and plagues seep through resistances
            Map.entry("demoness", new Profile(4, 2, 1, 5, 3, 4, 2, 1)),
            // The Reaper finds the weak point, the Iron-blooded Knight breaks through
            Map.entry("red_priest", new Profile(4, 3, 1, 5, 3, 5, 2, 1)),
            // Mysticism dismantles magic barriers
            Map.entry("hermit", new Profile(6, 4, 2, 4, 2, 3, 3, 1)),
            Map.entry("paragon", new Profile(5, 3, 2, 4, 2, 3, 2, 1)),
            // Luck: lucky hits from the Lucky One, misfortune for the defender
            Map.entry("wheel_of_fortune", new Profile(5, 3, 1, 4, 2, 7, 3, 1)),
            Map.entry("mother", new Profile(4, 2, 1, 5, 3, 3, 2, 1)),
            Map.entry("moon", new Profile(4, 2, 1, 5, 3, 4, 2, 1)),
            // The Devil's corruption
            Map.entry("abyss", new Profile(5, 3, 1, 6, 4, 4, 2, 1)),
            Map.entry("chained", new Profile(5, 3, 1, 4, 2, 4, 2, 1)),
            // Disorder: loopholes in the rules of defences; the Duke of Entropy's authority
            Map.entry("black_emperor", new Profile(5, 3, 2, 5, 3, 4, 2, 2)),
            // Prohibitions: a Judge forbids dodging, an Imperative Mage forbids the fault field
            Map.entry("justiciar", new Profile(4, 2, 1, 5, 3, 6, 4, 2)));

    private static Counter door(int seq, boolean beyonderTarget) {
        boolean space = seq <= 5;
        float barrier = seq <= 1 ? 3f : seq <= 3 ? 2f : seq <= 5 ? 1f : 0f;
        float resist = seq <= 2 ? 2f : seq <= 4 ? 1f : 0f;
        boolean authority = seq <= 2 && !beyonderTarget;
        float floor = !authority ? 0f : seq == 0 ? 1f : 0.6f;
        return new Counter(space, barrier, resist, seq <= 5, space, floor, authority);
    }

    private static Counter fool(int seq, boolean beyonderTarget) {
        float barrier = seq <= 1 ? 3f : seq <= 2 ? 2f : seq <= 4 ? 1f : 0f;
        float resist = seq <= 1 ? 2f : seq <= 2 ? 1f : 0f;
        boolean grafting = seq <= 1 && !beyonderTarget;
        float floor = !grafting ? 0f : seq == 0 ? 1f : 0.5f;
        return new Counter(false, barrier, resist, seq <= 3, seq <= 1, floor, grafting);
    }

    /** Every defence ignored; against a Beyonder only Tensura's flags change (LOTM's own rules decide the rest). */
    private static Counter everything(boolean beyonderTarget, float floor) {
        return beyonderTarget ? new Counter(false, 3f, 2f, true, true, 0f, false) : new Counter(false, 3f, 2f, true, true, floor, true);
    }

    private static boolean isSpaceDestruction(DamageSource source) {
        return source.typeHolder().unwrapKey().map(k -> k.location().equals(SPACE_DESTRUCTION)).orElse(false);
    }

    /** A Door Beyonder (Seq 5 and lower) striking with space: Tensura's spatial resistances can't hold it. */
    public static boolean isDoorSpace(DamageSource source, LivingEntity target) {
        if (!BridgeConfig.DOOR_COUNTERS.get() || target == null || target.level().isClientSide()) return false;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == target || !BeyonderData.isBeyonder(attacker)) return false;
        if (!"door".equals(BeyonderData.getPathway(attacker))) return false;
        int seq = BeyonderData.getSequence(attacker);
        return seq >= 0 && seq <= 5;
    }

    public static boolean isFooled(LivingEntity entity) {
        return entity.hasData(ModAttachments.FOOLING_COMPONENT) && entity.getData(ModAttachments.FOOLING_COMPONENT).isFooled();
    }

    /** Used by the boss mixins: Hinata, Gazel, Mai and Akash check their dodge before any event fires. */
    public static boolean ignoresDodge(DamageSource source, LivingEntity target) {
        return DefenceSeal.isSealed(target, DefenceSeal.DODGE) || counter(source, target).dodge();
    }

    /** Used by the Hinata mixin: her phase-1 dimensional fault field. */
    public static boolean ignoresFaultField(DamageSource source, LivingEntity target) {
        return DefenceSeal.isSealed(target, DefenceSeal.FAULT_FIELD) || counter(source, target).faultField();
    }

    // ---- Applying it ------------------------------------------------------------------------------

    /** Runs at the start of hurt, before Tensura reads the damage source. Safe to call more than once per hit. */
    public static void prepare(LivingEntity target, DamageSource source) {
        if (target.level().isClientSide()) return;
        if (BridgeConfig.ERROR_COUNTERS.get()) tryErrorTheft(target, source);
        Counter c = counter(source, target);
        if (!c.any()) return;
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        if (c.space() && t.tensura$getElement() == null) t.tensura$setElement(Element.SPACE);
        if (c.barrier() > t.tensura$getBarrierBypassLevel()) t.tensura$setBarrierBypassLevel(c.barrier());
        if (c.resist() > t.tensura$getResistanceBypassLevel()) t.tensura$setResistanceBypassLevel(c.resist());
        if (c.dodge()) t.tensura$setDodgeBypass();
    }

    /** Tensura immunities that cancel the hit outright give way to authority-level counters. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!event.isCanceled()) return;
        LivingEntity target = event.getEntity();
        if (BeyonderData.isBeyonder(target)) return; // LOTM's own cancels (grafting, conceptualization...) stand
        Counter c = counter(event.getSource(), target);
        if (!c.uncancel()) return;
        event.setCanceled(false);
        float original = event.getContainer().getOriginalDamage();
        if (event.getAmount() < original * c.floor()) event.setAmount(original * c.floor());
    }

    /** After every Tensura reduction (halving, spiritual-body multipliers, damage caps): the floor share still lands. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        Counter c = counter(event.getSource(), event.getEntity());
        if (c.floor() <= 0f) return;
        float floor = event.getContainer().getOriginalDamage() * c.floor();
        if (event.getNewDamage() < floor) event.setNewDamage(floor);
    }

    /** Sealed regeneration can't heal through Tensura's Instant Regeneration. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !entity.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.INSTANT_REGENERATION))) return;
        for (ManasSkillInstance inst : DefenceSeal.defensiveSkills(entity)) {
            if (inst.getSkillId() != null && inst.getSkillId().getPath().endsWith("regeneration") && DefenceSeal.isSealed(entity, inst)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /** A fooled being's defences stay fooled while the fooling lasts. */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        if ((entity.tickCount & 7) != 0 || !BridgeConfig.FOOL_COUNTERS.get() || !isFooled(entity)) return;
        DefenceSeal.sealAll(entity, 10);
    }

    /** LOTM seals that cover all abilities (Door Sealing, Sealing Authority, Spatial Cage, Puppeteering...) cover defences too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSealed(AbilitySealedEvent event) {
        if (event.isCanceled() || !BridgeConfig.SEALS_COVER_DEFENCES.get()) return;
        LivingEntity target = event.getTargetEntity();
        if (target == null || target.level().isClientSide() || event.getDuration() <= 0) return;
        String cause = event.getCause() == null ? "" : event.getCause();
        if (SealLink.RESURRECTION.equals(cause)) return;
        if (event.isSealingAllAbilities() || cause.startsWith("authority_theft_")) {
            DefenceSeal.sealAll(target, event.getDuration());
        }
    }

    // ---- Error: stealing defences -----------------------------------------------------------------

    private static void tryErrorTheft(LivingEntity target, DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity thief) || thief == target || !BeyonderData.isBeyonder(thief)) return;
        if (!"error".equals(BeyonderData.getPathway(thief))) return;
        int seq = BeyonderData.getSequence(thief);
        if (seq < 0 || seq > 6) return;
        long now = target.level().getGameTime();
        Long ready = THEFT_READY.get(target.getUUID());
        if (ready != null && now < ready) return;
        THEFT_READY.put(target.getUUID(), now + 20L + 10L * seq); // Seq 6: every 4 s ... Seq 0: every second

        int targetSeq = TensuraTargets.equivalentSequence(target);
        boolean loophole = LoopholeHandler.isLoopholeFound(target, thief);
        if (!loophole && AbilityUtil.isTargetSignificantlyStronger(seq, targetSeq)) return;
        double chance = Math.min(0.95, 0.3 + 0.1 * (6 - seq) + 0.1 * Math.max(0, targetSeq - seq));
        if (!loophole && target.getRandom().nextDouble() > chance) return;
        stealDefence(thief, target, seq, targetSeq);
    }

    /** Steals the target's most important defence that still works. Returns true if something was taken. */
    public static boolean stealDefence(LivingEntity thief, LivingEntity target, int seq, int targetSeq) {
        int ticks = Math.max(100, TheftHandler.getAbilityTheftDisableTicks(seq, targetSeq));

        // Boss fault fields and dodges are not skills, but they are the first thing worth stealing.
        if (isTensuraBoss(target) && !DefenceSeal.isSealed(target, DefenceSeal.FAULT_FIELD)) {
            DefenceSeal.seal(target, DefenceSeal.FAULT_FIELD, ticks);
            DefenceSeal.seal(target, DefenceSeal.DODGE, ticks);
            announce(thief, target, Component.translatable("tensuralotm.counter.fault_field"));
            return true;
        }

        DefenceSeal.Stolen barrier = DefenceSeal.breakBarriers(target);
        if (!barrier.isEmpty()) {
            DefenceSeal.lendBarrier(thief, barrier, ticks);
            announce(thief, target, Component.translatable("tensuralotm.counter.barrier"));
            return true;
        }

        for (ManasSkillInstance inst : DefenceSeal.defensiveSkills(target)) {
            if (DefenceSeal.isSealed(target, inst)) continue;
            DefenceSeal.seal(target, inst.getSkillId(), ticks);
            lendSkill(thief, inst, ticks);
            announce(thief, target, inst.getSkill().getName());
            return true;
        }
        return false;
    }

    public static boolean isTensuraBoss(LivingEntity target) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        return key.getNamespace().equals("tensura") && BOSSES.contains(key.getPath());
    }

    /** The thief borrows the stolen defence as a temporary skill, toggled on, for as long as the seal on the target lasts. */
    private static void lendSkill(LivingEntity thief, ManasSkillInstance stolen, int ticks) {
        var skills = SkillAPI.getSkillsFrom(thief);
        if (skills == null || skills.getSkill(stolen.getSkill()).isPresent()) return;
        ManasSkillInstance copy = stolen.getSkill().createDefaultInstance();
        copy.setMastery(Math.max(0.0, stolen.getMastery()));
        copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        copy.getOrCreateTag().putBoolean(StolenSkills.TAG, true);
        if (SkillHelper.learnSkill(thief, copy, Math.max(1, ticks / 20), null)) {
            skills.getSkill(stolen.getSkill()).ifPresent(learned -> {
                learned.setToggled(true);
                learned.markDirty();
            });
        }
    }

    private static void announce(LivingEntity thief, LivingEntity target, Component what) {
        if (thief.level() instanceof ServerLevel level) {
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.6f);
        }
        AbilityUtil.sendActionBar(thief, Component.translatable("tensuralotm.counter.stolen", what, target.getName()).withColor(ERROR_COLOR));
        if (target instanceof Player) {
            AbilityUtil.sendActionBar(target, Component.translatable("tensuralotm.counter.lost", what).withColor(ERROR_COLOR));
        }
    }

    private PathwayCounters() {}
}
