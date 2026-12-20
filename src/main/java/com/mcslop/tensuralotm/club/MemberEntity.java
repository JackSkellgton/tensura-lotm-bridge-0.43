package com.mcslop.tensuralotm.club;

import com.mcslop.tensuralotm.link.CastleFogSync;
import com.mcslop.tensuralotm.link.NpcScaling;
import com.mcslop.tensuralotm.link.PowerLadder;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AllyUtil;
import io.github.manasmods.tensura.entity.template.subclass.ISubordinate;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * The body of a Tarot Club member: on their chair in the Sefirah Castle, or at their master's side. It is a Beyonder of
 * LOTMCraft (its pathway's abilities and its way of fighting) and a subordinate of Tensura, so every order of Telepathy and
 * Thought Communication reaches it. It is never saved: the club's record is the truth, and makes a new body when needed.
 */
public class MemberEntity extends BeyonderNPCEntity implements ISubordinate {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(MemberEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> SEATED = SynchedEntityData.defineId(MemberEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STAYS = SynchedEntityData.defineId(MemberEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> BEHAVIOUR = SynchedEntityData.defineId(MemberEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COMMAND = SynchedEntityData.defineId(MemberEntity.class, EntityDataSerializers.INT);

    private static final double FOLLOW_FROM = 6, LEAP_FROM = 26, WANDER_RANGE = 14;

    private BlockPos post = BlockPos.ZERO;
    private Vec3 chair = Vec3.ZERO;
    private boolean blindHurt;
    private int retreat;

    public MemberEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level, false, RANDOM_SKIN, "", 10, false, false);
    }

    MemberEntity(ServerLevel level, UUID owner, Member m) {
        super(TarotClub.MEMBER.get(), level, false, m.skin, m.pathway, m.sequence, false, false);
        setUUID(m.id);
        entityData.set(OWNER, Optional.of(owner));
        entityData.set(BEHAVIOUR, m.behaviour);
        entityData.set(STAYS, m.stay);
        entityData.set(COMMAND, m.wander ? 1 : 0);
        setShouldDrop(false);
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.@NotNull Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(SEATED, false);
        builder.define(STAYS, false);
        builder.define(BEHAVIOUR, 3);
        builder.define(COMMAND, 0);
    }

    /** Set up once it stands in the world: its rank on the power ladder, its EP, and whom its abilities spare. */
    void settle(Member m, ServerPlayer master) {
        if (BeyonderData.getSequence(this) != m.sequence || !BeyonderData.getPathway(this).equals(m.pathway)) {
            BeyonderData.setBeyonder(this, m.pathway, m.sequence, true, false, true, false, true, true);
        }
        NpcScaling.settle(this, m.sequence);
        var existence = TensuraStorages.getExistenceFrom(this);
        if (existence != null) {
            double ep = PowerLadder.epOfSequence(m.sequence, false);
            EnergyHelper.setBaseMaxEP(this, 0);
            EnergyHelper.setBaseMaxEP(this, ep);
            existence.setEP(ep);
            existence.setNameable(false);                              // they have a name
            existence.markDirty();
        }
        setHealth(Math.max(1f, getMaxHealth() * m.health));
        AllyUtil.addAllyOneWay(this, master);
        AllyUtil.addAllyOneWay(master, this);
        title(m);
    }

    void title(Member m) {
        setCustomName(m.card.isEmpty() ? Component.literal(m.name)
                : Component.translatable("tensuralotm.club.title", m.name, Component.translatable("tensuralotm.club.card." + m.card)));
        setCustomNameVisible(seated());
    }

    /** Put back at the post it was given before. */
    void posted(BlockPos at) {
        post = at.immutable();
    }

    // ---- on the chair -----------------------------------------------------------------------------------------------
    void seat(Vec3 at, float yaw) {
        chair = at;
        entityData.set(SEATED, true);
        setNoGravity(true);
        moveTo(at.x, at.y, at.z, yaw, 0);
        yBodyRot = yHeadRot = yBodyRotO = yHeadRotO = yaw;
    }

    public boolean seated() {
        return entityData.get(SEATED);
    }

    @Override
    protected boolean isImmobile() {
        return seated() || super.isImmobile();
    }

    @Override
    public void travel(@NotNull Vec3 input) {
        if (!seated()) super.travel(input);
    }

    @Override
    public boolean isPushable() {
        return !seated() && super.isPushable();
    }

    // ---- living -----------------------------------------------------------------------------------------------------
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level().isClientSide) return;
        // whom to fight is decided by the orders (choose), not by LOTM's wandering Beyonders' habits
        targetSelector.removeAllGoals(g -> true);
        goalSelector.removeAllGoals(g -> g instanceof WaterAvoidingRandomStrollGoal);
        goalSelector.addGoal(5, new Keep());
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return isWandering() && !seated() && super.canUse();
            }
        });
    }

    @Nullable
    public ServerPlayer master() {
        UUID id = getOwnerUUID();
        return id == null || getServer() == null ? null : getServer().getPlayerList().getPlayer(id);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        if (seated()) {
            setDeltaMovement(Vec3.ZERO);
            if (position().distanceToSqr(chair) > 0.01) setPos(chair);
            if (!level.dimension().equals(CastleFogSync.CASTLE)) discard();
            return;
        }
        if (retreat > 0) retreat--;
        if (tickCount % 10 != 0) return;
        ServerPlayer master = master();
        if (master == null || !master.isAlive()) {
            setTarget(null);
            return;
        }
        if (retreat == 0) choose(master);
        LivingEntity target = getTarget();
        if (target != null && getHealth() < getMaxHealth() * 0.25f) {
            super.setTarget(null);
            getNavigation().stop();
            retreat = 160;
            TarotClub.tell(master, Component.translatable("tensuralotm.club.falls_back", getName()));
        }
        if (target == null && tickCount % 20 == 0 && getHealth() < getMaxHealth()) heal(Math.max(1f, getMaxHealth() * 0.03f));
        if (isOrderedToSit() || isWandering() || master.level() != level) return;
        double far = distanceTo(master);
        if (far > 2 * LEAP_FROM || far > LEAP_FROM && getTarget() == null) comeTo(master);
    }

    /** Beside the master, wherever there is room. */
    void comeTo(ServerPlayer master) {
        Vec3 at = TarotClub.beside(master, this);
        teleportTo(at.x, at.y, at.z);
        getNavigation().stop();
        fallDistance = 0;
    }

    // ---- whom to fight ----------------------------------------------------------------------------------------------
    /** Nobody their master stands by, and nobody while they sit at the table. */
    private boolean foe(LivingEntity e) {
        if (seated() || blindHurt || e == this || !e.isAlive()) return false;
        UUID owner = getOwnerUUID();
        if (e.getUUID().equals(owner) || e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (e instanceof MemberEntity other && owner != null && owner.equals(other.getOwnerUUID())) return false;
        ServerPlayer master = master();
        return master == null || !e.isAlliedTo(master) && !AllyUtil.areAllies(master, e);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !foe(target)) return;
        super.setTarget(target);
    }

    /** Neutral: whoever fights them or their master. Protect: also whoever means to. Aggressive: every monster near. Passive: nobody. */
    private void choose(ServerPlayer master) {
        LivingEntity now = getTarget();
        if (getBehaviour() == 1) {
            if (now != null) setTarget(null);
            return;
        }
        double range = isOrderedToSit() ? 12 : 40;
        if (now != null && now.isAlive() && foe(now) && distanceTo(now) < range) return;
        setTarget(null);
        LivingEntity next = recent(master.getLastHurtByMob(), master.tickCount - master.getLastHurtByMobTimestamp());
        if (next == null) next = recent(getLastHurtByMob(), tickCount - getLastHurtByMobTimestamp());
        if (next == null && !isOrderedToSit()) next = recent(master.getLastHurtMob(), master.tickCount - master.getLastHurtMobTimestamp());
        if (next == null && getBehaviour() >= 2) {
            double best = 16 * 16;
            for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(16, 8, 16))) {
                boolean threat = getBehaviour() == 2 ? mob instanceof Enemy : mob.getTarget() == master || mob.getTarget() == this
                        || mob.getTarget() instanceof MemberEntity;
                double d = mob.distanceToSqr(this);
                if (!threat || d >= best || !foe(mob) || !hasLineOfSight(mob)) continue;
                best = d;
                next = mob;
            }
        }
        if (next != null && distanceTo(next) < range) setTarget(next);
    }

    @Nullable
    private LivingEntity recent(@Nullable LivingEntity e, int ago) {
        return e != null && ago < 120 && e.isAlive() && e.level() == level() && foe(e) ? e : null;
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        if (seated()) return false;
        blindHurt = source.getEntity() == null;        // LOTM's NPCs blame the nearest player for a fall
        try {
            return super.hurt(source, amount);
        } finally {
            blindHurt = false;
        }
    }

    @Override
    public void die(@NotNull DamageSource source) {
        boolean first = !dead;
        super.die(source);
        if (first && dead && level() instanceof ServerLevel level) TarotClub.fell(level.getServer(), this, source);
    }

    /** Walks with the master, or back to the post it was given. */
    private final class Keep extends Goal {
        private int wait;

        Keep() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Nullable
        private Vec3 goal() {
            if (seated() || isOrderedToSit() || getTarget() != null) return null;
            if (isWandering()) return post.distToCenterSqr(position()) > WANDER_RANGE * WANDER_RANGE ? Vec3.atBottomCenterOf(post) : null;
            ServerPlayer master = master();
            return master != null && master.level() == level() && !master.isSpectator() ? master.position() : null;
        }

        @Override
        public boolean canUse() {
            Vec3 goal = goal();
            return goal != null && position().distanceTo(goal) > (retreat > 0 ? 3 : FOLLOW_FROM);
        }

        @Override
        public boolean canContinueToUse() {
            Vec3 goal = goal();
            return goal != null && position().distanceTo(goal) > 3;
        }

        @Override
        public void start() {
            wait = 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            Vec3 goal = goal();
            if (goal == null || --wait > 0) return;
            wait = 10;
            getNavigation().moveTo(goal.x, goal.y, goal.z, position().distanceTo(goal) > 12 || retreat > 0 ? 1.5 : 1.15);
        }
    }

    // ---- Tensura's subordinate ---------------------------------------------------------------------------------------
    @Override
    public boolean isTame() {
        return getOwnerUUID() != null;
    }

    @Nullable
    @Override
    public UUID getOwnerUUID() {
        return entityData.get(OWNER).orElse(null);
    }

    @Override
    public int getBehaviour() {
        return entityData.get(BEHAVIOUR);
    }

    @Override
    public void setBehaviour(int behaviour) {
        entityData.set(BEHAVIOUR, behaviour);
        TarotClub.ordered(this);
    }

    @Override
    public int getOwnerCommand() {
        return entityData.get(COMMAND);
    }

    @Override
    public void setOwnerCommand(int command) {
        if (command == 1 && getOwnerCommand() != 1) post = blockPosition();
        entityData.set(COMMAND, command);
        TarotClub.ordered(this);
    }

    @Override
    public boolean isOrderedToSit() {
        return entityData.get(STAYS);
    }

    @Override
    public void setOrderedToSit(boolean stay) {
        if (stay) {
            post = blockPosition();
            getNavigation().stop();
        }
        entityData.set(STAYS, stay);
        TarotClub.ordered(this);
    }

    @Override
    public boolean isInSittingPose() {
        return isOrderedToSit();
    }

    @Override
    public BlockPos getWanderPos() {
        return post;
    }

    @Override
    public void setWanderPos(BlockPos pos) {
        post = pos.immutable();
        TarotClub.ordered(this);
    }

    // ---- being a follower, not a wandering NPC -----------------------------------------------------------------------
    @Override
    protected @NotNull InteractionResult mobInteract(@NotNull Player player, @NotNull InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getUUID().equals(getOwnerUUID())) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            if (sp.isSecondaryUseActive() && !seated()) cycleCommands(this, sp);
            else TarotClub.open(sp, getUUID());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** LOTM's NPCs break the block their head is stuck in. Not in their master's home. */
    @Override
    public boolean isInWall() {
        return level().isClientSide && super.isInWall();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }
}
