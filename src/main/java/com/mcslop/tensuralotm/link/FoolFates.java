package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.AbilityCooldownComponent;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent;
import de.jakob.lotm.beyonders.abilities.error.StealConnectionAbility;
import de.jakob.lotm.beyonders.abilities.fool.PuppeteeringAbility;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import de.jakob.lotm.entity.custom.AvatarEntity;
import de.jakob.lotm.events.custom.TargetEntityEvent;
import de.jakob.lotm.events.custom.TargetLocationEvent;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the Miracle Invoker and the Attendant of Mysteries do (Fool, Sequence 2 and 1): wishes on others, a hall out of
 * history, fate that jams, threads in food, a realm behind a curtain, a path whose end is its start. The entries of the
 * ability menu are in {@link FoolAbilities}. One rule holds as in {@link FoolStage}: the weaker feel all of it, equals
 * and betters half, a boss a quarter.
 */
public final class FoolFates {
    private FoolFates() {}

    private static final int SECOND = 20;
    private static final String FOOL = "fool", FAR = "wished_away", BARE = "stripped_of_blessings", EATING = "eats_threads";

    private static final Map<UUID, Float> BEFORE = new HashMap<>();

    /** There was nobody to cast it on: it costs nothing. (LOTMCraft takes the price before it asks.) */
    static void nothingDone(ServerPlayer p, Ability ability) {
        Float before = BEFORE.remove(p.getUUID());
        float now = BeyonderData.getSpirituality(p);
        if (before != null && before > now) BeyonderData.incrementSpirituality(p, before - now);
        p.getData(ModAttachments.COOLDOWN_COMPONENT).setCooldown(ability.getId(), SECOND);
        AbilityCooldownComponent.syncToClient(p);
    }

    /** Remembers what they had before one of ours is paid for. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPay(AbilityUseEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && (event.getAbility() instanceof FoolAbilities.Fates || event.getAbility() instanceof FoolingForms)) BEFORE.put(p.getUUID(), BeyonderData.getSpirituality(p));
    }

    private static long now() {
        return SignaturePowers.now();
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.fool." + key, args).withColor(SkillFx.color(FOOL)));
    }

    public static boolean boss(LivingEntity e) {
        return PathwayCounters.isTensuraBoss(e) || e.getType().is(Tags.EntityTypes.BOSSES);
    }

    private static int lasts(LivingEntity e, ServerPlayer p, int ticks) {
        return (int) (boss(e) ? ticks / 4 : FoolStage.fooledFor(e, p, ticks));
    }

    @Nullable
    private static ServerPlayer player(ServerLevel level, UUID id) {
        return level.getServer().getPlayerList().getPlayer(id);
    }

    /** Against whom the owner's powers work: whoever is not on their side. */
    private static boolean against(ServerLevel level, UUID owner, LivingEntity e) {
        ServerPlayer p = player(level, owner);
        return p != null && e != p && !Allegiance.sameSide(p, e) && !(e instanceof Player other && (other.isSpectator() || !p.canHarmPlayer(other)));
    }

    /** A place where this one can stand, at this height or near it. */
    @Nullable
    private static Vec3 standing(ServerLevel level, LivingEntity e, double x, double y, double z) {
        for (int k = 0; k < 18; k++) {
            Vec3 spot = new Vec3(x, Math.floor(y) + (k % 2 == 0 ? k / 2 : -(k + 1) / 2) + 0.02, z);
            if (level.noCollision(e.getDimensions(e.getPose()).makeBoundingBox(spot)) && level.getBlockState(BlockPos.containing(spot).below()).blocksMotion()) return spot;
        }
        return null;
    }

    // ---- Sequence 2: a wish on a target --------------------------------------------------------------------------------------------------
    public static final int AWAY = 0, SMALL = 1, STRIP = 2, GRANT = 3;
    private static final int STOCK = 9, AT_ONCE = 3;
    private static final String WISHES = "tensuralotm_granted_wishes", DAY = "tensuralotm_wish_day";
    private static final ResourceLocation SHRUNK = TensuraLotm.id("wished_small");
    private static final Map<Holder<Attribute>, Double> SMALLNESS = Map.of(Attributes.SCALE, -0.6, Attributes.ATTACK_DAMAGE, -0.6, Attributes.MOVEMENT_SPEED, -0.2);

    private record Little(LivingEntity who, long until) {}

    private static final Map<UUID, Little> LITTLE = new HashMap<>();

    /** Wishes granted to others, which make the next ones for oneself stronger. */
    public static int granted(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(WISHES);
    }

    private static void setGranted(Player p, int n) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt(WISHES, Math.clamp(n, 0, STOCK));
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    /** Somebody's prayer was answered. */
    static void heard(ServerPlayer p) {
        if (BridgeConfig.FOOL_PATHWAY.get() && BeyonderData.getPathway(p).equals(FOOL) && BeyonderData.getSequence(p) <= 2) setGranted(p, granted(p) + 1);
    }

