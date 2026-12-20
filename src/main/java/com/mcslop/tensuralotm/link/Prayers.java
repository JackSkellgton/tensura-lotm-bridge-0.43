package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mojang.brigadier.CommandDispatcher;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Named followers pray to the one who named them, by LOTMCraft's own rules for honorific names: the namer needs one (from
 * Sequence 3), a Sequence 3 hears 4000 blocks far, an angel everywhere.
 *  - In danger a follower calls for help. At dawn one of them says the morning prayer.
 *  - The namer answers by a click in the chat: a blessing, a power lent (the follower casts one of the namer's abilities),
 *    or by going there. Each costs spirituality.
 *  - Calls for help left unanswered wear faith away. Who has lost it is no anchor (Followers) until a prayer is answered.
 */
public final class Prayers {
    private Prayers() {}

    public enum Need { DANGER, DAWN }

    public enum Answer { BLESS, LEND, GO }

    private record Prayer(UUID to, Need need, long until) {}

    private static final int SECOND = 20, MINUTE = 1200;
    private static final double REGION = 4000;                       // LOTMCraft's own reach of a Sequence 3
    /** Lent powers stay below the angels' own, which would level the land around the follower. */
    private static final int LENT_AT_MOST = 4;

    /** Open prayers by the follower who prays. */
    private static final Map<UUID, Prayer> OPEN = new HashMap<>();
    private static final Map<UUID, Long> FOLLOWER_REST = new HashMap<>(), OWNER_REST = new HashMap<>();
    private static long day = -1;

    // ---- who hears whom -----------------------------------------------------------------------------------------------
    public static boolean hears(ServerPlayer owner, LivingEntity follower) {
        if (!BridgeConfig.FOLLOWERS_PRAY.get() || !BeyonderData.isBeyonder(owner)) return false;
        int seq = BeyonderData.getSequence(owner);
        if (seq > 3 || BeyonderData.getHonorificName(owner).filter(n -> !n.isEmpty()).isEmpty()) return false;
        return seq < 3 || owner.level() == follower.level() && owner.distanceToSqr(follower) < REGION * REGION;
    }

    // ---- praying --------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof Mob mob) || !mob.hasCustomName() || !mob.isAlive() || mob.getHealth() > mob.getMaxHealth() * 0.35f
                || !(mob.level() instanceof ServerLevel level) || !(e.getSource().getEntity() instanceof LivingEntity by) || by == mob) return;
        UUID namer = Followers.namer(mob);
        if (namer == null || namer.equals(by.getUUID())) return;
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(namer);
        if (owner != null) pray(mob, owner, Need.DANGER);
    }

    /** @return whether the prayer was heard */
    public static boolean pray(Mob mob, ServerPlayer owner, Need need) {
        long now = owner.server.overworld().getGameTime();
        if (!hears(owner, mob) || OPEN.containsKey(mob.getUUID()) || FOLLOWER_REST.getOrDefault(mob.getUUID(), 0L) > now
                || need == Need.DANGER && OWNER_REST.getOrDefault(owner.getUUID(), 0L) > now) return false;
        boolean danger = need == Need.DANGER;
        OPEN.put(mob.getUUID(), new Prayer(owner.getUUID(), need, now + (danger ? MINUTE : 5 * MINUTE)));
        if (danger) {
            FOLLOWER_REST.put(mob.getUUID(), now + 5 * MINUTE);
            OWNER_REST.put(owner.getUUID(), now + 20 * SECOND);
        }
        owner.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSync(0.01f, owner);          // as a player's prayer does

        String line = BeyonderData.getHonorificName(owner).map(n -> n.lines().getFirst()).orElse("");
        owner.sendSystemMessage(Component.literal("\"" + line + "...\"").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        owner.sendSystemMessage(Component.translatable("tensuralotm.prayer." + need.name().toLowerCase(Locale.ROOT), mob.getName(),
                mob.getBlockX(), mob.getBlockY(), mob.getBlockZ()).withStyle(danger ? ChatFormatting.RED : ChatFormatting.GREEN));
        var buttons = Component.empty().append(button(Answer.BLESS, mob));
        if (danger) buttons.append(" ").append(button(Answer.LEND, mob));
        owner.sendSystemMessage(buttons.append(" ").append(button(Answer.GO, mob)));
        owner.playNotifySound(danger ? SoundEvents.BELL_RESONATE : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, danger ? 0.7f : 1.1f);
        ServerLevel level = (ServerLevel) mob.level();
        com.mcslop.tensuralotm.link.PowerLooks.blessed(mob);
        return true;
    }

    private static Component button(Answer a, Mob mob) {
        String id = a.name().toLowerCase(Locale.ROOT);
        return Component.translatable("tensuralotm.prayer.button." + id).withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tensuralotm_answer " + id + " " + mob.getUUID()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("tensuralotm.prayer.button." + id + ".tip", Math.round(price(a) * 100)))));
    }

    /** What an answer costs, as a share of the whole spirituality. */
    private static float price(Answer a) {
        return BridgeConfig.PRAYER_COST.get().floatValue() * (a == Answer.GO ? 1.5f : 1);
    }

    // ---- answering ------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        register(e.getDispatcher());
    }

    /** What the chat buttons run. Anybody may: it only answers prayers that were made to them. */
    private static void register(CommandDispatcher<CommandSourceStack> d) {
        var root = Commands.literal("tensuralotm_answer");
        for (Answer a : Answer.values()) {
            root.then(Commands.literal(a.name().toLowerCase(Locale.ROOT)).then(Commands.argument("follower", UuidArgument.uuid())
                    .executes(c -> answer(c.getSource().getPlayerOrException(), UuidArgument.getUuid(c, "follower"), a) ? 1 : 0)));
        }
        d.register(root);
    }

    /** @return whether the prayer was answered */
    public static boolean answer(ServerPlayer owner, UUID follower, Answer how) {
        Prayer prayer = OPEN.get(follower);
        long now = owner.server.overworld().getGameTime();
        if (prayer == null || !prayer.to.equals(owner.getUUID()) || prayer.until < now) return say(owner, "gone");
        Mob mob = find(owner.server, follower);
        if (mob == null) return say(owner, "gone");
        if (!owner.isAlive() || owner.isSpectator()) return false;
        if (!hears(owner, mob)) return say(owner, "too_far");
        float cost = owner.getAbilities().instabuild ? 0 : BeyonderData.getMaxSpirituality(owner) * price(how);
        if (BeyonderData.getSpirituality(owner) < cost) return say(owner, "drained");
        boolean done = switch (how) {
            case BLESS -> bless(mob, prayer.need);
            case LEND -> lend(owner, mob) || say(owner, "no_enemy");
            case GO -> go(owner, mob);
        };
        if (!done) return false;
        if (cost > 0) BeyonderData.reduceSpirituality(owner, cost);
        OPEN.remove(follower);
        FoolFates.heard(owner);
        boolean back = Followers.doubt(owner.server, follower, 0);
        owner.sendSystemMessage(Component.translatable("tensuralotm.prayer.done." + how.name().toLowerCase(Locale.ROOT), mob.getName()).withStyle(ChatFormatting.AQUA));
        if (back) owner.sendSystemMessage(Component.translatable("tensuralotm.prayer.faith_back", mob.getName()).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        return true;
    }

    private static boolean say(ServerPlayer owner, String what) {
        owner.sendSystemMessage(Component.translatable("tensuralotm.prayer." + what).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return false;
    }

    private static boolean bless(Mob mob, Need need) {
        boolean danger = need == Need.DANGER;
        int ticks = danger ? 30 * SECOND : 10 * MINUTE;
        mob.heal(mob.getMaxHealth() * (danger ? 0.5f : 1));
        mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0));
        if (danger) {
            mob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 10 * SECOND, 1));
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 1));
        } else {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
        }
        light(mob);
        return true;
    }

    /** The follower casts one of its namer's abilities at whoever it fights, as strong as the namer's own (Sequence 4 at most). */
    private static boolean lend(ServerPlayer owner, Mob mob) {
        LivingEntity foe = mob.getTarget() != null ? mob.getTarget() : mob.getLastHurtByMob();
        if (foe == null || !foe.isAlive() || foe == owner || foe.level() != mob.level() || foe.distanceTo(mob) > 48) return false;
        mob.setTarget(foe);
        AllyUtil.addAllyOneWay(mob, owner);                          // it must not strike its own god
        mob.lookAt(EntityAnchorArgument.Anchor.EYES, foe.getBoundingBox().getCenter());
        mob.setYHeadRot(mob.getYRot());
        int seq = Math.max(LENT_AT_MOST, BeyonderData.getSequence(owner));
        List<Ability> fit = new ArrayList<>();
        for (Ability a : LOTMCraft.abilityHandler.getByPathwayAndSequence(BeyonderData.getPathway(owner), seq)) {
            if (!(a instanceof ToggleAbility) && a.canUse(mob, false, false, false) && a.shouldUseAbility(mob)) fit.add(a);
        }
        if (fit.isEmpty()) return false;
        // It calls because something is killing it: what strikes goes before songs, rites and hiding, the strongest first
        fit.sort(Comparator.comparingDouble((Ability a) -> a.baseDamage).thenComparingDouble(a -> a.getNPCPriority(mob)).reversed());
        long striking = fit.stream().filter(a -> a.baseDamage > 0).count();
        Ability chosen = fit.get(mob.getRandom().nextInt(Math.clamp(striking, 1, 3)));
        ServerLevel level = (ServerLevel) mob.level();
        if (!cast(chosen, level, mob, seq)) {
            fit.remove(chosen);
            chosen = null;
            for (Ability a : fit) if (cast(a, level, mob, seq)) {
                chosen = a;
                break;
            }
            if (chosen == null) return false;
        }
        light(mob);
        strike(level, mob, foe);
        owner.sendSystemMessage(Component.translatable("tensuralotm.prayer.lent", mob.getName(), chosen.getName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        return true;
    }

    /** Some of LOTMCraft's abilities only count on players and break off in the hands of a creature (Magnify looks for a wound that is not in its list). */
    private static boolean cast(Ability a, ServerLevel level, Mob mob, int seq) {
        a.artifactScalingMap.put(mob.getUUID(), seq);
        try {
            a.useAbility(level, mob, false, false, false, false);
            return true;
        } catch (RuntimeException ex) {
            com.mcslop.tensuralotm.TensuraLotm.LOGGER.warn("{} cannot be lent to a creature: {}", a.getId(), ex.toString());
            return false;
        }
    }

    /** The answer itself falls on the enemy too: not every pathway has a power that a creature can strike with. */
    private static void strike(ServerLevel level, Mob mob, LivingEntity foe) {
        if (!foe.isAlive()) return;
        SkillFx.judged(level, foe);
        foe.invulnerableTime = 0;
        foe.hurt(level.damageSources().indirectMagic(mob, mob), Math.clamp(foe.getMaxHealth() * 0.15f, 6f, 60f));
    }

    private static boolean go(ServerPlayer owner, Mob mob) {
        ServerLevel level = (ServerLevel) mob.level();
        owner.stopRiding();
        owner.teleportTo(level, mob.getX(), mob.getY(), mob.getZ(), owner.getYRot(), owner.getXRot());
        owner.resetFallDistance();
        light(mob);
        return true;
    }

    private static void light(Mob mob) {
        ServerLevel level = (ServerLevel) mob.level();
        SkillFx.follower(mob);
        level.playSound(null, mob.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, 1, 1.3f);
    }

    @Nullable
    private static Mob find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) return mob;
        return null;
    }

    // ---- time --------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (server.getTickCount() % SECOND != 0) return;
        expire(server, server.overworld().getGameTime());
        long time = server.overworld().getDayTime(), today = time / 24000;
        if (day < 0) day = today;                                    // the world has only just opened
        if (today == day || time % 24000 > 2000) return;
        day = today;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) dawn(p);
    }

    /** One follower who can be heard says the morning prayer. */
    public static boolean dawn(ServerPlayer owner) {
        List<Mob> able = new ArrayList<>();
        for (UUID id : Followers.of(owner).keySet()) {
            Mob mob = find(owner.server, id);
            if (mob != null && hears(owner, mob)) able.add(mob);
        }
        return !able.isEmpty() && pray(able.get(owner.getRandom().nextInt(able.size())), owner, Need.DAWN);
    }

    /** Prayers whose time has run out. Only a call for help that its namer could have answered costs faith. */
    public static void expire(MinecraftServer server, long now) {
        if (OPEN.isEmpty()) return;
        for (var entry : List.copyOf(OPEN.entrySet())) {
            Prayer prayer = entry.getValue();
            if (prayer.until > now) continue;
            OPEN.remove(entry.getKey());
            ServerPlayer owner = server.getPlayerList().getPlayer(prayer.to);
            Mob mob = find(server, entry.getKey());
            if (prayer.need != Need.DANGER || owner == null || mob == null) continue;
            if (Followers.doubt(server, entry.getKey(), 1)) {
                owner.sendSystemMessage(Component.translatable("tensuralotm.prayer.faith_lost", mob.getName()).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        OPEN.clear();
        FOLLOWER_REST.clear();
        OWNER_REST.clear();
        day = -1;
    }
}
