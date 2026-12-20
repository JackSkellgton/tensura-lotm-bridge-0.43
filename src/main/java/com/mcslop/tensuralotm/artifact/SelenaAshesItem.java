package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.PowerLadder;
import com.mcslop.tensuralotm.link.SignaturePowers;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Saint Selena's Ashes (LOTM wiki): a Grade 1 Sealed Artifact of the Church of the Evernight Goddess, the shining ashes of a saint in a small box,
 * the core of the seal behind Tingen's Chanis Gate. Dunn Smith took them into the fight with Megose.
 * <p>
 * Use opens the box in your hand: night spreads from it, and out of the night come black threads that bind your enemies where they stand. They
 * hold anything below a saint; stronger beings are only slowed.
 * <p>
 * The downside: the night does not care who opened the box. After a while the threads turn to its holder as well, slow them, then bind them and
 * squeeze. Only closing the box lets them go.
 * <p>
 * Sneak + use, twice, gives it your own heart, as Dunn did. For a minute it is all it ever was: blue grass covers the ground, the fallen stand
 * behind you, nothing but a true god walks out of the threads, everything in them withers, and nothing can kill you, for you no longer have a heart
 * to stop. When the minute is over, you die.
 */
public class SelenaAshesItem extends Item {
    public static final double RADIUS = 16, HEART_RADIUS = 32;
    public static final int HEART_SECONDS = 60;
    private static final int THREADS = 8;
    private static final String OPEN = "tensuralotm_open", NIGHT = "tensuralotm_night", HEART = "tensuralotm_heart_until";
    public static final ResourceKey<DamageType> HEART_GIVEN = ResourceKey.create(Registries.DAMAGE_TYPE, TensuraLotm.id("heart_given"));
    private static final int BLUE = 0x7f9cff;

    public SelenaAshesItem(Properties properties) {
        super(properties);
    }

    // ---- the box ------------------------------------------------------------------------------------------------------------
    public static boolean isOpen(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean(OPEN);
    }

