package dev.blackchannel.client;

import dev.blackchannel.logic.Actions;
import dev.blackchannel.menu.Menus;
import dev.blackchannel.net.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

public class LaptopScreen extends AbstractContainerScreen<Menus.LaptopMenu> {
    private int panelWidth = 340;
    private static final int HEIGHT = 230;
    private static final int PRICE_X = 52;
    private static final int PRICE_Y = 86;
    private static final int SLIDER_X = 120;
    private static final int SLIDER_Y = 88;
    private static final int SLIDER_W = 128;

    private final Ui.Navigation navigation = new Ui.Navigation();
    private final List<Ui.Hit> hits = new ArrayList<>();
    private EditBox input;
    private EditBox priceBox;
    private int selected = -1;
    private int historyScroll;
    private int page;
    private int price = 24;
    private boolean wipeArmed;
    private boolean dragPrice;
    private ItemStack hoverStack = ItemStack.EMPTY;
    private boolean hoverHidden;

    public LaptopScreen(Menus.LaptopMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = panelWidth;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = 10000;
        this.titleLabelY = 10000;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(340, width - 4);
        imageWidth = panelWidth;
        String draft = input == null ? "" : input.getValue();
        super.init();
        if (this.leftPos < 2) this.leftPos = 2;
        if (this.topPos < 2) this.topPos = 2;
        input = new EditBox(this.font, this.leftPos + 15, this.topPos + 68, panelWidth - 120, 10, Component.empty());
        input.setMaxLength(64);
        input.setBordered(false);
        input.setTextColor(Ui.TEXT);
        input.setHint(Component.translatable("screen.blackchannel.hint.handle"));
        input.setValue(draft);
        addRenderableWidget(input);
        priceBox = new EditBox(this.font, this.leftPos + PRICE_X + 2, this.topPos + PRICE_Y + 2, 52, 10, Component.empty());
        priceBox.setMaxLength(4);
        priceBox.setBordered(false);
        priceBox.setTextColor(Ui.AMBER);
        priceBox.setValue(String.valueOf(price));
        priceBox.setHint(Component.translatable("screen.blackchannel.hint.price"));
        priceBox.setFilter(text -> text.isEmpty() || text.chars().allMatch(Character::isDigit));
        addRenderableWidget(priceBox);
        setInitialFocus(input);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = this.leftPos;
        int y = this.topPos;
        Ui.panel(g, x, y, panelWidth, HEIGHT);
        Ui.divider(g, x + 6, y + 26, panelWidth - 12);
        Ui.well(g, x + 6, y + 46, panelWidth - 12, HEIGHT - 52);
        if (page == 0) {
            g.fill(x + 9, y + 61, x + panelWidth - 99, y + 83, Ui.PANEL);
            g.renderOutline(x + 9, y + 61, panelWidth - 108, 22, input.isFocused() ? Ui.EDGE : Ui.EDGE_DIM);
        }
        if (page == 2) {
            g.fill(x + PRICE_X, y + PRICE_Y, x + PRICE_X + 56, y + PRICE_Y + 12, 0xFF0B0F12);
            for (Slot slot : this.menu.slots) {
                if (!slot.isActive()) continue;
                g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF0B0F12);
                g.renderOutline(x + slot.x - 1, y + slot.y - 1, 18, 18, Ui.EDGE_DIM);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hoverStack = ItemStack.EMPTY;
        hoverHidden = false;
        Ui.mouse(mx, my);
        hits.clear();
        layoutSlots();
        syncWidgets();
        renderBackground(g);
        g.fill(0, 0, this.width, this.height, 0xC0101010);
        super.render(g, mx, my, pt);
        int x1 = Math.max(0, this.leftPos + 1);
        int y1 = Math.max(0, this.topPos + 1);
        int x2 = Math.min(this.width, this.leftPos + panelWidth - 1);
        int y2 = Math.min(this.height, this.topPos + HEIGHT - 1);
        boolean clip = x2 > x1 && y2 > y1;
        if (clip) g.enableScissor(x1, y1, x2, y2);
        if (selected >= 0 && picked() == null) selected = -1;
        drawChrome(g, mx, my);
        if (clip) g.disableScissor();
        navigation.field(hits, input, "input");
        navigation.field(hits, priceBox, "priceBox");
        navigation.draw(g, hits);
        if (page == 2 && hoveredSlot != null && hoveredSlot.hasItem()) renderTooltip(g, mx, my);
        else if (!hoverStack.isEmpty()) g.renderTooltip(this.font, hoverStack, mx, my);
        else if (hoverHidden) noteTip(g, Ui.t("screen.blackchannel.peek_hidden"), mx, my);
        else Ui.tips(g, this.font, hits, mx, my);
    }

    private void drawChrome(GuiGraphics g, int mx, int my) {
        int x = this.leftPos;
        int y = this.topPos;
        g.drawString(font, Ui.t("bc.laptop.title"), x + 9, y + 5, Ui.TEXT, false);
        String balance = "#" + ClientState.crypto;
        g.drawString(font, balance, x + panelWidth - 9 - font.width(balance), y + 5, Ui.AMBER, false);
        String status = ClientState.tip("bc.laptop.status", ClientState.battery, ClientState.noise,
                Ui.t(ClientState.uplink ? "bc.laptop.link" : "bc.laptop.offline"));
        g.drawString(font, Ui.trim(font, status, panelWidth - 18), x + 9, y + 16, Ui.MUTED, false);
        int tw = (panelWidth - 20) / 3;
        tab(g, x + 8, y + 29, tw, Ui.t("screen.blackchannel.tab.ops"), null, 0);
        tab(g, x + 10 + tw, y + 29, tw, Ui.t("screen.blackchannel.tab.bag"), Ui.t("screen.blackchannel.bag_note"), 1);
        tab(g, x + 12 + tw * 2, y + 29, tw, Ui.t("screen.blackchannel.tab.sell"), Ui.t("screen.blackchannel.tip.sell_item"), 2);
        if (page == 0) drawOps(g, x, y);
        else if (page == 1) drawBag(g, x, y, mx, my);
        else drawSell(g, x, y);
    }

    private void tab(GuiGraphics g, int x, int y, int w, String label, String tip, int index) {
        Ui.tab(g, this.font, hits, x, y, w, 14, label, page == index, "page", String.valueOf(index));
        if (tip != null && page == index) hits.set(hits.size() - 1, new Ui.Hit(x, y, w, 14, "page", String.valueOf(index), tip));
    }

    private void drawOps(GuiGraphics g, int x, int y) {
        g.drawString(font, Ui.t("bc.laptop.target"), x + 10, y + 50, Ui.TEXT, false);
        String blocked = traceBlock();
        String trace = Ui.t("bc.laptop.trace") + "  #" + calcTracePrice();
        if (blocked.isEmpty()) Ui.button(g, font, hits, x + panelWidth - 95, y + 61, 86, 22, trace, tipTrace(), true, Actions.TRACE, "");
        else {
            Ui.buttonEnabled(g, font, hits, x + panelWidth - 95, y + 61, 86, 22, trace, blocked, false, Actions.TRACE, "");
            hits.add(new Ui.Hit(x + panelWidth - 95, y + 61, 86, 22, "noop", "", blocked));
        }
        int chipX = x + 9;
        if (minecraft.getConnection() != null) {
            var names = minecraft.getConnection().getOnlinePlayers().stream().map(p -> p.getProfile().getName())
                    .filter(name -> !name.equalsIgnoreCase(minecraft.player.getGameProfile().getName()))
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            for (String name : names) {
                int width = Math.min(font.width(name) + 10, 88);
                if (chipX + width > x + panelWidth - 8) break;
                Ui.button(g, font, hits, chipX, y + 86, width, 13, name, name, name.equalsIgnoreCase(input.getValue()), "target", name);
                chipX += width + 3;
            }
        }
        if (chipX == x + 9) g.drawString(font, Ui.t("bc.laptop.solo"), chipX, y + 88, Ui.MUTED, false);
        int col = (panelWidth - 24) / 2;
        int rx = x + 15 + col;
        Ui.well(g, x + 8, y + 104, col, 66);
        Ui.well(g, rx, y + 104, col, 66);
        g.drawString(font, Ui.t("screen.blackchannel.intel_queue"), x + 12, y + 109, Ui.EDGE, false);
        g.drawString(font, Ui.t("bc.laptop.bearing"), rx + 4, y + 109, Ui.EDGE, false);
        int line = y + 123;
        historyScroll = Math.max(0, Math.min(historyScroll, ClientState.intel.size() - 3));
        for (int i = ClientState.intel.size() - 1 - historyScroll; i >= 0 && line <= y + 153; i--, line += 15) {
            var row = ClientState.intel.get(i);
            Ui.row(g, font, x + 10, line, col - 4, 13, row.handle, row.sector, row.id == selected, row.stale ? Ui.MUTED : Ui.TEXT);
            hits.add(new Ui.Hit(x + 10, line, col - 4, 13, "pick", String.valueOf(row.id), row.handle + " · " + row.sector));
        }
        if (ClientState.intel.isEmpty()) paragraph(g, Ui.t("bc.laptop.empty"), x + 12, line, col - 8, Ui.MUTED, 3);
        var beams = diagramBeams();
        if (beams.isEmpty()) paragraph(g, Ui.t("bc.laptop.no_bearing"), rx + 4, y + 123, col - 8, Ui.MUTED, 3);
        else {
            drawBeamDiagram(g, rx + 3, y + 120, col - 6, 35, beams);
            var beam = java.util.Collections.min(beams, java.util.Comparator.comparingInt(row -> row.age));
            g.drawString(font, Ui.trim(font, beamSource(beam) + " " + Math.round(beam.angle) + "° ±" + Math.round(beam.alpha) + "°",
                    col - 8), rx + 4, y + 158, beamColor(beam), false);
        }
        int w = (panelWidth - 22) / 3;
        String[] actions = {Actions.UAV, Actions.BOMB, Actions.PEEK};
        String[] costs = {"uavCost", "bombCost", "peekCost"};
        String[] labels = {"bc.laptop.uav", "bc.laptop.flood", "bc.laptop.peek"};
        String[] tips = {tipUav(), tipBomb(), tipPeek()};
        for (int i = 0; i < 3; i++) {
            int cost = ClientState.cfg(costs[i], i == 2 ? 8 : 3);
            boolean enabled = (free() || ClientState.crypto >= cost) && (i != 1 || !input.getValue().isBlank()) && (i != 2 || picked() != null);
            Ui.buttonEnabled(g, font, hits, x + 8 + i * (w + 3), y + 175, w, 18,
                    Ui.t(labels[i]) + " #" + cost, tips[i], enabled, actions[i], "");
        }
        String result = ClientState.resultFor("ops");
        paragraph(g, result.isEmpty() ? blocked : result, x + 9, y + 200, panelWidth - 105,
                result.isEmpty() ? Ui.MUTED : Ui.AMBER, 2);
        Ui.button(g, font, hits, x + panelWidth - 90, y + 199, 81, 17, Ui.t(wipeArmed ? "bc.confirm" : "bc.laptop.wipe"),
                Ui.t("screen.blackchannel.tip.wipe"), wipeArmed, Actions.WIPE, "");
    }

    private boolean free() { return minecraft.player != null && minecraft.player.getAbilities().instabuild; }

    private String traceBlock() {
        if (input.getValue().isBlank()) return Ui.t("bc.laptop.manual");
        if (!free() && ClientState.crypto < calcTracePrice()) return ClientState.tip("blackchannel.result.no_crypto", calcTracePrice());
        if (ClientState.cdT > 0) return ClientState.tip("bc.laptop.wait", ClientState.cdT);
        if (!free() && !ClientState.uplink) return Ui.t("blackchannel.result.no_uplink");
        return "";
    }

    private void drawBeamDiagram(GuiGraphics g, int x, int y, int w, int h, List<ClientState.BeamRow> diagram) {
        Ui.well(g, x, y, w, h);
        for (int i = 1; i < 4; i++) g.fill(x + w * i / 4, y, x + w * i / 4 + 1, y + h, 0xFF222222);
        g.fill(x, y + h / 2, x + w, y + h / 2 + 1, 0xFF222222);

        if (!diagram.isEmpty()) {
            for (ClientState.BeamRow beam : diagram) {
                int ox = x + w / 2;
                int oz = y + h / 2;
                int[] left = rayEnd(ox, oz, beam.angle - beam.alpha, x + 2, y + 2, x + w - 3, y + h - 3);
                int[] right = rayEnd(ox, oz, beam.angle + beam.alpha, x + 2, y + 2, x + w - 3, y + h - 3);
                int coneColor = "tower".equalsIgnoreCase(beam.source) ? 0x667FE08A : 0x66E0A72E;
                Ui.line(g, ox, oz, left[0], left[1], coneColor);
                Ui.line(g, ox, oz, right[0], right[1], coneColor);
                int[] end = rayEnd(ox, oz, beam.angle, x + 2, y + 2, x + w - 3, y + h - 3);
                int color = beamColor(beam);
                Ui.arrow(g, ox, oz, end[0], end[1], color);
                g.fill(ox - 1, oz - 1, ox + 2, oz + 2, color);
            }
        }

        String north = Ui.t("screen.blackchannel.north");
        String east = Ui.t("screen.blackchannel.east");
        String south = Ui.t("screen.blackchannel.south");
        String west = Ui.t("screen.blackchannel.west");
        int compass = 0xFF596268;
        g.drawString(this.font, north, x + (w - this.font.width(north)) / 2, y + 2, compass, false);
        g.drawString(this.font, east, x + w - this.font.width(east) - 2, y + (h - 8) / 2, compass, false);
        g.drawString(this.font, south, x + (w - this.font.width(south)) / 2, y + h - 10, compass, false);
        g.drawString(this.font, west, x + 2, y + (h - 8) / 2, compass, false);
    }

    private static int[] rayEnd(int ox, int oy, double angle, int left, int top, int right, int bottom) {
        double dx = Math.cos(Math.toRadians(angle));
        double dy = Math.sin(Math.toRadians(angle));
        double distance = Double.POSITIVE_INFINITY;
        if (dx > 0.0001) distance = Math.min(distance, (right - ox) / dx);
        else if (dx < -0.0001) distance = Math.min(distance, (left - ox) / dx);
        if (dy > 0.0001) distance = Math.min(distance, (bottom - oy) / dy);
        else if (dy < -0.0001) distance = Math.min(distance, (top - oy) / dy);
        if (!Double.isFinite(distance) || distance < 0.0) return new int[]{ox, oy};
        return new int[]{(int) Math.round(ox + dx * distance), (int) Math.round(oy + dy * distance)};
    }

    private static int beamColor(ClientState.BeamRow beam) {
        return "tower".equalsIgnoreCase(beam.source) ? Ui.GREEN : Ui.AMBER;
    }

    private static String beamSource(ClientState.BeamRow beam) {
        return Ui.t("screen.blackchannel.beam." + ("tower".equalsIgnoreCase(beam.source) ? "tower" : "trace"));
    }

    /** Не смешиваем на одной схеме лучи разных целей и измерений. */
    private List<ClientState.BeamRow> diagramBeams() {
        List<ClientState.BeamRow> rows = new ArrayList<>();
        ClientState.BeamRow reference = null;
        String requested = input == null ? "" : input.getValue().trim();
        if (!requested.isEmpty()) {
            for (ClientState.BeamRow beam : ClientState.beams) {
                if (beam.samples > 0 && beam.handle.equalsIgnoreCase(requested)
                        && (reference == null || beam.age <= reference.age)) reference = beam;
            }
        }
        if (reference == null && requested.isEmpty()) {
            for (ClientState.BeamRow beam : ClientState.beams) {
                if (beam.samples > 0 && (reference == null || beam.age <= reference.age)) reference = beam;
            }
        }
        if (reference == null) return rows;
        for (ClientState.BeamRow beam : ClientState.beams) {
            if (beam.samples > 0 && beam.handle.equals(reference.handle) && beam.dim.equals(reference.dim)) rows.add(beam);
        }
        return rows;
    }

    private int calcTracePrice() {
        return ClientState.cfg("traceCost", 2);
    }

    private ClientState.IntelRow picked() {
        for (ClientState.IntelRow row : ClientState.intel) if (row.id == selected) return row;
        return null;
    }

    private void drawBag(GuiGraphics g, int x, int y, int mx, int my) {
        g.drawString(this.font, Ui.t("screen.blackchannel.bag_title"), x + 8, y + 50, Ui.TEXT, false);
        String selInfo = selected >= 0 ? ClientState.tip("screen.blackchannel.bag.sel", String.valueOf(selected)) : Ui.t("screen.blackchannel.bag.no_sel");
        g.drawString(this.font, Ui.trim(this.font, selInfo, 160), x + 8, y + 62, selected >= 0 ? Ui.GREEN : Ui.MUTED, false);
        boolean canSnap = picked() != null && (free() || ClientState.crypto >= ClientState.cfg("peekCost", 8));
        Ui.buttonEnabled(g, this.font, hits, x + panelWidth - 100, y + 50, 90, 16, Ui.t("screen.blackchannel.btn.snap"), tipPeek(), canSnap, Actions.PEEK, "");
        int iy = y + 72;
        g.drawString(this.font, Ui.t("screen.blackchannel.bag.pick"), x + 8, iy, Ui.MUTED, false);
        iy += 10;
        int shown = 0;
        historyScroll = Math.max(0, Math.min(historyScroll, ClientState.intel.size() - 2));
        for (int i = ClientState.intel.size() - 1 - historyScroll; i >= 0; i--) {
            ClientState.IntelRow row = ClientState.intel.get(i);
            if (iy > y + 102 || shown >= 3) break;
            String label = "#" + row.id + " " + row.handle + " · " + row.sector + " \u00B1" + row.err;
            Ui.row(g, this.font, x + 8, iy, panelWidth - 16, 10, label, null, row.id == selected, row.stale ? Ui.MUTED : Ui.GREEN);
            hits.add(new Ui.Hit(x + 8, iy, panelWidth - 16, 10, "pick", String.valueOf(row.id), row.handle + " · " + row.sector));
            iy += 11;
            shown++;
        }
        if (shown == 0) g.drawString(this.font, Ui.t("screen.blackchannel.bag.empty"), x + 8, iy, Ui.MUTED, false);
        for (int i = 0; i < 36; i++) {
            int col = i % 9;
            int row = i / 9;
            drawPeek(g, x + 8 + col * 18, y + 108 + row * 18, findPeek(i), mx, my);
        }
        for (int i = 0; i < 9; i++) {
            drawPeek(g, x + 8 + i * 18, y + 180, findPeek(36 + i), mx, my);
        }
        int side = x + 175;
        Ui.well(g, side, y + 108, panelWidth - 184, 89);
        g.drawString(font, Ui.t("bc.laptop.snapshot"), side + 5, y + 114, Ui.EDGE, false);
        var picked = picked();
        if (picked != null) {
            paragraph(g, picked.handle + " · " + picked.sector, side + 5, y + 130, panelWidth - 194, Ui.TEXT, 2);
        } else paragraph(g, Ui.t("screen.blackchannel.bag.hint_empty"), side + 5, y + 130, panelWidth - 194, Ui.MUTED, 5);
        String res = ClientState.resultFor("bag");

        paragraph(g, res, x + 8, y + 200, panelWidth - 16, Ui.AMBER, 2);
    }

    private void drawPeek(GuiGraphics g, int sx, int sy, ClientState.PeekSlot slot, int mx, int my) {
        boolean hidden = slot != null && slot.hidden();
        boolean over = mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16;
        g.fill(sx, sy, sx + 16, sy + 16, hidden ? 0xFF2A1418 : 0xFF0B0F12);
        if (over) g.fill(sx - 1, sy - 1, sx + 17, sy, Ui.EDGE);
        ItemStack stack = peekStack(slot);
        if (!stack.isEmpty()) {
            g.renderItem(stack, sx, sy);
            g.renderItemDecorations(this.font, stack, sx, sy);
        }
        if (!over) return;
        if (stack.isEmpty()) hoverHidden = hidden;
        else hoverStack = stack;
    }

    private ItemStack peekStack(ClientState.PeekSlot slot) {
        if (slot == null) return ItemStack.EMPTY;
        CompoundTag nbt = slot.nbt();
        if (nbt != null && nbt.contains("id")) {
            ItemStack stack = ItemStack.of(nbt);
            if (!stack.isEmpty()) return stack;
        }
        if (slot.id() == null || slot.id().isEmpty()) return ItemStack.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(slot.id());
        if (id == null) return ItemStack.EMPTY;
        Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == Items.AIR) return ItemStack.EMPTY;
        return new ItemStack(item, Math.max(1, slot.count()));
    }

