package com.mcslop.tensuralotm.skill;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.link.ResourceLink;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.beyonders.artifacts.ArtifactToggleTracker;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Casts a LOTM ability for someone who does not have it themselves: from a sealed artifact, or from a devoured characteristic.
 * It works at the strength of the Sequence given, as LOTM's own sealed artifacts do. A Beyonder pays in spirituality; anyone
 * else, who has none, pays the same in magicules.
 */
public final class AbilityCast {
    private AbilityCast() {}

    // ---- magicules in place of spirituality --------------------------------------------------------------------------
    /** Non-Beyonders who cast something since they joined. Weak: a player who left or respawned is a new object. */
    private static final Set<ServerPlayer> LENT = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    /**
     * Some abilities name no price and look at their caster's spirituality themselves, at once or for as long as they last (a conjured
     * sword). For a non-Beyonder who cast one, their magicules count instead (LentSpiritualityMixin), all but the last hundredth.
     *
     * @return that many magicules as spirituality, or -1 if this is not such a caster
     */
    public static float lentSpirituality(LivingEntity e) {
        if (!(e instanceof ServerPlayer p) || !LENT.contains(p) || BeyonderData.isBeyonder(p)) return -1;
        if (p.hasInfiniteMaterials()) return Float.MAX_VALUE;
        double rate = BridgeConfig.MAGICULES_PER_SPIRITUALITY.get();
        return rate <= 0 ? Float.MAX_VALUE : (float) (spare(p) / rate);
    }

    /** Takes it in magicules. Returns false if this is not such a caster. */
    public static boolean spendLent(LivingEntity e, float spirituality) {
        if (lentSpirituality(e) < 0) return false;
        ServerPlayer p = (ServerPlayer) e;
        IExistence existence = TensuraStorages.getExistenceFrom(p);
        double price = Math.min(spare(p), spirituality * BridgeConfig.MAGICULES_PER_SPIRITUALITY.get());
        if (price > 0 && !p.hasInfiniteMaterials()) {
            existence.setMagicule(existence.getMagicule() - price);
            existence.markDirty();
        }
        return true;
    }

    private static double spare(ServerPlayer p) {
        IExistence existence = TensuraStorages.getExistenceFrom(p);
        return existence == null ? 0 : Math.max(0, existence.getMagicule() - EnergyHelper.getMaxMagicule(p) * 0.01);
    }

    // ---- casting ---------------------------------------------------------------------------------------------------------

    public static Ability find(String id) {
        return LOTMCraft.abilityHandler == null ? null : LOTMCraft.abilityHandler.getById(id);
    }

    /** How many of its forms (sub-abilities) this player could cast: 1 for an ability without any. */
    public static int forms(ServerPlayer player, Ability ability) {
        return ability instanceof SelectableAbility s ? s.getSequenceDependantAbilityNames(player, BeyonderData.getSequence(player)).length : 1;
    }

    /**
     * @param sub    which sub-ability, -1 for none
     * @param present while this holds, a toggled ability stays on
     * @return true if it was cast
     */
    public static boolean cast(ServerPlayer player, Ability ability, String pathway, int sequence, int sub, Predicate<ServerPlayer> present) {
        boolean beyonder = BeyonderData.isBeyonder(player);
        if (ability instanceof ToggleAbility && !beyonder) {    // LOTM keeps these running on spirituality alone
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.cast.needs_beyonder").withStyle(ChatFormatting.GRAY));
            return false;
        }
        // LOTM opens some forms of an ability by the caster's own Sequence, whatever it is cast from
        if (sub >= forms(player, ability)) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.cast.form_closed").withStyle(ChatFormatting.GRAY));
            return false;
        }
        if (beyonder) ResourceLink.coverSpiritualityShortfall(player, ability, player.serverLevel());
        if (!ability.canUse(player, false, beyonder, false)) return false;
        if (!beyonder && !player.hasInfiniteMaterials()) {
            IExistence existence = TensuraStorages.getExistenceFrom(player);
            double price = ability.getInflatedSpiritualityCost(player, player.serverLevel(), sequence) * BridgeConfig.MAGICULES_PER_SPIRITUALITY.get();
            if (existence == null || existence.getMagicule() < price) {
                AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.cast.no_magicules", (int) Math.ceil(price)).withStyle(ChatFormatting.GRAY));
                return false;
            }
            existence.setMagicule(existence.getMagicule() - price);
            existence.markDirty();
        }
        if (!beyonder) LENT.add(player);
        if (sub >= 0 && ability instanceof SelectableAbility s) s.addSubAbilityOverride(player, sub);
        boolean off = ability instanceof ToggleAbility t && t.isActiveForEntity(player);
        if (!off) AbilityUtil.setArtifactScaling(player, pathway, sequence);
        ability.useAbility(player.serverLevel(), player, beyonder, false, true, false);
        if (AbilityUtil.hasArtifactScaling(player)) AbilityUtil.removeArtifactScaling(player);      // something cancelled the cast
        if (ability instanceof ToggleAbility toggle) ArtifactToggleTracker.onActivated(player, toggle, present);
        return true;
    }
}
