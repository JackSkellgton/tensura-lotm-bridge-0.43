package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.compat.NightmareLink;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/**
 * Death Knell (LOTM wiki): a Grade 2 Sealed Artifact of the Red Priest pathway, an iron black revolver a little longer
 * than an ordinary one, whose powers resemble the Reaper's (Red Priest Sequence 5). Klein bought it for 9000 pounds.
 * <p>
 * With Iron's Arms 'n Artifice installed the gun itself is compat/irons/DeathKnellGun, which fires and reloads the way
 * that mod's revolver does; this class is then only the home of what the two share (modes, lethal marks, the price).
 * Without that mod this is the item: use to fire or reload, sneak + use to change the mode (KnellMode):
 *  - Weakness (spirituality poured, hammer down): finds the target's weak point and the precision to hit it. Aims at
 *    the creature nearest the crosshair, pierces armour, 1.6x damage.
 *  - Lethal (hammer cocked): hits the weakness wherever you shoot, at anything in front of you. A weak creature dies
 *    outright; a strong one (a boss, a player, a heavily armoured beast) falls to three lethal shots, each within
 *    5 seconds of the last.
 *  - Slaughter (doubled spirituality): a shotgun spread of eight weakness pellets; tripled and cocked, a lethal one.
 * Without spirituality to pour (a non-Beyonder, or an empty well) it is only a revolver.
 * Six chambers, loaded with iron nuggets or bullets; Tensura silver nuggets held in the off hand at reload become silver
 * rounds that sear the unholy. A target Arrodes has exposed takes 25% more.
 * <p>
 * The price (its downside): each use of its power leaves a phobia the user never had, for 6 hours - of the dark, of
 * fire, of people, of water, of heights or of filth - and an endless thirst. A Sequence 4 Beyonder (a demigod) suffers
 * it a sixth as long and 90% weaker.
 */
public class DeathKnellItem extends Item {
    public static final int CHAMBERS = 6;
    private static final String ROUNDS = "Rounds", SILVER = "Silver", MODE = "KnellMode";
    public static final ResourceKey<DamageType> KNELL = ResourceKey.create(Registries.DAMAGE_TYPE, TensuraLotm.id("death_knell"));
    public static final ResourceKey<DamageType> SHOT = ResourceKey.create(Registries.DAMAGE_TYPE, TensuraLotm.id("death_knell_shot"));
    private static final ResourceLocation IRONS_BULLET = ResourceLocation.fromNamespaceAndPath("irons_artifice", "bullet");
    private static final ResourceLocation SILVER_NUGGET = ResourceLocation.fromNamespaceAndPath("tensura", "silver_nugget");
    static final String EXPOSED = "tensuralotm_exposed_until";
    private static final String KNELL_COUNT = "tensuralotm_knell", KNELL_AT = "tensuralotm_knell_at";

    public DeathKnellItem(Properties properties) {
        super(properties);
    }

    // ---- state in the stack's custom data ---------------------------------------------------------------------
    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void save(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int rounds(ItemStack stack) {
        return data(stack).getInt(ROUNDS);
    }

    public static KnellMode mode(ItemStack stack) {
        return KnellMode.of(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getString(MODE));
    }

    /** True for the gun in either form (this item, or Iron's). */
    public static boolean isGun(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ArtifactItems.DEATH_KNELL.get());
    }

