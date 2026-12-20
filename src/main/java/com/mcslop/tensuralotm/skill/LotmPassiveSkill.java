package com.mcslop.tensuralotm.skill;

import de.jakob.lotm.beyonders.abilities.core.PassiveAbility;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbilityHandler;
import de.jakob.lotm.events.BeyonderDataTickHandler;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A LOTMCraft passive (any pathway) shown as a Tensura skill you switch on and off in the
 * skill menu, like Tensura's own toggle skills. It is on when you gain it; switched off, LOTM treats the
 * passive as not yours (PassiveAbility.shouldApplyTo, see PassiveAbilityMixin) and undoes its effects.
 */
public class LotmPassiveSkill extends Skill {
    /** entity -> passive ids it has switched off (server side; rebuilt from the skill storage on sync). */
    private static final Map<UUID, Set<String>> OFF = new ConcurrentHashMap<>();
    /** While set, shouldApplyTo answers as if nothing were switched off (to decide who should have the skill). */
    private static final ThreadLocal<Boolean> IGNORE_SWITCH = ThreadLocal.withInitial(() -> false);

    private final String passiveId;
    @Nullable
    private PassiveAbility passive;

    public LotmPassiveSkill(String passiveId) {
        super(SkillType.UNIQUE);
        this.passiveId = passiveId;
    }

    public String getPassiveId() {
        return passiveId;
    }

    @Nullable
    public PassiveAbility passive() {
        if (passive == null) {
            for (PassiveAbility p : PassiveAbilityHandler.passiveAbilities) if (p.getId().equals(passiveId)) passive = p;
        }
        return passive;
    }

    // ---- Switch state ---------------------------------------------------------------------------

    public static boolean isSwitchedOff(LivingEntity entity, String passiveId) {
        if (IGNORE_SWITCH.get()) return false;
        Set<String> off = OFF.get(entity.getUUID());
        return off != null && off.contains(passiveId);
    }

    /** Would LOTM give this being the passive if it were switched on? */
    public boolean wouldApply(LivingEntity entity) {
        PassiveAbility p = passive();
        if (p == null) return false;
        IGNORE_SWITCH.set(true);
        try {
            return p.shouldApplyTo(entity);
        } finally {
            IGNORE_SWITCH.set(false);
        }
    }

    /** Brings the in-memory switch in line with the skill's toggle (after login, respawn, forgetting...). */
    public void syncSwitch(LivingEntity entity, @Nullable ManasSkillInstance instance) {
        boolean off = instance != null && !instance.isToggled();
        if (off != isSwitchedOffRaw(entity)) setSwitch(entity, !off);
    }

    private boolean isSwitchedOffRaw(LivingEntity entity) {
        Set<String> off = OFF.get(entity.getUUID());
        return off != null && off.contains(passiveId);
    }

    private void setSwitch(LivingEntity entity, boolean on) {
        if (on) {
            Set<String> off = OFF.get(entity.getUUID());
            if (off != null) off.remove(passiveId);
        } else {
            OFF.computeIfAbsent(entity.getUUID(), k -> ConcurrentHashMap.newKeySet()).add(passiveId);
        }
        BeyonderDataTickHandler.invalidateCache(entity);
        PassiveAbility p = passive();
        if (p == null || !(entity.level() instanceof ServerLevel level)) return;
        if (on) {
            if (p.shouldApplyTo(entity)) p.onPassiveAbilityGained(entity, level);
        } else {
            p.onPassiveAbilityRemoved(entity, level);
        }
    }

    public static void forget(UUID entity) {
        OFF.remove(entity);
    }

    // ---- Tensura skill -------------------------------------------------------------------------

    @Override
    public boolean canBeToggled(ManasSkillInstance instance, LivingEntity entity) {
        return true;
    }

    @Override
    public boolean canActivateSkill(ManasSkillInstance instance, LivingEntity entity, int mode) {
        return false;
    }

    @Override
    public void onToggleOn(ManasSkillInstance instance, LivingEntity entity) {
        if (entity.level().isClientSide()) return;
        setSwitch(entity, true);
        if (entity instanceof net.minecraft.server.level.ServerPlayer p) SkillFx.passive(p, true);
    }

    @Override
    public void onToggleOff(ManasSkillInstance instance, LivingEntity entity) {
        if (entity.level().isClientSide()) return;
        setSwitch(entity, false);
        if (entity instanceof net.minecraft.server.level.ServerPlayer p) SkillFx.passive(p, false);
    }

    @Override
    public double getMagiculeCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public double getAuraCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public MutableComponent getName() {
        PassiveAbility p = passive();
        return p != null ? p.getName() : Component.literal(passiveId);
    }

    @Override
    public MutableComponent getColoredName() {
        return getName();
    }

    @Override
    public MutableComponent getSkillDescription() {
        PassiveAbility p = passive();
        MutableComponent base = Component.translatable("tensuralotm.skill.lotm_passive");
        return p != null ? p.getDescription().copy().append("\n").append(base) : base;
    }

    @Override
    public ResourceLocation getSkillIcon() {
        PassiveAbility p = passive();
        return SkillIcons.framed(p != null ? p.getTexture()
                : ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/abilities/passive/" + passiveId + ".png"), "passive", SkillIcons.color(p));
    }
}
