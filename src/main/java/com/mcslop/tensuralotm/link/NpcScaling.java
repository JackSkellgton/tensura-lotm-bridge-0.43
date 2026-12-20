package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.storage.TensuraStorages;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Beyonder NPCs (LOTM's Beyonders that are not players) stand on Tensura's power ladder:
 *  - their health, attack and armour are raised to what a Tensura monster of the same rank has
 *    on the shared power ladder (Sequence 9 ~ a direwolf, 5 ~ the Orc Lord, 4 ~ Ifrit, 3 ~ a Saint like Hinata,
 *    2 and 1 Angels far above her, 0 a True God);
 *  - they learn the Tensura skills of their pathway's Sequences (PathwayKinship), like players do,
 *    and use them in a fight now and then.
 * Tensura's own monsters are left alone.
 */
public final class NpcScaling {
    private static final ResourceLocation HEALTH_ID = TensuraLotm.id("npc_rank_health");
    private static final ResourceLocation DAMAGE_ID = TensuraLotm.id("npc_rank_damage");
    private static final ResourceLocation ARMOR_ID = TensuraLotm.id("npc_rank_armor");
    private static final ResourceLocation TOUGHNESS_ID = TensuraLotm.id("npc_rank_toughness");
    private static final ResourceLocation SPIRIT_ID = TensuraLotm.id("npc_rank_spiritual_health");
    private static final String SCALED_TAG = "tensuralotm_npc_rank_v3"; // v3: pack-balanced damage + spiritual health
    private static final String SKILLS_TAG = "tensuralotm_npc_skills";
    /** On a creature whose strength somebody else has set (the labyrinth): its rank does not count. */
    public static final String MEASURED_TAG = "tensuralotm_measured";

    /**
     * Index = Sequence: max health, attack damage and armour, set by the Tensura monsters standing at the same rank on
     * the shared power ladder (PowerLadder): Seq 9-8 goblins and direwolves, 7-6 daemons, 5 the Orc Lord and the
     * otherworlders, 4 Ifrit / the spirit lords / the Orc Disaster, 3 a Saint like Hinata or Gazel, 2-1 Angels far
     * above any of them (True Demon Lord class), 0 a True God.
     */
    private static final double[] HEALTH = {50000, 12000, 6000, 2000, 600, 250, 130, 70, 45, 30};
    // Damage set by the pack's bosses: Seq 3 hit 80-250 (Carrion, Michael, Feldway), Seq 2 100-400 (Luminous, Gii,
    // Milim), the True Dragons 1.8-3k. A Beyonder NPC stays a little under the bosses of its rank.
    private static final double[] DAMAGE = {1000, 400, 200, 100, 60, 35, 20, 12, 8, 5};
    private static final double[] ARMOR = {30, 30, 28, 24, 18, 14, 10, 7, 4, 2};
    private static final double[] TOUGHNESS = {20, 16, 12, 8, 5, 3, 2, 1, 0, 0};

    public static boolean applies(LivingEntity e) {
        if (e instanceof Player || !(e instanceof Mob) || !BeyonderData.isBeyonder(e) || e.getPersistentData().getBoolean(MEASURED_TAG)) return false;
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return !key.getNamespace().equals("tensura");
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel)) return;
        if ((mob.tickCount + mob.getId()) % 40 != 0) return;
        if (!BridgeConfig.NPC_TENSURA_SCALING.get() || !applies(mob)) return;
        int seq = BeyonderData.getSequence(mob);
        if (seq < 0 || seq > 9) return;
        CompoundTag data = mob.getPersistentData();
        if (data.getInt(SCALED_TAG) != seq + 1) {
            scale(mob, seq);
            data.putInt(SCALED_TAG, seq + 1);
        }
        if (data.getInt(SKILLS_TAG) != seq + 1) {
            teach(mob, seq);
            data.putInt(SKILLS_TAG, seq + 1);
        }
        if (BridgeConfig.NPC_CAST_TENSURA_SKILLS.get()) maybeCast(mob);
    }

    /** Scale and teach at once, for a being that must stand at its rank from its first moment (LostControlEntity). */
    public static void settle(Mob mob, int seq) {
        CompoundTag data = mob.getPersistentData();
        scale(mob, seq);
        data.putInt(SCALED_TAG, seq + 1);
        teach(mob, seq);
        data.putInt(SKILLS_TAG, seq + 1);
    }

    /** Raise health, damage and armour to the rank's level (never lowers what LOTM already gave). */
    public static void scale(LivingEntity e, int seq) {
        double hMul = BridgeConfig.NPC_HEALTH_MULTIPLIER.get();
        double dMul = BridgeConfig.NPC_DAMAGE_MULTIPLIER.get();
        boolean full = e.getHealth() >= e.getMaxHealth() - 0.01f;
        raiseTo(e, Attributes.MAX_HEALTH, HEALTH_ID, HEALTH[seq] * hMul);
        raiseTo(e, Attributes.ATTACK_DAMAGE, DAMAGE_ID, DAMAGE[seq] * dMul);
        raiseTo(e, Attributes.ARMOR, ARMOR_ID, Math.min(30, ARMOR[seq]));
        raiseTo(e, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, TOUGHNESS[seq]);
        raiseTo(e, TensuraAttributes.MAX_SPIRITUAL_HEALTH, SPIRIT_ID, 60 + PowerLadder.spiritualHealthOfSequence(seq, false));
        var existence = TensuraStorages.getExistenceFrom(e);
        if (existence != null) existence.setSpiritualHealth(e.getAttributeValue(TensuraAttributes.MAX_SPIRITUAL_HEALTH));
        if (full || e.getHealth() > e.getMaxHealth()) e.setHealth(e.getMaxHealth());
    }

    private static void raiseTo(LivingEntity e, Holder<Attribute> attribute, ResourceLocation id, double target) {
        AttributeInstance inst = e.getAttribute(attribute);
        if (inst == null) return;
        inst.removeModifier(id);
        double missing = target - inst.getValue();
        if (missing > 0) inst.addPermanentModifier(new AttributeModifier(id, missing, AttributeModifier.Operation.ADD_VALUE));
    }

    /** The Tensura skills of the NPC's pathway, up to its Sequence. */
    public static int teach(LivingEntity e, int seq) {
        var storage = SkillAPI.getSkillsFrom(e);
        if (storage == null) return 0;
        int taught = 0;
        for (PathwayKinship.Reward r : PathwayKinship.rewardsFor(BeyonderData.getPathway(e), seq)) {
            ManasSkill skill = PathwayKinship.skill(r.skill());
            if (skill == null || !PathwayKinship.grantable(skill) || storage.getSkill(skill).isPresent()) continue;
            ManasSkillInstance inst = skill.createDefaultInstance();
            inst.getOrCreateTag().putBoolean("NoMagiculeCost", true);
            inst.getOrCreateTag().putBoolean(SKILLS_TAG, true);
            if (storage.learnSkill(inst, null)) {
                storage.getSkill(skill).ifPresent(i -> {
                    if (i.canBeToggled(e)) i.setToggled(true);
                });
                taught++;
            }
        }
        return taught;
    }

    /** In a fight, now and then use one of its pathway's Tensura skills. */
    private static void maybeCast(Mob mob) {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || mob.distanceTo(target) > 24) return;
        if (ThreadLocalRandom.current().nextInt(3) != 0) return; // about every 6 seconds
        var storage = SkillAPI.getSkillsFrom(mob);
        if (storage == null) return;
        List<ManasSkillInstance> usable = new ArrayList<>();
        for (ManasSkillInstance i : storage.getLearnedSkills()) {
            if (i.getTag() == null || !i.getTag().getBoolean(SKILLS_TAG) || i.canBeToggled(mob)) continue;
            if (i.onCoolDown(0) || !i.canActivateSkill(mob, 0)) continue;
            usable.add(i);
        }
        if (usable.isEmpty()) return;
        ManasSkillInstance pick = usable.get(ThreadLocalRandom.current().nextInt(usable.size()));
        try {
            mob.getLookControl().setLookAt(target, 90, 90);
            mob.lookAt(target, 360, 360);
            pick.onPressed(mob, 0, 0);
            pick.onRelease(mob, 20, 0, 0);
            if (!pick.onCoolDown(0)) pick.setCoolDown(5, 0);
            pick.markDirty();
        } catch (RuntimeException ex) {
            // a skill that only works for players: don't try it again on this NPC
            pick.setCoolDown(600, 0);
            TensuraLotm.LOGGER.debug("NPC {} could not use {}", mob.getName().getString(), pick.getSkillId(), ex);
        }
    }

    private NpcScaling() {}
}
