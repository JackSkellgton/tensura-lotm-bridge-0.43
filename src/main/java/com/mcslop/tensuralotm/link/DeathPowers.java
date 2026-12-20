package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.registry.dimension.TensuraDimensions;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the Death pathway was missing: a messenger of bones (Sequence 6), Soul Control and the Pale World (1), the Endpoint (0).
 * The entries of the ability menu are in {@link PathAbilities}. The weaker feel all of it, equals and betters half, a boss a quarter,
 * and neither a boss nor a player is killed by having their spirit pulled at.
 */
public final class DeathPowers {
    private DeathPowers() {}

    private static final int SECOND = 20;
    private static final String DEATH = "death", BONES = "tensuralotm_messenger", STUNNED = "spirit_pulled";

    private static long now() {
        return SignaturePowers.now();
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.death." + key, args).withColor(SkillFx.color(DEATH)));
    }

    private static boolean no(ServerPlayer p, String why) {
        say(p, why);
        return false;
    }

    @Nullable
    private static ServerPlayer player(ServerLevel level, @Nullable UUID id) {
        return id == null ? null : level.getServer().getPlayerList().getPlayer(id);
    }

    /** An enemy of this one: hostile, hunting them, or a player they may harm. */
    static boolean foe(ServerPlayer p, LivingEntity e) {
        if (e == p || !e.isAlive() || Allegiance.sameSide(p, e)) return false;
        return e instanceof Player other ? p.canHarmPlayer(other) && !other.isSpectator() && !other.isCreative() : e instanceof Enemy || e instanceof Mob m && m.getTarget() == p;
    }

