package com.mcslop.tensuralotm;

import com.mcslop.tensuralotm.link.CombatBalance;
import com.mcslop.tensuralotm.link.PlayerLink;
import com.mcslop.tensuralotm.link.MarionetteLink;
import com.mcslop.tensuralotm.link.DefenceSeal;
import com.mcslop.tensuralotm.link.PathwayCounters;
import com.mcslop.tensuralotm.link.PierceLink;
import com.mcslop.tensuralotm.link.SealLink;
import com.mcslop.tensuralotm.link.SkillCastLink;
import com.mcslop.tensuralotm.skill.BridgeSkills;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Tensura x LOTM Bridge: runs LOTMCraft's Beyonder abilities through Tensura: Reincarnated's skill system,
 * so they sit in Tensura's three ability slots, and links the two mods' progression, resources and combat.
 * Both mods are required and installed separately; nothing from either is copied into this jar.
 */
@Mod(TensuraLotm.MODID)
public class TensuraLotm {
    public static final String MODID = "tensuralotm";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TensuraLotm(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, BridgeConfig.SPEC);
        modBus.addListener(BridgeSkills::onRegister);
        com.mcslop.tensuralotm.race.GrayFogRaces.init();
        modBus.addListener(com.mcslop.tensuralotm.link.UniquenessLooks::register);
        modBus.addListener(com.mcslop.tensuralotm.link.CastleFogSync::register);
        modBus.addListener(com.mcslop.tensuralotm.link.Cutscenes::register);
        modBus.addListener(com.mcslop.tensuralotm.link.CastleDivination::register);
        modBus.addListener(com.mcslop.tensuralotm.link.DoorGifts::register);
        modBus.addListener(com.mcslop.tensuralotm.link.LordVisuals::register);
        modBus.addListener(com.mcslop.tensuralotm.link.BehindTheDoor::register);
        modBus.addListener(com.mcslop.tensuralotm.artifact.ArtifactFx::register);
        modBus.addListener(com.mcslop.tensuralotm.artifact.ArtifactNet::register);
        modBus.addListener(com.mcslop.tensuralotm.link.LesserPowers::register);
        modBus.addListener(com.mcslop.tensuralotm.link.PowerLooks::register);
        modBus.addListener(com.mcslop.tensuralotm.link.LordWishes::register);
        if (net.neoforged.fml.ModList.get().isLoaded("lotmmi")) {
            modBus.addListener(com.mcslop.tensuralotm.compat.ReserveSoulPacket::register);
        }
        ModSounds.register(modBus);
        com.mcslop.tensuralotm.artifact.ArtifactItems.register(modBus);
        com.mcslop.tensuralotm.link.CastleAura.register(modBus);
        com.mcslop.tensuralotm.lostcontrol.LostControl.register(modBus);
        com.mcslop.tensuralotm.club.TarotClub.register(modBus);
        com.mcslop.tensuralotm.labyrinth.Labyrinth.register(modBus);
        if (net.neoforged.fml.ModList.get().isLoaded("irons_artifice")) {
            com.mcslop.tensuralotm.compat.irons.SilverBullet.register(modBus);
            modBus.addListener(com.mcslop.tensuralotm.compat.irons.KleinRevolverPack::onAddPacks);
            NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.compat.irons.DeathKnellGun.class);
            LOGGER.info("Iron's Arms 'n Artifice found: Death Knell is one of its guns, Silver Bullet modifier added");
        }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> BridgeCommands.register(e));
        NeoForge.EVENT_BUS.register(PlayerLink.class);
        NeoForge.EVENT_BUS.register(CombatBalance.class);
        NeoForge.EVENT_BUS.register(SealLink.class);
        NeoForge.EVENT_BUS.register(PierceLink.class);
        NeoForge.EVENT_BUS.register(PathwayCounters.class);
        NeoForge.EVENT_BUS.register(DefenceSeal.class);
        NeoForge.EVENT_BUS.register(MarionetteLink.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.NpcScaling.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.skill.SefirahSkill.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.skill.UniquenessSkill.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.UniquenessLooks.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.LordOfMysteries.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.CastleFogSync.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.History.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.LordWishes.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.LordDoors.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.artifact.SealedBeingItem.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.Cutscenes.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.SignaturePowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.LesserPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.FoolingForms.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.FoolTales.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.FoolStage.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.FoolFates.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.DeathPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.ErrorPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.EmperorPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.PriestPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.SkillLaws.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.RecordedSkills.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.MindLink.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.TurnedPowers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.FateLink.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.CastleDivination.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.DoorGifts.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.LordVisuals.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.BehindTheDoor.class);
        if (net.neoforged.fml.ModList.get().isLoaded("lotmmi")) {
            NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.compat.CreepingHungerLink.class);
            LOGGER.info("LOTM Mystical Item found: Creeping Hunger can graze Tensura monsters");
        }
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.compat.NightmareLink.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.compat.BossCharacteristics.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.ColossusReward.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.compat.CoreFeeding.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.artifact.ArrodesCompanion.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.Followers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.Prayers.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.link.Awakening.class);
        NeoForge.EVENT_BUS.register(com.mcslop.tensuralotm.race.Transmigration.class);
        com.mcslop.tensuralotm.link.Followers.register();
        com.mcslop.tensuralotm.link.Awakening.register();
        com.mcslop.tensuralotm.skill.LordOfMysteriesSkill.register();
        SkillCastLink.register();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
