package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.compat.CuriosLink;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.link.PowerLadder;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 3-0782, the Mutated Sun Sacred Emblem (LOTM wiki): a Grade 3 Sealed Artifact, a badge of dark gold engraved with the signs of the sun.
 * The Nighthawks carry it against the dead: whatever is within fifteen metres of it is purified, and a ghost lasts about a minute.
 * <p>
 * Use uncovers it or covers it again. Uncovered it works in a hand, in a pocket, worn, or lying on the ground. Undead, demons and evil
 * spirits burn away: weak ones within a minute, stronger ones more slowly. Curses, withering, fear and darkness leave everyone else.
 * <p>
 * The downside: it purifies the mind as well. Who stays in its light too long can only think of the sun: first the words come, then the
 * head turns to the sky by itself, and in the end nothing is left but praise, and they cannot bring themselves to cover it any more. It
 * wears off as slowly as it came. Simple-minded monsters that are not unholy go the same way, only faster: they forget whom they were after.
 */
public class SunEmblemItem extends Item {
    public static final double RADIUS = 15;
    private static final String LIT = "tensuralotm_lit", LIGHTER = "tensuralotm_lighter", WORSHIP = "tensuralotm_worship";
    /** Seconds in its light until a simple mind knows nothing else. */
    public static final int SIMPLE_MIND = 25;
    private static final int GOLD = 0xffd257;
    private static final boolean CURIOS = ModList.get().isLoaded("curios");

    public SunEmblemItem(Properties properties) {
        super(properties);
    }

    // ---- covered or not ---------------------------------------------------------------------------------------------------
    public static boolean isLit(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean(LIT);
    }

    static void setLit(ItemStack stack, boolean lit, LivingEntity by) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(LIT);
            tag.remove(LIGHTER);
            if (!lit) return;
            tag.putBoolean(LIT, true);
            tag.putUUID(LIGHTER, by.getUUID());
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        return toggle(sp, stack) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    /** Uncovers it, or covers it: not for someone it has already won over. */
    public static boolean toggle(ServerPlayer sp, ItemStack stack) {
        if (isLit(stack)) {
            if (worship(sp) >= minutes(3) && !sp.isCreative()) {
                sp.displayClientMessage(Component.translatable("tensuralotm.sun_emblem.cannot").withColor(GOLD), true);
                return false;
            }
            setLit(stack, false, sp);
            ArtifactFx.end(sp, ArtifactFx.Kind.EMBLEM);
            sp.level().playSound(null, sp.blockPosition(), ModSounds.EMBLEM_COVER.get(), SoundSource.PLAYERS, 0.8f, 1f);
            sp.displayClientMessage(Component.translatable("tensuralotm.sun_emblem.covered").withStyle(ChatFormatting.GRAY), true);
        } else {
            setLit(stack, true, sp);
            ArtifactFx.show(sp, ArtifactFx.Kind.EMBLEM, 40, RADIUS, List.of());
            sp.level().playSound(null, sp.blockPosition(), ModSounds.EMBLEM_UNCOVER.get(), SoundSource.PLAYERS, 1f, 1f);
            sp.displayClientMessage(Component.translatable("tensuralotm.sun_emblem.uncovered").withColor(GOLD), true);
        }
        return true;
    }

