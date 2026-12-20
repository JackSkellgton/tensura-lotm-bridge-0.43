package com.mcslop.tensuralotm.club;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * One NPC of a Tarot Club, kept as data. They only walk the world as a MemberEntity while they sit in the castle or stand
 * by their master; on a task, or at home, this is all there is of them. The client reads the same record.
 */
public final class Member {
    /** How they take what is done to them: trust won by words and by gifts, and how easily they are frightened. */
    public enum Temper {
        DEVOUT(1.4, 1.0, 1.0, 1), CAUTIOUS(0.7, 1.0, 1.2, 5), GREEDY(0.7, 1.7, 1.0, 5),
        PROUD(0.9, 0.9, 0.5, 14), CURIOUS(1.7, 1.0, 0.8, 4), TIMID(1.0, 1.0, 1.6, 2);

        public final double words, gifts, fright;
        /** Trust a threat costs. */
        public final int grudge;

        Temper(double words, double gifts, double fright, int grudge) {
            this.words = words;
            this.gifts = gifts;
            this.fright = fright;
            this.grudge = grudge;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** GUEST: pulled above the fog, no member yet. REST: hurt, and at home. */
    public enum State {
        GUEST, CASTLE, FOLLOW, JOB, REST;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public UUID id = UUID.randomUUID();
    public String name = "", card = "", pathway = "", skin = "";
    public int sequence = 9, trust, fear, seat, jobsDone;
    /** Who they lead on their own: people they have brought to believe in their master, and subordinates who do as they say. */
    public int flock, led;
    /** Only until their master leaves the castle: they have just joined and are still at the table. Not written down. */
    public boolean stays;
    public Temper temper = Temper.CAUTIOUS;
    public State state = State.GUEST;
    /** GUEST: when they slip away. JOB and REST: when it is over. In game time of the overworld. */
    public long until, began;
    public String job = "", key = "";
    public float digestion, health = 1f;
    /** The day they were last spoken to, given something and shown power: each counts once a day. */
    public long heard = -1, given = -1, awed = -1;
    /** The orders of a companion (Tensura's: 0 neutral, 1 passive, 2 aggressive, 3 protect), and the post they were left at. */
    public int behaviour = 3;
    public boolean stay, wander;
    public CompoundTag post = new CompoundTag();
    public final List<ItemStack> haul = new ArrayList<>();

    /** Someone who trusts their master fully stays loyal, whatever happens. */
    public boolean loyal() {
        return trust >= 100;
    }

    public void trust(double by) {
        if (by < 0 && loyal()) return;
        trust = Mth.clamp((int) Math.round(trust + by), 0, 100);
    }

    public void fear(double by) {
        fear = Mth.clamp((int) Math.round(fear + by), 0, 100);
    }

    public boolean member() {
        return state != State.GUEST;
    }

    /** Serves because they are afraid, and for no better reason. */
    public boolean cowed() {
        return trust < TarotClub.JOIN_TRUST && fear >= trust;
    }

    public CompoundTag save(HolderLookup.Provider lookup) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id);
        t.putString("Name", name);
        t.putString("Card", card);
        t.putString("Pathway", pathway);
        t.putString("Skin", skin);
        t.putInt("Sequence", sequence);
        t.putInt("Trust", trust);
        t.putInt("Fear", fear);
        t.putInt("Seat", seat);
        t.putInt("JobsDone", jobsDone);
        t.putInt("Flock", flock);
        t.putInt("Led", led);
        t.putString("Temper", temper.name());
        t.putString("State", state.name());
        t.putLong("Until", until);
        t.putLong("Began", began);
        t.putString("Job", job);
        t.putString("Key", key);
        t.putFloat("Digestion", digestion);
        t.putFloat("Health", health);
        t.putLong("Heard", heard);
        t.putLong("Given", given);
        t.putLong("Awed", awed);
        t.putInt("Behaviour", behaviour);
        t.putBoolean("Stay", stay);
        t.putBoolean("Wander", wander);
        t.put("Post", post);
        ListTag items = new ListTag();
        for (ItemStack stack : haul) if (!stack.isEmpty()) items.add(stack.save(lookup));
        t.put("Haul", items);
        return t;
    }

    public static Member load(CompoundTag t, HolderLookup.Provider lookup) {
        Member m = new Member();
        m.id = t.getUUID("Id");
        m.name = t.getString("Name");
        m.card = t.getString("Card");
        m.pathway = t.getString("Pathway");
        m.skin = t.getString("Skin");
        m.sequence = t.getInt("Sequence");
        m.trust = t.getInt("Trust");
        m.fear = t.getInt("Fear");
        m.seat = t.getInt("Seat");
        m.jobsDone = t.getInt("JobsDone");
        m.flock = t.getInt("Flock");
        m.led = t.getInt("Led");
        m.temper = Temper.valueOf(t.getString("Temper"));
        m.state = State.valueOf(t.getString("State"));
        m.until = t.getLong("Until");
        m.began = t.getLong("Began");
        m.job = t.getString("Job");
        m.key = t.getString("Key");
        m.digestion = t.getFloat("Digestion");
        m.health = t.getFloat("Health");
        m.heard = t.getLong("Heard");
        m.given = t.getLong("Given");
        m.awed = t.getLong("Awed");
        m.behaviour = t.getInt("Behaviour");
        m.stay = t.getBoolean("Stay");
        m.wander = t.getBoolean("Wander");
        m.post = t.getCompound("Post");
        for (Tag item : t.getList("Haul", Tag.TAG_COMPOUND)) ItemStack.parse(lookup, item).ifPresent(m.haul::add);
        return m;
    }
}
