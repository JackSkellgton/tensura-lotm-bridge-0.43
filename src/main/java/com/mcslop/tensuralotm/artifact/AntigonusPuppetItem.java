package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.link.LordOfMysteries;
import com.mcslop.tensuralotm.link.PowerLadder;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Antigonus Family Puppet (LOTM wiki): 2-049, a Grade 2 Sealed Artifact of the Fool pathway. A jointed doll in strips of oily cloth, its face
 * painted like a clown's.
 * <p>
 * Out of its case, in a hand or set down, it picks somebody within five blocks from time to time, those shaped like people first, and the closer
 * they are the likelier. Their body and their mind go slow, as if they danced like a robot; then they do not move at all; then it plays them. Alone
 * nobody gets out of it: somebody else has to tap them (right click). It takes one at a time and does not go for the same one again soon.
 * <p>
 * A monster it plays fights other monsters. A player cannot act, walks towards it in jerks, and their mind frays. Saints are only slowed, true
 * gods it leaves alone, and it never picked Klein: who owns the Sefirah Castle is safe from it.
 * <p>
 * The downside: it does not care who set it down. Left out too long it goes berserk and takes two at a time, until it has rested in a pack.
 */
public class AntigonusPuppetItem extends Item {
    public static final double REACH = 5;
    private static final double THREADS_REACH = 32;
    private static final String AWAKE = "tensuralotm_awake", CAUSE = "antigonus_puppet";
    private static final int RED = 0xc8434a;

    public AntigonusPuppetItem(Properties properties) {
        super(properties);
    }

    // ---- how long it has been out -----------------------------------------------------------------------------------------------
    public static int awake(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getInt(AWAKE);
    }

