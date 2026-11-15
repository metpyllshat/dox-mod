package dev.blackchannel.logic;

import dev.blackchannel.data.MatchData;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.Locale;

public final class Str {
    private static final String[] A = {
            "ghost", "null", "wire", "ash", "kiln", "vapor", "mica", "rook", "salt", "phosphor",
            "drift", "keel", "oxide", "nylon", "quartz", "sable", "iris", "nimbus", "cinder", "lantern"
    };
    private static final String[] B = {
            "fox", "moth", "pike", "loom", "spike", "orchid", "vector", "cabin", "relay", "knife",
            "harbor", "static", "marble", "cipher", "thistle", "wick", "glyph", "otter", "prism", "yarrow"
    };

    private Str() {}

    public static String sector(MatchData match, int x, int z) {
        if (match == null || match.size <= 0) return "?";
        int cells = 8;
        double minX = match.centerX - match.size / 2.0;
        double minZ = match.centerZ - match.size / 2.0;
        int col = Math.max(0, Math.min(cells - 1, (int) Math.floor((x - minX) * cells / match.size)));
        int row = Math.max(0, Math.min(cells - 1, (int) Math.floor((z - minZ) * cells / match.size)));
        return String.valueOf((char) ('A' + col)) + (row + 1);
    }

    public static String direction(double dx, double dz) {
        if (Math.abs(dx) < 0.001 && Math.abs(dz) < 0.001) return "HERE";
        double degrees = (Math.toDegrees(Math.atan2(dx, -dz)) + 360.0) % 360.0;
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return names[(int) Math.floor((degrees + 22.5) / 45.0) & 7];
    }

    public static String norm(String s) {
        if (s == null) return "";
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("@")) s = s.substring(1);
        s = s.replaceAll("[^a-z0-9_\\-]", "");
        if (s.length() > 32) s = s.substring(0, 32);
        return s;
    }

    public static String clean(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(Math.min(s.length(), 180));
        for (int i = 0; i < s.length() && out.length() < 180; i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' || c == '\n' || c == '\r' || c == '%') c = ' ';
            if (c >= 32) out.append(c);
        }
        return out.toString().trim();
    }

    public static String dim(Level level) {
        return level.dimension().location().toString();
    }

    public static String dimShort(String dim) {
        if (dim == null || dim.isEmpty()) return "?";
        int i = dim.indexOf(':');
        return i >= 0 ? dim.substring(i + 1) : dim;
    }

    public static String rollHandle(RandomSource random) {
        return A[random.nextInt(A.length)] + "-" + B[random.nextInt(B.length)] + "-" + (10 + random.nextInt(90));
    }

    public static String crew(String s) {
        s = norm(s);
        if (s.length() > 8) s = s.substring(0, 8);
        return s;
    }
}