    public static boolean wish(ServerPlayer p, int form) {
        if (form == GRANT) return grant(p);
        LivingEntity t = SignaturePowers.target(p, null);
        if (t == null || Allegiance.sameSide(p, t)) {
            say(p, "wish.nobody");
            return false;
        }
        int spent = Math.min(AT_ONCE, granted(p));
        setGranted(p, granted(p) - spent);
        int whole = (30 + 10 * Math.max(0, 2 - FoolStage.sequence(p))) * SECOND, ticks = (int) (lasts(t, p, whole) * (1 + 0.25 * spent));
        PowerLooks.on(t, PowerLooks.Kind.WISH, 90, 1);
        p.serverLevel().playSound(null, t.blockPosition(), ModSounds.MIRACLE_STAR.get(), SoundSource.PLAYERS, 1.5f, 1.1f);
        int kind = boss(t) ? STRIP : form;                                              // a boss can only be stripped
        SignaturePowers.later(24, () -> {                                               // when the star is down
            if (!t.isAlive() || !(t.level() instanceof ServerLevel)) return;
            switch (kind) {
                case AWAY -> away(p, t, 96.0 * ticks / whole);
                case SMALL -> small(p, t, ticks);
                default -> strip(p, t, ticks);
            }
        });
        if (kind != form) say(p, "wish.boss", t.getName());
        return true;
    }