    private ClientState.PeekSlot findPeek(int index) {
        for (ClientState.PeekSlot slot : ClientState.peek) if (slot.slot() == index) return slot;
        return null;
    }

    private void drawSell(GuiGraphics g, int x, int y) {
        paragraph(g, Ui.t("screen.blackchannel.sell_note"), x + 8, y + 50, panelWidth - 16, Ui.MUTED, 2);
        g.drawString(this.font, Ui.t("screen.blackchannel.slot_label"), x + 8, y + 72, Ui.MUTED, false);
        g.drawString(this.font, Ui.t("screen.blackchannel.price_label"), x + PRICE_X, y + 72, Ui.MUTED, false);
        syncPriceFromBox();
        g.fill(x + SLIDER_X, y + SLIDER_Y, x + SLIDER_X + SLIDER_W, y + SLIDER_Y + 4, 0xFF0B0F12);
        int knob = (int) ((price - 1) / 4999f * (SLIDER_W - 4));
        g.fill(x + SLIDER_X + knob, y + SLIDER_Y - 2, x + SLIDER_X + knob + 4, y + SLIDER_Y + 6, Ui.EDGE);
        Ui.buttonEnabled(g, this.font, hits, x + 8, y + 104, 118, 13, Ui.t("screen.blackchannel.btn.sell_item"), Ui.t("screen.blackchannel.tip.sell_item"), !menu.sale.isEmpty(), "sell-item", "");
        Ui.buttonEnabled(g, this.font, hits, x + 132, y + 104, 118, 13, Ui.t("screen.blackchannel.btn.sell_intel"),
                Ui.t("screen.blackchannel.tip.sell_intel"), picked() != null, Actions.SELL, "");
        int side = x + 176;
        Ui.well(g, side, y + 122, panelWidth - 186, 79);
        g.drawString(font, Ui.t("bc.laptop.listing"), side + 5, y + 128, Ui.EDGE, false);
        g.drawString(font, "#" + price, side + 5, y + 143, Ui.AMBER, false);
        paragraph(g, picked() == null ? Ui.t("screen.blackchannel.bag.no_sel") : picked().handle, side + 5, y + 160, panelWidth - 196, Ui.MUTED, 3);
        g.drawString(this.font, Ui.t("screen.blackchannel.inv_label"), x + 8, y + 118, Ui.MUTED, false);
        g.drawString(this.font, Ui.trim(this.font, ClientState.resultFor("sell"), panelWidth - 16), x + 8, y + 208, Ui.AMBER, false);
    }

