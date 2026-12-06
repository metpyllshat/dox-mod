package dev.blackchannel.client;

import dev.blackchannel.BlackChannelMod;
import dev.blackchannel.menu.Menus;
import dev.blackchannel.registry.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;

@Mod.EventBusSubscriber(modid = BlackChannelMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientHooks {
    private static final Set<UUID> wounded = new HashSet<>();
    private static int glitch;

    public static void wound(UUID id, boolean down) {
        var world = Minecraft.getInstance().level;
        Player player = world == null ? null : world.getPlayerByUUID(id);
        if (down) {
            wounded.add(id);
            if (player != null) applyWoundPose(player);
        } else if (wounded.remove(id) && player != null && player.getForcedPose() == Pose.SWIMMING) {
            player.setForcedPose(null);
            player.setSwimming(false);
            player.setPose(Pose.STANDING);
        }
    }

    private static void applyWoundPose(Player player) {
        player.setForcedPose(Pose.SWIMMING);
        player.setPose(Pose.SWIMMING);
        player.setSwimming(true);
    }

    private static void woundTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (player.level().isClientSide && wounded.contains(player.getUUID())) applyWoundPose(player);
    }

    private ClientHooks() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register((MenuType<Menus.PhoneMenu>) (Object) ModContent.PHONE_MENU.get(), PhoneScreen::new);
            MenuScreens.register((MenuType<Menus.LaptopMenu>) (Object) ModContent.LAPTOP_MENU.get(), LaptopScreen::new);
            MenuScreens.register((MenuType<Menus.RackMenu>) (Object) ModContent.RACK_MENU.get(), RackScreen::new);
        });
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::woundTick);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::scoreboard);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::hud);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::screen);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::menu);
        MinecraftForge.EVENT_BUS.addListener(ClientHooks::logout);
        MinecraftForge.EVENT_BUS.addListener(TowerCam::tick);
        MinecraftForge.EVENT_BUS.addListener(TowerCam::input);
        MinecraftForge.EVENT_BUS.addListener(TowerCam::screen);
        MinecraftForge.EVENT_BUS.addListener(TowerCam::logout);
    }

    /** Ванильный титульный экран подменяем своим: это отдельная игра, а не список кнопок. */
    public static void menu(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof TitleScreen)) return;
        event.setNewScreen(new MainMenuScreen());
    }

    public static void screen(ScreenEvent.Render.Post event) {
        FloodHud.draw(event.getGuiGraphics());
    }

    public static void open(String id) {
        if ("beacon".equals(id)) Minecraft.getInstance().setScreen(new BeaconScreen());
        if ("manual".equals(id)) Minecraft.getInstance().setScreen(new ManualScreen());
        if ("team".equals(id)) Minecraft.getInstance().setScreen(new TeamScreen());
        if ("admin".equals(id)) Minecraft.getInstance().setScreen(new AdminScreen());
    }

    public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiGraphics g = event.getGuiGraphics();
        if (mc.options.hideGui || mc.screen != null) return;
        if (TowerCam.viewing()) {
            TowerCam.hud(g);
            return;
        }
        FloodHud.draw(g);
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        glitch++;
        if (ClientState.strikeT > 0) {
            String text = Component.translatable("blackchannel.hud.strike", ClientState.strikeT / 20).getString();
            int tw = mc.font.width(text);
            g.fill(w / 2 - tw / 2 - 6, 4, w / 2 + tw / 2 + 6, 16, 0xC0401018);
            g.drawString(mc.font, text, w / 2 - tw / 2, 6, Ui.RED, false);
        }
        if (System.currentTimeMillis() < ClientState.toastUntil && ClientState.toastLine != null && !ClientState.toastLine.isEmpty()) {
            g.drawString(mc.font, Ui.trim(mc.font, ClientState.toastLine, w - 20), 8, 20, Ui.AMBER, false);
        }
        if (ClientState.emp > 0) {
            for (int i = 0; i < 8; i++) {
                int y = (glitch * 17 + i * 23) % Math.max(1, h);
                g.fill(0, y, w, y + 1, 0x663DFF9A);
            }
            String dead = Component.translatable("blackchannel.hud.emp").getString();
            g.drawString(mc.font, dead, w / 2 - mc.font.width(dead) / 2, 28, Ui.EDGE, false);
        }
        if (ClientState.radarHud && mc.screen == null && ClientState.emp <= 0) {
            int cx = w - 42;
            int cy = 42;
            g.fill(cx - 28, cy - 28, cx + 28, cy + 28, 0xA0101418);
            g.fill(cx, cy - 28, cx + 1, cy + 28, 0xFF2A2416);
            g.fill(cx - 28, cy, cx + 28, cy + 1, 0xFF2A2416);
            for (ClientState.Blip blip : ClientState.blips) {
                Ui.blip(g, cx, cy, 26, ClientState.radarR, blip.dx(), blip.dz(), Ui.blipColor(blip.kind()));
            }
            if (mc.player != null) Ui.selfArrow(g, cx, cy, mc.player.getYRot());
        }
    }

    private static void scoreboard(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (!event.getOverlay().id().equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.SCOREBOARD.id())
                || !ClientState.matchActive || !ClientState.baseDetails.getBoolean("fieldRules") || mc.level == null) return;
        var board = mc.level.getScoreboard();
        var objective = board.getDisplayObjective(1);
        if (objective == null || !objective.getName().equals("bc_match")) return;
        event.setCanceled(true);
        if (mc.options.hideGui || mc.screen != null || mc.player == null || TowerCam.viewing()) return;
        var g = event.getGuiGraphics();
        var data = ClientState.baseDetails;
        int w = Math.min(160, mc.getWindow().getGuiScaledWidth() * 2 / 5);
        int x = mc.getWindow().getGuiScaledWidth() - w - 3;
        var rows = new java.util.ArrayList<>(ClientState.teamScores.values());
        rows.sort(java.util.Comparator.comparingInt((ClientState.TeamScore r) -> r.alive).reversed()
                .thenComparing(r -> r.label));
        boolean down = "downed".equals(ClientState.selfStatus);
        int shown = Math.min(rows.size(), 4);
        var ownRow = ClientState.teamScores.get(data.getString("ownCrew"));
        if (ownRow != null && rows.indexOf(ownRow) >= shown) {
            rows.remove(ownRow);
            rows.add(0, ownRow);
        }
        int timers = (data.getInt("pvpIn") > 0 ? 1 : 0) + (data.getInt("shieldIn") > 0 ? 1 : 0);
        int ht = 65 + 10 * (shown + timers + (rows.size() > shown ? 1 : 0) + (down ? 1 : 0)
                + (data.getInt("contractIn") > 0 && !ClientState.matchFinalActive ? 1 : 0));
        int y = ClientState.radarHud && ClientState.emp <= 0 ? 74 : 8;
        Ui.panel(g, x, y, w, ht);
        String phase = ClientState.matchFinalActive ? "final" : switch (ClientState.matchPhase) {
            case 1 -> "mid"; case 2 -> "late"; default -> "early";
        };
        String time = clock(ClientState.matchTimeLeftSeconds);
        g.drawString(mc.font, time, x + w - 5 - mc.font.width(time), y + 5, Ui.TEXT, false);
        g.drawString(mc.font, Ui.trim(mc.font, Ui.t("blackchannel.minigame.phase_" + phase), w - mc.font.width(time) - 13),
                x + 5, y + 5, Ui.EDGE, false);
        String base = data.getBoolean("founded") ? ClientState.beaconIntegrity + "/" + ClientState.beaconMaxIntegrity
                : Ui.t(data.getBoolean("baseLost") ? "bc.base.lost" : "bc.base.unset");
        int line = y + 19;
        line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.base", base), Ui.TEXT);
        String respawn = ClientState.matchFinalActive || data.getBoolean("baseLost") ? Ui.t("bc.life.none")
                : data.getBoolean("founded") ? Ui.t("bc.life.base") : data.getInt("landingIn") > 0
                ? ClientState.tip("bc.life.landing", clock(data.getInt("landingIn"))) : Ui.t("bc.life.none");
        line = boardLine(g, mc, x, line, w, respawn, Ui.AMBER);
        if (data.getInt("pvpIn") > 0) line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.pvp", clock(data.getInt("pvpIn"))), Ui.MUTED);
        if (data.getInt("shieldIn") > 0) line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.shield", clock(data.getInt("shieldIn"))), Ui.MUTED);
        line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.alive", ClientState.aliveCount), Ui.MUTED);
        for (int i = 0; i < shown; i++) {
            var row = rows.get(i);
            String alive = ClientState.tip("bc.board.score", row.score) + "  " + row.alive + "/" + row.total;
            g.drawString(mc.font, alive, x + w - 5 - mc.font.width(alive), line, Ui.MUTED, false);
            boardLine(g, mc, x, line, w - mc.font.width(alive) - 5, row.label, row.alive == 0 ? Ui.MUTED : Ui.TEXT);
            line += 10;
        }
        if (rows.size() > shown) line = boardLine(g, mc, x, line, w, "+" + (rows.size() - shown), Ui.MUTED);
        Ui.divider(g, x + 4, line + 1, w - 8);
        line += 5;
        if (ClientState.matchFinalActive) {
            String arrow = dev.blackchannel.item.DetectorItem.direction(ClientState.matchCenterX + .5 - mc.player.getX(),
                    ClientState.matchCenterZ + .5 - mc.player.getZ(), mc.player.getYRot());
            line = boardLine(g, mc, x, line, w, arrow + " " + Ui.t(data.getBoolean("overtime") ? "bc.hud.overtime" : "bc.hud.zone"), Ui.AMBER);
        } else if (data.getInt("airIn") > 0) {
            line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.air", clock(data.getInt("airIn"))), Ui.AMBER);
        }
        if (!ClientState.matchFinalActive && data.getInt("contractIn") > 0)
            line = boardLine(g, mc, x, line, w, ClientState.tip("bc.board.contract", clock(data.getInt("contractIn"))), Ui.MUTED);
        if (down) boardLine(g, mc, x, line, w, ClientState.tip("blackchannel.hud.downed", ClientState.selfDownedSeconds), Ui.RED);
    }

    private static int boardLine(GuiGraphics g, Minecraft mc, int x, int y, int w, String line, int color) {
        g.drawString(mc.font, Ui.trim(mc.font, line, w - 10), x + 5, y, color, false);
        return y + 10;
    }

    private static String clock(int t) { return String.format("%d:%02d", t / 60, t % 60); }

    private static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        wounded.clear();
        ClientState.reset();
    }
}
