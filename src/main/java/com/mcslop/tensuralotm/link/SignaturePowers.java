package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.attachments.AbilityCooldownComponent;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.Alignment;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What the greatest abilities of LOTMCraft do beside what LOTMCraft has them do, so that a god's ability is felt by an
 * Ultimate Skill's owner: rules are broken rather than numbers raised. Each is tied to the cast of its ability by a player
 * who is at least a demigod, and has a rest of its own. A share of somebody's health is halved against a player.
 */
public final class SignaturePowers {
    private SignaturePowers() {}

    private static final int SECOND = 20, MINUTE = 1200;
    /** Own rests, in ticks; all others {@link #REST}. */
    private static final Map<String, Integer> RESTS = Map.of("miracle_creation_ability", 20 * MINUTE, "cycle_of_fate_ability", MINUTE, "world_judgment_ability", 40 * SECOND,
            "nation_of_the_dead_ability", 90 * SECOND, "story_writing_ability", 5 * MINUTE, "life_authority_ability", 30 * SECOND, "divine_manufacturing_ability", 5 * MINUTE,
            "sealing_authority_ability", 30 * SECOND, "apocalypse_ability", 30 * SECOND);
    private static final int REST = 10 * SECOND;
    private static final String RISEN = "tensuralotm_risen", COPY = "tensuralotm_copy", CYCLE = "tensuralotm_cycle";

    /** Something laid on a being by {@code owner}. */
    private record Mark(UUID owner, long until, float value) {}

    /** A place where {@code owner}'s rule holds. */
    private record Zone(String kind, ServerLevel level, Vec3 center, double radius, UUID owner, long until) {}

    private record Later(long at, Runnable act) {}

    private record Moment(ServerLevel level, Vec3 at, float health, float spirituality) {}

    private static final Map<String, Map<UUID, Mark>> MARKS = new HashMap<>();
    private static final List<Zone> ZONES = new ArrayList<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static final Map<String, Long> READY = new HashMap<>();
    private static final Map<UUID, Deque<Long>> USES = new HashMap<>();
    private static final Map<UUID, Deque<Moment>> PAST = new HashMap<>();
    private static final Map<UUID, UUID> RISEN_OF = new HashMap<>();
    private static final Set<UUID> WRITING = new HashSet<>();

    private record Form(String id, int mode) {}

    /** The form of the ability each player cast last. Cast from a slot, LOTMCraft has forgotten it by the time it says that the ability was used. */
    private static final Map<UUID, Form> FORM = new HashMap<>();

    static int form(ServerPlayer p, Ability a) {
        Form f = FORM.get(p.getUUID());
        return f != null && f.id.equals(a.getId()) ? f.mode : a instanceof SelectableAbility s ? s.getCastSubAbilityIndex(p) : 0;
    }
    private static long now;

    // ---- marks, zones, true hits ------------------------------------------------------------------------------------------------
    public static void mark(String kind, LivingEntity on, LivingEntity owner, int ticks, float value) {
        MARKS.computeIfAbsent(kind, k -> new HashMap<>()).put(on.getUUID(), new Mark(owner.getUUID(), now + ticks, value));
    }

    @Nullable
    private static Mark marked(String kind, LivingEntity e) {
        Map<UUID, Mark> m = MARKS.get(kind);
        Mark mark = m == null ? null : m.get(e.getUUID());
        return mark == null || mark.until < now ? null : mark;
    }

    /** Ticks since the server started: the clock of all these powers. */
    public static long now() {
        return now;
    }

    /** For whom this one rose from the dead, or null. */
    @Nullable
    static UUID risenFor(LivingEntity e) {
        return RISEN_OF.isEmpty() ? null : RISEN_OF.get(e.getUUID());
    }

    static int risenOf(LivingEntity master) {
        return (int) RISEN_OF.values().stream().filter(master.getUUID()::equals).count();
    }

    /** Who laid this on it, or null if nobody did. */
    @Nullable
    static UUID markedBy(String kind, LivingEntity e) {
        Mark m = MARKS.isEmpty() ? null : marked(kind, e);
        return m == null ? null : m.owner;
    }

    static List<UUID> allMarked(String kind) {
        Map<UUID, Mark> m = MARKS.get(kind);
        return m == null ? List.of() : List.copyOf(m.keySet());
    }

    /** The number a mark was laid on with, or 0. */
    static float worth(String kind, LivingEntity e) {
        Mark m = MARKS.isEmpty() ? null : marked(kind, e);
        return m == null ? 0 : m.value;
    }

    public static boolean isMarked(String kind, LivingEntity e) {
        return marked(kind, e) != null;
    }

    @Nullable
    static ServerPlayer owner(ServerLevel level, UUID id) {
        return level.getPlayerByUUID(id) instanceof ServerPlayer here ? here : level.getServer().getPlayerList().getPlayer(id);
    }

