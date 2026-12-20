package com.mcslop.tensuralotm.link;

import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ability.AbilitySlot;
import io.github.manasmods.tensura.storage.ability.IAbility;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Tensura skills an Error Beyonder stole from Tensura beings. They are Tensura skills, so they are used from
 * Tensura's slots rather than LOTM's stolen-ability wheel (which only lists LOTM abilities):
 *  - a stolen skill goes into a free Tensura ability slot straight away, and you are told which;
 *  - LOTM's "use stolen ability" lists them instead of opening an empty wheel (CopiedAbilityWheelMixin).
 */
public final class StolenSkills {
    public static final String TAG = "tensuralotm_stolen";
    private static final int COLOR = 0x6d32a8;
    private static final int SLOT_COUNT = 3;

    public static void slot(ServerPlayer player, ManasSkill skill) {
        slot(player, skill, "tensuralotm.stolen");
    }

    /** @param message "&lt;message&gt;.slotted" and "&lt;message&gt;.unslotted" tell the player where it went */
    public static void slot(ServerPlayer player, ManasSkill skill, String message) {
        IAbility abilities = TensuraStorages.getAbilityFrom(player);
        if (abilities == null) return;
        if (!abilities.isAbilityInPresets(skill)) {
            List<AbilitySlot> slots = abilities.getAbilitySlots();
            for (int i = 0; i < Math.min(SLOT_COUNT, slots.size()); i++) {
                AbilitySlot slot = slots.get(i);
                if (slot == null || slot.isEmpty()) {
                    abilities.setAbilitySlot(i, skill, 0);
                    abilities.markDirty();
                    AbilityUtil.sendActionBar(player, Component.translatable(message + ".slotted",skill.getName(), i + 1).withColor(COLOR));
                    return;
                }
            }
        }
        AbilityUtil.sendActionBar(player, Component.translatable(message + ".unslotted",skill.getName()).withColor(COLOR));
    }

    public static List<ManasSkillInstance> stolen(LivingEntity entity) {
        List<ManasSkillInstance> out = new ArrayList<>();
        var storage = SkillAPI.getSkillsFrom(entity);
        if (storage == null) return out;
        for (ManasSkillInstance i : storage.getLearnedSkills()) {
            if (i.getTag() != null && i.getTag().getBoolean(TAG)) out.add(i);
        }
        return out;
    }

    /** Message for "use stolen ability" when LOTM has nothing to show in its wheel. */
    public static Component emptyWheelMessage(ServerPlayer player) {
        List<ManasSkillInstance> tensura = stolen(player);
        if (tensura.isEmpty()) return Component.translatable("tensuralotm.stolen.none").withColor(COLOR);
        MutableComponent names = Component.empty();
        for (int i = 0; i < tensura.size(); i++) {
            if (i > 0) names.append(", ");
            names.append(tensura.get(i).getSkill().getName());
        }
        return Component.translatable("tensuralotm.stolen.tensura_only", names).withColor(COLOR);
    }

    private StolenSkills() {}
}
