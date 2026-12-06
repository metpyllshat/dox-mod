package dev.blackchannel.client;

import dev.blackchannel.data.Contract;
import dev.blackchannel.logic.Actions;
import dev.blackchannel.logic.Catalog;
import dev.blackchannel.logic.Contracts;
import dev.blackchannel.logic.Teams;
import dev.blackchannel.menu.Menus;
import dev.blackchannel.net.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Телефон: прибор, а не окно. Сверху статус-бар (сеть, часы, батарея), под ним
 * шапка с позывным и состоянием эфира, полоса ШУМ и четыре вкладки —
 * ЭФИР, КАРТА, СЕТЬ, РЫНОК. Внизу поле ввода и строка вкладок.
 * <p>
 * Каждая зона знает свои границы: содержимое режется по высоте, поэтому строки
 * не наезжают друг на друга независимо от того, сколько пришло с сервера.
 */
public class PhoneScreen extends AbstractContainerScreen<Menus.PhoneMenu> {
    private static final int W = 248;
    private static final int H = 228;
    /** Верх зоны содержимого вкладки. */
    private static final int TOP = 58;
    /** Низ зоны содержимого вкладки. */
    private static final int BOTTOM = 184;
    private static final int TABS_Y = 188;
    private static final int TABS_H = 16;
    private static final int INPUT_Y = 208;

    private final Ui.Navigation navigation = new Ui.Navigation();
    private final List<Ui.Hit> hits = new ArrayList<>();
    private final List<Component> hoverLines = new ArrayList<>();
    private EditBox input;
    private int tab;
    private int manualPage = -1;
    private int chatScroll;
    private int marketTab;
    private int marketPage;
    private boolean strategicMap;
    private int selectedSector = -1, sectorScroll, sectorScrollMax;
    private int listPick = -1;
    private String shopPick = "";
    private ItemStack hoverStack = ItemStack.EMPTY;

    public PhoneScreen(Menus.PhoneMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = W;
        this.imageHeight = H;
        this.titleLabelY = 10000;
        this.inventoryLabelY = 10000;
    }

