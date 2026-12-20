package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.TensuraTargets;
import com.mcslop.tensuralotm.skill.AbilityCast;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2-105, the Blood Vessel Thief (LOTM wiki): a Grade 2 Sealed Artifact left by a Prometheus (Error, Sequence 6), a thick blood vessel gone
 * stiff. Pointed at someone it steals one of their powers; its holder can use that for ten minutes, and the one robbed is without it
 * for days.
 * <p>
 * From a Beyonder it takes one of LOTMCraft's abilities, which then goes off from the vessel itself, as strong as it was with its owner; also
 * for someone who is no Beyonder, who pays in magicules. From anyone else it takes a Tensura skill, which lies in a skill slot
 * for the ten minutes. From Saints and higher (Sequence 4, or their equal) it seldom gets anything.
 * <p>
 * Used, it grows into the arm that holds it, a parasite: it lies along the arm with its tendrils round it and under the skin (WornArtifacts), and stays there
 * for as long as it holds something, in the hand or not.
 * <p>
 * The downside: it lives on its holder's years. Every theft, and slowly every minute it is carried, takes a share of their greatest health.
 * It comes back only while the vessel is somewhere else, slowly, and dying does not help.
 */
public class BloodVesselItem extends Item {
    public static final int SEQUENCE = 6;
    private static final double REACH = 20;
    private static final String STOLEN = "tensuralotm_stolen", JOINED = "tensuralotm_joined", LEFT = "tensuralotm_left_arm", YEARS = "tensuralotm_stolen_years";
    private static final ResourceLocation AGED = TensuraLotm.id("stolen_years");
    /** The largest share of your health it can live on before it starts on you. */
    public static final double MOST = 0.6;
    private static final int RED = 0xb3243a;

    public BloodVesselItem(Properties properties) {
        super(properties);
    }

    // ---- on the arm -----------------------------------------------------------------------------------------------------------
    /** Ticks it stays on an arm it was used with when it holds nothing. */
    private static final int HOLDS_ON = 300;
    /** Whoever was seen with it on their arm a second ago. */
    private static final Set<UUID> WEARERS = ConcurrentHashMap.newKeySet();

