package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.compat.CuriosLink;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.skill.AbilityCast;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.SanityComponent;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Sun Brooch, "Midsummer" (LOTM wiki): a Grade 2 Sealed Artifact of the Sun pathway, a dark golden sunbird. Klein bought it
 * from Isengard Stanton for 2,000 pounds.
 * <p>
 * Held, it casts the spells of a Solar High Priest: Holy Light Summoning, Fire of Light, Cleave of Purification, Holy Oath,
 * Sun Halo and Holy Water. They are LOTMCraft's own abilities, cast at Sequence 7 (AbilityCast); sneak + use or the cycle
 * keys change the spell.
 * <p>
 * Carried anywhere (or worn in its Curios slot) it fills ten metres with pure warmth: undead, demons and evil spirits hunting
 * there take constant damage and are weakened, and horror, darkness and curses do not hold on its bearer.
 * <p>
 * The downside: whoever carries it never knows coolness. The heat is all in the mind, and frays it: sanity no longer heals on its
 * own and drains slowly, faster where it is hot anyway, and no cold place helps. Klein kept it above the gray fog. A being of darkness who picks it up burns.
 */
public class SunBroochItem extends Item {
    public static final int SEQUENCE = 7;
    private static final double RADIUS = 10;
    private static final String SPELL = "tensuralotm_spell";
    private static final int GOLD = 0xffb442;
    private static final boolean CURIOS = ModList.get().isLoaded("curios");

    public enum Spell {
        HOLY_LIGHT("holy_light_summoning_ability"), FIRE_OF_LIGHT("fire_of_light_ability"), CLEAVE("cleave_of_purification_ability"),
        HOLY_OATH("holy_oath_ability"), SUN_HALO("sun_halo_ability"), HOLY_WATER("holy_water_ability");

        public final String ability;

        Spell(String ability) {
            this.ability = ability;
        }

        Component label() {
            return Component.translatable("lotmcraft." + ability);
        }
    }

    public SunBroochItem(Properties properties) {
        super(properties);
    }

    public static Spell spell(ItemStack stack) {
        int i = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getInt(SPELL);
        return Spell.values()[Math.floorMod(i, Spell.values().length)];
    }

