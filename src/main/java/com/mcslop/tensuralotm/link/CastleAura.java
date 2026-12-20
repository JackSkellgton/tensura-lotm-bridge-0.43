package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.SefirahSkill;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.jakob.lotm.beyonders.artifacts.ArtifactInfluenceHandler;
import de.jakob.lotm.beyonders.artifacts.NegativeEffect;
import de.jakob.lotm.beyonders.artifacts.SealedArtifactData;
import de.jakob.lotm.beyonders.corruption.characteristic.CorruptedCharacteristics;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.dimension.ModDimensions;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

/**
 * Things kept in the Sefirah Castle take on its aura, as Klein's iron cigar case and his five gold coins did in the novel.
 * <p>
 * Everything in the castle gathers it: what its visitors carry, what lies in its chests and what its owner keeps in the Gray
 * Fog Vault. Time is counted from the moment a thing came in (so a chest nobody stands near gathers it too) and pauses when
 * it leaves. A third of the way the aura has touched it, at the end it is steeped:
 *  - it is firmer and tougher: it loses far less durability, and fire no longer consumes it;
 *  - whoever carries it divines better, is harder to divine, and better withstands attacks on their mind (the coins);
 *  - it carries its owner's aura: the castle's owner finds whoever holds it through Crimson Stars, in any world (Klein
 *    tracked Kalvetua by the swallowed cigar case), and Arrodes recognises it.
 * The castle also disinfects (chapter 1054): a characteristic or artifact loses its corruption there, and a sealed artifact
 * is rid of one of its negative effects, once.
 */
public final class CastleAura {
    private CastleAura() {}

    private static final int GRAY = 0x9aa3b5;
    private static final long MINUTE = 1200;
    /** Coins and the like: things that stack but still gather the aura. Unstackable things and characteristics always do. */
    public static final TagKey<Item> TAKES_AURA = TagKey.create(Registries.ITEM, TensuraLotm.id("takes_castle_aura"));
    public static final TagKey<Item> NO_AURA = TagKey.create(Registries.ITEM, TensuraLotm.id("no_castle_aura"));

    /**
     * @param minutes gathered before the present stay
     * @param since   the game minute the present stay began, -1 outside the castle
     * @param owner   name of the castle's owner, whose aura it is ("" if nobody was there to be known)
     */
    public record Aura(int minutes, long since, String owner) {
        public static final Codec<Aura> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("minutes").forGetter(Aura::minutes),
                Codec.LONG.optionalFieldOf("since", -1L).forGetter(Aura::since),
                Codec.STRING.optionalFieldOf("owner", "").forGetter(Aura::owner)).apply(i, Aura::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Aura> STREAM = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Aura::minutes, ByteBufCodecs.VAR_LONG, Aura::since, ByteBufCodecs.STRING_UTF8, Aura::owner, Aura::new);

