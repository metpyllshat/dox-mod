package dev.blackchannel.client;

import dev.blackchannel.logic.Actions;
import dev.blackchannel.menu.Menus;
import dev.blackchannel.net.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

public class RackScreen extends AbstractContainerScreen<Menus.RackMenu> {
    private final Ui.Navigation navigation = new Ui.Navigation();
    private final List<Ui.Hit> hits = new ArrayList<>();

    public RackScreen(Menus.RackMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 220;
        this.imageHeight = 168;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {}

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Ui.mouse(mx, my);
        hits.clear();
        int x = leftPos;
        int y = topPos;
        Ui.panel(g, x, y, imageWidth, imageHeight);
        g.drawString(font, Ui.t("screen.blackchannel.rack"), x + 8, y + 6, Ui.EDGE, false);
        int charge = Math.max(0, Math.min(1000, ClientState.rackCharge));
        g.drawString(font, charge + " / 1000", x + 8, y + 20, Ui.TEXT, false);
        g.fill(x + 8, y + 32, x + 212, y + 40, 0xFF0C1210);
        g.fill(x + 8, y + 32, x + 8 + (int) (204 * (charge / 1000f)), y + 40, Ui.EDGE);
        String link = Ui.t(ClientState.jammed ? "screen.blackchannel.state.jammed" :
                charge > 0 ? "screen.blackchannel.state.rack" : "screen.blackchannel.state.none");
        g.drawString(font, link, x + 212 - font.width(link), y + 20, Ui.AMBER, false);
        g.drawString(font, Ui.trim(font, Ui.t("screen.blackchannel.rack_hint"), 204), x + 8, y + 46, Ui.MUTED, false);
        if (!ClientState.rackHackable) {
            Ui.button(g, font, hits, x + 8, y + 60, 204, 15, Ui.t("screen.blackchannel.btn.killswitch"), false, Actions.KILL, "");
        } else {
            Ui.button(g, font, hits, x + 8, y + 60, 204, 15, Ui.t("screen.blackchannel.btn.hack"), false, Actions.HACK, "");
        }
        Ui.divider(g, x + 8, y + 78, 204);
        navigation.draw(g, hits);
        Ui.well(g, x + 6, y + 80, 208, imageHeight - 99);
        g.drawString(font, Ui.t("bc.rack.log"), x + 11, y + 85, Ui.EDGE, false);
        int ly = y + 98;
        if (ClientState.logs.isEmpty()) g.drawString(font, Ui.t("bc.rack.empty"), x + 11, ly, Ui.MUTED, false);
        for (int i = Math.max(0, ClientState.logs.size() - Math.max(1, (imageHeight - 118) / 10)); i < ClientState.logs.size(); i++) {
            ClientState.LogRow row = ClientState.logs.get(i);
            String line = Component.translatable(row.key(), row.arg()).getString();
            g.drawString(font, Ui.trim(font, line, 194), x + 11, ly, Ui.TEXT, false);
            ly += 10;
        }
        g.drawString(font, Ui.trim(font, ClientState.resultFor("rack"), 200), x + 8, y + imageHeight - 14, Ui.TEXT, false);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (navigation.key(hits, key, mods, hit -> mouseClicked(hit.x() + 1, hit.y() + 1, 0))) return true;
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        navigation.clear();
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (Ui.Hit hit : hits) {
            if (!Ui.inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if (ModNetwork.CHANNEL != null) ModNetwork.CHANNEL.sendToServer(new ModNetwork.ActionPkt(hit.action(), hit.arg()));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
