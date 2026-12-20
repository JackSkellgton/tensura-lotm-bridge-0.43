package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.entity.custom.projectiles.FlamingSpearProjectileEntity;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.subordinates.SubordinateUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What the Red Priest pathway was missing: Conspiracy (Sequence 6), getting out of holds inside a spear of fire (6) and the descent
 * beside a soldier (2). The entries of the ability menu are in {@link PathAbilities}. LOTMCraft itself already carries you along in
 * the spear of fire when you throw it sneaking.
 */
public final class PriestPowers {
    private PriestPowers() {}

    private static final int SECOND = 20;
    private static final String PRIEST = "red_priest", INCITED = "incited";
    private static final double HEARS = 14;

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.priest." + key, args).withColor(SkillFx.color(PRIEST)));
    }

    // ---- Sequence 6: Conspiracy --------------------------------------------------------------------------------------------------------------
    /** These two are nobody's fools. */
    static boolean seesThrough(LivingEntity e) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        return id.contains("hinata") || id.contains("gazel");
    }

    /** The one you look at and those round it, the nearest first. */
    private static List<LivingEntity> crowd(ServerPlayer p) {
        LivingEntity t = SignaturePowers.target(p, null);
        Vec3 at = t == null || Allegiance.sameSide(p, t) ? p.position().add(p.getLookAngle().multiply(1, 0, 1).scale(6)) : t.position();
        List<LivingEntity> all = new ArrayList<>(DeathPowers.foes(p, p.serverLevel(), at, HEARS));
        all.removeIf(PriestPowers::seesThrough);
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        int most = 4 + 2 * Math.max(0, 6 - FoolStage.sequence(p));
        return all.size() > most ? all.subList(0, most) : all;
    }

    /** They boil over: they hit harder, guard themselves no more, and believe anything they are told next. */
    public static int incite(ServerPlayer p) {
        List<LivingEntity> all = crowd(p);
        if (all.isEmpty()) {
            say(p, "conspiracy.nobody");
            return 0;
        }
        for (LivingEntity e : all) {
            int ticks = DeathPowers.lasts(e, p, 20 * SECOND);
            SignaturePowers.mark(INCITED, e, p, ticks, FoolFates.boss(e) ? 0.1f : PowerLadder.rank(e) >= PowerLadder.rank(p) ? 0.15f : 0.3f);
            PowerLooks.on(e, PowerLooks.Kind.INCITED, ticks, 0);
            if (e instanceof Player) say(e, "conspiracy.incited.yours");
        }
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.CONSPIRACY.get(), SoundSource.PLAYERS, 1.5f, 1);
        say(p, "conspiracy.incited", all.size());
        return all.size();
    }

    /** "It was that one who struck you." Those who were incited first believe it twice as long. */
    public static int mislead(ServerPlayer p) {
        List<LivingEntity> all = new ArrayList<>(crowd(p));
        all.removeIf(e -> e instanceof Player);
        if (all.size() < 2) {
            say(p, "conspiracy.alone");
            return 0;
        }
        FoolingForms.odds(p, all, e -> DeathPowers.lasts(e, p, SignaturePowers.isMarked(INCITED, e) ? 20 * SECOND : 10 * SECOND));
        for (int i = 0; i < all.size(); i++) PowerLooks.on(all.get(i), PowerLooks.Kind.INCITED, 50, 1, List.of(all.get((i + 1) % all.size())));
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.CONSPIRACY.get(), SoundSource.PLAYERS, 1.5f, 0.8f);
        say(p, "conspiracy.misled", all.size());
        return all.size();
    }

    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (on.level().isClientSide()) return;
        float open = SignaturePowers.worth(INCITED, on);
        if (open > 0) event.setAmount(event.getAmount() * (1 + open));
        if (event.getSource().getEntity() instanceof LivingEntity by && by != on && SignaturePowers.isMarked(INCITED, by)) event.setAmount(event.getAmount() * 1.1f);
    }

    // ---- Sequence 6: inside the spear of fire ---------------------------------------------------------------------------------------------------
    /** Fire cannot be held: whoever goes with their spear leaves webs, paralysis and grips behind. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting() || event.getLevel().isClientSide() || !BridgeConfig.PRIEST_PATHWAY.get()) return;
        if (!(event.getEntityMounting() instanceof ServerPlayer p) || !(event.getEntityBeingMounted() instanceof FlamingSpearProjectileEntity)) return;
        SignaturePowers.later(1, () -> {
            if (p.isAlive() && FoolStage.held(p)) FoolStage.unbind(p);
        });
    }

    // ---- Sequence 2: the descent -----------------------------------------------------------------------------------------------------------------------
    private static List<LivingEntity> soldiers(ServerPlayer p) {
        Set<LivingEntity> all = new LinkedHashSet<>(SubordinateUtils.getLoadedSubordinates(p));
        for (UUID id : Followers.of(p).keySet())
            for (ServerLevel level : p.server.getAllLevels()) if (level.getEntity(id) instanceof LivingEntity e) all.add(e);
        all.removeIf(e -> e == p || !e.isAlive() || e instanceof Player || e.level() == p.level() && e.distanceToSqr(p) < 9);
        return new ArrayList<>(all);
    }

    private static boolean fights(LivingEntity e) {
        return e instanceof Mob m && m.getTarget() != null && m.getTarget().isAlive() || e.getLastHurtByMob() != null && e.tickCount - e.getLastHurtByMobTimestamp() < 10 * SECOND;
    }

    /** You come down beside the soldier you look towards; or, if you look at none, beside the one who is hardest pressed. */
    public static boolean descend(ServerPlayer p) {
        List<LivingEntity> all = soldiers(p);
        if (all.isEmpty()) {
            say(p, "descend.nobody");
            return false;
        }
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity to = all.stream().filter(e -> e.level() == p.level() && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look) > 0.97)
                .max(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look)))
                .orElseGet(() -> all.stream().min(Comparator.<LivingEntity>comparingInt(e -> fights(e) ? 0 : 1).thenComparingDouble(e -> e.getHealth() / e.getMaxHealth())).orElseThrow());
        ServerLevel level = (ServerLevel) to.level();
        Vec3 spot = free(p, level, to);
        PowerLooks.at(p.serverLevel(), p.position(), PowerLooks.Kind.DESCEND, 24, 0, 2);
        p.stopRiding();
        p.teleportTo(level, spot.x, spot.y, spot.z, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        PowerLooks.at(level, spot, PowerLooks.Kind.DESCEND, 46, 0, 7);
        level.playSound(null, p.blockPosition(), ModSounds.DESCENT.get(), SoundSource.PLAYERS, 2.2f, 1);
        to.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 8 * SECOND, 1));
        to.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 8 * SECOND, 1));
        for (LivingEntity e : DeathPowers.foes(p, level, spot, 7)) {
            boolean boss = FoolFates.boss(e);
            SignaturePowers.strike(p, e, SignaturePowers.share(e, boss ? 0.04 : PowerLadder.rank(e) >= PowerLadder.rank(p) ? 0.1 : 0.2));
            e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), 4 * SECOND));
            if (boss) continue;
            Vec3 away = e.position().subtract(spot).multiply(1, 0, 1);
            if (away.lengthSqr() > 0.01) e.setDeltaMovement(away.normalize().scale(0.9).add(0, 0.35, 0));
            e.hurtMarked = true;
            UniquenessSkill.effect(e, MobEffects.MOVEMENT_SLOWDOWN, 2 * SECOND, 1);
        }
        say(p, "descend", to.getName());
        return true;
    }

    /** Beside it where you fit, otherwise where it stands. */
    private static Vec3 free(ServerPlayer p, ServerLevel level, LivingEntity to) {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 4, r = i < 8 ? 1.6 : 2.6;
            Vec3 at = to.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (level.noCollision(p.getDimensions(p.getPose()).makeBoundingBox(at)) && !level.noCollision(p.getDimensions(p.getPose()).makeBoundingBox(at.add(0, -1, 0)))) return at;
        }
        return to.position();
    }
}
