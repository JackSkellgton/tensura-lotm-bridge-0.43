package com.mcslop.tensuralotm.skill;

import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbility;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * LOTMCraft's ability pictures are small signs on nothing; beside Tensura's framed ones they look bare. On a client they get
 * one of the bridge's frames and a ground in their pathway's colour (client/FramedIcons paints that while the game runs, so
 * LOTMCraft's pictures stay LOTMCraft's). A server only ever sees the plain picture's name.
 */
public final class SkillIcons {
    private SkillIcons() {}

    public interface Painter {
        ResourceLocation paint(ResourceLocation plain, String frame, int color);
    }

    /** Set on the client alone. */
    @Nullable
    public static volatile Painter painter;

    static ResourceLocation framed(ResourceLocation plain, String frame, int color) {
        Painter p = painter;
        return p == null ? plain : p.paint(plain, frame, color);
    }

    static int color(@Nullable Ability ability) {
        return ability == null ? 0x7080a0 : color(ability.getRequirements());
    }

    static int color(@Nullable PassiveAbility ability) {
        return ability == null ? 0x7080a0 : color(ability.getRequirements());
    }

    /** The colour of the pathway that learns it last, which is the one it belongs to. */
    private static int color(Map<String, Integer> requirements) {
        if (requirements == null || requirements.isEmpty() || requirements.size() > 4) return 0x7080a0;
        return SkillFx.color(requirements.entrySet().stream().min(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey())).get().getKey());
    }
}
