package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * LOTMCraft's key bindings next to Tensura's controls.
 *  - LOTM keys are kept: ability bar (1-9, Ctrl+1-9) and its hotbar toggle, next marionette, shared abilities,
 *    artifact wheel and abilities, ability wheel, Sefirot, main body, pathway info...
 *  - Removed (unbound and hidden from Controls), because Tensura's menu has tabs for them: the story journal,
 *    story map and story log keys, and the marionette and subordinate menu keys.
 *  - A LOTM key still on its LOTM default that collides with a Tensura key moves to a free key (FALLBACK).
 *    The same for LOTM Mystical Item: its soul-cycle keys (Z/X, Tensura's skill slots 1 and 2, so they never fired)
 *    move to the Left/Right arrow keys.
 *  - Once per marker: LOTM keys that older bridge versions unbound are put back on their LOTM defaults
 *    (v2 also brings back the ability bar keys and hotbar toggle that 0.2-0.4 removed).
 */
public final class KeyCleanup {
    private static final String LOTM_CATEGORY = "key.categories.beyonders";
    private static final String LOTMMI_CATEGORY = "key.categories.lotmmi";
    private static final String RESTORED_MARKER = "tensuralotm-keys-restored-v2";

    /** Free keys for LOTM defaults that collide with Tensura's (V dodge, X/Z/C slots, B menu, N naming, R race, Left Alt mode). */
    private static final Map<String, Integer> FALLBACK = Map.of(
            "key.beyonders.next_ability", GLFW.GLFW_KEY_RIGHT_BRACKET,
            "key.beyonders.previous_ability", GLFW.GLFW_KEY_LEFT_BRACKET,
            "key.beyonders.next_marionette", GLFW.GLFW_KEY_SEMICOLON,
            "key.beyonders.open_marionette_menu", GLFW.GLFW_KEY_BACKSLASH,
            "key.beyonders.use_shared_ability", GLFW.GLFW_KEY_APOSTROPHE,
            "key.beyonders.open_wheel_toggle", GLFW.GLFW_KEY_GRAVE_ACCENT,
            "key.beyonders.toggle_ability_hotbar", GLFW.GLFW_KEY_EQUAL,
            "key.lotmmi.cycle_soul_left", GLFW.GLFW_KEY_LEFT,
            "key.lotmmi.cycle_soul_right", GLFW.GLFW_KEY_RIGHT);

    /** Keys whose screens are tabs in Tensura's menu now. */
    private static final java.util.Set<String> REMOVED = java.util.Set.of(
            "key.lotmcraft.story_journal", "key.lotmcraft.story_map", "key.lotmcraft.story_log",
            "key.beyonders.open_marionette_menu", "key.beyonders.open_subordinate_menu");

    private static boolean isTensura(KeyMapping key) {
        return key.getName().startsWith("tensura.");
    }

    public static void apply() {
        Options options = Minecraft.getInstance().options;
        if (options == null || options.keyMappings == null) return;

        Path marker = FMLPaths.CONFIGDIR.get().resolve(RESTORED_MARKER);
        boolean restoreOnce = !Files.exists(marker);

        List<KeyMapping> kept = new ArrayList<>(options.keyMappings.length);
        int restored = 0, removed = 0;
        for (KeyMapping key : options.keyMappings) {
            if (REMOVED.contains(key.getName())) {
                key.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
                removed++;
            } else if (!LOTM_CATEGORY.equals(key.getCategory())) {
                kept.add(key);
            } else {
                if (restoreOnce && key.isUnbound() && !key.getDefaultKey().equals(InputConstants.UNKNOWN)) {
                    key.setToDefault();
                    restored++;
                }
                kept.add(key);
            }
        }

        // Move LOTM keys that are still on their default and collide with a Tensura key.
        for (KeyMapping key : kept) {
            boolean ours = LOTM_CATEGORY.equals(key.getCategory()) || LOTMMI_CATEGORY.equals(key.getCategory());
            if (!ours || key.isUnbound() || !key.isDefault()) continue;
            KeyMapping clash = null;
            for (KeyMapping other : kept) {
                if (isTensura(other) && !other.isUnbound() && key.same(other)) {
                    clash = other;
                    break;
                }
            }
            if (clash == null) continue;
            Integer free = FALLBACK.get(key.getName());
            InputConstants.Key target = free == null ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(free);
            if (free != null && isTaken(kept, key, target)) target = InputConstants.UNKNOWN;
            key.setKeyModifierAndCode(KeyModifier.NONE, target);
            TensuraLotm.LOGGER.info("LOTM key {} shared {} with {}; moved to {}", key.getName(),
                    clash.getTranslatedKeyMessage().getString(), clash.getName(), target.getDisplayName().getString());
        }

        options.keyMappings = kept.toArray(new KeyMapping[0]);
        KeyMapping.resetMapping();
        if (restoreOnce) {
            options.save(); // keep the restored keys
            try {
                Files.writeString(marker, "LOTM keys restored by tensuralotm. Delete this file to restore them again.\n");
            } catch (IOException e) {
                TensuraLotm.LOGGER.warn("Could not write {}", marker, e);
            }
        }
        TensuraLotm.LOGGER.info("LOTM keys: {} menu keys removed (Tensura menu tabs), {} restored to their LOTM defaults", removed, restored);
    }

    private static boolean isTaken(List<KeyMapping> all, KeyMapping self, InputConstants.Key key) {
        for (KeyMapping other : all) {
            if (other != self && !other.isUnbound() && other.getKey().equals(key)) return true;
        }
        return false;
    }

    private KeyCleanup() {}
}
