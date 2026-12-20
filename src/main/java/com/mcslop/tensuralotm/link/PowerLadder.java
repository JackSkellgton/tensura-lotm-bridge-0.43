package com.mcslop.tensuralotm.link;

import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * One power ladder for both worlds. LOTM's Sequences and Tensura's EP are read onto the same scale, so a Saint
 * means the same in both and every system of the bridge (cross-system damage, piercing, NPC stats, EP of Beyonders,
 * Creeping Hunger's souls, Error's theft) agrees on who is stronger.
 *
 * Sequence             LOTM rank               EP from     Tensura at that level (mod EP = magicules + aura)
 *  9, 8                Low-Sequence            1k, 3k      goblins, orcs, direwolves
 *  7, 6, 5             Mid-Sequence            8k, 20k, 50k lesser/greater daemons, Orc Lord, otherworlders
 *  4, 3                Saints (demigods)       120k, 400k  Ifrit and the spirit lords, Orc Disaster; Hinata and
 *                                                          Gazel (~1M), Charybdis (~1.5M) at the top of Sequence 3
 *  2, 1                Angels                  2M, 8M      True Demon Lords, awakened heroes
 *  1 + Uniqueness      King of Angels          30M         "half a True God": the strongest Demon Lords
 *  0                   True God                100M        True Dragons and beyond
 *
 * Rank is a number: Sequence 9 = 0 ... Sequence 0 = 9, King of Angels 8.5. Tensura beings get a fractional rank from
 * their EP (log-scale between the steps), so a 1M EP Hinata is a high Sequence 3 (about rank 6.6), not an angel.
 */
public final class PowerLadder {
    /** EP at the bottom of each rank, index = rank (Sequence 9 ... Sequence 0). */
    public static final double[] EP_AT_RANK = {1_000, 3_000, 8_000, 20_000, 50_000, 120_000, 400_000, 2_000_000, 8_000_000, 100_000_000};
    /**
     * Extra max spiritual health (SHP) at each rank, index = rank. Beyonders live by their spirit, so they sit a step
     * above Tensura's own races of the same level (Kijin +100, Enlightened +300-460, Orc Disaster +980, Saint +3000,
     * Divine +6000) and next to the monsters of their rank: Nightmares' lesser angels (Seq 7) 305, arch angels (Seq 4)
     * ~2000, the Seq 2 Demon Lords 9-27k, the True Dragons (King of Angels level) 45-75k.
     */
    public static final double[] SPIRITUAL_HEALTH_AT_RANK = {50, 120, 250, 450, 900, 1_800, 4_000, 9_000, 15_000, 30_000};
    public static final double KING_OF_ANGELS_SPIRITUAL_HEALTH = 20_000;
    public static final double KING_OF_ANGELS_EP = 30_000_000;
    public static final double KING_OF_ANGELS_RANK = 8.5;

    public static double rankOfSequence(int seq) {
        if (seq < 0 || seq > 9) return -1;
        return 9 - seq;
    }

    /** EP a Beyonder of this Sequence stands at (the bridge gives Beyonder players this as Tensura EP). */
    public static double epOfSequence(int seq, boolean uniqueness) {
        if (seq < 0 || seq > 9) return 0;
        if (seq == 1 && uniqueness) return KING_OF_ANGELS_EP;
        return EP_AT_RANK[9 - seq];
    }

    /** Extra max spiritual health a Beyonder of this Sequence has. */
    public static double spiritualHealthOfSequence(int seq, boolean uniqueness) {
        if (seq < 0 || seq > 9) return 0;
        if (seq == 1 && uniqueness) return KING_OF_ANGELS_SPIRITUAL_HEALTH;
        return SPIRITUAL_HEALTH_AT_RANK[9 - seq];
    }

