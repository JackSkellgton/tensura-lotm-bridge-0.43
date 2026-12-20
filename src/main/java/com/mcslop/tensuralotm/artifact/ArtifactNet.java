package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What the artifacts' keys and screens send to the server, and what the server tells the clients back. */
public final class ArtifactNet {
    private ArtifactNet() {}

    // ---- client side: what the server last said (plain data, so a dedicated server can load this class) -------------
    /** Player entity id -> how Arrodes floats beside them: AWAY, IDLE, LISTENING. */
    public static final Map<Integer, Integer> FLOATING = new ConcurrentHashMap<>();
    /** Player entity id -> when she last spoke (System.currentTimeMillis). */
    public static final Map<Integer, Long> SPOKE = new ConcurrentHashMap<>();
    /** The last lines between this player and the mirror, oldest first. */
    public static final List<String> MIRROR_LOG = new ArrayList<>();
    public static String phobia = "";
    public static long phobiaUntil;

    public static final int AWAY = 0, IDLE = 1, LISTENING = 2, SPEAKS = 3;

    public static void clearClient() {
        FLOATING.clear();
        SPOKE.clear();
        MIRROR_LOG.clear();
        phobia = "";
    }

    // ---- packets ----------------------------------------------------------------------------------------------------
    /** A key or button: "use" the artifact in hand, "knell_mode" id, "knell_cycle" ±1, "knell_status", "brooch_cycle" ±1, "brooch_spell" name, "bottle_open", "bottle_drug", "emblem_light", "vessel_steal", "vessel_cast", "vessel_form" number, "vessel_cycle" ±1, "ashes_open", "ashes_heart", "puppet_down", "mirror_show", "mirror_self", "arrodes_ask" a listed question, "arrodes_say" own words, "arrodes_float", "arrodes_lightning", "arrodes_mirror". */
    public record Act(String action, String arg) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(TensuraLotm.id("artifact_act"));
        public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Act::action, ByteBufCodecs.stringUtf8(256), Act::arg, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Look(int entity, int state) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(TensuraLotm.id("arrodes_look"));
        public static final StreamCodec<FriendlyByteBuf, Look> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Look::entity, ByteBufCodecs.VAR_INT, Look::state, Look::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** "mirror" with a spoken line, or "phobia" with "name|ticks left". */
    public record Note(String kind, String text) implements CustomPacketPayload {
        public static final Type<Note> TYPE = new Type<>(TensuraLotm.id("artifact_note"));
        public static final StreamCodec<FriendlyByteBuf, Note> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Note::kind, ByteBufCodecs.STRING_UTF8, Note::text, Note::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToServer(Act.TYPE, Act.CODEC, ArtifactNet::onAct);
        r.playToClient(Look.TYPE, Look.CODEC, ArtifactNet::onLook);
        r.playToClient(Note.TYPE, Note.CODEC, ArtifactNet::onNote);
    }

    static void note(ServerPlayer sp, String kind, String text) {
        if (sp.connection.hasChannel(Note.TYPE)) PacketDistributor.sendToPlayer(sp, new Note(kind, text));
    }

    /** To the holder and everyone who sees them. */
    static void look(ServerPlayer holder, int state) {
        Look look = new Look(holder.getId(), state);
        if (holder.connection.hasChannel(Look.TYPE)) PacketDistributor.sendToPlayersTrackingEntityAndSelf(holder, look);
    }

