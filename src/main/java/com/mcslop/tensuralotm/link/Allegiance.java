package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.attachments.MarionetteComponent;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.AllyUtil;
import de.jakob.lotm.util.helper.subordinates.SubordinateUtils;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * One idea of "my side" for both mods. LOTMCraft knows marionettes, subordinates and allies; Tensura knows the named, the
 * summoned and the tamed; neither knew the other's. Both now ask here as well: two beings are on one side if the same
 * player stands behind them, or if the players behind them are allies.
 */
public final class Allegiance {
    private Allegiance() {}

    private static final int DEPTH = 4;                                // a named one may have marionettes of its own

    /** Whoever this being answers to directly, or null. Players answer to nobody. */
    @Nullable
    public static UUID master(LivingEntity e) {
        if (e instanceof Player) return null;
        if (e.hasData(ModAttachments.MARIONETTE_COMPONENT.get())) {
            MarionetteComponent c = e.getData(ModAttachments.MARIONETTE_COMPONENT.get());
            if (c.isMarionette()) {
                UUID controller = uuid(c.getControllerUUID());
                if (controller != null) return controller;
            }
        }
        if (e.hasData(ModAttachments.SUBORDINATE_COMPONENT.get())) {
            UUID controller = SubordinateUtils.getControllerUUID(e);
            if (controller != null) return controller;
        }
        UUID broken = MindLink.serves(e);
        if (broken != null) return broken;
        UUID risen = SignaturePowers.risenFor(e);
        if (risen != null) return risen;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return o.getOwnerUUID();
        return TensuraStorages.getExistenceFrom(e) == null ? null : SubordinateHelper.getSubordinateOwnerUUID(e);
    }

    /** For Tensura's own questions: whom does this one follow, whichever mod says so? */
    @Nullable
    public static UUID followed(LivingEntity e) {
        return e.level().isClientSide() || !BridgeConfig.SHARED_ALLEGIANCE.get() ? null : master(e);
    }

    @Nullable
    private static UUID uuid(@Nullable String s) {
        if (s == null || s.length() != 36) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** On the server: do these two belong together, whichever mod says so? */
    public static boolean sameSide(LivingEntity a, LivingEntity b) {
        if (a == b) return true;
        if (FoolingForms.atOdds(a, b)) return false;
        if (!(a.level() instanceof ServerLevel level) || !BridgeConfig.SHARED_ALLEGIANCE.get()) return false;
        if (AbilityUtil.ignoreAllies.containsKey(a.getUUID())) return false;                       // in a frenzy
        UUID x = head(level, a), y = head(level, b);
        if (x.equals(y)) return true;
        return entity(level, a, x) instanceof LivingEntity one && entity(level, b, y) instanceof LivingEntity two
                && one.hasData(ModAttachments.ALLY_COMPONENT.get()) && two.hasData(ModAttachments.ALLY_COMPONENT.get())
                && AllyUtil.areAllies(one, two) && AllyUtil.areAllies(two, one);
    }

    /**
     * For LOTMCraft's own question: what it already answers for its own (a controller may well spend their marionette) is
     * left alone, only Tensura's ties are added.
     */
    public static boolean spares(LivingEntity source, LivingEntity target) {
        if (source == target || source.level().isClientSide()) return false;
        if (target.hasData(ModAttachments.MARIONETTE_COMPONENT.get()) && target.getData(ModAttachments.MARIONETTE_COMPONENT.get()).isMarionette()
                && source.getUUID().toString().equals(target.getData(ModAttachments.MARIONETTE_COMPONENT.get()).getControllerUUID())) return false;
        if (target.hasData(ModAttachments.SUBORDINATE_COMPONENT.get()) && SubordinateUtils.isSubordinateOf(target, source.getUUID())) return false;
        return sameSide(source, target);
    }

    /** The one at the top of the chain: the being itself if it has no master. */
    private static UUID head(ServerLevel level, LivingEntity e) {
        UUID at = e.getUUID();
        LivingEntity here = e;
        for (int i = 0; i < DEPTH; i++) {
            UUID up = master(here);
            if (up == null || up.equals(at)) return at;
            at = up;
            if (!(level.getEntity(up) instanceof LivingEntity next) || next == e) return at;
            here = next;
        }
        return at;
    }

    @Nullable
    private static Entity entity(ServerLevel level, LivingEntity known, UUID id) {
        return known.getUUID().equals(id) ? known : level.getEntity(id);
    }
}
