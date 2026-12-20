package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.LordOfMysteries;
import com.mcslop.tensuralotm.link.PathwayKinship;
import com.mcslop.tensuralotm.link.StolenSkills;
import com.mcslop.tensuralotm.link.TensuraTargets;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.helper.FxHandler;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A great being the Lord of Mysteries has sealed (Banishment). Whole, as it was, it lies in the card; while its Lord carries it, it lends them
 * one of its skills, and only a Lord can let it out again: sneak and use.
 */
public final class SealedBeingItem extends Item {
    private static final String BEING = "Being", SKILL = "Skill", KEY = "Key", NAME = "Name";
    /** On a lent skill: the key of the seal it comes from. */
    public static final String LENT = "tensuralotm_sealed_being";
    /** What those lend who have no skill of Tensura's. */
    private static final Map<String, String> NATURES = Map.of("minecraft:warden", "tensura:sound_domination", "minecraft:wither", "tensura:black_flame",
            "minecraft:elder_guardian", "tensura:water_domination", "minecraft:ravager", "tensura:steel_strength");

    public SealedBeingItem(Properties properties) {
        super(properties);
    }

    private static CompoundTag data(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    public static boolean canHold(Mob m) {
        return !(m instanceof EnderDragon) && m.getType().canSerialize();
    }

    /** Puts the creature into a card, which goes to the Lord. @return the card, or nothing if it could not be done */
    public static ItemStack seal(ServerPlayer lord, Mob m) {
        if (!canHold(m)) return ItemStack.EMPTY;
        m.ejectPassengers();
        m.stopRiding();
        CompoundTag being = new CompoundTag();
        being.putString("id", EntityType.getKey(m.getType()).toString());
        m.saveWithoutId(being);
        CompoundTag tag = new CompoundTag();
        tag.put(BEING, being);
        tag.putUUID(KEY, UUID.randomUUID());
        tag.putString(NAME, Component.Serializer.toJson(m.getName(), lord.registryAccess()));
        tag.putString(SKILL, skillOf(lord, m));
        ItemStack card = new ItemStack(ArtifactItems.SEALED_BEING.get());
        card.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        m.discard();
        ItemStack given = card.copy();                                         // what goes into the inventory is taken out of the hand
        if (!lord.getInventory().add(given)) lord.drop(given, false);
        return card;
    }

    /** The best of its skills that its Lord does not have already, unless what it is by nature is better than that. */
    private static String skillOf(ServerPlayer lord, Mob m) {
        var own = SkillAPI.getSkillsFrom(lord);
        List<ManasSkillInstance> all = new ArrayList<>(TensuraTargets.stealableSkills(m, 0));
        all.removeIf(i -> i.getSkill() instanceof Skill s && s.getType() == Skill.SkillType.ULTIMATE);                       // that much it keeps to itself
        all.removeIf(i -> own.getSkill(i.getSkill()).isPresent());
        ManasSkillInstance best = all.stream().max(Comparator.comparingInt(SealedBeingItem::rank)).orElse(null);
        String nature = NATURES.get(EntityType.getKey(m.getType()).toString());
        ManasSkill natural = nature == null ? null : PathwayKinship.skill(nature);
        if (natural != null && own.getSkill(natural).isEmpty() && (best == null || rank(best) < Skill.SkillType.UNIQUE.ordinal())) return nature;
        if (best != null) return best.getSkillId().toString();
        for (String id : List.of("tensura:strengthen_body", "tensura:steel_strength", "tensura:sound_domination", "tensura:black_flame", "tensura:water_domination")) {
            ManasSkill skill = PathwayKinship.skill(id);
            if (skill != null && own.getSkill(skill).isEmpty()) return id;
        }
        return "tensura:strengthen_body";
    }

    private static int rank(ManasSkillInstance i) {
        return i.getSkill() instanceof Skill s ? s.getType().ordinal() : 1;
    }

    private static Component name(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        String name = data(stack).getString(NAME);
        Component c = name.isEmpty() || registries == null ? null : Component.Serializer.fromJson(name, registries);
        return c == null ? Component.translatable("tensuralotm.sealed_being.nobody") : c;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || !data(stack).contains(BEING)) return InteractionResultHolder.pass(stack);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
        if (!LordOfMysteries.isLord(p)) {
            AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.sealed_being.not_yours").withColor(0x8a8f9c));
            return InteractionResultHolder.fail(stack);
        }
        return release(p, stack) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    /** Lets it out in front of the Lord, as it was when it was sealed. */
    public static boolean release(ServerPlayer p, ItemStack stack) {
        ServerLevel level = p.serverLevel();
        CompoundTag being = data(stack).getCompound(BEING);
        being.remove("Motion");
        being.remove("Fire");
        if (!(EntityType.create(being, level).orElse(null) instanceof Mob m)) return false;
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()), at = p.position().add(look.scale(3 + m.getBbWidth()));
        for (int up = 0; up < 6 && !level.noCollision(m.getDimensions(m.getPose()).makeBoundingBox(at)); up++) at = at.add(0, 1, 0);
        m.moveTo(at.x, at.y, at.z, p.getYRot() + 180, 0);
        for (ServerLevel any : p.server.getAllLevels()) if (any.getEntity(m.getUUID()) instanceof Entity) m.setUUID(UUID.randomUUID());      // a copied card
        if (!level.addFreshEntity(m)) return false;
        stack.shrink(1);
        FxHandler.playOnBody(level, "teleport_depart", m);
        level.playSound(null, m.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 2, 0.6f);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.sealed_being.released", m.getName()).withColor(0xa9b8ff));
        return true;
    }

