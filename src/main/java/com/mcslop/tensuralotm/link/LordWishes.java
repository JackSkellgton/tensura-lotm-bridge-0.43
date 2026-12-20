package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.FxHandler;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The Miracle of the Lord of Mysteries: a wheel of four wishes (client/WishWheel), each with its own rest. Make everyone whole, undo what was
 * destroyed, call back the fallen, or lend somebody the strength of a King of Angels.
 */
public final class LordWishes {
    private LordWishes() {}

    public static final int RESTORE = 0, REBUILD = 1, RETURN = 2, POWER = 3;
    public static final String[] NAMES = {"restore", "rebuild", "return", "power"};
    private static final int[] RESTS = {60, 60, 300, 30};
    public static final double REBUILD_RADIUS = 48;
    private static final int POWER_TICKS = 20 * 300, AT_ONCE = 5;

    private static final Map<UUID, long[]> READY = new HashMap<>();

    /** Somebody who was lent a King of Angels' strength. */
    private static final class Favour {
        private final ServerLevel level;
        private final long until;
        private boolean spent;
        private long struck;

        private Favour(ServerLevel level, long until) {
            this.level = level;
            this.until = until;
        }
    }

    private static final Map<UUID, Favour> FAVOURED = new HashMap<>();

    // ---- the wheel ----------------------------------------------------------------------------------------------------------------------
    public record Open(List<Integer> rests, int lost, List<Component> fallen) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TensuraLotm.id("wishes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), Open::rests,
                ByteBufCodecs.VAR_INT, Open::lost, ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(16)), Open::fallen, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Wish(int which) implements CustomPacketPayload {
        public static final Type<Wish> TYPE = new Type<>(TensuraLotm.id("wish"));
        public static final StreamCodec<FriendlyByteBuf, Wish> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Wish::which, Wish::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Set by the client. */
    public static Consumer<Open> opener = open -> {};

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional()
                .playToClient(Open.TYPE, Open.CODEC, (open, context) -> context.enqueueWork(() -> opener.accept(open)))
                .playToServer(Wish.TYPE, Wish.CODEC, (wish, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer p) grant(p, wish.which());
                }));
    }

    public static void open(ServerPlayer p) {
        if (!p.connection.hasChannel(Open.TYPE)) return;
        PacketDistributor.sendToPlayer(p, new Open(java.util.stream.IntStream.range(0, 4).mapToObj(i -> rest(p, i)).toList(),
                History.lostNear(p.serverLevel(), p.position(), REBUILD_RADIUS), History.fallen(p).stream().limit(8).toList()));
    }

    /** Seconds until this wish can be made again. */
    public static int rest(ServerPlayer p, int wish) {
        long[] ready = READY.get(p.getUUID());
        return ready == null ? 0 : (int) Math.max(0, (ready[wish] - SignaturePowers.now() + 19) / 20);
    }

    /** @return whether it was granted */
    public static boolean grant(ServerPlayer p, int wish) {
        if (wish < 0 || wish >= NAMES.length || !p.isAlive() || p.isSpectator() || !LordOfMysteries.isLord(p)) return false;
        if (rest(p, wish) > 0) {
            say(p, "resting", rest(p, wish));
            return false;
        }
        boolean granted = switch (wish) {
            case RESTORE -> restore(p);
            case REBUILD -> rebuild(p);
            case RETURN -> bringBack(p);
            default -> power(p);
        };
        if (granted) {
            READY.computeIfAbsent(p.getUUID(), k -> new long[4])[wish] = SignaturePowers.now() + 20L * RESTS[wish];
            PowerLooks.on(p, PowerLooks.Kind.WISH, 90, 1);
            p.serverLevel().playSound(null, p.blockPosition(), ModSounds.MIRACLE_STAR.get(), SoundSource.PLAYERS, 3, 1);
        }
        return granted;
    }

    private static void say(ServerPlayer p, String key, Object... args) {
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.wish." + key, args).withColor(0xffe9a8));
    }

    // ---- the wishes ----------------------------------------------------------------------------------------------------------------------
    /** Every ally within 64 blocks is healed, cleansed, fed, and for five seconds beyond harm; their Resurrection is theirs again. */
    private static boolean restore(ServerPlayer p) {
        List<LivingEntity> friends = UniquenessSkill.allies(p, 64);
        for (LivingEntity a : friends) {
            SignaturePowers.later(24 + (int) (a.distanceTo(p) / 6), () -> {
                if (!a.isAlive() || !(a.level() instanceof ServerLevel level)) return;
                FxHandler.play(level, "miracle_manifest", a.position(), 1);
                a.setHealth(a.getMaxHealth());
                a.clearFire();
                for (MobEffectInstance inst : List.copyOf(a.getActiveEffects())) if (!inst.getEffect().value().isBeneficial()) a.removeEffect(inst.getEffect());
                UniquenessSkill.effect(a, MobEffects.DAMAGE_RESISTANCE, 100, 4);
                UniquenessSkill.effect(a, MobEffects.ABSORPTION, 1200, 9);
                if (a instanceof ServerPlayer sp) {
                    sp.getFoodData().setFoodLevel(20);
                    sp.getFoodData().setSaturation(20);
                    LordOfMysteriesSkill.resetResurrection(sp);
                }
                PowerLooks.blessed(a);
            });
        }
        say(p, "restore.done", friends.size());
        return true;
    }

    private static boolean rebuild(ServerPlayer p) {
        int lost = History.lostNear(p.serverLevel(), p.position(), REBUILD_RADIUS);
        if (lost == 0) {
            say(p, "rebuild.nothing");
            return false;
        }
        ServerLevel level = p.serverLevel();
        Vec3 here = p.position();
        SignaturePowers.later(24, () -> History.rebuild(level, here, REBUILD_RADIUS));
        say(p, "rebuild.done", lost);
        return true;
    }

    private static boolean bringBack(ServerPlayer p) {
        if (History.fallen(p).isEmpty()) {
            say(p, "return.nobody");
            return false;
        }
        SignaturePowers.later(24, () -> {
            List<Component> back = History.bringBack(p, AT_ONCE);
            if (!back.isEmpty()) say(p, "return.done", ComponentUtils.formatList(back, c -> c));
        });
        return true;
    }

    /** Five minutes as a King of Angels: no blow takes more than a quarter, the first death is undone, and every blow takes a share of the whole. */
    private static boolean power(ServerPlayer p) {
        LivingEntity aimed = LordOfMysteriesSkill.lookedAt(p, 48);
        LivingEntity t = aimed == null || UniquenessSkill.foes(p, 64).contains(aimed) ? p : aimed;
        FAVOURED.put(t.getUUID(), new Favour((ServerLevel) t.level(), SignaturePowers.now() + POWER_TICKS));
        t.setHealth(t.getMaxHealth());
        if (t instanceof ServerPlayer b && BeyonderData.isBeyonder(b)) BeyonderData.setSpirituality(b, BeyonderData.getMaxSpirituality(b));
        var existence = TensuraStorages.getExistenceFrom(t);
        if (existence != null) {
            if (t.getAttribute(TensuraAttributes.MAX_MAGICULE) != null) existence.setMagicule(Math.max(existence.getMagicule(), t.getAttributeValue(TensuraAttributes.MAX_MAGICULE)));
            if (t.getAttribute(TensuraAttributes.MAX_AURA) != null) existence.setAura(Math.max(existence.getAura(), t.getAttributeValue(TensuraAttributes.MAX_AURA)));
        }
        FxHandler.play((ServerLevel) t.level(), "hermit_star_pillar", t.position(), 2);
        FxHandler.playOnBody((ServerLevel) t.level(), "miracle_effect", t);
        say(p, "power.done", t.getName());
        if (t instanceof ServerPlayer other && other != p) say(other, "power.yours");
        return true;
    }

    private static Favour favour(LivingEntity e) {
        Favour f = FAVOURED.isEmpty() ? null : FAVOURED.get(e.getUUID());
        return f == null || f.until < SignaturePowers.now() ? null : f;
    }

    public static boolean favoured(LivingEntity e) {
        return favour(e) != null;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity on = event.getEntity();
        if (on.level().isClientSide() || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (favour(on) != null) event.setNewDamage(Math.min(event.getNewDamage(), on.getMaxHealth() * 0.25f));
        if (!(event.getSource().getEntity() instanceof LivingEntity by) || by == on || event.getNewDamage() <= 0) return;
        Favour f = favour(by);
        if (f == null || f.struck == SignaturePowers.now()) return;
        f.struck = SignaturePowers.now();
        SignaturePowers.later(1, () -> SignaturePowers.strike(by, on, SignaturePowers.share(on, LordOfMysteriesSkill.isBoss(on) ? 0.015 : 0.06)));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        Favour f = e.level().isClientSide() || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? null : favour(e);
        if (f == null || f.spent) return;
        f.spent = true;
        event.setCanceled(true);
        e.setHealth(e.getMaxHealth());
        ServerLevel level = (ServerLevel) e.level();
        PowerLooks.blessed(e);
        level.playSound(null, e.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1, 0.8f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (FAVOURED.isEmpty() || SignaturePowers.now() % 10 != 0) return;
        FAVOURED.values().removeIf(f -> f.until < SignaturePowers.now());
        FAVOURED.forEach((id, f) -> {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                if (!(level.getEntity(id) instanceof LivingEntity e)) continue;
                double turn = SignaturePowers.now() * 0.15;
                level.sendParticles(ParticleTypes.END_ROD, e.getX() + Math.cos(turn) * 0.8, e.getY(0.6), e.getZ() + Math.sin(turn) * 0.8, 1, 0, 0.2, 0, 0.01);
            }
        });
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        READY.clear();
        FAVOURED.clear();
    }
}