    private static void setAwake(ItemStack stack, int seconds) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (seconds > 0) tag.putInt(AWAKE, seconds);
            else tag.remove(AWAKE);
        });
    }

    public static boolean berserk(ItemStack stack) {
        int from = BridgeConfig.PUPPET_BERSERK_SECONDS.get();
        return from > 0 && awake(stack) >= from;
    }

    /** In its case it calms down, twice as fast as it woke. */
    private static void rest(ItemStack stack, int seconds) {
        int awake = awake(stack);
        if (awake > 0) setAwake(stack, Math.max(0, awake - seconds));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || before.getItem() != after.getItem();
    }

    public static ItemStack held(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof AntigonusPuppetItem) return p.getItemInHand(hand);
        return ItemStack.EMPTY;
    }

    public static ItemStack find(Player p) {
        ItemStack held = held(p);
        if (!held.isEmpty()) return held;
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof AntigonusPuppetItem) return s;
        return ItemStack.EMPTY;
    }

    // ---- setting it down --------------------------------------------------------------------------------------------------------
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        return setDown(sp, stack) == null ? InteractionResultHolder.fail(stack) : InteractionResultHolder.success(player.getItemInHand(hand));
    }

    private static void say(LivingEntity who, String key, Object... with) {
        if (who instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("tensuralotm.antigonus_puppet." + key, with).withColor(RED), true);
    }

    /** Sets it down where the player looks, its face towards them. */
    @Nullable
    public static Doll setDown(ServerPlayer p, ItemStack stack) {
        if (!(stack.getItem() instanceof AntigonusPuppetItem) || stage(p) >= 1) return null;
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), to = eye.add(p.getLookAngle().scale(3.5));
        HitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation().subtract(p.getLookAngle().scale(0.3));
        HitResult ground = level.clip(new ClipContext(at, at.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (ground.getType() != HitResult.Type.MISS) at = ground.getLocation();
        Doll doll = new Doll(ArtifactItems.DOLL.get(), level);
        doll.moveTo(at.x, at.y + 0.01, at.z, yawTo(at, p.position()), 0);
        if (!level.noCollision(doll)) doll.moveTo(p.getX(), p.getY() + 0.01, p.getZ(), p.getYRot() + 180, 0);
        doll.stack = stack.split(1);
        doll.owner = p.getUUID();
        level.addFreshEntity(doll);
        level.playSound(null, doll.getX(), doll.getY(), doll.getZ(), ModSounds.PUPPET_DOWN.get(), SoundSource.PLAYERS, 0.9f, 1f);
        say(p, "set_down");
        return doll;
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
    }

    // ---- whom it holds ----------------------------------------------------------------------------------------------------------
    /** Somebody in its threads, and how many seconds already. */
    private static final class Caught {
        final LivingEntity who;
        final Entity source;
        @Nullable
        final UUID owner;
        int seconds;

        Caught(LivingEntity who, Entity source, @Nullable UUID owner) {
            this.who = who;
            this.source = source;
            this.owner = owner;
        }
    }

    private static final Map<UUID, Caught> CAUGHT = new ConcurrentHashMap<>();
    /** Until when it leaves somebody alone, and when a puppet picks again. */
    private static final Map<UUID, Long> SPARED = new ConcurrentHashMap<>(), NEXT = new ConcurrentHashMap<>();

    /** -1 free, 0 slowed, 1 held still, 2 played. */
    public static int stage(Entity e) {
        Caught c = CAUGHT.get(e.getUUID());
        if (c == null || c.who != e) return -1;
        return Math.min(PowerLadder.equivalentSequence(c.who) > 4 ? 2 : 0, c.seconds / Math.max(1, BridgeConfig.PUPPET_STAGE_SECONDS.get()));
    }

    private static List<LivingEntity> heldBy(Entity source) {
        List<LivingEntity> out = new ArrayList<>();
        for (Caught c : CAUGHT.values()) if (c.source == source) out.add(c.who);
        return out;
    }

    /** Something that stands on two legs. */
    public static boolean humanoid(LivingEntity e) {
        return e instanceof Player || e.getBbHeight() >= 1.2f && e.getBbHeight() >= e.getBbWidth() * 1.9f;
    }

    private static boolean eligible(LivingEntity e, Entity source, @Nullable UUID owner, long now) {
        if (!e.isAlive() || e instanceof ArmorStand || e.isInvulnerable() || CAUGHT.containsKey(e.getUUID()) || SPARED.getOrDefault(e.getUUID(), 0L) > now) return false;
        if (e.distanceTo(source) > REACH || PowerLadder.equivalentSequence(e) <= 0) return false;
        if (!(e instanceof Player p)) return true;
        if (p.isCreative() || p.isSpectator() || p instanceof ServerPlayer sp && LordOfMysteries.ownsCastle(sp)) return false;
        if (p.getUUID().equals(owner)) return true;
        Player set = owner == null ? null : p.level().getPlayerByUUID(owner);
        return set != null ? set.canHarmPlayer(p) : p.getServer() != null && p.getServer().isPvpAllowed();
    }

    /** Whom it would take now, or nobody. */
    @Nullable
    public static LivingEntity choose(Entity source, @Nullable UUID owner) {
        long now = source.level().getGameTime();
        List<LivingEntity> near = source.level().getEntitiesOfClass(LivingEntity.class, source.getBoundingBox().inflate(REACH), e -> eligible(e, source, owner, now));
        List<LivingEntity> pool = near.stream().filter(AntigonusPuppetItem::humanoid).toList();
        if (pool.isEmpty()) pool = near;
        if (pool.isEmpty()) return null;
        double[] weight = new double[pool.size()];
        double all = 0;
        for (int i = 0; i < weight.length; i++) {
            LivingEntity e = pool.get(i);
            weight[i] = 1 / (0.6 + e.distanceTo(source)) * (e == source ? 0.4 : 1) * (BeyonderData.isBeyonder(e) && "fool".equals(BeyonderData.getPathway(e)) ? 0.5 : 1);
            all += weight[i];
        }
        double roll = source.level().getRandom().nextDouble() * all;
        for (int i = 0; i < weight.length; i++) if ((roll -= weight[i]) <= 0) return pool.get(i);
        return pool.getLast();
    }

    /** Its threads go round somebody. */
    public static void take(LivingEntity who, Entity source, @Nullable UUID owner) {
        Caught c = new Caught(who, source, owner);
        CAUGHT.put(who.getUUID(), c);
        who.level().playSound(null, who.getX(), who.getY(), who.getZ(), ModSounds.PUPPET_THREADS.get(), SoundSource.PLAYERS, 0.9f, 1f);
        say(who, "stage.0");
        bind(c, 0);
        show(source);
    }

    /** Lets somebody go. by: who tapped them, or null when the puppet is gone or had enough. */
    public static boolean free(LivingEntity who, @Nullable Entity by) {
        Caught c = CAUGHT.remove(who.getUUID());
        if (c == null) return false;
        who.removeEffect(ArtifactItems.PUPPET_STRINGS);
        who.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).enableAbilityUsage(CAUSE);
        SPARED.put(who.getUUID(), who.level().getGameTime() + 900);
        if (who instanceof Mob m) m.setTarget(null);
        if (by == null) say(who, "let_go");
        else {
            say(who, "tapped", by.getDisplayName());
            who.level().playSound(null, who.getX(), who.getY(), who.getZ(), ModSounds.PUPPET_SNAP.get(), SoundSource.PLAYERS, 0.8f, 1f);
            if (by instanceof LivingEntity l && l != who) say(l, "you_tapped", who.getDisplayName());
        }
        show(c.source);
        return true;
    }

    private static void show(Entity source) {
        List<LivingEntity> held = heldBy(source);
        if (held.isEmpty()) ArtifactFx.end(source, ArtifactFx.Kind.STRINGS);
        else ArtifactFx.show(source, ArtifactFx.Kind.STRINGS, 40, 0, held);
    }

    /** What its threads do for the next second. A monster it plays has to be able to walk. */
    private static void bind(Caught c, int stage) {
        LivingEntity who = c.who;
        boolean plays = stage >= 2 && who instanceof Mob;
        if (plays && who.hasEffect(ArtifactItems.PUPPET_STRINGS) && who.getEffect(ArtifactItems.PUPPET_STRINGS).getAmplifier() > 0) who.removeEffect(ArtifactItems.PUPPET_STRINGS);
        who.addEffect(new MobEffectInstance(ArtifactItems.PUPPET_STRINGS, 30, plays ? 0 : stage, false, false, true));
        if (stage < 1) return;
        who.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).disableAbilityUsageForTime(CAUSE, 30, who);
        if (who.isPassenger()) who.stopRiding();
        if (who instanceof Mob m && !plays) {
            m.getNavigation().stop();
            m.setTarget(null);
        }
    }

    /** One second in its threads. */
    public static void second(LivingEntity who) {
        Caught c = CAUGHT.get(who.getUUID());
        if (c == null || !(who.level() instanceof ServerLevel level)) return;
        int before = stage(who);
        c.seconds++;
        boolean saint = PowerLadder.equivalentSequence(who) <= 4;
        if (c.seconds >= (saint ? 10 : BridgeConfig.PUPPET_HOLD_SECONDS.get() * (who instanceof Player ? 1 : 2))) {
            free(who, null);
            return;
        }
        int stage = stage(who);
        if (stage > before) {
            say(who, "stage." + stage);
            level.playSound(null, who.getX(), who.getY(), who.getZ(), ModSounds.PUPPET_THREADS.get(), SoundSource.PLAYERS, 0.7f, stage == 2 ? 0.75f : 0.9f);
        }
        bind(c, stage);
        for (LivingEntity friend : level.getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(2.5))) {          // one of its own walks into it
            if (friend == who || friend instanceof Player || CAUGHT.containsKey(friend.getUUID())) continue;
            boolean cares = friend.getType() == who.getType() || friend.isAlliedTo(who) || friend instanceof OwnableEntity o && who.getUUID().equals(o.getOwnerUUID());
            if (cares && level.random.nextFloat() < 0.08f) {
                free(who, friend);
                return;
            }
        }
        if (stage < 2) return;
        if (who instanceof Mob m) play(level, c, m);
        else if (who instanceof ServerPlayer p) {
            if (c.seconds % 3 == 0) p.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSyncIgnoreSequence(-0.03f, p);
            Vec3 way = c.source.position().subtract(p.position());
            if (c.source != p && way.horizontalDistanceSqr() > 4) {
                way = new Vec3(way.x, 0, way.z).normalize().scale(0.28);
                p.setDeltaMovement(way.x, 0.12, way.z);
                p.hurtMarked = true;
            }
        }
    }

    /** It plays a monster: against other monsters. */
    private static void play(ServerLevel level, Caught c, Mob m) {
        LivingEntity prey = m.getTarget();
        if (prey == null || !prey.isAlive() || !prey(c, prey) || prey.distanceTo(m) > 18) {
            prey = null;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, m.getBoundingBox().inflate(16), e -> e.isAlive() && prey(c, e))) {
                if (prey == null || e.distanceToSqr(m) < prey.distanceToSqr(m)) prey = e;
            }
            m.setTarget(prey);
        }
        if (prey == null) return;
        m.getNavigation().moveTo(prey, 1.6);
        if (c.seconds % 2 == 0 && m.distanceTo(prey) < m.getBbWidth() + prey.getBbWidth() + 1.2) {        // whether it knows how to fight or not
            m.swing(InteractionHand.MAIN_HAND);
            prey.hurt(level.damageSources().mobAttack(m), (float) Math.max(3, m.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 0 : m.getAttributeValue(Attributes.ATTACK_DAMAGE)));
        }
    }

    private static boolean prey(Caught c, LivingEntity e) {
        return e instanceof Enemy && e != c.who && !CAUGHT.containsKey(e.getUUID()) && !(e instanceof OwnableEntity o && c.owner != null && c.owner.equals(o.getOwnerUUID()));
    }

    /** One second of a puppet that is out: in somebody's hand (source is that player) or sitting somewhere. */
    public static void second(Entity source, ItemStack stack, @Nullable UUID owner) {
        if (!(source.level() instanceof ServerLevel level)) return;
        boolean before = berserk(stack);
        setAwake(stack, awake(stack) + 1);
        boolean berserk = berserk(stack);
        if (berserk && !before) {
            level.playSound(null, source.getX(), source.getY(), source.getZ(), ModSounds.PUPPET_BERSERK.get(), SoundSource.PLAYERS, 1.2f, 1f);
            for (ServerPlayer p : level.players()) if (p.distanceTo(source) < 24) say(p, "berserk");
        }
        long now = level.getGameTime(), next = NEXT.computeIfAbsent(source.getUUID(), k -> now + 60);
        if (next > now + 400) NEXT.put(source.getUUID(), next = now + 60);                       // another world, another clock
        if (now < next || heldBy(source).size() >= (berserk ? 2 : 1)) return;
        LivingEntity who = choose(source, owner);
        NEXT.put(source.getUUID(), now + (who == null ? 40 : berserk ? 60 : 120) + level.random.nextInt(60));
        if (who != null) take(who, source, owner);
    }

    /** Whether its threads can still reach. Whoever holds it cannot simply put it away once it has them. */
    private static boolean holds(Caught c) {
        if (!c.who.isAlive() || c.who.isRemoved() || c.source.isRemoved() || c.who.level() != c.source.level() || c.who.distanceTo(c.source) > THREADS_REACH) return false;
        return c.source instanceof Doll || c.source == c.who || c.source instanceof Player p && !held(p).isEmpty();
    }

    // ---- events -----------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 20 != 0) return;
        if (SPARED.size() > 256) SPARED.clear();
        if (NEXT.size() > 256) NEXT.clear();
        for (Caught c : CAUGHT.values()) {
            if (!holds(c)) free(c.who, null);
            else second(c.who);
            if (CAUGHT.containsKey(c.who.getUUID())) show(c.source);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        CAUGHT.clear();
        SPARED.clear();
        NEXT.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive() || p.isSpectator()) return;
        ItemStack out = held(p);
        if (!out.isEmpty()) second(p, out, p.getUUID());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s != out && s.getItem() instanceof AntigonusPuppetItem) rest(s, 2);
        }
    }

    /** The tap that frees somebody, and nothing for hands that are not one's own any more. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTouch(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide()) return;
        if (stage(e.getEntity()) >= 1) e.setCanceled(true);
        else if (e.getTarget() instanceof LivingEntity who && stage(who) >= 0 && free(who, e.getEntity())) {
            e.getEntity().swing(e.getHand(), true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItem(PlayerInteractEvent.RightClickItem e) {
        if (stage(e.getEntity()) >= 1) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlock(PlayerInteractEvent.RightClickBlock e) {
        if (stage(e.getEntity()) >= 1) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDig(PlayerInteractEvent.LeftClickBlock e) {
        if (stage(e.getEntity()) >= 1) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent e) {
        if (stage(e.getEntity()) >= 1) e.setCanceled(true);
    }

    /** Who cannot lift an arm does not hit anybody; who is played hits whom it is played against. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent e) {
        if (CAUGHT.isEmpty() || !(e.getSource().getDirectEntity() instanceof LivingEntity by)) return;
        Caught c = CAUGHT.get(by.getUUID());
        if (c == null || e.getEntity() == by) return;
        int stage = stage(by);
        if (stage == 1 || stage == 2 && !(by instanceof Mob && prey(c, e.getEntity()))) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTarget(LivingChangeTargetEvent e) {
        Caught c = CAUGHT.isEmpty() ? null : CAUGHT.get(e.getEntity().getUUID());
        LivingEntity to = e.getNewAboutToBeSetTarget();
        if (c == null || to == null) return;
        int stage = stage(e.getEntity());
        if (stage == 1 || stage == 2 && !prey(c, to)) e.setCanceled(true);
    }

    // ---- as an item -------------------------------------------------------------------------------------------------------------
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide() && entity.tickCount % 20 == 0) rest(stack, 2);
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.antigonus_puppet.grade").withColor(RED));
        lines.add(Component.translatable("tensuralotm.antigonus_puppet." + (berserk(stack) ? "is_berserk" : awake(stack) > 0 ? "is_awake" : "is_calm"))
                .withStyle(berserk(stack) ? ChatFormatting.RED : ChatFormatting.GRAY));
        for (String k : new String[]{"use", "what", "tap"}) lines.add(Component.translatable("tensuralotm.antigonus_puppet." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.antigonus_puppet.price").withStyle(ChatFormatting.DARK_PURPLE));
    }

    // ---- sitting somewhere ------------------------------------------------------------------------------------------------------
    /** The puppet set down. Its head turns to whoever it has, or may take next. A right click picks it up. */
    public static class Doll extends Entity {
        private static final EntityDataAccessor<Integer> LOOKS_AT = SynchedEntityData.defineId(Doll.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Boolean> WILD = SynchedEntityData.defineId(Doll.class, EntityDataSerializers.BOOLEAN);
        private ItemStack stack = ItemStack.EMPTY;
        @Nullable
        private UUID owner;
        /** Client side: where its head is turned. */
        public float headYaw, headYawO;

        public Doll(EntityType<? extends Doll> type, Level level) {
            super(type, level);
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            builder.define(LOOKS_AT, -1).define(WILD, false);
        }

        @Nullable
        public Entity looksAt() {
            int id = entityData.get(LOOKS_AT);
            return id < 0 ? null : level().getEntity(id);
        }

        public boolean wild() {
            return entityData.get(WILD);
        }

        public ItemStack stack() {
            return stack.isEmpty() ? new ItemStack(ArtifactItems.ANTIGONUS_PUPPET.get()) : stack;
        }

        @Override
        public void tick() {
            super.tick();
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x * 0.6, onGround() ? 0 : isInWater() ? -0.03 : v.y - 0.06, v.z * 0.6);
            move(MoverType.SELF, getDeltaMovement());
            if (level().isClientSide()) {
                headYawO = headYaw;
                Entity at = looksAt();
                float to = at == null ? 0 : Mth.wrapDegrees(yawTo(position(), at.position()) - getYRot());
                if (tickCount % 9 < 2) headYaw += Mth.clamp(to - headYaw, -38, 38);      // in jerks
                return;
            }
            if (tickCount % 20 != 0) return;
            if (stack.isEmpty()) stack = stack();
            second(this, stack, owner);
            entityData.set(WILD, berserk(stack));
            List<LivingEntity> held = heldBy(this);
            if (!held.isEmpty()) entityData.set(LOOKS_AT, held.get(random.nextInt(held.size())).getId());
            else if (random.nextInt(3) == 0) {
                LivingEntity next = choose(this, owner);
                entityData.set(LOOKS_AT, next == null ? -1 : next.getId());
            }
        }

        @Override
        public InteractionResult interact(Player player, InteractionHand hand) {
            if (level().isClientSide()) return InteractionResult.SUCCESS;
            return stage(player) < 1 && pickUp(player) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }

        /** Back into its case, and everybody it had is free. */
        public boolean pickUp(Player player) {
            if (isRemoved()) return false;
            for (LivingEntity who : heldBy(this)) free(who, player);
            ItemStack back = stack();
            stack = ItemStack.EMPTY;
            discard();
            if (!player.getInventory().add(back)) player.drop(back, false);
            level().playSound(null, getX(), getY(), getZ(), ModSounds.PUPPET_DOWN.get(), SoundSource.PLAYERS, 0.8f, 1.15f);
            say(player, "picked_up");
            return true;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return false;                                               // nobody has managed to break it
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public ItemStack getPickResult() {
            return new ItemStack(ArtifactItems.ANTIGONUS_PUPPET.get());
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
            if (owner != null) tag.putUUID("Owner", owner);
            tag.put("Item", stack().save(registryAccess()));
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
            owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
            stack = ItemStack.parseOptional(registryAccess(), tag.getCompound("Item"));
        }
    }
}
