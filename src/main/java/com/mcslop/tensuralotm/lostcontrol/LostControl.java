package com.mcslop.tensuralotm.lostcontrol;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.events.custom.StartAdvanceSequencePathwayEvent;
import de.jakob.lotm.gamerule.ModGameRules;
import de.jakob.lotm.story.engine.StoryCombat;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Losing control. In LOTMCraft it only kills: no sanity left, a broken mind, too much corruption, a failed potion. Here
 * the body gets up again as a monster (LostControlEntity) that holds the characteristic the body would have dropped.
 *
 * The characteristic is moved, never copied: LOTM decides whether the dead lose one, and what it adds to their drops
 * goes into the monster instead.
 */
public final class LostControl {
    private LostControl() {}

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TensuraLotm.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<LostControlEntity>> LOST_CONTROL = ENTITIES.register("lost_control",
            () -> EntityType.Builder.<LostControlEntity>of(LostControlEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(5).updateInterval(2).fireImmune()
                    .build("tensuralotm:lost_control"));

    /** Two lost ones within this range are enough; a third body stays a body. */
    private static final double CROWD_RANGE = 48;
    private static final int CROWD = 3;
    /** The wandering Beyonders LOTM spawns drop characteristics down to this Sequence. */
    private static final int COMMON_SEQUENCE = 3;

    private record Fall(String pathway, int sequence, long time) {}

    /** Who is dying of it this very moment, as they were before LOTM takes a Sequence from them. */
    private static final Map<UUID, Fall> FALLING = new HashMap<>();
    /** The monster whose body is about to drop its items. */
    private static final Map<UUID, LostControlEntity> RISEN = new HashMap<>();
    /** First potions being digested: someone who is no Beyonder yet can lose control to one. */
    private static final Map<UUID, Fall> FIRST_POTION = new HashMap<>();

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(LOST_CONTROL.get(), BeyonderNPCEntity.createAttributes().build()));
        NeoForge.EVENT_BUS.register(LostControl.class);
    }

    // ---- when it happens --------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPotion(StartAdvanceSequencePathwayEvent e) {
        LivingEntity drinker = e.getEntity();
        if (!(drinker.level() instanceof ServerLevel level) || BeyonderData.isBeyonder(drinker)) return;
        FIRST_POTION.values().removeIf(f -> f.time < level.getGameTime());
        FIRST_POTION.put(drinker.getUUID(), new Fall(e.getPathway(), e.getSequence(), level.getGameTime() + e.getDuration() + 100));
    }

    /** True when this death is a loss of control and not something that merely hit them. */
    private static boolean lostControl(LivingEntity e, DamageSource source) {
        if (source.is(ModDamageTypes.LOOSING_CONTROL)) return true;
        return source.is(DamageTypes.GENERIC_KILL) && e.getData(ModAttachments.SANITY_COMPONENT).getSanity() <= 0f;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (!(e.level() instanceof ServerLevel level)) return;
        FALLING.remove(e.getUUID());
        if (!BridgeConfig.LOST_CONTROL_BOSS.get() || !lostControl(e, event.getSource()) || !canRise(level, e)) return;
        Fall first = FIRST_POTION.remove(e.getUUID());
        if (BeyonderData.isBeyonder(e)) {
            FALLING.put(e.getUUID(), new Fall(BeyonderData.getPathway(e), BeyonderData.getSequence(e, false, true), level.getGameTime()));
        } else if (first != null && first.time >= level.getGameTime()) {
            FALLING.put(e.getUUID(), new Fall(first.pathway, first.sequence, level.getGameTime()));
        }
    }

    private static boolean canRise(ServerLevel level, LivingEntity e) {
        if (e instanceof LostControlEntity || level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (e.getY() < level.getMinBuildHeight()) return false;                               // it would fall on forever
        if (e instanceof FakePlayer) return false;
        if (e instanceof Player p) return !p.isSpectator() && !ControllingUtils.isControlling(p);
        if (!(e instanceof Mob)) return false;
        var data = e.getPersistentData();
        if (data.contains("VoidSummoned") || data.contains("PuppetSummoned") || MarionetteUtils.isMarionette(e)
                || StoryCombat.isUnkillable(e) || e.getTags().contains(StoryCombat.BOSS_TAG)) return false;
        if (e instanceof BeyonderNPCEntity npc) {
            return !npc.isPuppetWarrior() && level.random.nextDouble() < BridgeConfig.LOST_CONTROL_NPC_CHANCE.get();
        }
        var existence = TensuraStorages.getExistenceFrom(e);                                  // a monster someone named
        return existence != null && existence.getName() != null;
    }

    /** Nothing saved them. The body rises; what it would drop follows in onDrops, a moment later in the same tick. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        Fall fall = FALLING.remove(e.getUUID());
        if (fall == null || !(e.level() instanceof ServerLevel level) || e.getHealth() > 0) return;
        LostControlEntity risen = rise(level, e, fall.pathway, fall.sequence);
        if (risen == null) return;
        RISEN.put(e.getUUID(), risen);
        if (e instanceof ServerPlayer sp && com.mcslop.tensuralotm.link.Cutscenes.lost(sp, risen, fall.pathway)) risen.riseSlowly();
    }

    /**
     * LOTMCraft lets only so many Beyonders of a Sequence exist and turns away any NPC beyond that (MobEvents). Whoever lost
     * control is still counted as one of them, so a true god's body could never get up: it is no Beyonder more than before.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.isCanceled() || !(event.getEntity() instanceof LostControlEntity lost) || event.getLevel().isClientSide()) return;
        if (BeyonderData.playerMap != null && !BeyonderData.playerMap.check(BeyonderData.getPathway(lost), BeyonderData.getSequence(lost))) event.setCanceled(false);
    }

    /** Sets the monster down where the body lies, or returns null if there is no room for another. */
    @Nullable
    public static LostControlEntity rise(ServerLevel level, LivingEntity victim, String pathway, int sequence) {
        if (sequence < 0 || sequence > 9 || !BeyonderData.pathwayInfos.containsKey(pathway)) return null;
        if (level.getEntitiesOfClass(LostControlEntity.class, victim.getBoundingBox().inflate(CROWD_RANGE)).size() >= CROWD) return null;
        String skin = victim instanceof BeyonderNPCEntity npc ? npc.getSkinName() : LostControlEntity.FACELESS;
        LostControlEntity risen = new LostControlEntity(level, pathway, sequence, skin);
        if (victim instanceof Player) risen.setTargetPlayerUUID(victim.getUUID());
        else if (victim instanceof BeyonderNPCEntity npc) npc.getTargetPlayerUUID().ifPresent(risen::setTargetPlayerUUID);
        String name = victim.getName().getString();
        risen.setVictim(name);
        risen.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0);
        risen.yBodyRot = risen.yHeadRot = victim.getYRot();
        if (!level.addFreshEntity(risen)) return null;

        tellNear(level, victim.position(), Component.translatable("tensuralotm.lost_control.rises", name)
                .withStyle(ChatFormatting.DARK_RED), null);
        return risen;
    }

    /** Everyone within 64 blocks, and the one it is about wherever they are. */
    static void tellNear(ServerLevel level, Vec3 at, Component text, @Nullable String also) {
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            boolean near = p.serverLevel() == level && p.distanceToSqr(at) < 64 * 64;
            if (near || p.getGameProfile().getName().equals(also)) p.sendSystemMessage(text);
        }
    }

    // ---- the characteristic -----------------------------------------------------------------------------------------
    /**
     * After LOTM has added the characteristic (NORMAL) and before it would fuse it into a sealed artifact (LOWEST):
     * it has not left the body yet, so there is nothing to seal.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        LostControlEntity risen = RISEN.remove(dead.getUUID());
        if (risen == null || !risen.isAlive()) return;
        hand(event, dead, risen);
        if (dead instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.translatable("tensuralotm.lost_control.you" + (risen.characteristic().isEmpty() ? "_empty" : ""),
                    sp.getBlockX(), sp.getBlockY(), sp.getBlockZ()).withStyle(ChatFormatting.RED));
        }
    }

    private static void hand(LivingDropsEvent event, LivingEntity dead, LostControlEntity risen) {
        String pathway = BeyonderData.getPathway(risen);
        int sequence = BeyonderData.getSequence(risen);
        Iterator<ItemEntity> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            ItemStack stack = drops.next().getItem();
            if (!(stack.getItem() instanceof BeyonderCharacteristicItem c) || c.getSequence() != sequence || !c.getPathway().equals(pathway)) continue;
            risen.setCharacteristic(stack.copyWithCount(1));
            stack.shrink(1);
            if (stack.isEmpty()) drops.remove();
            return;
        }
        // Nothing was taken from the body. Where death costs no Sequence the dead keep theirs, and the monster still
        // holds one as any wandering Beyonder does, but never one of the few that exist of a high Sequence.
        boolean keeps = !(dead instanceof ServerPlayer p) || !BeyonderData.isBeyonder(p)
                || !p.serverLevel().getGameRules().getBoolean(ModGameRules.REGRESS_SEQUENCE_ON_DEATH);
        if (keeps && sequence >= COMMON_SEQUENCE) risen.growCharacteristic();
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e) {
        FALLING.clear();
        RISEN.clear();
        FIRST_POTION.clear();
    }
}
