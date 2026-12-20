package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.LordWishes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** The Lord's Miracle: what do you wish for? The artifacts' wheel with wishes on its rim. */
public final class WishWheel extends ArtifactWheel {
    private static final ResourceLocation LORD = TensuraLotm.id("textures/skill/lord_of_mysteries.png");
    private static final String[] ICONS = {"healing_ability", "historical_void_summoning_ability", "giving_life_ability", "war_authority_ability"};

    private final LordWishes.Open offer;

    WishWheel(LordWishes.Open offer) {
        super(List.of());
        this.offer = offer;
    }

    @Override
    protected List<Entry> list(LocalPlayer p) {
        List<Entry> out = new ArrayList<>();
        for (int i = 0; i < LordWishes.NAMES.length; i++) {
            int which = i, rest = offer.rests().get(i);
            String key = "tensuralotm.lord_of_mysteries.wish." + LordWishes.NAMES[i];
            Component info = rest > 0 ? Component.translatable("tensuralotm.lord_of_mysteries.wish.resting", rest) : switch (i) {
                case LordWishes.REBUILD -> Component.translatable(key + ".info", offer.lost());
                case LordWishes.RETURN -> offer.fallen().isEmpty() ? Component.translatable(key + ".nobody")
                        : Component.translatable(key + ".info", ComponentUtils.formatList(offer.fallen(), c -> c));
                default -> Component.translatable(key + ".info");
            };
            out.add(new Entry(Component.translatable(key), info, ICONS[i], false, () -> PacketDistributor.sendToServer(new LordWishes.Wish(which))));
        }
        return out;
    }

    @Override
    protected Component heading() {
        return Component.translatable("tensuralotm.lord_of_mysteries.wish");
    }

    @Override
    protected void middle(GuiGraphics g, int cx, int cy) {
        g.blit(LORD, cx - 22, cy - 22, 44, 44, 0, 0, 1, 1, 1, 1);
    }
}
