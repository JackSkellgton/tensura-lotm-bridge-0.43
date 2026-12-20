package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.link.PowerLadder;
import com.mcslop.tensuralotm.link.SignaturePowers;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The Spirit Medium's Mirror (LOTM wiki): 3-0217, a Grade 3 Sealed Artifact of the Death pathway. A mirror with three small cracks, its back plated
 * with mercury. Whoever looks into it meets a danger, and it is never the same: what is in the glass deals with the one who looked first. The worst
 * is to see oneself, which is how the Spirit Medium it belonged to died.
 * <p>
 * Use holds it up to whoever you look at; sneak + use looks into it yourself. Pale hands come out of the ground and hold on, shrouded things step
 * out and hunt, a sight frays the mind, or the flesh withers. Rarely their own reflection walks out of it.
 * <p>
 * The downside: it does not care who looks, and whoever holds it up may catch a glimpse. What came out goes for anybody near once the one who looked
 * is dead. It is kept in absolute darkness, for there is nothing to see in it then.
 */
public class SpiritMirrorItem extends Item {
    private static final int REACH = 12;
    private static final int PALE = 0xa9b4c4;

    /** What somebody sees in it, and how often. */
    public enum Danger {
        HANDS(30), SHADES(28), DREAD(22), DECAY(14), SELF(6);

        private final int weight;

        Danger(int weight) {
            this.weight = weight;
        }

        /** A glimpse out of the corner of an eye calls nothing out of it. */
        static Danger roll(RandomSource random, boolean glimpse) {
            int roll = random.nextInt(glimpse ? HANDS.weight + DREAD.weight + DECAY.weight : 100);
            for (Danger d : values()) if (!(glimpse && (d == SHADES || d == SELF)) && (roll -= d.weight) < 0) return d;
            return DREAD;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public SpiritMirrorItem(Properties properties) {
        super(properties);
    }

    public static ItemStack find(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof SpiritMirrorItem) return p.getItemInHand(hand);
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof SpiritMirrorItem) return s;
        return ItemStack.EMPTY;
    }

    private static void say(LivingEntity who, String key, Object... with) {
        if (who instanceof ServerPlayer p) p.displayClientMessage(Component.translatable("tensuralotm.spirit_mirror." + key, with).withColor(PALE), true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.consume(stack);
        return hold(sp, sp.isShiftKeyDown()) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    /** Holds it up to whoever the player looks at, or to their own face. */
    public static boolean hold(ServerPlayer p, boolean self) {
        Item mirror = ArtifactItems.SPIRIT_MIRROR.get();
        if (p.getCooldowns().isOnCooldown(mirror) || AntigonusPuppetItem.stage(p) >= 1) return false;
        ServerLevel level = p.serverLevel();
        if (level.getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition())) <= 0) {
            say(p, "dark");
            return false;
        }
        LivingEntity t = self ? p : AbilityUtil.getTargetEntity(p, REACH, 1.2f);
        if (t == null || !self && !mayShow(p, t)) {
            say(p, "nobody");
            return false;
        }
        if (t instanceof Player && t != p && t.getLookAngle().dot(p.getEyePosition().subtract(t.getEyePosition()).normalize()) < 0.2) {
            say(p, "looks_away", t.getDisplayName());
            return false;
        }
        p.getCooldowns().addCooldown(mirror, self ? 60 : 160);
        Danger d = Danger.roll(level.random, false);
        look(p, t, d);
        if (!self) {
            say(p, "shown." + d.key(), t.getDisplayName());
            if (!p.isCreative() && level.random.nextDouble() < BridgeConfig.MIRROR_GLIMPSE.get()) {
                look(p, p, Danger.roll(level.random, true));
                say(p, "glimpse");
            }
        }
        return true;
    }

