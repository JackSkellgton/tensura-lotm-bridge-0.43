package com.mcslop.tensuralotm.lostcontrol;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.NpcScaling;
import com.mcslop.tensuralotm.link.PowerLadder;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.TransformationComponent;
import de.jakob.lotm.beyonders.abilities.common.MythicalCreatureFormAbility;
import de.jakob.lotm.beyonders.abilities.demoness.passives.RulerOfMirrorWorldAbility;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.data.PathwayInfos;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.FxHandler;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * What is left of a Beyonder who lost control: their body, their pathway's abilities and their characteristic, and
 * nobody inside. Sequence 9-5 is a human body in the shape of its Mutation, with an attack of its own; a demigod (Sequence 4 and up)
 * takes the creature form LOTMCraft has for its pathway. It stands on Tensura's power ladder with the EP of its rank,
 * fights with LOTM's Beyonder AI plus two attacks of its own, and carries the characteristic until it is put down.
 */
public class LostControlEntity extends BeyonderNPCEntity {
    /** Ticks the body takes to rise; it can neither act nor be hurt meanwhile. */
    public static final int RISE_TICKS = 60;
    /** From this moment of the rise a demigod shows its creature form. */
    public static final int FORM_AT = 44;
    /** Skin name for a body whose look is not known. */
    public static final String FACELESS = "tensuralotm_faceless";
    private static final byte EVENT_SHRIEK = 90, EVENT_LASH = 91, EVENT_OWN = 92;
    private static final int SHRIEK_WINDUP = 16, LASH_WINDUP = 9;

    private static final ResourceLocation BOSS_HEALTH = TensuraLotm.id("lost_control_health");
    private static final ResourceLocation BOSS_DAMAGE = TensuraLotm.id("lost_control_damage");
    private static final ResourceLocation FRENZY_SPEED = TensuraLotm.id("lost_control_frenzy");
    private static final ResourceLocation SHAPE_SPEED = TensuraLotm.id("lost_control_shape");
    private static final ResourceLocation LOTM_FORM_SCALE = ResourceLocation.fromNamespaceAndPath("lotmcraft", "mythical_creature_form");

