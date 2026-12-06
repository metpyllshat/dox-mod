package dev.blackchannel.client;

import com.mojang.realmsclient.RealmsMainScreen;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.gui.ModListScreen;

public final class MainMenuScreen extends Screen {
    private static final ResourceLocation STATION = new ResourceLocation("blackchannel", "textures/gui/menu_station.png");
    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    private static final Music THEME = new Music(Holder.direct(SoundEvent.createVariableRangeEvent(
            new ResourceLocation("blackchannel", "music.night_shift"))), 25, 65, true);
    private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);
    private final LogoRenderer logo = new LogoRenderer(false);
    private final long opened = Util.getMillis();
    private int firstRow;
    private float panX, panY;
    private long previousFrame;
    public MainMenuScreen() { super(Component.translatable("screen.blackchannel.menu.title")); }

    @Override protected void init() {
        int w = Math.min(width - 36, Math.max(164, Math.min(width * 46 / 100, height * 9 / 10)));
        int h = Math.max(16, Math.min(30, height / 13));
        int gap = Math.max(3, h / 5);
        int x = (width - w) / 2;
        firstRow = Math.min(height / 2, height - 4 * (h + gap) - 25);
        int y = firstRow;
        key(x, y, w, h, "menu.singleplayer", () -> minecraft.setScreen(new SelectWorldScreen(this)));
        y += h + gap;
        key(x, y, w, h, "menu.multiplayer", () -> minecraft.setScreen(new JoinMultiplayerScreen(this))).active = minecraft.allowsMultiplayer();
        y += h + gap;
        key(x, y, w, h, "menu.online", () -> minecraft.setScreen(new RealmsMainScreen(this))).active = minecraft.allowsRealms();
        y += h + 2 * gap;
        int half = (w - gap) / 2;
        key(x, y, half, h, "menu.options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
        key(x + half + gap, y, w - half - gap, h, "menu.quit", minecraft::stop);
        key(x - h - gap, y, h, h, "options.language", () -> minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));
        key(x + w + gap, y, h, h, "options.accessibility.title", () -> minecraft.setScreen(new AccessibilityOptionsScreen(this, minecraft.options)));
        key(width - 57, height - 17, 52, 14, "fml.menu.mods", () -> minecraft.setScreen(new ModListScreen(this)));
    }

    private StationKey key(int x, int y, int w, int h, String label, Runnable action) {
        return addRenderableWidget(new StationKey(x, y, w, h, label, action));
    }

    @Override public Music getBackgroundMusic() { return THEME; }
    @Override public void removed() { minecraft.getMusicManager().stopPlaying(THEME); }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = Util.getMillis();
        double speed = minecraft.options.panoramaSpeed().get();
        double t = (now - opened) * .001 * speed;
        double dt = Math.min(.1, Math.max(0, now - previousFrame) / 1000.);
        previousFrame = now;
        float blend = (float)(1 - Math.exp(-dt * 5));
        panX += ((float)(Math.max(-1, Math.min(1, 2.0 * mx / width - 1)) * speed) - panX) * blend;
        panY += ((float)(Math.max(-1, Math.min(1, 2.0 * my / height - 1)) * speed) - panY) * blend;
        float s = Math.max(width / 1440f, height / 810f) * 1.025f;
        g.pose().pushPose();
        g.pose().translate((width - 1440*s)/2 + (panX * 4 + Math.sin(t*.2)*2)*s,
                (height - 810*s)/2 + panY * 4*s, 0);
        g.pose().scale(s,s,1);
        g.blit(STATION, 0, 0, 0, 0, 1440, 810, 1440, 810);
        // Phosphor trace on the left CRT and the aircraft warning light on the mast.
        for (int i = 1; i <= 32; i++) {
            int x = 131 + (int)(i * 1.92 * Math.cos(t * 1.1));
            int y = 359 + (int)(i * 1.70 * Math.sin(t * 1.1) - (x-131)*.025);
            g.fill(x, y, x+2, y+2, 0xA099F68B);
        }
        int glow = (int)(30 + 160 * Math.pow(.5 + .5 * Math.cos(t*2.8), 6));
        g.fill(1258, 195, 1269, 204, (glow / 4 << 24) | 0xB6FF82);
        g.fill(1261, 198, 1266, 202, (glow << 24) | 0xDEFFA8);
        g.pose().popPose();

        float scale = Math.min(width*.59f/256f, firstRow*.83f/73f);
        g.pose().pushPose();
        g.pose().translate(width/2f, Math.max(3,(firstRow-73*scale)*.46f),0);
        g.pose().scale(scale,scale,1);
        logo.renderLogo(g, 0, 1, 0);
        Component title = getTitle().copy().withStyle(net.minecraft.ChatFormatting.BOLD);
        g.pose().translate(0, 54, 0);
        float titleScale = Math.min(2.45f, 210f / Math.max(1, font.width(title)));
        g.pose().scale(titleScale,titleScale,1);
        int left = -font.width(title)/2;
        g.drawString(font, title, left+1, 2, 0xff122919, false);
        g.drawString(font, title, left, 0, 0xffa1ff76, true);
        boolean glitch = speed > 0 && minecraft.options.screenEffectScale().get() > 0 && t % 8.7 < .11;
        if (glitch) {
            g.enableScissor(left-3, 3, -left+4, 5);
            g.drawString(font,title,left+2,0,0xffd7ffc4,false);
            g.disableScissor();
        }
        g.pose().popPose();
        g.drawString(font,"Minecraft " + SharedConstants.getCurrentVersion().getName() + "  /  Forge",5,height-12,0xffb5c5af,true);
        super.render(g,mx,my,partial);
    }

    private final class StationKey extends Button {
        final String label;
        StationKey(int x, int y, int w, int h, String label, Runnable action) {
            super(x,y,w,h,Component.translatable(label),button -> action.run(),DEFAULT_NARRATION);
            this.label = label;
            if (w == h) setTooltip(Tooltip.create(getMessage()));
        }
        @Override public void playDownSound(SoundManager manager) { Sfx.play("ui.click"); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean lit = active && isHoveredOrFocused();
            g.fill(x-1,y-1,x+w+1,y+h+2,0xc4070d09);
            g.fillGradient(x,y,x+w,y+h,lit ? 0xfa344632 : 0xf1242c24,lit ? 0xfa202f24 : 0xf1121915);
            g.renderOutline(x,y,w,h,lit ? 0xffb5ff91 : active ? 0xff6a9d58 : 0xff505a4b);
            g.fill(x+2,y+2,x+Math.max(5,w/8),y+3,lit ? 0xffd6ffc1 : 0xff8bb877);
            if (lit) g.fill(x+2,y+3,x+4,y+h-3,0xffabf881);
            if (w==h) {
                int xx=x+(w-16)/2, yy=y+(h-16)/2;
                if (label.equals("options.language")) g.blit(WIDGETS,xx,yy,2,108,16,16,256,256);
                else g.blit(ACCESSIBILITY,xx,yy,2,2,16,16,32,64);
            } else {
                int tw=font.width(getMessage());
                float size=Math.min(Math.min(1.4f,(h-5)/12f),(w-8f)/Math.max(tw,1));
                g.pose().pushPose();
                g.pose().translate(x+w/2f,y+h/2f,0);g.pose().scale(size,size,1);
                g.drawCenteredString(font,getMessage(),0,-4,active ? 0xfff1f7ea : 0xff929b8d);
                g.pose().popPose();
                if ("menu.online".equals(label) && w > tw*size + 44) g.renderItem(EMERALD,x+w-20,y+(h-16)/2);
            }
        }
    }
    private static final ResourceLocation ACCESSIBILITY = new ResourceLocation("textures/gui/accessibility.png");
}
