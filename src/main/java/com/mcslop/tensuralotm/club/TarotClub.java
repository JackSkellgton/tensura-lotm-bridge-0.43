package com.mcslop.tensuralotm.club;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.club.ClubJobs.Job;
import com.mcslop.tensuralotm.club.Member.State;
import com.mcslop.tensuralotm.club.Member.Temper;
import com.mcslop.tensuralotm.link.CastleAura;
import com.mcslop.tensuralotm.link.CastleDivination;
import com.mcslop.tensuralotm.link.CastleFogSync;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.skill.SefirahSkill;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.potions.BeyonderPotion;
import de.jakob.lotm.beyonders.potions.PotionRecipeItem;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.item.ModItems;
import de.jakob.lotm.item.PotionIngredient;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Tarot Club, with NPCs at the table. The Sefirah Castle's owner pulls wandering Beyonders above the gray fog, wins
 * them over (they come to trust, or they are afraid), and gives them a card. From then on they can be sent for ingredients,
 * formulas, characteristics, ores, places, money and believers, called to a gathering once a day, or taken along as
 * companions (MemberEntity). They sit at the table only while a gathering is held; otherwise they live their own lives, win
 * believers for their master and, once strong enough, lead subordinates of their own. Who they are, what they think and what they are doing is data (Member), so they cost nothing
 * while they are away.
 */
public final class TarotClub {
    private TarotClub() {}