    private static final EntityDataAccessor<String> VICTIM = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> FORM = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> RISE = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MUTATION = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FRENZIED = SynchedEntityData.defineId(LostControlEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private ItemStack characteristic = ItemStack.EMPTY;
    private boolean settled;
    private int shriekCooldown = 120, lashCooldown = 40, shriekWindup, lashWindup;
    /** Client: tick of the last shriek and lash, for the animation. */
    public int shriekStart = -1000, lashStart = -1000, ownStart = -1000;
    /** The attack of its shape: ticks until the next, how far into this one, 0 for none, and where it was aimed. */
    private int ownCooldown = 60, ownTick;
    private Vec3 ownAim = Vec3.ZERO;

    public LostControlEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level, true, RANDOM_SKIN, "", 10, false, false);
    }

    public LostControlEntity(Level level, String pathway, int sequence, String skin) {
        super(LostControl.LOST_CONTROL.get(), level, true, skin, pathway, sequence, false, false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.@NotNull Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VICTIM, "");
        builder.define(FORM, "");
        builder.define(RISE, 0);
        builder.define(RANK, 9);
        builder.define(COLOR, 0x8A1C2C);
        builder.define(FRENZIED, false);
        builder.define(MUTATION, 0);
    }

    public Mutation mutation() {
        return Mutation.values()[Math.clamp(entityData.get(MUTATION), 0, Mutation.values().length - 1)];
    }

    /** Ticks the attack of its shape lasts. */
    public int ownLength() {
        return switch (mutation()) {
            case EYES -> 80;
            case BEAST -> 40;
            case BLOOM -> 70;
            case HOLLOW -> 18;
            default -> 30;
        };
    }

    @Override
    protected @NotNull EntityDimensions getDefaultDimensions(@NotNull Pose pose) {
        return mutation() == Mutation.LIMBS ? super.getDefaultDimensions(pose) : mutation().size;
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MUTATION.equals(key)) refreshDimensions();
    }

    // ---- who it was -------------------------------------------------------------------------------------------------
    public void setVictim(String name) {
        entityData.set(VICTIM, name);
    }

    public String victim() {
        return entityData.get(VICTIM);
    }

    /** The creature form it takes as a demigod, "" for a twisted human body. */
    public String form() {
        return entityData.get(FORM);
    }

    public int rank() {
        return entityData.get(RANK);
    }

    public int color() {
        return entityData.get(COLOR);
    }

    public boolean frenzied() {
        return entityData.get(FRENZIED);
    }

    /** 0 while it lies there, 1 when it stands. */
    public float rise(float partialTick) {
        int r = entityData.get(RISE);
        if (r >= RISE_TICKS) return 1f;
        return Math.min(1f, (level().isClientSide ? Mth.lerp(partialTick, seenOld, seen) : r + partialTick) / RISE_TICKS);
    }

    /** On the client: follows {@link #RISE} smoothly, however slowly it climbs. */
    private float seen, seenOld;
    private boolean slow;

    /** Whoever it was watches it (link/Cutscenes): it takes {@link com.mcslop.tensuralotm.link.Cutscenes#LOST_STANDS} ticks instead. */
    public void riseSlowly() {
        slow = true;
    }

    public boolean rising() {
        return entityData.get(RISE) < RISE_TICKS;
    }

    public boolean showsForm() {
        return !form().isEmpty() && entityData.get(RISE) >= FORM_AT;
    }

    public void setCharacteristic(ItemStack stack) {
        characteristic = stack.copy();
    }

    public ItemStack characteristic() {
        return characteristic;
    }

    /** The characteristic of its own pathway and Sequence, for a body that held none to take over. */
    public void growCharacteristic() {
        BeyonderCharacteristicItem item = BeyonderCharacteristicItemHandler.selectCharacteristicOfPathwayAndSequence(
                BeyonderData.getPathway(this), BeyonderData.getSequence(this));
        if (item != null) characteristic = new ItemStack(item);
    }

    @Override
    protected @NotNull Component getTypeName() {
        String victim = victim();
        return victim.isEmpty() ? super.getTypeName() : Component.translatable("entity.tensuralotm.lost_control.named", victim);
    }

    private Component title() {
        int seq = BeyonderData.getSequence(this);
        Component victim = victim().isEmpty() ? Component.translatable("entity.tensuralotm.lost_control.someone") : Component.literal(victim());
        return Component.translatable("tensuralotm.lost_control.bar", victim, seq, BeyonderData.getSequenceName(BeyonderData.getPathway(this), seq));
    }

    // ---- strength ---------------------------------------------------------------------------------------------------
    /** Once, on its first tick: the body, the stats of its rank on the power ladder, and Tensura EP. */
    private void settle() {
        settled = true;
        int seq = Math.clamp(BeyonderData.getSequence(this), 0, 9);
        String pathway = BeyonderData.getPathway(this);
        entityData.set(RANK, seq);
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        if (info != null) entityData.set(COLOR, info.color());
        if (seq <= 4) entityData.set(FORM, pathway.equals("door") && seq <= 2 ? "door_high" : pathway);
        if (!form().isEmpty()) MythicalCreatureFormAbility.addMobility(this, form());
        else if (BridgeConfig.LOST_CONTROL_VARIANTS.get()) entityData.set(MUTATION, Mutation.of(pathway).ordinal());

        AttributeInstance scale = getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(seq <= 4 ? 1.0 + MythicalCreatureFormAbility.formScale(pathway) : 1.1 + (9 - seq) * 0.1);
        NpcScaling.settle(this, seq);
        boost(Attributes.MAX_HEALTH, BOSS_HEALTH, BridgeConfig.LOST_CONTROL_HEALTH.get());
        boost(Attributes.ATTACK_DAMAGE, BOSS_DAMAGE, BridgeConfig.LOST_CONTROL_DAMAGE.get());
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && mutation().speed != 1.0) {
            speed.removeModifier(SHAPE_SPEED);
            speed.addPermanentModifier(new AttributeModifier(SHAPE_SPEED, mutation().speed - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance knock = getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knock != null) knock.setBaseValue(Math.min(1.0, 0.3 + (9 - seq) * 0.1));
        AttributeInstance follow = getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) follow.setBaseValue(48);
        setHealth(getMaxHealth());
        if (victim().isEmpty() && characteristic.isEmpty()) growCharacteristic();    // summoned, not risen from anyone

        var existence = TensuraStorages.getExistenceFrom(this);
        if (existence != null) {
            // the capacity first, or Tensura trims the EP back to what it gave this body for its health; through zero,
            // because Tensura rewards a capacity that merely grows with extra health and attack
            double ep = PowerLadder.epOfSequence(seq, false);
            EnergyHelper.setBaseMaxEP(this, 0);
            EnergyHelper.setBaseMaxEP(this, ep);
            existence.setEP(ep);
            existence.setNameable(false);                     // nobody is left in there to take a name
            existence.markDirty();
        }
    }

    private void boost(Holder<Attribute> attribute, ResourceLocation id, double times) {
        AttributeInstance inst = getAttribute(attribute);
        if (inst == null) return;
        inst.removeModifier(id);
        inst.addPermanentModifier(new AttributeModifier(id, times - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level().isClientSide) return;
        if (!form().isEmpty()) MythicalCreatureFormAbility.addMobility(this, form());
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, LostControlEntity::prey));
    }

    /** Besides players: everyone with a mind of their own. Cattle and monsters are beneath it. */
    private static boolean prey(LivingEntity e) {
        if (e instanceof LostControlEntity || e instanceof Player) return false;
        if (e instanceof AbstractVillager || e instanceof AbstractGolem || e instanceof BeyonderNPCEntity) return true;
        var existence = TensuraStorages.getExistenceFrom(e);
        return existence != null && existence.getName() != null;
    }

    // ---- ticking ----------------------------------------------------------------------------------------------------
    @Override
    public void tick() {
        TransformationComponent look = getData(ModAttachments.TRANSFORMATION_COMPONENT);
        if (showsForm()) {        // both sides set it themselves: LOTM's renderer reads it, nothing has to be sent
            look.setTransformationIndex(TransformationComponent.TransformationType.MYTHICAL_CREATURE);
            look.setAdditionalData(form());
            look.setTransformed(true);
        }
        super.tick();
        if (level() instanceof ServerLevel level) {
            if (isAlive()) serverTick(level);
        } else if (rising()) {
            int r = entityData.get(RISE);
            seenOld = seen;
            seen = r > seen + 8 ? r : Math.min(r + 1f, seen + (r + 1 - seen) * 0.3f);
        } else if (deathTime == 0 && random.nextInt(4) == 0) {
            level().addParticle(dust(1.1f), getRandomX(0.7), getRandomY(), getRandomZ(0.7), 0, 0.02, 0);
        }
    }

    private void serverTick(ServerLevel level) {
        if (!settled) settle();
        int rise = entityData.get(RISE);
        if (rise < RISE_TICKS) {
            if (!slow || tickCount % 9 < 5) riseTick(level, rise);
            return;
        }
        if (tickCount % 20 == 0) {
            getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);       // LOTM kills at zero sanity; this one has none to lose
            removeEffect(ModEffects.LOOSING_CONTROL);
            stayDead(level);
            AttributeInstance scale = getAttribute(Attributes.SCALE);
            if (scale != null && !form().isEmpty()) scale.removeModifier(LOTM_FORM_SCALE);   // its size is set already
            bar.setName(title());
        }
        bar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0f, 1f));
        if (!frenzied() && getHealth() < getMaxHealth() * 0.4f) frenzy(level);
        attacks(level);
    }

    /** Nobody is left in there to come back: the revivals, escapes and stand-ins of the highest Sequences fail it. */
    private void stayDead(ServerLevel level) {
        setData(ModAttachments.ABSOLUTE_DEATH_UNTIL, level.getGameTime() + 40);
        if (rank() == 0 && BeyonderData.getPathway(this).equals("demoness") && tickCount % 100 == 0) {
            RulerOfMirrorWorldAbility.shatter(level, position(), 0.5);       // no mirror takes the blow for it either
        }
    }

    private void riseTick(ServerLevel level, int rise) {
        entityData.set(RISE, rise + 1);
        bar.setProgress((rise + 1f) / RISE_TICKS);
        bar.setName(title());
        double w = getBbWidth() * 0.5;
        level.sendParticles(dust(1.6f), getX(), getY() + getBbHeight() * 0.4, getZ(), 4, w, getBbHeight() * 0.3, w, 0.02);
        if (rise % 3 == 0) level.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 0.3, getZ(), 2, w, 0.1, w, 0.03);
        if (rise % 12 == 0) {
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2f, 0.7f + rise * 0.01f);
            level.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.2f, 0.5f);
        }
        if (rise + 1 == FORM_AT && !form().isEmpty()) {
            FxHandler.play(level, "mythical_form_" + BeyonderData.getPathway(this), position().add(0, 0.05, 0), 2.0);
        }
        if (rise + 1 == Math.max(1, RISE_TICKS - 35)) level.playSound(null, blockPosition(), com.mcslop.tensuralotm.ModSounds.TRANSFORM.get(), SoundSource.HOSTILE, 2.5f, 1f);
        if (rise + 1 == RISE_TICKS) {
            level.playSound(null, blockPosition(), com.mcslop.tensuralotm.ModSounds.GROWL.get(), SoundSource.HOSTILE, 3f, 0.9f);
            shriekWindup = 1;
            level.broadcastEntityEvent(this, EVENT_SHRIEK);
        }
    }

    private DustParticleOptions dust(float size) {
        int c = color();
        // half of its pathway's colour, half of raw flesh
        return new DustParticleOptions(new Vector3f(((c >> 16 & 255) + 120) / 510f, ((c >> 8 & 255) + 10) / 510f, ((c & 255) + 20) / 510f), size);
    }

    private void frenzy(ServerLevel level) {
        entityData.set(FRENZIED, true);
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && !speed.hasModifier(FRENZY_SPEED)) {
            speed.addPermanentModifier(new AttributeModifier(FRENZY_SPEED, 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        level.playSound(null, blockPosition(), com.mcslop.tensuralotm.ModSounds.GROWL.get(), SoundSource.HOSTILE, 3f, 0.75f);
        level.sendParticles(dust(2.5f), getX(), getY() + getBbHeight() * 0.5, getZ(), 60, getBbWidth(), getBbHeight() * 0.4, getBbWidth(), 0.1);
        shriekCooldown = 0;
    }

    // ---- its own attacks, on top of the pathway's abilities -----------------------------------------------------------
    private void attacks(ServerLevel level) {
        if (shriekCooldown > 0) shriekCooldown--;
        if (lashCooldown > 0) lashCooldown--;
        if (shriekWindup > 0 && --shriekWindup == 0) shriek(level);
        if (lashWindup > 0 && --lashWindup == 0) lash(level);
        LivingEntity target = getTarget();
        if (ownCooldown > 0) ownCooldown--;
        if (ownTick > 0) {
            own(level, ownTick, target);
            if (ownTick > 0 && ++ownTick > ownLength()) ownTick = 0;
            return;
        }
        if (target == null || !target.isAlive() || shriekWindup > 0 || lashWindup > 0) return;
        double distance = distanceTo(target);
        if (ownCooldown == 0 && startsOwn(target, distance)) {
            useOwn(target);
        } else if (lashCooldown == 0 && distance < lashReach() + target.getBbWidth() * 0.5) {
            lashWindup = LASH_WINDUP;
            lashCooldown = (frenzied() ? 40 : 70) + random.nextInt(30);
            level.broadcastEntityEvent(this, EVENT_LASH);
            playSound(SoundEvents.SLIME_ATTACK, 1.4f, 0.5f);
        } else if (shriekCooldown == 0 && distance < shriekReach()) {
            shriekWindup = SHRIEK_WINDUP;
            shriekCooldown = (frenzied() ? 180 : 300) + random.nextInt(60);
            level.broadcastEntityEvent(this, EVENT_SHRIEK);
            playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2f, 1.3f);
        }
    }

    // ---- the attack of its shape ------------------------------------------------------------------------------------
    private boolean startsOwn(LivingEntity target, double distance) {
        return switch (mutation()) {
            case LIMBS -> false;
            case EYES -> distance < shriekReach() + 2 && hasLineOfSight(target);
            case BEAST -> distance > 4 && distance < 18 && onGround() && hasLineOfSight(target);
            case WORMS -> distance > 3 && distance < 15 && hasLineOfSight(target);
            case BLOOM -> distance < 15 && target.onGround();
            case HOLLOW -> distance < 20;
        };
    }

    /** Begins the attack of its shape on someone. */
    public void useOwn(LivingEntity target) {
        if (mutation() == Mutation.LIMBS || !(level() instanceof ServerLevel level)) return;
        ownTick = 1;
        ownAim = target.position();
        ownCooldown = (int) ((mutation().cooldown + random.nextInt(60)) * (frenzied() ? 0.6 : 1));
        level.broadcastEntityEvent(this, EVENT_OWN);
        playSound(switch (mutation()) {
            case EYES -> SoundEvents.ELDER_GUARDIAN_CURSE;
            case BEAST -> SoundEvents.RAVAGER_ROAR;
            case WORMS -> SoundEvents.SLIME_SQUISH;
            case BLOOM -> SoundEvents.ROOTED_DIRT_BREAK;
            default -> SoundEvents.ENDERMAN_STARE;
        }, 1.8f, 0.7f);
    }

    private void own(ServerLevel level, int tick, @Nullable LivingEntity target) {
        switch (mutation()) {
            case EYES -> {
                getNavigation().stop();
                if (tick >= 20 && tick % 10 == 0) stare(level);
            }
            case BEAST -> pounce(level, tick, target);
            case WORMS -> {
                if ((tick == 10 || tick == 20) && target != null && target.isAlive() && hasLineOfSight(target)) drag(level, target);
            }
            case BLOOM -> roots(level, tick);
            case HOLLOW -> {
                if (tick == 1) level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() * 0.5, getZ(), 40, 0.4, getBbHeight() * 0.35, 0.4, 0.02);
                if (tick == 10 && target != null && target.isAlive()) stepBehind(level, target);
            }
            default -> ownTick = 0;
        }
    }

    /** True when an attack may reach them: not its own kind, not its allies, nobody in creative. */
    private boolean fair(LivingEntity e) {
        return !(e instanceof LostControlEntity) && AbilityUtil.mayTarget(this, e) && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    /** Every eye is open, and who looks back learns more than a mind can hold. Look away. */
    private void stare(ServerLevel level) {
        double reach = shriekReach() + 4;
        Vec3 heart = position().add(0, getBbHeight() * 0.6, 0);
        int mine = BeyonderData.getSequence(this);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach))) {
            if (!fair(e) || e.distanceTo(this) > reach || !hasLineOfSight(e)) continue;
            Vec3 to = heart.subtract(e.getEyePosition()).normalize();
            if (e instanceof Player && e.getLookAngle().dot(to) < 0.45) continue;          // they looked away
            if (e instanceof Player || BeyonderData.isBeyonder(e)) {
                e.getData(ModAttachments.SANITY_COMPONENT).decreaseSanityWithSequenceDifference(0.02f, e, mine, mine);
            }
            e.hurt(damageSources().indirectMagic(this, this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.3f);
            e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0), this);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1), this);
            if (e instanceof ServerPlayer p) {
                p.displayClientMessage(Component.translatable("tensuralotm.lost_control.stare").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            for (int i = 1; i < 10; i++) {
                Vec3 at = heart.lerp(e.getEyePosition(), i / 10.0);
                level.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0);
            }
        }
    }

    /** Crouches, leaps, and comes down on whoever did not move. */
    private void pounce(ServerLevel level, int tick, @Nullable LivingEntity target) {
        if (tick < 10) {
            getNavigation().stop();
            if (target != null) getLookControl().setLookAt(target, 60, 60);
        } else if (tick == 10) {
            if (target != null && target.isAlive()) ownAim = target.position();
            Vec3 to = ownAim.subtract(position());
            double flat = Math.min(18, to.horizontalDistance()), up = 0.42 + flat * 0.022;
            // with the drag of the air it covers about eight times its first step before it lands
            Vec3 way = to.multiply(1, 0, 1).normalize().scale(Math.min(2.2, flat * 0.115 + 0.1));
            setDeltaMovement(way.x, up + Math.max(0, Math.min(0.5, to.y * 0.1)), way.z);
            hasImpulse = true;
            playSound(SoundEvents.RAVAGER_ATTACK, 2f, 0.7f);
        } else if (tick > 13 && (onGround() || tick >= ownLength())) {
            double reach = 2.2 + getBbWidth();
            level.playSound(null, blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.HOSTILE, 1.4f, 0.7f);
            level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1, getZ(), 30, reach * 0.4, 0.1, reach * 0.4, 0.05);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach, 1, reach))) {
                if (!fair(e) || e.distanceTo(this) > reach + e.getBbWidth()) continue;
                if (e.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.3f)) {
                    e.knockback(1.1, getX() - e.getX(), getZ() - e.getZ());
                }
            }
            ownTick = 0;
        }
    }

    /** The worms reach out and pull. */
    private void drag(ServerLevel level, LivingEntity target) {
        if (!fair(target)) return;
        Vec3 from = position().add(0, getBbHeight() * 0.6, 0), to = target.position().add(0, target.getBbHeight() * 0.5, 0);
        for (int i = 0; i <= 14; i++) {
            Vec3 at = from.lerp(to, i / 14.0);
            level.sendParticles(dust(1.2f), at.x, at.y, at.z, 2, 0.06, 0.06, 0.06, 0);
        }
        target.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.4f);
        double resist = 1 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        Vec3 pull = position().subtract(target.position()).multiply(1, 0, 1);
        pull = pull.normalize().scale(Math.min(1.5, pull.length() * 0.16) * resist);
        target.setDeltaMovement(pull.x, 0.28 * resist, pull.z);
        target.hurtMarked = true;
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), this);
        target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 80, 1), this);
        level.playSound(null, target.blockPosition(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 1.4f, 0.6f);
    }

    /** The ground stirs where the prey stood; a moment later roots hold whoever is still there, and feed on them. */
    private void roots(ServerLevel level, int tick) {
        if (tick < 18) {
            level.sendParticles(ParticleTypes.COMPOSTER, ownAim.x, ownAim.y + 0.1, ownAim.z, 6, 1.1, 0.05, 1.1, 0);
            return;
        }
        if ((tick - 18) % 10 != 0) return;
        if (tick == 18) level.playSound(null, BlockPos.containing(ownAim), SoundEvents.ROOTS_BREAK, SoundSource.HOSTILE, 2f, 0.5f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
                ownAim.x, ownAim.y + 0.4, ownAim.z, 30, 1.0, 0.4, 1.0, 0.02);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(ownAim, ownAim).inflate(2.2, 1.5, 2.2))) {
            if (e == this || !fair(e)) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, 5), this);
            e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
            e.hurtMarked = true;
            float bite = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.25f;
            if (e.hurt(damageSources().mobAttack(this), bite)) {
                heal(getMaxHealth() * 0.01f);
                level.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight(), getZ(), 1, 0.3, 0.2, 0.3, 0);
            }
        }
    }

    /** Gone, and behind you. */
    private void stepBehind(ServerLevel level, LivingEntity target) {
        Vec3 back = Vec3.directionFromRotation(0, target.getYRot()).scale(-(1.2 + getBbWidth()));
        for (double turn : new double[]{0, 0.7, -0.7, 1.4, -1.4}) {
            Vec3 to = target.position().add(back.yRot((float) turn));
            if (!level.noCollision(this, getDimensions(getPose()).makeBoundingBox(to))) continue;
            teleportTo(to.x, to.y, to.z);
            Vec3 at = target.position().subtract(to);
            setYRot((float) Math.toDegrees(Math.atan2(-at.x, at.z)));
            yBodyRot = yHeadRot = getYRot();
            level.sendParticles(ParticleTypes.LARGE_SMOKE, to.x, to.y + getBbHeight() * 0.5, to.z, 25, 0.3, getBbHeight() * 0.3, 0.3, 0.02);
            level.playSound(null, blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSEST, SoundSource.HOSTILE, 1.6f, 1.3f);
            if (fair(target)) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0), this);
            lashWindup = LASH_WINDUP;
            level.broadcastEntityEvent(this, EVENT_LASH);
            return;
        }
    }

    private double lashReach() {
        return 3.0 + getBbWidth();
    }

    private double shriekReach() {
        return 8 + (9 - rank());
    }

    /** The voices it hears, let out: shakes the sanity of everyone near. */
    public void shriek(ServerLevel level) {
        double reach = shriekReach();
        level.playSound(null, blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 2.5f, 0.45f);
        level.playSound(null, blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5f, 1.4f);
        double y = getY() + getBbHeight() * 0.5;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            level.sendParticles(ParticleTypes.SCULK_SOUL, getX() + Math.cos(a), y, getZ() + Math.sin(a), 0, Math.cos(a), 0.02, Math.sin(a), reach * 0.06);
        }
        int mine = BeyonderData.getSequence(this);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach))) {
            if (e instanceof LostControlEntity || e.distanceTo(this) > reach || !AbilityUtil.mayTarget(this, e)) continue;
            if (e instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            if (e instanceof Player || BeyonderData.isBeyonder(e)) {
                int theirs = BeyonderData.isBeyonder(e) ? BeyonderData.getSequence(e) : 9;
                // each Sequence above the listener makes it worse; never enough to break a healthy mind at once
                float loss = (float) Math.min(0.15, 0.04 * (1 + Math.max(0, theirs - mine) * 0.5));
                e.getData(ModAttachments.SANITY_COMPONENT).decreaseSanityWithSequenceDifference(loss, e, mine, mine);
            }
            e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), this);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this);
            Vec3 away = e.position().subtract(position()).multiply(1, 0, 1);
            if (away.lengthSqr() > 1.0E-4) {
                away = away.normalize().scale(0.6);
                e.push(away.x, 0.25, away.z);
                e.hurtMarked = true;
            }
        }
    }

    /** Every limb it has, swung at whatever stands in front of it. */
    private void lash(ServerLevel level) {
        double reach = lashReach();
        Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
        swing(InteractionHand.MAIN_HAND);
        level.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.6f, 0.5f);
        for (int i = -2; i <= 2; i++) {
            Vec3 d = look.yRot(i * 0.4f).scale(reach * 0.7);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + d.x, getY() + getBbHeight() * 0.45, getZ() + d.z, 1, 0, 0.1, 0, 0);
        }
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach, 1, reach))) {
            if (e instanceof LostControlEntity || !AbilityUtil.mayTarget(this, e)) continue;
            Vec3 to = e.position().subtract(position()).multiply(1, 0, 1);
            if (to.length() > reach + e.getBbWidth() * 0.5 || (to.lengthSqr() > 0.25 && to.normalize().dot(look) < 0.3)) continue;
            if (e.hurt(damageSources().mobAttack(this), damage)) e.knockback(0.9, -to.x, -to.z);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHRIEK) shriekStart = tickCount;
        else if (id == EVENT_LASH) lashStart = tickCount;
        else if (id == EVENT_OWN) ownStart = tickCount;
        else super.handleEntityEvent(id);
    }

    // ---- being a monster --------------------------------------------------------------------------------------------
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || rising();
    }

    @Override
    public boolean isInvulnerableTo(@NotNull DamageSource source) {
        return rising() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    /** A Beyonder NPC breaks the block its head is stuck in; this body is larger, so it must respect what cannot be broken. */
    @Override
    public boolean isInWall() {
        if (!super.isInWall()) return false;
        if (level().isClientSide) return true;
        BlockPos head = BlockPos.containing(getX(), getEyeY(), getZ());
        return level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) && level().getBlockState(head).getDestroySpeed(level(), head) >= 0;
    }

    @Override
    protected @NotNull InteractionResult mobInteract(@NotNull Player player, @NotNull InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;                                          // it holds someone's characteristic
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    protected int getBaseExperienceReward() {
        return 20 + (9 - rank()) * (9 - rank()) * 10;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return rising() ? null : random.nextBoolean() ? SoundEvents.WARDEN_AGITATED : SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(@NotNull DamageSource source) {
        return SoundEvents.ZOMBIE_VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55f + rank() * 0.03f + random.nextFloat() * 0.1f;
    }

    @Override
    public void startSeenByPlayer(@NotNull ServerPlayer player) {
        super.startSeenByPlayer(player);
        bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(@NotNull ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    // ---- its end ----------------------------------------------------------------------------------------------------
    @Override
    public void die(@NotNull DamageSource source) {
        boolean first = !dead;
        super.die(source);
        if (!first || !dead || !(level() instanceof ServerLevel level)) return;
        bar.setProgress(0);
        level.sendParticles(dust(2.5f), getX(), getY() + getBbHeight() * 0.5, getZ(), 80, getBbWidth() * 0.6, getBbHeight() * 0.4, getBbWidth() * 0.6, 0.1);
        level.sendParticles(ParticleTypes.SOUL, getX(), getY() + getBbHeight() * 0.5, getZ(), 24, 0.4, getBbHeight() * 0.3, 0.4, 0.04);
        if (source.getEntity() instanceof ServerPlayer killer && !victim().isEmpty()) {
            LostControl.tellNear(level, position(), Component.translatable("tensuralotm.lost_control.rest",
                    killer.getDisplayName(), victim()).withStyle(ChatFormatting.GRAY), victim());
        }
    }

    @Override
    protected void dropCustomDeathLoot(@NotNull ServerLevel level, @NotNull DamageSource source, boolean recentlyHit) {
        if (characteristic.isEmpty()) return;
        ItemEntity drop = spawnAtLocation(characteristic.copy(), 0.5f);
        if (drop != null) {
            drop.setGlowingTag(true);
            drop.setUnlimitedLifetime();
        }
        characteristic = ItemStack.EMPTY;
    }

    // ---- saving -----------------------------------------------------------------------------------------------------
    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Victim", victim());
        tag.putString("Form", form());
        tag.putInt("Rise", entityData.get(RISE));
        tag.putInt("Rank", rank());
        tag.putInt("Color", color());
        tag.putBoolean("Frenzied", frenzied());
        tag.putString("Mutation", mutation().id());
        tag.putBoolean("Settled", settled);
        if (!characteristic.isEmpty()) tag.put("Characteristic", characteristic.save(registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (!tag.contains("Settled")) return;                  // a bare /summon: everything is rolled fresh
        entityData.set(VICTIM, tag.getString("Victim"));
        entityData.set(FORM, tag.getString("Form"));
        entityData.set(RISE, tag.getInt("Rise"));
        entityData.set(RANK, tag.getInt("Rank"));
        entityData.set(COLOR, tag.getInt("Color"));
        entityData.set(FRENZIED, tag.getBoolean("Frenzied"));
        entityData.set(MUTATION, Mutation.byId(tag.getString("Mutation")).ordinal());
        settled = tag.getBoolean("Settled");
        characteristic = tag.contains("Characteristic", Tag.TAG_COMPOUND)
                ? ItemStack.parse(registryAccess(), tag.getCompound("Characteristic")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }
}
