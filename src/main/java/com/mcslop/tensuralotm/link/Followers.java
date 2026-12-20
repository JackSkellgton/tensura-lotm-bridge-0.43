package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.potions.BeyonderPotion;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.entity.goals.AbilityUseGoal;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import dev.architectury.event.EventResult;
import io.github.manasmods.manascore.network.api.util.Changeable;
import io.github.manasmods.tensura.event.TensuraEntityEvents;
import io.github.manasmods.tensura.network.c2s.RequestNamingMenuPacket;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Those a Beyonder has named (Tensura's naming), seen from LOTM:
 *  - Anchors. In the novel a high-Sequence Beyonder keeps their humanity through the faith of others. Every living named
 *    follower holds part of each sanity loss back (SanityAnchorMixin): in full from Sequence 4, half below that rank.
 *    An anchor that dies tears a little sanity away.
 *  - Naming a Beyonder. Naming a monster with the strongest name (Endow) starts it on the namer's own pathway at
 *    Sequence 9, paid for with the namer's spirituality (and magicules, when the two are separate pools). It then grows
 *    while its namer does, staying two Sequences behind. The name takes only half of the time (namingPathwayChance).
 *  - Raising one by hand. Any follower drinks a potion its namer gives it, whatever the pathway: Sequence 9 to begin with,
 *    then the next one of that pathway. One raised like this never advances by itself.
 */
public final class Followers {
    private Followers() {}

    private static final String DATA = "tensuralotm_followers";
    /** On a named Beyonder mob: who named it, and the game time before which it does not advance again. */
    private static final String NAMED_BY = "tensuralotm_named_by", GROWS_AT = "tensuralotm_grows_at", RAISED = "tensuralotm_raised";

    // ---- who follows whom -------------------------------------------------------------------------------------------
    public static final class Store extends SavedData {
        final Map<UUID, Map<UUID, String>> followers = new HashMap<>();
        /** Calls for help left unanswered (Prayers), by follower. */
        final Map<UUID, Integer> doubts = new HashMap<>();

        static Store load(CompoundTag tag, HolderLookup.Provider lookup) {
            Store s = new Store();
            CompoundTag owners = tag.getCompound("owners");
            for (String owner : owners.getAllKeys()) {
                CompoundTag list = owners.getCompound(owner);
                Map<UUID, String> map = new LinkedHashMap<>();
                try {
                    for (String f : list.getAllKeys()) map.put(UUID.fromString(f), list.getString(f));
                    if (!map.isEmpty()) s.followers.put(UUID.fromString(owner), map);
                } catch (IllegalArgumentException ignored) {
                }
            }
            CompoundTag doubts = tag.getCompound("doubts");
            for (String f : doubts.getAllKeys()) {
                try {
                    s.doubts.put(UUID.fromString(f), doubts.getInt(f));
                } catch (IllegalArgumentException ignored) {
                }
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            CompoundTag owners = new CompoundTag();
            followers.forEach((owner, map) -> {
                CompoundTag list = new CompoundTag();
                map.forEach((f, name) -> list.putString(f.toString(), name));
                owners.put(owner.toString(), list);
            });
            tag.put("owners", owners);
            CompoundTag doubtful = new CompoundTag();
            doubts.forEach((f, n) -> doubtful.putInt(f.toString(), n));
            tag.put("doubts", doubtful);
            return tag;
        }
    }

    private static Store store(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load, null), DATA);
    }

    /** The names of a player's living named followers. */
    public static List<String> names(ServerPlayer owner) {
        return new ArrayList<>(store(owner.server).followers.getOrDefault(owner.getUUID(), Map.of()).values());
    }

    /** A player's living named followers: who they are, and the names they bear. */
    public static Map<UUID, String> of(ServerPlayer owner) {
        return new LinkedHashMap<>(store(owner.server).followers.getOrDefault(owner.getUUID(), Map.of()));
    }

    /** Who named this creature, or null. */
    @org.jetbrains.annotations.Nullable
    static UUID namer(LivingEntity e) {
        var existence = TensuraStorages.getExistenceFrom(e);
        return existence == null || existence.getName() == null ? null : existence.getPermanentOwner();
    }

    private static boolean doubts(Store store, UUID follower) {
        return store.doubts.getOrDefault(follower, 0) >= BridgeConfig.PRAYERS_IGNORED.get();
    }

    /** A call for help went unanswered ({@code more} 1), or a prayer was answered (0). True if this lost or won back their faith. */
    static boolean doubt(MinecraftServer server, UUID follower, int more) {
        Store store = store(server);
        boolean before = doubts(store, follower);
        if (more == 0) {
            if (store.doubts.remove(follower) == null) return false;
        } else {
            store.doubts.merge(follower, more, Integer::sum);
        }
        store.setDirty();
        return before != doubts(store, follower);
    }

    /** Record the follower under the one who holds its name now, and under no one else. */
    private static void note(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level) || !e.isAlive()) return;
        var existence = TensuraStorages.getExistenceFrom(e);
        if (existence == null) return;
        UUID owner = existence.getName() == null ? null : existence.getPermanentOwner();
        Store store = store(level.getServer());
        UUID id = e.getUUID();
        if (owner == null && existence.getName() != null) {
            // NightmareUtils writes the owners down in a form it cannot read again, so they are gone after every reload
            owner = store.followers.entrySet().stream().filter(x -> x.getValue().containsKey(id)).map(Map.Entry::getKey).findFirst().orElse(null);
            if (owner != null) {
                existence.setPermanentOwner(owner);
                existence.markDirty();
            }
        }
        UUID holder = owner;
        for (var entry : store.followers.entrySet()) {
            if (!entry.getKey().equals(holder) && entry.getValue().remove(id) != null) store.setDirty();
        }
        if (owner == null || owner.equals(id)) return;
        String old = store.followers.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(id, existence.getName());
        if (!existence.getName().equals(old)) store.setDirty();
    }

    // ---- anchors ----------------------------------------------------------------------------------------------------
    /** The share of every sanity loss this player's anchors hold back, 0 to the configured cap. */
    public static float anchorStrength(ServerPlayer owner) {
        if (!BridgeConfig.FOLLOWERS_ARE_ANCHORS.get() || !BeyonderData.isBeyonder(owner)) return 0;
        Store store = store(owner.server);
        int count = (int) store.followers.getOrDefault(owner.getUUID(), Map.of()).keySet().stream().filter(f -> !doubts(store, f)).count()
                + com.mcslop.tensuralotm.club.TarotClub.anchors(owner);
        if (count == 0) return 0;
        double share = Math.min(BridgeConfig.ANCHOR_CAP.get(), count * BridgeConfig.ANCHOR_STRENGTH.get());
        return (float) (BeyonderData.getSequence(owner) <= 4 ? share : share / 2);
    }

    /** A change of sanity (negative: a loss) after the anchors have held. */
    public static float anchored(float amount, LivingEntity entity) {
        return amount < 0 && entity instanceof ServerPlayer sp ? amount * (1f - anchorStrength(sp)) : amount;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead instanceof Player || !(dead.level() instanceof ServerLevel level)) return;      // a player comes back
        Store store = store(level.getServer());
        if (store.doubts.remove(dead.getUUID()) != null) store.setDirty();
        for (var entry : store.followers.entrySet()) {
            String name = entry.getValue().remove(dead.getUUID());
            if (name == null) continue;
            store.setDirty();
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (owner == null || !BridgeConfig.FOLLOWERS_ARE_ANCHORS.get() || !BeyonderData.isBeyonder(owner)) continue;
            owner.sendSystemMessage(Component.translatable("tensuralotm.anchor.lost", name).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            owner.getData(ModAttachments.SANITY_COMPONENT).decreaseSanityAndSync(BridgeConfig.ANCHOR_LOSS.get().floatValue(), owner);
        }
    }

    // ---- naming a Beyonder ------------------------------------------------------------------------------------------
    public static void register() {
        TensuraEntityEvents.NAMING_EVENT.register(Followers::onNaming);
        TensuraEntityEvents.HARVEST_FESTIVAL_REWARD_EVENT.register(sub -> {       // the festival's gift: one Sequence at once
            if (sub instanceof Mob mob && mob.level() instanceof ServerLevel level) later(level.getServer(), () -> grow(mob, true));
            return EventResult.pass();
        });
    }

    /** Once the event now being handled has run its course. */
    static void later(MinecraftServer server, Runnable task) {
        server.tell(new TickTask(server.getTickCount(), task));
    }

    private static EventResult onNaming(LivingEntity sub, Player namer, Changeable<Double> gain, Changeable<Double> cost,
                                        Changeable<RequestNamingMenuPacket.NamingType> type, Changeable<String> name) {
        if (!(sub.level() instanceof ServerLevel level) || !(namer instanceof ServerPlayer owner)) return EventResult.pass();
        boolean open = type.get() == RequestNamingMenuPacket.NamingType.HIGH && mayEndow(owner, sub);
        boolean endow = open && (sub instanceof Player || owner.getRandom().nextDouble() < BridgeConfig.NAMING_CHANCE.get());
        boolean missed = open && !endow;
        float price = endow ? BeyonderData.getMaxSpirituality(owner) * BridgeConfig.NAMING_SPIRITUALITY.get().floatValue() : 0;
        if (endow && !owner.getAbilities().instabuild) {
            double dearer = BridgeConfig.MERGE_POOLS.get() ? cost.get() : cost.get() * (1 + BridgeConfig.NAMING_MAGICULES.get());
            if (BeyonderData.getSpirituality(owner) < price
                    || dearer > cost.get() && TensuraStorages.getExistenceFrom(owner).getMagicule() < dearer) {
                owner.sendSystemMessage(Component.translatable("tensuralotm.naming.too_drained").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                endow = false;
            } else {
                cost.set(dearer);
            }
        }
        boolean start = endow;
        // Tensura may still refuse the name (too few magicules): act only once it holds
        later(level.getServer(), () -> {
            var existence = TensuraStorages.getExistenceFrom(sub);
            if (existence == null || existence.getName() == null || !owner.getUUID().equals(existence.getPermanentOwner())) return;
            note(sub);
            if (start) endow(owner, sub, price);
            if (missed) owner.sendSystemMessage(Component.translatable("tensuralotm.naming.only_a_name", existence.getName()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (anchorStrength(owner) > 0) {
                owner.sendSystemMessage(Component.translatable("tensuralotm.anchor.gained", existence.getName(),
                        Math.round(anchorStrength(owner) * 100)).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
            }
        });
        return EventResult.pass();
    }

    private static boolean mayEndow(ServerPlayer owner, LivingEntity sub) {
        if (!BridgeConfig.NAMING_STARTS_PATHWAY.get() || !BeyonderData.isBeyonder(owner)
                || BeyonderData.getSequence(owner) > BridgeConfig.NAMING_MIN_SEQUENCE.get()) return false;
        if (sub instanceof Player) {          // a player chooses their own pathway; one already on yours digests faster
            return BeyonderData.isBeyonder(sub) && BeyonderData.getPathway(sub).equals(BeyonderData.getPathway(owner));
        }
        return sub instanceof Mob && !BeyonderData.isBeyonder(sub);
    }

    private static void endow(ServerPlayer owner, LivingEntity sub, float price) {
        if (!BeyonderData.isBeyonder(owner) || !sub.isAlive()) return;
        if (!owner.getAbilities().instabuild) BeyonderData.reduceSpirituality(owner, Math.min(price, BeyonderData.getSpirituality(owner)));
        if (sub instanceof Player player) {
            BeyonderData.digest(player, 0.25f, false);
            owner.sendSystemMessage(Component.translatable("tensuralotm.naming.digested", sub.getName()).withStyle(ChatFormatting.LIGHT_PURPLE));
            player.sendSystemMessage(Component.translatable("tensuralotm.naming.digested.you", owner.getName()).withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        String pathway = BeyonderData.getPathway(owner);
        BeyonderData.setBeyonder(sub, pathway, 9, true, false, true, false, true, true);
        if (!BeyonderData.isBeyonder(sub)) {
            TensuraLotm.LOGGER.warn("{} could not be started on the {} pathway", sub, pathway);
            return;
        }
        sub.getPersistentData().putUUID(NAMED_BY, owner.getUUID());
        sub.getPersistentData().putLong(GROWS_AT, sub.level().getGameTime() + growthTicks());
        AllyUtil.addAllyOneWay(sub, owner);                          // its abilities spare its namer
        teachAi((Mob) sub);
        flourish(sub);
        owner.sendSystemMessage(Component.translatable("tensuralotm.naming.endowed", sub.getName(), pretty(pathway)).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ---- raising one by hand ------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onGivePotion(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getItemStack().getItem() instanceof BeyonderPotion potion) || !(e.getTarget() instanceof Mob mob) || !mob.hasCustomName()
                || mob instanceof BeyonderNPCEntity) return;
        e.setCanceled(true);                                         // on both sides, or the player would drink it themself
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide()));
        if (e.getEntity() instanceof ServerPlayer owner) raise(owner, mob, e.getItemStack(), potion);
    }

    /** Their namer gives them a potion. True if they drank it. */
    public static boolean raise(ServerPlayer owner, Mob mob, ItemStack stack, BeyonderPotion potion) {
        var existence = TensuraStorages.getExistenceFrom(mob);
        boolean mine = existence != null && existence.getName() != null && owner.getUUID().equals(existence.getPermanentOwner());
        boolean beyonder = BeyonderData.isBeyonder(mob);
        int now = beyonder ? BeyonderData.getSequence(mob) : 10, to = potion.getSequence();
        CompoundTag data = mob.getPersistentData();
        long wait = data.getLong(GROWS_AT) - mob.level().getGameTime();
        String no = !mine ? "not_yours" : beyonder && !BeyonderData.getPathway(mob).equals(potion.getPathway()) ? "other_pathway"
                : to != now - 1 ? "wrong_sequence" : to < BridgeConfig.NAMED_MAX_SEQUENCE.get() ? "limit"
                : BeyonderData.isBeyonder(owner) && to <= BeyonderData.getSequence(owner) ? "above" : beyonder && wait > 0 ? "undigested" : null;
        if (no != null) {
            owner.sendSystemMessage(Component.translatable("tensuralotm.raise." + no, mob.getName(), no.equals("undigested") ? (wait + 1199) / 1200 : now - 1)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return false;
        }
        BeyonderData.setBeyonder(mob, potion.getPathway(), to, true, false, true, false, true, true);
        if (!BeyonderData.isBeyonder(mob)) return false;
        if (!owner.getAbilities().instabuild) stack.shrink(1);
        if (!beyonder) data.putBoolean(RAISED, true);
        data.putUUID(NAMED_BY, owner.getUUID());
        data.putLong(GROWS_AT, mob.level().getGameTime() + growthTicks());
        AllyUtil.addAllyOneWay(mob, owner);
        teachAi(mob);
        flourish(mob);
        owner.sendSystemMessage(Component.translatable("tensuralotm.raise.drank", mob.getName(), to, BeyonderData.getSequenceName(potion.getPathway(), to)).withStyle(ChatFormatting.LIGHT_PURPLE));
        return true;
    }

    private static long growthTicks() {
        return (long) (BridgeConfig.NAMED_GROWTH_MINUTES.get() * 1200);
    }

    private static void teachAi(Mob mob) {
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof AbilityUseGoal)) {
            mob.goalSelector.addGoal(4, new AbilityUseGoal(mob));
        }
    }

    private static void flourish(LivingEntity e) {
        ServerLevel level = (ServerLevel) e.level();
        com.mcslop.tensuralotm.skill.SkillFx.follower(e);
        com.mcslop.tensuralotm.link.PowerLooks.blessed(e);
        level.playSound(null, e.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 0.8f, 1.4f);
    }

    private static String pretty(String id) {
        StringBuilder sb = new StringBuilder();
        for (String p : id.split("_")) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    /** One step along the pathway, if its namer is online and far enough ahead. {@code now}: without waiting its time. */
    static void grow(Mob mob, boolean now) {
        CompoundTag data = mob.getPersistentData();
        if (!mob.isAlive() || !data.hasUUID(NAMED_BY) || !BeyonderData.isBeyonder(mob) || !(mob.level() instanceof ServerLevel level)) return;
        long time = level.getGameTime();
        if (!now && (data.getBoolean(RAISED) || time < data.getLong(GROWS_AT))) return;
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(data.getUUID(NAMED_BY));
        if (owner == null || !BeyonderData.isBeyonder(owner)) return;
        int seq = BeyonderData.getSequence(mob);
        int best = Math.max(BeyonderData.getSequence(owner) + 2, BridgeConfig.NAMED_MAX_SEQUENCE.get());
        if (seq <= best) return;
        data.putLong(GROWS_AT, time + growthTicks());
        BeyonderData.setBeyonder(mob, BeyonderData.getPathway(mob), seq - 1, true, false, true, false, true, true);
        flourish(mob);
        owner.sendSystemMessage(Component.translatable("tensuralotm.naming.grew", mob.getName(), seq - 1).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** The owner has awakened: every loaded Beyonder they named takes a step with them. */
    static void growAll(ServerPlayer owner) {
        for (UUID id : new ArrayList<>(store(owner.server).followers.getOrDefault(owner.getUUID(), Map.of()).keySet())) {
            for (ServerLevel level : owner.server.getAllLevels()) {
                if (level.getEntity(id) instanceof Mob mob) grow(mob, true);
            }
        }
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post e) {
        if (e.getEntity() instanceof Mob mob && (mob.tickCount + mob.getId()) % 200 == 0 && !mob.level().isClientSide()
                && mob.hasCustomName()) grow(mob, false);
    }

    /** What holds when it is unloaded is what holds when it comes back: released ones are struck off here (see note). */
    @SubscribeEvent
    public static void onUnload(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof LivingEntity living) || living instanceof Player
                || !living.hasCustomName() || living.getRemovalReason() == null || living.getRemovalReason().shouldDestroy()) return;
        var existence = TensuraStorages.getExistenceFrom(living);
        if (existence == null) return;
        Store store = store(level.getServer());
        UUID owner = existence.getName() == null ? null : existence.getPermanentOwner();
        for (var entry : store.followers.entrySet()) {
            if (!entry.getKey().equals(owner) && entry.getValue().remove(living.getUUID()) != null) store.setDirty();
        }
        if (owner == null || owner.equals(living.getUUID())) return;
        store.followers.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(living.getUUID(), existence.getName());
        store.setDirty();
    }

    /** Naming also gives a custom name, so nothing else needs a look. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof LivingEntity living) || !living.hasCustomName()) return;
        if (living instanceof Mob mob && mob.getPersistentData().hasUUID(NAMED_BY)) teachAi(mob);
        later(level.getServer(), () -> note(living));
    }
}
