package com.mcslop.tensuralotm.compat;

import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import com.mcslop.tensuralotm.link.PathwayKinship;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Creeping Hunger (LOTM Mystical Item) and Tensura. A Tensura monster's soul grazed by Creeping Hunger (see
 * CreepingHungerSoulMixin) gives LOTM abilities of the pathway and Sequence its soul reads as, and also lends one of the
 * monster's own Common or Extra skills, magic or battlewill arts. The lent skill stays only while a Creeping Hunger in
 * your inventory still holds that soul: release it or lose the glove and the skill is gone.
 * Registered only when LOTM Mystical Item is installed.
 */
public final class CreepingHungerLink {
    /** On a lent skill: UUID of the grazed soul it belongs to. */
    public static final String SOUL_TAG = "tensuralotm_hunger_soul";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!target.getPersistentData().contains(CreepingHungerItem.DEVOURED_TAG) || !TensuraSouls.hasSoul(target)) return;
        ItemStack glove = glove(player, target.getUUID().toString());
        if (glove == null) return; // went to the reserve, or the Awakened choice is still open
        lendSkill(player, target);
    }

    /** One of the monster's own skills that a pathway reward could also be (Common/Extra/magic/battlewill). */
    public static boolean lendSkill(ServerPlayer player, LivingEntity source) {
        var from = SkillAPI.getSkillsFrom(source);
        var to = SkillAPI.getSkillsFrom(player);
        if (from == null || to == null) return false;
        List<ManasSkillInstance> candidates = new ArrayList<>();
        for (ManasSkillInstance inst : from.getLearnedSkills()) {
            if (inst.getSkill() instanceof LotmAbilitySkill || !PathwayKinship.grantable(inst.getSkill())) continue;
            if (to.getSkill(inst.getSkill()).isPresent()) continue;
            candidates.add(inst);
        }
        if (candidates.isEmpty()) return false;
        ManasSkillInstance pick = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        ManasSkillInstance copy = pick.getSkill().createDefaultInstance();
        copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        copy.getOrCreateTag().putString(SOUL_TAG, source.getUUID().toString());
        if (!to.learnSkill(copy, null)) return false;
        player.sendSystemMessage(Component.translatable("tensuralotm.hunger.lent", pick.getSkill().getName(), source.getName())
                .withColor(0xb388ff));
        return true;
    }

    /** Every 5 seconds: lent skills whose soul is no longer in any Creeping Hunger are forgotten. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 100 != 0) return;
        var storage = SkillAPI.getSkillsFrom(player);
        if (storage == null) return;
        List<ManasSkillInstance> lent = new ArrayList<>();
        for (ManasSkillInstance inst : storage.getLearnedSkills()) {
            if (inst.getTag() != null && inst.getTag().contains(SOUL_TAG)) lent.add(inst);
        }
        if (lent.isEmpty()) return;
        Set<String> held = heldSouls(player);
        for (ManasSkillInstance inst : lent) {
            if (held.contains(inst.getTag().getString(SOUL_TAG))) continue;
            storage.forgetSkill(inst.getSkillId());
            player.sendSystemMessage(Component.translatable("tensuralotm.hunger.gone", inst.getSkill().getName()).withColor(0x8a8a8a));
        }
    }

    static Set<String> heldSouls(ServerPlayer player) {
        Set<String> souls = new HashSet<>();
        for (ItemStack stack : player.getInventory().items) addSouls(stack, souls);
        for (ItemStack stack : player.getInventory().offhand) addSouls(stack, souls);
        return souls;
    }

    private static void addSouls(ItemStack stack, Set<String> souls) {
        if (!(stack.getItem() instanceof CreepingHungerItem)) return;
        for (CreepingHungerItem.SoulSlot soul : CreepingHungerItem.getSouls(stack)) souls.add(soul.ownerUUID());
    }

    private static ItemStack glove(ServerPlayer player, String soulUuid) {
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (!(stack.getItem() instanceof CreepingHungerItem)) continue;
            for (CreepingHungerItem.SoulSlot soul : CreepingHungerItem.getSouls(stack)) {
                if (soul.ownerUUID().equals(soulUuid)) return stack;
            }
        }
        return null;
    }

    private CreepingHungerLink() {}
}
