package dev.blackchannel.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Shared device surfaces, controls, navigation and radar drawing. */
public final class Ui {
    public static final int BG = 0xFA142334;
    public static final int PANEL = 0xFF21364A;
    public static final int DEEP = 0xFF0E1B28;
    public static final int EDGE = 0xFF70E4CC;
    public static final int EDGE_DIM = 0xFF354E61;
    public static final int TEXT = 0xFFF1F5F8;
    public static final int MUTED = 0xFFA9BCCB;
    public static final int AMBER = 0xFFFFCA70;
    public static final int RED = 0xFFFF8979;
    public static final int BLUE = 0xFF8BC7FF;
    public static final int GREEN = 0xFF88E3A5;
    public static final int ON_FILL = 0xFF23564F;
    public static final int OFF_FILL = 0xFF294053;

    private static int mouseX = -1000;
    private static int mouseY = -1000;

    private Ui() {}

    public record Hit(int x, int y, int w, int h, String action, String arg, String tip) {}

    /** Экран сообщает, где мышь: подсветка кнопок не требует параметров в каждом вызове. */
    public static void mouse(double x, double y) {
        mouseX = (int) x;
        mouseY = (int) y;
    }

    /** Focus follows action IDs across redraws and changing market pages. */
    public static final class Navigation {
        private Hit focused;

        public void field(List<Hit> hits, net.minecraft.client.gui.components.EditBox box, String id) {
            if (box != null && box.visible) hits.add(new Hit(box.getX(), box.getY(), box.getWidth(),
                    box.getHeight(), "field", id, ""));
        }

        public void clear() { focused = null; }

        private int index(List<Hit> hits) {
            if (focused != null) for (int i = 0; i < hits.size(); i++) {
                Hit h = hits.get(i);
                if (h.action().equals(focused.action()) && h.arg().equals(focused.arg())) return i;
            }
            return -1;
        }

        public boolean key(List<Hit> hits, int key, int mods, java.util.function.Consumer<Hit> click) {
            if (hits.isEmpty()) return false;
            int i = index(hits);
            if (key == 258) {
                int step = (mods & 1) == 0 ? 1 : -1;
                if (i < 0 && step < 0) i = 0;
                for (int n = 0; n < hits.size(); n++) {
                    i = Math.floorMod(i + step, hits.size());
                    if (!"noop".equals(hits.get(i).action())) { focused = hits.get(i); break; }
                }
                return true;
            }
            if (i >= 0 && (key == 257 || key == 335 || key == 32)) {
                click.accept(hits.get(i));
                return true;
            }
            return false;
        }

        public void draw(GuiGraphics g, List<Hit> hits) {
            int i = index(hits);
            if (i >= 0) {
                Hit hit = hits.get(i);
                g.renderOutline(hit.x(), hit.y(), hit.w(), hit.h(), AMBER);
            }
        }
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    public static boolean hover(int x, int y, int w, int h) {
        return inside(mouseX, mouseY, x, y, w, h);
    }

