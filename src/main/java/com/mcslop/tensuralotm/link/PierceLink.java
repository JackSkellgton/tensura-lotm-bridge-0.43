package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.ability.magic.Element;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.data.TensuraEntityTags;
import io.github.manasmods.tensura.race.RaceUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The stronger a Beyonder, the less Tensura's defences matter. A hit from a Beyonder on a non-Beyonder:
 *  - carries Tensura's own bypass flags (resistance, barrier, dodge) so Tensura's skills give way;
 *  - is never reduced below "pierce x the original damage" by armour, resistances, damage caps or halving;
 *  - at angel level (pierce >= 70%) goes through even when a Tensura skill would cancel it outright
 *    (immunities, nullification, Hinata's dimensional fault field);
 *  - cuts the target's healing for a few seconds, so regeneration can't out-heal it.
 * LOTM's spatial damage (Black Hole etc.) counts as Tensura space-element damage, which Tensura itself lets
 * through dimensional barriers.
 */
public final class PierceLink {
    /** Pierce fraction by the attacker's Sequence (index 0 = Sequence 0). */
    private static final float[] PIERCE_BY_SEQUENCE = {1.0f, 0.85f, 0.7f, 0.5f, 0.35f, 0.2f, 0.1f, 0f, 0f, 0f};
    /** How much pierce is lost per Sequence the target (by its EP) is above the attacker. */
    private static final float PENALTY_PER_SEQUENCE = 0.15f;
    public static final float DODGE_BYPASS = 0.35f;
    public static final float ANGEL = 0.7f;
    private static final ResourceLocation SPACE_DESTRUCTION = ResourceLocation.fromNamespaceAndPath("lotmcraft", "space_destruction");

    private record Wound(long until, float pierce) {}
    private static final Map<UUID, Wound> WOUNDED = new ConcurrentHashMap<>();

    /** Fraction of Tensura's defences this hit ignores, 0..1. */
    public static float pierce(DamageSource source, LivingEntity target) {
        if (!BridgeConfig.PIERCE_TENSURA_DEFENSES.get() || target.level().isClientSide()) return 0f;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == target) return 0f;
        if (!BeyonderData.isBeyonder(attacker) || BeyonderData.isBeyonder(target)) return 0f; // Beyonder vs Beyonder: LOTM's rules
        int seq = BeyonderData.getSequence(attacker);
        if (seq < 0 || seq >= PIERCE_BY_SEQUENCE.length) return 0f;
        float p = PIERCE_BY_SEQUENCE[seq];
        int targetSeq = TensuraTargets.equivalentSequence(target);
        if (targetSeq < seq) p -= PENALTY_PER_SEQUENCE * (seq - targetSeq);
        return Mth.clamp(p * BridgeConfig.PIERCE_STRENGTH.get().floatValue(), 0f, 1f);
    }

    /** Tensura's daemons, and whoever is undead by its own reckoning (a race, not only a kind of creature). */
    public static boolean isTensuraEvil(LivingEntity e) {
        return e != null && BridgeConfig.SHARED_NATURE.get() && (e.getType().is(TensuraEntityTags.DAEMONS) || RaceUtils.isUndead(e));
    }

    /** Tells Tensura, in its own words, what LOTMCraft's purification and its attacks on the mind are, so that holiness and spiritual resistance answer them. */
    public static void nature(DamageSource source) {
        if (!BridgeConfig.SHARED_NATURE.get()) return;
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        if (t.tensura$getElement() == null && (source.is(ModDamageTypes.PURIFICATION) || source.is(ModDamageTypes.FAITH))) t.tensura$setElement(Element.HOLY);
        if (source.is(ModDamageTypes.MIND) && !source.is(ModDamageTypes.LOOSING_CONTROL) && !source.is(ModDamageTypes.FAITH)) t.tensura$setSpiritual();
    }

    /** LOTMCraft's plain blows: fists, shockwaves and the threads that cut. */
    public static boolean isBeyonderBlow(DamageSource source) {
        return BridgeConfig.SHARED_NATURE.get() && (source.is(ModDamageTypes.PHYSICAL_BASED) || source.is(ModDamageTypes.IMPACT) || source.is(ModDamageTypes.THREAD));
    }

    /** Tensura triples what is holy against the undead. Our own artifacts were measured without that. */
    public static float holyShare(LivingEntity target, float amount) {
        return BridgeConfig.SHARED_NATURE.get() && RaceUtils.isUndead(target) ? amount / 3 : amount;
    }

    /** Runs at the very start of LivingEntity.hurt, before Tensura looks at the damage source. */
    public static void prepare(LivingEntity target, DamageSource source) {
        float p = pierce(source, target);
        if (p <= 0f) return;
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        if (t.tensura$getElement() == null && source.typeHolder().unwrapKey().map(k -> k.location().equals(SPACE_DESTRUCTION)).orElse(false)) {
            t.tensura$setElement(Element.SPACE);
        }
        if (p >= DODGE_BYPASS) {
            t.tensura$setDodgeBypass();
            raiseResistanceBypass(t, 1f);
            raiseBarrierBypass(t, 1f);
        }
        if (p >= 0.5f) raiseBarrierBypass(t, 1.5f);
        if (p >= ANGEL) {
            raiseResistanceBypass(t, 2f);
            raiseBarrierBypass(t, 2f);
        }
        if (p >= 0.85f) raiseBarrierBypass(t, 2.5f);
        if (p >= 1f) raiseBarrierBypass(t, 3f);
    }

    private static void raiseResistanceBypass(TensuraDamageSource t, float level) {
        if (t.tensura$getResistanceBypassLevel() < level) t.tensura$setResistanceBypassLevel(level);
    }

    private static void raiseBarrierBypass(TensuraDamageSource t, float level) {
        if (t.tensura$getBarrierBypassLevel() < level) t.tensura$setBarrierBypassLevel(level);
    }

    /** Angel-level hits go through even if a Tensura immunity cancelled them. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        float p = pierce(event.getSource(), target);
        if (p <= 0f) return;
        if (event.isCanceled() && p >= ANGEL) {
            event.setCanceled(false);
            float original = event.getContainer().getOriginalDamage();
            if (event.getAmount() < original * p) event.setAmount(original * p);
        }
        if (!event.isCanceled()) {
            int ticks = BridgeConfig.HEAL_BLOCK_TICKS.get();
            if (ticks > 0) WOUNDED.put(target.getUUID(), new Wound(target.level().getGameTime() + ticks, p));
        }
    }

    /** After armour, resistances and every Tensura reduction: at least pierce x the original damage lands. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        float p = pierce(event.getSource(), event.getEntity());
        if (p <= 0f) return;
        float floor = event.getContainer().getOriginalDamage() * p;
        if (event.getNewDamage() < floor) event.setNewDamage(floor);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        Wound w = WOUNDED.get(entity.getUUID());
        if (w == null) return;
        if (entity.level().getGameTime() > w.until() || !entity.isAlive()) {
            WOUNDED.remove(entity.getUUID());
            return;
        }
        float healed = event.getAmount() * (1f - w.pierce());
        if (healed <= 0f) event.setCanceled(true);
        else event.setAmount(healed);
    }

    private PierceLink() {}
}
