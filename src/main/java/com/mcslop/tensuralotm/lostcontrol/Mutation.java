package com.mcslop.tensuralotm.lostcontrol;

import net.minecraft.world.entity.EntityDimensions;

import java.util.Locale;

/**
 * What a human body turns into when its Beyonder loses control, by pathway. Demigods do not use these: from Sequence 4
 * they take the creature form LOTMCraft has for their pathway.
 */
public enum Mutation {
    /** Limbs of flesh out of the back. Every pathway without a shape of its own. */
    LIMBS(0.6f, 1.8f, 1.0, 0),
    /** Old Neil: a heap of flesh that sees everything, with what is left of a person on top. Do not look at it. */
    EYES(1.5f, 2.3f, 0.6, 240),
    /** Runs on all fours and leaps. */
    BEAST(1.1f, 1.2f, 1.3, 130),
    /** Falls apart into the worms its spirit is made of; they drag its prey in. */
    WORMS(0.8f, 1.9f, 0.95, 160),
    /** Life that does not stop growing: roots hold the prey, and what it loses feeds the bloom. */
    BLOOM(0.9f, 2.1f, 0.8, 200),
    /** Pale, hollow and silent under its hair. It is behind you. */
    HOLLOW(0.6f, 2.2f, 1.05, 170);

    public final EntityDimensions size;
    /** Walking speed against that of an ordinary lost one. */
    public final double speed;
    /** Ticks between two uses of its own attack, 0 for none. */
    public final int cooldown;

    Mutation(float width, float height, double speed, int cooldown) {
        this.size = EntityDimensions.scalable(width, height).withEyeHeight(height * 0.88f);
        this.speed = speed;
        this.cooldown = cooldown;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Mutation of(String pathway) {
        return switch (pathway) {
            case "hermit", "white_tower", "visionary" -> EYES;             // those who see and know too much
            case "red_priest", "abyss", "twilight_giant", "chained" -> BEAST;
            case "fool", "error", "door" -> WORMS;
            case "mother", "moon" -> BLOOM;
            case "darkness", "death", "demoness" -> HOLLOW;
            default -> LIMBS;
        };
    }

    public static Mutation byId(String id) {
        for (Mutation m : values()) if (m.id().equals(id)) return m;
        return LIMBS;
    }
}
