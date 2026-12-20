package com.mcslop.tensuralotm.skill;

import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.events.custom.LuckSetEvent;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.data.PathwayInfos;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Powers of the Sefirah Castle's owner (LOTM's "sefirah_castle"), as Tensura skills; owning the castle grants them as
 * your Sequence allows, losing it takes them away (PlayerLink). Entering and leaving stays on LOTM's Sefirot key.
 *  - Gray Fog Veil (toggle, Seq 6): nobody else can change your luck, good or bad.
 *  - Gray Fog Vault (any owner): items kept above the gray fog. Opened inside the castle, or anywhere from Seq 1.
 *    Second mode (Seq 5): bestow the item in your hand on the being you look at.
 *  - Gray Fog Gaze (Seq 4): read the astral projection (pathway, Sequence) of the being you look at;
 *    second mode, Crimson Stars: sense the people around you and where they are.
 *  - Divine Kingdom (Seq 2): an embryonic divine kingdom around you for a while: you are empowered, enemies weakened.
 *  - Gray Fog Divination (any owner, in the castle): divine in any world, about far more than elsewhere (CastleDivination).
 *  - Tarot Club (any owner): the NPC Beyonders gathered at the castle's table, from anywhere (club/TarotClub).
 * And without a skill: inside the castle the owner is empowered from Seq 2, and from Seq 1 nothing can hurt them there.
 */
public class SefirahSkill extends Skill {
    public static final String CASTLE = "sefirah_castle";
    private static final int GRAY = 0x9aa3b5;
    private static final String VAULT_TAG = "tensuralotm_castle_vault";

    public enum Kind {
        GRAY_FOG_VEIL("gray_fog_veil", 6, true, 0, 1),
        GRAY_FOG_VAULT("gray_fog_vault", 9, false, 1, 2),
        GRAY_FOG_GAZE("gray_fog_gaze", 4, false, 2, 2),
        DIVINE_KINGDOM("divine_kingdom", 2, false, 90, 1),
        GRAY_FOG_DIVINATION("gray_fog_divination", 9, false, 0, 1),
        TAROT_CLUB("tarot_club", 9, false, 0, 1);

        public final String id;
        /** Highest Sequence that gets it (9 = any owner). */
        public final int sequence;
        public final boolean toggle;
        /** Tensura cooldowns are in seconds. */
        public final int cooldownSeconds;
        public final int modes;

        Kind(String id, int sequence, boolean toggle, int cooldownSeconds, int modes) {
            this.id = id;
            this.sequence = sequence;
            this.toggle = toggle;
            this.cooldownSeconds = cooldownSeconds;
            this.modes = modes;
        }
    }

    private final Kind kind;

    public SefirahSkill(Kind kind) {
        super(SkillType.UNIQUE);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static boolean ownsCastle(ServerPlayer player) {
        return CASTLE.equals(SefirahHandler.getClaimedSefirot(player));
    }

    private static int sequence(Player player) {
        return BeyonderData.isBeyonder(player) ? BeyonderData.getSequence(player) : 10;
    }

    /** Should this player have the skill right now? */
    public boolean deserves(ServerPlayer player) {
        return ownsCastle(player) && sequence(player) <= kind.sequence;
    }

    // ---- Tensura skill -------------------------------------------------------------------------

    @Override
    public int getModes(ManasSkillInstance instance) {
        return kind.modes;
    }

    @Override
    public int nextMode(LivingEntity entity, ManasSkillInstance instance, int mode, boolean reverse) {
        int n = availableModes(entity);
        return n <= 1 ? 0 : Math.floorMod(mode + (reverse ? -1 : 1), n);
    }

    private int availableModes(LivingEntity entity) {
        if (kind == Kind.GRAY_FOG_VAULT && entity instanceof Player p && sequence(p) > 5) return 1; // bestowal from Seq 5
        return kind.modes;
    }

    @Override
    public String getModeId(ManasSkillInstance instance, int mode) {
        return modeKey(mode);
    }

    private String modeKey(int mode) {
        return switch (kind) {
            case GRAY_FOG_VAULT -> mode == 1 ? "bestow" : "open";
            case GRAY_FOG_GAZE -> mode == 1 ? "crimson_stars" : "projection";
            default -> "default";
        };
    }

    @Override
    public Component getModeName(ManasSkillInstance instance, int mode) {
        if (kind.modes <= 1) return getName();
        return Component.translatable("tensuralotm.sefirah." + kind.id + "." + modeKey(mode));
    }

    @Override
    public boolean canBeToggled(ManasSkillInstance instance, LivingEntity entity) {
        return kind.toggle;
    }

    @Override
    public void onToggleOn(ManasSkillInstance instance, LivingEntity entity) {
        if (entity instanceof ServerPlayer p) SkillFx.veil(p, true);
    }

    @Override
    public void onToggleOff(ManasSkillInstance instance, LivingEntity entity) {
        if (entity instanceof ServerPlayer p) SkillFx.veil(p, false);
    }

    @Override
    public boolean canActivateSkill(ManasSkillInstance instance, LivingEntity entity, int mode) {
        return !kind.toggle && super.canActivateSkill(instance, entity, mode);
    }

    @Override
    public double getMagiculeCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public double getAuraCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0;
    }

