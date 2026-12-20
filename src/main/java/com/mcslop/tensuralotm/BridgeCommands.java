package com.mcslop.tensuralotm;

import com.mcslop.tensuralotm.link.LordOfMysteries;
import com.mcslop.tensuralotm.link.PlayerLink;
import com.mcslop.tensuralotm.link.UniquenessLooks;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.UniquenessComponent;
import de.jakob.lotm.entity.custom.uniqueness.UniquenessEntity;
import de.jakob.lotm.network.PacketHandler;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * /tensuralotm uniqueness give <player> <pathway> [ascend]  - hand a Uniqueness straight to a player (taken from whoever
 *                                                              had it; "ascend" also makes them Sequence 1 of it)
 * /tensuralotm uniqueness take <players>                     - take it away again
 * /tensuralotm uniqueness summon <pathway>                   - set the Uniqueness itself floating in front of you
 * /tensuralotm uniqueness list                               - who holds which
 * /tensuralotm labyrinth enter | leave                       - without looking for a gate
 * /tensuralotm labyrinth reset                               - a new one for whoever goes in next
 * /tensuralotm labyrinth floor <1-5>                         - open the way down without its guardians
 *
 * LOTMCraft only lets a Sequence 1 of the same pathway pick a Uniqueness up, and it kills any lower Beyonder who
 * touches it, so testing one is otherwise near impossible. Operators only (permission level 2).
 */
public final class BridgeCommands {
    private BridgeCommands() {}

    private static final SuggestionProvider<CommandSourceStack> PATHWAYS = (ctx, b) ->
            SharedSuggestionProvider.suggest(pathways(), b);

