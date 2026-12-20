package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Spirituality (LOTM) and magicules (Tensura) as one shared pool. */
public final class ResourceLink {

    /**
     * If the player is short on spirituality for this cast, convert magicules into the missing spirituality
     * so the LOTM ability can go off. Does nothing if the player can't afford the whole shortfall.
     */
    public static void coverSpiritualityShortfall(LivingEntity entity, Ability ability, ServerLevel level) {
        if (BridgeConfig.MERGE_POOLS.get()) return; // one pool already: nothing to convert
        if (!BridgeConfig.MAGICULE_FALLBACK.get() || !(entity instanceof Player) || entity.hasInfiniteMaterials()) return;
        if (!BeyonderData.isBeyonder(entity)) return;

        float cost = ability.getInflatedSpiritualityCost(entity, level, BeyonderData.getSequence(entity));
        float have = BeyonderData.getSpirituality(entity);
        float missing = cost - have;
        if (missing <= 0) return;

        IExistence existence = TensuraStorages.getExistenceFrom(entity);
        if (existence == null) return;
        double price = missing * BridgeConfig.MAGICULES_PER_SPIRITUALITY.get();
        if (existence.getMagicule() < price) return;

        existence.setMagicule(existence.getMagicule() - price);
        existence.markDirty();
        BeyonderData.incrementSpirituality(entity, missing);
    }

    // ---- One shared pool ------------------------------------------------------------------------

    /** Last pool fraction and the values we left behind, per player (server only). */
    private static final Map<UUID, double[]> POOL = new ConcurrentHashMap<>();

    /**
     * Called every tick. Whatever either mod did to its own resource since last tick (LOTM spends or regenerates
     * spirituality, Tensura spends or regenerates magicules) is added up as a change in one shared fraction,
     * and both resources are set to that fraction of their maximum.
     */
    public static void syncPool(ServerPlayer player) {
        if (!BridgeConfig.MERGE_POOLS.get() || !BeyonderData.isBeyonder(player)) {
            POOL.remove(player.getUUID());
            return;
        }
        IExistence ex = TensuraStorages.getExistenceFrom(player);
        double maxS = BeyonderData.getMaxSpirituality(player);
        double maxM = EnergyHelper.getMaxMagicule(player);
        if (ex == null || maxS <= 0 || maxM <= 0) return;

        double s = BeyonderData.getSpirituality(player);
        double m = ex.getMagicule();
        double[] st = POOL.get(player.getUUID());
        double f;
        if (st == null) {
            f = Math.min(s / maxS, m / maxM);
        } else {
            f = st[0] + (s - st[1]) / maxS + (m - st[2]) / maxM;
        }
        f = Math.max(0, Math.min(1, f));

        double targetS = f * maxS;
        double targetM = f * maxM;
        // Only write (and so sync to the client) when the difference is visible, not every tick.
        if (Math.abs(targetS - s) >= Math.max(0.5, maxS * 0.002)) {
            BeyonderData.setSpirituality(player, (float) targetS);
            s = targetS;
        }
        if (Math.abs(targetM - m) >= Math.max(0.5, maxM * 0.002)) {
            ex.setMagicule(targetM);
            ex.markDirty();
            m = targetM;
        }
        POOL.put(player.getUUID(), new double[]{f, s, m});
    }

    public static void forget(UUID player) {
        POOL.remove(player);
    }

    /** Called once per second: a strong Tensura body (high EP) refills spirituality faster. */
    public static void regenSpiritualityFromEP(Player player) {
        double rate = BridgeConfig.SPIRITUALITY_REGEN_PER_100K_EP.get();
        if (rate <= 0 || !BeyonderData.isBeyonder(player)) return;
        IExistence existence = TensuraStorages.getExistenceFrom(player);
        if (existence == null) return;
        float amount = (float) (existence.getEP() / 100_000.0 * rate);
        if (amount > 0.01f) BeyonderData.incrementSpirituality(player, amount);
    }

    private ResourceLink() {}
}