    /** Puts them down somewhere else. @return whether there was a place */
    public static boolean away(ServerPlayer p, LivingEntity t, double far) {
        ServerLevel level = (ServerLevel) t.level();
        double turn = t.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < 12; i++) {
            double a = turn + i * 2.4, x = t.getX() + Math.cos(a) * far, z = t.getZ() + Math.sin(a) * far;
            BlockPos column = BlockPos.containing(x, t.getY(), z);
            if (!level.getWorldBorder().isWithinBounds(column)) continue;
            level.getChunk(column);
            Vec3 at = standing(level, t, x, level.dimensionType().hasCeiling() ? t.getY() : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()), z);
            if (at == null) continue;
            PowerLooks.mist(t);
            t.stopRiding();
            SignaturePowers.mark(FAR, t, p, 10 * SECOND, 0);
            if (t instanceof Mob m) MarionetteLink.clearTarget(m);
            t.teleportTo(level, at.x, at.y, at.z, Set.of(), t.getYRot(), t.getXRot());
            t.resetFallDistance();
            say(p, "wish.away", t.getName(), Math.round(far));
            return true;
        }
        say(p, "wish.nowhere");
        return false;
    }

    public static void small(ServerPlayer p, LivingEntity t, int ticks) {
        grow(t);
        SMALLNESS.forEach((what, by) -> {
            AttributeInstance a = t.getAttribute(what);
            if (a != null) a.addTransientModifier(new AttributeModifier(SHRUNK, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        });
        LITTLE.put(t.getUUID(), new Little(t, now() + ticks));
        PowerLooks.mist(t);
        t.level().playSound(null, t.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 1, 1.4f);
        say(p, "wish.small", t.getName(), ticks / SECOND);
    }

    private static void grow(LivingEntity t) {
        LITTLE.remove(t.getUUID());
        for (Holder<Attribute> what : SMALLNESS.keySet()) {
            AttributeInstance a = t.getAttribute(what);
            if (a != null) a.removeModifier(SHRUNK);
        }
    }

    public static void strip(ServerPlayer p, LivingEntity t, int ticks) {
        int n = 0;
        for (MobEffectInstance i : List.copyOf(t.getActiveEffects())) if (i.getEffect().value().isBeneficial() && t.removeEffect(i.getEffect())) n++;
        t.setAbsorptionAmount(0);
        DefenceSeal.breakBarriers(t);
        DefenceSeal.sealAll(t, ticks);
        SignaturePowers.mark(BARE, t, p, ticks, 0);
        com.mcslop.tensuralotm.skill.SkillFx.shattered((ServerLevel) t.level(), t);
        t.level().playSound(null, t.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1, 1.3f);
        say(p, "wish.strip", t.getName(), n, ticks / SECOND);
    }

    /** Somebody else's wish comes true, once a day for each of them: they are made whole, and a villager's wares are back. */
    public static boolean grant(ServerPlayer p) {
        LivingEntity t = AbilityUtil.getTargetEntity(p, 8, 1.5f, true, true);
        if (t == null || t == p || !t.isAlive() || !(t instanceof AbstractVillager) && !Allegiance.sameSide(p, t) || MarionetteUtils.isMarionette(t)) {
            say(p, "wish.whose");
            return false;
        }
        long day = p.server.overworld().getDayTime() / 24000 + 1;
        CompoundTag data = t.getPersistentData();
        if (data.getLong(DAY) == day) {
            say(p, "wish.today", t.getName());
            return false;
        }
        data.putLong(DAY, day);
        for (MobEffectInstance i : List.copyOf(t.getActiveEffects())) if (!i.getEffect().value().isBeneficial()) t.removeEffect(i.getEffect());
        t.setHealth(t.getMaxHealth());
        UniquenessSkill.effect(t, MobEffects.REGENERATION, 20 * SECOND, 1);
        UniquenessSkill.effect(t, MobEffects.LUCK, 600 * SECOND, 1);
        ServerLevel level = p.serverLevel();
        if (t instanceof Villager v) {
            v.restock();
            level.onReputationEvent(ReputationEventType.TRADE, p, v);
        }
        setGranted(p, granted(p) + 1);
        PowerLooks.blessed(t);
        level.playSound(null, t.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 1.2f);
        say(p, "wish.granted", t.getName(), granted(p));
        return true;
    }

    // ---- Sequence 2: fate jams -------------------------------------------------------------------------------------------------------------
    private static final class Jam {
        private final long until;
        private final float chance;
        private int tries;
        private long last = -1000;
        private boolean failed;

        private Jam(long until, float chance, int tries) {
            this.until = until;
            this.chance = chance;
            this.tries = tries;
        }
    }

    private static final Map<UUID, Jam> JAMMED = new HashMap<>();
    /** What somebody does at one go is one try. */
    private static final int ONE_GO = 15;

    /** The one you look at, and the weaker ones right beside it. @return how many */
    public static int jam(ServerPlayer p) {
        LivingEntity t = SignaturePowers.target(p, null);
        if (t == null || Allegiance.sameSide(p, t)) {
            say(p, "jam.nobody");
            return 0;
        }
        List<LivingEntity> all = new ArrayList<>(List.of(t));
        for (LivingEntity e : UniquenessSkill.foes(p, 64))
            if (e != t && all.size() < 6 && e.distanceTo(t) < 6 && !Allegiance.sameSide(p, e) && PowerLadder.rank(e) < PowerLadder.rank(p)) all.add(e);
        all.forEach(e -> jam(p, e));
        p.serverLevel().playSound(null, t.blockPosition(), ModSounds.FATE_JAM.get(), SoundSource.PLAYERS, 1.5f, 1);
        say(p, all.size() == 1 ? "jam.one" : "jam.many", t.getName(), all.size() - 1);
        return all.size();
    }

    private static void jam(ServerPlayer p, LivingEntity e) {
        int ticks = lasts(e, p, 20 * SECOND);
        JAMMED.put(e.getUUID(), new Jam(now() + ticks, boss(e) ? 0.5f : ticks >= 20 * SECOND ? 0.85f : 0.7f, 3 + Math.max(0, 2 - FoolStage.sequence(p))));
        PowerLooks.on(e, PowerLooks.Kind.JAMMED, ticks, 1);
    }

    /** They try something. @return whether it comes to nothing */
    public static boolean jams(LivingEntity e) {
        Jam j = JAMMED.isEmpty() ? null : JAMMED.get(e.getUUID());
        if (j == null || j.until < now()) return false;
        if (now() - j.last < ONE_GO) return j.failed;
        if (j.tries <= 0) return false;
        j.last = now();
        j.tries--;
        j.failed = e.getRandom().nextFloat() < j.chance;
        if (j.tries <= 0) PowerLooks.on(e, PowerLooks.Kind.JAMMED, 0, 1);
        if (!j.failed || !(e.level() instanceof ServerLevel level)) return false;
        PowerLooks.mist(level, e.getBoundingBox().getCenter(), 0.7);
        level.playSound(null, e.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 1, 0.7f);
        if (e instanceof Player) say(e, "jam.failed");
        return true;
    }

    public static boolean isJammed(LivingEntity e) {
        Jam j = JAMMED.get(e.getUUID());
        return j != null && j.until >= now() && j.tries > 0;
    }

    // ---- Sequence 2: a scene from history -----------------------------------------------------------------------------------------------------
    /** A round place in which one Fool's rule holds. */
    private record Place(ServerLevel level, Vec3 middle, double radius, UUID owner, long since, long until) {
        private boolean has(Entity e) {
            return e.level() == level && has(e.position());
        }

        private boolean has(Vec3 at) {
            return Math.abs(at.y - middle.y) < radius && at.subtract(middle).horizontalDistanceSqr() < radius * radius;
        }
    }

    public static final double HALL_RADIUS = 14, REALM_RADIUS = 20;
    private static final Map<UUID, Place> HALLS = new HashMap<>(), REALMS = new HashMap<>();

    public static void hall(ServerPlayer p) {
        int ticks = (30 + 5 * Math.max(0, 2 - FoolStage.sequence(p))) * SECOND;
        Place old = HALLS.remove(p.getUUID());
        if (old != null) PowerLooks.at(old.level, old.middle, PowerLooks.Kind.HALL, 0, 0, HALL_RADIUS);
        Place h = new Place(p.serverLevel(), p.position(), HALL_RADIUS, p.getUUID(), now(), now() + ticks);
        HALLS.put(p.getUUID(), h);
        PowerLooks.at(h.level, h.middle, PowerLooks.Kind.HALL, ticks, 0, HALL_RADIUS);
        h.level.playSound(null, p.blockPosition(), ModSounds.HALL_RISES.get(), SoundSource.PLAYERS, 2.5f, 1);
        say(p, "hall");
    }

    @Nullable
    private static Place place(Map<UUID, Place> all, LivingEntity e) {
        if (all.isEmpty()) return null;
        for (Place h : all.values()) if (h.until >= now() && h.has(e) && against(h.level, h.owner, e)) return h;
        return null;
    }

    /** In somebody else's history nobody knows their way: does what they cast go astray? */
    public static boolean astray(LivingEntity e) {
        Place h = place(HALLS, e);
        ServerPlayer p = h == null ? null : player(h.level, h.owner);
        if (p == null) return false;
        float chance = boss(e) ? 0.2f : PowerLadder.rank(e) >= PowerLadder.rank(p) ? 0.4f : 0.65f;
        return e.getRandom().nextFloat() < chance;
    }

    private static Vec3 elsewhere(LivingEntity e, Vec3 meant) {
        double a = e.getRandom().nextDouble() * Math.PI * 2, far = 6 + e.getRandom().nextDouble() * 6;
        return meant.add(Math.cos(a) * far, 0, Math.sin(a) * far);
    }

    /** Asked when one of Tensura's skills is pressed. */
    static boolean fails(LivingEntity e, ManasSkillInstance i, int mode) {
        if (JAMMED.isEmpty() && HALLS.isEmpty() || i.getSkill() instanceof LotmAbilitySkill || mode >= i.getModes() || i.onCoolDown(mode) || !i.canActivateSkill(e, mode)) return false;
        boolean jammed = jams(e);
        if (!jammed && !astray(e)) return false;
        if (!jammed) say(e, "hall.astray");
        i.setCoolDown(Math.max(i.getCoolDown(mode), 3), mode);
        i.markDirty();
        return true;
    }

    // ---- Sequence 1: the Realm of Mysteries -----------------------------------------------------------------------------------------------------
    public static void realm(ServerPlayer p) {
        int ticks = (45 + 15 * Math.max(0, 1 - FoolStage.sequence(p))) * SECOND;
        Place old = REALMS.remove(p.getUUID());
        if (old != null) PowerLooks.curtain(old.level, old.middle, 0, 0, REALM_RADIUS, List.of());
        Place r = new Place(p.serverLevel(), p.position(), REALM_RADIUS, p.getUUID(), now(), now() + ticks);
        REALMS.put(p.getUUID(), r);
        curtain(p, r);
        part();
        r.level.playSound(null, p.blockPosition(), ModSounds.CURTAIN_FALLS.get(), SoundSource.PLAYERS, 2.5f, 1);
        say(p, "realm");
    }

    /** The curtain is there for everyone but its owner and theirs. */
    private static void curtain(ServerPlayer p, Place r) {
        int age = (int) (now() - r.since);
        List<Integer> see = new ArrayList<>();
        for (ServerPlayer other : r.level.players()) if (other == p || Allegiance.sameSide(p, other)) see.add(other.getId());
        PowerLooks.curtain(r.level, r.middle, (int) (r.until - now()), age, REALM_RADIUS, see);
    }

    /** Is there a curtain between these two that this one cannot see through? */
    public static boolean parted(LivingEntity eyes, LivingEntity other) {
        if (REALMS.isEmpty()) return false;
        for (Place r : REALMS.values()) if (r.until >= now() && eyes.level() == r.level && r.has(eyes) != r.has(other) && against(r.level, r.owner, eyes)) return true;
        return false;
    }

    private static void part() {
        for (Place r : REALMS.values())
            for (Mob m : r.level.getEntitiesOfClass(Mob.class, AABB.ofSize(r.middle, 2 * r.radius + 64, 2 * r.radius + 64, 2 * r.radius + 64), m -> m.getTarget() != null))
                if (parted(m, m.getTarget())) MarionetteLink.clearTarget(m);
    }

    private static final Set<MobSpawnType> MEANT = Set.of(MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND, MobSpawnType.BUCKET, MobSpawnType.DISPENSER);

    /** Whoever is called by somebody inside does not find the way in. A boss that becomes another is no helper. */
    private static void turnAway(Mob m) {
        if (!m.isAlive() || m instanceof AvatarEntity || m.getSpawnType() != null && MEANT.contains(m.getSpawnType())) return;
        Place r = place(REALMS, m);
        if (r == null || boss(m) || MarionetteUtils.isMarionette(m)) return;
        boolean called = r.level.getEntitiesOfClass(Mob.class, AABB.ofSize(r.middle, 2 * r.radius, 2 * r.radius, 2 * r.radius),
                e -> e != m && e.isAlive() && e.tickCount > 10 && r.has(e) && against(r.level, r.owner, e)).stream().findAny().isPresent();
        if (!called) return;
        PowerLooks.mist(m);
        m.discard();
    }

    // ---- Sequence 1: the endless path ---------------------------------------------------------------------------------------------------------------
    /** The way out is joined to the way in, every this many blocks. Whole blocks, so that the ground under one's feet fits together. */
    public static final int LOOP = 12;
    /** Enemies this near to where it was laid are caught, then and later. Whoever gets further than this in one leap has left it. */
    private static final int CATCHES = 14, LEAP = 64;
    /** From this many rounds on they are tired, and from this many worn out. */
    private static final int TIRED = 4, WORN = 9;

    private static final class Walker {
        /** The middle of the stretch they cannot leave. */
        private Vec3 middle;
        private long until;
        private int rounds;

        private Walker(Vec3 middle, long until) {
            this.middle = middle;
            this.until = until;
        }
    }

    private static final class Path {
        private final ServerLevel level;
        private final Vec3 start;
        private final UUID owner;
        private final long since = now(), until;
        private final Map<UUID, Walker> walkers = new HashMap<>();

        private Path(ServerLevel level, Vec3 start, UUID owner, long until) {
            this.level = level;
            this.start = start;
            this.owner = owner;
            this.until = until;
        }
    }

    private static final Map<UUID, Path> PATHS = new HashMap<>();

    /**
     * Everyone against you around whoever you look at walks it. Nothing tells them so: for them the world around stops loading, the others
     * stutter, and however far they run they stay where they are (client/EndlessPathView). @return how many are caught already
     */
    public static int path(ServerPlayer p) {
        end(PATHS.remove(p.getUUID()));
        LivingEntity t = SignaturePowers.target(p, null);
        Vec3 from = t != null ? t.position() : p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(CATCHES * 0.6));
        int ticks = (30 + 10 * Math.max(0, 1 - FoolStage.sequence(p))) * SECOND;
        Path one = new Path(p.serverLevel(), from, p.getUUID(), now() + ticks);
        PATHS.put(p.getUUID(), one);
        gather(p, one);
        p.playNotifySound(ModSounds.PATH_LOOPS.get(), SoundSource.PLAYERS, 0.8f, 1);                // only you hear it
        say(p, "path", one.walkers.size());
        return one.walkers.size();
    }

    private static void end(@Nullable Path one) {
        if (one != null) for (UUID id : List.copyOf(one.walkers.keySet())) if (one.level.getEntity(id) instanceof LivingEntity e) free(one, e);
    }

    private static void free(Path one, LivingEntity e) {
        Walker w = one.walkers.get(e.getUUID());
        if (w == null || w.until <= 0) return;
        w.until = 0;                                                                          // kept, so that the same road does not catch them again
        PowerLooks.road(e, player(one.level, one.owner), 0, 0, 0);
    }

    private static void gather(ServerPlayer p, Path one) {
        for (LivingEntity e : one.level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(one.start, 2 * CATCHES, 2 * CATCHES, 2 * CATCHES), e -> e.position().distanceTo(one.start) < CATCHES)) {
            if (one.walkers.containsKey(e.getUUID()) || !e.isAlive() || e.isSpectator() || e instanceof AvatarEntity || walks(e) || !against(one.level, p.getUUID(), e)) continue;
            int left = (int) (one.until - now());
            Walker w = new Walker(e.position(), now() + Math.min(left, lasts(e, p, (int) (one.until - one.since))));
            one.walkers.put(e.getUUID(), w);
            PowerLooks.road(e, p, (int) (w.until - now()), 0, 0);
        }
    }

    /** How far outside the stretch this is, in whole rounds. */
    private static double round(double off) {
        return Math.abs(off) <= LOOP / 2.0 ? 0 : Math.round(off / LOOP) * (double) LOOP;
    }

    private static void walk(Path one) {
        ServerPlayer p = player(one.level, one.owner);
        if (p == null) return;
        if (now() % 5 == 0) gather(p, one);
        for (Map.Entry<UUID, Walker> entry : one.walkers.entrySet()) {
            Walker w = entry.getValue();
            if (w.until < now()) continue;
            if (!(one.level.getEntity(entry.getKey()) instanceof LivingEntity e) || !e.isAlive()) {
                w.until = 0;
                continue;
            }
            if (e.onGround()) w.middle = new Vec3(w.middle.x, e.getY(), w.middle.z);                     // up and down hill, but not away into the sky
            Vec3 off = e.position().subtract(w.middle);
            double x = round(off.x), y = round(off.y), z = round(off.z);
            if (x == 0 && y == 0 && z == 0) continue;
            if (off.horizontalDistance() > LEAP) {                                              // a leap through space that is longer than the road
                free(one, e);
                continue;
            }
            if (back(one.level, e, e.position().subtract(x, y, z), w.middle)) lap(p, one, e, w);
        }
        for (Projectile shot : one.level.getEntitiesOfClass(Projectile.class, AABB.ofSize(one.start, 4 * CATCHES, 4 * CATCHES, 4 * CATCHES))) {
            Walker w = shot.getOwner() == null ? null : one.walkers.get(shot.getOwner().getUUID());
            if (w == null || w.until < now()) continue;
            Vec3 off = shot.position().subtract(w.middle);                                       // what flies out in front comes in from behind
            double x = round(off.x), z = round(off.z);
            if (x == 0 && z == 0 || off.horizontalDistance() > LEAP) continue;
            shot.setPos(shot.position().subtract(x, 0, z));
            shot.xo -= x;
            shot.zo -= z;
            shot.xOld -= x;
            shot.zOld -= z;
        }
    }

    /** A step back that is not felt: they keep their pace and where they look. Only where the ground does not fit does it jolt. */
    private static boolean back(ServerLevel level, LivingEntity e, Vec3 to, Vec3 middle) {
        boolean fits = level.noCollision(e.getDimensions(e.getPose()).makeBoundingBox(to)) && (!e.onGround() || level.getBlockState(BlockPos.containing(to).below()).blocksMotion());
        Vec3 at = fits ? to : standing(level, e, to.x, to.y, to.z);
        if (at == null) at = standing(level, e, middle.x, middle.y, middle.z);
        if (at == null) return false;
        if (e instanceof ServerPlayer walker && walker.connection != null) {
            walker.connection.teleport(at.x, at.y, at.z, walker.getYRot(), walker.getXRot(), java.util.EnumSet.allOf(net.minecraft.world.entity.RelativeMovement.class));
            return true;
        }
        Vec3 pace = e.getDeltaMovement();
        e.teleportTo(at.x, at.y, at.z);
        e.setDeltaMovement(pace);
        return true;
    }

    /** Once round again. It wears them out. */
    private static void lap(ServerPlayer p, Path one, LivingEntity e, Walker w) {
        w.rounds++;
        if (e instanceof Player walker && BeyonderData.isBeyonder(e)) BeyonderData.setSpirituality(e, Math.max(0, BeyonderData.getSpirituality(e) - BeyonderData.getMaxSpirituality(walker) * 0.015f));
        if (w.rounds >= TIRED) {
            int worn = w.rounds >= WORN ? 1 : 0;
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6 * SECOND, worn, false, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 6 * SECOND, worn, false, false, true));
        }
        if (w.rounds == WORN) say(e, "path.again");                                            // only now does it dawn on them
        PowerLooks.road(e, p, (int) (w.until - now()), (int) Math.max(1, now() - one.since), w.rounds);
    }

    @Nullable
    private static Walker walker(LivingEntity e) {
        if (PATHS.isEmpty()) return null;
        for (Path one : PATHS.values()) {
            Walker w = one.walkers.get(e.getUUID());
            if (w != null && w.until >= now() && one.level == e.level()) return w;
        }
        return null;
    }

    public static boolean walks(LivingEntity e) {
        return walker(e) != null;
    }

    /** Can this one not get at that one, because the way there leads back? */
    public static boolean outOfReach(LivingEntity by, LivingEntity on) {
        Walker w = walker(by);
        return w != null && on.position().subtract(w.middle).horizontalDistance() > LOOP + on.getBbWidth();
    }

    // ---- Sequence 1: threads in food ------------------------------------------------------------------------------------------------------------------
    private static final String THREADS = "tensuralotm_threads";
    private static final int HELPING = 8, PUPPETS = 250;
    private static final List<ItemEntity> BAIT = new ArrayList<>();

    /** Whose threads are in it, or null. */
    @Nullable
    public static UUID threadsOf(ItemStack food) {
        CustomData data = food.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(THREADS)) return null;
        CompoundTag tag = data.copyTag();
        return tag.hasUUID(THREADS) ? tag.getUUID(THREADS) : null;
    }

    public static boolean lace(ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        if (!held.has(DataComponents.FOOD) || threadsOf(held) != null) {
            say(p, "threads.no_food");
            return false;
        }
        ItemStack food = held.split(HELPING);
        CustomData.update(DataComponents.CUSTOM_DATA, food, tag -> tag.putUUID(THREADS, p.getUUID()));
        if (held.isEmpty()) p.setItemInHand(InteractionHand.MAIN_HAND, food);
        else if (!p.getInventory().add(food)) p.drop(food, false);
        ServerLevel level = p.serverLevel();
        Vec3 hand = p.getEyePosition().add(p.getLookAngle().scale(0.7)).subtract(0, 0.4, 0);
        level.playSound(null, p.blockPosition(), ModSounds.GRAFT_THREAD.get(), SoundSource.PLAYERS, 0.5f, 1.5f);
        say(p, "threads.laced");
        return true;
    }

    private static boolean canEat(ServerPlayer owner, LivingEntity e) {
        return e.isAlive() && e != owner && !(e instanceof AbstractGolem) && !(e instanceof AvatarEntity) && !e.getType().is(EntityTypeTags.UNDEAD) && !MarionetteUtils.isMarionette(e)
                && !SignaturePowers.isMarked(EATING, e) && against((ServerLevel) e.level(), owner.getUUID(), e);
    }

    /** Orcs are always hungry: they come from further off, and in the middle of a fight. */
    private static double appetite(Mob m) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(m.getType());
        return id.getNamespace().equals("tensura") && id.getPath().startsWith("orc") ? 24 : m.getTarget() == null ? 12 : 0;
    }

    private static void feed() {
        BAIT.removeIf(Entity::isRemoved);
        for (ItemEntity bait : List.copyOf(BAIT)) {
            UUID whose = threadsOf(bait.getItem());
            ServerPlayer p = whose == null ? null : player((ServerLevel) bait.level(), whose);
            if (p == null || bait.tickCount < 10) continue;
            bait.level().getEntitiesOfClass(Mob.class, bait.getBoundingBox().inflate(24), m -> !m.isNoAi() && bait.distanceTo(m) < appetite(m) && canEat(p, m)).stream()
                    .min(Comparator.comparingDouble(bait::distanceToSqr)).ifPresent(m -> {
                        if (bait.distanceTo(m) > 1.2 + m.getBbWidth()) {
                            m.getNavigation().moveTo(bait, 1.2);
                            return;
                        }
                        swallow(p, m, bait.getItem());
                        ItemStack left = bait.getItem().copy();
                        left.shrink(1);
                        if (left.isEmpty()) bait.discard();
                        else bait.setItem(left);
                    });
        }
    }

    /** The weaker are yours when it is down. An equal or a player feels the threads close slowly, and a boss only chokes on them. */
    public static void swallow(ServerPlayer p, LivingEntity e, ItemStack food) {
        ServerLevel level = (ServerLevel) e.level();
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food.copyWithCount(1)), e.getX(), e.getEyeY(), e.getZ(), 12, 0.2, 0.1, 0.2, 0.05);
        level.playSound(null, e.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 1, 0.9f);
        SignaturePowers.mark(EATING, e, p, 3 * SECOND, 0);
        PowerLooks.on(e, PowerLooks.Kind.THREAD, 2 * SECOND, 1);
        if (boss(e)) {
            jam(p, e);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10 * SECOND, 2));
            say(p, "threads.chokes", e.getName());
        } else if (e instanceof Player || PowerLadder.rank(e) >= PowerLadder.rank(p)) {
            if (LOTMCraft.abilityHandler.getById("puppeteering_ability") instanceof PuppeteeringAbility threads) threads.executeMassPuppeteering(level, p, Map.of(e, 20 * SECOND));
            say(p, "threads.close", e.getName());
        } else SignaturePowers.later(2 * SECOND, () -> {
            if (!e.isAlive() || player(level, p.getUUID()) == null || StealConnectionAbility.isThreadImmune(e)) return;
            if (p.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).getMarionettes().size() >= PUPPETS) {
                say(p, "threads.full");
                return;
            }
            if (!MarionetteUtils.turnEntityIntoMarionette(e, p)) return;
            e.setHealth(e.getMaxHealth());
            level.playSound(null, e.blockPosition(), ModSounds.PUPPET_THREADS.get(), SoundSource.PLAYERS, 1, 1);
            say(p, "threads.yours", e.getName());
        });
    }

    @SubscribeEvent
    public static void onEaten(LivingEntityUseItemEvent.Finish event) {
        LivingEntity e = event.getEntity();
        UUID whose = e.level().isClientSide() ? null : threadsOf(event.getItem());
        ServerPlayer p = whose == null ? null : player((ServerLevel) e.level(), whose);
        if (p != null && canEat(p, e)) swallow(p, e, event.getItem());
    }

    /** Offered by hand. */
    @SubscribeEvent
    public static void onOffer(PlayerInteractEvent.EntityInteract event) {
        ItemStack food = event.getItemStack();
        UUID whose = event.getLevel().isClientSide() || !(event.getTarget() instanceof Mob) ? null : threadsOf(food);
        ServerPlayer p = whose == null ? null : player((ServerLevel) event.getLevel(), whose);
        if (p == null || !canEat(p, (Mob) event.getTarget())) return;
        swallow(p, (Mob) event.getTarget(), food);
        if (!event.getEntity().getAbilities().instabuild) food.shrink(1);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    // ---- events -------------------------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onUse(AbilityUseEvent event) {
        LivingEntity e = event.getEntity();
        if (e != null && !e.level().isClientSide() && jams(e)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAim(TargetLocationEvent event) {
        LivingEntity e = event.getSourceEntity();
        if (HALLS.isEmpty() || e == null || e.level().isClientSide() || event.getTargetLocation() == null || !astray(e)) return;
        event.setTargetLocation(elsewhere(e, event.getTargetLocation()));
        say(e, "hall.astray");
    }

    @SubscribeEvent
    public static void onAimAt(TargetEntityEvent event) {
        LivingEntity e = event.getSourceEntity(), t = event.getTargetEntity();
        if (e == null || t == null || e.level().isClientSide()) return;
        if (parted(e, t) || outOfReach(e, t)) event.setTargetEntity(null);
        else if (!HALLS.isEmpty() && astray(e)) {
            Place h = place(HALLS, e);
            event.setTargetEntity(h == null ? null : h.level.getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(HALL_RADIUS), o -> o != e && o != t && o.isAlive() && against(h.level, h.owner, o))
                    .stream().findAny().orElse(null));
            say(e, "hall.astray");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity on = event.getEntity();
        if (on.level().isClientSide() || !(event.getSource().getEntity() instanceof LivingEntity by) || by == on) return;
        if (!LITTLE.isEmpty() && LITTLE.containsKey(by.getUUID()) && FoolingForms.isSkill(event.getSource(), by)) event.setAmount(event.getAmount() * 0.4f);      // a blow is weaker already
        boolean skill = !HALLS.isEmpty() && !(by instanceof Player) && !(event.getSource().getDirectEntity() instanceof Projectile) && FoolingForms.isSkill(event.getSource(), by);
        if (!outOfReach(by, on) && !jams(by) && !(skill && astray(by))) return;
        event.setCanceled(true);
        PowerLooks.mist((ServerLevel) on.level(), on.getBoundingBox().getCenter(), 0.6);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity(), next = event.getNewAboutToBeSetTarget();
        if (next == null || mob.level().isClientSide()) return;
        if (next.getUUID().equals(SignaturePowers.markedBy(FAR, mob)) || parted(mob, next)) event.setNewAboutToBeSetTarget(null);
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance() != null && !event.getEntity().level().isClientSide() && event.getEffectInstance().getEffect().value().isBeneficial()
                && SignaturePowers.isMarked(BARE, event.getEntity())) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.isCanceled()) return;
        Entity e = event.getEntity();
        if (e instanceof ItemEntity item && threadsOf(item.getItem()) != null) BAIT.add(item);
        if (event.loadedFromDisk()) return;
        if (e instanceof Mob m && !REALMS.isEmpty()) SignaturePowers.later(2, () -> turnAway(m));
        if (e instanceof Projectile shot && !HALLS.isEmpty()) SignaturePowers.later(1, () -> {
            if (shot.isRemoved() || !(shot.getOwner() instanceof LivingEntity by) || !astray(by)) return;
            float turn = (float) Math.toRadians((40 + by.getRandom().nextInt(100)) * (by.getRandom().nextBoolean() ? 1 : -1));
            shot.setDeltaMovement(shot.getDeltaMovement().yRot(turn));
            shot.hurtMarked = true;
        });
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = now();
        if (!PATHS.isEmpty()) {
            PATHS.values().removeIf(one -> {
                if (one.until >= now && player(one.level, one.owner) != null) return false;
                end(one);
                return true;
            });
            for (Path one : PATHS.values()) walk(one);
        }
        if (now % 10 != 0) return;
        if (!BAIT.isEmpty()) feed();
        if (!LITTLE.isEmpty()) for (Little l : List.copyOf(LITTLE.values())) if (l.until < now || l.who.isRemoved()) grow(l.who);
        if (!JAMMED.isEmpty()) JAMMED.values().removeIf(j -> j.until < now);
        if (!HALLS.isEmpty()) {
            HALLS.values().removeIf(h -> h.until < now);
            if (now % 40 == 0) for (Place h : HALLS.values()) PowerLooks.at(h.level, h.middle, PowerLooks.Kind.HALL, (int) (h.until - now), (int) Math.max(1, now - h.since), HALL_RADIUS);
        }
        if (!REALMS.isEmpty()) {
            REALMS.values().removeIf(r -> r.until < now);
            part();
            if (now % 40 == 0) for (Place r : REALMS.values()) if (player(r.level, r.owner) instanceof ServerPlayer p) curtain(p, r);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LITTLE.clear();
        JAMMED.clear();
        HALLS.clear();
        REALMS.clear();
        PATHS.clear();
        BAIT.clear();
        BEFORE.clear();
    }
}
