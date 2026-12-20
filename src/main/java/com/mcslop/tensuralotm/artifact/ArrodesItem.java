package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.compat.ArrodesTensura;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.compat.TensuraSouls;
import com.mcslop.tensuralotm.link.Followers;
import com.mojang.datafixers.util.Pair;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.beyonders.potions.PotionRecipes;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.ChatFormatting;
import de.jakob.lotm.beyonders.abilities.demoness.mirror.MirrorWorld;
import de.jakob.lotm.beyonders.abilities.wheel_of_fortune.passives.HighSpiritualityAbility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Magic Mirror" Arrodes (LOTM wiki): a Grade 1 Sealed Artifact, a silver mirror with ancient patterns on the back and
 * an eye on each side of the front, with great divination, prying knowledge and the power to call lightning.
 * <p>
 * She floats beside you when worn in her Curios slot or told to follow (ArrodesCompanion), and has a screen with all she can
 * be asked. Use to wake her; while she listens (holding the mirror), whatever you type in chat is asked of her instead of being
 * said aloud, and the mirror's words are shown to you and to everyone within 16 blocks. She knows the Tensura world
 * (skills, races, EP, bosses, Nightmare weapons: ArrodesTensura), where players, structures, biomes, creatures and ores
 * are, the weakness of whatever you look at (and lays it bare for Death Knell), Beyonder potion formulas, your own
 * Sequence and digestion, the weather and the moon. Sneak + use: she strikes what you look at with lightning.
 * <p>
 * Her rules (the downside):
 *  - Someone must be present to witness (another player, a villager or other NPC, a tamed pet).
 *  - After every answer she asks a question back. Refuse, stay silent for a minute, or lie (some of her questions she
 *    can check) and the lightning answers.
 *  - She will not speak of gods, refuses paradoxes and unsolved problems, and strikes those who threaten her.
 * Her masters - a Beyonder of the Fool pathway or the Sefirah Castle's owner, as Klein was - need no witness; she calls
 * them Great Master, asks only harmless questions and never calls the lightning down on them.
 */
public class ArrodesItem extends Item {
    private static final int LISTEN_TICKS = 1200, ANSWER_TICKS = 1200, LIGHTNING_COOLDOWN = 200, WITNESS_RANGE = 16;

    public ArrodesItem(Properties properties) {
        super(properties);
    }

    // ---- sessions ---------------------------------------------------------------------------------------------------
    enum Stage { LISTENING, AWAITING }

    record Question(String text, BiFunction<ServerPlayer, String, Boolean> check) {}

    static final class Session {
        Stage stage = Stage.LISTENING;
        long until;
        Question question;
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        if (player.isShiftKeyDown()) {
            strikeAt(sp);
            return InteractionResultHolder.consume(stack);
        }
        if (stillWaiting(sp) || !willing(sp)) return InteractionResultHolder.consume(stack);
        boolean master = isMaster(sp);
        open(sp);
        List<ServerPlayer> audience = audience(sp);
        say(audience, mirror(master
                ? "Great Master! Your loyal and humble servant Arrodes has been waiting. How may I serve you?"
                : "Honoured one, your loyal and humble servant Arrodes greets you. What would you ask of me?"));
        sp.sendSystemMessage(Component.translatable("tensuralotm.arrodes.how").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        shimmer(sp);
        return InteractionResultHolder.consume(stack);
    }

    private static Session open(ServerPlayer sp) {
        Session fresh = new Session();
        fresh.until = sp.level().getGameTime() + LISTEN_TICKS;
        SESSIONS.put(sp.getUUID(), fresh);
        ArrodesCompanion.update(sp);
        return fresh;
    }

    /** She asked something and will hear nothing else first. */
    private static boolean stillWaiting(ServerPlayer sp) {
        Session s = SESSIONS.get(sp.getUUID());
        if (s == null || s.stage != Stage.AWAITING || sp.level().getGameTime() >= s.until) return false;
        say(audience(sp), mirror("I am still waiting for your answer: " + s.question.text()));
        return true;
    }

    /** Her rule: someone must be present to witness, unless her master asks. */
    private static boolean willing(ServerPlayer sp) {
        if (isMaster(sp) || !BridgeConfig.ARRODES_NEEDS_WITNESS.get() || witnessed(sp)) return true;
        Component dark = Component.translatable("tensuralotm.arrodes.no_witness").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        sp.sendSystemMessage(dark);
        ArtifactNet.note(sp, "mirror", "The mirror stays dark. Arrodes speaks only when someone is present to witness.");
        return false;
    }

