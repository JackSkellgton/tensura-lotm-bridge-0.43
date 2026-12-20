package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.beyonders.abilities.abyss.evil.EvilKillTracker;
import de.jakob.lotm.beyonders.abilities.abyss.evil.EvilStacks;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.entity.multipart.LivingMultipartBody;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * What LOTMCraft's abilities see when they look at a creature of Tensura. To them everything without a pathway was a
 * peasant of "Sequence 10": Hinata was as easy to charm, seal or enlist as a cow. Here a creature answers with the
 * Sequence its strength amounts to, with its kind (person, boss, spirit, animal), and as one being even when its body
 * is made of many parts.
 */
@EventBusSubscriber(modid = "tensuralotm")
public final class CreatureRanks {
    public static final TagKey<EntityType<?>> PEOPLE = tag("people");
    public static final TagKey<EntityType<?>> INNOCENT = tag("innocent");
    public static final TagKey<EntityType<?>> CAPTURABLE = tag("capturable_spirits");
    public static final TagKey<EntityType<?>> NOT_ANIMALS = tag("not_animals");

    private static TagKey<EntityType<?>> tag(String id) {
        return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("tensuralotm", id));
    }

    private static String home(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
    }

    private static boolean foreign(LivingEntity e) {
        if (e instanceof Player) return false;
        String home = home(e);
        return !home.equals("minecraft") && !home.equals(LOTMCraft.MOD_ID) && !home.equals("tensuralotm");
    }

    /** The Sequence a creature without a pathway amounts to, 9..0; 10 for the weak, for players and for LOTMCraft's and Minecraft's own. */
    public static int sequence(LivingEntity e) {
        if (e == null || e.level() == null || e.level().isClientSide || !BridgeConfig.CREATURE_RANKS.get()) return LOTMCraft.NON_BEYONDER_SEQ;
        LivingEntity whole = whole(e);
        if (!foreign(whole) || BeyonderData.isBeyonder(whole)) return LOTMCraft.NON_BEYONDER_SEQ;
        double rank = PowerLadder.rank(whole);
        return rank < 0 ? LOTMCraft.NON_BEYONDER_SEQ : Math.max(0, 9 - (int) Math.floor(Math.min(rank, 9)));
    }

    public static boolean ranked(LivingEntity e) {
        return sequence(e) < LOTMCraft.NON_BEYONDER_SEQ;
    }

    /** Too strong to be made the servant of someone of a lower standing. */
    public static boolean above(LivingEntity e, LivingEntity master) {
        return e != null && master != null && BeyonderData.isBeyonder(master) && sequence(e) < BeyonderData.getSequence(master);
    }

    /** Whether a creature of Tensura is of this kind. */
    public static boolean is(Entity e, TagKey<EntityType<?>> tag) {
        return e != null && e.getType().is(tag) && home(e).equals("tensura") && BridgeConfig.CREATURE_KINDS.get();
    }

    /** A murdered dwarf weighs on the soul as a murdered villager does. Beyonders among them LOTMCraft counts itself. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || !is(dead, INNOCENT) || BeyonderData.isBeyonder(dead) || EvilStacks.isEvil(killer)) return;
        EvilStacks.add(killer, EvilKillTracker.VILLAGER_KILL);
    }

    // ---- creatures of many parts: the evil centipede and the tempest serpent

    /** The creature a body part belongs to, or the creature itself. */
    public static LivingEntity whole(LivingEntity e) {
        return e instanceof LivingMultipartBody part && part.getHead() instanceof LivingEntity head ? head : e;
    }

    private record Blow(long tick, UUID by, int with, ResourceKey<DamageType> kind, int part, boolean both) {}

    private static final Map<LivingEntity, Blow> BLOWS = new WeakHashMap<>();
    private static int passing;
    private static LivingEntity otherHalf;

    /** A part hands what it is dealt on to the rest of its body; that is still the same blow. */
    public static void passing(boolean on) {
        passing += on ? 1 : -1;
    }

    /** @return whether this blow of LOTMCraft's already landed on another part of the same body in this tick */
    public static boolean alreadyStruck(LivingEntity part, DamageSource source) {
        if (part.level().isClientSide || passing > 0 || !BridgeConfig.CREATURE_KINDS.get()) return false;
        ResourceKey<DamageType> kind = source.typeHolder().unwrapKey().orElse(null);
        if (kind == null || !kind.location().getNamespace().equals(LOTMCraft.MOD_ID)) return false;
        LivingEntity whole = whole(part);
        long now = part.level().getGameTime();
        UUID by = source.getEntity() == null ? null : source.getEntity().getUUID();
        int with = source.getDirectEntity() == null ? -1 : source.getDirectEntity().getId();
        Blow last = BLOWS.get(whole);
        if (last != null && last.tick == now && last.part != part.getId() && last.with == with && last.kind == kind && Objects.equals(last.by, by)) {
            if (part != whole || last.part == whole.getId() || last.both) return true;
            // a coil feels half of a blow; when the head is caught in it as well, the head feels the other half
            BLOWS.put(whole, new Blow(now, by, with, kind, last.part, true));
            whole.invulnerableTime = 0;
            otherHalf = whole;
            return false;
        }
        BLOWS.put(whole, new Blow(now, by, with, kind, part.getId(), false));
        return false;
    }

    /** @return the share of this blow that is still owed to a head whose coil was struck first */
    public static float owed(LivingEntity head) {
        if (otherHalf != head) return 1;
        otherHalf = null;
        return 0.5f;
    }

    private CreatureRanks() {}
}
