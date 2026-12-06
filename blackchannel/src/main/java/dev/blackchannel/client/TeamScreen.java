package dev.blackchannel.client;

import dev.blackchannel.logic.Actions;
import dev.blackchannel.logic.Teams;
import dev.blackchannel.net.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Меню выбора команды до старта матча. */
public class TeamScreen extends Screen {
    private final Ui.Navigation navigation = new Ui.Navigation();
    private final List<Ui.Hit> hits = new ArrayList<>();

    public TeamScreen() {
        super(Component.translatable("screen.blackchannel.team.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static int colorOf(Teams.Team team) {
        return 0xFF000000 | team.rgb();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Ui.mouse(mx, my);
        hits.clear();
        int w = Math.min(300, width - 16);
        int h = 86 + ((Teams.ALL.size() + 1) / 2) * 30;
        int x = (width - w) / 2, y = (height - h) / 2;
        Ui.panel(g, x, y, w, h);
        g.drawString(font, title, x + 9, y + 8, Ui.TEXT, false);
        g.drawString(font, Ui.trim(font, Ui.t("screen.blackchannel.team.note"), w - 18), x + 9, y + 22, Ui.MUTED, false);
        String current = ClientState.crew == null ? "" : ClientState.crew;
        Ui.button(g, font, hits, x + 8, y + 37, w - 16, 16, Ui.t("bc.team.solo"), current.isEmpty(), "team", "solo");
        int bw = (w - 20) / 2;
        int i = 0;
        for (Teams.Team team : Teams.ALL) {
            boolean picked = team.id().equals(current);
            int bx = x + 8 + i % 2 * (bw + 4), by = y + 58 + i / 2 * 30;
            String members = ClientState.roster.getString(team.id());
            g.fill(bx, by, bx + bw, by + 26, picked ? Ui.ON_FILL : Ui.hover(bx, by, bw, 26) ? Ui.PANEL : Ui.DEEP);
            g.fill(bx, by, bx + 3, by + 26, colorOf(team));
            g.drawString(font, (picked ? "✓ " : "") + Ui.teamName(team.id()), bx + 7, by + 4, Ui.TEXT, false);
            g.drawString(font, Ui.trim(font, members.isEmpty() ? Ui.t("bc.team.empty") : members, bw - 10), bx + 7, by + 15, Ui.MUTED, false);
            hits.add(new Ui.Hit(bx, by, bw, 26, "team", team.id(), members));
            i++;
        }
        Ui.button(g, font, hits, x + 8, y + h - 22, w - 16, 15, Ui.t("screen.blackchannel.team.close"), false, "close", "");
        Ui.tips(g, font, hits, mx, my);
        navigation.draw(g, hits);
        super.render(g, mx, my, pt);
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
            if ("close".equals(hit.action())) {
                onClose();
                return true;
            }
            if ("team".equals(hit.action())) {
                if (ModNetwork.CHANNEL != null) ModNetwork.CHANNEL.sendToServer(new ModNetwork.ActionPkt(Actions.TEAM, hit.arg()));
                onClose();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
