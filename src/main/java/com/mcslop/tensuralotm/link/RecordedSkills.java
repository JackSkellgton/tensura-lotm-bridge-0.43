package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.data.TensuraSkillTags;
import io.github.manasmods.tensura.ability.SkillHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Door's Recording and Replicating take Tensura's skills too. A recorded skill works three times, a replicated one for an hour
 * as often as you like; both are cast from Tensura's slots and cost what they cost anyone.
 */
public final class RecordedSkills {
    private RecordedSkills() {}

    /** On the skill: how often it still works, plus one. */
    public static final String TAG = "tensuralotm_recorded";
    private static final int SECOND = 20, BOOK = 5 * SECOND, REPEAT = 2 * SECOND, USES = 3, RECORDED_FOR = 1200, REPLICATED_FOR = 3600;
    private static final double RECORD_RADIUS = 15, REPLICATE_RADIUS = 20;
    /** Who has the book open -> until when. */
    private static final Map<UUID, Long> OPEN = new HashMap<>();
    private static final Map<String, Long> SEEN = new HashMap<>();
    private static final Map<UUID, Map<ResourceLocation, Integer>> STUDIED = new HashMap<>();

    private static Component text(String key, Object... args) {
        return Component.translatable("tensuralotm.recorded." + key, args).withColor(SkillFx.color("door"));
    }

    @SubscribeEvent
    public static void onUsed(AbilityUsedEvent event) {
        if (event.getAbility() != null && event.getAbility().getId().equals("recording_ability") && event.getEntity() instanceof ServerPlayer p && BridgeConfig.RECORD_SKILLS.get()) {
            OPEN.put(p.getUUID(), SignaturePowers.now() + BOOK);
        }
    }

    /** Somebody used a skill of Tensura's. */
    public static void witnessed(ServerLevel level, LivingEntity user, ManasSkillInstance i) {
        if (!BridgeConfig.RECORD_SKILLS.get() || i.getSkill() instanceof LotmAbilitySkill || !i.getSkillId().getNamespace().equals("tensura")) return;
        long now = SignaturePowers.now();
        Long before = SEEN.put(user.getUUID() + i.getSkillId().toString(), now);
        if (before != null && now - before < REPEAT) return;
        if (SEEN.size() > 2000) SEEN.values().removeIf(t -> now - t > REPEAT);
        for (ServerPlayer p : List.copyOf(level.players())) {
            if (p == user || !p.isAlive()) continue;
            double far = p.distanceTo(user);
            if (far <= RECORD_RADIUS && OPEN.getOrDefault(p.getUUID(), -1L) >= now) record(p, i);
            else if (far <= REPLICATE_RADIUS && LOTMCraft.abilityHandler.getById("replicating_ability") instanceof ToggleAbility t && t.isActiveForEntity(p)) study(p, i);
        }
    }

    private static boolean knows(ServerPlayer p, ManasSkillInstance i) {
        var skills = SkillAPI.getSkillsFrom(p);
        return skills == null || skills.getSkill(i.getSkill()).isPresent();
    }

    /** 0: Common skills and magic, 1: Extra, 2: Unique, 3: Ultimate. */
    public static int grade(ManasSkillInstance i) {
        return i.is(TensuraSkillTags.ULTIMATE_SKILLS) ? 3 : i.is(TensuraSkillTags.UNIQUE_SKILLS) ? 2 : i.is(TensuraSkillTags.EXTRA_SKILLS) ? 1 : 0;
    }

    private static boolean closed(ManasSkillInstance i) {
        return i.is(TensuraSkillTags.NO_PLUNDERING) || i.is(TensuraSkillTags.MAGIC) && !i.is(TensuraSkillTags.COPIABLE_MAGIC) || i.getTag() != null && i.getTag().getInt(TAG) > 0;
    }

    private static void record(ServerPlayer p, ManasSkillInstance i) {
        if (knows(p, i)) return;                                                                              // the book waits for something new
        OPEN.remove(p.getUUID());
        int weakest = switch (grade(i)) {
            case 3 -> 2;
            case 2 -> 5;
            default -> 6;
        };
        String answer = null;
        if (closed(i)) answer = "closed";
        else if (BeyonderData.getSequence(p) > weakest) answer = "too_great";
        else if (p.getRandom().nextBoolean()) answer = "failed";                                             // as likely as with LOTMCraft's own abilities
        if (answer != null) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.7f, 1);
            p.sendSystemMessage(text(answer, i.getSkill().getName()));
            return;
        }
        if (take(p, i, USES + 1, RECORDED_FOR)) p.sendSystemMessage(text("recorded", i.getSkill().getName(), USES));
    }

    private static void study(ServerPlayer p, ManasSkillInstance i) {
        if (knows(p, i) || closed(i)) return;
        int sequence = BeyonderData.getSequence(p);
        if (grade(i) == 3 && sequence > 1) return;
        int needed = Math.max(1, new int[]{2, 4, 8, 15}[grade(i)] - 3 * (2 - Math.min(2, sequence)));
        int seen = STUDIED.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).merge(i.getSkillId(), 1, Integer::sum);
        if (seen < needed) {
            AbilityUtil.sendActionBar(p, text("studying", i.getSkill().getName(), seen, needed));
            return;
        }
        STUDIED.get(p.getUUID()).remove(i.getSkillId());
        if (take(p, i, 0, REPLICATED_FOR)) p.sendSystemMessage(text("replicated", i.getSkill().getName()));
    }

    /** @param uses how often it works plus one, 0 for as often as you like */
    public static boolean take(ServerPlayer p, ManasSkillInstance seen, int uses, int seconds) {
        ManasSkillInstance copy = seen.getSkill().createDefaultInstance();
        copy.setMastery(0);
        copy.getOrCreateTag().putBoolean("NoMagiculeCost", true);
        if (uses > 0) copy.getOrCreateTag().putInt(TAG, uses);
        if (!SkillHelper.learnSkill(p, copy, seconds, null)) return false;
        p.serverLevel().sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY(0.8), p.getZ(), 50, 0.4, 0.5, 0.4, 0.2);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1, 1.3f);
        StolenSkills.slot(p, seen.getSkill(), "tensuralotm.recorded");
        return true;
    }

    /** Asked by SkillCastLink: true if the pages of this recorded skill are used up. */
    static boolean usedUp(ManasSkillInstance i) {
        return i.getTag() != null && i.getTag().getInt(TAG) == 1;
    }

    /** One page less. */
    static void spend(LivingEntity e, ManasSkillInstance i) {
        if (i.getTag() == null || i.getTag().getInt(TAG) <= 1) return;
        int left = i.getTag().getInt(TAG) - 1;
        i.getOrCreateTag().putInt(TAG, left);
        i.markDirty();
        if (left > 1) {
            AbilityUtil.sendActionBar(e, text("left", i.getSkill().getName(), left - 1));
            return;
        }
        AbilityUtil.sendActionBar(e, text("used_up", i.getSkill().getName()));
        SignaturePowers.later(BOOK, () -> {                                                                   // not at once: it may still be held
            var skills = SkillAPI.getSkillsFrom(e);
            if (skills != null && skills.getSkill(i.getSkill()).filter(RecordedSkills::usedUp).isPresent()) skills.forgetSkill(i.getSkill());
        });
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        var skills = SkillAPI.getSkillsFrom(event.getEntity());                                              // left the game right after the last page
        if (skills == null) return;
        for (ManasSkillInstance i : List.copyOf(skills.getLearnedSkills())) if (usedUp(i)) skills.forgetSkill(i.getSkill());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        OPEN.clear();
        SEEN.clear();
        STUDIED.clear();
    }
}
