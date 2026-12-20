package com.mcslop.tensuralotm.skill;

import com.mcslop.tensuralotm.link.PowerLadder;
import com.mcslop.tensuralotm.link.TensuraTargets;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.UniquenessComponent;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.entity.custom.uniqueness.UniquenessEntity;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.data.PathwayInfos;
import de.jakob.lotm.util.helper.AbilityUtil;
import de.jakob.lotm.util.scheduling.ServerScheduler;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A pathway's Uniqueness, made usable. LOTMCraft has the relic (a Sequence 1 of the pathway picks it up and becomes a
 * King of Angels, the first step to Sequence 0) but holding it gave no power. With the bridge:
 *  - Embodiment of Authority: the holder gets this Tensura skill, the pathway's authority. Mode 1 is the authority
 *    itself (Fool: everything around is fooled; Door: enemies are exiled far away; Justiciar: a law seals their powers,
 *    LOTM and Tensura alike; ...). Mode 2, Godhood: divine presence that terrifies lesser beings, Tensura's Fear.
 *  - Activation: the more the Uniqueness is activated (the holder's kills, LOTM's own apotheosis counter) the stronger
 *    and longer both modes are.
 *  - King of Angels: on the shared power ladder the holder stands at "half a True God" (30M EP, see PowerLadder).
 *  - Indestructibility: a Uniqueness cannot be destroyed. Once every ten minutes a killing blow is shrugged off; and when
 *    its holder does die, the relic falls where they died instead of vanishing.
 *  - Tensura's world reaches it too: an Angel (Sequence 2 or 1) who defeats a Tensura being of Saint level or above
 *    (Hinata, Gazel, Charybdis, a True Demon Lord...) draws out their pathway's Uniqueness, if nobody holds it yet.
 * Only the pathways LOTMCraft has a relic for take part.
 */
public class UniquenessSkill extends Skill {
    public static final Set<String> PATHWAYS = Set.of("fool", "error", "door", "visionary", "sun", "tyrant", "darkness",
            "wheel_of_fortune", "abyss", "mother", "demoness", "red_priest", "justiciar");
    private static final int AUTHORITY_COOLDOWN = 45;
    private static final int GODHOOD_COOLDOWN = 120;
    private static final long INDESTRUCTIBLE_TICKS = 20L * 60 * 10;
    /** Next game time each holder's Uniqueness can shrug off a killing blow. */
    private static final Map<UUID, Long> INDESTRUCTIBLE_READY = new ConcurrentHashMap<>();

    private final String pathway;

    public UniquenessSkill(String pathway) {
        super(SkillType.ULTIMATE);
        this.pathway = pathway;
    }

    public String pathway() {
        return pathway;
    }

