package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.attachments.MarionetteComponent;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.manascore.skill.impl.SkillStorage;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ability.AbilitySlot;
import io.github.manasmods.tensura.storage.ability.IAbility;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Fool pathway marionettes made from Tensura beings.
 *  - Marionette Controlling > Control: while you are inside a Tensura being's body you get its Tensura skills
 *    (put in your three slots); leaving the body gives them back and restores your slots.
 *  - Tensura mobs run on their own AI brains, which never run LOTM's marionette goals, so as marionettes they kept
 *    attacking you and ignored you. Here they stop targeting their controller and allies, fight whatever the
 *    controller fights (with their own Tensura skills) and follow in Follow mode.
 *  - Fooled Tensura mobs lose track of their target, as Fooling intends.
 */
public final class MarionetteLink {
    private static final String LENT_TAG = "tensuralotm_lent";
    private static final int SLOT_COUNT = 3;

    // ---- Control: lend the body's skills -------------------------------------------------------

    public static void lend(ServerPlayer player, LivingEntity body) {
        if (!BridgeConfig.LEND_MARIONETTE_SKILLS.get() || body instanceof Player) return;
        giveBack(player); // never stack two loans
        SkillStorage from = SkillAPI.getSkillsFrom(body);
        SkillStorage to = SkillAPI.getSkillsFrom(player);
        IAbility slots = TensuraStorages.getAbilityFrom(player);
        if (from == null || to == null || slots == null) return;

        ListTag lentIds = new ListTag();
        List<ManasSkill> lent = new ArrayList<>();
        for (ManasSkillInstance inst : List.copyOf(from.getLearnedSkills())) {
            ManasSkill skill = inst.getSkill();
            if (skill instanceof LotmAbilitySkill || to.getSkill(skill).isPresent()) continue;
            // A fresh instance with the body's mastery (Tensura refuses a straight copy of another being's instance).
            ManasSkillInstance copy = skill.createDefaultInstance();
            copy.setMastery(inst.getMastery());
            copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
            if (SkillHelper.learnSkill(player, copy, -1, null)) {
                lentIds.add(StringTag.valueOf(inst.getSkillId().toString()));
                lent.add(skill);
            }
        }
        if (lent.isEmpty()) return;

        ListTag savedSlots = new ListTag();
        List<AbilitySlot> current = slots.getAbilitySlots();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag s = new CompoundTag();
            AbilitySlot slot = i < current.size() ? current.get(i) : null;
            if (slot != null && !slot.isEmpty() && slot.getSkill() != null && slot.getSkill().getRegistryName() != null) {
                s.putString("id", slot.getSkill().getRegistryName().toString());
                s.putInt("mode", slot.getMode());
            }
            savedSlots.add(s);
        }
        for (int i = 0; i < Math.min(SLOT_COUNT, lent.size()); i++) slots.setAbilitySlot(i, lent.get(i), 0);
        slots.markDirty();