    /** Whether it has grown into an arm. */
    public static boolean joined(ItemStack stack, long now) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        return tag.getLong(JOINED) > now || tag.getCompound(STOLEN).getLong("until") > now;
    }

    /** Whether that is, or would be, the left one. */
    public static boolean onLeft(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean(LEFT);
    }

    /** It grows into the arm that holds it, or the one its wearer uses. */
    static void join(ServerPlayer p, ItemStack stack) {
        long now = p.level().getGameTime();
        boolean before = joined(stack, now);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putLong(JOINED, now + HOLDS_ON));
        wear(p, stack);
        if (before) return;
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.PLAYERS, 1f, 0.7f);
        say(p, "joined");
    }

    /** Shows it on the arm of its wearer, or that it lets go. */
    private static void wear(ServerPlayer p, ItemStack stack) {
        if (stack.isEmpty()) {
            if (!WEARERS.remove(p.getUUID())) return;
            ArtifactFx.show(p, ArtifactFx.Kind.WORN, 10, 0, List.of());
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 0.8f, 0.7f);
            return;
        }
        boolean main = p.getMainHandItem() == stack, off = p.getOffhandItem() == stack, left = p.getMainArm() == HumanoidArm.LEFT != off;
        if ((main || off || !WEARERS.contains(p.getUUID())) && left != onLeft(stack)) CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(LEFT, left));
        WEARERS.add(p.getUUID());
        ArtifactFx.show(p, ArtifactFx.Kind.WORN, 40, onLeft(stack) ? 1 : 0, List.of());
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || before.getItem() != after.getItem();                        // what it holds changes; the hand does not
    }

    // ---- what it holds --------------------------------------------------------------------------------------------------------
    /**
     * @param ability LOTMCraft's id of the ability, or for a Tensura skill nothing
     * @param skill   the Tensura skill's id, or nothing
     * @param until   game time it is gone
     */
    public record Loot(String ability, String pathway, int sequence, int form, String skill, String from, long until) {}

    public static Loot loot(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getCompound(STOLEN);
        return tag.isEmpty() ? null : new Loot(tag.getString("ability"), tag.getString("pathway"), tag.getInt("sequence"), tag.getInt("form"),
                tag.getString("skill"), tag.getString("from"), tag.getLong("until"));
    }

    static void setLoot(ItemStack stack, Loot loot) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(STOLEN);
            if (loot == null) return;
            CompoundTag in = new CompoundTag();
            in.putString("ability", loot.ability());
            in.putString("pathway", loot.pathway());
            in.putInt("sequence", loot.sequence());
            in.putInt("form", loot.form());
            in.putString("skill", loot.skill());
            in.putString("from", loot.from());
            in.putLong("until", loot.until());
            tag.put(STOLEN, in);
        });
    }

    /** The name of what it holds, with the form it is set to. */
    public static Component name(Loot loot, Player p) {
        if (!loot.skill().isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(loot.skill());
            var skill = id == null ? null : SkillAPI.getSkillRegistry().get(id);
            return skill == null || skill.getName() == null ? Component.literal(loot.skill()) : skill.getName();
        }
        Component base = Component.translatable("lotmcraft." + loot.ability());
        String[] forms = forms(loot, p);
        return loot.form() >= 0 && loot.form() < forms.length ? Component.translatable("tensuralotm.blood_vessel.form", base, Component.translatable(forms[loot.form()])) : base;
    }

    /** The forms of the ability in it this player could use: none for most. */
    public static String[] forms(Loot loot, Player p) {
        return p != null && !loot.ability().isEmpty() && AbilityCast.find(loot.ability()) instanceof SelectableAbility s
                ? s.getSequenceDependantAbilityNames(p, BeyonderData.getSequence(p)) : new String[0];
    }

    /** The vessel this player carries, the one in a hand first, or an empty stack. */
    public static ItemStack find(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof BloodVesselItem) return p.getItemInHand(hand);
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof BloodVesselItem) return s;
        return ItemStack.EMPTY;
    }

    // ---- use ------------------------------------------------------------------------------------------------------------------
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.consume(stack);
        Loot loot = loot(stack);
        boolean own = loot != null && !loot.ability().isEmpty() && !sp.isShiftKeyDown();
        return (own ? cast(sp, stack) : aim(sp, stack)) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    private static void say(ServerPlayer p, String key, Object... with) {
        p.displayClientMessage(Component.translatable("tensuralotm.blood_vessel." + key, with).withColor(RED), true);
    }

    /** Steals from whomever the player looks at. */
    public static boolean aim(ServerPlayer sp, ItemStack stack) {
        if (sp.getCooldowns().isOnCooldown(stack.getItem())) return false;
        join(sp, stack);
        LivingEntity t = AbilityUtil.getTargetEntity(sp, (int) REACH, 1.5f);
        if (t == null || t == sp || !t.isAlive() || t.isAlliedTo(sp) || t instanceof OwnableEntity o && sp.getUUID().equals(o.getOwnerUUID())
                || t instanceof Player other && (other.isCreative() || !sp.canHarmPlayer(other))) {
            say(sp, "nobody");
            return false;
        }
        return steal(sp, stack, t);
    }

    /** How likely it is to get something out of someone above its own rank. */
    public static double chance(int rank) {
        return rank <= 0 ? 0 : Math.min(1, BridgeConfig.BLOOD_VESSEL_SAINT_CHANCE.get() * Math.pow(0.5, Math.max(0, 4 - rank)));
    }

    /** Takes one power from this being. */
    public static boolean steal(ServerPlayer sp, ItemStack stack, LivingEntity t) {
        if (!sp.isCreative() && years(sp) + BridgeConfig.BLOOD_VESSEL_PRICE.get() > MOST) {
            say(sp, "too_old");
            return false;
        }
        join(sp, stack);
        long until = sp.level().getGameTime() + (long) (BridgeConfig.BLOOD_VESSEL_MINUTES.get() * 1200);
        int rank = BeyonderData.isBeyonder(t) ? BeyonderData.getSequence(t) : TensuraTargets.equivalentSequence(t);
        boolean strong = AbilityUtil.isTargetSignificantlyStronger(SEQUENCE, rank), never = strong && chance(rank) <= 0;
        if (strong && !never && sp.getRandom().nextDouble() >= chance(rank)) {
            age(sp, BridgeConfig.BLOOD_VESSEL_PRICE.get() / 2);                       // it tried
            sp.getCooldowns().addCooldown(stack.getItem(), 100);
            ArtifactFx.show(sp, ArtifactFx.Kind.THEFT, 32, 1, List.of(t));
            say(sp, "slipped", t.getDisplayName());
            return false;
        }
        Loot loot = !never && BeyonderData.isBeyonder(t) ? ability(sp, t, until) : null;
        if (loot == null && !never) loot = skill(sp, t, until);
        if (loot == null) {
            say(sp, never ? "too_strong" : "nothing", t.getDisplayName());
            sp.getCooldowns().addCooldown(stack.getItem(), 40);
            return false;
        }
        setLoot(stack, loot);
        age(sp, BridgeConfig.BLOOD_VESSEL_PRICE.get());
        sp.getCooldowns().addCooldown(stack.getItem(), loot.ability().isEmpty() ? 400 : 20);      // the same key casts what was stolen
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), ModSounds.VESSEL_STEAL.get(), SoundSource.PLAYERS, 1f, 1f);
        t.level().playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, SoundSource.PLAYERS, 0.8f, 0.6f);
        ArtifactFx.show(sp, ArtifactFx.Kind.THEFT, 32, 1, List.of(t));
        Component name = name(loot, sp);
        say(sp, loot.ability().isEmpty() ? "stole_skill" : "stole", name, t.getDisplayName());
        if (t instanceof ServerPlayer victim) say(victim, "robbed", name);
        return true;
    }

    /** One of a Beyonder's abilities; the LOTMCraft way: it is sealed to them while it is gone. */
    private static Loot ability(ServerPlayer sp, LivingEntity t, long until) {
        int sequence = BeyonderData.getSequence(t);
        String pathway = BeyonderData.getPathway(t);
        boolean beyonder = BeyonderData.isBeyonder(sp);
        var gone = t.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT);
        List<Ability> pool = new ArrayList<>(LOTMCraft.abilityHandler.getByPathwayAndSequence(pathway, sequence));
        pool.removeIf(a -> a.cannotBeStolen || gone.isSpecificAbilityDisabled(a.getId()) || a instanceof ToggleAbility && !beyonder
                || beyonder && a.hasAbility(sp, true) || AbilityCast.forms(sp, a) <= 0);
        if (pool.isEmpty()) return null;
        pool.sort(Comparator.comparing(Ability::getId));
        Ability taken = pool.get(sp.getRandom().nextInt(pool.size()));
        AbilityUtil.sealSpecificTargetAbility(sp, t, taken.getId(), "theft_" + sp.getUUID(), (int) (BridgeConfig.BLOOD_VESSEL_VICTIM_MINUTES.get() * 1200));
        return new Loot(taken.getId(), pathway, sequence, taken instanceof SelectableAbility ? 0 : -1, "", t.getDisplayName().getString(), until);
    }

    /** One of their Tensura skills. */
    private static Loot skill(ServerPlayer sp, LivingEntity t, long until) {
        List<ManasSkillInstance> pool = TensuraTargets.stealableSkills(t, SEQUENCE);
        Collections.shuffle(pool, new java.util.Random(sp.getRandom().nextLong()));
        int lent = (int) (BridgeConfig.BLOOD_VESSEL_MINUTES.get() * 60), missing = (int) (BridgeConfig.BLOOD_VESSEL_VICTIM_MINUTES.get() * 60);
        for (ManasSkillInstance i : pool) {
            ResourceLocation id = i.getSkillId();
            if (id != null && TensuraTargets.takeSkill(sp, t, i, lent, missing)) return new Loot("", "", 0, -1, id.toString(), t.getDisplayName().getString(), until);
        }
        return null;
    }

    /** Casts the ability in the vessel. */
    public static boolean cast(ServerPlayer sp, ItemStack stack) {
        Loot loot = loot(stack);
        Ability ability = loot == null || loot.ability().isEmpty() ? null : AbilityCast.find(loot.ability());
        if (ability == null || faded(sp, stack)) {
            say(sp, "empty");
            return false;
        }
        join(sp, stack);
        String id = loot.ability();
        return AbilityCast.cast(sp, ability, loot.pathway(), Math.max(loot.sequence(), SEQUENCE - 1), loot.form(), p -> {
            Loot now = loot(find(p));
            return now != null && id.equals(now.ability());
        });
    }

    /** The next or the last form of the ability in it. */
    static void cycle(ServerPlayer sp, ItemStack stack, int step) {
        Loot loot = loot(stack);
        int n = loot == null ? 0 : forms(loot, sp).length;
        if (n < 2) return;
        form(sp, stack, Math.floorMod(loot.form() + step, n));
    }

    static void form(ServerPlayer sp, ItemStack stack, int form) {
        Loot loot = loot(stack);
        if (loot == null || form < 0 || form >= forms(loot, sp).length) return;
        Loot set = new Loot(loot.ability(), loot.pathway(), loot.sequence(), form, loot.skill(), loot.from(), loot.until());
        setLoot(stack, set);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 0.6f, 1.4f);
        sp.displayClientMessage(name(set, sp).copy().withColor(RED), true);
    }

    private static boolean faded(ServerPlayer p, ItemStack stack) {
        Loot loot = loot(stack);
        if (loot == null || loot.until() > p.level().getGameTime()) return false;
        setLoot(stack, null);
        say(p, "faded", name(loot, p));
        return true;
    }

    // ---- years ------------------------------------------------------------------------------------------------------------------
    /** The share of this player's greatest health it has lived on. Kept through death. */
    public static double years(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getDouble(YEARS);
    }

    public static void age(ServerPlayer p, double by) {
        if (by > 0 && p.isCreative()) return;
        double now = Math.max(0, Math.min(MOST, years(p) + by));
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (now < 1e-4) kept.remove(YEARS);
        else kept.putDouble(YEARS, now);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        show(p);
    }

    private static void show(ServerPlayer p) {
        AttributeInstance health = p.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        double amount = -Math.round(years(p) * 100) / 100.0;                     // in whole hundredths, so that it is not for ever changing
        AttributeModifier now = health.getModifier(AGED);
        if (now == null ? amount == 0 : now.amount() == amount) return;
        health.removeModifier(AGED);
        if (amount != 0) health.addTransientModifier(new AttributeModifier(AGED, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    /** One second with or without the vessel on you. */
    public static void drain(ServerPlayer p, boolean carries) {
        if (carries && com.mcslop.tensuralotm.link.LesserPowers.sealed(p)) {                  // Death's seal upon the artifacts
            show(p);
            return;
        }
        double rate = BridgeConfig.BLOOD_VESSEL_THIRST.get() / 60;
        double before = years(p);
        if (carries) age(p, rate);
        else if (before > 0) age(p, -0.5 / 60 / 60);                        // half of it all in an hour
        else show(p);
        if (!carries || p.isCreative() || rate <= 0) return;
        int had = (int) (before * 10), has = (int) (years(p) * 10);
        if (has > had) say(p, "older");
        if (before >= MOST - 1e-6 && p.tickCount % 100 < 20) p.hurt(p.damageSources().magic(), 1 + p.getMaxHealth() * 0.04f);      // no years left but these
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive() || p.isSpectator()) return;
        boolean carries = false;
        ItemStack on = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!(stack.getItem() instanceof BloodVesselItem)) continue;
            carries = true;
            faded(p, stack);
            if (on.isEmpty() && joined(stack, p.level().getGameTime())) on = stack;
        }
        wear(p, on);
        drain(p, carries);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return loot(stack) != null || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.blood_vessel.grade").withColor(RED));
        Loot loot = loot(stack);
        if (loot == null) lines.add(Component.translatable("tensuralotm.blood_vessel.holds_nothing").withStyle(ChatFormatting.GRAY));
        else {
            lines.add(Component.translatable("tensuralotm.blood_vessel.holds", name(loot, null), loot.from()).withStyle(ChatFormatting.GRAY));
            long now = context.level() == null ? loot.until() : context.level().getGameTime();
            long left = Math.max(0, loot.until() - now) / 20;
            if (context.level() != null) lines.add(Component.translatable("tensuralotm.blood_vessel.left", String.format("%d:%02d", left / 60, left % 60)).withStyle(ChatFormatting.GRAY));
        }
        for (String k : new String[]{"use", "what"}) lines.add(Component.translatable("tensuralotm.blood_vessel." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.blood_vessel.price").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
