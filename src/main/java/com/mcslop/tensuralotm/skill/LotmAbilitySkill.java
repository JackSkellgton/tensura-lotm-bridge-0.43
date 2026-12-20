package com.mcslop.tensuralotm.skill;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.link.DevouredPowers;
import com.mcslop.tensuralotm.link.ParasiteCompat;
import com.mcslop.tensuralotm.link.ResourceLink;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * A Tensura skill that stands in for one LOTMCraft ability.
 * Tensura's menu, presets and three activation slots treat it like any other skill;
 * pressing it runs the real LOTM ability, which still pays spirituality and applies LOTM's own rules.
 */
public class LotmAbilitySkill extends Skill {
    /** Effectively "until released" for hold-to-cast abilities. */
    private static final int HOLD_LIMIT_TICKS = 20 * 60;

    private final String abilityId;

    /** Abilities whose weakest usable Sequence is this or lower (angels and up) become Ultimate skills. */
    public static final int ULTIMATE_FROM_SEQUENCE = 2;

    public LotmAbilitySkill(String abilityId, SkillType type) {
        super(type);
        this.abilityId = abilityId;
    }

    /** Unique for Sequences 9-3, Ultimate for angel-level (Sequence 2-0) abilities. */
    public static SkillType tierFor(@Nullable Ability ability) {
        if (ability == null) return SkillType.UNIQUE;
        int weakest = ability.lowestSequenceUsable();
        return weakest >= 0 && weakest <= ULTIMATE_FROM_SEQUENCE ? SkillType.ULTIMATE : SkillType.UNIQUE;
    }

    public String getAbilityId() {
        return abilityId;
    }

    @Nullable
    public Ability ability() {
        return LOTMCraft.abilityHandler == null ? null : LOTMCraft.abilityHandler.getById(abilityId);
    }

    // ---- Presentation -------------------------------------------------------------------------

    @Override
    public MutableComponent getName() {
        Ability a = ability();
        return a != null ? a.getName() : Component.literal(abilityId);
    }

    @Override
    public MutableComponent getColoredName() {
        Ability a = ability();
        if (a == null) return getName();
        return a.getNameFormatted().copy();
    }

    @Override
    public MutableComponent getSkillDescription() {
        Ability a = ability();
        Component desc = a != null ? a.getDescription() : null;
        MutableComponent base = Component.translatable("tensuralotm.skill.lotm_origin");
        return desc != null ? desc.copy().append("\n").append(base) : base;
    }

    @Override
    public ResourceLocation getSkillIcon() {
        Ability a = ability();
        ResourceLocation plain = a != null ? a.getTextureLocation()
                : ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/abilities/" + abilityId + ".png");
        return SkillIcons.framed(plain, getType() == SkillType.ULTIMATE ? "ultimate" : "unique", SkillIcons.color(a));
    }

    // ---- Modes = LOTM sub-abilities ------------------------------------------------------------

    private String[] subNames() {
        return ability() instanceof SelectableAbility s ? s.getAbilityNamesCopy() : new String[0];
    }

    @Override
    public int getModes(ManasSkillInstance instance) {
        return Math.max(1, subNames().length);
    }

    @Override
    public int nextMode(LivingEntity entity, ManasSkillInstance instance, int mode, boolean reverse) {
        int n = getModes(instance);
        if (n <= 1) return 0;
        return Math.floorMod(mode + (reverse ? -1 : 1), n);
    }

    @Override
    public String getModeId(ManasSkillInstance instance, int mode) {
        String[] names = subNames();
        return names.length == 0 ? "default" : names[Math.floorMod(mode, names.length)];
    }

    @Override
    public Component getModeName(ManasSkillInstance instance, int mode) {
        String[] names = subNames();
        if (names.length == 0) return getName();
        return Component.translatable(names[Math.floorMod(mode, names.length)]);
    }

    // ---- Costs: LOTM charges spirituality itself, so Tensura charges nothing -------------------

    @Override
    public double getMagiculeCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public double getAuraCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public boolean canBeToggled(ManasSkillInstance instance, LivingEntity entity) {
        return false;
    }

