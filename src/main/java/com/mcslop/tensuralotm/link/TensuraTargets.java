package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.error.AbilityTheftAbility;
import de.jakob.lotm.beyonders.abilities.error.handler.TheftHandler;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.network.api.util.Changeable;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.data.TensuraEntityTags;
import io.github.manasmods.tensura.data.TensuraSkillTags;
import io.github.manasmods.tensura.event.TensuraSkillEvents;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lets LOTM abilities that only understand Beyonders act on Tensura beings (mobs or players with Tensura skills
 * but no Beyonder pathway): Ability Theft takes Tensura skills, Spirituality Theft drains magicules, and so on.
 * A Tensura being's strength is read from its EP and turned into an equivalent Sequence for LOTM's checks.
 */
public final class TensuraTargets {
    private static final int THEFT_COLOR = 0x6d32a8;


    /** A non-Beyonder that has Tensura skills worth taking. */
    public static boolean hasTensuraSkills(LivingEntity target) {
        if (target == null || BeyonderData.isBeyonder(target)) return false;
        var storage = SkillAPI.getSkillsFrom(target);
        if (storage == null) return false;
        for (ManasSkillInstance inst : storage.getLearnedSkills()) {
            if (!(inst.getSkill() instanceof LotmAbilitySkill)) return true;
        }
        return false;
    }

    /** A non-Beyonder with a Tensura magicule pool. */
    public static boolean hasMagicules(LivingEntity target) {
        if (target == null || BeyonderData.isBeyonder(target)) return false;
        IExistence ex = TensuraStorages.getExistenceFrom(target);
        return ex != null && ex.getMagicule() > 0;
    }

    /** Tensura EP mapped onto LOTM's Sequence scale (9 = weakest, 0 = strongest). */
    public static int equivalentSequence(LivingEntity target) {
        return Math.min(9, PowerLadder.sequenceOfEp(PowerLadder.ep(target)));
    }

    /** Skills that can be taken: real skills, not temporary, not unplunderable; Ultimate ones only by angels. */
    public static List<ManasSkillInstance> stealableSkills(LivingEntity target, int thiefSeq) {
        List<ManasSkillInstance> out = new ArrayList<>();
        if (target.getType().is(TensuraEntityTags.NO_SKILL_PLUNDER)) return out;
        var storage = SkillAPI.getSkillsFrom(target);
        if (storage == null) return out;
        for (ManasSkillInstance inst : storage.getLearnedSkills()) {
            ManasSkill skill = inst.getSkill();
            if (skill instanceof LotmAbilitySkill) continue;
            if (inst.isTemporarySkill() || inst.getMastery() < 0.0) continue;
            if (inst.is(TensuraSkillTags.NO_PLUNDERING) || !inst.is(TensuraSkillTags.SKILLS)) continue;
            boolean ultimate = inst.is(TensuraSkillTags.ULTIMATE_SKILLS)
                    || (skill instanceof Skill s && s.getType() == Skill.SkillType.ULTIMATE);
            if (ultimate && thiefSeq > BridgeConfig.ULTIMATE_THEFT_MAX_SEQUENCE.get()) continue;
            out.add(inst);
        }
        return out;
    }

    // ---- Ability Theft -------------------------------------------------------------------------

    /**
     * LOTM Ability Theft on a Tensura being. Mobs lose the stolen skills for good and the thief keeps them;
     * a non-Beyonder player keeps theirs (it goes on cooldown) and the thief gets a temporary copy, like LOTM's own theft.
     */
    public static boolean abilityTheft(LivingEntity thief, LivingEntity target, Random random, boolean isLoopHole, Ability skill) {
        if (!(thief.level() instanceof ServerLevel level)) return false;
        int seq = AbilityUtil.getSeqWithArt(thief, skill);
        int targetSeq = equivalentSequence(target);

        List<ManasSkillInstance> pool = stealableSkills(target, seq);
        boolean defenceToTake = BridgeConfig.ERROR_COUNTERS.get()
                && (PathwayCounters.isTensuraBoss(target) || DefenceSeal.hasBarrier(target));
        if (pool.isEmpty() && !defenceToTake) {
            bar(thief, "ability.lotmcraft.ability_theft.no_abilities");
            return false;
        }
        if (AbilityUtil.isTargetSignificantlyStronger(seq, targetSeq)) {
            bar(thief, "tensuralotm.theft.too_strong");
            return false;
        }
        if (!isLoopHole && skill instanceof AbilityTheftAbility) {
            double chance = Math.min(0.95, 0.35 + 0.1 * Math.max(0, targetSeq - seq) + 0.05 * Math.max(0, 9 - seq));
            if (random.nextDouble() > chance) {
                bar(thief, "ability.lotmcraft.ability_theft.not_decrypted");
                return false;
            }
        }

        int count = isLoopHole ? 1 : TheftHandler.getAbilityCountForSequence(seq);
        int tempSeconds = Math.max(1, TheftHandler.getAbilityTheftDisableTicks(seq, targetSeq) / 20);
        int stolen = 0;
        if (BridgeConfig.ERROR_COUNTERS.get()) {
            // Error goes for the defences first: fault field, then barrier, then the defensive skills, most important first.
            if (PathwayCounters.isTensuraBoss(target) || DefenceSeal.hasBarrier(target)) {
                if (PathwayCounters.stealDefence(thief, target, seq, targetSeq)) stolen++;
            }
            List<ManasSkillInstance> defences = new ArrayList<>(pool.stream().filter(DefenceSeal::isDefensive).toList());
            defences.sort(java.util.Comparator.comparingInt(DefenceSeal::priority));
            for (ManasSkillInstance inst : defences) {
                if (stolen >= count) break;
                pool.remove(inst);
                if (takeSkill(thief, target, inst, tempSeconds)) stolen++;
            }
        }
        while (stolen < count && !pool.isEmpty()) {
            ManasSkillInstance inst = pool.remove(random.nextInt(pool.size()));
            if (takeSkill(thief, target, inst, tempSeconds)) stolen++;
        }

        if (stolen == 0) {
            bar(thief, "ability.lotmcraft.ability_theft.no_abilities");
            return false;
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.6f);
        bar(thief, "ability.lotmcraft.ability_theft.success");
        return true;
    }

