package dev.blackchannel.logic;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.blackchannel.BlackChannelMod;
import dev.blackchannel.data.MatchData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class Duel {
    private Duel() {}

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        return Commands.literal("duel").requires(s -> s.hasPermission(2))
                .executes(c -> start(c.getSource(), false))
                .then(Commands.literal("armed").executes(c -> start(c.getSource(), true)))
                .then(Commands.literal("report").executes(c -> report(c.getSource())))
                .then(Commands.literal("note").then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(c -> note(c.getSource(), StringArgumentType.getString(c, "text")))))
                .then(Commands.literal("stop").executes(c -> {
                    var source = c.getSource();
                    return DuelLog.get(source.getServer()).active ? Minigame.stop(source) : 0;
                }));
    }

    private static int start(CommandSourceStack source, boolean armed) {
        var server = source.getServer();
        var match = MatchData.get(server);
        var log = DuelLog.get(server);
        if (!(source.getEntity() instanceof ServerPlayer host) || server.getPlayerList().getPlayerCount() != 1
                || server.getPlayerList().getPlayerByName(DuelPlayer.NAME) != null) {
            source.sendFailure(Component.literal("Для дуэли войдите в мир одним игроком. Имя Rook_BC нужно сопернику."));
            return 0;
        }
        if (match.active || log.active || match.cleanupPending) {
            source.sendFailure(Component.literal("Дождитесь завершения текущего матча и очистки арены."));
            return 0;
        }
        if (!match.centerSet) Minigame.centerHere(source);
        if (match.size < 256) match.size = 320;
        log.begin(host.getUUID(), armed);
        try {
            spawn(server, log);
            if (Minigame.start(source) == 1) {
                log.snapshot(server);
                source.sendSuccess(() -> location(server, log), false);
                source.sendSuccess(() -> Component.literal("Дуэль с Rook_BC. /minigame duel report — ход матча, /minigame duel note <текст> — заметка."), false);
                return 1;
            }
        } catch (RuntimeException ex) {
            BlackChannelMod.LOGGER.error("Failed to start duel", ex);
            source.sendFailure(Component.literal("Не удалось создать соперника. Подробности в журнале сервера."));
        }
        log.outcome = "Старт не состоялся.";
        if (match.active) Minigame.stop(source);
        close(server, log, log.outcome);
        return 0;
    }

    private static DuelPlayer spawn(MinecraftServer server, DuelLog log) {
        var player = new DuelPlayer(server, log.bot);
        try {
            server.getPlayerList().placeNewPlayer(player.local, player);
            // Navigation is initialized after deployment, in the arena's actual dimension.
            return player;
        } catch (RuntimeException ex) {
            try {
                if (server.getPlayerList().getPlayer(log.bot) == player) server.getPlayerList().remove(player);
            } finally { player.local.transport.finishAndReleaseAll(); }
            throw ex;
        }
    }

    public static void detectorReading(ServerPlayer player, long distance, int bearing, boolean here) {
        if (player instanceof DuelPlayer bot && bot.brain != null) bot.brain.detectorReading(distance, bearing, here);
    }

    public static void tick(MinecraftServer server) {
        var log = DuelLog.get(server);
        if (!log.active) return;
        var match = MatchData.get(server);
        if (!match.active) {
            close(server, log, log.outcome.isEmpty() ? "Дуэль остановлена." : log.outcome);
            return;
        }
        var listed = server.getPlayerList().getPlayer(log.bot);
        var host = server.getPlayerList().getPlayer(log.host);
        if (listed == null) {
            if (host == null) return;
            try { listed = spawn(server, log); }
            catch (RuntimeException ex) {
                BlackChannelMod.LOGGER.error("Could not restore duel bot", ex);
                log.outcome = "Не удалось восстановить соперника после загрузки.";
                Minigame.stop(server.createCommandSourceStack());
                close(server, log, log.outcome);
                return;
            }
        }
        if (!(listed instanceof DuelPlayer bot)) return;
        // The vanilla movement packet normally updates the player's chunk tickets, including after teleport.
        bot.serverLevel().getChunkSource().move(bot);
        if (!match.pendingBases.isEmpty() || !match.kitted.containsKey(bot.getUUID())) { bot.halt(); return; }
        if (log.armed && !log.kit && host != null && match.kitted.containsKey(host.getUUID())) {
            DuelWeapons.kit(host);
            DuelWeapons.kit(bot);
            log.kit = true;
            log.setDirty();
        }
        if (bot.brain == null) bot.brain = new DuelBrain(bot, log);
        bot.brain.tick(match, host);
        if (server.getTickCount() % 600 == 0) log.snapshot(server);
    }

    static void finished(MinecraftServer server, String winner) {
        var log = DuelLog.get(server);
        if (log.active) {
            log.outcome = winner.isEmpty() ? "Ничья." : "Победитель — " + winner + ".";
            log.setDirty();
        }
    }

    static void stopped(MinecraftServer server) {
        var log = DuelLog.get(server);
        if (log.active) close(server, log, log.outcome.isEmpty() ? "Дуэль остановлена." : log.outcome);
    }

    private static void close(MinecraftServer server, DuelLog log, String result) {
        if (!log.active) return;
        log.finish(server, result);
        shutdown(server);
        var host = server.getPlayerList().getPlayer(log.host);
        if (host != null) {
            host.sendSystemMessage(Component.literal("Rook_BC: " + log.impressions()));
            host.sendSystemMessage(location(server, log));
        }
    }

    public static void shutdown(MinecraftServer server) {
        var log = DuelLog.get(server);
        if (log.active) log.snapshot(server);
        if (log.bot != null && server.getPlayerList().getPlayer(log.bot) instanceof DuelPlayer bot) {
            try { server.getPlayerList().remove(bot); }
            finally { bot.local.transport.finishAndReleaseAll(); }
        }
    }

    private static Component location(MinecraftServer server, DuelLog log) {
        if (log.file.isEmpty()) return Component.literal("Ошибка записи отчёта. Проверьте журнал сервера.");
        String path = server.isDedicatedServer() ? log.file : log.directory(server).resolve(log.session + ".md").toString();
        return Component.literal("Файл отчёта " + path).withStyle(style -> style.withUnderlined(true)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD, path)));
    }

    private static int report(CommandSourceStack source) {
        var log = DuelLog.get(source.getServer());
        if (log.bot == null) { source.sendFailure(Component.literal("В этом мире ещё не было дуэлей.")); return 0; }
        if (log.active || log.file.isEmpty()) log.snapshot(source.getServer());
        source.sendSuccess(() -> location(source.getServer(), log), false);
        String state = log.active ? log.objective : log.outcome;
        source.sendSuccess(() -> Component.literal("Rook_BC · " + DuelLog.clock(log.seconds) + " · " + state
                + "\n" + log.impressions()), false);
        return 1;
    }

    private static int note(CommandSourceStack source, String text) {
        var log = DuelLog.get(source.getServer());
        if (!log.active || text.isBlank()) return 0;
        if (log.notes.size() >= 100) { source.sendFailure(Component.literal("В отчёте уже 100 заметок.")); return 0; }
        log.notes.add(DuelLog.clock(log.seconds) + "  " + text.strip().substring(0, Math.min(300, text.strip().length())));
        log.setDirty();
        log.snapshot(source.getServer());
        source.sendSuccess(() -> Component.literal("Заметка добавлена в отчёт дуэли."), false);
        return 1;
    }
}
