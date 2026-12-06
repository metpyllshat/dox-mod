package dev.blackchannel.client;

import dev.blackchannel.net.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class BeaconScreen extends Screen {
    private int x, y, w;
    private Button upgrade, repair;

    public BeaconScreen() { super(Component.translatable("bc.base.title")); }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        w = Math.min(296, width - 12);
        x = (width - w) / 2;
        y = (height - 182) / 2;
        upgrade = action("upgrade", x + 8);
        repair = action("repair", x + w / 2 + 2);
    }

    private Button action(String id, int left) {
        return addRenderableWidget(Button.builder(Component.translatable("bc.base." + id), button ->
                ModNetwork.CHANNEL.sendToServer(new ModNetwork.ActionPkt("base.service", id)))
                .bounds(left, y + 152, w / 2 - 10, 20).build());
    }

    @Override public void tick() {
        if (!ClientState.matchActive || !ClientState.baseDetails.getBoolean("nearBase")) onClose();
    }

    private String costs(String key) {
        var rows = ClientState.baseDetails.getList(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
        var text = new java.util.StringJoiner(", ");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            text.add(Ui.t(row.getString("item")) + " " + row.getInt("have") + "/" + row.getInt("need"));
        }
        return text.toString();
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Ui.panel(g, x, y, w, 182);
        var data = ClientState.baseDetails;
        upgrade.active = data.getBoolean("canUpgrade");
        repair.active = data.getBoolean("canRepair");
        g.drawString(font, title, x + 10, y + 10, Ui.AMBER, false);
        g.drawString(font, ClientState.tip("screen.blackchannel.beacon.status", ClientState.beaconTier,
                ClientState.beaconIntegrity, ClientState.beaconMaxIntegrity), x + 10, y + 28, Ui.TEXT, false);
        int segments = Math.max(1, ClientState.beaconMaxIntegrity);
        int step = (w - 20) / segments;
        for (int i = 0; i < segments; i++) g.fill(x + 10 + i * step, y + 42, x + 8 + (i + 1) * step, y + 49,
                i < ClientState.beaconIntegrity ? Ui.GREEN : Ui.EDGE_DIM);
        g.drawString(font, Ui.t(ClientState.matchFinalActive ? "bc.base.no_spawn" : "bc.base.spawn"), x + 10, y + 54, Ui.TEXT, false);
        int line = y + 70;
        for (String part : Ui.wrap(font, Ui.t(data.getBoolean("supply") ? "bc.base.bound" : "bc.base.bind_hint"), w - 20)) {
            if (line > y + 83) break;
            g.drawString(font, part, x + 10, line, Ui.MUTED, false);
            line += 10;
        }
        costCard(g, x + 8, "upgradeCost", ClientState.beaconTier >= 3, mx, my);
        costCard(g, x + w / 2 + 2, "repairCost", false, mx, my);
        super.render(g, mx, my, pt);
    }
    private void costCard(GuiGraphics g, int left, String key, boolean max, int mx, int my) {
        int width = w / 2 - 10;
        Ui.well(g, left, y + 95, width, 54);
        var rows = ClientState.baseDetails.getList(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (max) { g.drawString(font, "MAX", left + 5, y + 102, Ui.EDGE, false); return; }
        for (int i = 0; i < Math.min(4, rows.size()); i++) {
            var row = rows.getCompound(i);
            int have = row.getInt("have"), need = row.getInt("need");
            String count = have + "/" + need;
            int cy = y + 100 + i * 11;
            g.drawString(font, Ui.trim(font, Ui.t(row.getString("item")), width - font.width(count) - 15), left + 5, cy, Ui.TEXT, false);
            g.drawString(font, count, left + width - font.width(count) - 5, cy, have >= need ? Ui.GREEN : Ui.RED, false);
        }
        if (Ui.inside(mx, my, left, y + 95, width, 54))
            g.renderTooltip(font, font.split(Component.literal(costs(key)), Math.min(190, this.width - 18)), mx, my);
    }

}