    /** Fractional rank for an EP amount; below 1k EP it goes under 0 (ordinary people and small animals). */
    public static double rankOfEp(double ep) {
        if (ep <= 0) return -1;
        if (ep < EP_AT_RANK[0]) return -1 + ep / EP_AT_RANK[0];
        for (int r = 0; r < EP_AT_RANK.length - 1; r++) {
            if (ep < EP_AT_RANK[r + 1]) {
                return r + Math.log(ep / EP_AT_RANK[r]) / Math.log(EP_AT_RANK[r + 1] / EP_AT_RANK[r]);
            }
        }
        // above a True God: keep climbing slowly (Great Old Ones, Veldanava...)
        return Math.min(10, 9 + Math.log10(ep / EP_AT_RANK[9]));
    }

    /** The Sequence an EP amount stands at, 9..0; 10 when below Sequence 9. */
    public static int sequenceOfEp(double ep) {
        double rank = rankOfEp(ep);
        if (rank < 0) return 10;
        return Math.max(0, 9 - (int) Math.floor(Math.min(rank, 9)));
    }

    public static double ep(LivingEntity e) {
        IExistence existence = TensuraStorages.getExistenceFrom(e);
        return existence == null ? 0 : existence.getEP();
    }

    public static boolean hasUniqueness(LivingEntity e) {
        return e instanceof Player p && p.hasData(ModAttachments.UNIQUENESS_COMPONENT)
                && p.getData(ModAttachments.UNIQUENESS_COMPONENT).hasUniqueness();
    }

    /**
     * Max health at each rank (index = rank), read from the Tensura monsters at that rank (Not Enough Bosses,
     * Nightmares, More Skills): Carrion 4k / Michael 8.5k at Seq 3, Luminous 8k at Seq 2, True Dragons 10k.
     */
    public static final double[] HEALTH_AT_RANK = {30, 45, 70, 130, 250, 600, 2_000, 6_000, 15_000, 50_000};

    /** Fractional rank for a max health amount (log scale between the steps). */
    public static double rankOfHealth(double hp) {
        if (hp < HEALTH_AT_RANK[0]) return -1;
        for (int r = 0; r < HEALTH_AT_RANK.length - 1; r++) {
            if (hp < HEALTH_AT_RANK[r + 1]) {
                return r + Math.log(hp / HEALTH_AT_RANK[r]) / Math.log(HEALTH_AT_RANK[r + 1] / HEALTH_AT_RANK[r]);
            }
        }
        return 9;
    }

    /**
     * Where this being stands: the higher of its Sequence and its EP. A monster whose EP was never set (boss phases,
     * projections and clones of add-on mods sit at 100 EP with thousands of health) is read from its health instead,
     * so it is not treated as a peasant.
     */
    public static double rank(LivingEntity e) {
        double ep = ep(e);
        double r = rankOfEp(ep);
        if (ep < EP_AT_RANK[0] && !(e instanceof Player) && e.getMaxHealth() >= 200) r = Math.max(r, rankOfHealth(e.getMaxHealth()));
        if (BeyonderData.isBeyonder(e)) {
            int seq = BeyonderData.getSequence(e);
            double s = rankOfSequence(seq);
            if (seq == 1 && hasUniqueness(e)) s = KING_OF_ANGELS_RANK;
            r = Math.max(r, s);
        }
        return r;
    }

    /** Sequence-equivalent of a being, 9..0 (10 when below Sequence 9). */
    public static int equivalentSequence(LivingEntity e) {
        if (BeyonderData.isBeyonder(e)) return BeyonderData.getSequence(e);
        return sequenceOfEp(ep(e));
    }

    /**
     * Damage multiplier when one power system strikes the other, from the rank gap. Each rank the target stands above
     * the attacker keeps only {@code perRankDown} of the hit (a Saint barely scratches an angel); each rank below adds
     * {@code perRankUp}, capped at {@code maxBoost}.
     */
    public static float gapMultiplier(double attackerRank, double targetRank, double perRankDown, double perRankUp, double maxBoost, double floor) {
        double gap = targetRank - attackerRank;
        if (gap > 0) return (float) Math.max(floor, Math.pow(perRankDown, gap));
        return (float) Math.min(maxBoost, 1 + perRankUp * -gap);
    }

    private PowerLadder() {}
}
