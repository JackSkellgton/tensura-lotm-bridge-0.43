package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.fool.PuppeteeringAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Who is being made into a marionette right now, and how long it takes. */
@Mixin(value = PuppeteeringAbility.class, remap = false)
public interface PuppeteeringAccess {
    @Accessor("entitiesBeingManipulated")
    HashMap<UUID, LivingEntity> tensuralotm$single();

    @Accessor("massEntitiesBeingManipulated")
    Map<UUID, Set<UUID>> tensuralotm$mass();

    @Invoker("calculatePuppetTime")
    int tensuralotm$time(LivingEntity caster, LivingEntity target, int multiplier);

    @Invoker("turnIntoMarionette")
    void tensuralotm$turn(LivingEntity target, net.minecraft.world.entity.player.Player player);
}
