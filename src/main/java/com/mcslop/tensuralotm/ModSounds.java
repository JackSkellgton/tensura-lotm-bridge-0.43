package com.mcslop.tensuralotm;

import com.mcslop.tensuralotm.artifact.KnellMode;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's own sounds (sounds.json). Where each file comes from is written down in SOUNDS.md. */
public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, TensuraLotm.MODID);

    /** Death Knell speaks differently in each of its modes. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SHOT = sound("death_knell.shot.normal"), SHOT_WEAKNESS = sound("death_knell.shot.weakness"),
            SHOT_LETHAL = sound("death_knell.shot.lethal"), SHOT_SLAUGHTER = sound("death_knell.shot.slaughter"),
            SHOT_LETHAL_SLAUGHTER = sound("death_knell.shot.lethal_slaughter"), RELOAD = sound("death_knell.reload");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSFORM = sound("lost_control.transform"), GROWL = sound("lost_control.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOOR_RISE = sound("castle.door_rise"), DOOR_OPEN = sound("castle.door_open"),
            DOOR_HUM = sound("castle.door_hum"), DOOR_COIL = sound("castle.door_coil");

    public static final DeferredHolder<SoundEvent, SoundEvent> EMBLEM_UNCOVER = sound("sun_emblem.uncover"), EMBLEM_COVER = sound("sun_emblem.cover"),
            EMBLEM_HYMN = sound("sun_emblem.hymn"), VESSEL_STEAL = sound("blood_vessel.steal");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASHES_OPEN = sound("selena_ashes.open"), ASHES_CLOSE = sound("selena_ashes.close"),
            ASHES_THREADS = sound("selena_ashes.threads"), ASHES_HEARTBEAT = sound("selena_ashes.heartbeat"), ASHES_HEART = sound("selena_ashes.heart");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUPPET_DOWN = sound("antigonus_puppet.down"), PUPPET_THREADS = sound("antigonus_puppet.threads"),
            PUPPET_SNAP = sound("antigonus_puppet.snap"), PUPPET_BERSERK = sound("antigonus_puppet.berserk"),
            MIRROR_LOOK = sound("spirit_mirror.look"), MIRROR_STEP = sound("spirit_mirror.step");

    /** The signature powers, each with a voice of its own, and the Lord of Mysteries'. */
    public static final DeferredHolder<SoundEvent, SoundEvent> FOOL_HISTORY = sound("power.fool_history"), FOOL_TIME = sound("power.fool_time");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOOL_MASK = sound("power.fool_mask"), GRAFT_THREAD = sound("power.graft_thread"),
            MIRACLE_STAR = sound("power.miracle_star"), TIME_CLOCK = sound("power.time_clock"), SEAL_CHAINS = sound("power.seal_chains"), SMALL_SUN = sound("power.small_sun"),
            STAR_BIRTH = sound("power.star_birth"), STAR_COLLAPSE = sound("power.star_collapse"), DOORS_RISE = sound("power.doors_rise"),
            DOOR_STEP = sound("power.door_step"), WRONG_DOOR = sound("power.wrong_door"),
            FATE_JAM = sound("power.fate_jam"), HALL_RISES = sound("power.hall_rises"), CURTAIN_FALLS = sound("power.curtain_falls"), PATH_LOOPS = sound("power.path_loops"),
            BONES_RISE = sound("power.bones_rise"), SOUL_PULLED = sound("power.soul_pulled"), PALE_WORLD = sound("power.pale_world"), ENDPOINT = sound("power.endpoint"),
            ANSWER_STOLEN = sound("power.answer_stolen"), YEARS_STOLEN = sound("power.years_stolen"), BUG = sound("power.bug"), BUG_SKIP = sound("power.bug_skip"),
            ENTROPY = sound("power.entropy"), LAW = sound("power.law"), EMPEROR_RETURNS = sound("power.emperor_returns"), CONSPIRACY = sound("power.conspiracy"), DESCENT = sound("power.descent");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(TensuraLotm.id(name)));
    }

    public static DeferredHolder<SoundEvent, SoundEvent> shot(KnellMode mode) {
        return switch (mode) {
            case NORMAL -> SHOT;
            case WEAKNESS -> SHOT_WEAKNESS;
            case LETHAL -> SHOT_LETHAL;
            case SLAUGHTER -> SHOT_SLAUGHTER;
            case LETHAL_SLAUGHTER -> SHOT_LETHAL_SLAUGHTER;
        };
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private ModSounds() {}
}
