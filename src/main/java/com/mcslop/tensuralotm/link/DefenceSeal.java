package com.mcslop.tensuralotm.link;

import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.resist.ResistSkill;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Switches off a Tensura being's defences for a while: its defensive skills (resistances, nullifications, regeneration,
 * barriers, fault fields, death-stops), plus boss defences that are not skills (Hinata's fault field, boss dodges).
 * Sealed skills fail Tensura's own canInteractSkill check (TensuraSkillSealMixin), so every damage, healing and death
 * hook of those skills stays silent. Used by Door seals, Error theft and Fool fooling.
 */
public final class DefenceSeal {
    /** Pseudo-ids for boss defences that are not skills. */
    public static final ResourceLocation FAULT_FIELD = ResourceLocation.fromNamespaceAndPath("tensuralotm", "fault_field");
    public static final ResourceLocation DODGE = ResourceLocation.fromNamespaceAndPath("tensuralotm", "dodge");

    /** Defensive skills that are not resistances (those are found by class). */
    private static final Set<String> DEFENSIVE = Set.of(
            "self_regeneration", "ultraspeed_regeneration", "infinite_regeneration",
            "multilayer_barrier", "spatial_domination", "reflector", "infinity_prison", "titanification",
            "unyielding", "tuner", "body_double", "falsifier");
    private static final ResourceLocation STOLEN_BARRIER = ResourceLocation.fromNamespaceAndPath("tensuralotm", "stolen_barrier");

    /** Entity -> sealed defence -> game time the seal ends. */
    private static final Map<UUID, Map<ResourceLocation, Long>> SEALED = new ConcurrentHashMap<>();
    /** Thief -> game time a borrowed barrier fades. */
    private static final Map<UUID, Long> BORROWED_BARRIER = new ConcurrentHashMap<>();

    public static boolean isDefensive(ManasSkillInstance inst) {
        if (inst.getSkill() instanceof ResistSkill) return true;
        ResourceLocation id = inst.getSkillId();
        return id != null && id.getNamespace().equals("tensura") && DEFENSIVE.contains(id.getPath());
    }

    /** Theft order: fault fields and barriers first, regeneration last. */
    public static int priority(ManasSkillInstance inst) {
        String path = inst.getSkillId() == null ? "" : inst.getSkillId().getPath();
        if (path.equals("spatial_domination") || path.equals("infinity_prison")) return 0;
        if (path.equals("multilayer_barrier") || path.equals("reflector")) return 1;
        if (path.endsWith("nullification")) return 2;
        if (inst.getSkill() instanceof ResistSkill) return 3;
        if (path.endsWith("regeneration")) return 4;
        return 5;
    }

    public static List<ManasSkillInstance> defensiveSkills(LivingEntity target) {
        List<ManasSkillInstance> out = new ArrayList<>();
        var storage = SkillAPI.getSkillsFrom(target);
        if (storage == null) return out;
        for (ManasSkillInstance inst : storage.getLearnedSkills()) {
            if (isDefensive(inst)) out.add(inst);
        }
        out.sort(Comparator.comparingInt(DefenceSeal::priority));
        return out;
    }

    public static void seal(LivingEntity target, ResourceLocation defence, int ticks) {
        if (ticks <= 0 || defence == null) return;
        long until = target.level().getGameTime() + ticks;
        SEALED.computeIfAbsent(target.getUUID(), k -> new ConcurrentHashMap<>()).merge(defence, until, Math::max);
        if (defence.getPath().endsWith("regeneration")) clearRegeneration(target);
    }

    /** Seals every defensive skill and boss defence the target has. */
    public static void sealAll(LivingEntity target, int ticks) {
        for (ManasSkillInstance inst : defensiveSkills(target)) seal(target, inst.getSkillId(), ticks);
        seal(target, FAULT_FIELD, ticks);
        seal(target, DODGE, ticks);
    }

    public static boolean isSealed(LivingEntity entity, ResourceLocation defence) {
        if (entity == null || defence == null || entity.level().isClientSide()) return false;
        Map<ResourceLocation, Long> map = SEALED.get(entity.getUUID());
        if (map == null) return false;
        Long until = map.get(defence);
        return until != null && until > entity.level().getGameTime();
    }

    public static boolean isSealed(LivingEntity entity, ManasSkillInstance inst) {
        return isSealed(entity, inst.getSkillId());
    }

    // ---- Barriers --------------------------------------------------------------------------------

    public static boolean hasBarrier(LivingEntity target) {
        AttributeInstance barrier = target.getAttribute(TensuraAttributes.MULTILAYER_BARRIER);
        return (barrier != null && barrier.getValue() > 0)
                || target.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.MAGIC_BARRIER))
                || target.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.PHYSICAL_BARRIER));
    }

    /** Breaks the target's barriers (Multilayer Barrier pool, Magic and Physical Barrier effects). Returns what was taken. */
    public static Stolen breakBarriers(LivingEntity target) {
        double pool = 0;
        AttributeInstance barrier = target.getAttribute(TensuraAttributes.MULTILAYER_BARRIER);
        if (barrier != null && barrier.getValue() > 0) {
            pool = barrier.getValue();
            barrier.removeModifiers();
        }
        List<MobEffectInstance> effects = new ArrayList<>();
        for (Holder<MobEffect> effect : List.of(TensuraMobEffects.getReference(TensuraMobEffects.MAGIC_BARRIER),
                TensuraMobEffects.getReference(TensuraMobEffects.PHYSICAL_BARRIER))) {
            MobEffectInstance active = target.getEffect(effect);
            if (active != null) {
                effects.add(new MobEffectInstance(active));
                target.removeEffect(effect);
            }
        }
        return new Stolen(pool, effects);
    }

    public record Stolen(double barrierPool, List<MobEffectInstance> barrierEffects) {
        public boolean isEmpty() {
            return barrierPool <= 0 && barrierEffects.isEmpty();
        }
    }

    /** The thief wears what it stole for a while: the barrier pool as a modifier, the barrier effects as they were. */
    public static void lendBarrier(LivingEntity thief, Stolen stolen, int ticks) {
        if (stolen.barrierPool() > 0) {
            AttributeInstance barrier = thief.getAttribute(TensuraAttributes.MULTILAYER_BARRIER);
            if (barrier != null) {
                barrier.removeModifier(STOLEN_BARRIER);
                barrier.addTransientModifier(new AttributeModifier(STOLEN_BARRIER, stolen.barrierPool(), AttributeModifier.Operation.ADD_VALUE));
                BORROWED_BARRIER.put(thief.getUUID(), thief.level().getGameTime() + ticks);
            }
        }
        for (MobEffectInstance effect : stolen.barrierEffects()) {
            thief.addEffect(new MobEffectInstance(effect.getEffect(), Math.min(effect.getDuration(), ticks),
                    effect.getAmplifier(), effect.isAmbient(), effect.isVisible(), effect.showIcon()));
        }
    }

    // ---- Upkeep ----------------------------------------------------------------------------------

    private static void clearRegeneration(LivingEntity target) {
        target.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.INSTANT_REGENERATION));
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
        UUID id = entity.getUUID();
        long now = entity.level().getGameTime();

        Long fade = BORROWED_BARRIER.get(id);
        if (fade != null && now >= fade) {
            BORROWED_BARRIER.remove(id);
            AttributeInstance barrier = entity.getAttribute(TensuraAttributes.MULTILAYER_BARRIER);
            if (barrier != null) barrier.removeModifier(STOLEN_BARRIER);
        }

        Map<ResourceLocation, Long> map = SEALED.get(id);
        if (map == null) return;
        map.values().removeIf(until -> until <= now);
        if (map.isEmpty() || !entity.isAlive()) {
            SEALED.remove(id);
            return;
        }
        // Toggled regeneration skills re-apply Instant Regeneration every tick; keep it off while sealed.
        for (ResourceLocation sealed : map.keySet()) {
            if (sealed.getPath().endsWith("regeneration")) {
                clearRegeneration(entity);
                break;
            }
        }
    }

    private DefenceSeal() {}
}
