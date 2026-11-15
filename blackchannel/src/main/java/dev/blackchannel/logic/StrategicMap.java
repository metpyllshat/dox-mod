package dev.blackchannel.logic;

import dev.blackchannel.data.MatchData;
import net.minecraft.core.BlockPos;

import java.util.Iterator;

/** Server-authoritative coarse intel. It never stores a target UUID, name, or world coordinate. */
public final class StrategicMap {
    public static final int GRID = 8;
    private static final long TTL = 20L * 60L * 5L;

    private StrategicMap() {}

    public static void beginScan(MatchData match, String crew, String source, long now) {
        if (match == null || crew == null || crew.isEmpty()) return;
        prune(match, now);
        if (match.sectorIntel.removeIf(row -> crew.equals(row.crew) && source.equals(row.source))) match.setDirty();
    }

    public static void recordPlayer(MatchData match, String crew, BlockPos pos, long now, String source) {
        record(match, crew, pos, now, source, true);
    }

    public static void recordBeacon(MatchData match, String crew, BlockPos pos, long now, String source) {
        record(match, crew, pos, now, source, false);
    }

    private static void record(MatchData match, String crew, BlockPos pos, long now, String source, boolean player) {
        if (match == null || crew == null || crew.isEmpty() || pos == null) return;
        int col = sectorIndex(pos.getX(), match.centerX, match.size);
        int row = sectorIndex(pos.getZ(), match.centerZ, match.size);
        MatchData.SectorIntel found = null;
        for (MatchData.SectorIntel intel : match.sectorIntel) {
            if (crew.equals(intel.crew) && source.equals(intel.source) && intel.col == col && intel.row == row) {
                found = intel;
                break;
            }
        }
        if (found == null) {
            found = new MatchData.SectorIntel();
            found.crew = crew;
            found.source = source;
            found.col = col;
            found.row = row;
            match.sectorIntel.add(found);
        }
        if (player) found.players = 1; else found.beacons = 1;
        found.seenTick = now;
        found.expiresTick = now + TTL;
        match.setDirty();
    }

    public static void prune(MatchData match, long now) {
        if (match == null) return;
        boolean changed = false;
        for (Iterator<MatchData.SectorIntel> it = match.sectorIntel.iterator(); it.hasNext();) {
            if (it.next().expiresTick <= now) {
                it.remove();
                changed = true;
            }
        }
        if (changed) match.setDirty();
    }

    public static String name(int col, int row) {
        int safeCol = Math.max(0, Math.min(GRID - 1, col));
        int safeRow = Math.max(0, Math.min(GRID - 1, row));
        return String.valueOf((char) ('A' + safeCol)) + (safeRow + 1);
    }

    private static int sectorIndex(int value, int center, int size) {
        int safeSize = Math.max(GRID, size);
        double min = center - safeSize / 2.0;
        return Math.max(0, Math.min(GRID - 1, (int) Math.floor((value - min) * GRID / safeSize)));
    }
}