    // ---------- панели ----------

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x66060910);
        g.fill(x, y, x + w, y + h, BG);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 24), PANEL, BG);
        g.renderOutline(x, y, w, h, EDGE_DIM);
        g.fill(x, y, x + Math.min(28, w), y + 2, EDGE);
    }

    /** Вложенная панель под содержимое: чуть темнее фона. */
    public static void well(GuiGraphics g, int x, int y, int w, int h) {
        if (w < 2 || h < 2) return;
        g.fill(x, y, x + w, y + h, DEEP);
        g.fill(x, y, x + w, y + 1, EDGE_DIM);
    }

    public static void divider(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, EDGE_DIM);
    }

    /** Сканлайны CRT: тонкие тёмные полосы через каждые три пикселя. */
    public static void scanlines(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int line = y; line < y + h; line += 3) g.fill(x, line, x + w, line + 1, color);
    }

    /** Однопиксельная линия для схем и индикаторов. */
    public static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0);
        int sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            g.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) break;
            int twice = err * 2;
            if (twice >= dy) {
                err += dy;
                x0 += sx;
            }
            if (twice <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    /** Линия со стрелкой, чтобы направление пеленга читалось без подписи. */
    public static void arrow(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        line(g, x0, y0, x1, y1, color);
        double length = Math.hypot(x1 - x0, y1 - y0);
        if (length < 3.0) return;
        double ux = (x1 - x0) / length;
        double uy = (y1 - y0) / length;
        double px = -uy;
        double py = ux;
        int baseX = (int) Math.round(x1 - ux * 4.0);
        int baseY = (int) Math.round(y1 - uy * 4.0);
        int leftX = (int) Math.round(baseX + px * 2.0);
        int leftY = (int) Math.round(baseY + py * 2.0);
        int rightX = (int) Math.round(baseX - px * 2.0);
        int rightY = (int) Math.round(baseY - py * 2.0);
        fillTri(g, x1, y1, leftX, leftY, rightX, rightY, color);
    }

    // ---------- кнопки ----------

    public static void button(GuiGraphics g, Font font, List<Hit> hits, int x, int y, int w, int h,
                              String label, boolean on, String action, String arg) {
        button(g, font, hits, x, y, w, h, label, null, on, action, arg);
    }

    public static void button(GuiGraphics g, Font font, List<Hit> hits, int x, int y, int w, int h,
                              String label, String tip, boolean on, String action, String arg) {
        boolean over = hover(x, y, w, h);
        g.fill(x, y, x + w, y + h, on ? ON_FILL : over ? 0xFF39566B : OFF_FILL);
        g.fill(x, y, x + w, y + 1, on ? EDGE : over ? EDGE : EDGE_DIM);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF000000);
        if (on || over) g.fill(x, y + 1, x + 2, y + h - 1, on ? EDGE : EDGE);
        int color = on ? EDGE : TEXT;
        g.drawString(font, trim(font, label, w - 8), x + 4, y + (h - 8) / 2, color, false);
        hits.add(new Hit(x, y, w, h, action, arg, tip));
    }

    public static void buttonEnabled(GuiGraphics g, Font font, List<Hit> hits, int x, int y, int w, int h,
                                     String label, String tip, boolean enabled, String action, String arg) {
        if (enabled) {
            button(g, font, hits, x, y, w, h, label, tip, false, action, arg);
            return;
        }
        g.fill(x, y, x + w, y + h, 0xFF1A2937);
        g.fill(x, y, x + w, y + 1, 0xFF304254);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF000000);
        g.drawString(font, trim(font, label, w - 8), x + 4, y + (h - 8) / 2, 0xFF8397A6, false);
    }

    /** То же, но текст по центру: для баров вкладок и крупных кнопок. */
    public static void tab(GuiGraphics g, Font font, List<Hit> hits, int x, int y, int w, int h,
                           String label, boolean on, String action, String arg) {
        boolean over = hover(x, y, w, h);
        g.fill(x, y, x + w, y + h, on ? ON_FILL : over ? 0xFF39566B : OFF_FILL);
        g.fill(x, y + h - (on ? 2 : 1), x + w, y + h, on ? EDGE : over ? EDGE : EDGE_DIM);
        String text = trim(font, label, w - 6);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, on ? EDGE : TEXT, false);
        hits.add(new Hit(x, y, w, h, action, arg, null));
    }

    /** Строка списка: подсветка, маркер выбора и обрезка текста. */
    public static void row(GuiGraphics g, Font font, int x, int y, int w, int h, String left, String right,
                           boolean on, int color) {
        boolean over = hover(x, y, w, h);
        if (on || over) g.fill(x, y, x + w, y + h, on ? ON_FILL : PANEL);
        int rightW = right == null || right.isEmpty() ? 0 : font.width(right) + 6;
        if (rightW > 0) g.drawString(font, right, x + w - rightW + 4, y + (h - 8) / 2, on ? AMBER : MUTED, false);
        g.drawString(font, trim(font, left, w - rightW - 6), x + 3, y + (h - 8) / 2, color, false);
        if (on) g.fill(x, y, x + 2, y + h, EDGE);
    }

    public static void tips(GuiGraphics g, Font font, List<Hit> hits, int mx, int my) {
        for (Hit hit : hits) {
            if (hit.tip() == null || hit.tip().isEmpty() || !inside(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) continue;
            List<String> lines = wrap(font, hit.tip(), 190);
            if (lines.isEmpty()) return;
            int w = 8;
            for (String line : lines) w = Math.max(w, font.width(line) + 10);
            int h = lines.size() * 10 + 7;
            int tx = Math.max(2, Math.min(mx + 8, g.guiWidth() - w - 2));
            int ty = Math.max(2, Math.min(my + 10, g.guiHeight() - h - 2));
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(tx, ty, tx + w, ty + h, 0xF00D1316);
            g.fill(tx, ty, tx + w, ty + 1, EDGE);
            g.fill(tx, ty, tx + 1, ty + h, EDGE_DIM);
            int ly = ty + 4;
            for (String line : lines) {
                g.drawString(font, line, tx + 5, ly, TEXT, false);
                ly += 10;
            }
            g.pose().popPose();
            return;
        }
    }

    // ---------- полоски и текст ----------

    /** Горизонтальная шкала: заполнение слева направо, деления поверх. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float value, int color) {
        g.fill(x, y, x + w, y + h, DEEP);
        int fill = Math.round(Math.max(0f, Math.min(1f, value)) * (w - 2));
        if (fill > 0) g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, color);
        g.fill(x, y, x + w, y + 1, 0xFF1F2A26);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF05080A);
    }

    public static String teamName(String id) {
        return dev.blackchannel.logic.Teams.valid(id) ? t("bc.team." + id) : id;
    }

    public static String t(String key) {
        return Component.translatable(key).getString();
    }

    public static String maskCoords(int id) {
        int n = id * 1103515245 + 12345;
        int x = (n & 511) - 256;
        int y = 8 + ((n >>> 9) & 63);
        int z = ((n >>> 16) & 511) - 256;
        return x + " " + y + " " + z;
    }

    public static String trim(Font font, String text, int width) {
        if (text == null) return "";
        if (font.width(text) <= width) return text;
        String ellipsis = "...";
        while (!text.isEmpty() && font.width(text + ellipsis) > width) text = text.substring(0, text.length() - 1);
        return text + ellipsis;
    }

    public static List<String> wrap(Font font, String text, int width) {
        List<String> lines = new ArrayList<>();
        if (text == null) return lines;
        for (String para : text.split("\n", -1)) {
            if (para.isEmpty()) {
                lines.add("");
                continue;
            }
            String cur = "";
            for (String word : para.split(" ")) {
                String trial = cur.isEmpty() ? word : cur + " " + word;
                if (font.width(trial) > width && !cur.isEmpty()) {
                    lines.add(cur);
                    cur = word;
                } else cur = trial;
            }
            if (!cur.isEmpty()) lines.add(cur);
        }
        return lines;
    }

    // ---------- радар ----------

    public static void selfArrow(GuiGraphics g, int cx, int cy, float yaw) {
        double rad = Math.toRadians(yaw);
        float fx = (float) -Math.sin(rad);
        float fz = (float) Math.cos(rad);
        float sx = -fz;
        float sz = fx;
        int tipX = cx + Math.round(fx * 5);
        int tipY = cy + Math.round(fz * 5);
        int leftX = cx + Math.round(sx * 2 - fx * 2);
        int leftY = cy + Math.round(sz * 2 - fz * 2);
        int rightX = cx + Math.round(-sx * 2 - fx * 2);
        int rightY = cy + Math.round(-sz * 2 - fz * 2);
        fillTri(g, tipX, tipY, leftX, leftY, rightX, rightY, EDGE);
    }

    private static void fillTri(GuiGraphics g, int x0, int y0, int x1, int y1, int x2, int y2, int color) {
        int minY = Math.min(y0, Math.min(y1, y2));
        int maxY = Math.max(y0, Math.max(y1, y2));
        for (int y = minY; y <= maxY; y++) {
            int left = Integer.MAX_VALUE;
            int right = Integer.MIN_VALUE;
            int[] a = span(y, x0, y0, x1, y1);
            int[] b = span(y, x1, y1, x2, y2);
            int[] c = span(y, x2, y2, x0, y0);
            for (int[] s : new int[][]{a, b, c}) {
                if (s == null) continue;
                left = Math.min(left, s[0]);
                right = Math.max(right, s[1]);
            }
            if (left <= right) g.fill(left, y, right + 1, y + 1, color);
        }
    }

    private static int[] span(int y, int x0, int y0, int x1, int y1) {
        if (y < Math.min(y0, y1) || y > Math.max(y0, y1)) return null;
        if (y0 == y1) return new int[]{Math.min(x0, x1), Math.max(x0, x1)};
        float t = (y - y0) / (float) (y1 - y0);
        int x = Math.round(x0 + (x1 - x0) * t);
        return new int[]{x, x};
    }

    public static void blip(GuiGraphics g, int cx, int cy, int radius, int range, int dx, int dz, int color) {
        int[] point = radarPoint(cx, cy, radius, range, dx, dz);
        int px = point[0];
        int py = point[1];
        g.fill(px - 1, py - 1, px + 2, py + 2, color);
        g.fill(px - 2, py, px + 3, py + 1, 0x55000000);
    }

    /** Вышка крупнее обычной отметки; перечёркивание означает, что она отключена. */
    public static void towerBlip(GuiGraphics g, int cx, int cy, int radius, int range, int dx, int dz,
                                 int color, boolean disabled) {
        int[] point = radarPoint(cx, cy, radius, range, dx, dz);
        int px = point[0];
        int py = point[1];
        g.fill(px, py - 2, px + 1, py + 3, color);
        g.fill(px - 2, py, px + 3, py + 1, color);
        if (disabled) {
            line(g, px - 2, py - 2, px + 2, py + 2, AMBER);
            line(g, px - 2, py + 2, px + 2, py - 2, AMBER);
        }
    }

    private static int[] radarPoint(int cx, int cy, int radius, int range, int dx, int dz) {
        float sx = dx / (float) Math.max(1, range);
        float sz = dz / (float) Math.max(1, range);
        float mag = (float) Math.sqrt(sx * sx + sz * sz);
        if (mag > 1f) {
            sx /= mag;
            sz /= mag;
        }
        int px = cx + Math.round(sx * (radius - 3));
        int py = cy + Math.round(sz * (radius - 3));
        return new int[]{px, py};
    }

    /** Луч пеленга на радаре: точка приёма в мире, направление в градусах. */
    public static void ray(GuiGraphics g, int cx, int cy, int radius, int range, int oxBlocks, int ozBlocks,
                           double angleDeg, int color) {
        double sx = oxBlocks / (double) Math.max(1, range);
        double sz = ozBlocks / (double) Math.max(1, range);
        double px = cx + sx * (radius - 2);
        double py = cy + sz * (radius - 2);
        double dx = Math.cos(Math.toRadians(angleDeg));
        double dz = Math.sin(Math.toRadians(angleDeg));
        for (int step = 0; step < 220; step++) {
            double t = step * 0.9;
            double x = px + dx * t;
            double y = py + dz * t;
            double ddx = x - cx;
            double ddy = y - cy;
            if (ddx * ddx + ddy * ddy > (radius - 1) * (radius - 1)) break;
            g.fill((int) Math.round(x), (int) Math.round(y), (int) Math.round(x) + 1, (int) Math.round(y) + 1, color);
        }
        int dotX = (int) Math.round(px);
        int dotY = (int) Math.round(py);
        double ddx = dotX - cx;
        double ddy = dotY - cy;
        if (ddx * ddx + ddy * ddy <= (radius - 1) * (radius - 1)) g.fill(dotX - 1, dotY - 1, dotX + 2, dotY + 2, color);
    }

    public static int blipColor(String kind) {
        if (kind == null) return RED;
        if ("ownbeacon".equals(kind)) return GREEN;
        if ("enemybeacon".equals(kind)) return RED;
        if (kind.startsWith("own")) return EDGE;
        return switch (kind) {
            case "friend", "beacon", "bed", "radio" -> GREEN;
            case "decoy", "dish", "radar" -> BLUE;
            case "drone", "rack", "ew" -> AMBER;
            case "cage" -> MUTED;
            default -> RED;
        };
    }
}