    /** "wheel_of_fortune" -> "Wheel Of Fortune". */
    public static String prettyPathway(String pathway) {
        StringBuilder b = new StringBuilder();
        for (String w : pathway.split("_")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    /** Holds the pathway's Uniqueness: LOTM's own record, or accommodated through the Sefirah Castle (LordOfMysteries). */
    public static boolean holds(LivingEntity e, String pathway) {
        return e instanceof Player p && com.mcslop.tensuralotm.link.LordOfMysteries.holds(p, pathway);
    }

    /** Should this player have the skill right now? */
    public boolean deserves(ServerPlayer player) {
        return holds(player, pathway);
    }

    /** 0.5 (just accommodated) to 1.0 (fully activated, 30 kills), from LOTM's apotheosis kill counter. */
    public static double activation(Player p) {
        int kills = p.getData(ModAttachments.UNIQUENESS_COMPONENT).getKillCount();
        return 0.5 + 0.5 * Math.min(1.0, kills / 30.0);
    }

    // ---- Tensura skill -------------------------------------------------------------------------

    @Override
    public int getModes(ManasSkillInstance instance) {
        return 3;
    }

    @Override
    public int nextMode(LivingEntity entity, ManasSkillInstance instance, int mode, boolean reverse) {
        return reverse ? (mode + 2) % 3 : (mode + 1) % 3;
    }

    @Override
    public String getModeId(ManasSkillInstance instance, int mode) {
        return mode == 2 ? "manifest" : mode == 1 ? "godhood" : "authority";
    }

    @Override
    public Component getModeName(ManasSkillInstance instance, int mode) {
        if (mode == 2) return Component.translatable("tensuralotm.uniqueness.manifest");
        return mode == 1 ? Component.translatable("tensuralotm.uniqueness.godhood")
                : Component.translatable("tensuralotm.uniqueness.authority." + pathway);
    }

    @Override
    public boolean canBeToggled(ManasSkillInstance instance, LivingEntity entity) {
        return false;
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
        if (!(entity instanceof ServerPlayer player) || !holds(player, pathway)) return;
        if (mode == 2) { // show or hide the relic on you
            var data = player.getPersistentData();
            boolean conceal = !data.getBoolean(com.mcslop.tensuralotm.link.UniquenessLooks.CONCEALED_TAG);
            data.putBoolean(com.mcslop.tensuralotm.link.UniquenessLooks.CONCEALED_TAG, conceal);
            com.mcslop.tensuralotm.link.UniquenessLooks.update(player);
            SkillFx.relic(player, pathway, !conceal);
            AbilityUtil.sendActionBar(player, Component.translatable(conceal ? "tensuralotm.uniqueness.concealed"
                    : "tensuralotm.uniqueness.manifested").withColor(color(pathway)));
            return;
        }
        if (instance.onCoolDown(mode)) return;
        double act = activation(player);
        boolean used = mode == 1 ? godhood(player, pathway, act) : authority(player, pathway, act);
        if (used) instance.setCoolDown(mode == 1 ? GODHOOD_COOLDOWN : AUTHORITY_COOLDOWN, mode);
        instance.markDirty();
    }

    // ---- Authority ------------------------------------------------------------------------------

    /** The pathway's authority over everything hostile around the holder. Returns false if nothing was there. */
    public static boolean authority(ServerPlayer p, String pathway, double act) {
        ServerLevel level = p.serverLevel();
        double radius = 16 + 16 * act;
        List<LivingEntity> foes = foes(p, radius);
        int ticks = (int) (240 * act);
        float power = (float) act;
        if (PATHWAYS.contains(pathway)) SkillFx.authority(p, pathway, radius, foes, allies(p, radius));     // before anyone is moved or killed
        switch (pathway) {
            case "fool" -> { // a small Blind Stupidity: they forget whom they fight, strike at nothing, and their skills go wrong
                foes.removeIf(f -> f instanceof Player && !p.canHarmPlayer((Player) f));
                com.mcslop.tensuralotm.link.FoolingForms.foolish(p, foes, f -> (int) com.mcslop.tensuralotm.link.FoolStage.fooledFor(f, p, ticks));
                for (LivingEntity f : foes) com.mcslop.tensuralotm.link.PowerLooks.on(f, com.mcslop.tensuralotm.link.PowerLooks.Kind.FOOLED, (int) com.mcslop.tensuralotm.link.FoolStage.fooledFor(f, p, ticks), 1);
            }
            case "error" -> { // theft: one power from each of them, Tensura skills and LOTM abilities alike
                int taken = 0;
                for (LivingEntity f : foes) {
                    if (BeyonderData.isBeyonder(f)) {
                        AbilityUtil.sealAllTargetAbilities(p, f, "uniqueness_error", ticks);
                    } else if (taken < 3) {
                        List<ManasSkillInstance> skills = TensuraTargets.stealableSkills(f, 1);
                        if (!skills.isEmpty() && TensuraTargets.takeSkill(p, f,
                                skills.get(ThreadLocalRandom.current().nextInt(skills.size())), (int) (300 * act))) taken++;
                    }
                }
            }
            case "door" -> { // exile: every enemy is sent through a door far away
                for (LivingEntity f : foes) {
                    double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    double dist = 80 + 80 * act;
                    int x = (int) (f.getX() + Math.cos(angle) * dist), z = (int) (f.getZ() + Math.sin(angle) * dist);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    com.mcslop.tensuralotm.link.PowerLooks.mist(f);
                    f.teleportTo(x + 0.5, y + 1, z + 0.5);
                    SkillFx.arrival(level, f);
                    if (f instanceof Mob m) m.setTarget(null);
                }
            }
            case "visionary" -> { // psychological cues: they turn on each other and forget the holder
                for (LivingEntity f : foes) {
                    if (f instanceof Mob m) {
                        LivingEntity other = foes.stream().filter(o -> o != f).min((a, b) -> Double.compare(a.distanceTo(f), b.distanceTo(f))).orElse(null);
                        m.setTarget(other);
                    }
                    effect(f, TensuraMobEffects.getReference(TensuraMobEffects.INSANITY), ticks, 0);
                    effect(f, MobEffects.WEAKNESS, ticks, 1);
                }
            }
            case "sun" -> { // purification: holy light burns enemies (undead twice over) and heals the holder's side
                for (LivingEntity f : foes) {
                    float dmg = 40 * power * (f.isInvertedHealAndHarm() ? 2 : 1);
                    hurt(p, f, dmg);
                    f.igniteForSeconds(5);
                }
                healAllies(p, radius, 0.5f);
            }
            case "tyrant" -> { // calamity: lightning and storm on every enemy
                for (LivingEntity f : foes) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(f.position());
                        bolt.setVisualOnly(true);
                        level.addFreshEntity(bolt);
                    }
                    hurt(p, f, 35 * power);
                    f.push(0, 1.2 * act, 0);
                }
            }
            case "darkness" -> { // eternal night: blind, slowed into sleep, they lose the holder
                for (LivingEntity f : foes) {
                    effect(f, MobEffects.BLINDNESS, ticks, 0);
                    effect(f, MobEffects.DARKNESS, ticks, 0);
                    effect(f, MobEffects.MOVEMENT_SLOWDOWN, ticks, 4);
                    if (f instanceof Mob m) m.setTarget(null);
                }
            }
            case "wheel_of_fortune" -> { // fate: misfortune falls on enemies, fortune on the holder
                var luck = p.getData(ModAttachments.LUCK_COMPONENT);
                AbilityUtil.setTargetLuck(p, p, luck.getLuck() + (int) (100 * act));
                for (LivingEntity f : foes) {
                    if (f.hasData(ModAttachments.LUCK_COMPONENT)) {
                        AbilityUtil.setTargetLuck(p, f, f.getData(ModAttachments.LUCK_COMPONENT).getLuck() - (int) (100 * act));
                    }
                    hurt(p, f, (float) (ThreadLocalRandom.current().nextDouble() * 60 * act));
                }
            }
            case "abyss" -> { // corruption: desire rots them from within
                for (LivingEntity f : foes) {
                    effect(f, MobEffects.WITHER, ticks, 1);
                    effect(f, MobEffects.WEAKNESS, ticks, 1);
                    effect(f, MobEffects.HUNGER, ticks, 2);
                }
            }
            case "mother" -> { // life: the holder's side is restored, the earth holds the enemies and everything grows
                healAllies(p, radius, 1f);
                for (LivingEntity f : foes) effect(f, TensuraMobEffects.getReference(TensuraMobEffects.PARALYSIS), ticks / 2, 0);
                BlockPos c = p.blockPosition();
                for (BlockPos pos : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 2, 5))) {
                    BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, pos.immutable(), p);
                }
            }
            case "demoness" -> { // petrification and plague
                for (LivingEntity f : foes) {
                    effect(f, TensuraMobEffects.getReference(TensuraMobEffects.PARALYSIS), (int) (160 * act), 0);
                    effect(f, MobEffects.POISON, ticks, 1);
                }
            }
            case "red_priest" -> { // war: the holder's side marches, the enemies burn
                for (LivingEntity ally : allies(p, radius)) {
                    effect(ally, MobEffects.DAMAGE_BOOST, ticks * 2, 2);
                    effect(ally, MobEffects.MOVEMENT_SPEED, ticks * 2, 1);
                }
                for (LivingEntity f : foes) {
                    f.igniteForSeconds(10);
                    hurt(p, f, 25 * power);
                }
            }
            case "justiciar" -> { // law: within the holder's domain, no power may be used - LOTM's or Tensura's
                for (LivingEntity f : foes) {
                    AbilityUtil.sealAllTargetAbilities(p, f, "uniqueness_justiciar", (int) (300 * act));
                    effect(f, TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL), (int) (300 * act), 0);
                    effect(f, MobEffects.WEAKNESS, (int) (300 * act), 0);
                }
            }
            default -> {
                return false;
            }
        }
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.uniqueness.used",
                Component.translatable("tensuralotm.uniqueness.authority." + pathway), foes.size()).withColor(color(pathway)));
        return true;
    }

    /** Divine presence: the holder is protected, lesser beings around are terrified (Tensura's Fear). */
    public static boolean godhood(ServerPlayer p, String pathway, double act) {
        int ticks = (int) (600 * act);
        effect(p, MobEffects.DAMAGE_RESISTANCE, ticks, 1);
        effect(p, MobEffects.REGENERATION, ticks, 1);
        double rank = PowerLadder.rank(p);
        List<LivingEntity> feared = new ArrayList<>();
        for (LivingEntity f : foes(p, 16 + 8 * act)) {
            if (PowerLadder.rank(f) >= rank) continue;
            effect(f, TensuraMobEffects.getReference(TensuraMobEffects.FEAR), ticks / 3, 1);
            effect(f, MobEffects.MOVEMENT_SLOWDOWN, ticks / 3, 1);
            feared.add(f);
        }
        SkillFx.godhood(p, pathway, 16 + 8 * act, feared);
        AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.uniqueness.godhood.used", feared.size()).withColor(0xffe9a8));
        return true;
    }

    // ---- Indestructibility and how the relic reaches Tensura's world ----------------------------

    /** Once every ten minutes the Uniqueness shrugs off a killing blow. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() < p.getHealth()) return;
        if (!PowerLadder.hasUniqueness(p)) return;
        long now = p.level().getGameTime();
        if (INDESTRUCTIBLE_READY.getOrDefault(p.getUUID(), 0L) > now) return;
        INDESTRUCTIBLE_READY.put(p.getUUID(), now + INDESTRUCTIBLE_TICKS);
        event.setNewDamage(Math.max(0, p.getHealth() - 1));
        effect(p, MobEffects.DAMAGE_RESISTANCE, 100, 4);
        SkillFx.indestructible(p, p.getData(ModAttachments.UNIQUENESS_COMPONENT).getUniquenessPathway());
        com.mcslop.tensuralotm.link.PowerLooks.blessed(p);
        p.displayClientMessage(Component.translatable("tensuralotm.uniqueness.indestructible").withColor(0xffe9a8), false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        FALLS.remove(dead);
        if (!(dead.level() instanceof ServerLevel level)) return;
        // the holder died: the relic is not destroyed, it falls where they died
        if (dead instanceof ServerPlayer p && PowerLadder.hasUniqueness(p)) {
            String pathway = p.getData(ModAttachments.UNIQUENESS_COMPONENT).getUniquenessPathway();
            Vec3 at = p.position().add(0, 1, 0);
            if (PATHWAYS.contains(pathway)) {
                FALLS.put(dead, () -> ServerScheduler.scheduleDelayed(60, () -> UniquenessEntity.trySpawn(level, at, pathway), level));
            }
            return;
        }
        // an Angel defeated a Tensura being of Saint level or above: their pathway's Uniqueness is drawn out
        if (event.getSource().getEntity() instanceof ServerPlayer killer && !(dead instanceof Player)
                && !BeyonderData.isBeyonder(dead) && BeyonderData.isBeyonder(killer)
                && BeyonderData.getSequence(killer) <= 2 && PATHWAYS.contains(BeyonderData.getPathway(killer))
                && PowerLadder.rankOfEp(PowerLadder.ep(dead)) >= PowerLadder.rankOfSequence(3)) {
            String pathway = BeyonderData.getPathway(killer);
            Vec3 at = dead.position().add(0, 1, 0);
            Component name = dead.getName();
            FALLS.put(dead, () -> ServerScheduler.scheduleDelayed(40, () -> {
                if (UniquenessEntity.trySpawn(level, at, pathway)) {
                    killer.displayClientMessage(Component.translatable("tensuralotm.uniqueness.drawn_out", name)
                            .withColor(color(pathway)), false);
                }
            }, level));
        }
    }

    /** What falls where somebody dies: noted before LOTMCraft changes the dead, done once nothing has saved them. */
    private static final java.util.Map<LivingEntity, Runnable> FALLS = new java.util.WeakHashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDied(LivingDeathEvent event) {
        Runnable fall = event.getEntity().level().isClientSide() ? null : FALLS.remove(event.getEntity());
        if (fall != null) fall.run();
    }

    // ---- helpers ---------------------------------------------------------------------------------

    /** Hostile beings around the holder: monsters, anything targeting them, and players they may fight. */
    public static List<LivingEntity> foes(ServerPlayer p, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius))) {
            if (e == p || !e.isAlive() || e.isAlliedTo(p) || e.distanceTo(p) > radius) continue;
            if (e instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID())) continue;
            boolean hostile = e instanceof Enemy || (e instanceof Mob m && m.getTarget() == p)
                    || (e instanceof Player other && p.canHarmPlayer(other) && !other.isSpectator() && !other.isCreative());
            if (hostile) out.add(e);
        }
        return out;
    }

    public static List<LivingEntity> allies(ServerPlayer p, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        out.add(p);
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius))) {
            if (e == p || !e.isAlive()) continue;
            if (e.isAlliedTo(p) || (e instanceof OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()))) out.add(e);
        }
        return out;
    }

    private static void healAllies(ServerPlayer p, double radius, float share) {
        for (LivingEntity a : allies(p, radius)) a.heal(a.getMaxHealth() * share);
    }

    public static void hurt(ServerPlayer p, LivingEntity f, float amount) {
        if (amount <= 0) return;
        f.invulnerableTime = 0;
        f.hurt(ModDamageTypes.source(p.level(), ModDamageTypes.BEYONDER_GENERIC, p), amount);
    }

    public static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        if (ticks > 0) e.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, true, true));
    }

    public static void ring(ServerLevel level, Vec3 c, double radius, ParticleOptions particle) {
        for (int i = 0; i < 64; i++) {
            double a = Math.PI * 2 * i / 64;
            level.sendParticles(particle, c.x + Math.cos(a) * radius, c.y + 1, c.z + Math.sin(a) * radius, 2, 0.2, 0.4, 0.2, 0.01);
        }
    }

    private static int color(String pathway) {
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        return info != null ? lighter(info.color()) : 0xffe9a8;
    }

    /** Some pathways are nearly black, which nobody can read on the screen. */
    public static int lighter(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        double light = 0.3 * r + 0.59 * g + 0.11 * b;
        double up = light < 120 ? (120 - light) / 255 : 0;
        return (int) (r + (255 - r) * up) << 16 | (int) (g + (255 - g) * up) << 8 | (int) (b + (255 - b) * up);
    }

    @Override
    public MutableComponent getName() {
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        return Component.translatable("tensuralotm.uniqueness.name", info != null ? info.getName() : pathway);
    }

    @Override
    public MutableComponent getColoredName() {
        return getName().withColor(color(pathway));
    }

    @Override
    public MutableComponent getSkillDescription() {
        return Component.translatable("tensuralotm.uniqueness.description",
                Component.translatable("tensuralotm.uniqueness.authority." + pathway),
                Component.translatable("tensuralotm.uniqueness.authority." + pathway + ".description"));
    }

    @Override
    public ResourceLocation getSkillIcon() {
        return com.mcslop.tensuralotm.TensuraLotm.id("textures/skill/" + pathway + "_uniqueness.png");
    }
}
