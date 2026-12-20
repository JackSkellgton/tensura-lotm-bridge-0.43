package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.race.GrayFogRace;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.entity.custom.uniqueness.UniquenessEntity;
import de.jakob.lotm.network.PacketHandler;
import de.jakob.lotm.network.packets.toClient.AscensionVisualPacket;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.scheduling.ServerScheduler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Becoming the Lord of Mysteries, by the wiki's formula: the Sefirah Castle, the Uniquenesses of the Fool, the Error and
 * the Door, and a Sequence 1 Beyonder characteristic of each of the three pathways (Attendant of Mysteries, Worm of
 * Time, Key of Stars).
 *
 * LOTMCraft lets a body hold one Uniqueness, and only a Sequence 1 of that pathway may touch it. The castle changes that
 * for the three pathways it stands for: once its owner, a Fool / Error / Door Sequence 1 (or 0), holds one of their
 * Uniquenesses, the other two no longer harm them - touching one accommodates it (UniquenessEntityMixin). The extra
 * Uniquenesses are kept here (they count as held, so LOTM never spawns a second copy), and the holder wields each one's
 * authority (UniquenessSkill).
 *
 * A Sequence 0 who reached it through LOTM's apotheosis carries their own pathway's Uniqueness within them (LOTM clears its
 * record then), so a true god of the Fool, the Error or the Door still counts as holding it. Uniqueness items (the forms
 * LOTM registers for rendering, e.g. from the creative menu) carried by the castle's owner are taken in as well.
 *
 * With all parts there - the castle, Sequence 0, all three Uniquenesses, and a Sequence 1 characteristic of each of the other
 * two pathways in the inventory - the Door of Light waits for them, and behind it a dream (BehindTheDoor). Whoever wakes from
 * it is the Lord of Mysteries (with lordThroughTheDoor off: at Sequence 1, the moment all is there): the two characteristics are consumed, the holder becomes Sequence 0 of their pathway,
 * and the Uniquenesses merge into the new god (LOTM spawns no Uniqueness for a pathway that has a Sequence 0). A Lord
 * keeps all three; an accommodating Angel who dies lets the extra ones fall where they died.
 */
public final class LordOfMysteries {
    public static final List<String> PATHWAYS = List.of("fool", "error", "door");
    public static final String ASCENDED_TAG = "tensuralotm_lord_of_mysteries";
    private static final String DATA = "tensuralotm_lord_of_mysteries";

    // ---- what is held ---------------------------------------------------------------------------------------------

    /** Extra Uniquenesses accommodated through the castle, per player. Saved with the world. */
    public static final class Store extends SavedData {
        final Map<UUID, Set<String>> held = new HashMap<>();

        static Store load(CompoundTag tag, HolderLookup.Provider lookup) {
            Store s = new Store();
            CompoundTag players = tag.getCompound("players");
            for (String key : players.getAllKeys()) {
                Set<String> set = new LinkedHashSet<>();
                ListTag list = players.getList(key, Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) set.add(list.getString(i));
                try {
                    if (!set.isEmpty()) s.held.put(UUID.fromString(key), set);
                } catch (IllegalArgumentException ignored) {
                }
            }
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            CompoundTag players = new CompoundTag();
            held.forEach((uuid, set) -> {
                ListTag list = new ListTag();
                for (String p : set) list.add(StringTag.valueOf(p));
                players.put(uuid.toString(), list);
            });
            tag.put("players", players);
            return tag;
        }
    }

