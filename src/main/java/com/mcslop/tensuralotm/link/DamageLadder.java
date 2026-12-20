package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * LOTMCraft's numbers grow far more slowly than Tensura's: a Sequence 0 hits for hundreds where an Ultimate Skill hits for
 * tens of thousands. Before anything else looks at a hit, a Beyonder's LOTM damage against whatever is no Beyonder is raised
 * so that each Sequence has the factor of the table in all. Beyonder against Beyonder stays as LOTMCraft balanced it.
 */
public final class DamageLadder {
    private DamageLadder() {}

    public static final List<Double> DEFAULT = List.of(150d, 40d, 20d, 10d, 10d, 2d, 1.5d, 1d, 1d, 1d);

    private static int plain;
    private static WeakReference<DamageSource> lastSource = new WeakReference<>(null);
    private static float lastResult = -1;

    /** LOTMCraft raises the damage of Sequence 4 and above against whatever is no Beyonder tenfold (its DamageResistanceHandler). */
    private static final float LOTMS_OWN = 10f;

    /** The whole factor of a Sequence, LOTMCraft's own ten included. */
    public static float of(int sequence) {
        List<? extends Number> steps = BridgeConfig.DAMAGE_LADDER.get();
        return sequence < 0 || sequence >= steps.size() ? 1f : Math.max(0f, steps.get(sequence).floatValue());
    }

    /** Hits dealt by {@code act} keep their size: they were counted already. */
    public static void plain(Runnable act) {
        plain++;
        try {
            act.run();
        } finally {
            plain--;
        }
    }

    public static float factor(LivingEntity target, DamageSource source) {
        if (!BridgeConfig.DAMAGE_LADDER_ON.get()) return 1f;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == target || !BeyonderData.isBeyonder(attacker)) return 1f;
        if (BeyonderData.isBeyonder(target)) return 1f;
        if (!source.typeHolder().unwrapKey().map(ResourceKey::location).map(id -> id.getNamespace().equals("lotmcraft")).orElse(false)) return 1f;
        int seq = BeyonderData.getSequence(attacker);
        float f = seq >= 0 && seq <= 4 ? Math.max(1f, of(seq) / LOTMS_OWN) : of(seq);
        if (!(target instanceof Player)) return f;
        return attacker instanceof Player ? 1f + (f - 1f) * BridgeConfig.DAMAGE_LADDER_PLAYERS.get().floatValue() : 1f;
    }

    /** At the head of LivingEntity.hurt, before PierceLink and every Tensura defence. */
    public static float scale(LivingEntity target, DamageSource source, float amount) {
        if (plain > 0 || amount <= 0 || amount > 1e8f || target.level().isClientSide()) return amount;
        // LOTM's Grafting hands a hit on with the same source and the size it already has
        if (lastSource.get() == source && Math.abs(amount - lastResult) < lastResult * 0.001f) return amount;
        float f = factor(target, source);
        if (f == 1f) return amount;
        lastSource = new WeakReference<>(source);
        return lastResult = amount * f;
    }
}
