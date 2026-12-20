package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the Error pathway was missing: a stolen answer to a prayer (Sequence 5), stolen years (1) and the Bug (0).
 * The entries of the ability menu are in {@link PathAbilities}. A boss only gets slower, and gives less.
 */
public final class ErrorPowers {
    private ErrorPowers() {}

    private static final int SECOND = 20;
    private static final String ERROR = "error", BUG = "bug", OLD = "years_old", CHILD = "years_child";
    public static final int AGED = 0, YOUNG = 1;

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.error." + key, args).withColor(SkillFx.color(ERROR)));
    }

    // ---- Sequence 5: the answer to somebody else's prayer ---------------------------------------------------------------------------------
    /** You pose as the believer: what protects or strengthens them is yours, and if somebody stands behind them, so is the answer of that one. */
    public static boolean answer(ServerPlayer p, @Nullable LivingEntity given) {
        LivingEntity t = SignaturePowers.target(p, given);
        if (t == null || Allegiance.sameSide(p, t)) {
            say(p, "answer.nobody");
            return false;
        }
        boolean hard = FoolFates.boss(t) || PowerLadder.rank(t) >= PowerLadder.rank(p) + 1;
        List<MobEffectInstance> good = new ArrayList<>(t.getActiveEffects().stream().filter(i -> i.getEffect().value().isBeneficial() && !i.isInfiniteDuration() && i.getDuration() > SECOND).toList());
        good.sort((a, b) -> b.getAmplifier() - a.getAmplifier());
        int stolen = 0;
        for (MobEffectInstance i : good) {
            if (stolen >= (hard ? 1 : 2)) break;
            if (!t.removeEffect(i.getEffect())) continue;
            p.addEffect(new MobEffectInstance(i.getEffect(), Math.clamp(i.getDuration() / 2, 5 * SECOND, 60 * SECOND), Math.min(2, i.getAmplifier())));
            stolen++;
        }
        UUID master = Allegiance.master(t);
        if (master == null) master = Followers.namer(t);
        boolean heard = master != null && !master.equals(p.getUUID());
        if (stolen == 0 && !heard) {
            say(p, "answer.nothing", t.getName());
            return false;
        }
        if (heard) {
            p.heal(p.getMaxHealth() * 0.2f);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 10 * SECOND, 1));
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 30 * SECOND, 2));
            if (p.server.getPlayerList().getPlayer(master) instanceof ServerPlayer god && BeyonderData.isBeyonder(god)) {          // they pay for it
                float cost = Math.min(BeyonderData.getSpirituality(god), BeyonderData.getMaxSpirituality(god) * 0.05f);
                BeyonderData.reduceSpirituality(god, cost);
                say(god, "answer.yours", t.getName());
            }
        }
        PowerLooks.on(t, PowerLooks.Kind.BORROWED, 34, 1, List.of(p));
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.ANSWER_STOLEN.get(), SoundSource.PLAYERS, 1.4f, 1);
        say(p, heard ? "answer.master" : "answer.done", t.getName(), stolen);
        return true;
    }

    // ---- Sequence 1: years ------------------------------------------------------------------------------------------------------------------
    /** Old and slow, or a child and weak. What they lose is yours for a while. */
    public static boolean years(ServerPlayer p, int form, @Nullable LivingEntity given) {
        LivingEntity t = SignaturePowers.target(p, given);
        if (t == null || Allegiance.sameSide(p, t)) {
            say(p, "years.nobody");
            return false;
        }
        boolean boss = FoolFates.boss(t), equal = PowerLadder.rank(t) >= PowerLadder.rank(p);
        int ticks = DeathPowers.lasts(t, p, 24 * SECOND);
        if (boss) SignaturePowers.modify(t, Attributes.MOVEMENT_SPEED, "years_slow", -0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);               // some shrug off every effect
        else if (form == AGED) {
            SignaturePowers.mark(OLD, t, p, ticks, equal ? 0.25f : 0.5f);
            SignaturePowers.modify(t, Attributes.MOVEMENT_SPEED, "years_slow", equal ? -0.3 : -0.55, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);
            SignaturePowers.modify(t, Attributes.ATTACK_SPEED, "years_stiff", -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);
            SignaturePowers.modify(t, Attributes.JUMP_STRENGTH, "years_heavy", -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);
        } else {
            SignaturePowers.mark(CHILD, t, p, ticks, equal ? 0.35f : 0.6f);
            SignaturePowers.modify(t, Attributes.SCALE, "years_small", equal ? -0.3 : -0.45, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ticks);
        }
        p.heal(p.getMaxHealth() * (boss ? 0.05f : 0.15f));
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 30 * SECOND, boss ? 0 : 2));
        PowerLooks.on(t, PowerLooks.Kind.YEARS, Math.min(ticks, 60), form == AGED ? 1 : -1, List.of(p));
        p.serverLevel().playSound(null, t.blockPosition(), ModSounds.YEARS_STOLEN.get(), SoundSource.PLAYERS, 1.6f, form == AGED ? 1 : 1.15f);
        say(p, boss ? "years.boss" : form == AGED ? "years.old" : "years.child", t.getName());
        if (t instanceof Player) say(t, form == AGED ? "years.old.yours" : "years.child.yours");
        return true;
    }

    // ---- Sequence 0: the Bug ------------------------------------------------------------------------------------------------------------------
    private static final int BUG_TICKS = 20 * SECOND;
    private static final double FINDS = 16;

    /** For a while the world gets you wrong: what is meant for you strikes somebody else, or only your shadow. */
    public static void bug(ServerPlayer p) {
        SignaturePowers.mark(BUG, p, p, BUG_TICKS, 0);
        PowerLooks.on(p, PowerLooks.Kind.BUG, BUG_TICKS, 1);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.BUG.get(), SoundSource.PLAYERS, 1.8f, 1);
        say(p, "bug");
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (!(on.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == on || event.getAmount() <= 0) return;
        float less = Math.max(SignaturePowers.worth(CHILD, by), DeathPowers.power(event.getSource(), by) ? SignaturePowers.worth(OLD, by) : SignaturePowers.worth(OLD, by) * 0.6f);
        if (less > 0) event.setAmount(event.getAmount() * (1 - less));
        if (!(on instanceof ServerPlayer p) || !SignaturePowers.isMarked(BUG, p) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        double chance = FoolFates.boss(by) ? 0.25 : PowerLadder.rank(by) >= PowerLadder.rank(p) ? 0.35 : 0.5;
        if (p.getRandom().nextDouble() >= chance) return;
        LivingEntity other = null;
        for (LivingEntity e : DeathPowers.foes(p, level, p.position(), FINDS)) if (e != by && (other == null || e.distanceToSqr(p) < other.distanceToSqr(p))) other = e;
        event.setCanceled(true);
        level.playSound(null, p.blockPosition(), ModSounds.BUG_SKIP.get(), SoundSource.PLAYERS, 1, 0.9f + 0.2f * p.getRandom().nextFloat());
        if (other == null) {                                                                                  // only the shadow was there
            PowerLooks.on(p, PowerLooks.Kind.SKIPPED, 12, 0);
            return;
        }
        LivingEntity struck = other;
        float amount = Math.min(event.getAmount(), SignaturePowers.share(struck, FoolFates.boss(struck) ? 0.05 : 0.4));
        PowerLooks.on(p, PowerLooks.Kind.SKIPPED, 14, 1, List.of(struck));
        SignaturePowers.later(1, () -> {                                                                       // not inside the blow that is under way
            if (!struck.isAlive() || !by.isAlive()) return;
            SignaturePowers.strike(by, struck, amount);
            if (struck instanceof Mob m && m.isAlive() && !Allegiance.sameSide(p, m)) MarionetteLink.setTarget(m, by);
        });
    }
}
