package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;

/**
 * Klein's Sealed Artifacts from Lord of the Mysteries, made for the bridge:
 *  - Death Knell, the Grade 2 Red Priest revolver (DeathKnellItem)
 *  - "Magic Mirror" Arrodes, the Grade 1 mirror that answers questions and asks one back (ArrodesItem)
 *  - the Sun Brooch, the Grade 2 sunbird that casts a Solar High Priest's spells (SunBroochItem)
 *  - the Biological Poison Bottle, Grade 2, poison for everyone near it (PoisonBottleItem)
 *  - the Antigonus Family Puppet, Grade 2, which makes puppets of others (AntigonusPuppetItem)
 *  - the Spirit Medium's Mirror, Grade 3, and what looks back out of it (SpiritMirrorItem)
 * None is craftable. The brooch lies in desert pyramids and buried treasure, or with a wandering trader; the bottle in
 * jungle temples, igloos and abandoned mineshafts. Death Knell turns up in bastions, outposts and dungeons, or with a wandering trader (Klein bought
 * it from a retired adventurer); Arrodes waits in ancient cities, stronghold libraries and woodland mansions
 * (data/tensuralotm/loot_modifiers); the puppet in woodland mansions and igloos, the Spirit Medium's Mirror in stronghold crossings and dungeons.
 */
