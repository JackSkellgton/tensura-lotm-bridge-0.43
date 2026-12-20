package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbility;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import de.jakob.lotm.beyonders.abilities.fool.DamageTransferAbility;
import de.jakob.lotm.beyonders.abilities.fool.FlamingJumpAbility;
import de.jakob.lotm.beyonders.abilities.fool.PaperEquipmentAbility;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The Fool pathway's new entries in LOTMCraft's ability menu, and the old ones that work differently now. Those keep their
 * ids, so keys, wheels and Tensura slots still know them. What they do is in {@link FoolStage}.
 */
public final class FoolAbilities {
    private FoolAbilities() {}

    public static final String ILLUSION = "fool_illusion_ability", SOFTENING = "bone_softening_ability", GRAND_ILLUSION = "grand_illusion_ability", WATER = "underwater_breathing_ability",
            SCAPEGOAT = "paper_scapegoat_ability", WISH = "wish_ability", SCENE = "scene_from_history_ability", JAM = "jam_fate_ability", FOOD = "threads_in_food_ability",
            REALM = "realm_of_mysteries_ability", PATH = "endless_path_ability";
    private static final String FOOL = "fool";

    /** Asked already while the game loads, before there are settings. */
    static boolean on() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.FOOL_PATHWAY.get();
    }

    private static Map<String, Integer> from(int sequence) {
        return on() ? new HashMap<>(Map.of(FOOL, sequence)) : new HashMap<>();
    }

    /** In LOTMCraft's list: the new ones come in, the changed ones take the place of the old. */
    public static void arrange(Collection<Ability> abilities) {
        abilities.removeIf(a -> a.getId().equals(WATER) || a.getClass() == DamageTransferAbility.class || a.getClass() == FlamingJumpAbility.class || a.getClass() == PaperEquipmentAbility.class);
        abilities.addAll(List.of(new Illusion(), new GrandIllusion(), new Wounds(), new Flames(), new Paper(), new Wish(),
                new Fate(SCENE, 2, List.of(100, 110, 120), List.of(24000f, 11000f, 8000f), p -> {
                    FoolFates.hall(p);
                    return true;
                }),
                new Fate(JAM, 2, List.of(15, 18, 20), List.of(20000f, 8000f, 6000f), p -> FoolFates.jam(p) > 0),
                new Fate(FOOD, 1, List.of(20, 30), List.of(20000f, 10000f), FoolFates::lace),
                new Fate(REALM, 1, List.of(120, 150), List.of(30000f, 14000f), p -> {
                    FoolFates.realm(p);
                    return true;
                }),
                new Fate(PATH, 1, List.of(50, 60), List.of(24000f, 11000f), p -> {
                    FoolFates.path(p);
                    return true;
                })));
    }

    // ---- Sequence 7 --------------------------------------------------------------------------------------------------------------------
    private static final class Illusion extends SelectableAbility {
        private static final String[] NAMES = {"tensuralotm.fool.illusion.self", "tensuralotm.fool.illusion.sound", "tensuralotm.fool.illusion.nothing"};

        private Illusion() {
            super(ILLUSION, 20);
            canBeUsedByNPC = false;
            hasDynamicCooldown = true;
            dynamicCooldown = List.of(5, 6, 8, 10, 12, 14, 16, 20);
            hasDynamicSpirituality = true;
            dynamicSpirituality = List.of(9000f, 4000f, 2600f, 1500f, 1200f, 650f, 500f, 420f);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(7);
        }

        @Override
        protected float getSpiritualityCost() {
            return 80;
        }

        @Override
        protected String[] getAllAbilityNames() {
            return NAMES;
        }

        @Override
        protected void castSelectedAbility(Level level, LivingEntity entity, int form) {
            if (!(entity instanceof ServerPlayer p)) return;
            switch (form) {
                case 0 -> FoolStage.falseSelf(p);
                case 1 -> FoolStage.falseSound(p);
                default -> FoolStage.nothingToSee(p);
            }
        }
    }

    /** Damage Transfer. Whoever is no player keeps to LOTMCraft's own. */
    private static final class Wounds extends DamageTransferAbility {
        private Wounds() {
            super("damage_transfer_ability");
        }

        @Override
        protected void castSelectedAbility(Level level, LivingEntity entity, int form) {
            if (!(entity instanceof ServerPlayer p) || !on()) {
                super.castSelectedAbility(level, entity, form);
                return;
            }
            LivingEntity wounded = form == 0 ? p : AbilityUtil.getTargetEntity(p, 3, 2, true, true);
            if (wounded == null) super.castSelectedAbility(level, entity, form);                 // LOTMCraft says that nobody is there
            else FoolStage.moveWound(p, wounded);
        }
    }

    private static final class Paper extends PaperEquipmentAbility {
        private static final String[] NAMES = {"ability.lotmcraft.paper_equipment.sword"};

        private Paper() {
            super("paper_equipment_ability");
        }

        @Override
        protected String[] getAllAbilityNames() {
            return on() ? NAMES : super.getAllAbilityNames();
        }
    }

    private static final class Flames extends FlamingJumpAbility {
        private static final int[] RANGE = {200, 180, 150, 120, 100, 80, 65, 50};

        private Flames() {
            super("flaming_jump_ability");
        }

        @Override
        public void closeFlamingJump(Level level, LivingEntity entity) {
            List<LivingEntity> with = entity instanceof ServerPlayer p ? FoolStage.passengers(p) : List.of();
            Vec3 from = entity.position();
            super.closeFlamingJump(level, entity);
            if (entity instanceof ServerPlayer p && !with.isEmpty() && p.position().distanceToSqr(from) > 1) FoolStage.follow(p, with);
        }

        private static boolean burns(BlockState s) {
            return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.LAVA) || s.is(Blocks.LAVA_CAULDRON) || s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH)
                    || s.is(Blocks.SOUL_TORCH) || s.is(Blocks.SOUL_WALL_TORCH) || s.is(Blocks.SPAWNER);
        }

        @Override
        public BlockPos getSelectedFire(Level level, LivingEntity entity, boolean nearest) {
            int range = RANGE[Math.min(7, FoolStage.sequence(entity))];
            if (range > 50 && on()) {
                BlockPos at = AbilityUtil.getTargetBlock(entity, range, false, true);
                if (at != null && at.distToCenterSqr(entity.position()) > 48 * 48) {                  // nearer than that, LOTMCraft finds it by itself
                    int wide = range > 90 ? 5 : 4;                                             // the further away, the harder to aim
                    List<BlockPos> fires = new ArrayList<>();
                    for (BlockPos b : BlockPos.betweenClosed(at.offset(-wide, -wide, -wide), at.offset(wide, wide, wide))) if (level.isLoaded(b) && burns(level.getBlockState(b))) fires.add(b.immutable());
                    BlockPos best = fires.stream().min(Comparator.comparingDouble(b -> b.distSqr(at))).orElse(null);
                    if (best != null) return best;
                }
            }
            return super.getSelectedFire(level, entity, nearest);
        }
    }

    // ---- Sequence 4 --------------------------------------------------------------------------------------------------------------------
    private static final class GrandIllusion extends Ability {
        private GrandIllusion() {
            super(GRAND_ILLUSION, 90);
            canBeUsedByNPC = false;
            hasOptimalDistance = false;
            hasDynamicCooldown = true;
            dynamicCooldown = List.of(45, 50, 60, 75, 90);
            hasDynamicSpirituality = true;
            dynamicSpirituality = List.of(24000f, 12000f, 8000f, 5000f, 4500f);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(4);
        }

        @Override
        protected float getSpiritualityCost() {
            return 1500;
        }

        @Override
        public void onAbilityUse(Level level, LivingEntity entity) {
            if (entity instanceof ServerPlayer p) FoolStage.grandIllusion(p);
        }
    }

    // ---- Sequence 2 and 1 ----------------------------------------------------------------------------------------------------------------
    /** Those of {@link FoolFates}: they give their price back when there was nobody to cast them on. */
    interface Fates {}

    private static final class Wish extends SelectableAbility implements Fates {
        private static final String[] NAMES = {"tensuralotm.fool.wish.form.away", "tensuralotm.fool.wish.form.small", "tensuralotm.fool.wish.form.strip", "tensuralotm.fool.wish.form.grant"};

        private Wish() {
            super(WISH, 25);
            canBeUsedByNPC = false;
            hasDynamicCooldown = true;
            dynamicCooldown = List.of(15, 20, 25);
            hasDynamicSpirituality = true;
            dynamicSpirituality = List.of(20000f, 8750f, 7000f);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(2);
        }

        @Override
        protected float getSpiritualityCost() {
            return 7000;
        }

        @Override
        protected String[] getAllAbilityNames() {
            return NAMES;
        }

        @Override
        protected void castSelectedAbility(Level level, LivingEntity entity, int form) {
            if (entity instanceof ServerPlayer p && !FoolFates.wish(p, form)) FoolFates.nothingDone(p, this);
        }
    }

    /** One button, one deed. */
    private static final class Fate extends Ability implements Fates {
        private final int sequence;
        private final Predicate<ServerPlayer> deed;

        private Fate(String id, int sequence, List<Integer> cooldowns, List<Float> costs, Predicate<ServerPlayer> deed) {
            super(id, cooldowns.getLast());
            this.sequence = sequence;
            this.deed = deed;
            canBeUsedByNPC = false;
            hasOptimalDistance = false;
            hasDynamicCooldown = true;
            dynamicCooldown = cooldowns;
            hasDynamicSpirituality = true;
            dynamicSpirituality = costs;
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(sequence);
        }

        @Override
        protected float getSpiritualityCost() {
            return dynamicSpirituality.getLast();
        }

        @Override
        public void onAbilityUse(Level level, LivingEntity entity) {
            if (entity instanceof ServerPlayer p && !deed.test(p)) FoolFates.nothingDone(p, this);
        }
    }

    // ---- always on -----------------------------------------------------------------------------------------------------------------------
    /** Was a button; nobody drowns for having forgotten to press it. */
    public static final class Water extends PassiveAbility {
        public Water() {
            super(WATER);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return new HashMap<>(Map.of(FOOL, 7));
        }

        @Override
        public ResourceLocation getTexture() {
            return ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/abilities/" + WATER + ".png");
        }

        @Override
        public void tick(Level level, LivingEntity entity) {
            if (!(level instanceof ServerLevel here) || !entity.isEyeInFluid(FluidTags.WATER)) return;
            entity.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, false, false, false));
            if (entity.tickCount % 40 < 5) here.sendParticles(ParticleTypes.BUBBLE, entity.getX(), entity.getEyeY(), entity.getZ(), 6, 0.1, 0.3, 0.1, 0.1);
        }
    }

    /** Bone Softening: whatever binds them, they slip out of it by themselves. */
    public static final class Softening extends PassiveAbility {
        public Softening() {
            super(SOFTENING);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return new HashMap<>(Map.of(FOOL, 7));
        }

        @Override
        public ResourceLocation getTexture() {
            return ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/abilities/" + SOFTENING + ".png");
        }

        @Override
        public void tick(Level level, LivingEntity entity) {
            if (entity instanceof ServerPlayer p && on()) FoolStage.slipFree(p);
        }
    }

    /** Paper Scapegoat: a figurine in the bag takes over grave wounds and ills. */
    public static final class Scapegoat extends PassiveAbility {
        public Scapegoat() {
            super(SCAPEGOAT);
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return new HashMap<>(Map.of(FOOL, 4));
        }

        @Override
        public ResourceLocation getTexture() {
            return ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/item/paper_figurine_substitute.png");
        }

        @Override
        public void tick(Level level, LivingEntity entity) {
            if (entity instanceof ServerPlayer p && on()) FoolStage.needPaper(p);
        }
    }
}