    public static Store store(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Store::new, Store::load, null), DATA);
    }

    /** The extra Uniquenesses this player has accommodated (not the one LOTM itself records). */
    public static Set<String> accommodated(Player p) {
        if (!(p instanceof ServerPlayer sp)) return Set.of();
        return store(sp.server).held.getOrDefault(sp.getUUID(), Set.of());
    }

    /** Has anyone accommodated this pathway's Uniqueness? (Then it is held and must not spawn again.) */
    public static boolean anyoneAccommodated(MinecraftServer server, String pathway) {
        for (Set<String> set : store(server).held.values()) if (set.contains(pathway)) return true;
        return false;
    }

    /** The Uniqueness LOTM records for the player, or "". */
    public static String recorded(Player p) {
        if (!p.hasData(ModAttachments.UNIQUENESS_COMPONENT)) return "";
        var c = p.getData(ModAttachments.UNIQUENESS_COMPONENT);
        return c.hasUniqueness() && c.getUniquenessPathway() != null ? c.getUniquenessPathway().toLowerCase() : "";
    }

    /**
     * Does the player hold this pathway's Uniqueness: recorded by LOTM, accommodated through the castle, or merged into
     * them as that pathway's Sequence 0 (LOTM's apotheosis consumes the record)?
     */
    public static boolean holds(Player p, String pathway) {
        return pathway.equalsIgnoreCase(recorded(p)) || accommodated(p).contains(pathway.toLowerCase()) || trueGodOf(p, pathway);
    }

    /** A Sequence 0 of the pathway: its Uniqueness lives in them. */
    public static boolean trueGodOf(LivingEntity e, String pathway) {
        return BeyonderData.isBeyonder(e) && BeyonderData.getSequence(e) == 0 && pathway.equalsIgnoreCase(BeyonderData.getPathway(e));
    }

    public static boolean ownsCastle(ServerPlayer p) {
        return "sefirah_castle".equals(SefirahHandler.getClaimedSefirot(p));
    }

    /** Sequence on one of the castle's pathways; 10 for anyone else. */
    public static int castleSequence(LivingEntity e) {
        if (!BeyonderData.isBeyonder(e) || !PATHWAYS.contains(BeyonderData.getPathway(e).toLowerCase())) return 10;
        return BeyonderData.getSequence(e);
    }

    /** Ascended (through the formula) and still a Sequence 0 of the castle's pathways. */
    public static boolean isLord(Player p) {
        return p.getPersistentData().getBoolean(ASCENDED_TAG) && castleSequence(p) == 0;
    }

    // ---- accommodating -------------------------------------------------------------------------------------------

    /** Could this player take in the touched Uniqueness instead of being struck by it? */
    public static boolean canAccommodate(ServerPlayer p, String pathway) {
        pathway = pathway.toLowerCase();
        if (!PATHWAYS.contains(pathway) || castleSequence(p) > 1 || !ownsCastle(p)) return false;
        if (holds(p, pathway)) return false;
        boolean holdsOne = isLord(p);
        for (String other : PATHWAYS) if (holds(p, other)) holdsOne = true;
        return holdsOne;
    }

    public static void accommodate(ServerPlayer p, String pathway) {
        pathway = pathway.toLowerCase();
        Store s = store(p.server);
        s.held.computeIfAbsent(p.getUUID(), k -> new LinkedHashSet<>()).add(pathway);
        s.setDirty();
        UniquenessEntity.ACTIVE_ENTITIES.remove(pathway);
        ServerLevel level = p.serverLevel();
        PowerLooks.mist(p);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5f, 0.5f);
        int color = BeyonderData.pathwayInfos.containsKey(pathway) ? BeyonderData.pathwayInfos.get(pathway).color() : 0xbbbabb;
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            other.displayClientMessage(Component.literal("Somebody").append(Component.translatable("lotm.uniqueness.picked_up")).withColor(color), false);
        }
        p.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.accommodated",
                Component.translatable("tensuralotm.lord_of_mysteries.pathway." + pathway)).withColor(0xa9b8ff), false);
        PlayerLink.syncNow(p);
        UniquenessLooks.update(p);
    }

    /** Takes away every accommodated Uniqueness (they are handed to the caller to place back in the world). */
    public static Set<String> release(ServerPlayer p) {
        Store s = store(p.server);
        Set<String> gone = s.held.remove(p.getUUID());
        if (gone == null) return Set.of();
        s.setDirty();
        return gone;
    }

    // ---- the formula ---------------------------------------------------------------------------------------------

    /** One part of the formula, done or not. */
    public record Part(String key, boolean done) {}

    public static List<Part> formula(ServerPlayer p) {
        List<Part> parts = new ArrayList<>();
        int seq = castleSequence(p);
        String own = seq <= 9 ? BeyonderData.getPathway(p).toLowerCase() : "";
        parts.add(new Part("castle", ownsCastle(p)));
        boolean door = BridgeConfig.LORD_THROUGH_DOOR.get();
        parts.add(new Part(door ? "god" : "sequence", seq <= (door ? 0 : 1)));
        for (String pathway : PATHWAYS) parts.add(new Part("uniqueness." + pathway, holds(p, pathway) || isLord(p)));
        for (String pathway : PATHWAYS) {
            if (pathway.equals(own) && seq <= 1) {
                parts.add(new Part("characteristic." + pathway, true)); // their own Sequence 1 characteristic
            } else {                                                   // the other two must be in hand, even at Sequence 0
                parts.add(new Part("characteristic." + pathway, isLord(p) || findCharacteristic(p, pathway) != null));
            }
        }
        return parts;
    }

    public static float progress(ServerPlayer p) {
        List<Part> parts = formula(p);
        long done = parts.stream().filter(Part::done).count();
        return (float) done / parts.size();
    }

    public static boolean complete(ServerPlayer p) {
        return formula(p).stream().allMatch(Part::done);
    }

    /** A Sequence 1 characteristic of the pathway in the inventory, or null. */
    public static ItemStack findCharacteristic(Player p, String pathway) {
        List<ItemStack> all = new ArrayList<>(p.getInventory().items);
        all.addAll(p.getInventory().offhand);
        for (ItemStack stack : all) {
            if (stack.getItem() instanceof BeyonderCharacteristicItem c && c.getSequence() == 1 && pathway.equalsIgnoreCase(c.getPathway())) {
                return stack;
            }
        }
        return null;
    }

    /** "Castle · Sequence 1 · ..." in green (done) and red (missing), for the evolution screen and the status command. */
    public static Component describe(ServerPlayer p) {
        var out = Component.empty();
        boolean first = true;
        for (Part part : formula(p)) {
            if (!first) out.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
            first = false;
            out.append(Component.translatable("tensuralotm.lord_of_mysteries.part." + part.key())
                    .withStyle(part.done() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        return out;
    }

    // ---- ascension ----------------------------------------------------------------------------------------------

    /**
     * The Lord of Mysteries returns: the two other Sequence 1 characteristics are consumed, the holder becomes Sequence 0
     * of their pathway and the three Uniquenesses merge into them. Returns false (nothing changes) if the formula is
     * not complete.
     */
    public static boolean ascend(ServerPlayer p) {
        if (isLord(p)) return true;
        if (!complete(p)) return false;
        String pathway = BeyonderData.getPathway(p).toLowerCase();
        int seq = BeyonderData.getSequence(p);
        for (String other : PATHWAYS) {
            if (other.equals(pathway)) continue;
            ItemStack c = findCharacteristic(p, other);
            if (c != null) c.shrink(1);
        }
        become(p, pathway, seq);
        return true;
    }

    /**
     * Operator shortcut (/tensuralotm lordofmysteries grant): makes the player a Sequence 1 Attendant of Mysteries who
     * owns the Sefirah Castle and holds the Fool's Uniqueness, then completes the return at once.
     */
    public static void grant(ServerPlayer p) {
        if (isLord(p)) return;
        String pathway = BeyonderData.isBeyonder(p) && PATHWAYS.contains(BeyonderData.getPathway(p).toLowerCase())
                ? BeyonderData.getPathway(p).toLowerCase() : "fool";
        com.mcslop.tensuralotm.BridgeCommands.giveTo(p, pathway, true);
        if (!ownsCastle(p)) {
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.clearAll("sefirah_castle", p.server);
            de.jakob.lotm.beyonders.sefirah.SefirahHandler.claimSefirot(p, "sefirah_castle");
        }
        become(p, pathway, BeyonderData.getSequence(p));
    }

    private static void become(ServerPlayer p, String pathway, int seq) {
        // every Uniqueness, LOTM's recorded one included, now lives in the god (LOTM clears its record at Sequence 0)
        for (String w : PATHWAYS) UniquenessEntity.ACTIVE_ENTITIES.remove(w);
        Store s = store(p.server);
        s.held.computeIfAbsent(p.getUUID(), k -> new LinkedHashSet<>()).addAll(PATHWAYS);
        s.setDirty();
        if (seq > 0) BeyonderData.setBeyonder(p, pathway, 0, true, false, true, false, true, true);
        p.getPersistentData().putBoolean(ASCENDED_TAG, true);

        ServerLevel level = p.serverLevel();
        PacketHandler.sendToAllPlayersInSameLevel(new AscensionVisualPacket(p.getId(), pathway, 0, 20, AscensionVisualPacket.SUCCESS), level);
        level.playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 3f, 0.5f);
        PowerLooks.mist(level, p.position().add(0, 2, 0), 9);
        // when the Lord of Mysteries rose, time in the whole universe stood still and the Fog of History spread
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            other.sendSystemMessage(Component.translatable("tensuralotm.lord_of_mysteries.returned").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (other == p) continue;
            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 9, false, false, true));
            other.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 9, false, false, true));
            other.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
        }
        PlayerLink.syncNow(p);
        UniquenessLooks.update(p);
    }

    // ---- watching for the return ----------------------------------------------------------------------------------

    private static final String PROGRESS_TAG = "tensuralotm_lom_progress";

    /**
     * Once a second for the castle's pathways at Sequence 1 or 0: take in Uniqueness items they carry, tell them when a
     * part of the formula is newly done, and that the Door waits for them once all of it is.
     */
    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 7) check(p);
    }

    /** One look at the player's road to the Lord of Mysteries (see onTick). */
    public static void check(ServerPlayer p) {
        if (isLord(p) || castleSequence(p) > 1) return;
        absorbItems(p);
        List<Part> parts = formula(p);
        int done = (int) parts.stream().filter(Part::done).count();
        int before = p.getPersistentData().getInt(PROGRESS_TAG);
        if (done != before) {
            p.getPersistentData().putInt(PROGRESS_TAG, done);
            if (done > before && done < parts.size() && holdsAny(p)) {
                p.displayClientMessage(Component.translatable("tensuralotm.lord_of_mysteries.progress", done, parts.size())
                        .withColor(0xa9b8ff).append(describe(p)), false);
            }
            if (done == parts.size() && BridgeConfig.LORD_THROUGH_DOOR.get()) {
                p.displayClientMessage(Component.translatable("tensuralotm.door_dream.waits").withColor(0xcfe0ff), false);
            }
        }
        if (done == parts.size() && !BridgeConfig.LORD_THROUGH_DOOR.get()) ascend(p);
    }

    private static boolean holdsAny(ServerPlayer p) {
        for (String w : PATHWAYS) if (holds(p, w)) return true;
        return false;
    }

    /** Uniqueness items of the castle's pathways in the owner's inventory are taken in (and the item is used up). */
    public static void absorbItems(ServerPlayer p) {
        if (!ownsCastle(p)) return;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!(stack.getItem() instanceof de.jakob.lotm.item.custom.UniquenessItem u)) continue;
            String pathway = u.getPathway().toLowerCase();
            if (!PATHWAYS.contains(pathway) || holds(p, pathway)) continue;
            String own = BeyonderData.getPathway(p).toLowerCase();
            if (pathway.equals(own) && recorded(p).isEmpty()) {
                stack.shrink(1);                                   // their own pathway's: LOTM's record, as if touched
                com.mcslop.tensuralotm.BridgeCommands.giveTo(p, pathway, false);
            } else if (canAccommodate(p, pathway)) {
                stack.shrink(1);
                removeFromWorld(p.server, pathway);
                accommodate(p, pathway);
            }
        }
    }

    /** The pathway's Uniqueness, wherever it lies in the world, is gone (it now lives in a player). */
    public static void removeFromWorld(MinecraftServer server, String pathway) {
        for (ServerLevel level : server.getAllLevels()) {
            for (UniquenessEntity e : level.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(UniquenessEntity.class),
                    e -> pathway.equalsIgnoreCase(e.getPathway()))) {
                e.discard();
            }
        }
        UniquenessEntity.ACTIVE_ENTITIES.remove(pathway);
    }

    // ---- death ---------------------------------------------------------------------------------------------------

    /** An accommodating Angel who dies loses the extra Uniquenesses: they fall where they died. A Lord keeps them. */
    private static final Map<UUID, Boolean> DYING_LORD = new java.util.concurrent.ConcurrentHashMap<>();

    /** Asked before LOTMCraft takes a Sequence from the dead. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDying(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) DYING_LORD.put(p.getUUID(), isLord(p));
    }

    /** Last of all, so that whoever is saved from death (a cocoon, Seer, LOTMCraft's own ways) keeps what they hold. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || Boolean.TRUE.equals(DYING_LORD.remove(p.getUUID()))) return;
        p.getPersistentData().remove(ASCENDED_TAG); // no longer a Sequence 0, if they ever were
        Set<String> fall = release(p);
        if (fall.isEmpty()) return;
        ServerLevel level = p.serverLevel();
        Vec3 at = p.position().add(0, 1, 0);
        int delay = 60;
        for (String pathway : fall) {
            Vec3 where = at.add((delay - 60) / 20.0, 0, 0);
            ServerScheduler.scheduleDelayed(delay, () -> UniquenessEntity.trySpawn(level, where, pathway), level);
            delay += 20;
        }
    }

    /** For game tests and the admin command: forget everything about this player. */
    public static void reset(ServerPlayer p) {
        release(p);
        p.getPersistentData().remove(ASCENDED_TAG);
    }

    /** Is the given race the Lord of Mysteries tier of the Gray Fog line? */
    public static boolean isLordRace(Object race) {
        return race instanceof GrayFogRace g && g.tier() == GrayFogRace.Tier.LORD_OF_MYSTERIES;
    }

    private LordOfMysteries() {}
}
