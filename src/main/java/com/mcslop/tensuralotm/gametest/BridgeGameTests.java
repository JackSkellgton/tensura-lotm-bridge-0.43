package com.mcslop.tensuralotm.gametest;

import com.mcslop.tensuralotm.link.FoolFates;
import com.mcslop.tensuralotm.link.LordWishes;
import com.mcslop.tensuralotm.link.LordDoors;
import com.mcslop.tensuralotm.link.SignaturePowers;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.SealedBeingItem;
import com.mcslop.tensuralotm.artifact.AntigonusPuppetItem;
import com.mcslop.tensuralotm.artifact.SpiritMirrorItem;
import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.PlayerLink;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ability.AbilitySlot;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import com.mcslop.tensuralotm.link.ResourceLink;
import com.mcslop.tensuralotm.skill.BridgeSkills;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.beyonders.abilities.error.handler.TheftHandler;
import de.jakob.lotm.beyonders.abilities.error.parasitism.ParasiteApi;
import de.jakob.lotm.beyonders.abilities.error.parasitism.ParasiteState;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Run with: gradlew runGameTestServer */
@GameTestHolder(TensuraLotm.MODID)
@PrefixGameTestTemplate(false)
public class BridgeGameTests {
    /** One test. Instead of Minecraft's own annotation, so that each waits for its surroundings (all). */
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @interface Case {
        String template();

        int timeoutTicks();

        String batch() default "defaultBatch";
    }

    /**
     * Minecraft only waits for the chunks under a test's template, and ours is a single block. Whatever a test sets down some
     * blocks away may lie in a chunk that is not there yet: nothing finds it, and shots pass through it (the Death Knell that
     * did no damage). So no test starts before every chunk around it runs.
     */
    @net.minecraft.gametest.framework.GameTestGenerator
    public static java.util.Collection<net.minecraft.gametest.framework.TestFunction> all() {
        List<net.minecraft.gametest.framework.TestFunction> out = new java.util.ArrayList<>();
        for (var method : BridgeGameTests.class.getDeclaredMethods()) {
            Case c = method.getAnnotation(Case.class);
            if (c == null) continue;
            out.add(new net.minecraft.gametest.framework.TestFunction(c.batch(), method.getName().toLowerCase(java.util.Locale.ROOT),
                    TensuraLotm.MODID + ":" + c.template(), c.timeoutTicks(), 0L, true, h -> {
                if (!surrounded(h)) return;
                try {
                    method.invoke(null, h);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    if (!(e.getCause() instanceof net.minecraft.gametest.framework.GameTestAssertException)) TensuraLotm.LOGGER.error("[test] {} broke", method.getName(), e.getCause());
                    if (e.getCause() instanceof RuntimeException r) throw r;
                    throw new IllegalStateException(e.getCause());
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }));
        }
        out.sort(java.util.Comparator.comparing(net.minecraft.gametest.framework.TestFunction::testName));
        return out;
    }

    /** True once every chunk around the test runs. Until then the test's start is put off by a tick. */
    private static boolean surrounded(GameTestHelper h) {
        var level = h.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        boolean ready = true;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            level.setChunkForced(at.x + x, at.z + z, true);
            var chunk = new net.minecraft.world.level.ChunkPos(at.x + x, at.z + z);
            ready &= level.areEntitiesLoaded(chunk.toLong()) && level.isPositionEntityTicking(chunk.getWorldPosition());
        }
        if (ready) return true;
        try {
            var type = net.minecraft.gametest.framework.GameTestInfo.class;
            var start = type.getDeclaredField("startTick");
            var started = type.getDeclaredField("started");
            start.setAccessible(true);
            started.setAccessible(true);
            start.setLong(info(h), level.getGameTime() + 1);
            started.setBoolean(info(h), false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("GameTestInfo has changed", e);
        }
        return false;
    }

    private static net.minecraft.gametest.framework.GameTestInfo info(GameTestHelper h) {
        try {
            var field = GameTestHelper.class.getDeclaredField("testInfo");
            field.setAccessible(true);
            return (net.minecraft.gametest.framework.GameTestInfo) field.get(h);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("GameTestHelper has no testInfo", e);
        }
    }


    /**
     * Like GameTestHelper.makeMockServerPlayerInLevel, but survival mode, and its fake connection accepts every
     * payload, so LOTMCraft's/Tensura's client syncs don't throw for a player with no real client.
     */
    private static ServerPlayer mockSurvivalPlayer(GameTestHelper h) {
        return mockSurvivalPlayer(h, "bridge-test");
    }

    /** LOTMCraft gives a returning player their pathway back by name, so a player with no pathway needs a name of their own. */
    private static ServerPlayer mockSurvivalPlayer(GameTestHelper h, String name) {
        // Each Sequence gained without acting lowers the sanity cap by 15%: whoever is rushed to Sequence 3 here would die of it at once
        h.getLevel().getGameRules().getRule(de.jakob.lotm.gamerule.ModGameRules.APPLY_NOT_ACTING_PENALTY).set(false, h.getLevel().getServer());
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name.substring(0, Math.min(16, name.length()))), false);
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        connection.channel().attr(ChannelAttributes.ADHOC_CHANNELS).set(new HashSet<>() {
            @Override
            public boolean contains(Object o) {
                return true;
            }
        });
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        TensuraLotm.LOGGER.info("[test] mock player infiniteMaterials={}", player.hasInfiniteMaterials());
        logOutAfter(h, player);
        return player;
    }

    /**
     * Nobody stays online once their test is over. Left behind they go on living in the tests that follow: their sanity runs
     * out, LOTMCraft kills them, and what is left of them gets up in the middle of somebody else's test.
     */
    private static void logOutAfter(GameTestHelper h, ServerPlayer player) {
        net.minecraft.gametest.framework.GameTestInfo info = info(h);
        var server = player.server;
        Runnable leave = () -> server.tell(new net.minecraft.server.TickTask(server.getTickCount(), () -> {
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) server.getPlayerList().remove(server.getPlayerList().getPlayer(player.getUUID()));
        }));
        info.addListener(new net.minecraft.gametest.framework.GameTestListener() {
            @Override
            public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo test) {}

            @Override
            public void testPassed(net.minecraft.gametest.framework.GameTestInfo test, net.minecraft.gametest.framework.GameTestRunner runner) {
                leave.run();
            }

            @Override
            public void testFailed(net.minecraft.gametest.framework.GameTestInfo test, net.minecraft.gametest.framework.GameTestRunner runner) {
                leave.run();
            }

            @Override
            public void testAddedForRerun(net.minecraft.gametest.framework.GameTestInfo old, net.minecraft.gametest.framework.GameTestInfo fresh, net.minecraft.gametest.framework.GameTestRunner runner) {}
        });
    }

    private static ServerPlayer foolSeq7(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        // Advance 9 -> 8 -> 7 like a real player (LOTM grants abilities per Sequence in the pathway history).
        // skipCheck: LOTM caps how many players may hold one Sequence; all tests share a world.
        for (int seq = 9; seq >= 7; seq--) {
            BeyonderData.setBeyonder(p, "fool", seq, true, false, true, false, true, true);
        }
        BeyonderData.setSpirituality(p, 100_000f);
        PlayerLink.syncNow(p);
        TensuraLotm.LOGGER.info("[test] player pathway={} seq={} trueSeq={} beyonder={}", BeyonderData.getPathway(p),
                BeyonderData.getSequence(p), BeyonderData.getSequence(p, true, true), BeyonderData.isBeyonder(p));
        return p;
    }

    private static List<ManasSkillInstance> lotmSkills(ServerPlayer p) {
        return SkillAPI.getSkillsFrom(p).getLearnedSkills().stream()
                .filter(i -> i.getSkill() instanceof LotmAbilitySkill).toList();
    }

    /** Puts the player in the test room, looking straight at the target's middle. */
    private static void face(GameTestHelper h, ServerPlayer p, LivingEntity target) {
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 1.5));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, java.util.Set.of(), 0, 0);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
    }

    @Case(template = "empty", timeoutTicks = 900)
    public static void deathKnellTolls(GameTestHelper h) {
        var item = com.mcslop.tensuralotm.artifact.ArtifactItems.DEATH_KNELL.get();
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        ServerPlayer p = beyonder(h, "fool", 8);
        BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
        if (net.neoforged.fml.ModList.get().isLoaded("irons_artifice")) {
            DeathKnellGunTest.run(h, p, mockSurvivalPlayer(h, "plain-test"));
            return;
        }
        var gun = new net.minecraft.world.item.ItemStack(item);
        p.setItemInHand(main, gun);

        // Loads iron nuggets
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, 4));
        item.use(h.getLevel(), p, main);
        h.assertTrue(com.mcslop.tensuralotm.artifact.DeathKnellItem.rounds(gun) == 4
                && p.getInventory().countItem(net.minecraft.world.item.Items.IRON_NUGGET) == 0, "Four nuggets should load four rounds");

        var golem = h.spawn(EntityType.IRON_GOLEM, 2, 2, 5);
        golem.setNoAi(true);
        face(h, p, golem);
        float full = golem.getHealth();
        float spirit = BeyonderData.getSpirituality(p);

        com.mcslop.tensuralotm.artifact.DeathKnellItem.setMode(gun, com.mcslop.tensuralotm.artifact.KnellMode.WEAKNESS);
        // Weakness: spends a round and spirituality, hurts, and takes its price
        item.use(h.getLevel(), p, main);
        float weakness = full - golem.getHealth();
        h.assertTrue(weakness > 8 && com.mcslop.tensuralotm.artifact.DeathKnellItem.rounds(gun) == 3 && BeyonderData.getSpirituality(p) < spirit,
                "Weakness shot: damage " + weakness + ", spirituality " + spirit + " -> " + BeyonderData.getSpirituality(p));
        h.assertTrue(com.mcslop.tensuralotm.artifact.DeathKnellItem.phobia(p) != null, "Its power should leave a phobia");

        // Slaughter
        golem.setHealth(full);
        com.mcslop.tensuralotm.artifact.DeathKnellItem.setMode(gun, com.mcslop.tensuralotm.artifact.KnellMode.SLAUGHTER);
        item.use(h.getLevel(), p, main);
        float slaughter = full - golem.getHealth();
        h.assertTrue(slaughter > weakness, "Slaughter should do more than one weakness shot up close: " + slaughter + " vs " + weakness);

        // Lethal: the third shot within five seconds tolls for a strong creature
        golem.setHealth(full);
        com.mcslop.tensuralotm.artifact.DeathKnellItem.load(gun, 6, 0);
        float[] hit = new float[3];
        for (int i = 0; i < 3; i++) {
            float before = golem.getHealth();
            com.mcslop.tensuralotm.artifact.DeathKnellItem.setMode(gun, com.mcslop.tensuralotm.artifact.KnellMode.LETHAL);
            BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
            item.use(h.getLevel(), p, main);
            hit[i] = before - golem.getHealth();
        }
        h.assertTrue(hit[0] > weakness && hit[2] > hit[0] * 1.5f, "Lethal marks: " + hit[0] + ", " + hit[1] + ", " + hit[2]);
        golem.discard();

        // ...and a weak one dies outright
        var cow = h.spawn(EntityType.COW, 2, 2, 5);
        cow.setNoAi(true);
        face(h, p, cow);
        com.mcslop.tensuralotm.artifact.DeathKnellItem.setMode(gun, com.mcslop.tensuralotm.artifact.KnellMode.LETHAL);
        item.use(h.getLevel(), p, main);
        h.assertTrue(cow.isDeadOrDying(), "A lethal shot should kill a cow, has " + cow.getHealth());
        cow.discard();

        // Someone with no spirituality only has a revolver
        ServerPlayer plain = mockSurvivalPlayer(h, "plain-test");
        var second = h.spawn(EntityType.IRON_GOLEM, 2, 2, 5);
        second.setNoAi(true);
        face(h, plain, second);
        var plainGun = new net.minecraft.world.item.ItemStack(item);
        com.mcslop.tensuralotm.artifact.DeathKnellItem.load(plainGun, 6, 0);
        plain.setItemInHand(main, plainGun);
        float before = second.getHealth();
        item.use(h.getLevel(), plain, main);
        float shot = before - second.getHealth();
        h.assertTrue(shot > 0 && shot < weakness && com.mcslop.tensuralotm.artifact.DeathKnellItem.phobia(plain) == null,
                "A plain shot: " + shot + " (weakness " + weakness + "), beyonder " + BeyonderData.isBeyonder(plain) + " " + BeyonderData.getPathway(plain)
                        + " " + BeyonderData.getSequence(plain) + ", phobia " + com.mcslop.tensuralotm.artifact.DeathKnellItem.phobia(plain));
        TensuraLotm.LOGGER.info("[test] Death Knell: shot {}, weakness {}, slaughter {}, lethal {}/{}/{}", shot, weakness, slaughter, hit[0], hit[1], hit[2]);
        h.succeed();
    }

    /** Types in chat, as a player would. Returns whether the mirror took the words. */
    private static boolean chat(ServerPlayer p, String text) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ServerChatEvent(
                p, text, net.minecraft.network.chat.Component.literal(text))).isCanceled();
    }

    private static int bolts(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class, p.getBoundingBox().inflate(3)).size();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void arrodesAnswersAndAsks(GameTestHelper h) {
        var item = com.mcslop.tensuralotm.artifact.ArtifactItems.ARRODES.get();
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        ServerPlayer p = beyonder(h, "door", 8);
        // High above the other tests, so no one else is near enough to witness
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 120, 2.5));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, java.util.Set.of(), 0, 0);
        p.setItemInHand(main, new net.minecraft.world.item.ItemStack(item));

        // No witness, no answer: what is typed is ordinary chat
        item.use(h.getLevel(), p, main);
        check(h, !chat(p, "hello"), "Without a witness the mirror should stay dark");
        var villager = EntityType.VILLAGER.create(h.getLevel());
        villager.setNoAi(true);
        villager.setNoGravity(true);
        villager.setInvulnerable(true);
        villager.moveTo(at.x + 6, at.y, at.z);
        h.getLevel().addFreshEntity(villager);

        // She answers, asks back, and strikes the one who refuses
        item.use(h.getLevel(), p, main);
        check(h, chat(p, "what is my sequence?"), "The mirror should take the question");
        check(h, bolts(p) == 0, "A fair question brings no lightning");
        check(h, chat(p, "i refuse"), "The mirror should take the answer");
        check(h, bolts(p) == 1, "Refusing her question should bring lightning, found " + bolts(p));
        check(h, !chat(p, "hello again"), "Her punishment ends the session");

        // What she knows
        java.util.function.Function<String, com.mcslop.tensuralotm.artifact.ArrodesItem.Reply> ask =
                q -> com.mcslop.tensuralotm.artifact.ArrodesItem.answer(p, q);
        var self = ask.apply("what is my sequence?");
        check(h, self.price() && self.lines().get(0).contains("Sequence 8") && self.lines().get(0).contains("Door"), "Self: " + self);
        check(h, ask.apply("I will destroy you").punish(), "Threats are punished");
        check(h, !ask.apply("can you tell me how to kill a creeper?").punish(), "Asking how to kill a creeper is no threat");
        check(h, !ask.apply("who is the evernight goddess?").price(), "She will not speak of gods");
        check(h, ask.apply("when is the moon full?").price(), "She knows the moon");
        TensuraLotm.LOGGER.info("[test] Arrodes: {} | {} | {}", self, ask.apply("where is the nearest plains?"), ask.apply("when will it rain?"));
        var formula = ask.apply("what is the formula of the seer potion?");
        check(h, formula.price() && formula.lines().size() == 3, "Seer formula: " + formula);
        TensuraLotm.LOGGER.info("[test] Arrodes formula: {}", formula);

        // The weakness of what you look at, laid bare for Death Knell
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, villager.getBoundingBox().getCenter());
        var weak = ask.apply("what is its weakness?");
        check(h, weak.price() && com.mcslop.tensuralotm.artifact.DeathKnellItem.exposed(villager), "Weakness: " + weak);
        villager.discard();

        // Klein's pathway is her master: no witness needed, no lightning
        ServerPlayer klein = beyonder(h, "fool", 8);
        klein.teleportTo(h.getLevel(), at.x, at.y + 60, at.z, java.util.Set.of(), 0, 0);
        klein.setItemInHand(main, new net.minecraft.world.item.ItemStack(item));
        item.use(h.getLevel(), klein, main);
        check(h, chat(klein, "what is my sequence?") && chat(klein, "i refuse"), "She should serve her master alone");
        check(h, bolts(klein) == 0, "She never strikes her master");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void artifactsCanBeFound(GameTestHelper h) {
        var server = h.getLevel().getServer();
        java.util.Map<String, net.minecraft.world.item.Item> where = java.util.Map.of(
                "chests/ancient_city", com.mcslop.tensuralotm.artifact.ArtifactItems.ARRODES.get(),
                "chests/desert_pyramid", com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_BROOCH.get(),
                "chests/jungle_temple", com.mcslop.tensuralotm.artifact.ArtifactItems.POISON_BOTTLE.get(),
                "chests/igloo_chest", com.mcslop.tensuralotm.artifact.ArtifactItems.ANTIGONUS_PUPPET.get(),
                "chests/stronghold_crossing", com.mcslop.tensuralotm.artifact.ArtifactItems.SPIRIT_MIRROR.get(),
                "chests/bastion_treasure", com.mcslop.tensuralotm.artifact.ArtifactItems.DEATH_KNELL.get());
        where.forEach((id, item) -> {
            var table = server.reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE, ResourceLocation.withDefaultNamespace(id)));
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, h.absoluteVec(net.minecraft.world.phys.Vec3.ZERO))
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            int found = 0;
            for (int i = 0; i < 500; i++) for (var s : table.getRandomItems(params)) if (s.is(item)) found++;
            TensuraLotm.LOGGER.info("[test] {} held {} in 500 chests of {}", id, found, item);
            h.assertTrue(found > 0 && found < 100, id + " held " + found + " in 500 chests");
        });
        boolean irons = net.neoforged.fml.ModList.get().isLoaded("irons_artifice");
        h.assertTrue(server.getRecipeManager().byKey(TensuraLotm.id("klein_revolver")).isPresent() == irons, "The revolver recipe should load with Iron's Arms");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void beyonderLearnsAbilitiesAsTensuraSkills(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        List<ManasSkillInstance> skills = lotmSkills(p);
        h.assertTrue(!skills.isEmpty(), "Fool Seq 7 learned no LOTM skills");
        TensuraLotm.LOGGER.info("[test] Fool Seq 7 has {} LOTM skills: {}", skills.size(),
                skills.stream().map(i -> i.getSkillId().getPath()).toList());
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void abilitiesFillTheThreeTensuraSlots(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        List<AbilitySlot> slots = TensuraStorages.getAbilityFrom(p).getAbilitySlots();
        h.assertTrue(slots.size() >= 3, "Tensura has fewer than 3 slots: " + slots.size());
        for (int i = 0; i < 3; i++) {
            AbilitySlot s = slots.get(i);
            h.assertTrue(s != null && !s.isEmpty() && s.getSkill() instanceof LotmAbilitySkill,
                    "Slot " + (i + 1) + " not filled with a LOTM skill");
            TensuraLotm.LOGGER.info("[test] Slot {} = {}", i + 1, s.getSkill().getRegistryName());
        }
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void sequenceGrantsMagiculeAndAuraBonus(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        AttributeModifier mod = p.getAttribute(TensuraAttributes.MAX_MAGICULE).getModifier(TensuraLotm.id("sequence_magicule_bonus"));
        double expected = 8_000 * 0.6 * BridgeConfig.SEQUENCE_EP_MULTIPLIER.get(); // Seq 7 on the power ladder: 8k EP, 60% magicules
        h.assertTrue(mod != null && mod.amount() == expected, "Magicule bonus wrong: " + (mod == null ? "none" : mod.amount()));
        h.assertTrue(p.getAttribute(TensuraAttributes.MAX_AURA).getModifier(TensuraLotm.id("sequence_aura_bonus")) != null,
                "No aura bonus");
        double shp = p.getAttributeValue(TensuraAttributes.MAX_SPIRITUAL_HEALTH);
        h.assertTrue(shp >= 60 + 200, "A Sequence 7 should have extra spiritual health, has " + shp);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void sequenceRewardsGrantTensuraSkills(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        var skills = SkillAPI.getSkillsFrom(p);
        h.assertTrue(skills.getSkill(ResourceLocation.parse("tensura:magic_sense")).isPresent(),
                "Seq 8 reward magic_sense not granted");
        h.assertTrue(skills.getSkill(ResourceLocation.parse("tensura:pain_resistance")).isPresent(),
                "Seq 7 reward pain_resistance not granted");
        h.assertFalse(skills.getSkill(ResourceLocation.parse("tensura:thought_acceleration")).isPresent(),
                "Seq 6 reward granted too early");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void pressingTheTensuraSkillCastsTheLotmAbility(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        for (ManasSkillInstance inst : lotmSkills(p)) {
            LotmAbilitySkill skill = (LotmAbilitySkill) inst.getSkill();
            Ability a = skill.ability();
            if (a == null || a.isHoldable || a instanceof SelectableAbility) continue;
            float before = BeyonderData.getSpirituality(p);
            skill.onPressed(inst, p, 0, 0);
            boolean onCd = p.getData(ModAttachments.COOLDOWN_COMPONENT).isOnCooldown(a.getId());
            float after = BeyonderData.getSpirituality(p);
            TensuraLotm.LOGGER.info("[test] Cast {}: cooldown={}, spirituality {} -> {}, tensura cd={}",
                    a.getId(), onCd, before, after, inst.getCoolDown(0));
            if (onCd || after < before) {
                h.succeed();
                return;
            }
        }
        h.fail("No LOTM ability fired when its Tensura skill was pressed");
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void magiculesCoverMissingSpirituality(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        var existence = TensuraStorages.getExistenceFrom(p);
        for (ManasSkillInstance inst : lotmSkills(p)) {
            LotmAbilitySkill skill = (LotmAbilitySkill) inst.getSkill();
            Ability a = skill.ability();
            if (a == null || a.isHoldable || a instanceof SelectableAbility) continue;
            float cost = a.getInflatedSpiritualityCost(p, p.serverLevel(), 7);
            if (cost <= 0) continue;
            boolean merged = BridgeConfig.MERGE_POOLS.get();
            BridgeConfig.MERGE_POOLS.set(false); // the fallback only applies with separate pools
            try {
                BeyonderData.setSpirituality(p, 0f);
                existence.setMagicule(1_000_000);
                skill.onPressed(inst, p, 0, 0);
                double spent = 1_000_000 - existence.getMagicule();
                TensuraLotm.LOGGER.info("[test] {} cost {} spirituality; magicules spent {}", a.getId(), cost, spent);
                h.assertTrue(spent > 0, "No magicules were spent to cover spirituality");
            } finally {
                BridgeConfig.MERGE_POOLS.set(merged);
            }
            h.succeed();
            return;
        }
        h.fail("No costed ability to test with");
    }

    // ---- Skill tiers -----------------------------------------------------------------------------

    @Case(template = "empty", timeoutTicks = 100)
    public static void skillTiersAreUniqueAndUltimateBySequence(GameTestHelper h) {
        int unique = 0, ultimate = 0;
        for (LotmAbilitySkill s : BridgeSkills.all().values()) {
            Ability a = s.ability();
            if (a == null) continue;
            int weakest = a.lowestSequenceUsable();
            Skill.SkillType expected = weakest >= 0 && weakest <= 2 ? Skill.SkillType.ULTIMATE : Skill.SkillType.UNIQUE;
            h.assertTrue(s.getType() == expected, a.getId() + " (weakest Seq " + weakest + ") is " + s.getType());
            if (expected == Skill.SkillType.ULTIMATE) ultimate++;
            else unique++;
        }
        TensuraLotm.LOGGER.info("[test] tiers: {} Unique, {} Ultimate", unique, ultimate);
        h.assertTrue(unique > 0 && ultimate > 0, "Expected both Unique and Ultimate LOTM skills");
        h.succeed();
    }

    // ---- One shared pool -------------------------------------------------------------------------

    @Case(template = "empty", timeoutTicks = 100)
    public static void spiritualityAndMagiculesAreOnePool(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        var ex = TensuraStorages.getExistenceFrom(p);
        double maxM = EnergyHelper.getMaxMagicule(p);
        float maxS = BeyonderData.getMaxSpirituality(p);
        h.assertTrue(maxM > 0 && maxS > 0, "No pools: maxM=" + maxM + " maxS=" + maxS);
        BeyonderData.setSpirituality(p, maxS);
        ex.setMagicule(maxM);
        ResourceLink.forget(p.getUUID());
        ResourceLink.syncPool(p);

        BeyonderData.setSpirituality(p, maxS * 0.5f); // LOTM spends half
        ResourceLink.syncPool(p);
        double magiculeFraction = ex.getMagicule() / maxM;
        h.assertTrue(Math.abs(magiculeFraction - 0.5) < 0.01, "Magicules did not follow spirituality: " + magiculeFraction);

        ex.setMagicule(ex.getMagicule() - 0.25 * maxM); // Tensura spends a quarter
        ResourceLink.syncPool(p);
        double spiritFraction = BeyonderData.getSpirituality(p) / maxS;
        h.assertTrue(Math.abs(spiritFraction - 0.25) < 0.01, "Spirituality did not follow magicules: " + spiritFraction);
        TensuraLotm.LOGGER.info("[test] pool: maxS={} maxM={} -> spirit {} magicule {}", maxS, maxM, spiritFraction, ex.getMagicule() / maxM);
        h.succeed();
    }

    // ---- LOTM abilities on Tensura beings --------------------------------------------------------

    private static Zombie mobWithSkill(GameTestHelper h, String skillId) {
        Zombie z = h.spawn(EntityType.ZOMBIE, 1, 2, 1);
        z.setNoAi(true);
        ManasSkill skill = SkillAPI.getSkillRegistry().get(ResourceLocation.parse(skillId));
        h.assertTrue(skill != null, "No such Tensura skill " + skillId);
        ManasSkillInstance inst = skill.createDefaultInstance();
        inst.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        h.assertTrue(SkillHelper.learnSkill(z, inst, -1, null), "Mob could not learn " + skillId);
        return z;
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void abilityTheftStealsTensuraSkillsFromMobs(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        Zombie z = mobWithSkill(h, "tensura:sense_heat_source");
        Ability theft = LOTMCraft.abilityHandler.getById("ability_theft_ability");
        h.assertTrue(theft != null, "No ability_theft_ability in LOTM");
        boolean ok = TheftHandler.performAbilityTheft(p.level(), p, z, new Random(1), true, theft, false);
        boolean thiefHas = SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.parse("tensura:sense_heat_source")).isPresent();
        boolean mobHas = SkillAPI.getSkillsFrom(z).getSkill(ResourceLocation.parse("tensura:sense_heat_source")).isPresent();
        TensuraLotm.LOGGER.info("[test] theft ok={} thiefHas={} mobStillHas={}", ok, thiefHas, mobHas);
        h.assertTrue(ok && thiefHas && !mobHas, "Theft did not move the skill: ok=" + ok + " thief=" + thiefHas + " mob=" + mobHas);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void lotmSealingSealsTensuraSkills(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        Zombie z = mobWithSkill(h, "tensura:magic_sense");
        AbilityUtil.sealAllTargetAbilities(p, z, "sealed", 200);
        boolean sealed = z.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL));
        h.assertTrue(sealed, "LOTM seal did not apply Tensura Anti-Skill");
        h.succeed();
    }

    // ---- Parasitism ------------------------------------------------------------------------------

    @Case(template = "empty", timeoutTicks = 100)
    public static void skillsStillWorkWhileParasitizing(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        ManasSkillInstance inst = lotmSkills(p).get(0);
        LotmAbilitySkill skill = (LotmAbilitySkill) inst.getSkill();
        ParasiteState state = ParasiteApi.state(p);
        try {
            p.setGameMode(GameType.SPECTATOR);
            h.assertFalse(skill.canActivateSkill(inst, p, 0), "Plain spectator could cast (Tensura rule broken)");
            state.spectating = UUID.randomUUID(); // LOTM's "watching through a host" state
            h.assertTrue(skill.canActivateSkill(inst, p, 0), "LOTM skill blocked while parasitizing");
        } finally {
            state.spectating = null;
            p.setGameMode(GameType.SURVIVAL);
        }
        h.succeed();
    }

    // ---- Piercing Tensura defences ---------------------------------------------------------------

    private static ServerPlayer foolSeq(GameTestHelper h, int target) {
        ServerPlayer p = mockSurvivalPlayer(h);
        for (int seq = 9; seq >= target; seq--) {
            BeyonderData.setBeyonder(p, "fool", seq, true, false, true, false, true, true);
        }
        BeyonderData.setSpirituality(p, 100_000f);
        PlayerLink.syncNow(p);
        return p;
    }

    private static Zombie armouredZombie(GameTestHelper h) {
        Zombie z = h.spawn(EntityType.ZOMBIE, 1, 2, 1);
        z.setNoAi(true);
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500);
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(30);
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS).setBaseValue(20);
        z.setHealth(500);
        z.invulnerableTime = 0;
        return z;
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void angelBeyondersPierceArmour(GameTestHelper h) {
        ServerPlayer angel = foolSeq(h, 1);
        Zombie z = armouredZombie(h);
        float pierce = com.mcslop.tensuralotm.link.PierceLink.pierce(
                de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, angel), z);
        z.hurt(de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, angel), 40f);
        float dealt = 500f - z.getHealth();
        Zombie control = armouredZombie(h);
        BridgeConfig.PIERCE_TENSURA_DEFENSES.set(false);
        try {
            control.hurt(de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, angel), 40f);
        } finally {
            BridgeConfig.PIERCE_TENSURA_DEFENSES.set(true);
        }
        TensuraLotm.LOGGER.info("[test] seq1 pierce={} dealt={} of 40 through armour 30; without piercing {}", pierce, dealt, 500f - control.getHealth());
        h.assertTrue(pierce >= 0.8f, "Sequence 1 pierce too low: " + pierce);
        h.assertTrue(dealt >= 40f * pierce - 0.01f, "Armour still soaked a Sequence 1 hit: dealt " + dealt);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void lowSequencesDoNotPierce(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        Zombie z = armouredZombie(h);
        float pierce = com.mcslop.tensuralotm.link.PierceLink.pierce(
                de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, p), z);
        h.assertTrue(pierce == 0f, "Sequence 7 should not pierce, got " + pierce);
        h.succeed();
    }

    private static float hitHinata(GameTestHelper h, ServerPlayer attacker) {
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:hinata_sakaguchi"));
        net.minecraft.world.entity.Mob hinata = (net.minecraft.world.entity.Mob) h.spawn(type, 1, 2, 1);
        hinata.setNoAi(true);
        hinata.invulnerableTime = 0;
        float before = hinata.getHealth();
        // without the damage ladder: that would send her straight to her last phase, where she stands healed
        com.mcslop.tensuralotm.link.DamageLadder.plain(() -> hinata.hurt(de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, attacker), 40f));
        float dealt = before - hinata.getHealth();
        TensuraLotm.LOGGER.info("[test] Hinata vs seq {}: pierce={} equivalentSeq={} dealt={}", BeyonderData.getSequence(attacker),
                com.mcslop.tensuralotm.link.PierceLink.pierce(
                        de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.SPACE_DESTRUCTION, attacker), hinata),
                com.mcslop.tensuralotm.link.TensuraTargets.equivalentSequence(hinata), dealt);
        hinata.discard();
        return dealt;
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void trueGodsHitHinataThroughHerFaultField(GameTestHelper h) {
        float weak = hitHinata(h, foolSeq7(h));
        float god = hitHinata(h, foolSeq(h, 0));
        h.assertTrue(god > 0f, "Sequence 0 still did no damage to Hinata (weak attacker did " + weak + ")");
        h.succeed();
    }

    // ---- Marionettes -------------------------------------------------------------------------------

    @Case(template = "empty", timeoutTicks = 100)
    public static void controllingABodyLendsItsTensuraSkills(GameTestHelper h) {
        ServerPlayer p = foolSeq7(h);
        Zombie z = mobWithSkill(h, "tensura:sense_heat_source");
        ResourceLocation id = ResourceLocation.parse("tensura:sense_heat_source");
        AbilitySlot before = TensuraStorages.getAbilityFrom(p).getAbilitySlot(0);
        ManasSkill beforeSkill = before == null ? null : before.getSkill();

        com.mcslop.tensuralotm.link.MarionetteLink.lend(p, z);
        boolean has = SkillAPI.getSkillsFrom(p).getSkill(id).isPresent();
        AbilitySlot lentSlot = TensuraStorages.getAbilityFrom(p).getAbilitySlot(0);
        boolean slotted = lentSlot != null && lentSlot.getSkill() == SkillAPI.getSkillRegistry().get(id);

        com.mcslop.tensuralotm.link.MarionetteLink.giveBack(p);
        boolean stillHas = SkillAPI.getSkillsFrom(p).getSkill(id).isPresent();
        AbilitySlot after = TensuraStorages.getAbilityFrom(p).getAbilitySlot(0);
        boolean restored = (after == null ? null : after.getSkill()) == beforeSkill;
        TensuraLotm.LOGGER.info("[test] lend has={} slotted={} afterReturn has={} slotRestored={}", has, slotted, stillHas, restored);
        h.assertTrue(has && slotted, "Body's skill not lent/slotted: has=" + has + " slotted=" + slotted);
        h.assertTrue(!stillHas && restored, "Loan not returned: stillHas=" + stillHas + " restored=" + restored);
        h.assertTrue(SkillAPI.getSkillsFrom(z).getSkill(id).isPresent(), "Body lost its own skill");
        h.succeed();
    }

    // ---- Marionettes keep to themselves ------------------------------------------------------------

    @Case(template = "empty", timeoutTicks = 100)
    public static void onlyWormMarionettesUseTheirControllersAbilities(GameTestHelper h) {
        ServerPlayer p = beyonder(h, "fool", 5);
        Zombie z = h.spawn(EntityType.ZOMBIE, 1, 2, 1);
        z.setNoAi(true);
        var mc = z.getData(ModAttachments.MARIONETTE_COMPONENT.get());
        mc.setMarionette(true);
        mc.setControllerUUID(p.getUUID().toString());
        mc.setHasWorm(false);
        int withoutWorm = de.jakob.lotm.entity.goals.AbilityUseGoal.getUsableAbilities(z).size();
        mc.setHasWorm(true);
        int withWorm = de.jakob.lotm.entity.goals.AbilityUseGoal.getUsableAbilities(z).size();
        TensuraLotm.LOGGER.info("[test] marionette usable controller abilities: noWorm={} worm={}", withoutWorm, withWorm);
        h.assertTrue(withoutWorm == 0, "A marionette without a Worm of Spirit got its controller's abilities: " + withoutWorm);
        h.assertTrue(withWorm > 0, "A Worm of Spirit marionette did not get its controller's abilities");
        h.succeed();
    }

    // ---- Door / Error / Fool against Tensura defences ------------------------------------------------

    // ---- 0.5.0: pathway skills, acting, passive toggles, Sefirah Castle ------------------------

    private static java.util.Optional<io.github.manasmods.manascore.skill.api.ManasSkillInstance> skill(LivingEntity e, io.github.manasmods.manascore.skill.api.ManasSkill s) {
        return io.github.manasmods.manascore.skill.api.SkillAPI.getSkillsFrom(e).getSkill(s);
    }

    private static boolean knows(LivingEntity e, String id) {
        var s = io.github.manasmods.manascore.skill.api.SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
        return s != null && skill(e, s).isPresent();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void everyPathwaySkillExistsInTensura(GameTestHelper h) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String id : com.mcslop.tensuralotm.link.PathwayKinship.allSkills()) {
            if (io.github.manasmods.manascore.skill.api.SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id)) == null) missing.add(id);
        }
        h.assertTrue(missing.isEmpty(), "Pathway skills missing from Tensura: " + missing);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void reachingASequenceGrantsItsTensuraSkills(GameTestHelper h) {
        ServerPlayer door = mockSurvivalPlayer(h);
        // Another mod may hand a new player random skills, as Mortal Cultivation does with its spirit roots
        boolean gift = knows(door, "tensura:spatial_manipulation");
        StringBuilder steps = new StringBuilder("arrives " + knows(door, "tensura:spatial_manipulation"));
        for (int seq = 9; seq >= 5; seq--) {
            BeyonderData.setBeyonder(door, "door", seq, true, false, true, false, true, true);
            steps.append(", ").append(seq).append(' ').append(knows(door, "tensura:spatial_manipulation"));
        }
        BeyonderData.setSpirituality(door, 100_000f);
        PlayerLink.syncNow(door);
        TensuraLotm.LOGGER.info("[test] door steps: {}, synced {}", steps, knows(door, "tensura:spatial_manipulation"));
        TensuraLotm.LOGGER.info("[test] door 5: spatial_motion={} teleport={} mana_manipulation={} spatial_manipulation(4)={}",
                knows(door, "tensura:spatial_motion"), knows(door, "tensura:teleport"), knows(door, "tensura:mana_manipulation"), knows(door, "tensura:spatial_manipulation"));
        h.assertTrue(knows(door, "tensura:spatial_motion") && knows(door, "tensura:teleport"), "Door 5 (Traveler) did not get Spatial Motion / Teleport");
        h.assertTrue(knows(door, "tensura:mana_manipulation"), "Door 5 did not get the Sequence 9 skill");
        h.assertFalse(!gift && knows(door, "tensura:spatial_manipulation"), "Door 5 got a Sequence 4 skill early");
        ServerPlayer seer = mockSurvivalPlayer(h);
        boolean seerGift = knows(seer, "tensura:teleport");
        BeyonderData.setBeyonder(seer, "fool", 9, true, false, true, false, true, true);
        PlayerLink.syncNow(seer);
        h.assertTrue(knows(seer, "tensura:sage"), "Fool 9 (Seer) did not get Sage (better memory)");
        h.assertFalse(!seerGift && knows(seer, "tensura:teleport"), "A Fool got a Door skill");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void pathwayRewardsAreNeverUniqueSkills(GameTestHelper h) {
        java.util.List<String> bad = new java.util.ArrayList<>();
        int pathways = 0;
        for (String pathway : com.mcslop.tensuralotm.link.PathwayKinship.rewards().stream().map(com.mcslop.tensuralotm.link.PathwayKinship.Reward::pathway).distinct().toList()) {
            pathways++;
            for (var r : com.mcslop.tensuralotm.link.PathwayKinship.rewardsFor(pathway, 0)) {
                ManasSkill skill = com.mcslop.tensuralotm.link.PathwayKinship.skill(r.skill());
                if (skill == null || !com.mcslop.tensuralotm.link.PathwayKinship.grantable(skill)) bad.add(pathway + ":" + r.skill());
            }
        }
        TensuraLotm.LOGGER.info("[test] rewards: pathways={} notCommonOrExtra={}", pathways, bad);
        h.assertTrue(pathways >= 22, "Not every pathway has Tensura skills: " + pathways);
        h.assertTrue(bad.isEmpty(), "Unique/Ultimate or missing skills among rewards: " + bad);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void usingPathwayTensuraSkillsIsActing(GameTestHelper h) {
        ServerPlayer door = beyonder(h, "door", 5);
        float before = BeyonderData.getDigestionProgress(door);
        com.mcslop.tensuralotm.link.PathwayKinship.onSkillUsed(door, ResourceLocation.parse("tensura:spatial_motion"));
        float after = BeyonderData.getDigestionProgress(door);
        com.mcslop.tensuralotm.link.PathwayKinship.onSkillUsed(door, ResourceLocation.parse("tensura:spatial_motion"));
        float again = BeyonderData.getDigestionProgress(door);
        com.mcslop.tensuralotm.link.PathwayKinship.onSkillUsed(door, ResourceLocation.parse("tensura:fire_ball"));
        float unrelated = BeyonderData.getDigestionProgress(door);
        boolean noTasks = de.jakob.lotm.beyonders.acting.ActingTaskRegistry.getTasksFor("door", 5).stream()
                .noneMatch(t -> t.getId().startsWith("tensura_"));
        TensuraLotm.LOGGER.info("[test] acting bonus: digestion {} -> {} -> {} -> {} noRequiredTasks={}", before, after, again, unrelated, noTasks);
        h.assertTrue(after > before, "Using Spatial Motion as a Door 5 did not digest the potion");
        h.assertTrue(again == after, "Acting ignored its cooldown");
        h.assertTrue(unrelated == again, "An unrelated skill counted as acting");
        h.assertTrue(noTasks, "Tensura skills are still registered as LOTM acting tasks (they lower the acting cap when not done)");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void foolDoorErrorPassivesAreToggleSkills(GameTestHelper h) {
        h.assertTrue(BridgeSkills.passives().size() > 5, "Too few passive toggle skills: " + BridgeSkills.passives().size());
        ServerPlayer clown = beyonder(h, "fool", 8);
        com.mcslop.tensuralotm.skill.LotmPassiveSkill acro = BridgeSkills.passives().get("acrobatics_ability");
        h.assertTrue(acro != null, "Acrobatics has no toggle skill");
        var inst = skill(clown, acro);
        h.assertTrue(inst.isPresent() && inst.get().isToggled(), "Fool 8 did not get Acrobatics switched on");
        var passive = acro.passive();
        boolean on = passive.shouldApplyTo(clown);
        inst.get().setToggled(false);
        inst.get().onToggleOff(clown);
        boolean off = passive.shouldApplyTo(clown);
        PlayerLink.syncNow(clown);
        boolean stillOff = !passive.shouldApplyTo(clown) && skill(clown, acro).isPresent();
        inst.get().setToggled(true);
        inst.get().onToggleOn(clown);
        boolean back = passive.shouldApplyTo(clown);
        ServerPlayer door = beyonder(h, "door", 9);
        boolean doorHasAcro = skill(door, acro).isPresent();
        TensuraLotm.LOGGER.info("[test] passive toggle: on={} off={} stillOffAfterSync={} back={} doorHasIt={} count={}",
                on, off, stillOff, back, doorHasAcro, BridgeSkills.passives().size());
        h.assertTrue(on && !off && stillOff && back, "Switching the passive did not switch LOTM's passive");
        h.assertFalse(doorHasAcro, "A Door Beyonder got a Fool passive");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void sefirahCastleOwnerGetsItsPowers(GameTestHelper h) {
        ServerPlayer owner = beyonder(h, "fool", 4);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", owner.server); // the test world keeps old owners
        boolean claimed = de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(owner, "sefirah_castle");
        PlayerLink.syncNow(owner);
        boolean vault = knows(owner, "tensuralotm:gray_fog_vault");
        boolean kingdomEarly = knows(owner, "tensuralotm:divine_kingdom");
        boolean veil = knows(owner, "tensuralotm:gray_fog_veil");
        boolean gaze = knows(owner, "tensuralotm:gray_fog_gaze");
        Zombie z = h.spawn(EntityType.ZOMBIE, 1, 2, 1);
        var luck = owner.getData(ModAttachments.LUCK_COMPONENT);
        int luckBefore = luck.getLuck();
        de.jakob.lotm.util.helper.AbilityUtil.setTargetLuck(z, owner, luckBefore - 50);
        int veiled = luck.getLuck();
        BridgeSkills.sefirah().stream().filter(s -> s.kind() == com.mcslop.tensuralotm.skill.SefirahSkill.Kind.GRAY_FOG_VEIL)
                .findFirst().flatMap(s -> skill(owner, s)).ifPresent(i -> i.setToggled(false));
        de.jakob.lotm.util.helper.AbilityUtil.setTargetLuck(z, owner, luckBefore - 50);
        int unveiled = luck.getLuck();
        ServerPlayer stranger = beyonder(h, "door", 4);
        boolean strangerHas = knows(stranger, "tensuralotm:gray_fog_vault");
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.unclaimSefirot(owner);
        PlayerLink.syncNow(owner);
        boolean lost = !knows(owner, "tensuralotm:gray_fog_vault");
        boolean noEnterSkill = SkillAPI.getSkillRegistry().get(ResourceLocation.parse("tensuralotm:above_the_gray_fog")) == null;
        TensuraLotm.LOGGER.info("[test] sefirah: claimed={} vault={} veil={} gaze={} kingdomAtSeq4={} luck {} veiled={} unveiled={} stranger={} lostOnUnclaim={} enterSkillGone={}",
                claimed, vault, veil, gaze, kingdomEarly, luckBefore, veiled, unveiled, strangerHas, lost, noEnterSkill);
        h.assertTrue(claimed, "Could not claim the Sefirah Castle for the test");
        h.assertTrue(vault && veil && gaze, "The castle owner is missing its powers");
        h.assertFalse(kingdomEarly, "Divine Kingdom came before Sequence 2");
        h.assertTrue(noEnterSkill, "The enter-the-castle skill is still there (it has a key already)");
        h.assertTrue(veiled == luckBefore, "The Gray Fog Veil did not stop the luck drop");
        h.assertTrue(unveiled < luckBefore, "With the veil off, luck still could not be lowered");
        h.assertFalse(strangerHas, "A non-owner got the castle's powers");
        h.assertTrue(lost, "Losing the castle did not take its powers away");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void grayFogCooldownsAreShort(GameTestHelper h) {
        java.util.List<String> slow = new java.util.ArrayList<>();
        for (var kind : com.mcslop.tensuralotm.skill.SefirahSkill.Kind.values()) {
            if (kind != com.mcslop.tensuralotm.skill.SefirahSkill.Kind.DIVINE_KINGDOM && kind.cooldownSeconds > 5) slow.add(kind.id + "=" + kind.cooldownSeconds);
        }
        TensuraLotm.LOGGER.info("[test] gray fog cooldowns over 5 s: {}", slow);
        h.assertTrue(slow.isEmpty(), "Gray fog cooldowns too long: " + slow);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void beyonderNpcsStandWithTensuraMonsters(GameTestHelper h) {
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("lotmcraft:beyonder_npc"));
        LivingEntity npc = (LivingEntity) h.spawn(type, 1, 2, 1);
        BeyonderData.setBeyonder(npc, "door", 5);
        float baseHealth = npc.getMaxHealth();
        com.mcslop.tensuralotm.link.NpcScaling.scale(npc, 5);
        com.mcslop.tensuralotm.link.NpcScaling.teach(npc, 5);
        float health = npc.getMaxHealth();
        double damage = npc.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        boolean skills = knows(npc, "tensura:spatial_motion") && knows(npc, "tensura:mana_manipulation");
        boolean noUnique = SkillAPI.getSkillsFrom(npc).getLearnedSkills().stream()
                .allMatch(i -> i.getSkill() instanceof LotmAbilitySkill || com.mcslop.tensuralotm.link.PathwayKinship.grantable(i.getSkill()));
        com.mcslop.tensuralotm.link.NpcScaling.scale(npc, 5);
        boolean stable = npc.getMaxHealth() == health;
        TensuraLotm.LOGGER.info("[test] npc door 5: health {} -> {} damage={} skills={} noUnique={} stableOnRescale={}",
                baseHealth, health, damage, skills, noUnique, stable);
        h.assertTrue(health >= 200, "A Sequence 5 NPC is weaker than the Orc Lord (200 HP): " + health);
        h.assertTrue(damage >= 25, "A Sequence 5 NPC hits much softer than the Orc Lord: " + damage);
        h.assertTrue(skills, "A Door 5 NPC did not learn its pathway's Tensura skills");
        h.assertTrue(noUnique, "An NPC got a Unique or Ultimate skill");
        h.assertTrue(stable, "Scaling twice stacked the bonus");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void everyPathwayGetsPastTensuraDefences(GameTestHelper h) {
        Zombie z = h.spawn(EntityType.ZOMBIE, 1, 2, 1);
        java.util.List<String> none = new java.util.ArrayList<>();
        for (String pathway : com.mcslop.tensuralotm.link.PathwayKinship.rewards().stream().map(com.mcslop.tensuralotm.link.PathwayKinship.Reward::pathway).distinct().toList()) {
            if (pathway.equals("error")) continue; // Error steals defences instead (its own tests)
            ServerPlayer p = beyonder(h, pathway, 2);
            var c = com.mcslop.tensuralotm.link.PathwayCounters.counter(
                    de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.BEYONDER_GENERIC, p), z);
            if (c.barrier() < 1 || c.resist() < 1) none.add(pathway);
        }
        ServerPlayer weak = beyonder(h, "sun", 9);
        var c9 = com.mcslop.tensuralotm.link.PathwayCounters.counter(
                de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.BEYONDER_GENERIC, weak), z);
        TensuraLotm.LOGGER.info("[test] counters at Seq 2, pathways without: {}; sun 9 barrier={}", none, c9.barrier());
        h.assertTrue(none.isEmpty(), "Pathways that can't get past barriers/resistances at Seq 2: " + none);
        h.assertTrue(c9.barrier() == 0, "A Sequence 9 already breaks barriers");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void resurrectionSealLeavesTensuraSkillsAndTheVoidExit(GameTestHelper h) {
        ServerPlayer fool = beyonder(h, "fool", 2);
        SkillHelper.learnSkill(fool, SkillAPI.getSkillRegistry().get(ResourceLocation.parse("tensura:strength")).createDefaultInstance(), -1, null);
        AbilityUtil.sealAllTargetAbilities(fool, fool, "miracle_of_resurrection", 200);
        boolean antiSkill = fool.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL));
        Ability hiding = LOTMCraft.abilityHandler.getById("historical_void_hiding_ability");
        boolean enterSealed = !hiding.canUse(fool, true, false, false);
        try { // mark Historical Void Hiding as on for the player, as if they were in the void
            var f = de.jakob.lotm.beyonders.abilities.core.ToggleAbility.class.getDeclaredField("activeAbilities");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            var map = (java.util.Map<java.util.UUID, java.util.Set<de.jakob.lotm.beyonders.abilities.core.ToggleAbility>>) f.get(null);
            map.computeIfAbsent(fool.getUUID(), u -> java.util.concurrent.ConcurrentHashMap.newKeySet())
                    .add((de.jakob.lotm.beyonders.abilities.core.ToggleAbility) hiding);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        boolean leaveAllowed = hiding.canUse(fool, true, false, false);
        TensuraLotm.LOGGER.info("[test] resurrection: antiSkill={} enterWhileSealed={} leaveWhileSealed={}", antiSkill, !enterSealed, leaveAllowed);
        h.assertFalse(antiSkill, "The resurrection seal also sealed Tensura skills");
        h.assertTrue(leaveAllowed, "Historical Void Hiding can't be switched off while sealed: you'd be stuck in the void");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void creepingHungerGrazesTensuraMonsters(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("lotmmi")) {
            h.succeed();
            return;
        }
        ServerPlayer player = mockSurvivalPlayer(h);
        Zombie ogre = mobWithSkills(h, "tensura:strength", "tensura:fire_ball");
        TensuraStorages.getExistenceFrom(ogre).setEP(60_000);
        var weak = h.spawn(EntityType.COW, 2, 2, 1);        // never has a soul to graze (about a quarter of zombies do)
        TensuraStorages.getExistenceFrom(weak).setEP(500);
        String result = LotmmiTestSupport.graze(player, ogre, weak);
        TensuraLotm.LOGGER.info("[test] creeping hunger: {}", result);
        h.assertTrue(result.startsWith("ok"), "Creeping Hunger and Tensura: " + result);
        h.succeed();
    }

    private static net.minecraft.world.item.ItemStack characteristic(String pathway, int sequence) {
        return new net.minecraft.world.item.ItemStack(de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler
                .selectCharacteristicOfPathwayAndSequence(pathway, sequence));
    }

    /** Things kept in the Sefirah Castle take on its aura: slowly, only while they are there, and for good. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void thingsTakeOnTheCastlesAura(GameTestHelper h) {
        long minute = 1200;
        int full = com.mcslop.tensuralotm.link.CastleAura.full();
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        com.mcslop.tensuralotm.link.CastleAura.inside(sword, "Klein", 1000 * minute);
        com.mcslop.tensuralotm.link.CastleAura.outside(sword, 1000 * minute + 30);
        check(h, !sword.has(com.mcslop.tensuralotm.link.CastleAura.AURA), "A moment in the castle should leave no trace");
        com.mcslop.tensuralotm.link.CastleAura.inside(sword, "Klein", 1000 * minute);
        com.mcslop.tensuralotm.link.CastleAura.outside(sword, (1000 + full / 2) * minute);
        check(h, com.mcslop.tensuralotm.link.CastleAura.stage(sword) == 1, "Half the time should leave it touched");
        com.mcslop.tensuralotm.link.CastleAura.outside(sword, (9000 + full) * minute);
        check(h, com.mcslop.tensuralotm.link.CastleAura.stage(sword) == 1, "Outside, it should gather nothing");
        com.mcslop.tensuralotm.link.CastleAura.inside(sword, "Amon", 20000 * minute);
        boolean steeped = com.mcslop.tensuralotm.link.CastleAura.inside(sword, "Amon", (20000 + full) * minute);
        check(h, steeped && com.mcslop.tensuralotm.link.CastleAura.stage(sword) == 2, "The full time should steep it");
        check(h, sword.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT), "Steeped things should not burn");
        var read = net.minecraft.world.item.ItemStack.parse(h.getLevel().registryAccess(), sword.save(h.getLevel().registryAccess())).orElseThrow();
        check(h, net.minecraft.world.item.ItemStack.isSameItemSameComponents(read, sword)
                && read.get(com.mcslop.tensuralotm.link.CastleAura.AURA).owner().equals("Klein"), "It should survive saving, and stay its first owner's");

        ServerPlayer p = mockSurvivalPlayer(h, "aura-test");
        ServerPlayer klein = mockSurvivalPlayer(h, "Klein");
        var plain = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        for (int i = 0; i < 200; i++) {
            plain.hurtAndBreak(1, h.getLevel(), p, x -> { });
            sword.hurtAndBreak(1, h.getLevel(), p, x -> { });
        }
        TensuraLotm.LOGGER.info("[test] 200 uses: plain sword {}, steeped sword {}", plain.getDamageValue(), sword.getDamageValue());
        check(h, plain.getDamageValue() == 200 && sword.getDamageValue() > 15 && sword.getDamageValue() < 90, "It should wear out far slower: " + sword.getDamageValue());

        int divination = de.jakob.lotm.util.helper.DivinationUtil.getDivinationPower(p), hidden = de.jakob.lotm.util.helper.DivinationUtil.getConcealmentPower(p);
        check(h, !com.mcslop.tensuralotm.skill.SefirahSkill.tokenHolders(klein), "Nobody carries Klein's aura yet");
        p.getInventory().add(sword);
        check(h, de.jakob.lotm.util.helper.DivinationUtil.getDivinationPower(p) == divination + 5
                && de.jakob.lotm.util.helper.DivinationUtil.getConcealmentPower(p) == hidden + 6, "Its carrier should divine better and be harder to divine");
        check(h, com.mcslop.tensuralotm.skill.SefirahSkill.tokenHolders(klein), "Klein should find whoever carries his aura");

        // the castle cleanses
        var corrupt = characteristic("fool", 7);
        de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics.attach(corrupt, "abyss", de.jakob.lotm.beyonders.corruption.CorruptionTier.values()[1]);
        check(h, de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics.isCorrupted(corrupt), "The characteristic should start corrupted");
        com.mcslop.tensuralotm.link.CastleAura.add(corrupt, full, "Klein");
        check(h, !de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics.isCorrupted(corrupt), "The castle should cleanse it");
        var artifact = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("lotmcraft:sealed_artifact_gem")));
        var price = new de.jakob.lotm.beyonders.artifacts.NegativeEffect(de.jakob.lotm.beyonders.artifacts.NegativeEffect.NegativeEffectType.values()[0], 7, net.minecraft.world.effect.MobEffects.WEAKNESS, 0);
        artifact.set(de.jakob.lotm.data.ModDataComponents.SEALED_ARTIFACT_DATA, new de.jakob.lotm.beyonders.artifacts.SealedArtifactData("fool", 7,
                List.of(LOTMCraft.abilityHandler.getById("ability_theft_ability")), List.of(price, price, price)));
        com.mcslop.tensuralotm.link.CastleAura.add(artifact, full, "Klein");
        com.mcslop.tensuralotm.link.CastleAura.add(artifact, full, "Klein");
        check(h, artifact.get(de.jakob.lotm.data.ModDataComponents.SEALED_ARTIFACT_DATA).negativeEffect().size() == 2, "An artifact should lose one negative effect, once");

        check(h, com.mcslop.tensuralotm.link.CastleAura.takes(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("lotmcraft:one_pound")))),
                "Klein's gold coins should take it");
        check(h, !com.mcslop.tensuralotm.link.CastleAura.takes(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE)), "Cobblestone should not");

        // and for real: carried in, carried out
        var castle = h.getLevel().getServer().getLevel(de.jakob.lotm.dimension.ModDimensions.SEFIRAH_CASTLE_DIMENSION_KEY);
        if (castle == null) TensuraLotm.LOGGER.warn("[test] the test world has no castle: the visit itself is not tested");
        else {
            var watch = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHEARS);
            p.getInventory().setItem(5, watch);
            p.teleportTo(castle, 0, 100, 0, java.util.Set.of(), 0, 0);
            p.tickCount = 20;
            com.mcslop.tensuralotm.link.CastleAura.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
            var aura = p.getInventory().getItem(5).get(com.mcslop.tensuralotm.link.CastleAura.AURA);
            check(h, aura != null && aura.since() >= 0, "Carried into the castle, a thing should begin to gather its aura: " + aura);
        }
        for (ServerPlayer x : List.of(p, klein)) h.getLevel().getServer().getPlayerList().remove(x);
        h.succeed();
    }

    /** Idea 5: Predation on a characteristic in the hand keeps one of its abilities, for sanity. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void predatorEatsACharacteristic(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "devour-test"), 2.5, 2.5);
        check(h, !BeyonderData.isBeyonder(p), "The eater should be no Beyonder");
        // what each characteristic can teach
        for (String pathway : BeyonderData.pathwayInfos.keySet()) {
            StringBuilder line = new StringBuilder();
            for (int seq = 9; seq >= 1; seq--) line.append(com.mcslop.tensuralotm.link.DevouredPowers.lessons(p, pathway, seq).size()).append(' ');
            TensuraLotm.LOGGER.info("[test] lessons {} 9-1: {}", pathway, line);
        }
        ManasSkill predator = SkillAPI.getSkillRegistry().get(ResourceLocation.parse("tensura:predator"));
        ManasSkillInstance eating = predator.createDefaultInstance();
        eating.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        SkillAPI.getSkillsFrom(p).learnSkill(eating, null);
        eating = SkillAPI.getSkillsFrom(p).getSkill(predator).orElseThrow();
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanity(1f);
        var existence = TensuraStorages.getExistenceFrom(p);
        existence.setMagicule(1000);

        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, characteristic("red_priest", 7));
        p.setShiftKeyDown(true);
        check(h, !com.mcslop.tensuralotm.link.DevouredPowers.onPress(p, eating, 0), "Sneaking, Predator should do what it always does");
        p.setShiftKeyDown(false);
        com.mcslop.tensuralotm.link.StolenSkills.slot(p, predator);          // Tensura lets only slotted skills go off
        var result = io.github.manasmods.manascore.skill.api.SkillEvents.ACTIVATE_SKILL.invoker()
                .activateSkill(io.github.manasmods.manascore.network.api.util.Changeable.of(eating), p, 0, 0);
        check(h, result.isFalse(), "Eating should take the press from Predator: " + result);
        check(h, p.getMainHandItem().isEmpty(), "The characteristic should be gone, is " + p.getMainHandItem());
        var got = com.mcslop.tensuralotm.link.DevouredPowers.devoured(p);
        check(h, got.size() == 1, "One ability should stay behind, has " + got.size());
        float left = sanity.getSanity();
        TensuraLotm.LOGGER.info("[test] devoured {} for {} sanity", got.get(0).getSkillId(), 1 - left);
        check(h, left < 0.95f && left > 0.3f, "It should cost sanity, left " + left);
        check(h, !BeyonderData.isBeyonder(p), "Eating is not drinking a potion");
        PlayerLink.syncNow(p);
        check(h, com.mcslop.tensuralotm.link.DevouredPowers.devoured(p).size() == 1, "The bridge's sync should not take it away again");

        // casting it costs magicules, at the characteristic's strength
        ManasSkillInstance mine = com.mcslop.tensuralotm.link.DevouredPowers.devoured(p).get(0);
        check(h, mine.canActivateSkill(p, 0), "The eater should be able to cast it");
        double before = existence.getMagicule();
        mine.onPressed(p, 0, 0);
        TensuraLotm.LOGGER.info("[test] cast {}: magicules {} -> {}", mine.getSkillId(), before, existence.getMagicule());
        check(h, existence.getMagicule() < before, "Casting should cost a non-Beyonder magicules");
        check(h, !AbilityUtil.hasArtifactScaling(p), "The borrowed strength should not stick");
        // an ability that names no price and looks at its caster's spirituality itself
        p.getData(ModAttachments.COOLDOWN_COMPONENT).setCooldown("conjure_ability", 0);
        p.getInventory().clearContent();
        existence.setMagicule(1000);
        var conjure = com.mcslop.tensuralotm.skill.AbilityCast.find("conjure_ability");
        boolean conjured = com.mcslop.tensuralotm.skill.AbilityCast.cast(p, conjure, "red_priest", 7, 0, x -> true);
        TensuraLotm.LOGGER.info("[test] conjured {}: {}, magicules 1000 -> {}", conjured, p.getInventory().items.stream().filter(s -> !s.isEmpty()).toList(), existence.getMagicule());
        check(h, conjured && !p.getInventory().isEmpty() && existence.getMagicule() < 1000, "A non-Beyonder should conjure a sword and pay in magicules");
        p.getData(ModAttachments.COOLDOWN_COMPONENT).setCooldown("conjure_ability", 0);
        com.mcslop.tensuralotm.skill.AbilityCast.cast(p, conjure, "red_priest", 7, 0, x -> true);      // and put it away
        existence.setMagicule(0);
        p.getData(ModAttachments.COOLDOWN_COMPONENT).setCooldown("conjure_ability", 0);
        com.mcslop.tensuralotm.skill.AbilityCast.cast(p, conjure, "red_priest", 7, 0, x -> true);
        check(h, p.getInventory().isEmpty(), "Without magicules there should be no sword");
        existence.setMagicule(1000);

        // beyond one's means: warned first
        sanity.setSanity(0.2f);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, characteristic("red_priest", 4));
        check(h, com.mcslop.tensuralotm.link.DevouredPowers.eat(p, p.getMainHandItem()) == null && p.getMainHandItem().getCount() == 1 && sanity.getSanity() > 0.15f,
                "A meal that would break the mind should only warn the first time");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Idea 4: the Sun Brooch warms, casts and frays the mind. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void sunBroochBurnsTheUnholy(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "door", 7), 2.5, 2.5);
        var brooch = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_BROOCH.get());
        check(h, com.mcslop.tensuralotm.artifact.SunBroochItem.find(p).isEmpty(), "No brooch yet");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, brooch);
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 5, 2, 5);
        var cow = h.spawn(EntityType.COW, 4, 2, 4);
        zombie.setNoAi(true);
        cow.setNoAi(true);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DARKNESS, 200));
        int burned = com.mcslop.tensuralotm.artifact.SunBroochItem.warmth(p);
        check(h, burned >= 1 && zombie.getHealth() < zombie.getMaxHealth() && zombie.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS),
                "The undead should burn and weaken: " + burned + ", " + zombie.getHealth());
        check(h, cow.getHealth() == cow.getMaxHealth(), "A cow should not mind it");
        check(h, !p.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS), "It should dispel darkness");
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanity(0.5f);               // (this player's sanity is capped at 0.7 by LOTMCraft)
        for (int i = 0; i < 60; i++) {
            com.mcslop.tensuralotm.artifact.SunBroochItem.heat(p);
            sanity.increaseSanityAndSync(0.0025f, p, false);        // what LOTMCraft gives back every second
        }
        TensuraLotm.LOGGER.info("[test] a minute of the brooch's heat: 0.5 -> {}", sanity.getSanity());
        check(h, sanity.getSanity() < 0.495f && sanity.getSanity() > 0.46f, "Its heat should fray the mind slowly: " + sanity.getSanity());

        for (var spell : com.mcslop.tensuralotm.artifact.SunBroochItem.Spell.values()) {
            check(h, com.mcslop.tensuralotm.skill.AbilityCast.find(spell.ability) != null, "LOTMCraft has no " + spell.ability);
            com.mcslop.tensuralotm.artifact.SunBroochItem.setSpell(brooch, spell);
            check(h, com.mcslop.tensuralotm.artifact.SunBroochItem.spell(brooch) == spell, "The spell should stick");
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(
                    spell == com.mcslop.tensuralotm.artifact.SunBroochItem.Spell.CLEAVE ? net.minecraft.world.item.Items.IRON_SWORD : net.minecraft.world.item.Items.AIR));
            if (spell == com.mcslop.tensuralotm.artifact.SunBroochItem.Spell.HOLY_WATER) {
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                        net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
            }
            float before = BeyonderData.getSpirituality(p);
            boolean cast = com.mcslop.tensuralotm.artifact.SunBroochItem.cast(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            TensuraLotm.LOGGER.info("[test] brooch {}: cast {}, spirituality {} -> {}, off hand {} {}", spell, cast, before, BeyonderData.getSpirituality(p),
                    p.getOffhandItem(), p.getOffhandItem().getComponentsPatch());
            check(h, cast, "The brooch should cast " + spell);
            check(h, p.getMainHandItem() == brooch, "The brooch should stay in the hand after " + spell);
        }
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Idea 4: the Biological Poison Bottle poisons everyone near it, its owner too, unless they took the prophylactic. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void poisonBottleSpreads(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "bottle-test"), 2.5, 2.5);
        p.setInvulnerable(false);
        var bottle = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.POISON_BOTTLE.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bottle);
        bottle.use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(h, com.mcslop.tensuralotm.artifact.PoisonBottleItem.isOpen(bottle), "Using it should open it");
        var pig = h.spawn(EntityType.PIG, 3, 2, 3);
        var far = h.spawn(EntityType.PIG, 3, 2, 3);
        far.setPos(far.position().add(0, 0, 30));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 2, 2, 3);
        for (var m : List.of(pig, far, zombie)) ((net.minecraft.world.entity.Mob) m).setNoAi(true);
        for (var symptom : com.mcslop.tensuralotm.artifact.PoisonBottleItem.Symptom.values()) {       // every symptom runs
            com.mcslop.tensuralotm.artifact.PoisonBottleItem.open(bottle, p, symptom);
            check(h, com.mcslop.tensuralotm.artifact.PoisonBottleItem.symptom(bottle) == symptom, "The symptom should stick");
            com.mcslop.tensuralotm.artifact.PoisonBottleItem.fumes(h.getLevel(), p.position(), bottle);
        }
        check(h, pig.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "Six seconds in, it should have taken hold of the pig and its owner");
        check(h, !zombie.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && com.mcslop.tensuralotm.artifact.PoisonBottleItem.breathed(zombie) == 0, "The undead do not breathe");
        check(h, !far.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "Thirty blocks away nobody should notice");

        // the prophylactic
        com.mcslop.tensuralotm.artifact.PoisonBottleItem.close(bottle);
        check(h, !com.mcslop.tensuralotm.artifact.PoisonBottleItem.isOpen(bottle), "Closing it should close it");
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
        check(h, com.mcslop.tensuralotm.artifact.PoisonBottleItem.brew(p), "Water should take it");
        p.getOffhandItem().finishUsingItem(h.getLevel(), p);
        check(h, p.hasEffect(com.mcslop.tensuralotm.artifact.ArtifactItems.PROPHYLAXIS) && com.mcslop.tensuralotm.artifact.PoisonBottleItem.susceptibility(p) == 0, "Drinking the prophylactic should protect");
        double mine = com.mcslop.tensuralotm.artifact.PoisonBottleItem.breathed(p);

        com.mcslop.tensuralotm.artifact.PoisonBottleItem.open(bottle, p, com.mcslop.tensuralotm.artifact.PoisonBottleItem.Symptom.WEAKNESS);
        int seconds = 6;
        while (pig.isAlive() && seconds < 200) {
            pig.invulnerableTime = 0;
            com.mcslop.tensuralotm.artifact.PoisonBottleItem.fumes(h.getLevel(), p.position(), bottle);
            seconds++;
        }
        TensuraLotm.LOGGER.info("[test] the bottle killed a pig in {} s", seconds);
        check(h, !pig.isAlive() && seconds >= com.mcslop.tensuralotm.artifact.PoisonBottleItem.GRAVE, "It should kill in the end, but not at once: " + seconds);
        check(h, com.mcslop.tensuralotm.artifact.PoisonBottleItem.breathed(p) <= mine, "Protected, its owner should breathe none of it");

        // even closed it infects, unless protected
        p.removeAllEffects();
        double minutes = BridgeConfig.POISON_BOTTLE_INFECTION.get();
        for (int i = 0; i < minutes * 60 + 11; i++) com.mcslop.tensuralotm.artifact.PoisonBottleItem.infect(p, true);
        check(h, p.hasEffect(net.minecraft.world.effect.MobEffects.HUNGER), "Carried long enough, it should make you sick");
        for (int i = 0; i < minutes * 60; i++) com.mcslop.tensuralotm.artifact.PoisonBottleItem.infect(p, false);
        check(h, !p.getPersistentData().contains("tensuralotm_bottle_infection"), "Put away, it should pass");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Season 1: the Sun Sacred Emblem purifies fifteen blocks around it, and the mind of whoever stays in its light. */
    @Case(template = "empty", timeoutTicks = 200, batch = "sun_emblem")
    public static void sunEmblemPurifies(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "emblem-test"), 2.5, 2.5);
        p.setInvulnerable(false);
        var emblem = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_EMBLEM.get());
        p.getInventory().setItem(12, emblem);
        check(h, com.mcslop.tensuralotm.artifact.SunEmblemItem.find(p) == emblem, "It should be found in a pocket");
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 5, 2, 5);
        var cow = h.spawn(EntityType.COW, 4, 2, 4);
        var spider = h.spawn(EntityType.SPIDER, 3, 2, 5);
        for (var m : List.of(zombie, cow, spider)) ((net.minecraft.world.entity.Mob) m).setNoAi(true);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "emblem_light", "");
        check(h, com.mcslop.tensuralotm.artifact.SunEmblemItem.isLit(emblem), "The wheel should uncover it");
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 200));
        int seconds = 0;
        while (zombie.isAlive() && seconds < 90) {
            com.mcslop.tensuralotm.artifact.SunEmblemItem.shine(h.getLevel(), p, p);
            seconds++;
        }
        TensuraLotm.LOGGER.info("[test] the emblem purified a zombie in {} s", seconds);
        check(h, !zombie.isAlive() && seconds <= 60 && seconds >= 3, "A zombie should be gone within a minute, but not at once: " + seconds);
        check(h, cow.getHealth() == cow.getMaxHealth() && spider.getHealth() == spider.getMaxHealth() && p.getHealth() == p.getMaxHealth(), "Nobody else should be hurt");
        check(h, !p.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "Withering should leave its bearer");
        while (seconds++ < com.mcslop.tensuralotm.artifact.SunEmblemItem.SIMPLE_MIND) com.mcslop.tensuralotm.artifact.SunEmblemItem.shine(h.getLevel(), p, p);
        check(h, com.mcslop.tensuralotm.artifact.SunEmblemItem.devout(spider), "A simple mind should be won over");
        spider.setTarget(p);
        check(h, spider.getTarget() == null, "Won over, the spider should not hunt anyone");
        spider.hurt(h.getLevel().damageSources().playerAttack(p), 1);
        check(h, !com.mcslop.tensuralotm.artifact.SunEmblemItem.devout(spider), "Pain should bring it back");

        int minute = com.mcslop.tensuralotm.artifact.SunEmblemItem.minutes(1);
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanity(0.6f);
        for (int i = 0; i < minute * 2 - 1; i++) com.mcslop.tensuralotm.artifact.SunEmblemItem.feel(p, true);
        check(h, sanity.getSanity() > 0.599f, "Until twice the time the mind should hold: " + sanity.getSanity());
        for (int i = 0; i < minute; i++) com.mcslop.tensuralotm.artifact.SunEmblemItem.feel(p, true);
        check(h, sanity.getSanity() < 0.5f, "After that it should fray: " + sanity.getSanity());
        com.mcslop.tensuralotm.artifact.SunEmblemItem.feel(p, true);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "emblem_light", "");
        check(h, com.mcslop.tensuralotm.artifact.SunEmblemItem.isLit(emblem), "Won over, its bearer should not be able to cover it");
        for (int i = 0; i < minute; i++) com.mcslop.tensuralotm.artifact.SunEmblemItem.feel(p, false);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "emblem_light", "");
        check(h, !com.mcslop.tensuralotm.artifact.SunEmblemItem.isLit(emblem), "Out of its light for a while, they should");
        for (int i = 0; i < minute * 4; i++) com.mcslop.tensuralotm.artifact.SunEmblemItem.feel(p, false);
        check(h, com.mcslop.tensuralotm.artifact.SunEmblemItem.worship(p) == 0, "It should wear off");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Season 1: the Blood Vessel Thief takes an ability or a skill, lends it for ten minutes, and lives on its holder's years. */
    @Case(template = "empty", timeoutTicks = 200, batch = "blood_vessel")
    public static void bloodVesselSteals(GameTestHelper h) {
        ServerPlayer thief = bringHere(h, beyonder(h, "sun", 7), 2.5, 2.5), victim = bringHere(h, beyonder(h, "door", 6), 4.5, 4.5);
        thief.setInvulnerable(false);
        var vessel = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.BLOOD_VESSEL.get());
        thief.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, vessel);
        float health = thief.getMaxHealth();
        check(h, !com.mcslop.tensuralotm.artifact.BloodVesselItem.cast(thief, vessel), "Empty, it should cast nothing");
        for (int i = 0; i < 2; i++) {                               // LOTMCraft lets two of this one's abilities be stolen
            thief.getCooldowns().removeCooldown(vessel.getItem());
            check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.steal(thief, vessel, victim), "It should steal from a Beyonder");
            var loot = com.mcslop.tensuralotm.artifact.BloodVesselItem.loot(vessel);
            check(h, loot != null && !loot.ability().isEmpty() && loot.pathway().equals("door"), "It should hold one of their abilities: " + loot);
            check(h, victim.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).isSpecificAbilityDisabled(loot.ability()), "They should be without " + loot.ability());
            var ability = com.mcslop.tensuralotm.skill.AbilityCast.find(loot.ability());
            BeyonderData.setSpirituality(thief, 100_000f);
            boolean cast = com.mcslop.tensuralotm.artifact.BloodVesselItem.cast(thief, vessel);
            TensuraLotm.LOGGER.info("[test] stole {} (form {}), cast {}", loot.ability(), loot.form(), cast);
            check(h, cast && ability != null, "It should cast " + loot.ability());
        }
        double years = com.mcslop.tensuralotm.artifact.BloodVesselItem.years(thief), price = BridgeConfig.BLOOD_VESSEL_PRICE.get();
        check(h, Math.abs(years - price * 2) < 1e-6 && thief.getMaxHealth() < health * (1 - price * 2 + 0.02), "Two thefts should cost two prices: " + years + ", " + health + " -> " + thief.getMaxHealth());
        check(h, thief.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).contains("tensuralotm_stolen_years"), "Dying should not help");
        com.mcslop.tensuralotm.artifact.BloodVesselItem.drain(thief, true);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.years(thief) > years, "Carried, it should drink on");
        for (int i = 0; i < 3600; i++) com.mcslop.tensuralotm.artifact.BloodVesselItem.drain(thief, false);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.years(thief) == 0 && Math.abs(thief.getMaxHealth() - health) < 0.01, "Put away, the years should come back: " + thief.getMaxHealth());

        // it has grown into the arm that used it
        long now = h.getLevel().getGameTime();
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.joined(vessel, now) && !com.mcslop.tensuralotm.artifact.BloodVesselItem.onLeft(vessel), "It should be on the right arm");
        check(h, !com.mcslop.tensuralotm.artifact.BloodVesselItem.joined(vessel, now + 20 * 60 * 11), "And let go once it holds nothing");
        var left = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.BLOOD_VESSEL.get());
        thief.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, left);
        check(h, !com.mcslop.tensuralotm.artifact.BloodVesselItem.joined(left, now), "Not before it is used");
        thief.getCooldowns().removeCooldown(left.getItem());
        com.mcslop.tensuralotm.artifact.BloodVesselItem.aim(thief, left);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.joined(left, now) && com.mcslop.tensuralotm.artifact.BloodVesselItem.onLeft(left), "In the other hand, on the left one");
        thief.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);

        // a saint is nearly too strong for it
        ServerPlayer saint = bringHere(h, beyonder(h, "door", 4), 5.5, 2.5);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.chance(0) == 0 && com.mcslop.tensuralotm.artifact.BloodVesselItem.chance(2) < com.mcslop.tensuralotm.artifact.BloodVesselItem.chance(4), "The higher, the safer");
        int tries = 0;
        boolean robbed = false;
        while (!robbed && tries++ < 150) {
            com.mcslop.tensuralotm.artifact.BloodVesselItem.age(thief, -1);
            robbed = com.mcslop.tensuralotm.artifact.BloodVesselItem.steal(thief, vessel, saint);
            check(h, robbed || Math.abs(com.mcslop.tensuralotm.artifact.BloodVesselItem.years(thief) - price / 2) < 1e-6, "A failed try should cost half");
        }
        TensuraLotm.LOGGER.info("[test] robbed a saint at try {}", tries);
        check(h, robbed, "Now and then it should rob a saint");
        com.mcslop.tensuralotm.artifact.BloodVesselItem.age(thief, -1);

        // a Tensura skill, from a monster
        Zombie zombie = mobWithSkill(h, "tensura:sense_heat_source");
        var predator = SkillAPI.getSkillRegistry().get(ResourceLocation.parse("tensura:sense_heat_source"));
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.steal(thief, vessel, zombie), "It should steal a skill");
        var got = io.github.manasmods.manascore.skill.api.SkillAPI.getSkillsFrom(thief).getSkill(predator);
        check(h, got.isPresent() && got.get().isTemporarySkill() && got.get().getRemoveTime() <= 600 && got.get().getRemoveTime() > 500, "For ten minutes: " + got.map(i -> i.getRemoveTime()));
        check(h, io.github.manasmods.manascore.skill.api.SkillAPI.getSkillsFrom(zombie).getSkill(predator).isEmpty(), "The zombie should be without it");
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.name(com.mcslop.tensuralotm.artifact.BloodVesselItem.loot(vessel), thief) != null, "It should have a name");

        // someone who is no Beyonder pays in magicules
        ServerPlayer human = bringHere(h, mockSurvivalPlayer(h, "vessel-test"), 3.5, 2.5);
        var other = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.BLOOD_VESSEL.get());
        human.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, other);
        ServerPlayer hunter = bringHere(h, beyonder(h, "red_priest", 7), 4.5, 2.5);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.steal(human, other, hunter), "Anyone should be able to use it");
        var taken = com.mcslop.tensuralotm.artifact.BloodVesselItem.loot(other);
        check(h, taken != null && !taken.ability().isEmpty(), "It should be an ability: " + taken);
        var existence = io.github.manasmods.tensura.storage.TensuraStorages.getExistenceFrom(human);
        existence.setMagicule(0);
        boolean free = com.mcslop.tensuralotm.artifact.BloodVesselItem.cast(human, other);
        human.getAttribute(io.github.manasmods.tensura.registry.attribute.TensuraAttributes.MAX_MAGICULE).setBaseValue(1_000_000);
        existence.setMagicule(900_000);
        boolean paid = com.mcslop.tensuralotm.artifact.BloodVesselItem.cast(human, other);
        TensuraLotm.LOGGER.info("[test] a human stole {}: without magicules {}, with them {}, {} left", taken.ability(), free, paid, existence.getMagicule());
        check(h, paid || free, "With magicules they should cast it");          // one that names no price went off before, and is cooling down
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(human, "vessel_cycle", "1");
        for (ServerPlayer one : List.of(thief, victim, saint, human, hunter)) h.getLevel().getServer().getPlayerList().remove(one);
        h.succeed();
    }

    /** Season 1: Saint Selena's Ashes bind everyone hostile, then their holder; and a given heart is worth a minute. */
    @Case(template = "empty", timeoutTicks = 200, batch = "selena_ashes")
    public static void selenaAshesBind(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "ashes-test"), 2.5, 2.5);
        p.setInvulnerable(false);
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "spawnInvulnerableTime");
        var box = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SELENA_ASHES.get());
        p.getInventory().setItem(12, box);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "ashes_open", "");
        check(h, !com.mcslop.tensuralotm.artifact.SelenaAshesItem.isOpen(box), "It should only open in a hand");
        p.getInventory().setItem(12, net.minecraft.world.item.ItemStack.EMPTY);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, box);
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 5, 2, 5);
        var cow = h.spawn(EntityType.COW, 4, 2, 4);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "use", "");
        check(h, com.mcslop.tensuralotm.artifact.SelenaAshesItem.isOpen(box), "Using it should open it");
        var threads = com.mcslop.tensuralotm.artifact.ArtifactItems.BLACK_THREADS;
        check(h, zombie.hasEffect(threads) && zombie.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) == 0, "The zombie should be bound");
        check(h, !cow.hasEffect(threads) && !p.hasEffect(threads), "Neither the cow nor, yet, its holder");
        int first = BridgeConfig.SELENA_SECONDS.get().intValue();
        for (int i = 0; i < first; i++) com.mcslop.tensuralotm.artifact.SelenaAshesItem.second(p);
        check(h, p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN) && !p.hasEffect(threads), "After a while they should take hold of its holder");
        for (int i = 0; i < first; i++) com.mcslop.tensuralotm.artifact.SelenaAshesItem.second(p);
        check(h, p.hasEffect(threads) && p.getHealth() < p.getMaxHealth(), "And then bind and squeeze them: " + p.hasEffect(threads) + ", " + p.getHealth());
        com.mcslop.tensuralotm.artifact.SelenaAshesItem.toggle(p);
        check(h, !com.mcslop.tensuralotm.artifact.SelenaAshesItem.isOpen(box), "Bound, they should still be able to close it");

        // the heart: asked for twice
        com.mcslop.tensuralotm.artifact.SelenaAshesItem.offer(p);
        check(h, !com.mcslop.tensuralotm.artifact.SelenaAshesItem.heartGiven(p), "Once should only warn");
        h.runAfterDelay(10, () -> {
            com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "ashes_heart", "");
            check(h, com.mcslop.tensuralotm.artifact.SelenaAshesItem.heartGiven(p) && p.getHealth() == p.getMaxHealth(), "Twice should give it");
            float before = zombie.getHealth();
            int seconds = 1;
            while (zombie.isAlive() && seconds < 60) {
                com.mcslop.tensuralotm.artifact.SelenaAshesItem.second(p);
                seconds++;
            }
            TensuraLotm.LOGGER.info("[test] the night withered a zombie ({} left) in {} s", before, seconds);
            check(h, !zombie.isAlive() && cow.isAlive(), "What it holds should wither within the minute");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().magic(), 100_000);
            check(h, p.isAlive() && p.getHealth() > 0, "Without a heart, nothing should kill them");
            p.getPersistentData().putLong("tensuralotm_heart_until", 0);
            com.mcslop.tensuralotm.artifact.SelenaAshesItem.second(p);
            check(h, p.isDeadOrDying(), "When the minute is over, they should die: " + p.getHealth());
            check(h, !com.mcslop.tensuralotm.artifact.SelenaAshesItem.heartGiven(p), "Paid is paid");
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    private static void mortal(ServerPlayer p) {
        p.setInvulnerable(false);
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "spawnInvulnerableTime");
    }

    /** Season 1: the Antigonus Family Puppet slows somebody, holds them still, plays them, and lets go when somebody else taps them. */
    @Case(template = "empty", timeoutTicks = 200, batch = "antigonus_puppet")
    public static void antigonusPuppetPlays(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "puppet-test"), 1.5, 1.5);
        mortal(p);
        var threads = com.mcslop.tensuralotm.artifact.ArtifactItems.PUPPET_STRINGS;
        var speed = net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED;
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.ANTIGONUS_PUPPET.get()));
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "use", "");
        var dolls = h.getLevel().getEntitiesOfClass(AntigonusPuppetItem.Doll.class, p.getBoundingBox().inflate(6));
        check(h, dolls.size() == 1 && p.getMainHandItem().isEmpty(), "Using it should set it down: " + dolls.size() + ", " + p.getMainHandItem());
        var doll = dolls.getFirst();
        check(h, !doll.hurt(h.getLevel().damageSources().playerAttack(p), 1000) && doll.isAlive(), "Nothing should break it");
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
        var cow = h.spawn(EntityType.COW, 2, 2, 3);
        var skeleton = h.spawn(EntityType.SKELETON, 4, 2, 3);
        for (var m : List.of(zombie, cow, skeleton)) ((net.minecraft.world.entity.Mob) m).setNoAi(true);
        check(h, AntigonusPuppetItem.humanoid(zombie) && !AntigonusPuppetItem.humanoid(cow), "It should know people from cows");
        int himself = 0;
        for (int i = 0; i < 200; i++) {
            var who = AntigonusPuppetItem.choose(doll, p.getUUID());
            check(h, who != null && who != cow, "It should go for what is shaped like people: " + who);
            if (who == p) himself++;
        }
        check(h, himself > 0, "It should not spare whoever set it down");

        // slow, still, played
        double before = zombie.getAttributeValue(speed);
        AntigonusPuppetItem.take(zombie, doll, p.getUUID());
        check(h, AntigonusPuppetItem.stage(zombie) == 0 && Math.abs(zombie.getAttributeValue(speed) - before / 2) < 1e-4, "At first it should only slow them");
        int step = BridgeConfig.PUPPET_STAGE_SECONDS.get();
        for (int i = 0; i < step; i++) AntigonusPuppetItem.second(zombie);
        check(h, AntigonusPuppetItem.stage(zombie) == 1 && zombie.getAttributeValue(speed) == 0, "Then they should not move: " + AntigonusPuppetItem.stage(zombie));
        zombie.setTarget(p);
        check(h, zombie.getTarget() == null && !skeleton.hurt(h.getLevel().damageSources().mobAttack(zombie), 3), "Held still, it should hunt and hit nobody");
        float health = skeleton.getHealth();
        for (int i = 0; i < step + 2; i++) AntigonusPuppetItem.second(zombie);
        TensuraLotm.LOGGER.info("[test] the played zombie went for {}, {} of {} left", zombie.getTarget(), skeleton.getHealth(), health);
        check(h, AntigonusPuppetItem.stage(zombie) == 2 && zombie.getTarget() == skeleton && skeleton.getHealth() < health, "Played, it should fight another monster");
        check(h, zombie.getAttributeValue(speed) > 0, "And be able to walk to it");
        check(h, !p.hurt(h.getLevel().damageSources().mobAttack(zombie), 3), "But not hurt people");

        // the tap
        var tap = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND, zombie);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(tap);
        check(h, tap.isCanceled() && AntigonusPuppetItem.stage(zombie) == -1 && !zombie.hasEffect(threads) && Math.abs(zombie.getAttributeValue(speed) - before) < 1e-4, "A tap should free it");
        for (int i = 0; i < 100; i++) check(h, AntigonusPuppetItem.choose(doll, p.getUUID()) != zombie, "It should not go for the same one again soon");

        // a player in its threads
        ServerPlayer held = bringHere(h, mockSurvivalPlayer(h, "puppet-held"), 4.5, 1.5);
        mortal(held);
        held.getInventory().add(new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_EMBLEM.get()));
        var sanity = held.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanity(1f);
        AntigonusPuppetItem.take(held, doll, p.getUUID());
        for (int i = 0; i < step * 2 + 4; i++) AntigonusPuppetItem.second(held);
        check(h, AntigonusPuppetItem.stage(held) == 2 && held.getAttributeValue(speed) == 0 && sanity.getSanity() < 0.99f, "It should play them, and their mind should fray: " + sanity.getSanity());
        check(h, held.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).isAbilityUsageDisabled(), "No ability should answer them");
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(held, "emblem_light", "");
        check(h, !com.mcslop.tensuralotm.artifact.SunEmblemItem.isLit(com.mcslop.tensuralotm.artifact.SunEmblemItem.find(held)), "Nor any artifact");
        ManasSkill predator = SkillAPI.getSkillRegistry().get(ResourceLocation.parse("tensura:predator"));
        check(h, io.github.manasmods.manascore.skill.api.SkillEvents.ACTIVATE_SKILL.invoker().activateSkill(
                io.github.manasmods.manascore.network.api.util.Changeable.of(predator.createDefaultInstance()), held, 0, 0).isFalse(), "Nor any skill");
        check(h, !p.hurt(h.getLevel().damageSources().playerAttack(held), 3), "Nor should they hurt anybody");
        var own = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(held, net.minecraft.world.InteractionHand.MAIN_HAND, zombie);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(own);
        check(h, own.isCanceled() && AntigonusPuppetItem.stage(held) == 2, "They cannot free themselves");
        int seconds = step * 2 + 4;
        while (AntigonusPuppetItem.stage(held) >= 0 && seconds < 1000) {
            AntigonusPuppetItem.second(held);
            seconds++;
        }
        check(h, seconds == BridgeConfig.PUPPET_HOLD_SECONDS.get(), "Alone, it should let them go after a while: " + seconds);
        check(h, !held.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).isAbilityUsageDisabled() && held.getAttributeValue(speed) > 0, "And they should be themselves again");

        // a saint only slows down, and whoever owns the castle it never picks
        ServerPlayer saint = bringHere(h, beyonder(h, "door", 4), 4.5, 4.5);
        mortal(saint);
        AntigonusPuppetItem.take(saint, doll, p.getUUID());
        for (int i = 0; i < 9; i++) AntigonusPuppetItem.second(saint);
        check(h, AntigonusPuppetItem.stage(saint) == 0 && saint.getAttributeValue(speed) > 0, "A saint should only be slowed");

        // left out too long
        var stack = doll.stack();
        for (int i = 0; i <= BridgeConfig.PUPPET_BERSERK_SECONDS.get(); i++) AntigonusPuppetItem.second(doll, stack, p.getUUID());
        check(h, AntigonusPuppetItem.berserk(stack), "Out too long, it should go berserk: " + AntigonusPuppetItem.awake(stack));
        check(h, doll.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction() && doll.isRemoved(), "A right click should pick it up");
        check(h, !AntigonusPuppetItem.find(p).isEmpty() && AntigonusPuppetItem.stage(saint) == -1, "Back in the pack, it should have let go of everybody");
        for (ServerPlayer one : List.of(p, held, saint)) h.getLevel().getServer().getPlayerList().remove(one);
        h.succeed();
    }

    /** Season 1: the Spirit Medium's Mirror sends something after whoever looks into it, never the same thing. */
    @Case(template = "empty", timeoutTicks = 200, batch = "spirit_mirror")
    public static void spiritMirrorLooksBack(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "mirror-test"), 1.5, 1.5);
        mortal(p);
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanity(1f);
        var area = p.getBoundingBox().inflate(10);
        Zombie zombie = h.spawn(EntityType.ZOMBIE, 4, 2, 4);
        zombie.setNoAi(true);
        SpiritMirrorItem.look(p, zombie, SpiritMirrorItem.Danger.HANDS);
        check(h, zombie.hasEffect(com.mcslop.tensuralotm.artifact.ArtifactItems.PALE_HANDS)
                && zombie.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) == 0, "The hands should hold it");
        SpiritMirrorItem.look(p, zombie, SpiritMirrorItem.Danger.SHADES);
        var shades = h.getLevel().getEntitiesOfClass(SpiritMirrorItem.Shade.class, area);
        check(h, shades.size() == 2 && shades.stream().allMatch(s -> s.getTarget() == zombie && !s.reflection()), "Two should step out, after the one who looked: " + shades);
        for (var s : shades) s.hurt(h.getLevel().damageSources().playerAttack(p), 10_000);
        check(h, h.getLevel().getEntitiesOfClass(SpiritMirrorItem.Shade.class, area).stream().noneMatch(LivingEntity::isAlive), "And they should be able to die");
        SpiritMirrorItem.look(p, p, SpiritMirrorItem.Danger.SELF);
        var self = h.getLevel().getEntitiesOfClass(SpiritMirrorItem.Shade.class, area, LivingEntity::isAlive);
        check(h, self.size() == 1 && self.getFirst().reflection() && self.getFirst().looker() == p && self.getFirst().getTarget() == p, "Whoever sees themself should have to face themself: " + self);
        float health = p.getHealth();
        self.getFirst().doHurtTarget(p);
        TensuraLotm.LOGGER.info("[test] the reflection ({} health) hits for {}", self.getFirst().getMaxHealth(), health - p.getHealth());
        check(h, p.getHealth() < health && sanity.getSanity() < 1f, "It should hurt, body and mind");
        self.getFirst().discard();
        float mind = sanity.getSanity();
        SpiritMirrorItem.look(p, p, SpiritMirrorItem.Danger.DREAD);
        check(h, sanity.getSanity() < mind - 0.1f && p.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS), "Dread should fray the mind: " + mind + " -> " + sanity.getSanity());
        zombie.setHealth(zombie.getMaxHealth());
        zombie.invulnerableTime = 0;
        SpiritMirrorItem.look(p, zombie, SpiritMirrorItem.Danger.DECAY);
        check(h, zombie.getHealth() < zombie.getMaxHealth() && zombie.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "Decay should wither: " + zombie.getHealth());

        // the higher, the less of it
        ServerPlayer saint = bringHere(h, beyonder(h, "door", 4), 5.5, 1.5);
        check(h, SpiritMirrorItem.reach(zombie) == 1 && SpiritMirrorItem.reach(saint) < 0.5, "A saint should feel less of it: " + SpiritMirrorItem.reach(saint));

        // and as a player holds it
        var mirror = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SPIRIT_MIRROR.get());
        p.removeAllEffects();
        zombie.removeAllEffects();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, mirror);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, zombie.getEyePosition());
        int light = h.getLevel().getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(p.getEyePosition()));
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "use", "");
        TensuraLotm.LOGGER.info("[test] held up at light {}: cooling down {}", light, p.getCooldowns().isOnCooldown(mirror.getItem()));
        check(h, p.getCooldowns().isOnCooldown(mirror.getItem()) == light > 0, "In the light it should show itself to the zombie, in the dark to nobody: light " + light);
        for (var s : h.getLevel().getEntitiesOfClass(SpiritMirrorItem.Shade.class, area)) s.discard();
        for (ServerPlayer one : List.of(p, saint)) h.getLevel().getServer().getPlayerList().remove(one);
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean ok, String otherwise) {
        if (!ok) TensuraLotm.LOGGER.error("[test] FAILED: {}", otherwise);
        h.assertTrue(ok, otherwise);
    }

    private static void refute(GameTestHelper h, boolean bad, String then) {
        check(h, !bad, then);
    }

    /** Ideas 5 and 6: naming starts a monster on the namer's pathway, it anchors the mind, and awakening is a ritual. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void namedFollowersAndAwakening(GameTestHelper h) {
        ServerPlayer lord = mockSurvivalPlayer(h, "naming-test");
        BeyonderData.setBeyonder(lord, "door", 4, true, false, true, false, true, true);
        PlayerLink.syncNow(lord);
        net.minecraft.server.players.PlayerList online = h.getLevel().getServer().getPlayerList();
        check(h, online.getPlayer(lord.getUUID()) != null, "The namer should be online");
        com.mcslop.tensuralotm.BridgeConfig.NAMING_CHANCE.set(1.0);
        BeyonderData.setSpirituality(lord, BeyonderData.getMaxSpirituality(lord));
        var wolf = h.spawn(EntityType.WOLF, 2, 2, 2);
        wolf.setNoAi(true);
        var existence = TensuraStorages.getExistenceFrom(wolf);
        var sanity = lord.getData(ModAttachments.SANITY_COMPONENT);
        sanity.setSanityAndSync(1f, lord);
        sanity.decreaseSanityAndSync(0.2f, lord);
        float before = BeyonderData.getSpirituality(lord);
        wolf.getPersistentData().putBoolean("test", true);
        existence.setTemporaryOwner(lord.getUUID());
        // Straight through Tensura's event, then what the packet does on success (its canName rules are Tensura's own)
        var type = io.github.manasmods.manascore.network.api.util.Changeable.of(io.github.manasmods.tensura.network.c2s.RequestNamingMenuPacket.NamingType.HIGH);
        io.github.manasmods.tensura.event.TensuraEntityEvents.NAMING_EVENT.invoker().name(wolf, lord,
                io.github.manasmods.manascore.network.api.util.Changeable.of(0.0), io.github.manasmods.manascore.network.api.util.Changeable.of(0.0),
                type, io.github.manasmods.manascore.network.api.util.Changeable.of("Ranga"));
        existence.setName("Ranga");
        wolf.setCustomName(net.minecraft.network.chat.Component.literal("Ranga"));
        existence.setPermanentOwner(lord.getUUID());
        h.runAfterDelay(8, () -> {
            com.mcslop.tensuralotm.BridgeConfig.NAMING_CHANCE.set(0.5);
            float spent = before - BeyonderData.getSpirituality(lord);
            check(h, BeyonderData.isBeyonder(wolf) && BeyonderData.getPathway(wolf).equals("door") && BeyonderData.getSequence(wolf) == 9,
                    "The named wolf should be a Sequence 9 of the Door: " + BeyonderData.getPathway(wolf) + " " + BeyonderData.getSequence(wolf));
            check(h, spent > BeyonderData.getMaxSpirituality(lord) * 0.2f, "Naming should cost spirituality, cost " + spent);
            check(h, com.mcslop.tensuralotm.link.Followers.names(lord).contains("Ranga"), "The wolf should be an anchor");
            sanity.setSanityAndSync(1f, lord);
            float full = sanity.getSanity();              // LOTMCraft caps it while the potion is not acted out
            sanity.decreaseSanityAndSync(0.2f, lord);
            float anchored = full - sanity.getSanity();
            com.mcslop.tensuralotm.BridgeConfig.FOLLOWERS_ARE_ANCHORS.set(false);
            sanity.setSanityAndSync(1f, lord);
            sanity.decreaseSanityAndSync(0.2f, lord);
            float bare = full - sanity.getSanity();
            com.mcslop.tensuralotm.BridgeConfig.FOLLOWERS_ARE_ANCHORS.set(true);
            sanity.setSanityAndSync(full - anchored, lord);
            check(h, bare > 0 && Math.abs(anchored - bare * 0.96f) < 0.0001f, "One anchor should hold back 4%: " + bare + " then " + anchored);
            refute(h, de.jakob.lotm.util.helper.AbilityUtil.mayDamage(wolf, lord), "Its abilities should spare its namer");
            var reply = com.mcslop.tensuralotm.artifact.ArrodesItem.answer(lord, "Who are my anchors?");
            check(h, reply.lines().get(0).contains("Ranga"), "Arrodes should know the anchors: " + reply.lines());

            var comp = lord.getData(ModAttachments.BEYONDER_COMPONENT);
            float digested = BeyonderData.getDigestionProgress(lord);
            check(h, digested < 0.5f, "Starts undigested: " + digested);
            io.github.manasmods.tensura.race.RaceHelper.awakening(lord, false);
            h.runAfterDelay(8, () -> {
                int mandates = com.mcslop.tensuralotm.link.Awakening.mandates(lord);
                check(h, mandates == 1, "Awakening should leave one mandate: " + mandates);
                check(h, BeyonderData.getDigestionProgress(lord) >= 0.999f, "Awakening should digest the potion: " + BeyonderData.getDigestionProgress(lord));
                check(h, BeyonderData.getSequence(wolf) == 8, "The named wolf should advance with its lord: " + BeyonderData.getSequence(wolf));
                var hopeless = new de.jakob.lotm.events.custom.StartAdvanceSequencePathwayEvent(lord, 1, "sun", 1.0, 20);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(hopeless);
                var risky = new de.jakob.lotm.events.custom.StartAdvanceSequencePathwayEvent(lord, 3, "door", 0.6, 20);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(risky);
                check(h, hopeless.getFailureChance() == 1.0 && risky.getFailureChance() == 0.0
                        && com.mcslop.tensuralotm.link.Awakening.mandates(lord) == 0, "The mandate: " + hopeless.getFailureChance() + ", " + risky.getFailureChance());
                sanity.setSanityAndSync(1f, lord);
                wolf.kill();
                float torn = 1f - sanity.getSanity();
                TensuraLotm.LOGGER.info("[test] followers: naming cost {}, loss {} bare / {} anchored, anchor's death {}", spent, bare, anchored, torn);
                check(h, com.mcslop.tensuralotm.link.Followers.names(lord).isEmpty() && torn > 0, "A dead anchor lets go: " + torn);
                h.succeed();
            });
        });
    }

    /** Arrodes floats when told to follow or when worn in her Curios slot, hears questions there, and rests in hand. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void arrodesFloats(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h, "mirror-test");
        BeyonderData.setBeyonder(p, "fool", 7, true, false, true, false, true, true);      // her master: no witness needed
        var mirror = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.ARRODES.get());
        p.getInventory().setItem(12, mirror);
        check(h, com.mcslop.tensuralotm.artifact.ArrodesCompanion.floating(p).isEmpty(), "She should rest until told to follow");
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "arrodes_float", "");
        refute(h, com.mcslop.tensuralotm.artifact.ArrodesCompanion.floating(p).isEmpty(), "Told to follow, she should float");
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "arrodes_float", "");
        check(h, com.mcslop.tensuralotm.artifact.ArrodesCompanion.floating(p).isEmpty(), "Told to rest, she should rest");
        boolean curios = net.neoforged.fml.ModList.get().isLoaded("curios");
        if (curios) {
            String worn = CuriosTestSupport.wear(p, p.getInventory().getItem(12).copyAndClear());
            check(h, worn.equals("ok"), worn);
        }
        h.runAfterDelay(3, () -> {                                  // Curios remembers a lookup for the rest of its tick
            if (curios) {
                refute(h, com.mcslop.tensuralotm.artifact.ArrodesCompanion.floating(p).isEmpty(), "Worn, she should float");
                com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "arrodes_float", "");
                check(h, com.mcslop.tensuralotm.artifact.ArrodesCompanion.floating(p).isEmpty(), "Worn, she should rest when told");
                com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "arrodes_float", "");
            }
            var gun = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.DEATH_KNELL.get());
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, gun);
            com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "knell_cycle", "-1");
            var last = com.mcslop.tensuralotm.artifact.DeathKnellItem.mode(p.getMainHandItem());
            com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "knell_mode", "lethal");
            var chosen = com.mcslop.tensuralotm.artifact.DeathKnellItem.mode(p.getMainHandItem());
            check(h, last == com.mcslop.tensuralotm.artifact.KnellMode.LETHAL_SLAUGHTER && chosen == com.mcslop.tensuralotm.artifact.KnellMode.LETHAL,
                    "The keys and the screen should change the mode: " + last + ", " + chosen);
            TensuraLotm.LOGGER.info("[test] Arrodes floats, curios {}", curios);
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void powerLadderMatchesBothNovels(GameTestHelper h) {
        var L = com.mcslop.tensuralotm.link.PowerLadder.class;
        int hinataSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(1_036_331);  // Hinata: magicules + aura
        int gazelSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(1_036_331);
        int charybdisSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(1_500_000);
        int disasterSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(235_000);
        int ifritSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(135_000);
        int orcLordSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(85_000);
        int demonLordSeq = com.mcslop.tensuralotm.link.PowerLadder.sequenceOfEp(3_000_000);
        ServerPlayer angel = beyonder(h, "door", 1);
        ServerPlayer saint = beyonder(h, "door", 3);
        net.minecraft.world.entity.Mob hinata = hinata(h);
        float angelOnHinata = com.mcslop.tensuralotm.link.CombatBalance.rankMultiplier(angel, hinata);
        float hinataOnAngel = com.mcslop.tensuralotm.link.CombatBalance.rankMultiplier(hinata, angel);
        float saintOnHinata = com.mcslop.tensuralotm.link.CombatBalance.rankMultiplier(saint, hinata);
        float hinataOnSaint = com.mcslop.tensuralotm.link.CombatBalance.rankMultiplier(hinata, saint);
        double angelEp = com.mcslop.tensuralotm.link.PlayerLink.sequenceEp(angel);
        TensuraLotm.LOGGER.info("[test] ladder: Hinata seq {} (live {} rank {}), Charybdis {}, Orc Disaster {}, Ifrit {}, Orc Lord {}, Demon Lord {}; "
                        + "angel->Hinata x{} Hinata->angel x{} saint->Hinata x{} Hinata->saint x{} angelEP={}",
                hinataSeq, com.mcslop.tensuralotm.link.PowerLadder.equivalentSequence(hinata), com.mcslop.tensuralotm.link.PowerLadder.rank(hinata),
                charybdisSeq, disasterSeq, ifritSeq, orcLordSeq, demonLordSeq, angelOnHinata, hinataOnAngel, saintOnHinata, hinataOnSaint, angelEp);
        h.assertTrue(hinataSeq == 3 && gazelSeq == 3 && charybdisSeq == 3, "Hinata/Gazel/Charybdis should be Saints (Sequence 3)");
        h.assertTrue(disasterSeq == 4 && ifritSeq == 4 && orcLordSeq == 5 && demonLordSeq == 2, "Ladder misplaces Tensura's monsters");
        h.assertTrue(angelOnHinata > 1.2f && hinataOnAngel < 0.4f, "An Angel does not outclass Hinata");
        h.assertTrue(saintOnHinata > 0.6f && hinataOnSaint > 0.95f, "Two Saints do not fight on near-even terms (Hinata is a high Sequence 3)");
        h.assertTrue(angelEp >= 8_000_000, "A Sequence 1 does not stand at Angel EP: " + angelEp);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void uniquenessIsUsable(GameTestHelper h) {
        ServerPlayer king = beyonder(h, "fool", 1);
        var comp = king.getData(ModAttachments.UNIQUENESS_COMPONENT);
        comp.setHasUniqueness(true);
        comp.setUniquenessPathway("fool");
        PlayerLink.syncNow(king);
        boolean hasSkill = knows(king, "tensuralotm:fool_uniqueness");
        String shown = com.mcslop.tensuralotm.link.UniquenessLooks.shown(king);
        king.getPersistentData().putBoolean(com.mcslop.tensuralotm.link.UniquenessLooks.CONCEALED_TAG, true);
        String concealed = com.mcslop.tensuralotm.link.UniquenessLooks.shown(king);
        king.getPersistentData().remove(com.mcslop.tensuralotm.link.UniquenessLooks.CONCEALED_TAG);
        h.assertTrue(shown.equals("fool") && concealed.isEmpty(), "Relic look: shown=" + shown + " concealed=" + concealed);
        double rank = com.mcslop.tensuralotm.link.PowerLadder.rank(king);
        double ep = com.mcslop.tensuralotm.link.PlayerLink.sequenceEp(king);
        Zombie z = h.spawn(EntityType.ZOMBIE, 2, 2, 2);
        king.teleportTo(z.getX() + 1, z.getY(), z.getZ()); // stand among the enemies
        boolean used = com.mcslop.tensuralotm.skill.UniquenessSkill.authority(king, "fool", 1.0);
        boolean fooled = com.mcslop.tensuralotm.link.SignaturePowers.isMarked("backfire", z) && com.mcslop.tensuralotm.link.SignaturePowers.isMarked("dazed", z);
        Zombie lawless = mobWithSkill(h, "tensura:strength");
        com.mcslop.tensuralotm.skill.UniquenessSkill.authority(king, "justiciar", 1.0);
        boolean sealed = lawless.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL));
        king.setHealth(10);
        king.invulnerableTime = 0;
        king.hurt(king.damageSources().generic(), 1000f);
        boolean survived = king.isAlive() && king.getHealth() >= 1;
        comp.setHasUniqueness(false);
        comp.setUniquenessPathway("");
        PlayerLink.syncNow(king);
        boolean lost = !knows(king, "tensuralotm:fool_uniqueness");
        ServerPlayer seq1 = beyonder(h, "door", 1);
        boolean otherHasIt = knows(seq1, "tensuralotm:door_uniqueness");
        TensuraLotm.LOGGER.info("[test] uniqueness: skill={} rank={} ep={} used={} fooled={} lawSealsTensura={} indestructible={} lostWhenGone={} plainSeq1Has={}",
                hasSkill, rank, ep, used, fooled, sealed, survived, lost, otherHasIt);
        h.assertTrue(hasSkill, "Holding the Uniqueness gave no authority skill");
        h.assertTrue(rank == com.mcslop.tensuralotm.link.PowerLadder.KING_OF_ANGELS_RANK && ep >= 30_000_000, "Holder is not a King of Angels on the ladder");
        h.assertTrue(used && fooled, "The Fool's authority did not fool the enemy");
        h.assertTrue(sealed, "The Justiciar's law did not seal Tensura skills");
        h.assertTrue(survived, "The Uniqueness did not shrug off the killing blow");
        h.assertTrue(lost, "The skill stayed after the Uniqueness was gone");
        h.assertFalse(otherHasIt, "A Sequence 1 without the Uniqueness got its skill");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void creepingHungerSoulKeysWorkWithEitherGlove(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("lotmmi")) {
            h.succeed();
            return;
        }
        String result = LotmmiTestSupport.cycleWithPlainGlove(mockSurvivalPlayer(h));
        TensuraLotm.LOGGER.info("[test] soul cycling: {}", result);
        h.assertTrue(result.startsWith("ok"), "Soul cycling: " + result);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200)
    public static void mobSoulsFollowTheLore(GameTestHelper h) {
        java.util.Map<String, Integer> zombies = new java.util.TreeMap<>();
        java.util.Map<String, Integer> wolves = new java.util.TreeMap<>();
        java.util.Map<String, Integer> cows = new java.util.TreeMap<>();
        EntityType<?> direwolf = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:direwolf"));
        for (int i = 0; i < 60; i++) {
            Zombie z = h.spawn(EntityType.ZOMBIE, 1 + i % 4, 2, 1 + i / 20);
            zombies.merge(com.mcslop.tensuralotm.compat.TensuraSouls.describe(z), 1, Integer::sum);
            z.discard();
            var w = (LivingEntity) h.spawn(direwolf, 1, 2, 1);
            wolves.merge(com.mcslop.tensuralotm.compat.TensuraSouls.describe(w), 1, Integer::sum);
            w.discard();
            var c = h.spawn(EntityType.COW, 1, 2, 1);
            cows.merge(com.mcslop.tensuralotm.compat.TensuraSouls.describe(c), 1, Integer::sum);
            c.discard();
        }
        var hinata = hinata(h);
        String hinataSoul = com.mcslop.tensuralotm.compat.TensuraSouls.describe(hinata);
        TensuraLotm.LOGGER.info("[test] souls: zombies {} direwolves {} cows {} hinata {}", zombies, wolves, cows, hinataSoul);
        int soulless = zombies.getOrDefault("no soul", 0);
        h.assertTrue(soulless >= 30, "Too many zombies have a Beyonder soul: " + zombies);
        h.assertTrue(zombies.keySet().stream().allMatch(k -> k.equals("no soul") || k.startsWith("chained") || k.startsWith("death")),
                "A zombie read as an unfitting pathway: " + zombies);
        h.assertTrue(zombies.getOrDefault("chained 6", 0) <= 5, "Sequence 6 Zombies are not rare: " + zombies);
        h.assertTrue(wolves.keySet().stream().allMatch(k -> k.equals("no soul") || k.startsWith("darkness") || k.startsWith("chained")),
                "A direwolf read as an unfitting pathway: " + wolves);
        h.assertTrue(cows.keySet().equals(java.util.Set.of("no soul")), "Cows have souls: " + cows);
        h.assertTrue(hinataSoul.equals("sun 3"), "Hinata should read as a Sun Saint (Sequence 3): " + hinataSoul);
        h.succeed();
    }

    private static ServerPlayer beyonder(GameTestHelper h, String pathway, int target) {
        ServerPlayer p = mockSurvivalPlayer(h);
        for (int seq = 9; seq >= target; seq--) {
            BeyonderData.setBeyonder(p, pathway, seq, true, false, true, false, true, true);
        }
        BeyonderData.setSpirituality(p, 100_000f);
        PlayerLink.syncNow(p);
        return p;
    }

    private static net.minecraft.world.entity.Mob hinata(GameTestHelper h) {
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:hinata_sakaguchi"));
        net.minecraft.world.entity.Mob hinata = (net.minecraft.world.entity.Mob) h.spawn(type, 1, 2, 1);
        hinata.setNoAi(true);
        hinata.invulnerableTime = 0;
        // Hinata only raises her dimensional fault field (phase 1) once she has a target; start the fight for her.
        try {
            hinata.getClass().getMethod("setPhase", int.class).invoke(hinata, 1);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Hinata has no setPhase", e);
        }
        return hinata;
    }

    /** Average damage over several hits with a plain (non-spatial) Beyonder damage type, so dodges can't fake a pass. */
    private static float plainHits(GameTestHelper h, LivingEntity target, ServerPlayer attacker, int hits) {
        float total = 0;
        for (int i = 0; i < hits; i++) {
            target.invulnerableTime = 0;
            float before = target.getHealth();
            target.hurt(de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.BEYONDER_GENERIC, attacker), 10f);
            total += before - target.getHealth();
            target.setHealth(target.getMaxHealth());
        }
        return total / hits;
    }

    private static Zombie mobWithSkills(GameTestHelper h, String... ids) {
        Zombie z = mobWithSkill(h, ids[0]);
        for (int i = 1; i < ids.length; i++) {
            ManasSkillInstance inst = SkillAPI.getSkillRegistry().get(ResourceLocation.parse(ids[i])).createDefaultInstance();
            SkillHelper.learnSkill(z, inst, -1, null);
        }
        SkillAPI.getSkillsFrom(z).getLearnedSkills().forEach(inst -> inst.setToggled(true));
        return z;
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void doorSpaceHitsPassHinatasFaultField(GameTestHelper h) {
        ServerPlayer door = beyonder(h, "door", 5);
        ServerPlayer fool = beyonder(h, "fool", 5);
        net.minecraft.world.entity.Mob hinata = hinata(h);
        float foolDealt = plainHits(h, hinata, fool, 5);
        float doorDealt = plainHits(h, hinata, door, 5);
        TensuraLotm.LOGGER.info("[test] Hinata fault field vs Seq 5: door={} fool={}", doorDealt, foolDealt);
        h.assertTrue(foolDealt == 0f, "Fault field let a plain Seq 5 hit through: " + foolDealt);
        h.assertTrue(doorDealt > 0f, "Door Seq 5 did not pass the fault field");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void errorStealsHinatasFaultField(GameTestHelper h) {
        ServerPlayer error = beyonder(h, "error", 4);
        ServerPlayer control = beyonder(h, "fool", 4);
        net.minecraft.world.entity.Mob hinata = hinata(h);
        float before = plainHits(h, hinata, control, 3);
        boolean stole = com.mcslop.tensuralotm.link.PathwayCounters.stealDefence(error, hinata, 4, 2);
        boolean sealed = com.mcslop.tensuralotm.link.DefenceSeal.isSealed(hinata, com.mcslop.tensuralotm.link.DefenceSeal.FAULT_FIELD);
        float after = plainHits(h, hinata, error, 3);
        TensuraLotm.LOGGER.info("[test] Error vs Hinata: before={} stole={} sealed={} after={}", before, stole, sealed, after);
        h.assertTrue(before == 0f, "Fault field was not up for the control hits: " + before);
        h.assertTrue(stole && sealed, "Fault field not stolen");
        h.assertTrue(after > 0f, "Hits still blocked after the fault field was stolen");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void errorStealsBarriersAndWearsThem(GameTestHelper h) {
        ServerPlayer error = beyonder(h, "error", 5);
        Zombie z = mobWithSkill(h, "tensura:danger_sense");
        z.getAttribute(TensuraAttributes.MULTILAYER_BARRIER).addTransientModifier(new AttributeModifier(
                ResourceLocation.fromNamespaceAndPath("tensuralotm", "test_barrier"), 300, AttributeModifier.Operation.ADD_VALUE));
        boolean stole = com.mcslop.tensuralotm.link.PathwayCounters.stealDefence(error, z, 5, 9);
        double mobBarrier = z.getAttributeValue(TensuraAttributes.MULTILAYER_BARRIER);
        double thiefBarrier = error.getAttributeValue(TensuraAttributes.MULTILAYER_BARRIER);
        TensuraLotm.LOGGER.info("[test] barrier theft stole={} mob={} thief={}", stole, mobBarrier, thiefBarrier);
        h.assertTrue(stole && mobBarrier == 0 && thiefBarrier >= 300, "Barrier not moved: mob=" + mobBarrier + " thief=" + thiefBarrier);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void errorStealsResistancesAndTheyStopWorking(GameTestHelper h) {
        ServerPlayer error = beyonder(h, "error", 5);
        Zombie z = mobWithSkills(h, "tensura:physical_attack_nullification");
        ResourceLocation id = ResourceLocation.parse("tensura:physical_attack_nullification");
        ManasSkillInstance inst = SkillAPI.getSkillsFrom(z).getSkill(id).orElseThrow();
        boolean worksBefore = inst.getSkill().canInteractSkill(inst, z);
        boolean stole = com.mcslop.tensuralotm.link.PathwayCounters.stealDefence(error, z, 5, 9);
        boolean worksAfter = inst.getSkill().canInteractSkill(inst, z);
        boolean thiefHas = SkillAPI.getSkillsFrom(error).getSkill(id).isPresent();
        TensuraLotm.LOGGER.info("[test] resistance theft before={} stole={} after={} thiefHas={}", worksBefore, stole, worksAfter, thiefHas);
        h.assertTrue(worksBefore && stole && !worksAfter, "Nullification still works after theft");
        h.assertTrue(thiefHas, "Thief did not borrow the nullification");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void fooledBeingsDefencesAreFooled(GameTestHelper h) {
        bringHere(h, beyonder(h, "fool", 7), 3.5, 3.5);      // the pack's Does It Tick freezes creatures nobody is near
        Zombie z = mobWithSkills(h, "tensura:physical_attack_nullification", "tensura:self_regeneration");
        z.getData(ModAttachments.FOOLING_COMPONENT).setTicksRemaining(100);
        h.runAfterDelay(10, () -> TensuraLotm.LOGGER.info("[test] fooled mob: {} ticks old after 10, alive {}", z.tickCount, z.isAlive()));
        // the fooling takes hold on every 8th tick of its own, and a busy server may skip some of those
        h.startSequence().thenWaitUntil(() -> h.assertTrue(z.tickCount >= 9, "It has not lived long enough: " + z.tickCount)).thenExecute(() -> {
            var working = SkillAPI.getSkillsFrom(z).getLearnedSkills().stream()
                    .filter(inst -> inst.getSkill().canInteractSkill(inst, z)).map(inst -> String.valueOf(inst.getSkillId())).toList();
            h.assertTrue(working.isEmpty(), "A fooled mob's defences still work: " + working);
        }).thenSucceed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void foolHitsFoolTheBarrier(GameTestHelper h) {
        ServerPlayer fool = beyonder(h, "fool", 4);
        Zombie z = mobWithSkill(h, "tensura:danger_sense");
        var c = com.mcslop.tensuralotm.link.PathwayCounters.counter(
                de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.WIND, fool), z);
        h.assertTrue(c.barrier() >= 1f, "Fool Seq 4 hit does not fool barriers: " + c);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void doorSealsCoverResistances(GameTestHelper h) {
        ServerPlayer door = beyonder(h, "door", 2);
        Zombie z = mobWithSkills(h, "tensura:physical_attack_nullification");
        AbilityUtil.sealAllTargetAbilities(door, z, "sealed", 200);
        ManasSkillInstance inst = SkillAPI.getSkillsFrom(z).getSkill(ResourceLocation.parse("tensura:physical_attack_nullification")).orElseThrow();
        h.assertFalse(inst.getSkill().canInteractSkill(inst, z), "Door seal did not seal the nullification");
        h.succeed();
    }

    /** Report where the modpack's bosses (Not Enough Bosses, Nightmares...) stand on the power ladder. Runs only with them. */
    @Case(template = "empty", timeoutTicks = 200)
    public static void packBossesOnTheLadder(GameTestHelper h) {
        // Opt-in (-Dtensuralotm.bossReport=true): summoning every boss starts their fights and can stall the run.
        if (!Boolean.getBoolean("tensuralotm.bossReport")) { h.succeed(); return; }
        List<String> mods = List.of("tensura_neb", "trnightmare", "tensuramoreskills", "tensura_tno");
        List<LivingEntity> spawned = new java.util.ArrayList<>();
        for (var entry : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.entrySet()) {
            ResourceLocation key = entry.getKey().location();
            if (!mods.contains(key.getNamespace())) continue;
            try {
                // Spawn like /summon does (finalizeSpawn runs), so the mods set their EP as in a real game.
                var e = entry.getValue().spawn(h.getLevel(), h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1)),
                        net.minecraft.world.entity.MobSpawnType.COMMAND);
                if (!(e instanceof LivingEntity living)) { if (e != null) e.discard(); continue; }
                if (living instanceof net.minecraft.world.entity.Mob mob) mob.setNoAi(true);
                spawned.add(living);
            } catch (Throwable t) {
                TensuraLotm.LOGGER.info("[test] boss {} could not spawn: {}", key, t.toString());
            }
        }
        h.runAfterDelay(20, () -> {
            for (LivingEntity e : spawned) {
                var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                double shp = e.getAttribute(TensuraAttributes.MAX_SPIRITUAL_HEALTH) == null ? -1 : e.getAttributeValue(TensuraAttributes.MAX_SPIRITUAL_HEALTH);
                double dmg = e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) == null ? -1
                        : e.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                TensuraLotm.LOGGER.info("[test] boss {}: EP {} rank {} seq {} HP {} dmg {} SHP {}", key,
                        Math.round(com.mcslop.tensuralotm.link.PowerLadder.ep(e)),
                        String.format("%.2f", com.mcslop.tensuralotm.link.PowerLadder.rank(e)),
                        com.mcslop.tensuralotm.link.PowerLadder.equivalentSequence(e), Math.round(e.getMaxHealth()), dmg, shp);
                e.discard();
            }
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void grayFogRaceAwakensTheSeer(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        var race = com.mcslop.tensuralotm.race.GrayFogRaces.TRANSMIGRATOR.get();
        var pool = new io.github.manasmods.tensura.menu.ReincarnationMenu(0, p.getInventory(), p, false).getRacePool();
        h.assertTrue(pool.contains(race), "Transmigrator missing from the race menu: " + pool.size() + " races");
        var races = io.github.manasmods.manascore.race.api.RaceAPI.getRaceFrom(p);
        BeyonderData.clearBeyonderData(p); // a fresh soul: test players can come back with an earlier test's data
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer()); // castle left claimed by earlier runs
        h.assertTrue(races.setRace(race, false), "Could not become a Transmigrator");
        var plate = com.mcslop.tensuralotm.artifact.ArtifactItems.SILVER_PLATE.get();
        String castle = de.jakob.lotm.beyonders.sefirah.SefirahHandler.getClaimedSefirot(p);
        h.assertTrue(!BeyonderData.isBeyonder(p) && !"sefirah_castle".equals(castle), "A Transmigrator should wake with no powers and no castle, has " + castle);
        h.assertTrue(p.getInventory().countItem(plate) == 1 && !com.mcslop.tensuralotm.race.Transmigration.waits(p), "But with a silver plate, and be asked for a pathway");
        com.mcslop.tensuralotm.race.Transmigration.usePlate(p);
        castle = de.jakob.lotm.beyonders.sefirah.SefirahHandler.getClaimedSefirot(p);
        h.assertTrue("sefirah_castle".equals(castle), "The plate should lead to the Sefirah Castle, owns " + castle);
        BeyonderData.setBeyonder(p, "sun", 9, true, false, true, false, true, true);
        h.assertTrue(de.jakob.lotm.beyonders.sefirah.SefirahHandler.canOwnSefirot(p, "sefirah_castle"), "It should stay theirs on any pathway");
        BeyonderData.clearBeyonderData(p);
        BeyonderData.setBeyonder(p, "fool", 9, true, false, true, false, true, true);
        var instance = races.getRace().orElseThrow();
        var lord = com.mcslop.tensuralotm.race.GrayFogRaces.GRAY_FOG_LORD.get();
        float early = race.getEvolutionProgress(instance, p, lord);
        for (int seq = 8; seq >= 4; seq--) BeyonderData.setBeyonder(p, "fool", seq, true, false, true, false, true, true);
        float demigod = race.getEvolutionProgress(instance, p, lord);
        h.assertTrue(early < 1 && demigod >= 100, "Gray Fog Lord progress: Seq 9 " + early + ", Seq 4 " + demigod);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.unclaimSefirot(p); // free the castle for other tests
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void uniquenessCanBeGivenByCommand(GameTestHelper h) {
        var root = h.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("tensuralotm");
        h.assertTrue(root != null && root.getChild("uniqueness") != null, "/tensuralotm uniqueness is not registered");
        ServerPlayer first = beyonder(h, "door", 5);
        com.mcslop.tensuralotm.BridgeCommands.giveTo(first, "door", true);
        h.assertTrue(BeyonderData.getSequence(first) == 1 && com.mcslop.tensuralotm.skill.UniquenessSkill.holds(first, "door"),
                "ascend should make a Door Sequence 1 holding the Uniqueness, is Seq " + BeyonderData.getSequence(first));
        h.assertTrue(knows(first, "tensuralotm:door_uniqueness"), "Door Uniqueness skill not learned after the command");
        ServerPlayer second = beyonder(h, "door", 1);
        com.mcslop.tensuralotm.BridgeCommands.giveTo(second, "door", false);
        h.assertTrue(!com.mcslop.tensuralotm.skill.UniquenessSkill.holds(first, "door") && com.mcslop.tensuralotm.skill.UniquenessSkill.holds(second, "door"),
                "Giving the Uniqueness again should move it to the new holder");
        second.getData(ModAttachments.UNIQUENESS_COMPONENT).setHasUniqueness(false);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void lotmSpiritWorldFollowsTensuraSpiritualRules(GameTestHelper h) {
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                ResourceLocation.parse("lotmcraft:spirit_world"));
        var castle = com.mcslop.tensuralotm.link.CastleFogSync.CASTLE;
        h.assertTrue(io.github.manasmods.tensura.ability.SkillUtils.inSpiritualWorld(key), "LOTM's spirit world should count as a spiritual world");
        h.assertTrue(io.github.manasmods.tensura.ability.SkillUtils.inSpiritualWorld(castle), "The Sefirah Castle should count as a spiritual world");
        h.assertFalse(io.github.manasmods.tensura.ability.SkillUtils.inSpiritualWorld(net.minecraft.world.level.Level.OVERWORLD), "The overworld is no spiritual world");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void attendantAccommodatesCastleUniquenesses(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.canAccommodate(p, "error"), "A mortal must not accommodate a Uniqueness");
        com.mcslop.tensuralotm.BridgeCommands.giveTo(p, "fool", true);
        h.assertTrue(de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Attendant could not claim the Sefirah Castle");
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.canAccommodate(p, "error"), "An Attendant of Mysteries with the castle and the Fool Uniqueness should accommodate Error's");
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.canAccommodate(p, "sun"), "Only the castle's pathways (Fool, Error, Door) can be accommodated");
        com.mcslop.tensuralotm.link.LordOfMysteries.accommodate(p, "error");
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "error") && com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "fool"),
                "Should hold the Fool and Error Uniquenesses together");
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.anyoneAccommodated(h.getLevel().getServer(), "error"), "Error's Uniqueness must count as held (no second one may spawn)");
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.complete(p), "Without the door Uniqueness and two characteristics the formula is not complete");
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "error"), "reset should release Error's Uniqueness");
        p.getData(ModAttachments.UNIQUENESS_COMPONENT).setHasUniqueness(false);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100)
    public static void lordOfMysteriesReturns(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.link.LordOfMysteries.grant(p);
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "grant should make the player the Lord of Mysteries");
        h.assertTrue(BeyonderData.getSequence(p) == 0, "The Lord of Mysteries is Sequence 0, is " + BeyonderData.getSequence(p));
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.ownsCastle(p), "The Lord owns the Sefirah Castle");
        for (String w : com.mcslop.tensuralotm.link.LordOfMysteries.PATHWAYS) {
            h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, w), "The Lord holds the " + w + " Uniqueness");
        }
        h.assertTrue("lord_of_mysteries".equals(com.mcslop.tensuralotm.link.UniquenessLooks.shown(p)), "The Lord shows coat, gloves and cane together");
        PlayerLink.syncNow(p);
        h.assertTrue(SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.parse("tensuralotm:lord_of_mysteries")).isPresent(),
                "The Lord should hold the Lord of Mysteries skill");
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        PlayerLink.syncNow(p);
        h.assertFalse(SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.parse("tensuralotm:lord_of_mysteries")).isPresent(),
                "The Lord of Mysteries skill should leave with the title");
        p.getData(ModAttachments.UNIQUENESS_COMPONENT).setHasUniqueness(false);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    /** The Lord of Mysteries topples any boss: damage no resistance stops, and every authority runs. */
    @Case(template = "empty", timeoutTicks = 160, batch = "lord_of_mysteries_alone")
    public static void lordOfMysteriesTopplesBosses(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        p.teleportTo(at.x, at.y, at.z);                                        // to the test, away from the world spawn
        var server = h.getLevel().getServer();
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.link.LordOfMysteries.grant(p);
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "grant should make the player the Lord of Mysteries");
        var wardenA = h.spawn(net.minecraft.world.entity.EntityType.WARDEN, 4, 2, 4);
        var wardenB = h.spawn(net.minecraft.world.entity.EntityType.WARDEN, 6, 2, 2);
        alone(h, p, wardenA, wardenB);                                          // or a stray monster is banished in the Warden's place
        for (var w : List.of(wardenA, wardenB)) {
            w.setNoAi(true);
            w.setInvulnerable(true);                                            // a boss nothing ordinary can hurt
            h.assertTrue(com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.isBoss(w), "A Warden counts as a boss");
        }
        wardenA.hurt(h.getLevel().damageSources().playerAttack(p), 400);
        h.assertTrue(wardenA.getHealth() >= wardenA.getMaxHealth() - 1, "An invulnerable Warden ignores ordinary blows");
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.erase(wardenA, p, 0.6f, 300);
        h.assertFalse(wardenA.isAlive(), "The Lord's authority ignores resistance: the Warden should be dead, has " + wardenA.getHealth());
        // every authority, one after another, without error
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.sefirahCastle(p);
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.grafting(p);
        p.setXRot(-90);                                                          // at nobody: the wish is for the Lord
        h.assertTrue(LordWishes.grant(p, LordWishes.POWER) && LordWishes.favoured(p), "The last wish lends the Lord strength");
        h.assertTrue(LordWishes.grant(p, LordWishes.RESTORE) && !LordWishes.grant(p, LordWishes.RESTORE), "A wish is granted once, then it rests");
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.change(p);
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.marionettes(p);
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.sealSpiritWorld(p);
        h.assertTrue(com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.banish(p), "Banishment finds the Warden (alive " + wardenB.isAlive()
                + ", hp " + wardenB.getHealth() + ", dist " + wardenB.distanceTo(p) + ", foes " + com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 48) + ")");
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.star(p);
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.fogOfHistory(p);
        float before = p.getHealth();
        p.hurt(h.getLevel().damageSources().magic(), 1000);
        h.assertTrue(p.isAlive() && p.getHealth() >= before - 0.01f, "Within the manifested castle nothing reaches the Lord");
        h.runAfterDelay(90, () -> {
            h.assertFalse(wardenB.isAlive() && !wardenB.isRemoved(), "The second Warden should have fallen to the Lord's authorities, has " + wardenB.getHealth());
            com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
            p.getData(ModAttachments.UNIQUENESS_COMPONENT).setHasUniqueness(false);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
            BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
    }

    /** The road a player takes in survival: LOTM's apotheosis as a Fool, then Error's and Door's Uniqueness items and
     * Sequence 1 characteristics in the inventory, the Sefirah Castle owned. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void lordOfMysteriesAfterApotheosis(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        var server = h.getLevel().getServer();
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.BridgeCommands.giveTo(p, "fool", true);
        h.assertTrue(de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the Sefirah Castle");
        // LOTM's apotheosis: Sequence 0, and its Uniqueness record cleared
        BeyonderData.setBeyonder(p, "fool", 0, true, false, true, false, true, true); // (earlier tests' Sequence 0s fill LOTM's slot)
        var comp = p.getData(ModAttachments.UNIQUENESS_COMPONENT);
        comp.setHasUniqueness(false);
        comp.setUniquenessPathway("");
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "fool"), "The Fool's Sequence 0 carries the Fool's Uniqueness within");
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.ownsCastle(p), "Apotheosis must not cost the castle");
        com.mcslop.tensuralotm.link.LordOfMysteries.check(p);
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "Without the other two Uniquenesses there is no Lord yet");
        p.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.ERROR_UNIQUENESS.get()));
        p.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.DOOR_UNIQUENESS.get()));
        for (String w : List.of("fool", "error", "door")) {
            var item = de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler.selectCharacteristicOfPathwayAndSequence(w, 1);
            h.assertTrue(item != null, "No Sequence 1 characteristic for " + w);
            p.getInventory().add(new net.minecraft.world.item.ItemStack(item, 2));
        }
        com.mcslop.tensuralotm.link.LordOfMysteries.check(p);
        h.assertFalse(com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "The Door of Light comes first");
        h.assertTrue(com.mcslop.tensuralotm.link.BehindTheDoor.waits(p), "The Door should wait for them: " + com.mcslop.tensuralotm.link.LordOfMysteries.describe(p).getString());
        com.mcslop.tensuralotm.link.LordOfMysteries.ascend(p);
        h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "Should have become the Lord of Mysteries: "
                + com.mcslop.tensuralotm.link.LordOfMysteries.describe(p).getString());
        h.assertTrue(BeyonderData.getSequence(p) == 0 && BeyonderData.getPathway(p).equals("fool"), "The Lord stays the Fool's Sequence 0");
        for (String w : com.mcslop.tensuralotm.link.LordOfMysteries.PATHWAYS) {
            h.assertTrue(com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, w), "The Lord holds the " + w + " Uniqueness");
        }
        int errorLeft = 0, doorLeft = 0, uniquenessItems = 0;
        for (var stack : p.getInventory().items) {
            if (stack.getItem() instanceof de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem c) {
                if (c.getPathway().equals("error")) errorLeft += stack.getCount();
                if (c.getPathway().equals("door")) doorLeft += stack.getCount();
            }
            if (stack.getItem() instanceof de.jakob.lotm.item.custom.UniquenessItem) uniquenessItems += stack.getCount();
        }
        h.assertTrue(errorLeft == 1 && doorLeft == 1, "One Worm of Time and one Key of Stars are consumed, left " + errorLeft + "/" + doorLeft);
        h.assertTrue(uniquenessItems == 0, "The Uniqueness items are taken in");
        PlayerLink.syncNow(p);
        h.assertTrue(SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.parse("tensuralotm:lord_of_mysteries")).isPresent(),
                "The Lord should hold the Lord of Mysteries skill");
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        PlayerLink.syncNow(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    /** The dream behind the Door, dreamt a few hundred times: who stands still is lost, who runs for the lights mostly wakes. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void dreamBehindTheDoor(GameTestHelper h) {
        h.assertTrue(dreams(0, 0, 0, 60) == 0, "Whoever stands still must slip away");
        int walk = dreams(0.216, 0.5, 0, 200), run = dreams(0.28, 0.5, 0, 200), astray = dreams(0.28, 1.2, 0, 200), believed = dreams(0.28, 1.2, 0.5f, 200);
        TensuraLotm.LOGGER.info("[test] dreams woken from, of 200: walking {}, sprinting {}, often astray {}, the same with believers {}", walk, run, astray, believed);
        h.assertTrue(run >= 120, "A sprinter should mostly wake: " + run);
        h.assertTrue(believed > astray, "Believers must help: " + believed + " against " + astray);
        h.assertTrue(walk < run, "It should not be a walk: " + walk);
        h.succeed();
    }

    /** Runs for the nearest light, loses the way in the fog now and then, and sidesteps the one that hunts them, as a player would. */
    private static int dreams(double pace, double astray, float held, int times) {
        int woken = 0;
        for (int n = 0; n < times; n++) {
            var d = new com.mcslop.tensuralotm.link.BehindTheDoor.Dream(net.minecraft.util.RandomSource.create(1000 + n), 1);
            var at = new net.minecraft.world.phys.Vec3(-9, com.mcslop.tensuralotm.link.BehindTheDoor.FLOOR, 0.5);
            var random = net.minecraft.util.RandomSource.create(n);
            int how = 0, lost = 0;
            double turn = 0;
            for (int i = 0; i < 20000 && how == 0; i++) {
                var way = d.goal(at).subtract(at).multiply(1, 0, 1).normalize();
                if (lost > 0) {
                    lost--;
                    way = new net.minecraft.world.phys.Vec3(Math.cos(turn), 0, Math.sin(turn));
                } else if (random.nextDouble() < astray / 60) {
                    lost = 60;
                    turn = random.nextDouble() * Math.PI * 2;
                }
                var from = at.subtract(d.shade).multiply(1, 0, 1);
                if (from.length() < 6) way = way.add(from.normalize().scale(1.1)).normalize();
                if (pace > 0) at = at.add(way.scale(pace));
                how = d.step(at, held);
            }
            if (how == com.mcslop.tensuralotm.link.BehindTheDoor.WAKES) woken++;
        }
        return woken;
    }

    /** Through the Door of Light: asleep without powers, lost once, then woken as the Lord of Mysteries while time stands still. */
    @Case(template = "empty", timeoutTicks = 600, batch = "behind_the_door")
    public static void throughTheDoorOfLight(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h, "door-dreamer");
        var server = h.getLevel().getServer();
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.BridgeCommands.giveTo(p, "fool", true);
        check(h, de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the Sefirah Castle");
        for (var item : List.of(de.jakob.lotm.item.ModItems.ERROR_UNIQUENESS.get(), de.jakob.lotm.item.ModItems.DOOR_UNIQUENESS.get())) p.getInventory().add(new net.minecraft.world.item.ItemStack(item));
        for (String w : List.of("error", "door")) {
            p.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler.selectCharacteristicOfPathwayAndSequence(w, 1)));
        }
        com.mcslop.tensuralotm.link.LordOfMysteries.check(p);
        check(h, !com.mcslop.tensuralotm.link.BehindTheDoor.waits(p), "The Door waits for nobody below Sequence 0");
        BeyonderData.setBeyonder(p, "fool", 0, true, false, true, false, true, true);
        com.mcslop.tensuralotm.link.LordOfMysteries.check(p);
        check(h, com.mcslop.tensuralotm.link.BehindTheDoor.waits(p), "The Door should wait: " + com.mcslop.tensuralotm.link.LordOfMysteries.describe(p).getString());

        var castle = world(server, com.mcslop.tensuralotm.link.CastleFogSync.CASTLE);
        world(server, com.mcslop.tensuralotm.link.BehindTheDoor.WORLD);
        var door = com.mcslop.tensuralotm.link.CastleDivination.DOOR;
        p.teleportTo(castle, door.x - 5, -60, door.z, 90, 0);
        check(h, com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p), "The Door should open");
        check(h, p.level().dimension() == com.mcslop.tensuralotm.link.BehindTheDoor.WORLD && com.mcslop.tensuralotm.link.BehindTheDoor.asleep(p), "Should be asleep behind the Door, is in " + p.level().dimension().location());
        check(h, p.level().getBlockState(net.minecraft.core.BlockPos.containing(-9, 0, 0)).is(net.minecraft.world.level.block.Blocks.BLACK_CONCRETE), "There should be a floor");
        check(h, de.jakob.lotm.util.BeyonderData.getSequence(p) == 0 && p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).isAbilityUsageDisabled(), "Nobody has powers in the dream");
        check(h, Math.abs(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - 0.1) < 0.003,
                "Everyone walks alike, speed " + p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        float life = p.getHealth();
        p.hurt(p.damageSources().magic(), 5);
        check(h, p.getHealth() == life, "Nothing can hurt the body of a dreamer");

        // standing still: they slip away
        Runnable tick = () -> com.mcslop.tensuralotm.link.BehindTheDoor.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        for (int i = 0; i < 3000 && com.mcslop.tensuralotm.link.BehindTheDoor.asleep(p); i++) tick.run();
        check(h, !com.mcslop.tensuralotm.link.BehindTheDoor.asleep(p) && p.level().dimension() == com.mcslop.tensuralotm.link.CastleFogSync.CASTLE, "Should have woken in the castle, is in " + p.level().dimension().location());
        check(h, !com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p) && com.mcslop.tensuralotm.link.BehindTheDoor.waits(p), "Nothing may be used up by losing");
        check(h, p.getData(ModAttachments.SANITY_COMPONENT).getSanity() < 0.9f, "It should cost sanity");
        check(h, !com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p), "The Door should rest");

        // again, and this time through all nine lights
        p.getPersistentData().remove("tensuralotm_door_dream");
        check(h, com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p), "The Door should open again");
        for (int i = 0; i < 400 && com.mcslop.tensuralotm.link.BehindTheDoor.asleep(p); i++) {
            var goal = com.mcslop.tensuralotm.link.BehindTheDoor.goal(p);
            p.moveTo(goal.x, com.mcslop.tensuralotm.link.BehindTheDoor.FLOOR, goal.z, 0, 0);
            tick.run();
        }
        check(h, !com.mcslop.tensuralotm.link.BehindTheDoor.asleep(p) && p.level() == castle, "Should have woken in the castle, is in " + p.level().dimension().location());
        check(h, !com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "They rise a moment later");
        boolean[] stood = {false};
        h.onEachTick(() -> {
            if (p.isRemoved()) return;
            tick.run();
            if (com.mcslop.tensuralotm.link.BehindTheDoor.timeStandsStill()) stood[0] = server.tickRateManager().isFrozen();
        });
        h.runAfterDelay(200, () -> {
            check(h, com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "Should have become the Lord of Mysteries: " + com.mcslop.tensuralotm.link.LordOfMysteries.describe(p).getString());
            check(h, stood[0], "Time should have stood still");
            check(h, !server.tickRateManager().isFrozen() && !com.mcslop.tensuralotm.link.BehindTheDoor.timeStandsStill(), "Time should go on again");
            com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
            BeyonderData.clearBeyonderData(p);
            PlayerLink.syncNow(p);
            h.succeed();
        });
    }

    /** The Door behind the Lord drags an enemy in from the front, past the Lord, before any starlight falls on it. */
    @Case(template = "empty", timeoutTicks = 200, batch = "door_in_battle")
    public static void theDoorDragsEnemiesIn(GameTestHelper h) {
        dragged(h, 0);
    }

    /** Whoever the Lord stands in the way of passes them on one side or the other. */
    @Case(template = "empty", timeoutTicks = 200, batch = "the_door_other_side")
    public static void theDoorDragsEnemiesInOnTheOtherSide(GameTestHelper h) {
        dragged(h, 1);
    }

    private static void dragged(GameTestHelper h, int side) {
        room(h);
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "door-lord"), 2.5, 2.5);
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.link.LordOfMysteries.grant(p);
        p.setYRot(0);
        p.setYBodyRot(0);
        Zombie one = EntityType.HUSK.create(h.getLevel());
        Zombie foe = one.getId() % 2 == side ? one : EntityType.HUSK.create(h.getLevel());
        check(h, foe.getId() % 2 == side, "It should pass on side " + side);
        foe.moveTo(p.getX(), p.getY(), p.getZ() + 9, 180, 0);
        foe.setPersistenceRequired();
        h.getLevel().addFreshEntity(foe);
        foe.setTarget(p);
        alone(h, p, foe);
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.sefirahCastle(p);
        double[] last = {9};
        int[] clock = {1000};
        h.onEachTick(() -> {
            if (p.isRemoved() || !foe.isAlive()) return;
            last[0] = foe.getZ() - p.getZ();
            p.tickCount = clock[0]++;                                            // the server may count for this player too
            p.setYBodyRot(0);
            com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        });
        h.runAfterDelay(90, () -> {
            TensuraLotm.LOGGER.info("[test] the Door in battle: last seen {} in front of the Lord", last[0]);
            check(h, !foe.isAlive(), "Should have been dragged into the Door, is " + last[0] + " in front of the Lord");
            check(h, last[0] < -3, "Should have gone through the Door behind the Lord, vanished at " + last[0]);
            com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", p.server);
            BeyonderData.clearBeyonderData(p);
            PlayerLink.syncNow(p);
            h.succeed();
        });
    }

    /** Sends away every creature but these two: pack mods put their own into the test world, and one of them may be a nearer boss. */
    private static void alone(GameTestHelper h, ServerPlayer p, LivingEntity... kept) {
        for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(400))) {
            if (List.of(kept).contains(e)) continue;
            TensuraLotm.LOGGER.info("[test] sent away: {} at {}", e.getType().toShortString(), e.position());
            e.discard();
        }
    }

    /** The pack mods meet the Beyonder world: Nightmare affinities and weapons, boss characteristics, crystals that feed artifacts, Arrodes. */
    @Case(template = "empty", timeoutTicks = 100, batch = "pack_mods")
    public static void packModsMeetTheBeyonderWorld(GameTestHelper h) {
        java.util.function.Function<String, String> kin = id -> com.mcslop.tensuralotm.compat.NightmareLink.affinity(ResourceLocation.parse(id));
        h.assertTrue("abyss".equals(kin.apply("trnightmare:demon_king")) && "mother".equals(kin.apply("trnightmare:fairy_princess"))
                        && "twilight_giant".equals(kin.apply("trnightmare:giant_king")) && "visionary".equals(kin.apply("trnightmare:origin_dragon"))
                        && kin.apply("tensura:human") == null,
                "Nightmare affinities: " + kin.apply("trnightmare:demon_king") + "/" + kin.apply("trnightmare:fairy_princess") + "/"
                        + kin.apply("trnightmare:giant_king") + "/" + kin.apply("trnightmare:origin_dragon"));

        // A Nightmare weapon takes its price from a Sequence 8 Clown
        ServerPlayer p = beyonder(h, "fool", 8);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, java.util.Set.of(), 0, 0);
        BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        float spirit = BeyonderData.getSpirituality(p);
        com.mcslop.tensuralotm.compat.NightmareLink.pay(p, com.mcslop.tensuralotm.compat.NightmareLink.ARTIFACTS.get("trnightmare:divine_axe_rhitta"));
        float sanity = p.getData(ModAttachments.SANITY_COMPONENT).getSanity();
        h.assertTrue(BeyonderData.getSpirituality(p) < spirit && sanity < 1f,
                "Rhitta should drain: spirituality " + spirit + " -> " + BeyonderData.getSpirituality(p) + ", sanity " + sanity);

        // Bosses carry characteristics that fit their nature
        java.util.function.Function<String, String> nature = id -> com.mcslop.tensuralotm.compat.BossCharacteristics.natureOf(ResourceLocation.parse(id));
        h.assertTrue("abyss".equals(nature.apply("tensura:orc_disaster")) && "red_priest".equals(nature.apply("tensura:ifrit"))
                        && "sun".equals(nature.apply("tensura:hinata_sakaguchi")) && "tyrant".equals(nature.apply("tensura:charybdis"))
                        && "darkness".equals(nature.apply("tensura:luminous")),
                "Boss natures: " + nature.apply("tensura:orc_disaster") + "/" + nature.apply("tensura:ifrit") + "/"
                        + nature.apply("tensura:hinata_sakaguchi") + "/" + nature.apply("tensura:charybdis") + "/" + nature.apply("tensura:luminous"));
        h.assertTrue(com.mcslop.tensuralotm.compat.BossCharacteristics.sequenceFor(2500, true) == 2
                && com.mcslop.tensuralotm.compat.BossCharacteristics.sequenceFor(100, false) == 7, "Characteristic Sequences follow strength");
        net.minecraft.world.entity.monster.warden.Warden warden = h.spawn(EntityType.WARDEN, 6, 2, 6);
        warden.setInvulnerable(true);
        warden.setNoAi(true);
        var characteristic = com.mcslop.tensuralotm.compat.BossCharacteristics.characteristicFor(warden);
        h.assertTrue(characteristic.getItem() instanceof de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem,
                "A boss should carry a characteristic, got " + characteristic);

        // A magic crystal mends a sealed artifact
        var crystal = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse("tensura:high_quality_magic_crystal")));
        h.assertTrue(com.mcslop.tensuralotm.compat.CoreFeeding.value(crystal) == 8, "A high quality crystal holds 8");
        var artifact = new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.SEALED_ARTIFACT.get());
        artifact.set(de.jakob.lotm.data.ModDataComponents.SEALED_ARTIFACT_DATA, new de.jakob.lotm.beyonders.artifacts.SealedArtifactData(
                "door", 5, java.util.List.of(), de.jakob.lotm.beyonders.artifacts.NegativeEffect.createDefault()));
        artifact.set(de.jakob.lotm.data.ModDataComponents.SEALED_ARTIFACT_DURABILITY, 10);
        var mended = com.mcslop.tensuralotm.compat.CoreFeeding.feed(p, artifact, crystal, 8);
        int durability = de.jakob.lotm.beyonders.artifacts.ArtifactDurability.get(artifact);
        h.assertTrue(mended != null && durability == 210, "The crystal should mend 10 -> 210, is " + durability);

        if (net.neoforged.fml.ModList.get().isLoaded("lotmmi")) {
            alone(h, p, warden);
            String answers = LotmmiTestSupport.packAnswers(p, warden, crystal);
            TensuraLotm.LOGGER.info("[test] Arrodes and Creeping Hunger: {}", answers);
            h.assertTrue(answers.equals("ok"), "Arrodes and Creeping Hunger:" + answers);
        }
        warden.discard();
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    // ---- losing control ---------------------------------------------------------------------------------------------
    private static ServerPlayer bringHere(GameTestHelper h, ServerPlayer p, double x, double z) {
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(x, 2, z));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, java.util.Set.of(), 0, 0);
        return p;
    }

    /** A test only keeps its own chunk running, and whoever walks out of it freezes. This keeps the ones around it running too. */
    private static void room(GameTestHelper h) {
        var at = new net.minecraft.world.level.ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) h.getLevel().setChunkForced(at.x + x, at.z + z, true);
    }

    private static List<com.mcslop.tensuralotm.lostcontrol.LostControlEntity> lostOnes(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(com.mcslop.tensuralotm.lostcontrol.LostControlEntity.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(24));
    }

    private static long characteristics(GameTestHelper h, String pathway, int sequence) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(h.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(24)).stream()
                .filter(i -> i.isAlive() && i.getItem().getItem() instanceof de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem c
                        && c.getPathway().equals(pathway) && c.getSequence() == sequence).count();
    }

    private static void loseControl(net.minecraft.world.entity.LivingEntity e) {
        BridgeConfig.CUTSCENES.set(false);                  // nobody is there to watch, so it rises as fast as ever
        slay(e, de.jakob.lotm.damage.ModDamageTypes.source(e.level(), de.jakob.lotm.damage.ModDamageTypes.LOOSING_CONTROL));
    }

    /** Straight to the end, as LOTM's corruption does it: a player who has just joined cannot be hurt for three seconds. */
    private static void slay(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.damagesource.DamageSource source) {
        e.setHealth(0f);
        e.die(source);
    }

    /** The body gets up with the rank's strength and EP, holds the one characteristic, and gives it back when it falls. */
    @Case(template = "empty", timeoutTicks = 4000, batch = "lost_control_player")
    public static void losingControlMakesABoss(GameTestHelper h) {
        room(h);
        // the chunk may take a while before it shows who is in it
        h.startSequence().thenWaitUntil(() -> h.assertTrue(h.getLevel().isPositionEntityTicking(h.absolutePos(new net.minecraft.core.BlockPos(3, 2, 3))), "Not loaded yet")).thenExecute(() -> loseAndRise(h));
    }

    private static void loseAndRise(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 7), 3.5, 3.5);
        loseControl(p);
        check(h, p.isDeadOrDying(), "Losing control still kills");
        var lost = lostOnes(h);
        check(h, lost.size() == 1, "One monster should rise, there are " + lost.size() + ", difficulty " + h.getLevel().getDifficulty() + ", config " + BridgeConfig.LOST_CONTROL_BOSS.get() + ", player " + p + " mode " + p.gameMode.getGameModeForPlayer() + ", health " + p.getHealth() + ", beyonder " + BeyonderData.isBeyonder(p) + ", near " + h.getLevel().getEntities(p, p.getBoundingBox().inflate(60)));
        var boss = lost.getFirst();
        check(h, BeyonderData.getPathway(boss).equals("fool") && BeyonderData.getSequence(boss) == 7
                && boss.victim().equals(p.getGameProfile().getName()), "It should be the Sequence 7 Fool who fell, is "
                + BeyonderData.getPathway(boss) + " " + BeyonderData.getSequence(boss) + " " + boss.victim());
        check(h, boss.characteristic().getItem() instanceof de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem c
                && c.getSequence() == 7 && c.getPathway().equals("fool"), "It should hold the characteristic, holds " + boss.characteristic());
        check(h, characteristics(h, "fool", 7) == 0, "The body must not drop the characteristic as well");
        h.runAfterDelay(5, () -> {
            if (boss.tickCount == 0) boss.tick();
            check(h, boss.rising() && !boss.hurt(h.getLevel().damageSources().generic(), 50), "While it rises it cannot be hurt");
            double ep = TensuraStorages.getExistenceFrom(boss).getEP();
            check(h, ep == com.mcslop.tensuralotm.link.PowerLadder.epOfSequence(7, false), "EP of a Sequence 7 expected, is " + ep);
            check(h, boss.getMaxHealth() >= 170, "A boss's health expected, is " + boss.getMaxHealth());
        });
        h.runAfterDelay(80, () -> {
            for (int i = 0; i < 70 && boss.rising(); i++) boss.tick();           // the pack pauses whatever has no player near
            check(h, !boss.rising() && boss.isAlive(), "It should stand by now");
            // saved and loaded it is still itself
            var copy = new com.mcslop.tensuralotm.lostcontrol.LostControlEntity(com.mcslop.tensuralotm.lostcontrol.LostControl.LOST_CONTROL.get(), h.getLevel());
            copy.load(boss.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            check(h, copy.victim().equals(boss.victim()) && !copy.rising()
                    && net.minecraft.world.item.ItemStack.matches(copy.characteristic(), boss.characteristic()), "A reload must not lose anything");
            double ep = TensuraStorages.getExistenceFrom(boss).getEP();
            double rank = com.mcslop.tensuralotm.link.PowerLadder.epOfSequence(7, false);      // its capacity: what it has left of it goes down as it casts, and a kill adds a little
            double room = io.github.manasmods.tensura.util.EnergyHelper.getBaseMaxEP(boss);
            check(h, room >= rank && room < rank * 1.05 && ep > rank * 0.5, "It should keep its EP, has " + ep + " of " + room);
            boss.kill();
            check(h, characteristics(h, "fool", 7) == 1, "Its fall should leave exactly one characteristic, left " + characteristics(h, "fool", 7));
            check(h, lostOnes(h).stream().noneMatch(net.minecraft.world.entity.LivingEntity::isAlive), "A monster does not lose control again");
            BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
    }

    /** The highest Sequences cheat death in LOTM; what lost control does not, however it is killed. */
    @Case(template = "empty", timeoutTicks = 40, batch = "lost_control_gods")
    public static void aLostGodCanBePutDown(GameTestHelper h) {
        for (String pathway : List.of("sun", "darkness", "demoness", "death", "fool", "door", "abyss")) {
            for (int seq = 0; seq <= 1; seq++) {
                var god = new com.mcslop.tensuralotm.lostcontrol.LostControlEntity(h.getLevel(), pathway, seq,
                        com.mcslop.tensuralotm.lostcontrol.LostControlEntity.FACELESS);
                god.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 3.5)));
                h.getLevel().addFreshEntity(god);
                for (int i = 0; i < 170; i++) god.tick();
                h.assertTrue(!god.rising() && god.characteristic().isEmpty() == (seq == 0),          // LOTM has no item for a Sequence 0
                        "Sequence " + seq + " of " + pathway + " should stand and hold its characteristic: rising " + god.rising() + ", ticks " + god.tickCount + ", holds " + god.characteristic()
                        + ", pathway " + BeyonderData.getPathway(god) + " " + BeyonderData.getSequence(god) + ", health " + god.getHealth());
                god.setHealth(0f);
                god.die(h.getLevel().damageSources().generic());
                h.assertTrue(god.isDeadOrDying() && god.characteristic().isEmpty(), "Sequence " + seq + " of " + pathway + " should stay dead, has " + god.getHealth());
                god.discard();
            }
        }
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(24)).forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    /** A true god is the one Sequence 0 LOTM allows; their own monster must not be turned away for it. */
    @Case(template = "empty", timeoutTicks = 4000, batch = "lost_control_true_god")
    public static void aTrueGodLosesControlToo(GameTestHelper h) {
        room(h);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(h.getLevel().isPositionEntityTicking(h.absolutePos(new net.minecraft.core.BlockPos(3, 2, 3))), "Not loaded yet")).thenExecute(() -> {
            ServerPlayer p = bringHere(h, beyonder(h, "sun", 0), 3.5, 3.5);
            BeyonderData.playerMap.put(p);
            check(h, !BeyonderData.playerMap.check("sun", 0), "LOTM should count the god");
            // (LOTM lets a god cheat death a time or two, so straight to what follows when nothing saves them any more)
            com.mcslop.tensuralotm.lostcontrol.LostControl.rise(h.getLevel(), p, "sun", 0);
            var lost = lostOnes(h);
            check(h, lost.size() == 1 && BeyonderData.getSequence(lost.getFirst()) == 0, "The god's monster should rise: " + lost);
            lost.forEach(net.minecraft.world.entity.Entity::discard);
            BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
    }

    /** Other deaths leave a body; no sanity, a first potion gone wrong and an NPC's broken mind leave a monster. */
    @Case(template = "empty", timeoutTicks = 100, batch = "lost_control_causes")
    public static void whatCountsAsLosingControl(GameTestHelper h) {
        BridgeConfig.CUTSCENES.set(false);
        ServerPlayer slain = bringHere(h, beyonder(h, "sun", 8), 2.5, 2.5);
        lostOnes(h).forEach(net.minecraft.world.entity.Entity::discard);                          // left over from another test
        slain.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        slay(slain, h.getLevel().damageSources().generic());
        check(h, slain.isDeadOrDying() && lostOnes(h).isEmpty(), "An ordinary death makes no monster: health " + slain.getHealth() + ", sanity " + slain.getData(ModAttachments.SANITY_COMPONENT).getSanity() + ", " + lostOnes(h));
        boolean graves = net.neoforged.fml.ModList.get().isLoaded("yigd");      // the body's things wait in a grave there
        check(h, graves || characteristics(h, "sun", 8) == 1, "An ordinary death leaves the characteristic to the body");

        ServerPlayer mad = bringHere(h, beyonder(h, "darkness", 4), 2.5, 2.5);
        mad.getData(ModAttachments.SANITY_COMPONENT).setSanity(0f);
        mad.kill();
        var lost = lostOnes(h);
        check(h, lost.size() == 1 && BeyonderData.getSequence(lost.getFirst()) == 4, "No sanity left should make a monster");
        var demigod = lost.getFirst();

        ServerPlayer mortal = bringHere(h, mockSurvivalPlayer(h), 4.5, 4.5);
        BeyonderData.clearBeyonderData(mortal);
        loseControl(mortal);
        check(h, lostOnes(h).size() == 1, "Someone with no pathway has nothing to turn into");
        ServerPlayer drinker = bringHere(h, mockSurvivalPlayer(h), 4.5, 4.5);
        BeyonderData.clearBeyonderData(drinker);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new de.jakob.lotm.events.custom.StartAdvanceSequencePathwayEvent(drinker, 9, "door", 1.0, 100));
        loseControl(drinker);
        var apprentice = lostOnes(h).stream().filter(l -> l != demigod).findFirst().orElse(null);
        check(h, apprentice != null && BeyonderData.getPathway(apprentice).equals("door") && !apprentice.characteristic().isEmpty(),
                "A first potion gone wrong should make a monster of that pathway");
        apprentice.discard();

        double chance = com.mcslop.tensuralotm.BridgeConfig.LOST_CONTROL_NPC_CHANCE.get();
        com.mcslop.tensuralotm.BridgeConfig.LOST_CONTROL_NPC_CHANCE.set(1.0);
        var npc = new de.jakob.lotm.entity.custom.BeyonderNPCEntity(de.jakob.lotm.entity.ModEntities.BEYONDER_NPC.get(), h.getLevel(),
                false, "mage", "tyrant", 8, false, false);
        npc.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(5.5, 2, 2.5)));
        h.getLevel().addFreshEntity(npc);
        loseControl(npc);
        com.mcslop.tensuralotm.BridgeConfig.LOST_CONTROL_NPC_CHANCE.set(chance);
        var sailor = lostOnes(h).stream().filter(l -> l != demigod && l.isAlive()).findFirst().orElse(null);
        check(h, sailor != null && sailor.getSkinName().equals("mage") && !sailor.characteristic().isEmpty()
                && characteristics(h, "tyrant", 8) == 0, "A Beyonder NPC should turn too, and keep its looks and its characteristic");
        sailor.discard();

        h.runAfterDelay(70, () -> {
            for (int i = 0; i < 70 && demigod.rising(); i++) demigod.tick();     // the pack pauses whatever has no player near
            check(h, demigod.form().equals("darkness") && demigod.showsForm(), "A demigod takes its pathway's creature form, has '" + demigod.form() + "', ticks " + demigod.tickCount
                    + ", rising " + demigod.rising() + ", removed " + demigod.getRemovalReason() + ", seq " + BeyonderData.getSequence(demigod));
            check(h, com.mcslop.tensuralotm.compat.NightmareLink.unholy(demigod), "Silver should bite it");
            ServerPlayer near = bringHere(h, beyonder(h, "door", 7), 4.5, 2.5); // (the Sun pathway is immune to horror)
            near.setInvulnerable(false);          // Tensura shields a player until they have been born
            near.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
            demigod.shriek(h.getLevel());
            float sanity = near.getData(ModAttachments.SANITY_COMPONENT).getSanity();
            check(h, sanity < 1f && sanity > 0.5f, "Its shriek should shake the mind, not break it: " + sanity);
            demigod.discard();
            for (ServerPlayer p : List.of(slain, mad, drinker, near)) BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
    }

    private static double micros(int rounds, Runnable work) {
        for (int i = 0; i < rounds / 4; i++) work.run();       // warm up
        long best = Long.MAX_VALUE;
        for (int k = 0; k < 3; k++) {
            long t = System.nanoTime();
            for (int i = 0; i < rounds; i++) work.run();
            best = Math.min(best, System.nanoTime() - t);
        }
        return best / 1000.0 / rounds;
    }

    /** The artifact wheel's entries, as its packets bring them: spells, bottle and drug, for things held or only carried. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void artifactWheelActs(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "sun", 5), 2.5, 2.5);
        p.getInventory().clearContent();
        var brooch = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_BROOCH.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, brooch);
        for (var spell : com.mcslop.tensuralotm.artifact.SunBroochItem.Spell.values()) {
            com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "brooch_spell", spell.name());
            check(h, com.mcslop.tensuralotm.artifact.SunBroochItem.spell(brooch) == spell, "The wheel should set the brooch to " + spell);
        }
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "brooch_spell", "NO_SUCH_SPELL");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "brooch_spell", "HOLY_OATH");                  // no brooch, no spell
        p.getInventory().setItem(12, brooch);
        float before = BeyonderData.getSpirituality(p);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "brooch_spell", "HOLY_LIGHT");
        check(h, BeyonderData.getSpirituality(p) < before, "Carried, the brooch should cast the spell at once");

        var bottle = new net.minecraft.world.item.ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.POISON_BOTTLE.get());
        p.getInventory().setItem(13, bottle);
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "bottle_open", "");
        check(h, com.mcslop.tensuralotm.artifact.PoisonBottleItem.isOpen(p.getInventory().getItem(13)), "The wheel should open a carried bottle");
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "bottle_open", "");
        check(h, !com.mcslop.tensuralotm.artifact.PoisonBottleItem.isOpen(p.getInventory().getItem(13)), "And close it again");
        p.getInventory().setItem(14, net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
        com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, "bottle_drug", "");
        boolean drug = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var contents = p.getInventory().getItem(i).get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
            if (contents != null) for (var e : contents.getAllEffects()) drug |= e.is(com.mcslop.tensuralotm.artifact.ArtifactItems.PROPHYLAXIS);
        }
        check(h, drug, "The wheel should steep the bottle in the water carried");
        p.getInventory().clearContent();
        for (String act : List.of("bottle_open", "bottle_drug")) com.mcslop.tensuralotm.artifact.ArtifactNet.act(p, act, "");
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    /** Every power the bridge made is played once, effects and all, and the guide can be crafted. */
    @Case(template = "empty", timeoutTicks = 200, batch = "show")
    public static void everyPowerShows(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 2.5, 2.5);
        for (String pathway : com.mcslop.tensuralotm.skill.UniquenessSkill.PATHWAYS) {
            Zombie z = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
            z.setNoAi(true);
            z.setTarget(p);
            check(h, com.mcslop.tensuralotm.skill.UniquenessSkill.authority(p, pathway, 1), pathway + " should have an authority");
            check(h, com.mcslop.tensuralotm.skill.UniquenessSkill.godhood(p, pathway, 1), pathway + " should have godhood");
            z.discard();
        }
        int switched = 0;
        for (var skill : BridgeSkills.sefirah()) {
            var instance = skill.createDefaultInstance();
            if (!skill.canBeToggled(instance, p)) continue;
            instance.onToggleOn(p);
            instance.onToggleOff(p);
            switched++;
        }
        for (var skill : BridgeSkills.passiveList()) {
            var instance = skill.createDefaultInstance();
            instance.onToggleOn(p);
            instance.onToggleOff(p);
            switched++;
        }
        check(h, switched > 10, "The veil and the passives should switch: " + switched);
        com.mcslop.tensuralotm.skill.SkillFx.awakening(p, true);
        com.mcslop.tensuralotm.skill.SkillFx.awakening(p, false);
        for (int tier = 0; tier < 3; tier++) com.mcslop.tensuralotm.skill.SkillFx.grayFog(p, tier);
        com.mcslop.tensuralotm.skill.SkillFx.devour(p, "fool");
        com.mcslop.tensuralotm.skill.SkillFx.follower(p);
        check(h, h.getLevel().getServer().getRecipeManager().byKey(TensuraLotm.id("guidebook")).isPresent(), "The guidebook should have a recipe");
        h.runAfterDelay(60, () -> {                                      // what comes later than the press must run as well
            BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
    }

    private static String said(java.util.List<net.minecraft.network.chat.Component> lines) {
        return String.join(" | ", lines.stream().map(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc ? tc.getKey().replace("tensuralotm.divination.", "") : c.getString()).toList());
    }

    /** The castle's divination: only its owner, only inside; into the world they left; about far more than LOTM's own. */
    @Case(template = "empty", timeoutTicks = 1200, batch = "divination")
    public static void divinationAboveTheGrayFog(GameTestHelper h) {
        var server = h.getLevel().getServer();
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 2.5, 2.5);
        var left = p.blockPosition();
        check(h, de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the castle");
        PlayerLink.syncNow(p);
        check(h, knows(p, "tensuralotm:gray_fog_divination"), "The castle's owner should know Gray Fog Divination");
        check(h, !com.mcslop.tensuralotm.link.CastleDivination.open(p, com.mcslop.tensuralotm.link.CastleDivination.Subject.PLACES), "It must not work outside the castle");
        int outside = de.jakob.lotm.util.helper.DivinationUtil.getDivinationPower(p), seen = de.jakob.lotm.util.helper.DivinationUtil.getConcealmentPower(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.teleportToOwnSefirot(p, false);
        h.runAfterDelay(20, () -> {
            var D = com.mcslop.tensuralotm.link.CastleDivination.Subject.class;
            // the test server may have vanilla's worlds only; what needs the castle itself is seen to in the real game
            boolean castleHere = server.getLevel(com.mcslop.tensuralotm.link.CastleFogSync.CASTLE) != null;
            TensuraLotm.LOGGER.info("[test] divination: castle world here: {}", castleHere);
            check(h, castleHere == com.mcslop.tensuralotm.link.CastleAura.isCastle(p.level()) && castleHere == com.mcslop.tensuralotm.link.CastleDivination.mayDivine(p), "Only the owner in the castle divines; is in " + p.level().dimension().location());
            check(h, !castleHere || de.jakob.lotm.util.helper.DivinationUtil.getDivinationPower(p) >= outside + 8
                    && de.jakob.lotm.util.helper.DivinationUtil.getConcealmentPower(p) >= seen + 20, "The castle should strengthen and shield its diviner");
            var origin = com.mcslop.tensuralotm.link.CastleDivination.origin(p);
            check(h, origin.dimension().equals(h.getLevel().dimension()) && origin.pos().distManhattan(left) <= 3, "Looks out from " + origin + ", not from " + left);
            var worlds = com.mcslop.tensuralotm.link.CastleDivination.worlds(server);
            check(h, worlds.contains("minecraft:overworld") && worlds.contains("minecraft:the_nether") && !worlds.contains("lotmcraft:sefirah_castle"), "Worlds: " + worlds);
            for (var s : D.getEnumConstants()) {
                int n = com.mcslop.tensuralotm.link.CastleDivination.choices(p, s, server.overworld()).size();
                TensuraLotm.LOGGER.info("[test] divination: {} choices about {}", n, s.id());
                boolean quiet = s == com.mcslop.tensuralotm.link.CastleDivination.Subject.PEOPLE || s == com.mcslop.tensuralotm.link.CastleDivination.Subject.OBJECT
                        || s == com.mcslop.tensuralotm.link.CastleDivination.Subject.PLACES;      // the test world is flat and may have no structures
                check(h, n > 0 || quiet, "Nothing to ask about " + s.id());
            }

            // ores: a vein is read from the chunk itself
            var ore = h.absolutePos(new net.minecraft.core.BlockPos(1, 3, 1));
            h.getLevel().setBlock(ore, net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState(), 2);
            h.getLevel().setBlock(ore.above(), net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState(), 2);
            var vein = new com.mcslop.tensuralotm.link.CastleDivination.Vein(net.minecraft.world.level.block.Blocks.DIAMOND_ORE, ore.below());
            vein.read(h.getLevel().getChunk(ore));
            check(h, ore.equals(vein.nearest) && vein.count >= 2 && vein.richest >= 2, "Vein: " + vein.nearest + " x" + vein.count);

            // creatures, in the world that was left
            Zombie z = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
            z.setNoAi(true);
            var beings = com.mcslop.tensuralotm.link.CastleDivination.beings(p, h.getLevel(), "minecraft:zombie");
            check(h, beings.size() >= 3 && com.mcslop.tensuralotm.link.CastleDivination.PATHS.containsKey(p.getUUID()), "Should find the zombie: " + said(beings));

            // people: a mortal is an open book, someone else in the castle is hidden
            ServerPlayer other = mockSurvivalPlayer(h, "divined");
            BeyonderData.clearBeyonderData(other);
            other.removeAllEffects();            // LOTM conceals whoever has just joined, for five seconds
            int clear = com.mcslop.tensuralotm.link.CastleDivination.clarity(p, other);
            var about = com.mcslop.tensuralotm.link.CastleDivination.people(p, "player:" + other.getUUID());
            check(h, clear >= 4 && about.size() >= 2, "A mortal should be seen clearly: " + clear + " = 3 + " + de.jakob.lotm.util.helper.DivinationUtil.getDivinationPower(p) + " - " + de.jakob.lotm.util.helper.DivinationUtil.getConcealmentPower(other) + " seq " + BeyonderData.getSequence(p) + " vs " + BeyonderData.getPathway(other) + BeyonderData.getSequence(other) + " " + said(about));
            check(h, !castleHere || com.mcslop.tensuralotm.link.CastleDivination.clarity(other, p) == 0, "Nobody should see through the castle");

            // powers, potions, the thing in hand, fate
            var castle = said(com.mcslop.tensuralotm.link.CastleDivination.powers(p, "sefirah:sefirah_castle"));
            check(h, castle.startsWith("powers.yours"), "The castle is the diviner's: " + castle);
            check(h, !com.mcslop.tensuralotm.link.CastleDivination.powers(p, "uniqueness:sun").isEmpty(), "Should know of the Sun Uniqueness");
            var potion = com.mcslop.tensuralotm.link.CastleDivination.potion(p, "next");
            check(h, potion.size() >= 2 && said(potion).startsWith("potions.name | potions.main"), "Next potion: " + said(potion));
            check(h, said(com.mcslop.tensuralotm.link.CastleDivination.object(p, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK))).startsWith("object.name"), "Should name a stick");
            var fate = said(com.mcslop.tensuralotm.link.CastleDivination.fate(p));
            TensuraLotm.LOGGER.info("[test] divination: beings [{}] people [{}] potion [{}] fate [{}]", said(beings), said(about), said(potion), fate);
            check(h, fate.contains("fate.past") && fate.contains("fate.present") && fate.contains("fate.future"), "Three cards: " + fate);

            // the sky: someone outside is a star, named for the master alone
            var sky = com.mcslop.tensuralotm.link.CastleFogSync.sky(p);
            check(h, sky.sequence() == 4 && com.mcslop.tensuralotm.link.CastleFogSync.sky(other).sequence() == -1
                    && com.mcslop.tensuralotm.link.CastleFogSync.sky(other).stars().stream().allMatch(s -> s.name().isEmpty()), "A guest must not learn names");

            // the Door of Light: shut at Sequence 4, open at 2, and never into a wall
            var door = com.mcslop.tensuralotm.link.CastleDivination.DOOR;
            p.teleportTo((net.minecraft.server.level.ServerLevel) p.level(), door.x - 5, -60, door.z, 0, 0);
            check(h, !com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p) && p.position().distanceTo(door) < 11, "The Door must be shut at Sequence 4");
            BeyonderData.setBeyonder(p, "fool", 2, true, false, true, false, true, true);
            TensuraLotm.LOGGER.info("[test] divination: before the Door, Sequence {}, path {}, at {}", BeyonderData.getSequence(p), com.mcslop.tensuralotm.link.CastleDivination.PATHS.get(p.getUUID()), p.position());
            check(h, com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p), "The Door should open at Sequence 2");
            check(h, p.level() == h.getLevel() && p.blockPosition().distManhattan(z.blockPosition()) < 60 && h.getLevel().noCollision(p), "Came out at " + p.position() + " in " + p.level().dimension().location());
            check(h, !com.mcslop.tensuralotm.link.CastleDivination.throughTheDoor(p), "There is no Door outside the castle");
            z.discard();
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
            BeyonderData.clearBeyonderData(p);
            PlayerLink.syncNow(p);
            check(h, !knows(p, "tensuralotm:gray_fog_divination"), "Losing the castle should take the divination away");
            h.succeed();
        });
    }

    /** What the bridge itself costs each tick, per player and per mob. One server tick has 50,000 microseconds. */
    @Case(template = "empty", timeoutTicks = 2000, batch = "cost")
    public static void bridgeCost(GameTestHelper h) {
        ServerPlayer p = beyonder(h, "fool", 4);
        bringHere(h, p, 2.5, 2.5);
        alone(h, p);                                                       // the brooch burns whatever undead another test left here
        PlayerLink.syncNow(p);
        for (var item : List.of(com.mcslop.tensuralotm.artifact.ArtifactItems.ARRODES, com.mcslop.tensuralotm.artifact.ArtifactItems.SUN_BROOCH)) {
            p.getInventory().add(new net.minecraft.world.item.ItemStack(item.get()));
        }
        var tick = new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p);
        java.util.Map<String, java.util.function.Consumer<net.neoforged.neoforge.event.tick.PlayerTickEvent.Post>> per = new java.util.LinkedHashMap<>();
        per.put("PlayerLink", PlayerLink::onPlayerTick);
        per.put("ArrodesCompanion", com.mcslop.tensuralotm.artifact.ArrodesCompanion::onTick);
        per.put("ArrodesItem", com.mcslop.tensuralotm.artifact.ArrodesItem::onTick);
        per.put("DeathKnell", com.mcslop.tensuralotm.artifact.DeathKnellItem::onTick);
        per.put("PoisonBottle", com.mcslop.tensuralotm.artifact.PoisonBottleItem::onTick);
        per.put("SunBrooch", com.mcslop.tensuralotm.artifact.SunBroochItem::onTick);
        per.put("Nightmare", com.mcslop.tensuralotm.compat.NightmareLink::onTick);
        per.put("CastleAura", com.mcslop.tensuralotm.link.CastleAura::onTick);
        per.put("LordOfMysteries", com.mcslop.tensuralotm.link.LordOfMysteries::onTick);
        per.put("LordSkill", com.mcslop.tensuralotm.skill.LordOfMysteriesSkill::onTick);
        per.put("Marionette", com.mcslop.tensuralotm.link.MarionetteLink::onPlayerTick);
        per.put("UniquenessLooks", com.mcslop.tensuralotm.link.UniquenessLooks::onTick);
        per.put("Sefirah", com.mcslop.tensuralotm.skill.SefirahSkill::onPlayerTick);
        StringBuilder told = new StringBuilder();
        double player = 0;
        for (var e : per.entrySet()) {
            int[] t = {0};
            double us = micros(2000, () -> {
                p.tickCount = 100_000 + t[0]++;
                e.getValue().accept(tick);
            });
            player += us;
            told.append(String.format(" %s %.2f", e.getKey(), us));
        }
        told.append(String.format(" | pool %.2f, abilities %.1f, veil %.1f", micros(2000, () -> ResourceLink.syncPool(p)),
                micros(200, () -> PlayerLink.syncNow(p)), micros(2000, () -> com.mcslop.tensuralotm.skill.SefirahSkill.veiled(p))));
        TensuraLotm.LOGGER.info("[cost] per player and tick, microseconds: {} = {}", told, String.format("%.2f", player));

        var npc = new de.jakob.lotm.entity.custom.BeyonderNPCEntity(de.jakob.lotm.entity.ModEntities.BEYONDER_NPC.get(), h.getLevel(),
                false, "mage", "tyrant", 6, false, false);
        var orc = (LivingEntity) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:orc")).create(h.getLevel());
        double mob = 0;
        for (LivingEntity m : List.of(new Zombie(EntityType.ZOMBIE, h.getLevel()), npc, orc)) {
            m.setPos(p.position().add(2, 0, 0));
            var mt = new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(m);
            java.util.Map<String, java.util.function.Consumer<net.neoforged.neoforge.event.tick.EntityTickEvent.Post>> all = new java.util.LinkedHashMap<>();
            all.put("DefenceSeal", com.mcslop.tensuralotm.link.DefenceSeal::onEntityTick);
            all.put("Followers", com.mcslop.tensuralotm.link.Followers::onTick);
            all.put("Marionette", com.mcslop.tensuralotm.link.MarionetteLink::onMobTick);
            all.put("NpcScaling", com.mcslop.tensuralotm.link.NpcScaling::onTick);
            all.put("Counters", com.mcslop.tensuralotm.link.PathwayCounters::onTick);
            StringBuilder line = new StringBuilder();
            double sum = 0;
            for (var e : all.entrySet()) {
                double us = micros(40_000, () -> {
                    m.tickCount++;
                    e.getValue().accept(mt);
                });
                sum += us;
                line.append(String.format(" %s %.3f", e.getKey(), us));
            }
            var hit = p.damageSources().playerAttack(p);
            double blow = micros(5000, () -> {
                com.mcslop.tensuralotm.link.PierceLink.prepare(m, hit);
                com.mcslop.tensuralotm.link.PathwayCounters.prepare(m, hit);
            });
            mob = Math.max(mob, sum);
            TensuraLotm.LOGGER.info("[cost] per {} and tick, microseconds: {} = {}; per blow {}", m.getType().toShortString(), line, String.format("%.3f", sum), String.format("%.2f", blow));
        }
        BeyonderData.clearBeyonderData(p);
        check(h, player < 60 && mob < 3, "The bridge should stay cheap: " + player + " us per player, " + mob + " us per mob");
        h.succeed();
    }

    // ---- 0.22.0: the shapes of those who lost control, and the Tarot Club ---------------------------------------------
    @Case(template = "empty", timeoutTicks = 4000, batch = "lost_control_shapes")
    public static void theLostTakeTheShapeOfTheirPathway(GameTestHelper h) {
        room(h);
        ServerPlayer p = bringHere(h, beyonder(h, "sun", 6), 4.5, 2.5);          // the pack's Does It Tick freezes creatures nobody is near
        p.setInvulnerable(true);
        var seen = new HashSet<com.mcslop.tensuralotm.lostcontrol.Mutation>();
        var all = new java.util.ArrayList<com.mcslop.tensuralotm.lostcontrol.LostControlEntity>();
        for (String pathway : List.of("hermit", "red_priest", "fool", "mother", "darkness", "sun")) {
            var e = new com.mcslop.tensuralotm.lostcontrol.LostControlEntity(h.getLevel(), pathway, 7, "gentleman");
            e.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
            check(h, h.getLevel().addFreshEntity(e), pathway + " was turned away");
            all.add(e);
        }
        // the chunk may take a while before anything in it ticks
        h.startSequence().thenWaitUntil(() -> h.assertTrue(all.stream().allMatch(e -> e.tickCount > 60), "They have not risen yet: " + all.stream().map(e -> e.getPathway() + " " + e.tickCount + (e.isRemoved() ? " gone" : "")).toList())).thenExecute(() -> {
            for (var e : all) {
                seen.add(e.mutation());
                check(h, e.mutation() == com.mcslop.tensuralotm.lostcontrol.Mutation.of(e.getPathway()), e.getPathway() + " became " + e.mutation());
                var copy = new com.mcslop.tensuralotm.lostcontrol.LostControlEntity(com.mcslop.tensuralotm.lostcontrol.LostControl.LOST_CONTROL.get(), h.getLevel());
                copy.load(e.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
                check(h, copy.mutation() == e.mutation(), e.mutation() + " is forgotten when the world is saved");
                TensuraLotm.LOGGER.info("[test] lost {}: {} {}x{} health {}", e.getPathway(), e.mutation(), e.getBbWidth(), e.getBbHeight(), e.getMaxHealth());
            }
            check(h, seen.size() == com.mcslop.tensuralotm.lostcontrol.Mutation.values().length, "Not every shape was seen: " + seen);
            for (var e : all) e.useOwn(p);
            h.runAfterDelay(90, () -> {
                all.forEach(net.minecraft.world.entity.Entity::discard);
                BeyonderData.clearBeyonderData(p);
                h.succeed();
            });
        });
    }

    private static com.mcslop.tensuralotm.club.Member member(com.mcslop.tensuralotm.club.TarotClub.Club club, ServerPlayer p, String pathway, int seq, int trust, int fear) {
        var m = com.mcslop.tensuralotm.club.TarotClub.newcomer(p, club);
        m.pathway = pathway;
        m.sequence = seq;
        m.trust = trust;
        m.fear = fear;
        m.temper = com.mcslop.tensuralotm.club.Member.Temper.CAUTIOUS;
        m.state = com.mcslop.tensuralotm.club.Member.State.CASTLE;
        m.until = 0;
        m.card = "sun";
        return m;
    }

    /** A follower with only a name becomes what their namer gives them to drink, one potion at a time. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void followersCanBeRaisedByHand(GameTestHelper h) {
        ServerPlayer lord = beyonder(h, "fool", 4), stranger = beyonder(h, "fool", 4);
        var wolf = h.spawn(EntityType.WOLF, 2, 2, 2);
        wolf.setNoAi(true);
        var existence = TensuraStorages.getExistenceFrom(wolf);
        existence.setName("Ranga");
        wolf.setCustomName(net.minecraft.network.chat.Component.literal("Ranga"));
        existence.setPermanentOwner(lord.getUUID());
        var potion8 = com.mcslop.tensuralotm.club.ClubJobs.recipe("sun", 8).potion();
        var potion9 = com.mcslop.tensuralotm.club.ClubJobs.recipe("sun", 9).potion();
        var second = new net.minecraft.world.item.ItemStack(potion8);
        check(h, !com.mcslop.tensuralotm.link.Followers.raise(lord, wolf, second, potion8) && second.getCount() == 1, "Sequence 8 first would kill it");
        var first = new net.minecraft.world.item.ItemStack(potion9);
        check(h, !com.mcslop.tensuralotm.link.Followers.raise(stranger, wolf, first, potion9) && !BeyonderData.isBeyonder(wolf), "Only its namer may");
        check(h, com.mcslop.tensuralotm.link.Followers.raise(lord, wolf, first, potion9) && first.isEmpty(), "It should drink");
        check(h, BeyonderData.getPathway(wolf).equals("sun") && BeyonderData.getSequence(wolf) == 9, "It is " + BeyonderData.getPathway(wolf) + BeyonderData.getSequence(wolf));
        check(h, !com.mcslop.tensuralotm.link.Followers.raise(lord, wolf, second, potion8), "It has not digested the first");
        wolf.getPersistentData().putLong("tensuralotm_grows_at", 0);
        check(h, com.mcslop.tensuralotm.link.Followers.raise(lord, wolf, second, potion8) && second.isEmpty() && BeyonderData.getSequence(wolf) == 8, "Then the next");
        wolf.discard();
        h.succeed();
    }

    private static ServerPlayer prayedTo(GameTestHelper h, String name, int sequence) {
        ServerPlayer lord = mockSurvivalPlayer(h, name);
        for (int seq = 9; seq >= sequence; seq--) BeyonderData.setBeyonder(lord, "sun", seq, true, false, true, false, true, true);
        BeyonderData.setSpirituality(lord, BeyonderData.getMaxSpirituality(lord));
        BeyonderData.setHonorificName(lord, new de.jakob.lotm.util.playerMap.HonorificName(new java.util.LinkedList<>(java.util.List.of(
                "The undying light above", "The watcher of the dawn", "The lord of warm days", "The flame that judges", "The sun over the fields"))));
        return bringHere(h, lord, 1.5, 1.5);
    }

    private static net.minecraft.world.entity.Mob believer(GameTestHelper h, ServerPlayer lord, String name, int x) {
        var wolf = h.spawn(EntityType.WOLF, x, 2, 3);
        wolf.setNoAi(true);
        var existence = TensuraStorages.getExistenceFrom(wolf);
        existence.setName(name);
        wolf.setCustomName(net.minecraft.network.chat.Component.literal(name));
        existence.setPermanentOwner(lord.getUUID());
        return wolf;
    }

    private static void wound(LivingEntity victim, net.minecraft.world.entity.Mob by) {
        victim.setHealth(victim.getMaxHealth() * 0.4f);
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().mobAttack(by), 2f);
    }

    /** A named follower in danger calls by the honorific name; blessing, lending and going there each help and each cost. */
    @Case(template = "empty", timeoutTicks = 200, batch = "prayers")
    public static void followersPrayToTheirNamer(GameTestHelper h) {
        var bless = com.mcslop.tensuralotm.link.Prayers.Answer.BLESS;
        var lend = com.mcslop.tensuralotm.link.Prayers.Answer.LEND;
        var go = com.mcslop.tensuralotm.link.Prayers.Answer.GO;
        var dawn = com.mcslop.tensuralotm.link.Prayers.Need.DAWN;
        ServerPlayer lord = prayedTo(h, "prayer-test", 3), low = prayedTo(h, "prayer-low", 4);
        var foe = h.spawn(EntityType.HUSK, 5, 2, 5);
        foe.setNoAi(true);
        foe.setPersistenceRequired();

        var unheard = believer(h, low, "Gobta", 1);
        check(h, !com.mcslop.tensuralotm.link.Prayers.hears(low, unheard), "A Sequence 4 hears nobody");
        var ranga = believer(h, lord, "Ranga", 2);
        check(h, com.mcslop.tensuralotm.link.Prayers.hears(lord, ranga), "A Sequence 3 with an honorific name hears its follower");
        check(h, !com.mcslop.tensuralotm.link.Prayers.answer(lord, ranga.getUUID(), bless), "Nobody has prayed yet");
        wound(ranga, foe);
        check(h, ranga.isAlive() && ranga.getHealth() < ranga.getMaxHealth() * 0.35f, "It should be badly hurt, has " + ranga.getHealth() + " of " + ranga.getMaxHealth());
        check(h, !com.mcslop.tensuralotm.link.Prayers.answer(low, ranga.getUUID(), bless), "Only the one prayed to may answer");
        float hurt = ranga.getHealth(), before = BeyonderData.getSpirituality(lord);
        check(h, com.mcslop.tensuralotm.link.Prayers.answer(lord, ranga.getUUID(), bless), "The call for help should be answered");
        float spent = before - BeyonderData.getSpirituality(lord), max = BeyonderData.getMaxSpirituality(lord);
        check(h, ranga.getHealth() > hurt && ranga.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE), "The blessing should help");
        check(h, Math.abs(spent - max * 0.05f) < max * 0.005f, "It should cost a twentieth, cost " + spent + " of " + max);
        check(h, !com.mcslop.tensuralotm.link.Prayers.answer(lord, ranga.getUUID(), bless), "One prayer, one answer");

        var shuna = believer(h, lord, "Shuna", 4);
        check(h, com.mcslop.tensuralotm.link.Prayers.pray(shuna, lord, dawn), "The morning prayer should be heard");
        check(h, !com.mcslop.tensuralotm.link.Prayers.answer(lord, shuna.getUUID(), lend), "No enemy, nothing to strike");
        shuna.setTarget(foe);
        String[] cast = {null};
        java.util.function.Consumer<de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent> ear = e -> {
            if (e.getEntity() == shuna) cast[0] = e.getAbility().getId();
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent.class, ear);
        boolean lent = com.mcslop.tensuralotm.link.Prayers.answer(lord, shuna.getUUID(), lend);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(ear);
        check(h, lent && cast[0] != null, "It should cast one of its namer's abilities: " + lent + " " + cast[0]);
        TensuraLotm.LOGGER.info("[test] lent power: {}", cast[0]);

        var benimaru = believer(h, lord, "Benimaru", 6);
        check(h, com.mcslop.tensuralotm.link.Prayers.pray(benimaru, lord, dawn), "Heard as well");
        lord.teleportTo(lord.getX() + 40, lord.getY(), lord.getZ());
        check(h, com.mcslop.tensuralotm.link.Prayers.answer(lord, benimaru.getUUID(), go) && lord.distanceTo(benimaru) < 1, "They should stand beside it, " + lord.distanceTo(benimaru));
        h.succeed();
    }

    /** Whatever the pathway, a lent power reaches the enemy. */
    @Case(template = "empty", timeoutTicks = 4000, batch = "prayers_lent")
    public static void lentPowersStrikeTheEnemy(GameTestHelper h) {
        room(h);
        lendNext(h, new java.util.ArrayList<>(BeyonderData.implementedPathways), new java.util.ArrayList<>(), 0);
    }

    private static void lendNext(GameTestHelper h, List<String> left, List<String> harmless, int struck) {
        try {
            lendOne(h, left, harmless, struck);
        } catch (IndexOutOfBoundsException ex) {                               // seen once, in the full pack: the report alone does not say where
            TensuraLotm.LOGGER.error("[test] lending broke off", ex);
            throw ex;
        }
    }

    private static void lendOne(GameTestHelper h, List<String> left, List<String> harmless, int struck) {
        if (left.isEmpty()) {
            TensuraLotm.LOGGER.info("[test] lent powers struck for {} pathways, not for {}", struck, harmless);
            check(h, harmless.size() <= 1, "Lent powers should hurt the enemy, but did not for " + harmless);
            h.succeed();
            return;
        }
        String pathway = left.removeFirst();
        ServerPlayer lord = prayedTo(h, "lend-" + pathway, 3);
        BeyonderData.setBeyonder(lord, pathway, 3, true, false, true, false, true, true);
        lord.setInvulnerable(true);
        BeyonderData.setHonorificName(lord, new de.jakob.lotm.util.playerMap.HonorificName(new java.util.LinkedList<>(java.util.List.of("The one who is called"))));
        PlayerLink.syncNow(lord);
        BeyonderData.setSpirituality(lord, BeyonderData.getMaxSpirituality(lord));
        bringHere(h, lord, -4.5, -4.5);
        var wolf = believer(h, lord, "Ranga", 2);
        wolf.setInvulnerable(true);
        var foe = h.spawn(EntityType.IRON_GOLEM, 7, 2, 6);
        foe.setNoAi(true);
        wolf.setTarget(foe);
        String[] cast = {null};
        java.util.function.Consumer<de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent> ear = e -> {
            if (e.getEntity() == wolf) cast[0] = e.getAbility().getId();
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent.class, ear);
        boolean lent = com.mcslop.tensuralotm.link.Prayers.pray(wolf, lord, com.mcslop.tensuralotm.link.Prayers.Need.DAWN)
                && com.mcslop.tensuralotm.link.Prayers.answer(lord, wolf.getUUID(), com.mcslop.tensuralotm.link.Prayers.Answer.LEND);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(ear);
        h.runAfterDelay(100, () -> {
            boolean hurt = !foe.isAlive() || foe.getHealth() < foe.getMaxHealth() || !foe.getActiveEffects().isEmpty();
            TensuraLotm.LOGGER.info("[test] {} lent {}: {}, enemy health {}, effects {}", pathway, cast[0], lent, foe.getHealth(), foe.getActiveEffects());
            if (!hurt) harmless.add(pathway + " " + cast[0]);
            wolf.discard();
            foe.discard();
            lendNext(h, left, harmless, struck + (hurt ? 1 : 0));
        });
    }

    /** Who calls in vain too often is no anchor until a prayer of theirs is answered. */
    @Case(template = "empty", timeoutTicks = 200, batch = "prayers_ignored")
    public static void unansweredPrayersCostFaith(GameTestHelper h) {
        ServerPlayer lord = prayedTo(h, "prayer-ignored", 3);
        var ranga = believer(h, lord, "Ranga", 3);
        var foe = h.spawn(EntityType.HUSK, 5, 2, 5);
        foe.setNoAi(true);
        ranga.getPersistentData().putBoolean("test", true);
        var server = h.getLevel().getServer();
        // it is written down as a follower when it enters the world under its name
        var tag = new net.minecraft.nbt.CompoundTag();
        check(h, ranga.save(tag), "It should save");
        ranga.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        h.runAfterDelay(3, () -> {
            var back = (net.minecraft.world.entity.Mob) EntityType.create(tag, h.getLevel()).orElseThrow();
            h.getLevel().addFreshEntity(back);
            h.runAfterDelay(5, () -> {
                float held = com.mcslop.tensuralotm.link.Followers.anchorStrength(lord);
                check(h, lord.getUUID().equals(TensuraStorages.getExistenceFrom(back).getPermanentOwner()), "It should still be its namer's after a reload");
                check(h, held > 0, "It should be an anchor");
                int limit = BridgeConfig.PRAYERS_IGNORED.get();
                BridgeConfig.PRAYERS_IGNORED.set(1);
                try {
                    wound(back, foe);
                    com.mcslop.tensuralotm.link.Prayers.expire(server, server.overworld().getGameTime() + 100_000);
                    check(h, com.mcslop.tensuralotm.link.Followers.anchorStrength(lord) == 0, "A call in vain should cost its faith");
                    check(h, com.mcslop.tensuralotm.link.Followers.names(lord).contains("Ranga"), "It still follows");
                    back.setHealth(back.getMaxHealth());
                    check(h, !com.mcslop.tensuralotm.link.Prayers.pray(back, lord, com.mcslop.tensuralotm.link.Prayers.Need.DAWN), "It rests a while after a call");
                } finally {
                    BridgeConfig.PRAYERS_IGNORED.set(limit);
                }
                check(h, com.mcslop.tensuralotm.link.Followers.anchorStrength(lord) == held, "One of three is not enough");
                h.succeed();
            });
        });
    }

    /** The first victory over the Colossus gives the next formula, then never again. */
    @Case(template = "empty", timeoutTicks = 200, batch = "colossus")
    public static void theColossusPaysABeyonderOnce(GameTestHelper h) {
        double chance = BridgeConfig.COLOSSUS_ARTIFACT_CHANCE.get();
        var random = net.minecraft.util.RandomSource.create(7);
        java.util.function.BiFunction<String, Integer, net.minecraft.world.item.Item> formula =
                de.jakob.lotm.beyonders.potions.PotionRecipeItemHandler::selectRecipeOfPathwayAndSequence;
        try {
            BridgeConfig.COLOSSUS_ARTIFACT_CHANCE.set(0.0);
            ServerPlayer carries = beyonder(h, "fool", 7);
            carries.getInventory().add(new net.minecraft.world.item.ItemStack(formula.apply("fool", 6)));
            var main = com.mcslop.tensuralotm.link.ColossusReward.reward(carries, random);
            check(h, main.size() == 1 && net.minecraft.world.item.ItemStack.isSameItem(main.getFirst(), com.mcslop.tensuralotm.club.ClubJobs.recipe("fool", 6).mainIngredient()),
                    "Who has the formula should get the main ingredient, got " + main);
            ServerPlayer high = beyonder(h, "fool", 4);
            var lesser = com.mcslop.tensuralotm.link.ColossusReward.reward(high, random);
            var recipe = com.mcslop.tensuralotm.club.ClubJobs.recipe("fool", 3);
            check(h, !lesser.isEmpty() && lesser.stream().noneMatch(s -> s.is(formula.apply("fool", 3)) || s.is(recipe.mainIngredient().getItem())),
                    "Past the limit only the lesser ingredients, got " + lesser);
            var first = com.mcslop.tensuralotm.link.ColossusReward.reward(mockSurvivalPlayer(h, "colossus-human"), random);
            check(h, first.size() == 1 && first.getFirst().getItem() instanceof de.jakob.lotm.beyonders.potions.PotionRecipeItem, "A human should find a formula, found " + first);
            BridgeConfig.COLOSSUS_ARTIFACT_CHANCE.set(1.0);
            check(h, com.mcslop.tensuralotm.link.ColossusReward.reward(beyonder(h, "fool", 8), random).size() == 2, "And now and then an artifact beside it");
        } finally {
            BridgeConfig.COLOSSUS_ARTIFACT_CHANCE.set(chance);
        }
        // and the real fight's end, through Tensura's own handler
        ServerPlayer winner = bringHere(h, beyonder(h, "fool", 7), 1.5, 1.5);
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:elemental_colossus"));
        var colossus = (net.minecraft.world.entity.Mob) h.spawn(type, 4, 2, 4);
        colossus.setNoAi(true);
        slay(colossus, h.getLevel().damageSources().playerAttack(winner));
        h.runAfterDelay(5, () -> {
            check(h, TensuraStorages.getSpiritFrom(winner).isColossusWon(), "Tensura should have marked the victory");
            check(h, winner.getInventory().contains(s -> s.is(formula.apply("fool", 6))), "The winner should hold the next formula");
            check(h, com.mcslop.tensuralotm.link.ColossusReward.reward(winner, random).isEmpty(), "Only once");
            h.succeed();
        });
    }

    /** What stands far above the diviner stays in the haze, and asking again the same day changes nothing. */
    @Case(template = "empty", timeoutTicks = 100)
    public static void aWeakDivinerSeesOnlyHaze(GameTestHelper h) {
        var powers = com.mcslop.tensuralotm.link.CastleDivination.Subject.POWERS;
        var potions = com.mcslop.tensuralotm.link.CastleDivination.Subject.POTIONS;
        var clear = com.mcslop.tensuralotm.link.DivinationLimits.Sight.CLEAR;
        ServerPlayer p = beyonder(h, "fool", 9);
        check(h, com.mcslop.tensuralotm.link.DivinationLimits.sight(p, powers, h.getLevel(), "uniqueness:sun") == com.mcslop.tensuralotm.link.DivinationLimits.Sight.HAZE, "A Seer cannot find a Uniqueness");
        check(h, com.mcslop.tensuralotm.link.DivinationLimits.sight(p, potions, h.getLevel(), "next") == clear, "But their own next potion");
        check(h, com.mcslop.tensuralotm.link.DivinationLimits.sight(p, com.mcslop.tensuralotm.link.CastleDivination.Subject.PLACES, h.getLevel(), "minecraft:village_plains") == clear, "And a village");
        var far = com.mcslop.tensuralotm.club.ClubJobs.recipe("sun", 6);
        String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(far.potion()).toString();
        int bare = com.mcslop.tensuralotm.link.DivinationLimits.needed(p, potions, h.getLevel(), key);
        var once = com.mcslop.tensuralotm.link.DivinationLimits.sight(p, potions, h.getLevel(), key);
        for (int i = 0; i < 20; i++) check(h, once == com.mcslop.tensuralotm.link.DivinationLimits.sight(p, potions, h.getLevel(), key), "The same question, another answer");
        p.getInventory().add(far.mainIngredient().copy());
        int knowing = com.mcslop.tensuralotm.link.DivinationLimits.needed(p, potions, h.getLevel(), key);
        check(h, bare == 7 && knowing == 8, "An ingredient in hand should help: " + bare + ", " + knowing);
        ServerPlayer high = beyonder(h, "fool", 3);
        check(h, com.mcslop.tensuralotm.link.DivinationLimits.sight(high, powers, h.getLevel(), "uniqueness:sun") == clear, "A saint sees it");
        BeyonderData.clearBeyonderData(p);
        BeyonderData.clearBeyonderData(high);
        h.succeed();
    }

    /** Members lead lives of their own: nobody at the table without a gathering, people who follow them, and trust that can be spent. */
    @Case(template = "empty", timeoutTicks = 100, batch = "club_gatherings")
    public static void theTarotClubGathers(GameTestHelper h) {
        ServerPlayer p = beyonder(h, "fool", 4);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        check(h, de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the castle");
        var club = com.mcslop.tensuralotm.club.TarotClub.of(p);
        club.members.clear();
        club.believers = 0;
        club.gathered = -1;
        var emperor = member(club, p, "black_emperor", 5, 60, 0);
        var hermit = member(club, p, "hermit", 5, 60, 0);
        var loyal = member(club, p, "sun", 8, 100, 0);
        for (int i = 0; i < 40; i++) com.mcslop.tensuralotm.club.TarotClub.ownWork(p, club);
        check(h, emperor.flock > hermit.flock && emperor.led > hermit.led && hermit.led > 0 && loyal.led == 0,
                "An emperor should lead best: " + emperor.led + "/" + emperor.flock + ", hermit " + hermit.led + "/" + hermit.flock + ", sun 8 " + loyal.led);
        check(h, club.faith() == emperor.flock + hermit.flock + loyal.flock && com.mcslop.tensuralotm.club.TarotClub.anchors(p) > 3, "All of them believe in the master");
        var hunt = com.mcslop.tensuralotm.club.ClubJobs.Job.CHARACTERISTIC;
        double helped = com.mcslop.tensuralotm.club.ClubJobs.chance(emperor, hunt, "sun:6");
        int led = emperor.led;
        emperor.led = 0;
        check(h, helped > com.mcslop.tensuralotm.club.ClubJobs.chance(emperor, hunt, "sun:6"), "Subordinates should help");
        emperor.led = led;

        com.mcslop.tensuralotm.club.TarotClub.act(p, "gather", null, "", "");
        check(h, club.meeting == 0, "No gathering outside the castle");
        check(h, com.mcslop.tensuralotm.club.TarotClub.away(p).size() == 3, "All should be out in the world");
        var castle = h.getLevel().getServer().getLevel(com.mcslop.tensuralotm.link.CastleFogSync.CASTLE);
        if (castle != null) {
            p.teleportTo(castle, 0.5, 5, 0.5, 0, 0);
            check(h, com.mcslop.tensuralotm.club.TarotClub.away(p).size() == 3 && com.mcslop.tensuralotm.club.TarotClub.body(emperor) == null, "The chairs should be empty");
            com.mcslop.tensuralotm.club.TarotClub.act(p, "gather", null, "", "");
            check(h, club.meeting > 0 && com.mcslop.tensuralotm.club.TarotClub.away(p).isEmpty(), "Everyone should come to a gathering");
            com.mcslop.tensuralotm.club.TarotClub.act(p, "end", null, "", "");
            check(h, club.meeting == 0 && com.mcslop.tensuralotm.club.TarotClub.away(p).size() == 3, "And leave when it ends");
            hermit.state = com.mcslop.tensuralotm.club.Member.State.REST;
            hermit.until = Long.MAX_VALUE;
            int a = emperor.trust, b = hermit.trust;
            com.mcslop.tensuralotm.club.TarotClub.act(p, "gather", null, "", "");
            check(h, club.meeting == 0, "Only one a day");
            com.mcslop.tensuralotm.club.TarotClub.act(p, "force", null, "", "");
            check(h, club.meeting > 0 && com.mcslop.tensuralotm.club.TarotClub.away(p).isEmpty(), "Even the hurt should be pulled in");
            check(h, emperor.trust == a - 8 && hermit.trust == b - 16 && loyal.trust == 100, "The price: " + a + ">" + emperor.trust + ", " + b + ">" + hermit.trust + ", " + loyal.trust);
        } else {
            TensuraLotm.LOGGER.info("[test] club: no castle in this world, gatherings not tested");
            com.mcslop.tensuralotm.club.TarotClub.resent(loyal);
            check(h, loyal.trust == 100, "The loyal stay loyal");
        }
        club.members.clear();
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.unclaimSefirot(p);
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100, batch = "club_tasks")
    public static void theTarotClubDoesItsTasks(GameTestHelper h) {
        var Jobs = com.mcslop.tensuralotm.club.ClubJobs.Job.values();
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 2.5, 2.5);
        var club = new com.mcslop.tensuralotm.club.TarotClub.Club();
        var random = net.minecraft.util.RandomSource.create(5);
        for (int i = 0; i < 12; i++) {
            var g = com.mcslop.tensuralotm.club.TarotClub.newcomer(p, club);
            check(h, g.sequence > 4 && g.sequence <= 9 && !g.name.isEmpty() && !g.skin.isEmpty() && !g.member(), "A strange stranger: " + g.name + " " + g.sequence);
            check(h, !BeyonderData.getSequenceName(g.pathway, g.sequence).isEmpty(), "No such pathway: " + g.pathway);
        }
        check(h, club.members.stream().map(m -> m.seat).distinct().count() == 12 && club.members.stream().map(m -> m.name).distinct().count() == 12, "Two share a chair or a name");
        club.members.clear();

        var weak = member(club, p, "sun", 9, 30, 0);
        var strong = member(club, p, "sun", 5, 90, 0);
        int empty = 0;
        for (String pathway : BeyonderData.implementedPathways) for (int seq = 9; seq >= 5; seq--) {
            String key = pathway + ":" + seq;
            for (var job : Jobs) {
                if (!job.potion()) continue;
                if (!com.mcslop.tensuralotm.club.ClubJobs.valid(strong, job, key)) {
                    empty++;
                    TensuraLotm.LOGGER.info("[test] club: nothing to find for {} {}", job, key);
                } else {
                    check(h, !com.mcslop.tensuralotm.club.ClubJobs.haul(strong, job, key, random).isEmpty(), job + " " + key + " brings nothing");
                }
            }
        }
        check(h, empty < 10, empty + " potions cannot be sought");
        var hunt = com.mcslop.tensuralotm.club.ClubJobs.Job.CHARACTERISTIC;
        check(h, !com.mcslop.tensuralotm.club.ClubJobs.valid(weak, hunt, "sun:6") && com.mcslop.tensuralotm.club.ClubJobs.valid(weak, hunt, "sun:7")
                && !com.mcslop.tensuralotm.club.ClubJobs.valid(strong, hunt, "sun:4"), "Tasks beyond them should be refused");
        check(h, com.mcslop.tensuralotm.club.ClubJobs.chance(strong, hunt, "sun:7") > com.mcslop.tensuralotm.club.ClubJobs.chance(weak, hunt, "sun:7") + 0.3, "Rank and trust should count");
        for (String ore : com.mcslop.tensuralotm.club.ClubJobs.ores()) {
            int few = com.mcslop.tensuralotm.club.ClubJobs.haul(weak, com.mcslop.tensuralotm.club.ClubJobs.Job.ORES, ore, random).stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            int many = com.mcslop.tensuralotm.club.ClubJobs.haul(strong, com.mcslop.tensuralotm.club.ClubJobs.Job.ORES, ore, random).stream().mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            check(h, few > 0 && many >= few, ore + ": " + few + " and " + many);
        }
        check(h, com.mcslop.tensuralotm.club.ClubJobs.ores().size() == 12, "Ores: " + com.mcslop.tensuralotm.club.ClubJobs.ores());

        // every task, well and badly
        var said = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        for (var job : Jobs) for (double luck : new double[]{0, 1}) {
            weak.state = com.mcslop.tensuralotm.club.Member.State.CASTLE;
            weak.haul.clear();
            weak.digestion = 0;
            weak.sequence = job == hunt ? 5 : 9;                          // never so far beyond them that they lose control
            String key = job.potion() ? "sun:8" : job == com.mcslop.tensuralotm.club.ClubJobs.Job.ORES ? "minecraft:raw_iron"
                    : job == com.mcslop.tensuralotm.club.ClubJobs.Job.SCOUT ? "any_village@minecraft:overworld" : "";
            check(h, com.mcslop.tensuralotm.club.TarotClub.begin(p, weak, job, key, said), job + " could not begin");
            check(h, weak.state == com.mcslop.tensuralotm.club.Member.State.JOB && weak.until > weak.began && !com.mcslop.tensuralotm.club.TarotClub.begin(p, weak, job, key, said), job + " began twice");
            com.mcslop.tensuralotm.club.TarotClub.finish(p, club, weak, luck);
            boolean things = job.potion() || job == com.mcslop.tensuralotm.club.ClubJobs.Job.ORES || job == com.mcslop.tensuralotm.club.ClubJobs.Job.EARN;
            check(h, weak.state != com.mcslop.tensuralotm.club.Member.State.JOB && weak.haul.isEmpty() == !(things && luck == 0), job + " ended as " + weak.state + " with " + weak.haul);
        }
        check(h, club.believers > 0 && weak.digestion >= 0.4f, "Believers " + club.believers + ", digestion " + weak.digestion);

        // what is written down comes back
        weak.haul.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        weak.stay = true;
        weak.post.putString("World", "minecraft:overworld");
        var again = com.mcslop.tensuralotm.club.Member.load(weak.save(p.registryAccess()), p.registryAccess());
        check(h, again.save(p.registryAccess()).equals(weak.save(p.registryAccess())) && again.haul.getLast().getCount() == 3 && again.stay, "A member is not saved whole");

        // fear fades, and with it those who only feared
        var cowed = member(club, p, "sun", 9, 5, 60);
        check(h, cowed.cowed() && !strong.cowed(), "Who is cowed?");
        for (int i = 0; i < 60; i++) com.mcslop.tensuralotm.club.TarotClub.nightPasses(p, club);
        check(h, !club.members.contains(cowed) && club.members.contains(strong), "Fear should wear off, trust should hold");
        BeyonderData.clearBeyonderData(p);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 600, batch = "club_companion")
    public static void aTarotClubCompanionStandsByYou(GameTestHelper h) {
        room(h);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 5), 2.5, 2.5);
        check(h, de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the castle");
        PlayerLink.syncNow(p);
        check(h, knows(p, "tensuralotm:tarot_club") && com.mcslop.tensuralotm.club.TarotClub.mayLead(p), "The castle's owner should know Tarot Club");
        var club = com.mcslop.tensuralotm.club.TarotClub.of(p);
        club.members.clear();
        var m = member(club, p, "sun", 7, 55, 0);
        com.mcslop.tensuralotm.club.TarotClub.act(p, "pull", null, "", "");
        check(h, club.members.size() == 1, "Nobody can be pulled in from outside the castle");
        check(h, com.mcslop.tensuralotm.club.TarotClub.anchors(p) == 1, "Someone who trusts you is an anchor");
        com.mcslop.tensuralotm.club.TarotClub.act(p, "follow", m.id, "", "");
        var body = com.mcslop.tensuralotm.club.TarotClub.body(m);
        check(h, body != null && body.distanceTo(p) < 5 && body.getUUID().equals(m.id), "The companion should stand by its master");
        check(h, BeyonderData.getSequence(body) == 7 && BeyonderData.getPathway(body).equals("sun"), "It is " + BeyonderData.getPathway(body) + " " + BeyonderData.getSequence(body));
        check(h, body.isAlliedTo(p) && io.github.manasmods.tensura.util.SubordinateHelper.getSubordinateOwner(body) == p, "Tensura should know whose it is");
        double ep = com.mcslop.tensuralotm.compat.TensuraSouls.ep(body);
        check(h, ep > 0, "It should have EP");
        TensuraLotm.LOGGER.info("[test] companion: health {} EP {}", body.getMaxHealth(), ep);

        // words and gifts, once a day
        BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
        int trust = m.trust;
        com.mcslop.tensuralotm.club.TarotClub.act(p, "talk", m.id, "", "");
        int talked = m.trust;
        com.mcslop.tensuralotm.club.TarotClub.act(p, "talk", m.id, "", "");
        check(h, talked > trust && m.trust == talked, "Talking: " + trust + ", " + talked + ", " + m.trust);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 5));
        com.mcslop.tensuralotm.club.TarotClub.act(p, "gift", m.id, "", "");
        check(h, m.trust == talked && p.getMainHandItem().getCount() == 5, "Dirt is no gift");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
        com.mcslop.tensuralotm.club.TarotClub.act(p, "gift", m.id, "", "");
        check(h, m.trust > talked && p.getMainHandItem().getCount() < 5, "Diamonds are");
        int fear = m.fear;
        com.mcslop.tensuralotm.club.TarotClub.act(p, "awe", m.id, "", "");
        check(h, m.fear > fear, "Power should frighten");

        // the next potion, once the last is digested
        var potion = com.mcslop.tensuralotm.club.ClubJobs.recipe("sun", 6).potion();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(potion));
        m.digestion = 0.5f;
        com.mcslop.tensuralotm.club.TarotClub.act(p, "gift", m.id, "", "");
        check(h, m.sequence == 7 && !p.getMainHandItem().isEmpty(), "Undigested, the next potion must wait");
        m.digestion = 1;
        com.mcslop.tensuralotm.club.TarotClub.act(p, "gift", m.id, "", "");
        check(h, m.sequence == 6 && p.getMainHandItem().isEmpty() && BeyonderData.getSequence(body) == 6, "It should advance: " + m.sequence + ", body " + BeyonderData.getSequence(body));

        // nobody's enemy but their master's
        body.setTarget(p);
        check(h, body.getTarget() == null, "It must never turn on its master");
        float health = body.getHealth();
        p.attack(body);
        Zombie z = h.spawn(EntityType.ZOMBIE, 4, 2, 4);
        z.setNoAi(true);
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        z.setHealth(1000);
        h.runAfterDelay(25, () -> {
            TensuraLotm.LOGGER.info("[test] companion struck by its master: {} -> {}", health, body.getHealth());
            check(h, body.isAlive() && body.getTarget() == null, "It should have no target yet, but has " + body.getTarget());
            p.setLastHurtByMob(z);
            h.runAfterDelay(280, () -> {
                check(h, z.getHealth() < 1000, "It should fight for its master: target " + body.getTarget() + ", zombie " + z.getHealth());
                com.mcslop.tensuralotm.club.TarotClub.act(p, "behave", m.id, "passive", "");
                z.discard();
                p.setLastHurtByMob(null);
                body.teleportTo(p.getX(), p.getY(), p.getZ());                          // wherever the fight took it: 30 blocks is then a leap, not a walk
                p.teleportTo(p.getX() + 30, p.getY(), p.getZ());
                h.runAfterDelay(45, () -> {
                    var now = com.mcslop.tensuralotm.club.TarotClub.body(m);
                    TensuraLotm.LOGGER.info("[test] companion after its master left: {} at {}, master {}, target {}, orders {}", now, now == null ? null : now.position(), p.position(),
                            now == null ? null : now.getTarget(), now == null ? -1 : now.getBehaviour());
                    check(h, now != null && now.distanceTo(p) < 12 && now.getTarget() == null && now.getBehaviour() == 1, "It should keep up with its master");
                    // an order through Tensura's own commands is remembered
                    now.cycleCommands(now, p);
                    check(h, m.stay || m.wander, "The order was not written down");
                    now.kill();
                    check(h, m.state == com.mcslop.tensuralotm.club.Member.State.REST && com.mcslop.tensuralotm.club.TarotClub.body(m) == null, "Fallen, it should rest: " + m.state);
                    check(h, club.members.contains(m), "And still be a member");
                    club.members.clear();
                    de.jakob.lotm.beyonders.sefirah.SefirahHandler.unclaimSefirot(p);
                    BeyonderData.clearBeyonderData(p);
                    h.succeed();
                });
            });
        });
    }

    /** The damage ladder, and what each of the greatest abilities does beside what LOTM has it do. */
    @Case(template = "empty", timeoutTicks = 300, batch = "signature_powers")
    public static void signaturePowers(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "tyrant", 3), 1.5, 1.5);           // a Fool struck at is somewhere else, and an angel gets up again elsewhere
        Zombie one = h.spawn(EntityType.ZOMBIE, 4, 2, 4), two = mobWithSkill(h, "tensura:predator");
        for (Zombie z : List.of(one, two)) {
            z.setNoAi(true);
            z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
            z.setHealth(1000);
            z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_BUTTON));      // no sunburn
        }
        java.util.function.BiFunction<LivingEntity, Runnable, Float> cost = (e, act) -> {
            e.setHealth(e.getMaxHealth());
            e.invulnerableTime = 0;
            act.run();
            return e.getMaxHealth() - e.getHealth();
        };
        java.util.function.BiPredicate<String, LivingEntity> cast = (id, t) -> com.mcslop.tensuralotm.link.SignaturePowers.cast(p, id + "_ability", id.equals("grafting") ? 1 : 0, t);
        var sources = h.getLevel().damageSources();

        // one factor for each Sequence, LOTM's own ten included, and never twice for one hit
        ServerPlayer angel = bringHere(h, beyonder(h, "tyrant", 1), 1.5, 2.5);
        java.util.function.Supplier<net.minecraft.world.damagesource.DamageSource> hit = () -> de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.BEYONDER_GENERIC, angel);
        var once = hit.get();
        float scaled = com.mcslop.tensuralotm.link.DamageLadder.scale(one, once, 5);
        check(h, scaled == 20 && com.mcslop.tensuralotm.link.DamageLadder.scale(two, once, scaled) == 20, "Sequence 1: forty in all, ten of them LOTM's own, so four here, once: " + scaled);
        float real = cost.apply(one, () -> one.hurt(hit.get(), 2));           // in the full pack one player in forty is born a quarter stronger
        check(h, real >= 80 && real <= 80 * BridgeConfig.RANK_GAP_MAX_BOOST.get() * 1.3 + 1, "Two points of an angel should land as eighty, and the gap in rank on top: " + real + ", effects on the target " + one.getActiveEffects() + ", on the angel " + angel.getActiveEffects()
                + ", in hand " + angel.getMainHandItem() + ", monsters about " + lostOnes(h));
        one.setHealth(1000);
        h.getLevel().getServer().getPlayerList().remove(angel);
        check(h, com.mcslop.tensuralotm.link.DamageLadder.scale(one, sources.playerAttack(p), 5) == 5, "A fist is no ability");
        check(h, com.mcslop.tensuralotm.link.DamageLadder.scale(p, de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.LIGHT, p), 5) == 5, "Nobody climbs their own ladder");

        h.runAfterDelay(5, () -> {
        // whoever has just joined cannot be hurt for three seconds, and a player without a client may never tick them away
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "spawnInvulnerableTime");
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);            // and one rushed through the Sequences has none left
        p.setInvulnerable(false);                          // and Tensura shields a player until they have been born
        float max = p.getMaxHealth();
        // Fooling: the blow lands on its own side
        check(h, cast.test("fooling", one), "Fooling found nobody");
        p.setHealth(max);
        float astray = cost.apply(two, () -> p.hurt(sources.mobAttack(one), 20));
        check(h, p.getHealth() == max && astray >= 20, "A fooled one should hit its own: one " + one.getHealth() + ", foes " + com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 64) + ", marked " + com.mcslop.tensuralotm.link.SignaturePowers.isMarked("fooled", one) + ", difficulty " + h.getLevel().getDifficulty() + ", invulnerable " + p.isInvulnerableTo(sources.mobAttack(one)) + " flag " + p.isInvulnerable() + " removed " + p.getRemovalReason() + " changing " + p.isChangingDimension() + " magic " + p.isInvulnerableTo(sources.magic()) + " effects " + p.getActiveEffects() + ", " + p.getHealth() + "/" + max + ", the other lost " + astray);
        // Grafting: the sender has it
        check(h, cast.test("grafting", null), "Grafting");
        float back = cost.apply(two, () -> p.hurt(sources.mobAttack(two), 33));
        check(h, p.getHealth() == max && back >= 33, "The hit should go back: " + back);
        // Miracle: healed, enemies struck, one death undone
        p.setHealth(2);
        one.setHealth(1000);
        check(h, cast.test("miracle_creation", null), "Miracle");
        check(h, p.getHealth() == p.getMaxHealth() && Math.abs(one.getHealth() - 800) < 5, "Healed " + p.getHealth() + ", enemy " + one.getHealth() + ", other " + two.getHealth() + ", foes " + com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 32).size() + ", allies " + com.mcslop.tensuralotm.skill.UniquenessSkill.allies(p, 32) + ", beyonder " + BeyonderData.isBeyonder(one) + " " + BeyonderData.isBeyonder(two));
        p.invulnerableTime = 0;
        p.setHealth(1);
        p.hurt(sources.magic(), 500);
        check(h, p.isAlive() && p.getHealth() > 0 && !com.mcslop.tensuralotm.link.SignaturePowers.isMarked("wish", p), "The wish should undo the death");
        check(h, one.isAlive() && two.isAlive(), "They should be there still");
        check(h, !cast.test("miracle_creation", null), "Only one wish a day");
        // Time: their skills rest
        check(h, cast.test("time_manipulation", null), "Time");
        var skills = SkillAPI.getSkillsFrom(two).getLearnedSkills();
        check(h, skills.stream().anyMatch(i -> i.getCoolDown(0) >= 10), "Its skills should rest: " + skills.stream().map(i -> i.getSkillId() + " " + i.getModes() + " " + i.getCoolDown(0)).toList()
                + ", foes " + com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 24));
        // World Judgment: a skill costs a fifth
        check(h, cast.test("world_judgment", null), "Judgment");
        float judged = cost.apply(two, () -> com.mcslop.tensuralotm.link.SignaturePowers.used(two));
        check(h, judged >= 195 && judged < 260, "A fifth expected, lost " + judged);
        // Heavenly Punishment: counts it
        float one_use = cost.apply(two, () -> cast.test("heavenly_punishment", two));
        two.setHealth(1000);
        check(h, two.isAlive() && one_use > 300, "Punishment for one use: " + one_use);
        // Sealing
        check(h, cast.test("sealing_authority", null) && two.hasEffect(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.getReference(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.ANTI_SKILL)), "Sealing");
        // Concealment: no help reaches it
        check(h, cast.test("concealment_authority", one) && !one.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 100)), "Help reached the concealed");
        one.setHealth(500);
        one.heal(100);
        check(h, one.getHealth() == 500, "Nothing should heal it: " + one.getHealth());
        // Twilight: armour ends
        check(h, cast.test("twilight_authority", null) && two.getArmorValue() == 0, "Armour left: " + two.getArmorValue());
        // Life: a quarter changes hands
        check(h, cast.test("life_authority", two) && Math.abs(two.getMaxHealth() - 750) < 5 && p.getMaxHealth() > max, "Life: " + two.getMaxHealth() + ", " + p.getMaxHealth() + " of " + max);
        // Hanged Man: pays
        p.setHealth(p.getMaxHealth());
        float paid = cost.apply(two, () -> cast.test("hanged_sacrifice", two));
        check(h, p.getHealth() < p.getMaxHealth() * 0.71f && paid >= Math.min(700, p.getMaxHealth() * 0.3f * 5), "Sacrifice: " + p.getHealth() + ", " + paid);
        // War: those who fight for you
        var wolf = h.spawn(EntityType.WOLF, 2, 2, 1);
        wolf.setNoAi(true);
        wolf.tame(p);
        check(h, cast.test("war_authority", null), "War found no follower");
        float bite = cost.apply(two, () -> two.hurt(sources.mobAttack(wolf), 1));
        check(h, bite > 35, "The follower should strike with half the master's strength: " + bite);
        // Distortion
        check(h, cast.test("distortion_authority", null), "Distortion");
        p.setHealth(5);
        p.invulnerableTime = 0;
        p.hurt(sources.magic(), 4);
        check(h, p.getHealth() > 5, "What hurts should heal: " + p.getHealth());
        two.setHealth(400);
        two.heal(50);
        check(h, two.getHealth() < 400, "What heals should hurt: " + two.getHealth());
        // Manufacturing: copies what another holds
        net.minecraft.world.item.ItemStack artifact = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK);
        var price = new de.jakob.lotm.beyonders.artifacts.NegativeEffect(de.jakob.lotm.beyonders.artifacts.NegativeEffect.NegativeEffectType.values()[0], 7, net.minecraft.world.effect.MobEffects.WEAKNESS, 0);
        artifact.set(de.jakob.lotm.data.ModDataComponents.SEALED_ARTIFACT_DATA, new de.jakob.lotm.beyonders.artifacts.SealedArtifactData("fool", 7,
                List.of(LOTMCraft.abilityHandler.getById("ability_theft_ability")), List.of(price)));
        one.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, artifact);
        face(h, p, one);
        check(h, cast.test("divine_manufacturing", null) && p.getInventory().countItem(net.minecraft.world.item.Items.CLOCK) == 1, "No copy");
        check(h, cast.test("degeneration", null) && cast.test("light_authority", null) && cast.test("apocalypse", null) && cast.test("cycle_of_fate", null) && cast.test("nation_of_the_dead", null), "One of five found nothing");
        // Pale Eye: what is far beneath dies of it
        Zombie weak = h.spawn(EntityType.ZOMBIE, 5, 2, 1);
        weak.setNoAi(true);
        check(h, com.mcslop.tensuralotm.link.SignaturePowers.gaze(p, weak) && !weak.isAlive(), "The weak one lives");
        one.setHealth(1000);
        two.setHealth(two.getMaxHealth());
        h.runAfterDelay(25, () -> {
            var risen = h.getLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(16), z -> z != one && z != two && z.isAlive() && z.getPersistentData().hasUUID("tensuralotm_risen"));      // the pack sends strangers by
            check(h, risen.size() == 1, "The dead should rise: " + risen);
            check(h, one.getHealth() < 1000, "The plague did nothing");
            one.setHealth(1000);
            check(h, cast.test("space_time_storm", null) & cast.test("thunder_authority", null), "Storm, thunder");
        });
        h.runAfterDelay(150, () -> {
            check(h, one.getHealth() <= 500 || !one.isAlive(), "Storm and thunder: " + one.getHealth() + ", caster " + p.isAlive() + " " + p.getHealth() + " " + p + ", " + one + ", aims at " + de.jakob.lotm.util.helper.AbilityUtil.getTargetLocation(p, 40, 2));
            h.getLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16), z -> z != p).forEach(net.minecraft.world.entity.Entity::discard);
            BeyonderData.clearBeyonderData(p);
            h.succeed();
        });
        });
    }

    // ---- the labyrinth -----------------------------------------------------------------------------------------------
    @Case(template = "empty", timeoutTicks = 100)
    public static void everyLabyrinthCanBeSolvedAndPays(GameTestHelper h) {
        for (long seed = 0; seed < 2000; seed++) check(h, com.mcslop.tensuralotm.labyrinth.Labyrinth.solvable(seed * 7919 + 3), "No way through the labyrinth of seed " + (seed * 7919 + 3));
        var r = net.minecraft.util.RandomSource.create(11);
        for (int f = 0; f < 4; f++) {
            int formulas = 0, own = 0, artifacts = 0;
            for (int i = 0; i < 400; i++) {
                List<net.minecraft.world.item.ItemStack> loot = com.mcslop.tensuralotm.labyrinth.Labyrinth.loot(f, "fool", r);
                check(h, loot.size() >= 3 && loot.size() <= 27 && loot.stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty), "Chest on floor " + (f + 1) + ": " + loot);
                for (var stack : loot) {
                    if (stack.getItem() instanceof de.jakob.lotm.beyonders.potions.PotionRecipeItem) {
                        formulas++;
                        if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().contains("fool")) own++;
                    }
                    if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("tensuralotm")) artifacts++;
                }
            }
            TensuraLotm.LOGGER.info("[test] 400 chests of floor {}: {} formulas, {} of them named after the fool pathway, {} artifacts", f + 1, formulas, own, artifacts);
            check(h, f == 0 ? formulas == 0 : formulas > 100, "Formulas on floor " + (f + 1) + ": " + formulas);
            check(h, f == 3 ? artifacts > 0 && artifacts < 60 : artifacts == 0, "Artifacts on floor " + (f + 1) + ": " + artifacts);
        }
        h.succeed();
    }

    /** A test server only makes the three dimensions of the game, so this one is made here, from the file the mod ships. */
    private static net.minecraft.server.level.ServerLevel labyrinth(net.minecraft.server.MinecraftServer server) {
        return world(server, com.mcslop.tensuralotm.labyrinth.Labyrinth.DIMENSION);
    }

    private static net.minecraft.server.level.ServerLevel world(net.minecraft.server.MinecraftServer server, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key) {
        if (server.getLevel(key) != null) return server.getLevel(key);
        try (var in = server.getResourceManager().openAsReader(key.location().withPath(name -> "dimension/" + name + ".json"))) {
            var stem = net.minecraft.world.level.dimension.LevelStem.CODEC.parse(server.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),
                    com.google.gson.JsonParser.parseReader(in)).getOrThrow();
            var executor = net.minecraft.server.MinecraftServer.class.getDeclaredField("executor");
            var storage = net.minecraft.server.MinecraftServer.class.getDeclaredField("storageSource");
            executor.setAccessible(true);
            storage.setAccessible(true);
            var level = new net.minecraft.server.level.ServerLevel(server, (java.util.concurrent.Executor) executor.get(server),
                    (net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess) storage.get(server),
                    new net.minecraft.world.level.storage.DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()), key, stem,
                    net.minecraft.server.level.progress.LoggerChunkProgressListener.create(0), false, 1, List.of(), false, null);
            server.forgeGetWorldMap().put(key, level);
            server.markWorldsDirty();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.LevelEvent.Load(level));
            return level;
        } catch (java.io.IOException | ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The player steps into the mist that has to be there. */
    private static void intoTheMist(ServerPlayer p, net.minecraft.core.BlockPos gate) {
        var state = p.level().getBlockState(gate);
        if (!state.is(com.mcslop.tensuralotm.labyrinth.Labyrinth.GATE.get())) throw new net.minecraft.gametest.framework.GameTestAssertException("No mist at " + gate + " but " + state);
        state.entityInside(p.level(), gate, p);
    }

    @Case(template = "empty", timeoutTicks = 2400, batch = "labyrinth")
    public static void theLabyrinthFromTheGateToTheSleeper(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var lab = labyrinth(server);
        if (server.getWorldData().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "maze-walker"), 2.5, 2.5);
        com.mcslop.tensuralotm.labyrinth.Labyrinth.renew(p);
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK));
        p.setInvulnerable(true);
        int west = com.mcslop.tensuralotm.labyrinth.Labyrinth.status(server).number() * 128;
        for (int x = -3; x < 9; x++) for (int z = -3; z < 8; z++) lab.setChunkForced(west + x, z, true);        // a test server lets nothing tick out there
        h.setBlock(2, 2, 2, com.mcslop.tensuralotm.labyrinth.Labyrinth.GATE.get());
        var home = p.position();
        int[] stage = {0}, since = {0};
        // what has to happen before the next step, and the step
        List<java.util.function.BooleanSupplier> steps = new java.util.ArrayList<>();
        java.util.function.Supplier<com.mcslop.tensuralotm.labyrinth.Labyrinth.Status> now = () -> com.mcslop.tensuralotm.labyrinth.Labyrinth.status(server);
        java.util.function.BiConsumer<Integer, String> go = (floor, kind) -> {
            var at = com.mcslop.tensuralotm.labyrinth.Labyrinth.room(server, floor, kind);
            p.teleportTo(lab, at.x, at.y, at.z, 0, 0);
        };
        steps.add(() -> {
            intoTheMist(p, h.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2)));
            return true;
        });
        steps.add(() -> p.level() == lab);
        steps.add(() -> {
            check(h, now.get().built() == 1 && lab.noCollision(p), "It should stand in the first room: " + now.get() + " " + p.position());
            check(h, !lab.getBlockState(p.blockPosition().below()).isAir(), "Nothing underfoot");
            return true;
        });
        for (int floor = 1; floor <= 4; floor++) {
            int f = floor;
            steps.add(() -> {
                var at = net.minecraft.core.BlockPos.containing(com.mcslop.tensuralotm.labyrinth.Labyrinth.room(server, f, "TREASURE")).offset(0, f == 3 ? 1 : 0, 2);
                check(h, lab.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest && !chest.isEmpty(), "No filled chest on floor " + f + ": " + lab.getBlockState(at));
                go.accept(f, "TREASURE");
                return true;
            });
            steps.add(() -> !lab.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(9, 4, 9)).isEmpty());        // somebody lives there
            if (f == 1) steps.add(() -> {
                go.accept(1, "TRAP");
                return true;
            });
            if (f == 1) steps.add(() -> !lab.getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class, p.getBoundingBox().inflate(9, 4, 9)).isEmpty());
            if (f == 2) steps.add(() -> {
                go.accept(2, "FALSE_DOOR");
                var from = p.position();
                intoTheMist(p, p.blockPosition().offset(-4, 0, -3));
                check(h, p.level() == lab && p.position().distanceTo(from) > 8, "The door should have lied: " + p.level().dimension() + " " + p.position() + " from " + from);
                return true;
            });
            steps.add(() -> {
                go.accept(f, "EXIT");
                return true;
            });
            steps.add(() -> now.get().guards().size() >= (f == 4 ? 4 : 1));
            if (f == 4) {
                steps.add(() -> {                                              // nobody stops them
                    try {
                        var m = com.mcslop.tensuralotm.labyrinth.Labyrinth.class.getDeclaredMethod("state", net.minecraft.server.level.ServerLevel.class);
                        m.setAccessible(true);
                        Object state = m.invoke(null, lab);
                        var ends = state.getClass().getDeclaredField("ritualEnds");
                        ends.setAccessible(true);
                        check(h, ends.getLong(state) > lab.getGameTime(), "No ritual");
                        ends.setLong(state, lab.getGameTime() + 1);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                    return true;
                });
                steps.add(() -> now.get().guards().size() == 1);
            }
            steps.add(() -> {
                check(h, now.get().opened() == f, "The way down is open too early: " + now.get());
                for (UUID id : now.get().guards()) {
                    LivingEntity guard = (LivingEntity) lab.getEntity(id);
                    check(h, guard != null, "The guardian of floor " + f + " is not there");
                    TensuraLotm.LOGGER.info("[test] floor {} is guarded by {}: {} health, {} damage", f, guard.getType(), guard.getMaxHealth(), guard.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
                    slay(guard, lab.damageSources().playerAttack(p));
                }
                return true;
            });
            steps.add(() -> now.get().built() == f + 1);
            if (f == 3) {
                steps.add(() -> {
                    p.setInvulnerable(false);
                    p.hasChangedDimension();
                    p.invulnerableTime = 0;
                    p.hurt(lab.damageSources().magic(), 1_000_000);
                    check(h, p.isAlive() && p.getHealth() > 0, "Dying in there should be no death");
                    p.setInvulnerable(true);
                    return true;
                });
                steps.add(() -> p.level() == h.getLevel());
                steps.add(() -> {
                    check(h, p.position().distanceTo(home) < 2.5 && p.getInventory().countItem(net.minecraft.world.item.Items.CLOCK) == 1, "They should wake at the gate with all they carried: " + p.position() + " not " + home + ", clocks " + p.getInventory().countItem(net.minecraft.world.item.Items.CLOCK));
                    com.mcslop.tensuralotm.labyrinth.Labyrinth.enter(p);
                    check(h, p.level() == lab && Math.abs(p.getY() - com.mcslop.tensuralotm.labyrinth.Labyrinth.room(server, 4, "START").y) < 1, "The gate should lead to the deepest open floor: " + p.position());
                    return true;
                });
            }
        }
        steps.add(() -> {
            go.accept(5, "");
            return true;
        });
        steps.add(() -> now.get().guards().size() == 1 && lab.getEntity(now.get().guards().iterator().next()) instanceof com.mcslop.tensuralotm.lostcontrol.LostControlEntity l && l.tickCount > 2);
        steps.add(() -> {
            LivingEntity sleeper = (LivingEntity) lab.getEntity(now.get().guards().iterator().next());
            TensuraLotm.LOGGER.info("[test] the Sleeper: {} Sequence {}, {} health", BeyonderData.getPathway(sleeper), BeyonderData.getSequence(sleeper), sleeper.getMaxHealth());
            check(h, BeyonderData.getSequence(sleeper) == 5, "The Sleeper is Sequence " + BeyonderData.getSequence(sleeper));
            slay(sleeper, lab.damageSources().playerAttack(p));
            if (sleeper.isAlive()) {                                           // some pathways (the Hanged Man) survive one deadly blow
                TensuraLotm.LOGGER.info("[test] the Sleeper got up again with {} health", sleeper.getHealth());
                check(h, !now.get().cleared() && now.get().guards().contains(sleeper.getUUID()), "A Sleeper that still stands must not count as defeated: " + now.get());
                slay(sleeper, lab.damageSources().playerAttack(p));
            }
            check(h, !sleeper.isAlive(), "The Sleeper should fall to the second deadly blow: " + sleeper.getHealth());
            return true;
        });
        steps.add(() -> now.get().cleared());
        steps.add(() -> {
            check(h, p.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof de.jakob.lotm.beyonders.potions.PotionRecipeItem), "No formula for the victory: " + p.getInventory().items);
            return true;
        });
        steps.add(() -> {                                                      // what is kept comes back the same
            try {
                var m = com.mcslop.tensuralotm.labyrinth.Labyrinth.class.getDeclaredMethod("state", net.minecraft.server.level.ServerLevel.class);
                m.setAccessible(true);
                var state = (net.minecraft.world.level.saveddata.SavedData) m.invoke(null, lab);
                var kept = state.save(new net.minecraft.nbt.CompoundTag(), server.registryAccess());
                var load = state.getClass().getDeclaredMethod("load", net.minecraft.nbt.CompoundTag.class, net.minecraft.core.HolderLookup.Provider.class);
                load.setAccessible(true);
                var again = ((net.minecraft.world.level.saveddata.SavedData) load.invoke(null, kept, server.registryAccess())).save(new net.minecraft.nbt.CompoundTag(), server.registryAccess());
                check(h, kept.equals(again) && kept.getInt("built") == 5 && kept.getLong("cleared_at") >= 0, "Kept " + kept + " but read " + again);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            return true;
        });
        steps.add(() -> since[0] > 90);
        steps.add(() -> {
            intoTheMist(p, p.blockPosition().offset(7, 0, 0));
            check(h, p.level() == h.getLevel() && p.position().distanceTo(home) < 2.5, "The mist should lead home: " + p.level().dimension() + " " + p.position());
            return true;
        });
        h.onEachTick(() -> {
            if (stage[0] >= steps.size()) return;
            if (p.level() == lab) p.hasChangedDimension();
            p.doTick();
            since[0]++;
            if (steps.get(stage[0]).getAsBoolean()) {
                stage[0]++;
                since[0] = 0;
                if (stage[0] == steps.size()) h.succeed();
            } else {
                check(h, since[0] < 300, "Stuck at step " + stage[0] + " of " + steps.size() + ": " + now.get() + ", they are at " + p.position() + " in " + p.level().dimension().location() + ", ticks " + p.tickCount + ", " + p.gameMode.getGameModeForPlayer() + ", " + lab.getDifficulty()
                        + ", creatures " + java.util.stream.StreamSupport.stream(lab.getAllEntities().spliterator(), false).map(e -> e.getType().toShortString() + " " + e.blockPosition().toShortString()).toList()
                        + ", chunk ticks " + lab.isPositionEntityTicking(p.blockPosition()) + ", loaded " + lab.areEntitiesLoaded(p.chunkPosition().toLong()));
            }
        });
    }

    // ---- 0.31.0: one idea of "my side", and the powers of Sequences 6 to 4 --------------------------------------------------

    private static Zombie still(GameTestHelper h, double x, double z) {
        Zombie one = h.spawn(EntityType.ZOMBIE, new net.minecraft.world.phys.Vec3(x, 2, z));
        one.setNoAi(true);
        one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).removeModifiers();    // one zombie in twenty is a leader, with up to four times the health
        one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        one.setHealth(200);
        one.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_BUTTON));
        return one;
    }

    /** Casts the first form as a slot does, wherever the wheel stands. */
    private static void fromSlot(GameTestHelper h, ServerPlayer p, String id, int wheel, LivingEntity at) {
        fromSlot(h, p, id, wheel, 0, at);
    }

    private static void fromSlot(GameTestHelper h, ServerPlayer p, String id, int wheel, int form, LivingEntity at) {
        var ability = (de.jakob.lotm.beyonders.abilities.core.SelectableAbility) de.jakob.lotm.LOTMCraft.abilityHandler.getById(id);
        if (at != null) p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        ability.setSelectedAbility(p, wheel);
        check(h, ability.getSelectedAbilityIndex(p.getUUID()) == wheel, "The wheel should stand at form " + wheel + " of " + id);
        ability.addSubAbilityOverride(p, form);
        ability.useAbility(h.getLevel(), p, false, false, false, false);
    }

    private static void strings(LivingEntity e, ServerPlayer p, boolean worm) {
        var mc = e.getData(ModAttachments.MARIONETTE_COMPONENT.get());
        mc.setMarionette(true);
        mc.setControllerUUID(p.getUUID().toString());
        mc.setHasWorm(worm);
    }

    /** Each mod knows the other's followers. */
    @Case(template = "empty", timeoutTicks = 100, batch = "lesser_side")
    public static void bothModsKnowWhoIsOnYourSide(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 1.5, 1.5);
        Zombie doll = still(h, 2.5, 1.5), named = still(h, 3.5, 1.5), stranger = still(h, 4.5, 1.5);
        strings(doll, p, false);
        TensuraStorages.getExistenceFrom(named).setPermanentOwner(p.getUUID());
        var wolf = h.spawn(EntityType.WOLF, 2, 2, 3);
        wolf.setNoAi(true);
        wolf.tame(p);
        for (LivingEntity mine : List.of(doll, named, wolf)) {
            check(h, p.isAlliedTo(mine) && mine.isAlliedTo(p), "Tensura should take it for an ally: " + mine);
            check(h, io.github.manasmods.tensura.util.SubordinateHelper.isAlly(p, mine), "Tensura's own question: " + mine);
            check(h, !com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 16).contains(mine), "No enemy: " + mine);
        }
        check(h, doll.isAlliedTo(named) && named.isAlliedTo(wolf), "They belong together");
        check(h, !de.jakob.lotm.util.helper.AbilityUtil.mayDamage(p, named) && !de.jakob.lotm.util.helper.AbilityUtil.mayTarget(p, named), "LOTM should spare the named");
        check(h, !de.jakob.lotm.util.helper.AbilityUtil.mayDamage(doll, named), "A marionette should spare the named");
        check(h, de.jakob.lotm.util.helper.AbilityUtil.mayDamage(p, doll), "What LOTM lets a controller do to a marionette stays");
        check(h, !p.isAlliedTo(stranger) && !stranger.isAlliedTo(p) && !stranger.isAlliedTo(doll) && de.jakob.lotm.util.helper.AbilityUtil.mayDamage(p, stranger)
                && com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 16).contains(stranger), "A stranger is an enemy");
        Zombie second = still(h, 5.5, 1.5);
        check(h, !stranger.isAlliedTo(second), "Two that belong to nobody are not on one side");
        for (int i = 0; i < 20_000; i++) stranger.isAlliedTo(second);                    // warm
        long at = System.nanoTime();
        for (int i = 0; i < 20_000; i++) stranger.isAlliedTo(second);
        double each = (System.nanoTime() - at) / 20_000.0;
        TensuraLotm.LOGGER.info("[test] one question of sides: {} ns", Math.round(each));
        check(h, each < 20_000, "Asking costs too much: " + each + " ns");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "lesser_fool")
    public static void lesserPowersOfTheFool(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 1.5, 1.5);
        Zombie one = still(h, 4.5, 2.5), two = still(h, 5.5, 4.5);
        var sources = h.getLevel().damageSources();
        // Shapeshifting: one of them, until the first blow
        one.setTarget(p);
        check(h, one.getTarget() == p, "To begin with it hunts you: " + one.getTarget());
        p.getData(ModAttachments.SHAPE_SHIFT).setShape("minecraft:zombie");
        one.setTarget(null);
        one.setTarget(p);
        check(h, one.getTarget() == null, "It should take you for its own");
        var spider = h.spawn(EntityType.SPIDER, 6, 2, 6);
        spider.setNoAi(true);
        spider.setTarget(p);
        check(h, spider.getTarget() == p, "A spider is no zombie's kin");
        spider.discard();
        check(h, com.mcslop.tensuralotm.link.LesserPowers.kin(ResourceLocation.parse("minecraft:zombie_villager"), one) && !com.mcslop.tensuralotm.link.LesserPowers.kin(ResourceLocation.parse("minecraft:husk"), one), "Kin by name");
        two.hurt(sources.playerAttack(p), 1);
        one.setTarget(p);
        check(h, one.getTarget() == p, "Now they know you");
        p.getData(ModAttachments.SHAPE_SHIFT).setShape("");
        one.setTarget(null);
        // Strings on the hand
        two.setHealth(200);
        check(h, com.mcslop.tensuralotm.link.LesserPowers.raiseHand(p, one) && two.getHealth() <= 189 && two.isAlive(), "It should strike its own: " + two.getHealth());
        var puppeteering = (com.mcslop.tensuralotm.mixin.PuppeteeringAccess) de.jakob.lotm.LOTMCraft.abilityHandler.getById("puppeteering_ability");
        int whole = puppeteering.tensuralotm$time(p, one, 1);
        TensuraLotm.LOGGER.info("[test] the threads take {} ticks", whole);
        puppeteering.tensuralotm$single().put(p.getUUID(), one);
        h.runAfterDelay(Math.max(whole / 2, 10) + 25, () -> {
            check(h, com.mcslop.tensuralotm.link.SignaturePowers.isMarked("strung", one), "From halfway the hands are yours (" + whole + " ticks in all)");
            float before = one.getHealth();
            one.invulnerableTime = 0;
            one.hurt(sources.mobAttack(two), 20);
            check(h, one.getHealth() == before, "Its companions should not tear it loose: " + one.getHealth() + " of " + before);
            puppeteering.tensuralotm$single().remove(p.getUUID());
            // The whole stage: the marionette casts what you cast, in the same form
            Zombie doll = still(h, 2.5, 5.5);
            strings(doll, p, true);
            var air = de.jakob.lotm.LOTMCraft.abilityHandler.getById("air_bullet_ability");
            int[] cast = {0};
            java.util.function.Consumer<de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent> ear = e -> {
                if (e.getEntity() == doll && e.getAbility() == air) cast[0]++;
            };
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent.class, ear);
            check(h, com.mcslop.tensuralotm.link.LesserPowers.wholeStage(p, air, 0, one) == 1, "One marionette on stage");
            check(h, com.mcslop.tensuralotm.link.LesserPowers.wholeStage(p, air, 0, one) == 0, "It rests between two performances");
            h.runAfterDelay(5, () -> {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(ear);
                check(h, cast[0] == 1 && doll.getTarget() == one, "The marionette should cast it once, at your target: " + cast[0] + ", " + doll.getTarget());
                // Which one is me?
                two.setTarget(p);
                check(h, two.getTarget() == p, "Before the swap it knows you");
                var was = p.position();
                try {
                    var swap = de.jakob.lotm.beyonders.abilities.fool.MarionetteControllingAbility.class.getDeclaredMethod("swapWithMarionette", net.minecraft.server.level.ServerLevel.class, ServerPlayer.class, LivingEntity.class);
                    swap.setAccessible(true);
                    swap.invoke(null, h.getLevel(), p, doll);
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException(ex);
                }
                check(h, doll.position().distanceTo(was) < 0.5, "They should have changed places");
                h.runAfterDelay(6, () -> {
                    check(h, two.getTarget() == doll, "It should go for the one with your face: " + two.getTarget());
                    two.setTarget(p);
                    check(h, two.getTarget() == doll, "However often it looks: " + two.getTarget());
                    two.hurt(sources.playerAttack(p), 1);
                    two.setTarget(p);
                    check(h, two.getTarget() == p, "Whoever you strike knows: " + two.getTarget());
                    h.succeed();
                });
            });
        });
    }

    @Case(template = "empty", timeoutTicks = 100, batch = "lesser_sun")
    public static void lesserPowersOfTheSun(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "sun", 4), 1.5, 1.5);
        Zombie eater = mobWithSkill(h, "tensura:predator");
        var skill = SkillAPI.getSkillsFrom(eater).getLearnedSkills().stream().filter(i -> i.getSkillId().toString().equals("tensura:predator")).findFirst().orElseThrow();
        com.mcslop.tensuralotm.link.LesserPowers.pressed(eater, skill);
        check(h, com.mcslop.tensuralotm.link.LesserPowers.sayItIsNot(p, eater) == 1, "God says it's not effective");
        check(h, skill.getCoolDown(0) >= 14 && com.mcslop.tensuralotm.link.DefenceSeal.isSealed(eater, skill), "Its last skill should be gone: " + skill.getCoolDown(0));
        // and by a real cast, from a slot, whatever the wheel stands at
        skill.setCoolDown(0, 0);
        fromSlot(h, p, "notary_debuff_ability", 1, eater);
        check(h, skill.getCoolDown(0) >= 14, "A real cast should reach it: " + skill.getCoolDown(0));
        // the light frees your side, in LOTM's own cleansing too
        var curse = io.github.manasmods.tensura.registry.effect.TensuraMobEffects.getReference(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.CURSE);
        var fear = io.github.manasmods.tensura.registry.effect.TensuraMobEffects.getReference(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.FEAR);
        var wolf = h.spawn(EntityType.WOLF, 2, 2, 3);
        wolf.setNoAi(true);
        wolf.tame(p);
        wolf.addEffect(new net.minecraft.world.effect.MobEffectInstance(curse, 600));
        wolf.addEffect(new net.minecraft.world.effect.MobEffectInstance(fear, 600));
        check(h, wolf.hasEffect(curse) && wolf.hasEffect(fear), "It should be cursed to begin with");
        check(h, com.mcslop.tensuralotm.link.LesserPowers.free(p, p.position()) >= 2 && !wolf.hasEffect(curse) && !wolf.hasEffect(fear), "Freed: " + wolf.getActiveEffects());
        wolf.addEffect(new net.minecraft.world.effect.MobEffectInstance(curse, 600));
        de.jakob.lotm.beyonders.abilities.sun.SunPurity.cleanse(wolf, p, 4);
        check(h, !wolf.hasEffect(curse), "LOTM's cleansing should take Tensura's curse");
        // nothing hides in the domain
        var gone = net.minecraft.world.effect.MobEffects.INVISIBILITY;
        var hidden = io.github.manasmods.tensura.registry.effect.TensuraMobEffects.getReference(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.PRESENCE_CONCEALMENT);
        for (LivingEntity e : List.of(eater, wolf)) {
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(gone, 600));
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(hidden, 600));
        }
        com.mcslop.tensuralotm.link.LesserPowers.cast(p, de.jakob.lotm.LOTMCraft.abilityHandler.getById("unshadowed_domain_ability"), 0, null, p.position());
        h.runAfterDelay(8, () -> {
            check(h, !eater.hasEffect(gone) && !eater.hasEffect(hidden), "It should stand in the open: " + eater.getActiveEffects());
            check(h, wolf.hasEffect(gone), "Yours may hide");
            check(h, !eater.addEffect(new net.minecraft.world.effect.MobEffectInstance(gone, 600)) && !eater.hasEffect(gone), "Nor may it hide again");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "lesser_death")
    public static void lesserPowersOfDeath(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "death", 4), 1.5, 1.5);
        // the seal upon the artifacts: ten minutes, ours as well
        check(h, !com.mcslop.tensuralotm.link.LesserPowers.sealed(p), "No seal yet");
        var seal = de.jakob.lotm.LOTMCraft.abilityHandler.getById("undying_seal_ability");
        seal.onAbilityUse(h.getLevel(), p);
        com.mcslop.tensuralotm.link.LesserPowers.cast(p, seal, 0, null, p.position());
        check(h, de.jakob.lotm.beyonders.abilities.death.UndyingSealAbility.isSealed(p.getUUID(), h.getLevel().getGameTime() + 11_000), "It should last ten minutes");
        double years = com.mcslop.tensuralotm.artifact.BloodVesselItem.years(p);
        for (int i = 0; i < 100; i++) com.mcslop.tensuralotm.artifact.BloodVesselItem.drain(p, true);
        check(h, com.mcslop.tensuralotm.artifact.BloodVesselItem.years(p) == years, "The vessel should drink nothing");
        // those who have just died get up
        Zombie dead = still(h, 4.5, 4.5);
        dead.hurt(h.getLevel().damageSources().playerAttack(p), Float.MAX_VALUE);
        if (dead.isAlive()) dead.kill();
        check(h, !dead.isAlive(), "It should be dead");
        fromSlot(h, p, "restruction_ability", 0, null);                               // LOTM takes a shortcut when the wheel stands at Release
        check(h, com.mcslop.tensuralotm.link.LesserPowers.getUp(p) == 0, "Nobody gets up twice");
        h.runAfterDelay(60, () -> {
            var risen = h.getLevel().getEntitiesOfClass(Zombie.class, p.getBoundingBox().inflate(40), z -> z.getPersistentData().hasUUID("tensuralotm_risen") && z.getPersistentData().getUUID("tensuralotm_risen").equals(p.getUUID()));
            check(h, !risen.isEmpty() && com.mcslop.tensuralotm.link.Allegiance.sameSide(p, risen.getFirst()), "One of yours should stand there: " + risen);
            // the Door to the Underworld keeps whoever dies at it
            var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 6.5));
            var door = de.jakob.lotm.entity.custom.ability_entities.death_pathway.UnderworldGateEntity.open(h.getLevel(), p, de.jakob.lotm.entity.custom.ability_entities.death_pathway.UnderworldGateEntity.Mode.SPIRITS, at, p.position());
            int had = com.mcslop.tensuralotm.mixin.SoulStoreAccess.tensuralotm$souls(p).size();
            Zombie last = still(h, 5.5, 5.5);
            last.hurt(h.getLevel().damageSources().playerAttack(p), Float.MAX_VALUE);
            if (last.isAlive()) last.kill();
            var souls = com.mcslop.tensuralotm.mixin.SoulStoreAccess.tensuralotm$souls(p);
            check(h, souls.size() == had + 1 && souls.getLast().getString("EntityType").equals("minecraft:zombie"), "Its soul should be yours: " + souls.size());
            de.jakob.lotm.entity.custom.ability_entities.death_pathway.UnderworldGateEntity.release(p.getUUID());
            if (door != null) door.discard();
            h.succeed();
        });
    }

    private static net.minecraft.world.entity.Mob tensuraMob(GameTestHelper h, String id, double x, double z) {
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:" + id));
        var m = (net.minecraft.world.entity.Mob) h.spawn(type, new net.minecraft.world.phys.Vec3(x, 2, z));
        m.setPersistenceRequired();
        return m;
    }

    /** Holy is holy, the mind is the spirit, and a daemon is evil, whichever mod asks. */
    @Case(template = "empty", timeoutTicks = 60, batch = "shared_nature")
    public static void sharedNature(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "sun", 5), 1.5, 1.5);
        var helper = io.github.manasmods.tensura.damage.TensuraDamageHelper.class;
        Zombie z = still(h, 4.5, 4.5);
        var holy = de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.PURIFICATION, p);
        var mind = de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.MIND_BASED, p);
        var lost = de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.LOOSING_CONTROL, p);
        check(h, !io.github.manasmods.tensura.damage.TensuraDamageHelper.isHoly(holy), "Tensura should not know it by itself");
        for (var source : List.of(holy, mind, lost)) {
            z.invulnerableTime = 0;
            z.hurt(source, 1);
        }
        check(h, io.github.manasmods.tensura.damage.TensuraDamageHelper.isHoly(holy), "Purification should be holy in " + helper.getSimpleName());
        check(h, io.github.manasmods.tensura.damage.TensuraDamageHelper.isSpiritual(mind), "An attack on the mind should be spiritual");
        check(h, !io.github.manasmods.tensura.damage.TensuraDamageHelper.isSpiritual(lost), "Losing control comes from within");
        for (String id : List.of("lesser_daemon", "greater_daemon", "arch_daemon")) {
            var daemon = tensuraMob(h, id, 5.5, 2.5);
            check(h, de.jakob.lotm.beyonders.abilities.sun.SunPurity.isEvil(daemon), id + " should be evil to the Sun");
            check(h, de.jakob.lotm.beyonders.abilities.twilight_giant.ArsenalOfDawnAbility.isEvil(daemon), id + " should be evil to the Dawn");
            daemon.discard();
        }
        var orc = tensuraMob(h, "orc", 5.5, 2.5);
        check(h, !de.jakob.lotm.beyonders.abilities.sun.SunPurity.isEvil(orc), "An orc is only an orc");
        orc.discard();
        h.succeed();
    }

    /** LOTM says "that one", and a creature with a brain of its own listens. */
    @Case(template = "empty", timeoutTicks = 200, batch = "brains_obey")
    public static void tensuraBrainsObey(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 5), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 4.5, 4.5);
        Zombie one = still(h, 6.5, 2.5), two = still(h, 2.5, 6.5);
        alone(h, p, orc, one, two);
        var memory = net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET;
        orc.getBrain().setMemory(memory, one);
        check(h, orc.getTarget() == one, "The brain's enemy comes first: " + orc.getTarget());
        orc.setTarget(two);
        check(h, orc.getTarget() == two, "It should turn on whom it was told: " + orc.getTarget());
        orc.setTarget(null);
        check(h, orc.getTarget() == null && !orc.getBrain().hasMemoryValue(memory), "And stop when told: " + orc.getTarget());
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(orc, p), "It should serve you");
        orc.getBrain().setMemory(memory, p);
        h.runAfterDelay(15, () -> {
            check(h, orc.getTarget() != p, "It should not hunt its master");
            p.setLastHurtMob(one);
            h.runAfterDelay(25, () -> {
                check(h, orc.getTarget() == one, "It should fight whom you fight: " + orc.getTarget());
                orc.getData(ModAttachments.SUBORDINATE_COMPONENT.get()).setShouldAttack(false);
                h.runAfterDelay(25, () -> {
                    check(h, orc.getTarget() == null, "Told to keep the peace, it keeps it: " + orc.getTarget());
                    h.succeed();
                });
            });
        });
    }

    /** Fooling's four new forms, cast from a Tensura slot, on Tensura's own creatures. */
    @Case(template = "empty", timeoutTicks = 400, batch = "fooling_forms")
    public static void foolingForms(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 0), 1.5, 1.5);
        BeyonderData.setSpirituality(p, 1_000_000f);
        String id = "fooling_ability";
        var fooling = de.jakob.lotm.LOTMCraft.abilityHandler.getById(id);
        check(h, fooling instanceof com.mcslop.tensuralotm.link.FoolingForms && ((com.mcslop.tensuralotm.link.FoolingForms) fooling).getAbilityNamesCopy().length == 7, "Fooling should have seven forms: " + fooling);
        check(h, fooling.getRequirements().equals(java.util.Map.of("fool", 0)), "Still the Fool's: " + fooling.getRequirements());
        long same = de.jakob.lotm.LOTMCraft.abilityHandler.getAbilities().stream().filter(a -> a.getId().equals(id)).count();
        check(h, same == 1, "There should be one Fooling, not " + same);
        var a = tensuraMob(h, "orc", 3.5, 4.5);
        var b = tensuraMob(h, "orc", 5.5, 4.5);
        alone(h, p, a, b);
        for (var m : List.of(a, b)) {
            m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
            m.setHealth(400);
        }
        var sources = h.getLevel().damageSources();
        // loyalty
        fromSlotAgain(h, p, id, com.mcslop.tensuralotm.link.FoolingForms.LOYALTY, a);
        check(h, a.getTarget() == b && b.getTarget() == a, "Friends for foes: " + a.getTarget() + " / " + b.getTarget());
        a.setTarget(p);
        check(h, a.getTarget() == b, "Nothing else matters to it: " + a.getTarget());
        float was = b.getHealth();
        b.invulnerableTime = 0;
        b.hurt(sources.mobAttack(a), 1);
        TensuraLotm.LOGGER.info("[test] a blow between friends: {} to {}", was, b.getHealth());
        check(h, b.getHealth() < was - 5, "They should mean it: " + was + " to " + b.getHealth());
        h.runAfterDelay(250, () -> {
            check(h, !com.mcslop.tensuralotm.link.FoolingForms.atOdds(a, b), "It should wear off");
            p.setHealth(p.getMaxHealth());
            bringHere(h, p, 1.5, 1.5);
            if (!a.isAlive()) throw new IllegalStateException("It died too early");
            a.setHealth(400);
            a.setNoAi(true);
            a.setTarget(p);
            // senses
            fromSlotAgain(h, p, id, com.mcslop.tensuralotm.link.FoolingForms.SENSES, a);
            check(h, a.getTarget() == null, "It should have lost you: " + a.getTarget());
            float mine = p.getHealth();
            p.invulnerableTime = 0;
            p.hurt(sources.mobAttack(a), 10);
            check(h, p.getHealth() == mine, "It strikes where you are not: " + p.getHealth() + " of " + mine);
            // body
            fromSlotAgain(h, p, id, com.mcslop.tensuralotm.link.FoolingForms.BODY, a);
            check(h, com.mcslop.tensuralotm.link.SignaturePowers.isMarked("reversed", a), "Its body should be fooled");
            float whole = a.getHealth();
            a.heal(20);
            check(h, a.getHealth() < whole, "Healing should harm: " + whole + " to " + a.getHealth());
            // skills: what it casts may come back to it, its plain blows do not
            fromSlotAgain(h, p, id, com.mcslop.tensuralotm.link.FoolingForms.SKILLS, a);
            check(h, com.mcslop.tensuralotm.link.SignaturePowers.isMarked("backfire", a), "Its skills should be fooled");
            Zombie other = still(h, 6.5, 6.5);
            var arrow = h.spawn(EntityType.SNOWBALL, 4, 4, 4);
            int back = 0, hurt = 0;
            for (int i = 0; i < 40; i++) {
                a.setHealth(400);
                float before = a.getHealth();
                other.invulnerableTime = 0;
                other.setHealth(150);
                other.hurt(sources.mobProjectile(arrow, a), 4);
                if (a.getHealth() < before) hurt++;
                if (other.getHealth() == 150) back++;                  // what lands heals: its body is still fooled
            }
            check(h, hurt == 1, "A volley should cost it once: " + hurt);
            check(h, back > 5 && back < 35, "About half should come back: " + back + " of 40");
            TensuraLotm.LOGGER.info("[test] {} of 40 came back", back);
            h.succeed();
        });
    }

    private static void fromSlotAgain(GameTestHelper h, ServerPlayer p, String id, int form, LivingEntity at) {
        BeyonderData.setSpirituality(p, 1_000_000f);
        p.getData(ModAttachments.COOLDOWN_COMPONENT).removeAllCooldowns();
        fromSlot(h, p, id, 0, form, at);
    }

    // ---- 0.34.0: the skill links ---------------------------------------------------------------------------------------------------
    /** Somebody with a skill of Tensura's and the means to use it. */
    private static ManasSkillInstance given(ServerPlayer p, ManasSkill s, boolean mastered) {
        for (var max : List.of(TensuraAttributes.MAX_MAGICULE, TensuraAttributes.MAX_AURA)) if (p.getAttribute(max) != null) p.getAttribute(max).setBaseValue(1_000_000);
        var existence = TensuraStorages.getExistenceFrom(p);
        existence.setMagicule(900_000);
        existence.setAura(900_000);
        ManasSkillInstance i = s.createDefaultInstance();
        i.setMastery(0);
        i.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        i.getOrCreateTag().putBoolean("NoSoulEnergyCost", true);        // Mysticism (full pack) refuses unique skills to whoever was born with too little of it
        SkillHelper.learnSkill(p, i, -1, null);
        ManasSkillInstance known = skill(p, s).orElseThrow();
        if (mastered) known.setMastery(known.getMaxMastery());
        return known;
    }

    private static boolean press(ServerPlayer p, ManasSkill s, int mode) {
        ManasSkillInstance i = skill(p, s).orElseThrow();
        for (int m = 0; m < i.getModes(); m++) i.setCoolDown(0, m);
        TensuraStorages.getAbilityFrom(p).setAbilitySlot(0, s, mode);
        return SkillAPI.getSkillsFrom(p).startHoldSkill(i.getSkillId(), 0, mode);
    }

    private static void used(GameTestHelper h, LivingEntity by, LivingEntity on, Ability a) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent(h.getLevel(), by.position(), by, on, a, new String[0], 0, 0));
    }

    private static ManasSkill unique(java.util.function.Supplier<? extends ManasSkill> s) {
        return s.get();
    }

    /** A shot of a creature's, which is one of its skills. @return how much it did */
    private static float shot(GameTestHelper h, net.minecraft.world.entity.Mob by, LivingEntity at) {
        var arrow = new net.minecraft.world.entity.projectile.Snowball(h.getLevel(), by);
        at.setHealth(at.getMaxHealth());
        at.invulnerableTime = 0;
        at.hurt(h.getLevel().damageSources().mobProjectile(arrow, by), 20);
        return at.getMaxHealth() - at.getHealth();
    }

    /** 1 and 2: a forbidden zone stops Tensura's skills, the law weakens and strengthens them, and seals the last one. */
    @Case(template = "empty", timeoutTicks = 200, batch = "skill_laws")
    public static void lawsReachSkills(GameTestHelper h) {
        var justice = de.jakob.lotm.beyonders.abilities.justiciar.ProhibitionAbility.ACTIVE_ZONES;
        ServerPlayer judge = bringHere(h, beyonder(h, "justiciar", 2), 1.5, 1.5);
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "lawless-test"), 3.5, 3.5);
        var reverser = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.REVERSER);
        given(p, reverser, false);
        var orc = tensuraMob(h, "orc", 5.5, 2.5);
        orc.setNoAi(true);
        Zombie z = still(h, 6.5, 6.5);
        alone(h, judge, orc, z);
        check(h, press(p, reverser, 2), "Without a law the skill works");
        float plain = shot(h, orc, z);
        check(h, plain > 0, "The shot should hurt");
        var zone = new de.jakob.lotm.beyonders.abilities.justiciar.ProhibitionAbility.ProhibitionZone(judge.getUUID(),
                de.jakob.lotm.beyonders.abilities.justiciar.ProhibitionAbility.ProhibitionType.BEYONDER_ABILITIES, judge.position(), h.getLevel(), h.getLevel().getGameTime() + 1000, 2);
        justice.add(zone);
        boolean pressed = press(p, reverser, 2);
        float forbidden = shot(h, orc, z);
        justice.remove(zone);
        refute(h, pressed, "In the zone no skill works");
        check(h, forbidden == 0, "Nor a creature's: " + forbidden);
        com.mcslop.tensuralotm.link.SkillLaws.law(h.getLevel(), judge, 0);
        float weak = shot(h, orc, z);
        check(h, weak > 0 && weak < plain * 0.4f, "Weakened: " + weak + " of " + plain);
        com.mcslop.tensuralotm.link.SkillLaws.law(h.getLevel(), judge, 1);
        float both = shot(h, orc, z);
        check(h, both > weak * 1.5f, "Strengthened: " + both + " after " + weak);
        judge.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
        for (var max : List.of(TensuraAttributes.MAX_MAGICULE, TensuraAttributes.MAX_AURA)) p.getAttribute(max).setBaseValue(1000);      // a god's equal would not be bound
        p.setInvulnerable(false);                                                                            // as Tensura has everyone be until they chose a race
        com.mcslop.tensuralotm.link.SkillLaws.law(h.getLevel(), judge, 3);
        refute(h, press(p, reverser, 2), "The last skill should be sealed");
        bringHere(h, p, 1.5, 7.5);                                                                           // out of the judge's sight
        judge.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, orc.getEyePosition());
        com.mcslop.tensuralotm.link.SkillLaws.law(h.getLevel(), judge, 3);
        check(h, shot(h, orc, z) == 0, "A sealed creature's skills do nothing");
        z.invulnerableTime = 0;
        z.setHealth(200);
        z.hurt(h.getLevel().damageSources().mobAttack(orc), 10);
        check(h, z.getHealth() < 200, "Its fists still do");
        h.succeed();
    }

    /** 4: bad luck makes skills misfire, good luck pays for them. */
    @Case(template = "empty", timeoutTicks = 200, batch = "skill_luck")
    public static void luckTouchesSkills(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "luckless-test"), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 5.5, 2.5);
        orc.setNoAi(true);
        Zombie z = still(h, 6.5, 6.5);
        alone(h, p, orc, z);
        var reverser = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.REVERSER);
        given(p, reverser, false);
        var luck = p.getData(ModAttachments.LUCK_COMPONENT.get());
        int[] worked = new int[2];
        for (int bad = 0; bad < 2; bad++) {
            for (int i = 0; i < 100; i++) {
                luck.setLuck(bad == 1 ? -1200 : 0);
                p.setHealth(p.getMaxHealth());
                p.invulnerableTime = 0;
                if (press(p, reverser, 2)) worked[bad]++;
                check(h, p.isAlive(), "Bad luck alone kills nobody");
            }
        }
        TensuraLotm.LOGGER.info("[test] worked {} of 100, unlucky {}", worked[0], worked[1]);
        check(h, worked[0] == 100, "Nothing fails without bad luck: " + worked[0]);
        check(h, worked[1] > 40 && worked[1] < 88, "About a third should fail: " + worked[1]);
        check(h, com.mcslop.tensuralotm.link.SkillLaws.freeChance(1200) == 0.25 && com.mcslop.tensuralotm.link.SkillLaws.misfireChance(0) == 0, "The steps of luck");
        luck.setLuck(0);
        orc.getData(ModAttachments.LUCK_COMPONENT.get()).setLuck(-5000);
        int[] hit = new int[1], shots = new int[1];
        h.onEachTick(() -> {
            if (h.getTick() % 12 != 0 || shots[0] >= 14) return;
            orc.setHealth(orc.getMaxHealth());
            orc.getData(ModAttachments.LUCK_COMPONENT.get()).setLuck(-5000);
            shots[0]++;
            if (shot(h, orc, z) > 0) hit[0]++;
        });
        h.runAfterDelay(180, () -> {
            check(h, shots[0] == 14 && hit[0] > 0 && hit[0] < 14, "Half of an unlucky creature's shots fail: " + hit[0] + " of " + shots[0]);
            h.succeed();
        });
    }

    /** 3: Recording and Replicating take a skill used nearby; a recorded one is used up. */
    @Case(template = "empty", timeoutTicks = 400, batch = "recorded_skills")
    public static void skillsAreRecorded(GameTestHelper h) {
        ServerPlayer door = bringHere(h, beyonder(h, "door", 2), 1.5, 1.5);
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "watched-test"), 4.5, 4.5);
        alone(h, door);
        var reverser = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.REVERSER);
        var known = given(p, reverser, false);
        given(door, unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.SLOTH), false);              // and the means to use one
        var recording = LOTMCraft.abilityHandler.getById("recording_ability");
        check(h, recording != null && LOTMCraft.abilityHandler.getById("replicating_ability") != null, "Both abilities exist");
        check(h, press(p, reverser, 2), "It works");
        refute(h, skill(door, reverser).isPresent(), "Nothing is taken with the book closed");
        int tries = 0;
        while (skill(door, reverser).isEmpty() && tries++ < 60) {                                           // half of them fail
            used(h, door, null, recording);
            com.mcslop.tensuralotm.link.RecordedSkills.witnessed(h.getLevel(), still(h, 3.5, 3.5), known);
        }
        alone(h, door);
        TensuraLotm.LOGGER.info("[test] recorded after {} tries", tries);
        var taken = skill(door, reverser).orElse(null);
        check(h, taken != null && taken.isTemporarySkill(), "It should be recorded: " + taken);
        for (int i = 0; i < 3; i++) check(h, press(door, reverser, 2), "Use " + (i + 1) + " should work");
        refute(h, press(door, reverser, 2), "There is no fourth");
        h.runAfterDelay(110, () -> {
            refute(h, skill(door, reverser).isPresent(), "The used up one should be gone");
            var replicating = (de.jakob.lotm.beyonders.abilities.core.ToggleAbility) LOTMCraft.abilityHandler.getById("replicating_ability");
            replicating.useAbility(h.getLevel(), door);
            TensuraLotm.LOGGER.info("[test] replicating runs: {}", replicating.isActiveForEntity(door));
            check(h, replicating.isActiveForEntity(door), "Replicating should run");
            for (int i = 0; i < 8; i++) {
                refute(h, skill(door, reverser).isPresent(), "Not after only " + i);
                com.mcslop.tensuralotm.link.RecordedSkills.witnessed(h.getLevel(), still(h, 3.5, 3.5), known);
            }
            alone(h, door);
            check(h, skill(door, reverser).isPresent(), "Eight looks at a Unique Skill are enough");
            for (int i = 0; i < 6; i++) check(h, press(door, reverser, 2), "A replicated one is not used up");
            h.succeed();
        });
    }

    /** 5: a creature's mind breaks in stages. */
    @Case(template = "empty", timeoutTicks = 700, batch = "minds_break")
    public static void mindsBreakInStages(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "visionary", 4), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 4.5, 4.5);
        Zombie z = still(h, 6.5, 4.5);
        alone(h, p, orc, z);
        orc.setNoAi(true);
        var mind = orc.getData(ModAttachments.SANITY_COMPONENT.get());
        mind.setSanity(0.5f);
        orc.setTarget(z);
        boolean[] froze = new boolean[1];
        h.onEachTick(() -> froze[0] |= com.mcslop.tensuralotm.link.SignaturePowers.isMarked("mind_frozen", orc));
        for (int t = 5; t < 400; t += 5) h.runAfterDelay(t, () -> {
            mind.setSanity(0.5f);
            orc.setTarget(z);
        });
        h.runAfterDelay(405, () -> {                                                                         // one chance in four, twice a second
            check(h, com.mcslop.tensuralotm.link.MindLink.stage(orc) == 1 && froze[0], "It should hesitate: " + com.mcslop.tensuralotm.link.MindLink.stage(orc) + " " + froze[0]);
            orc.setTarget(null);
            mind.setSanity(0.25f);
            h.runAfterDelay(15, () -> {
                check(h, com.mcslop.tensuralotm.link.MindLink.stage(orc) == 2 && orc.getTarget() == z, "It should turn on who is nearest: " + orc.getTarget());
                mind.setSanity(0.1f);
                com.mcslop.tensuralotm.link.MindLink.serve(orc, p);
                check(h, com.mcslop.tensuralotm.link.Allegiance.sameSide(orc, p), "It is yours now");
                check(h, io.github.manasmods.tensura.util.SubordinateHelper.isSubordinate(p, orc), "Tensura says so too");
                p.setLastHurtMob(z);
                h.runAfterDelay(15, () -> {
                    check(h, orc.getTarget() == z, "It should fight whom you fight: " + orc.getTarget());
                    mind.setSanity(0.9f);
                    h.runAfterDelay(15, () -> {
                        check(h, com.mcslop.tensuralotm.link.MindLink.stage(orc) == 0 && !com.mcslop.tensuralotm.link.Allegiance.sameSide(orc, p), "A mended mind is its own");
                        h.succeed();
                    });
                });
            });
        });
    }

    /** 6: asleep is asleep in both mods, and so is awake. */
    @Case(template = "empty", timeoutTicks = 200, batch = "shared_sleep")
    public static void sleepIsShared(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "darkness", 5), 1.5, 1.5);
        Zombie a = still(h, 4.5, 4.5), b = still(h, 6.5, 2.5);
        alone(h, p, a, b);
        var sleep = TensuraMobEffects.getReference(TensuraMobEffects.SLEEP);
        var asleep = de.jakob.lotm.effect.ModEffects.ASLEEP;
        a.setInvulnerable(true);                                                                             // the light of a test next door would wake them
        b.setInvulnerable(true);
        a.addEffect(new net.minecraft.world.effect.MobEffectInstance(sleep, 1000, 0));
        b.addEffect(new net.minecraft.world.effect.MobEffectInstance(asleep, 1000, 0));
        h.runAfterDelay(4, () -> {
            check(h, a.hasEffect(asleep), "Tensura's sleeper sleeps for LOTMCraft");
            check(h, b.hasEffect(sleep), "LOTMCraft's sleeper sleeps for Tensura");
            check(h, de.jakob.lotm.beyonders.abilities.darkness.NightmareAbility.isDreaming(a), "And dreams");
            a.removeEffect(sleep);
            b.removeEffect(asleep);
            h.runAfterDelay(4, () -> {
                refute(h, a.hasEffect(asleep) || a.hasEffect(sleep), "Woken in one, woken in both");
                refute(h, b.hasEffect(asleep) || b.hasEffect(sleep), "The other way round too");
                h.succeed();
            });
        });
    }

    /** 7: Usurper and Pride take the ability that hit you. */
    @Case(template = "empty", timeoutTicks = 200, batch = "copied_abilities")
    public static void abilitiesAreCopied(GameTestHelper h) {
        ServerPlayer caster = bringHere(h, beyonder(h, "red_priest", 5), 4.5, 4.5);
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "usurper-test"), 1.5, 1.5);
        alone(h, p);
        Ability fire = LOTMCraft.abilityHandler.getAbilities().stream().filter(a -> a.getRequirements().getOrDefault("red_priest", -1) >= 5 && a.canBeCopied && !a.cannotBeStolen && a.canBeUsedInArtifact
                && !(a instanceof de.jakob.lotm.beyonders.abilities.core.ToggleAbility) && !a.hasHold() && com.mcslop.tensuralotm.skill.AbilityCast.forms(p, a) > 0 && BridgeSkills.forAbility(a.getId()) != null).findFirst().orElseThrow();
        LotmAbilitySkill copy = BridgeSkills.forAbility(fire.getId());
        var usurper = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.USURPER);
        given(p, usurper, true);
        int tries = 0;
        while (skill(p, copy).isEmpty() && tries++ < 30) {
            used(h, caster, p, fire);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, caster.getEyePosition());
            press(p, usurper, 1);
        }
        TensuraLotm.LOGGER.info("[test] {} taken after {} tries", fire.getId(), tries);
        var taken = skill(p, copy).orElse(null);
        check(h, taken != null && taken.isTemporarySkill() && com.mcslop.tensuralotm.link.DevouredPowers.isDevoured(taken), "Usurper should copy " + fire.getId() + ": " + taken);
        refute(h, caster.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT.get()).isSpecificAbilityDisabled(fire.getId()), "A copy leaves the original");
        check(h, taken.canActivateSkill(p, 0), "It should be usable by somebody without a pathway");
        SkillAPI.getSkillsFrom(p).forgetSkill(copy);
        tries = 0;
        while (skill(p, copy).isEmpty() && tries++ < 30) {
            used(h, caster, p, fire);
            press(p, usurper, 0);
        }
        check(h, skill(p, copy).isPresent() && caster.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT.get()).isSpecificAbilityDisabled(fire.getId()), "Robbing takes it away");
        SkillAPI.getSkillsFrom(p).forgetSkill(copy);
        var pride = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.PRIDE);
        var proud = given(p, pride, true);
        tries = 0;
        while (skill(p, copy).isEmpty() && tries++ < 60) {
            proud.setCoolDown(0, 0);
            used(h, caster, p, fire);
        }
        check(h, skill(p, copy).isPresent(), "Pride should learn it by being hit");
        h.succeed();
    }

    /** 8 and 9: Reverser turns luck, powers and effects around; Falsifier hides. */
    @Case(template = "empty", timeoutTicks = 200, batch = "turned_powers")
    public static void cursesTurnAndLiesHide(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 5), 1.5, 1.5);
        Zombie z = still(h, 6.5, 6.5);
        alone(h, p, z);
        var reverser = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.REVERSER);
        given(p, reverser, false);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition().add(0, 10, 0));
        var luck = p.getData(ModAttachments.LUCK_COMPONENT.get());
        var powers = p.getData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get());
        luck.setLuck(-100);                                                                                  // not yet enough to make the skill itself fail
        powers.addMultiplier("law_weaken", 0.25f);
        powers.addMultiplier("somebody_elses", 0.5f);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(de.jakob.lotm.effect.ModEffects.MENTAL_PLAGUE, 400, 0));
        check(h, press(p, reverser, 1), "Reverser should work");
        check(h, luck.getLuck() == 100, "Bad luck should turn: " + luck.getLuck());
        check(h, powers.modifiers.get("law_weaken").multiplier() == 1.5f && powers.modifiers.get("somebody_elses").multiplier() == 0.5f, "The law's curse should turn, nothing else: " + powers.modifiers);
        check(h, p.hasEffect(de.jakob.lotm.effect.ModEffects.INCREASED_INTELLIGENCE) && !p.hasEffect(de.jakob.lotm.effect.ModEffects.MENTAL_PLAGUE), "The plague should turn: " + p.getActiveEffects());
        check(h, com.mcslop.tensuralotm.link.TurnedPowers.turn(p, false) && luck.getLuck() == -100, "And back, as an enemy would: " + luck.getLuck());
        luck.setLuck(0);
        powers.modifiers.clear();
        // Falsifier
        var hidden = TensuraMobEffects.getReference(TensuraMobEffects.FALSIFIER);
        int bare = com.mcslop.tensuralotm.link.TurnedPowers.concealment(p);
        refute(h, com.mcslop.tensuralotm.link.TurnedPowers.deceives(p, z), "No lie yet");
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(hidden, 400, 0));
        check(h, bare == 0 && com.mcslop.tensuralotm.link.TurnedPowers.concealment(p) == 10, "It should be harder to divine");
        check(h, com.mcslop.tensuralotm.link.TurnedPowers.deceives(p, z), "And hidden from spirit vision");
        check(h, de.jakob.lotm.beyonders.abilities.abyss.passives.DevilBloodlines.DevilBloodlineAbilites.Phantom.PhantomDetectionUtil.isHiddenFromSpiritVision(z, p), "LOTMCraft should agree");
        refute(h, com.mcslop.tensuralotm.link.TurnedPowers.mask(p).equals("fool"), "A lie is never the truth");
        h.succeed();
    }

    /** 10: who sees fate survives one deadly blow. */
    @Case(template = "empty", timeoutTicks = 200, batch = "fate_cheated")
    public static void fateIsCheatedOnce(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "tuner-test"), 1.5, 1.5);
        ServerPlayer foe = bringHere(h, beyonder(h, "red_priest", 5), 4.5, 4.5);
        alone(h, p);
        given(p, unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.TUNER), false);
        p.getData(ModAttachments.LUCK_COMPONENT.get()).setLuck(0);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(TensuraMobEffects.getReference(TensuraMobEffects.FUTURE_VISION), 400, 0));
        foe.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
        Ability fire = LOTMCraft.abilityHandler.getAbilities().stream().filter(a -> a.getRequirements().containsKey("red_priest")).findFirst().orElseThrow();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent(foe, fire));
        check(h, com.mcslop.tensuralotm.link.SignaturePowers.isMarked("foreseen", p), "It should be foreseen");
        var deadly = de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.BEYONDER_GENERIC, foe);
        p.setHealth(0);                                                                                      // who is alive does not die, says LOTMCraft
        var first = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, deadly);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(first);                                        // Tensura's own Tuner sees to the first of each kind
        check(h, first.isCanceled(), "Tensura's Tuner should have seen to this one");
        p.setHealth(0);
        first = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, deadly);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(first);
        TensuraLotm.LOGGER.info("[test] fate: canceled {} health {} luck {} ready {}", first.isCanceled(), p.getHealth(), p.getData(ModAttachments.LUCK_COMPONENT.get()).getLuck(), p.getPersistentData().getLong("tensuralotm_fate"));
        check(h, first.isCanceled() && p.getHealth() > 1, "Fate should be cheated: " + p.getHealth());
        check(h, p.getData(ModAttachments.LUCK_COMPONENT.get()).getLuck() < 0, "It costs luck");
        check(h, p.getPersistentData().getLong("tensuralotm_fate") > h.getLevel().getGameTime() + 11_000, "And cannot be done again soon");
        h.succeed();
    }

    /** 11 and 12: Bewilder sends followers of both mods, and sin feeds the Abyss. */
    @Case(template = "empty", timeoutTicks = 200, batch = "sins_and_followers")
    public static void sinsFeedAndFollowersObey(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "abyss", 4), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 3.5, 6.5);
        orc.setNoAi(true);
        Zombie z = still(h, 6.5, 1.5);
        alone(h, p, orc, z);
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(orc, p), "It should serve you");
        check(h, p.getUUID().equals(com.mcslop.tensuralotm.link.Allegiance.followed(orc)) && io.github.manasmods.tensura.util.SubordinateHelper.isSubordinate(p, orc), "In Tensura's eyes too");
        refute(h, io.github.manasmods.tensura.util.SubordinateHelper.isSubordinate(p, z), "But not everyone");
        var bewilder = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.BEWILDER);
        given(p, bewilder, true);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        press(p, bewilder, 0);
        SkillAPI.getSkillsFrom(p).forgetSkill(bewilder);
        var mind = p.getData(ModAttachments.SANITY_COMPONENT.get());
        var powers = p.getData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get());
        mind.setSanity(1);
        var wrath = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.WRATH);
        given(p, wrath, false);
        press(p, wrath, 0);
        int once = com.mcslop.tensuralotm.link.FateLink.sins(p);
        float left = mind.getSanity();
        for (int i = 0; i < 4; i++) press(p, wrath, 0);
        TensuraLotm.LOGGER.info("[test] sins {} then {}, sanity {} then {}", once, com.mcslop.tensuralotm.link.FateLink.sins(p), left, mind.getSanity());
        check(h, once == 2 && com.mcslop.tensuralotm.link.FateLink.sins(p) == 5, "Wrath is the Abyss's own: " + once + ", then " + com.mcslop.tensuralotm.link.FateLink.sins(p));
        check(h, Math.abs(powers.modifiers.get("tensuralotm_sin").multiplier() - 1.5f) < 0.01f, "Half as strong again: " + powers.modifiers);
        check(h, left < 1 && mind.getSanity() < left, "Sin costs sanity: " + left + ", " + mind.getSanity());
        mind.setSanity(0.16f);
        press(p, wrath, 0);
        check(h, mind.getSanity() > 0.15f, "But never all of it: " + mind.getSanity());
        mind.setSanity(1);
        h.runAfterDelay(6, () -> {
            check(h, orc.getTarget() == z, "Your follower should turn on whom you bewildered: " + orc.getTarget());
            h.succeed();
        });
    }

    /** The castle's owner on their own, standing before the Door of Light. */
    private static ServerPlayer beforeTheDoor(GameTestHelper h, String name, int sequence) {
        ServerPlayer p = mockSurvivalPlayer(h, name);
        var server = h.getLevel().getServer();
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", server);
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        BeyonderData.setBeyonder(p, "fool", sequence, true, false, true, false, true, true);
        check(h, de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle"), "Could not claim the Sefirah Castle");
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        var door = com.mcslop.tensuralotm.link.CastleDivination.DOOR;
        p.teleportTo(world(server, com.mcslop.tensuralotm.link.CastleFogSync.CASTLE), door.x - 5, -60, door.z, 90, 0);
        return p;
    }

    private static void doorTicks(ServerPlayer p, int ticks) {
        for (int i = 0; i < ticks; i++) com.mcslop.tensuralotm.link.DoorGifts.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
    }

    /** Spirit Body Threads taken through the Door of Light, in another world. */
    @Case(template = "empty", timeoutTicks = 200, batch = "door_threads")
    public static void threadsThroughTheDoor(GameTestHelper h) {
        ServerPlayer p = beforeTheDoor(h, "door-threads", 4);
        Zombie z = still(h, 3, 3);
        String rest = "tensuralotm_door_threads";
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "Nobody was divined");
        com.mcslop.tensuralotm.link.DoorGifts.saw(p, z);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.reaches(p), "Sequence 4 should reach them");
        var door = com.mcslop.tensuralotm.link.CastleDivination.DOOR;
        p.teleportTo(door.x - 30, -60, door.z);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "Too far from the Door");
        p.teleportTo(door.x - 5, -60, door.z);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, false), "Should see them");
        doorTicks(p, 30);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.holds(p) && !z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Looking should hurt nobody");
        check(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "Should take the threads");
        int time = com.mcslop.tensuralotm.link.DoorGifts.timeFor(p, z);
        check(h, time == 200, "A zombie should take ten seconds: " + time);
        float before = BeyonderData.getSpirituality(p);
        doorTicks(p, 100);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.holds(p) && z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Should hold them");
        check(h, BeyonderData.getSpirituality(p) < before, "It should cost spirituality");
        z.setHealth(z.getHealth() * 0.8f);
        doorTicks(p, 1);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.holds(p), "A blow should tear the threads");
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "The threads should rest");
        p.getPersistentData().remove(rest);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "Should take them again");
        doorTicks(p, time);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.holds(p), "Should be done");
        check(h, de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils.isMarionette(z) && com.mcslop.tensuralotm.link.Allegiance.sameSide(p, z), "Should be a marionette");
        p.getPersistentData().remove(rest);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true), "One's own is left alone");
        // whoever stands above looks back
        ServerPlayer god = mockSurvivalPlayer(h, "door-god");
        BeyonderData.setBeyonder(god, "sun", 2, true, false, true, false, true, true);
        god.setInvulnerable(false);
        com.mcslop.tensuralotm.link.DoorGifts.saw(p, god);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.timeFor(p, god) == -1, "An Angel stands above a demigod");
        var server = h.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(false);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reach(p, true) || p.hasEffect(de.jakob.lotm.effect.ModEffects.LOOSING_CONTROL), "Where players may not fight, their threads are safe");
        server.setPvpAllowed(true);
        boolean held = com.mcslop.tensuralotm.link.DoorGifts.reach(p, true);
        server.setPvpAllowed(pvp);
        refute(h, held, "And cannot be held");
        check(h, p.hasEffect(de.jakob.lotm.effect.ModEffects.LOOSING_CONTROL), "Looking at what stands above is punished");
        p.removeEffect(de.jakob.lotm.effect.ModEffects.LOOSING_CONTROL);
        BeyonderData.setBeyonder(p, "fool", 5, true, false, true, false, true, true);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.reaches(p), "Not below Sequence 4");
        z.discard();
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        h.succeed();
    }

    /** A cocoon opens for the dead owner, once; what they hold stays with them then, and falls when the death is final. */
    @Case(template = "empty", timeoutTicks = 300, batch = "cocoon")
    public static void cocoonsOpenForTheOwner(GameTestHelper h) {
        ServerPlayer p = beforeTheDoor(h, "cocoon-owner", 3);
        refute(h, com.mcslop.tensuralotm.link.DoorGifts.marked(p), "No mark at Sequence 3");
        BeyonderData.setBeyonder(p, "fool", 1, true, false, true, false, true, true);
        check(h, com.mcslop.tensuralotm.link.DoorGifts.marked(p), "The mark should show at Sequence 1");
        com.mcslop.tensuralotm.link.LordOfMysteries.accommodate(p, "error");
        check(h, com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "error"), "Should hold the Error Uniqueness");
        var here = h.absoluteVec(new net.minecraft.world.phys.Vec3(3, 2, 3));
        p.teleportTo(h.getLevel(), here.x, here.y, here.z, 0, 0);
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        // what was asked for is not prevented
        p.setHealth(0);
        refute(h, bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, p.damageSources().genericKill())).isCanceled(), "/kill should kill");
        check(h, !com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "error"), "A final death should take the Uniqueness");
        p.setHealth(p.getMaxHealth());
        BeyonderData.setBeyonder(p, "fool", 1, true, false, true, false, true, true);
        com.mcslop.tensuralotm.link.LordOfMysteries.accommodate(p, "error");
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        p.setHealth(0);
        check(h, bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, p.damageSources().generic())).isCanceled() && p.getHealth() > 0, "A cocoon should open");
        check(h, com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, "error") && BeyonderData.getSequence(p) == 1, "Nothing may be lost");
        h.runAfterDelay(6, () -> {
            check(h, p.level().dimension() == com.mcslop.tensuralotm.link.CastleFogSync.CASTLE
                    && p.position().distanceTo(com.mcslop.tensuralotm.link.CastleDivination.DOOR) < 11, "Should wake before the Door, is at " + p.position() + " in " + p.level().dimension());
            check(h, p.getData(ModAttachments.SANITY_COMPONENT).getSanity() < 0.8f, "It should cost sanity");
            check(h, p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).isAbilityUsageDisabled(), "Powers should sleep for a while");
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.leaveSefirah(p, false);
            check(h, p.level().dimension() != com.mcslop.tensuralotm.link.CastleFogSync.CASTLE, "The way out should lead into the world");
            p.setHealth(0);
            refute(h, bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, p.damageSources().generic())).isCanceled(), "Only one cocoon in seven days");
            p.setHealth(p.getMaxHealth());
            com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
            h.succeed();
        });
    }

    /** Calls a method of LOTMCraft's that it keeps to itself. */
    private static Object inside(String owner, String name, Class<?>[] types, Object... args) {
        try {
            var m = Class.forName("de.jakob.lotm.beyonders.abilities." + owner).getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner + "." + name, e);
        }
    }

    private static boolean kind(String owner, String name, LivingEntity e) {
        return (boolean) inside(owner, name, new Class<?>[]{name.equals("isCapturableSpirit") ? net.minecraft.world.entity.Entity.class : LivingEntity.class}, e);
    }

    private static void ep(LivingEntity e, double ep) {
        io.github.manasmods.tensura.storage.TensuraStorages.getExistenceFrom(e).setEP(ep);
    }

    /** A creature resists as a Beyonder of its strength would, and the weak fall as they always did. */
    @Case(template = "empty", timeoutTicks = 60, batch = "creature_standing")
    public static void creaturesHaveStanding(GameTestHelper h) {
        ServerPlayer weak = bringHere(h, beyonder(h, "demoness", 8), 1.5, 1.5);
        ServerPlayer strong = bringHere(h, beyonder(h, "demoness", 2), 2.5, 1.5);
        var hinata = tensuraMob(h, "hinata_sakaguchi", 4.5, 4.5);
        var goblin = tensuraMob(h, "goblin", 5.5, 2.5);
        var orc = tensuraMob(h, "orc", 2.5, 5.5);
        Zombie zombie = still(h, 6.5, 6.5);
        for (var m : List.of(hinata, goblin, orc)) m.setNoAi(true);
        ep(hinata, 500_000);
        ep(goblin, 300);
        ep(orc, 9_000);
        check(h, BeyonderData.getSequence(hinata) == 3 && BeyonderData.getSequence(orc) == 7, "Standing: " + BeyonderData.getSequence(hinata) + ", " + BeyonderData.getSequence(orc));
        check(h, BeyonderData.getSequence(goblin) == 10 && BeyonderData.getSequence(zombie) == 10, "The weak and Minecraft's own stay as they were");
        refute(h, BeyonderData.isBeyonder(hinata), "Standing does not make her a Beyonder");
        check(h, BeyonderData.getSequence(hinata, true) == 10, "What is saved about her stays untouched: " + BeyonderData.getSequence(hinata, true));
        var util = de.jakob.lotm.util.helper.AbilityUtil.class;
        check(h, de.jakob.lotm.util.helper.AbilityUtil.isTargetSignificantlyStronger(weak, hinata) && !de.jakob.lotm.util.helper.AbilityUtil.isTargetSignificantlyStronger(strong, hinata), "Compared by " + util.getSimpleName());
        check(h, de.jakob.lotm.util.helper.AbilityUtil.getSequenceFailureChance(weak, hinata) > 0 && de.jakob.lotm.util.helper.AbilityUtil.getSequenceResistanceFactor(weak, hinata) > 0, "She should resist the weak");
        check(h, de.jakob.lotm.util.helper.AbilityUtil.getSequenceFailureChance(weak, goblin) == 0 && de.jakob.lotm.util.helper.AbilityUtil.getSequenceFailureChance(strong, hinata) == 0, "And nobody else");
        Class<?>[] one = {LivingEntity.class}, two = {LivingEntity.class, LivingEntity.class}, seqs = {LivingEntity.class, int.class, int.class}, gap = {LivingEntity.class, int.class};
        check(h, (int) inside("demoness.common.DemonessUtil", "sequenceOf", one, hinata) == 3, "Demoness");
        check(h, (int) inside("mother.CreatureCommandingAbility", "creatureSequence", one, orc) == 7, "Creature Commanding");
        check(h, (float) inside("red_priest.ConqueringAbility", "conquestChance", seqs, orc, 8, 7) == 0f, "Conquering upwards");
        check(h, (float) inside("red_priest.ConqueringAbility", "conquestChance", seqs, goblin, 8, 10) == 0.6f, "Conquering a goblin");
        check(h, (boolean) inside("black_emperor.handlers.AuthoritySupport", "resists", two, weak, hinata), "Authority");
        check(h, (boolean) inside("demoness.common.CharmStacks", "canBeEnthralled", gap, orc, 5), "An orc can be enthralled");
        refute(h, (boolean) inside("demoness.common.CharmStacks", "canBeEnthralled", gap, orc, 8), "Not by someone beneath it");
        refute(h, (boolean) inside("demoness.common.CharmStacks", "canBeEnthralled", gap, hinata, 1), "Hinata never, as with Tensura's charms");
        var puppeteering = (com.mcslop.tensuralotm.mixin.PuppeteeringAccess) de.jakob.lotm.LOTMCraft.abilityHandler.getById("puppeteering_ability");
        check(h, puppeteering.tensuralotm$time(strong, goblin, 1) < puppeteering.tensuralotm$time(strong, hinata, 1) || puppeteering.tensuralotm$time(strong, hinata, 1) < 0, "A saint's threads take longer than a goblin's");
        refute(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(orc, weak), "An orc chief should not serve someone beneath it");
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(goblin, weak), "A goblin should serve");
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(orc, strong), "And the orc someone above it");
        h.succeed();
    }

    /** People are people, bosses bosses and fish fish, whichever mod they come from. */
    @Case(template = "empty", timeoutTicks = 60, batch = "creature_kinds")
    public static void creaturesHaveKinds(GameTestHelper h) {
        ServerPlayer p = bringHere(h, mockSurvivalPlayer(h, "dwarf-slayer"), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 4.5, 4.5);
        var dwarf = tensuraMob(h, "dwarf", 2.5, 4.5);
        var ifrit = tensuraMob(h, "ifrit", 5.5, 2.5);
        var wolf = tensuraMob(h, "direwolf", 5.5, 5.5);
        var dead = tensuraMob(h, "zombie", 3.5, 2.5);
        var fish = tensuraMob(h, "giant_cod", 3.5, 5.5);
        for (var m : List.of(orc, dwarf, ifrit, wolf, dead, fish)) m.setNoAi(true);
        check(h, kind("mother.MotherUtil", "isBoss", ifrit) && !kind("mother.MotherUtil", "isBoss", orc), "Boss");
        check(h, kind("mother.MotherUtil", "isHumanoid", orc) && !kind("mother.MotherUtil", "isHumanoid", wolf), "Humanoid");
        check(h, kind("sun.justice.JusticePrinciple", "isPerson", dwarf) && !kind("sun.justice.JusticePrinciple", "isPerson", wolf), "Person");
        check(h, kind("abyss.DevilWorship.DevilWorshipAbility", "isValidTribute", dwarf) && !kind("abyss.DevilWorship.DevilWorshipAbility", "isValidTribute", wolf), "Tribute");
        check(h, (int) inside("abyss.DevilWorship.DevilWorshipAbility$Events", "getKillsForFull", new Class<?>[]{LivingEntity.class}, dwarf) == 100, "Tribute's worth");
        check(h, kind("death.handlers.SpiritHandler", "isCapturableSpirit", dead) && !kind("death.handlers.SpiritHandler", "isCapturableSpirit", ifrit), "Spirit");
        check(h, kind("tyrant.WaterAuthorityAbility", "isAquatic", fish) && !kind("tyrant.WaterAuthorityAbility", "isAquatic", wolf), "Water");
        check(h, kind("error.parasitism.ParasiteRules", "isAnimal", wolf) && !kind("error.parasitism.ParasiteRules", "isAnimal", orc), "Animal");
        float before = de.jakob.lotm.beyonders.abilities.abyss.evil.EvilStacks.get(p);
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        wolf.setHealth(0);
        bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(wolf, p.damageSources().playerAttack(p)));
        check(h, de.jakob.lotm.beyonders.abilities.abyss.evil.EvilStacks.get(p) <= before, "A wolf is fair game");
        dwarf.setHealth(0);   // LOTMCraft takes back the death of whoever still has health
        bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(dwarf, p.damageSources().playerAttack(p)));
        check(h, de.jakob.lotm.beyonders.abilities.abyss.evil.EvilStacks.get(p) > before, "A murdered dwarf is a murder");
        h.succeed();
    }

    /** LOTM's attacks on the mind pass what Tensura's pass, and who resists blows resists LOTM's. */
    @Case(template = "empty", timeoutTicks = 60, batch = "mind_and_blows")
    public static void mindAndBlows(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "visionary", 5), 1.5, 1.5);
        java.util.function.Function<net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType>, net.minecraft.world.damagesource.DamageSource> of =
                k -> de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), k, p);
        for (String id : List.of("bypass_barrier", "bypass_dodge", "bypass_distortion_field", "bypass_dimension_fault")) {
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, ResourceLocation.parse("tensura:" + id));
            for (var k : List.of(de.jakob.lotm.damage.ModDamageTypes.MIND_BASED, de.jakob.lotm.damage.ModDamageTypes.HORROR, de.jakob.lotm.damage.ModDamageTypes.LOOSING_CONTROL, de.jakob.lotm.damage.ModDamageTypes.SOUL_BASED))
                check(h, of.apply(k).is(tag), k.location() + " should " + id);
            refute(h, of.apply(de.jakob.lotm.damage.ModDamageTypes.FIRE).is(tag), "Fire should not " + id);
        }
        var resist = (io.github.manasmods.tensura.ability.skill.resist.ResistSkill) io.github.manasmods.tensura.registry.skill.ResistanceSkills.PHYSICAL_ATTACK_NULLIFICATION.get();
        var instance = resist.createDefaultInstance();
        check(h, resist.isDamageResisted(p, of.apply(de.jakob.lotm.damage.ModDamageTypes.PHYSICAL_BASED), instance) && resist.isDamageResisted(p, of.apply(de.jakob.lotm.damage.ModDamageTypes.THREAD), instance), "Blows should be blows");
        refute(h, resist.isDamageResisted(p, of.apply(de.jakob.lotm.damage.ModDamageTypes.MIND_BASED), instance) || resist.isDamageResisted(p, of.apply(de.jakob.lotm.damage.ModDamageTypes.LIGHTNING), instance), "And nothing else");
        h.succeed();
    }

    /** A creature of many parts is one creature: aimed at anywhere, struck once. */
    @Case(template = "empty", timeoutTicks = 200, batch = "many_parts")
    public static void manyPartsOneCreature(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "sun", 5), 1.5, 1.5);
        var worm = tensuraMob(h, "evil_centipede", 5.5, 5.5);
        room(h);
        h.runAfterDelay(20, () -> {
            worm.setNoAi(true);
            var parts = h.getLevel().getEntitiesOfClass(io.github.manasmods.tensura.entity.multipart.LivingMultipartBody.class, worm.getBoundingBox().inflate(40), b -> b.getHead() == worm);
            check(h, parts.size() > 2, "The centipede should have a body: " + parts.size());
            var near = de.jakob.lotm.util.helper.AbilityUtil.getNearbyEntities(p, h.getLevel(), worm.position(), 40);
            check(h, near.stream().filter(e -> e == worm).count() == 1 && near.stream().noneMatch(e -> e instanceof io.github.manasmods.tensura.entity.multipart.LivingMultipartBody), "Found once, whole");
            var part = parts.get(parts.size() - 1);
            check(h, com.mcslop.tensuralotm.link.CreatureRanks.whole(part) == worm, "A coil belongs to the worm");
            check(h, BeyonderData.getSequence(part) == BeyonderData.getSequence(worm), "A coil has the worm's standing");
            worm.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
            worm.setHealth(1000);
            java.util.function.Supplier<net.minecraft.world.damagesource.DamageSource> light = () -> de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.LIGHT, p);
            check(h, parts.get(0).hurt(light.get(), 10), "The first coil takes the blow");
            float once = worm.getHealth();
            check(h, once < 1000, "It should hurt");
            for (var other : parts) {
                worm.invulnerableTime = 0;
                if (other != parts.get(0)) refute(h, other.hurt(light.get(), 10), "Not a second time through another coil");
            }
            worm.invulnerableTime = 0;
            check(h, worm.getHealth() == once, "Struck once: " + worm.getHealth() + " of " + once);
            worm.hurt(light.get(), 10);
            check(h, Math.abs(worm.getHealth() - (1000 - 2 * (1000 - once))) < 0.1, "The head feels the other half: " + worm.getHealth() + " after " + once);
            once = worm.getHealth();
            worm.invulnerableTime = 0;
            refute(h, worm.hurt(light.get(), 10), "But only once");
            worm.invulnerableTime = 0;
            check(h, parts.get(0).hurt(light.get(), 10) && worm.getHealth() < once, "A volley still counts");
            var eye = part.position().add(3, 0, 0);
            p.teleportTo(h.getLevel(), eye.x, eye.y, eye.z, 0, 0);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, part.getBoundingBox().getCenter());
            var aimed = de.jakob.lotm.util.helper.AbilityUtil.getTargetEntity(p, 10, 1.5f);
            check(h, aimed == worm, "Aiming at a coil means the worm, not " + aimed);
            float now = worm.getHealth();
            h.runAfterDelay(15, () -> {
                worm.invulnerableTime = 0;
                check(h, part.hurt(light.get(), 10) && worm.getHealth() < now, "The next blow lands anywhere");
                for (var b : parts) b.discard();
                worm.discard();
                h.succeed();
            });
        });
    }

    // ---- the Lord of Mysteries' authorities ------------------------------------------------------------------------------------------------
    private static ServerPlayer lord(GameTestHelper h) {
        ServerPlayer p = mockSurvivalPlayer(h);
        bringHere(h, p, 1.5, 1.5);
        BeyonderData.clearBeyonderData(p);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        com.mcslop.tensuralotm.link.LordOfMysteries.grant(p);
        check(h, com.mcslop.tensuralotm.link.LordOfMysteries.isLord(p), "The Lord of Mysteries");
        room(h);
        return p;
    }

    private static void farewell(GameTestHelper h, ServerPlayer p) {
        com.mcslop.tensuralotm.link.LordOfMysteries.reset(p);
        p.getData(ModAttachments.UNIQUENESS_COMPONENT).setHasUniqueness(false);
        de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", h.getLevel().getServer());
        BeyonderData.clearBeyonderData(p);
        com.mcslop.tensuralotm.link.History.watch(h.getLevel().getServer());
        h.succeed();
    }

    /** Change: nothing in it goes on, what was charging goes off at home, and what was in the air flies back. */
    @Case(template = "empty", timeoutTicks = 300, batch = "lord_change")
    public static void lordChangesTime(GameTestHelper h) {
        ServerPlayer p = lord(h);
        Zombie calm = still(h, 5.5, 1.5);
        var creeper = h.spawn(EntityType.CREEPER, new net.minecraft.world.phys.Vec3(1.5, 2, 5.5));
        creeper.setNoAi(true);
        creeper.ignite();
        creeper.setSwellDir(1);
        var archer = still(h, 5.5, 5.5);
        alone(h, p, calm, creeper, archer);
        var shot = new net.minecraft.world.entity.projectile.Snowball(h.getLevel(), archer);
        shot.setPos(p.position().add(1.5, 3, 1.5));
        shot.setDeltaMovement(0, -0.1, 0);
        h.getLevel().addFreshEntity(shot);
        check(h, LordOfMysteriesSkill.change(p), "Time stops");
        int age = calm.tickCount;
        float hurt = creeper.getHealth();
        check(h, hurt < creeper.getMaxHealth() || !creeper.isAlive(), "What the creeper held goes off in its hands");
        check(h, calm.getHealth() == 200, "Whoever does nothing is only stopped: " + calm.getHealth());
        h.runAfterDelay(40, () -> {
            check(h, LordOfMysteriesSkill.stopped(calm) && calm.tickCount - age <= 41 && calm.getHealth() == 200, "Still stopped");
            check(h, SignaturePowers.isMarked("unhealing", calm), "Nothing heals in it");
            check(h, shot.isAlive() && LordOfMysteriesSkill.stopped(shot), "The shot hangs in the air");
        });
        h.runAfterDelay(250, () -> {
            refute(h, LordOfMysteriesSkill.stopped(calm), "Time goes on");
            check(h, shot.getOwner() == p || !shot.isAlive(), "And the shot is the Lord's");
            farewell(h, p);
        });
    }

    /** Doors upon Doors: every way out leads back in, until it is the wrong one. A boss is never lost in it. */
    @Case(template = "empty", timeoutTicks = 200, batch = "lord_doors")
    public static void lordOpensDoors(GameTestHelper h) {
        ServerPlayer p = lord(h);
        Zombie lost = still(h, 4.5, 4.5);
        var warden = h.spawn(EntityType.WARDEN, new net.minecraft.world.phys.Vec3(2.5, 2, 5.5));
        warden.setNoAi(true);
        alone(h, p, lost, warden);
        var middle = h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 4.5));
        int rule = LordDoors.wrong;
        LordDoors.wrong = Integer.MAX_VALUE;                                     // none of them is
        check(h, LordDoors.open(p, middle) == 2, "Both are shut in");
        float whole = warden.getHealth();
        h.runAfterDelay(3, () -> {
            lost.teleportTo(middle.x + 14, middle.y, middle.z);
            warden.teleportTo(middle.x, middle.y, middle.z + 30);
        });
        h.runAfterDelay(8, () -> {
            check(h, lost.isAlive() && lost.position().subtract(middle).horizontalDistance() <= LordDoors.RADIUS, "Back in: " + lost.position().subtract(middle));
            check(h, lost.getX() < middle.x, "Through the door on the other side");
            check(h, warden.position().subtract(middle).horizontalDistance() <= LordDoors.RADIUS && warden.getHealth() < whole, "The boss too, and it costs it: " + warden.getHealth());
            LordDoors.wrong = 1;                                                 // all of them are
            lost.teleportTo(middle.x + 14, middle.y, middle.z);
            warden.teleportTo(middle.x, middle.y, middle.z + 30);
        });
        h.runAfterDelay(13, () -> {
            LordDoors.wrong = rule;
            refute(h, lost.isAlive(), "The wrong door");
            check(h, warden.isAlive(), "But a boss is never lost");
        });
        h.runAfterDelay(170, () -> {
            check(h, warden.isAlive(), "Alive: " + warden.getHealth());
            refute(h, LordDoors.holds(warden), "It has seen through the maze");
            warden.discard();
            farewell(h, p);
        });
    }

    /** A boss near its end is sealed into a card, lends its Lord a skill, and can be let out as it was. */
    @Case(template = "empty", timeoutTicks = 200, batch = "lord_seals")
    public static void lordSealsABoss(GameTestHelper h) {
        ServerPlayer p = lord(h);
        var warden = h.spawn(EntityType.WARDEN, new net.minecraft.world.phys.Vec3(5.5, 2, 5.5));
        warden.setNoAi(true);
        alone(h, p, warden);
        check(h, LordOfMysteriesSkill.banish(p), "Banish the healthy one");
        var card = ArtifactItems.SEALED_BEING.get();
        var skill = com.mcslop.tensuralotm.link.PathwayKinship.skill("tensura:sound_domination");
        check(h, skill != null, "The Warden's nature should exist");
        for (String id : List.of("tensura:black_flame", "tensura:water_domination", "tensura:steel_strength", "tensura:strengthen_body")) check(h, com.mcslop.tensuralotm.link.PathwayKinship.skill(id) != null, id + " should exist");
        h.runAfterDelay(25, () -> {
            check(h, warden.isAlive() && warden.getHealth() >= warden.getMaxHealth() * 0.09f, "The seal alone never kills a boss: " + warden.getHealth());
            refute(h, p.getInventory().hasAnyOf(java.util.Set.of(card)), "Nor keeps a healthy one");
            warden.setHealth(60);
            check(h, LordOfMysteriesSkill.banish(p), "Banish the weak one");
        });
        h.runAfterDelay(50, () -> {
            check(h, warden.isRemoved(), "Sealed: " + warden.getHealth());
            check(h, p.getInventory().countItem(card) == 1, "Into one card: " + p.getInventory().countItem(card));
            check(h, skill(p, skill).isPresent() && skill(p, skill).get().getTag().contains(SealedBeingItem.LENT), "It lends its skill");
            var stack = p.getInventory().items.stream().filter(i -> i.is(card)).findFirst().orElseThrow();
            check(h, SealedBeingItem.release(p, stack) && stack.isEmpty(), "Let out");
            SealedBeingItem.lend(p);
            refute(h, skill(p, skill).isPresent(), "And the skill goes with it");
            var free = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.warden.Warden.class, p.getBoundingBox().inflate(16));
            check(h, free.size() == 1 && Math.abs(free.getFirst().getHealth() - 60) < 1, "As it was: " + free);
            free.getFirst().discard();
            farewell(h, p);
        });
    }

    /** Out of history: blocks that were destroyed (not what somebody mined, no ore), and an ally who fell. */
    @Case(template = "empty", timeoutTicks = 200, batch = "lord_history")
    public static void lordRecallsHistory(GameTestHelper h) {
        var wall = new net.minecraft.core.BlockPos(5, 2, 5);
        var ore = wall.above();
        var mined = ore.above();
        h.setBlock(wall, net.minecraft.world.level.block.Blocks.BRICKS);
        h.setBlock(ore, net.minecraft.world.level.block.Blocks.DIAMOND_ORE);
        h.setBlock(mined, net.minecraft.world.level.block.Blocks.OAK_PLANKS);   // before anybody writes it down: what a spell builds afterwards is not history
        ServerPlayer p = lord(h);
        alone(h, p);
        com.mcslop.tensuralotm.link.History.watch(h.getLevel().getServer());
        check(h, com.mcslop.tensuralotm.link.History.watching(), "Somebody to write it down for");
        var wolf = h.spawn(EntityType.WOLF, new net.minecraft.world.phys.Vec3(3.5, 2, 5.5));
        wolf.tame(p);
        h.runAfterDelay(2, () -> {
            h.getLevel().destroyBlock(h.absolutePos(wall), true);
            h.getLevel().destroyBlock(h.absolutePos(ore), false);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(h.getLevel(), h.absolutePos(mined), h.getLevel().getBlockState(h.absolutePos(mined)), p));
            h.getLevel().destroyBlock(h.absolutePos(mined), true);
            wolf.hurt(h.getLevel().damageSources().genericKill(), 1000);
            refute(h, wolf.isAlive(), "The wolf falls");
            check(h, com.mcslop.tensuralotm.link.History.fallen(p).size() == 1, "And is remembered");
        });
        h.runAfterDelay(30, () -> {
            p.setShiftKeyDown(true);
            check(h, LordOfMysteriesSkill.fogOfHistory(p), "Call it back");
            p.setShiftKeyDown(false);
        });
        h.runAfterDelay(50, () -> {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.BRICKS, wall);
            refute(h, h.getBlockState(ore).is(net.minecraft.world.level.block.Blocks.DIAMOND_ORE), "No ore out of history");
            refute(h, h.getBlockState(mined).is(net.minecraft.world.level.block.Blocks.OAK_PLANKS), "Nor what somebody mined");
            var items = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(20), i -> i.getItem().is(net.minecraft.world.item.Items.BRICKS));
            check(h, items.isEmpty(), "The rubble went back into the wall");
            var back = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, p.getBoundingBox().inflate(20));
            check(h, back.size() == 1 && back.getFirst().isAlive() && back.getFirst().isOwnedBy(p), "The wolf is back: " + back);
            refute(h, LordOfMysteriesSkill.recall(p), "Only once");
            back.getFirst().discard();
            h.setBlock(wall, net.minecraft.world.level.block.Blocks.AIR);
            farewell(h, p);
        });
    }

    /** The last wish: no blow takes more than a quarter, the first death is undone, and every blow takes a share. */
    @Case(template = "empty", timeoutTicks = 100, batch = "lord_power")
    public static void lordLendsPower(GameTestHelper h) {
        ServerPlayer p = lord(h);
        Zombie friend = still(h, 1.5, 5.5), foe = still(h, 5.5, 5.5);
        alone(h, p, friend, foe);
        var team = h.getLevel().getScoreboard().addPlayerTeam("lord_power");
        h.getLevel().getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);
        h.getLevel().getScoreboard().addPlayerToTeam(friend.getScoreboardName(), team);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, friend.getBoundingBox().getCenter());
        check(h, LordWishes.grant(p, LordWishes.POWER), "Granted");
        check(h, LordWishes.favoured(friend) && !LordWishes.favoured(p), "To whom the Lord looks at");
        friend.hurt(h.getLevel().damageSources().mobAttack(foe), 190);
        check(h, friend.getHealth() >= 149, "No more than a quarter: " + friend.getHealth());
        friend.setHealth(1);
        friend.invulnerableTime = 0;
        friend.hurt(h.getLevel().damageSources().mobAttack(foe), 190);
        check(h, friend.isAlive() && friend.getHealth() > 190, "The first death is undone: " + friend.getHealth());
        foe.hurt(h.getLevel().damageSources().mobAttack(friend), 1);
        h.runAfterDelay(5, () -> {
            check(h, foe.getHealth() < 192, "A share of the whole: " + foe.getHealth());
            h.getLevel().getScoreboard().removePlayerTeam(team);
            farewell(h, p);
        });
    }

    /** With the Spirit World sealed nobody but the Lord's side steps through space, and no spirit comes. */
    @Case(template = "empty", timeoutTicks = 100, batch = "lord_shuts_space")
    public static void lordShutsSpace(GameTestHelper h) {
        ServerPlayer p = lord(h);
        var walker = tensuraMob(h, "orc", 5.5, 5.5);
        walker.setNoAi(true);
        alone(h, p, walker);
        check(h, LordOfMysteriesSkill.sealSpiritWorld(p), "Sealed");
        check(h, LordOfMysteriesSkill.spaceShut(walker) && !LordOfMysteriesSkill.spaceShut(p), "Shut to all but the Lord");
        var step = new net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity(walker, 0, 80, 0);
        check(h, net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(step).isCanceled(), "No step");
        var spirit = tensuraMobOrNull(h, "salamander");
        refute(h, h.getLevel().addFreshEntity(spirit), "No spirit answers");
        walker.discard();
        farewell(h, p);
    }

    private static net.minecraft.world.entity.Mob tensuraMobOrNull(GameTestHelper h, String id) {
        var m = (net.minecraft.world.entity.Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:" + id)).create(h.getLevel());
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 3.5));
        m.setPos(at.x, at.y, at.z);
        return m;
    }

    /** Grafting onto the one chosen, marionettes that stay, and enemies who forget whom they fight. */
    @Case(template = "empty", timeoutTicks = 200, batch = "lord_hands")
    public static void lordTurnsThem(GameTestHelper h) {
        ServerPlayer p = lord(h);
        Zombie striker = still(h, 5.5, 1.5), bearer = still(h, 1.5, 5.5);
        alone(h, p, striker, bearer);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, bearer.getBoundingBox().getCenter());
        p.setInvulnerable(false);
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, p, 0, "spawnInvulnerableTime");
        check(h, LordOfMysteriesSkill.grafting(p), "Graft");
        for (int i = 0; i < 30; i++) {                                         // a paper figurine or luck may take the first ones, and no mere blow reaches a god
            h.runAfterDelay(1 + i * 2, () -> {
                if (bearer.getHealth() < 200) return;
                p.invulnerableTime = 0;
                p.hurt(de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.PHYSICAL_BASED, striker), 2);
            });
        }
        h.runAfterDelay(65, () -> {
        bringHere(h, p, 1.5, 1.5);                                                // the figurine takes a blow somewhere else
        check(h, striker.getHealth() == 200 && bearer.getHealth() < 200, "The chosen one bears it: " + striker.getHealth() + " / " + bearer.getHealth());
        check(h, LordOfMysteriesSkill.foolishness(p), "Foolishness");
        check(h, com.mcslop.tensuralotm.link.FoolingForms.atOdds(striker, bearer), "They take each other for the enemy");
        check(h, LordOfMysteriesSkill.marionettes(p), "Threads");
        for (var z : List.of(striker, bearer)) check(h, de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils.isMarionette(z) && p.getUUID().equals(com.mcslop.tensuralotm.link.Allegiance.master(z)), "Yours for good");
        check(h, p.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).getMarionettes().size() >= 2, "And in the list");
        });
        h.runAfterDelay(90, () -> {
            check(h, striker.isAlive() && bearer.isAlive(), "They stand");
            p.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).getMarionettes().clear();
            striker.discard();
            bearer.discard();
            farewell(h, p);
        });
    }

    // ---- 0.38.0: the Fool's stage --------------------------------------------------------------------------------------------------------
    private static void plain(GameTestHelper h, ServerPlayer p, String id) {
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        de.jakob.lotm.LOTMCraft.abilityHandler.getById(id).useAbility(h.getLevel(), p, false, false, false, false);
    }

    /** What happens by itself, if they have it. */
    private static void passive(GameTestHelper h, ServerPlayer p, String id) {
        var one = BridgeSkills.passives().get(id).passive();
        check(h, one != null && one.shouldApplyTo(p), "They should have " + id);
        one.tick(h.getLevel(), p);
    }

    /** An ordinary one, weaker than any Magician. */
    private static Zombie weak(GameTestHelper h, double x, double z) {
        Zombie one = still(h, x, z);
        one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        one.setHealth(20);
        return one;
    }

    @Case(template = "empty", timeoutTicks = 500, batch = "fool_illusion")
    public static void foolCastsIllusions(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 7), 1.5, 1.5);
        var sources = h.getLevel().damageSources();
        Zombie one = weak(h, 4.5, 5.5), two = weak(h, 6.5, 5.5);
        one.setTarget(p);
        check(h, one.getTarget() == p, "To begin with it hunts you");
        fromSlot(h, p, "fool_illusion_ability", 2, 0, null);
        check(h, one.getTarget() instanceof de.jakob.lotm.entity.custom.AvatarEntity, "It should go for the false you: " + one.getTarget());
        LivingEntity body = one.getTarget();
        two.setTarget(p);
        check(h, two.getTarget() == body, "So should another: " + two.getTarget());
        for (int i = 0; i < 3; i++) {
            check(h, one.getTarget() == body, "It should take three blows to understand, not " + i);
            body.invulnerableTime = 0;
            body.hurt(sources.mobAttack(one), 50);
        }
        check(h, body.isAlive() && body.getHealth() == body.getMaxHealth(), "A blow should go through it");
        check(h, one.getTarget() == null, "Now it knows: " + one.getTarget());
        one.setTarget(p);
        check(h, one.getTarget() == p, "And comes for you: " + one.getTarget());
        two.hurt(sources.playerAttack(p), 1);
        two.setTarget(null);
        two.setTarget(p);
        check(h, two.getTarget() == p, "Whoever you strike knows: " + two.getTarget());
        // the rule for how long
        var hinata = hinata(h);
        check(h, com.mcslop.tensuralotm.link.FoolStage.fooledFor(hinata, p, 400) == 100 && com.mcslop.tensuralotm.link.FoolStage.fooledFor(one, p, 400) == 400, "A boss for a quarter, the weak for all of it");
        hinata.discard();
        // nothing to see
        Zombie three = weak(h, 2.5, 6.5);
        com.mcslop.tensuralotm.link.FoolStage.nothingToSee(p);
        body.discard();
        three.setTarget(p);
        check(h, three.getTarget() == null, "Nobody is there: " + three.getTarget());
        Zombie four = weak(h, 1.5, 6.5);
        four.hurt(sources.playerAttack(p), 1);
        three.setTarget(p);
        check(h, three.getTarget() == p, "Whoever strikes is seen: " + three.getTarget());
        // a sound from nowhere
        Zombie ear = weak(h, 5.5, 2.5);
        ear.setNoAi(false);
        ear.setTarget(p);
        p.setXRot(40);
        int n = com.mcslop.tensuralotm.link.FoolStage.falseSound(p);
        ear.setTarget(p);
        check(h, n >= 1 && ear.getTarget() == null, "It should go and look: " + n + ", " + ear.getTarget());
        ear.hurt(sources.playerAttack(p), 1);
        ear.setTarget(p);
        check(h, ear.getTarget() == p, "A blow brings it back: " + ear.getTarget());
        // it stays for its time, and goes by itself
        h.getEntities(EntityType.ZOMBIE).forEach(net.minecraft.world.entity.Entity::discard);
        var last = com.mcslop.tensuralotm.link.FoolStage.falseSelf(p);
        int lasts = com.mcslop.tensuralotm.link.FoolStage.lasts(p);
        h.runAfterDelay(lasts - 20, () -> check(h, last.isAlive() && !last.isRemoved(), "The false you should still be there"));
        h.runAfterDelay(lasts + 20, () -> {
            check(h, last.isRemoved(), "And be gone after " + lasts + " ticks");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 100, batch = "fool_bones")
    public static void foolSoftensBones(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 7), 3.5, 3.5);
        for (int x = 3; x <= 4; x++) for (int y = 2; y <= 3; y++) h.setBlock(x, y, 3, net.minecraft.world.level.block.Blocks.COBWEB);
        var webbed = TensuraMobEffects.getReference(TensuraMobEffects.WEBBED);
        check(h, p.addEffect(new net.minecraft.world.effect.MobEffectInstance(webbed, 400)), "To begin with it is bound");
        var mild = new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 400, 1);
        passive(h, p, "bone_softening_ability");
        check(h, !p.hasEffect(webbed), "The web should let go");
        check(h, h.getLevel().getBlockStates(p.getBoundingBox()).noneMatch(b -> b.is(net.minecraft.world.level.block.Blocks.COBWEB)), "It should have slipped out of the cobweb: " + p.position());
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(webbed, 400));
        check(h, !p.hasEffect(webbed), "For a while nothing binds it");
        check(h, de.jakob.lotm.beyonders.abilities.core.interaction.InteractionHandler.isInteractionPossibleForEntity(new de.jakob.lotm.util.data.Location(p.position(), h.getLevel()), "escape", 7, p, true, true),
                "LOTMCraft's holds should hear of it");
        // it rests, and a little cold is no bond
        ServerPlayer q = bringHere(h, beyonder(h, "fool", 7), 6.5, 6.5);
        q.addEffect(mild);
        check(h, !com.mcslop.tensuralotm.link.FoolStage.slipFree(q) && q.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "A little slowness does not count");
        q.removeAllEffects();
        q.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 400, 10));
        check(h, com.mcslop.tensuralotm.link.FoolStage.slipFree(q) && !q.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Vines that hold it fast do");
        check(h, !com.mcslop.tensuralotm.link.FoolStage.slipFree(q), "And then it rests");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 100, batch = "fool_wounds")
    public static void foolMovesWounds(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 1.5, 1.5);
        float max = p.getMaxHealth();
        com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 24).forEach(net.minecraft.world.entity.Entity::discard);       // left over from other tests
        // nobody there: a quarter
        p.setHealth(max / 2);
        float mended = com.mcslop.tensuralotm.link.FoolStage.moveWound(p, p);
        check(h, Math.abs(mended - max / 8) < 0.1 && Math.abs(p.getHealth() - max * 0.625f) < 0.1, "Alone it mends a quarter: " + mended + " of " + max + " near " + com.mcslop.tensuralotm.skill.UniquenessSkill.foes(p, 16) + " seen " + de.jakob.lotm.util.helper.AbilityUtil.getTargetEntity(p, 48, 1.5f));
        // the nearest enemy bears it
        Zombie foe = still(h, 4.5, 6.5);
        p.setHealth(max - 20);
        float before = foe.getHealth();
        float moved = com.mcslop.tensuralotm.link.FoolStage.moveWound(p, p);
        check(h, moved > 0 && Math.abs(before - foe.getHealth() - moved) < 0.1 && Math.abs(p.getHealth() - (max - 20 + moved)) < 0.1, "What you lose it gains: " + moved + ", " + before + " -> " + foe.getHealth());
        // a marionette before that, and it lives
        Zombie doll = weak(h, 2.5, 5.5);
        strings(doll, p, true);
        doll.setHealth(5);
        before = foe.getHealth();
        p.setHealth(max - 20);
        moved = com.mcslop.tensuralotm.link.FoolStage.moveWound(p, p);
        check(h, Math.abs(moved - 4) < 0.1 && doll.isAlive() && Math.abs(doll.getHealth() - 1) < 0.1 && foe.getHealth() == before, "The marionette bears what it can: " + moved + ", " + doll.getHealth());
        doll.discard();
        // the scapegoat
        var curse = TensuraMobEffects.getReference(TensuraMobEffects.CURSE);
        p.setHealth(max / 2);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(curse, 600));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 600));
        check(h, p.hasEffect(curse), "To begin with it is cursed");
        check(h, !com.mcslop.tensuralotm.link.FoolStage.scapegoat(p) && p.hasEffect(curse), "Not without a figurine");
        p.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.PAPER_FIGURINE_SUBSTITUTE.get()));
        passive(h, p, "paper_scapegoat_ability");
        check(h, !p.hasEffect(curse) && !p.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && p.getHealth() >= max * 0.74f, "The paper takes it all: " + p.getActiveEffects() + " " + p.getHealth() + " of " + max);
        check(h, !p.getInventory().hasAnyMatching(i -> i.is(de.jakob.lotm.item.ModItems.PAPER_FIGURINE_SUBSTITUTE.get())), "And is gone");
        // it is not wasted on a scratch, and the next one waits
        ServerPlayer q = bringHere(h, beyonder(h, "fool", 4), 6.5, 1.5);
        q.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.PAPER_FIGURINE_SUBSTITUTE.get(), 1));
        q.setHealth(q.getMaxHealth() * 0.8f);
        check(h, !com.mcslop.tensuralotm.link.FoolStage.needPaper(q), "A scratch is not worth it");
        q.setHealth(q.getMaxHealth() * 0.3f);
        check(h, com.mcslop.tensuralotm.link.FoolStage.needPaper(q) && q.getHealth() > q.getMaxHealth() * 0.6f, "A grave wound is: " + q.getHealth());
        q.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.PAPER_FIGURINE_SUBSTITUTE.get(), 1));
        q.setHealth(q.getMaxHealth() * 0.3f);
        check(h, !com.mcslop.tensuralotm.link.FoolStage.needPaper(q), "The next one waits");
        // a wound of the soul is one as well
        ServerPlayer r = bringHere(h, beyonder(h, "fool", 4), 4.5, 1.5);
        r.setHealth(r.getMaxHealth());
        r.getInventory().add(new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.PAPER_FIGURINE_SUBSTITUTE.get(), 1));
        double whole = r.getAttributeValue(TensuraAttributes.MAX_SPIRITUAL_HEALTH);
        TensuraStorages.getExistenceFrom(r).setSpiritualHealth(whole * 0.2);
        check(h, !com.mcslop.tensuralotm.link.FoolStage.needPaper(r), "A soul that has only just grown is not wounded");
        TensuraStorages.getExistenceFrom(r).setSpiritualHealth(whole);
        com.mcslop.tensuralotm.link.FoolStage.needPaper(r);
        TensuraStorages.getExistenceFrom(r).setSpiritualHealth(whole * 0.2);
        check(h, com.mcslop.tensuralotm.link.FoolStage.needPaper(r) && TensuraStorages.getExistenceFrom(r).getSpiritualHealth() > whole * 0.55, "Paper takes the soul's wounds: " + TensuraStorages.getExistenceFrom(r).getSpiritualHealth() + " of " + whole);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_hides")
    public static void foolHidesTheWholeStage(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 4), 1.5, 1.5);
        Zombie doll = weak(h, 2.5, 3.5), foe = weak(h, 5.5, 5.5), other = weak(h, 6.5, 3.5);
        strings(doll, p, true);
        foe.setTarget(p);
        plain(h, p, "grand_illusion_ability");
        check(h, com.mcslop.tensuralotm.link.FoolStage.isHidden(p) && com.mcslop.tensuralotm.link.FoolStage.isHidden(doll), "You and yours are hidden");
        check(h, foe.getTarget() != p, "It should have lost you");
        foe.setTarget(p);
        check(h, foe.getTarget() instanceof de.jakob.lotm.entity.custom.AvatarEntity, "And find the false you: " + foe.getTarget());
        LivingEntity body = foe.getTarget();
        other.setTarget(doll);
        check(h, other.getTarget() == null, "Nor does it see the marionette: " + other.getTarget());
        other.hurt(h.getLevel().damageSources().mobAttack(doll), 1);
        check(h, !com.mcslop.tensuralotm.link.FoolStage.isHidden(doll) && com.mcslop.tensuralotm.link.FoolStage.isHidden(p), "Who strikes is seen, the others are not");
        body.discard();
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_tools")
    public static void foolsOldToolsAreMended(GameTestHelper h) {
        var handler = de.jakob.lotm.LOTMCraft.abilityHandler;
        check(h, ((SelectableAbility) handler.getById("paper_equipment_ability")).getAbilityNamesCopy().length == 1, "Only the sword is left");
        check(h, handler.getById("underwater_breathing_ability") == null && BridgeSkills.passives().containsKey("underwater_breathing_ability"), "Breathing under water is a passive");
        check(h, handler.getById("bone_softening_ability") == null && BridgeSkills.passives().containsKey("bone_softening_ability") && BridgeSkills.passives().containsKey("paper_scapegoat_ability"), "So are soft bones and the scapegoat");
        for (String id : List.of("damage_transfer_ability", "flaming_jump_ability", "paper_equipment_ability", "fool_illusion_ability", "grand_illusion_ability", "fooling_ability", "wish_ability", "scene_from_history_ability",
                "jam_fate_ability", "threads_in_food_ability", "realm_of_mysteries_ability", "endless_path_ability"))
            check(h, handler.getAbilities().stream().filter(a -> a.getId().equals(id)).count() == 1, "Once in the menu: " + id);
        ServerPlayer p = bringHere(h, beyonder(h, "fool", 7), 1.5, 1.5);
        check(h, knows(p, "tensuralotm:fool_illusion_ability") && knows(p, "tensuralotm:bone_softening_ability") && !knows(p, "tensuralotm:grand_illusion_ability"), "Each at its Sequence");
        // whoever knew it as a button
        var water = skill(p, BridgeSkills.passives().get("underwater_breathing_ability")).orElseThrow();
        water.getOrCreateTag().remove("IsPassive");
        water.setToggled(false);
        PlayerLink.syncNow(p);
        check(h, water.isToggled() && water.getSkill() instanceof com.mcslop.tensuralotm.skill.LotmPassiveSkill, "An old button is switched on once");
        water.setToggled(false);
        PlayerLink.syncNow(p);
        check(h, !water.isToggled(), "And stays off when you switch it off");
        // the sword flies
        var sword = new net.minecraft.world.item.ItemStack(de.jakob.lotm.item.ModItems.PAPER_SWORD.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        Zombie foe = still(h, 1.5, 5.5);
        var flying = com.mcslop.tensuralotm.link.FoolStage.throwSword(p, sword);
        check(h, sword.getDamageValue() == 3, "A throw wears it: " + sword.getDamageValue());
        // the flames take the others along
        ServerPlayer king = bringHere(h, beyonder(h, "fool", 4), 6.5, 1.5);
        Zombie doll = weak(h, 5.5, 2.5);
        strings(doll, king, true);
        h.setBlock(6, 2, 7, net.minecraft.world.level.block.Blocks.CAMPFIRE);
        var jump = (de.jakob.lotm.beyonders.abilities.fool.FlamingJumpAbility) handler.getById("flaming_jump_ability");
        jump.closeFlamingJump(h.getLevel(), king);
        var fire = h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2.5, 7.5));
        check(h, king.position().distanceTo(fire) < 2 && doll.position().distanceTo(fire) < 3, "Both should have jumped: " + king.position() + ", " + doll.position() + " to " + fire);
        check(h, com.mcslop.tensuralotm.link.FoolStage.passengers(p).isEmpty(), "A Magician jumps alone");
        // and reach further
        var high = h.absolutePos(new net.minecraft.core.BlockPos(1, 60, 1));
        var there = high.south(70);
        h.getLevel().getChunk(there);
        for (int i = 0; i <= 70; i += 16) h.getLevel().getChunk(high.south(i));
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) h.getLevel().setBlockAndUpdate(there.offset(x, y, 1), net.minecraft.world.level.block.Blocks.NETHERRACK.defaultBlockState());
        h.getLevel().setBlockAndUpdate(there, net.minecraft.world.level.block.Blocks.SOUL_WALL_TORCH.defaultBlockState());
        king.teleportTo(h.getLevel(), high.getX() + 0.5, high.getY() - 1, high.getZ() + 0.5, java.util.Set.of(), 0, 0);
        p.teleportTo(h.getLevel(), high.getX() + 0.5, high.getY() - 1, high.getZ() + 0.5, java.util.Set.of(), 0, 0);
        var far = jump.getSelectedFire(h.getLevel(), king, false);
        var near = jump.getSelectedFire(h.getLevel(), p, false);
        h.getLevel().removeBlock(there, false);
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) h.getLevel().removeBlock(there.offset(x, y, 1), false);
        check(h, there.equals(far) && near == null, "70 blocks away: Sequence 4 finds it, 7 does not: " + far + ", " + near + " for " + there);
        bringHere(h, p, 1.5, 1.5);                                                      // what nobody is near stands still in the full pack
        h.runAfterDelay(15, () -> {
            check(h, flying.isRemoved() && foe.getHealth() < 200, "The sword should have struck: " + flying.isRemoved() + ", " + foe.getHealth());
            h.succeed();
        });
    }

    // ---- 0.39.0: the Fool at Sequence 2 and 1 ---------------------------------------------------------------------------------------------
    /** Whoever is rushed through the Sequences has no sanity left, and that raises monsters beside them: sane, and without those and what earlier tests left standing. */
    private static ServerPlayer alone(GameTestHelper h, ServerPlayer p, double x, double z) {
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        bringHere(h, p, x, z);
        for (var m : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, p.getBoundingBox().inflate(24))) m.discard();
        return p;
    }

    private static void wish(ServerPlayer p, int form, LivingEntity about) {
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, about.getEyePosition());
        FoolFates.wish(p, form);
    }

    @Case(template = "empty", timeoutTicks = 300, batch = "fool_wishes")
    public static void foolWishesOnOthers(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 2), 1.5, 1.5);
        check(h, knows(p, "tensuralotm:wish_ability") && knows(p, "tensuralotm:scene_from_history_ability") && knows(p, "tensuralotm:jam_fate_ability") && !knows(p, "tensuralotm:endless_path_ability"), "Each at its Sequence");
        var strength = net.minecraft.world.effect.MobEffects.DAMAGE_BOOST;
        // others' wishes
        var farmer = h.spawn(EntityType.VILLAGER, new net.minecraft.world.phys.Vec3(1.5, 2, 4.5));
        farmer.setNoAi(true);
        farmer.setHealth(3);
        fromSlot(h, p, "wish_ability", 0, FoolFates.GRANT, farmer);
        check(h, farmer.getHealth() == farmer.getMaxHealth() && FoolFates.granted(p) == 1, "The villager's wish: " + farmer.getHealth() + ", " + FoolFates.granted(p));
        wish(p, FoolFates.GRANT, farmer);
        check(h, FoolFates.granted(p) == 1, "Once a day");
        farmer.discard();
        Zombie tiny = weak(h, 3.5, 5.5);
        double blow = tiny.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        wish(p, FoolFates.SMALL, tiny);
        check(h, FoolFates.granted(p) == 0, "The granted one is spent: " + FoolFates.granted(p));
        h.runAfterDelay(40, () -> {
            check(h, Math.abs(tiny.getScale() - 0.4) < 0.01 && tiny.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) < blow * 0.5, "It should be small: " + tiny.getScale());
            tiny.discard();
            Zombie bare = weak(h, 3.5, 5.5);
            bare.addEffect(new net.minecraft.world.effect.MobEffectInstance(strength, 600));
            wish(p, FoolFates.STRIP, bare);
            h.runAfterDelay(40, () -> {
                check(h, !bare.hasEffect(strength), "Its blessing should be gone");
                bare.addEffect(new net.minecraft.world.effect.MobEffectInstance(strength, 600));
                check(h, !bare.hasEffect(strength), "And none come back");
                bare.discard();
                Zombie gone = weak(h, 3.5, 5.5);
                gone.setTarget(p);
                var from = gone.position();
                wish(p, FoolFates.AWAY, gone);
                h.runAfterDelay(40, () -> {
                    check(h, gone.getHealth() > 0 && gone.position().distanceTo(from) > 80, "It should be far away: " + gone.position().distanceTo(from));
                    gone.setTarget(p);
                    check(h, gone.getTarget() == null, "And not come back at once");
                    gone.discard();
                    var hinata = hinata(h);
                    hinata.addEffect(new net.minecraft.world.effect.MobEffectInstance(strength, 600));
                    var stood = hinata.position();
                    wish(p, FoolFates.AWAY, hinata);
                    h.runAfterDelay(40, () -> {
                        check(h, hinata.position().distanceTo(stood) < 10 && hinata.getScale() == 1 && !hinata.hasEffect(strength), "A boss only loses its blessings: " + hinata.position().distanceTo(stood) + ", " + hinata.getActiveEffects());
                        hinata.discard();
                        // a prayer answered is a wish granted
                        ServerPlayer lord = prayedTo(h, "prayer-fool", 3);
                        BeyonderData.setBeyonder(lord, "fool", 2, true, false, true, false, true, true);
                        BeyonderData.setSpirituality(lord, BeyonderData.getMaxSpirituality(lord));
                        var shuna = believer(h, lord, "Shuna", 4);
                        check(h, com.mcslop.tensuralotm.link.Prayers.pray(shuna, lord, com.mcslop.tensuralotm.link.Prayers.Need.DAWN), "The prayer should be heard");
                        check(h, com.mcslop.tensuralotm.link.Prayers.answer(lord, shuna.getUUID(), com.mcslop.tensuralotm.link.Prayers.Answer.BLESS) && FoolFates.granted(lord) == 1, "It should count: " + FoolFates.granted(lord));
                        shuna.discard();
                        h.succeed();
                    });
                });
            });
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_jams")
    public static void foolJamsFate(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 2), 1.5, 1.5);
        Zombie one = weak(h, 3.5, 5.5), two = weak(h, 5.5, 5.5);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, one.getEyePosition());
        var pig = h.spawn(EntityType.PIG, new net.minecraft.world.phys.Vec3(1.5, 2, 6.5));
        pig.setNoAi(true);
        int missed = 0;
        for (int i = 0; i < 40; i++) {
            check(h, FoolFates.jam(p) == 2, "Both should be jammed");
            pig.setHealth(pig.getMaxHealth());
            pig.invulnerableTime = 0;
            if (!pig.hurt(h.getLevel().damageSources().mobAttack(one), 1)) missed++;
        }
        check(h, missed >= 24 && missed < 40, "Most blows should miss: " + missed + " of 40");
        check(h, FoolFates.isJammed(two), "The one beside it too");
        // Beyonder abilities
        Zombie rival = weak(h, 5.5, 1.5);                  // (no player may harm another on the test server)
        int cast = 0;
        one.discard();
        two.discard();
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, rival.getEyePosition());
        for (int i = 0; i < 30; i++) {
            int many = FoolFates.jam(p);
            check(h, many >= 1 && FoolFates.isJammed(rival), "The rival should be jammed: " + many);
            var use = new de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent(rival, de.jakob.lotm.LOTMCraft.abilityHandler.getById("fool_illusion_ability"));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(use);
            if (use.isCanceled()) cast++;
        }
        check(h, cast >= 16 && cast < 30, "Most casts should fail: " + cast + " of 30");
        // nobody there: it costs nothing
        rival.discard();
        p.setXRot(-90);
        p.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
        float before = BeyonderData.getSpirituality(p);
        de.jakob.lotm.LOTMCraft.abilityHandler.getById("jam_fate_ability").useAbility(h.getLevel(), p, true, false, false, false);
        check(h, Math.abs(BeyonderData.getSpirituality(p) - before) < 1, "A cast on nobody should be free: " + before + " -> " + BeyonderData.getSpirituality(p));
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 300, batch = "death_messenger")
    public static void deathSendsAMessenger(GameTestHelper h) {
        ServerPlayer p = bringHere(h, beyonder(h, "death", 6), 1.5, 1.5), other = bringHere(h, mockSurvivalPlayer(h), 5.5, 5.5);
        check(h, knows(p, "tensuralotm:bone_messenger_ability") && !knows(p, "tensuralotm:soul_control_ability"), "Each at its Sequence");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        check(h, !com.mcslop.tensuralotm.link.DeathPowers.store(p), "Nothing in hand, nothing to carry");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
        check(h, !com.mcslop.tensuralotm.link.DeathPowers.chosen(p, other.getUUID()) && p.getMainHandItem().getCount() == 7, "Nobody called the messenger");
        com.mcslop.tensuralotm.link.DeathPowers.carry(p, other.getUUID());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 3));
        check(h, com.mcslop.tensuralotm.link.DeathPowers.store(p) && p.getMainHandItem().isEmpty(), "And another for the Ender Chest");
        h.runAfterDelay(20, () -> check(h, !h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Skeleton.class, p.getBoundingBox().inflate(6)).isEmpty(), "Something made of bones should stand there"));
        h.runAfterDelay(140, () -> {
            check(h, other.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 7, "They should have the diamonds: " + other.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND));
            check(h, p.getEnderChestInventory().countItem(net.minecraft.world.item.Items.EMERALD) == 3, "And the chest the emeralds");
            check(h, h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Skeleton.class, p.getBoundingBox().inflate(10)).isEmpty(), "Nobody stays behind");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "death_soul")
    public static void deathPullsSpiritsOut(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "death", 1), 1.5, 1.5);
        Zombie foe = still(h, 1.5, 5.5);
        ServerPlayer rival = bringHere(h, mockSurvivalPlayer(h, "soul-rival"), 5.5, 5.5);
        mortal(p);
        mortal(rival);
        rival.setHealth(rival.getMaxHealth());
        var boss = hinata(h);
        float before = boss.getHealth();
        check(h, com.mcslop.tensuralotm.link.DeathPowers.soul(p, foe) && foe.isAlive(), "First it only hangs loose");
        check(h, com.mcslop.tensuralotm.link.DeathPowers.soul(p, boss) && before - boss.getHealth() <= boss.getMaxHealth() * 0.06f, "A boss only trembles: " + before + " -> " + boss.getHealth());
        h.getLevel().getServer().setPvpAllowed(true);
        check(h, com.mcslop.tensuralotm.link.DeathPowers.soul(p, rival) && rival.isAlive() && rival.getHealth() < rival.getMaxHealth(), "A player is hurt, not killed: " + rival.getHealth() + " of " + rival.getMaxHealth());
        float own = p.getHealth();
        p.invulnerableTime = 0;
        p.hurt(h.getLevel().damageSources().mobAttack(foe), 4);
        check(h, p.getHealth() == own, "Whose spirit is loose strikes nobody");
        h.runAfterDelay(50, () -> {
            check(h, !foe.isAlive() && rival.isAlive() && boss.isAlive(), "The weak one dies of it");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 400, batch = "death_pale")
    public static void deathMakesAPaleWorld(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "death", 1), 1.5, 1.5);
        Zombie foe = still(h, 1.5, 5.5);
        var boss = hinata(h);
        boss.setTarget(p);
        com.mcslop.tensuralotm.link.DeathPowers.pale(p);
        h.runAfterDelay(185, () -> {
            float part = com.mcslop.tensuralotm.link.DeathPowers.withered(foe), great = com.mcslop.tensuralotm.link.DeathPowers.withered(boss);
            check(h, part >= 0.35f && part <= 0.56f && great > 0.1f && great <= 0.25f && com.mcslop.tensuralotm.link.DeathPowers.withered(p) == 0, "Withered: " + part + ", the boss " + great + ", you " + com.mcslop.tensuralotm.link.DeathPowers.withered(p));
            p.setHealth(p.getMaxHealth());
            foe.getPersistentData().putBoolean("tested", true);
            foe.teleportTo(foe.getX() + 60, foe.getY(), foe.getZ());
            h.getLevel().setChunkForced(foe.chunkPosition().x, foe.chunkPosition().z, true);
        });
        h.runAfterDelay(225, () -> {
            check(h, com.mcslop.tensuralotm.link.DeathPowers.withered(foe) < 0.35f, "Outside it comes back: " + com.mcslop.tensuralotm.link.DeathPowers.withered(foe));
            foe.discard();
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "death_end")
    public static void deathIsTheEndpoint(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "death", 0), 1.5, 1.5);
        Zombie foe = still(h, 1.5, 5.5), other = still(h, 4.5, 5.5);
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.getReference(io.github.manasmods.tensura.registry.effect.TensuraMobEffects.INSTANT_REGENERATION), 400, 1));
        foe.setHealth(50);
        p.setHealth(10);
        com.mcslop.tensuralotm.link.DeathPowers.endpoint(p);
        foe.heal(20);
        p.heal(5);
        check(h, foe.getHealth() == 50 && p.getHealth() > 10, "Only you heal: " + foe.getHealth() + ", " + p.getHealth());
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 400, 1));
        check(h, foe.getActiveEffects().stream().noneMatch(i -> i.getEffect().value().isBeneficial()), "No regeneration of any kind: " + foe.getActiveEffects());
        foe.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
        SignaturePowers.mark("wish", foe, foe, 400, 0);
        SignaturePowers.mark("wish", other, other, 400, 0);
        foe.hurt(h.getLevel().damageSources().playerAttack(p), 100_000);
        check(h, !foe.isAlive(), "Nothing brings them back");
        p.teleportTo(p.getX() + 200, p.getY(), p.getZ());
        other.invulnerableTime = 0;
        other.hurt(h.getLevel().damageSources().magic(), 100_000);
        check(h, other.isAlive(), "Far away a wish still does");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "error_answer")
    public static void errorStealsAnswers(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "error", 5), 1.5, 1.5), god = bringHere(h, beyonder(h, "sun", 3), 6.5, 1.5);
        Zombie foe = still(h, 1.5, 5.5);
        check(h, !com.mcslop.tensuralotm.link.ErrorPowers.answer(p, foe), "Nothing to steal yet");
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 1200, 1));
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 1200, 0));
        foe.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 1200, 0));
        check(h, com.mcslop.tensuralotm.link.ErrorPowers.answer(p, foe) && p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED) && !p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Only what is good: " + p.getActiveEffects());
        check(h, !foe.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && !foe.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED) && !p.hasEffect(net.minecraft.world.effect.MobEffects.ABSORPTION), "Gone from them, and nobody has answered");
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(foe, god), "A believer");
        float had = de.jakob.lotm.util.BeyonderData.getSpirituality(god);
        check(h, com.mcslop.tensuralotm.link.ErrorPowers.answer(p, foe) && p.hasEffect(net.minecraft.world.effect.MobEffects.ABSORPTION) && de.jakob.lotm.util.BeyonderData.getSpirituality(god) < had, "The one above them pays for it");
        h.succeed();
    }

    /** A blow as far as the event goes: a zombie's own never reach a demigod. */
    private static net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent blow(LivingEntity on, LivingEntity by, float amount) {
        var event = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(on, new net.neoforged.neoforge.common.damagesource.DamageContainer(on.level().damageSources().mobAttack(by), amount));
        com.mcslop.tensuralotm.link.ErrorPowers.onHit(event);
        return event;
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "error_years")
    public static void errorStealsYears(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "error", 1), 1.5, 1.5);
        Zombie old = still(h, 1.5, 5.5), child = still(h, 4.5, 5.5);
        var boss = hinata(h);
        mortal(p);
        double ran = boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        double walks = old.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        check(h, com.mcslop.tensuralotm.link.ErrorPowers.years(p, com.mcslop.tensuralotm.link.ErrorPowers.AGED, old) && com.mcslop.tensuralotm.link.ErrorPowers.years(p, com.mcslop.tensuralotm.link.ErrorPowers.YOUNG, child) && com.mcslop.tensuralotm.link.ErrorPowers.years(p, com.mcslop.tensuralotm.link.ErrorPowers.YOUNG, boss), "All of them");
        check(h, old.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < walks * 0.5, "Old and slow");
        check(h, child.getScale() < 0.6f && boss.getScale() > 0.9f && boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < ran, "A child, but no boss is: " + child.getScale() + ", " + boss.getScale());
        float[] hits = {blow(p, child, 10).getAmount(), blow(p, old, 10).getAmount()};
        check(h, hits[0] > 0 && hits[0] < hits[1] && hits[1] < 10, "Weaker blows: " + hits[0] + ", " + hits[1]);
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "error_bug")
    public static void errorIsABug(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "error", 0), 1.5, 1.5);
        Zombie by = still(h, 1.5, 4.5), other = still(h, 4.5, 4.5);
        mortal(p);
        com.mcslop.tensuralotm.link.ErrorPowers.bug(p);
        float before = other.getHealth();
        int met = 0;
        for (int i = 0; i < 60; i++) {
            if (!blow(p, by, 2).isCanceled()) met++;
        }
        check(h, met > 12 && met < 48, "About half of them go astray: " + met + " of 60 met");
        h.runAfterDelay(4, () -> {
            check(h, other.getHealth() < before, "They strike the other one: " + before + " -> " + other.getHealth());
            check(h, other.getTarget() == by || !other.isAlive(), "Who does not take it well");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 400, batch = "emperor_entropy")
    public static void emperorLetsOrderRot(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "black_emperor", 2), 1.5, 1.5);
        Zombie foe = still(h, 1.5, 5.5);
        com.mcslop.tensuralotm.link.EmperorPowers.entropy(p);
        h.runAfterDelay(165, () -> {
            float part = com.mcslop.tensuralotm.link.EmperorPowers.decay(foe);
            check(h, part > 0.2f && part < 0.5f && com.mcslop.tensuralotm.link.EmperorPowers.decay(p) == 0, "Rotten: " + part);
            int failed = 0;
            for (int i = 0; i < 400; i++) if (com.mcslop.tensuralotm.link.EmperorPowers.decays(foe)) failed++;
            check(h, failed > 400 * part * 0.6 && failed < 400 * part * 1.4, "So many fail: " + failed + " of 400 at " + part);
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "emperor_law")
    public static void emperorLaysDownTheLaw(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "black_emperor", 0), 1.5, 1.5), rival = bringHere(h, beyonder(h, "sun", 5), 5.5, 5.5);
        Zombie foe = still(h, 1.5, 5.5);
        h.getLevel().getServer().setPvpAllowed(true);
        foe.setHealth(50);
        p.setHealth(10);
        com.mcslop.tensuralotm.link.EmperorPowers.law(p, com.mcslop.tensuralotm.link.EmperorPowers.HEAL);
        foe.heal(20);
        p.heal(5);
        check(h, foe.getHealth() == 50 && p.getHealth() > 10, "Only you heal: " + foe.getHealth() + ", " + p.getHealth());
        rival.getAbilities().mayfly = true;
        rival.getAbilities().flying = true;
        rival.setOnGround(false);
        rival.teleportTo(rival.getX(), rival.getY() + 3, rival.getZ());
        com.mcslop.tensuralotm.link.EmperorPowers.law(p, com.mcslop.tensuralotm.link.EmperorPowers.FLY);
        check(h, !rival.getAbilities().flying && !com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.HEAL, foe), "One law at a time, and nobody else flies");
        com.mcslop.tensuralotm.link.EmperorPowers.law(p, com.mcslop.tensuralotm.link.EmperorPowers.POWERS);
        var boss = hinata(h);
        boss.setTarget(p);
        check(h, com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, rival) && com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, foe) && !com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, p), "Only you use powers");
        check(h, com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, boss), "A boss obeys at first");
        h.runAfterDelay(160, () -> {
            check(h, !com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, boss) && com.mcslop.tensuralotm.link.EmperorPowers.forbids(com.mcslop.tensuralotm.link.EmperorPowers.POWERS, foe), "But not for long");
            h.succeed();
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "emperor_return")
    public static void emperorReturns(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "black_emperor", 0), 1.5, 1.5);
        Zombie foe = still(h, 1.5, 3.5);
        mortal(p);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 400, 0));
        p.invulnerableTime = 0;
        p.setHealth(1);
        SignaturePowers.strike(foe, p, 1_000_000);
        check(h, p.isAlive() && p.getHealth() > p.getMaxHealth() * 0.4f && !p.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && com.mcslop.tensuralotm.link.EmperorPowers.rests(p) > 60_000, "Back again: " + p.getHealth() + ", rests " + com.mcslop.tensuralotm.link.EmperorPowers.rests(p));
        p.removeAllEffects();
        p.invulnerableTime = 0;
        p.setHealth(1);
        SignaturePowers.strike(foe, p, 1_000_000);
        check(h, !p.isAlive(), "Once an hour, not twice");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "priest_conspiracy")
    public static void priestConspires(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "red_priest", 6), 1.5, 1.5);
        Zombie a = still(h, 1.5, 5.5), b = still(h, 4.5, 5.5);
        var boss = hinata(h);
        boss.setTarget(p);
        check(h, com.mcslop.tensuralotm.link.PriestPowers.incite(p) == 2, "Both, but not Hinata");
        float before = a.getHealth();
        a.hurt(h.getLevel().damageSources().magic(), 10);
        float lost = before - a.getHealth();
        check(h, lost > 11, "They guard themselves badly: " + lost);
        check(h, com.mcslop.tensuralotm.link.PriestPowers.mislead(p) == 2 && a.getTarget() == b && b.getTarget() == a && boss.getTarget() == p, "They blame each other");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "priest_descend")
    public static void priestDescends(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "red_priest", 2), 1.5, 1.5);
        check(h, !com.mcslop.tensuralotm.link.PriestPowers.descend(p), "No soldiers");
        Zombie soldier = still(h, 6.5, 6.5), foe = still(h, 6.5, 4.5);
        check(h, de.jakob.lotm.util.helper.subordinates.SubordinateUtils.turnEntityIntoSubordinate(soldier, p), "A soldier");
        float before = foe.getHealth();
        check(h, com.mcslop.tensuralotm.link.PriestPowers.descend(p) && p.distanceTo(soldier) < 3, "Beside the soldier: " + p.distanceTo(soldier));
        check(h, foe.getHealth() < before && soldier.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE) && soldier.getHealth() == soldier.getMaxHealth(), "It strikes enemies only");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_hall")
    public static void foolCallsAHallFromHistory(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 2), 3.5, 3.5);
        Zombie one = weak(h, 5.5, 5.5);
        plain(h, p, "scene_from_history_ability");
        int lost = 0, own = 0;
        for (int i = 0; i < 200; i++) {
            if (FoolFates.astray(one)) lost++;
            if (FoolFates.astray(p)) own++;
        }
        check(h, lost > 90 && lost < 170 && own == 0, "Enemies go astray, you do not: " + lost + ", " + own);
        var aim = one.position().add(3, 0, 0);
        int moved = 0;
        for (int i = 0; i < 40; i++) {
            var event = new de.jakob.lotm.events.custom.TargetLocationEvent(one, 20, 1, true, false, aim);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            if (event.getTargetLocation().distanceTo(aim) > 5) moved++;
        }
        check(h, moved > 12 && moved < 40, "Aimed elsewhere: " + moved + " of 40");
        one.teleportTo(one.getX() + 30, one.getY(), one.getZ());
        for (int i = 0; i < 50; i++) check(h, !FoolFates.astray(one), "Not outside");
        h.succeed();
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_realm")
    public static void foolDrawsTheCurtain(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 1), 3.5, 3.5);
        check(h, knows(p, "tensuralotm:threads_in_food_ability") && knows(p, "tensuralotm:realm_of_mysteries_ability") && knows(p, "tensuralotm:endless_path_ability"), "All three at Sequence 1");
        Zombie in = weak(h, 5.5, 5.5), out = weak(h, 6.5, 6.5);
        out.teleportTo(out.getX() + 24, out.getY(), out.getZ());
        out.setTarget(p);
        in.setTarget(p);
        check(h, out.getTarget() == p && in.getTarget() == p, "Both hunt you");
        plain(h, p, "realm_of_mysteries_ability");
        check(h, out.getTarget() == null && in.getTarget() == p, "Only the one inside still sees you");
        out.setTarget(p);
        check(h, out.getTarget() == null, "It cannot find you again");
        h.runAfterDelay(20, () -> {
            Zombie helper = EntityType.ZOMBIE.create(h.getLevel()), egg = EntityType.ZOMBIE.create(h.getLevel());
            var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 2.5));
            helper.setPos(at);
            egg.setPos(at);
            helper.setNoAi(true);
            egg.setNoAi(true);
            helper.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(helper.blockPosition()), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
            egg.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(egg.blockPosition()), net.minecraft.world.entity.MobSpawnType.SPAWN_EGG, null);
            h.getLevel().addFreshEntity(helper);
            h.getLevel().addFreshEntity(egg);
            h.runAfterDelay(6, () -> {
                check(h, helper.isRemoved() && !egg.isRemoved(), "A helper does not get in, an egg does: " + helper.isRemoved() + ", " + egg.isRemoved());
                h.succeed();
            });
        });
    }

    @Case(template = "empty", timeoutTicks = 200, batch = "fool_path")
    public static void foolGraftsEndToStart(GameTestHelper h) {
        room(h);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(h.getLevel().isPositionEntityTicking(h.absolutePos(new net.minecraft.core.BlockPos(3, 2, 30))), "Not loaded yet")).thenExecute(() -> {
            ServerPlayer p = alone(h, beyonder(h, "fool", 1), 1.5, 1.5);
            Zombie one = weak(h, 1.5, 6.5), other = weak(h, 3.5, 6.5);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, one.getEyePosition());
            int walk = FoolFates.path(p);
            check(h, walk >= 2 && FoolFates.walks(one) && !FoolFates.walks(p), "Both should walk it, and not you: " + walk + ", " + FoolFates.walks(one) + ", " + FoolFates.walks(other));
            var began = one.position();
            check(h, !FoolFates.outOfReach(one, p), "You stand within the stretch");
            one.teleportTo(one.getX(), one.getY(), one.getZ() + 20);                                     // a short leap does not get anybody out
            other.teleportTo(other.getX(), other.getY(), other.getZ() + 90);                              // a long one does
            var arrow = new net.minecraft.world.entity.projectile.Arrow(h.getLevel(), one, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow.setPos(began.x + 4, began.y + 3, began.z + 7);
            arrow.setNoGravity(true);
            h.getLevel().addFreshEntity(arrow);
            h.runAfterDelay(5, () -> {
                check(h, one.position().subtract(began).horizontalDistance() <= FoolFates.LOOP * 0.75, "The end is the start: " + one.position().subtract(began));
                check(h, !FoolFates.walks(other), "Whoever leaps far away is free");
                check(h, arrow.getZ() < began.z, "A shot comes in from behind: " + arrow.position().subtract(began));
                p.teleportTo(p.getX(), p.getY(), p.getZ() - 12);
                check(h, FoolFates.outOfReach(one, p), "And now they do not get to you");
                standing(p);
                float before = p.getHealth();
                p.hurt(h.getLevel().damageSources().mobAttack(one), 5);
                check(h, p.getHealth() == before, "Nor do their blows");
                for (int i = 1; i <= 10; i++) h.runAfterDelay(i * 2, () -> one.teleportTo(one.getX(), one.getY(), began.z + 7));
                h.runAfterDelay(26, () -> {
                    check(h, one.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "It tires them: " + one.getActiveEffects());
                    h.succeed();
                });
            });
        });
    }

    @Case(template = "empty", timeoutTicks = 500, batch = "fool_food")
    public static void foolHidesThreadsInFood(GameTestHelper h) {
        room(h);
        ServerPlayer p = alone(h, beyonder(h, "fool", 1), 1.5, 1.5);
        p.getInventory().clearContent();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        check(h, !FoolFates.lace(p), "Sticks are no food");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 10));
        plain(h, p, "threads_in_food_ability");
        net.minecraft.world.item.ItemStack laced = p.getInventory().items.stream().filter(s -> p.getUUID().equals(FoolFates.threadsOf(s))).findFirst().orElse(net.minecraft.world.item.ItemStack.EMPTY);
        check(h, laced.getCount() == 8 && p.getMainHandItem().getCount() == 2 && FoolFates.threadsOf(p.getMainHandItem()) == null, "Eight with threads, two without: " + laced + ", " + p.getMainHandItem());
        // bosses choke, equals are not yours at once
        var hinata = hinata(h);
        FoolFates.swallow(p, hinata, laced);
        check(h, FoolFates.isJammed(hinata), "A boss should choke");
        ServerPlayer rival = bringHere(h, prayedTo(h, "fool-eater", 2), 6.5, 1.5);
        FoolFates.swallow(p, rival, laced);
        // an orc smells it, and forgets its fight
        var orc = (net.minecraft.world.entity.Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("tensura:orc")).create(h.getLevel());
        orc.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2, 6.5)));
        h.getLevel().addFreshEntity(orc);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 5.5));
        var bait = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), at.x, at.y, at.z, laced.copyWithCount(3));
        bait.setPickUpDelay(400);
        bait.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        h.getLevel().addFreshEntity(bait);
        h.runAfterDelay(60, () -> {
            check(h, !de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils.isMarionette(hinata) && !rival.getData(ModAttachments.MARIONETTE_COMPONENT.get()).isMarionette(), "Neither a boss nor an equal should be yours so fast");
            hinata.discard();
            rival.teleportTo(h.getLevel(), p.getX(), p.getY() + 200, p.getZ(), java.util.Set.of(), 0, 0);
        });
        h.succeedWhen(() -> h.assertTrue(de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils.isMarionette(orc) && com.mcslop.tensuralotm.link.Allegiance.sameSide(p, orc) && bait.getItem().getCount() == 2,
                "The orc should have eaten one and be yours: " + orc.position().subtract(bait.position()) + ", " + bait.getItem() + ", alive " + orc.isAlive()));
    }

    /** Another player: their skills of Tensura fail too, and they eat what they are given. */
    @Case(template = "empty", timeoutTicks = 100, batch = "fool_rival")
    public static void foolAgainstAPlayer(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 1), 1.5, 1.5);
        ServerPlayer rival = bringHere(h, prayedTo(h, "fool-rival", 5), 1.5, 6.5);
        rival.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        var reverser = unique(io.github.manasmods.tensura.registry.skill.UniqueSkills.REVERSER);
        given(rival, reverser, false);
        rival.setInvulnerable(false);                                           // Tensura shields a player until they have been born
        var server = h.getLevel().getServer();
        boolean was = server.isPvpAllowed();
        server.setPvpAllowed(true);
        try {
            int free = 0, jammed = 0;
            for (int i = 0; i < 20; i++) if (!press(rival, reverser, 2)) free++;
            for (int i = 0; i < 40; i++) {
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, rival.getEyePosition());
                check(h, FoolFates.jam(p) >= 1 && FoolFates.isJammed(rival), "The rival should be jammed");
                if (!press(rival, reverser, 2)) jammed++;
            }
            check(h, free == 0 && jammed >= 20 && jammed < 40, "Jammed skills should mostly fail, and others never: " + jammed + " of 40, " + free + " of 20");
            // they eat by themselves
            net.minecraft.world.item.ItemStack bread = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 4);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bread);
            check(h, FoolFates.lace(p), "It is food");
            var laced = p.getInventory().items.stream().filter(x -> FoolFates.threadsOf(x) != null).findFirst().orElseThrow();
            net.neoforged.neoforge.event.EventHooks.onItemUseFinish(rival, laced.copyWithCount(1), 0, net.minecraft.world.item.ItemStack.EMPTY);
            check(h, com.mcslop.tensuralotm.link.SignaturePowers.isMarked("eats_threads", rival), "The threads should be in them");
            check(h, !com.mcslop.tensuralotm.link.SignaturePowers.isMarked("eats_threads", p), "And not in you");
            net.neoforged.neoforge.event.EventHooks.onItemUseFinish(p, laced.copyWithCount(1), 0, net.minecraft.world.item.ItemStack.EMPTY);
            check(h, !com.mcslop.tensuralotm.link.SignaturePowers.isMarked("eats_threads", p), "Your own do nothing to you");
        } finally {
            server.setPvpAllowed(was);
        }
        h.runAfterDelay(20, h::succeed);                                       // LOTMCraft's threads run for a while without trouble
    }

    // ---- 0.40.0: Fool History and Fool Time -----------------------------------------------------------------------------------------------
    private static final String FOOLING = "fooling_ability";

    /** Whoever has just joined cannot be hurt for three seconds, and a mock player's never run out. */
    private static void standing(ServerPlayer p) {
        try {
            var fresh = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            fresh.setAccessible(true);
            fresh.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        p.setInvulnerable(false);
        p.invulnerableTime = 0;
        p.setHealth(p.getMaxHealth());
    }

    private static void volley(ServerPlayer p, net.minecraft.world.damagesource.DamageSource blow, float hit) {
        int lies = com.mcslop.tensuralotm.link.FoolTales.tellings(p), landed = 0;
        for (int i = 0; i < 60 && landed < 3; i++) {                                         // a Fool has a feeling for danger: many never land
            float before = p.getHealth();
            p.invulnerableTime = 0;
            p.hurt(blow, hit);
            if (p.getHealth() < before || com.mcslop.tensuralotm.link.FoolTales.tellings(p) < lies) landed++;
        }
    }

    /** Blows strike the projection; a volley is one blow; a prison counts for two; then it is over, and rests. */
    @Case(template = "empty", timeoutTicks = 300, batch = "fool_history")
    public static void foolHistoryBlowsAndPrison(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 0), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 3.5, 4.5);
        orc.setNoAi(true);
        standing(p);
        // its fists never reach a god: light does, and with the addon Nightmare only another god's
        ServerPlayer god = bringHere(h, prayedTo(h, "other-god", 0), 4.5, 6.5);
        PlayerLink.syncNow(god);
        god.getData(ModAttachments.SANITY_COMPONENT).setSanity(1f);
        boolean pvp = h.getLevel().getServer().isPvpAllowed();
        h.getLevel().getServer().setPvpAllowed(true);
        standing(p);
        net.minecraft.world.damagesource.DamageSource landed = null;
        float whole = p.getHealth(), tried = 0;
        for (LivingEntity by : List.of(orc, god)) {
            for (float part : new float[]{0.06f, 0.2f, 0.6f, 2}) {                         // how hard one must strike differs from pack to pack
                if (p.getHealth() < whole) break;
                landed = de.jakob.lotm.damage.ModDamageTypes.source(h.getLevel(), de.jakob.lotm.damage.ModDamageTypes.LIGHT, by);
                volley(p, landed, tried = p.getMaxHealth() * part);
            }
        }
        var blow = landed;
        int cost = com.mcslop.tensuralotm.link.PowerLadder.rank((LivingEntity) blow.getEntity()) >= com.mcslop.tensuralotm.link.PowerLadder.rank(p) ? 2 : 1;
        float hit = Math.max(tried, p.getMaxHealth() * 0.2f);
        TensuraLotm.LOGGER.info("[test] {} of {} left after blows of {} by {}, cost {}", p.getHealth(), whole, tried, blow.getEntity(), cost);
        check(h, p.getHealth() < whole && p.isAlive(), "Without the lie it should hurt: " + p.getHealth());
        standing(p);
        p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).enableAllAbilities();            // a god's blow shuts them for a while
                fromSlotAgain(h, p, FOOLING, com.mcslop.tensuralotm.link.FoolingForms.HISTORY, null);
        check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 4, "Four tellings: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
        p.hurt(h.getLevel().damageSources().mobAttack(orc), hit);
        check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 4, "What never lands costs no lie");
        volley(p, blow, hit);
        check(h, p.getHealth() == whole, "It struck the projection: " + p.getHealth() + " of " + whole);
        check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 4 - cost, "A volley is one blow: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
        check(h, com.mcslop.tensuralotm.link.FoolStage.hasFalseSelf(p), "The projection should stand there");
        h.runAfterDelay(15, () -> {
            if (cost == 1) volley(p, blow, hit);
            check(h, p.getHealth() == whole && com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 2, "The second blow: " + p.getHealth() + ", " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
            var prison = TensuraMobEffects.getReference(TensuraMobEffects.INFINITE_IMPRISONMENT);
            bringHere(h, p, 1.5, 1.5);
            var was = p.position();
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(prison, 400));
            check(h, p.hasEffect(prison), "The prison should take at first");
            h.runAfterDelay(10, () -> {
                check(h, !p.hasEffect(prison), "The prison should hold nobody");
                check(h, p.position().distanceTo(was) > 3, "You stand elsewhere: " + p.position().distanceTo(was));
                check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 0, "A prison counts for two: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
                p.setHealth(p.getMaxHealth());
                volley(p, blow, hit);
                check(h, p.getHealth() < p.getMaxHealth(), "Now it hurts again");
                p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).enableAllAbilities();            // a god's blow shuts them for a while
                fromSlotAgain(h, p, FOOLING, com.mcslop.tensuralotm.link.FoolingForms.HISTORY, null);
                check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 0, "History rests first");
                check(h, BeyonderData.getSpirituality(p) >= 999_000f, "And that costs nothing: " + BeyonderData.getSpirituality(p));
                h.getLevel().getServer().setPvpAllowed(pvp);
                h.succeed();
            });
        });
    }

    /** Already caught, and then it was never you: LOTMCraft's Spatial Cage, a Justiciar's imprisonment, a barrier of Tensura's. */
    @Case(template = "empty", timeoutTicks = 300, batch = "fool_history_cages")
    public static void foolHistoryOpensCages(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 0), 1.5, 1.5);
        ServerPlayer keeper = bringHere(h, prayedTo(h, "cage-keeper", 3), 1.5, 12.5);
        standing(p);
        var level = h.getLevel();
        var middle = p.position().add(0, 1, 0);
        de.jakob.lotm.beyonders.abilities.door.SpatialCageAbility.place(keeper, level, middle, false, 3);
        h.runAfterDelay(30, () -> {
            check(h, level.getBlockState(net.minecraft.core.BlockPos.containing(middle.add(5, 0, 0))).is(net.minecraft.world.level.block.Blocks.BARRIER), "The cage should stand first");     // Bone Softening sheds its slowness, not its walls
            fromSlotAgain(h, p, FOOLING, com.mcslop.tensuralotm.link.FoolingForms.HISTORY, null);
            double far = p.position().distanceTo(middle);
            TensuraLotm.LOGGER.info("[test] out of the cage, {} blocks from its middle", far);
            check(h, far > 6, "You should stand outside: " + far);
            check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 2, "It counts for two: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(keeper));      // takes the cage down
            h.runAfterDelay(20, () -> {
                check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 2, "Outside nothing holds you any more: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
                var orc = tensuraMob(h, "orc", 4.5, 6.5);
                orc.setNoAi(true);
                var wall = new io.github.manasmods.tensura.entity.magic.barrier.RangedBarrierEntity(level, orc);
                wall.setSize(3);
                wall.setHealth(100);
                wall.setLife(400);
                wall.setPos(p.getX(), p.getY() - 1, p.getZ());
                var was = p.position();
                level.addFreshEntity(wall);
                h.runAfterDelay(10, () -> {
                    TensuraLotm.LOGGER.info("[test] the barrier {} and the player {}", wall.getBoundingBox(), p.position());
                    check(h, p.position().distanceTo(was) > 3 && !wall.getBoundingBox().contains(p.position()), "Outside the barrier: " + p.position().distanceTo(was));
                    check(h, com.mcslop.tensuralotm.link.FoolTales.tellings(p) == 0, "It counts for two as well: " + com.mcslop.tensuralotm.link.FoolTales.tellings(p));
                    wall.discard();
                    h.succeed();
                });
            });
        });
    }

    /** A lower Sequence has less room for magicules. What was too much killed them (found with two real players). */
    @Case(template = "empty", timeoutTicks = 200, batch = "fall_in_rank")
    public static void whoFallsInRankIsNotPoisoned(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 1), 1.5, 1.5);
        standing(p);
        var existence = TensuraStorages.getExistenceFrom(p);
        existence.setMagicule(p.getAttributeValue(TensuraAttributes.MAX_MAGICULE));
        existence.setAura(p.getAttributeValue(TensuraAttributes.MAX_AURA));
        double before = existence.getMagicule();
        BeyonderData.setBeyonder(p, "fool", 7, true, false, true, false, true, true);
        PlayerLink.syncNow(p);
        double most = p.getAttributeValue(TensuraAttributes.MAX_MAGICULE);
        check(h, most < before, "There should be less room now: " + before + " -> " + most);
        check(h, existence.getMagicule() <= most + 0.01 && existence.getAura() <= p.getAttributeValue(TensuraAttributes.MAX_AURA) + 0.01, "The energy goes with the rank: " + existence.getMagicule() + " of " + most);
        h.runAfterDelay(60, () -> {
            check(h, p.isAlive() && !p.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.MAGICULE_POISON)), "And poisons nobody: " + p.getActiveEffects());
            h.succeed();
        });
    }

    /** Stopped, stolen and turned back: none of it for the one who fooled time, all of it for the orc beside them. */
    @Case(template = "empty", timeoutTicks = 300, batch = "fool_time")
    public static void foolTime(GameTestHelper h) {
        ServerPlayer p = alone(h, beyonder(h, "fool", 0), 1.5, 1.5);
        var orc = tensuraMob(h, "orc", 3.5, 4.5);
        orc.setNoAi(true);
        standing(p);
        var level = h.getLevel();
        var field = new de.jakob.lotm.entity.custom.ability_entities.TimeChangeEntity(de.jakob.lotm.entity.ModEntities.TIME_CHANGE.get(), level, 400, null, 12, 0.00001f);
        field.setPos(p.position());
        level.addFreshEntity(field);
        h.runAfterDelay(5, () -> {
            check(h, speed(p) < 0.01f && speed(orc) < 0.01f, "Time should stand still at first: " + speed(p) + ", " + speed(orc));
            de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler.stealTime(p, 200);
            fromSlotAgain(h, p, FOOLING, com.mcslop.tensuralotm.link.FoolingForms.TIME, null);
            check(h, speed(p) == 1, "Not for you: " + speed(p));
            check(h, !de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler.isTimeStolen(p) && !p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "Stolen time is yours again");
            h.runAfterDelay(10, () -> {
                check(h, speed(p) == 1 && speed(orc) < 0.01f, "And it stays so: " + speed(p) + ", " + speed(orc));
                check(h, nightmareStops(h, p, orc), "Nightmare's time stop should spare you, and only you");
                field.discard();
                // time turned back
                de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler.startOrTriggerReverse(level, orc, 12, 200);
                h.runAfterDelay(10, () -> {
                    p.teleportTo(p.getX() + 3, p.getY(), p.getZ());
                    orc.teleportTo(orc.getX() + 3, orc.getY(), orc.getZ());
                    var mine = p.position();
                    var its = orc.position();
                    h.runAfterDelay(5, () -> {
                        de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler.startOrTriggerReverse(level, orc, 12, 200);
                        h.runAfterDelay(50, () -> {
                            check(h, orc.position().distanceTo(its) > 2, "It should be back where it was: " + orc.position().distanceTo(its));
                            check(h, p.position().distanceTo(mine) < 1, "You should not: " + p.position().distanceTo(mine));
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    private static float speed(LivingEntity e) {
        return de.jakob.lotm.entity.custom.ability_entities.TimeChangeEntity.getTimeMultiplier(e.getUUID());
    }

    /** True without that addon. */
    private static boolean nightmareStops(GameTestHelper h, ServerPlayer p, LivingEntity other) {
        if (!net.neoforged.fml.ModList.get().isLoaded("trnightmare")) return true;
        try {
            var asked = Class.forName("com.github.hvnbael.trnightmare.compat.SpacetimeDominationBypass").getMethod("isTimeStopImmune", LivingEntity.class, java.util.UUID.class);
            java.util.UUID caster = java.util.UUID.randomUUID();
            boolean you = (boolean) asked.invoke(null, p, caster), it = (boolean) asked.invoke(null, other, caster);
            TensuraLotm.LOGGER.info("[test] Nightmare spares the Fool: {}, the orc: {}", you, it);
            return you && !it;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
