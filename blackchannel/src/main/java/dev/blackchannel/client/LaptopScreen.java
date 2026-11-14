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
    private static final int WIDTH = 340;
    private static final int HEIGHT = 230;
    private static final int PRICE_X = 32;
    private static final int PRICE_Y = 86;
    private static final int SLIDER_X = 100;
    private static final int SLIDER_Y = 88;
    private static final int SLIDER_W = 148;

    private final List<Ui.Hit> hits = new ArrayList<>();
    private EditBox input;
    private EditBox priceBox;
    private int selected = -1;
    private int page;
    private int price = 24;
    private boolean wipeArmed;
    private boolean dragPrice;
    private ItemStack hoverStack = ItemStack.EMPTY;
    private boolean hoverHidden;

    public LaptopScreen(Menus.LaptopMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = 10000;
        this.titleLabelY = 10000;
    }

    @Override
    protected void init() {
        super.init();
        if (this.leftPos < 2) this.leftPos = 2;
        if (this.topPos < 2) this.topPos = 2;
        input = new EditBox(this.font, this.leftPos + 10, this.topPos + 108, WIDTH - 20, 10, Component.empty());
        input.setMaxLength(64);
        input.setBordered(false);
        input.setTextColor(Ui.TEXT);
        input.setHint(Component.translatable("screen.blackchannel.hint.handle"));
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
        Ui.panel(g, x, y, WIDTH, HEIGHT);
        Ui.divider(g, x + 6, y + 26, WIDTH - 12);
        Ui.well(g, x + 6, y + 46, WIDTH - 12, HEIGHT - 52);
        if (page == 0) g.fill(x + 8, y + 105, x + WIDTH - 8, y + 119, 0xFF0B0F12);
        if (page == 2) {
            g.fill(x + PRICE_X, y + PRICE_Y, x + PRICE_X + 56, y + PRICE_Y + 12, 0xFF0B0F12);
            for (Slot slot : this.menu.slots) {
                if (!slot.isActive()) continue;
                g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF0B0F12);
                g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y, Ui.EDGE_DIM);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hoverStack = ItemStack.EMPTY;
        hoverHidden = false;
        hits.clear();
        layoutSlots();
        syncWidgets();
        renderBackground(g);
        g.fill(0, 0, this.width, this.height, 0xC0101010);
        super.render(g, mx, my, pt);
        int x1 = Math.max(0, this.leftPos + 1);
        int y1 = Math.max(0, this.topPos + 1);
        int x2 = Math.min(this.width, this.leftPos + WIDTH - 1);
        int y2 = Math.min(this.height, this.topPos + HEIGHT - 1);
        boolean clip = x2 > x1 && y2 > y1;
        if (clip) g.enableScissor(x1, y1, x2, y2);
        drawChrome(g, mx, my);
        if (clip) g.disableScissor();
        if (!hoverStack.isEmpty()) g.renderTooltip(this.font, hoverStack, mx, my);
        else if (hoverHidden) noteTip(g, Ui.t("screen.blackchannel.peek_hidden"), mx, my);
        else Ui.tips(g, this.font, hits, mx, my);
    }

    private void drawChrome(GuiGraphics g, int mx, int my) {
        int x = this.leftPos;
        int y = this.topPos;
        // Верхняя стойка: энергия/заряд/шум
        String top = "PWR " + ClientState.battery + "%  CHRG " + ClientState.rackCharge + "  NOISE " + ClientState.noise + "  #" + ClientState.crypto;
        g.drawString(this.font, Ui.trim(this.font, top, WIDTH-16), x+8, y+6, Ui.MUTED, false);
        String handle = Ui.trim(this.font, ClientState.handle, 150);
        String uplink = ClientState.uplink ? (ClientState.dish ? "DISH" : "RACK") : "NO UPLINK";
        g.drawString(this.font, (handle.isEmpty() ? "--" : handle) + "  " + uplink, x+8, y+16, Ui.TEXT, false);
        tab(g, x + 8, y + 30, 80, Ui.t("screen.blackchannel.tab.ops"), null, 0);
        tab(g, x + 90, y + 30, 80, Ui.t("screen.blackchannel.tab.bag"), Ui.t("screen.blackchannel.bag_note"), 1);
        tab(g, x + 172, y + 30, 80, Ui.t("screen.blackchannel.tab.sell"), Ui.t("screen.blackchannel.tip.sell_item"), 2);
        if (page == 0) drawOps(g, x, y);
        else if (page == 1) drawBag(g, x, y, mx, my);
        else drawSell(g, x, y);
    }

    private void tab(GuiGraphics g, int x, int y, int w, String label, String tip, int index) {
        Ui.tab(g, this.font, hits, x, y, w, 14, label, page == index, "page", String.valueOf(index));
        if (tip != null && page == index) hits.set(hits.size() - 1, new Ui.Hit(x, y, w, 14, "page", String.valueOf(index), tip));
    }

    private void drawOps(GuiGraphics g, int x, int y) {
        // НИЗ — команды с ценами (без DEANON/SWAT по keep_noise)
        int tracePrice = calcTracePrice();
        Ui.button(g, this.font, hits, x + 8, y + 190, 60, 12, "TRACE " + tracePrice, tipTrace(), false, Actions.TRACE, "");
        Ui.button(g, this.font, hits, x + 72, y + 190, 60, 12, "UAV 3", tipUav(), false, Actions.UAV, "");
        Ui.button(g, this.font, hits, x + 136, y + 190, 60, 12, "BOMB 3", tipBomb(), false, Actions.BOMB, "");
        Ui.button(g, this.font, hits, x + 200, y + 190, 60, 12, "PEEK 8", tipPeek(), false, Actions.PEEK, "");
        Ui.button(g, this.font, hits, x + 264, y + 190, 60, 12, "WIPE 20", Ui.t("screen.blackchannel.tip.wipe"), wipeArmed, Actions.WIPE, "");

        // СЛЕВА — таблица сигналов: позывной, направление, ширина и источник.
        g.drawString(this.font, Ui.t("screen.blackchannel.signals"), x + 8, y + 48, Ui.MUTED, false);
        Ui.divider(g, x+8, y+58, 158);
        int ly = y + 62;
        int shown = 0;
        for (ClientState.BeamRow beam : ClientState.beams) {
            if (ly > y + 150 || shown >= 8) break;
            String source = beamSource(beam);
            int sourceW = this.font.width(source);
            String line = beam.handle + " " + Math.round(beam.angle) + "° ±" + Math.round(beam.alpha) + "°";
            g.drawString(this.font, Ui.trim(this.font, line, 152 - sourceW), x + 8, ly, Ui.TEXT, false);
            g.drawString(this.font, source, x + 166 - sourceW, ly, beamColor(beam), false);
            ly += 10; shown++;
        }
        if (shown == 0) g.drawString(this.font, Ui.t("screen.blackchannel.beams.none"), x + 8, ly, 0xFF3E4A46, false);

        // СПРАВА — схема с лучами + очередь
        g.drawString(this.font, Ui.t("screen.blackchannel.beams"), x + 176, y + 48, Ui.MUTED, false);
        Ui.divider(g, x+176, y+58, WIDTH-184);
        int sx = x + 176;
        int sy = y + 62;
        int sw = WIDTH - 184;
        int sh = 46;
        drawBeamDiagram(g, sx, sy, sw, sh);
        // очередь интеля
        int qy = sy + sh + 6;
        g.drawString(this.font, Ui.t("screen.blackchannel.intel_queue"), sx, qy, Ui.MUTED, false);
        qy += 10;
        int qshown=0;
        for (ClientState.IntelRow row : ClientState.intel) {
            if (qy > y + 150 || qshown>=4) break;
            String label = "#" + row.id + " " + row.handle + " ±" + row.err;
            Ui.row(g, this.font, sx, qy, sw, 10, label, row.stale ? "?" : null, row.id == selected, row.stale ? Ui.MUTED : Ui.GREEN);
            hits.add(new Ui.Hit(sx, qy, sw, 10, "pick", String.valueOf(row.id), row.handle + " " + row.x + " " + row.z));
            qy += 11; qshown++;
        }

        // поле ввода + результат
        paragraph(g, ClientState.resultFor("ops"), x + 8, y + 158, WIDTH - 16, Ui.AMBER, 1);
        g.drawString(this.font, Ui.t("screen.blackchannel.hint.handle"), x + 8, y + 170, 0xFF3E4A46, false);
    }

    private void drawBeamDiagram(GuiGraphics g, int x, int y, int w, int h) {
        Ui.well(g, x, y, w, h);
        for (int i = 1; i < 4; i++) g.fill(x + w * i / 4, y, x + w * i / 4 + 1, y + h, 0xFF222222);
        g.fill(x, y + h / 2, x + w, y + h / 2 + 1, 0xFF222222);
        List<ClientState.BeamRow> diagram = diagramBeams();

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (ClientState.BeamRow beam : diagram) {
            minX = Math.min(minX, beam.ox);
            maxX = Math.max(maxX, beam.ox);
            minZ = Math.min(minZ, beam.oz);
            maxZ = Math.max(maxZ, beam.oz);
        }
        if (minX != Integer.MAX_VALUE) {
            double centerX = (minX + (double) maxX) / 2.0;
            double centerZ = (minZ + (double) maxZ) / 2.0;
            double scale = Math.min((w - 20.0) / Math.max(1, maxX - minX),
                    (h - 16.0) / Math.max(1, maxZ - minZ));
            for (ClientState.BeamRow beam : diagram) {
                int ox = x + w / 2 + (int) Math.round((beam.ox - centerX) * scale);
                int oz = y + h / 2 + (int) Math.round((beam.oz - centerZ) * scale);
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
        if (reference == null) {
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
        // локальная эмуляция тарифа: первые 5 раз 2,3,4,5,6
        return ClientState.cfg("traceCost", 2);
    }

    private ClientState.IntelRow picked() {
        for (ClientState.IntelRow row : ClientState.intel) if (row.id == selected) return row;
        return ClientState.intel.isEmpty() ? null : ClientState.intel.get(0);
    }

    private void drawBag(GuiGraphics g, int x, int y, int mx, int my) {
        g.drawString(this.font, Ui.t("screen.blackchannel.bag_title"), x + 8, y + 50, Ui.TEXT, false);
        String selInfo = selected >= 0 ? ClientState.tip("screen.blackchannel.bag.sel", String.valueOf(selected)) : Ui.t("screen.blackchannel.bag.no_sel");
        g.drawString(this.font, Ui.trim(this.font, selInfo, 160), x + 8, y + 62, selected >= 0 ? Ui.GREEN : Ui.MUTED, false);
        boolean canSnap = selected >= 0 && !ClientState.intel.isEmpty();
        Ui.button(g, this.font, hits, x + 172, y + 50, 80, 13, Ui.t("screen.blackchannel.btn.snap"), tipPeek(), canSnap, Actions.PEEK, "");
        int iy = y + 72;
        g.drawString(this.font, Ui.t("screen.blackchannel.bag.pick"), x + 8, iy, Ui.MUTED, false);
        iy += 10;
        int shown = 0;
        for (ClientState.IntelRow row : ClientState.intel) {
            if (iy > y + 102 || shown >= 3) break;
            String label = "#" + row.id + " " + row.handle + " \u00B1" + row.err;
            Ui.row(g, this.font, x + 8, iy, WIDTH - 16, 10, label, null, row.id == selected, row.stale ? Ui.MUTED : Ui.GREEN);
            hits.add(new Ui.Hit(x + 8, iy, WIDTH - 16, 10, "pick", String.valueOf(row.id), row.handle + " " + row.x + " " + row.z));
            iy += 11;
            shown++;
        }
        if (shown == 0) g.drawString(this.font, Ui.t("screen.blackchannel.bag.empty"), x + 8, iy, 0xFF3E4A46, false);
        for (int i = 0; i < 36; i++) {
            int col = i % 9;
            int row = i / 9;
            drawPeek(g, x + 8 + col * 18, y + 108 + row * 18, findPeek(i), mx, my);
        }
        for (int i = 0; i < 9; i++) {
            drawPeek(g, x + 8 + i * 18, y + 180, findPeek(36 + i), mx, my);
        }
        String res = ClientState.resultFor("bag");
        if (res.isEmpty() && selected < 0) res = Ui.t("screen.blackchannel.bag.hint_empty");
        paragraph(g, res, x + 8, y + 200, WIDTH - 16, Ui.AMBER, 2);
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
        paragraph(g, Ui.t("screen.blackchannel.sell_note"), x + 8, y + 50, WIDTH - 16, Ui.MUTED, 2);
        g.drawString(this.font, Ui.t("screen.blackchannel.slot_label"), x + 8, y + 72, Ui.MUTED, false);
        g.drawString(this.font, Ui.t("screen.blackchannel.price_label"), x + PRICE_X, y + 72, Ui.MUTED, false);
        syncPriceFromBox();
        g.fill(x + SLIDER_X, y + SLIDER_Y, x + SLIDER_X + SLIDER_W, y + SLIDER_Y + 4, 0xFF0B0F12);
        int knob = (int) ((price - 1) / 4999f * (SLIDER_W - 4));
        g.fill(x + SLIDER_X + knob, y + SLIDER_Y - 2, x + SLIDER_X + knob + 4, y + SLIDER_Y + 6, Ui.EDGE);
        Ui.button(g, this.font, hits, x + 8, y + 104, 118, 13, Ui.t("screen.blackchannel.btn.sell_item"), Ui.t("screen.blackchannel.tip.sell_item"), false, "sell-item", "");
        Ui.button(g, this.font, hits, x + 132, y + 104, 118, 13, Ui.t("screen.blackchannel.btn.sell_intel"), Ui.t("screen.blackchannel.tip.sell_intel"), false, Actions.SELL, "");
        g.drawString(this.font, Ui.t("screen.blackchannel.inv_label"), x + 8, y + 118, Ui.MUTED, false);
        g.drawString(this.font, Ui.trim(this.font, ClientState.resultFor("sell"), WIDTH - 16), x + 8, y + 208, Ui.AMBER, false);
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
        Sfx.play("ui.click");
        if (page == 2 && mx >= this.leftPos + SLIDER_X && mx <= this.leftPos + SLIDER_X + SLIDER_W
                && my >= this.topPos + SLIDER_Y - 4 && my <= this.topPos + SLIDER_Y + 10) {
            dragPrice = true;
            setPriceFromMouse(mx);
            return true;
        }
        for (Ui.Hit hit : hits) {
            if (!Ui.inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            if ("page".equals(hit.action())) {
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
                arg = "confirm";
            }
            send(hit.action(), arg);
            return true;
        }
        return super.mouseClicked(mx, my, button);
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
        if (page == 0 && (key == 257 || key == 335) && input != null && input.isFocused()
                && !input.getValue().trim().isEmpty()) {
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
