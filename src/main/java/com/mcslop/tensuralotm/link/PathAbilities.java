package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.SelectableAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Entries in LOTMCraft's ability menu for pathways that had nothing at some of their Sequences. The Fool's are in
 * {@link FoolAbilities}; what these do is in {@link DeathPowers}, {@link ErrorPowers},
 * {@link EmperorPowers} and {@link PriestPowers}.
 */
public final class PathAbilities {
    private PathAbilities() {}

    public static final String MESSENGER = "bone_messenger_ability", SOUL = "soul_control_ability", PALE_WORLD = "pale_world_ability", ENDPOINT = "endpoint_ability",
            ANSWER = "stolen_answer_ability", YEARS = "stolen_years_ability", BUG = "bug_ability", ENTROPY = "entropy_aura_ability", LAW = "autocrat_ability",
            CONSPIRACY = "conspiracy_ability", DESCEND = "descend_ability";

    /** Asked already while the game loads, before there are settings. */
    private static boolean death() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.DEATH_PATHWAY.get();
    }

    private static boolean error() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.ERROR_PATHWAY.get();
    }

    private static boolean emperor() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.EMPEROR_PATHWAY.get();
    }

    private static boolean priest() {
        return !BridgeConfig.SPEC.isLoaded() || BridgeConfig.PRIEST_PATHWAY.get();
    }

    public static void arrange(Collection<Ability> abilities) {
        abilities.addAll(List.of(
                new Choice(MESSENGER, "death", 6, PathAbilities::death, List.of(15), List.of(250f), new String[]{"tensuralotm.death.messenger.form.player", "tensuralotm.death.messenger.form.home"},
                        (p, form) -> form == 0 ? DeathPowers.send(p) : DeathPowers.store(p)),
                new Deed(SOUL, "death", 1, PathAbilities::death, List.of(20, 25), List.of(18000f, 8000f), p -> DeathPowers.soul(p, null)),
                new Deed(PALE_WORLD, "death", 1, PathAbilities::death, List.of(100, 120), List.of(30000f, 14000f), p -> {
                    DeathPowers.pale(p);
                    return true;
                }),
                new Deed(ENDPOINT, "death", 0, PathAbilities::death, List.of(120), List.of(40000f), p -> {
                    DeathPowers.endpoint(p);
                    return true;
                }),
                new Deed(ANSWER, "error", 5, PathAbilities::error, List.of(30), List.of(600f), p -> ErrorPowers.answer(p, null)),
                new Choice(YEARS, "error", 1, PathAbilities::error, List.of(30, 40), List.of(18000f, 8000f), new String[]{"tensuralotm.error.years.form.old", "tensuralotm.error.years.form.child"},
                        (p, form) -> ErrorPowers.years(p, form, null)),
                new Deed(BUG, "error", 0, PathAbilities::error, List.of(60), List.of(30000f), p -> {
                    ErrorPowers.bug(p);
                    return true;
                }),
                new Deed(ENTROPY, "black_emperor", 2, PathAbilities::emperor, List.of(70, 80, 90), List.of(20000f, 10000f, 5000f), p -> {
                    EmperorPowers.entropy(p);
                    return true;
                }),
                new Choice(LAW, "black_emperor", 0, PathAbilities::emperor, List.of(60), List.of(30000f),
                        new String[]{"tensuralotm.emperor.law.form.fly", "tensuralotm.emperor.law.form.heal", "tensuralotm.emperor.law.form.powers"}, EmperorPowers::law),
                new Choice(CONSPIRACY, "red_priest", 6, PathAbilities::priest, List.of(20), List.of(300f), new String[]{"tensuralotm.priest.conspiracy.form.incite", "tensuralotm.priest.conspiracy.form.mislead"},
                        (p, form) -> (form == 0 ? PriestPowers.incite(p) : PriestPowers.mislead(p)) > 0),
                new Deed(DESCEND, "red_priest", 2, PathAbilities::priest, List.of(20, 25, 30), List.of(12000f, 6000f, 3000f), PriestPowers::descend)));
    }

    private static Map<String, Integer> from(String pathway, int sequence, BooleanSupplier on) {
        return on.getAsBoolean() ? new HashMap<>(Map.of(pathway, sequence)) : new HashMap<>();
    }

    /** One button, one deed. Cooldowns and costs by Sequence, or a single one for all. */
    private static final class Deed extends Ability implements FoolAbilities.Fates {
        private final String pathway;
        private final int sequence;
        private final BooleanSupplier on;
        private final float cost;
        private final Predicate<ServerPlayer> deed;

        private Deed(String id, String pathway, int sequence, BooleanSupplier on, List<Integer> cooldowns, List<Float> costs, Predicate<ServerPlayer> deed) {
            super(id, cooldowns.getLast());
            this.pathway = pathway;
            this.sequence = sequence;
            this.on = on;
            this.cost = costs.getLast();
            this.deed = deed;
            canBeUsedByNPC = false;
            hasOptimalDistance = false;
            if (cooldowns.size() <= sequence) return;
            hasDynamicCooldown = true;
            dynamicCooldown = cooldowns;
            hasDynamicSpirituality = true;
            dynamicSpirituality = costs;
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(pathway, sequence, on);
        }

        @Override
        protected float getSpiritualityCost() {
            return cost;
        }

        @Override
        public void onAbilityUse(Level level, LivingEntity entity) {
            if (entity instanceof ServerPlayer p && !deed.test(p)) FoolFates.nothingDone(p, this);
        }
    }

    /** One button, several forms to choose from. */
    private static final class Choice extends SelectableAbility implements FoolAbilities.Fates {
        private final String pathway;
        private final int sequence;
        private final BooleanSupplier on;
        private final float cost;
        private final String[] names;
        private final BiPredicate<ServerPlayer, Integer> deed;

        private Choice(String id, String pathway, int sequence, BooleanSupplier on, List<Integer> cooldowns, List<Float> costs, String[] names, BiPredicate<ServerPlayer, Integer> deed) {
            super(id, cooldowns.getLast());
            this.pathway = pathway;
            this.sequence = sequence;
            this.on = on;
            this.cost = costs.getLast();
            this.names = names;
            this.deed = deed;
            canBeUsedByNPC = false;
            if (cooldowns.size() <= sequence) return;
            hasDynamicCooldown = true;
            dynamicCooldown = cooldowns;
            hasDynamicSpirituality = true;
            dynamicSpirituality = costs;
        }

        @Override
        public Map<String, Integer> getRequirements() {
            return from(pathway, sequence, on);
        }

        @Override
        protected float getSpiritualityCost() {
            return cost;
        }

        @Override
        protected String[] getAllAbilityNames() {
            return names;
        }

        @Override
        protected void castSelectedAbility(Level level, LivingEntity entity, int form) {
            if (entity instanceof ServerPlayer p && !deed.test(p, form)) FoolFates.nothingDone(p, this);
        }
    }
}
