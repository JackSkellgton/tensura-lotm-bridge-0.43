package com.mcslop.tensuralotm.client;

import de.jakob.lotm.rendering.DiscernmentRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * LOTM draws a shapeshifted player with a dummy copy of the mob and adds 1 to the dummy's age every frame it draws.
 * GeckoLib mobs (every Tensura mob) time all their animations from that age, so at 60+ fps they animate several
 * times too fast and jitter. Before such a dummy is drawn we give it its owner's real age instead.
 */
public final class ShapeshiftFix {

    public static void beforeRender(Entity entity) {
        if (entity == null || entity instanceof Player || !DiscernmentRenderer.shapeshifter.contains(entity.getUUID())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Player player : mc.level.players()) {
            if (player.getX() == entity.getX() && player.getY() == entity.getY() && player.getZ() == entity.getZ()) {
                entity.tickCount = player.tickCount;
                return;
            }
        }
    }

    private ShapeshiftFix() {}
}
