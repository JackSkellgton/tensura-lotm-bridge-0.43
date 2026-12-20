package com.mcslop.tensuralotm.race;

import com.mcslop.tensuralotm.link.LordOfMysteries;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.manascore.race.api.ManasRace;
import io.github.manasmods.manascore.race.api.ManasRaceInstance;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.config.race.RaceConfig;
import io.github.manasmods.tensura.race.template.DefaultRace;
import io.github.manasmods.tensura.race.template.EvolutionRequirement;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The Gray Fog line, a race for whoever wants to walk Zhou Mingrui's road: a soul from another world wakes in a
 * stranger's body and finds itself bound to the vast castle above the gray fog.
 *
 *  - Transmigrator (starting race, human body): has nothing but a silver plate that leads to the Sefirah Castle, and
 *    chooses a pathway (Transmigration).
 *  - Lord above the Gray Fog: evolves once a Fool / Error / Door Beyonder, or whoever the plate gave the castle to,
 *    reaches Sequence 4 (a demigod).
 *  - Lord of Mysteries: by the wiki's formula (LordOfMysteries) - the Sefirah Castle, the Fool, Error and Door
 *    Uniquenesses, and a Sequence 1 characteristic of each of the three pathways. Evolving makes the holder a
 *    Sequence 0, the Lord of Mysteries itself, with the authorities of the three pathways.
 *
 * The Sequence carries the real power (PlayerLink gives the EP of the rank); the race adds a sturdier spirit and the
 * castle. Its stats sit next to Tensura's human line: human, then about Enlightened, then about Divine Human.
 */
public class GrayFogRace extends DefaultRace {
    /** Pathways whose Sefirah is the castle (LOTM: the Fool's group). */
    public static final Set<String> CASTLE_PATHWAYS = Set.of("fool", "error", "door");

    public enum Tier { TRANSMIGRATOR, GRAY_FOG_LORD, LORD_OF_MYSTERIES }

    private final Tier tier;
    private final Stats stats;

    public GrayFogRace(Tier tier) {
        super(tier == Tier.TRANSMIGRATOR ? Difficulty.INTERMEDIATE : Difficulty.HARD);
        this.tier = tier;
        this.stats = switch (tier) {
            case TRANSMIGRATOR -> new Stats(760, 1140, 50, 70, 0, 100, 0, 0, 0);
            case GRAY_FOG_LORD -> new Stats(60_000, 60_000, 60_000, 60_000, 200, 1_000, 1.5, 0.3, 0.02);
            case LORD_OF_MYSTERIES -> new Stats(1_000_000, 1_000_000, 1_000_000, 1_000_000, 980, 6_000, 3, 0.7, 0.1);
        };
        this.applyDefaultAttributeModifiers();
    }

    public Tier tier() {
        return tier;
    }

    @Override
    public RaceConfig.Default getDefaultConfig() {
        return stats;
    }

