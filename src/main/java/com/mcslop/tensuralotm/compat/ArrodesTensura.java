package com.mcslop.tensuralotm.compat;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What Arrodes knows of Tensura: a player's skills, race or strength, the nearest boss, or a Tensura Nightmare weapon.
 * Used by the bridge's own Arrodes (artifact.ArrodesItem) and, when LOTM Mystical Item ships its own Arrodes, before
 * her parser runs (ArrodesTensuraMixin), where her answers still cost spirituality and she still asks her question back.
 * Free of Mystical Item classes. Returns null for anything else.
 */
public final class ArrodesTensura {
    private ArrodesTensura() {}

    private static final int BOSS_RADIUS = 320;

    /** An answer, or null to let Arrodes' own parser answer. */
    public static List<String> answer(ServerPlayer asker, String text) {
        if (!BridgeConfig.ARRODES_KNOWS_TENSURA.get()) return null;
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> words = Arrays.asList(lower.replaceAll("[^a-z0-9_ ]", " ").trim().split("\\s+"));

        NightmareLink.Artifact named = null;
        if (words.contains("rhitta")) named = NightmareLink.ARTIFACTS.get(NightmareLink.MOD + ":divine_axe_rhitta");
        else if (lower.contains("dragon handle")) named = NightmareLink.ARTIFACTS.get(NightmareLink.MOD + ":dragon_seal");
        boolean appraise = has(words, "appraise", "identify", "examine", "inspect") || lower.contains("in my hand") || lower.contains("this item");
        if (named == null && appraise) named = NightmareLink.artifact(asker.getMainHandItem());
        if (named != null) return artifact(named);

        ServerPlayer target = named(asker, words);
        boolean self = has(words, "my", "me", "i", "mine");
        boolean other = target != null && target != asker;
        ServerPlayer who = other ? target : asker;
        boolean tensuraTier = has(words, "unique", "ultimate", "uniques", "ultimates", "tensura");
        if (has(words, "skill", "skills", "uniques", "ultimates") && (target != null || self && tensuraTier)) return skills(who, !other);
        if (has(words, "race", "species") && (target != null || self)) return race(who, !other);
        if (has(words, "magicules", "magicule", "ep") && (target != null || self)) return strength(who, !other);
        if (has(words, "boss", "bosses", "monster", "monsters") && has(words, "where", "nearest", "closest", "find", "locate", "near")) {
            return boss(asker);
        }
        return null;
    }

    private static boolean has(List<String> words, String... any) {
        for (String w : any) if (words.contains(w)) return true;
        return false;
    }

    private static ServerPlayer named(ServerPlayer asker, List<String> words) {
        for (ServerPlayer p : asker.server.getPlayerList().getPlayers()) {
            if (words.contains(p.getGameProfile().getName().toLowerCase(Locale.ROOT))) return p;
        }
        return null;
    }

    private static List<String> ok(List<String> lines) {
        return lines;
    }

    private static List<String> artifact(NightmareLink.Artifact a) {
        return ok(List.of(a.name() + ": a Grade " + a.grade() + " sealed artifact, kin to the " + pretty(a.pathway())
                        + " pathway at Sequence " + a.sequence() + ".",
                "It is " + a.note() + ".",
                "Hold it and it drinks your spirituality and gnaws at your sanity. Those of its pathway pay half."));
    }

    public static List<String> skills(ServerPlayer target, boolean self) {
        List<String> unique = new ArrayList<>();
        List<String> ultimate = new ArrayList<>();
        var storage = SkillAPI.getSkillsFrom(target);
        if (storage != null) {
            for (ManasSkillInstance inst : storage.getLearnedSkills()) {
                if (inst.getSkill() instanceof LotmAbilitySkill || !(inst.getSkill() instanceof Skill s)) continue;
                if (s.getType() == Skill.SkillType.ULTIMATE) ultimate.add(skillName(inst));
                else if (s.getType() == Skill.SkillType.UNIQUE) unique.add(skillName(inst));
            }
        }
        String who = self ? "You hold" : target.getGameProfile().getName() + " holds";
        if (unique.isEmpty() && ultimate.isEmpty()) return ok(List.of(who + " no Unique or Ultimate skill. Only lesser arts."));
        List<String> lines = new ArrayList<>();
        if (!ultimate.isEmpty()) lines.add(who + " these Ultimate skills: " + String.join(", ", ultimate) + ".");
        if (!unique.isEmpty()) lines.add(who + " these Unique skills: " + String.join(", ", unique) + ".");
        return ok(lines);
    }

    private static String skillName(ManasSkillInstance inst) {
        String name = inst.getSkill().getName().getString();
        return name.contains(".") ? pretty(inst.getSkillId().getPath()) : name;
    }

    private static List<String> race(ServerPlayer target, boolean self) {
        ResourceLocation race = NightmareLink.raceOf(target);
        String who = self ? "You are" : target.getGameProfile().getName() + " is";
        if (race == null) return ok(List.of(who + " of no race I can name. Curious."));
        List<String> lines = new ArrayList<>();
        lines.add(who + " a " + pretty(race.getPath()) + ".");
        String kin = NightmareLink.affinity(race);
        if (kin != null) lines.add("That blood is kin to the " + pretty(kin) + " pathway: its potions settle faster in such a body.");
        return ok(lines);
    }

    private static List<String> strength(ServerPlayer target, boolean self) {
        double ep = TensuraSouls.ep(target);
        String who = self ? "Your" : target.getGameProfile().getName() + "'s";
        return ok(List.of(who + " existence weighs " + String.format(Locale.ROOT, "%,d", (long) ep) + " EP."));
    }

    public static List<String> boss(ServerPlayer asker) {
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : asker.serverLevel().getEntitiesOfClass(LivingEntity.class, asker.getBoundingBox().inflate(BOSS_RADIUS),
                e -> e.isAlive() && !(e instanceof ServerPlayer) && LordOfMysteriesSkill.isBoss(e))) {
            double d = e.distanceToSqr(asker);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        if (best == null) return ok(List.of("No great beast stirs within " + BOSS_RADIUS + " blocks of you. Seek further."));
        double dx = best.getX() - asker.getX();
        double dz = best.getZ() - asker.getZ();
        return ok(List.of(best.getDisplayName().getString() + " waits " + (int) Math.sqrt(bestDist) + " blocks to the "
                        + direction(dx, dz) + ", near " + best.getBlockX() + ", " + best.getBlockY() + ", " + best.getBlockZ() + ".",
                "Its body holds " + (int) best.getMaxHealth() + " life. Go prepared."));
    }

    private static String direction(double dx, double dz) {
        // Minecraft: +Z is south, +X is east.
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        return names[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }

    static String pretty(String id) {
        StringBuilder sb = new StringBuilder();
        for (String p : id.replace('/', '_').split("_")) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
