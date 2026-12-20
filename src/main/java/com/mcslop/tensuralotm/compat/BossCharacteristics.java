package com.mcslop.tensuralotm.compat;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItem;
import de.jakob.lotm.beyonders.potions.BeyonderCharacteristicItemHandler;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.List;

/**
 * Tensura's bosses and unique monsters carry a Beyonder characteristic that fits their nature when a player slays them:
 * the Storm Dragon leaves a Tyrant characteristic, Ifrit a Red Priest one, a wraith a Death one. Bosses always drop
 * one; a unique monster (Tensura Unique Monsters' tag) sometimes does. Its Sequence follows the creature's strength.
 */
public final class BossCharacteristics {
    private BossCharacteristics() {}

    /** Tensura Unique Monsters marks its unique mobs with this entity tag. */
    public static final String UNIQUE_TAG = "tr_unique_monster";

    /** Keyword in the entity id, pathway. Checked in order: named beings first, then kinds of creature. */
    private static final String[][] NATURE = {
            {"veldora", "tyrant"}, {"storm", "tyrant"}, {"charybdis", "tyrant"}, {"thunder", "tyrant"}, {"kraken", "tyrant"},
            {"velzard", "demoness"}, {"ice", "demoness"}, {"frost", "demoness"}, {"snow", "demoness"},
            {"velgrynd", "red_priest"}, {"ifrit", "red_priest"}, {"shizu", "red_priest"}, {"salamander", "red_priest"},
            {"flame", "red_priest"}, {"fire", "red_priest"}, {"carrion", "red_priest"}, {"tiger", "red_priest"},
            {"hound", "red_priest"}, {"wolf", "red_priest"}, {"toro", "red_priest"}, {"bear", "red_priest"},
            {"hinata", "sun"}, {"holy", "sun"}, {"angel", "sun"}, {"knight", "justiciar"}, {"luminous", "darkness"},
            {"vampire", "darkness"}, {"night", "darkness"}, {"orc", "abyss"}, {"demon", "abyss"}, {"daemon", "abyss"},
            {"devil", "abyss"}, {"labyrinth", "death"}, {"undead", "death"}, {"skeleton", "death"}, {"zombie", "death"},
            {"ghost", "death"}, {"wraith", "death"}, {"lich", "death"}, {"spirit", "death"}, {"colossus", "paragon"},
            {"golem", "paragon"}, {"giant", "twilight_giant"}, {"ogre", "twilight_giant"}, {"dragon", "visionary"},
            {"slime", "mother"}, {"fairy", "mother"}, {"dryad", "mother"}, {"treant", "mother"}, {"spider", "error"},
            {"tarantula", "error"}, {"snake", "error"}, {"otherworlder", "fool"}, {"tanimura", "fool"}, {"ryusei", "fool"},
            {"tachibana", "fool"}, {"mizutani", "fool"}, {"taguchi", "fool"}, {"furuki", "fool"}, {"lauren", "fool"},
            {"folgen", "justiciar"}, {"bat", "darkness"}, {"lizard", "twilight_giant"}};

    /** The pathway a creature's nature points to. Unknown kinds get a fixed pathway chosen from their id. */
    public static String natureOf(ResourceLocation id) {
        String path = id.getPath();
        List<String> words = List.of(path.split("[_/]"));
        for (String[] pair : NATURE) {
            // Short words must be whole words ("ice" is not in "novice", "bat" not in "combat").
            boolean hit = pair[0].length() > 4 ? path.contains(pair[0]) : words.contains(pair[0]);
            if (hit && BeyonderData.implementedPathways.contains(pair[1])) return pair[1];
        }
        List<String> all = BeyonderData.implementedPathways;
        return all.get(Math.floorMod(id.toString().hashCode(), all.size()));
    }

    /** Stronger creatures carry purer characteristics. */
    public static int sequenceFor(float maxHealth, boolean boss) {
        int seq;
        if (maxHealth >= 5000) seq = 1;
        else if (maxHealth >= 2000) seq = 2;
        else if (maxHealth >= 800) seq = 3;
        else if (maxHealth >= 300) seq = 4;
        else if (maxHealth >= 120) seq = 5;
        else if (maxHealth >= 60) seq = 6;
        else seq = 7;
        return boss ? seq : Math.min(9, seq + 1);
    }

    public static boolean isTensuraBeing(ResourceLocation id) {
        String ns = id.getNamespace();
        return ns.equals("tensura") || ns.equals("trnightmare") || ns.startsWith("tensura_") || ns.startsWith("tr_");
    }

    /** The characteristic this creature carries, or EMPTY. Falls back to weaker Sequences the pathway has. */
    public static ItemStack characteristicFor(LivingEntity e) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        String pathway = natureOf(id);
        for (int seq = sequenceFor(e.getMaxHealth(), LordOfMysteriesSkill.isBoss(e)); seq <= 9; seq++) {
            BeyonderCharacteristicItem item = BeyonderCharacteristicItemHandler.selectCharacteristicOfPathwayAndSequence(pathway, seq);
            if (item != null) return new ItemStack(item);
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity e = event.getEntity();
        if (!BridgeConfig.BOSS_CHARACTERISTICS.get() || !(e.level() instanceof ServerLevel level)) return;
        if (!(event.getSource().getEntity() instanceof Player) || e instanceof Player || BeyonderData.isBeyonder(e)) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        boolean unique = e.getTags().contains(UNIQUE_TAG);
        if (!unique && !isTensuraBeing(id)) return;
        boolean boss = LordOfMysteriesSkill.isBoss(e);
        if (!boss && !(unique && level.random.nextDouble() < BridgeConfig.BOSS_CHARACTERISTIC_CHANCE.get())) return;

        ItemStack stack = characteristicFor(e);
        if (stack.isEmpty()) return;
        ItemEntity drop = new ItemEntity(level, e.getX(), e.getY() + 0.5, e.getZ(), stack);
        drop.setGlowingTag(true);
        event.getDrops().add(drop);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, e.getX(), e.getY() + 1, e.getZ(), 30, 0.4, 0.8, 0.4, 0.03);
    }
}