    @Override
    protected void init() {
        super.init();
        String draft = input == null ? "" : input.getValue();
        input = new EditBox(this.font, this.leftPos + 9, this.topPos + INPUT_Y + 3, W - 76, 10, Component.empty());
        input.setMaxLength(160);
        input.setBordered(false);
        input.setTextColor(Ui.TEXT);
        input.setHint(Component.translatable("screen.blackchannel.send_hint"));
        input.setValue(draft);
        addRenderableWidget(input);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {}

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.mouse(mx, my);
        renderBackground(g);
        hits.clear();
        hoverStack = ItemStack.EMPTY;
        hoverLines.clear();
        if (manualPage >= 0) {
            input.visible = false;
            ManualScreen.drawBook(g, this.font, hits, manualPage, width, height);
            navigation.draw(g, hits);
            return;
        }
        boolean typing = tab == 0;
        if (input != null) {
            input.visible = typing;
            if (!typing && input.isFocused()) input.setFocused(false);
        }
        int x = this.leftPos;
        int y = this.topPos;
        Ui.panel(g, x, y, W, H);
        drawStatus(g, x, y);
        drawHead(g, x, y);
        drawNoise(g, x, y);
        switch (tab) {
            case 0 -> drawFeed(g, x, y);
            case 1 -> drawMap(g, x, y);
            case 2 -> drawNet(g, x, y);
            case 4 -> drawContracts(g, x, y);
            default -> drawMarket(g, x, y, mx, my);
        }
        drawInput(g, x, y);
        drawTabs(g, x, y);
        for (var renderable : renderables) renderable.render(g, mx, my, pt);
        navigation.field(hits, input, "input");
        navigation.draw(g, hits);
        if (!hoverStack.isEmpty() && !hoverLines.isEmpty()) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (Component line : hoverLines) lines.addAll(this.font.split(line, 200));
            if (!lines.isEmpty()) g.renderTooltip(this.font, lines, mx, my);
        } else Ui.tips(g, this.font, hits, mx, my);
    }

    // ---------- шапка ----------

    private void drawStatus(GuiGraphics g, int x, int y) {
        int bars = Math.max(0, Math.min(4, ClientState.signal));
        for (int i = 0; i < 4; i++) {
            int barH = 4 + i * 3;
            g.fill(x + 8 + i * 5, y + 16 - barH, x + 11 + i * 5, y + 16, i < bars ? Ui.GREEN : 0xFF2A3238);
        }
        String clock = String.format("%02d:%02d", LocalTime.now().getHour(), LocalTime.now().getMinute());
        g.drawString(this.font, clock, x + W / 2 - this.font.width(clock) / 2, y + 5, Ui.TEXT, false);
        int charge = Math.max(0, Math.min(100, ClientState.battery));
        String pct = charge + "%";
        g.drawString(this.font, pct, x + W - 46 - this.font.width(pct), y + 5, Ui.MUTED, false);
        int bx = x + W - 42;
        g.fill(bx, y + 5, bx + 30, y + 16, 0xFF000000);
        g.fill(bx + 1, y + 6, bx + 29, y + 15, 0xFF12181C);
        int fill = Math.round(28 * charge / 100f);
        if (fill > 0) g.fill(bx + 1, y + 6, bx + 1 + fill, y + 15, charge > 50 ? Ui.GREEN : charge > 20 ? Ui.AMBER : Ui.RED);
        g.fill(bx + 30, y + 8, bx + 32, y + 13, 0xFF2A3238);
        Ui.divider(g, x + 6, y + 19, W - 12);
    }

    private void drawHead(GuiGraphics g, int x, int y) {
        String title = switch (tab) {
            case 0 -> Ui.t("screen.blackchannel.tab.feed");
            case 1 -> Ui.t("screen.blackchannel.tab.map");
            case 2 -> Ui.t("screen.blackchannel.tab.net");
            case 4 -> Ui.t("screen.blackchannel.tab.tasks");
            default -> Ui.t("screen.blackchannel.tab.market_short");
        };
        g.drawString(this.font, title, x + 8, y + 24, Ui.TEXT, false);
        String coins = "#" + ClientState.crypto;
        g.drawString(this.font, coins, x + W - 8 - this.font.width(coins), y + 24, Ui.AMBER, false);
        String handle = ClientState.handle == null || ClientState.handle.isEmpty() ? "—" : ClientState.handle;
        String crew = ClientState.crew == null || ClientState.crew.isEmpty() ? Ui.t(ClientState.matchActive ? "bc.team.solo" : "screen.blackchannel.no_crew") : Ui.teamName(ClientState.crew);
        String who = handle + " · " + crew;
        String state = linkState();
        int stateW = this.font.width(state);
        int whoW = W - 24 - stateW - 4;
        g.drawString(this.font, Ui.trim(this.font, who, Math.max(40, whoW)), x + 8, y + 35, Ui.MUTED, false);
        g.drawString(this.font, state, x + W - 8 - stateW, y + 35, linkColor(), false);
    }

    private String linkState() {
        if (ClientState.emp > 0) return Ui.t("bc.phone.emp");
        if (ClientState.airplane) return Ui.t("screen.blackchannel.state.air");
        if (ClientState.jammed) return Ui.t("screen.blackchannel.state.jammed");
        if (ClientState.faraday) return Ui.t("screen.blackchannel.state.cage");
        if (ClientState.uplink) return ClientState.dish ? Ui.t("screen.blackchannel.state.dish") : Ui.t("screen.blackchannel.state.rack");
        return Ui.t("screen.blackchannel.state.none");
    }

    private int linkColor() {
        if (ClientState.emp > 0 || ClientState.jammed) return Ui.RED;
        if (ClientState.uplink) return Ui.GREEN;
        return Ui.MUTED;
    }

    private void drawNoise(GuiGraphics g, int x, int y) {
        int level = Math.max(0, Math.min(100, ClientState.noise));
        String label = Ui.t("screen.blackchannel.noise");
        g.drawString(font, label, x + 8, y + 46, Ui.MUTED, false);
        int bx = x + 14 + font.width(label);
        Ui.bar(g, bx, y + 48, 64, 4, level / 100f, level >= 75 ? Ui.RED : Ui.AMBER);
        if (ClientState.baseDetails.getBoolean("founded")) {
            String base = ClientState.beaconIntegrity + "/" + ClientState.beaconMaxIntegrity;
            g.drawString(font, base, x + W - 8 - font.width(base), y + 45,
                    ClientState.beaconIntegrity < ClientState.beaconMaxIntegrity ? Ui.RED : Ui.GREEN, false);
        }
    }

    // ---------- ЭФИР ----------

    private void drawFeed(GuiGraphics g, int x, int y) {
        int chatTop = y + TOP;
        int chatBottom = y + 130;
        int ly = chatTop;
        String note = ClientState.resultFor("ops");
        if (!note.isEmpty()) {
            for (String line : Ui.wrap(this.font, note, W - 20)) {
                if (ly + 10 > chatTop + 22) break;
                g.drawString(this.font, line, x + 8, ly, Ui.AMBER, false);
                ly += 10;
            }
        }
        List<ClientState.ChatRow> chat = ClientState.chat;
        int room = Math.max(0, (chatBottom - ly) / 10);
        if (room > 0 && chat.size() > room) {
            int maxScroll = chat.size() - room;
            if (chatScroll > maxScroll) chatScroll = maxScroll;
            if (chatScroll < 0) chatScroll = 0;
        } else chatScroll = 0;
        int from = Math.max(0, chat.size() - room - chatScroll);
        int to = Math.min(chat.size(), from + room);
        if (chat.isEmpty() && note.isEmpty()) {
            g.drawString(this.font, Ui.t("screen.blackchannel.feed.empty"), x + 8, ly, Ui.MUTED, false);
        }
        for (int i = from; i < to && ly + 10 <= chatBottom; i++) {
            ClientState.ChatRow row = chat.get(i);
            g.drawString(this.font, Ui.trim(this.font, row.from() + ": " + row.text(), W - 20), x + 8, ly,
                    row.enc() ? Ui.BLUE : Ui.TEXT, false);
            ly += 10;
        }
        if (chat.size() > room) {
            String scrollHint = chatScroll > 0 ? "\u25B2 " + (chat.size() - to) + " \u25BC " + chatScroll : "";
            if (!scrollHint.isEmpty()) g.drawString(this.font, scrollHint, x + W - 8 - this.font.width(scrollHint), y + 132 - 10, Ui.MUTED, false);
            hits.add(new Ui.Hit(x + 8, y + TOP, W - 16, y + 132 - (y + TOP), "noop", "", Ui.t("screen.blackchannel.tip.scroll")));
        }
        Ui.divider(g, x + 6, y + 132, W - 12);

        // Пеленги
        int by = y + 136;
        g.drawString(this.font, Ui.t("screen.blackchannel.beams"), x + 8, by, Ui.MUTED, false);
        by += 10;
        int shown = 0;
        for (int i = ClientState.beams.size() - 1; i >= 0; i--) {
            ClientState.BeamRow beam = ClientState.beams.get(i);
            if (shown >= 2) break;
            String text = beam.handle + " " + Math.round(beam.angle) + "° ±" + Math.round(beam.alpha)
                    + (beam.samples > 1 ? " x" + beam.samples : "");
            g.drawString(this.font, Ui.trim(this.font, text, W - 20), x + 8, by, Ui.AMBER, false);
            by += 10;
            shown++;
        }
        if (shown == 0) {
            g.drawString(this.font, Ui.t("screen.blackchannel.beams.none"), x + 8, by, 0xFF4A545A, false);
            by += 10;
        }
        // Точки
        int ty = Math.max(by + 2, y + 158);
        int rows = 0;
        for (ClientState.IntelRow row : latestIntel()) {
            if (ty > y + BOTTOM - 10 || rows >= 2) break;
            String text = Ui.t("screen.blackchannel.point") + " " + row.handle + " · " + row.sector
                    + " ±" + row.err + " · " + age(row.age);
            g.drawString(this.font, Ui.trim(this.font, text, W - 20), x + 8, ty, row.stale ? Ui.MUTED : Ui.GREEN, false);
            ty += 10;
            rows++;
        }
    }

    // ---------- КАРТА ----------

    private void drawMap(GuiGraphics g, int x, int y) {
        Ui.button(g, this.font, hits, x + 8, y + TOP, 44, 11, Ui.t("screen.blackchannel.map.local"), null,
                !strategicMap, "mapmode", "local");
        Ui.button(g, this.font, hits, x + 54, y + TOP, 50, 11, Ui.t("screen.blackchannel.map.strategic"), null,
                strategicMap, "mapmode", "strategic");
        if (strategicMap) {
            drawStrategicMap(g, x, y);
            return;
        }
        int cx = x + 56;
        int cy = y + TOP + 57;
        int r = 42;
        Ui.well(g, cx - r, cy - r, r * 2, r * 2);
        for (int i = -r + 24; i < r; i += 24) {
            g.fill(cx - r, cy + i, cx + r, cy + i + 1, 0xFF1D2A24);
            g.fill(cx + i, cy - r, cx + i + 1, cy + r, 0xFF1D2A24);
        }
        g.fill(cx - r + r, cy - r, cx - r + r + 1, cy + r, 0xFF2B3A32);
        g.fill(cx - r, cy, cx + r, cy + 1, 0xFF2B3A32);
        if (this.minecraft != null && this.minecraft.player != null) {
            double px = this.minecraft.player.getX();
            double pz = this.minecraft.player.getZ();
            for (ClientState.BeamRow beam : ClientState.beams) {
                Ui.ray(g, cx, cy, r, ClientState.radarR, 0, 0, beam.angle, Ui.AMBER);
            }
            for (ClientState.Blip blip : ClientState.blips) {
                Ui.blip(g, cx, cy, r, ClientState.radarR, blip.dx(), blip.dz(), Ui.blipColor(blip.kind()));
            }
            if (ClientState.nodeActive) {
                int ndx = ClientState.nodeX - (int) px;
                int ndz = ClientState.nodeZ - (int) pz;
                Ui.blip(g, cx, cy, r, ClientState.radarR, ndx, ndz, Ui.AMBER);
            }
            for (ClientState.TowerRow tw : ClientState.towers) {
                int tdx = tw.x - (int) px;
                int tdz = tw.z - (int) pz;
                int towerRange = ClientState.radarR;
                if ((long) tdx * tdx + (long) tdz * tdz <= (long) towerRange * towerRange) {
                    Ui.towerBlip(g, cx, cy, r, towerRange, tdx, tdz, towerColor(tw), tw.disabled);
                }
            }
            Ui.selfArrow(g, cx, cy, this.minecraft.player.getYRot());
        }
        g.drawString(this.font, Ui.t("screen.blackchannel.north"), cx - 2, cy - r + 2, Ui.MUTED, false);
        // Ось расстояния под картой
        String range = "r " + ClientState.radarR;
        g.drawString(this.font, range, cx - this.font.width(range) / 2, cy + r + 3, 0xFF4A545A, false);

        if (!ClientState.uplink) {
            g.drawString(this.font, Ui.trim(font, Ui.t("bc.radar.local_only"), 103), x + 6, cy + r + 13, Ui.AMBER, false);
        }
        if (ClientState.nodeActive) {
            int dist = 0;
            if (this.minecraft != null && this.minecraft.player != null) {
                int px = this.minecraft.player.blockPosition().getX();
                int pz = this.minecraft.player.blockPosition().getZ();
                dist = (int) Math.sqrt((ClientState.nodeX - px) * (ClientState.nodeX - px) + (ClientState.nodeZ - pz) * (ClientState.nodeZ - pz));
            }
            g.drawString(this.font, ClientState.tip("screen.blackchannel.node.line", ClientState.nodeX, ClientState.nodeZ, dist), x + 8, cy + r + 20, Ui.GREEN, false);
        }
        // Правая колонка: что видно и что известно
        int rx = x + 112;
        int rw = W - 120;
        int ly = y + TOP;
        int bottom = y + BOTTOM;
        if (ClientState.beaconMaxIntegrity > 0) {
            String beacon = ClientState.tip("screen.blackchannel.beacon.status", ClientState.beaconTier,
                    ClientState.beaconIntegrity, ClientState.beaconMaxIntegrity);
            g.drawString(this.font, Ui.trim(this.font, beacon, rw), rx, ly, Ui.GREEN, false);
            ly += 10;
        }
        g.drawString(this.font, Ui.t("screen.blackchannel.contacts"), rx, ly, Ui.MUTED, false);
        ly += 10;
        int n = 0;
        for (ClientState.Blip blip : ClientState.blips) {
            if (n >= 4) break;
            String text = Ui.t("blackchannel.blip." + blip.kind());
            if (blip.label() != null && !blip.label().isEmpty() && !blip.label().equals(blip.kind())) {
                text += " " + blip.label();
            }
            text += " · " + blip.dist() + "м";
            g.drawString(this.font, Ui.trim(this.font, text, rw), rx, ly, Ui.blipColor(blip.kind()), false);
            ly += 10;
            n++;
        }
        if (n == 0) {
            g.drawString(this.font, Ui.t("screen.blackchannel.empty"), rx, ly, 0xFF4A545A, false);
            ly += 10;
        }
        ly += 4;
        // Вышки идут раньше сохранённых точек, иначе длинная история разведки полностью скрывает их статус.
        if (!ClientState.towers.isEmpty() && ly + 10 <= bottom) {
            g.drawString(this.font, Ui.t("screen.blackchannel.tower.title"), rx, ly, Ui.MUTED, false);
            ly += 10;
            int tn = 0;
            for (ClientState.TowerRow tw : ClientState.towers) {
                if (ly > bottom - 10 || tn >= 3) break;
                String label = towerLabel(tw);
                g.drawString(this.font, Ui.trim(this.font, label, rw), rx, ly, towerColor(tw), false);
                ly += 10;
                tn++;
            }
            if (ClientState.towers.size() > tn && ly <= bottom - 10) {
                g.drawString(this.font, ClientState.tip("screen.blackchannel.tower.more", ClientState.towers.size() - tn),
                        rx, ly, Ui.MUTED, false);
                ly += 10;
            }
            ly += 4;
        }
        if (!ClientState.intel.isEmpty() && ly <= bottom - 20) {
            g.drawString(this.font, Ui.t("screen.blackchannel.intel_queue"), rx, ly, Ui.MUTED, false);
            ly += 10;
        }
        for (ClientState.IntelRow row : latestIntel()) {
            if (ly > bottom - 10) break;
            g.drawString(this.font, Ui.trim(this.font, row.handle + " · " + row.sector + " ±" + row.err, rw), rx, ly,
                    row.stale ? Ui.MUTED : Ui.GREEN, false);
            ly += 10;
        }
        for (ClientState.TrackRow track : ClientState.trackers) {
            if (ly > bottom - 10) break;
            String text = (track.live() ? Ui.t("screen.blackchannel.track.live") : Ui.t("screen.blackchannel.track.was"))
                    + " " + track.direction() + (track.distance() >= 0 ? " · " + track.distance() + "m" : "");
            g.drawString(this.font, Ui.trim(this.font, text, rw), rx, ly, track.live() ? Ui.AMBER : Ui.MUTED, false);
            ly += 10;
        }
    }

    private void drawStrategicMap(GuiGraphics g, int x, int y) {
        if (!ClientState.matchActive) {
            g.drawString(font, Ui.t("bc.map.idle"), x + 9, y + TOP + 24, Ui.MUTED, false);
            return;
        }
        int left = x + 16, top = y + TOP + 23, cell = 12;
        var data = ClientState.baseDetails;
        var pois = data.getList("pois", net.minecraft.nbt.Tag.TAG_COMPOUND);
        int own = minecraft.player == null ? -1 : sectorAt(minecraft.player.getBlockX(), minecraft.player.getBlockZ());
        int chosen = selectedSector < 0 ? own : selectedSector;
        for (int row = 0; row < 8; row++) {
            g.drawString(font, String.valueOf(row + 1), left - 8, top + row * cell + 2, Ui.MUTED, false);
            g.drawString(font, String.valueOf((char) ('A' + row)), left + row * cell + 3, top - 10, Ui.MUTED, false);
        }
        for (int i = 0; i < 64; i++) {
            int px = left + i % 8 * cell, py = top + i / 8 * cell;
            g.fill(px, py, px + cell - 1, py + cell - 1, (i + i / 8) % 2 == 0 ? Ui.DEEP : Ui.PANEL);
            String name = sectorName(i);
            for (var signal : ClientState.sectors) {
                if (signal.col() + 8 * signal.row() != i) continue;
                if (signal.players() > 0) g.fill(px + 1, py + 2, px + 4, py + 9, Ui.RED);
                if (signal.beacons() > 0) g.fill(px + 7, py + 2, px + 10, py + 9, Ui.BLUE);
            }
            if (i == own) g.fill(px + 4, py + 8, px + 7, py + 11, Ui.GREEN);
            hits.add(new Ui.Hit(px, py, cell, cell, "sector", String.valueOf(i), name));
        }
        for (int i = 0; i < pois.size(); i++) {
            var poi = pois.getCompound(i);
            int tile = sectorAt(poi.getInt("x"), poi.getInt("z"));
            int px = left + tile % 8 * cell, py = top + tile / 8 * cell;
            g.fill(px + 2, py + 1, px + 5, py + 4, Ui.AMBER);
        }
        for (var tower : ClientState.towers) {
            int tile = sectorAt(tower.x, tower.z);
            int px = left + tile % 8 * cell + 6, py = top + tile / 8 * cell + 5;
            g.fill(px - 2, py, px + 3, py + 1, Ui.TEXT);
            g.fill(px, py - 2, px + 1, py + 3, Ui.TEXT);
        }
        if (chosen >= 0) g.renderOutline(left + chosen % 8 * cell, top + chosen / 8 * cell, cell, cell, Ui.EDGE);
        int rx = x + 118, rw = W - 125;
        int ly = y + TOP;
        g.drawString(font, ClientState.tip("bc.map.cell", chosen >= 0 ? sectorName(chosen) : "—"), rx, ly, Ui.EDGE, false);
        int contentTop = ly + 13;
        int contentBottom = y + BOTTOM - 44;
        ly = contentTop - sectorScroll * 10;
        g.enableScissor(rx, contentTop, rx + rw, contentBottom);
        if (chosen == own && own >= 0) ly = mapLine(g, rx, ly, rw, Ui.t("bc.map.you"), Ui.GREEN);
        for (var t : ClientState.towers) if (sectorAt(t.x, t.z) == chosen)
            ly = mapLine(g, rx, ly, rw, "+ " + towerLabel(t), towerColor(t));
        for (int i = 0; i < pois.size(); i++) {
            var p = pois.getCompound(i);
            if (sectorAt(p.getInt("x"), p.getInt("z")) == chosen) {
                ly = mapLine(g, rx, ly, rw, Ui.t("screen.blackchannel.admin.loc." + p.getString("type")), Ui.AMBER);
                ly = mapLine(g, rx, ly, rw, p.getInt("x") + " / " + p.getInt("z"), Ui.MUTED);
            }
        }
        boolean seen = false;
        for (var signal : ClientState.sectors) {
            if (signal.col() + 8 * signal.row() != chosen) continue;
            if (signal.players() > 0) ly = mapLine(g, rx, ly, rw, Ui.t("bc.map.contact"), Ui.RED);
            if (signal.beacons() > 0) ly = mapLine(g, rx, ly, rw, Ui.t("bc.map.beacon"), Ui.BLUE);
            ly = mapLine(g, rx, ly, rw, age(signal.age()), Ui.MUTED);
            seen = true;
        }
        if (!seen) ly = mapLine(g, rx, ly, rw, Ui.t("bc.map.quiet"), Ui.MUTED);
        g.disableScissor();
        sectorScrollMax = Math.max(0, (ly + sectorScroll * 10 - contentBottom + 9) / 10);
        sectorScroll = Math.min(sectorScroll, sectorScrollMax);
        Ui.divider(g, rx, y + BOTTOM - 42, rw);
        mapLine(g, rx, y + BOTTOM - 37, rw, Ui.t("bc.map.legend"), Ui.AMBER);
        mapLine(g, rx, y + BOTTOM - 25, rw, Ui.t("bc.map.select"), Ui.MUTED);
        boolean owned = ClientState.towers.stream().anyMatch(t -> t.own && !t.disabled);
        String label = Ui.t("screen.blackchannel.btn.tower_scan") + "  #" + ClientState.cfg("towerScan", 4);
        String tip = Ui.t(owned ? "bc.map.scan_help" : "bc.map.need_tower");
        boolean enabled = owned && ClientState.crypto >= ClientState.cfg("towerScan", 4);
        Ui.buttonEnabled(g, font, hits, rx, y + BOTTOM - 14, rw, 14, label, tip, enabled, Actions.TOWER_SCAN, "");
        if (!enabled) hits.add(new Ui.Hit(rx, y + BOTTOM - 14, rw, 14, "noop", "",
                owned ? ClientState.tip("blackchannel.result.no_crypto", ClientState.cfg("towerScan", 4)) : tip));
    }

    private int mapLine(GuiGraphics g, int x, int y, int w, String line, int color) {
        g.drawString(font, Ui.trim(font, line, w), x, y, color, false);
        return y + 10;
    }

    private static int sectorAt(int x, int z) {
        int size = Math.max(8, ClientState.matchSize);
        int col = net.minecraft.util.Mth.clamp((int) Math.floor((x - ClientState.matchCenterX + size * .5) * 8 / size), 0, 7);
        int row = net.minecraft.util.Mth.clamp((int) Math.floor((z - ClientState.matchCenterZ + size * .5) * 8 / size), 0, 7);
        return row * 8 + col;
    }

    private static String sectorName(int i) { return String.valueOf((char) ('A' + i % 8)) + (i / 8 + 1); }

    private static int towerColor(ClientState.TowerRow tower) {
        if (tower.owner.isEmpty()) return Ui.MUTED;
        return tower.own ? Ui.GREEN : Ui.RED;
    }

    private static String towerLabel(ClientState.TowerRow tower) {
        String key = tower.owner.isEmpty() ? "screen.blackchannel.tower.free"
                : tower.own ? "screen.blackchannel.tower.mine" : "screen.blackchannel.tower.enemy";
        String label = Ui.t(key);
        return tower.disabled ? label + " · " + Ui.t("screen.blackchannel.tower.disabled") : label;
    }

    // ---------- СЕТЬ ----------

    private void drawNet(GuiGraphics g, int x, int y) {
        int ly = y + TOP;
        int bottom = y + BOTTOM;
        Ui.button(g, this.font, hits, x + 8, ly, 84, 13, Ui.t("screen.blackchannel.btn.airplane"),
                Ui.t("screen.blackchannel.tip.airplane"), ClientState.airplane, Actions.AIR, "");
        Ui.button(g, this.font, hits, x + 96, ly, 56, 13, "DND", Ui.t("screen.blackchannel.tip.dnd"), ClientState.dnd, Actions.DND, "");
        Ui.button(g, this.font, hits, x + 156, ly, 84, 13, Ui.t("screen.blackchannel.btn.radar_hud"),
                ClientState.tip("screen.blackchannel.tip.radar_hud", ClientState.cfg("radarPhone", 52), ClientState.cfg("radarLaptop", 110),
                        ClientState.cfg("structure", 360), ClientState.cfg("dishBonus", 80)),
                ClientState.radarHud, Actions.RADAR, "");
        ly += 17;
        Ui.button(g, this.font, hits, x + 8, ly, W - 16, 13, Ui.t("screen.blackchannel.btn.manual"), null, false, "manual", "");
        ly += 21;

        // Состояние связи и расходников — строками, без кнопок
        Ui.well(g, x + 8, ly, W - 16, 54);
        int ry = ly + 4;
        line(g, x + 12, ry, Ui.t("screen.blackchannel.net.uplink"), uplinkText(), ClientState.uplink ? Ui.GREEN : Ui.RED);
        ry += 10;
        line(g, x + 12, ry, Ui.t("screen.blackchannel.net.vpn"), vpnText(), ClientState.vpn > 0 ? Ui.GREEN : Ui.MUTED);
        ry += 10;
        line(g, x + 12, ry, Ui.t("screen.blackchannel.net.ids"), ClientState.ids ? Ui.t("screen.blackchannel.on") : Ui.t("screen.blackchannel.off"),
                ClientState.ids ? Ui.GREEN : Ui.MUTED);
        ry += 10;
        line(g, x + 12, ry, Ui.t("screen.blackchannel.net.hard"), ClientState.hard ? Ui.t("screen.blackchannel.on") : Ui.t("screen.blackchannel.off"),
                ClientState.hard ? Ui.GREEN : Ui.MUTED);
        ry += 10;
        line(g, x + 12, ry, Ui.t("screen.blackchannel.net.sat"), String.valueOf(ClientState.sat), ClientState.sat > 0 ? Ui.AMBER : Ui.MUTED);
        ly += 58; // прошли well
        // Кнопки вышки: камера и скан (платно) — только если есть своя
        boolean hasOwn = anyOwnTower();
        if (bottom - ly >= 16) {
            Ui.buttonEnabled(g, this.font, hits, x + 8, ly, 112, 12, Ui.t("screen.blackchannel.btn.tower_cam"), ClientState.tip("screen.blackchannel.tip.tower_cam", ClientState.cfg("towerCam", 6)), hasOwn, "tower_cam", "");
            Ui.buttonEnabled(g, this.font, hits, x + 124, ly, 112, 12, Ui.t("screen.blackchannel.btn.tower_scan"), ClientState.tip("screen.blackchannel.tip.tower_scan", ClientState.cfg("towerScan", 4)), hasOwn, "tower_scan", "");
            ly += 16;
        }
        ly += 4;
        if (!ClientState.heard.isEmpty()) {
            g.drawString(this.font, Ui.t("screen.blackchannel.net.heard"), x + 8, ly, Ui.MUTED, false);
            ly += 10;
            int n = 0;
            for (ClientState.DeanonRow row : ClientState.heard) {
                if (ly > bottom - 10 || n >= 3) break;
                String name = row.name() != null && !row.name().isEmpty() ? row.name() : "?";
                g.drawString(this.font, Ui.trim(this.font, name, W - 20), x + 8, ly, name.equals("?") ? Ui.MUTED : Ui.GREEN, false);
                ly += 10;
                n++;
            }
            ly += 2;
        }
        String result = ClientState.resultFor("chat");
        if (!result.isEmpty()) {
            for (String part : Ui.wrap(this.font, result, W - 20)) {
                if (ly > bottom - 10) break;
                g.drawString(this.font, part, x + 8, ly, Ui.AMBER, false);
                ly += 10;
            }
        } else if (ClientState.heard.isEmpty()) {
            g.drawString(this.font, Ui.t("screen.blackchannel.net.hint"), x + 8, ly, 0xFF4A545A, false);
        }
    }

    private boolean anyOwnTower() {
        // Своя вышка — владелец совпадает с нашим отрядом. Раньше проверяли «чья-то», и кнопка была активна у всех.
        for (ClientState.TowerRow tw : ClientState.towers) if (tw.own && !tw.disabled) return true;
        return false;
    }

    private String uplinkText() {
        if (ClientState.uplink) return ClientState.dish ? Ui.t("screen.blackchannel.state.dish") : Ui.t("screen.blackchannel.state.rack");
        return Ui.t("screen.blackchannel.state.none");
    }

    private String vpnText() {
        return switch (ClientState.vpn) {
            case 0 -> Ui.t("screen.blackchannel.off");
            case 1 -> "VPN";
            case 2 -> "VPN +";
            default -> "DEEP VPN";
        };
    }

    private void line(GuiGraphics g, int x, int y, String label, String value, int color) {
        g.drawString(this.font, label, x, y, Ui.MUTED, false);
        g.drawString(this.font, value, x + W - 24 - this.font.width(value), y, color, false);
    }

    // ---------- РЫНОК ----------

    private void drawMarket(GuiGraphics g, int x, int y, int mx, int my) {
        int ty = y + TOP;
        int w = (W - 16 - 8) / 3;
        Ui.tab(g, this.font, hits, x + 8, ty, w, 14, Ui.t("screen.blackchannel.market.shop"), marketTab == 0, "mkt", "0");
        Ui.tab(g, this.font, hits, x + 8 + w + 4, ty, w, 14, Ui.t("screen.blackchannel.market.board"), marketTab == 1, "mkt", "1");
        Ui.tab(g, this.font, hits, x + 8 + (w + 4) * 2, ty, w, 14, Ui.t("screen.blackchannel.market.auction"), marketTab == 2, "mkt", "2");
        if (marketTab == 0) drawShop(g, x, ty, mx, my);
        else drawListings(g, x, ty, marketTab == 1, mx, my);
    }

    private void drawShop(GuiGraphics g, int x, int ty, int mx, int my) {
        List<Catalog.Entry> entries = Catalog.products().stream().map(e -> new Catalog.Entry(e.id(), e.item(),
                ClientState.cfg("price." + e.id(), e.price()), ClientState.cfg("count." + e.id(), e.count()))).toList();
        int pages = (entries.size() + 11) / 12;
        marketPage = Math.max(0, Math.min(marketPage, pages - 1));
        Catalog.Entry picked = null;
        for (int i = 0; i < 12; i++) {
            int sx = lotX(x, i % 6);
            int sy = lotY(ty, i / 6);
            int index = marketPage * 12 + i;
            if (index >= entries.size()) {
                emptyLot(g, sx, sy);
                continue;
            }
            Catalog.Entry entry = entries.get(index);
            ItemStack stack = new ItemStack(entry.item().get(), Math.max(1, entry.count()));
            boolean on = entry.id().equals(shopPick);
            if (on) picked = entry;
            hits.add(new Ui.Hit(sx, sy, 36, 38, "mpick", entry.id(), null));
            if (lot(g, sx, sy, stack, entry.price(), on)) {
                armTip(stack, entry.price(), Ui.t("screen.blackchannel.market.vendor"), null);
            }
        }
        if (picked == null) {
            marketFoot(g, x, ty, ItemStack.EMPTY, null, "", 0, null, "", pages);
            return;
        }
        ItemStack stack = new ItemStack(picked.item().get(), Math.max(1, picked.count()));
        String name = stack.getHoverName().getString();
        if (picked.count() > 1) name = name + " x" + picked.count();
        marketFoot(g, x, ty, stack, name, Ui.t("screen.blackchannel.market.vendor"), picked.price(), Actions.BUY, picked.id(), pages);
    }

    private void drawListings(GuiGraphics g, int x, int ty, boolean intelBoard, int mx, int my) {
        List<ClientState.ListingRow> rows = new ArrayList<>();
        for (ClientState.ListingRow row : ClientState.listings) {
            if (row.intel == intelBoard) rows.add(row);
        }
        if (rows.isEmpty()) {
            String empty = intelBoard ? Ui.t("screen.blackchannel.market.empty") : Ui.t("screen.blackchannel.market.empty_items");
            int ly = ty + 26;
            for (String line : Ui.wrap(this.font, empty, W - 28)) {
                if (ly > ty + 86) break;
                g.drawString(this.font, line, x + 14, ly, Ui.MUTED, false);
                ly += 10;
            }
            marketFoot(g, x, ty, ItemStack.EMPTY, "", "", 0, null, "", 1);
            return;
        }
        int pages = Math.max(1, (rows.size() + 11) / 12);
        if (marketPage >= pages) marketPage = pages - 1;
        if (marketPage < 0) marketPage = 0;
        int start = marketPage * 12;
        ClientState.ListingRow picked = null;
        for (int i = 0; i < 12; i++) {
            int sx = lotX(x, i % 6);
            int sy = lotY(ty, i / 6);
            int idx = start + i;
            if (idx >= rows.size()) {
                emptyLot(g, sx, sy);
                continue;
            }
            ClientState.ListingRow row = rows.get(idx);
            ItemStack stack = listingStack(row);
            boolean on = row.id == listPick;
            if (on) picked = row;
            hits.add(new Ui.Hit(sx, sy, 36, 38, "lpick", String.valueOf(row.id), null));
            if (lot(g, sx, sy, stack, row.price, on)) {
                armTip(stack, row.price, row.seller, null);
                if (row.intel) {
                    if (row.dim != null && !row.dim.isEmpty()) hoverLines.add(Component.literal(row.dim).withStyle(ChatFormatting.GRAY));
                    hoverLines.add(Component.literal(Ui.maskCoords(row.id)).withStyle(ChatFormatting.OBFUSCATED));
                }
            }
        }
        if (picked == null) {
            marketFoot(g, x, ty, ItemStack.EMPTY, null, "", 0, null, "", pages);
            return;
        }
        ItemStack stack = listingStack(picked);
        String name = stack.isEmpty() ? picked.desc : stack.getHoverName().getString();
        if (stack.getCount() > 1) name = name + " x" + stack.getCount();
        marketFoot(g, x, ty, stack, name, picked.seller, picked.price, Actions.BUY_LIST, String.valueOf(picked.id), pages);
    }

    private int lotX(int x, int col) {
        return x + 11 + col * 38;
    }

    private int lotY(int ty, int row) {
        return ty + 18 + row * 40;
    }

    private void emptyLot(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 36, sy + 38, 0xFF0C1210);
        g.fill(sx, sy, sx + 36, sy + 1, 0xFF17251F);
    }

    private boolean lot(GuiGraphics g, int sx, int sy, ItemStack stack, int price, boolean on) {
        boolean over = Ui.hover(sx, sy, 36, 38);
        g.fill(sx, sy, sx + 36, sy + 38, on ? Ui.ON_FILL : over ? 0xFF182120 : 0xFF101614);
        g.fill(sx, sy, sx + 36, sy + 1, on ? Ui.EDGE : over ? Ui.AMBER : Ui.EDGE_DIM);
        if (stack != null && !stack.isEmpty()) {
            g.renderItem(stack, sx + 10, sy + 4);
            g.renderItemDecorations(this.font, stack, sx + 10, sy + 4);
        } else {
            g.drawString(this.font, "?", sx + 15, sy + 12, Ui.MUTED, false);
        }
        String label = "#" + price;
        int pw = this.font.width(label);
        int color = price > ClientState.crypto ? Ui.RED : Ui.AMBER;
        g.drawString(this.font, label, sx + Math.max(2, (36 - pw) / 2), sy + 27, color, false);
        return over;
    }

    private void marketFoot(GuiGraphics g, int x, int ty, ItemStack stack, String title, String meta,
                            int price, String buyAction, String buyArg, int pages) {
        int fy = ty + 99;
        Ui.divider(g, x + 6, fy - 3, W - 12);
        if (stack == null || stack.isEmpty()) {
            String note = title == null || title.isEmpty() ? Ui.t("screen.blackchannel.market.pick") : title;
            int ly = fy + 2;
            for (String line : Ui.wrap(this.font, note, W - 24)) {
                if (ly > fy + 16) break;
                g.drawString(this.font, line, x + 10, ly, Ui.MUTED, false);
                ly += 10;
            }
        } else {
            g.renderItem(stack, x + 9, fy + 2);
            g.drawString(this.font, Ui.trim(this.font, title, 112), x + 28, fy + 1, Ui.TEXT, false);
            String lineText = (meta == null || meta.isEmpty() ? "" : meta + " ") + "#" + price;
            g.drawString(this.font, Ui.trim(this.font, lineText, 112), x + 28, fy + 11,
                    price > ClientState.crypto ? Ui.RED : Ui.AMBER, false);
            if (buyAction != null) {
                Ui.buttonEnabled(g, this.font, hits, x + 160, fy + 3, 78, 14, Ui.t("screen.blackchannel.market.buy"),
                        null, price <= ClientState.crypto, buyAction, buyArg);
            }
        }
        if (pages > 1) {
            int py = yForMarketFooter(ty);
            Ui.button(g, font, hits, x + 8, py, 24, 13, "‹", false, "market.prev", "");
            g.drawString(font, (marketPage + 1) + "/" + pages, x + 38, py + 2, Ui.TEXT, false);
            Ui.button(g, font, hits, x + 70, py, 24, 13, "›", false, "market.next", "");
        }
        String result = ClientState.resultFor(marketTab == 0 ? "market" : "board");
        if (!result.isEmpty()) g.drawString(this.font, Ui.trim(this.font, result, W - 108), x + 101, yForMarketFooter(ty) + 2, Ui.AMBER, false);
    }

    private int yForMarketFooter(int contentTop) { return contentTop - TOP + INPUT_Y; }

    private void armTip(ItemStack stack, int price, String seller, String extra) {
        hoverStack = stack;
        hoverLines.clear();
        if (this.minecraft != null && stack != null && !stack.isEmpty()) {
            hoverLines.addAll(Screen.getTooltipFromItem(this.minecraft, stack));
        }
        hoverLines.add(Component.literal("#" + price).withStyle(ChatFormatting.GOLD));
        if (seller != null && !seller.isEmpty()) hoverLines.add(Component.literal(seller).withStyle(ChatFormatting.GRAY));
        if (extra != null && !extra.isEmpty()) hoverLines.add(Component.literal(extra).withStyle(ChatFormatting.DARK_AQUA));
    }

    private ItemStack listingStack(ClientState.ListingRow row) {
        if (row.intel) {
            ItemStack paper = new ItemStack(Items.PAPER);
            String name = Ui.t("screen.blackchannel.market.intel");
            if (row.desc != null && !row.desc.isEmpty()) name = name + " " + row.desc;
            if (row.dim != null && !row.dim.isEmpty()) name = name + " " + row.dim;
            paper.setHoverName(Component.literal(name));
            return paper;
        }
        CompoundTag nbt = row.nbt;
        if (nbt != null && nbt.contains("id")) {
            ItemStack stack = ItemStack.of(nbt);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    // ---------- ввод и вкладки ----------

    private void drawInput(GuiGraphics g, int x, int y) {
        if (tab != 0) return;
        Ui.well(g, x + 8, y + INPUT_Y, W - 66, 14);
        g.fill(x + 8, y + INPUT_Y + 13, x + W - 58, y + INPUT_Y + 14, Ui.EDGE_DIM);
        Ui.button(g, this.font, hits, x + W - 56, y + INPUT_Y, 48, 14, Ui.t("screen.blackchannel.btn.send"), false, "send", "");
    }

    private void drawTabs(GuiGraphics g, int x, int y) {
        String[] names = {
                Ui.t("screen.blackchannel.tab.feed"),
                Ui.t("screen.blackchannel.tab.map"),
                Ui.t("screen.blackchannel.tab.net"),
                Ui.t("screen.blackchannel.tab.market_short"),
                Ui.t("screen.blackchannel.tab.tasks")
        };
        // порядок вкладок: ЭФИР, КАРТА, СЕТЬ, РЫНОК, ЗАДАЧИ — индекс совпадает с позицией
        for (int i = 0; i < names.length; i++) {
            Ui.tab(g, this.font, hits, x + 6 + i * 47, y + TABS_Y, 45, TABS_H, names[i], tab == i, "tab", String.valueOf(i));
        }
    }

    // ---------- задачи отряда ----------

    /** Три карточки контрактов: что нужно, прогресс, награда, срок, сдача предметов. */
    private void drawContracts(GuiGraphics g, int x, int y) {
        int ly = y + TOP;
        int bottom = y + BOTTOM;
        if (!ClientState.matchActive && (ClientState.crew == null || ClientState.crew.isEmpty())) {
            g.drawString(this.font, Ui.t("screen.blackchannel.contract.no_crew"), x + 8, ly + 4, Ui.MUTED, false);
            return;
        }
        if (ClientState.contracts.isEmpty()) {
            for (String part : Ui.wrap(this.font, Ui.t("screen.blackchannel.contract.empty"), W - 20)) {
                if (ly > bottom - 10) break;
                g.drawString(this.font, part, x + 8, ly, Ui.MUTED, false);
                ly += 10;
            }
            return;
        }
        for (ClientState.ContractRow row : ClientState.contracts) {
            if (ly + 36 > bottom) break;
            Ui.well(g, x + 8, ly, W - 16, 36);
            String title = Contracts.titleOf(row.kind(), row.target(), row.item()).getString();
            String prefix = row.desperate() ? Ui.t("screen.blackchannel.contract.desperate") + " · " : "";
            g.drawString(this.font, Ui.trim(this.font, prefix + title, W - 70), x + 12, ly + 4,
                    row.desperate() ? Ui.RED : Ui.TEXT, false);
            String reward = "+" + row.reward();
            g.drawString(this.font, reward, x + W - 14 - this.font.width(reward), ly + 4, Ui.GREEN, false);
            int done = Math.min(row.progress(), row.target());
            Ui.bar(g, x + 12, ly + 15, W - 40, 4, row.target() <= 0 ? 0f : (float) done / row.target(),
                    row.desperate() ? Ui.RED : Ui.AMBER);
            int left = Math.max(0, row.left());
            String meta = done + "/" + row.target() + " · " + String.format("%d:%02d", left / 60, left % 60);
            g.drawString(this.font, meta, x + 12, ly + 23, Ui.MUTED, false);
            if (Contract.DELIVER.equals(row.kind())) {
                Ui.button(g, this.font, hits, x + W - 14 - 56, ly + 21, 56, 11,
                        Ui.t("screen.blackchannel.contract.deliver"), null, false, Actions.CONTRACT_DELIVER,
                        String.valueOf(row.id()));
            }
            ly += 38;
        }
    }

    private String age(int seconds) {
        if (seconds < 60) return seconds + "с";
        return (seconds / 60) + "м" + (seconds % 60) + "с";
    }

    /** Телефон показывает актуальную точку позывного, а ноутбук хранит полную историю замеров. */
    private List<ClientState.IntelRow> latestIntel() {
        List<ClientState.IntelRow> latest = new ArrayList<>();
        Set<String> handles = new HashSet<>();
        for (int i = ClientState.intel.size() - 1; i >= 0; i--) {
            ClientState.IntelRow row = ClientState.intel.get(i);
            if (handles.add(row.handle)) latest.add(row);
        }
        return latest;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        navigation.clear();
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (Ui.Hit hit : hits) {
            if (!Ui.inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if ("field".equals(hit.action())) {
                var field = input;
                setFocused(field);
                field.mouseClicked(mx, my, button);
                return true;
            }
            onHit(hit);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void onHit(Ui.Hit hit) {
        Sfx.play("ui.click");
        switch (hit.action()) {
            case "tab" -> tab = Integer.parseInt(hit.arg());
            case "sector" -> { selectedSector = Integer.parseInt(hit.arg()); sectorScroll = 0; }
            case "mapmode" -> strategicMap = "strategic".equals(hit.arg());
            case "mkt" -> {
                marketTab = Integer.parseInt(hit.arg());
                marketPage = 0;
            }
            case "mpick" -> shopPick = hit.arg();
            case "lpick" -> listPick = Integer.parseInt(hit.arg());
            case "manual" -> { manualPage = ManualScreen.initialPage(); input.setFocused(false); }
            case "prev", "next" -> manualPage = ManualScreen.turn(manualPage, hit.action());
            case "back" -> manualPage = -1;
            case "market.prev" -> { marketPage = Math.max(0, marketPage - 1); shopPick = ""; listPick = -1; }
            case "market.next" -> { marketPage++; shopPick = ""; listPick = -1; }
            case "noop" -> { }
            case "send" -> submit();
            default -> send(hit.action(), hit.arg());
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 258) {
            if (getFocused() != null) setFocused(null);
        }
        if (input == null || !input.isFocused()) {
            if (navigation.key(hits, key, mods, hit -> mouseClicked(hit.x() + 1, hit.y() + 1, 0))) return true;
        }
        if (manualPage >= 0) {
            if (key == 256) { manualPage = -1; return true; }
            if (key == 263 || key == 262) { manualPage = ManualScreen.turn(manualPage, key == 263 ? "prev" : "next"); return true; }
        }
        if ((key == 257 || key == 335) && input != null && input.isFocused()) {
            submit();
            return true;
        }
        if (input != null && input.isFocused() && key != 256 && key != 258) {
            input.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void submit() {
        if (input == null) return;
        String text = input.getValue().trim();
        if (text.isEmpty()) return;
        chatScroll = 0;
        if (text.startsWith("@")) {
            int space = text.indexOf(' ');
            if (space > 1) {
                send(Actions.DM, text.substring(1, space) + " " + text.substring(space + 1).trim());
                input.setValue("");
                return;
            }
        }
        send(Actions.SAY, text);
        input.setValue("");
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 0) {
            int sc = (int) Math.signum(delta);
            chatScroll = Math.max(0, chatScroll - sc);
            return true;
        }
        if (tab == 1 && strategicMap) sectorScroll = Math.max(0, Math.min(sectorScrollMax, sectorScroll - (int) Math.signum(delta)));
        if (tab == 3) marketPage = Math.max(0, marketPage - (int) Math.signum(delta));
        return true;
    }

    private void send(String action, String arg) {
        if (ModNetwork.CHANNEL != null) ModNetwork.CHANNEL.sendToServer(new ModNetwork.ActionPkt(action, arg == null ? "" : arg));
    }
}
