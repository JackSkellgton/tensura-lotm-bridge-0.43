package com.mcslop.tensuralotm.gametest;

import com.Maul.lotmmi.item.ModItems;
import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import com.mcslop.tensuralotm.compat.CreepingHungerLink;
import com.mcslop.tensuralotm.compat.TensuraSouls;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Game test steps that touch LOTM Mystical Item classes; only called when that mod is loaded. */
final class LotmmiTestSupport {
    /** Arrodes' Tensura answers, and Creeping Hunger eating a magic crystal (ArrodesTensura, CoreFeeding). */
    static String packAnswers(ServerPlayer p, LivingEntity boss, ItemStack crystal) {
        StringBuilder bad = new StringBuilder();
        var where = com.mcslop.tensuralotm.compat.ArrodesTensura.answer(p, "Arrodes, where is the nearest boss?");
        if (where == null || !where.get(0).contains(boss.getDisplayName().getString())) bad.append(" boss=").append(where);
        var skills = com.mcslop.tensuralotm.compat.ArrodesTensura.answer(p, "what are my unique skills?");
        if (skills == null || skills.isEmpty()) bad.append(" skills=").append(skills);
        var axe = com.mcslop.tensuralotm.compat.ArrodesTensura.answer(p, "tell me about Rhitta");
        if (axe == null || !axe.get(0).contains("Rhitta")) bad.append(" rhitta=").append(axe);
        var recipe = com.mcslop.tensuralotm.compat.ArrodesTensura.answer(p, "what is the recipe of the seer potion");
        if (recipe != null) bad.append(" recipe should be hers=").append(recipe);

        ItemStack glove = new ItemStack(ModItems.CREEPING_HUNGER.get());
        long now = p.level().getGameTime();
        glove.set(com.Maul.lotmmi.data.ModDataComponents.LAST_FED_TICK.get(), now - 30_000L);
        var fed = com.mcslop.tensuralotm.compat.CoreFeeding.feed(p, glove, crystal, 8);
        Long after = glove.get(com.Maul.lotmmi.data.ModDataComponents.LAST_FED_TICK.get());
        if (fed == null || after == null || after != now) bad.append(" hunger=").append(after).append(" vs ").append(now);
        return bad.isEmpty() ? "ok" : bad.toString();
    }

    static String graze(ServerPlayer player, LivingEntity strong, LivingEntity weak) {
        ItemStack glove = new ItemStack(ModItems.CREEPING_HUNGER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, glove);
        glove = player.getMainHandItem();
        int seq = TensuraSouls.sequence(strong);
        String pathway = TensuraSouls.pathway(strong);
        boolean weakRefused = !CreepingHungerItem.grazeSoul(player, weak, glove);
        boolean grazed = CreepingHungerItem.grazeSoul(player, strong, glove);
        var souls = CreepingHungerItem.getSouls(glove);
        boolean stored = souls.size() == 1 && souls.get(0).ownerUUID().equals(strong.getUUID().toString())
                && souls.get(0).sequence() == seq && !souls.get(0).abilityIds().isEmpty();
        boolean lent = CreepingHungerLink.lendSkill(player, strong);
        long lentCount = lentSkills(player);
        // release the soul: the lent skill must go with it
        CreepingHungerItem.setSouls(glove, new java.util.ArrayList<>());
        player.tickCount = 100;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        long afterRelease = lentSkills(player);
        String detail = "seq=" + seq + " pathway=" + pathway + " weakRefused=" + weakRefused + " grazed=" + grazed
                + " stored=" + stored + " lent=" + lent + "(" + lentCount + ") afterRelease=" + afterRelease;
        boolean ok = seq == 5 && weakRefused && grazed && stored && lent && lentCount == 1 && afterRelease == 0;
        return (ok ? "ok " : "FAILED ") + detail;
    }

    /** The server half of the soul-cycle keys must accept the ordinary Creeping Hunger. */
    static String cycleWithPlainGlove(ServerPlayer player) {
        ItemStack glove = new ItemStack(ModItems.CREEPING_HUNGER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, glove);
        try {
            var m = Class.forName("com.Maul.lotmmi.network.packets.toServer.CycleSoulPacket").getDeclaredMethod("findAwakenedGlove", ServerPlayer.class);
            m.setAccessible(true);
            ItemStack found = (ItemStack) m.invoke(null, player);
            boolean ok = !found.isEmpty() && found.getItem() instanceof CreepingHungerItem;
            return (ok ? "ok " : "FAILED ") + "plain glove found=" + !found.isEmpty();
        } catch (ReflectiveOperationException e) {
            return "FAILED " + e;
        }
    }

    private static long lentSkills(ServerPlayer player) {
        return SkillAPI.getSkillsFrom(player).getLearnedSkills().stream()
                .map(ManasSkillInstance::getTag)
                .filter(t -> t != null && t.contains(CreepingHungerLink.SOUL_TAG)).count();
    }

    private LotmmiTestSupport() {}
}