    // ---- Evolution ----------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public ManasRace getDefaultEvolution(ManasRaceInstance instance, LivingEntity entity) {
        return switch (tier) {
            case TRANSMIGRATOR -> GrayFogRaces.GRAY_FOG_LORD.get();
            case GRAY_FOG_LORD -> GrayFogRaces.LORD_OF_MYSTERIES.get();
            case LORD_OF_MYSTERIES -> null;
        };
    }

    @Override
    public List<ManasRace> getNextEvolutions(ManasRaceInstance instance, LivingEntity entity) {
        ManasRace next = getDefaultEvolution(instance, entity);
        return next == null ? List.of() : List.of(next);
    }

    @Override
    public List<ManasRace> getPreviousEvolutions(ManasRaceInstance instance, LivingEntity entity) {
        return switch (tier) {
            case TRANSMIGRATOR -> List.of();
            case GRAY_FOG_LORD -> List.of(GrayFogRaces.TRANSMIGRATOR.get());
            case LORD_OF_MYSTERIES -> List.of(GrayFogRaces.GRAY_FOG_LORD.get());
        };
    }

    /** What it takes to become this race (asked of the race being evolved into). */
    @Override
    public Map<EvolutionRequirement, Float> getEvolutionRequirements(ManasRaceInstance previous, LivingEntity entity) {
        return switch (tier) {
            case TRANSMIGRATOR -> Map.of();
            case GRAY_FOG_LORD -> Map.of(new EvolutionRequirement() {
                @Override
                public float getProgress(ManasRaceInstance instance, LivingEntity e) {
                    int seq = castleSequence(e);
                    return seq > 9 ? 0 : Math.min(1f, (9 - seq) / 5f); // Seq 9 -> 0, Seq 4 -> 1
                }

                @Override
                public Component getRequirementComponent(ManasRaceInstance instance, LivingEntity e) {
                    return Component.translatable("tensuralotm.race.requirement.demigod");
                }
            }, 100f);
            case LORD_OF_MYSTERIES -> Map.of(new EvolutionRequirement() {
                @Override
                public float getProgress(ManasRaceInstance instance, LivingEntity e) {
                    if (!(e instanceof ServerPlayer p)) return 0f;
                    return LordOfMysteries.isLord(p) ? 1f : Math.min(LordOfMysteries.progress(p), com.mcslop.tensuralotm.BridgeConfig.LORD_THROUGH_DOOR.get() ? 0.99f : 1f);   // the Door comes first
                }

                @Override
                public Component getRequirementComponent(ManasRaceInstance instance, LivingEntity e) {
                    Component base = Component.translatable("tensuralotm.race.requirement.lord_of_mysteries");
                    return e instanceof ServerPlayer p ? Component.empty().append(base).append(" ").append(LordOfMysteries.describe(p)) : base;
                }
            }, 100f);
        };
    }

    /** Sequence of a Fool / Error / Door Beyonder, or of the castle's master on any pathway; 10 for anyone else. */
    private static int castleSequence(LivingEntity e) {
        if (!BeyonderData.isBeyonder(e)) return 10;
        if (e instanceof ServerPlayer p && !CASTLE_PATHWAYS.contains(BeyonderData.getPathway(e).toLowerCase()) && !LordOfMysteries.ownsCastle(p)) return 10;
        return BeyonderData.getSequence(e);
    }

    // ---- Skills -------------------------------------------------------------------------------------------------

    @Override
    public List<ManasSkill> getIntrinsicSkills(ManasRaceInstance instance, LivingEntity entity) {
        List<String> ids = switch (tier) {
            case TRANSMIGRATOR -> List.of();
            case GRAY_FOG_LORD -> List.of("tensura:magic_sense");
            case LORD_OF_MYSTERIES -> List.of("tensura:magic_sense", "tensura:thought_acceleration");
        };
        List<ManasSkill> skills = new ArrayList<>();
        for (String id : ids) {
            ManasSkill s = SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
            if (s != null) skills.add(s);
        }
        return skills;
    }

    // ---- Becoming one -------------------------------------------------------------------------------------------

    @Override
    public void onRaceSet(ManasRaceInstance instance, LivingEntity entity) {
        super.onRaceSet(instance, entity);
        if (entity instanceof ServerPlayer player) {
            if (tier == Tier.TRANSMIGRATOR) Transmigration.begin(player);
            else awaken(player);
            if (player.connection != null) com.mcslop.tensuralotm.skill.SkillFx.grayFog(player, tier.ordinal());
            if (tier == Tier.LORD_OF_MYSTERIES && !com.mcslop.tensuralotm.BridgeConfig.LORD_THROUGH_DOOR.get()) LordOfMysteries.ascend(player); // nothing happens unless the formula is complete
        }
    }

    /** The higher races are Beyonders with a castle: whoever was made one by a command gets both, if the castle is free. */
    public static void awaken(ServerPlayer player) {
        if (!BeyonderData.isBeyonder(player)) BeyonderData.setBeyonder(player, "fool", 9);
        String owned = SefirahHandler.getClaimedSefirot(player);
        if (Objects.equals(owned, "sefirah_castle")) return;
        if (owned != null && !owned.isEmpty()) return; // already bound to another Sefirah
        if (!CASTLE_PATHWAYS.contains(BeyonderData.getPathway(player).toLowerCase())) return;
        if (SefirahHandler.claimSefirot(player, "sefirah_castle", true)) {
            player.sendSystemMessage(Component.translatable("tensuralotm.race.transmigrator.castle").withStyle(ChatFormatting.DARK_PURPLE));
        } else {
            player.sendSystemMessage(Component.translatable("tensuralotm.race.transmigrator.castle_taken").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Base stats of one race of the line, in the shape Tensura's races read them. */
    public static final class Stats extends RaceConfig.Default {
        private final double minAura, maxAura, minMagicule, maxMagicule, maxHealth, maxSpiritualHealth, attack, knockback, speed;

        Stats(double minAura, double maxAura, double minMagicule, double maxMagicule, double maxHealth, double maxSpiritualHealth,
              double attack, double knockback, double speed) {
            this.minAura = minAura;
            this.maxAura = maxAura;
            this.minMagicule = minMagicule;
            this.maxMagicule = maxMagicule;
            this.maxHealth = maxHealth;
            this.maxSpiritualHealth = maxSpiritualHealth;
            this.attack = attack;
            this.knockback = knockback;
            this.speed = speed;
        }

        @Override public double getMinAura() { return minAura; }
        @Override public double getMaxAura() { return maxAura; }
        @Override public double getMinMagicule() { return minMagicule; }
        @Override public double getMaxMagicule() { return maxMagicule; }
        @Override public double getSize() { return 0; }
        @Override public double getMaxHealth() { return maxHealth; }
        @Override public double getMaxSpiritualHealth() { return maxSpiritualHealth; }
        @Override public double getAttack() { return attack; }
        @Override public double getAttackSpeed() { return 0; }
        @Override public double getKnockbackResistance() { return knockback; }
        @Override public double getMovementSpeed() { return speed; }
        @Override public double getSwimSpeed() { return 0; }
    }
}
