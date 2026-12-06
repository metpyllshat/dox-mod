package dev.blackchannel.logic;

import dev.blackchannel.BlackChannelMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

final class DuelLog extends SavedData {
    UUID bot, host, session;
    boolean active, armed, kit;
    int seconds, firstContact = -1, fights, shots, blocked, loot, longestQuiet, quiet;
    String objective = "", outcome = "", file = "";
    final List<String> events = new ArrayList<>(), notes = new ArrayList<>();
    final Map<String, Integer> goalSeconds = new LinkedHashMap<>();

    static DuelLog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(DuelLog::load, DuelLog::new, "blackchannel_duel");
    }

    void begin(UUID human, boolean weapons) {
        if (bot == null) bot = UUID.randomUUID();
        session = UUID.randomUUID();
        host = human;
        active = true;
        armed = weapons;
        kit = false;
        objective = ""; outcome = ""; file = "";
        seconds = fights = shots = blocked = loot = longestQuiet = quiet = 0;
        firstContact = -1;
        events.clear(); notes.clear(); goalSeconds.clear();
        setDirty();
    }

    void event(String text) {
        // Preserve the opening and the most recent decisions, even in long matches.
        if (events.size() >= 160) events.remove(20);
        events.add(clock(seconds) + "  " + text);
        setDirty();
    }

    void goal(String text) {
        if (text.equals(objective)) return;
        objective = text;
        event(text);
    }

    void second(boolean contact) {
        seconds++;
        quiet = contact ? 0 : quiet + 1;
        longestQuiet = Math.max(quiet, longestQuiet);
        if (!objective.isEmpty()) goalSeconds.merge(objective, 1, Integer::sum);
        setDirty();
    }

    String impressions() {
        String encounter = firstContact < 0 ? "За матч я ни разу не увидел соперника."
                : "Первый раз я увидел соперника через " + clock(firstContact) + ".";
        var longest = goalSeconds.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
        String tempo = longest == null ? "" : " Больше всего времени заняла задача «"
                + longest.getKey().replaceFirst("[.]$", "") + "» — " + clock(longest.getValue()) + ".";
        return encounter + " Отдельных контактов — " + fights + ". Самый длинный отрезок без видимого соперника — " + clock(longestQuiet)
                + ". Открытых мной тайников и сундуков с добычей — " + loot
                + ", выстрелов — " + shots + "."
                + (blocked > 0 ? " Мне пришлось менять маршрут из-за препятствий " + blocked + " раз." : "")
                + tempo;
    }

    void finish(MinecraftServer server, String result) {
        if (!active) return;
        active = false;
        outcome = result;
        event(result);
        snapshot(server);
    }

    Path directory(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blackchannel-duels").toAbsolutePath().normalize();
    }

    void snapshot(MinecraftServer server) {
        if (session == null) return;
        Path dir = directory(server);
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(session + ".md");
            StringBuilder body = new StringBuilder("# Дуэль с Rook_BC\n\n").append(active ? "Дуэль идёт." : outcome).append("\n\n")
                    .append("Игровое время ").append(clock(seconds)).append(armed ? ". Старт с оружием." : ". Обычный старт.")
                    .append("\n\n## Наблюдения бота\n\n").append(impressions()).append("\n\n## Решения\n\n");
            events.forEach(e -> body.append("- ").append(e).append('\n'));
            if (!notes.isEmpty()) {
                body.append("\n## Заметки игрока\n\n");
                notes.forEach(n -> body.append("- ").append(n).append('\n'));
            }
            Path temp = target.resolveSibling(session + ".tmp");
            Files.writeString(temp, body, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            file = "blackchannel-duels/" + target.getFileName();
        } catch (IOException ex) {
            file = "";
            BlackChannelMod.LOGGER.error("Could not write duel report to {}", dir, ex);
        }
        setDirty();
    }

    static String clock(int seconds) { return String.format("%d:%02d", seconds / 60, seconds % 60); }

    static DuelLog load(CompoundTag t) {
        DuelLog l = new DuelLog();
        if (t.hasUUID("bot")) l.bot = t.getUUID("bot");
        if (t.hasUUID("host")) l.host = t.getUUID("host");
        l.session = t.hasUUID("session") ? t.getUUID("session") : l.bot;
        l.active = t.getBoolean("active") && l.bot != null && l.host != null;
        l.armed = t.getBoolean("armed"); l.kit = t.getBoolean("kit");
        l.seconds = t.getInt("seconds"); l.firstContact = t.getInt("first");
        l.fights = t.getInt("fights"); l.shots = t.getInt("shots"); l.blocked = t.getInt("blocked");
        l.loot = t.getInt("loot");
        l.longestQuiet = t.getInt("longest"); l.quiet = t.getInt("quiet");
        l.objective = t.getString("goal"); l.outcome = t.getString("result"); l.file = t.getString("file");
        var times = t.getCompound("goalSeconds");
        for (String key : times.getAllKeys()) l.goalSeconds.put(key, times.getInt(key));
        t.getList("events", Tag.TAG_STRING).forEach(v -> l.events.add(v.getAsString()));
        t.getList("notes", Tag.TAG_STRING).forEach(v -> l.notes.add(v.getAsString()));
        return l;
    }

    @Override public CompoundTag save(CompoundTag t) {
        if (bot != null) t.putUUID("bot", bot);
        if (host != null) t.putUUID("host", host);
        if (session != null) t.putUUID("session", session);
        t.putBoolean("active", active); t.putBoolean("armed", armed); t.putBoolean("kit", kit);
        t.putInt("seconds", seconds); t.putInt("first", firstContact); t.putInt("fights", fights);
        t.putInt("shots", shots); t.putInt("blocked", blocked); t.putInt("loot", loot);
        t.putInt("longest", longestQuiet); t.putInt("quiet", quiet);
        t.putString("goal", objective); t.putString("result", outcome); t.putString("file", file);
        CompoundTag times = new CompoundTag();
        goalSeconds.forEach(times::putInt);
        t.put("goalSeconds", times);
        ListTag timeline = new ListTag(), comments = new ListTag();
        events.forEach(e -> timeline.add(StringTag.valueOf(e)));
        notes.forEach(n -> comments.add(StringTag.valueOf(n)));
        t.put("events", timeline); t.put("notes", comments);
        return t;
    }
}
