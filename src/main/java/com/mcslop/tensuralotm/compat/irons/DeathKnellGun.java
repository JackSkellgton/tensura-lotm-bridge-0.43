package com.mcslop.tensuralotm.compat.irons;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.KnellMode;
import io.redspace.irons_artifice.api.ComposeShotEvent;
import io.redspace.irons_artifice.api.GunAboutToShootEvent;
import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.client.particle.ColorTransitionParticleOption;
import io.redspace.irons_artifice.client.sounds.GunShotSoundSettings;
import io.redspace.irons_artifice.damage.DamageSources;
import io.redspace.irons_artifice.data.ComponentType;
import io.redspace.irons_artifice.data.FireCycleCue;
import io.redspace.irons_artifice.data.FireCycleCueStack;
import io.redspace.irons_artifice.data.FireMode;
import io.redspace.irons_artifice.data.HandOccupancy;
import io.redspace.irons_artifice.data.MuzzleFlashType;
import io.redspace.irons_artifice.data.PlayableSound;
import io.redspace.irons_artifice.data.RecoilProfile;
import io.redspace.irons_artifice.data.ReloadCue;
import io.redspace.irons_artifice.data.ReloadCueStack;
import io.redspace.irons_artifice.data.ShotComponentTemplate;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.Value;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.entity.Bullet;
import io.redspace.irons_artifice.gun.ArmPoseKind;
import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.GunState;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.registry.IronsArtificeSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.joml.Vector3f;

import java.util.List;

/**
 * Death Knell on Iron's Arms 'n Artifice: the same item (tensuralotm:death_knell), made one of that mod's guns, so it
 * fires with the left button, breaks open to reload (R), takes Iron's bullets and modifiers, and moves with the animations
 * of the blackpowder revolver (the client model names that file; nothing of it is copied here).
 * <p>
 * The artifact's own powers are laid over Iron's shot events:
 *  - ComposeShotEvent: the mode (KnellMode) sets damage, pellets, spread, recoil and the crimson trail and flash, as long
 *    as the shooter has the spirituality to pour; otherwise it is a plain revolver shot.
 *  - GunAboutToShootEvent: the spirituality is poured and the price taken (a phobia and a thirst).
 *  - GunShootEvent.Pre: the barrel finds the weak point - of the creature near the crosshair, or for a lethal shot of
 *    anything in front of the shooter.
 *  - On the hit: no armour stops it, and a lethal hit kills the weak outright and marks the strong (DeathKnellItem.fatal).
 */
public class DeathKnellGun extends GunItem {
    /** The mode a shot was really fired in, carried on its bullets. */
    private static final ComponentType<KnellMode> FIRED = new ComponentType<>(TensuraLotm.id("knell_mode"), () -> KnellMode.NORMAL);
    private static final String LAST_SHOT = "tensuralotm_knell_shot";