    /**
     * Words for her from her screen, or from chat by her name, whether she is held or afloat. {@code typed}: the player's
     * own words, which may be the answer she waits for; a question picked from the list never is.
     */
    public static void ask(ServerPlayer sp, String text, boolean typed) {
        if (!holding(sp) || text.isBlank()) return;
        Session s = SESSIONS.get(sp.getUUID());
        boolean awaited = s != null && s.stage == Stage.AWAITING && sp.level().getGameTime() < s.until;
        if (awaited && !typed) {
            stillWaiting(sp);
            return;
        }
        if (!awaited) {
            if (!willing(sp)) return;
            s = open(sp);
        }
        handle(sp, s, text);
    }

    /**
     * She opens the world behind the mirrors, or lets her holder out of it again where they stand. Going in costs a question;
     * coming out is free and needs no witness, so nobody is left in there.
     */
    public static void throughTheMirror(ServerPlayer sp) {
        if (!holding(sp) || !sp.isAlive()) return;
        boolean inside = MirrorWorld.isMirrorWorld(sp.level()), master = isMaster(sp);
        if (inside) {
            if (MirrorWorld.isTrapped(sp)) say(audience(sp), mirror("Another hand holds this glass shut. Find the true pane."));
            else if (MirrorWorld.exitReflected(sp)) say(List.of(sp), mirror(master ? "Welcome back, Great Master." : "You are on your own side again."));
            return;
        }
        if (stillWaiting(sp) || !willing(sp)) return;
        Item self = ArtifactItems.ARRODES.get();
        if (sp.getCooldowns().isOnCooldown(self)) return;
        if (SefirahHandler.isInSefirot(sp) || MirrorWorld.level(sp.server) == null) {
            say(audience(sp), mirror("This place throws no reflection. I cannot open it here."));
            return;
        }
        if (HighSpiritualityAbility.blocksTeleport(sp)) return;
        sp.getCooldowns().addCooldown(self, LIGHTNING_COOLDOWN);
        shimmer(sp);
        sp.stopRiding();
        MirrorWorld.enter(sp, MirrorWorld.virtualRoom(sp.serverLevel(), sp.blockPosition()), null);
        say(audience(sp), mirror(master ? "The world behind the glass is open to you, Great Master!" : "Step through. Every service has its price."));
        Session s = new Session();
        SESSIONS.put(sp.getUUID(), s);
        askBack(sp, s, sp.level().getGameTime());
    }

    /** Lightning on whatever the holder looks at. */
    public static void strikeAt(ServerPlayer sp) {
        if (holding(sp) && !stillWaiting(sp) && willing(sp)) lightning(sp, isMaster(sp));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.arrodes.grade").withStyle(ChatFormatting.AQUA));
        for (String k : new String[]{"use", "float", "lightning", "mirror", "knows", "price", "witness"}) {
            lines.add(Component.translatable("tensuralotm.arrodes." + k)
                    .withStyle(k.equals("price") || k.equals("witness") ? ChatFormatting.DARK_PURPLE : ChatFormatting.DARK_GRAY));
        }
        lines.add(3, ArtifactItems.useHint());
        lines.add(4, ArtifactItems.wheelHint());
    }

    public static boolean isMaster(ServerPlayer sp) {
        if (BeyonderData.isBeyonder(sp) && "fool".equals(BeyonderData.getPathway(sp))) return true;
        try {
            return "sefirah_castle".equals(SefirahHandler.getClaimedSefirot(sp));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** In hand, or floating at the shoulder. */
    private static boolean holding(ServerPlayer sp) {
        return inHand(sp) || !ArrodesCompanion.floating(sp).isEmpty();
    }

    static boolean inHand(ServerPlayer sp) {
        return sp.getMainHandItem().getItem() instanceof ArrodesItem || sp.getOffhandItem().getItem() instanceof ArrodesItem;
    }

    /** She is awake and expects words. */
    static boolean listening(ServerPlayer sp) {
        return SESSIONS.containsKey(sp.getUUID());
    }

    static boolean witnessed(ServerPlayer sp) {
        if (audience(sp).size() > 1) return true;
        // she feels the Sefirah Castle's aura on what you carry, and is not shy before its owner's things
        if (com.mcslop.tensuralotm.link.CastleAura.carried(sp) == 2) return true;
        return !sp.level().getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(WITNESS_RANGE),
                e -> e != sp && e.isAlive() && (e instanceof Npc
                        || e instanceof OwnableEntity o && sp.getUUID().equals(o.getOwnerUUID()))).isEmpty();
    }

    /** The asker and every player near enough to read the mirror. */
    static List<ServerPlayer> audience(ServerPlayer sp) {
        List<ServerPlayer> list = new ArrayList<>();
        list.add(sp);
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other != sp && !other.isSpectator() && other.distanceToSqr(sp) <= WITNESS_RANGE * WITNESS_RANGE) list.add(other);
        }
        return list;
    }

