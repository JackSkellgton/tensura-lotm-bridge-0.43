package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.events.custom.AbilitySealedEvent;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * LOTM sealing (Door pathway's Sealing, Sealing Authority, Black Emperor seals, ...) only switches off LOTM abilities.
 * When a seal covers all of a target's abilities, the target's Tensura skills are sealed too, with Tensura's own
 * Anti-Skill effect for the same duration, so Tensura mobs and players are sealed "as intended".
 */
public final class SealLink {
    /** Cause of the seal LOTM puts on you after Miracle of Resurrection. */
    public static final String RESURRECTION = "miracle_of_resurrection";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSealed(AbilitySealedEvent event) {
        LivingEntity target = event.getTargetEntity();
        if (RESURRECTION.equals(event.getCause())) {
            // LOTM's weakness after Miracle of Resurrection: your Tensura skills stay usable, and you are told how to leave the void
            if (target instanceof net.minecraft.world.entity.player.Player p && !event.isCanceled()) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("tensuralotm.resurrection.void")
                        .withColor(0xd8d8d8), false);
            }
            return;
        }
        if (event.isCanceled() || !event.isSealingAllAbilities() || !BridgeConfig.SEAL_TENSURA_SKILLS.get()) return;
        if (target == null || target.level().isClientSide() || event.getDuration() <= 0) return;
        if (!hasOwnTensuraSkills(target)) return;
        target.addEffect(new MobEffectInstance(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL),
                event.getDuration(), 0, false, true, true));
    }

    static boolean hasOwnTensuraSkills(LivingEntity target) {
        var storage = SkillAPI.getSkillsFrom(target);
        if (storage == null) return false;
        for (ManasSkillInstance inst : storage.getLearnedSkills()) {
            if (!(inst.getSkill() instanceof LotmAbilitySkill)) return true;
        }
        return false;
    }

    private SealLink() {}
}