    /** Every two seconds: the Lord has the skills of whatever they carry, and no others. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 40 == 0) lend(p);
    }

    public static void lend(ServerPlayer p) {
        var storage = SkillAPI.getSkillsFrom(p);
        if (storage == null) return;
        Map<String, String> held = new HashMap<>();
        if (LordOfMysteries.isLord(p)) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack stack = p.getInventory().getItem(i);
                if (!(stack.getItem() instanceof SealedBeingItem)) continue;
                CompoundTag tag = data(stack);
                if (tag.hasUUID(KEY)) held.put(tag.getUUID(KEY).toString(), tag.getString(SKILL));
            }
        }
        Set<String> here = new HashSet<>();
        for (ManasSkillInstance i : List.copyOf(storage.getLearnedSkills())) {
            if (i.getTag() == null || !i.getTag().contains(LENT)) continue;
            String key = i.getTag().getString(LENT);
            if (held.containsKey(key)) {
                here.add(key);
                continue;
            }
            storage.forgetSkill(i.getSkillId());
            p.sendSystemMessage(Component.translatable("tensuralotm.sealed_being.gone", i.getSkill().getName()).withColor(0x8a8f9c));
        }
        for (Map.Entry<String, String> one : held.entrySet()) {
            if (here.contains(one.getKey())) continue;
            ManasSkill skill = PathwayKinship.skill(one.getValue());
            if (skill == null || storage.getSkill(skill).isPresent()) continue;
            ManasSkillInstance copy = skill.createDefaultInstance();
            copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
            copy.getOrCreateTag().putString(LENT, one.getKey());
            if (!storage.learnSkill(copy, null)) continue;
            StolenSkills.slot(p, skill);
            p.sendSystemMessage(Component.translatable("tensuralotm.sealed_being.lent", skill.getName()).withColor(0xa9b8ff));
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        String name = data(stack).getString(NAME);
        if (name.isEmpty()) return super.getName(stack);
        try {
            Component c = Component.Serializer.fromJson(name, net.minecraft.core.RegistryAccess.EMPTY);
            return c == null ? super.getName(stack) : Component.translatable("tensuralotm.sealed_being.of", c);
        } catch (RuntimeException ex) {
            return super.getName(stack);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = data(stack);
        if (!tag.contains(BEING)) {
            tooltip.add(Component.translatable("tensuralotm.sealed_being.nobody").withStyle(ChatFormatting.GRAY));
            return;
        }
        ManasSkill skill = PathwayKinship.skill(tag.getString(SKILL));
        if (skill != null) tooltip.add(Component.translatable("tensuralotm.sealed_being.lends", skill.getName()).withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.translatable("tensuralotm.sealed_being.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean canBeHurtBy(ItemStack stack, net.minecraft.world.damagesource.DamageSource source) {
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
