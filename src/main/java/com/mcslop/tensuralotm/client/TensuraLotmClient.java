package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = TensuraLotm.MODID, dist = Dist.CLIENT)
public class TensuraLotmClient {
    private static boolean keysCleaned;

    public TensuraLotmClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HudIntegration.SPEC);
        HudIntegration.registerListeners(NeoForge.EVENT_BUS);
        modBus.addListener(UniquenessLayer::registerModels);
        modBus.addListener(CastleScenery::registerShaders);
        modBus.addListener(FramedIcons::register);
        com.mcslop.tensuralotm.link.Cutscenes.player = CutsceneView::start;
        com.mcslop.tensuralotm.link.BehindTheDoor.view = DreamView::accept;
        modBus.addListener(UniquenessLayer::addLayers);
        modBus.addListener(WornArtifacts::registerModels);
        modBus.addListener(WornArtifacts::addLayers);
        NeoForge.EVENT_BUS.register(WornArtifacts.class);
        modBus.addListener(ArtifactKeys::register);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(com.mcslop.tensuralotm.artifact.ArtifactItems.POISON_BOTTLE.get(), TensuraLotm.id("open"),
                        (stack, level, entity, seed) -> com.mcslop.tensuralotm.artifact.PoisonBottleItem.isOpen(stack) ? 1 : 0)));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(com.mcslop.tensuralotm.artifact.ArtifactItems.SELENA_ASHES.get(), TensuraLotm.id("open"),
                        (stack, level, entity, seed) -> com.mcslop.tensuralotm.artifact.SelenaAshesItem.isOpen(stack)
                                ? entity != null && com.mcslop.tensuralotm.artifact.ArtifactFx.CLIENT.containsKey(com.mcslop.tensuralotm.artifact.ArtifactFx.Kind.HEART + ":" + entity.getId()) ? 2 : 1 : 0)));
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(com.mcslop.tensuralotm.artifact.ArtifactItems.BLOOD_VESSEL.get(), TensuraLotm.id("worn"),
                        (stack, level, entity, seed) -> entity != null && com.mcslop.tensuralotm.artifact.BloodVesselItem.joined(stack, entity.level().getGameTime()) ? 1 : 0)));
        modBus.addListener(LostControlRenderer::registerLayers);
        modBus.addListener(LostControlRenderer::registerRenderers);
        modBus.addListener(MemberRenderer::register);
        modBus.addListener(MysticalBeings::registerModels);
        modBus.addListener(MysticalBeings::registerRenderers);
        NeoForge.EVENT_BUS.register(MysticalBeings.class);
        if (net.neoforged.fml.ModList.get().isLoaded("irons_artifice")) {
            modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, DeathKnellRender::onRegisterRenderers);
        }
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {   // dev runs only: /uniqueness_preview <pathway|off>
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RegisterClientCommandsEvent event) ->
                    event.getDispatcher().register(net.minecraft.commands.Commands.literal("uniqueness_preview")
                            .then(net.minecraft.commands.Commands.argument("pathway", com.mojang.brigadier.arguments.StringArgumentType.word())
                                    .executes(ctx -> {
                                        String pathway = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "pathway");
                                        var player = net.minecraft.client.Minecraft.getInstance().player;
                                        if (player == null) return 0;
                                        if (pathway.equals("off")) com.mcslop.tensuralotm.link.UniquenessLooks.SHOWN.remove(player.getId());
                                        else com.mcslop.tensuralotm.link.UniquenessLooks.SHOWN.put(player.getId(), pathway);
                                        return 1;
                                    }))));
        }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) ->
                {
                    com.mcslop.tensuralotm.link.UniquenessLooks.SHOWN.clear();
                    com.mcslop.tensuralotm.link.DoorGifts.clientSight = null;
                    com.mcslop.tensuralotm.link.DoorGifts.CLIENT_MARKED.clear();
                    com.mcslop.tensuralotm.link.LordVisuals.CLIENT.clear();
                    com.mcslop.tensuralotm.artifact.ArtifactFx.CLIENT.clear();
                    com.mcslop.tensuralotm.link.PowerLooks.CLIENT.clear();
                    CastleScenery.leave();
                    DreamView.leave();
                    com.mcslop.tensuralotm.artifact.ArtifactNet.clearClient();
                    BorrowedFaces.clear();
                });
        NeoForge.EVENT_BUS.register(LordOfMysteriesForm.class);
        NeoForge.EVENT_BUS.register(CastleFog.class);
        NeoForge.EVENT_BUS.register(CastleScenery.class);
        NeoForge.EVENT_BUS.register(CutsceneView.class);
        NeoForge.EVENT_BUS.register(DreamView.class);
        com.mcslop.tensuralotm.link.CastleDivination.opener = () -> net.minecraft.client.Minecraft.getInstance().setScreen(new CastleDivinationScreen());
        com.mcslop.tensuralotm.club.TarotClub.opener = () -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (!(mc.screen instanceof TarotClubScreen)) mc.setScreen(new TarotClubScreen());
        };
        NeoForge.EVENT_BUS.register(ArrodesRender.class);
        NeoForge.EVENT_BUS.register(ArtifactKeys.class);
        NeoForge.EVENT_BUS.register(LordManifestation.class);
        NeoForge.EVENT_BUS.register(ArtifactFxRender.class);
        NeoForge.EVENT_BUS.register(PowerLooksRender.class);
        NeoForge.EVENT_BUS.register(FoolLooksRender.class);
        NeoForge.EVENT_BUS.register(PathLooksRender.class);
        com.mcslop.tensuralotm.link.LordWishes.opener = offer -> net.minecraft.client.Minecraft.getInstance().setScreen(new WishWheel(offer));
        NeoForge.EVENT_BUS.addListener(MenuIntegration::onInit);
        NeoForge.EVENT_BUS.addListener(MenuIntegration::onRender);
        // Options (and the saved key bindings) are fully loaded by the first client tick.
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            if (!keysCleaned) {
                keysCleaned = true;
                KeyCleanup.apply();
            }
        });
    }
}