public final class ArtifactItems {
    private ArtifactItems() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TensuraLotm.MODID);
    /** One of Iron's Arms 'n Artifice's guns when that mod is installed, a plain item of our own when it is not. */
    public static final DeferredItem<Item> DEATH_KNELL = ITEMS.register("death_knell", () -> {
        Item.Properties properties = new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant();
        return net.neoforged.fml.ModList.get().isLoaded("irons_artifice")
                ? com.mcslop.tensuralotm.compat.irons.DeathKnellGun.create(properties) : new DeathKnellItem(properties);
    });
    public static final DeferredItem<ArrodesItem> ARRODES = ITEMS.register("arrodes",
            () -> new ArrodesItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<SunBroochItem> SUN_BROOCH = ITEMS.register("sun_brooch",
            () -> new SunBroochItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<PoisonBottleItem> POISON_BOTTLE = ITEMS.register("poison_bottle",
            () -> new PoisonBottleItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    /** What the Nighthawks of Tingen carry. */
    public static final DeferredItem<SunEmblemItem> SUN_EMBLEM = ITEMS.register("sun_emblem", () -> new SunEmblemItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<BloodVesselItem> BLOOD_VESSEL = ITEMS.register("blood_vessel", () -> new BloodVesselItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<SelenaAshesItem> SELENA_ASHES = ITEMS.register("selena_ashes", () -> new SelenaAshesItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    /** From the Church's vault under Tingen, and the Spirit Medium's. */
    public static final DeferredItem<AntigonusPuppetItem> ANTIGONUS_PUPPET = ITEMS.register("antigonus_puppet", () -> new AntigonusPuppetItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<SpiritMirrorItem> SPIRIT_MIRROR = ITEMS.register("spirit_mirror", () -> new SpiritMirrorItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TensuraLotm.MODID);
    /** The puppet set down, and what comes out of the mirror. */
    public static final DeferredHolder<EntityType<?>, EntityType<AntigonusPuppetItem.Doll>> DOLL = ENTITIES.register("antigonus_puppet",
            () -> EntityType.Builder.<AntigonusPuppetItem.Doll>of(AntigonusPuppetItem.Doll::new, MobCategory.MISC)
                    .sized(0.7f, 0.95f).clientTrackingRange(6).updateInterval(4).fireImmune().build("tensuralotm:antigonus_puppet"));
    public static final DeferredHolder<EntityType<?>, EntityType<SpiritMirrorItem.Shade>> SHADE = ENTITIES.register("mirror_shade",
            () -> EntityType.Builder.<SpiritMirrorItem.Shade>of(SpiritMirrorItem.Shade::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.9f).eyeHeight(1.65f).clientTrackingRange(6).updateInterval(2).fireImmune().noSave().build("tensuralotm:mirror_shade"));

    /** What a Transmigrator wakes up with: the way to the Sefirah Castle. */
    public static final DeferredItem<SilverPlateItem> SILVER_PLATE = ITEMS.register("silver_plate",
            () -> new SilverPlateItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    /** A boss the Lord of Mysteries has sealed. Nobody finds or crafts one. */
    public static final DeferredItem<SealedBeingItem> SEALED_BEING = ITEMS.register("sealed_being",
            () -> new SealedBeingItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    /** The guide to the bridge. Not an artifact, but this is where our items are registered. */
    public static final DeferredItem<GuidebookItem> GUIDEBOOK = ITEMS.register("guidebook", () -> new GuidebookItem(new Item.Properties().stacksTo(1)));

    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, TensuraLotm.MODID);
    /** The prophylactic made with the Biological Poison Bottle: its poison does nothing to you, but you are weaker. */
    public static final DeferredHolder<MobEffect, MobEffect> PROPHYLAXIS = EFFECTS.register("prophylaxis",
            () -> new MobEffect(MobEffectCategory.NEUTRAL, 0xb8a25a) { }
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, TensuraLotm.id("prophylaxis_strength"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, TensuraLotm.id("prophylaxis_speed"), -0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** The threads from Saint Selena's Ashes: whoever they hold does not move. */
    public static final DeferredHolder<MobEffect, MobEffect> BLACK_THREADS = EFFECTS.register("black_threads",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x1a1626) { }
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, TensuraLotm.id("black_threads_speed"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.FLYING_SPEED, TensuraLotm.id("black_threads_flight"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.JUMP_STRENGTH, TensuraLotm.id("black_threads_jump"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_SPEED, TensuraLotm.id("black_threads_hands"), -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** The threads of the Antigonus Family Puppet: half as fast at first, and then not at all. */
    public static final DeferredHolder<MobEffect, MobEffect> PUPPET_STRINGS = EFFECTS.register("puppet_strings",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x7a1620) { }
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, TensuraLotm.id("puppet_strings_speed"), -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.FLYING_SPEED, TensuraLotm.id("puppet_strings_flight"), -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.JUMP_STRENGTH, TensuraLotm.id("puppet_strings_jump"), -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_SPEED, TensuraLotm.id("puppet_strings_hands"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** What the Spirit Medium's Mirror calls out of the ground: cold hands that hold on and drain. */
    public static final DeferredHolder<MobEffect, MobEffect> PALE_HANDS = EFFECTS.register("pale_hands", () -> new MobEffect(MobEffectCategory.HARMFUL, 0xc9cfd2) {
        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return duration % 20 == 0;
        }

        @Override
        public boolean applyEffectTick(LivingEntity e, int amplifier) {
            e.hurt(e.damageSources().magic(), 1.5f + e.getMaxHealth() * 0.02f);
            return true;
        }
    }.addAttributeModifier(Attributes.MOVEMENT_SPEED, TensuraLotm.id("pale_hands_speed"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.FLYING_SPEED, TensuraLotm.id("pale_hands_flight"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, TensuraLotm.id("pale_hands_jump"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    private static final ResourceKey<CreativeModeTab> LOTM_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath("lotmcraft", "lotm_tab"));

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SHADE.get(), SpiritMirrorItem.Shade.attributes().build()));
        modBus.addListener(ArtifactItems::tabs);
        NeoForge.EVENT_BUS.addListener(ArtifactItems::wanderer);
        NeoForge.EVENT_BUS.register(DeathKnellItem.class);
        NeoForge.EVENT_BUS.register(ArrodesItem.class);
        NeoForge.EVENT_BUS.register(SunBroochItem.class);
        NeoForge.EVENT_BUS.register(PoisonBottleItem.class);
        NeoForge.EVENT_BUS.register(SunEmblemItem.class);
        NeoForge.EVENT_BUS.register(BloodVesselItem.class);
        NeoForge.EVENT_BUS.register(SelenaAshesItem.class);
        NeoForge.EVENT_BUS.register(AntigonusPuppetItem.class);
    }

    /** The line every artifact's description has: the key of LOTMCraft's artifact wheel works on it. */
    static net.minecraft.network.chat.Component wheelHint() {
        return net.minecraft.network.chat.Component.translatable("tensuralotm.wheel.hint",
                net.minecraft.network.chat.Component.keybind("key.beyonders.openArtifactWheel").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
    }

    /** LOTMCraft's key for using an ability uses them too, while one is held. Not Death Knell: a gun has its own trigger. */
    static net.minecraft.network.chat.Component useHint() {
        return net.minecraft.network.chat.Component.translatable("tensuralotm.use.hint",
                net.minecraft.network.chat.Component.keybind("key.beyonders.use_ability").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE)).withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
    }

    private static void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) e.accept(DEATH_KNELL.get());
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES || e.getTabKey().equals(LOTM_TAB)) e.accept(GUIDEBOOK.get());
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(ARRODES.get());
            e.accept(SUN_BROOCH.get());
            e.accept(POISON_BOTTLE.get());
            e.accept(SUN_EMBLEM.get());
            e.accept(BLOOD_VESSEL.get());
            e.accept(SELENA_ASHES.get());
            e.accept(ANTIGONUS_PUPPET.get());
            e.accept(SPIRIT_MIRROR.get());
            e.accept(SILVER_PLATE.get());
        }
        if (e.getTabKey().equals(LOTM_TAB)) {
            e.accept(DEATH_KNELL.get());
            e.accept(ARRODES.get());
            e.accept(SUN_BROOCH.get());
            e.accept(POISON_BOTTLE.get());
            e.accept(SUN_EMBLEM.get());
            e.accept(BLOOD_VESSEL.get());
            e.accept(SELENA_ASHES.get());
            e.accept(ANTIGONUS_PUPPET.get());
            e.accept(SPIRIT_MIRROR.get());
            e.accept(SILVER_PLATE.get());
        }
    }

    /** A wandering trader may carry Death Knell or the Sun Brooch, as the people Klein bought them from did. */
    private static void wanderer(WandererTradesEvent e) {
        e.getRareTrades().add((trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 48),
                Optional.of(new ItemCost(Items.GOLD_BLOCK, 4)), new ItemStack(SUN_BROOCH.get()), 1, 30, 0.05f));
        e.getRareTrades().add((trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 48),
                Optional.of(new ItemCost(Items.GOLD_INGOT, 8)), new ItemStack(DEATH_KNELL.get()), 1, 30, 0.05f));
    }
}