    public static void setSpell(ItemStack stack, Spell spell) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(SPELL, spell.ordinal()));
    }

    static void cycle(ServerPlayer sp, ItemStack stack, int step) {
        Spell next = Spell.values()[Math.floorMod(spell(stack).ordinal() + step, Spell.values().length)];
        setSpell(stack, next);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.2f + 0.1f * next.ordinal());
        sp.displayClientMessage(next.label().copy().withColor(GOLD), true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.consume(stack);
        if (player.isShiftKeyDown()) {
            cycle(sp, stack, 1);
            return InteractionResultHolder.consume(stack);
        }
        return cast(sp, hand) ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    /** From the wheel: a brooch in hand is set to the spell; one worn or put away casts it at once. */
    public static boolean choose(ServerPlayer sp, String name) {
        Spell spell;
        try {
            spell = Spell.valueOf(name);
        } catch (IllegalArgumentException e) {
            return false;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = sp.getItemInHand(hand);
            if (!(stack.getItem() instanceof SunBroochItem)) continue;
            cycle(sp, stack, spell.ordinal() - spell(stack).ordinal());
            return true;
        }
        Ability ability = AbilityCast.find(spell.ability);
        return ability != null && !find(sp).isEmpty()
                && AbilityCast.cast(sp, ability, "sun", SEQUENCE, ability instanceof SelectableAbility ? 0 : -1, p -> !find(p).isEmpty());
    }

    /** Casts the chosen spell from this hand. */
    public static boolean cast(ServerPlayer sp, InteractionHand hand) {
        ItemStack stack = sp.getItemInHand(hand);
        Spell spell = spell(stack);
        Ability ability = AbilityCast.find(spell.ability);
        if (ability == null) return false;
        int sub = ability instanceof SelectableAbility ? 0 : -1;
        // the cleave is laid on the weapon in the main hand: with the brooch there, it goes to the other one
        boolean swap = spell == Spell.CLEAVE && hand == InteractionHand.MAIN_HAND;
        ItemStack weapon = sp.getOffhandItem();
        if (swap) sp.getInventory().items.set(sp.getInventory().selected, weapon);
        try {
            return AbilityCast.cast(sp, ability, "sun", SEQUENCE, sub, p -> !find(p).isEmpty());
        } finally {
            if (swap) sp.getInventory().items.set(sp.getInventory().selected, stack);
        }
    }

    /** The brooch this player carries or wears, or an empty stack. */
    public static ItemStack find(Player p) {
        Item brooch = ArtifactItems.SUN_BROOCH.get();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (stack.is(brooch)) return stack;
        }
        return CURIOS ? CuriosLink.find(p, brooch) : ItemStack.EMPTY;
    }

    // ---- the warmth and its price -----------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || p.isSpectator() || !p.isAlive()) return;
        if (find(p).isEmpty()) {
            LAST_SANITY.remove(p.getUUID());
            return;
        }
        warmth(p);
        if (!p.isCreative()) heat(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        LAST_SANITY.remove(e.getEntity().getUUID());
    }

    /** One second of its warmth. Returns how many beings of darkness it burned. */
    public static int warmth(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        p.removeEffect(MobEffects.DARKNESS);
        p.removeEffect(MobEffects.WITHER);
        p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.FEAR));
        p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.CURSE));
        p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.INSANITY));
        int burned = 0;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RADIUS),
                t -> t != p && t.isAlive() && t instanceof Enemy && t.distanceToSqr(p) <= RADIUS * RADIUS)) {
            if (!NightmareLink.unholy(t) || AllyUtil.areAllies(p, t) || SubordinateHelper.isAlly(p, t)) continue;
            float damage = BridgeConfig.SUN_BROOCH_DAMAGE.get().floatValue();
            t.hurt(ModDamageTypes.source(level, ModDamageTypes.PURIFICATION, p), com.mcslop.tensuralotm.link.PierceLink.holyShare(t, damage));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1), p);
            level.sendParticles(ParticleTypes.FLAME, t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 4, t.getBbWidth() * 0.3, t.getBbHeight() * 0.3, t.getBbWidth() * 0.3, 0.01);
            burned++;
        }
        if (p.tickCount % 40 == 0) {                                      // a spark of it, not in its bearer's eyes
            double turn = p.getRandom().nextDouble() * Math.PI * 2;
            level.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(turn) * 1.1, p.getY() + 0.3, p.getZ() + Math.sin(turn) * 1.1, 1, 0.1, 0.1, 0.1, 0.005);
        }
        burn(p);
        return burned;
    }

    /** The mind heals on its own in LOTMCraft, 0.25% a second: not while it burns. */
    private static final float OWN_RECOVERY = 0.003f;
    private static final Map<UUID, Float> LAST_SANITY = new ConcurrentHashMap<>();

    /** One second of its heat. */
    public static void heat(ServerPlayer p) {
        boolean sun = BeyonderData.isBeyonder(p) && "sun".equals(BeyonderData.getPathway(p));
        boolean hot = p.level().dimensionType().ultraWarm() || p.level().getBiome(p.blockPosition()).value().getBaseTemperature() >= 1.5f;
        float loss = BridgeConfig.SUN_BROOCH_HEAT.get().floatValue() / 60f * (sun ? 0.5f : 1f) * (hot ? 2f : 1f);
        if (loss <= 0 || com.mcslop.tensuralotm.link.LesserPowers.sealed(p)) return;
        SanityComponent sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        float gained = sanity.getSanity() - LAST_SANITY.getOrDefault(p.getUUID(), sanity.getSanity());
        if (gained > 0 && gained <= OWN_RECOVERY) loss += gained;
        sanity.increaseSanityAndSyncIgnoreSequence(-loss, p);
        LAST_SANITY.put(p.getUUID(), sanity.getSanity());
        p.causeFoodExhaustion(0.05f);
        if (p.tickCount % 2400 == 0) p.displayClientMessage(Component.translatable("tensuralotm.sun_brooch.hot").withColor(GOLD), true);
    }

    /** Attacks on the mind of someone carrying it ("horror immunity"). */
    public static float steadied(float amount, LivingEntity e) {
        return amount < 0 && e instanceof Player p && !find(p).isEmpty() ? amount * 0.5f : amount;
    }

    /** A bearer who is a being of darkness themself. */
    private static void burn(ServerPlayer p) {
        if (p.isCreative() || p.getHealth() <= 2 || com.mcslop.tensuralotm.link.LesserPowers.sealed(p) || !NightmareLink.bornOfDarkness(p)) return;      // it never quite kills
        p.hurt(p.damageSources().magic(), 1);
        if (p.tickCount % 100 == 0) p.displayClientMessage(Component.translatable("tensuralotm.sun_brooch.burns").withStyle(ChatFormatting.RED), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tensuralotm.sun_brooch.grade").withColor(GOLD));
        lines.add(Component.translatable("tensuralotm.sun_brooch.current", spell(stack).label()).withStyle(ChatFormatting.GRAY));
        for (String k : new String[]{"use", "warmth"}) lines.add(Component.translatable("tensuralotm.sun_brooch." + k).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.useHint());
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.sun_brooch.price").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