        CompoundTag loan = new CompoundTag();
        loan.put("skills", lentIds);
        loan.put("slots", savedSlots);
        loan.putString("entity", body.getStringUUID());
        player.getPersistentData().put(LENT_TAG, loan);
        player.displayClientMessage(Component.translatable("tensuralotm.marionette.skills_lent", lent.size(), body.getName()), true);
    }

    public static void giveBack(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(LENT_TAG)) return;
        CompoundTag loan = data.getCompound(LENT_TAG);
        data.remove(LENT_TAG);
        SkillStorage storage = SkillAPI.getSkillsFrom(player);
        if (storage != null) {
            for (Tag t : loan.getList("skills", Tag.TAG_STRING)) {
                ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
                ManasSkill skill = id == null ? null : SkillAPI.getSkillRegistry().get(id);
                if (skill != null) storage.forgetSkill(skill);
            }
        }
        IAbility slots = TensuraStorages.getAbilityFrom(player);
        if (slots == null) return;
        ListTag saved = loan.getList("slots", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(SLOT_COUNT, saved.size()); i++) {
            CompoundTag s = saved.getCompound(i);
            ManasSkill skill = null;
            if (s.contains("id")) {
                ResourceLocation id = ResourceLocation.tryParse(s.getString("id"));
                skill = id == null ? null : SkillAPI.getSkillRegistry().get(id);
                if (skill != null && storage != null && storage.getSkill(skill).isEmpty()) skill = null;
            }
            slots.setAbilitySlot(i, skill, skill == null ? 0 : s.getInt("mode"));
        }
        slots.markDirty();
    }

    /** A loan left over from a crash or a missed hook is returned once you are back in your own body. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0) return;
        if (player.getPersistentData().contains(LENT_TAG) && !ControllingUtils.isControlling(player)) giveBack(player);
    }

    // ---- Tensura mobs as marionettes -----------------------------------------------------------

    private static boolean isTensuraMob(LivingEntity entity) {
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && key.getNamespace().equals("tensura");
    }

    private static Player controllerOf(Mob mob) {
        if (!mob.hasData(ModAttachments.MARIONETTE_COMPONENT.get())) return null;
        MarionetteComponent c = mob.getData(ModAttachments.MARIONETTE_COMPONENT.get());
        if (!c.isMarionette() || c.getControllerUUID() == null || c.getControllerUUID().isEmpty()) return null;
        try {
            return mob.level().getPlayerByUUID(UUID.fromString(c.getControllerUUID()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** True if this target is the controller or on the controller's side (another of its marionettes). */
    private static boolean isFriendly(Player controller, LivingEntity target) {
        if (target == controller) return true;
        if (target instanceof Mob other && controllerOf(other) == controller) return true;
        return controller.isAlliedTo(target);
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) return;
        if (!BridgeConfig.COMMAND_BRAIN_MARIONETTES.get() || !isTensuraMob(mob)) return;
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (newTarget == null) return;
        Player controller = controllerOf(mob);
        if (controller != null && isFriendly(controller, newTarget)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMobTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (!isTensuraMob(mob)) return;

        if (SkillCastLink.isFooled(mob) && mob.tickCount % 20 == 0) {
            clearTarget(mob);
            mob.getNavigation().stop();
        }

        if (mob.tickCount % 10 == 0 && BridgeConfig.BRAINS_OBEY.get()) obey(mob);

        if (!BridgeConfig.COMMAND_BRAIN_MARIONETTES.get()) return;
        Player controller = controllerOf(mob);
        if (controller == null || !controller.isAlive()) return;

        LivingEntity target = mob.getTarget();
        if (target != null && (isFriendly(controller, target) || !target.isAlive())) {
            clearTarget(mob);
            target = null;
        }
        if (mob.tickCount % 10 != 0) return;

        MarionetteComponent c = mob.getData(ModAttachments.MARIONETTE_COMPONENT.get());
        if (target == null && c.shouldAttack()) {
            LivingEntity wanted = controller.getLastHurtMob();
            if (wanted == null || !wanted.isAlive() || controller.tickCount - controller.getLastHurtMobTimestamp() > 200) {
                wanted = controller.getLastHurtByMob();
            }
            if (wanted != null && wanted.isAlive() && wanted != mob && !isFriendly(controller, wanted)
                    && wanted.level() == mob.level() && wanted.distanceToSqr(mob) < 48 * 48) {
                setTarget(mob, wanted);
                target = wanted;
            }
        }

        if (target == null && c.getCurrentMode() == MarionetteComponent.MarionetteMode.FOLLOW && controller.level() == level) {
            double dist = mob.distanceToSqr(controller);
            if (dist > 48 * 48) {
                mob.teleportTo(controller.getX(), controller.getY(), controller.getZ());
                mob.getNavigation().stop();
            } else if (dist > 6 * 6) {
                mob.getNavigation().moveTo(controller, 1.2);
            }
        }
    }

    /** LOTMCraft's goals lead a subordinate, but its own brain still picks enemies and strolls about. */
    private static void obey(Mob mob) {
        if (!mob.hasData(ModAttachments.SUBORDINATE_COMPONENT.get())) return;
        var c = mob.getData(ModAttachments.SUBORDINATE_COMPONENT.get());
        if (!c.isSubordinate()) return;
        LivingEntity target = mob.getTarget();
        if (target != null && (!c.shouldAttack() || Allegiance.sameSide(mob, target))) {
            clearTarget(mob);
            target = null;
        }
        if (target == null) mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    /** Passes on what {@link Mob#setTarget} was told. See MobTargetMixin. */
    public static void tellBrain(Mob mob, LivingEntity target) {
        if (mob.level().isClientSide() || !BridgeConfig.BRAINS_OBEY.get() || !isTensuraMob(mob)) return;
        if (target == null) mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        else mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, target);
    }

    static void clearTarget(Mob mob) {
        mob.setTarget(null);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }

    static void setTarget(Mob mob, LivingEntity target) {
        mob.setTarget(target);
        try {
            mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, target);
        } catch (RuntimeException e) {
            TensuraLotm.LOGGER.debug("Could not set brain target for {}", mob, e);
        }
    }

    private MarionetteLink() {}
}