    /** Moves one Tensura skill from target to thief. Returns true if the thief gained something. */
    public static boolean takeSkill(LivingEntity thief, LivingEntity target, ManasSkillInstance inst, int tempSeconds) {
        return takeSkill(thief, target, inst, target instanceof Player ? tempSeconds : -1, tempSeconds);
    }

    /**
     * @param lent    seconds the thief has it, -1 for good
     * @param missing seconds a player goes without it; a mob never gets it back
     */
    public static boolean takeSkill(LivingEntity thief, LivingEntity target, ManasSkillInstance inst, int lent, int missing) {
        Changeable<ManasSkill> changeable = Changeable.of(inst.getSkill());
        if (TensuraSkillEvents.SKILL_PLUNDER.invoker().plunder(target, thief, false, changeable).isFalse()) return false;
        ManasSkill gained = changeable.get();
        if (gained == null) return false;

        var thiefSkills = SkillAPI.getSkillsFrom(thief);
        if (thiefSkills == null || thiefSkills.getSkill(gained).isPresent()) return false;

        boolean victimIsPlayer = target instanceof Player;
        ManasSkillInstance copy = gained.createDefaultInstance();
        copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        copy.getOrCreateTag().putBoolean(StolenSkills.TAG, true);
        if (!SkillHelper.learnSkill(thief, copy, lent, null)) return false;
        if (thief instanceof net.minecraft.server.level.ServerPlayer sp) StolenSkills.slot(sp, gained);
        com.mcslop.tensuralotm.skill.SkillFx.theft(thief, target);

        if (victimIsPlayer) {
            for (int mode = 0; mode < Math.max(1, inst.getModes()); mode++) inst.setCoolDown(missing, mode);
            inst.markDirty();
        } else {
            var targetSkills = SkillAPI.getSkillsFrom(target);
            if (targetSkills != null) targetSkills.forgetSkill(inst.getSkill());
        }
        if (thief instanceof Player p) {
            p.displayClientMessage(Component.translatable("tensuralotm.theft.gained", gained.getName(), target.getName())
                    .withColor(THEFT_COLOR), false);
        }
        return true;
    }

    // ---- Authority Theft: a Tensura being's "authority" is its highest-tier skill --------------

    public static void authorityTheft(LivingEntity thief, LivingEntity target, Random random, Ability skill) {
        int seq = AbilityUtil.getSeqWithArt(thief, skill);
        int targetSeq = equivalentSequence(target);
        if (AbilityUtil.isTargetSignificantlyStronger(seq, targetSeq) || random.nextDouble() < 0.15) {
            bar(thief, "ability.lotmcraft.steal_authority.resisted");
            return;
        }
        ManasSkillInstance best = null;
        int bestRank = -1;
        for (ManasSkillInstance inst : stealableSkills(target, 0)) { // authority theft may take Ultimates
            int rank = inst.getSkill() instanceof Skill s ? s.getType().ordinal() : 0;
            if (rank > bestRank) {
                best = inst;
                bestRank = rank;
            }
        }
        if (best == null) {
            bar(thief, "ability.lotmcraft.steal_authority.no_authority");
            return;
        }
        int minutes = Math.min(8, 2 + Math.max(0, targetSeq - seq));
        bar(thief, takeSkill(thief, target, best, minutes * 60)
                ? "ability.lotmcraft.ability_theft.success" : "ability.lotmcraft.steal_authority.no_authority");
    }

    // ---- Spirituality Theft -> magicule theft ---------------------------------------------------

    public static void spiritualityTheft(LivingEntity thief, LivingEntity target, Ability skill) {
        IExistence ex = TensuraStorages.getExistenceFrom(target);
        int seq = AbilityUtil.getSeqWithArt(thief, skill);
        int targetSeq = equivalentSequence(target);
        if (ex == null || ex.getMagicule() <= 0 || AbilityUtil.isTargetSignificantlyStronger(seq, targetSeq)) {
            bar(thief, "ability.lotmcraft.conceptual_theft.failed.spirituality");
            return;
        }
        double fraction = Math.min(1.0, TheftHandler.getSeqDifferenceMultiplier(seq, targetSeq) * 2);
        double taken = ex.getMagicule() * fraction;
        ex.setMagicule(ex.getMagicule() - taken);
        ex.markDirty();
        BeyonderData.incrementSpirituality(thief, (float) (taken / BridgeConfig.MAGICULES_PER_SPIRITUALITY.get()));
        bar(thief, "tensuralotm.theft.magicules");
    }

    private static void bar(LivingEntity entity, String key) {
        AbilityUtil.sendActionBar(entity, Component.translatable(key).withColor(THEFT_COLOR));
    }

    private TensuraTargets() {}
}
