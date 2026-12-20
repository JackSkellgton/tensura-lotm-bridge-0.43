package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.link.PowerLadder;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.registry.skill.ResistanceSkills;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Biological Poison Bottle (LOTM wiki): a Grade 2 Sealed Artifact of the Mother pathway, a translucent brown bottle left over
 * from a death-seeking experiment. Klein took it from Steve of the Rose School of Thought and beat Capim's household with it.
 * <p>
 * Open, it releases poison that slowly spreads around it: in the hand, in the pocket, or thrown on the floor and left there. Nobody
 * knows beforehand what it will be this time (Symptom). It smells harmless for a few seconds, then it takes hold, then it is grave,
 * and whoever stays long enough dies of it. The bottle does not choose: its owner breathes it too.
 * <p>
 * Steeping the closed bottle in a water bottle makes the prophylactic, which keeps the poison off for ten minutes but weakens you.
 * Tensura's poison resistance halves it and nullification ignores it; undead and golems do not breathe.
 * <p>
 * The downside: even closed, it slowly infects whoever carries it, and in the end it kills. Put it away, or take the prophylactic.
 */
public class PoisonBottleItem extends Item {
    private static final String OPEN = "tensuralotm_open", SYMPTOM = "tensuralotm_symptom", SINCE = "tensuralotm_since", OPENER = "tensuralotm_opener";
    private static final String INFECTION = "tensuralotm_bottle_infection";
    /** Seconds of breathing it before it takes hold, before it is grave, and before it kills. */
    public static final int TAKES_HOLD = 5, GRAVE = 30, FATAL = 120;
    private static final int GREEN = 0x7f9a3a;

    public enum Symptom {SCRATCHING, MIGRAINE, VOMITING, CONVULSIONS, LAUGHTER, WEAKNESS}

    public PoisonBottleItem(Properties properties) {
        super(properties);
    }

    // ---- state --------------------------------------------------------------------------------------------------------------
    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static boolean isOpen(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean(OPEN);
    }

    public static Symptom symptom(ItemStack stack) {
        return Symptom.values()[Math.floorMod(data(stack).getInt(SYMPTOM), Symptom.values().length)];
    }