    static void setOpen(ItemStack stack, boolean open) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (open) tag.putBoolean(OPEN, true);
            else tag.remove(OPEN);
        });
    }

    /** The box in this player's hands, or an empty stack. */
    public static ItemStack held(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof SelenaAshesItem) return p.getItemInHand(hand);
        return ItemStack.EMPTY;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        return (sp.isShiftKeyDown() ? offer(sp) : toggle(sp)) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    private static void say(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable("tensuralotm.selena_ashes." + key).withColor(BLUE), true);
    }

    /** Opens the box in hand, or closes it. */
    public static boolean toggle(ServerPlayer sp) {
        ItemStack stack = held(sp);
        if (stack.isEmpty()) {
            say(sp, "in_hand");
            return false;
        }
        if (heartGiven(sp)) return false;                      // it is past closing
        boolean open = !isOpen(stack);
        setOpen(stack, open);
        if (open) {
            sp.level().playSound(null, sp.blockPosition(), ModSounds.ASHES_OPEN.get(), SoundSource.PLAYERS, 1f, 1f);
            say(sp, "opened");
            night(sp);
        } else {
            closed(sp);
            say(sp, "closed");
        }
        return true;
    }

    private static void closed(ServerPlayer sp) {
        ArtifactFx.end(sp, ArtifactFx.Kind.NIGHT);
        ArtifactFx.end(sp, ArtifactFx.Kind.HEART);
        sp.level().playSound(null, sp.blockPosition(), ModSounds.ASHES_CLOSE.get(), SoundSource.PLAYERS, 0.8f, 1f);
    }

    // ---- the night ------------------------------------------------------------------------------------------------------------
    /** One second of the open box. Returns whom its threads hold. */
    public static List<LivingEntity> night(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        boolean heart = heartGiven(p);
        double radius = heart ? HEART_RADIUS : RADIUS;
        List<LivingEntity> foes = UniquenessSkill.foes(p, radius), bound = new ArrayList<>();
        foes.sort(Comparator.comparingDouble(p::distanceToSqr));
        int blows = 0;
        for (LivingEntity t : foes) {
            if (bound.size() >= (heart ? 48 : THREADS)) break;
            int rank = PowerLadder.equivalentSequence(t);
            bind(t, p, rank > (heart ? 0 : 4));
            bound.add(t);
            if (heart) {
                // weaker ones wither in half a minute; an angel loses a third of their life to it
                double share = rank >= 5 ? 0.035 : rank >= 3 ? 0.02 : 0.006;
                SignaturePowers.strike(p, t, (float) Math.max(2, t.getMaxHealth() * share * BridgeConfig.SELENA_HEART_POWER.get()));
                if (blows++ < 4) requiem(level, p, t);
            }
        }
        for (Player other : level.players()) {
            if (other != p && other.distanceTo(p) <= radius && p.canHarmPlayer(other) && !other.isAlliedTo(p)) give(other, p, MobEffects.DARKNESS, 60, 0);
        }
        ArtifactFx.show(p, heart ? ArtifactFx.Kind.HEART : ArtifactFx.Kind.NIGHT, 40, radius, bound);
        if (!bound.isEmpty() && p.tickCount % 60 < 20) {
            LivingEntity t = bound.getFirst();
            level.playSound(null, t.getX(), t.getY(), t.getZ(), ModSounds.ASHES_THREADS.get(), SoundSource.PLAYERS, 0.8f, 0.9f + 0.2f * level.random.nextFloat());
        }
        if (heart) {
            for (LivingEntity a : UniquenessSkill.allies(p, radius)) {
                give(a, p, MobEffects.DAMAGE_RESISTANCE, 60, 1);
                give(a, p, MobEffects.DAMAGE_BOOST, 60, 1);
                if (a.getHealth() < a.getMaxHealth()) a.setHealth(Math.min(a.getMaxHealth(), a.getHealth() + a.getMaxHealth() * 0.03f));
            }
        }
        return bound;
    }

    private static void give(LivingEntity t, LivingEntity from, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int amp) {
        t.addEffect(new MobEffectInstance(effect, ticks, amp, false, false, true), from);
    }

    /** The threads: they hold, or where someone is too strong for them, they drag. */
    private static void bind(LivingEntity t, LivingEntity from, boolean holds) {
        give(t, from, MobEffects.WEAKNESS, 40, holds ? 1 : 0);
        if (!holds) {
            give(t, from, MobEffects.MOVEMENT_SLOWDOWN, 40, 2);
            return;
        }
        give(t, from, ArtifactItems.BLACK_THREADS, 40, 0);
        if (t.isPassenger()) t.stopRiding();
        Vec3 v = t.getDeltaMovement();
        t.setDeltaMovement(0, Math.min(v.y, 0), 0);
        t.hurtMarked = true;
        if (t instanceof Mob m) m.getNavigation().stop();
    }

    /** One of the fallen raises a hand. */
    private static void requiem(ServerLevel level, ServerPlayer p, LivingEntity t) {
        Vec3 look = Vec3.directionFromRotation(0, p.yBodyRot), side = new Vec3(-look.z, 0, look.x);
        Vec3 from = p.position().add(look.scale(-2.2)).add(side.scale(level.random.nextInt(5) * 1.5 - 3)).add(0, 1.5, 0), to = t.getBoundingBox().getCenter();
        int steps = (int) Math.min(40, 2 + from.distanceTo(to) * 1.5);
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(to, i / (double) steps);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.SOUL, to.x, to.y, to.z, 4, 0.3, 0.4, 0.3, 0.03);
    }

    // ---- its price ----------------------------------------------------------------------------------------------------------
    /** Seconds the open box has had its holder. */
    public static int claimed(Player p) {
        return p.getPersistentData().getInt(NIGHT);
    }

    /** One second with the box open in hand, or not: the threads turn to its holder too. */
    public static void claim(ServerPlayer p, boolean open) {
        CompoundTag tag = p.getPersistentData();
        int had = tag.getInt(NIGHT);
        if (had == 0 && !open || open && com.mcslop.tensuralotm.link.LesserPowers.sealed(p)) return;
        boolean kin = BeyonderData.isBeyonder(p) && "darkness".equals(BeyonderData.getPathway(p));          // the night is kinder to its own
        int now = !open ? had - 1 : kin && p.tickCount / 20 % 2 == 0 ? had : had + 1;
        if (now <= 0) tag.remove(NIGHT);
        else tag.putInt(NIGHT, now);
        int first = (int) Math.max(1, BridgeConfig.SELENA_SECONDS.get());
        if (!open || p.isCreative() || BridgeConfig.SELENA_SECONDS.get() <= 0 || now < first) return;
        if (now == first) say(p, "claims");
        give(p, null, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
        give(p, null, MobEffects.DIG_SLOWDOWN, 40, 0);
        if (now < first * 2) return;
        if (now == first * 2 || now % 10 == 0) say(p, "bound");
        give(p, null, ArtifactItems.BLACK_THREADS, 40, 0);
        p.hurt(p.damageSources().magic(), 1 + p.getMaxHealth() * 0.03f);
    }

    // ---- the heart ----------------------------------------------------------------------------------------------------------
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        ASKED.remove(e.getEntity().getUUID());
    }

    public static boolean heartGiven(Player p) {
        return p.getPersistentData().contains(HEART);
    }

    /** Asked for once it warns; asked for again within six seconds it takes the heart. */
    public static boolean offer(ServerPlayer p) {
        ItemStack stack = held(p);
        if (stack.isEmpty()) {
            say(p, "in_hand");
            return false;
        }
        if (heartGiven(p)) return false;
        long now = p.level().getGameTime();
        Long asked = ASKED.put(p.getUUID(), now);
        if (asked == null || now - asked > 120 || now - asked < 5) {
            p.displayClientMessage(Component.translatable("tensuralotm.selena_ashes.sure").withStyle(ChatFormatting.RED), true);
            p.level().playSound(null, p.blockPosition(), ModSounds.ASHES_HEARTBEAT.get(), SoundSource.PLAYERS, 1f, 1f);
            return true;
        }
        ASKED.remove(p.getUUID());
        setOpen(stack, true);
        p.getPersistentData().putLong(HEART, now + HEART_SECONDS * 20L);
        p.removeEffect(ArtifactItems.BLACK_THREADS);
        p.setHealth(p.getMaxHealth());
        ArtifactFx.end(p, ArtifactFx.Kind.NIGHT);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.ASHES_HEART.get(), SoundSource.PLAYERS, 1f, 1f);
        Component told = Component.translatable("tensuralotm.selena_ashes.given", p.getDisplayName()).withColor(BLUE);
        for (ServerPlayer near : p.serverLevel().players()) if (near.distanceTo(p) <= 64) near.sendSystemMessage(told);
        night(p);
        return true;
    }

    /** Nothing kills someone without a heart, until their minute is over. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !heartGiven(p)) return;
        if (e.getSource().is(HEART_GIVEN) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;            // the void, /kill
        e.setCanceled(true);
        p.setHealth(1);
    }

    private static void over(ServerPlayer p) {
        p.getPersistentData().remove(HEART);
        p.getPersistentData().remove(NIGHT);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof SelenaAshesItem) setOpen(s, false);
        }
        closed(p);
        if (p.isCreative()) return;
        p.invulnerableTime = 0;
        p.hurt(new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HEART_GIVEN)), Float.MAX_VALUE);
        if (p.isAlive() && p.getHealth() > 0) {                  // something else caught the blow: the night still takes what was promised
            p.setHealth(0);
            p.die(new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HEART_GIVEN)));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 0 && p.isAlive() && !p.isSpectator()) second(p);
    }

    /** One second of a player who may have the box. */
    public static void second(ServerPlayer p) {
        if (heartGiven(p)) {                                     // it goes on wherever the box is now
            if (p.level().getGameTime() >= p.getPersistentData().getLong(HEART)) {
                over(p);
                return;
            }
            night(p);
            if (p.tickCount % 40 < 20) p.level().playSound(null, p.blockPosition(), ModSounds.ASHES_HEARTBEAT.get(), SoundSource.PLAYERS, 0.5f, 0.8f);
            return;
        }
        ItemStack held = held(p);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {      // put away, it shuts
            ItemStack s = p.getInventory().getItem(i);
            if (s != held && s.getItem() instanceof SelenaAshesItem && isOpen(s)) {
                setOpen(s, false);
                if (held.isEmpty() || !isOpen(held)) closed(p);
            }
        }
        boolean open = isOpen(held);
        if (open) night(p);
        claim(p, open);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        if (!entity.level().isClientSide() && isOpen(stack)) setOpen(stack, false);
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.selena_ashes.grade").withColor(BLUE));
        lines.add(Component.translatable(isOpen(stack) ? "tensuralotm.selena_ashes.is_open" : "tensuralotm.selena_ashes.is_closed")
                .withStyle(isOpen(stack) ? ChatFormatting.BLUE : ChatFormatting.GRAY));
        for (String k : new String[]{"use", "heart"}) lines.add(Component.translatable("tensuralotm.selena_ashes." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.selena_ashes.price").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