    private static List<String> pathways() {
        List<String> all = new ArrayList<>(BeyonderData.pathwayInfos.keySet());
        all.removeIf(p -> p.isEmpty() || p.equals("none"));
        all.sort(String::compareTo);
        return all;
    }

    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("tensuralotm").requires(s -> s.hasPermission(2))
                .then(Commands.literal("uniqueness")
                        .then(Commands.literal("give")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("pathway", StringArgumentType.word()).suggests(PATHWAYS)
                                                .executes(c -> give(c, false))
                                                .then(Commands.literal("ascend").executes(c -> give(c, true))))))
                        .then(Commands.literal("take")
                                .then(Commands.argument("players", EntityArgument.players()).executes(BridgeCommands::take)))
                        .then(Commands.literal("summon")
                                .then(Commands.argument("pathway", StringArgumentType.word()).suggests(PATHWAYS)
                                        .executes(BridgeCommands::summon)))
                        .then(Commands.literal("list").executes(BridgeCommands::list)))
                .then(Commands.literal("labyrinth")
                        .then(Commands.literal("enter").executes(c -> labyrinth(c, com.mcslop.tensuralotm.labyrinth.Labyrinth::enter)))
                        .then(Commands.literal("leave").executes(c -> labyrinth(c, com.mcslop.tensuralotm.labyrinth.Labyrinth::leave)))
                        .then(Commands.literal("reset").executes(c -> labyrinth(c, com.mcslop.tensuralotm.labyrinth.Labyrinth::renew)))
                        .then(Commands.literal("floor")
                                .then(Commands.argument("floor", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 5)).executes(c -> {
                                    int floor = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "floor");
                                    com.mcslop.tensuralotm.labyrinth.Labyrinth.open(c.getSource().getServer(), floor);
                                    c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.labyrinth.command.floor", floor), true);
                                    return 1;
                                }))))
                .then(Commands.literal("losecontrol")
                        .then(Commands.argument("targets", EntityArgument.entities()).executes(BridgeCommands::loseControl)))
                .then(Commands.literal("lostcontrol")
                        .then(Commands.argument("pathway", StringArgumentType.word()).suggests(PATHWAYS)
                                .then(Commands.argument("sequence", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 9))
                                        .executes(BridgeCommands::summonLost))))
                .then(Commands.literal("castleaura")
                        .then(Commands.argument("minutes", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                .executes(BridgeCommands::castleAura)))
                .then(Commands.literal("lordofmysteries")
                        .then(Commands.literal("grant")
                                .then(Commands.argument("player", EntityArgument.player()).executes(BridgeCommands::grantLord)))
                        .then(Commands.literal("status")
                                .then(Commands.argument("player", EntityArgument.player()).executes(BridgeCommands::lordStatus)))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("player", EntityArgument.player()).executes(BridgeCommands::resetLord)))));
    }

    /** /tensuralotm castleaura <minutes>: the held item, as if it had lain in the Sefirah Castle that much longer. */
    private static int castleAura(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var player = c.getSource().getPlayerOrException();
        var held = player.getMainHandItem();
        if (!com.mcslop.tensuralotm.link.CastleAura.takes(held)) {
            c.getSource().sendFailure(Component.literal("Hold something that takes on the castle's aura: tools, armour, artifacts, characteristics or coins."));
            return 0;
        }
        com.mcslop.tensuralotm.link.CastleAura.add(held, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "minutes"),
                player.getGameProfile().getName());
        int stage = com.mcslop.tensuralotm.link.CastleAura.stage(held);
        c.getSource().sendSuccess(() -> Component.literal(stage == 2 ? "It is steeped in the aura." : stage == 1 ? "The aura has touched it." : "Not enough yet."), false);
        return Math.max(1, stage);
    }

    /** /tensuralotm losecontrol <targets>: their sanity breaks here and now, with everything that follows. */
    private static int loseControl(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int lost = 0;
        for (var target : EntityArgument.getEntities(c, "targets")) {
            if (!(target instanceof net.minecraft.world.entity.LivingEntity e) || !BeyonderData.isBeyonder(e)) continue;
            e.hurt(de.jakob.lotm.damage.ModDamageTypes.source(e.level(), de.jakob.lotm.damage.ModDamageTypes.LOOSING_CONTROL), Float.MAX_VALUE);
            if (e.isDeadOrDying()) lost++;
        }
        int n = lost;
        if (n == 0) c.getSource().sendFailure(Component.literal("No Beyonder among them who could lose control."));
        else c.getSource().sendSuccess(() -> Component.literal(n + " lost control."), true);
        return n;
    }

    /** /tensuralotm lostcontrol <pathway> <sequence>: sets such a monster down in front of you. */
    private static int summonLost(CommandContext<CommandSourceStack> c) {
        String pathway = StringArgumentType.getString(c, "pathway").toLowerCase();
        int sequence = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "sequence");
        if (!pathways().contains(pathway)) {
            c.getSource().sendFailure(Component.literal("Unknown pathway " + pathway));
            return 0;
        }
        var lost = new com.mcslop.tensuralotm.lostcontrol.LostControlEntity(c.getSource().getLevel(), pathway, sequence,
                com.mcslop.tensuralotm.lostcontrol.LostControlEntity.RANDOM_SKIN);
        var look = net.minecraft.world.phys.Vec3.directionFromRotation(0, c.getSource().getRotation().y);
        var at = c.getSource().getPosition().add(look.scale(4));
        lost.moveTo(at.x, at.y, at.z, c.getSource().getRotation().y + 180, 0);
        lost.yBodyRot = lost.yHeadRot = lost.getYRot();
        c.getSource().getLevel().addFreshEntity(lost);
        c.getSource().sendSuccess(() -> Component.literal("A Sequence " + sequence + " of the " + pathway + " pathway has lost control."), true);
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> c, boolean ascend) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        String pathway = StringArgumentType.getString(c, "pathway").toLowerCase();
        if (!BeyonderData.pathwayInfos.containsKey(pathway)) {
            c.getSource().sendFailure(Component.translatable("tensuralotm.command.uniqueness.unknown", pathway));
            return 0;
        }
        giveTo(target, pathway, ascend);
        boolean angel = BeyonderData.getPathway(target).equalsIgnoreCase(pathway) && BeyonderData.getSequence(target) <= 1;
        c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.uniqueness.given",
                UniquenessSkill.prettyPathway(pathway), target.getDisplayName()), true);
        if (!angel) c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.uniqueness.not_angel"), false);
        return 1;
    }

    /** Give the pathway's Uniqueness to this player, taking it from any holder and removing it from the world. */
    public static void giveTo(ServerPlayer target, String pathway, boolean ascend) {
        var server = target.getServer();
        if (server == null) return;
        // A second castle Uniqueness (Fool / Error / Door) for someone who already holds one is accommodated beside it,
        // not swapped for it (the road to the Lord of Mysteries)
        String current = LordOfMysteries.recorded(target);
        boolean castle = LordOfMysteries.PATHWAYS.contains(pathway);
        boolean holdsCastleOne = LordOfMysteries.PATHWAYS.stream().anyMatch(w -> LordOfMysteries.holds(target, w));
        if (castle && holdsCastleOne && !LordOfMysteries.holds(target, pathway) && !pathway.equals(current)) {
            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                if (other != target && UniquenessSkill.holds(other, pathway)) clear(other);
            }
            LordOfMysteries.removeFromWorld(server, pathway);
            LordOfMysteries.accommodate(target, pathway);
            return;
        }
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other != target && UniquenessSkill.holds(other, pathway)) clear(other);
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (UniquenessEntity e : level.getEntities(EntityTypeTest.forClass(UniquenessEntity.class),
                    e -> pathway.equalsIgnoreCase(e.getPathway()))) {
                e.discard();
            }
        }
        UniquenessEntity.ACTIVE_ENTITIES.remove(pathway);
        if (ascend && !(BeyonderData.getPathway(target).equalsIgnoreCase(pathway) && BeyonderData.getSequence(target) <= 1)) {
            // Walk down the Sequences like a real advance (LOTM grants abilities per Sequence); an operator's
            // command skips LOTM's cap on how many may hold a Sequence.
            int from = BeyonderData.isBeyonder(target) && BeyonderData.getPathway(target).equalsIgnoreCase(pathway)
                    ? BeyonderData.getSequence(target) - 1 : 9;
            for (int seq = from; seq >= 1; seq--) {
                BeyonderData.setBeyonder(target, pathway, seq, true, false, true, false, true, true);
            }
        }
        UniquenessComponent comp = target.getData(ModAttachments.UNIQUENESS_COMPONENT);
        comp.setHasUniqueness(true);
        comp.setUniquenessPathway(pathway);
        if (BeyonderData.playerMap != null) BeyonderData.playerMap.setUniqueness(target, pathway);
        PacketHandler.syncUniquenessToPlayer(target);
        PlayerLink.syncNow(target);
        UniquenessLooks.update(target);
    }

    private static void clear(ServerPlayer p) {
        UniquenessComponent comp = p.getData(ModAttachments.UNIQUENESS_COMPONENT);
        comp.setHasUniqueness(false);
        comp.setUniquenessPathway("");
        if (BeyonderData.playerMap != null) BeyonderData.playerMap.setUniqueness(p, "none");
        PacketHandler.syncUniquenessToPlayer(p);
        PlayerLink.syncNow(p);
        UniquenessLooks.update(p);
    }

    private static int labyrinth(CommandContext<CommandSourceStack> c, java.util.function.Consumer<ServerPlayer> what) throws CommandSyntaxException {
        what.accept(c.getSource().getPlayerOrException());
        c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.labyrinth.command.done"), true);
        return 1;
    }

    private static int take(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        int n = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) {
            if (!p.getData(ModAttachments.UNIQUENESS_COMPONENT).hasUniqueness()) continue;
            clear(p);
            n++;
            c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.uniqueness.taken", p.getDisplayName()), true);
        }
        return n;
    }

    private static int summon(CommandContext<CommandSourceStack> c) {
        String pathway = StringArgumentType.getString(c, "pathway").toLowerCase();
        if (!BeyonderData.pathwayInfos.containsKey(pathway)) {
            c.getSource().sendFailure(Component.translatable("tensuralotm.command.uniqueness.unknown", pathway));
            return 0;
        }
        ServerLevel level = c.getSource().getLevel();
        var look = c.getSource().getEntity() == null ? net.minecraft.world.phys.Vec3.ZERO
                : c.getSource().getEntity().getLookAngle().multiply(1, 0, 1).normalize().scale(3);
        boolean ok = UniquenessEntity.trySpawn(level, c.getSource().getPosition().add(look).add(0, 1, 0), pathway);
        if (!ok) {
            c.getSource().sendFailure(Component.translatable("tensuralotm.command.uniqueness.cannot_summon", UniquenessSkill.prettyPathway(pathway)));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.uniqueness.summoned", UniquenessSkill.prettyPathway(pathway)), true);
        return 1;
    }

    private static int grantLord(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        LordOfMysteries.grant(p);
        if (!LordOfMysteries.isLord(p)) {
            c.getSource().sendFailure(Component.translatable("tensuralotm.command.lord_of_mysteries.failed", p.getDisplayName()));
            return 0;
        }
        var races = io.github.manasmods.manascore.race.api.RaceAPI.getRaceFrom(p);
        races.setRace(com.mcslop.tensuralotm.race.GrayFogRaces.LORD_OF_MYSTERIES.get(), false);
        c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.lord_of_mysteries.granted", p.getDisplayName()), true);
        return 1;
    }

    private static int lordStatus(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        c.getSource().sendSuccess(() -> Component.translatable(LordOfMysteries.isLord(p)
                ? "tensuralotm.command.lord_of_mysteries.is_lord" : "tensuralotm.command.lord_of_mysteries.status",
                p.getDisplayName()).append(LordOfMysteries.describe(p)), false);
        return 1;
    }

    private static int resetLord(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        LordOfMysteries.reset(p);
        c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.lord_of_mysteries.reset", p.getDisplayName()), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        int n = 0;
        for (ServerPlayer p : c.getSource().getServer().getPlayerList().getPlayers()) {
            UniquenessComponent comp = p.getData(ModAttachments.UNIQUENESS_COMPONENT);
            if (!comp.hasUniqueness()) continue;
            n++;
            String path = comp.getUniquenessPathway();
            c.getSource().sendSuccess(() -> Component.literal(" - ").append(p.getDisplayName())
                    .append(": " + UniquenessSkill.prettyPathway(path) + " (" + comp.getKillCount() + " kills)"), false);
        }
        if (n == 0) c.getSource().sendSuccess(() -> Component.translatable("tensuralotm.command.uniqueness.none"), false);
        return n;
    }
}