    private int paragraph(GuiGraphics g, String text, int x, int y, int maxW, int color, int maxLines) {
        if (text == null || text.isEmpty() || maxW < 8) return y;
        int n = 0;
        for (String line : Ui.wrap(this.font, text, maxW)) {
            if (n >= maxLines) break;
            g.drawString(this.font, Ui.trim(this.font, line, maxW), x, y, color, false);
            y += 10;
            n++;
        }
        return y;
    }

    private void noteTip(GuiGraphics g, String text, int mx, int my) {
        if (text == null || text.isEmpty()) return;
        String line = Ui.trim(this.font, text, 180);
        int w = this.font.width(line) + 8;
        int tx = Math.min(mx + 8, Math.max(2, this.width - w - 2));
        int ty = Math.min(my + 8, Math.max(2, this.height - 16));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(tx, ty, tx + w, ty + 14, 0xF0101418);
        g.fill(tx, ty, tx + w, ty + 1, Ui.EDGE);
        g.drawString(this.font, line, tx + 4, ty + 3, Ui.TEXT, false);
        g.pose().popPose();
    }

    private void layoutSlots() {
        this.menu.showSlots = page == 2;
    }

    private void syncWidgets() {
        if (input != null) {
            input.visible = page == 0;
            if (page != 0 && input.isFocused()) input.setFocused(false);
        }
        if (priceBox != null) {
            priceBox.visible = page == 2;
            if (page != 2 && priceBox.isFocused()) priceBox.setFocused(false);
        }
    }