    public static void open(ItemStack stack, LivingEntity opener, Symptom symptom) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putBoolean(OPEN, true);
            tag.putInt(SYMPTOM, symptom.ordinal());
            tag.putLong(SINCE, opener.level().getGameTime());
            tag.putUUID(OPENER, opener.getUUID());
        });
    }

    public static void close(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            for (String k : new String[]{OPEN, SYMPTOM, SINCE, OPENER}) tag.remove(k);
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        if (player.isShiftKeyDown()) {
            return brew(sp) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
        }
        toggle(sp, stack);
        return InteractionResultHolder.success(stack);
    }

    /** The bottle this player carries, the one in a hand first, or an empty stack. */
    public static ItemStack find(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof PoisonBottleItem) return p.getItemInHand(hand);
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof PoisonBottleItem) return s;
        return ItemStack.EMPTY;
    }

    /** Opens it if it is closed, and the other way round. */
    public static void toggle(ServerPlayer sp, ItemStack stack) {
        Level level = sp.level();
        if (isOpen(stack)) {
            close(stack);
            level.playSound(null, sp.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 0.7f);
            sp.displayClientMessage(Component.translatable("tensuralotm.poison_bottle.closed").withStyle(ChatFormatting.GRAY), true);
        } else {
            open(stack, sp, Symptom.values()[sp.getRandom().nextInt(Symptom.values().length)]);
            level.playSound(null, sp.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1f, 0.6f);
            level.playSound(null, sp.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 0.5f);
            sp.displayClientMessage(Component.translatable("tensuralotm.poison_bottle.opened").withColor(GREEN), true);
        }
    }

    /** Makes the prophylactic with the closed bottle and a water bottle, in hand or carried. */
    public static boolean brew(ServerPlayer sp) {
        ItemStack bottle = find(sp);
        boolean brewed = !bottle.isEmpty() && !isOpen(bottle) && steep(sp);
        if (!brewed) sp.displayClientMessage(Component.translatable("tensuralotm.poison_bottle.needs_water").withColor(GREEN), true);
        return brewed;
    }

    /** Steeps the bottle in a water bottle the player carries, one in a hand first: the prophylactic. */
    private static boolean steep(ServerPlayer sp) {
        var inv = sp.getInventory();
        int slot = -1;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack water = inv.getItem(i);
            if (!water.is(Items.POTION) || !water.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER)) continue;
            if (slot < 0 || i == inv.selected || i == 40) slot = i;
        }
        if (slot < 0) return false;
        inv.setItem(slot, prophylactic());
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1f, 1.2f);
        return true;
    }

    public static ItemStack prophylactic() {
        ItemStack drug = new ItemStack(Items.POTION);
        drug.set(DataComponents.ITEM_NAME, Component.translatable("tensuralotm.poison_bottle.prophylactic"));
        drug.set(DataComponents.CUSTOM_NAME, Component.translatable("tensuralotm.poison_bottle.prophylactic").withStyle(s -> s.withItalic(false)));
        drug.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(0xb8a25a),
                List.of(new MobEffectInstance(ArtifactItems.PROPHYLAXIS, 20 * 600, 0, false, false, true))));
        return drug;
    }

    // ---- the poison -----------------------------------------------------------------------------------------------------------
    private static final class Breath {
        double seconds;
        long last;
    }

    private static final Map<UUID, Breath> BREATHED = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        BREATHED.clear();
    }

    /** How many seconds of it this being has in its lungs. */
    public static double breathed(LivingEntity e) {
        Breath b = BREATHED.get(e.getUUID());
        return b == null ? 0 : Math.max(0, b.seconds - Math.max(0, (e.level().getGameTime() - b.last) / 20.0 - 2));
    }

    private static boolean toggled(LivingEntity e, ManasSkill skill) {
        var storage = SkillAPI.getSkillsFrom(e);
        return storage != null && storage.getSkill(skill).map(i -> i.getMastery() >= 0 && (i.isToggled() || !i.canBeToggled(e))).orElse(false);
    }

    /** 0: the poison does nothing to it, 1: all of it. */
    public static double susceptibility(LivingEntity e) {
        if (e.hasEffect(ArtifactItems.PROPHYLAXIS) || !e.canBeAffected(new MobEffectInstance(MobEffects.POISON, 20))) return 0;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return 0;
        if (toggled(e, ResistanceSkills.POISON_NULLIFICATION.get())) return 0;
        double rate = toggled(e, ResistanceSkills.POISON_RESISTANCE.get()) ? 0.5 : 1;
        return PowerLadder.equivalentSequence(e) <= 4 ? rate * 0.5 : rate;         // a demigod's body holds out longer
    }

    /** One second of the open bottle at this place. Returns how many beings breathed it. */
    public static int fumes(ServerLevel level, Vec3 at, ItemStack stack) {
        CompoundTag tag = data(stack);
        long age = Math.max(0, level.getGameTime() - tag.getLong(SINCE)) / 20;
        double radius = Math.min(BridgeConfig.POISON_BOTTLE_RADIUS.get(), 2 + age / 5.0);
        Entity opener = tag.hasUUID(OPENER) ? level.getEntity(tag.getUUID(OPENER)) : null;
        int n = (int) Math.min(60, 8 + radius * 5);
        level.sendParticles(new DustParticleOptions(new Vector3f(0.45f, 0.52f, 0.2f), 1.6f), at.x, at.y + 0.6, at.z, n, radius * 0.45, 0.5, radius * 0.45, 0);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0x707f9a3a), at.x, at.y + 0.5, at.z, n / 2, radius * 0.45, 0.4, radius * 0.45, 0);
        Symptom symptom = symptom(stack);
        int breathing = 0;
        AABB box = new AABB(at, at).inflate(radius, Math.min(radius, 4), radius);
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, box, t -> t.isAlive() && t.position().distanceTo(at) <= radius + 1)) {
            double rate = susceptibility(t);
            if (rate <= 0) continue;
            Breath b = BREATHED.computeIfAbsent(t.getUUID(), k -> new Breath());
            b.seconds = breathed(t) + rate;
            b.last = level.getGameTime();
            breathing++;
            afflict(t, opener instanceof LivingEntity l ? l : null, symptom, b.seconds);
        }
        if (BREATHED.size() > 512) BREATHED.values().removeIf(b -> level.getGameTime() - b.last > 6000);
        return breathing;
    }

    private static void give(LivingEntity t, LivingEntity from, Holder<MobEffect> effect, int ticks, int amp) {
        t.addEffect(new MobEffectInstance(effect, ticks, amp, false, false, true), from);
    }

    private static void afflict(LivingEntity t, LivingEntity from, Symptom symptom, double seconds) {
        if (seconds < TAKES_HOLD) return;
        boolean grave = seconds >= GRAVE, fatal = seconds >= FATAL;
        int amp = fatal ? 2 : grave ? 1 : 0;
        RandomSource random = t.getRandom();
        if (seconds - 1 < TAKES_HOLD && t instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("tensuralotm.poison_bottle.symptom." + symptom.name().toLowerCase(java.util.Locale.ROOT)).withColor(GREEN), true);
        }
        give(t, from, MobEffects.POISON, 60, amp);
        switch (symptom) {
            case SCRATCHING -> give(t, from, MobEffects.MOVEMENT_SLOWDOWN, 60, amp);
            case MIGRAINE -> {
                give(t, from, MobEffects.CONFUSION, 120, 0);
                give(t, from, t instanceof Player ? MobEffects.DARKNESS : TensuraMobEffects.getReference(TensuraMobEffects.CONFUSION), 80, 0);
            }
            case VOMITING -> {
                give(t, from, MobEffects.CONFUSION, 120, 0);
                give(t, from, MobEffects.HUNGER, 60, 2 + amp * 2);
            }
            case CONVULSIONS -> {
                give(t, from, MobEffects.MOVEMENT_SLOWDOWN, 60, 2 + amp);
                if (random.nextInt(3) == 0) t.push((random.nextDouble() - 0.5) * 0.5, 0.15, (random.nextDouble() - 0.5) * 0.5);
                t.hurtMarked = true;
            }
            case LAUGHTER -> {
                give(t, from, MobEffects.DIG_SLOWDOWN, 60, 1 + amp);
                give(t, from, MobEffects.WEAKNESS, 60, 1 + amp);
                if (random.nextInt(3) == 0) t.level().playSound(null, t.blockPosition(), SoundEvents.WITCH_CELEBRATE, t.getSoundSource(), 0.7f, 0.8f + random.nextFloat() * 0.5f);
            }
            case WEAKNESS -> {
                give(t, from, MobEffects.WEAKNESS, 60, 1 + amp);
                give(t, from, MobEffects.MOVEMENT_SLOWDOWN, 60, amp);
            }
        }
        if (!grave && symptom != Symptom.SCRATCHING) return;
        // poison alone never kills: this does
        float harm = fatal ? 2 + t.getMaxHealth() * 0.08f : grave ? 1 + t.getMaxHealth() * 0.02f : 1;
        t.hurt(from == null ? t.damageSources().magic() : t.damageSources().indirectMagic(from, from),
                (float) (Math.min(harm, 40) * BridgeConfig.POISON_BOTTLE_DAMAGE.get()));
    }

    // ---- carried, or left lying -----------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive() || p.isSpectator()) return;
        boolean carries = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!(stack.getItem() instanceof PoisonBottleItem)) continue;
            carries = true;
            if (isOpen(stack)) fumes(p.serverLevel(), p.position(), stack);
        }
        infect(p, carries);
    }

    /** One second with (or without) the bottle on you. */
    public static void infect(ServerPlayer p, boolean carries) {
        CompoundTag tag = p.getPersistentData();
        int had = tag.getInt(INFECTION);
        if (had == 0 && !carries || carries && com.mcslop.tensuralotm.link.LesserPowers.sealed(p)) return;
        boolean safe = susceptibility(p) <= 0;
        int now = Math.max(0, carries && !safe ? had + 1 : had - 3);
        if (now == 0) tag.remove(INFECTION);
        else tag.putInt(INFECTION, now);
        int minute = (int) Math.max(1, BridgeConfig.POISON_BOTTLE_INFECTION.get() * 60);   // seconds until the first signs
        if (safe || !carries || minute <= 1) return;
        if (now == minute) p.displayClientMessage(Component.translatable("tensuralotm.poison_bottle.infected").withColor(GREEN), true);
        if (now >= minute && now % 10 == 0) give(p, null, MobEffects.HUNGER, 220, 0);
        if (now >= minute * 2 && now % 10 == 0) give(p, null, MobEffects.WEAKNESS, 220, 0);
        if (now >= minute * 3 && now % 10 == 0) give(p, null, MobEffects.POISON, 120, 0);
        if (now >= minute * 5 && now % 10 == 0) p.hurt(p.damageSources().magic(), 1 + p.getMaxHealth() * 0.05f);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level() instanceof ServerLevel level && isOpen(stack)) {
            if (entity.tickCount == 1) entity.setUnlimitedLifetime();
            if (entity.tickCount % 20 == 0) fumes(level, entity.position(), stack);
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.poison_bottle.grade").withColor(GREEN));
        lines.add(Component.translatable(isOpen(stack) ? "tensuralotm.poison_bottle.is_open" : "tensuralotm.poison_bottle.is_closed")
                .withStyle(isOpen(stack) ? ChatFormatting.RED : ChatFormatting.GRAY));
        for (String k : new String[]{"use", "drug"}) lines.add(Component.translatable("tensuralotm.poison_bottle." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.poison_bottle.price").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