    private static MutableComponent mirror(String text) {
        return Component.literal("✧ Arrodes: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(text).withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC));
    }

    private static void say(List<ServerPlayer> audience, Component line) {
        for (ServerPlayer p : audience) p.sendSystemMessage(line);
        String words = line.getString();
        ArtifactNet.note(audience.get(0), "mirror", words);              // the asker's screen keeps the conversation
        if (words.startsWith("✧")) ArrodesCompanion.speaks(audience.get(0));
    }

    /** Ahead and to the right, around the mirror: light in the holder's own eyes would blind them. */
    private static Vec3 mirrorSide(ServerPlayer sp) {
        Vec3 ahead = Vec3.directionFromRotation(0, sp.getYRot());
        return sp.getEyePosition().add(ahead.scale(2.1)).add(-ahead.z * 1.5, 0, ahead.x * 1.5);
    }

    private static void shimmer(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        Vec3 at = mirrorSide(sp);
        level.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 20, 0.3, 0.3, 0.3, 0.4);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 5, 0.2, 0.25, 0.2, 0.01);
        level.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.4f);
    }

    // ---- chat: questions and answers --------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChat(ServerChatEvent e) {
        ServerPlayer sp = e.getPlayer();
        Session s = SESSIONS.get(sp.getUUID());
        String text = e.getRawText();
        boolean called = CALLED.matcher(text).find();
        if (!holding(sp) || s == null && !called) return;
        // Afloat she only listens in when she is named, or when she waits for an answer: other talk stays talk
        if (!called && !inHand(sp) && s.stage != Stage.AWAITING) return;
        e.setCanceled(true);
        sp.server.execute(() -> ask(sp, text, true));
    }

    private static final Pattern CALLED = Pattern.compile("^\\W*arrodes\\b", Pattern.CASE_INSENSITIVE);

    static void handle(ServerPlayer sp, Session s, String text) {
        long now = sp.level().getGameTime();
        if (SESSIONS.get(sp.getUUID()) != s || now > s.until) return;
        List<ServerPlayer> audience = audience(sp);
        String name = sp.getGameProfile().getName();
        if (s.stage == Stage.AWAITING) {
            say(audience, Component.literal(name + " answers the mirror: " + text).withStyle(ChatFormatting.GRAY));
            if (refusal(text)) {
                punish(sp, "You refuse me? Then take this instead.");
                return;
            }
            Boolean truth = s.question.check() == null ? null : s.question.check().apply(sp, text);
            if (Boolean.FALSE.equals(truth)) {
                punish(sp, "A lie. The mirror sees what you carry and what you are.");
                return;
            }
            say(audience, mirror(SATISFIED[sp.getRandom().nextInt(SATISFIED.length)]));
            s.stage = Stage.LISTENING;
            s.question = null;
            s.until = now + LISTEN_TICKS;
            return;
        }
        say(audience, Component.literal(name + " asks the mirror: " + text).withStyle(ChatFormatting.GRAY));
        Reply reply = answer(sp, text);
        for (String line : reply.lines()) say(audience, mirror(line));
        if (reply.punish()) {
            punish(sp, null);
            return;
        }
        shimmer(sp);
        if (reply.price()) askBack(sp, s, now);
        else s.until = now + LISTEN_TICKS;
    }

    private static void askBack(ServerPlayer sp, Session s, long now) {
        Question q = pick(sp);
        s.stage = Stage.AWAITING;
        s.question = q;
        s.until = now + ANSWER_TICKS;
        say(audience(sp), Component.literal("✧ Arrodes asks: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(q.text()).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC)));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || sp.tickCount % 20 != 0) return;
        Session s = SESSIONS.get(sp.getUUID());
        if (s == null || sp.level().getGameTime() <= s.until) return;
        if (s.stage == Stage.AWAITING) {
            punish(sp, "Silence is an answer too. A poor one.");
        } else {
            SESSIONS.remove(sp.getUUID());
            say(audience(sp), mirror("The silver surface grows still."));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        SESSIONS.remove(e.getEntity().getUUID());
    }

    private static final String[] SATISFIED = {
            "Hehe. Thank you for your honesty.", "How interesting. Ask on, if you dare.", "Your answer pleases me. What else?",
            "I will remember that. Is there more you wish to know?"};

    static boolean refusal(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        if (t.replaceAll("[^a-z0-9]", "").isEmpty()) return true;
        List<String> w = words(t);
        if (w.contains("pass") || w.contains("skip") || w.contains("refuse") || w.contains("decline")) return true;
        for (String p : new String[]{"won't tell", "wont tell", "not telling", "none of your business", "no comment",
                "not answering", "won't answer", "wont answer", "mind your own", "shut up"}) {
            if (t.contains(p)) return true;
        }
        return false;
    }

    /** Her punishment: a lightning strike (a harmless spark for her master), and the session ends. */
    static void punish(ServerPlayer sp, String why) {
        SESSIONS.remove(sp.getUUID());
        List<ServerPlayer> audience = audience(sp);
        if (why != null) say(audience, mirror(why));
        ServerLevel level = sp.serverLevel();
        if (isMaster(sp)) {
            say(audience, mirror("...but I could never strike you, Great Master. Forgive me."));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mirrorSide(sp).x, sp.getEyeY(), mirrorSide(sp).z, 12, 0.3, 0.3, 0.3, 0.1);
            return;
        }
        if (BridgeConfig.ARRODES_LIGHTNING.get()) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(Vec3.atBottomCenterOf(sp.blockPosition()));
                bolt.setDamage(4.0f);
                level.addFreshEntity(bolt);
                return;
            }
        }
        sp.hurt(sp.damageSources().lightningBolt(), 4.0f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 0.8, sp.getZ(), 20, 0.3, 0.5, 0.3, 0.1);
    }

    /** Sneak + use: she strikes what the holder looks at; the price is a question, as always. */
    private static void lightning(ServerPlayer sp, boolean master) {
        Item self = ArtifactItems.ARRODES.get();
        if (sp.getCooldowns().isOnCooldown(self)) return;
        ServerLevel level = sp.serverLevel();
        LivingEntity target = DeathKnellItem.aim(sp, 48, 6);
        Vec3 at = target != null ? target.position() : DeathKnellItem.trace(sp, sp.getEyePosition(), sp.getLookAngle(), 48).end();
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at);
        bolt.setCause(sp);
        level.addFreshEntity(bolt);
        sp.getCooldowns().addCooldown(self, LIGHTNING_COOLDOWN);
        say(audience(sp), mirror(master ? "As you command, Great Master!" : "As you wish. Every service has its price."));
        Session s = new Session();
        SESSIONS.put(sp.getUUID(), s);
        askBack(sp, s, level.getGameTime());
    }

    // ---- what she knows ---------------------------------------------------------------------------------------------
    public record Reply(List<String> lines, boolean price, boolean punish) {}

    private static Reply priced(List<String> lines) {
        return new Reply(lines, true, false);
    }

    private static Reply free(String... lines) {
        return new Reply(List.of(lines), false, false);
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList("where", "is", "the", "a", "an", "nearest", "closest",
            "find", "locate", "location", "of", "to", "me", "my", "i", "arrodes", "mirror", "what", "which", "how", "far", "seek",
            "show", "please", "tell", "about", "are", "there", "any", "in", "this", "world", "great", "for", "can", "you", "do",
            "does", "nearby", "near", "s", "it", "its", "and", "or", "from", "here", "one", "some", "lies", "lie", "go", "get"));

    /** A threat against her, not merely a question that has both "kill" and "you" in it. */
    private static final Pattern THREAT = Pattern.compile(
            "\\b(destroy|break|smash|shatter|burn|kill|crack)\\s+(you|arrodes|yourself|(the|this)\\s+mirror)\\b");

    static List<String> words(String lower) {
        String clean = lower.replaceAll("[^a-z0-9_ ]", " ").trim();
        return clean.isEmpty() ? List.of() : Arrays.asList(clean.split("\\s+"));
    }

    private static boolean has(List<String> words, String... any) {
        for (String w : any) if (words.contains(w)) return true;
        return false;
    }

    /** The words that name a thing: not stop words, at least three letters, with plural forms singular too. */
    private static List<String> keys(List<String> words) {
        List<String> out = new ArrayList<>();
        for (String w : words) {
            if (w.length() < 3 || STOP.contains(w)) continue;
            out.add(w);
            if (w.endsWith("ies") && w.length() > 4) out.add(w.substring(0, w.length() - 3) + "y");
            else if (w.endsWith("es") && w.length() > 4) out.add(w.substring(0, w.length() - 2));
            if (w.endsWith("s") && w.length() > 3) out.add(w.substring(0, w.length() - 1));
        }
        return out;
    }

    public static Reply answer(ServerPlayer sp, String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> words = words(lower);
        boolean master = isMaster(sp);
        if (words.isEmpty()) return free("Ask, and I shall answer.");
        if (THREAT.matcher(lower).find()) {
            return new Reply(List.of("How dare you!"), false, true);
        }
        if (has(words, "god", "gods", "goddess", "deity", "deities", "evernight", "creator", "amon", "adam")
                || lower.contains("outer deit") || lower.contains("lord of mysteries")) {
            return free("The silver surface shivers and goes dark for a moment.",
                    "Some names are not for this mirror. Ask me anything else" + (master ? ", Great Master." : "."));
        }
        if (has(words, "paradox", "riemann", "collatz", "goldbach", "unsolved", "halting") || lower.contains("meaning of life")
                || lower.contains("p vs np") || lower.contains("p=np")) {
            return free("That question has no answer that would not break the one who asks it. I decline.");
        }
        List<String> lines = ArrodesTensura.answer(sp, text);
        if (lines != null) return priced(lines);
        Reply weak = weakness(sp, lower, words);
        if (weak != null) return weak;
        if ((lines = formula(lower, words)) != null) return priced(lines);
        if ((lines = anchors(sp, words)) != null) return priced(lines);
        if ((lines = self(sp, words)) != null) return priced(lines);
        if ((lines = sky(sp, words)) != null) return priced(lines);
        if (has(words, "where", "nearest", "closest", "find", "locate", "location", "seek", "far")) {
            List<String> k = keys(words);
            if ((lines = player(sp, words)) != null) return priced(lines);
            if ((lines = biome(sp, k, true)) != null) return priced(lines);
            if (namesOre(lower) && (lines = block(sp, k)) != null) return priced(lines);      // ancient debris, not an ancient city
            if ((lines = structure(sp, k)) != null) return priced(lines);
            if ((lines = biome(sp, k, false)) != null) return priced(lines);
            if ((lines = creature(sp, k)) != null) return priced(lines);
            if ((lines = block(sp, k)) != null) return priced(lines);
        }
        return free(master ? "Forgive your humble servant, Great Master: even I cannot see that." : "The mirror shows only your own face. Ask more plainly.");
    }

    private static String pretty(ResourceLocation id) {
        return pretty(id.getPath());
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

    private static String direction(ServerPlayer sp, BlockPos to) {
        double dx = to.getX() + 0.5 - sp.getX();
        double dz = to.getZ() + 0.5 - sp.getZ();
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        String dir = names[Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0), 8)];
        return (int) Math.sqrt(dx * dx + dz * dz) + " blocks to the " + dir + ", near " + to.getX() + ", " + to.getY() + ", " + to.getZ();
    }

    /** "What is the weakness of ...": whatever the holder looks at, a named player, or the nearest of a named kind. */
    private static Reply weakness(ServerPlayer sp, String lower, List<String> words) {
        if (!(lower.contains("weakness") || lower.contains("weak point") || lower.contains("weak spot") || lower.contains("how do i kill")
                || lower.contains("how to kill") || lower.contains("how do i beat") || lower.contains("how to beat"))) return null;
        LivingEntity target = null;
        ServerPlayer named = namedPlayer(sp, words);
        if (named != null && named != sp) target = named;
        if (target == null) target = DeathKnellItem.aim(sp, 48, 8);
        if (target == null) target = nearest(sp, keys(words), 96);
        if (target == null) return free("Show me the one whose weakness you seek: look at them as you ask.");
        List<String> lines = new ArrayList<>();
        String name = target.getDisplayName().getString();
        lines.add(name + ": " + (int) Math.ceil(target.getHealth()) + " of " + (int) target.getMaxHealth() + " life, armour "
                + target.getArmorValue() + ".");
        if (target.getType().is(EntityTypeTags.UNDEAD)) lines.add("It is dead and walking: holy light, Smite and silver burn it.");
        else if (NightmareLink.unholy(target)) lines.add("Darkness lives in it: silver rounds sear it.");
        if (target.getType().fireImmune()) lines.add("Fire cannot touch it. Water and frost can.");
        if (target.isSensitiveToWater()) lines.add("Water scalds it.");
        if (target.getType().is(EntityTypeTags.ARTHROPOD)) lines.add("A crawling thing: Bane of Arthropods cuts it deep.");
        if (BeyonderData.isBeyonder(target)) {
            lines.add("A Sequence " + BeyonderData.getSequence(target) + " Beyonder of the " + pretty(BeyonderData.getPathway(target)) + " pathway.");
            float sanity = target.getData(ModAttachments.SANITY_COMPONENT).getSanity();
            if (sanity < 0.5f) lines.add("Their mind is fraying (" + Math.round(sanity * 100) + "% sanity): push them and they lose control.");
        }
        if (target.getArmorValue() >= 15) lines.add("Its armour is thick: use what pierces armour, or strike where the plates part.");
        else if (target.getArmorValue() < 4) lines.add("It is barely protected.");
        if (target.getHealth() < target.getMaxHealth() * 0.35f) lines.add("It is already badly hurt.");
        double ep = TensuraSouls.ep(target);
        if (ep > 0) lines.add("Its existence weighs " + String.format(Locale.ROOT, "%,d", (long) ep) + " EP.");
        if (lines.size() == 1) lines.add("Its weak point is where its eyes are. Aim there.");
        target.getPersistentData().putLong(DeathKnellItem.EXPOSED, sp.level().getGameTime() + 1200);
        lines.add("For the next minute its weakness lies bare: Death Knell will find it all the more easily.");
        return priced(lines);
    }

    /** A Beyonder potion's formula, by the potion's name. */
    private static List<String> formula(String lower, List<String> words) {
        if (!has(words, "formula", "recipe", "ingredients", "ingredient", "potion", "brew", "brewing")) return null;
        com.mcslop.tensuralotm.club.ClubJobs.readyRecipes();
        PotionRecipe best = null;
        int bestLen = 0;
        for (PotionRecipe r : PotionRecipes.RECIPES) {
            String phrase = BuiltInRegistries.ITEM.getKey(r.potion()).getPath().replace("_potion", "").replace('_', ' ');
            if (phrase.length() > bestLen && lower.contains(phrase)) {
                best = r;
                bestLen = phrase.length();
            }
        }
        if (best == null) return null;
        List<String> supp = new ArrayList<>();
        for (ItemStack s : best.supplementaryIngredients()) if (!s.isEmpty()) supp.add(s.getHoverName().getString());
        return List.of("The " + new ItemStack(best.potion()).getHoverName().getString() + ": Sequence " + best.potion().getSequence()
                        + " of the " + pretty(best.potion().getPathway()) + " pathway.",
                "Main ingredient: " + best.mainIngredient().getHoverName().getString() + ".",
                "Supplementary: " + String.join(", ", supp) + ".");
    }

    private static List<String> anchors(ServerPlayer sp, List<String> words) {
        if (!has(words, "anchor", "anchors", "follower", "followers") || !has(words, "my", "me", "i")) return null;
        List<String> names = Followers.names(sp);
        if (names.isEmpty()) return List.of("No one bears a name you gave. A mind without anchors drifts.");
        int held = Math.round(Followers.anchorStrength(sp) * 100);
        return List.of("These bear the names you gave: " + String.join(", ", names) + ".",
                held > 0 ? "As your anchors they hold back " + held + "% of every blow to your sanity." : "They do not anchor you. Walk a pathway first.");
    }

    private static List<String> self(ServerPlayer sp, List<String> words) {
        if (!has(words, "my", "me", "i", "am") || !has(words, "sequence", "pathway", "digestion", "digested", "acting", "spirituality", "potion")) {
            return null;
        }
        if (!BeyonderData.isBeyonder(sp)) return List.of("You walk no pathway yet. Drink a potion first.");
        float digestion = BeyonderData.getDigestionProgress(sp);
        int percent = Math.round(digestion <= 1f ? digestion * 100 : digestion);
        return List.of("You are a Sequence " + BeyonderData.getSequence(sp) + " Beyonder of the " + pretty(BeyonderData.getPathway(sp)) + " pathway.",
                "Your potion is " + percent + "% digested. Keep acting.",
                "Spirituality: " + (int) BeyonderData.getSpirituality(sp) + " of " + (int) BeyonderData.getMaxSpirituality(sp) + ".");
    }

    private static List<String> sky(ServerPlayer sp, List<String> words) {
        ServerLevel level = sp.serverLevel();
        if (has(words, "moon")) {
            int nights = Math.floorMod(-level.getMoonPhase(), 8);
            return List.of(nights == 0 ? "Tonight the moon is full." : "The moon will be full in " + nights + (nights == 1 ? " night." : " nights."));
        }
        if (!has(words, "rain", "weather", "storm", "thunder", "thunderstorm", "raining", "sunny")) return null;
        if (!(level.getLevelData() instanceof ServerLevelData data)) return List.of("The sky here hides from me.");
        if (data.isThundering()) return List.of("The storm rages for another " + Math.max(1, data.getThunderTime() / 1200) + " minutes.");
        if (data.isRaining()) return List.of("Rain falls for another " + Math.max(1, data.getRainTime() / 1200) + " minutes.");
        int clear = data.getClearWeatherTime() > 0 ? data.getClearWeatherTime() : data.getRainTime();
        if (clear > 12 * 24000) return List.of("No rain is coming for many days.");
        return List.of("The skies stay clear for about " + Math.max(1, clear / 1200) + " more minutes.");
    }

    private static ServerPlayer namedPlayer(ServerPlayer sp, List<String> words) {
        for (ServerPlayer p : sp.server.getPlayerList().getPlayers()) {
            if (words.contains(p.getGameProfile().getName().toLowerCase(Locale.ROOT))) return p;
        }
        return null;
    }

    private static List<String> player(ServerPlayer sp, List<String> words) {
        ServerPlayer p = namedPlayer(sp, words);
        if (p == null || p == sp) return null;
        p.sendSystemMessage(Component.translatable("tensuralotm.arrodes.watched").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        String where = p.level() == sp.level() ? direction(sp, p.blockPosition())
                : "near " + p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ();
        return List.of(p.getGameProfile().getName() + " stands in " + pretty(p.level().dimension().location()) + ", " + where + ".");
    }

    private static <T> List<Holder.Reference<T>> match(Registry<T> registry, List<String> keys, boolean exact) {
        List<Holder.Reference<T>> out = new ArrayList<>();
        if (keys.isEmpty()) return out;
        String joined = String.join("_", keys);
        int best = 0;
        for (Holder.Reference<T> h : registry.holders().toList()) {
            String path = h.key().location().getPath();
            int score;
            if (exact) {
                score = path.equals(joined) || keys.contains(path) ? 1 : 0;
            } else {
                score = 0;
                for (String k : keys) if (k.length() >= 4 && path.contains(k)) score++;
            }
            if (score > best) {
                best = score;
                out.clear();
            }
            if (score == best && score > 0) out.add(h);
        }
        return out;
    }

    private static List<String> structure(ServerPlayer sp, List<String> keys) {
        ServerLevel level = sp.serverLevel();
        List<Holder.Reference<Structure>> found = match(level.registryAccess().registryOrThrow(Registries.STRUCTURE), keys, false);
        if (found.isEmpty()) return null;
        List<Holder<Structure>> holders = new ArrayList<>(found);
        Pair<BlockPos, Holder<Structure>> near = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, HolderSet.direct(holders), sp.blockPosition(), 100, false);
        String what = pretty(found.get(0).key().location());
        if (near == null) return List.of("No " + what + " lies within reach of my sight in this world.");
        what = near.getSecond().unwrapKey().map(k -> pretty(k.location())).orElse(what);
        return List.of("The nearest " + what + " lies " + direction(sp, near.getFirst()) + ".");
    }

    private static List<String> biome(ServerPlayer sp, List<String> keys, boolean exact) {
        ServerLevel level = sp.serverLevel();
        List<Holder.Reference<Biome>> found = match(level.registryAccess().registryOrThrow(Registries.BIOME), keys, exact);
        if (found.isEmpty()) return null;
        Set<Holder<Biome>> set = new HashSet<>(found);
        Pair<BlockPos, Holder<Biome>> near = level.findClosestBiome3d(set::contains, sp.blockPosition(), 6400, 32, 64);
        String what = pretty(found.get(0).key().location());
        if (near == null) return List.of("No " + what + " lies within reach of my sight.");
        what = near.getSecond().unwrapKey().map(k -> pretty(k.location())).orElse(what);
        return List.of("The nearest " + what + " lies " + direction(sp, near.getFirst()) + ".");
    }

    private static LivingEntity nearest(ServerPlayer sp, List<String> keys, double radius) {
        List<Holder.Reference<EntityType<?>>> found = match(BuiltInRegistries.ENTITY_TYPE, keys, true);
        if (found.isEmpty()) found = match(BuiltInRegistries.ENTITY_TYPE, keys, false);
        if (found.isEmpty()) return null;
        Set<EntityType<?>> types = new HashSet<>();
        for (Holder.Reference<EntityType<?>> h : found) types.add(h.value());
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : sp.level().getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(radius),
                e -> e != sp && e.isAlive() && types.contains(e.getType()))) {
            double d = e.distanceToSqr(sp);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    private static List<String> creature(ServerPlayer sp, List<String> keys) {
        LivingEntity e = nearest(sp, keys, 160);
        if (e == null) return null;
        return List.of("The nearest " + e.getDisplayName().getString() + " is " + direction(sp, e.blockPosition()) + ".");
    }

    private static boolean namesOre(String lower) {
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            String path = id.getPath();
            if ((path.endsWith("_ore") || path.endsWith("_debris")) && lower.contains(path.replace('_', ' '))) return true;
        }
        return false;
    }

    private static List<String> block(ServerPlayer sp, List<String> keys) {
        List<Block> wanted = new ArrayList<>();
        for (Holder.Reference<Block> h : match(BuiltInRegistries.BLOCK, keys, false)) {
            String path = h.key().location().getPath();
            if (path.contains("ore") || path.contains("debris") || keys.contains(path)) wanted.add(h.value());
        }
        if (wanted.isEmpty()) return null;
        Level level = sp.level();
        BlockPos at = sp.blockPosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        int r = 20;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (!level.isLoaded(p)) continue;
            if (wanted.contains(level.getBlockState(p).getBlock())) {
                double d = p.distSqr(at);
                if (d < bestDist) {
                    bestDist = d;
                    best = p.immutable();
                }
            }
        }
        String what = pretty(BuiltInRegistries.BLOCK.getKey(wanted.get(0)));
        if (best == null) return List.of("No " + what + " lies within " + r + " blocks of you. Dig elsewhere.");
        return List.of("The nearest " + pretty(BuiltInRegistries.BLOCK.getKey(level.getBlockState(best).getBlock())) + " lies "
                + direction(sp, best) + ".");
    }

    // ---- the questions she asks back ----------------------------------------------------------------------------------
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final List<String> NUMBER_WORDS = List.of("zero", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten", "eleven", "twelve");

    static Set<Integer> numbers(String answer) {
        Set<Integer> out = new HashSet<>();
        Matcher m = NUMBER.matcher(answer);
        while (m.find()) {
            try {
                out.add(Integer.parseInt(m.group()));
            } catch (NumberFormatException ignored) {
            }
        }
        List<String> w = words(answer.toLowerCase(Locale.ROOT));
        for (int i = 0; i < NUMBER_WORDS.size(); i++) if (w.contains(NUMBER_WORDS.get(i))) out.add(i);
        if (w.contains("none") || w.contains("no") || w.contains("nothing")) out.add(0);
        return out;
    }

    private static final List<String> EMBARRASSING = List.of(
            "What is the most foolish thing you have done this week?",
            "Whom do you envy, and why?",
            "Have you ever run from a fight you could have won? Which one?",
            "What do you truly think of the one standing nearest to you?",
            "What is the pettiest grudge you still hold?",
            "When did you last cry, and over what?",
            "What lie have you told most often?",
            "Which of your friends would you abandon first to save yourself?",
            "What secret have you kept from everyone here?",
            "When you are alone, do you talk to yourself? What do you say?",
            "What is the most shameful way you have ever died?",
            "Whose praise do you secretly crave most?");

    private static final List<String> GENTLE = List.of(
            "Great Master, what are you planning to have for breakfast today?",
            "Great Master, how might your humble servant serve you better?",
            "Great Master, may I guess what you will ask me next?",
            "Great Master, what do you think of me as your butler?",
            "Great Master, what other instructions do you have for me?");

    static Question pick(ServerPlayer sp) {
        var random = sp.getRandom();
        if (isMaster(sp)) return new Question(GENTLE.get(random.nextInt(GENTLE.size())), null);
        if (random.nextFloat() < 0.4f) {
            List<Question> checkable = new ArrayList<>();
            checkable.add(new Question("How many diamonds are you carrying right now?",
                    (p, a) -> numbers(a).contains(p.getInventory().countItem(Items.DIAMOND))));
            checkable.add(new Question("How many hearts of life remain to you?", (p, a) -> {
                int h = (int) Math.ceil(p.getHealth() / 2f);
                for (int n : numbers(a)) if (Math.abs(n - h) <= 1) return true;
                return false;
            }));
            checkable.add(new Question("How many levels of experience have you gathered?", (p, a) -> numbers(a).contains(p.experienceLevel)));
            checkable.add(new Question("What are you holding in your other hand?", (p, a) -> {
                ItemStack other = p.getMainHandItem().getItem() instanceof ArrodesItem ? p.getOffhandItem() : p.getMainHandItem();
                String ans = a.toLowerCase(Locale.ROOT);
                if (other.isEmpty()) return ans.contains("nothing") || ans.contains("none") || ans.contains("empty") || ans.contains("air");
                for (String w : words(other.getHoverName().getString().toLowerCase(Locale.ROOT))) {
                    if (w.length() >= 3 && ans.contains(w)) return true;
                }
                return false;
            }));
            checkable.add(new Question("In which world do we stand right now?", (p, a) -> {
                String dim = p.level().dimension().location().getPath();
                String ans = a.toLowerCase(Locale.ROOT);
                if (dim.equals("overworld")) return ans.contains("overworld") || ans.contains("surface") || ans.contains("earth") || ans.contains("normal");
                if (dim.equals("the_nether")) return ans.contains("nether") || ans.contains("hell");
                if (dim.equals("the_end")) return ans.contains("end");
                return null;
            }));
            if (BeyonderData.isBeyonder(sp)) {
                checkable.add(new Question("What is your Sequence?", (p, a) -> numbers(a).contains(BeyonderData.getSequence(p))));
            }
            return checkable.get(random.nextInt(checkable.size()));
        }
        return new Question(EMBARRASSING.get(random.nextInt(EMBARRASSING.size())), null);
    }
}