    private static boolean mayShow(ServerPlayer p, LivingEntity t) {
        if (t == p || !t.isAlive() || t instanceof Shade || t.isAlliedTo(p)) return false;
        if (t instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())) return false;
        return !(t instanceof Player other) || !other.isCreative() && !other.isSpectator() && p.canHarmPlayer(other);
    }

    /** How much of it reaches this being: all of it below a Saint, next to nothing for an angel, nothing for a god. */
    public static double reach(LivingEntity t) {
        int rank = PowerLadder.equivalentSequence(t);
        return (rank >= 5 ? 1 : rank >= 3 ? 0.4 : rank >= 1 ? 0.12 : 0) * BridgeConfig.MIRROR_POWER.get();
    }

    /** Somebody looks into it. */
    public static void look(ServerPlayer holder, LivingEntity t, Danger danger) {
        ServerLevel level = holder.serverLevel();
        double power = reach(t);
        ArtifactFx.show(holder, ArtifactFx.Kind.GLANCE, 34, danger.ordinal(), List.of(t));
        level.playSound(null, t.getX(), t.getEyeY(), t.getZ(), ModSounds.MIRROR_LOOK.get(), SoundSource.PLAYERS, 1f, 1f);
        if (power <= 0) {
            say(t, "nothing");
            return;
        }
        say(t, "seen." + danger.key());
        LivingEntity by = t == holder ? null : holder;
        switch (danger) {
            case HANDS -> {
                int ticks = (int) (140 * Math.min(1, power));
                t.addEffect(new MobEffectInstance(ArtifactItems.PALE_HANDS, ticks, 0, false, false, true), by);
                if (t.isPassenger()) t.stopRiding();
                ArtifactFx.show(t, ArtifactFx.Kind.HANDS, ticks, 0, List.of());
                level.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.2f, 0.6f);
            }
            case SHADES -> {
                for (int i = 0; i < 2; i++) Shade.step(level, t, false, power, i);
            }
            case DREAD -> {
                t.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, false, false, true), by);
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2, false, false, true), by);
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1, false, false, true), by);
                if (t instanceof ServerPlayer p) {
                    p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 140, 0, false, false, true));
                    p.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSyncIgnoreSequence((float) (-0.15 * power), p);
                } else {
                    if (t instanceof Mob m) m.setTarget(null);
                    SignaturePowers.strike(by, t, (float) (t.getMaxHealth() * 0.10 * power));
                }
                level.sendParticles(ParticleTypes.SCULK_SOUL, t.getX(), t.getEyeY(), t.getZ(), 14, 0.4, 0.4, 0.4, 0.02);
            }
            case DECAY -> {
                t.addEffect(new MobEffectInstance(MobEffects.WITHER, 160, 1, false, false, true), by);
                t.addEffect(new MobEffectInstance(MobEffects.HUNGER, 300, 1, false, false, true), by);
                SignaturePowers.strike(by, t, (float) (t.getMaxHealth() * 0.15 * power));
                level.sendParticles(ParticleTypes.ASH, t.getX(), t.getY() + t.getBbHeight() / 2, t.getZ(), 60, 0.4, 0.6, 0.4, 0.02);
                level.sendParticles(ParticleTypes.SMOKE, t.getX(), t.getY() + t.getBbHeight() / 2, t.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
            }
            case SELF -> Shade.step(level, t, true, power, 0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.spirit_mirror.grade").withColor(PALE));
        for (String k : new String[]{"use", "self", "what"}) lines.add(Component.translatable("tensuralotm.spirit_mirror." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.spirit_mirror.price").withStyle(ChatFormatting.DARK_PURPLE));
    }

    // ---- what comes out of it -----------------------------------------------------------------------------------------------------
    /** Something out of the glass: a thing under a dark red shroud, or the one who looked. It stays for a minute. */
    public static class Shade extends Monster {
        public static final int STAYS = 1200;
        /** This one does not fade after its minute. */
        private boolean stays;
        private static final EntityDataAccessor<Integer> LOOKER = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Boolean> REFLECTION = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.BOOLEAN);

        public Shade(EntityType<? extends Shade> type, Level level) {
            super(type, level);
            xpReward = 0;
        }

        public static AttributeSupplier.Builder attributes() {
            return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.MOVEMENT_SPEED, 0.30)
                    .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
        }

        /** One of them steps out near whoever looked. */
        public static Shade step(ServerLevel level, LivingEntity looker, boolean reflection, double power, int which) {
            Shade s = new Shade(ArtifactItems.SHADE.get(), level);
            s.entityData.set(LOOKER, looker.getId());
            s.entityData.set(REFLECTION, reflection);
            float life = looker.getMaxHealth();
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(16, life * (reflection ? 0.6 : 0.3)));
            s.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Math.max(reflection ? 5 : 3, life * (reflection ? 0.14 : 0.07)) * Math.min(1, power + 0.1));
            if (reflection) s.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.34);
            s.setHealth(s.getMaxHealth());
            Vec3 look = Vec3.directionFromRotation(0, looker.getYRot()), side = new Vec3(-look.z, 0, look.x);
            boolean free = false;
            for (double far = 2.6; far > 0.4 && !free; far -= 0.5) {                        // before them, or to their side; not in a wall
                Vec3 at = looker.position().add(reflection ? look.scale(far) : side.scale(which == 0 ? far : -far).add(look.scale(far * 0.6)));
                s.moveTo(at.x, at.y, at.z, looker.getYRot() + 180, 0);
                free = level.noCollision(s);
            }
            if (!free) s.moveTo(looker.getX(), looker.getY(), looker.getZ(), looker.getYRot() + 180, 0);
            s.yBodyRot = s.yHeadRot = s.getYRot();
            level.addFreshEntity(s);
            s.setTarget(looker);
            level.playSound(null, s.getX(), s.getY(), s.getZ(), ModSounds.MIRROR_STEP.get(), SoundSource.HOSTILE, 1f, reflection ? 0.8f : 1f);
            level.sendParticles(ParticleTypes.SOUL, s.getX(), s.getY() + 0.6, s.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
            return s;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(LOOKER, -1).define(REFLECTION, false);
        }

        @Nullable
        public LivingEntity looker() {
            return level().getEntity(entityData.get(LOOKER)) instanceof LivingEntity e ? e : null;
        }

        public boolean reflection() {
            return entityData.get(REFLECTION);
        }

        /** Dead, gone, or never to be had. */
        private static boolean done(@Nullable LivingEntity looker) {
            return looker == null || !looker.isAlive() || looker instanceof Player p && (p.isCreative() || p.isSpectator());
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1, true));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, e -> !(e instanceof Shade) && done(looker())));
        }

        @Override
        public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel level)) return;
            LivingEntity looker = looker();
            if (tickCount % 10 == 0 && !done(looker) && getTarget() != looker) setTarget(looker);      // the one who looked comes first
            if (tickCount % 6 == 0 && !reflection()) level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.1, getZ(), 2, 0.3, 0.05, 0.3, 0.005);
            if (tickCount >= STAYS && !stays) fade(level);
        }

        /** It is there until somebody breaks it. */
        public void stay() {
            stays = true;
            setPersistenceRequired();
        }

        @Override
        public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putBoolean("stays", stays);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            stays = tag.getBoolean("stays");
        }

        private void fade(ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 16, 0.3, 0.7, 0.3, 0.03);
            level.playSound(null, blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 1f, 0.8f);
            discard();
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            boolean hit = super.doHurtTarget(target);
            if (hit && target instanceof ServerPlayer p) p.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSyncIgnoreSequence(reflection() ? -0.03f : -0.015f, p);
            return hit;
        }

        @Override
        public void die(DamageSource source) {
            super.die(source);
            if (level() instanceof ServerLevel level && isDeadOrDying()) {
                level.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1f, 0.6f);
                fade(level);                                                // nothing of it is left to lie there
            }
        }

        @Override
        protected boolean shouldDropLoot() {
            return false;
        }

        @Override
        protected boolean shouldDespawnInPeaceful() {
            return false;
        }

        @Override
        public boolean removeWhenFarAway(double distance) {
            return false;
        }

        @Override
        protected SoundEvent getHurtSound(DamageSource source) {
            return SoundEvents.SOUL_ESCAPE.value();
        }

        @Override
        protected SoundEvent getDeathSound() {
            return SoundEvents.SOUL_ESCAPE.value();
        }
    }
}
