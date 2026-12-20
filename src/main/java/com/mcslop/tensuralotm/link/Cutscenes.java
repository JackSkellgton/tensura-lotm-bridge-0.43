package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The cutscenes: a Beyonder losing control, a Divine Kingdom opening, and the return of the Lord of Mysteries. The server only says that one starts; the
 * client plays it (client/CutsceneView). Only the player it is about loses the controls, and can skip it; for everyone else
 * near a kingdom its lights are simply there. Whoever opens one cannot be hurt until they have their eyes back.
 */
public final class Cutscenes {
    private Cutscenes() {}

    public static final int LOST = 0, KINGDOM = 1, RETURN = 2, STILL = 3;
    /** Ticks: how long each lasts, and when in the first the monster stands. */
    public static final int LOST_TICKS = 160, LOST_STANDS = 108, KINGDOM_TICKS = 200, RETURN_TICKS = 270, STILL_TICKS = 140;
    private static final Set<String> KINGDOMS = Set.of("divine_kingdom_manifestation_ability", "divine_kingdom_ability", "divine_kingdom_abyss_ability");
    private static final Map<UUID, Long> BUSY = new ConcurrentHashMap<>();

    /** @param stands how long what it shows in the world stays there, in ticks from the start */
    public record Play(int kind, int entity, Vec3 at, float yaw, String pathway, int color, int stands, boolean self) implements CustomPacketPayload {
        public static final Type<Play> TYPE = new Type<>(TensuraLotm.id("cutscene"));
        public static final StreamCodec<FriendlyByteBuf, Play> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.kind).writeVarInt(p.entity).writeVec3(p.at);
            b.writeFloat(p.yaw);
            b.writeUtf(p.pathway).writeInt(p.color);
            b.writeVarInt(p.stands).writeBoolean(p.self);
        }, b -> new Play(b.readVarInt(), b.readVarInt(), b.readVec3(), b.readFloat(), b.readUtf(), b.readInt(), b.readVarInt(), b.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The one it is about has seen enough, or all of it. */
    public record Seen() implements CustomPacketPayload {
        public static final Type<Seen> TYPE = new Type<>(TensuraLotm.id("cutscene_seen"));
        public static final StreamCodec<FriendlyByteBuf, Seen> CODEC = StreamCodec.unit(new Seen());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Set on the client alone. */
    public static volatile Consumer<Play> player = p -> { };

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToClient(Play.TYPE, Play.CODEC, (p, context) -> context.enqueueWork(() -> player.accept(p)));
        r.playToServer(Seen.TYPE, Seen.CODEC, (p, context) -> context.enqueueWork(() -> BUSY.remove(context.player().getUUID())));
    }

    private static boolean watches(ServerPlayer p) {
        return BridgeConfig.CUTSCENES.get() && !(p instanceof FakePlayer) && p.connection != null && p.connection.hasChannel(Play.TYPE);
    }

    /** The dying player watches their own body get up. @return false if they will not, and it may get up as fast as ever */
    public static boolean lost(ServerPlayer victim, LostControlEntity risen, String pathway) {
        if (!watches(victim)) return false;
        BUSY.put(victim.getUUID(), victim.level().getGameTime() + LOST_TICKS + 10);
        PacketDistributor.sendToPlayer(victim, new Play(LOST, risen.getId(), victim.position(), victim.getYRot(), pathway, SkillFx.color(pathway), LOST_TICKS, true));
        return true;
    }

    /** @param stands how long the kingdom lasts, in ticks */
    public static void kingdom(ServerPlayer owner, int stands) {
        if (!BridgeConfig.CUTSCENES.get()) return;
        String pathway = BeyonderData.isBeyonder(owner) ? BeyonderData.getPathway(owner) : "";
        for (ServerPlayer p : owner.serverLevel().players()) {
            if (p.distanceToSqr(owner) > 128 * 128 || !watches(p)) continue;
            PacketDistributor.sendToPlayer(p, new Play(KINGDOM, owner.getId(), owner.position(), owner.getYRot(), pathway, SkillFx.color(pathway), Math.max(KINGDOM_TICKS, stands), p == owner));
            if (p == owner) BUSY.put(owner.getUUID(), owner.level().getGameTime() + KINGDOM_TICKS);
        }
    }

    /** The Lord of Mysteries has woken: they see it, and everybody else feels time stand still. */
    public static void returned(ServerPlayer lord) {
        if (lord instanceof FakePlayer || lord.connection == null || !lord.connection.hasChannel(Play.TYPE)) return;
        BehindTheDoor.stopTime(lord, STILL_TICKS);
        for (ServerPlayer p : lord.server.getPlayerList().getPlayers()) {
            if (!watches(p)) continue;
            if (p == lord) {
                BUSY.put(p.getUUID(), p.level().getGameTime() + RETURN_TICKS - (BehindTheDoor.timeStandsStill() ? STILL_TICKS : 0));   // the clock stands too
                PacketDistributor.sendToPlayer(p, new Play(RETURN, p.getId(), p.position(), p.getYRot(), "", 0xa9b8ff, RETURN_TICKS, true));
            } else if (BehindTheDoor.timeStandsStill()) {
                PacketDistributor.sendToPlayer(p, new Play(STILL, p.getId(), p.position(), p.getYRot(), "", 0x9aa3b5, STILL_TICKS, false));
            }
        }
    }

    public static boolean busy(ServerPlayer p) {
        Long until = BUSY.get(p.getUUID());
        if (until == null) return false;
        if (p.level().getGameTime() < until) return true;
        BUSY.remove(p.getUUID());
        return false;
    }

    /** A body that is gone sees nobody: the dead who still watch stay for as long as it takes. */
    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.deathTime > 17 && sp.isDeadOrDying() && busy(sp)) sp.deathTime = 17;
    }

    /** LOTMCraft's own Divine Kingdoms open the same way. */
    @SubscribeEvent
    public static void onAbility(AbilityUsedEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && event.getAbility() != null && KINGDOMS.contains(event.getAbility().getId())) kingdom(sp, KINGDOM_TICKS);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && sp.isAlive() && busy(sp) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }
}
