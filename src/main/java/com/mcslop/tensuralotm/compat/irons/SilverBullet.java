package com.mcslop.tensuralotm.compat.irons;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.compat.NightmareLink;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.corruption.ability.CorruptionDamageBonus;
import de.jakob.lotm.util.BeyonderData;
import io.redspace.irons_artifice.client.particle.ColorTransitionParticleOption;
import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.entity.Bullet;
import io.redspace.irons_artifice.modifier.GunModifier;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.modifier.PostHitEffect;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Consumer;

/**
 * Iron's Arms 'n Artifice: the Silver Bullet modifier, the rounds Klein loaded against evil spirits and corrupted things.
 * Cast from Tensura silver; a silver round hits undead, demons, spirits and Beyonders who are losing themselves to
 * corruption harder, sears them (weakness, a hiss of white smoke) and leaves a pale silver trail. Loaded only when
 * Iron's Arms 'n Artifice is installed.
 */
public final class SilverBullet {
    private SilverBullet() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TensuraLotm.MODID);
    public static final DeferredItem<Item> MODIFIER = ITEMS.register("silver_bullet_modifier",
            () -> new ModifierItem(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON), new Modifier()));

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            ResourceLocation tab = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(e.getTab());
            if (tab != null && tab.getNamespace().equals("irons_artifice")) e.accept(MODIFIER.get());
        });
    }

    /** True if silver bites this being (NightmareLink.unholy). */
    public static boolean unholy(Entity e) {
        return NightmareLink.unholy(e);
    }

    static final class Modifier implements GunModifier {
        @Override
        public void apply(ShotComponentMap map) {
            map.getOrCreate(ShotComponents.POST_HIT_EFFECTS).add(new SilverPostHit());
            map.getOrCreate(ShotComponents.PARTICLE_TRAIL).add(ColorTransitionParticleOption.bulletTrail(0xF4F7FF, 0xA9B4C8));
            map.getOrCreate(ShotComponents.MUZZLE_FLASH).addTint(0xE8EEFF);
        }

        @Override
        public void getDescriptionText(Consumer<Component> out) {
            out.accept(Component.translatable("tensuralotm.modifier.silver_bullet",
                    Math.round(BridgeConfig.SILVER_BULLET_DAMAGE.get() * 100)).withStyle(ChatFormatting.GRAY));
        }
    }

    static final class SilverPostHit implements PostHitEffect {
        @Override
        public void postHit(ServerLevel level, Bullet bullet, HitResult hit, Entity target) {
            if (!(target instanceof LivingEntity living) || !living.isAlive() || !unholy(living)) return;
            float bonus = bullet.resolveDamage() * BridgeConfig.SILVER_BULLET_DAMAGE.get().floatValue();
            if (bonus > 0) {
                living.invulnerableTime = 0;                               // the silver burns in the same wound
                living.hurt(level.damageSources().indirectMagic(bullet, bullet.getOwner()), bonus);
            }
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
            level.sendParticles(ParticleTypes.WHITE_SMOKE, living.getX(), living.getY() + living.getBbHeight() * 0.6,
                    living.getZ(), 12, 0.2, 0.3, 0.2, 0.02);
            level.sendParticles(ParticleTypes.END_ROD, living.getX(), living.getY() + living.getBbHeight() * 0.6,
                    living.getZ(), 6, 0.2, 0.3, 0.2, 0.05);
            level.playSound(null, living.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7f, 1.6f);
        }
    }
}
