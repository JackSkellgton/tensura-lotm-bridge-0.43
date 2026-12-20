package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.LesserPowers;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** "Which one is me?": the stand-ins drawn where a Fool's marionettes are, for as long as they wear the Fool's face. */
public final class BorrowedFaces {
    private BorrowedFaces() {}

    private static final Map<Integer, StandIn> DRAWN = new HashMap<>();

    /** Looks and walks like the master, stands and turns like the marionette. Never part of the world. */
    private static final class StandIn extends RemotePlayer {
        private int ticked = -1;

        StandIn(ClientLevel level, GameProfile profile) {
            super(level, profile);
            entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 127);
        }

        void follow(LivingEntity e, @Nullable Player master) {
            setPos(e.getX(), e.getY(), e.getZ());
            xo = e.xo;
            yo = e.yo;
            zo = e.zo;
            xOld = e.xOld;
            yOld = e.yOld;
            zOld = e.zOld;
            setYRot(e.getYRot());
            setXRot(e.getXRot());
            yRotO = e.yRotO;
            xRotO = e.xRotO;
            yBodyRot = e.yBodyRot;
            yBodyRotO = e.yBodyRotO;
            yHeadRot = e.yHeadRot;
            yHeadRotO = e.yHeadRotO;
            attackAnim = e.attackAnim;
            oAttackAnim = e.oAttackAnim;
            swingingArm = e.swingingArm;
            hurtTime = e.hurtTime;
            hurtDuration = e.hurtDuration;
            setOnGround(e.onGround());
            if (ticked == e.tickCount) return;
            ticked = tickCount = e.tickCount;
            walkAnimation.update(Math.min(1, e.walkAnimation.speed()), 1);
            if (master != null) for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY) setItemSlot(slot, master.getItemBySlot(slot));
        }
    }

    /** Whom to draw instead of this one, or null. */
    @Nullable
    public static Entity of(Entity e) {
        if (LesserPowers.FACES.isEmpty() || !(e instanceof LivingEntity alive) || e instanceof Player) return null;
        if (DRAWN.size() > LesserPowers.FACES.size()) DRAWN.keySet().retainAll(LesserPowers.FACES.keySet());
        LesserPowers.Borrowed face = LesserPowers.FACES.get(e.getId());
        if (face == null) return null;
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(face.of());
        if (info == null || !(e.level() instanceof ClientLevel level) || face.until() < System.currentTimeMillis()) {
            LesserPowers.FACES.remove(e.getId());
            DRAWN.remove(e.getId());
            return null;
        }
        StandIn s = DRAWN.get(e.getId());
        if (s == null || s.level() != level || !s.getUUID().equals(face.of())) DRAWN.put(e.getId(), s = new StandIn(level, info.getProfile()));
        s.follow(alive, level.getPlayerByUUID(face.of()));
        return s;
    }

    public static void clear() {
        LesserPowers.FACES.clear();
        DRAWN.clear();
    }
}