    /** The plain shot: half again the config's deathKnellDamage (12), a little above Iron's revolver (10). */
    private static final GunProfile PROFILE = GunProfile.builder(6, 5, 40, FireMode.SEMI, ArmPoseKind.PISTOL,
                    ShotComponentTemplate.builder(12.0, 0.6, 0.1, 10, RecoilProfile.of(24f, 0.33f, 1.6f, 707))
                            .gunshotSound(GunShotSoundSettings.standardShot(com.mcslop.tensuralotm.ModSounds.SHOT, 1f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC_PISTOL, 0.75f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .modify(map -> map.set(ShotComponents.DAMAGE, Value.of(BridgeConfig.DEATH_KNELL_DAMAGE.get() * 1.5)))
                            .build())
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0f, PlayableSound.of(IronsArtificeSounds.BLACKPOWDER_REVOLVER_RELOAD_START, 1.25f, 0.85f, 0.95f)),
                    new ReloadCue(1.33f, PlayableSound.of(IronsArtificeSounds.BLACKPOWDER_REVOLVER_RELOAD_MID, 1.25f, 0.85f, 0.95f)),
                    new ReloadCue(1.5f, PlayableSound.of(com.mcslop.tensuralotm.ModSounds.RELOAD, 1.25f, 0.95f, 1.05f))))
            .equipSound(PlayableSound.of(IronsArtificeSounds.BLACKPOWDER_REVOLVER_EQUIP, 0.75f, 0.8f, 0.95f))
            .fireCycleCues(FireCycleCueStack.of(new FireCycleCue(1f, PlayableSound.of(IronsArtificeSounds.COCK_HAMMER, 1f, 0.8f, 0.95f))))
            .occupancy(GunState.RELOAD, HandOccupancy.BOTH)
            .build();

    /** Returned as a plain Item: if ArtifactItems named this class as a value, it could not load without Iron's Arms. */
    public static net.minecraft.world.item.Item create(net.minecraft.world.item.Item.Properties properties) {
        return new DeathKnellGun(properties);
    }

    public DeathKnellGun(Properties properties) {
        super(properties, PROFILE);
    }

    /** Sneak + use also changes the mode, for players without Mystical Item's keys. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && !isReloading(stack)) {
            if (player instanceof ServerPlayer sp) {
                DeathKnellItem.changeMode(sp, stack, DeathKnellItem.mode(stack).step(1));
                sp.getCooldowns().addCooldown(this, 5);
            }
            return InteractionResultHolder.consume(stack);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.death_knell.grade").withStyle(ChatFormatting.DARK_RED));
        super.appendHoverText(stack, context, lines, flag);
        DeathKnellItem.describe(stack, lines);
    }

    private static void times(ShotProfile p, ComponentType<Value> type, double factor) {
        p.modifyValue(type, new ValueModifier(factor - 1, ValueModifier.Operation.MULTIPLY_TOTAL));
    }

    @SubscribeEvent
    public static void onCompose(ComposeShotEvent e) {
        ShotProfile shot = e.getShotProfile();
        if (!(shot.itemStack().getItem() instanceof DeathKnellGun)) return;
        KnellMode mode = DeathKnellItem.mode(shot.itemStack());
        if (mode == KnellMode.NORMAL || !DeathKnellItem.canPour(e.getEntity(), mode)) return;
        shot.components().set(FIRED, mode);
        times(shot, ShotComponents.DAMAGE, mode.damage);
        shot.modify(ShotComponents.GUNSHOT_SOUND, s -> s.setBaseSound(GunShotSoundSettings.standardShot(com.mcslop.tensuralotm.ModSounds.shot(mode), 1f)));
        times(shot, ShotComponents.GRAVITY, 0);
        if (mode.pellets > 1) {
            shot.modifyValue(ShotComponents.PROJECTILE_COUNT, new ValueModifier(mode.pellets - 1, ValueModifier.Operation.ADD));
            shot.modifyValue(ShotComponents.SPREAD, new ValueModifier(mode.lethal ? 4.5 : 6, ValueModifier.Operation.ADD));
            times(shot, ShotComponents.CAMERA_RECOIL_MULTIPLIER, 1.6);
            times(shot, ShotComponents.FIRE_DELAY, 2);
            shot.modifyValue(ShotComponents.CHARACTER_BLOWBACK, new ValueModifier(0.2, ValueModifier.Operation.ADD));
        } else {
            times(shot, ShotComponents.SPREAD, 0);
            if (mode.lethal) {
                times(shot, ShotComponents.CAMERA_RECOIL_MULTIPLIER, 1.25);
                times(shot, ShotComponents.FIRE_DELAY, 1.4);
            }
        }
        shot.modify(ShotComponents.PARTICLE_TRAIL, t -> t.add(mode.lethal
                ? ColorTransitionParticleOption.bulletTrail(0xB0000F, 0x1A0003) : ColorTransitionParticleOption.bulletTrail(0xE03030, 0x4A0A0A)));
        shot.modify(ShotComponents.MUZZLE_FLASH, f -> f.addTint(mode.lethal ? 0xC8101C : 0xFF5A4A));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAboutToShoot(GunAboutToShootEvent e) {
        ShotProfile shot = e.getShotProfile();
        if (!(shot.itemStack().getItem() instanceof DeathKnellGun) || !(e.getEntity() instanceof ServerPlayer sp)) return;
        KnellMode fired = shot.peek(FIRED);
        if (fired != KnellMode.NORMAL) {
            DeathKnellItem.pour(sp, fired);
        } else if (DeathKnellItem.mode(shot.itemStack()) != KnellMode.NORMAL) {
            sp.displayClientMessage(Component.translatable("tensuralotm.death_knell.dry").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** Where the single bullet now being fired must go: Iron's adds a spread for running shooters after the shot is aimed. */
    private static Vec3 aimed;

    @SubscribeEvent
    public static void onShoot(GunShootEvent.Pre e) {
        aimed = null;
        KnellMode mode = e.getShotProfile().peek(FIRED);
        if (mode == KnellMode.NORMAL || !(e.getEntity() instanceof ServerPlayer sp)) return;
        ServerLevel level = sp.serverLevel();
        LivingEntity target = mode.lethal ? DeathKnellItem.aim(sp, 48, 40) : DeathKnellItem.aim(sp, 64, 5);
        if (target == null) return;
        Vec3 from = e.getOrigin();
        Vec3 point = DeathKnellItem.weakPointOf(target);
        double speed = Math.max(1, e.getShotProfile().value(ShotComponents.BULLET_SPEED));
        Vec3 drift = target.position().subtract(target.xOld, target.yOld, target.zOld);
        if (drift.lengthSqr() < 4) point = point.add(drift.scale(Math.floor(from.distanceTo(point) / speed)));   // lead a runner
        Vec3 dir = point.subtract(from).normalize();
        e.setDirection(dir);
        if (mode.pellets == 1) aimed = dir;
    }

    @SubscribeEvent
    public static void onBullet(EntityJoinLevelEvent e) {
        if (aimed == null || e.getLevel().isClientSide() || !(e.getEntity() instanceof Bullet bullet)
                || bullet.getProfile().peek(FIRED) == KnellMode.NORMAL) return;
        bullet.setDeltaMovement(aimed.scale(bullet.getDeltaMovement().length()));
    }

    @SubscribeEvent
    public static void onShot(GunShootEvent.Post e) {
        aimed = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent e) {
        if (!(e.getSource().getDirectEntity() instanceof Bullet bullet) || !e.getSource().is(DamageSources.BULLET_DAMAGE_TYPE)) return;
        ShotProfile shot = bullet.getProfile();
        if (!(shot.itemStack().getItem() instanceof DeathKnellGun)) return;
        LivingEntity target = e.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;
        KnellMode mode = shot.peek(FIRED);
        float amount = e.getAmount();
        if (DeathKnellItem.exposed(target)) amount *= 1.25f;
        if (mode != KnellMode.NORMAL) {
            e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> 0f);
            Vec3 p = DeathKnellItem.weakPointOf(target);
            level.sendParticles(new DustParticleOptions(new Vector3f(0.7f, 0.02f, 0.02f), 1.1f), p.x, p.y, p.z, 6, 0.12, 0.12, 0.12, 0);
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 5, 0.15, 0.15, 0.15, 0.3);
            if (mode.lethal && e.getSource().getEntity() instanceof ServerPlayer sp && bullet.getShotRecord() != null) {
                String shotId = bullet.getShotRecord().fireId().toString();
                if (!shotId.equals(target.getPersistentData().getString(LAST_SHOT))) {     // one mark per shot, however many pellets land
                    target.getPersistentData().putString(LAST_SHOT, shotId);
                    amount = DeathKnellItem.fatal(sp, target, amount);
                }
            }
        }
        e.setAmount(amount);
    }
}
