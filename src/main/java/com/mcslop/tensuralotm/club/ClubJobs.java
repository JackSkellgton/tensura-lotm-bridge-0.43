package com.mcslop.tensuralotm.club;

import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.beyonders.potions.PotionRecipeItemHandler;
import de.jakob.lotm.beyonders.potions.PotionRecipes;
import de.jakob.lotm.item.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the members of a Tarot Club can be sent to do, how likely it is to go well, and what they bring back. The chance
 * and the time are worked out here for both sides, so the screen shows exactly what the server will roll.
 */
public final class ClubJobs {
    private ClubJobs() {}

    public enum Job {
        /** Ingredients for one potion: key "pathway:sequence". */
        INGREDIENTS(1.0, 0.45),
        /** A potion formula. */
        RECIPE(1.2, 0.4),
        /** A Beyonder characteristic. The only task on which someone can lose control. */
        CHARACTERISTIC(2.0, 1.0),
        /** One kind of ore: key is the item. */
        ORES(0.8, 0.3),
        /** A structure near where their master is: key is its id. */
        SCOUT(0.6, 0.35),
        EARN(1.0, 0.2),
        /** Believers, who are anchors. */
        PREACH(1.0, 0.25),
        /** Acting out their own potion, to digest it. */
        ACT(1.5, 0);

        public final double time;
        /** How likely a failure is to hurt them. */
        public final double danger;

        Job(double time, double danger) {
            this.time = time;
            this.danger = danger;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public boolean potion() {
            return this == INGREDIENTS || this == RECIPE || this == CHARACTERISTIC;
        }

        public boolean keyed() {
            return potion() || this == ORES || this == SCOUT;
        }

        @Nullable
        public static Job of(String id) {
            for (Job j : values()) if (j.id().equals(id)) return j;
            return null;
        }
    }

    /** How many of an ore a Sequence 9 brings, and the Sequence it is a fair task for. */
    private record Ore(int amount, int rank) {}

    private static final Map<String, Ore> ORES = new LinkedHashMap<>();

    static {
        ORES.put("minecraft:coal", new Ore(24, 9));
        ORES.put("minecraft:raw_copper", new Ore(22, 9));
        ORES.put("minecraft:raw_iron", new Ore(14, 9));
        ORES.put("minecraft:redstone", new Ore(22, 8));
        ORES.put("minecraft:lapis_lazuli", new Ore(14, 8));
        ORES.put("minecraft:quartz", new Ore(20, 8));
        ORES.put("minecraft:raw_gold", new Ore(9, 8));
        ORES.put("tensura:raw_silver", new Ore(9, 8));
        ORES.put("tensura:magic_ore", new Ore(6, 7));
        ORES.put("minecraft:emerald", new Ore(4, 7));
        ORES.put("minecraft:diamond", new Ore(4, 7));
        ORES.put("minecraft:ancient_debris", new Ore(1, 5));
    }

