package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.artifact.AntigonusPuppetItem;
import com.mcslop.tensuralotm.artifact.ArrodesItem;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.ArtifactNet;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.PoisonBottleItem;
import com.mcslop.tensuralotm.artifact.BloodVesselItem;
import com.mcslop.tensuralotm.artifact.SelenaAshesItem;
import com.mcslop.tensuralotm.artifact.SpiritMirrorItem;
import com.mcslop.tensuralotm.artifact.SunBroochItem;
import com.mcslop.tensuralotm.artifact.SunEmblemItem;
import com.mcslop.tensuralotm.compat.CuriosLink;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.data.ModDataComponents;
import de.jakob.lotm.util.data.AbilityWheelClientData;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * LOTM Mystical Item's keys work on the bridge's artifacts too: introspect opens their screen, cycle left / right changes
 * Death Knell's mode or sends Arrodes to float and to rest. We read that mod's own key bindings (so rebinding them in its
 * category is enough) just before it does, and take a press only when one of our artifacts is meant, leaving every other
 * press to its items. Without that mod the same three keys are registered here.
 * <p>
 * LOTMCraft's own artifact keys work as well: its wheel key opens ArtifactWheel for whichever of our artifacts the player has, in
 * hand or not, its next-ability key does what cycle right does, and its key for using an ability uses the artifact in the main
 * hand (one in the off hand only while no ability is chosen). Not Death Knell, which is fired like any gun.
 * <p>
 * Introspect is G by default, and so are Iron's modifier menu, Curios' screen and (for some) LOTM's ability wheel: one press
 * would open them all. With the artifact in hand the press is ours alone. While Arrodes only floats, a shared key is left
 * to the others unless you sneak.
 */
public final class ArtifactKeys {
    private ArtifactKeys() {}

    private static final boolean LOTMMI = ModList.get().isLoaded("lotmmi");
    private static final boolean CURIOS = ModList.get().isLoaded("curios");
    private static KeyMapping[] own;

    enum Subject { KNELL, ARRODES, BROOCH, BOTTLE, EMBLEM, VESSEL, ASHES, PUPPET, MIRROR }

    private static Subject of(ItemStack stack) {
        if (DeathKnellItem.isGun(stack)) return Subject.KNELL;
        if (stack.getItem() instanceof ArrodesItem) return Subject.ARRODES;
        if (stack.getItem() instanceof SunBroochItem) return Subject.BROOCH;
        if (stack.getItem() instanceof SunEmblemItem) return Subject.EMBLEM;
        if (stack.getItem() instanceof BloodVesselItem) return Subject.VESSEL;
        if (stack.getItem() instanceof SelenaAshesItem) return Subject.ASHES;
        if (stack.getItem() instanceof AntigonusPuppetItem) return Subject.PUPPET;
        if (stack.getItem() instanceof SpiritMirrorItem) return Subject.MIRROR;
        return stack.getItem() instanceof PoisonBottleItem ? Subject.BOTTLE : null;
    }

    public static void register(RegisterKeyMappingsEvent event) {
        if (LOTMMI) return;
        own = new KeyMapping[]{key("introspect", GLFW.GLFW_KEY_G), key("cycle_left", GLFW.GLFW_KEY_LEFT), key("cycle_right", GLFW.GLFW_KEY_RIGHT)};
        for (KeyMapping k : own) event.register(k);
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.tensuralotm." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, code, "key.categories.tensuralotm");
    }

    static KeyMapping[] keys() {
        return LOTMMI ? LotmmiKeys.get() : own;
    }

    /** The name of one of the three keys (0 introspect, 1 left, 2 right), as it is bound now. */
    static Component label(int key) {
        KeyMapping[] keys = keys();
        return keys == null || keys[key] == null ? Component.literal("?") : keys[key].getTranslatedKeyMessage();
    }

    private static boolean theirs(ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("lotmmi");
    }

    private static Subject subject(LocalPlayer p) {
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        Subject held = of(main);
        if (held != null) return held;
        if (theirs(main) || theirs(off)) return null;
        held = of(off);
        if (held != null && held != Subject.KNELL) return held;            // the gun fires from the main hand only
        return ArtifactNet.FLOATING.containsKey(p.getId()) ? Subject.ARRODES : null;
    }

    /** The artifact of this kind the player has: in a hand, about them, or worn. Empty if they have none. */
    static ItemStack stack(LocalPlayer p, Subject subject) {
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        if (of(main) == subject) return main;
        if (subject == Subject.KNELL) return ItemStack.EMPTY;
        if (of(off) == subject) return off;
        for (ItemStack s : p.getInventory().items) if (of(s) == subject) return s;
        Item item = switch (subject) {
            case ARRODES -> ArtifactItems.ARRODES.get();
            case BROOCH -> ArtifactItems.SUN_BROOCH.get();
            case EMBLEM -> ArtifactItems.SUN_EMBLEM.get();
            default -> null;
        };
        return item != null && CURIOS ? CuriosLink.find(p, item) : ItemStack.EMPTY;
    }

    /** Our artifacts this player has at hand, the held one first. */
    private static List<Subject> all(LocalPlayer p) {
        List<Subject> out = new ArrayList<>();
        Subject first = subject(p);
        if (first != null) out.add(first);
        for (Subject s : Subject.values()) if (s != first && !stack(p, s).isEmpty()) out.add(s);
        return out;
    }