    /** Cock or lower the hammer: the mode the next shots are fired in. */
    public static void changeMode(ServerPlayer sp, ItemStack stack, KnellMode mode) {
        if (mode(stack) == mode) return;
        setMode(stack, mode);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.8f,
                mode.lethal ? 0.75f : 1.1f + 0.15f * mode.ordinal());
        if (mode.lethal) sp.level().playSound(null, sp.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.25f, 0.5f);
        sp.displayClientMessage(mode.label().copy().withStyle(mode == KnellMode.NORMAL ? ChatFormatting.GRAY : ChatFormatting.RED), true);
    }

    /** True if this being can pour enough spirituality for the mode. */
    public static boolean canPour(LivingEntity e, KnellMode mode) {
        if (mode == KnellMode.NORMAL || !(e instanceof Player p) || !BeyonderData.isBeyonder(p)) return false;
        float max = BeyonderData.getMaxSpirituality(p);
        return max > 0 && (p.getAbilities().instabuild || BeyonderData.getSpirituality(p) >= max * mode.cost);
    }

    /** Pour the spirituality and take the price. Call only after canPour. */
    public static void pour(ServerPlayer sp, KnellMode mode) {
        if (!sp.getAbilities().instabuild) BeyonderData.reduceSpirituality(sp, BeyonderData.getMaxSpirituality(sp) * mode.cost);
        afflict(sp);
    }

    /** For tests and commands: fill the cylinder. */
    public static void load(ItemStack stack, int rounds, int silver) {
        CompoundTag t = data(stack);
        t.putInt(ROUNDS, rounds);
        t.putInt(SILVER, silver);
        save(stack, t);
    }

    public static void setMode(ItemStack stack, KnellMode mode) {
        CompoundTag t = data(stack);
        t.putString(MODE, mode.id());
        save(stack, t);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.consume(stack);
        CompoundTag t = data(stack);
        if (player.isShiftKeyDown()) {
            changeMode(sp, stack, mode(stack).step(1));
            player.getCooldowns().addCooldown(this, 5);
            return InteractionResultHolder.consume(stack);
        }
        if (t.getInt(ROUNDS) <= 0) reload(sp, stack, t);
        else fire(sp, stack, t);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean isRound(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.is(Items.IRON_NUGGET)) return true;
        return BuiltInRegistries.ITEM.getKey(s.getItem()).equals(IRONS_BULLET);
    }

    private static boolean isSilver(ItemStack s) {
        return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(SILVER_NUGGET);
    }

    private void reload(ServerPlayer sp, ItemStack stack, CompoundTag t) {
        int load = 0, silver = 0;
        if (sp.getAbilities().instabuild) {
            load = CHAMBERS;
        } else {
            ItemStack off = sp.getOffhandItem();
            if (isSilver(off)) {
                silver = Math.min(CHAMBERS, off.getCount());
                off.shrink(silver);
                load = silver;
            }
            Inventory inv = sp.getInventory();
            for (int i = 0; i < inv.getContainerSize() && load < CHAMBERS; i++) {
                ItemStack s = inv.getItem(i);
                if (!isRound(s)) continue;
                int n = Math.min(CHAMBERS - load, s.getCount());
                s.shrink(n);
                load += n;
            }
        }
        if (load == 0) {
            sp.displayClientMessage(Component.translatable("tensuralotm.death_knell.empty").withStyle(ChatFormatting.GRAY), true);
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.6f);
            sp.getCooldowns().addCooldown(this, 10);
            return;
        }
        t.putInt(ROUNDS, load);
        t.putInt(SILVER, silver);
        save(stack, t);
        sp.level().playSound(null, sp.blockPosition(), com.mcslop.tensuralotm.ModSounds.RELOAD.get(), SoundSource.PLAYERS, 1f, 1f);
        sp.displayClientMessage(Component.translatable("tensuralotm.death_knell.loaded", load, silver).withStyle(ChatFormatting.GRAY), true);
        sp.getCooldowns().addCooldown(this, 30);
    }

    private void fire(ServerPlayer sp, ItemStack stack, CompoundTag t) {
        ServerLevel level = sp.serverLevel();
        KnellMode mode = mode(stack);
        boolean powered = canPour(sp, mode);
        if (powered) pour(sp, mode);
        int silverLeft = t.getInt(SILVER);
        boolean silver = silverLeft > 0;
        t.putInt(ROUNDS, t.getInt(ROUNDS) - 1);
        if (silver) t.putInt(SILVER, silverLeft - 1);
        save(stack, t);

        float base = BridgeConfig.DEATH_KNELL_DAMAGE.get().floatValue();
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
        Vec3 muzzle = eye.add(look.scale(1.1)).add(right.scale(0.32)).add(0, -0.18, 0);
        level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.04, 0.04, 0.04, 0.02);
        level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.01);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), com.mcslop.tensuralotm.ModSounds.shot(powered ? mode : KnellMode.NORMAL).get(), SoundSource.PLAYERS, 4f,
                0.95f + 0.1f * sp.getRandom().nextFloat());

        if (!powered) {
            Trace tr = trace(sp, eye, look, 64);
            trail(level, muzzle, tr.end, 0.55f, 0.55f, 0.58f);
            if (tr.target != null) strike(sp, tr.target, base, SHOT, silver);
        } else if (mode == KnellMode.WEAKNESS) {
            LivingEntity target = aim(sp, 64, 5);
            Vec3 end = target != null ? weakPoint(target) : trace(sp, eye, look, 64).end;
            trail(level, muzzle, end, 0.62f, 0.05f, 0.05f);
            if (target != null) strike(sp, target, base * mode.damage, KNELL, silver);
        } else if (mode == KnellMode.LETHAL) {
            LivingEntity target = aim(sp, 48, 40);
            if (target == null) {
                Trace tr = trace(sp, eye, look, 64);
                trail(level, muzzle, tr.end, 0.62f, 0.05f, 0.05f);
                if (tr.target != null) lethal(sp, tr.target, base, silver);
            } else {
                trail(level, muzzle, weakPoint(target), 0.45f, 0.0f, 0.02f);
                lethal(sp, target, base, silver);
            }
        } else {
            boolean struck = !mode.lethal;                             // a lethal spread marks its target once
            for (int i = 0; i < mode.pellets; i++) {
                Vec3 dir = jitter(look, sp.getRandom().nextGaussian() * 0.09, sp.getRandom().nextGaussian() * 0.09);
                Trace tr = trace(sp, eye, dir, 40);
                trail(level, muzzle, tr.end, 0.62f, 0.05f, 0.05f);
                if (tr.target == null || !tr.target.isAlive()) continue;
                if (struck) {
                    strike(sp, tr.target, base * mode.damage / mode.pellets, KNELL, silver);
                } else {
                    struck = true;
                    lethal(sp, tr.target, base, silver);
                }
            }
        }
        sp.getCooldowns().addCooldown(this, mode.pellets > 1 && powered ? 24 : 10);
    }

    // ---- hitting --------------------------------------------------------------------------------------------------
    private static DamageSource source(ServerLevel level, ResourceKey<DamageType> key, Entity shooter) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), shooter);
    }

    private static Vec3 weakPoint(LivingEntity e) {
        return new Vec3(e.getX(), e.getEyeY() - 0.1, e.getZ());
    }

    /** True while Arrodes' answer still lays this creature's weakness bare. */
    public static boolean exposed(LivingEntity e) {
        return e.getPersistentData().getLong(EXPOSED) > e.level().getGameTime();
    }

    private static void strike(ServerPlayer sp, LivingEntity target, float damage, ResourceKey<DamageType> type, boolean silver) {
        ServerLevel level = sp.serverLevel();
        if (silver && NightmareLink.unholy(target)) {
            damage *= 1f + BridgeConfig.SILVER_BULLET_DAMAGE.get().floatValue();
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
            level.sendParticles(ParticleTypes.WHITE_SMOKE, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    10, 0.2, 0.3, 0.2, 0.02);
            level.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7f, 1.6f);
        }
        if (exposed(target)) damage *= 1.25f;
        target.invulnerableTime = 0;
        target.hurt(source(level, type, sp), damage);
        Vec3 p = weakPoint(target);
        level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 8, 0.15, 0.15, 0.15, 0.3);
        if (type == KNELL) level.sendParticles(new DustParticleOptions(new Vector3f(0.7f, 0.02f, 0.02f), 1.1f),
                p.x, p.y, p.z, 6, 0.12, 0.12, 0.12, 0.0);
    }

    private static void lethal(ServerPlayer sp, LivingEntity target, float base, boolean silver) {
        strike(sp, target, fatal(sp, target, base * KnellMode.LETHAL.damage), KNELL, silver);
    }

    /**
     * One lethal hit: what it deals, given what it would have dealt. A weak creature dies outright; on a strong one it
     * leaves a mark, and the third within 5 seconds of the last tolls the bell for half its life (a quarter of a boss's).
     */
    public static float fatal(ServerPlayer sp, LivingEntity target, float damage) {
        ServerLevel level = sp.serverLevel();
        boolean boss = LordOfMysteriesSkill.isBoss(target);
        boolean weak = !boss && !(target instanceof Player) && target.getMaxHealth() <= 60 && target.getArmorValue() < 10;
        if (weak) {
            toll(level, target);
            return Math.max(damage, target.getHealth() * 4 + 20);
        }
        CompoundTag pd = target.getPersistentData();
        long now = level.getGameTime();
        int marks = now - pd.getLong(KNELL_AT) <= 100 ? pd.getInt(KNELL_COUNT) + 1 : 1;
        pd.putLong(KNELL_AT, now);
        if (marks >= 3) {
            marks = 0;
            toll(level, target);
            damage = Math.max(damage, target.getMaxHealth() * (boss ? 0.25f : 0.5f));
            sp.displayClientMessage(Component.translatable("tensuralotm.death_knell.tolls").withStyle(ChatFormatting.DARK_RED), true);
        } else {
            sp.displayClientMessage(Component.translatable("tensuralotm.death_knell.mark", marks).withStyle(ChatFormatting.RED), true);
        }
        pd.putInt(KNELL_COUNT, marks);
        return damage;
    }

    public static Vec3 weakPointOf(LivingEntity e) {
        return weakPoint(e);
    }

    private static void toll(ServerLevel level, LivingEntity target) {
        level.playSound(null, target.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 2.5f, 0.5f);
        level.playSound(null, target.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.0f, 0.6f);
        level.sendParticles(new DustParticleOptions(new Vector3f(0.5f, 0.0f, 0.02f), 1.6f),
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 30, 0.4, 0.5, 0.4, 0.0);
    }

    /** The creature nearest the crosshair within a cone, in sight, that is not the shooter's own. */
    public static LivingEntity aim(ServerPlayer sp, double range, double coneDegrees) {
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle();
        double best = Math.cos(Math.toRadians(coneDegrees));
        LivingEntity pick = null;
        for (LivingEntity e : sp.level().getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(range),
                e -> e != sp && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand) && !sp.isAlliedTo(e)
                        && !(e instanceof OwnableEntity o && sp.getUUID().equals(o.getOwnerUUID())))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 1.0e-3) continue;
            double dot = to.scale(1 / dist).dot(look);
            if (dot > best && sp.hasLineOfSight(e)) {
                best = dot;
                pick = e;
            }
        }
        return pick;
    }

    record Trace(Vec3 end, LivingEntity target) {}

    static Trace trace(ServerPlayer sp, Vec3 from, Vec3 dir, double range) {
        Level level = sp.level();
        Vec3 to = from.add(dir.scale(range));
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, sp, from, stop, new AABB(from, stop).inflate(1.0),
                e -> e instanceof LivingEntity && e != sp && e.isAlive() && !e.isSpectator() && e.isPickable());
        if (hit != null && hit.getEntity() instanceof LivingEntity living) return new Trace(hit.getLocation(), living);
        return new Trace(stop, null);
    }

    private static Vec3 jitter(Vec3 look, double yaw, double pitch) {
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();
        return look.add(right.scale(yaw)).add(up.scale(pitch)).normalize();
    }

    private static void trail(ServerLevel level, Vec3 from, Vec3 to, float r, float g, float b) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 0.1) return;
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(r, g, b), 0.6f);
        int n = (int) Math.min(120, len / 0.45);
        for (int i = 1; i <= n; i++) {
            Vec3 p = from.add(d.scale(i / (double) n));
            level.sendParticles(dust, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        CompoundTag t = data(stack);
        lines.add(Component.translatable("tensuralotm.death_knell.grade").withStyle(ChatFormatting.DARK_RED));
        lines.add(Component.translatable("tensuralotm.death_knell.cylinder", t.getInt(ROUNDS), CHAMBERS, t.getInt(SILVER))
                .withStyle(ChatFormatting.GRAY));
        describe(stack, lines);
        for (String k : new String[]{"use", "ammo"}) {
            lines.add(Component.translatable("tensuralotm.death_knell." + k).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** The tooltip lines both forms of the gun share: its mode, what that does, and the price. */
    public static void describe(ItemStack stack, List<Component> lines) {
        KnellMode mode = mode(stack);
        lines.add(Component.translatable("tensuralotm.death_knell.current", mode.label()).withStyle(ChatFormatting.GRAY));
        lines.add(mode.info().copy().withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("tensuralotm.death_knell.keys").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(ArtifactItems.wheelHint());
        lines.add(Component.translatable("tensuralotm.death_knell.price").withStyle(ChatFormatting.DARK_PURPLE));
    }

    /** Ticks the phobia still lasts. */
    public static long phobiaLeft(ServerPlayer p) {
        return phobia(p) == null ? 0 : p.getPersistentData().getLong(UNTIL) - p.level().getGameTime();
    }

    // ---- the price: a phobia and an endless thirst ------------------------------------------------------------------
    enum Phobia { DARK, FIRE, PEOPLE, WATER, HEIGHTS, FILTH }

    private static final String PHOBIA = "tensuralotm_phobia", UNTIL = "tensuralotm_phobia_until", QUENCHED = "tensuralotm_quenched_until";

    private static boolean demigod(ServerPlayer p) {
        return BeyonderData.isBeyonder(p) && BeyonderData.getSequence(p) <= 4;
    }

    public static void afflict(ServerPlayer p) {
        double hours = BridgeConfig.DEATH_KNELL_PHOBIA_HOURS.get();
        if (hours <= 0) return;
        long duration = (long) (hours * 1000 / (demigod(p) ? 6 : 1));
        CompoundTag d = p.getPersistentData();
        long now = p.level().getGameTime();
        if (!d.contains(PHOBIA) || d.getLong(UNTIL) < now) {
            Phobia phobia = Phobia.values()[p.getRandom().nextInt(Phobia.values().length)];
            d.putString(PHOBIA, phobia.name());
            p.sendSystemMessage(Component.translatable("tensuralotm.phobia.gained",
                    Component.translatable("tensuralotm.phobia." + phobia.name().toLowerCase(Locale.ROOT))).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        }
        d.putLong(UNTIL, Math.max(d.getLong(UNTIL), now + duration));
    }

    /** The phobia the player suffers now, or null. */
    public static String phobia(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        return d.contains(PHOBIA) && d.getLong(UNTIL) >= p.level().getGameTime() ? d.getString(PHOBIA) : null;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        CompoundTag d = p.getPersistentData();
        if (!d.contains(PHOBIA)) return;
        long now = p.level().getGameTime();
        if (now > d.getLong(UNTIL)) {
            d.remove(PHOBIA);
            d.remove(UNTIL);
            p.sendSystemMessage(Component.translatable("tensuralotm.phobia.faded").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        if (p.isCreative() || p.isSpectator() || com.mcslop.tensuralotm.link.LesserPowers.sealed(p)) return;
        float k = demigod(p) ? 0.1f : 1f;
        Phobia phobia;
        try {
            phobia = Phobia.valueOf(d.getString(PHOBIA));
        } catch (IllegalArgumentException ex) {
            d.remove(PHOBIA);
            return;
        }
        if (triggered(p, phobia)) {
            if (k >= 1f) {
                switch (phobia) {
                    case DARK -> { effect(p, MobEffects.MOVEMENT_SLOWDOWN, 0); effect(p, MobEffects.WEAKNESS, 0); }
                    case FIRE -> { effect(p, MobEffects.WEAKNESS, 1); effect(p, MobEffects.MOVEMENT_SLOWDOWN, 0); }
                    case PEOPLE -> { effect(p, MobEffects.WEAKNESS, 0); effect(p, MobEffects.DIG_SLOWDOWN, 0); }
                    case WATER -> { effect(p, MobEffects.MOVEMENT_SLOWDOWN, 1); effect(p, MobEffects.DIG_SLOWDOWN, 0); }
                    case HEIGHTS -> { p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0)); effect(p, MobEffects.MOVEMENT_SLOWDOWN, 1); }
                    case FILTH -> { p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0)); effect(p, MobEffects.WEAKNESS, 0); }
                }
                p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.7f, 1.3f);
            }
            if (BeyonderData.isBeyonder(p)) p.getData(ModAttachments.SANITY_COMPONENT).decreaseSanityAndSync(0.004f * k, p);
            if (p.tickCount % 200 == 0) {
                p.displayClientMessage(Component.translatable("tensuralotm.phobia.panic." + phobia.name().toLowerCase(Locale.ROOT))
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
            }
        }
        if (now > d.getLong(QUENCHED)) {
            p.causeFoodExhaustion(0.25f * k);
            if (p.tickCount % 1200 == 0) {
                p.displayClientMessage(Component.translatable("tensuralotm.phobia.thirst").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), true);
            }
        }
    }

    private static void effect(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int amp) {
        p.addEffect(new MobEffectInstance(effect, 50, amp, false, false, true));
    }

    private static boolean triggered(ServerPlayer p, Phobia phobia) {
        Level level = p.level();
        BlockPos pos = p.blockPosition();
        return switch (phobia) {
            case DARK -> level.getMaxLocalRawBrightness(pos) <= 5;
            case FIRE -> {
                if (p.isOnFire() || p.isInLava()) yield true;
                for (BlockPos q : BlockPos.betweenClosed(pos.offset(-3, -2, -3), pos.offset(3, 2, 3))) {
                    BlockState s = level.getBlockState(q);
                    if (s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK)) yield true;
                }
                yield false;
            }
            case PEOPLE -> !level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5),
                    e -> e != p && e.isAlive() && (e instanceof Player || e instanceof Npc)).isEmpty();
            case WATER -> p.isInWaterOrRain();
            case HEIGHTS -> {
                if (p.getAbilities().flying || p.onGround() && !level.getBlockState(pos.below()).isAir()) {
                    // standing at an edge over a drop counts too
                    boolean drop = false;
                    for (BlockPos side : new BlockPos[]{pos.north(), pos.south(), pos.east(), pos.west()}) {
                        boolean air = true;
                        for (int i = 0; i <= 6 && air; i++) air = level.getBlockState(side.below(i)).isAir();
                        drop |= air;
                    }
                    yield drop && !p.getAbilities().flying;
                }
                boolean air = true;
                for (int i = 1; i <= 6 && air; i++) air = level.getBlockState(pos.below(i)).isAir();
                yield air;
            }
            case FILTH -> p.hasEffect(MobEffects.HUNGER) || p.hasEffect(MobEffects.POISON)
                    || !level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6),
                    e -> e.isAlive() && (e.getType().is(EntityTypeTags.UNDEAD) || e instanceof Slime)).isEmpty();
        };
    }

    /** Water, milk and honey quench the thirst for two minutes. */
    @SubscribeEvent
    public static void onDrink(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(PHOBIA)) return;
        ItemStack used = e.getItem();
        PotionContents contents = used.get(DataComponents.POTION_CONTENTS);
        boolean water = used.is(Items.POTION) && contents != null && contents.is(Potions.WATER);
        if (water || used.is(Items.MILK_BUCKET) || used.is(Items.HONEY_BOTTLE)) {
            p.getPersistentData().putLong(QUENCHED, p.level().getGameTime() + 2400);
            p.displayClientMessage(Component.translatable("tensuralotm.phobia.quenched").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
    }
}