    @Nullable
    private static LivingEntity struck;
    private static float strike;

    /** A hit no defence lessens, and nothing raises: it takes exactly this much. */
    public static void strike(LivingEntity by, LivingEntity on, float amount) {
        if (amount <= 0 || !on.isAlive() || struck != null) return;
        DamageSource source = ModDamageTypes.source(on.level(), ModDamageTypes.BEYONDER_GENERIC, by == on ? null : by);
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        t.tensura$setDodgeBypass();
        t.tensura$setResistanceBypassLevel(2f);
        t.tensura$setBarrierBypassLevel(3f);
        struck = on;
        strike = amount;
        try {
            on.invulnerableTime = 0;
            DamageLadder.plain(() -> on.hurt(source, amount));
        } finally {
            struck = null;
        }
    }

    /** A share of somebody's whole health. */
    static float share(LivingEntity e, double part) {
        return (float) (e.getMaxHealth() * part * (e instanceof Player ? 0.5 : 1));
    }

    private static List<LivingEntity> foes(ServerPlayer p, double radius) {
        List<LivingEntity> out = UniquenessSkill.foes(p, radius);
        out.removeIf(e -> p.getUUID().equals(RISEN_OF.get(e.getUUID())));
        return out;
    }

    @Nullable
    static LivingEntity target(ServerPlayer p, @Nullable LivingEntity given) {
        LivingEntity t = given != null ? given : AbilityUtil.getTargetEntity(p, 48, 2);
        return t == null || t == p || !t.isAlive() || t.isAlliedTo(p) || t instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())
                || p.getUUID().equals(RISEN_OF.get(t.getUUID())) || t instanceof Player other && !p.canHarmPlayer(other) ? null : t;
    }

    private static boolean power(@Nullable LivingEntity e) {
        return e instanceof ServerPlayer p && BridgeConfig.SIGNATURE_POWERS.get() && BeyonderData.isBeyonder(p) && BeyonderData.getSequence(p) <= 3;
    }

    // ---- the casts ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUsed(AbilityUsedEvent event) {
        if (event.getAbility() == null || event.getEntity() == null) return;
        used(event.getEntity());
        if (!power(event.getEntity())) return;
        ServerPlayer p = (ServerPlayer) event.getEntity();
        int mode = form(p, event.getAbility());
        cast(p, event.getAbility().getId(), mode, event.getAbilityTarget());
    }

    /** Space-Time Storm never says that it was used, only that it is about to be. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(AbilityUseEvent event) {
        Ability a = event.getAbility();
        if (a instanceof SelectableAbility s && event.getEntity() instanceof ServerPlayer p) FORM.put(p.getUUID(), new Form(a.getId(), s.getCastSubAbilityIndex(p)));
        if (a != null && a.getId().equals("space_time_storm_ability") && power(event.getEntity())) cast((ServerPlayer) event.getEntity(), a.getId(), 0, null);
    }

    /** Every skill or ability somebody uses: Heavenly Punishment counts them, World Judgment punishes them. */
    public static void used(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level) || !BridgeConfig.SIGNATURE_POWERS.get()) return;
        Deque<Long> uses = USES.computeIfAbsent(e.getUUID(), k -> new ArrayDeque<>());
        if (!uses.isEmpty() && uses.peekLast() == now) return;                       // one cast, told of twice
        uses.addLast(now);
        while (uses.size() > 20) uses.removeFirst();
        for (Zone z : List.copyOf(ZONES)) {
            if (!z.kind.equals("judgment") || z.level != level || z.until < now || z.owner.equals(e.getUUID()) || e.position().distanceTo(z.center) > z.radius) continue;
            ServerPlayer judge = owner(level, z.owner);
            if (judge == null || !foes(judge, 96).contains(e)) continue;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY(0.5), e.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
            level.playSound(null, e.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1, 0.5f);
            AbilityUtil.sendActionBar(e, Component.translatable("tensuralotm.signature.judged").withColor(SkillFx.color("justiciar")));
            strike(judge, e, share(e, 0.2));
            return;
        }
    }

    public static int recentUses(LivingEntity e, int ticks) {
        Deque<Long> uses = USES.get(e.getUUID());
        return uses == null ? 0 : (int) uses.stream().filter(t -> t >= now - ticks).count();
    }

    /** @return whether it did something */
    public static boolean cast(ServerPlayer p, String id, int mode, @Nullable LivingEntity given) {
        String key = p.getUUID() + id;
        if (READY.getOrDefault(key, 0L) > now) return false;
        int done;
        try {
            done = act(p, id, mode, given);
        } catch (RuntimeException ex) {
            TensuraLotm.LOGGER.error("Signature power of {} failed", id, ex);
            return false;
        }
        if (done < 0) return false;
        READY.put(key, now + RESTS.getOrDefault(id, REST));
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.signature." + id, done).withColor(SkillFx.color(BeyonderData.getPathway(p))));
        return true;
    }

    /** @return how many it reached, or -1 if it found nothing to do */
    private static int act(ServerPlayer p, String id, int mode, @Nullable LivingEntity given) {
        ServerLevel level = p.serverLevel();
        switch (id) {
            case "fooling_ability" -> {                                  // their hits land on their own side, or on themselves
                if (mode != 0) return -1;                                // the other forms are FoolingForms
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                mark("fooled", t, p, 10 * SECOND, 0);
                PowerLooks.on(t, PowerLooks.Kind.FOOLED, 10 * SECOND, 1);
                heard(level, t.position(), ModSounds.FOOL_MASK, 1.5f);
                return 1;
            }
            case "grafting_ability" -> {                                 // the next hit on you goes to whoever sent it
                if (mode != 1) return -1;
                mark("grafted", p, p, 15 * SECOND, 0);
                PowerLooks.on(p, PowerLooks.Kind.THREAD, 40, 1);
                heard(level, p.position(), ModSounds.GRAFT_THREAD, 1);
                return 1;
            }
            case "miracle_creation_ability" -> {                         // one wish a day
                List<LivingEntity> side = UniquenessSkill.allies(p, 32);
                PowerLooks.on(p, PowerLooks.Kind.WISH, 90, 1);
                heard(level, p.position(), ModSounds.MIRACLE_STAR, 3);
                for (LivingEntity a : side) {
                    a.setHealth(a.getMaxHealth());
                    cleanse(a, false);
                    mark("wish", a, p, 10 * SECOND, 0);
                    PowerLooks.blessed(a);
                }
                for (LivingEntity f : foes(p, 32)) {
                    bolt(level, f);
                    strike(p, f, share(f, 0.2));
                }
                return side.size();
            }
            case "steal_authority_ability" -> {                          // what it does not take, it silences
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                silence(p, t, 20 * SECOND);
                return 1;
            }
            case "time_manipulation_ability" -> {                        // their rests grow longer, yours shorter
                if (mode == 6) return -1;
                List<LivingEntity> foes = foes(p, 24);
                foes.forEach(f -> cooldowns(f, 10));
                cooldowns(p, -10);
                return foes.size();
            }
            case "space_time_storm_ability" -> {                         // five shares of their health; no barrier stands in a storm of space
                Vec3 at = AbilityUtil.getTargetLocation(p, 40, 2);
                for (int i = 1; i <= 5; i++) {
                    later(i * SECOND, () -> {
                        if (!p.isAlive() || p.serverLevel() != level) return;
                        for (LivingEntity f : foes(p, 72)) if (f.position().distanceTo(at) <= 20) strike(p, f, share(f, 0.06));
                    });
                }
                return 1;
            }
            case "sealing_authority_ability" -> {                        // every skill in reach is shut away
                List<LivingEntity> foes = foes(p, 20);
                if (foes.isEmpty()) return -1;
                for (LivingEntity f : foes) {
                    silence(p, f, 20 * SECOND);
                    SkillFx.chained(level, f);
                }
                heard(level, p.position(), ModSounds.SEAL_CHAINS, 2.5f);
                ring(p, 20);
                return foes.size();
            }
            case "light_authority_ability" -> {                          // twice the hurt for the evil and the undead, and nothing grows back
                mark("holy", p, p, 10 * SECOND, 0);
                SkillFx.sunlit(level, p, 10 * SECOND);
                heard(level, p.position(), ModSounds.SMALL_SUN, 2.5f);
                List<LivingEntity> foes = foes(p, 28);
                for (LivingEntity f : foes) {
                    f.removeEffect(MobEffects.REGENERATION);
                    mark("unhealing", f, p, 10 * SECOND, 0);
                }
                return foes.size();
            }
            case "thunder_authority_ability" -> {                        // from one to the next, each time stronger
                List<LivingEntity> foes = foes(p, 32);
                foes.sort(Comparator.comparingDouble(f -> f.distanceToSqr(p)));
                boolean storm = level.isRaining();
                Vec3 from = p.getEyePosition();
                for (int i = 0; i < Math.min(24, foes.size()); i++) {
                    LivingEntity f = foes.get(i);
                    Vec3 to = f.getBoundingBox().getCenter(), start = from;
                    float power = (20 + 3 * i) * (storm ? 1.5f : 1);
                    later(1 + i * 2, () -> {
                        arc(level, start, to);
                        hurt(p, f, power);
                    });
                    from = to;
                }
                return foes.isEmpty() ? -1 : foes.size();
            }
            case "heavenly_punishment_ability" -> {                      // the more they have used, the more falls on them
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                int uses = recentUses(t, 10 * SECOND);
                bolt(level, t);
                hurt(p, t, 20 + 20 * uses);
                return uses;
            }
            case "concealment_authority_ability" -> {                    // out of the world's sight: no one heals, helps or sees them
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                cleanse(t, true);
                mark("concealed", t, p, 15 * SECOND, 0);
                UniquenessSkill.effect(t, MobEffects.BLINDNESS, 15 * SECOND, 0);
                if (t instanceof Mob m) m.setTarget(null);
                return 1;
            }
            case "nation_of_the_dead_ability" -> {                       // whoever falls in it gets up again, for you
                zone("dead", p, 32, 60 * SECOND);
                return 1;
            }
            case "world_judgment_ability" -> {                           // no skill may be used: each time costs a fifth of one's health
                zone("judgment", p, 28, 20 * SECOND);
                return foes(p, 28).size();
            }
            case "distortion_authority_ability" -> {                     // what hurts you heals, what heals them hurts
                mark("distorted", p, p, 8 * SECOND, 0);
                List<LivingEntity> foes = foes(p, 24);
                foes.forEach(f -> mark("reversed", f, p, 15 * SECOND, 0));
                return foes.size();
            }
            case "cycle_of_fate_ability" -> {                            // dying, you are who you were half a minute ago
                long ready = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(CYCLE);
                if (ready > level.getServer().overworld().getGameTime()) return -1;
                mark("cycle", p, p, 10 * MINUTE, 0);
                return 10;
            }
            case "twilight_authority_ability" -> {                       // all things end: armour, blessings, barriers
                List<LivingEntity> foes = foes(p, 28);
                for (LivingEntity f : foes) {
                    cleanse(f, true);
                    DefenceSeal.breakBarriers(f);
                    modify(f, Attributes.ARMOR, "twilight_armor", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 20 * SECOND);
                    modify(f, Attributes.ARMOR_TOUGHNESS, "twilight_toughness", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 20 * SECOND);
                    for (EquipmentSlot slot : EquipmentSlot.values()) {
                        ItemStack worn = f.getItemBySlot(slot);
                        if (slot.isArmor() && worn.isDamageableItem()) worn.hurtAndBreak(Math.max(1, worn.getMaxDamage() / 10), f, slot);
                    }
                }
                return foes.isEmpty() ? -1 : foes.size();
            }
            case "war_authority_ability" -> {                            // your side strikes with half of your strength
                List<LivingEntity> side = UniquenessSkill.allies(p, 48);
                side.remove(p);
                float value = 5 * DamageLadder.of(BeyonderData.getSequence(p));
                side.forEach(a -> mark("war", a, p, 30 * SECOND, value));
                return side.isEmpty() ? -1 : side.size();
            }
            case "apocalypse_ability" -> {                               // stone, and a plague that goes from one to the next
                List<LivingEntity> foes = foes(p, 24);
                for (LivingEntity f : foes) {
                    UniquenessSkill.effect(f, TensuraMobEffects.getReference(TensuraMobEffects.PARALYSIS), 4 * SECOND, 0);
                    mark("plague", f, p, 15 * SECOND, 0);
                }
                return foes.isEmpty() ? -1 : foes.size();
            }
            case "degeneration_ability" -> {                             // they tear at each other
                List<LivingEntity> foes = foes(p, 24);
                if (foes.size() < 2) return -1;
                foes.forEach(f -> mark("degenerate", f, p, 15 * SECOND, 0));
                return foes.size();
            }
            case "life_authority_ability" -> {                           // a quarter of their life is yours for a minute
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                float taken = Math.min(share(t, 0.25), p.getMaxHealth());
                modify(t, Attributes.MAX_HEALTH, "life_taken", t instanceof Player ? -0.125 : -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, MINUTE);
                t.setHealth(Math.min(t.getHealth(), t.getMaxHealth()));
                modify(p, Attributes.MAX_HEALTH, "life_given", taken, AttributeModifier.Operation.ADD_VALUE, MINUTE);
                give(p, taken);
                return Math.round(taken);
            }
            case "hanged_sacrifice_ability" -> {                         // blood for blood, five times over
                LivingEntity t = target(p, given);
                if (t == null) return -1;
                float paid = p.getHealth() * 0.3f;
                p.setHealth(p.getHealth() - paid);
                strike(p, t, 5 * paid * (BeyonderData.isBeyonder(t) || t instanceof Player ? 1 : Math.min(10, DamageLadder.of(BeyonderData.getSequence(p)))));
                return Math.round(paid);
            }
            case "divine_manufacturing_ability" -> {                     // what the maker has seen, the maker can make, for a day
                ItemStack seen = seenArtifact(p);
                if (seen.isEmpty()) return -1;
                ItemStack copy = seen.copyWithCount(1);
                long until = level.getServer().overworld().getGameTime() + 20L * MINUTE;
                CustomData.update(DataComponents.CUSTOM_DATA, copy, tag -> tag.putLong(COPY, until));
                return p.getInventory().add(copy) ? 1 : -1;
            }
            default -> {
                return -1;
            }
        }
    }

    private static void heard(ServerLevel level, Vec3 at, Supplier<SoundEvent> sound, float volume) {
        level.playSound(null, at.x, at.y, at.z, sound.get(), SoundSource.PLAYERS, volume, 0.95f + level.random.nextFloat() * 0.1f);
    }

    // ---- what they are made of -----------------------------------------------------------------------------------------------------
    private static void hurt(ServerPlayer p, LivingEntity f, float amount) {
        if (f.isAlive() && p.isAlive()) UniquenessSkill.hurt(p, f, amount);
    }

    public static void later(int ticks, Runnable act) {
        LATER.add(new Later(now + ticks, act));
    }

    private static void zone(String kind, ServerPlayer p, double radius, int ticks) {
        ZONES.removeIf(z -> z.kind.equals(kind) && z.owner.equals(p.getUUID()));
        ZONES.add(new Zone(kind, p.serverLevel(), p.position(), radius, p.getUUID(), now + ticks));
        ring(p, radius);
    }

    private static void ring(ServerPlayer p, double radius) {
        UniquenessSkill.ring(p.serverLevel(), p.position(), radius, ParticleTypes.END_ROD);
    }

    private static void bolt(ServerLevel level, LivingEntity at) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at.position());
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    private static void arc(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int n = (int) Math.min(40, d.length() * 2) + 1;
        for (int i = 0; i <= n; i++) {
            Vec3 at = from.add(d.scale(i / (double) n));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.15, 0.15, 0.15, 0.02);
        }
        level.playSound(null, to.x, to.y, to.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    /** Health that LOTMCraft's ban on healing in a fight between Beyonders does not touch. */
    private static void give(LivingEntity e, float health) {
        e.setHealth(Math.min(e.getMaxHealth(), e.getHealth() + health));
    }

    /** Takes away what helps them, or what ails them. */
    private static void cleanse(LivingEntity e, boolean good) {
        for (MobEffectInstance i : List.copyOf(e.getActiveEffects())) {
            if (i.getEffect().value().isBeneficial() == good && !i.isInfiniteDuration()) e.removeEffect(i.getEffect());
        }
    }

    static void silence(ServerPlayer p, LivingEntity t, int ticks) {
        int time = t instanceof Player ? ticks / 2 : ticks;
        UniquenessSkill.effect(t, TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL), time, 0);
        DefenceSeal.sealAll(t, time);
        if (BeyonderData.isBeyonder(t)) AbilityUtil.sealAllTargetAbilities(p, t, "tensuralotm_signature", time);
    }

    /** Adds to the rests of an enemy's skills, also of those that are ready; or takes from your own. */
    private static void cooldowns(LivingEntity e, int seconds) {
        if (e.hasData(ModAttachments.COOLDOWN_COMPONENT)) {
            e.getData(ModAttachments.COOLDOWN_COMPONENT).addToAll(seconds * SECOND);
            AbilityCooldownComponent.syncToClient(e);
        }
        var storage = SkillAPI.getSkillsFrom(e);
        if (storage == null) return;
        for (ManasSkillInstance i : List.copyOf(storage.getLearnedSkills())) {
            if (i.getSkill() instanceof LotmAbilitySkill) continue;                  // follows the ability's own
            boolean changed = false;
            for (int mode = 0; mode < Math.max(1, i.getModes()); mode++) {
                int rest = i.getCoolDown(mode);
                if (rest <= 0 && seconds < 0) continue;
                i.setCoolDown(Math.max(0, rest + seconds), mode);
                changed = true;
            }
            if (changed) i.markDirty();
        }
    }

    static void modify(LivingEntity e, Holder<Attribute> what, String name, double by, AttributeModifier.Operation how, int ticks) {
        AttributeInstance a = e.getAttribute(what);
        if (a == null) return;
        ResourceLocation id = TensuraLotm.id(name);
        a.addOrUpdateTransientModifier(new AttributeModifier(id, by, how));
        mark(name, e, e, ticks, 0);
        later(ticks + 1, () -> {
            if (isMarked(name, e)) return;                                           // laid on again meanwhile
            a.removeModifier(id);
            if (e.getHealth() > e.getMaxHealth()) e.setHealth(e.getMaxHealth());
        });
    }

    private static boolean evil(LivingEntity e) {
        if (e.isInvertedHealAndHarm() || AbilityUtil.isUndeadOrEvil(e)) return true;
        var existence = TensuraStorages.getExistenceFrom(e);
        return existence != null && existence.getAlignment() == Alignment.MAJIN;
    }

    /** A Sealed Artifact in somebody else's hands, in a frame or on the ground, that the maker looks at. */
    private static ItemStack seenArtifact(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        ItemStack best = ItemStack.EMPTY;
        double closest = 0.96;
        for (Entity e : p.serverLevel().getEntities(p, p.getBoundingBox().inflate(16))) {
            double dot = e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (dot <= closest) continue;
            List<ItemStack> held = e instanceof ItemFrame frame ? List.of(frame.getItem()) : e instanceof ItemEntity item ? List.of(item.getItem())
                    : e instanceof LivingEntity l ? List.of(l.getItemInHand(InteractionHand.MAIN_HAND), l.getItemInHand(InteractionHand.OFF_HAND)) : List.of();
            for (ItemStack s : held) {
                if (!s.has(ModDataComponents.SEALED_ARTIFACT_DATA) || copied(s) > 0) continue;
                best = s;
                closest = dot;
            }
        }
        return best;
    }

    private static long copied(ItemStack s) {
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(COPY) ? 0 : data.copyTag().getLong(COPY);
    }

    private static boolean expired(ItemStack s, long clock) {
        long until = s.isEmpty() ? 0 : copied(s);
        return until > 0 && until < clock;
    }

    // ---- hits ------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (struck != null || MARKS.isEmpty() || !(on.level() instanceof ServerLevel level) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity by = event.getSource().getEntity() instanceof LivingEntity l && l != on ? l : null;
        float amount = event.getAmount();
        if (by != null) {
            Mark fooled = marked("fooled", by);
            if (fooled != null) {
                event.setCanceled(true);
                ServerPlayer fool = owner(level, fooled.owner);
                List<LivingEntity> side = fool == null ? List.of() : foes(fool, 64);
                LivingEntity own = side.stream().filter(e -> e != by && e != on && e.distanceTo(by) < 16).min(Comparator.comparingDouble(by::distanceToSqr)).orElse(by);
                strike(fool == null ? by : fool, own, amount);
                return;
            }
            if (marked("grafted", on) != null) {
                MARKS.get("grafted").remove(on.getUUID());
                event.setCanceled(true);
                strike(on, by, amount);
                PowerLooks.on(on, PowerLooks.Kind.THREAD, 26, 1, List.of(by));
                heard(level, by.position(), ModSounds.GRAFT_THREAD, 1.5f);
                AbilityUtil.sendActionBar(on, Component.translatable("tensuralotm.signature.grafted", by.getName(), Math.round(amount)).withColor(SkillFx.color("fool")));
                return;
            }
            Mark war = marked("war", by);
            if (war != null) amount += war.value;
            if (marked("degenerate", by) != null && marked("degenerate", on) != null) amount *= 3;
            if (marked("holy", by) != null && evil(on) && event.getSource().typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("lotmcraft")).orElse(false)) amount *= 2;
        }
        if (marked("distorted", on) != null) {
            event.setCanceled(true);
            give(on, Math.min(amount, on.getMaxHealth() * 0.1f));
            return;
        }
        if (amount != event.getAmount()) event.setAmount(amount);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onStrike(LivingIncomingDamageEvent event) {
        if (struck != event.getEntity()) return;
        event.setCanceled(false);
        event.setAmount(strike);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStrikeLands(LivingDamageEvent.Pre event) {
        if (struck == event.getEntity()) event.setNewDamage(strike);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHeal(LivingHealEvent event) {
        LivingEntity e = event.getEntity();
        if (MARKS.isEmpty() || !(e.level() instanceof ServerLevel level)) return;
        Mark reversed = marked("reversed", e);
        if (reversed != null) {
            event.setCanceled(true);
            ServerPlayer by = owner(level, reversed.owner);
            strike(by == null ? e : by, e, Math.min(event.getAmount(), e.getMaxHealth() * 0.1f));
        } else if (marked("concealed", e) != null || marked("unhealing", e) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (!MARKS.isEmpty() && event.getEffectInstance() != null && event.getEffectInstance().getEffect().value().isBeneficial() && marked("concealed", event.getEntity()) != null) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity(), next = event.getNewAboutToBeSetTarget();
        if (next == null) return;
        UUID master = RISEN_OF.get(mob.getUUID());
        if (master != null && (next.getUUID().equals(master) || next instanceof OwnableEntity o && master.equals(o.getOwnerUUID()) || master.equals(RISEN_OF.get(next.getUUID())))) event.setCanceled(true);
        Mark fallen = marked("degenerate", mob);
        if (fallen != null && next.getUUID().equals(fallen.owner) || marked("concealed", mob) != null) event.setCanceled(true);
    }

    // ---- death -----------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (!(e.level() instanceof ServerLevel level) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (marked("wish", e) != null) {
            MARKS.get("wish").remove(e.getUUID());
            event.setCanceled(true);
            e.setHealth(e.getMaxHealth());
            PowerLooks.blessed(e);
            level.playSound(null, e.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1, 1.3f);
            return;
        }
        if (e instanceof ServerPlayer p && marked("cycle", p) != null) {
            MARKS.get("cycle").remove(p.getUUID());
            Deque<Moment> past = PAST.get(p.getUUID());
            Moment then = past == null ? null : past.peekFirst();
            event.setCanceled(true);
            CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            kept.putLong(CYCLE, level.getServer().overworld().getGameTime() + 60L * MINUTE);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
            p.setHealth(then == null ? p.getMaxHealth() : Math.max(then.health, p.getMaxHealth() * 0.25f));
            cleanse(p, false);
            if (then != null) {
                BeyonderData.setSpirituality(p, Math.max(then.spirituality, BeyonderData.getSpirituality(p)));
                p.teleportTo(then.level, then.at.x, then.at.y, then.at.z, p.getYRot(), p.getXRot());
            }
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 2, 1.4f);
            p.displayClientMessage(Component.translatable("tensuralotm.signature.cycled").withColor(SkillFx.color("wheel_of_fortune")), false);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFallen(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (!(e instanceof Mob dead) || !(e.level() instanceof ServerLevel level) || RISEN_OF.containsKey(e.getUUID()) || e instanceof LostControlEntity
                || BeyonderData.isBeyonder(e) || e instanceof OwnableEntity o && o.getOwnerUUID() != null || PathwayCounters.isTensuraBoss(e)) return;
        for (Zone z : ZONES) {
            if (!z.kind.equals("dead") || z.level != level || z.until < now || e.position().distanceTo(z.center) > z.radius) continue;
            if (RISEN_OF.values().stream().filter(z.owner::equals).count() >= 12) return;
            later(12, () -> raise(level, dead, z.owner));
            return;
        }
    }

    static void raise(ServerLevel level, Mob dead, UUID master) {
        if (!(dead.getType().create(level) instanceof Mob risen)) return;
        risen.moveTo(dead.getX(), dead.getY(), dead.getZ(), dead.getYRot(), 0);
        risen.getPersistentData().putUUID(RISEN, master);
        RISEN_OF.put(risen.getUUID(), master);
        risen.setCustomName(Component.translatable("tensuralotm.signature.risen", dead.getType().getDescription()).withColor(SkillFx.color("death")));
        if (!level.addFreshEntity(risen)) {
            RISEN_OF.remove(risen.getUUID());
            return;
        }
        risen.setHealth(Math.max(1, risen.getMaxHealth() * 0.5f));
        level.sendParticles(ParticleTypes.SOUL, risen.getX(), risen.getY() + 0.5, risen.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
        level.playSound(null, risen.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2, 0.6f);
        later(60 * SECOND, () -> {
            RISEN_OF.remove(risen.getUUID());
            risen.discard();
        });
    }

    /** One left over from before the world was closed, or a copy whose day is over. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity e = event.getEntity();
        if (e instanceof Mob && e.getPersistentData().hasUUID(RISEN) && !RISEN_OF.containsKey(e.getUUID())) event.setCanceled(true);
        if (e instanceof ItemEntity item && expired(item.getItem(), level.getServer().overworld().getGameTime())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent event) {
        if (RISEN_OF.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExperience(LivingExperienceDropEvent event) {
        if (RISEN_OF.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }

    // ---- time ------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        now++;
        if (!LATER.isEmpty()) {
            List<Later> due = new ArrayList<>();
            LATER.removeIf(l -> l.at <= now && due.add(l));
            due.forEach(l -> l.act.run());
        }
        if (now % SECOND != 0) return;
        for (Map<UUID, Mark> kind : MARKS.values()) kind.values().removeIf(m -> m.until < now);
        MARKS.values().removeIf(Map::isEmpty);
        ZONES.removeIf(z -> z.until < now);
        USES.values().removeIf(u -> u.isEmpty() || u.peekLast() < now - 10 * SECOND);
        for (Zone z : ZONES) UniquenessSkill.ring(z.level, z.center, z.radius, z.kind.equals("dead") ? ParticleTypes.SOUL : ParticleTypes.ELECTRIC_SPARK);
        if (MARKS.isEmpty() && RISEN_OF.isEmpty()) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            plague(level);
            turn(level);
            for (Map.Entry<UUID, UUID> r : List.copyOf(RISEN_OF.entrySet())) {
                if (!(level.getEntity(r.getKey()) instanceof Mob risen) || !risen.isAlive()) continue;
                ServerPlayer master = owner(level, r.getValue());
                if (master == null || master.level() != level || risen.getTarget() != null && risen.getTarget().isAlive()) continue;
                foes(master, 40).stream().min(Comparator.comparingDouble(risen::distanceToSqr)).ifPresent(risen::setTarget);
            }
        }
    }

    private static void plague(ServerLevel level) {
        Map<UUID, Mark> sick = MARKS.get("plague");
        if (sick == null) return;
        for (Map.Entry<UUID, Mark> s : List.copyOf(sick.entrySet())) {
            ServerPlayer from = owner(level, s.getValue().owner);
            if (from == null || !(level.getEntity(s.getKey()) instanceof LivingEntity e) || !e.isAlive()) continue;
            if (from.level() == level) for (LivingEntity near : foes(from, 64)) {
                if (near != e && near.distanceTo(e) < 6) sick.putIfAbsent(near.getUUID(), s.getValue());
            }
            level.sendParticles(ParticleTypes.MYCELIUM, e.getX(), e.getY(0.5), e.getZ(), 10, 0.4, 0.6, 0.4, 0);
            strike(from, e, share(e, 0.02));
        }
    }

    private static void turn(ServerLevel level) {
        Map<UUID, Mark> fallen = MARKS.get("degenerate");
        if (fallen == null) return;
        List<Mob> all = new ArrayList<>();
        for (UUID id : fallen.keySet()) if (level.getEntity(id) instanceof Mob m && m.isAlive()) all.add(m);
        for (Mob m : all) all.stream().filter(o -> o != m).min(Comparator.comparingDouble(m::distanceToSqr)).ifPresent(m::setTarget);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % SECOND != 0) return;
        long clock = p.server.overworld().getGameTime();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (!expired(p.getInventory().getItem(i), clock)) continue;
            p.getInventory().setItem(i, ItemStack.EMPTY);
            p.displayClientMessage(Component.translatable("tensuralotm.signature.faded").withColor(SkillFx.color("paragon")), true);
        }
        if (!power(p)) return;
        if (BeyonderData.getPathway(p).equals("wheel_of_fortune")) {
            Deque<Moment> past = PAST.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
            past.addLast(new Moment(p.serverLevel(), p.position(), p.getHealth(), BeyonderData.getSpirituality(p)));
            while (past.size() > 31) past.removeFirst();
        }
        boolean writes = false;
        for (ToggleAbility a : ToggleAbility.getActiveAbilitiesForEntity(p)) {
            if (a.getId().equals("pale_eye_ability")) gaze(p, null);
            if (a.getId().equals("story_writing_ability")) writes = true;
        }
        if (!writes) WRITING.remove(p.getUUID());
        else if (WRITING.add(p.getUUID())) write(p);
    }

    /** Pale Eye: whoever stands two ranks below dies of being seen; an equal loses a piece of themself. */
    public static boolean gaze(ServerPlayer p, @Nullable LivingEntity given) {
        LivingEntity t = target(p, given);
        if (t == null || !foes(p, 64).contains(t)) return false;
        double gap = PowerLadder.rank(p) - PowerLadder.rank(t);
        if (gap < -1) return false;
        boolean dies = gap >= 2 && !(t instanceof Player) && !PathwayCounters.isTensuraBoss(t);
        strike(p, t, dies ? t.getMaxHealth() * 2 : share(t, 0.03));
        return true;
    }

    /** Story Writing: a line is written about the strongest enemy in sight, and comes true within the minute. */
    private static void write(ServerPlayer p) {
        String key = p.getUUID() + "story_writing_ability";
        if (READY.getOrDefault(key, 0L) > now) return;
        LivingEntity hero = foes(p, 40).stream().max(Comparator.comparingDouble(PowerLadder::rank)).orElse(null);
        if (hero == null) return;
        READY.put(key, now + RESTS.get("story_writing_ability"));
        p.displayClientMessage(Component.translatable("tensuralotm.signature.story_writing_ability", hero.getName()).withColor(SkillFx.color("visionary")), false);
        later(5 * SECOND + p.getRandom().nextInt(50 * SECOND), () -> {
            if (!hero.isAlive() || !p.isAlive() || !(hero.level() instanceof ServerLevel level)) return;
            level.sendParticles(ParticleTypes.ENCHANT, hero.getX(), hero.getY(1), hero.getZ(), 60, 0.5, 1, 0.5, 1);
            level.playSound(null, hero.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 2, 0.6f);
            strike(p, hero, share(hero, 0.4));
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PAST.remove(event.getEntity().getUUID());
        WRITING.remove(event.getEntity().getUUID());
        FORM.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        MARKS.clear();
        ZONES.clear();
        LATER.clear();
        READY.clear();
        USES.clear();
        PAST.clear();
        RISEN_OF.clear();
        WRITING.clear();
        FORM.clear();
    }
}