    /** LOTMCraft's own wheel answers for its sealed artifacts. */
    private static boolean lotmArtifact(LocalPlayer p) {
        return p.isHolding(s -> s.has(ModDataComponents.SEALED_ARTIFACT_DATA.get()));
    }

    /** The key of LOTMCraft's artifact wheel, as it is bound now. */
    static Component wheelLabel() {
        return LOTMCraft.openArtifactWheel == null ? Component.literal("?") : LOTMCraft.openArtifactWheel.getTranslatedKeyMessage();
    }

    /** LOTMCraft's two artifact keys: the wheel, and the next ability of the artifact in hand. */
    private static void lotmKeys(Minecraft mc, Subject subject) {
        boolean ours = subject != null && of(mc.player.getMainHandItem()) == subject;
        if (!ours && lotmArtifact(mc.player)) return;
        KeyMapping wheel = LOTMCraft.openArtifactWheel;
        if (wheel != null && wheel.consumeClick()) {            // LOTMCraft has no use for it now, so it may be spent on nothing
            List<Subject> all = all(mc.player);
            if (!all.isEmpty()) {
                take(wheel);
                for (KeyMapping other : sharers(wheel)) while (other.consumeClick()) { }
                mc.setScreen(new ArtifactWheel(all));
                return;
            }
        }
        if (subject == null) return;
        int next = take(LOTMCraft.nextArtifactAbilityKey);
        if (next > 0) {
            switch (subject) {
                case KNELL -> send("knell_cycle", "1");
                case ARRODES -> send("arrodes_float", "");
                default -> send(turn(subject), "1");
            }
        }
    }

    /** LOTMCraft's key for using the chosen ability: with an artifact in hand it uses that instead. */
    private static void useKey(LocalPlayer p) {
        Subject main = of(p.getMainHandItem()), off = of(p.getOffhandItem());
        if (main == Subject.KNELL) return;
        if (main == null) {
            int chosen = AbilityWheelClientData.getSelectedAbility();
            if (off == null || off == Subject.KNELL || chosen >= 0 && chosen < AbilityWheelClientData.getAbilityWheelAbilities().size()) return;
        }
        if (take(LOTMCraft.useSelectedAbilityKey) > 0) send("use", "");
    }

    /** What the cycle keys do to an artifact whose screen is the wheel: its next spell or form, or open and closed. */
    private static String turn(Subject subject) {
        return switch (subject) {
            case BROOCH -> "brooch_cycle";
            case EMBLEM -> "emblem_light";
            case VESSEL -> "vessel_cycle";
            case ASHES -> "ashes_open";
            case PUPPET -> "puppet_down";
            case MIRROR -> "mirror_show";
            default -> "bottle_open";
        };
    }

    private static void send(String action, String arg) {
        PacketDistributor.sendToServer(new ArtifactNet.Act(action, arg));
    }

    /** Other mods' bindings on the same key as this one. */
    private static List<KeyMapping> sharers(KeyMapping key) {
        List<KeyMapping> out = new ArrayList<>();
        if (key == null || key.isUnbound()) return out;
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            if (other != key && !other.isUnbound() && other.getKeyConflictContext().isActive() && other.getKey().equals(key.getKey()) && other.getKeyModifier() == key.getKeyModifier()) out.add(other);
        }
        return out;
    }

    /** Presses of this key since the last tick; the others on the same key do not hear of them. */
    private static int take(KeyMapping key) {
        int n = 0;
        while (key != null && key.consumeClick()) n++;
        if (n > 0) for (KeyMapping other : sharers(key)) while (other.consumeClick()) { }
        return n;
    }

    /** True while Arrodes, only floating, answers a key to sneaking players alone because something else is on it too. */
    static boolean sneakFor(int key) {
        KeyMapping[] keys = keys();
        return keys != null && !sharers(keys[key]).isEmpty();
    }

    /** Before the game looks at its own keys: the wheel key is L by default, and so is the Advancements screen. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        Subject subject = subject(mc.player);
        useKey(mc.player);
        lotmKeys(mc, subject);
        KeyMapping[] keys = keys();
        if (subject == null || keys == null || mc.screen != null) return;
        if (subject != Subject.KNELL && subject != Subject.ARRODES) {       // their screen is the wheel
            int step = take(keys[2]) - take(keys[1]);
            if (step != 0) send(turn(subject), step < 0 ? "-1" : "1");
            if (take(keys[0]) > 0) mc.setScreen(new ArtifactWheel(all(mc.player)));
            return;
        }
        boolean held = subject == Subject.KNELL || mc.player.isHolding(s -> s.getItem() instanceof ArrodesItem);
        boolean sneaking = mc.player.isShiftKeyDown();
        boolean open = (held || sneaking || !sneakFor(0)) && take(keys[0]) > 0;
        int turn = 0;
        if (held || sneaking || !sneakFor(1)) turn -= take(keys[1]);
        if (held || sneaking || !sneakFor(2)) turn += take(keys[2]);
        if (turn != 0) {
            PacketDistributor.sendToServer(subject == Subject.KNELL ? new ArtifactNet.Act("knell_cycle", turn < 0 ? "-1" : "1")
                    : new ArtifactNet.Act("arrodes_float", ""));
        }
        if (open) mc.setScreen(subject == Subject.KNELL ? new DeathKnellScreen() : new ArrodesScreen());
    }
}
