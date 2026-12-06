package dev.blackchannel.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class ManualScreen extends Screen {
    private static final int PAGES = 12;
    private final Ui.Navigation navigation = new Ui.Navigation();
    private final List<Ui.Hit> hits = new ArrayList<>();
    private int page = initialPage();
    static int initialPage() {
        if (ClientState.matchFinalActive) return 10;
        if (!ClientState.matchActive || !ClientState.baseDetails.getBoolean("founded")) return 0;
        return ClientState.uplink ? 3 : 2;
    }

    public ManualScreen() {
        super(Component.translatable("screen.blackchannel.manual"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Ui.mouse(mx, my);
        hits.clear();
        drawBook(g, font, hits, page, width, height);
        navigation.draw(g, hits);
        super.render(g, mx, my, pt);
    }

    static void drawBook(GuiGraphics g, net.minecraft.client.gui.Font font, List<Ui.Hit> hits, int page, int width, int height) {
        int w = Math.min(width - 12, 310);
        int h = Math.min(height - 12, 214);
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        Ui.panel(g, x, y, w, h);
        String title = Component.translatable("manual.blackchannel." + page + ".t").getString();
        String body = Component.translatable("manual.blackchannel." + page + ".b").getString();
        g.drawString(font, Ui.trim(font, title, w - 70), x + 8, y + 8, Ui.EDGE, false);
        Ui.well(g, x + 6, y + 25, w - 12, h - 51);
        int ly = y + 31;
        for (String line : Ui.wrap(font, body, w - 28)) {
            if (ly > y + h - 28) break;
            g.drawString(font, line, x + 14, ly, Ui.TEXT, false);
            ly += 10;
        }
        Ui.button(g, font, hits, x + 8, y + h - 18, 40, 12, "<", false, "prev", "");
        Ui.button(g, font, hits, x + w - 48, y + h - 18, 40, 12, ">", false, "next", "");
        g.drawString(font, (page + 1) + " / " + PAGES, x + w / 2 - 12, y + h - 15, Ui.MUTED, false);
        Ui.button(g, font, hits, x + w - 54, y + 4, 46, 15, Ui.t("gui.back"), false, "back", "");
    }

    static int turn(int page, String action) {
        return Math.floorMod(page + ("prev".equals(action) ? -1 : 1), PAGES);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (navigation.key(hits, key, mods, hit -> mouseClicked(hit.x() + 1, hit.y() + 1, 0))) return true;
        if (key == 263 || key == 262) {
            page = turn(page, key == 263 ? "prev" : "next");
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        navigation.clear();
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (Ui.Hit hit : hits) {
            if (!Ui.inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if ("back".equals(hit.action())) onClose();
            else page = turn(page, hit.action());
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