    static List<LivingEntity> foes(ServerPlayer p, ServerLevel level, Vec3 at, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 2 * radius, 2 * radius, 2 * radius), e -> e.position().distanceToSqr(at) < radius * radius && foe(p, e));
    }

    /** How long something that takes this long in all works on this one. */
    static int lasts(LivingEntity e, ServerPlayer p, int ticks) {
        return FoolFates.boss(e) ? ticks / 4 : PowerLadder.rank(e) >= PowerLadder.rank(p) ? ticks / 2 : ticks;
    }

    // ---- Sequence 6: the messenger ---------------------------------------------------------------------------------------------------------
    /** It rises, takes what you hold and sinks into the ground; then it rises where the other one is. */
    private static final class Errand {
        private final UUID from;
        /** Nobody: it goes into the Ender Chest of whoever sent it. */
        @Nullable
        private final UUID to;
        private ItemStack item;
        @Nullable
        private Skeleton body;
        private ServerLevel level;
        private Vec3 foot;
        private int age;
        private boolean there;

        private Errand(ServerPlayer from, @Nullable UUID to, ItemStack item) {
            this.from = from.getUUID();
            this.to = to;
            this.item = item;
        }
    }

    private static final List<Errand> ERRANDS = new ArrayList<>();
    private static final Map<UUID, Long> ASKED = new HashMap<>();
    private static final int RISE = 16, STAND = 14, SINK = 16;
    private static final double TALL = 1.75, DEEP = 3.8;

    /** To another player. With several there, the chat asks who. */
    public static boolean send(ServerPlayer p) {
        if (p.getMainHandItem().isEmpty()) return no(p, "messenger.empty");
        List<ServerPlayer> others = p.server.getPlayerList().getPlayers().stream().filter(o -> o != p && !o.isSpectator()).toList();
        if (others.isEmpty()) return no(p, "messenger.alone");
        if (others.size() == 1) return carry(p, others.getFirst().getUUID());
        MutableComponent ask = Component.translatable("tensuralotm.death.messenger.who", p.getMainHandItem().getHoverName()).withStyle(ChatFormatting.GRAY);
        for (ServerPlayer o : others)
            ask.append(" ").append(Component.literal("[").append(o.getDisplayName()).append("]").withStyle(s -> s.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tensuralotm_messenger " + o.getUUID()))));
        p.sendSystemMessage(ask);
        ASKED.put(p.getUUID(), now() + 60 * SECOND);
        return true;
    }

    public static boolean store(ServerPlayer p) {
        return p.getMainHandItem().isEmpty() ? no(p, "messenger.empty") : carry(p, null);
    }

    /** With an item in hand, and to somebody who is there. */
    public static boolean carry(ServerPlayer p, @Nullable UUID to) {
        Errand one = new Errand(p, to, p.getMainHandItem().copy());
        Component what = one.item.getHoverName();
        p.getMainHandItem().setCount(0);
        ERRANDS.add(one);
        rise(one, p);
        if (to == null) say(p, "messenger.home", what);
        else say(p, "messenger.goes", what, name(player(p.serverLevel(), to)));
        return true;
    }

    private static Component name(@Nullable ServerPlayer p) {
        return p == null ? Component.literal("?") : p.getDisplayName();
    }

    private static void rise(Errand one, ServerPlayer at) {
        one.level = at.serverLevel();
        one.foot = at.position().add(Vec3.directionFromRotation(0, at.getYRot()).scale(2.4));
        one.age = 0;
        Skeleton s = EntityType.SKELETON.create(one.level);
        if (s != null) {
            s.addTag(BONES);
            s.setNoAi(true);
            s.setInvulnerable(true);
            s.setSilent(true);
            s.setNoGravity(true);
            s.noPhysics = true;
            AttributeInstance size = s.getAttribute(Attributes.SCALE);
            if (size != null) size.setBaseValue(TALL);
            float turn = at.getYRot() + 180;
            s.moveTo(one.foot.x, one.foot.y - DEEP, one.foot.z, turn, 12);
            s.setYHeadRot(turn);
            s.setYBodyRot(turn);
            if (one.there) s.setItemSlot(EquipmentSlot.MAINHAND, one.item.copy());
            one.level.addFreshEntity(s);
        }
        one.body = s;
        PowerLooks.at(one.level, one.foot, PowerLooks.Kind.GRAVE, RISE + STAND + SINK + 8, 0, 1.7);
        one.level.playSound(null, one.foot.x, one.foot.y, one.foot.z, ModSounds.BONES_RISE.get(), SoundSource.PLAYERS, 1.2f, 1);
    }

    /** One tick of an errand. @return whether it is done */
    private static boolean goOn(Errand one) {
        int t = ++one.age;
        if (one.body != null) {
            double up = t <= RISE ? 1 - Math.pow(1 - t / (double) RISE, 2) : t <= RISE + STAND ? 1 : 1 - Math.pow((t - RISE - STAND) / (double) SINK, 2);
            one.body.setPos(one.foot.x, one.foot.y - DEEP * (1 - Math.clamp(up, 0, 1)), one.foot.z);
            one.body.clearFire();                                                        // the sun is nothing to it
        }
        if (t == RISE + STAND / 2) {
            if (one.there) hand(one);
            else if (one.body != null) one.body.setItemSlot(EquipmentSlot.MAINHAND, one.item.copy());
        }
        if (t < RISE + STAND + SINK) return false;
        if (one.body != null) one.body.discard();
        one.body = null;
        if (one.there) return true;
        if (t < RISE + STAND + SINK + SECOND) return false;                               // under way
        ServerPlayer sender = player(one.level, one.from), to = player(one.level, one.to);
        one.there = true;
        if (one.to == null && sender != null) {
            one.item = sender.getEnderChestInventory().addItem(one.item);
            say(sender, one.item.isEmpty() ? "messenger.stored" : "messenger.full");
            if (one.item.isEmpty()) return true;
        }
        ServerPlayer goal = to != null ? to : sender;                                      // gone meanwhile: back to the sender
        if (goal == null) {
            one.level.addFreshEntity(new ItemEntity(one.level, one.foot.x, one.foot.y + 0.3, one.foot.z, one.item));
            return true;
        }
        if (to != null) to.sendSystemMessage(Component.translatable("tensuralotm.death.messenger.comes", name(sender)).withStyle(ChatFormatting.GOLD));
        rise(one, goal);
        return false;
    }

    private static void hand(Errand one) {
        ServerPlayer to = player(one.level, one.to), sender = player(one.level, one.from), goal = to != null ? to : sender;
        if (one.body != null) one.body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        if (one.item.isEmpty()) return;
        Component what = one.item.getHoverName();
        if (goal == null || !goal.isAlive() || !goal.getInventory().add(one.item))
            one.level.addFreshEntity(new ItemEntity(one.level, one.foot.x, one.foot.y + 0.8, one.foot.z, one.item.copy()));
        one.item = ItemStack.EMPTY;
        if (goal == null) return;
        if (goal == sender) say(goal, "messenger.back", what);
        else say(goal, "messenger.brought", what, name(sender));
        if (to != null && sender != null && to != sender) say(sender, "messenger.done", what, name(to));
    }

    /** What the names in the chat run. */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("tensuralotm_messenger").then(Commands.argument("to", UuidArgument.uuid())
                .executes(c -> chosen(c.getSource().getPlayerOrException(), UuidArgument.getUuid(c, "to")) ? 1 : 0)));
    }

    /** Only whoever has just called the messenger, and only once. */
    public static boolean chosen(ServerPlayer p, UUID to) {
        Long until = ASKED.get(p.getUUID());
        if (until == null || until < now() || to.equals(p.getUUID()) || p.server.getPlayerList().getPlayer(to) == null) return no(p, "messenger.gone");
        if (p.getMainHandItem().isEmpty()) return no(p, "messenger.empty");
        ASKED.remove(p.getUUID());
        return carry(p, to);
    }

    /** What is under way when the world closes goes back. */
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (Errand one : ERRANDS) {
            if (one.body != null) one.body.discard();
            if (one.item.isEmpty() || one.level == null) continue;
            ServerPlayer to = player(one.level, one.to), goal = to != null && one.there ? to : player(one.level, one.from);
            if (goal == null || !goal.getInventory().add(one.item)) one.level.addFreshEntity(new ItemEntity(one.level, one.foot.x, one.foot.y + 0.5, one.foot.z, one.item));
        }
        ERRANDS.clear();
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof Skeleton s && s.getTags().contains(BONES)) event.setCanceled(true);
    }

    // ---- Sequence 1: Soul Control ---------------------------------------------------------------------------------------------------------------
    /** How long a spirit hangs half out of its body before it tears loose. */
    private static final int TEAR = 34;

    /** Pulls the spirit out of the one you look at. */
    public static boolean soul(ServerPlayer p, @Nullable LivingEntity given) {
        LivingEntity t = SignaturePowers.target(p, given);
        if (t == null || Allegiance.sameSide(p, t)) return no(p, "soul.nobody");
        if (t instanceof AbstractGolem) return no(p, "soul.none");
        ServerLevel level = p.serverLevel();
        boolean boss = FoolFates.boss(t), weaker = PowerLadder.rank(p) - PowerLadder.rank(t) >= 1, dies = !boss && weaker && !(t instanceof Player);
        int held = dies ? TEAR + 10 : lasts(t, p, 8 * SECOND);
        stun(p, t, held);
        PowerLooks.on(t, PowerLooks.Kind.SOUL, dies ? TEAR + 16 : held, dies ? 1 : boss ? 0.35 : 0.6, List.of(p));
        level.playSound(null, t.blockPosition(), ModSounds.SOUL_PULLED.get(), SoundSource.PLAYERS, 1.6f, 1);
        if (dies) SignaturePowers.later(TEAR, () -> {
            if (t.isAlive()) SignaturePowers.strike(p, t, (t.getHealth() + t.getAbsorptionAmount() + 10) * 4);
        });
        else SignaturePowers.strike(p, t, SignaturePowers.share(t, boss ? 0.05 : weaker ? 0.4 : 0.15));
        say(p, dies ? "soul.out" : boss ? "soul.boss" : "soul.held", t.getName());
        if (t instanceof Player) say(t, "soul.yours");
        return true;
    }

    private static void stun(ServerPlayer p, LivingEntity t, int ticks) {
        UniquenessSkill.effect(t, TensuraMobEffects.getReference(TensuraMobEffects.PARALYSIS), ticks, 1);
        UniquenessSkill.effect(t, MobEffects.MOVEMENT_SLOWDOWN, ticks, 9);
        SignaturePowers.silence(p, t, t instanceof Player ? ticks * 2 : ticks);              // it halves that for players itself
        SignaturePowers.mark(STUNNED, t, p, ticks, 0);
        if (t instanceof Mob m) m.getNavigation().stop();
    }

    // ---- Sequence 1: the Pale World ----------------------------------------------------------------------------------------------------------------
    public static final double PALE_RADIUS = 26;
    /** What a second in there takes of somebody's powers, and how fast it comes back outside. */
    private static final float WITHERS = 0.05f, RECOVERS = 0.1f;

    private record Pale(ServerLevel level, Vec3 middle, long since, long until) {}

    private static final class Withered {
        private final LivingEntity who;
        private float part;

        private Withered(LivingEntity who) {
            this.who = who;
        }
    }

    private static final Map<UUID, Pale> PALE = new HashMap<>();
    private static final Map<UUID, Withered> WITHERED = new HashMap<>();

    public static void pale(ServerPlayer p) {
        Pale old = PALE.remove(p.getUUID());
        if (old != null) PowerLooks.at(old.level, old.middle, PowerLooks.Kind.PALE, 0, 0, PALE_RADIUS);
        int ticks = (30 + 10 * Math.max(0, 1 - FoolStage.sequence(p))) * SECOND;
        Pale w = new Pale(p.serverLevel(), p.position(), now(), now() + ticks);
        PALE.put(p.getUUID(), w);
        PowerLooks.at(w.level, w.middle, PowerLooks.Kind.PALE, ticks, 0, PALE_RADIUS);
        w.level.playSound(null, p.blockPosition(), ModSounds.PALE_WORLD.get(), SoundSource.PLAYERS, 2.5f, 1);
        say(p, "pale");
    }

    /** How much of somebody's powers has withered, 0 to 1. */
    public static float withered(LivingEntity e) {
        Withered w = WITHERED.isEmpty() ? null : WITHERED.get(e.getUUID());
        return w == null ? 0 : w.part;
    }

    /** Once a second. */
    private static void wither() {
        Set<UUID> inside = new HashSet<>();
        PALE.values().removeIf(w -> w.until < now());
        for (var one : PALE.entrySet()) {
            Pale w = one.getValue();
            ServerPlayer p = player(w.level, one.getKey());
            if (p == null) continue;
            for (LivingEntity e : foes(p, w.level, w.middle, PALE_RADIUS)) {
                inside.add(e.getUUID());
                Withered all = WITHERED.computeIfAbsent(e.getUUID(), id -> new Withered(e));
                float most = FoolFates.boss(e) ? 0.25f : PowerLadder.rank(e) >= PowerLadder.rank(p) ? 0.4f : 0.8f;
                if (all.part == 0 && e instanceof Player) say(e, "pale.yours");
                all.part = Math.max(all.part, Math.min(most, all.part + WITHERS * (most >= 0.8f ? 1 : 0.5f)));
                float drain = 0.02f * most;
                if (e instanceof Player other && BeyonderData.isBeyonder(e)) BeyonderData.reduceSpirituality(e, BeyonderData.getMaxSpirituality(other) * drain);
                var existence = TensuraStorages.getExistenceFrom(e);
                double magicule = existence.getMagicule();
                if (magicule > 1) {
                    existence.setMagicule(Math.max(1, magicule * (1 - drain)));
                    existence.markDirty();
                }
            }
        }
        WITHERED.values().removeIf(w -> w.who.isRemoved() || !inside.contains(w.who.getUUID()) && (w.part -= RECOVERS) <= 0);
    }

    /** Is this harm done by a power of either mod, not by a fist? */
    static boolean power(DamageSource source, LivingEntity by) {
        return FoolingForms.isSkill(source, by) || source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("lotmcraft")).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getSource().getEntity() instanceof LivingEntity by)) return;
        if (SignaturePowers.isMarked(STUNNED, by) && by != event.getEntity()) event.setCanceled(true);              // nobody is at home in there
        else if (withered(by) > 0 && power(event.getSource(), by)) event.setAmount(event.getAmount() * (1 - withered(by)));
    }

    // ---- Sequence 0: the Endpoint --------------------------------------------------------------------------------------------------------------------
    public static final double END_RADIUS = 30;
    private static final int END_TICKS = 40 * SECOND;

    private static final Map<UUID, Long> ENDS = new HashMap<>();
    /** Whose last healing that came to nothing was shown when. */
    private static final Map<UUID, Long> SHOWN = new HashMap<>();
    private static final Set<UUID> NOT_THEIR_DEATH = new HashSet<>();

    /** Round you, nothing heals, regenerates or comes back. It goes where you go. */
    public static void endpoint(ServerPlayer p) {
        ENDS.put(p.getUUID(), now());
        PowerLooks.on(p, PowerLooks.Kind.ENDPOINT, END_TICKS, END_RADIUS);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.ENDPOINT.get(), SoundSource.PLAYERS, 2.5f, 1);
        for (LivingEntity e : foes(p, p.serverLevel(), p.position(), END_RADIUS)) stopMending(e);
        say(p, "endpoint");
    }

    /** Is this one where everything ends? */
    public static boolean atTheEnd(LivingEntity e) {
        if (ENDS.isEmpty() || !(e.level() instanceof ServerLevel level)) return false;
        for (var one : ENDS.entrySet()) {
            ServerPlayer p = player(level, one.getKey());
            if (p == null || p == e || p.level() != level || p.distanceToSqr(e) > END_RADIUS * END_RADIUS || Allegiance.sameSide(p, e)) continue;
            if (e instanceof Player other && (other.isSpectator() || !p.canHarmPlayer(other))) continue;
            if (now() - one.getValue() <= lasts(e, p, END_TICKS)) return true;
        }
        return false;
    }

    private static List<Holder<MobEffect>> mending() {
        return List.of(MobEffects.REGENERATION, TensuraMobEffects.getReference(TensuraMobEffects.INSTANT_REGENERATION), TensuraMobEffects.getReference(TensuraMobEffects.SELF_REGENERATION));
    }

    private static void stopMending(LivingEntity e) {
        if (!atTheEnd(e)) return;
        for (Holder<MobEffect> one : mending()) if (e.hasEffect(one)) {
            e.removeEffect(one);
            show(e);
        }
    }

    private static void show(LivingEntity e) {
        if (now() - SHOWN.getOrDefault(e.getUUID(), -1000L) < 2 * SECOND) return;
        SHOWN.put(e.getUUID(), now());
        PowerLooks.on(e, PowerLooks.Kind.ENDED, 24, 1);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHeal(LivingHealEvent event) {
        if (ENDS.isEmpty() || !atTheEnd(event.getEntity())) return;
        event.setCanceled(true);
        if (event.getAmount() > 0 && event.getEntity().getHealth() < event.getEntity().getMaxHealth()) show(event.getEntity());
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (ENDS.isEmpty() || event.getEffectInstance() == null || !atTheEnd(event.getEntity())) return;
        if (mending().stream().anyMatch(m -> event.getEffectInstance().is(m))) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTotem(LivingUseTotemEvent event) {
        if (!ENDS.isEmpty() && atTheEnd(event.getEntity())) event.setCanceled(true);
    }

    /** Whoever dies in a body they only steer does not die, and in the Labyrinth nobody does: that is no revival. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeDeath(LivingDeathEvent event) {
        if (ENDS.isEmpty()) return;
        LivingEntity e = event.getEntity();
        NOT_THEIR_DEATH.remove(e.getUUID());
        if (e instanceof Player p && ControllingUtils.isControlling(p) || e.level().dimension().equals(TensuraDimensions.LABYRINTH)) NOT_THEIR_DEATH.add(e.getUUID());
    }

    /** Somebody has brought them back. No. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (ENDS.isEmpty() || !event.isCanceled() || NOT_THEIR_DEATH.remove(e.getUUID()) || !atTheEnd(e)) return;
        event.setCanceled(false);
        e.setHealth(0);
        PowerLooks.on(e, PowerLooks.Kind.ENDED, 24, 1);
        if (e instanceof Player) say(e, "endpoint.yours");
    }

    // ---- time ---------------------------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = now();
        if (!ERRANDS.isEmpty()) ERRANDS.removeIf(DeathPowers::goOn);
        if (now % SECOND != 0) return;
        if (!PALE.isEmpty() || !WITHERED.isEmpty()) {
            wither();
            if (now % 40 == 0) for (Pale w : PALE.values()) PowerLooks.at(w.level, w.middle, PowerLooks.Kind.PALE, (int) (w.until - now), (int) Math.max(1, now - w.since), PALE_RADIUS);
        }
        if (ENDS.isEmpty()) return;
        ENDS.values().removeIf(since -> now - since > END_TICKS);
        for (var one : ENDS.entrySet()) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(one.getKey());
            if (p == null) continue;
            for (LivingEntity e : foes(p, p.serverLevel(), p.position(), END_RADIUS)) stopMending(e);
            if (now % 40 == 0) PowerLooks.again(p, PowerLooks.Kind.ENDPOINT, (int) (END_TICKS - now + one.getValue()), (int) Math.max(1, now - one.getValue()), END_RADIUS);
        }
        if (ENDS.isEmpty()) SHOWN.clear();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ERRANDS.clear();
        ASKED.clear();
        PALE.clear();
        WITHERED.clear();
        ENDS.clear();
        SHOWN.clear();
        NOT_THEIR_DEATH.clear();
    }
}
