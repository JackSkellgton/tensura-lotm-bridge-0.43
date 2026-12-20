package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.compat.TensuraSouls;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.skill.SefirahSkill;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import com.mojang.datafixers.util.Pair;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.SefirotData;
import de.jakob.lotm.beyonders.abilities.common.DivinationAbility;
import de.jakob.lotm.beyonders.abilities.darkness.ConcealmentAuthorityAbility;
import de.jakob.lotm.beyonders.abilities.hanged_man.passives.LordOfShadowsAbility;
import de.jakob.lotm.beyonders.abilities.wheel_of_fortune.FateAbility;
import de.jakob.lotm.beyonders.artifacts.NegativeEffect;
import de.jakob.lotm.beyonders.artifacts.SealedArtifactData;
import de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.beyonders.potions.PotionRecipes;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.entity.custom.uniqueness.UniquenessEntity;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.DivinationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Divination above the gray fog. Klein went there to divine whatever mattered: the fog strips interference away, lends the
 * diviner its strength and shields them from what might look back. So the castle's owner, inside the castle, divines in
 * any world - around the place where they left it - instead of the castle's own empty dimension, farther than LOTM's
 * divination reaches, with nothing able to mislead them, and can ask about far more:
 *  - places and lands (structures and biomes), veins (ores, read chunk by chunk), beings (what is awake in a world);
 *  - people: where they are and how much of them shows depends on their concealment, and one's own named followers;
 *  - powers (who holds a Uniqueness or a Sefirah), potions (any formula, and which ingredients are at hand);
 *  - the thing in one's hand, and one's own fate in three tarot cards: past, present and future.
 * The last place found can be walked to: from Sequence 2 the Door of Light opens on it.
 * What stands far above the diviner's own rank stays in the haze (DivinationLimits).
 */
public final class CastleDivination {
    private CastleDivination() {}

    private static final int GRAY = 0x9aa3b5, PALE = 0xe4e9f5, FAINT = 0x8d96ae, RED = 0xd0605c;
    /** The middle of the Door of Light: behind the head of the table, at the top of its steps (CastleScenery draws both). */
    public static final Vec3 DOOR = new Vec3(35.6, -53.8, 0.5);
    public static final double DOOR_REACH = 11;