        public int gathered(long gameTime) {
            long stay = since < 0 ? 0 : Math.max(0, gameTime / MINUTE - since);
            return (int) Math.min(full(), minutes + stay);
        }
    }

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, TensuraLotm.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Aura>> AURA = COMPONENTS.register("castle_aura",
            () -> DataComponentType.<Aura>builder().persistent(Aura.CODEC).networkSynchronized(Aura.STREAM).build());

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        NeoForge.EVENT_BUS.register(CastleAura.class);
    }

    // ---- how much -----------------------------------------------------------------------------------------------------
    public static int full() {
        return Math.max(1, BridgeConfig.CASTLE_AURA_MINUTES.get());
    }

    /** 0 nothing yet, 1 touched by the aura, 2 steeped in it. Only settled time counts, so it needs no clock. */
    public static int stage(ItemStack stack) {
        Aura aura = stack.isEmpty() ? null : stack.get(AURA);
        return aura == null ? 0 : stage(aura.minutes());
    }

    private static int stage(int minutes) {
        return minutes >= full() ? 2 : minutes * 3 >= full() ? 1 : 0;
    }

    public static boolean takes(ItemStack stack) {
        if (stack.isEmpty() || stack.is(NO_AURA)) return false;
        return stack.getMaxStackSize() == 1 || stack.getItem() instanceof BeyonderCharacteristicItem || stack.is(TAKES_AURA);
    }

    public static boolean isCastle(Level level) {
        return level.dimension().equals(ModDimensions.SEFIRAH_CASTLE_DIMENSION_KEY);
    }

    // ---- gathering ----------------------------------------------------------------------------------------------------
    /** This thing is in the castle right now. Returns true when it has just been steeped. */
    public static boolean inside(ItemStack stack, String owner, long gameTime) {
        if (!takes(stack) || !BridgeConfig.CASTLE_AURA.get()) return false;
        Aura aura = stack.get(AURA);
        long now = gameTime / MINUTE;
        if (aura == null) {
            stack.set(AURA, new Aura(0, now, owner));
            return false;
        }
        if (aura.minutes() >= full()) return false;
        int gathered = aura.gathered(gameTime);
        String whose = aura.owner().isEmpty() ? owner : aura.owner();
        if (gathered >= full()) {
            stack.set(AURA, new Aura(gathered, -1, whose));
            steep(stack);
            return true;
        }
        // settled only when a stage is reached, so a held item does not change every minute
        if (aura.since() < 0 || stage(gathered) != stage(aura.minutes()) || !whose.equals(aura.owner())) {
            stack.set(AURA, new Aura(gathered, now, whose));
        }
        return false;
    }

    /** This thing is out of the castle: the time of its stay is settled. */
    public static void outside(ItemStack stack, long gameTime) {
        Aura aura = stack.isEmpty() ? null : stack.get(AURA);
        if (aura == null || aura.since() < 0) return;
        int gathered = aura.gathered(gameTime);
        if (gathered <= 0) {
            stack.remove(AURA);
            return;
        }
        stack.set(AURA, new Aura(gathered, -1, aura.owner()));
        if (gathered >= full() && aura.minutes() < full()) steep(stack);
    }

    /** For the command and tests: as if it had lain there this much longer. */
    public static void add(ItemStack stack, int minutes, String owner) {
        Aura aura = stack.getOrDefault(AURA, new Aura(0, -1, owner));
        boolean was = aura.minutes() >= full();
        Aura next = new Aura(Math.min(full(), aura.minutes() + minutes), aura.since(), aura.owner().isEmpty() ? owner : aura.owner());
        stack.set(AURA, next.minutes() >= full() ? new Aura(next.minutes(), -1, next.owner()) : next);
        if (!was && next.minutes() >= full()) steep(stack);
    }

    /** What the fog does once, at the end. */
    private static void steep(ItemStack stack) {
        stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
        if (!BridgeConfig.CASTLE_CLEANSES.get()) return;
        if (CorruptedCharacteristics.isCorrupted(stack)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove("lotm_corruption"));
            CorruptedCharacteristics.stamp(stack);          // LOTM's own "clean" mark, so it still stacks with others
        }
        if (ArtifactInfluenceHandler.isArtifact(stack)) {
            SealedArtifactData data = stack.get(ModDataComponents.SEALED_ARTIFACT_DATA);
            if (data.negativeEffect().size() > 1) {         // a sealed artifact is never without its price
                List<NegativeEffect> left = new ArrayList<>(data.negativeEffect());
                left.remove(left.size() - 1);
                stack.set(ModDataComponents.SEALED_ARTIFACT_DATA,
                        new SealedArtifactData(data.pathway(), data.sequence(), data.abilities(), left, data.abilityType()));
            }
        }
    }

    private static String ownerName(Level castle) {
        if (castle.getServer() == null) return "";
        for (ServerPlayer p : castle.getServer().getPlayerList().getPlayers()) {
            if (SefirahSkill.ownsCastle(p)) return p.getGameProfile().getName();
        }
        return "";
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        Inventory inv = p.getInventory();
        long time = p.level().getGameTime();
        boolean inside = isCastle(p.level());
        String owner = inside ? ownerName(p.level()) : "";
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (!inside) outside(stack, time);
            else if (inside(stack, owner, time)) announce(p, stack);
        }
    }

    /** Opening a chest in the castle settles what has lain in it; closing it starts the clock of what was put in. */
    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open e) {
        settle(e);
    }

    @SubscribeEvent
    public static void onClose(PlayerContainerEvent.Close e) {
        settle(e);
    }

    private static void settle(PlayerContainerEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !isCastle(p.level())) return;
        String owner = ownerName(p.level());
        for (Slot slot : e.getContainer().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            Aura before = stack.isEmpty() ? null : stack.get(AURA);
            if (inside(stack, owner, p.level().getGameTime())) announce(p, stack);
            if (!stack.isEmpty() && before != stack.get(AURA)) slot.setChanged();
        }
    }

    private static void announce(ServerPlayer p, ItemStack stack) {
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.castle_aura.steeped", stack.getHoverName()).withColor(GRAY));
        p.serverLevel().sendParticles(ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 0.7, 0.5, 0.01);
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.5f);
    }

    // ---- what it does ---------------------------------------------------------------------------------------------------
    /** The strongest aura among the things this being carries: 0, 1 or 2. */
    public static int carried(LivingEntity e) {
        if (!BridgeConfig.CASTLE_AURA.get()) return 0;
        if (!(e instanceof Player p)) return Math.max(stage(e.getMainHandItem()), stage(e.getOffhandItem()));
        int best = 0;
        for (int i = 0; i < p.getInventory().getContainerSize() && best < 2; i++) best = Math.max(best, stage(p.getInventory().getItem(i)));
        return best;
    }

    /** Durability damage after the aura (ItemDurabilityMixin). */
    public static int wear(ItemStack stack, int amount, net.minecraft.util.RandomSource random) {
        int stage = amount <= 0 || !BridgeConfig.CASTLE_AURA.get() ? 0 : stage(stack);
        if (stage == 0) return amount;
        float spared = stage == 2 ? 0.75f : 0.4f;
        int left = 0;
        if (amount > 64) return Math.round(amount * (1 - spared));
        for (int i = 0; i < amount; i++) if (random.nextFloat() >= spared) left++;
        return left;
    }

    /** Divining others is this much easier (DivinationAuraMixin). */
    public static int divination(LivingEntity e) {
        return new int[]{0, 2, 5}[carried(e)];
    }

    /** Being divined is this much harder. */
    public static int concealment(LivingEntity e) {
        return new int[]{0, 3, 6}[carried(e)];
    }

    /** In the castle itself: its owner divines far better there, and whoever is above the gray fog is all but hidden from divination. */
    public static int aboveTheFog(ServerPlayer p, boolean divining) {
        if (!isCastle(p.level())) return 0;
        return divining ? SefirahSkill.ownsCastle(p) ? 8 : 0 : 20;
    }

    /** Someone else's attack on the mind, after what the aura keeps off. */
    public static float shielded(float amount, LivingEntity e) {
        return amount >= 0 ? amount : amount * new float[]{1f, 0.9f, 0.75f}[carried(e)];
    }

    /** The first thing this player carries that holds that owner's aura, or an empty stack. */
    public static ItemStack token(Player holder, String owner) {
        for (int i = 0; i < holder.getInventory().getContainerSize(); i++) {
            ItemStack stack = holder.getInventory().getItem(i);
            if (stage(stack) > 0 && stack.get(AURA).owner().equals(owner)) return stack;
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        Aura aura = e.getItemStack().get(AURA);
        if (aura == null) return;
        Level level = e.getEntity() == null ? null : e.getEntity().level();
        int gathered = level == null ? aura.minutes() : aura.gathered(level.getGameTime());
        int stage = stage(gathered);
        if (stage == 0) {
            if (aura.since() >= 0 || gathered > 0) {
                e.getToolTip().add(Component.translatable("tensuralotm.castle_aura.gathering", gathered * 100 / full()).withColor(GRAY));
            }
            return;
        }
        e.getToolTip().add((aura.owner().isEmpty() ? Component.translatable("tensuralotm.castle_aura.stage" + stage)
                : Component.translatable("tensuralotm.castle_aura.stage" + stage + ".owner", aura.owner())).withColor(GRAY));
        if (stage == 1) e.getToolTip().add(Component.translatable("tensuralotm.castle_aura.gathering", gathered * 100 / full()).withStyle(ChatFormatting.DARK_GRAY));
        if (e.getFlags().hasShiftDown()) {
            e.getToolTip().add(Component.translatable("tensuralotm.castle_aura.does").withStyle(ChatFormatting.DARK_GRAY));
            e.getToolTip().add(Component.translatable("tensuralotm.castle_aura.price").withStyle(ChatFormatting.DARK_PURPLE));
        } else {
            e.getToolTip().add(Component.translatable("tensuralotm.castle_aura.more").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