    private String tipTrace() {
        return ClientState.tip("screen.blackchannel.tip.trace",
                ClientState.cfg("traceCost", 2), ClientState.cfg("traceBase", 500),
                mul(ClientState.cfg("traceVpnMul", 150)), mul(ClientState.cfg("traceVpnDeep", 200)),
                ClientState.cfg("traceFail", 5), ClientState.cfg("traceFailVpn", 12),
                ClientState.cfg("traceFailDeep", 35), ClientState.cfg("traceStale", 40));
    }

    private static String mul(int hundredths) {
        int v = Math.max(0, hundredths);
        int whole = v / 100;
        int frac = v % 100;
        if (frac == 0) return Integer.toString(whole);
        if (frac % 10 == 0) return whole + "." + (frac / 10);
        return whole + "." + (frac < 10 ? "0" : "") + frac;
    }

    private String tipBomb() {
        return ClientState.tip("screen.blackchannel.tip.bomb", ClientState.cfg("bombCost", 3));
    }

    private String tipUav() {
        return ClientState.tip("screen.blackchannel.tip.uav", ClientState.cfg("uavCost", 3),
                ClientState.cfg("uavRange", 96), ClientState.cfg("uavError", 30));
    }

    private String tipPeek() {
        return ClientState.tip("screen.blackchannel.tip.peek", ClientState.cfg("peekCost", 8));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        navigation.clear();
        if (button != 0) return super.mouseClicked(mx, my, button);
        Sfx.play("ui.click");
        if (page == 2 && mx >= this.leftPos + SLIDER_X && mx <= this.leftPos + SLIDER_X + SLIDER_W
                && my >= this.topPos + SLIDER_Y - 4 && my <= this.topPos + SLIDER_Y + 10) {
            dragPrice = true;
            setPriceFromMouse(mx);
            return true;
        }
        for (Ui.Hit hit : hits) {
            if (!Ui.inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if ("noop".equals(hit.action())) return true;
            if ("target".equals(hit.action())) {
                selected = -1;
                input.setValue(hit.arg());
                return true;
            }
            if ("field".equals(hit.action())) {
                var field = hit.arg().equals("priceBox") ? priceBox : input;
                setFocused(field);
                field.mouseClicked(mx, my, button);
                return true;
            }
            if ("page".equals(hit.action())) {
                wipeArmed = false;
                historyScroll = 0;
                page = Integer.parseInt(hit.arg());
                layoutSlots();
                syncWidgets();
                return true;
            }
            if ("pick".equals(hit.action())) {
                selected = Integer.parseInt(hit.arg());
                for (ClientState.IntelRow row : ClientState.intel) {
                    if (row.id == selected && input != null) input.setValue(row.handle);
                }
                return true;
            }
            String arg = input == null ? "" : input.getValue().trim();
            if (Actions.PEEK.equals(hit.action())) arg = String.valueOf(selected);
            if ("sell-item".equals(hit.action())) {
                send(Actions.SELL, "item " + readPrice());
                return true;
            }
            if (Actions.SELL.equals(hit.action())) arg = "intel " + selected + " " + readPrice();
            if (Actions.WIPE.equals(hit.action())) {
                if (!wipeArmed) {
                    wipeArmed = true;
                    return true;
                }
                wipeArmed = false;
                arg = "confirm";
            }
            send(hit.action(), arg);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (page == 0 || page == 1) {
            historyScroll = Math.max(0, historyScroll - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragPrice) {
            setPriceFromMouse(mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragPrice = false;
        return super.mouseReleased(mx, my, button);
    }

    private void setPriceFromMouse(double mx) {
        float t = (float) ((mx - (this.leftPos + SLIDER_X)) / SLIDER_W);
        if (t < 0) t = 0;
        if (t > 1) t = 1;
        price = 1 + Math.round(t * 4999);
        if (priceBox != null) priceBox.setValue(String.valueOf(price));
    }

    private void syncPriceFromBox() {
        if (priceBox == null || priceBox.getValue().isEmpty()) return;
        try {
            price = Math.max(1, Math.min(5000, Integer.parseInt(priceBox.getValue())));
        } catch (NumberFormatException ignored) {
        }
    }

    private int readPrice() {
        syncPriceFromBox();
        if (priceBox != null) priceBox.setValue(String.valueOf(price));
        return price;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 258) {
            if (getFocused() != null) setFocused(null);
        }
        if (!((input != null && input.isFocused()) || (priceBox != null && priceBox.isFocused()))) {
            if (navigation.key(hits, key, mods, hit -> mouseClicked(hit.x() + 1, hit.y() + 1, 0))) return true;
        }
        if (page == 0 && (key == 257 || key == 335) && input != null && input.isFocused()
                && traceBlock().isEmpty()) {
            send(Actions.TRACE, input.getValue().trim());
            return true;
        }
        boolean typing = (input != null && input.isFocused()) || (priceBox != null && priceBox.isFocused());
        if (typing && this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scan)) return true;
        return super.keyPressed(key, scan, mods);
    }

    private void send(String action, String arg) {
        if (ModNetwork.CHANNEL != null) ModNetwork.CHANNEL.sendToServer(new ModNetwork.ActionPkt(action, arg == null ? "" : arg));
    }
}