    @Override
    public boolean canActivateSkill(ManasSkillInstance instance, LivingEntity entity, int mode) {
        Ability a = ability();
        if (a == null || !a.hasAbility(entity, false) && !DevouredPowers.isDevoured(instance)) return false;
        // Parasitizing puts the player in spectator mode, which Tensura always refuses; LOTM itself decides
        // what may be cast from inside a host (e.g. leaving it), so let the cast through to LOTM.
        if (entity.isSpectator() && ParasiteCompat.isAway(entity)) return true;
        return super.canActivateSkill(instance, entity, mode);
    }

    @Override
    public boolean canInteractSkill(ManasSkillInstance instance, LivingEntity entity) {
        if (entity.isSpectator() && ParasiteCompat.isAway(entity)) return true;
        return super.canInteractSkill(instance, entity);
    }

    // ---- Activation ----------------------------------------------------------------------------

    private int subIndex(int mode) {
        String[] names = subNames();
        return names.length == 0 ? -1 : Math.floorMod(mode, names.length);
    }

    private boolean isHoldCast(LivingEntity entity, int mode) {
        Ability a = ability();
        return a != null && a.getHoldTime(entity, subIndex(mode)) > 0;
    }

    @Override
    public int getMaxHeldTime(ManasSkillInstance instance, LivingEntity entity) {
        Ability a = ability();
        return a != null && a.isHoldable ? HOLD_LIMIT_TICKS : super.getMaxHeldTime(instance, entity);
    }

    @Override
    public void onPressed(ManasSkillInstance instance, LivingEntity entity, int keyNumber, int mode) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        Ability a = ability();
        if (a == null || isHoldCast(entity, mode)) return; // hold-casts fire on release
        // "Use stolen" opened LOTM's stolen-ability wheel: the held key must not open it again behind the screen
        if (entity instanceof net.minecraft.server.level.ServerPlayer sp
                && sp.containerMenu instanceof de.jakob.lotm.gui.custom.copied_ability_wheel.CopiedAbilityWheelMenu) return;

        int sub = subIndex(mode);
        // devoured from a characteristic, not the player's own: it works as from a sealed artifact
        if (DevouredPowers.isDevoured(instance) && !a.hasAbility(entity, false)
                && entity instanceof net.minecraft.server.level.ServerPlayer eater) {
            if (DevouredPowers.cast(eater, instance, a, sub)) mirrorCooldown(instance, entity, mode);
            return;
        }
        if (sub >= 0 && a instanceof SelectableAbility s) s.addSubAbilityOverride(entity, sub);

        ResourceLink.coverSpiritualityShortfall(entity, a, level);
        a.useAbility(level, entity);
        mirrorCooldown(instance, entity, mode);
    }

    @Override
    public boolean onHeld(ManasSkillInstance instance, LivingEntity entity, int heldTicks, int mode) {
        if (!(entity.level() instanceof ServerLevel level) || !isHoldCast(entity, mode)) {
            return super.onHeld(instance, entity, heldTicks, mode);
        }
        Ability a = ability();
        int sub = subIndex(mode);
        int needed = a.getHoldTime(entity, sub);
        a.onHolding(level, entity, sub, Math.min(heldTicks, needed), needed);
        return true;
    }

    @Override
    public void onRelease(ManasSkillInstance instance, LivingEntity entity, int heldTicks, int keyNumber, int mode) {
        if (!(entity.level() instanceof ServerLevel level) || !isHoldCast(entity, mode)) {
            super.onRelease(instance, entity, heldTicks, keyNumber, mode);
            return;
        }
        Ability a = ability();
        int sub = subIndex(mode);
        if (sub >= 0 && a instanceof SelectableAbility s) s.addSubAbilityOverride(entity, sub);
        int needed = a.getHoldTime(entity, sub);
        ResourceLink.coverSpiritualityShortfall(entity, a, level);
        a.onRelease(level, entity, sub, Math.min(heldTicks, needed), needed);
        mirrorCooldown(instance, entity, mode);
    }

    /** Show LOTM's cooldown on Tensura's slot (ManasCore counts cooldowns in seconds). */
    private void mirrorCooldown(ManasSkillInstance instance, LivingEntity entity, int mode) {
        if (!BridgeConfig.MIRROR_COOLDOWNS.get()) return;
        int ticks = entity.getData(ModAttachments.COOLDOWN_COMPONENT).getRemainingCooldown(abilityId);
        if (ticks > 0) {
            instance.setCoolDown((ticks + 19) / 20, mode);
            instance.markDirty();
        }
    }
}
