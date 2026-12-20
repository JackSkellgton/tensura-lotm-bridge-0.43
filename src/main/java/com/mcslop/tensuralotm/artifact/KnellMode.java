package com.mcslop.tensuralotm.artifact;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The ways to fire Death Knell (LOTM wiki): a plain shot; Weakness, with spirituality poured in; Lethal, with the hammer
 * cocked first; Slaughter, the weakness shot with the spirituality doubled for a shotgun spread; and Lethal Slaughter,
 * with it tripled. The chosen mode stays until it is changed (Mystical Item's cycle keys, its screen, or sneak + use).
 */
public enum KnellMode {
    NORMAL(0f, 1f, 1, false),
    WEAKNESS(0.02f, 1.6f, 1, false),
    LETHAL(0.03f, 2.5f, 1, true),
    SLAUGHTER(0.04f, 4.4f, 8, false),
    LETHAL_SLAUGHTER(0.06f, 6f, 8, true);

    /** Spirituality poured into one shot, as a share of the shooter's maximum. */
    public final float cost;
    /** Damage of the whole shot (all pellets together) against a plain one. */
    public final float damage;
    public final int pellets;
    /** Fired with the hammer cocked: it finds the weakness wherever you shoot, and three in a row are fatal. */
    public final boolean lethal;

    KnellMode(float cost, float damage, int pellets, boolean lethal) {
        this.cost = cost;
        this.damage = damage;
        this.pellets = pellets;
        this.lethal = lethal;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("tensuralotm.death_knell.mode." + id());
    }

    public Component info() {
        return Component.translatable("tensuralotm.death_knell.info." + id());
    }

    public KnellMode step(int by) {
        return values()[Math.floorMod(ordinal() + by, values().length)];
    }

    public static KnellMode of(String id) {
        for (KnellMode m : values()) if (m.id().equals(id)) return m;
        return NORMAL;
    }

    public static KnellMode of(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : NORMAL;
    }
}