    private static void onAct(Act act, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) act(sp, act.action(), act.arg());
        });
    }

    public static void act(ServerPlayer sp, String action, String arg) {
        if (AntigonusPuppetItem.stage(sp) >= 1) return;                // these hands are not theirs now
        ItemStack gun = sp.getMainHandItem();
        switch (action) {
            case "use" -> {                               // what a right click does; sneaking means the same as there
                for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
                    ItemStack held = sp.getItemInHand(hand);
                    if (!(held.getItem() instanceof ArrodesItem || held.getItem() instanceof SunBroochItem || held.getItem() instanceof PoisonBottleItem
                            || held.getItem() instanceof SunEmblemItem || held.getItem() instanceof BloodVesselItem || held.getItem() instanceof SelenaAshesItem
                            || held.getItem() instanceof AntigonusPuppetItem || held.getItem() instanceof SpiritMirrorItem)) continue;
                    if (!sp.getCooldowns().isOnCooldown(held.getItem())) held.use(sp.level(), sp, hand);
                    return;
                }
            }
            case "knell_mode" -> {
                if (DeathKnellItem.isGun(gun)) DeathKnellItem.changeMode(sp, gun, KnellMode.of(arg));
            }
            case "knell_cycle" -> {
                if (DeathKnellItem.isGun(gun)) DeathKnellItem.changeMode(sp, gun, DeathKnellItem.mode(gun).step("-1".equals(arg) ? -1 : 1));
            }
            case "knell_status" -> {
                String p = DeathKnellItem.phobia(sp);
                note(sp, "phobia", p == null ? "|0" : p.toLowerCase(java.util.Locale.ROOT) + "|" + DeathKnellItem.phobiaLeft(sp));
            }
            case "brooch_cycle" -> {
                ItemStack brooch = gun.getItem() instanceof SunBroochItem ? gun : sp.getOffhandItem();
                if (brooch.getItem() instanceof SunBroochItem) SunBroochItem.cycle(sp, brooch, "-1".equals(arg) ? -1 : 1);
            }
            case "brooch_spell" -> SunBroochItem.choose(sp, arg);
            case "bottle_open" -> {
                ItemStack bottle = PoisonBottleItem.find(sp);
                if (!bottle.isEmpty()) PoisonBottleItem.toggle(sp, bottle);
            }
            case "bottle_drug" -> PoisonBottleItem.brew(sp);
            case "emblem_light" -> {
                ItemStack emblem = SunEmblemItem.find(sp);
                if (!emblem.isEmpty()) SunEmblemItem.toggle(sp, emblem);
            }
            case "vessel_steal", "vessel_cast", "vessel_form", "vessel_cycle" -> {
                ItemStack vessel = BloodVesselItem.find(sp);
                if (vessel.isEmpty()) return;
                switch (action) {
                    case "vessel_steal" -> BloodVesselItem.aim(sp, vessel);
                    case "vessel_cast" -> BloodVesselItem.cast(sp, vessel);
                    case "vessel_cycle" -> BloodVesselItem.cycle(sp, vessel, "-1".equals(arg) ? -1 : 1);
                    default -> {
                        if (arg.matches("\\d{1,2}")) BloodVesselItem.form(sp, vessel, Integer.parseInt(arg));
                    }
                }
            }
            case "ashes_open" -> SelenaAshesItem.toggle(sp);
            case "ashes_heart" -> SelenaAshesItem.offer(sp);
            case "puppet_down" -> AntigonusPuppetItem.setDown(sp, AntigonusPuppetItem.find(sp));
            case "mirror_show", "mirror_self" -> {
                if (!SpiritMirrorItem.find(sp).isEmpty()) SpiritMirrorItem.hold(sp, action.equals("mirror_self"));
            }
            case "arrodes_ask" -> ArrodesItem.ask(sp, arg, false);
            case "arrodes_say" -> ArrodesItem.ask(sp, arg, true);
            case "arrodes_float" -> ArrodesCompanion.toggle(sp);
            case "arrodes_lightning" -> ArrodesItem.strikeAt(sp);
            case "arrodes_mirror" -> ArrodesItem.throughTheMirror(sp);
            default -> { }
        }
    }

    private static void onLook(Look look, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (look.state() == SPEAKS) SPOKE.put(look.entity(), System.currentTimeMillis());
            else if (look.state() == AWAY) FLOATING.remove(look.entity());
            else FLOATING.put(look.entity(), look.state());
        });
    }

    private static void onNote(Note note, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (note.kind().equals("mirror")) {
                MIRROR_LOG.add(note.text());
                while (MIRROR_LOG.size() > 60) MIRROR_LOG.remove(0);
            } else if (note.kind().equals("phobia")) {
                int bar = note.text().indexOf('|');
                if (bar < 0) return;
                phobia = note.text().substring(0, bar);
                phobiaUntil = System.currentTimeMillis() + Long.parseLong(note.text().substring(bar + 1)) * 50L;
            }
        });
    }
}