    /** The ores that exist in this game. */
    public static List<String> ores() {
        return ORES.keySet().stream().filter(id -> BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id))).toList();
    }

    /** The highest rank of potion this member may be sent for: two above their own, and never a demigod's characteristic. */
    public static int best(Member m, Job job) {
        return Math.max(job == Job.CHARACTERISTIC ? 5 : 3, m.sequence - 2);
    }

    public static String pathwayOf(String key) {
        return key.contains(":") ? key.substring(0, key.indexOf(':')) : "";
    }

    public static int sequenceOf(String key) {
        try {
            return Integer.parseInt(key.substring(key.indexOf(':') + 1));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** The Sequence this task is fair for. */
    private static int rank(Job job, String key) {
        return switch (job) {
            case INGREDIENTS, RECIPE -> sequenceOf(key);
            case CHARACTERISTIC -> sequenceOf(key) - 1;            // someone has to die for it
            case ORES -> ORES.getOrDefault(key, new Ore(1, 5)).rank;
            case SCOUT -> 8;
            default -> 9;
        };
    }

    /** Can this be asked of them at all? */
    public static boolean valid(Member m, Job job, String key) {
        if (job.potion()) {
            int seq = sequenceOf(key);
            return seq >= best(m, job) && seq <= 9 && recipe(pathwayOf(key), seq) != null;
        }
        if (job == Job.ORES) return ores().contains(key);
        if (job == Job.ACT) return m.digestion < 1f;
        return job != Job.SCOUT || !key.isEmpty();
    }

    /** How well each pathway leads people, 1 for an ordinary one. */
    private static final Map<String, Double> LEADERS = Map.ofEntries(Map.entry("black_emperor", 1.6), Map.entry("visionary", 1.5), Map.entry("sun", 1.5),
            Map.entry("red_priest", 1.5), Map.entry("justiciar", 1.4), Map.entry("mother", 1.3), Map.entry("twilight_giant", 1.2), Map.entry("demoness", 1.2),
            Map.entry("tyrant", 1.1), Map.entry("hanged_man", 1.1), Map.entry("death", 0.9), Map.entry("abyss", 0.9), Map.entry("fool", 0.9),
            Map.entry("error", 0.8), Map.entry("door", 0.8), Map.entry("white_tower", 0.8), Map.entry("paragon", 0.7), Map.entry("hermit", 0.6), Map.entry("chained", 0.5));

    public static double leadership(String pathway) {
        return LEADERS.getOrDefault(pathway, 1.0);
    }

    /** "born", "good", "fair" or "poor", for the screen. */
    public static String leader(String pathway) {
        double l = leadership(pathway);
        return l >= 1.4 ? "born" : l >= 1.1 ? "good" : l >= 0.9 ? "fair" : "poor";
    }

    /** How many subordinates a member can hold: none before Sequence 7. */
    public static int mayLead(Member m) {
        return m.sequence > 7 ? 0 : Math.max(1, (int) Math.round(leadership(m.pathway) * (8 - m.sequence)));
    }

    /** The most people who believe because of one member. */
    public static int mayPreachTo(Member m) {
        return (int) Math.round(leadership(m.pathway) * 12 * (10 - m.sequence));
    }

    /** 0.05 to 0.97. Half of it is rank against task; whoever trusts you tries harder, whoever only fears you less. */
    public static double chance(Member m, Job job, String key) {
        if (job == Job.ACT) return 1;
        double chance = 0.82 + 0.13 * (rank(job, key) - m.sequence) + (m.trust - 50) / 350.0 + Math.min(0.08, m.jobsDone * 0.01)
                + Math.min(0.15, 0.025 * m.led * leadership(m.pathway));
        return Mth.clamp(chance, 0.05, 0.97);
    }

    /** Ticks it takes. {@code minutes}: what an ordinary task takes. */
    public static long ticks(Member m, Job job, String key, double minutes) {
        double harder = job.potion() ? 1 + 0.2 * (9 - Math.max(0, sequenceOf(key))) : 1;
        double faster = (1 - 0.06 * (9 - m.sequence)) * (1 - Math.min(0.3, 0.05 * m.led));      // many hands
        return Math.max(200, (long) (minutes * 1200 * job.time * harder * faster));
    }

    /** LOTM fills its recipes at the start of a client only. Whoever needs them first on a server must fill the formula items too. */
    public static void readyRecipes() {
        if (PotionRecipes.initialized) return;
        PotionRecipes.initPotionRecipes();
        PotionRecipeItemHandler.initializeRecipes();
    }

    @Nullable
    public static PotionRecipe recipe(String pathway, int sequence) {
        readyRecipes();
        for (PotionRecipe r : PotionRecipes.RECIPES) {
            if (r.potion().getPathway().equals(pathway) && r.potion().getSequence() == sequence) return r;
        }
        return null;
    }

    /** What a member brings from a task that went well; empty for those that bring no things. */
    public static List<ItemStack> haul(Member m, Job job, String key, RandomSource random) {
        List<ItemStack> out = new ArrayList<>();
        boolean devoted = m.trust >= 70;
        switch (job) {
            case INGREDIENTS -> {
                PotionRecipe r = recipe(pathwayOf(key), sequenceOf(key));
                if (r == null) break;
                for (ItemStack s : r.supplementaryIngredients()) if (!s.isEmpty() && (devoted || random.nextInt(10) < 8)) out.add(s.copy());
                if (random.nextDouble() < 0.35 + m.trust / 200.0 || out.isEmpty()) out.add(r.mainIngredient().copy());
                if (random.nextDouble() < 0.12 * m.led) out.add(r.mainIngredient().copy());
            }
            case RECIPE -> add(out, PotionRecipeItemHandler.selectRecipeOfPathwayAndSequence(pathwayOf(key), sequenceOf(key)));
            case CHARACTERISTIC -> add(out, BeyonderCharacteristicItemHandler.selectCharacteristicOfPathwayAndSequence(pathwayOf(key), sequenceOf(key)));
            case ORES -> {
                Ore ore = ORES.get(key);
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(key));
                double n = ore.amount * (1 + 0.3 * Math.max(0, ore.rank - m.sequence)) * (0.8 + random.nextDouble() * 0.5) * (devoted ? 1.25 : 1) * (1 + 0.1 * m.led);
                for (int left = Math.max(1, (int) Math.round(n)); left > 0; left -= 64) out.add(new ItemStack(item, Math.min(64, left)));
            }
            case EARN -> {
                int soli = (int) ((14 + (9 - m.sequence) * (9 - m.sequence) * 9 + random.nextInt(12)) * (devoted ? 1.3 : 1) * (1 + 0.15 * m.led));
                if (soli >= 20) out.add(new ItemStack(ModItems.ONE_POUND.get(), Math.min(64, soli / 20)));
                if (soli % 20 > 0) out.add(new ItemStack(ModItems.ONE_SOLI.get(), soli % 20));
            }
            default -> {}
        }
        return out;
    }

    private static void add(List<ItemStack> out, @Nullable Item item) {
        if (item != null) out.add(new ItemStack(item));
    }
}
