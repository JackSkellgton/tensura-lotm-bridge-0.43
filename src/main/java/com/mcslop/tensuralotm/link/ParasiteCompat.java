package com.mcslop.tensuralotm.link;

import de.jakob.lotm.beyonders.abilities.error.parasitism.ParasiteApi;
import de.jakob.lotm.beyonders.abilities.error.parasitism.ParasiteState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * While an Error Beyonder is parasitizing (hidden in a host, spectating through it or controlling it),
 * LOTM switches them to spectator mode. Tensura refuses every skill from a spectator, which locked LOTM
 * abilities (including the one to leave the host) out of Tensura's slots. This tells the bridge when that is the case.
 */
public final class ParasiteCompat {

    public static boolean isAway(LivingEntity entity) {
        if (!(entity instanceof Player player)) return false;
        try {
            ParasiteState state = ParasiteApi.state(player);
            return state != null && (state.isHidden() || state.isSpectating() || state.isControlling());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private ParasiteCompat() {}
}