    @Override
    public void onPressed(ManasSkillInstance instance, LivingEntity entity, int keyNumber, int mode) {
        if (!(entity instanceof ServerPlayer player) || kind.toggle) return;
        if (player.containerMenu != player.inventoryMenu) return;
        boolean used = switch (kind) {
            case GRAY_FOG_VAULT -> mode == 1 ? bestow(player) : openVault(player);
            case GRAY_FOG_GAZE -> mode == 1 ? crimsonStars(player) : gaze(player);
            case DIVINE_KINGDOM -> divineKingdom(player);
            case GRAY_FOG_DIVINATION -> divine(player);
            case TAROT_CLUB -> com.mcslop.tensuralotm.club.TarotClub.open(player, null);
            default -> false;
        };
        if (used && kind.cooldownSeconds > 0) instance.setCoolDown(kind.cooldownSeconds, mode);
        instance.markDirty();
    }

    // ---- Vault and bestowal ---------------------------------------------------------------------

    private static boolean openVault(ServerPlayer player) {
        boolean inCastle = SefirahHandler.isInSefirot(player, CASTLE);
        if (!inCastle && sequence(player) > 1) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.vault.far").withColor(GRAY));
            return false;
        }
        SimpleContainer vault = new SimpleContainer(27) {
            @Override
            public void stopOpen(Player p) {
                super.stopOpen(p);
                saveVault(player, this);
            }
        };
        loadVault(player, vault);
        SkillFx.vault(player);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, vault),
                Component.translatable("tensuralotm.sefirah.gray_fog_vault")));
        return true;
    }

    private static boolean divine(ServerPlayer player) {
        if (com.mcslop.tensuralotm.link.CastleDivination.open(player, com.mcslop.tensuralotm.link.CastleDivination.Subject.PLACES)) return true;
        AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.divination.far").withColor(GRAY));
        return false;
    }

    /** What lies in the vault, to look at only. */
    public static List<ItemStack> vaultItems(ServerPlayer player) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(player.getPersistentData().getCompound(VAULT_TAG), items, player.registryAccess());
        return items;
    }

    private static void loadVault(ServerPlayer player, SimpleContainer vault) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(player.getPersistentData().getCompound(VAULT_TAG), items, player.registryAccess());
        // the vault is above the gray fog wherever it is opened from: what lies in it takes on the castle's aura
        String owner = player.getGameProfile().getName();
        for (ItemStack stack : items) com.mcslop.tensuralotm.link.CastleAura.inside(stack, owner, player.level().getGameTime());
        for (int i = 0; i < items.size(); i++) vault.setItem(i, items.get(i));
    }

    private static void saveVault(ServerPlayer player, SimpleContainer vault) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) {
            items.set(i, vault.getItem(i));
            com.mcslop.tensuralotm.link.CastleAura.inside(items.get(i), player.getGameProfile().getName(), player.level().getGameTime());
        }
        player.getPersistentData().put(VAULT_TAG, ContainerHelper.saveAllItems(new CompoundTag(), items, player.registryAccess()));
    }

    private static boolean bestow(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.bestow.empty").withColor(GRAY));
            return false;
        }
        LivingEntity target = lookedAt(player, 64);
        if (!(target instanceof Player receiver)) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.gaze.nothing").withColor(GRAY));
            return false;
        }
        ItemStack gift = held.copy();
        held.setCount(0);
        if (!receiver.getInventory().add(gift)) receiver.drop(gift, false);
        SkillFx.bestow(player, receiver);
        AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.bestow.done", gift.getHoverName(), receiver.getDisplayName()).withColor(GRAY));
        AbilityUtil.sendActionBar(receiver, Component.translatable("tensuralotm.sefirah.bestow.received", gift.getHoverName()).withColor(GRAY));
        return true;
    }

    // ---- Gaze and Crimson Stars ----------------------------------------------------------------

    private static boolean gaze(ServerPlayer player) {
        LivingEntity target = lookedAt(player, 48);
        if (target == null) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.gaze.nothing").withColor(GRAY));
            return false;
        }
        boolean hidden = target instanceof ServerPlayer other && SefirahHandler.hasSefirot(other) && other != player;
        SkillFx.gaze(player, target, hidden);
        if (hidden) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.gaze.hidden", target.getDisplayName()).withColor(GRAY));
            return true;
        }
        if (!BeyonderData.isBeyonder(target)) {
            AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.gaze.mundane", target.getDisplayName()).withColor(GRAY));
            return true;
        }
        String pathway = BeyonderData.getPathway(target);
        int seq = BeyonderData.getSequence(target);
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        String path = info != null ? info.getName() : pathway;
        String seqName = info != null ? info.getSequenceName(seq) : "";
        int color = info != null ? info.color() : GRAY;
        AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.gaze.beyonder",
                target.getDisplayName(), path, seq, seqName).withColor(color));
        return true;
    }

    private static boolean crimsonStars(ServerPlayer player) {
        List<ServerPlayer> others = new ArrayList<>(player.serverLevel().players());
        others.removeIf(p -> p == player || p.isSpectator() || p.distanceTo(player) > 1000 || SefirahHandler.hasSefirot(p));
        others.sort(Comparator.comparingDouble(p -> p.distanceTo(player)));
        boolean tokens = tokenHolders(player);
        SkillFx.stars(player, others);
        if (others.isEmpty()) {
            if (!tokens) player.displayClientMessage(Component.translatable("tensuralotm.sefirah.stars.none").withColor(GRAY), false);
            return true;
        }
        player.displayClientMessage(Component.translatable("tensuralotm.sefirah.stars.title").withColor(GRAY), false);
        for (ServerPlayer p : others.subList(0, Math.min(8, others.size()))) {
            Vec3 d = p.position().subtract(player.position());
            player.displayClientMessage(Component.translatable("tensuralotm.sefirah.stars.entry", p.getDisplayName(),
                    (int) p.distanceTo(player), direction(d)).withColor(0xc0392b), false);
        }
        return true;
    }

    /** Whoever carries something with this owner's castle aura stands out, in any world (Klein found his swallowed cigar case so). */
    public static boolean tokenHolders(ServerPlayer player) {
        boolean any = false;
        for (ServerPlayer p : player.server.getPlayerList().getPlayers()) {
            if (p == player || p.isSpectator()) continue;
            ItemStack token = com.mcslop.tensuralotm.link.CastleAura.token(p, player.getGameProfile().getName());
            if (token.isEmpty()) continue;
            any = true;
            player.displayClientMessage(Component.translatable("tensuralotm.sefirah.stars.token", p.getDisplayName(), token.getHoverName(),
                    p.getBlockX(), p.getBlockY(), p.getBlockZ(), p.level().dimension().location().toString()).withColor(0xe0a040), false);
        }
        return any;
    }

    private static String direction(Vec3 d) {
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        double angle = Math.toDegrees(Math.atan2(-d.x, d.z));
        return names[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }

    // ---- Divine Kingdom ------------------------------------------------------------------------

    private static final int KINGDOM_TICKS = 20 * 30;
    private static final double KINGDOM_RADIUS = 20;
    private static final Map<UUID, KingdomState> KINGDOMS = new ConcurrentHashMap<>();

    private record KingdomState(Vec3 center, long until) {}

    private static boolean divineKingdom(ServerPlayer player) {
        KINGDOMS.put(player.getUUID(), new KingdomState(player.position(), player.level().getGameTime() + KINGDOM_TICKS));
        com.mcslop.tensuralotm.link.Cutscenes.kingdom(player, KINGDOM_TICKS);
        SkillFx.kingdom(player, KINGDOM_RADIUS);
        AbilityUtil.sendActionBar(player, Component.translatable("tensuralotm.sefirah.kingdom.start").withColor(GRAY));
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        KingdomState k = KINGDOMS.get(player.getUUID());
        if (k != null) {
            if (player.level().getGameTime() > k.until()) {
                KINGDOMS.remove(player.getUUID());
                SkillFx.kingdomFalls(player.serverLevel(), k.center(), KINGDOM_RADIUS);
            } else {
                tickKingdom(player, k);
            }
        }
        // Above the gray fog the owner is close to an angel (Seq 2) and untouchable (Seq 1)
        if (player.tickCount % 40 == 0 && ownsCastle(player) && SefirahHandler.isInSefirot(player, CASTLE) && sequence(player) <= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 2, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 2, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false));
        }
    }

    private static void tickKingdom(ServerPlayer owner, KingdomState k) {
        ServerLevel level = owner.serverLevel();
        if (owner.tickCount % 40 == 0) SkillFx.kingdomStands(level, k.center(), KINGDOM_RADIUS);
        AABB box = new AABB(k.center(), k.center()).inflate(KINGDOM_RADIUS);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && e.position().distanceTo(k.center()) <= KINGDOM_RADIUS)) {
            if (e == owner) {
                e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 2, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 1, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30, 1, true, false));
            } else if (!e.isAlliedTo(owner)) {
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 1, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, true, false));
            }
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().getEntity() == null || event.getSource().getEntity() == player) return;
        if (sequence(player) <= 1 && ownsCastle(player) && SefirahHandler.isInSefirot(player, CASTLE)) event.setCanceled(true);
    }

    public static boolean kingdomActive(Player player) {
        KingdomState k = KINGDOMS.get(player.getUUID());
        return k != null && player.level().getGameTime() <= k.until();
    }

    // ---- Gray Fog Veil -------------------------------------------------------------------------

    public static boolean veiled(LivingEntity entity) {
        if (!(entity instanceof Player)) return false;
        var storage = SkillAPI.getSkillsFrom(entity);
        if (storage == null) return false;
        SefirahSkill veil = BridgeSkills.sefirah().stream().filter(s -> s.kind == Kind.GRAY_FOG_VEIL).findFirst().orElse(null);
        return veil != null && storage.getSkill(veil).map(ManasSkillInstance::isToggled).orElse(false);
    }

    /** The fog blocks both misfortune and good luck that others try to set on you. */
    @SubscribeEvent
    public static void onLuckSet(LuckSetEvent event) {
        LivingEntity target = event.getTargetEntity();
        if (target == null || event.getSourceEntity() == null || event.getSourceEntity() == target) return;
        if (!veiled(target)) return;
        event.setCanceled(true);
        SkillFx.veilHeld(target);
    }

    // ---- Helpers --------------------------------------------------------------------------------

    private static LivingEntity lookedAt(Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1).scale(range));
        AABB box = player.getBoundingBox().expandTowards(player.getViewVector(1).scale(range)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> e instanceof LivingEntity && e != player && !e.isSpectator(), range * range);
        Entity e = hit == null ? null : hit.getEntity();
        return e instanceof LivingEntity living ? living : null;
    }

    // ---- Presentation --------------------------------------------------------------------------

    @Override
    public MutableComponent getName() {
        return Component.translatable("tensuralotm.sefirah." + kind.id);
    }

    @Override
    public MutableComponent getColoredName() {
        return getName().withColor(GRAY);
    }

    @Override
    public MutableComponent getSkillDescription() {
        return Component.translatable("tensuralotm.sefirah." + kind.id + ".description");
    }

    @Override
    public ResourceLocation getSkillIcon() {
        return com.mcslop.tensuralotm.TensuraLotm.id("textures/skill/" + kind.id + ".png");
    }
}