    /** One searcher of our own, so a long search never holds LOTM's back and never runs on the server thread. */
    private static final ExecutorService SEARCH = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "TensuraLotm-Divination");
        t.setDaemon(true);
        return t;
    });

    public enum Subject {
        PLACES(true), LANDS(true), VEINS(true), BEINGS(true), PEOPLE(false), POWERS(false), POTIONS(false), OBJECT(false), FATE(false);

        /** Does it look into one world, which the diviner chooses? */
        public final boolean worldly;

        Subject(boolean worldly) {
            this.worldly = worldly;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Subject of(String id) {
            for (Subject s : values()) if (s.id().equals(id)) return s;
            return null;
        }
    }

    // ---- packets ----------------------------------------------------------------------------------------------------
    public record Choice(String key, Component label, Component note) {
        static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Choice::key, ComponentSerialization.STREAM_CODEC, Choice::label,
                ComponentSerialization.STREAM_CODEC, Choice::note, Choice::new);
    }

    /** Opens the screen: the subject to start with, the world the diviner came from, every world they can look into. */
    public record Open(String subject, String world, List<String> worlds, boolean door) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TensuraLotm.id("castle_divination"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Open::subject, ByteBufCodecs.STRING_UTF8, Open::world,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Open::worlds, ByteBufCodecs.BOOL, Open::door, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** "list" what can be divined, "cast" it, touch the "door", or through it "look" at whoever was divined or take their "threads". */
    public record Ask(String op, String subject, String world, String key) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(TensuraLotm.id("castle_divine"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), Ask::op, ByteBufCodecs.stringUtf8(16), Ask::subject,
                ByteBufCodecs.stringUtf8(256), Ask::world, ByteBufCodecs.stringUtf8(256), Ask::key, Ask::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Options(String subject, String world, List<Choice> choices) implements CustomPacketPayload {
        public static final Type<Options> TYPE = new Type<>(TensuraLotm.id("castle_options"));
        static final StreamCodec<RegistryFriendlyByteBuf, Options> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Options::subject, ByteBufCodecs.STRING_UTF8, Options::world,
                Choice.CODEC.apply(ByteBufCodecs.list()), Options::choices, Options::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** While it runs only the progress (0 to 1) counts; done, the lines are what was seen. {@code reach}: the Door can show them (DoorGifts). */
    public record Answer(boolean done, float progress, boolean door, boolean reach, List<Component> lines) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = new Type<>(TensuraLotm.id("castle_answer"));
        static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Answer::done, ByteBufCodecs.FLOAT, Answer::progress, ByteBufCodecs.BOOL, Answer::door, ByteBufCodecs.BOOL, Answer::reach,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Answer::lines, Answer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client side: what the server last said. The screen reads it; plain data, so a dedicated server can load this. */
    public static volatile Open clientOpen;
    public static volatile Options clientOptions;
    public static volatile Answer clientAnswer;
    /** Set by the client to show the screen. */
    public static Runnable opener = () -> {};

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToServer(Ask.TYPE, Ask.CODEC, CastleDivination::onAsk);
        r.playToClient(Open.TYPE, Open.CODEC, (open, context) -> context.enqueueWork(() -> {
            clientOpen = open;
            clientOptions = null;
            clientAnswer = null;
            opener.run();
        }));
        r.playToClient(Options.TYPE, Options.CODEC, (options, context) -> context.enqueueWork(() -> clientOptions = options));
        r.playToClient(Answer.TYPE, Answer.CODEC, (answer, context) -> context.enqueueWork(() -> clientAnswer = answer));
    }

    private static void send(ServerPlayer sp, CustomPacketPayload payload) {
        if (sp.connection != null && sp.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(sp, payload);
    }

    private static void onAsk(Ask ask, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp) || !sp.isAlive() || !mayDivine(sp)) return;
            if (ask.op().equals("door")) {
                throughTheDoor(sp);
                return;
            }
            if (ask.op().equals("look") || ask.op().equals("threads")) {
                DoorGifts.reach(sp, ask.op().equals("threads"));
                return;
            }
            Subject subject = Subject.of(ask.subject());
            ServerLevel world = world(sp.server, ask.world());
            if (subject == null || world == null) return;
            if (ask.op().equals("list")) send(sp, new Options(ask.subject(), ask.world(), choices(sp, subject, world)));
            else if (ask.op().equals("cast")) cast(sp, subject, world, ask.key());
        });
    }

    // ---- who and where ------------------------------------------------------------------------------------------------
    /** The castle's owner, in the castle. */
    public static boolean mayDivine(ServerPlayer sp) {
        return BridgeConfig.CASTLE_DIVINATION.get() && CastleAura.isCastle(sp.level()) && SefirahSkill.ownsCastle(sp);
    }

    /** Show the screen at this subject; false where it does not work (LOTM's own divination goes on then). */
    public static boolean open(ServerPlayer sp, Subject subject) {
        if (!mayDivine(sp)) return false;
        send(sp, new Open(subject.id(), origin(sp).dimension().location().toString(), worlds(sp.server), PATHS.containsKey(sp.getUUID())));
        return true;
    }

    /** Worlds that are only rooms or arenas, and the castle itself, are not worth looking into. */
    private static boolean hiddenWorld(ResourceKey<Level> key) {
        String path = key.location().getPath();
        return key.equals(CastleFogSync.CASTLE) || key.location().getNamespace().equals("lotmcraft") && (path.equals("brood_hive")
                || path.contains("concealment") || path.contains("world_creation") || path.equals("historical_void") || path.equals("dream_maze"));
    }

    public static List<String> worlds(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) if (!hiddenWorld(level.dimension())) out.add(level.dimension().location().toString());
        out.sort(Comparator.comparing((String s) -> !s.startsWith("minecraft:")).thenComparing(s -> s));
        return out;
    }

    private static ServerLevel world(MinecraftServer server, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return null;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, rl);
        return hiddenWorld(key) ? null : server.getLevel(key);
    }

    /** Where the diviner left the world, which is where they look out from. */
    public static GlobalPos origin(ServerPlayer sp) {
        var left = CastleAura.isCastle(sp.level()) ? SefirotData.get(sp.server).getReturnLocationForPlayer(sp) : null;
        if (left != null && left.getLevel() instanceof ServerLevel level && !hiddenWorld(level.dimension())) {
            return GlobalPos.of(level.dimension(), BlockPos.containing(left.getPosition()));
        }
        if (!hiddenWorld(sp.level().dimension())) return GlobalPos.of(sp.level().dimension(), sp.blockPosition());
        return GlobalPos.of(Level.OVERWORLD, sp.server.overworld().getSharedSpawnPos());
    }

    /** The same place seen in another world (eight times nearer in the Nether). */
    private static BlockPos originIn(ServerPlayer sp, ServerLevel world) {
        GlobalPos from = origin(sp);
        if (from.dimension().equals(world.dimension())) return from.pos();
        ServerLevel left = sp.server.getLevel(from.dimension());
        double scale = left == null ? 1 : left.dimensionType().coordinateScale() / world.dimensionType().coordinateScale();
        return world.getWorldBorder().clampToBounds(from.pos().getX() * scale, from.pos().getY(), from.pos().getZ() * scale);
    }

    private static int sequence(ServerPlayer sp) {
        return BeyonderData.isBeyonder(sp) ? BeyonderData.getSequence(sp) : 9;
    }

    /** How far places are seen, in blocks: at Sequence 9 eight times what LOTM's divination reaches there. */
    public static int reach(int sequence) {
        return switch (Math.max(0, sequence)) {
            case 0, 1 -> 50000;
            case 2 -> 36000;
            case 3 -> 24000;
            case 4 -> 16000;
            case 5 -> 10000;
            case 6 -> 8000;
            case 7 -> 6000;
            case 8 -> 5000;
            default -> 4000;
        };
    }

    /** How many chunks around the origin are read for ores, to each side. */
    static int veinChunks(int sequence) {
        return sequence <= 1 ? 8 : sequence <= 2 ? 7 : sequence <= 4 ? 6 : sequence <= 6 ? 5 : 4;
    }

    // ---- what can be asked --------------------------------------------------------------------------------------------
    public static List<Choice> choices(ServerPlayer sp, Subject subject, ServerLevel world) {
        List<Choice> out = new ArrayList<>();
        switch (subject) {
            case PLACES -> {
                var structures = world.registryAccess().registryOrThrow(Registries.STRUCTURE);
                structures.holders().forEach(h -> {
                    String id = h.key().location().toString();
                    if (askable(id) && possible(world, h)) out.add(new Choice(id, Component.literal(placeName(h.key().location())), from(h.key().location())));
                });
                out.sort(Comparator.comparing(c -> c.label().getString()));
                if (villages(world).findAny().isPresent()) out.addFirst(new Choice(VILLAGE, t("places.village"), Component.empty()));
                return out;
            }
            case LANDS -> world.getChunkSource().getGenerator().getBiomeSource().possibleBiomes().forEach(h -> h.unwrapKey().ifPresent(key ->
                    out.add(new Choice(key.location().toString(), Component.translatableWithFallback(key.location().toLanguageKey("biome"),
                            pretty(key.location())), from(key.location())))));
            case VEINS -> BuiltInRegistries.BLOCK.holders().forEach(h -> {
                if (isOre(h.value())) out.add(new Choice(h.key().location().toString(), h.value().getName(), from(h.key().location())));
            });
            case BEINGS -> {
                Map<EntityType<?>, Integer> seen = new HashMap<>();
                boolean bosses = false, foes = false;
                for (Entity e : world.getAllEntities()) {
                    if (!(e instanceof LivingEntity living) || !visible(living)) continue;
                    seen.merge(e.getType(), 1, Integer::sum);
                    bosses |= LordOfMysteriesSkill.isBoss(living);
                    foes |= living instanceof Enemy;
                }
                if (bosses) out.add(new Choice("boss", t("beings.boss"), Component.empty()));
                if (foes) out.add(new Choice("foe", t("beings.foe"), Component.empty()));
                out.add(new Choice("beyonder", t("beings.beyonder"), Component.empty()));
                List<Choice> kinds = new ArrayList<>();
                seen.forEach((type, n) -> kinds.add(new Choice(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), type.getDescription(), Component.literal("x" + n))));
                kinds.sort(Comparator.comparing(c -> c.label().getString()));
                out.addAll(kinds);
                return out;
            }
            case PEOPLE -> {
                for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
                    if (p != sp && !p.isSpectator()) out.add(new Choice("player:" + p.getUUID(), p.getName(), t("people.player")));
                }
                Followers.of(sp).forEach((id, name) -> out.add(new Choice("follower:" + id, Component.literal(name), t("people.follower"))));
                return out;
            }
            case POWERS -> {
                for (String sefirah : new String[]{"sefirah_castle", "brood_hive"}) {
                    out.add(new Choice("sefirah:" + sefirah, Component.translatable("lotm.sefirot." + sefirah), t("powers.sefirah")));
                }
                for (String pathway : new java.util.TreeSet<>(UniquenessSkill.PATHWAYS)) {
                    out.add(new Choice("uniqueness:" + pathway, t("powers.uniqueness", pathwayName(pathway)), Component.empty()));
                }
                return out;
            }
            case POTIONS -> {
                PotionRecipe next = nextPotion(sp);
                if (next != null) out.add(new Choice("next", t("potions.next"), new ItemStack(next.potion()).getHoverName()));
                List<PotionRecipe> recipes = recipes();
                String mine = BeyonderData.isBeyonder(sp) ? BeyonderData.getPathway(sp) : "";
                recipes.sort(Comparator.comparing((PotionRecipe r) -> !r.potion().getPathway().equals(mine)).thenComparing(r -> r.potion().getPathway())
                        .thenComparing(r -> -r.potion().getSequence()));
                for (PotionRecipe r : recipes) {
                    out.add(new Choice(BuiltInRegistries.ITEM.getKey(r.potion()).toString(), new ItemStack(r.potion()).getHoverName(),
                            Component.literal(pathwayName(r.potion().getPathway()) + " " + r.potion().getSequence())));
                }
                return out;
            }
            case OBJECT -> {
                if (!sp.getMainHandItem().isEmpty()) out.add(new Choice("main", sp.getMainHandItem().getHoverName(), t("object.main")));
                if (!sp.getOffhandItem().isEmpty()) out.add(new Choice("off", sp.getOffhandItem().getHoverName(), t("object.off")));
                return out;
            }
            case FATE -> {
                out.add(new Choice("tarot", t("fate.tarot"), Component.empty()));
                return out;
            }
        }
        out.sort(Comparator.comparing(c -> c.label().getString()));
        return out;
    }

    /** LOTM keeps these out of its own divination too. */
    private static boolean askable(String structure) {
        return !structure.contains("uniqueness") && !structure.contains("brood_hive");
    }

    private static final String VILLAGE = "any_village";

    /** Every structure that counts as a village and can stand in this world. */
    private static java.util.stream.Stream<Holder<Structure>> villages(ServerLevel world) {
        return world.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(net.minecraft.tags.StructureTags.VILLAGE).stream()
                .flatMap(HolderSet::stream).filter(h -> possible(world, h));
    }

    private static boolean possible(ServerLevel world, Holder<Structure> structure) {
        return !world.getChunkSource().getGeneratorState().getPlacementsForStructure(structure).isEmpty();
    }

    static boolean isOre(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.endsWith("_ore") || path.equals("ancient_debris") || block.defaultBlockState().is(net.neoforged.neoforge.common.Tags.Blocks.ORES);
    }

    private static boolean visible(LivingEntity e) {
        return e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand);
    }

    private static List<PotionRecipe> recipes() {
        com.mcslop.tensuralotm.club.ClubJobs.readyRecipes();
        return new ArrayList<>(PotionRecipes.RECIPES);
    }

    private static PotionRecipe nextPotion(ServerPlayer sp) {
        if (!BeyonderData.isBeyonder(sp)) return null;
        for (PotionRecipe r : recipes()) {
            if (r.potion().getPathway().equals(BeyonderData.getPathway(sp)) && r.potion().getSequence() == BeyonderData.getSequence(sp) - 1) return r;
        }
        return null;
    }

    // ---- the divination -----------------------------------------------------------------------------------------------
    /** A place that was found, and whether its height is known. */
    public record Path(ResourceKey<Level> world, BlockPos pos, boolean exact, Component what) {}

    public static final Map<UUID, Path> PATHS = new ConcurrentHashMap<>();
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();
    /** Those who will only see the outline of what they just asked about. */
    private static final Set<UUID> VAGUE = ConcurrentHashMap.newKeySet();

    public static void cast(ServerPlayer sp, Subject subject, ServerLevel world, String key) {
        if (!BUSY.add(sp.getUUID())) return;
        float price = (float) (10 * BridgeConfig.CASTLE_DIVINATION_COST.get());
        if (!sp.isCreative() && BeyonderData.isBeyonder(sp)) {
            if (BeyonderData.getSpirituality(sp) < price) {
                finish(sp, List.of(t("weak").withColor(RED)));
                return;
            }
            BeyonderData.reduceSpirituality(sp, price);
        }
        com.mcslop.tensuralotm.link.PowerLooks.mist(sp);
        sound(sp, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 0.6f);
        send(sp, new Answer(false, 0, false, false, List.of()));
        DoorGifts.forget(sp);
        VAGUE.remove(sp.getUUID());
        try {
            DivinationLimits.Sight sight = DivinationLimits.sight(sp, subject, world, key);
            if (sight == DivinationLimits.Sight.HAZE || sight == DivinationLimits.Sight.VAGUE && subject == Subject.POWERS) {
                finish(sp, List.of(t("haze").withColor(GRAY), t("haze.why", DivinationLimits.needed(sp, subject, world, key)).withColor(FAINT)));
                return;
            }
            if (sight == DivinationLimits.Sight.VAGUE) VAGUE.add(sp.getUUID());
            switch (subject) {
                case PLACES -> places(sp, world, key);
                case LANDS -> lands(sp, world, key);
                case VEINS -> veins(sp, world, key);
                case BEINGS -> finish(sp, beings(sp, world, key));
                case PEOPLE -> finish(sp, people(sp, key));
                case POWERS -> finish(sp, powers(sp, key));
                case POTIONS -> finish(sp, potion(sp, key));
                case OBJECT -> finish(sp, object(sp, key.equals("off") ? sp.getOffhandItem() : sp.getMainHandItem()));
                case FATE -> finish(sp, fate(sp));
            }
        } catch (RuntimeException ex) {
            TensuraLotm.LOGGER.error("Divination of {} {} failed", subject, key, ex);
            finish(sp, List.of(t("nothing").withColor(RED)));
        }
    }

    private static void finish(ServerPlayer sp, List<Component> lines) {
        BUSY.remove(sp.getUUID());
        if (VAGUE.remove(sp.getUUID()) && !lines.isEmpty()) lines = List.of(lines.getFirst(), t("haze.rest").withColor(FAINT));
        if (sp.hasDisconnected()) return;
        // only an answer that names a place says that the Door can lead there
        boolean place = !lines.isEmpty() && lines.getFirst().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c
                && c.getKey().equals("tensuralotm.divination.found");
        send(sp, new Answer(true, 1, place, DoorGifts.reaches(sp), lines));
        sound(sp, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.8f);
        for (Component line : lines) sp.sendSystemMessage(line);
    }

    /** Search off the server thread, and answer on it. Whatever goes wrong, the diviner is free to ask again. */
    private static void search(ServerPlayer sp, java.util.concurrent.Callable<List<Component>> job) {
        MinecraftServer server = sp.server;
        SEARCH.execute(() -> {
            List<Component> lines;
            try {
                lines = job.call();
            } catch (Exception ex) {
                TensuraLotm.LOGGER.error("A divination above the gray fog failed", ex);
                lines = List.of(t("nothing").withColor(RED));
            }
            List<Component> said = lines;
            server.execute(() -> finish(sp, said));
        });
    }

    private static void places(ServerPlayer sp, ServerLevel world, String key) {
        var seek = seek(sp, world, key, reach(sequence(sp)));
        if (seek == null) finish(sp, List.of(t("nothing").withColor(RED)));
        else search(sp, seek);
    }

    /** What a scout can be sent to find around where the owner is (or left the world), as "structure@world". */
    public static List<String> placesToScout(ServerPlayer sp) {
        ServerLevel world = sp.server.getLevel(origin(sp).dimension());
        if (world == null) return List.of();
        String at = "@" + world.dimension().location();
        return choices(sp, Subject.PLACES, world).stream().map(c -> c.key() + at).toList();
    }

    /** A scout has been there: says where it is, and the Door of Light can open on it. */
    public static void scout(ServerPlayer sp, String what, int reach, java.util.function.Consumer<Component> say) {
        int at = what.indexOf('@');
        ServerLevel world = at < 0 ? null : world(sp.server, what.substring(at + 1));
        var seek = world == null ? null : seek(sp, world, what.substring(0, at), reach);
        if (seek == null) {
            say.accept(t("nothing").withColor(RED));
            return;
        }
        SEARCH.execute(() -> {
            List<Component> lines;
            try {
                lines = seek.call();
            } catch (Exception ex) {
                TensuraLotm.LOGGER.error("A scout found no way to {}", what, ex);
                lines = List.of(t("nothing").withColor(RED));
            }
            List<Component> said = lines;
            sp.server.execute(() -> {
                if (!sp.hasDisconnected()) said.forEach(say);
            });
        });
    }

    /** The search for the nearest of a structure, to be run off the server thread; null if there is no such thing in this world. */
    private static java.util.concurrent.Callable<List<Component>> seek(ServerPlayer sp, ServerLevel world, String key, int reach) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        boolean village = key.equals(VILLAGE);
        List<Holder<Structure>> sought = village ? villages(world).toList() : id == null || !askable(key) ? List.of()
                : world.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(id).map(h -> List.<Holder<Structure>>of(h)).orElse(List.of());
        if (sought.isEmpty()) return null;
        BlockPos origin = originIn(sp, world);
        Component what = village ? t("places.found_village") : Component.literal(placeName(id));
        return () -> {
            Pair<BlockPos, Holder<Structure>> near = world.getChunkSource().getGenerator()
                    .findNearestMapStructure(world, HolderSet.direct(sought), origin, Math.max(1, reach >> 4), false);
            if (near == null) return none(what, world, reach);
            return found(sp, world, origin, near.getFirst(), false, village ? Component.literal(placeName(near.getSecond().unwrapKey().orElseThrow().location())) : what);
        };
    }

    private static void lands(ServerPlayer sp, ServerLevel world, String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        var found = id == null ? java.util.Optional.<Holder.Reference<Biome>>empty() : world.registryAccess().registryOrThrow(Registries.BIOME).getHolder(id);
        if (found.isEmpty()) {
            finish(sp, List.of(t("nothing").withColor(RED)));
            return;
        }
        BlockPos origin = originIn(sp, world);
        int reach = Math.min(16000, reach(sequence(sp)));
        Component what = Component.translatableWithFallback(id.toLanguageKey("biome"), pretty(id));
        search(sp, () -> {
            Pair<BlockPos, Holder<Biome>> near = world.findClosestBiome3d(h -> h.equals(found.get()), origin, reach, reach > 8000 ? 64 : 32, 64);
            if (near == null) return none(what, world, reach);
            return found(sp, world, origin, near.getFirst(), false, what);
        });
    }

    /** Reads the land chunk by chunk. Chunks are asked for from the search thread, so the server never waits for one. */
    private static void veins(ServerPlayer sp, ServerLevel world, String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        Block ore = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if (ore == null || !isOre(ore)) {
            finish(sp, List.of(t("nothing").withColor(RED)));
            return;
        }
        BlockPos origin = originIn(sp, world);
        int r = veinChunks(sequence(sp)), cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
        List<int[]> order = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) order.add(new int[]{x, z});
        order.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        search(sp, () -> {
            Vein vein = new Vein(ore, origin);
            for (int i = 0; i < order.size(); i++) {
                if (sp.hasDisconnected()) break;
                int[] c = order.get(i);
                ChunkAccess chunk = world.getChunkSource().getChunkFuture(cx + c[0], cz + c[1], ChunkStatus.FULL, true)
                        .get(20, TimeUnit.SECONDS).orElse(null);
                if (chunk != null) sp.server.submit(() -> vein.read(chunk)).get(20, TimeUnit.SECONDS);
                if (i % 6 == 5) {
                    float progress = (float) i / order.size();
                    sp.server.execute(() -> send(sp, new Answer(false, progress, false, false, List.of())));
                }
            }
            int blocks = (2 * r + 1) * 8;
            if (vein.nearest == null) return none(ore.getName(), world, blocks);
            List<Component> lines = found(sp, world, origin, vein.nearest, true, ore.getName());
            lines.add(t("veins.count", vein.count, blocks).withColor(FAINT));
            if (vein.richestAt != null && vein.richest > 2) {
                lines.add(t("veins.richest", vein.richestAt.getX(), vein.richestAt.getY(), vein.richestAt.getZ(), vein.richest).withColor(FAINT));
            }
            return lines;
        });
    }

    /** What was read so far: the nearest block of the ore, how many there are, and the richest section. */
    public static final class Vein {
        final Block ore;
        final BlockPos origin;
        public BlockPos nearest, richestAt;
        public int count, richest;
        private double best = Double.MAX_VALUE;

        public Vein(Block ore, BlockPos origin) {
            this.ore = ore;
            this.origin = origin;
        }

        public void read(ChunkAccess chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            for (int s = 0; s < sections.length; s++) {
                if (sections[s].hasOnlyAir() || !sections[s].maybeHas(state -> state.is(ore))) continue;
                int base = chunk.getSectionYFromSectionIndex(s) << 4, here = 0;
                BlockPos first = null;
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    BlockState state = sections[s].getBlockState(x, y, z);
                    if (!state.is(ore)) continue;
                    BlockPos at = new BlockPos(chunk.getPos().getMinBlockX() + x, base + y, chunk.getPos().getMinBlockZ() + z);
                    if (first == null) first = at;
                    here++;
                    double d = at.distSqr(origin);
                    if (d < best) {
                        best = d;
                        nearest = at;
                    }
                }
                count += here;
                if (here > richest) {
                    richest = here;
                    richestAt = first;
                }
            }
        }
    }

    private static List<LivingEntity> sought(ServerLevel world, String key) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : world.getAllEntities()) {
            if (!(e instanceof LivingEntity living) || !visible(living)) continue;
            boolean match = switch (key) {
                case "boss" -> LordOfMysteriesSkill.isBoss(living);
                case "foe" -> living instanceof Enemy;
                case "beyonder" -> BeyonderData.isBeyonder(living);
                default -> BuiltInRegistries.ENTITY_TYPE.getKey(living.getType()).toString().equals(key);
            };
            if (match) out.add(living);
        }
        return out;
    }

    /** The nearest being of this kind to the place the diviner left the world at, or null. */
    static LivingEntity nearest(ServerPlayer sp, ServerLevel world, String key) {
        BlockPos origin = originIn(sp, world);
        return sought(world, key).stream().min(Comparator.comparingDouble(e -> e.blockPosition().distSqr(origin))).orElse(null);
    }

    public static List<Component> beings(ServerPlayer sp, ServerLevel world, String key) {
        BlockPos origin = originIn(sp, world);
        LivingEntity best = nearest(sp, world, key);
        int count = sought(world, key).size();
        if (best == null) return List.of(t("beings.none", pretty(world.dimension().location())).withColor(GRAY));
        List<Component> lines = found(sp, world, origin, best.blockPosition(), true, best.getDisplayName());
        lines.add(state(best));
        if (!VAGUE.contains(sp.getUUID())) DoorGifts.saw(sp, best);
        if (count > 1) lines.add(t("beings.count", count).withColor(FAINT));
        return lines;
    }

    /** Life, rank and existence of a being, on one line. */
    private static Component state(LivingEntity e) {
        MutableComponent line = t("state.life", (int) Math.ceil(e.getHealth()), (int) e.getMaxHealth());
        boolean masked = TurnedPowers.falsified(e);                                                          // the lie Tensura's Falsifier tells
        if (masked || BeyonderData.isBeyonder(e)) line.append(", ").append(t("state.beyonder", pathwayName(masked ? TurnedPowers.mask(e) : BeyonderData.getPathway(e)), masked ? 9 : BeyonderData.getSequence(e)));
        double ep = TensuraSouls.ep(e);
        if (ep > 0) line.append(", ").append(Component.literal(String.format(Locale.ROOT, "%,d EP", (long) ep)));
        return line.withColor(FAINT);
    }

    public static List<Component> people(ServerPlayer sp, String key) {
        int colon = key.indexOf(':');
        UUID id;
        try {
            id = UUID.fromString(key.substring(colon + 1));
        } catch (IllegalArgumentException ex) {
            return List.of(t("nothing").withColor(RED));
        }
        if (key.startsWith("follower:")) {
            String name = Followers.of(sp).get(id);
            if (name == null) return List.of(t("nothing").withColor(RED));
            for (ServerLevel level : sp.server.getAllLevels()) {
                if (!(level.getEntity(id) instanceof LivingEntity follower)) continue;
                List<Component> lines = found(sp, level, originIn(sp, level), follower.blockPosition(), true, Component.literal(name));
                lines.add(state(follower));
                if (!VAGUE.contains(sp.getUUID())) DoorGifts.saw(sp, follower);
                return lines;
            }
            return List.of(t("people.asleep", name).withColor(GRAY));
        }
        ServerPlayer target = sp.server.getPlayerList().getPlayer(id);
        if (target == null || target == sp) return List.of(t("nothing").withColor(RED));
        int clear = clarity(sp, target);
        if (clear <= 0) return List.of(t("people.hidden", target.getName()).withColor(RED));
        List<Component> lines = new ArrayList<>();
        lines.add(t("people.world", target.getName(), pretty(target.level().dimension().location())).withColor(PALE));
        if (clear >= 4 && !VAGUE.contains(sp.getUUID())) DoorGifts.saw(sp, target);
        if (clear >= 4) lines.add(t("people.at", target.getBlockX(), target.getBlockY(), target.getBlockZ()).withColor(PALE));
        if (clear >= 7) lines.add(state(target));
        if (clear >= 10) {
            ResourceLocation race = NightmareLink.raceOf(target);
            if (race != null) lines.add(t("people.race", pretty(race)).withColor(FAINT));
            float sanity = target.getData(ModAttachments.SANITY_COMPONENT).getSanity();
            lines.add(t("people.mind", Math.round(sanity * 100)).withColor(FAINT));
            if (!target.getMainHandItem().isEmpty()) lines.add(t("people.holds", target.getMainHandItem().getHoverName()).withColor(FAINT));
        } else {
            lines.add(t("people.faint").withColor(FAINT));
        }
        return lines;
    }

    /** How clearly someone is seen, 0 not at all: LOTM's contest of divination against concealment. */
    public static int clarity(ServerPlayer sp, ServerPlayer target) {
        if (ConcealmentAuthorityAbility.undivinable(target) || LordOfShadowsAbility.concealed(target)
                || DivinationAbility.DIVINATION_IMMUNE.contains(target.getUUID())
                || FateAbility.fateHidden(target) && !FateAbility.commandsFate(sp)) return 0;
        return Math.max(0, 3 + DivinationUtil.getDivinationPower(sp) - DivinationUtil.getConcealmentPower(target));
    }

    public static List<Component> powers(ServerPlayer sp, String key) {
        String what = key.substring(key.indexOf(':') + 1);
        List<Component> lines = new ArrayList<>();
        if (key.startsWith("sefirah:")) {
            Component name = Component.translatable("lotm.sefirot." + what);
            for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
                if (!SefirahHandler.getClaimedSefirot(p).equals(what)) continue;
                lines.add(holder(sp, p, name));
                return lines;
            }
            lines.add(t("powers.unheld", name).withColor(GRAY));
            return lines;
        }
        if (!UniquenessSkill.PATHWAYS.contains(what)) return List.of(t("nothing").withColor(RED));
        Component name = t("powers.uniqueness", pathwayName(what));
        for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
            if (!UniquenessSkill.holds(p, what) && !LordOfMysteries.holds(p, what)) continue;
            lines.add(holder(sp, p, name));
            return lines;
        }
        Integer entity = UniquenessEntity.ACTIVE_ENTITIES.get(what);
        if (entity != null) {
            for (ServerLevel level : sp.server.getAllLevels()) {
                if (!(level.getEntity(entity) instanceof UniquenessEntity u) || u.isRemoved()) continue;
                return found(sp, level, originIn(sp, level), u.blockPosition(), true, name);
            }
        }
        lines.add(t(LordOfMysteries.anyoneAccommodated(sp.server, what) ? "powers.away" : "powers.formless", name).withColor(GRAY));
        ServerPlayer first = null;
        for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
            if (!BeyonderData.isBeyonder(p) || !BeyonderData.getPathway(p).equals(what) || p != sp && TurnedPowers.falsified(p) || p != sp && clarity(sp, p) <= 0) continue;
            if (first == null || BeyonderData.getSequence(p) < BeyonderData.getSequence(first)) first = p;
        }
        if (first != null) lines.add(t("powers.foremost", pathwayName(what), first.getName(), BeyonderData.getSequence(first)).withColor(FAINT));
        return lines;
    }

    private static Component holder(ServerPlayer sp, ServerPlayer p, Component name) {
        if (p == sp) return t("powers.yours", name).withColor(PALE);
        return clarity(sp, p) > 0 ? t("powers.held", name, p.getName()).withColor(PALE) : t("powers.veiled", name).withColor(GRAY);
    }

    /** The formula a choice stands for, or null. */
    static PotionRecipe recipe(ServerPlayer sp, String key) {
        if (key.equals("next")) return nextPotion(sp);
        for (PotionRecipe r : recipes()) if (BuiltInRegistries.ITEM.getKey(r.potion()).toString().equals(key)) return r;
        return null;
    }

    public static List<Component> potion(ServerPlayer sp, String key) {
        PotionRecipe recipe = recipe(sp, key);
        if (recipe == null) return List.of(t("nothing").withColor(RED));
        List<ItemStack> kept = SefirahSkill.vaultItems(sp);
        List<Component> lines = new ArrayList<>();
        lines.add(t("potions.name", new ItemStack(recipe.potion()).getHoverName(), pathwayName(recipe.potion().getPathway()), recipe.potion().getSequence()).withColor(PALE));
        lines.add(ingredient(sp, kept, recipe.mainIngredient(), true));
        for (ItemStack s : recipe.supplementaryIngredients()) if (!s.isEmpty()) lines.add(ingredient(sp, kept, s, false));
        return lines;
    }

    private static Component ingredient(ServerPlayer sp, List<ItemStack> vault, ItemStack wanted, boolean main) {
        int have = 0, stored = 0;
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack s = sp.getInventory().getItem(i);
            if (s.is(wanted.getItem())) have += s.getCount();
        }
        for (ItemStack s : vault) if (s.is(wanted.getItem())) stored += s.getCount();
        MutableComponent line = t(main ? "potions.main" : "potions.other", wanted.getHoverName());
        if (have > 0) line.append(" ").append(t("potions.have", have));
        if (stored > 0) line.append(" ").append(t("potions.vault", stored));
        return line.withColor(have + stored > 0 ? 0x9fd6a4 : GRAY);
    }

    /** The thing in the hand. Above the fog a sealed artifact cannot strike back, so it is always read in full. */
    public static List<Component> object(ServerPlayer sp, ItemStack stack) {
        if (stack.isEmpty()) return List.of(t("object.empty").withColor(GRAY));
        List<Component> lines = new ArrayList<>();
        lines.add(t("object.name", stack.getHoverName(), pretty(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace())).withColor(PALE));
        SealedArtifactData artifact = stack.get(ModDataComponents.SEALED_ARTIFACT_DATA);
        if (artifact != null) {
            stack.set(ModDataComponents.SEALED_ARTIFACT_APPRAISED, true);
            lines.add(t("object.artifact", pathwayName(artifact.pathway()), artifact.sequence(), artifact.abilities().size()).withColor(GRAY));
            for (NegativeEffect effect : artifact.negativeEffect()) lines.add(t("object.price", effect.getDisplayName()).withColor(RED));
        }
        NightmareLink.Artifact weapon = NightmareLink.artifact(stack);
        if (weapon != null) lines.add(t("object.weapon", weapon.grade(), pathwayName(weapon.pathway()), weapon.sequence()).withColor(GRAY));
        if (stack.getItem() instanceof BeyonderCharacteristicItem c) lines.add(t("object.characteristic", pathwayName(c.getPathway()), c.getSequence()).withColor(GRAY));
        if (CorruptedCharacteristics.isCorrupted(stack)) lines.add(t("object.corrupted").withColor(RED));
        int stage = CastleAura.stage(stack);
        if (stage > 0) {
            String whose = stack.get(CastleAura.AURA).owner();
            lines.add((whose.isEmpty() ? Component.translatable("tensuralotm.castle_aura.stage" + stage)
                    : Component.translatable("tensuralotm.castle_aura.stage" + stage + ".owner", whose)).withColor(GRAY));
        }
        for (PotionRecipe r : recipes()) {
            if (lines.size() >= 9) break;
            boolean main = r.mainIngredient().is(stack.getItem());
            if (!main && r.supplementaryIngredients().stream().noneMatch(s -> s.is(stack.getItem()))) continue;
            lines.add(t(main ? "object.mainOf" : "object.otherOf", new ItemStack(r.potion()).getHoverName(), pathwayName(r.potion().getPathway()), r.potion().getSequence()).withColor(FAINT));
        }
        List<String> others = new ArrayList<>();
        for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
            if (p != sp && others.size() < 6 && clarity(sp, p) > 0 && p.getInventory().hasAnyMatching(s -> s.is(stack.getItem()))) others.add(p.getGameProfile().getName());
        }
        lines.add((others.isEmpty() ? t("object.alone") : t("object.others", String.join(", ", others))).withColor(FAINT));
        return lines;
    }

    /** Three cards: where you last died, what waits where you left the world, and what the sky brings there. */
    public static List<Component> fate(ServerPlayer sp) {
        GlobalPos left = origin(sp);
        ServerLevel world = sp.server.getLevel(left.dimension());
        if (world == null) return List.of(t("nothing").withColor(RED));
        List<Component> lines = new ArrayList<>();

        var death = sp.getLastDeathLocation();
        lines.add(card("past", death.isPresent() ? "death" : "fool"));
        lines.add(death.map(d -> t("fate.grave", d.pos().getX(), d.pos().getY(), d.pos().getZ(), pretty(d.dimension().location())))
                .orElseGet(() -> t("fate.unscarred")).withColor(GRAY));

        // the land there may be asleep; this wakes the one chunk the diviner will return to anyway
        world.getChunk(left.pos());
        int foes = 0;
        LivingEntity worst = null;
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(left.pos()).inflate(32), CastleDivination::visible)) {
            if (!(e instanceof Enemy)) continue;
            foes++;
            if (worst == null || e.getMaxHealth() > worst.getMaxHealth()) worst = e;
        }
        boolean night = world.dimensionType().hasSkyLight() && world.isNight();
        lines.add(card("present", foes > 0 ? "tower" : night ? "moon" : "sun"));
        lines.add((foes > 0 ? t("fate.foes", foes, worst.getDisplayName()) : t(night ? "fate.night" : "fate.calm")).withColor(foes > 0 ? RED : GRAY));

        MutableComponent sky;
        String future;
        if (!(world.getLevelData() instanceof ServerLevelData data) || !world.dimensionType().hasSkyLight()) {
            future = "hermit";
            sky = t("fate.nosky");
        } else if (data.isThundering() || data.isRaining()) {
            future = "star";
            sky = t("fate.clears", Math.max(1, (data.isThundering() ? data.getThunderTime() : data.getRainTime()) / 1200));
        } else {
            int rain = data.getClearWeatherTime() > 0 ? data.getClearWeatherTime() : data.getRainTime();
            future = rain < 24000 ? "hanged_man" : "wheel";
            sky = t("fate.rain", Math.max(1, rain / 1200));
        }
        lines.add(card("future", future));
        int nights = Math.floorMod(-world.getMoonPhase(), 8);
        lines.add(sky.append(" ").append(nights == 0 ? t("fate.fullmoon") : t("fate.moon", nights)).withColor(GRAY));
        if (BeyonderData.isBeyonder(sp)) {
            float digestion = BeyonderData.getDigestionProgress(sp);
            int percent = Math.round(digestion <= 1f ? digestion * 100 : digestion);
            lines.add((percent >= 100 && BeyonderData.getSequence(sp) > 0 ? t("fate.ready", BeyonderData.getSequence(sp) - 1) : t("fate.digestion", percent)).withColor(FAINT));
        }
        return lines;
    }

    private static Component card(String when, String which) {
        return t("fate." + when, t("card." + which)).withColor(PALE);
    }

    // ---- the Door of Light --------------------------------------------------------------------------------------------
    private static final String LAST_DOOR = "tensuralotm_castle_door";

    /** The owner touches the Door: from Sequence 2 it opens on the place they last divined, once the land there has been made. */
    public static boolean throughTheDoor(ServerPlayer sp) {
        if (sp.position().distanceTo(DOOR) > DOOR_REACH) return false;
        if (sp.level().dimension() == CastleFogSync.CASTLE && BehindTheDoor.waits(sp)) return BehindTheDoor.enter(sp);
        int needed = BridgeConfig.CASTLE_DOOR_SEQUENCE.get();
        if (!BeyonderData.isBeyonder(sp) || sequence(sp) > needed) {
            tell(sp, t("door.closed", needed));
            return false;
        }
        Path path = PATHS.get(sp.getUUID());
        if (path == null) {
            tell(sp, t("door.nowhere"));
            return false;
        }
        long now = sp.server.overworld().getGameTime(), last = sp.getPersistentData().getLong(LAST_DOOR);
        long rest = BridgeConfig.CASTLE_DOOR_COOLDOWN.get() * 20L, wait = last + rest - now;
        if (last > 0 && wait > 0 && wait <= rest && !sp.isCreative()) {
            tell(sp, t("door.rests", (wait + 19) / 20));
            return false;
        }
        ServerLevel world = sp.server.getLevel(path.world());
        if (world == null) {
            tell(sp, t("door.blocked", path.what()));
            return false;
        }
        int cx = path.pos().getX() >> 4, cz = path.pos().getZ() >> 4;
        boolean ready = true;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) ready &= world.hasChunk(cx + x, cz + z);
        if (ready) return step(sp, world, path);
        // land nobody has seen yet takes a while to make; the server must not stand still for it
        if (!BUSY.add(sp.getUUID())) return false;
        tell(sp, t("door.opens"));
        SEARCH.execute(() -> {
            try {
                List<java.util.concurrent.CompletableFuture<?>> land = new ArrayList<>();
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) land.add(world.getChunkSource().getChunkFuture(cx + x, cz + z, ChunkStatus.FULL, true));
                for (var chunk : land) chunk.get(60, TimeUnit.SECONDS);
            } catch (Exception ex) {
                TensuraLotm.LOGGER.warn("The land behind the Door of Light is slow to come: {}", ex.toString());
            }
            sp.server.execute(() -> {
                BUSY.remove(sp.getUUID());
                if (!sp.hasDisconnected() && sp.isAlive() && mayDivine(sp) && sp.position().distanceTo(DOOR) <= DOOR_REACH) step(sp, world, path);
            });
        });
        return true;
    }

    private static boolean step(ServerPlayer sp, ServerLevel world, Path path) {
        Vec3 spot = footing(world, path.pos(), path.exact());
        if (spot == null) {
            tell(sp, t("door.blocked", path.what()));
            return false;
        }
        sound(sp, SoundEvents.PORTAL_TRAVEL, 0.35f, 1.4f);
        SefirahHandler.leaveSefirah(sp, false);
        if (SefirahHandler.isInSefirot(sp)) return false;              // LOTM kept them there (no way back known)
        sp.teleportTo(world, spot.x, spot.y, spot.z, sp.getYRot(), 0);
        sp.fallDistance = 0;
        sp.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false));
        sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 3, true, false));
        SefirahHandler.playCorrectEffect(BlockPos.containing(spot), SefirahSkill.CASTLE, true, world);
        sp.getPersistentData().putLong(LAST_DOOR, sp.server.overworld().getGameTime());
        PATHS.remove(sp.getUUID());
        tell(sp, t("door.through", path.what()));
        return true;
    }

    /** Solid ground with room to stand, at the place or as near to it as there is any; null if there is none. */
    public static Vec3 footing(ServerLevel world, BlockPos at, boolean exact) {
        for (int r = 0; r <= 24; r += 4) {
            for (int dx = -r; dx <= r; dx += 4) for (int dz = -r; dz <= r; dz += 4) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                int x = at.getX() + dx, z = at.getZ() + dz;
                if (!world.getWorldBorder().isWithinBounds(x, z)) continue;
                world.getChunk(x >> 4, z >> 4);
                boolean roofed = world.dimensionType().hasCeiling();
                int top = roofed ? world.getMinBuildHeight() + world.dimensionType().logicalHeight() - 6
                        : world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                // what was seen underground (a cave, a being) is reached where it is, if one can stand there
                if (exact) {
                    for (int dy = 0; dy <= 5; dy++) {
                        if (standable(world, new BlockPos(x, at.getY() + dy, z))) return new Vec3(x + 0.5, at.getY() + dy, z + 0.5);
                        if (standable(world, new BlockPos(x, at.getY() - dy, z))) return new Vec3(x + 0.5, at.getY() - dy, z + 0.5);
                    }
                }
                for (int y = top; y > world.getMinBuildHeight(); y--) {
                    if (standable(world, new BlockPos(x, y, z))) return new Vec3(x + 0.5, y, z + 0.5);
                    if (!roofed && y < top - 3) break;
                }
            }
        }
        return null;
    }

    private static boolean standable(ServerLevel world, BlockPos feet) {
        BlockState ground = world.getBlockState(feet.below());
        return ground.isFaceSturdy(world, feet.below(), net.minecraft.core.Direction.UP) && !ground.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                && free(world, feet) && free(world, feet.above());
    }

    private static boolean free(ServerLevel world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getCollisionShape(world, pos).isEmpty() && state.getFluidState().isEmpty() && !state.is(net.minecraft.tags.BlockTags.FIRE);
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        PATHS.remove(e.getEntity().getUUID());
        BUSY.remove(e.getEntity().getUUID());
        VAGUE.remove(e.getEntity().getUUID());
    }

    // ---- words --------------------------------------------------------------------------------------------------------
    private static MutableComponent t(String key, Object... args) {
        return Component.translatable("tensuralotm.divination." + key, args);
    }

    private static List<Component> none(Component what, ServerLevel world, int reach) {
        return new ArrayList<>(List.of(t("none", what, String.format(Locale.ROOT, "%,d", reach), pretty(world.dimension().location())).withColor(GRAY)));
    }

    /** Says where it is, and keeps it as the place the Door of Light leads to. */
    private static List<Component> found(ServerPlayer sp, ServerLevel world, BlockPos origin, BlockPos pos, boolean exact, Component what) {
        if (VAGUE.contains(sp.getUUID())) {                    // only whereabouts: nothing the Door could open on
            double dx = pos.getX() - origin.getX(), dz = pos.getZ() - origin.getZ();
            int about = Math.max(1, (int) Math.round(Math.sqrt(dx * dx + dz * dz) / 500)) * 500;
            return new ArrayList<>(List.of(t("vague", what, String.format(Locale.ROOT, "%,d", about), t("dir." + direction(dx, dz)), pretty(world.dimension().location())).withColor(PALE)));
        }
        PATHS.put(sp.getUUID(), new Path(world.dimension(), pos.immutable(), exact, what));
        List<Component> lines = new ArrayList<>();
        lines.add(t("found", what, pos.getX(), exact ? String.valueOf(pos.getY()) : "~", pos.getZ(), pretty(world.dimension().location())).withColor(PALE));
        double dx = pos.getX() - origin.getX(), dz = pos.getZ() - origin.getZ();
        int distance = (int) Math.sqrt(dx * dx + dz * dz);
        String suffix = origin(sp).dimension().equals(world.dimension()) ? "" : ".other";
        lines.add((distance < 8 ? t("here" + suffix)
                : t("way" + suffix, String.format(Locale.ROOT, "%,d", distance), t("dir." + direction(dx, dz)))).withColor(GRAY));
        return lines;
    }

    static String direction(double dx, double dz) {
        String[] names = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};
        return names[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0), 8)];
    }

    private static Component from(ResourceLocation id) {
        return id.getNamespace().equals("minecraft") ? Component.empty() : Component.literal(pretty(id.getNamespace()));
    }

    public static String pathwayName(String pathway) {
        var info = BeyonderData.pathwayInfos.get(pathway);
        return info != null ? info.getName() : pretty(pathway);
    }

    public static String pretty(ResourceLocation id) {
        return pretty(id.getPath().substring(id.getPath().lastIndexOf('/') + 1));
    }

    /** A structure. Some mods sort theirs in folders, and "acacia" says nothing without its "goblin_village". */
    public static String placeName(ResourceLocation id) {
        String[] parts = id.getPath().split("/");
        return pretty(parts.length < 2 ? id.getPath() : parts[parts.length - 2] + "_" + parts[parts.length - 1]);
    }

    private static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String p : path.replace('/', '_').split("_")) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static void tell(ServerPlayer sp, MutableComponent line) {
        AbilityUtil.sendActionBar(sp, line.withColor(GRAY));
    }

    private static void sound(ServerPlayer sp, SoundEvent sound, float volume, float pitch) {
        sp.level().playSound(null, sp.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