    public static final int JOIN_TRUST = 30, JOIN_FEAR = 50;
    private static final int GRAY = 0x9aa3b5, GOLD = 0xe0c070, RED = 0xd0605c;
    private static final long GUEST_STAYS = 20 * 60 * 10;
    private static final long DAY = 24000;

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TensuraLotm.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<MemberEntity>> MEMBER = ENTITIES.register("tarot_member",
            () -> EntityType.Builder.<MemberEntity>of(MemberEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(6).updateInterval(2).noSave().noSummon()
                    .build("tensuralotm:tarot_member"));

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(MEMBER.get(), BeyonderNPCEntity.createAttributes().build()));
        modBus.addListener(TarotClub::registerPayloads);
        NeoForge.EVENT_BUS.register(TarotClub.class);
    }

    // ---- the record -------------------------------------------------------------------------------------------------
    /** One owner's club. */
    public static final class Club {
        public final List<Member> members = new ArrayList<>();
        /** The day of the last gathering and the last day that was counted, when the next guest can be pulled, and the faithful. */
        public long gathered = -1, day = -1, nextPull;
        public int believers;
        /** Until when the gathering now held goes on, 0 for none, and whether even those on a task were called. Not written down. */
        public long meeting;
        public boolean forced;

        /** Everyone who believes in the owner, whoever won them over. */
        public int faith() {
            return believers + members.stream().mapToInt(m -> m.flock).sum();
        }

        @Nullable
        public Member get(UUID id) {
            for (Member m : members) if (m.id.equals(id)) return m;
            return null;
        }

        public int count(State state) {
            return (int) members.stream().filter(m -> m.state == state).count();
        }

        public int size() {
            return members.size() - count(State.GUEST);
        }
    }

    private static final class Store extends SavedData {
        final Map<UUID, Club> clubs = new HashMap<>();

        static Store load(CompoundTag tag, HolderLookup.Provider lookup) {
            Store store = new Store();
            CompoundTag all = tag.getCompound("clubs");
            for (String owner : all.getAllKeys()) {
                CompoundTag t = all.getCompound(owner);
                Club club = new Club();
                club.gathered = t.getLong("Gathered");
                club.day = t.getLong("Day");
                club.nextPull = t.getLong("NextPull");
                club.believers = t.getInt("Believers");
                for (Tag m : t.getList("Members", Tag.TAG_COMPOUND)) {
                    try {
                        club.members.add(Member.load((CompoundTag) m, lookup));
                    } catch (RuntimeException ex) {
                        TensuraLotm.LOGGER.warn("A Tarot Club member could not be read: {}", ex.toString());
                    }
                }
                store.clubs.put(UUID.fromString(owner), club);
            }
            return store;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            CompoundTag all = new CompoundTag();
            clubs.forEach((owner, club) -> {
                CompoundTag t = new CompoundTag();
                t.putLong("Gathered", club.gathered);
                t.putLong("Day", club.day);
                t.putLong("NextPull", club.nextPull);
                t.putInt("Believers", club.believers);
                ListTag members = new ListTag();
                for (Member m : club.members) members.add(m.save(lookup));
                t.put("Members", members);
                all.put(owner.toString(), t);
            });
            tag.put("clubs", all);
            return tag;
        }
    }

    private static Store store(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load, null), "tensuralotm_tarot_club");
    }

    public static Club of(MinecraftServer server, UUID owner) {
        return store(server).clubs.computeIfAbsent(owner, id -> new Club());
    }

    public static Club of(ServerPlayer owner) {
        return of(owner.server, owner.getUUID());
    }

    private static void changed(MinecraftServer server) {
        store(server).setDirty();
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static long today(MinecraftServer server) {
        return server.overworld().getDayTime() / DAY;
    }

    /** How many anchors a club is worth: everyone who trusts its master, every ten believers and every two subordinates. */
    public static int anchors(ServerPlayer owner) {
        Club club = store(owner.server).clubs.get(owner.getUUID());
        return club == null ? 0 : (int) club.members.stream().filter(m -> m.member() && m.trust >= 50).count() + club.faith() / 10
                + club.members.stream().mapToInt(m -> m.led).sum() / 2;
    }

    /** For the fog: the members whose stars shine out in the world. */
    public static List<Member> away(ServerPlayer owner) {
        Club club = store(owner.server).clubs.get(owner.getUUID());
        return club == null ? List.of() : club.members.stream().filter(m -> m.member() && !seated(owner, club, m)).toList();
    }

    // ---- packets ----------------------------------------------------------------------------------------------------
    /** The whole club, and what was just said. Members travel as their own records. */
    public record View(boolean open, CompoundTag club, List<Component> said) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(TensuraLotm.id("tarot_club"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, View::open,
                ByteBufCodecs.TRUSTED_COMPOUND_TAG, View::club, ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), View::said, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Act(String op, String member, String arg, String key) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(TensuraLotm.id("tarot_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(16), Act::op,
                ByteBufCodecs.stringUtf8(40), Act::member, ByteBufCodecs.stringUtf8(32), Act::arg, ByteBufCodecs.stringUtf8(200), Act::key, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client side: what the server last said. */
    public static volatile View clientView;
    /** Set by the client to show the screen. */
    public static Runnable opener = () -> {};

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToServer(Act.TYPE, Act.CODEC, TarotClub::onAct);
        r.playToClient(View.TYPE, View.CODEC, (view, context) -> context.enqueueWork(() -> {
            clientView = view;
            if (view.open()) opener.run();
        }));
    }

    private static void onAct(Act act, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp) || !sp.isAlive() || !mayLead(sp)) return;
            UUID id;
            try {
                id = act.member().isEmpty() ? null : UUID.fromString(act.member());
            } catch (IllegalArgumentException ex) {
                return;
            }
            act(sp, act.op(), id, act.arg(), act.key());
        });
    }

    public static boolean mayLead(ServerPlayer sp) {
        return BridgeConfig.CLUB.get() && SefirahSkill.ownsCastle(sp);
    }

    /** Opens the screen, on this member if one is given. */
    public static boolean open(ServerPlayer sp, @Nullable UUID focus) {
        if (!mayLead(sp)) return false;
        send(sp, true, focus, List.of());
        return true;
    }

    private static void send(ServerPlayer sp, boolean open, @Nullable UUID focus, List<Component> said) {
        if (sp.connection == null || !sp.connection.hasChannel(View.TYPE)) return;
        Club club = of(sp);
        CompoundTag t = new CompoundTag();
        ListTag members = new ListTag();
        for (Member m : club.members) members.add(m.save(sp.registryAccess()));
        t.put("Members", members);
        t.putLong("Now", now(sp.server));
        t.putLong("Today", today(sp.server));
        t.putLong("Gathered", club.gathered);
        t.putLong("NextPull", club.nextPull);
        t.putInt("Believers", club.faith());
        t.putLong("Meeting", club.meeting);
        ListTag here = new ListTag();
        for (Member m : club.members) if (seated(sp, club, m)) here.add(StringTag.valueOf(m.id.toString()));
        t.put("Here", here);
        t.putInt("Cost", BridgeConfig.CLUB_FORCE_TRUST.get());
        t.putInt("Max", BridgeConfig.CLUB_MEMBERS.get());
        t.putInt("Companions", BridgeConfig.CLUB_COMPANIONS.get());
        t.putDouble("Minutes", BridgeConfig.CLUB_JOB_MINUTES.get());
        t.putBoolean("Castle", inCastle(sp));
        t.putInt("Sequence", BeyonderData.isBeyonder(sp) ? BeyonderData.getSequence(sp) : 10);
        t.putString("Pathway", BeyonderData.isBeyonder(sp) ? BeyonderData.getPathway(sp) : "");
        if (focus != null) t.putUUID("Focus", focus);
        if (open) {
            ListTag places = new ListTag();
            for (String place : CastleDivination.placesToScout(sp)) places.add(StringTag.valueOf(place));
            t.put("Places", places);
        }
        PacketDistributor.sendToPlayer(sp, new View(open, t, said));
    }

    private static boolean inCastle(ServerPlayer sp) {
        return CastleAura.isCastle(sp.level());
    }

    // ---- what the master does ---------------------------------------------------------------------------------------
    /** Every order from the screen. Returns what was said, which the screen shows; tests read it too. */
    public static List<Component> act(ServerPlayer sp, String op, @Nullable UUID id, String arg, String key) {
        Club club = of(sp);
        Member m = id == null ? null : club.get(id);
        List<Component> said = new ArrayList<>();
        if (m == null && !List.of("sync", "pull", "gather", "force", "end").contains(op)) return said;
        switch (op) {
            case "pull" -> pull(sp, club, said);
            case "gather" -> gather(sp, club, said);
            case "force" -> force(sp, club, said);
            case "end" -> end(sp, club, said);
            case "talk" -> talk(sp, m, said);
            case "gift" -> gift(sp, m, said);
            case "awe" -> awe(sp, m, said);
            case "invite" -> invite(sp, club, m, said);
            case "away" -> sendAway(sp, club, m, said);
            case "follow" -> follow(sp, club, m, said);
            case "home" -> goHome(sp, m, said);
            case "behave" -> behave(sp, m, arg);
            case "job" -> {
                Job job = Job.of(arg);
                if (job != null) begin(sp, m, job, key, said);
            }
            case "collect" -> collect(sp, m, said);
            default -> {}
        }
        changed(sp.server);
        send(sp, false, null, said);
        return said;
    }

    /** At the table now: a guest whenever the master is there, a member only for a gathering, or when they have just joined. */
    private static boolean seated(ServerPlayer sp, Club club, Member m) {
        if (!inCastle(sp)) return false;
        return switch (m.state) {
            case GUEST -> true;
            case CASTLE -> m.stays || club.meeting > now(sp.server);
            case JOB, REST -> club.forced && club.meeting > now(sp.server);
            case FOLLOW -> false;
        };
    }

    /** Present, so they can be spoken to: at the table with the master, or at the master's side. */
    private static boolean present(ServerPlayer sp, Member m, List<Component> said) {
        if (m.state == State.FOLLOW || seated(sp, of(sp), m)) return true;
        said.add(t(m.state == State.JOB || m.state == State.REST ? "away" : "only_castle", m.name).withColor(GRAY));
        return false;
    }

    private static boolean pay(ServerPlayer sp, double share, List<Component> said) {
        if (sp.isCreative() || !BeyonderData.isBeyonder(sp)) return true;
        float price = (float) (BeyonderData.getMaxSpirituality(sp) * share);
        if (BeyonderData.getSpirituality(sp) < price) {
            said.add(t("drained").withColor(RED));
            return false;
        }
        BeyonderData.reduceSpirituality(sp, price);
        return true;
    }

    private static int rank(ServerPlayer sp) {
        return BeyonderData.isBeyonder(sp) ? BeyonderData.getSequence(sp) : 9;
    }

    private static void pull(ServerPlayer sp, Club club, List<Component> said) {
        long now = now(sp.server);
        if (!inCastle(sp)) said.add(t("only_castle_pull").withColor(GRAY));
        else if (club.count(State.GUEST) >= 2) said.add(t("guests_wait").withColor(GRAY));
        else if (club.size() + club.count(State.GUEST) >= BridgeConfig.CLUB_MEMBERS.get()) said.add(t("full").withColor(GRAY));
        else if (club.nextPull > now && !sp.isCreative()) said.add(t("fog_rests", clock(club.nextPull - now)).withColor(GRAY));
        else if (pay(sp, BridgeConfig.CLUB_PULL_COST.get(), said)) {
            club.nextPull = now + BridgeConfig.CLUB_PULL_SECONDS.get() * 20L;
            Member guest = newcomer(sp, club);
            said.add(t("arrives", guest.name, CastleDivination.pathwayName(guest.pathway), guest.sequence).withColor(GOLD));
            said.add(says(guest, "arrive"));
            tend(sp, club);
            sound(sp, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 0.6f);
        }
    }

    /** A wandering Beyonder, whoever it is, on a free chair. Weaker ones are far more common, and no one above their host. */
    public static Member newcomer(ServerPlayer sp, Club club) {
        RandomSource random = sp.getRandom();
        Member m = new Member();
        int best = Math.max(BridgeConfig.CLUB_BEST_SEQUENCE.get(), Math.min(9, rank(sp) + 1)), seq = 9;
        while (seq > best && random.nextInt(100) < 58) seq--;
        m.sequence = seq;
        m.pathway = BeyonderData.implementedPathways.get(random.nextInt(BeyonderData.implementedPathways.size()));
        m.temper = Temper.values()[random.nextInt(Temper.values().length)];
        m.name = Names.pick(random, club.members.stream().map(o -> o.name).toList());
        do m.skin = BeyonderNPCEntity.getRandomBeyonderSkin(); while (m.skin.equals("amon"));      // Amon would never be pulled in by anyone
        m.trust = m.temper == Temper.DEVOUT ? 12 : m.temper == Temper.CURIOUS ? 10 : 4;
        // pulled out of their life by something above the fog: the weaker they are beside it, the worse the fright
        m.fear = (int) Math.min(40, (6 + 4 * Math.max(0, seq - rank(sp))) * m.temper.fright);
        m.digestion = random.nextFloat() * 0.6f;
        m.began = now(sp.server);
        m.until = m.began + GUEST_STAYS;
        for (int seat : SEATS) {
            if (club.members.stream().anyMatch(o -> o.seat == seat)) continue;
            m.seat = seat;
            break;
        }
        club.members.add(m);
        changed(sp.server);
        return m;
    }

    private static boolean onceToday(ServerPlayer sp, long last, List<Component> said, String key, Member m) {
        if (last != today(sp.server)) return true;
        said.add(t(key, m.name).withColor(GRAY));
        return false;
    }

    private static void talk(ServerPlayer sp, Member m, List<Component> said) {
        if (!present(sp, m, said) || !onceToday(sp, m.heard, said, "heard_today", m) || !pay(sp, 0.05, said)) return;
        m.heard = today(sp.server);
        int before = m.trust;
        // the higher the one who speaks, the more there is to learn
        m.trust((8 + sp.getRandom().nextInt(6) + Math.max(0, m.sequence - rank(sp))) * m.temper.words);
        m.fear(-4);
        said.add(says(m, "talk"));
        said.add(t("trust_up", m.name, m.trust - before).withColor(GOLD));
    }

    private static void gift(ServerPlayer sp, Member m, List<Component> said) {
        if (!present(sp, m, said)) return;
        ItemStack held = sp.getMainHandItem();
        if (held.isEmpty()) {
            said.add(t("gift_empty").withColor(GRAY));
            return;
        }
        if (held.getItem() instanceof BeyonderPotion potion && potion.getPathway().equals(m.pathway) && potion.getSequence() < m.sequence) {
            advance(sp, m, held, potion, said);
            return;
        }
        if (!onceToday(sp, m.given, said, "given_today", m)) return;
        int each = worth(held);
        if (each <= 0) {
            said.add(t("gift_worthless", m.name, held.getHoverName()).withColor(GRAY));
            return;
        }
        int n = each >= 8 ? 1 : Math.min(held.getCount(), Math.max(1, 24 / each));
        Component what = held.getHoverName();
        held.shrink(n);
        m.given = today(sp.server);
        int before = m.trust;
        m.trust(Math.min(26, each * n) * m.temper.gifts);
        said.add(says(m, "gift"));
        said.add(t("gift_taken", m.name, n, what, m.trust - before).withColor(GOLD));
    }

    /** What one of these is worth to a Beyonder, 0 for nothing. */
    public static int worth(ItemStack stack) {
        if (stack.has(ModDataComponents.SEALED_ARTIFACT_DATA)) return 26;
        if (stack.getItem() instanceof BeyonderCharacteristicItem c) return 12 + (9 - c.getSequence()) * 4;
        if (stack.getItem() instanceof BeyonderPotion p) return 14 + (9 - p.getSequence()) * 4;
        if (stack.getItem() instanceof PotionRecipeItem) return 12;
        if (stack.getItem() instanceof PotionIngredient) return 7;
        if (stack.is(ModItems.ONE_POUND.get())) return 3;
        if (stack.is(Items.NETHERITE_INGOT) || stack.is(Items.ENCHANTED_GOLDEN_APPLE) || stack.is(Items.NETHER_STAR)) return 20;
        if (stack.is(Items.DIAMOND) || stack.is(Items.GOLDEN_APPLE)) return 5;
        if (stack.is(Items.EMERALD)) return 3;
        if (stack.is(ModItems.ONE_SOLI.get()) || stack.is(Items.GOLD_INGOT)) return 1;
        return switch (stack.getRarity()) {
            case COMMON -> stack.isEnchanted() ? 6 : 0;
            case UNCOMMON -> 5;
            case RARE -> 9;
            case EPIC -> 15;
        };
    }

    /** The next potion of their pathway. They drink it once they have digested the last one, never before. */
    private static void advance(ServerPlayer sp, Member m, ItemStack held, BeyonderPotion potion, List<Component> said) {
        if (!m.member()) said.add(t("potion_guest", m.name).withColor(GRAY));
        else if (potion.getSequence() != m.sequence - 1) said.add(t("potion_far", m.name, m.sequence - 1).withColor(GRAY));
        else if (potion.getSequence() < BridgeConfig.CLUB_ADVANCE_TO.get()) said.add(t("potion_limit", m.name).withColor(GRAY));
        else if (potion.getSequence() <= rank(sp)) said.add(t("potion_above", m.name).withColor(GRAY));
        else if (m.digestion < 1f) said.add(t("potion_undigested", m.name, Math.round(m.digestion * 100)).withColor(GRAY));
        else {
            held.shrink(1);
            m.sequence--;
            m.digestion = 0;
            m.trust(25 * m.temper.gifts);
            said.add(t("advanced", m.name, m.sequence, BeyonderData.getSequenceName(m.pathway, m.sequence)).withColor(GOLD));
            MemberEntity body = body(m);
            if (body != null) {
                body.settle(m, sp);
                if (body.level() instanceof ServerLevel level) {
                    com.mcslop.tensuralotm.link.PowerLooks.mist(body);
                }
            }
            sound(sp, SoundEvents.BEACON_POWER_SELECT, 1f, 0.8f);
        }
    }

    private static void awe(ServerPlayer sp, Member m, List<Component> said) {
        if (!present(sp, m, said) || !onceToday(sp, m.awed, said, "awed_today", m)) return;
        if (rank(sp) >= m.sequence) {
            said.add(t("awe_weak", m.name).withColor(GRAY));
            return;
        }
        if (!pay(sp, 0.1, said)) return;
        m.awed = today(sp.server);
        int before = m.fear;
        m.fear((14 + 7 * (m.sequence - rank(sp))) * m.temper.fright);
        m.trust(-m.temper.grudge);
        said.add(says(m, "awe"));
        said.add(t("fear_up", m.name, m.fear - before).withColor(RED));
        MemberEntity body = body(m);
        if (body != null && body.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, body.getX(), body.getY() + 1.2, body.getZ(), 30, 0.5, 0.6, 0.5, 0.02);
        }
        sound(sp, SoundEvents.WARDEN_HEARTBEAT, 2f, 0.7f);
    }

    private static void invite(ServerPlayer sp, Club club, Member m, List<Component> said) {
        if (m.member() || !present(sp, m, said)) return;
        if (m.trust < JOIN_TRUST && m.fear < JOIN_FEAR) {
            said.add(says(m, "refuse"));
            said.add(t("needs", JOIN_TRUST, JOIN_FEAR).withColor(GRAY));
            return;
        }
        boolean willing = m.trust >= JOIN_TRUST;
        m.card = card(club, m.pathway, sp.getRandom());
        m.state = State.CASTLE;
        m.stays = true;
        m.until = 0;
        said.add(says(m, willing ? "join" : "yield"));
        said.add(t("joined", m.name, t("card." + m.card)).withColor(GOLD));
        MemberEntity body = body(m);
        if (body != null) body.title(m);
        sound(sp, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 0.7f);
    }

    private static void sendAway(ServerPlayer sp, Club club, Member m, List<Component> said) {
        for (ItemStack stack : m.haul) give(sp, stack);
        remove(sp.server, sp.getUUID(), club, m);
        AllyUtil.removeAllyOneWay(sp, m.id);
        said.add(t(m.member() ? "released" : "sent_back", m.name).withColor(GRAY));
    }

    private static void remove(MinecraftServer server, UUID owner, Club club, Member m) {
        if (club.members.contains(m)) club.believers += m.flock / 2;                // half of those they won stay without them
        club.members.remove(m);
        MemberEntity body = BODIES.remove(m.id);
        if (body != null) body.discard();
        changed(server);
    }

    private static void follow(ServerPlayer sp, Club club, Member m, List<Component> said) {
        if (m.state == State.FOLLOW) {                       // called back from a post
            m.stay = m.wander = false;
            MemberEntity body = body(m);
            if (body != null) {
                body.setOrderedToSit(false);
                body.setWandering(false);
            }
            said.add(t("comes", m.name).withColor(GRAY));
            return;
        }
        if (m.state != State.CASTLE) {
            said.add(t(m.member() ? "away" : "no_member", m.name).withColor(GRAY));
            return;
        }
        if (club.count(State.FOLLOW) >= BridgeConfig.CLUB_COMPANIONS.get()) {
            said.add(t("enough_companions", BridgeConfig.CLUB_COMPANIONS.get()).withColor(GRAY));
            return;
        }
        m.state = State.FOLLOW;
        m.stay = m.wander = false;
        said.add(says(m, m.cowed() ? "follow_cowed" : "follow"));
        if (inCastle(sp)) said.add(t("waits_outside", m.name).withColor(GRAY));
        dismiss(m);
        tend(sp, club);
    }

    private static void goHome(ServerPlayer sp, Member m, List<Component> said) {
        if (m.state != State.FOLLOW) return;
        m.state = State.CASTLE;
        dismiss(m);
        said.add(t("goes_home", m.name).withColor(GRAY));
    }

    private static void behave(ServerPlayer sp, Member m, String arg) {
        int behaviour = switch (arg) {
            case "passive" -> 1;
            case "aggressive" -> 2;
            case "protect" -> 3;
            default -> 0;
        };
        m.behaviour = behaviour;
        MemberEntity body = body(m);
        if (arg.equals("stay") || arg.equals("wander")) {
            if (body == null) return;
            m.behaviour = body.getBehaviour();
            body.setOrderedToSit(arg.equals("stay"));
            body.setWandering(arg.equals("wander"));
        } else if (body != null) {
            body.setBehaviour(behaviour);
        }
    }

    // ---- tasks ------------------------------------------------------------------------------------------------------
    public static boolean begin(ServerPlayer sp, Member m, Job job, String key, List<Component> said) {
        if (m.state != State.CASTLE && m.state != State.FOLLOW) {
            said.add(t(m.member() ? "away" : "no_member", m.name).withColor(GRAY));
            return false;
        }
        if (!m.haul.isEmpty()) {
            said.add(t("hands_full", m.name).withColor(GRAY));
            return false;
        }
        if (!ClubJobs.valid(m, job, key)) {
            said.add(t(job == Job.ACT ? "digested" : "cannot", m.name).withColor(GRAY));
            return false;
        }
        if (m.state == State.FOLLOW) dismiss(m);
        m.stays = false;
        m.state = State.JOB;
        m.job = job.id();
        m.key = key;
        m.began = now(sp.server);
        m.until = m.began + ClubJobs.ticks(m, job, key, BridgeConfig.CLUB_JOB_MINUTES.get());
        said.add(t("sets_out", m.name, clock(m.until - m.began)).withColor(GOLD));
        changed(sp.server);
        return true;
    }

    /** The time is up: it went well, or it did not. {@code luck} is the roll, 0 to 1; low is good. */
    public static void finish(ServerPlayer sp, Club club, Member m, double luck) {
        Job job = Job.of(m.job);
        RandomSource random = sp.getRandom();
        String key = m.key;
        m.state = State.CASTLE;
        m.job = m.key = "";
        m.until = 0;
        changed(sp.server);
        if (job == null || !ClubJobs.valid(m, job, key) && job != Job.ACT) return;
        double chance = ClubJobs.chance(m, job, key);
        if (luck <= chance) {
            m.jobsDone++;
            m.digestion = Math.min(1f, m.digestion + (job == Job.ACT ? 0.4f : 0.08f));
            m.haul.addAll(ClubJobs.haul(m, job, key, random));
            // who only serves out of fear helps themself first
            if (m.cowed() && m.haul.size() > 1 && random.nextInt(3) == 0) m.haul.remove(random.nextInt(m.haul.size()));
            switch (job) {
                case SCOUT -> {
                    tell(sp, t("back", m.name));
                    CastleDivination.scout(sp, key, 4000 + (9 - m.sequence) * 1500, line -> tell(sp, line.copy()));
                }
                case PREACH -> {
                    int won = (int) Math.round((3 + random.nextInt(4) + (9 - m.sequence) + m.led) * ClubJobs.leadership(m.pathway));
                    club.believers += won;
                    if (BeyonderData.isBeyonder(sp)) sp.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSync(0.15f, sp);
                    tell(sp, t("preached", m.name, won, club.faith()));
                }
                case ACT -> tell(sp, t(m.digestion >= 1f ? "acted_done" : "acted", m.name, Math.round(m.digestion * 100)));
                default -> tell(sp, t(inCastle(sp) ? "back_haul" : "back_haul_castle", m.name));
            }
            return;
        }
        // how badly: the danger of the task, worse the less hope there was
        double bad = random.nextDouble();
        boolean deadly = job == Job.CHARACTERISTIC && BridgeConfig.CLUB_LOSE_CONTROL.get() && chance < 0.6;
        if (deadly && bad < 0.25) {
            loseControl(sp, club, m);
        } else if (bad < job.danger && m.led > 0 && random.nextInt(5) < 3) {          // one of their people took it for them
            m.led--;
            tell(sp, t("failed_led", m.name, m.led).withColor(RED));
        } else if (bad < job.danger) {
            hurt(sp.server, m);
            tell(sp, t("failed_hurt", m.name, clock(m.until - now(sp.server))).withColor(RED));
        } else {
            tell(sp, t("failed", m.name).withColor(GRAY));
        }
    }

    private static void hurt(MinecraftServer server, Member m) {
        m.state = State.REST;
        m.health = 1f;
        m.began = now(server);
        m.until = m.began + (long) (BridgeConfig.CLUB_REST_MINUTES.get() * 1200);
        changed(server);
    }

    /** What comes back is not them any more. It finds its way to the one who sent them. */
    private static void loseControl(ServerPlayer sp, Club club, Member m) {
        remove(sp.server, sp.getUUID(), club, m);
        tell(sp, t("lost_control", m.name).withColor(RED));
        ServerLevel level = sp.serverLevel();
        if (inCastle(sp) || level.dimensionType().hasCeiling()) return;
        for (int i = 0; i < 12; i++) {
            double turn = sp.getRandom().nextDouble() * Math.PI * 2, far = 28 + sp.getRandom().nextInt(14);
            BlockPos at = BlockPos.containing(sp.getX() + Math.cos(turn) * far, sp.getY(), sp.getZ() + Math.sin(turn) * far);
            if (!level.hasChunkAt(at)) continue;
            Vec3 ground = CastleDivination.footing(level, at, false);
            if (ground == null) continue;
            LostControlEntity risen = new LostControlEntity(level, m.pathway, m.sequence, m.skin);
            risen.setVictim(m.name);
            risen.moveTo(ground.x, ground.y, ground.z, sp.getRandom().nextFloat() * 360, 0);
            risen.growCharacteristic();
            level.addFreshEntity(risen);
            return;
        }
    }

    private static void collect(ServerPlayer sp, Member m, List<Component> said) {
        if (m.haul.isEmpty()) return;
        if (!present(sp, m, said)) return;
        said.add(t("hands_over", m.name, list(m.haul)).withColor(GOLD));
        for (ItemStack stack : m.haul) give(sp, stack);
        m.haul.clear();
    }

    private static Component list(List<ItemStack> haul) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < haul.size(); i++) {
            if (i > 0) out.append(", ");
            if (haul.get(i).getCount() > 1) out.append(haul.get(i).getCount() + " ");
            out.append(haul.get(i).getHoverName());
        }
        return out;
    }

    private static void give(ServerPlayer sp, ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!sp.getInventory().add(copy)) sp.drop(copy, false);
    }

    // ---- the gathering ----------------------------------------------------------------------------------------------
    /** Once a day: everyone who is free takes their chair, reports, hands over what they have, and learns from the others. */
    private static void gather(ServerPlayer sp, Club club, List<Component> said) {
        List<Member> here = club.members.stream().filter(m -> m.state == State.CASTLE).toList();
        if (!inCastle(sp)) said.add(t("only_castle_gather").withColor(GRAY));
        else if (club.meeting > now(sp.server)) said.add(t("gathering_now").withColor(GRAY));
        else if (here.isEmpty()) said.add(t("gather_few").withColor(GRAY));
        else if (club.gathered == today(sp.server)) said.add(t("gathered_today").withColor(GRAY));
        else {
            club.gathered = today(sp.server);
            convene(sp, club, false);
            said.add(t("gather", here.size()).withColor(GOLD));
            RandomSource random = sp.getRandom();
            for (Member m : here) {
                // more heads around the table, more to learn
                m.trust(2 + Math.min(4, here.size() / 2));
                m.digestion = Math.min(1f, m.digestion + 0.03f * here.size());
                if (!m.haul.isEmpty()) collect(sp, m, said);
                if (m.trust >= 60 && random.nextInt(3) == 0) {
                    List<ItemStack> found = ClubJobs.haul(m, Job.INGREDIENTS, m.pathway + ":" + m.sequence, random);
                    if (found.isEmpty()) continue;
                    ItemStack one = found.get(random.nextInt(found.size()));
                    said.add(t("offers", m.name, one.getHoverName()).withColor(GOLD));
                    give(sp, one);
                }
            }
            arrive(sp, here);
        }
    }

    private static void convene(ServerPlayer sp, Club club, boolean forced) {
        club.meeting = now(sp.server) + (long) (BridgeConfig.CLUB_GATHER_MINUTES.get() * 1200);
        club.forced = forced;
        tend(sp, club);
    }

    private static void arrive(ServerPlayer sp, List<Member> here) {
        ServerLevel castle = sp.server.getLevel(CastleFogSync.CASTLE);
        if (castle != null) for (Member m : here) {
            Vec3 at = seat(m.seat);
            castle.sendParticles(new DustParticleOptions(new Vector3f(0.75f, 0.12f, 0.14f), 1.6f), at.x, at.y + 2.4, at.z, 14, 0.3, 0.3, 0.3, 0.01);
        }
        sound(sp, SoundEvents.BELL_RESONATE, 1.5f, 0.6f);
    }

    /** Whenever the master wants: everyone is dragged above the fog, out of their sleep or their task. They do not like it. */
    private static void force(ServerPlayer sp, Club club, List<Component> said) {
        List<Member> here = club.members.stream().filter(m -> m.member() && m.state != State.FOLLOW).toList();
        if (!inCastle(sp)) said.add(t("only_castle_gather").withColor(GRAY));
        else if (club.meeting > now(sp.server)) said.add(t("gathering_now").withColor(GRAY));
        else if (here.isEmpty()) said.add(t("gather_none").withColor(GRAY));
        else {
            said.add(t("forced", here.size()).withColor(GOLD));
            for (Member m : here) {
                int before = m.trust;
                resent(m);
                if (m.trust < before) said.add(t("trust_down", m.name, before - m.trust).withColor(RED));
                else if (m.loyal()) said.add(t("loyal", m.name).withColor(GRAY));
            }
            convene(sp, club, true);
            for (Member m : here) if (!m.haul.isEmpty()) collect(sp, m, said);
            arrive(sp, here);
        }
    }

    /** What being called against their will costs, twice as much in the middle of something. */
    public static void resent(Member m) {
        int cost = BridgeConfig.CLUB_FORCE_TRUST.get();
        m.trust(m.state == State.JOB || m.state == State.REST ? -2 * cost : -cost);
    }

    private static void end(ServerPlayer sp, Club club, List<Component> said) {
        if (club.meeting <= now(sp.server)) return;
        part(club);
        tend(sp, club);
        said.add(t("gathering_over").withColor(GRAY));
        sound(sp, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 0.5f);
    }

    private static void part(Club club) {
        club.meeting = 0;
        club.forced = false;
        for (Member m : club.members) m.stays = false;
    }

    // ---- time passes ------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 7) return;
        Store store = store(server);
        if (store.clubs.isEmpty()) return;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            Club club = store.clubs.get(sp.getUUID());
            if (club == null || club.members.isEmpty()) continue;
            if (!mayLead(sp)) {                               // the castle is lost, or the club is switched off
                club.members.forEach(TarotClub::dismiss);
                continue;
            }
            pass(sp, club);
            tend(sp, club);
        }
    }

    /** Guests leave, tasks end, wounds heal, fear fades. */
    public static void pass(ServerPlayer sp, Club club) {
        long now = now(sp.server), today = today(sp.server);
        if (!inCastle(sp)) {
            part(club);                                        // nobody stays above the fog without its master
        } else if (club.meeting > 0 && club.meeting <= now) {
            part(club);
            tell(sp, t("gathering_over").withColor(GRAY));
        }
        for (Member m : new ArrayList<>(club.members)) {
            if (m.until == 0 || now < m.until) continue;
            switch (m.state) {
                case GUEST -> {
                    remove(sp.server, sp.getUUID(), club, m);
                    tell(sp, t("slipped_away", m.name).withColor(GRAY));
                }
                case JOB -> finish(sp, club, m, sp.getRandom().nextDouble());
                case REST -> {
                    m.state = State.CASTLE;
                    m.until = 0;
                    changed(sp.server);
                    tell(sp, t("recovered", m.name).withColor(GRAY));
                }
                default -> m.until = 0;
            }
        }
        if (club.day == today) return;
        boolean first = club.day < 0;
        club.day = today;
        changed(sp.server);
        if (!first) nightPasses(sp, club);
    }

    /** What the members did for their master by themselves since yesterday. */
    public static void ownWork(ServerPlayer sp, Club club) {
        if (!BridgeConfig.CLUB_FLOCKS.get()) return;
        RandomSource random = sp.getRandom();
        int won = 0;
        for (Member m : club.members) {
            if (!m.member() || m.state == State.REST || m.trust < 40 || m.cowed()) continue;
            double lead = ClubJobs.leadership(m.pathway);
            int more = (int) Math.round(lead * (10 - m.sequence) * (0.3 + 0.5 * random.nextDouble()) * m.trust / 100.0 + 0.2 * m.led);
            more = Math.max(0, Math.min(more, ClubJobs.mayPreachTo(m) - m.flock));
            m.flock += more;
            won += more;
            if (m.led >= ClubJobs.mayLead(m) || random.nextDouble() >= 0.4 * lead) continue;
            m.led++;
            tell(sp, t("recruited", m.name, m.led).withColor(GOLD));
        }
        if (won > 0) tell(sp, t("flock_grew", won, club.faith()).withColor(GRAY));
        changed(sp.server);
    }

    /** Each new day fear fades a little. Who stayed only because of it may be gone in the morning. */
    public static void nightPasses(ServerPlayer sp, Club club) {
        ownWork(sp, club);
        for (Member m : new ArrayList<>(club.members)) {
            if (!m.member()) continue;
            m.fear(-7);
            if (m.state == State.JOB || m.trust >= 25 || m.fear >= 30) continue;
            if (sp.getRandom().nextInt(100) >= 40) {
                tell(sp, t("restless", m.name).withColor(GRAY));
                continue;
            }
            remove(sp.server, sp.getUUID(), club, m);
            AllyUtil.removeAllyOneWay(sp, m.id);
            tell(sp, t(m.haul.isEmpty() ? "deserted" : "deserted_haul", m.name).withColor(RED));
        }
    }

    // ---- bodies -----------------------------------------------------------------------------------------------------
    private static final Map<UUID, MemberEntity> BODIES = new HashMap<>();

    /** Chairs, the ones beside the head of the table first: 0-9 along the north side, 10-19 along the south. */
    private static final int[] SEATS = {9, 19, 8, 18, 7, 17, 6, 16, 5, 15, 4, 14, 3, 13, 2, 12, 1, 11, 0, 10};

    /** Where someone on this chair is (CastleScenery draws its emblem on the same chair's back). */
    public static Vec3 seat(int seat) {
        return new Vec3(-17.5 + 4 * (seat % 10), -59.05, seat < 10 ? -5.1 : 6.1);
    }

    @Nullable
    public static MemberEntity body(Member m) {
        MemberEntity body = BODIES.get(m.id);
        return body == null || body.isRemoved() || !body.isAlive() ? null : body;
    }

    private static void dismiss(Member m) {
        MemberEntity body = BODIES.remove(m.id);
        if (body == null || body.isRemoved()) return;
        if (body.isAlive() && body.getMaxHealth() > 0 && !body.seated()) m.health = body.getHealth() / body.getMaxHealth();
        if (body.level() instanceof ServerLevel level) {
            com.mcslop.tensuralotm.link.PowerLooks.mist(body);
        }
        body.discard();
    }

    /** Everyone where they belong: at the table while a gathering is held, companions at the master's side. */
    public static void tend(ServerPlayer sp, Club club) {
        boolean castle = inCastle(sp);
        for (Member m : club.members) {
            MemberEntity body = body(m);
            switch (m.state) {
                case GUEST, CASTLE, JOB, REST -> {
                    if (!seated(sp, club, m)) dismiss(m);
                    else if (body == null) {
                        MemberEntity seated = new MemberEntity(sp.serverLevel(), sp.getUUID(), m);
                        seated.seat(seat(m.seat), m.seat < 10 ? 0 : 180);
                        appear(sp, m, seated);
                    }
                }
                case FOLLOW -> {
                    if (castle || !sp.isAlive() || sp.isSpectator()) break;             // they wait where they are
                    boolean posted = m.stay || m.wander;
                    if (body != null && (posted || body.level() == sp.level())) {
                        m.health = body.getHealth() / body.getMaxHealth();
                        // left behind where nothing ticks any more, it cannot come by itself
                        if (!posted && (body.distanceTo(sp) > 52 || !sp.serverLevel().isPositionEntityTicking(body.blockPosition()))) body.comeTo(sp);
                        break;
                    }
                    if (body != null) dismiss(m);
                    if (posted) {                                                      // back to the post once its master is near it
                        if (!m.post.getString("World").equals(sp.level().dimension().location().toString())) break;
                        BlockPos post = BlockPos.of(m.post.getLong("At"));
                        if (post.distSqr(sp.blockPosition()) > 64 * 64 || !sp.serverLevel().isPositionEntityTicking(post)) break;
                        MemberEntity guard = new MemberEntity(sp.serverLevel(), sp.getUUID(), m);
                        guard.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, sp.getYRot(), 0);
                        guard.posted(post);
                        appear(sp, m, guard);
                    } else {
                        MemberEntity companion = new MemberEntity(sp.serverLevel(), sp.getUUID(), m);
                        Vec3 at = beside(sp, companion);
                        companion.moveTo(at.x, at.y, at.z, sp.getYRot(), 0);
                        appear(sp, m, companion);
                    }
                }
            }
        }
    }

    private static void appear(ServerPlayer sp, Member m, MemberEntity body) {
        Entity old = sp.serverLevel().getEntity(m.id);
        if (old != null) old.discard();
        if (!sp.serverLevel().addFreshEntity(body)) return;
        BODIES.put(m.id, body);
        body.settle(m, sp);
        com.mcslop.tensuralotm.link.PowerLooks.mist(body);
    }

    /** A free place near the master, behind them if there is one. */
    static Vec3 beside(ServerPlayer sp, MemberEntity body) {
        Vec3 back = Vec3.directionFromRotation(0, sp.getYRot()).scale(-2.2);
        for (double turn : new double[]{0.5, -0.5, 1.2, -1.2, 2, -2, 0}) {
            for (int up : new int[]{0, 1, -1}) {
                Vec3 at = sp.position().add(back.yRot((float) turn)).add(0, up, 0);
                BlockPos below = BlockPos.containing(at.x, at.y - 0.2, at.z);
                if (sp.level().noCollision(body.getType().getDimensions().makeBoundingBox(at))
                        && !sp.level().getBlockState(below).getCollisionShape(sp.level(), below).isEmpty()) return at;
            }
        }
        return sp.position();
    }

    /** An order reached a companion (Telepathy, the screen, a sneaking right click): the record remembers it. */
    static void ordered(MemberEntity body) {
        if (body.level().isClientSide || body.getServer() == null || BODIES.get(body.getUUID()) != body) return;
        Member m = of(body.getServer(), body.getOwnerUUID()).get(body.getUUID());
        if (m == null) return;
        m.behaviour = body.getBehaviour();
        m.stay = body.isOrderedToSit();
        m.wander = body.isWandering();
        m.post = new CompoundTag();
        m.post.putString("World", body.level().dimension().location().toString());
        m.post.putLong("At", body.getWanderPos().asLong());
        changed(body.getServer());
    }

    /** A companion went down. The fog pulls them out, unless it was their own mind that gave way. */
    static void fell(MinecraftServer server, MemberEntity body, DamageSource source) {
        if (body.getOwnerUUID() == null) return;
        Club club = of(server, body.getOwnerUUID());
        Member m = club.get(body.getUUID());
        if (m == null) return;
        BODIES.remove(m.id);
        ServerPlayer master = server.getPlayerList().getPlayer(body.getOwnerUUID());
        if (source.is(ModDamageTypes.LOOSING_CONTROL)) {
            remove(server, body.getOwnerUUID(), club, m);
            if (master != null) tell(master, t("lost_control", m.name).withColor(RED));
            return;
        }
        m.trust(-4);
        hurt(server, m);
        if (master != null) tell(master, t("fell", m.name, clock(m.until - now(server))).withColor(RED));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        Club club = store(sp.server).clubs.get(sp.getUUID());
        if (club != null) club.members.forEach(TarotClub::dismiss);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        BODIES.clear();
    }

    // ---- words ------------------------------------------------------------------------------------------------------
    /** The cards as the novel dealt them, where the pathway is the same; The Fool is the master's own, always. */
    private static final Map<String, String> DEALT = Map.ofEntries(Map.entry("visionary", "justice"), Map.entry("tyrant", "hanged_man"),
            Map.entry("sun", "sun"), Map.entry("door", "magician"), Map.entry("darkness", "star"), Map.entry("moon", "moon"),
            Map.entry("hermit", "hermit"), Map.entry("justiciar", "judgement"), Map.entry("death", "death"), Map.entry("abyss", "devil"),
            Map.entry("wheel_of_fortune", "wheel_of_fortune"), Map.entry("twilight_giant", "strength"), Map.entry("black_emperor", "emperor"),
            Map.entry("mother", "empress"), Map.entry("red_priest", "chariot"), Map.entry("white_tower", "tower"), Map.entry("demoness", "lovers"),
            Map.entry("fool", "world"), Map.entry("paragon", "temperance"), Map.entry("hanged_man", "hierophant"), Map.entry("error", "high_priestess"));

    private static String card(Club club, String pathway, RandomSource random) {
        List<String> free = new ArrayList<>(DEALT.values());
        club.members.forEach(m -> free.remove(m.card));
        String own = DEALT.get(pathway);
        return own != null && free.contains(own) || free.isEmpty() ? String.valueOf(own) : free.get(random.nextInt(free.size()));
    }

    private static MutableComponent t(String key, Object... args) {
        return Component.translatable("tensuralotm.club." + key, args);
    }

    /** What they say to it, in their own way. */
    private static Component says(Member m, String to) {
        return t("says", m.name, t("say." + to + "." + m.temper.id())).withColor(0xe4e9f5);
    }

    private static String clock(long ticks) {
        long s = Math.max(0, (ticks + 19) / 20);
        return s >= 60 ? (s + 30) / 60 + " min" : s + " s";
    }

    static void tell(ServerPlayer sp, Component line) {
        sp.sendSystemMessage(Component.translatable("tensuralotm.club.prefix").withStyle(ChatFormatting.DARK_GRAY).append(line));
    }

    private static void sound(ServerPlayer sp, SoundEvent sound, float volume, float pitch) {
        sp.level().playSound(null, sp.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Names for people of that age, none of them anyone's from the novel. */
    private static final class Names {
        private static final List<String> FIRST = Arrays.asList("Ada", "Albin", "Beatrix", "Casper", "Clara", "Conrad", "Dorothea", "Edgar",
                "Eliza", "Emeric", "Felix", "Flora", "Gideon", "Greta", "Hester", "Hugo", "Ida", "Isidor", "Josephine", "Julius", "Lavinia",
                "Leopold", "Lucian", "Mabel", "Magnus", "Matilda", "Nestor", "Odette", "Oswin", "Percival", "Phoebe", "Quentin", "Rosalind",
                "Rupert", "Sabina", "Silas", "Tabitha", "Theodor", "Ursula", "Viola", "Walter", "Winifred");
        private static final List<String> LAST = Arrays.asList("Ashdown", "Barlow", "Blackwood", "Carrow", "Coldwell", "Crane", "Dunmore",
                "Everett", "Fairfax", "Fenwick", "Garrick", "Halloran", "Hargrove", "Inglewood", "Kestrel", "Lockhart", "Marlow", "Merriweather",
                "Northcote", "Osgood", "Pemberton", "Quill", "Ravenscroft", "Sallow", "Thornbury", "Underhill", "Vance", "Whitlock", "Wren", "Yarrow");

        static String pick(RandomSource random, List<String> taken) {
            String name = "";
            for (int i = 0; i < 20; i++) {
                name = FIRST.get(random.nextInt(FIRST.size())) + " " + LAST.get(random.nextInt(LAST.size()));
                if (!taken.contains(name)) break;
            }
            return name;
        }
    }
}
