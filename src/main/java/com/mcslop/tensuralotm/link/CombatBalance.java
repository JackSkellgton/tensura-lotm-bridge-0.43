package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * When one power system strikes the other - LOTM damage (the "lotmcraft" namespace) on a Tensura being, or Tensura
 * damage (the "tensura" namespace) on a Beyonder - the shared power ladder decides how much lands (PowerLadder):
 * each rank the target stands above the attacker keeps only part of the hit, each rank below adds a little.
 * Equal ranks trade evenly, so a Saint and Hinata (also a Saint) fight on even terms, while an Angel shrugs off both.
 * Global multipliers for each side stay on top. Beyonder against Beyonder and Tensura against Tensura are left to
 * their own mod's rules.
 */
public final class CombatBalance {

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        String ns = event.getSource().typeHolder().unwrapKey()
                .map(ResourceKey::location).map(rl -> rl.getNamespace()).orElse("");
        LivingEntity target = event.getEntity();
        float amount = event.getAmount();
        boolean crossing;
        if (ns.equals("lotmcraft")) {
            amount *= BridgeConfig.LOTM_DAMAGE_MULTIPLIER.get().floatValue();
            crossing = !BeyonderData.isBeyonder(target);
        } else if (ns.equals("tensura")) {
            amount *= BridgeConfig.TENSURA_DAMAGE_MULTIPLIER.get().floatValue();
            crossing = BeyonderData.isBeyonder(target)
                    && !(event.getSource().getEntity() instanceof LivingEntity a && BeyonderData.isBeyonder(a));
        } else {
            return;
        }
        if (crossing && event.getSource().getEntity() instanceof LivingEntity attacker && attacker != target) {
            amount *= rankMultiplier(attacker, target);
        }
        event.setAmount(amount);
    }

    /** Share of a cross-system hit that lands, from the attacker's and target's ranks on the power ladder. */
    public static float rankMultiplier(LivingEntity attacker, LivingEntity target) {
        return PowerLadder.gapMultiplier(PowerLadder.rank(attacker), PowerLadder.rank(target),
                BridgeConfig.RANK_GAP_KEEP.get(), BridgeConfig.RANK_GAP_BONUS.get(),
                BridgeConfig.RANK_GAP_MAX_BOOST.get(), BridgeConfig.RANK_GAP_FLOOR.get());
    }

    private CombatBalance() {}
}