    /** The emblem this player has: one in a hand first, then an uncovered one, then any, carried or worn. */
    public static ItemStack find(Player p) {
        for (InteractionHand hand : InteractionHand.values()) if (p.getItemInHand(hand).getItem() instanceof SunEmblemItem) return p.getItemInHand(hand);
        ItemStack any = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!(s.getItem() instanceof SunEmblemItem)) continue;
            if (isLit(s)) return s;
            if (any.isEmpty()) any = s;
        }
        ItemStack worn = CURIOS ? CuriosLink.find(p, ArtifactItems.SUN_EMBLEM.get()) : ItemStack.EMPTY;
        return any.isEmpty() || isLit(worn) ? worn : any;
    }

    // ---- its light ----------------------------------------------------------------------------------------------------------
    /** Simple minds in its light: how many seconds, and when last. */
    private static final class Mind {
        int seconds;
        long last;
    }

    private static final Map<UUID, Mind> MINDS = new ConcurrentHashMap<>();
    /** Players who stood in it: when last. */
    private static final Map<UUID, Long> SHONE_ON = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        MINDS.clear();
        SHONE_ON.clear();
    }

    /** What one second of its light does to something unholy. The weak are gone within a minute, whatever they are. */
    public static float burn(LivingEntity t) {
        float flat = BridgeConfig.SUN_EMBLEM_DAMAGE.get().floatValue();
        return flat <= 0 ? 0 : PowerLadder.equivalentSequence(t) >= 7 ? Math.max(flat, t.getMaxHealth() / 45f) : flat;
    }

    /** One second of its light around this place. Returns how many unholy beings it burned. */
    public static int shine(ServerLevel level, Entity from, LivingEntity lighter) {
        Vec3 at = from.position();
        long now = level.getGameTime();
        ServerPlayer owner = lighter instanceof ServerPlayer p ? p : null;
        int burned = 0;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(RADIUS), t -> t.isAlive() && t.position().distanceTo(at) <= RADIUS)) {
            if (NightmareLink.unholy(t) && (t instanceof Enemy || t instanceof Player)) {
                if (t instanceof Player p && (p.isCreative() || p.isSpectator() || owner != null && owner != p && !owner.canHarmPlayer(p))) continue;
                if (lighter != null && lighter != t && (AllyUtil.areAllies(lighter, t) || SubordinateHelper.isAlly(lighter, t))) continue;
                t.invulnerableTime = 0;
                t.hurt(ModDamageTypes.source(level, ModDamageTypes.PURIFICATION, lighter == t ? null : lighter), com.mcslop.tensuralotm.link.PierceLink.holyShare(t, burn(t)));
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1), lighter);
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0), lighter);
                level.sendParticles(ParticleTypes.END_ROD, t.getX(), t.getY(0.6), t.getZ(), 5, t.getBbWidth() * 0.35, t.getBbHeight() * 0.3, t.getBbWidth() * 0.35, 0.03);
                level.sendParticles(ParticleTypes.WHITE_ASH, t.getX(), t.getY(0.8), t.getZ(), 10, t.getBbWidth() * 0.4, t.getBbHeight() * 0.3, t.getBbWidth() * 0.4, 0.02);
                burned++;
                continue;
            }
            cleanse(t);
            if (t instanceof ServerPlayer p) SHONE_ON.put(p.getUUID(), now);
            else if (t instanceof Mob m && t instanceof Enemy && PowerLadder.equivalentSequence(t) >= 7) enlighten(level, m, now);
        }
        if (MINDS.size() > 256) MINDS.values().removeIf(m -> now - m.last > 1200);
        return burned;
    }

    private static void cleanse(LivingEntity t) {
        t.removeEffect(MobEffects.DARKNESS);
        t.removeEffect(MobEffects.WITHER);
        t.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.FEAR));
        t.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.CURSE));
        t.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.INSANITY));
    }

    /** One more second for a simple mind. */
    private static void enlighten(ServerLevel level, Mob m, long now) {
        Mind mind = MINDS.computeIfAbsent(m.getUUID(), k -> new Mind());
        if (now - mind.last > 100) mind.seconds = 0;
        mind.last = now;
        mind.seconds++;
        if (mind.seconds < SIMPLE_MIND) return;
        m.setTarget(null);
        m.getNavigation().stop();
        if (mind.seconds == SIMPLE_MIND || mind.seconds % 5 == 0) {
            level.sendParticles(ParticleTypes.WAX_ON, m.getX(), m.getY() + m.getBbHeight() + 0.3, m.getZ(), 6, 0.25, 0.15, 0.25, 0.5);
        }
    }

    /** Whether this monster thinks of nothing but the sun right now. */
    public static boolean devout(LivingEntity e) {
        Mind mind = MINDS.get(e.getUUID());
        return mind != null && mind.seconds >= SIMPLE_MIND && e.level().getGameTime() - mind.last <= 100;
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() != null && !e.getEntity().level().isClientSide() && devout(e.getEntity())) e.setNewAboutToBeSetTarget(null);
    }

    /** Pain brings it back to its senses. */
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post e) {
        if (e.getNewDamage() > 0 && e.getSource().getEntity() != null && !MINDS.isEmpty()) MINDS.remove(e.getEntity().getUUID());
    }

    // ---- its price ----------------------------------------------------------------------------------------------------------
    public static int worship(Player p) {
        return p.getPersistentData().getInt(WORSHIP);
    }

    /** So many times the configured minutes, in seconds. */
    public static int minutes(int times) {
        return Math.max(1, (int) (BridgeConfig.SUN_EMBLEM_WORSHIP.get() * 60)) * times;
    }

    /** One second in or out of its light. */
    public static void feel(ServerPlayer p, boolean inIt) {
        CompoundTag tag = p.getPersistentData();
        int had = tag.getInt(WORSHIP);
        if (had == 0 && !inIt || inIt && com.mcslop.tensuralotm.link.LesserPowers.sealed(p) || BridgeConfig.SUN_EMBLEM_WORSHIP.get() <= 0) return;
        boolean sun = BeyonderData.isBeyonder(p) && "sun".equals(BeyonderData.getPathway(p));      // they praise it anyway, and know when to stop
        int second = p.tickCount / 20;
        int now = inIt ? Math.min(minutes(4), had + (sun && second % 2 == 0 ? 0 : 1)) : had - 1;
        if (now <= 0) tag.remove(WORSHIP);
        else tag.putInt(WORSHIP, now);
        if (p.isCreative() || now < minutes(1)) return;
        if (now % 15 == 0) p.displayClientMessage(Component.translatable("tensuralotm.sun_emblem.praise." + p.getRandom().nextInt(5)).withColor(GOLD), true);
        if (now < minutes(2)) return;
        if (now % 12 == 0) praise(p);
        if (now % 10 == 0) p.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSyncIgnoreSequence(-0.01f, p);
        if (now < minutes(3)) return;
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 40, 1, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, false, true));
        p.getData(ModAttachments.SANITY_COMPONENT).increaseSanityAndSyncIgnoreSequence(-0.004f, p);
    }

    /** The head turns to the sun by itself, and the mouth says it aloud. */
    private static void praise(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        float angle = level.getTimeOfDay(1) * ((float) Math.PI * 2);                  // 0 at noon, rising towards the west
        boolean day = Math.cos(angle) > 0;
        float yaw = day ? (Math.sin(angle) > 0 ? 90 : -90) : p.getYRot();             // the sun goes from east to west
        float pitch = day ? (float) -Math.toDegrees(Math.asin(Math.cos(angle))) : -80;
        p.connection.teleport(p.getX(), p.getY(), p.getZ(), yaw, pitch);
        Component said = Component.translatable("chat.type.text", p.getDisplayName(), Component.translatable("tensuralotm.sun_emblem.aloud").withColor(GOLD));
        for (ServerPlayer near : level.players()) if (near.distanceTo(p) <= 32) near.sendSystemMessage(said);
        level.playSound(null, p.blockPosition(), ModSounds.EMBLEM_HYMN.get(), SoundSource.PLAYERS, 0.7f, 1f);
    }

    // ---- carried, worn, or left lying -----------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive() || p.isSpectator()) return;
        if (isLit(find(p))) {
            shine(p.serverLevel(), p, p);
            ArtifactFx.show(p, ArtifactFx.Kind.EMBLEM, 40, RADIUS, List.of());
        }
        Long shone = SHONE_ON.get(p.getUUID());
        feel(p, shone != null && p.level().getGameTime() - shone <= 30);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level() instanceof ServerLevel level && isLit(stack)) {
            if (entity.tickCount == 1) entity.setUnlimitedLifetime();
            if (entity.tickCount % 20 == 0) {
                CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                Entity lighter = tag.hasUUID(LIGHTER) ? level.getEntity(tag.getUUID(LIGHTER)) : null;
                shine(level, entity, lighter instanceof LivingEntity l ? l : null);
                ArtifactFx.show(entity, ArtifactFx.Kind.EMBLEM, 40, RADIUS, List.of());
            }
        }
        return false;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isLit(stack) || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.sun_emblem.grade").withColor(GOLD));
        lines.add(Component.translatable(isLit(stack) ? "tensuralotm.sun_emblem.is_lit" : "tensuralotm.sun_emblem.is_covered")
                .withStyle(isLit(stack) ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        for (String k : new String[]{"use", "light"}) lines.add(Component.translatable("tensuralotm.sun_emblem." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.sun_emblem.price").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
