package dev.blackchannel.logic;

import com.mojang.brigadier.CommandDispatcher;
import dev.blackchannel.Config;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.blackchannel.BlackChannelMod;
import dev.blackchannel.block.LoggerBlockEntity;
import dev.blackchannel.data.MatchData;
import dev.blackchannel.data.NetData;
import dev.blackchannel.data.TrapData;
import dev.blackchannel.net.ModNetwork;
import dev.blackchannel.registry.ModContent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class Minigame {
    private static final Map<UUID, Long> PROTECT = new HashMap<>();
    private static final Map<UUID, ReviveAttempt> REVIVE = new HashMap<>();
    private record ReviveAttempt(UUID doctor, long until) {}
    /** Кто последним ударил игрока: нужно, чтобы засчитать очко, если тот умер от падения. */
    private static final Map<UUID, LastHit> LAST_HIT = new HashMap<>();
    private static final long KILL_CREDIT_TICKS = 600L;
    /** Не спамим сообщением «PvP отключён» на каждый удар. */
    private static final Map<UUID, Long> PVP_WARN = new HashMap<>();
    private static final Map<UUID, Long> ALLY_WARN = new HashMap<>();
    private static final Map<String, Long> BEACON_ALERT = new HashMap<>();
    private static final Map<String, Long> BEACON_PROXIMITY_ALERT = new HashMap<>();
    private static final Map<String, Set<UUID>> BEACON_INTRUDERS = new HashMap<>();
    private static final Map<UUID, Long> BEACON_ROCKET_HITS = new HashMap<>();
    /**
     * Множитель лута: база в конфиге рассчитана на 8 игроков и 50 схронов.
     * На больших катках схронов на игрока меньше, поэтому вещи и стаки жирнее.
     */
    private static double LOOT_SCALE = 1.0;
    /** Полоса сверху: текущий этап катки и сколько до следующего. */
    private static ServerBossEvent stageBar;
    // Схроны: 100 на карту 1000x1000 независимо от числа игроков, волнами 50/25/25.
    private static final int CACHE_MIN = 8;

    private record LastHit(UUID attacker, long tick) {}

    /** База, которую ещё предстоит поставить в мир (маяк + высадка игроков). */
    private record PendingBase(String crew, int x, int z, float yaw, List<UUID> players) {}

    /** Очередь высадки: одна база за тик, чтобы не грузить десятки чанков разом. */
    private static final List<PendingBase> DEPLOY = new ArrayList<>();

    static final int CHUNK_READY = 1;
    static final int CHUNK_WAIT = 0;
    static final int CHUNK_FAIL = -1;
    private static final long CHUNK_WAIT_LIMIT = 1200L;
    private static CompletableFuture<Boolean> CHUNK_WAIT_FUTURE;
    private static int chunkWaitX = Integer.MIN_VALUE;
    private static int chunkWaitZ = Integer.MIN_VALUE;
    private static long chunkWaitSince;
    /** Паузы между генерациями: сервер успевает доделать свет и сущности чанка. */
    private static long nextDeployTick;
    private static long nextCacheTick;
    private static final int DEPLOY_GAP_TICKS = 20;
    /** Одна генерация в секунду — это ровно тот темп, с каким игрок идёт пешком по новым местам. */
    private static final int CACHE_GAP_TICKS = 20;
    /** Схроны начинаем ставить только после высадки, чтобы первые секунды никто не лагал. */
    private static final int CACHE_START_DELAY = 60;
    /** Доли волн: ранняя, средняя, остаток — поздняя. */
    private static final double CACHE_EARLY_SHARE = 0.50;
    private static final double CACHE_MID_SHARE = 0.25;
    /**
     * Лут в чужие сундуки кладём не в момент загрузки чанка (там нельзя менять мир),
     * а из тика, по нескольку контейнеров за раз.
     */
    private static final ArrayDeque<BlockPos> LOOT_QUEUE = new ArrayDeque<>();
    private static final int LOOT_PER_TICK = 4;
    private static final int LOOT_QUEUE_LIMIT = 2048;
    /** Сундуки вышек: свой пул (ресурсы, без оружия) и своя очередь. */
    private static final ArrayDeque<BlockPos> TOWER_LOOT_QUEUE = new ArrayDeque<>();
    private record PoiLootJob(BlockPos pos, String type) {}
    /** Контейнеры промышленных POI: отдельные тематические пулы готового снаряжения. */
    private static final ArrayDeque<PoiLootJob> POI_LOOT_QUEUE = new ArrayDeque<>();
    /** Границу включаем после высадки: пока базы грузятся, игроки стоят вне зоны. */
    private static boolean borderPending;

    private static final List<ChatFormatting> TEAM_COLORS = List.of(
            ChatFormatting.RED, ChatFormatting.GREEN, ChatFormatting.YELLOW,
            ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE, ChatFormatting.GOLD,
            ChatFormatting.DARK_GREEN, ChatFormatting.DARK_AQUA, ChatFormatting.DARK_PURPLE,
            ChatFormatting.DARK_RED, ChatFormatting.WHITE, ChatFormatting.GRAY
    );
    private Minigame() {}

    public static void resetRuntime(MinecraftServer server) {
        PROTECT.clear();
        REVIVE.clear();
        LAST_HIT.clear();
        PVP_WARN.clear();
        ALLY_WARN.clear();
        BEACON_ALERT.clear();
        BEACON_PROXIMITY_ALERT.clear();
        BEACON_INTRUDERS.clear();
        BEACON_ROCKET_HITS.clear();
        PENDING_TEAM_MENU.clear();
        DEPLOY.clear();
        LOOT_QUEUE.clear();
        TOWER_LOOT_QUEUE.clear();
        POI_LOOT_QUEUE.clear();
        resetChunkWait();
        borderPending = false;
        nextDeployTick = 0L;
        nextCacheTick = 0L;
        hideStageBar();
        if (server != null) clearScoreboard(server);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("minigame")
                .executes(c -> help(c.getSource()))
                .then(Commands.literal("help").executes(c -> help(c.getSource())))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("stats").executes(c -> statsFor(c.getSource())))
                .then(Commands.literal("team").executes(c -> openTeamMenu(c.getSource())))
                .then(Commands.literal("crew").executes(c -> openTeamMenu(c.getSource())))
                .then(Commands.literal("center").requires(Minigame::op)
                        .executes(c -> centerHere(c.getSource()))
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("y", IntegerArgumentType.integer(-64, 320))
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(c -> centerAt(c.getSource(),
                                                        IntegerArgumentType.getInteger(c, "x"),
                                                        IntegerArgumentType.getInteger(c, "y"),
                                                        IntegerArgumentType.getInteger(c, "z")))))))
                .then(Commands.literal("size").requires(Minigame::op)
                        .then(Commands.argument("blocks", IntegerArgumentType.integer(256, 20000))
                                .executes(c -> size(c.getSource(), IntegerArgumentType.getInteger(c, "blocks")))))
                .then(Commands.literal("cache").requires(Minigame::op).executes(c -> spawnCache(c.getSource())))
                .then(Commands.literal("stage").requires(Minigame::op)
                        .then(Commands.literal("early").executes(c -> forceStage(c.getSource(), "early")))
                        .then(Commands.literal("mid").executes(c -> forceStage(c.getSource(), "mid")))
                        .then(Commands.literal("late").executes(c -> forceStage(c.getSource(), "late")))
                        .then(Commands.literal("final").executes(c -> forceStage(c.getSource(), "final"))))
                .then(Commands.literal("validate").requires(Minigame::op).executes(c -> validate(c.getSource())))
                .then(Commands.literal("start").requires(Minigame::op).executes(c -> start(c.getSource())))
                .then(Duel.commands())
                .then(Commands.literal("practice").requires(Minigame::op).executes(c -> practice(c.getSource())))
                .then(Commands.literal("stop").requires(Minigame::op).executes(c -> stop(c.getSource()))));
    }

    private static final Map<UUID, Integer> PENDING_TEAM_MENU = new HashMap<>();

    public static void tick(MinecraftServer server) {
        flushTeamMenu(server);
        MatchData match = MatchData.get(server);
        if (match.active) {
            ServerLevel level = Ops.levelOf(server, match.dim);
            if (level != null) tickMatch(server, match, level);
        } else if (match.cleanupPending && server.getTickCount() % 20 == 0) {
            ServerLevel level = Ops.levelOf(server, match.dim);
            if (level != null) retryCleanup(server, level, match);
        } else if (match.poiCleanupPending && server.getTickCount() % 20 == 0) {
            ServerLevel level = Ops.levelOf(server, match.dim);
            if (level != null) {
                try { InterestPoints.destroyAll(level, match); }
                catch (RuntimeException e) { BlackChannelMod.LOGGER.warn("BlackChannel: deferred inactive POI cleanup failed", e); }
            }
        }
        if (server.getTickCount() % 10 != 0) return;
        TrapData data = TrapData.get(server);
        if (data.traps.isEmpty()) return;
        boolean dirty = false;
        Iterator<TrapData.Trap> it = data.traps.iterator();
        while (it.hasNext()) {
            TrapData.Trap trap = it.next();
            ServerLevel level = Ops.levelOf(server, trap.dim);
            if (level == null) continue;
            BlockPos pos = new BlockPos(trap.x, trap.y, trap.z);
            if (!level.isLoaded(pos)) continue;
            if (!isContainer(level.getBlockState(pos).getBlock())) {
                it.remove();
                dirty = true;
                continue;
            }
            int next = scanLogger(level, pos, trap.owner, trap.charges, trap.seen, null);
            if (next != trap.charges) {
                trap.charges = next;
                dirty = true;
            }
        }
        if (dirty) data.setDirty();
    }

    private static final String SCOREBOARD_OBJECTIVE = "bc_match";
    private static final String LINE_TEAM_PREFIX = "bcs";
    private static final List<String> lineNames = new ArrayList<>();
    private static PlayerTeam[] lineTeams = new PlayerTeam[0];

    private static void initScoreboard(MinecraftServer server, MatchData match) {
        Scoreboard scoreboard = server.overworld().getScoreboard();
        Objective existing = scoreboard.getObjective(SCOREBOARD_OBJECTIVE);
        if (existing != null) scoreboard.removeObjective(existing);
        clearLineTeams(scoreboard);
        Objective obj = scoreboard.addObjective(SCOREBOARD_OBJECTIVE, ObjectiveCriteria.DUMMY,
                titleFor(server, match, server.overworld().getGameTime()), ObjectiveCriteria.RenderType.INTEGER);
        scoreboard.setDisplayObjective(Scoreboard.DISPLAY_SLOT_SIDEBAR, obj);
        lineTeams = new PlayerTeam[Math.max(1, Teams.ALL.size())];
        for (int i = 0; i < lineTeams.length; i++) {
            PlayerTeam team = scoreboard.addPlayerTeam(LINE_TEAM_PREFIX + i);
            team.setColor(Teams.ALL.get(i % Teams.ALL.size()).color());
            lineTeams[i] = team;
        }
    }

    private static void clearLineTeams(Scoreboard scoreboard) {
        for (PlayerTeam team : new ArrayList<>(scoreboard.getPlayerTeams())) {
            if (team.getName().startsWith(LINE_TEAM_PREFIX)) scoreboard.removePlayerTeam(team);
        }
        lineTeams = new PlayerTeam[0];
    }

    private static Component titleFor(MinecraftServer server, MatchData match, long now) {
        long endTick = match.finalActive ? match.finalEndTick : match.matchEndTick;
        long left = Math.max(0L, endTick - now) / 20L;
        String clock = String.format("%d:%02d", left / 60, left % 60);
        int alive = match.getAliveCount(server);
        int total = match.playerCrew.size();
        MutableComponent title = Component.empty();
        if (match.finalActive) {
            title.append(Component.translatable("blackchannel.minigame.phase_final").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        } else {
            title.append(Component.translatable("screen.blackchannel.menu.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        title.append(Component.literal("  " + clock).withStyle(ChatFormatting.WHITE));
        title.append(Component.literal("  " + alive + "/" + total).withStyle(ChatFormatting.GRAY));
        return title;
    }

    private static ServerBossEvent stageBar() {
        if (stageBar == null) {
            stageBar = new ServerBossEvent(Component.empty(),
                    BossBarColor.YELLOW,
                    BossBarOverlay.PROGRESS);
        }
        return stageBar;
    }

    /** Фаза матча и обратный отсчёт; фазы не блокируют оружие, устройства или схроны. */
    private static void updateStageBar(MinecraftServer server, MatchData match, long now) {
        ServerBossEvent bar = stageBar();
        long start = match.matchStartTick;
        long end = match.matchEndTick;
        long finalEnd = match.finalEndTick;
        long length = Math.max(1L, end - start);
        long stageEnd;
        String phaseKey;
        BossBarColor color;
        if (match.fieldRules && match.finalActive && now >= finalEnd) {
            phaseKey = "bc.hud.overtime";
            stageEnd = finalEnd + 1200L;
            color = BossBarColor.RED;
        } else if (now < start + length / 3L) {
            phaseKey = "blackchannel.minigame.phase_early";
            stageEnd = start + length / 3L;
            color = BossBarColor.GREEN;
        } else if (now < start + length * 2L / 3L) {
            phaseKey = "blackchannel.minigame.phase_mid";
            stageEnd = start + length * 2L / 3L;
            color = BossBarColor.YELLOW;
        } else if (now < end) {
            phaseKey = "blackchannel.minigame.phase_late";
            stageEnd = end;
            color = BossBarColor.RED;
        } else {
            phaseKey = "blackchannel.minigame.phase_final";
            stageEnd = finalEnd;
            color = BossBarColor.PURPLE;
        }
        long left = Math.max(0L, stageEnd - now);
        boolean overtime = match.fieldRules && match.finalActive && now >= finalEnd;
        long duration = overtime ? 1200L : stageLengthOf(match, stageEnd);
        float progress = Mth.clamp(left / (float) duration, 0f, 1f);
        var label = overtime && left == 0 ? Component.translatable("bc.hud.sudden")
                : Component.translatable("bc.hud.phase_time", Component.translatable(phaseKey), clock(left / 20L));
        bar.setName(Msg.paint(label));
        bar.setColor(color);
        bar.setProgress(progress);
        bar.setVisible(true);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            // addPlayer идемпотентен: второй раз пакет не уйдёт
            bar.addPlayer(player);
        }
    }

    /** Длина текущего этапа в тиках: нужна для полоски прогресса. */
    private static long stageLengthOf(MatchData match, long stageEnd) {
        long start = match.matchStartTick;
        long end = match.matchEndTick;
        long length = Math.max(1L, end - start);
        long stageStart;
        if (stageEnd == start + length / 3L) stageStart = start;
        else if (stageEnd == start + length * 2L / 3L) stageStart = start + length / 3L;
        else if (stageEnd == end) stageStart = start + length * 2L / 3L;
        else stageStart = end;
        return Math.max(1L, stageEnd - stageStart);
    }

    private static long mainDurationTicks() {
        long total = Config.MATCH_DURATION_MINUTES.get() * 1200L;
        long finalTicks = Config.FINAL_DURATION_MINUTES.get() * 1200L;
        return Math.max(1200L, total - finalTicks);
    }

    private static void scheduleDeadlines(MatchData match, long startTick) {
        long total = Config.MATCH_DURATION_MINUTES.get() * 1200L;
        long finalTicks = Config.FINAL_DURATION_MINUTES.get() * 1200L;
        match.matchStartTick = startTick;
        match.finalEndTick = startTick + total;
        match.matchEndTick = Math.max(startTick + 1200L, match.finalEndTick - finalTicks);
    }

    private static void updatePhase(MatchData match, long now) {
        int phase;
        if (match.finalActive || now >= match.matchEndTick) phase = 3;
        else {
            long length = Math.max(1L, match.matchEndTick - match.matchStartTick);
            long elapsed = Math.max(0L, now - match.matchStartTick);
            phase = elapsed * 3L < length ? 0 : elapsed * 3L < length * 2L ? 1 : 2;
        }
        if (phase != match.phase) {
            match.phase = phase;
            match.setDirty();
        }
    }

    private static String clock(long seconds) {
        long left = Math.max(0L, seconds);
        return String.format("%d:%02d", left / 60L, left % 60L);
    }

    private static void finalBorder(ServerLevel level, MatchData match) {
        long now = level.getGameTime();
        long end = now < match.finalEndTick ? match.finalEndTick : match.finalEndTick + 1200;
        long start = now < match.finalEndTick ? match.matchEndTick : match.finalEndTick;
        double from = now < match.finalEndTick ? match.size : 32;
        double to = now < match.finalEndTick ? 32 : 1;
        double remaining = Mth.clamp((end - now) / (double) Math.max(1, end - start), 0, 1);
        var border = level.getWorldBorder();
        if (end <= now) border.setSize(1);
        else border.lerpSizeBetween(to + (from - to) * remaining, to, (end - now) * 50L);
    }

    private static void tickReconnects(MinecraftServer server, MatchData match, long now) {
        for (var entry : match.playerCrew.entrySet()) {
            UUID id = entry.getKey();
            if (match.permanentDead.contains(id) || server.getPlayerList().getPlayer(id) != null) continue;
            Long deadline = match.reconnectUntil.get(id);
            if (deadline == null) {
                match.reconnectUntil.put(id, now + 2400);
            } else if (now >= deadline) {
                match.reconnectUntil.remove(id);
                match.permanentDead.add(id);
                match.clearDowned(id);
                checkTeamElimination(server, match, entry.getValue());
            } else continue;
            match.setDirty();
        }
    }

    private static void tickFinal(MinecraftServer server, MatchData match, ServerLevel level, long now) {
        if (now >= match.finalEndTick && level.getWorldBorder().getLerpTarget() != 1) finalBorder(level, match);
        for (var entry : match.playerCrew.entrySet()) {
            UUID id = entry.getKey();
            if (match.permanentDead.contains(id)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) continue;
            if (player.serverLevel() != level) {
                BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(match.centerX, 0, match.centerZ));
                place(player, level, pos, player.getYRot());
            }
            if (now >= match.finalEndTick + 1200) {
                if (player.getHealth() <= 2) {
                    dropConsumables(player, match);
                    killPermanently(player, match, entry.getValue());
                } else player.setHealth(player.getHealth() - 2);
                player.getFoodData().setSaturation(0);
                player.getFoodData().setFoodLevel(0);
            }
        }
    }

    private static void hideStageBar() {
        if (stageBar == null) return;
        // REMOVE уходит каждому игроку, поэтому ссылки можно спокойно отпустить
        stageBar.removeAllPlayers();
        stageBar.setVisible(false);
        stageBar = null;
    }

    private static void updateScoreboard(MinecraftServer server, MatchData match) {
        Scoreboard scoreboard = server.overworld().getScoreboard();
        Objective obj = scoreboard.getObjective(SCOREBOARD_OBJECTIVE);
        if (obj == null) {
            initScoreboard(server, match);
            return;
        }
        obj.setDisplayName(titleFor(server, match, server.overworld().getGameTime()));
        List<Map.Entry<String, Integer>> rows = new ArrayList<>(match.teamScores.entrySet());
        rows.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        Set<String> keep = new HashSet<>();
        int index = 0;
        for (Map.Entry<String, Integer> row : rows) {
            String code = row.getKey();
            String label = teamLabel(server, code);
            if (label.isEmpty() || !keep.add(label)) continue;
            scoreboard.getOrCreatePlayerScore(label, obj).setScore(row.getValue());
            PlayerTeam team = index < lineTeams.length ? lineTeams[index] : null;
            // Не трогаем настоящих игроков: у них своя команда для ника
            if (team != null && server.getPlayerList().getPlayerByName(label) == null) {
                boolean out = match.eliminatedTeams.contains(code) || !match.teamAlive(code);
                team.setColor(out ? ChatFormatting.DARK_GRAY : scoreColor(match, code));
                scoreboard.addPlayerToTeam(label, team);
            }
            index++;
        }
        // Таймеры внизу списка: до аирдропа и до новых заданий. Выше команд, чтобы были на виду.
        long now = server.overworld().getGameTime();
        List<String> timers = new ArrayList<>();
        if (Config.AIRDROP_ENABLED.get() && match.nextAirdropTick > now) {
            timers.add("Аирдроп " + clockOf(match.nextAirdropTick - now));
        }
        if (match.nextContractTick > now) {
            timers.add("Задания " + clockOf(match.nextContractTick - now));
        }
        int timerScore = 100000;
        for (String text : timers) {
            String label = "\u00a77" + text;
            keep.add(label);
            scoreboard.getOrCreatePlayerScore(label, obj).setScore(timerScore--);
        }
        for (String old : lineNames) {
            if (!keep.contains(old)) scoreboard.resetPlayerScore(old, obj);
        }
        lineNames.clear();
        lineNames.addAll(keep);
    }

    /** Оставшееся время в тиках — в «м:сс». */
    private static String clockOf(long ticks) {
        long left = Math.max(0L, ticks / 20L);
        return String.format("%d:%02d", left / 60L, left % 60L);
    }

    private static ChatFormatting scoreColor(MatchData match, String code) {
        Teams.Team team = Teams.byId(code);
        if (team != null) return team.color();
        Integer idx = match.teamColorIdx.get(code);
        if (idx != null) return TEAM_COLORS.get(Math.abs(idx) % TEAM_COLORS.size());
        return ChatFormatting.WHITE;
    }

    /** Название отряда для чата и сводок: то же, что в сайдбаре. */
    public static String teamName(MinecraftServer server, String code) {
        return teamLabel(server, code);
    }

    public static String teamLabel(MinecraftServer server, String code) {
        if (code == null || code.isEmpty()) return "";
        Teams.Team team = Teams.byId(code);
        if (team != null) return team.name();
        if (code.startsWith("solo:")) {
            String raw = code.substring(5);
            try {
                ServerPlayer player = server.getPlayerList().getPlayer(UUID.fromString(raw));
                if (player != null) return player.getGameProfile().getName();
            } catch (IllegalArgumentException ignored) {
            }
            return "Соло " + raw.substring(0, Math.min(6, raw.length()));
        }
        return code;
    }

    private static void clearScoreboard(MinecraftServer server) {
        Scoreboard scoreboard = server.overworld().getScoreboard();
        Objective obj = scoreboard.getObjective(SCOREBOARD_OBJECTIVE);
        if (obj != null) {
            for (String name : lineNames) scoreboard.resetPlayerScore(name, obj);
            scoreboard.removeObjective(obj);
        }
        lineNames.clear();
        clearLineTeams(scoreboard);
    }

    private static void tickMatch(MinecraftServer server, MatchData match, ServerLevel level) {
        long now = level.getGameTime();
        // После рестарта сервера множитель поднимаем из сейва, иначе схроны станут тощими
        if (match.lootScale > 0.0 && Math.abs(match.lootScale - LOOT_SCALE) > 1.0E-4) {
            LOOT_SCALE = match.lootScale;
        }
        // До завершения всех высадок игровое время, события и утечки не идут.
        if (!DEPLOY.isEmpty()) {
            deployStep(server, match, level);
            return;
        }
        // Каждую секунду: скорборд и проверка победы
        if (now % 20 == 0) {
            updatePhase(match, now);
            updateScoreboard(server, match);
            if (!match.fieldRules) updateStageBar(server, match, now);
            if (match.fieldRules) {
                if (match.decoys.values().removeIf(decoy -> now >= decoy.expires())) match.setDirty();
                tickReconnects(server, match, now);
                if (match.finalActive) tickFinal(server, match, level, now);
            }
            checkVictory(server, match);
            if (!match.active) return;
            Contracts.tick(server, match, now);
            tickBeaconSecurity(server, match, level, now);
        }
        // Утечки по расписанию из конфига: половина катки — координаты всех игроков,
        // три четверти — координаты всех маяков. Обе с погрешностью, обе видны всем.
        long matchLength = Math.max(1L, match.matchEndTick - match.matchStartTick);
        if (!match.playersLeaked && now >= match.matchStartTick + (long) (matchLength * Config.LEAK_PLAYERS_AT.get())) {
            match.playersLeaked = true;
            match.setDirty();
            announcePlayerCoords(server, match, level);
        }
        if (!match.fieldRules && !match.beaconsLeaked && now >= match.matchStartTick + (long) (matchLength * Config.LEAK_BEACONS_AT.get())) {
            match.beaconsLeaked = true;
            match.setDirty();
            announceBeaconCoords(server, match, level);
        }
        // Place one public tower, then landmarks, before finishing the tower ring and the cache waves.
        // Only one generator owns the pending chunk request at a time.
        if (!match.towersPlaced && (match.towerInfos.isEmpty() || match.poisPlaced)) {
            if (Towers.placeStep(level, match)) {
                match.towersPlaced = true;
                match.setDirty();
            }
        }
        if (match.poiCleanupPending && now % 20L == 0L) {
            try { InterestPoints.destroyAll(level, match); }
            catch (Exception e) { BlackChannelMod.LOGGER.warn("BlackChannel: deferred POI cleanup failed", e); }
        }
        // События вечера: ЭМИ-шторм, тишина, аукцион, сводка
        Evening.tick(server, match);
        // Вышки: крипта, сектор, перехват
        Towers.tick(server, match, level, now);
        // Узел: терминал в центре перед концом финала, за него дают очки
        if (!match.fieldRules) tickNode(server, match, level, now);
        // Аирдропы: первый через airDropFirstMinute, дальше по интервалу
        if (Config.AIRDROP_ENABLED.get() && match.nextAirdropTick > 0L && now >= match.nextAirdropTick
                && now % 20 == 0 && dropAirdrop(server, match, level)) {
            match.nextAirdropTick = now + Config.AIRDROP_INTERVAL_MINUTES.get() * 1200L;
            match.setDirty();
        }
        // Проверка окончания матча
        if (!match.fieldRules && match.finalActive && now >= match.finalEndTick) {
            endMatch(server, match);
            return;
        }
        // Проверка начала финала
        if (!match.finalActive && now >= match.matchEndTick) {
            enterFinal(server, match);
        }
        // Лут в найденные сундуки — по чуть-чуть каждый тик
        lootStep(match, level);
        // The landing kit is already in place. Finish the public landmarks before bulk caches.
        if (!match.poisPlaced && (match.towersPlaced || !match.towerInfos.isEmpty())) {
            if (InterestPoints.placeStep(level, match)) {
                match.poisPlaced = true;
                if (!match.pois.isEmpty()) server.getPlayerList().broadcastSystemMessage(
                        Component.translatable("bc.map.ready", match.pois.size()), false);
                match.setDirty();
            }
        } else if (match.towersPlaced && waveOpen(match)) {
            placeCacheStep(server, match, level);
        }
    }

    /** 1/3 матча: публикуем только грубые сектора игроков, без координат. */
    private static void announcePlayerCoords(MinecraftServer server, MatchData match, ServerLevel level) {
        Component header = Component.translatable("blackchannel.minigame.coords_leak_header");
        for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
            receiver.sendSystemMessage(Msg.paint(header));
            receiver.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.7f, 0.8f);
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            UUID id = target.getUUID();
            if (!match.playerCrew.containsKey(id) || match.permanentDead.contains(id)) continue;
            BlockPos at = target.blockPosition();
            Component line = Component.translatable("blackchannel.minigame.coords_leak",
                    target.getGameProfile().getName(), Str.sector(match, at.getX(), at.getZ()));
            for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
                receiver.sendSystemMessage(Msg.paint(line));
            }
        }
    }

    /** Поздняя стадия: публикуем только грубые сектора маяков. */
    private static void announceBeaconCoords(MinecraftServer server, MatchData match, ServerLevel level) {
        Component header = Component.translatable("blackchannel.minigame.beacon_leak_header");
        for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
            receiver.sendSystemMessage(Msg.paint(header));
            receiver.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 0.9f, 0.5f);
        }
        for (Map.Entry<String, BlockPos> entry : match.teamBeacons.entrySet()) {
            BlockPos pos = entry.getValue();
            if (pos == null) continue;
            Component line = Component.translatable("blackchannel.minigame.beacon_coords",
                    teamLabel(server, entry.getKey()), Str.sector(match, pos.getX(), pos.getZ()));
            for (ServerPlayer receiver : server.getPlayerList().getPlayers()) {
                receiver.sendSystemMessage(Msg.paint(line));
            }
        }
    }

    /**
     * Узел: за nodeMinutesBeforeEnd минут до конца финала в центре карты включается терминал.
     * Пока рядом стоит ровно один отряд, он получает по очку каждые десять секунд.
     */
    private static void tickNode(MinecraftServer server, MatchData match, ServerLevel level, long now) {
        int lead = Config.NODE_MINUTES_BEFORE_END.get();
        if (lead <= 0 || !match.active) return;
        long openAt = match.finalEndTick - lead * 1200L;
        if (!match.nodeActive) {
            if (now < openAt) return;
            match.nodeActive = true;
            match.nodeX = match.centerX;
            match.nodeZ = match.centerZ;
            match.setDirty();
            Announcer.call(server, "node_open", match.nodeX, match.nodeZ);
            return;
        }
        if (now % 200 != 0) return;
        java.util.Set<String> near = new java.util.HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String crew = match.playerCrew.get(player.getUUID());
            if (crew == null || crew.isEmpty() || match.permanentDead.contains(player.getUUID())) continue;
            BlockPos at = player.blockPosition();
            if (at.distSqr(new BlockPos(match.nodeX, at.getY(), match.nodeZ)) > 24 * 24) continue;
            near.add(crew);
        }
        if (near.size() == 1) {
            match.addScore(near.iterator().next(), 1);
            match.setDirty();
        }
    }

    /** Матч заканчивается, как только в игре осталась одна команда (или ни одной). */
    private static void checkVictory(MinecraftServer server, MatchData match) {
        if (!match.active) return;
        if (match.teamScores.size() < 2 && !(match.fieldRules && match.finalActive && match.aliveTeams().isEmpty())) return;
        // Живой отряд — тот, где есть хоть один не погибший окончательно игрок, онлайн он или нет.
        // Раньше брали только онлайн: отряд, вылетевший с сервера, проигрывал катку мгновенно.
        Set<String> alive = match.aliveTeams();
        if (alive.size() > 1) return;
        String winner = alive.isEmpty() ? "" : alive.iterator().next();
        endMatch(server, match, winner);
    }

    public static void endMatch(MinecraftServer server, MatchData match) {
        endMatch(server, match, match.fieldRules ? "" : null);
    }

    public static void endMatch(MinecraftServer server, MatchData match, String survivor) {
        boolean wasActive = match.active;
        match.active = false;
        match.finalActive = false;
        match.ended = true;
        match.cleanupPending = true;
        ServerLevel level = Ops.levelOf(server, match.dim);
        boolean cleanupOk = level != null;
        if (level != null) {
            try { removeBeacons(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: beacon cleanup failed at match end", e); }
            try { removeBunkers(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: bunker cleanup failed at match end", e); }
            try { removeCaches(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: cache cleanup failed at match end", e); }
            try { InterestPoints.destroyAll(level, match); }
            catch (Exception e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: POI cleanup failed at match end", e); }
            // вышки связи убираем вместе с катной: раньше их снимала только команда start/stop
            try { Towers.destroyAll(level, match); }
            catch (Exception e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: tower cleanup failed at match end", e); }
            try { restoreBorder(level, match); restoreKeep(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: gamerule/border restore failed", e); }
        }
        match.cleanupPending = !cleanupOk;
        removeTeamNametags(server);
        clearScoreboard(server);
        hideStageBar();
        REVIVE.clear();
        LAST_HIT.clear();
        DEPLOY.clear();
        BEACON_ALERT.clear();
        BEACON_PROXIMITY_ALERT.clear();
        BEACON_INTRUDERS.clear();
        BEACON_ROCKET_HITS.clear();
        resetChunkWait();
        PVP_WARN.clear();
        ALLY_WARN.clear();
        borderPending = false;
        nextDeployTick = 0;
        nextCacheTick = 0;
        LOOT_QUEUE.clear();
        TOWER_LOOT_QUEUE.clear();
        POI_LOOT_QUEUE.clear();
        match.bedPositions.clear();
        match.downedPlayers.clear();
        String winner;
        if (survivor != null) {
            winner = survivor;
        } else {
            winner = "";
            int maxScore = -1;
            for (Map.Entry<String, Integer> e : match.teamScores.entrySet()) {
                if (e.getValue() > maxScore) {
                    maxScore = e.getValue();
                    winner = e.getKey();
                }
            }
        }
        String winnerLabel = winner == null || winner.isEmpty() ? "" : teamLabel(server, winner);
        int winnerScore = winner == null || winner.isEmpty() ? 0 : match.getScore(winner);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.displayClientMessage(Component.empty(), true);
            resetWoundPose(player);
            player.noPhysics = false;
            player.removeEffect(MobEffects.BLINDNESS);
            player.removeEffect(MobEffects.INVISIBILITY);
            restoreOriginalMode(player, match);
            if (winnerLabel.isEmpty()) {
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.match_end_none")));
            } else {
                player.sendSystemMessage(Msg.paint(match.fieldRules ? Component.translatable("bc.hud.survivor", winnerLabel) : Component.translatable("blackchannel.minigame.match_end", winnerLabel, winnerScore)));
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 1.0f, 1.2f);
            }
        }
        NetData netData = NetData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            NetData.Profile prof = netData.profile(player.getUUID());
            prof.crypto = 0;
            prof.intel.clear();
            prof.beams.clear();
        }
        netData.setDirty();
        broadcastStats(server, match);
        match.towersPlaced = false;
        match.nodeActive = false;
        match.silenceUntil = 0L;
        match.nextEventTick = 0L;
        if (wasActive) Duel.finished(server, winnerLabel);
        if (wasActive) BlackChannelMod.LOGGER.info("BlackChannel match finished, winner: {}", winnerLabel);
        match.setDirty();
    }

    /** Итоги катки в чат: по каждому игроку, который числился в отряде. Одним блоком, чтобы не теряться. */
    private static void broadcastStats(MinecraftServer server, MatchData match) {
        List<Component> lines = statsLines(server, match);
        if (lines.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (Component line : lines) player.sendSystemMessage(line);
        }
    }

    /** Команда /minigame stats: итоги текущей (или последней) катки, только тебе. */
    private static int statsFor(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        MatchData match = MatchData.get(server);
        List<Component> lines = statsLines(server, match);
        if (lines.isEmpty()) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.stats_none")));
            return 0;
        }
        for (Component line : lines) source.sendSuccess(() -> line, false);
        return 1;
    }

    private static List<Component> statsLines(MinecraftServer server, MatchData match) {
        List<Component> lines = new ArrayList<>();
        if (match.playerCrew.isEmpty()) return lines;
        NetData netData = NetData.get(server);
        lines.add(Msg.paint(Component.translatable("blackchannel.minigame.stats_header").withStyle(ChatFormatting.AQUA)));
        for (Map.Entry<UUID, String> entry : match.playerCrew.entrySet()) {
            MatchData.Stats s = match.stats(entry.getKey());
            NetData.Profile p = netData.profile(entry.getKey());
            s.title = Titles.forProfile(p, s);
            String name = NetData.playerName(p);
            lines.add(Msg.paint(Component.translatable("blackchannel.minigame.stats_row", name,
                    teamLabel(server, entry.getValue()), s.kills, s.deaths, s.traces, s.towers, s.cryptoEarned, s.title)));
        }
        match.setDirty();
        return lines;
    }

    private static void placeCacheStep(MinecraftServer server, MatchData match, ServerLevel level) {
        if (!waveOpen(match)) return;
        if (level.getGameTime() < nextCacheTick) return;
        int index = match.cacheTick;
        if (index < 0 || index >= match.cachePositions.length) {
            BlackChannelMod.LOGGER.warn("BlackChannel: cache plan ended at {}/{}; rebuilding missing positions",
                    index, match.cacheTotal);
            prepareCaches(level, match);
            return;
        }
        BlockPos cand = match.cachePositions[index];
        if (cand == null) {
            retryCacheSite(level, match, index, "empty candidate");
            return;
        }
        // Чанк грузится в фоне: тик сервера не стоит, генерация идёт в рабочих потоках.
        // Один запрос за раз и пауза между ними: генерация дальнего чанка тянет за собой
        // соседей (почти сотню чанков), пачкой это и вешало сервер.
        long started = System.nanoTime();
        int status = chunkStatus(level, cand.getX() >> 4, cand.getZ() >> 4);
        if (status == CHUNK_WAIT) return;
        if (status == CHUNK_FAIL) {
            try {
                // Редкий аварийный путь: квоту не теряем, один раз догружаем этот чанк синхронно.
                level.getChunk(cand.getX() >> 4, cand.getZ() >> 4);
            } catch (RuntimeException error) {
                retryCacheSite(level, match, index, "chunk load failed");
                return;
            }
        } else {
            // Future уже закончил FULL-генерацию. getChunk удерживает результат на время записи блоков.
            level.getChunk(cand.getX() >> 4, cand.getZ() >> 4);
        }
        nextCacheTick = level.getGameTime() + (status == CHUNK_READY ? 4 : CACHE_GAP_TICKS);
        boolean placed = false;
        try {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cand.getX(), cand.getZ());
            BlockPos feet = new BlockPos(cand.getX(), y, cand.getZ());
            placed = placeNearby(level, match, feet, index);
        } catch (RuntimeException error) {
            BlackChannelMod.LOGGER.warn("BlackChannel: cache site {} failed", cand, error);
        }
        if (placed) {
            match.cacheTick++;
            match.cachePlacementRetries = 0;
            match.setDirty();
        } else {
            retryCacheSite(level, match, index, "terrain rejected");
        }
        logStep("cache " + match.cacheTick + "/" + match.cacheTotal + " (волна " + (match.cacheWave + 1) + ")", started);
        if (!waveOpen(match)) announceWave(server, match);
    }

    /**
     * Схрон не пропадает, если точка не подходит (вода, склон, листва): пробуем другие места
     * в том же чанке, он уже загружен и пробы ничего не дергают в мире.
     */
    private static boolean placeNearby(ServerLevel level, MatchData match, BlockPos first, int index) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            int x = attempt == 0 ? first.getX() : (first.getX() & ~15) + 2 + random.nextInt(12);
            int z = attempt == 0 ? first.getZ() : (first.getZ() & ~15) + 2 + random.nextInt(12);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos feet = new BlockPos(x, y, z);
            if (match.inside(feet) && !InterestPoints.occupies(match, feet, 1) && standableHere(level, feet)) {
                if (placeChest(level, match, feet, random, plannedWavePool(match, index))) return true;
            }
        }
        return false;
    }

    /** Неподходящий чанк заменяем другим, не уменьшая квоту текущей волны. */
    private static void retryCacheSite(ServerLevel level, MatchData match, int index, String reason) {
        match.cachePlacementRetries++;
        BlockPos replacement = randomCachePosition(match, level.getRandom(),
                java.util.Arrays.asList(match.cachePositions));
        if (replacement != null && index >= 0 && index < match.cachePositions.length) {
            match.cachePositions[index] = replacement;
        }
        nextCacheTick = level.getGameTime() + CACHE_GAP_TICKS;
        if (match.cachePlacementRetries % 16 == 0) {
            BlackChannelMod.LOGGER.warn("BlackChannel: cache {}/{} retried {} times ({})",
                    index + 1, match.cacheTotal, match.cachePlacementRetries, reason);
        }
        match.setDirty();
    }

    /** Сообщение о том, что волна схронов расставлена: сколько уже в мире и какая это волна. */
    private static void announceWave(MinecraftServer server, MatchData match) {
        int done = Math.max(0, Math.min(match.cacheTick, match.cacheTotal));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.caches_wave",
                    done + match.starterCaches, match.cacheTotal + match.starterCaches)));
        }
    }

    /**
     * Статус чанка: готов, ещё грузится или не удалось.
     * Один асинхронный запрос на чанк: тик сервера не стоит, а повторных запросов нет,
     * иначе на каждый тик улетал бы новый тикет и чанковая система захлёбывалась.
     */
    static int chunkStatus(ServerLevel level, int cx, int cz) {
        if (level.getChunkSource().getChunkNow(cx, cz) != null) {
            if (chunkWaitX == cx && chunkWaitZ == cz) resetChunkWait();
            return CHUNK_READY;
        }
        long now = level.getGameTime();
        if (CHUNK_WAIT_FUTURE != null && (chunkWaitX != cx || chunkWaitZ != cz)) {
            // Один общий запрос не заменяем другим: иначе вышки, POI и схроны отменяли
            // загрузку друг друга каждый тик.
            if (!CHUNK_WAIT_FUTURE.isDone()) return CHUNK_WAIT;
            resetChunkWait();
        }
        if (CHUNK_WAIT_FUTURE == null) {
            // ServerChunkCache#getChunkFuture blocks when invoked on the server thread.
            // Its off-thread branch safely schedules the actual request back onto the chunk executor.
            CHUNK_WAIT_FUTURE = CompletableFuture.supplyAsync(
                    () -> level.getChunkSource().getChunkFuture(cx, cz, ChunkStatus.FULL, true),
                    Util.backgroundExecutor()).thenCompose(future -> future)
                    .handle((result, error) -> error == null && result != null && result.left().isPresent());
            chunkWaitX = cx;
            chunkWaitZ = cz;
            chunkWaitSince = now;
            return CHUNK_WAIT;
        }
        if (!CHUNK_WAIT_FUTURE.isDone()) {
            if (now - chunkWaitSince <= CHUNK_WAIT_LIMIT) return CHUNK_WAIT;
            CHUNK_WAIT_FUTURE.cancel(false);
            resetChunkWait();
            return CHUNK_FAIL;
        }
        // Успешный результат FULL достаточен. getChunkNow может увидеть его тиком позже,
        // но вызывающий код безопасно удержит уже сгенерированный чанк через getChunk.
        boolean ready = Boolean.TRUE.equals(CHUNK_WAIT_FUTURE.getNow(false));
        resetChunkWait();
        return ready ? CHUNK_READY : CHUNK_FAIL;
    }

    private static void resetChunkWait() {
        CHUNK_WAIT_FUTURE = null;
        chunkWaitX = Integer.MIN_VALUE;
        chunkWaitZ = Integer.MIN_VALUE;
    }

    private record Bunker(BlockPos beacon, BlockPos hatch) {}

    /**
     * Маяк в бункере: зал 5×5×3 под землёй, вокруг кирпичная коробка, чтобы зал не залило
     * и не засыпало, вход — шахта с лестницей и деревянный люк на поверхности.
     * Сверху видно только люк, поэтому найти чужой маяк с радара или с дороги нельзя.
     */
    private static Bunker buildBunker(ServerLevel level, MatchData match, BlockPos surface) {
        int cx = surface.getX();
        int cz = surface.getZ();
        int top = surface.getY();
        int floorY = Math.max(level.getMinBuildHeight() + 8, top - 7);
        BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
        // Коробка: пол, стены и потолок
        for (int x = cx - 3; x <= cx + 3; x++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                for (int y = floorY; y <= floorY + 4; y++) {
                    level.setBlock(new BlockPos(x, y, z), brick, 2);
                }
            }
        }
        // Внутри — воздух
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                for (int y = floorY + 1; y <= floorY + 3; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        // Шахта в углу зала: стена под лестницу, сама лестница и люк на поверхности
        int sx = cx - 2;
        int sz = cz - 2;
        for (int y = floorY + 1; y <= top - 2; y++) {
            level.setBlock(new BlockPos(sx - 1, y, sz), brick, 2);
            level.setBlock(new BlockPos(sx, y, sz), Blocks.LADDER.defaultBlockState()
                    .setValue(LadderBlock.FACING, Direction.EAST), 2);
        }
        BlockPos hatch = new BlockPos(sx, top - 1, sz);
        level.setBlock(hatch, Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, Direction.NORTH), 3);
        // Запоминаем бункер целиком: после матча его надо засыпать, чтобы дыр в земле не осталось
        match.bunkers.add(new int[]{cx, cz, floorY, top});
        match.setDirty();
        return new Bunker(new BlockPos(cx, floorY + 1, cz), hatch);
    }

    /** Сколько секунд щита у маяка осталось. Ноль — щит кончился или выключен. */
    static long beaconShieldLeft(MatchData match, long now) {
        int seconds = Config.BEACON_SHIELD_SECONDS.get();
        if (seconds <= 0 || !match.active) return 0L;
        long until = match.matchStartTick + seconds * 20L;
        return Math.max(0L, (until - now + 19L) / 20L);
    }

    private record BeaconCost(Item item, int count) {}

    static MatchData.BeaconState beaconState(MatchData match, String crew) {
        MatchData.BeaconState state = match.beaconState(crew);
        state.tier = Mth.clamp(state.tier, 1, 3);
        int expectedMax = Config.BEACON_BASE_INTEGRITY.get()
                + (state.tier - 1) * Config.BEACON_INTEGRITY_PER_TIER.get();
        if (state.maxIntegrity <= 0) {
            state.maxIntegrity = expectedMax;
            if (!state.destroyed && state.integrity <= 0) state.integrity = expectedMax;
        } else if (state.maxIntegrity != expectedMax) {
            int delta = expectedMax - state.maxIntegrity;
            state.maxIntegrity = expectedMax;
            if (!state.destroyed) state.integrity = Mth.clamp(state.integrity + Math.max(0, delta), 1, expectedMax);
        }
        state.integrity = Mth.clamp(state.integrity, 0, Math.max(1, state.maxIntegrity));
        return state;
    }

    public static boolean useBeacon(ServerPlayer player, BlockPos pos) {
        MatchData match = MatchData.get(player.getServer());
        if (!match.active || !Str.dim(player.serverLevel()).equals(match.dim)) return false;
        String crew = findBeaconOwner(match, pos);
        if (crew == null) return false;
        String playerCrew = match.playerCrew.getOrDefault(player.getUUID(), "");
        if (!crew.equals(playerCrew) || player.isSpectator() || isDowned(player)) {
            player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.result.beacon_not_owner")), true);
            return true;
        }
        MatchData.BeaconState state = beaconState(match, crew);
        if (state.destroyed) return true;
        if (match.fieldRules) {
            ModNetwork.syncFull(player);
            ModNetwork.open(player, "beacon");
            return true;
        }
        return serviceBeacon(player, match, crew, pos, state, player.isShiftKeyDown(), false);
    }

    public static void baseAction(ServerPlayer player, String action) {
        MatchData match = MatchData.get(player.getServer());
        String crew = match.playerCrew.get(player.getUUID());
        BlockPos pos = match.getBeacon(crew);
        if (!match.active || !match.fieldRules || pos == null || player.isSpectator() || isDowned(player)
                || !Str.dim(player.level()).equals(match.dim) || !pos.closerToCenterThan(player.position(), 6)
                || !player.level().getBlockState(pos).is(ModContent.BEACON.get())) return;
        if (!action.equals("upgrade") && !action.equals("repair")) return;
        serviceBeacon(player, match, crew, pos, beaconState(match, crew), action.equals("upgrade"), true);
        ModNetwork.syncFull(player);
    }

    private static boolean serviceBeacon(ServerPlayer player, MatchData match, String crew, BlockPos pos,
                                          MatchData.BeaconState state, boolean upgrade, boolean fromMenu) {
        ChestBlockEntity chest = fromMenu ? supply(player, state, pos) : null;
        if (upgrade) {
            if (state.tier >= 3) {
                player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_max_tier")), true);
                return true;
            }
            List<? extends String> specs = state.tier == 1 ? Config.BEACON_TIER2_COST.get() : Config.BEACON_TIER3_COST.get();
            List<BeaconCost> costs = parseBeaconCosts(specs);
            if (costs.isEmpty() || !hasBeaconCosts(player, chest, costs)) {
                player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_upgrade_missing",
                        describeBeaconCosts(costs))), true);
                return true;
            }
            consumeBeaconCosts(player, chest, costs);
            int oldMax = state.maxIntegrity;
            state.tier++;
            state.maxIntegrity = Config.BEACON_BASE_INTEGRITY.get()
                    + (state.tier - 1) * Config.BEACON_INTEGRITY_PER_TIER.get();
            state.integrity = Math.min(state.maxIntegrity, state.integrity + Math.max(0, state.maxIntegrity - oldMax));
            match.setDirty();
            player.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(Component.translatable(
                    "blackchannel.minigame.beacon_upgraded", colored(player.getServer(), crew), state.tier, state.integrity, state.maxIntegrity)), false);
            player.serverLevel().playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.5f, 1.0f);
            return true;
        }
        ResourceLocation repairId = ResourceLocation.tryParse(Config.BEACON_REPAIR_ITEM.get());
        Item repairItem = repairId == null ? null : ForgeRegistries.ITEMS.getValue(repairId);
        if (repairItem != null && (fromMenu || player.getMainHandItem().is(repairItem)) && state.integrity < state.maxIntegrity) {
            long wait = Config.BEACON_REPAIR_COOLDOWN_SECONDS.get() * 20L;
            long left = Math.max(0L, state.lastDamageTick + wait - player.serverLevel().getGameTime());
            if (left > 0) {
                player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_repair_wait", (left + 19) / 20)), true);
                return true;
            }
            int count = Config.BEACON_REPAIR_ITEM_COUNT.get();
            List<BeaconCost> repair = List.of(new BeaconCost(repairItem, count));
            if (fromMenu ? !hasBeaconCosts(player, chest, repair) : !player.getAbilities().instabuild && player.getMainHandItem().getCount() < count) {
                player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_repair_need", count)), true);
                return true;
            }
            if (fromMenu) consumeBeaconCosts(player, chest, repair);
            else if (!player.getAbilities().instabuild) player.getMainHandItem().shrink(count);
            state.integrity++;
            match.setDirty();
            player.serverLevel().playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 1.2f);
        }
        player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_status",
                state.tier, state.integrity, state.maxIntegrity)), true);
        return true;
    }

    private static List<BeaconCost> parseBeaconCosts(List<? extends String> specs) {
        if (specs == null) return List.of();
        Map<Item, Integer> merged = new LinkedHashMap<>();
        for (String raw : specs) {
            if (raw == null || raw.isBlank()) return List.of();
            String[] split = raw.trim().split("\\*", 2);
            ResourceLocation id = ResourceLocation.tryParse(split[0]);
            Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
            int count;
            try { count = split.length > 1 ? Integer.parseInt(split[1]) : 1; }
            catch (NumberFormatException ignored) { return List.of(); }
            if (item == null || item == Items.AIR || count <= 0) return List.of();
            merged.merge(item, count, Integer::sum);
        }
        List<BeaconCost> costs = new ArrayList<>();
        for (var entry : merged.entrySet()) costs.add(new BeaconCost(entry.getKey(), entry.getValue()));
        return costs;
    }

    private static ChestBlockEntity supply(ServerPlayer player, MatchData.BeaconState state, BlockPos beacon) {
        BlockPos pos = state.supplyChest;
        if (pos == null || beacon.distSqr(pos) > 16 || !player.level().hasChunkAt(pos)) return null;
        if (player.level().getBlockEntity(pos) instanceof ChestBlockEntity chest
                && chest.getPersistentData().contains("bcSupplyFor")
                && chest.getPersistentData().getLong("bcSupplyFor") == beacon.asLong()) return chest;
        return null;
    }

    public static void putBeaconDetails(CompoundTag tag, ServerPlayer player, MatchData match, String crew, BlockPos pos) {
        boolean nearby = pos != null && Str.dim(player.level()).equals(match.dim) && pos.closerToCenterThan(player.position(), 6);
        tag.putBoolean("nearBase", nearby);
        if (!nearby) return;
        MatchData.BeaconState state = beaconState(match, crew);
        ChestBlockEntity chest = supply(player, state, pos);
        tag.putBoolean("supply", chest != null);
        if (state.tier < 3) {
            var costs = parseBeaconCosts(state.tier == 1 ? Config.BEACON_TIER2_COST.get() : Config.BEACON_TIER3_COST.get());
            tag.put("upgradeCost", availableCosts(player, chest, costs));
            tag.putBoolean("canUpgrade", !costs.isEmpty() && hasBeaconCosts(player, chest, costs));
        }
        var repair = parseBeaconCosts(List.of(Config.BEACON_REPAIR_ITEM.get() + "*" + Config.BEACON_REPAIR_ITEM_COUNT.get()));
        tag.put("repairCost", availableCosts(player, chest, repair));
        tag.putBoolean("canRepair", !repair.isEmpty() && hasBeaconCosts(player, chest, repair) && state.integrity < state.maxIntegrity
                && player.level().getGameTime() >= state.lastDamageTick + Config.BEACON_REPAIR_COOLDOWN_SECONDS.get() * 20L);
    }

    private static net.minecraft.nbt.ListTag availableCosts(ServerPlayer player, ChestBlockEntity chest, List<BeaconCost> costs) {
        var rows = new net.minecraft.nbt.ListTag();
        for (BeaconCost cost : costs) {
            CompoundTag row = new CompoundTag();
            row.putString("item", cost.item().getDescriptionId());
            row.putInt("have", supplyCount(player, chest, cost.item()));
            row.putInt("need", cost.count());
            rows.add(row);
        }
        return rows;
    }

    private static int supplyCount(ServerPlayer player, ChestBlockEntity chest, Item item) {
        int found = 0;
        for (ItemStack stack : player.getInventory().items) if (stack.is(item)) found += stack.getCount();
        if (chest != null) found += chest.countItem(item);
        return found;
    }

    private static boolean hasBeaconCosts(ServerPlayer player, ChestBlockEntity chest, List<BeaconCost> costs) {
        if (player.getAbilities().instabuild) return true;
        return costs.stream().allMatch(c -> supplyCount(player, chest, c.item()) >= c.count());
    }

    private static void consumeBeaconCosts(ServerPlayer player, ChestBlockEntity chest, List<BeaconCost> costs) {
        if (player.getAbilities().instabuild) return;
        for (BeaconCost cost : costs) {
            int left = cost.count();
            if (chest != null) {
                for (int i = 0; i < chest.getContainerSize() && left > 0; i++) {
                    if (chest.getItem(i).is(cost.item())) left -= chest.removeItem(i, left).getCount();
                }
                chest.setChanged();
            }
            for (ItemStack stack : player.getInventory().items) {
                if (!stack.is(cost.item()) || left <= 0) continue;
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                left -= take;
            }
        }
        player.getInventory().setChanged();
    }

    private static String describeBeaconCosts(List<BeaconCost> costs) {
        if (costs.isEmpty()) return "config";
        List<String> parts = new ArrayList<>();
        for (BeaconCost cost : costs) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(cost.item());
            parts.add((id == null ? "?" : id.toString()) + "×" + cost.count());
        }
        return String.join(", ", parts);
    }

    public static void onBeaconHit(ServerPlayer attacker, BlockPos pos) {
        if (!attacker.serverLevel().getBlockState(pos).is(ModContent.BEACON.get())) return;
        MatchData match = MatchData.get(attacker.getServer());
        if (!match.active || !Str.dim(attacker.serverLevel()).equals(match.dim)) return;
        if (attacker.isSpectator() || match.permanentDead.contains(attacker.getUUID())
                || match.downedPlayers.containsKey(attacker.getUUID())) return;
        String ownerCrew = findBeaconOwner(match, pos);
        if (ownerCrew == null) return;
        String attackerCrew = match.playerCrew.getOrDefault(attacker.getUUID(), "");
        if (attackerCrew.isEmpty() || ownerCrew.equals(attackerCrew)) return;
        warnBeaconAttack(attacker.getServer(), match, attacker.serverLevel(), ownerCrew, pos, attacker.serverLevel().getGameTime());
    }

    private static void tickBeaconSecurity(MinecraftServer server, MatchData match, ServerLevel level, long now) {
        int radius = Config.BEACON_ALERT_RADIUS.get();
        Set<String> activeCrews = new HashSet<>();
        for (var entry : new ArrayList<>(match.teamBeacons.entrySet())) {
            String crew = entry.getKey();
            BlockPos beacon = entry.getValue();
            if (beacon == null) continue;
            activeCrews.add(crew);
            if (level.isLoaded(beacon) && !level.getBlockState(beacon).is(ModContent.BEACON.get())) {
                destroyBeacon(server, match, crew, null);
                continue;
            }
            Set<UUID> current = new HashSet<>();
            int crewRadius = radius + Math.max(0, beaconState(match, crew).tier - 1) * 5;
            if (crewRadius > 0) {
                double radiusSq = (double) crewRadius * crewRadius;
                for (ServerPlayer player : level.players()) {
                    if (player.isSpectator() || match.permanentDead.contains(player.getUUID()) || match.downedPlayers.containsKey(player.getUUID())) continue;
                    String playerCrew = match.playerCrew.getOrDefault(player.getUUID(), "");
                    if (playerCrew.isEmpty() || crew.equals(playerCrew)) continue;
                    if (player.distanceToSqr(Vec3.atCenterOf(beacon)) <= radiusSq) current.add(player.getUUID());
                }
            }
            Set<UUID> previous = BEACON_INTRUDERS.getOrDefault(crew, Set.of());
            boolean entered = current.stream().anyMatch(id -> !previous.contains(id));
            if (entered) {
                long cooldown = Config.BEACON_ALERT_COOLDOWN_SECONDS.get() * 20L;
                long last = BEACON_PROXIMITY_ALERT.getOrDefault(crew, Long.MIN_VALUE / 2);
                if (now - last >= cooldown) {
                    BEACON_PROXIMITY_ALERT.put(crew, now);
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        if (!crew.equals(match.playerCrew.getOrDefault(player.getUUID(), ""))) continue;
                        if (player instanceof DuelPlayer bot && bot.brain != null) bot.brain.alarm();
                        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_intruder", crewRadius)));
                        player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1.0f, 0.7f);
                    }
                }
            }
            BEACON_INTRUDERS.put(crew, current);
        }
        BEACON_INTRUDERS.keySet().removeIf(crew -> !activeCrews.contains(crew));
        BEACON_PROXIMITY_ALERT.keySet().removeIf(crew -> !activeCrews.contains(crew));
        BEACON_ALERT.keySet().removeIf(crew -> !activeCrews.contains(crew));
    }

    /** Своих предупреждаем сразу при первом ударе или близком взрыве. */
    private static void warnBeaconAttack(MinecraftServer server, MatchData match, ServerLevel level, String crew, BlockPos pos, long now) {
        Long last = BEACON_ALERT.get(crew);
        if (last != null && now - last < 100L) return;
        BEACON_ALERT.put(crew, now);
        level.playSound(null, pos, SoundEvents.RAID_HORN.value(), SoundSource.BLOCKS, 4.0f, 1.0f);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!crew.equals(match.playerCrew.getOrDefault(player.getUUID(), ""))) continue;
            if (player instanceof DuelPlayer bot && bot.brain != null) bot.brain.alarm();
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_under_attack")));
            if (player.serverLevel() != level || player.distanceToSqr(Vec3.atCenterOf(pos)) > 32.0 * 32.0) {
                player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1.0f, 1.0f);
            }
        }
    }

    private static boolean destroyBeacon(MinecraftServer server, MatchData match, String crew, ServerPlayer breaker) {
        if (crew == null || match.getBeacon(crew) == null) return false;
        String breakerCrew = breaker == null ? "" : match.playerCrew.getOrDefault(breaker.getUUID(), "");
        if (breaker != null && crew.equals(breakerCrew)) return false;
        MatchData.BeaconState state = beaconState(match, crew);
        state.integrity = 0;
        state.destroyed = true;
        match.setBeacon(crew, null);
        BEACON_INTRUDERS.remove(crew);
        for (UUID id : new ArrayList<>(match.downedPlayers.keySet())) {
            if (!crew.equals(match.playerCrew.getOrDefault(id, ""))) continue;
            ServerPlayer downed = server.getPlayerList().getPlayer(id);
            if (downed != null) killPermanently(downed, match, crew);
            else {
                match.permanentDead.add(id);
                match.clearDowned(id);
                REVIVE.remove(id);
                LAST_HIT.remove(id);
            }
        }
        checkTeamElimination(server, match, crew);
        if (breaker != null) {
            int pts = Config.SCORE_BEACON.get();
            if (pts > 0 && !breakerCrew.isEmpty()) {
                match.addScore(breakerCrew, pts);
                breaker.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_destroyed", pts, colored(server, crew))));
            }
            server.getPlayerList().broadcastSystemMessage(Msg.paint(Component.translatable(
                    "blackchannel.minigame.beacon_destroyed_announce", breaker.getGameProfile().getName(), colored(server, crew))), false);
        } else {
            server.getPlayerList().broadcastSystemMessage(Msg.paint(Component.translatable(
                    "blackchannel.minigame.beacon_destroyed_unknown", colored(server, crew))), false);
        }
        return true;
    }

    private static boolean damageBeacon(ServerLevel level, MatchData match, String crew, int amount, ServerPlayer attacker) {
        if (crew == null || amount <= 0 || match.getBeacon(crew) == null) return false;
        MatchData.BeaconState state = beaconState(match, crew);
        if (state.destroyed || state.integrity <= 0) return false;
        state.integrity = Math.max(0, state.integrity - amount);
        state.lastDamageTick = level.getGameTime();
        match.setDirty();
        BlockPos pos = match.getBeacon(crew);
        warnBeaconAttack(level.getServer(), match, level, crew, pos, level.getGameTime());
        level.destroyBlockProgress(-Math.abs(crew.hashCode()), pos,
                Mth.clamp(9 - (state.integrity * 9 / Math.max(1, state.maxIntegrity)), 0, 9));
        if (state.integrity > 0) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                if (crew.equals(match.playerCrew.getOrDefault(player.getUUID(), ""))) {
                    player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_damaged",
                            state.integrity, state.maxIntegrity)));
                }
            }
            return true;
        }
        level.destroyBlockProgress(-Math.abs(crew.hashCode()), pos, -1);
        level.removeBlock(pos, false);
        return destroyBeacon(level.getServer(), match, crew, attacker);
    }

    /** Взрыв деактивирует уничтоженную кровать; щит маяка в первые минуты блоки защищает. */
    public static void onExplode(net.minecraftforge.event.level.ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        MatchData match = MatchData.get(level.getServer());
        if (!match.active || !Str.dim(level).equals(match.dim)) return;
        Set<BlockPos> destroyedBeds = new HashSet<>();
        for (BlockPos pos : new ArrayList<>(event.getAffectedBlocks())) {
            BlockPos foot = canonicalBed(pos, level.getBlockState(pos));
            if (foot != null) destroyedBeds.add(foot);
        }
        ServerPlayer breaker = event.getExplosion().getIndirectSourceEntity() instanceof ServerPlayer player ? player : null;
        for (BlockPos foot : destroyedBeds) {
            String breakerCrew = breaker == null ? "" : match.playerCrew.getOrDefault(breaker.getUUID(), "");
            String enemyCrew = "";
            for (UUID owner : findBedOwners(level, match, foot)) {
                String ownerCrew = match.playerCrew.getOrDefault(owner, "");
                if (enemyCrew.isEmpty() && breaker != null && !breakerCrew.equals(ownerCrew)) enemyCrew = ownerCrew;
                match.setBed(owner, null);
            }
            if (breaker != null && !enemyCrew.isEmpty()) {
                int pts = Config.SCORE_BED.get();
                if (pts > 0) {
                    match.addScore(breakerCrew, pts);
                    breaker.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.bed_destroyed", pts)));
                }
                level.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                        Component.translatable("blackchannel.minigame.bed_destroyed_announce",
                                breaker.getGameProfile().getName(), colored(level.getServer(), enemyCrew))), false);
            }
        }
        long now = level.getGameTime();
        long shield = beaconShieldLeft(match, now);
        Vec3 center = event.getExplosion().getPosition();
        net.minecraft.world.entity.Entity direct = event.getExplosion().getDirectSourceEntity();
        boolean rocket = isBeaconRocket(direct);
        boolean freshRocket = rocket && direct != null
                && BEACON_ROCKET_HITS.getOrDefault(direct.getUUID(), Long.MIN_VALUE / 2) != now;
        if (freshRocket) BEACON_ROCKET_HITS.put(direct.getUUID(), now);
        for (var entry : new ArrayList<>(match.teamBeacons.entrySet())) {
            String crew = entry.getKey();
            BlockPos pos = entry.getValue();
            if (pos == null) continue;
            String breakerCrew = breaker == null ? "" : match.playerCrew.getOrDefault(breaker.getUUID(), "");
            boolean friendly = breaker != null && crew.equals(breakerCrew);
            boolean invalidPlayer = breaker != null && (breakerCrew.isEmpty() || breaker.isSpectator()
                    || match.permanentDead.contains(breaker.getUUID()) || match.downedPlayers.containsKey(breaker.getUUID()));
            boolean unauthorized = breaker == null || invalidPlayer;
            if (Vec3.atCenterOf(pos).distanceToSqr(center) <= 64.0 && !friendly && !invalidPlayer) {
                warnBeaconAttack(level.getServer(), match, level, crew, pos, now);
            }
            event.getAffectedBlocks().remove(pos);
            if (shield <= 0 && !friendly && !unauthorized && freshRocket
                    && Vec3.atCenterOf(pos).distanceToSqr(center) <= 64.0) {
                damageBeaconShell(level, pos);
                damageBeacon(level, match, crew, 1, breaker);
            }
        }
    }

    private static boolean isBeaconRocket(net.minecraft.world.entity.Entity entity) {
        if (entity == null) return false;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id == null) return false;
        String key = id.toString();
        for (String configured : Config.BEACON_ROCKET_ENTITIES.get()) {
            if (key.equals(configured == null ? "" : configured.trim())) return true;
        }
        return false;
    }

    private static void damageBeaconShell(ServerLevel level, BlockPos beacon) {
        List<BlockPos> shell = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos pos = beacon.offset(dx, dy, dz);
                    if (level.getBlockState(pos).is(Blocks.STONE_BRICKS)) shell.add(pos);
                }
            }
        }
        int count = Math.min(shell.size(), 2 + level.getRandom().nextInt(3));
        for (int i = 0; i < count; i++) {
            int pick = level.getRandom().nextInt(shell.size());
            level.removeBlock(shell.remove(pick), false);
        }
    }

    /** Аирдроп: открытый сундук с верхушкой лута в случайной точке карты, координаты видят все. */
    private static boolean dropAirdrop(MinecraftServer server, MatchData match, ServerLevel level) {
        RandomSource random = level.getRandom();
        int half = Math.max(32, match.size / 2 - 32);
        if (match.fieldRules && !match.finalActive && match.nextAirdropTick == match.matchStartTick + Config.AIRDROP_FIRST_MINUTE.get() * 1200L)
            half = Math.min(half, Math.max(16, match.size / 8));
        if (match.pendingAirdropColumn == null) {
            match.pendingAirdropColumn = new BlockPos(match.centerX + random.nextInt(half * 2 + 1) - half, 0,
                    match.centerZ + random.nextInt(half * 2 + 1) - half);
        }
        BlockPos column = match.pendingAirdropColumn;
        int status = chunkStatus(level, column.getX() >> 4, column.getZ() >> 4);
        if (status == CHUNK_WAIT) return false;
        match.pendingAirdropColumn = null;
        if (status == CHUNK_FAIL) return false;
        level.getChunkAt(column);
        BlockPos spot = loadedGround(level, column.getX(), column.getZ(), random);
        if (!chestFits(level, spot) || !match.inside(spot)) return false;
        level.setBlock(spot, Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.from2DDataValue(random.nextInt(4))), 3);
        if (!(level.getBlockEntity(spot) instanceof ChestBlockEntity chest)) return false;
        int airItems = Config.AIRDROP_ITEMS.get();
        boolean reward = LootDraw.rewardChest(Config.AIRDROP_CHANCE.get(), 1, random::nextInt) == 0;
        addStacks(chest, fieldLoot("airdrop", Config.CACHE_AIRDROP.get(), airItems, reward, random));
        chest.setCustomName(Component.translatable("block.blackchannel.field_cache"));
        chest.getPersistentData().putBoolean("bcLoot", true);
        chest.setChanged();
        match.cacheChests.add(spot.immutable());
        match.setDirty();
        Announcer.call(server, "airdrop", spot.getX(), spot.getY(), spot.getZ());
        if (server.getPlayerList().getPlayerByName(DuelPlayer.NAME) instanceof DuelPlayer bot && bot.brain != null)
            bot.brain.announcedDrop(spot);
        return true;
    }

    /** Одна база за тик: поставить маяк и высадить её игроков. */
    private static void deployStep(MinecraftServer server, MatchData match, ServerLevel level) {
        if (level.getGameTime() < nextDeployTick) return;
        PendingBase base = DEPLOY.get(0);
        int status = chunkStatus(level, base.x() >> 4, base.z() >> 4);
        if (status == CHUNK_WAIT) return;
        // Крайний случай (генерация не удалась за 10 с): догружаем одну базу синхронно,
        // иначе игроки останутся на старом месте
        long started = System.nanoTime();
        if (status == CHUNK_FAIL) level.getChunk(base.x() >> 4, base.z() >> 4);
        MatchData.PendingBase persisted = match.pendingBases.isEmpty() ? null : match.pendingBases.get(0);
        BlockPos feet;
        if (persisted != null && persisted.resolved) {
            feet = new BlockPos(persisted.resolvedX, persisted.resolvedY, persisted.resolvedZ);
        } else {
            RandomSource deploymentRandom = RandomSource.create(Mth.getSeed(base.x(), 0, base.z()));
            feet = dryGround(level, match, base.x(), base.z(), deploymentRandom);
            BlockPos existingBeacon = match.fieldRules ? null : existingDeploymentBeacon(level, feet);
            if (existingBeacon != null) feet = new BlockPos(existingBeacon.getX(), existingBeacon.getY() + 6, existingBeacon.getZ());
            if (persisted != null) {
                persisted.resolved = true;
                persisted.resolvedX = feet.getX();
                persisted.resolvedY = feet.getY();
                persisted.resolvedZ = feet.getZ();
                match.setDirty();
            }
        }
        // Старые сохранения продолжают очередь постройки бункеров.
        if (!match.fieldRules) {
            Bunker bunker = buildBunker(level, match, feet);
            level.setBlock(bunker.beacon(), ModContent.BEACON.get().defaultBlockState(), 3);
            match.setBeacon(base.crew(), bunker.beacon());
            MatchData.BeaconState beaconState = match.beaconState(base.crew());
            beaconState.tier = 1;
            beaconState.maxIntegrity = Config.BEACON_BASE_INTEGRITY.get();
            beaconState.integrity = beaconState.maxIntegrity;
            beaconState.lastDamageTick = 0L;
            beaconState.destroyed = false;
        }
        String anchorKey = base.crew().startsWith("solo:") ? base.crew() : "crew:" + base.crew();
        BlockPos anchorFeet = solidGround(level, feet, level.getRandom());
        match.anchors.put(anchorKey, MatchData.Drop.at(
                anchorFeet.getX(), anchorFeet.getY(), anchorFeet.getZ(), base.yaw()));
        if (match.fieldRules && (persisted == null || !persisted.starterPlaced)) {
            if (!placeStarterCache(level, match, anchorFeet)) {
                nextDeployTick = level.getGameTime() + DEPLOY_GAP_TICKS;
                return;
            }
            if (persisted != null) persisted.starterPlaced = true;
            match.starterCaches++;
            match.setDirty();
        }
        for (UUID id : base.players()) {
            BlockPos spot = solidGround(level, feet, level.getRandom());
            match.drops.put(id, MatchData.Drop.at(spot.getX(), spot.getY(), spot.getZ(), base.yaw()));
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) continue;
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            resetWoundPose(player);
            place(player, level, spot, base.yaw());
            kit(player, match);
            player.sendSystemMessage(Msg.paint(Component.translatable(match.fieldRules ? "bc.base.found_hint" : "blackchannel.minigame.bunker_hint")));
        }
        match.setDirty();
        DEPLOY.remove(0);
        if (!match.pendingBases.isEmpty()) match.pendingBases.remove(0);
        match.setDirty();
        nextDeployTick = level.getGameTime() + DEPLOY_GAP_TICKS;
        logStep("base " + base.crew() + " at " + feet.toShortString(), started);
        if (DEPLOY.isEmpty() && borderPending) {
            long now = level.getGameTime();
            // Базы могли съехать к суше на сотни блоков. Пересчитываем план уже по их
            // фактическим якорям, пока ни один схрон ещё не успел появиться.
            prepareCaches(level, match);
            match.matchStartTick = now;
            match.pvpFreeUntil = now + Config.PVP_FREE_SECONDS.get() * 20L;
            match.nextAirdropTick = Config.AIRDROP_ENABLED.get()
                    ? now + Config.AIRDROP_FIRST_MINUTE.get() * 1200L : 0L;
            scheduleDeadlines(match, now);
            match.nextEventTick = 0L;
            match.setDirty();
            borderPending = false;
            applyBorder(level, match, true);
            BlackChannelMod.LOGGER.info("BlackChannel: all bases deployed, border applied");
        }
    }

    private static BlockPos existingDeploymentBeacon(ServerLevel level, BlockPos surface) {
        for (int dy = -10; dy <= 1; dy++) {
            BlockPos pos = surface.offset(0, dy, 0);
            if (level.getBlockState(pos).is(ModContent.BEACON.get())) return pos;
        }
        return null;
    }

    /** Пишем в лог только заметные по времени шаги: по нему видно, что именно тормозит. */
    private static void logStep(String what, long startedNanos) {
        long ms = (System.nanoTime() - startedNanos) / 1_000_000L;
        if (ms >= 50L) BlackChannelMod.LOGGER.warn("BlackChannel: {} took {} ms", what, ms);
    }

    /**
     * Сухая площадка для базы. Бункер в океане — это утонувшие игроки и залитый зал,
     * поэтому точку проверяем жёстко: земля выше уровня моря, не океан и не река,
     * вокруг вода и лавы нет, перепадов высоты нет. Поиск идёт кольцами до 256 блоков,
     * а не «где-то рядом»: лучше база в стороне, чем база на дне.
     */
    private static BlockPos dryGround(ServerLevel level, MatchData match, int x, int z, RandomSource random) {
        BlockPos fallback = null;
        int fallbackY = Integer.MIN_VALUE;
        int loads = 0;
        for (int radius = 0; radius <= 256; radius = radius == 0 ? 8 : radius + 8) {
            int attempts = radius == 0 ? 1 : 4;
            for (int attempt = 0; attempt < attempts; attempt++) {
                int sx = radius == 0 ? x : x + random.nextInt(radius * 2 + 1) - radius;
                int sz = radius == 0 ? z : z + random.nextInt(radius * 2 + 1) - radius;
                if (match.fieldRules && !match.inside(new BlockPos(sx, 0, sz))) continue;
                if (level.getChunkSource().getChunkNow(sx >> 4, sz >> 4) == null) {
                    // Не больше 16 синхронных загрузок на базу, дальше только готовые чанки
                    if (loads >= 16) continue;
                    loads++;
                    level.getChunk(sx >> 4, sz >> 4);
                }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                BlockPos feet = new BlockPos(sx, y, sz);
                if (!standable(level, feet)) continue;
                if (match.fieldRules) return feet;
                if (y > fallbackY) {
                    fallback = feet;
                    fallbackY = y;
                }
                if (!onLand(level, feet)) continue;
                if (!dryArea(level, feet)) continue;
                if (radius > 0) BlackChannelMod.LOGGER.info(
                        "BlackChannel: база съехала на {} блоков на сушу {}", radius, feet.toShortString());
                return feet;
            }
        }
        if (fallback != null) {
            BlackChannelMod.LOGGER.warn("BlackChannel: сухой площадки рядом с {} {} нет, база ставится на самое высокое место {}",
                    x, z, fallback.toShortString());
            return fallback;
        }
        BlackChannelMod.LOGGER.warn("BlackChannel: рядом с {} {} вообще нет твёрдой земли, база ставится как есть", x, z);
        if (match.fieldRules) {
            int[] column = clamp(match, x, z, 3);
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    new BlockPos(column[0], 0, column[1]));
            int y = Math.max(level.getMinBuildHeight() + 1, top.getY());
            BlockPos deck = new BlockPos(column[0], y, column[1]);
            for (BlockPos pos : BlockPos.betweenClosed(deck.offset(-1, 0, -1), deck.offset(1, 0, 1))) {
                if (level.getBlockState(pos).canBeReplaced()) level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 3);
            }
            return deck.above();
        }
        return loadedGround(level, x, z, random);
    }

    /** Земля, а не вода: выше уровня моря, не океан и не река, под ногами твердь. */
    private static boolean onLand(ServerLevel level, BlockPos feet) {
        if (feet.getY() <= level.getSeaLevel() + 1) return false;
        if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(feet.below()).isEmpty()) return false;
        String biome = level.getBiome(feet).unwrapKey()
                .map(key -> key.location().getPath()).orElse("");
        return !biome.contains("ocean") && !biome.contains("river") && !biome.contains("deep");
    }

    /** Площадка 7×7 без воды и лавы: бункер занимает как раз столько места. */
    private static boolean dryArea(ServerLevel level, BlockPos feet) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int x = feet.getX() + dx;
                int z = feet.getZ() + dz;
                if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return false;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos column = new BlockPos(x, y, z);
                if (!level.getFluidState(column).isEmpty()) return false;
                if (!level.getFluidState(column.below()).isEmpty()) return false;
                if (!level.getFluidState(column.above()).isEmpty()) return false;
                // Резкие перепады высоты тоже не годятся: бункер упрётся в воздух или в воду
                if (Math.abs(y - feet.getY()) > 3) return false;
            }
        }
        return true;
    }

    /** Точка высадки игрока: рядом с базой, но обязательно на твёрдой земле. */
    private static BlockPos solidGround(ServerLevel level, BlockPos base, RandomSource random) {
        for (int attempt = 0; attempt < 24; attempt++) {
            int sx = base.getX() + (attempt == 0 ? 0 : random.nextInt(9) - 4);
            int sz = base.getZ() + (attempt == 0 ? 0 : random.nextInt(9) - 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            BlockPos feet = new BlockPos(sx, y, sz);
            if (standable(level, feet)) return feet;
        }
        return base;
    }

    /** Земля в уже загруженном чанке: перебираем точки, не выходя за загруженные чанки. */
    private static BlockPos loadedGround(ServerLevel level, int x, int z, RandomSource random) {
        BlockPos fallback = null;
        for (int attempt = 0; attempt < 16; attempt++) {
            int sx = x + (attempt == 0 ? 0 : random.nextInt(13) - 6);
            int sz = z + (attempt == 0 ? 0 : random.nextInt(13) - 6);
            if (level.getChunkSource().getChunkNow(sx >> 4, sz >> 4) == null) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            BlockPos feet = new BlockPos(sx, y, sz);
            if (fallback == null) fallback = feet;
            if (standableHere(level, feet)) return feet;
        }
        if (fallback != null) return fallback;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    public static void onServerStarted(MinecraftServer server) {
        MatchData match = MatchData.get(server);
        if (!match.active) {
            removeTeamNametags(server);
            return;
        }
        applyTeamNametags(server, match);
        if (match.playerModeVersion < 1) {
            for (UUID id : match.playerCrew.keySet()) {
                match.playerModes.putIfAbsent(id, net.minecraft.world.level.GameType.SURVIVAL.getId());
            }
            match.playerModeVersion = 1;
            match.setDirty();
        }
        ServerLevel level = Ops.levelOf(server, match.dim);
        if (level == null) return;
        restoreDeployment(match, level);
        if (DEPLOY.isEmpty()) {
            applyBorder(level, match, false);
            if (match.fieldRules && match.finalActive) finalBorder(level, match);
        }
        else borderPending = true;
        applyKeep(level, match, false);
        Towers.migrateTerminals(level, match);
    }

    private static void restoreDeployment(MatchData match, ServerLevel level) {
        DEPLOY.clear();
        if (match.pendingBases.isEmpty() && match.schemaVersion < 2 && match.active
                && match.teamBeacons.isEmpty() && !match.towersPlaced
                && level.getGameTime() - match.matchStartTick < 1200L) {
            Set<String> crews = new LinkedHashSet<>(match.playerCrew.values());
            for (String crew : crews) {
                String key = crew.startsWith("solo:") ? crew : "crew:" + crew;
                MatchData.Drop anchor = match.anchors.get(key);
                if (anchor == null) continue;
                List<UUID> members = new ArrayList<>();
                for (var entry : match.playerCrew.entrySet()) if (crew.equals(entry.getValue())) members.add(entry.getKey());
                int bx = (anchor.x & ~15) + 5;
                int bz = (anchor.z & ~15) + 5;
                match.pendingBases.add(new MatchData.PendingBase(crew, bx, bz, anchor.yaw, members));
            }
        }
        for (MatchData.PendingBase base : match.pendingBases) {
            DEPLOY.add(new PendingBase(base.crew, base.x, base.z, base.yaw, new ArrayList<>(base.players)));
        }
        match.schemaVersion = 2;
        if (!DEPLOY.isEmpty()) {
            nextDeployTick = level.getGameTime();
            resetChunkWait();
        }
        match.setDirty();
    }

    /** Загрузка чанка: только запоминаем контейнеры, мир здесь менять нельзя. */
    public static void onChunk(ServerLevel level, LevelChunk chunk) {
        MatchData match = MatchData.get(level.getServer());
        if (!match.active || !Str.dim(level).equals(match.dim)) return;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (!(be instanceof RandomizableContainerBlockEntity box)) continue;
            if (!isContainer(be.getBlockState().getBlock())) continue;
            if (!match.inside(be.getBlockPos())) continue;
            if (be.getPersistentData().getBoolean("bcLoot")) continue;
            String pool = be.getPersistentData().getString("bcLootPool");
            if (pool.equals("tower")) {
                queueTowerLoot(be.getBlockPos());
            } else if (pool.startsWith("poi_")) {
                queuePoiLoot(be.getBlockPos(), pool.substring(4));
            } else {
                // Только ещё не раскрытая loot table отличает сундук структуры от
                // поставленного игроком контейнера. Последний не трогаем вообще.
                CompoundTag saved = box.saveWithoutMetadata();
                if (!saved.contains("LootTable", Tag.TAG_STRING)) continue;
                if (LOOT_QUEUE.size() >= LOOT_QUEUE_LIMIT) return;
                LOOT_QUEUE.add(be.getBlockPos().immutable());
            }
        }
    }

    /** Разбор очереди сундуков: несколько штук за тик, уже в нормальном контексте тика. */
    /** Поставить сундук в очередь на лут: его наполнят по чуть-чуть, без лага. */
    /** Сундук вышки: тематический пул связи, наблюдения, дронов и РЭБ. */
    public static void queueTowerLoot(BlockPos pos) {
        if (pos == null || TOWER_LOOT_QUEUE.size() >= LOOT_QUEUE_LIMIT) return;
        TOWER_LOOT_QUEUE.add(pos.immutable());
    }

    private static void enterFinal(MinecraftServer server, MatchData match) {
        if (match.finalActive) return;
        match.finalActive = true;
        ServerLevel arena = Ops.levelOf(server, match.dim);
        if (match.fieldRules && arena != null) finalBorder(arena, match);
        match.phase = 3;
        match.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.final_start", Config.FINAL_DURATION_MINUTES.get())));
            player.playNotifySound(net.minecraft.sounds.SoundEvents.RAID_HORN.value(), net.minecraft.sounds.SoundSource.MASTER, 1.0f, 1.0f);
        }
        // В финале раненые не ждут возрождения: их смерть становится окончательной.
        for (UUID id : new ArrayList<>(match.downedPlayers.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            match.permanentDead.add(id);
            match.clearDowned(id);
            REVIVE.remove(id);
            LAST_HIT.remove(id);
            if (player != null) {
                clearDownedPose(player);
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.permanent_dead")));
            }
            checkTeamElimination(server, match, match.playerCrew.getOrDefault(id, ""));
        }
        match.setDirty();
    }

    public static void queuePoiLoot(BlockPos pos, String type) {
        if (pos == null || type == null || type.isBlank() || POI_LOOT_QUEUE.size() >= LOOT_QUEUE_LIMIT) return;
        POI_LOOT_QUEUE.add(new PoiLootJob(pos.immutable(), type));
    }

    public static void queueLoot(BlockPos pos) {
        if (pos == null) return;
        if (LOOT_QUEUE.size() >= LOOT_QUEUE_LIMIT) return;
        LOOT_QUEUE.add(pos);
    }

    private static void lootStep(MatchData match, ServerLevel level) {
        for (int i = 0; i < LOOT_PER_TICK
                && (!TOWER_LOOT_QUEUE.isEmpty() || !POI_LOOT_QUEUE.isEmpty() || !LOOT_QUEUE.isEmpty()); i++) {
            boolean tower = !TOWER_LOOT_QUEUE.isEmpty();
            PoiLootJob poi = !tower && !POI_LOOT_QUEUE.isEmpty() ? POI_LOOT_QUEUE.poll() : null;
            BlockPos pos = tower ? TOWER_LOOT_QUEUE.poll() : (poi != null ? poi.pos() : LOOT_QUEUE.poll());
            if (pos == null) continue;
            if (!level.isLoaded(pos)) continue;
            if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box)) continue;
            if (!isContainer(box.getBlockState().getBlock())) continue;
            try {
                if (tower) injectLoot(level, match, box, Config.CACHE_TOWER.get(), Config.TOWER_LOOT_ROLLS.get());
                else if (poi != null) injectLoot(level, match, box, poiPool(poi.type()), Config.POI_LOOT_ROLLS.get());
                else injectLoot(level, match, box, Config.CACHE_DUNGEON.get(), 3 + level.getRandom().nextInt(3));
            } catch (RuntimeException e) {
                BlackChannelMod.LOGGER.warn("field chest skip at {}: {}", pos, e.toString());
            }
        }
    }

    private static List<? extends String> poiPool(String type) {
        return switch (type == null ? "" : type) {
            case "gas" -> Config.POI_GAS.get();
            case "warehouse" -> Config.POI_WAREHOUSE.get();
            case "mine" -> Config.POI_MINE.get();
            case "power" -> Config.POI_POWER.get();
            default -> List.of();
        };
    }

    /** Что остаётся у игрока после смерти: оружие, броня, инструменты, терминалы. Остальное падает. */
    private static void dropConsumables(ServerPlayer player, MatchData match) {
        if (!match.fieldRules && !Config.DEATH_DROP_CONSUMABLES.get()) return;
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (match.fieldRules) {
                if (i < 9 || i >= inv.items.size() && i < inv.items.size() + inv.armor.size()) continue;
            } else if (keepsOnDeath(stack)) continue;
            ItemStack copy = stack.copy();
            inv.setItem(i, ItemStack.EMPTY);
            dropDeathStack(player, copy);
        }
        for (ItemStack ammo : Bridges.drainSuperbWarfareAmmo(player)) dropDeathStack(player, ammo);
        inv.setChanged();
    }

    private static void dropDeathStack(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        net.minecraft.world.entity.item.ItemEntity dropped = player.drop(stack, true, false);
        if (dropped != null) dropped.setPickUpDelay(Config.DOWNED_DURATION_TICKS.get() + 20);
    }

    private static boolean keepsOnDeath(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof net.minecraft.world.item.ArmorItem) return true;
        if (item instanceof net.minecraft.world.item.TieredItem) return true;
        if (item instanceof net.minecraft.world.item.ProjectileWeaponItem) return true;
        if (item instanceof net.minecraft.world.item.TridentItem) return true;
        if (item instanceof net.minecraft.world.item.ElytraItem) return true;
        if (item instanceof net.minecraft.world.item.ShieldItem) return true;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        if (id == null) return false;
        for (String configured : Config.DEATH_KEEP_ITEMS.get()) {
            if (id.toString().equals(configured == null ? "" : configured.trim())) return true;
        }
        for (String configured : Config.DEATH_KEEP_TAGS.get()) {
            ResourceLocation tagId = ResourceLocation.tryParse(configured);
            if (tagId != null && stack.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, tagId))) return true;
        }
        for (Class<?> type = item.getClass(); type != null; type = type.getSuperclass()) {
            String name = type.getSimpleName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("gunitem") || name.contains("weaponitem") || name.contains("launcheritem")) return true;
        }
        return false;
    }

    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || victim.level().isClientSide()) return;
        MatchData match = MatchData.get(victim.getServer());
        if (!match.active || !match.playerCrew.containsKey(victim.getUUID()) || !Str.dim(victim.level()).equals(match.dim)) return;
        // Если уже downed — просто игнорим (должен быть неуязвим)
        if (match.downedPlayers.containsKey(victim.getUUID())) {
            event.setCanceled(true);
            return;
        }
        if (match.permanentDead.contains(victim.getUUID())) {
            event.setCanceled(true);
            return;
        }
        String crew = match.playerCrew.getOrDefault(victim.getUUID(), "");
        dropConsumables(victim, match);
        // Определяем killer: прямой убийца или тот, кто последним бил (падение, лава, добивание)
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer sp && sp != victim ? sp : null;
        if (killer == null) killer = lastAttacker(victim, match);
        if (killer != null) awardKill(killer, victim, match);
        match.stats(victim.getUUID()).deaths++;

        ServerLevel level = Ops.levelOf(victim.getServer(), match.dim);
        BlockPos respawn = null;
        String kind = "";
        if (!match.finalActive) {
            // Кровать — точка возврата только пока цел маяк отряда
            BlockPos beaconPos = match.getBeacon(crew);
            boolean beaconUp = beaconValid(level, match, beaconPos);
            BlockPos bedPos = activeBed(level, match, victim.getUUID());
            if (beaconUp) {
                if (bedValid(level, match, bedPos)) {
                    respawn = bedPos;
                    kind = "bed";
                } else if (beaconPos != null) {
                    respawn = beaconPos;
                    kind = "beacon";
                }
            } else if (landingRespawn(match, crew, victim.level().getGameTime())) {
                MatchData.Drop drop = match.drops.get(victim.getUUID());
                if (drop != null) {
                    respawn = new BlockPos(drop.x, drop.y, drop.z);
                    kind = "landing";
                }
            } else if (bedPos != null) {
                victim.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.bed_needs_beacon")));
            }
        }
        if (respawn == null || kind.isEmpty()) {
            killPermanently(victim, match, crew);
            match.setDirty();
            event.setCanceled(true);
            return;
        }
        int downedTicks = Config.DOWNED_DURATION_TICKS.get();
        MatchData.DownedState ds = new MatchData.DownedState();
        ds.downedAtTick = victim.level().getGameTime();
        ds.pos = victim.blockPosition();
        ds.x = victim.getX();
        ds.y = victim.getY();
        ds.z = victim.getZ();
        ds.yaw = victim.getYRot();
        ds.dim = Str.dim(victim.level());
        ds.respawnPos = respawn;
        ds.respawnKind = kind;
        if (killer != null) {
            NetData.Profile kp = NetData.get(killer).profile(killer.getUUID());
            ds.killerHandle = kp.handle == null ? "" : kp.handle;
            ds.killerCrew = match.playerCrew.getOrDefault(killer.getUUID(), "");
        }
        match.down(victim.getUUID(), ds);
        victim.setHealth(victim.getMaxHealth());
        victim.setDeltaMovement(Vec3.ZERO);
        // Лежит пластом. Поза сна без кровати клиент не поворачивает (модель остаётся стоять),
        // а поза плавания как раз кладёт модель на землю.
        victim.setForcedPose(Pose.SWIMMING);
        victim.setPose(Pose.SWIMMING);
        victim.setSwimming(true);
        ModNetwork.wound(victim, true);
        victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, downedTicks + 40, 1, false, false));
        victim.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.downed_seconds",
                downedTicks / 20,
                Component.translatable(kind.equals("landing") ? "bc.base.landing" : kind.equals("bed") ? "blackchannel.minigame.respawn_bed" : "blackchannel.minigame.respawn_beacon"))));
        victim.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                Component.translatable("blackchannel.minigame.downed_announce",
                        victim.getGameProfile().getName(), downedTicks / 20)), false);
        match.setDirty();
        event.setCanceled(true);
    }

    private static BlockPos canonicalBed(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return null;
        if (!level.isLoaded(pos)) level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return canonicalBed(pos, level.getBlockState(pos));
    }

    private static BlockPos canonicalBed(BlockPos pos, BlockState state) {
        if (pos == null || state == null || !(state.getBlock() instanceof BedBlock)) return null;
        Direction facing = state.getValue(BedBlock.FACING);
        return state.getValue(BedBlock.PART) == BedPart.HEAD ? pos.relative(facing.getOpposite()) : pos;
    }

    private static boolean bedPairValid(ServerLevel level, MatchData match, BlockPos foot) {
        if (level == null || foot == null || !match.inside(foot)) return false;
        if (!level.isLoaded(foot)) level.getChunk(foot.getX() >> 4, foot.getZ() >> 4);
        BlockState footState = level.getBlockState(foot);
        if (!(footState.getBlock() instanceof BedBlock) || footState.getValue(BedBlock.PART) != BedPart.FOOT) return false;
        Direction facing = footState.getValue(BedBlock.FACING);
        BlockPos head = foot.relative(facing);
        if (!match.inside(head)) return false;
        if (!level.isLoaded(head)) level.getChunk(head.getX() >> 4, head.getZ() >> 4);
        BlockState headState = level.getBlockState(head);
        return headState.getBlock() == footState.getBlock()
                && headState.getValue(BedBlock.PART) == BedPart.HEAD
                && headState.getValue(BedBlock.FACING) == facing;
    }

    private static BlockPos activeBed(ServerLevel level, MatchData match, UUID player) {
        BlockPos saved = match.getBed(player);
        BlockPos foot = canonicalBed(level, saved);
        if (!bedPairValid(level, match, foot)) return null;
        if (!foot.equals(saved)) match.setBed(player, foot);
        return foot;
    }

    private static boolean bedValid(ServerLevel level, MatchData match, BlockPos pos) {
        BlockPos foot = canonicalBed(level, pos);
        return bedPairValid(level, match, foot);
    }

    private static boolean beaconValid(ServerLevel level, MatchData match, BlockPos pos) {
        if (level == null || pos == null) return false;
        if (!match.inside(pos)) return false;
        if (!level.isLoaded(pos)) level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return level.getBlockState(pos).getBlock() == ModContent.BEACON.get();
    }

    private static void killPermanently(ServerPlayer player, MatchData match, String crew) {
        NetData.Profile wallet = NetData.get(player).profile(player.getUUID());
        int loss = Math.max(0, Config.DEATH_CRYPTO_LOSS_PERCENT.get());
        if (loss > 0 && wallet.crypto > 0) {
            wallet.crypto -= wallet.crypto * loss / 100;
        }
        match.permanentDead.add(player.getUUID());
        match.clearDowned(player.getUUID());
        REVIVE.remove(player.getUUID());
        LAST_HIT.remove(player.getUUID());
        player.setHealth(player.getMaxHealth());
        clearDownedPose(player);
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.permanent_dead")));
        player.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                Component.translatable("blackchannel.minigame.permanent_dead_announce", player.getGameProfile().getName())), false);
        checkTeamElimination(player.getServer(), match, crew);
    }

    /** Возврат на кровать или маяк после ранения. */
    static final int LANDING_GRACE = 10 * 60 * 20;

    static boolean landingRespawn(MatchData match, String crew, long now) {
        return match.fieldRules && !match.finalActive && !match.beaconState(crew).destroyed
                && match.getBeacon(crew) == null && now < match.matchStartTick + LANDING_GRACE;
    }

    private static void respawnTo(ServerPlayer player, MatchData match, MatchData.DownedState ds) {
        ServerLevel level = Ops.levelOf(player.getServer(), match.dim);
        clearDownedPose(player);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0f);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos pos = ds == null ? null : ds.respawnPos;
        String kind = ds == null || ds.respawnKind == null ? "" : ds.respawnKind;
        if (pos != null && level != null) {
            if (!kind.equals("bed") || !placeAtBed(player, level, pos, 100L)) {
                BlockPos feet = findSafe(level, pos.getX(), pos.getZ(), player.getRandom());
                place(player, level, feet, player.getYRot());
                protect(player, level.getGameTime() + 100L);
            }
        } else {
            assign(player, match, true);
            protect(player, player.serverLevel().getGameTime() + 100L);
        }
        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.respawned",
                Component.translatable(kind.equals("landing") ? "bc.base.landing" : kind.equals("beacon") ? "blackchannel.minigame.respawn_beacon" : "blackchannel.minigame.respawn_bed"))));
    }

    private static void awardKill(ServerPlayer killer, ServerPlayer victim, MatchData match) {
        String killerCrew = match.playerCrew.getOrDefault(killer.getUUID(), "");
        String victimCrew = match.playerCrew.getOrDefault(victim.getUUID(), "");
        if (killerCrew.isEmpty() || killerCrew.equals(victimCrew)) return;
        match.stats(killer.getUUID()).kills++;
        int pts = Config.SCORE_KILL.get();
        if (pts > 0) {
            match.addScore(killerCrew, pts);
            killer.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.score_kill", pts)));
        }
        Contracts.progress(killer.getServer(), match, killerCrew, dev.blackchannel.data.Contract.KILL, 1);
    }

    /** Команда выбывает, когда все её игроки погибли окончательно. */
    private static void checkTeamElimination(MinecraftServer server, MatchData match, String crew) {
        if (crew == null || crew.isEmpty()) return;
        if (!match.playerCrew.containsValue(crew)) return;
        if (match.teamAlive(crew)) return;
        if (match.eliminatedTeams.add(crew)) Announcer.call(server, "team_out", teamName(server, crew));
    }

    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        MatchData match = MatchData.get(victim.getServer());
        if (!match.active) {
            if (event.getSource().getEntity() instanceof ServerPlayer other && other != victim) Ops.learnHit(victim, other);
            return;
        }
        if (!match.playerCrew.containsKey(victim.getUUID()) || !Str.dim(victim.level()).equals(match.dim)) return;
        // Раненый и погибший не получают урон вообще
        if (match.downedPlayers.containsKey(victim.getUUID()) || match.permanentDead.contains(victim.getUUID())) {
            event.setCanceled(true);
            return;
        }
        long now = victim.serverLevel().getGameTime();
        ServerPlayer attacker = attackerOf(event.getSource(), victim);
        // Урон не от игрока (мобы, падение, огонь, лава) проходит всегда
        if (attacker == null) return;
        // Своих не бьём ничем: ни мечом, ни стрелой, ни взрывом
        if (allies(match, attacker, victim)) {
            event.setCanceled(true);
            warnAlly(attacker, now);
            return;
        }
        // Отсутствие PvP в начале матча: игрок по игроку не проходит вообще
        if (pvpBlocked(match, now)) {
            event.setCanceled(true);
            return;
        }
        LAST_HIT.put(victim.getUUID(), new LastHit(attacker.getUUID(), now));
        boolean wall = shielded(victim) || shielded(attacker);
        if (shielded(attacker)) PROTECT.remove(attacker.getUUID());
        if (wall) {
            event.setCanceled(true);
            return;
        }
        Ops.learnHit(victim, attacker);
    }

    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        MatchData match = MatchData.get(player.getServer());
        if (!match.active) return;
        MatchData.DownedState ds = match.getDowned(player.getUUID());
        if (ds == null) return;
        if (ds.dim != null && !ds.dim.equals(Str.dim(player.level()))) {
            ServerLevel downedLevel = Ops.levelOf(player.getServer(), ds.dim);
            if (downedLevel != null) player.teleportTo(downedLevel, ds.x, ds.y, ds.z, ds.yaw, 0f);
            return;
        }
        // Раненый лежит: ни ходить, ни прыгать, ни взаимодействовать
        freezeDowned(player, ds);
        long now = player.level().getGameTime();
        ServerLevel matchLevel = Ops.levelOf(player.getServer(), match.dim);
        // Маяк отряда — общий якорь: сломали его, и кровать тоже перестаёт держать игрока
        boolean beaconUp = beaconValid(matchLevel, match, match.getBeacon(match.playerCrew.getOrDefault(player.getUUID(), "")));
        boolean bedRespawn = "bed".equals(ds.respawnKind);
        BlockPos currentBed = bedRespawn ? activeBed(matchLevel, match, player.getUUID()) : null;
        if (bedRespawn && currentBed != null && !currentBed.equals(ds.respawnPos)) {
            ds.respawnPos = currentBed;
            match.setDirty();
        }
        boolean pointOk = "landing".equals(ds.respawnKind) ? !match.beaconState(match.playerCrew.get(player.getUUID())).destroyed : beaconUp && (bedRespawn
                ? currentBed != null
                : beaconValid(matchLevel, match, ds.respawnPos));
        // Точка возрождения пропала — погибает окончательно
        if (!pointOk) {
            REVIVE.remove(player.getUUID());
            killPermanently(player, match, match.playerCrew.getOrDefault(player.getUUID(), ""));
            match.setDirty();
            return;
        }
        long duration = Config.DOWNED_DURATION_TICKS.get();
        if (now >= ds.downedAtTick + duration) {
            REVIVE.remove(player.getUUID());
            match.clearDowned(player.getUUID());
            respawnTo(player, match, ds);
            match.setDirty();
            return;
        }
        // Проверяем воскрешение тиммейтом (REVIVE map)
        ReviveAttempt attempt = REVIVE.get(player.getUUID());
        if (attempt != null) {
            ServerPlayer doctor = player.getServer().getPlayerList().getPlayer(attempt.doctor());
            String patientCrew = match.playerCrew.getOrDefault(player.getUUID(), "");
            boolean valid = doctor != null && doctor.serverLevel() == player.serverLevel()
                    && !doctor.isDeadOrDying() && !doctor.isSpectator() && !isDowned(doctor)
                    && !match.permanentDead.contains(doctor.getUUID()) && doctor.hasLineOfSight(player)
                    && patientCrew.equals(match.playerCrew.getOrDefault(doctor.getUUID(), ""))
                    && doctor.distanceToSqr(player) <= 4.0;
            if (!valid) {
                REVIVE.remove(player.getUUID());
                return;
            }
        }
        if (attempt != null && now >= attempt.until()) {
            REVIVE.remove(player.getUUID());
            match.clearDowned(player.getUUID());
            // Встаёт там, где лежал, без переноса на базу
            reviveInPlace(player, false);
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.revived")));
            player.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                    Component.translatable("blackchannel.minigame.revived_announce", player.getGameProfile().getName())), false);
            match.setDirty();
        }
    }

    /** Лежит на месте, не двигается и не взаимодействует с миром. */
    private static void freezeDowned(ServerPlayer player, MatchData.DownedState ds) {
        if (player.getForcedPose() != Pose.SWIMMING) player.setForcedPose(Pose.SWIMMING);
        if (player.getPose() != Pose.SWIMMING) player.setPose(Pose.SWIMMING);
        player.setSwimming(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.setSprinting(false);
        player.noPhysics = false;
        if (ds.pos == null || ds.dim == null || !ds.dim.equals(Str.dim(player.level()))) return;
        double dx = player.getX() - ds.x;
        double dz = player.getZ() - ds.z;
        double dy = player.getY() - ds.y;
        if (dx * dx + dz * dz > 0.0016D || Math.abs(dy) > 0.5D) {
            player.teleportTo(player.serverLevel(), ds.x, ds.y, ds.z, ds.yaw, 0f);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0f;
        }
    }

    /** Воскрешение другом: встаёт на том же месте. */
    private static void reviveInPlace(ServerPlayer player, boolean fullHealth) {
        clearDownedPose(player);
        player.setHealth(fullHealth ? player.getMaxHealth() : 1.0f);
        if (fullHealth) {
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(5.0f);
        }
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setDeltaMovement(Vec3.ZERO);
        protect(player, player.level().getGameTime() + 100L);
    }

    private static void resetWoundPose(ServerPlayer player) {
        ModNetwork.wound(player, false);
        player.setForcedPose(null);
        player.setPose(Pose.STANDING);
        player.setSwimming(false);
    }

    private static void clearDownedPose(ServerPlayer player) {
        resetWoundPose(player);
        player.noPhysics = false;
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.INVISIBILITY);
    }

    /**
     * Разряд дефибриллятора. Свой — поднимает себя прямо там, где лежит.
     * Тиммейта — мгновенно, без пяти секунд стояния рядом.
     */
    public static boolean defib(ServerPlayer patient, ServerPlayer doctor) {
        MatchData match = MatchData.get(patient.getServer());
        if (match == null || !match.active) return false;
        if (!match.downedPlayers.containsKey(patient.getUUID())) return false;
        if (doctor == null || doctor.isDeadOrDying() || doctor.serverLevel() != patient.serverLevel()) return false;
        if (match.finalActive) return false;
        MatchData.DownedState state = match.getDowned(patient.getUUID());
        if (state == null || patient.level().getGameTime() >= state.downedAtTick + Config.DOWNED_DURATION_TICKS.get()) return false;
        if (doctor != patient) {
            if (isDowned(doctor) || doctor.isSpectator() || match.permanentDead.contains(doctor.getUUID())) return false;
            String patientCrew = match.playerCrew.getOrDefault(patient.getUUID(), "");
            String doctorCrew = match.playerCrew.getOrDefault(doctor.getUUID(), "");
            if (patientCrew.isEmpty() || !patientCrew.equals(doctorCrew)
                    || doctor.distanceToSqr(patient) > 9.0 || !doctor.hasLineOfSight(patient)) return false;
        }
        if (!consumeHeldDefib(doctor)) return false;
        REVIVE.remove(patient.getUUID());
        match.clearDowned(patient.getUUID());
        reviveInPlace(patient, true);
        patient.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.defib_target",
                doctor.getGameProfile().getName())));
        doctor.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.defib_used",
                patient.getGameProfile().getName())));
        patient.playNotifySound(SoundEvents.TOTEM_USE, SoundSource.MASTER, 0.8f, 1.6f);
        patient.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                Component.translatable("blackchannel.minigame.defib_announce", patient.getGameProfile().getName())), false);
        match.setDirty();
        return true;
    }

    /** Поднять себя: срабатывает по правому клику, пока лежишь. */
    public static boolean selfDefib(ServerPlayer player) {
        return defib(player, player);
    }

    public static boolean holdsDefib(ServerPlayer player) {
        return player != null && (player.getMainHandItem().is(ModContent.DEFIB.get())
                || player.getOffhandItem().is(ModContent.DEFIB.get()));
    }

    private static boolean consumeHeldDefib(ServerPlayer player) {
        if (player == null) return false;
        if (player.getAbilities().instabuild) return holdsDefib(player);
        ItemStack stack = player.getMainHandItem().is(ModContent.DEFIB.get())
                ? player.getMainHandItem() : player.getOffhandItem();
        if (!stack.is(ModContent.DEFIB.get())) return false;
        stack.shrink(1);
        return true;
    }

    /** Игрок сейчас лежит раненым. */
    public static boolean isDowned(ServerPlayer player) {
        if (player == null || player.getServer() == null) return false;
        MatchData match = MatchData.get(player.getServer());
        return match.active && match.downedPlayers.containsKey(player.getUUID());
    }

    private static ServerPlayer lastAttacker(ServerPlayer victim, MatchData match) {
        LastHit hit = LAST_HIT.get(victim.getUUID());
        if (hit == null) return null;
        long now = victim.level().getGameTime();
        if (now - hit.tick() > KILL_CREDIT_TICKS) {
            LAST_HIT.remove(victim.getUUID());
            return null;
        }
        ServerPlayer attacker = victim.getServer().getPlayerList().getPlayer(hit.attacker());
        if (attacker == null || attacker == victim) return null;
        if (!match.playerCrew.containsKey(attacker.getUUID())) return null;
        return attacker;
    }

    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer attacker)) return;
        if (isDowned(attacker)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getTarget() instanceof ServerPlayer)) return;
        MatchData match = MatchData.get(attacker.getServer());
        long now = attacker.serverLevel().getGameTime();
        // Свой не получает даже отбрасывания: замах не проходит
        if (match.active && event.getTarget() instanceof ServerPlayer ally && allies(match, attacker, ally)) {
            event.setCanceled(true);
            warnAlly(attacker, now);
            return;
        }
        // Замах по игроку не проходит вовсе: ни урона, ни отбрасывания
        if (pvpBlocked(match, now)) {
            event.setCanceled(true);
            warnPvpOff(attacker, match, now);
            return;
        }
        if (!shielded(attacker)) return;
        PROTECT.remove(attacker.getUUID());
        event.setCanceled(true);
    }

    /** PvP запрещён в начале матча. */
    /** Кто ударил: сам игрок или владелец стрелы, зелья, взрывчатки. */
    private static ServerPlayer attackerOf(net.minecraft.world.damagesource.DamageSource source, ServerPlayer victim) {
        if (source == null) return null;
        net.minecraft.world.entity.Entity direct = source.getEntity();
        if (direct instanceof ServerPlayer sp) return sp == victim ? null : sp;
        if (direct instanceof net.minecraft.world.entity.projectile.Projectile shot
                && shot.getOwner() instanceof ServerPlayer sp) return sp == victim ? null : sp;
        return null;
    }

    /** Игроки в одном отряде: урон по своим не проходит (как friendlyFire false у ванильных команд). */
    private static boolean allies(MatchData match, ServerPlayer a, ServerPlayer b) {
        if (a == null || b == null || a == b || !match.active) return false;
        String crewA = match.playerCrew.get(a.getUUID());
        String crewB = match.playerCrew.get(b.getUUID());
        return crewA != null && !crewA.isEmpty() && crewA.equals(crewB);
    }

    private static void warnAlly(ServerPlayer player, long now) {
        Long last = ALLY_WARN.get(player.getUUID());
        if (last != null && now - last < 60L) return;
        ALLY_WARN.put(player.getUUID(), now);
        player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.ally_fire")), true);
    }

    private static boolean pvpBlocked(MatchData match, long now) {
        return match.active && now < match.pvpFreeUntil;
    }

    /** Короткое сообщение, чтобы игрок понимал, почему удар не проходит. */
    private static void warnPvpOff(ServerPlayer player, MatchData match, long now) {
        Long last = PVP_WARN.get(player.getUUID());
        if (last != null && now - last < 40L) return;
        PVP_WARN.put(player.getUUID(), now);
        long left = Math.max(0L, (match.pvpFreeUntil - now) / 20L);
        player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.pvp_off", left)), true);
    }

    public static void onRespawn(ServerPlayer player) {
        MatchData match = MatchData.get(player.getServer());
        resetWoundPose(player);
        if (!match.active) return;
        // Если permanently dead — сразу в наблюдатели
        if (match.permanentDead.contains(player.getUUID())) {
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            return;
        }
        MatchData.DownedState downed = match.getDowned(player.getUUID());
        if (downed != null) {
            String crew = match.playerCrew.getOrDefault(player.getUUID(), "");
            ServerLevel level = Ops.levelOf(player.getServer(), match.dim);
            boolean expired = player.serverLevel().getGameTime() >= downed.downedAtTick + Config.DOWNED_DURATION_TICKS.get();
            if (match.finalActive || ("landing".equals(downed.respawnKind) ? match.beaconState(crew).destroyed : !beaconValid(level, match, match.getBeacon(crew)))) {
                killPermanently(player, match, crew);
            } else if (expired) {
                match.clearDowned(player.getUUID());
                respawnTo(player, match, downed);
            } else {
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                freezeDowned(player, downed);
                ModNetwork.wound(player, true);
            }
            return;
        }
        protect(player, player.serverLevel().getGameTime() + 160L);
        ServerLevel level = Ops.levelOf(player.getServer(), match.dim);
        // Своя кровать важнее точки сбора, но работает только пока цел маяк отряда
        BlockPos bed = activeBed(level, match, player.getUUID());
        BlockPos beacon = match.getBeacon(match.playerCrew.getOrDefault(player.getUUID(), ""));
        if (level != null && beaconValid(level, match, beacon) && bed != null) {
            if (!placeAtBed(player, level, bed, 160L)) {
                BlockPos feet = findSafe(level, bed.getX(), bed.getZ(), player.getRandom());
                place(player, level, feet, player.getYRot());
            }
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.respawned",
                    Component.translatable("blackchannel.minigame.respawn_bed"))));
            return;
        }
        // Иначе — на точку старта
        MatchData.Drop drop = match.drops.get(player.getUUID());
        if (drop == null || level == null) {
            assign(player, match, true);
            return;
        }
        BlockPos feet = findSafe(level, drop.x, drop.z, player.getRandom());
        place(player, level, feet, drop.yaw);
    }

    public static void onLogin(ServerPlayer player) {
        MatchData match = MatchData.get(player.getServer());
        if (!match.active) {
            restoreOriginalMode(player, match);
            // Перед матчем игрок выбирает команду в меню (с задержкой, чтобы экран загрузки закрылся)
            PENDING_TEAM_MENU.put(player.getUUID(), player.getServer().getTickCount() + 40);
            return;
        }
        Long reconnect = match.reconnectUntil.remove(player.getUUID());
        if (reconnect != null) {
            if (player.level().getGameTime() >= reconnect) {
                match.permanentDead.add(player.getUUID());
                match.clearDowned(player.getUUID());
                checkTeamElimination(player.getServer(), match, match.playerCrew.get(player.getUUID()));
            }
            match.setDirty();
        }
        match.playerModes.putIfAbsent(player.getUUID(), player.gameMode.getGameModeForPlayer().getId());
        if (match.permanentDead.contains(player.getUUID())) {
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            return;
        }
        if (!match.playerCrew.containsKey(player.getUUID())) {
            String selected = NetData.get(player).profile(player.getUUID()).crew;
            String desired = selected == null || selected.isEmpty() ? "solo:" + player.getUUID() : selected;
            if (match.finalActive || !match.teamScores.containsKey(desired) || match.eliminatedTeams.contains(desired)) {
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.late_spectator")));
                return;
            }
            match.playerCrew.put(player.getUUID(), desired);
            match.playerColorIdx.put(player.getUUID(), match.teamColorIdx.getOrDefault(desired, 0));
        }
        applyTeamNametags(player.getServer(), match);
        boolean deploymentPending = DEPLOY.stream().anyMatch(base -> base.players().contains(player.getUUID()));
        if (deploymentPending && !match.drops.containsKey(player.getUUID())) {
            player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20 * 30, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 30, 10, false, false, false));
            match.setDirty();
            return;
        }
        MatchData.Drop landing = match.drops.get(player.getUUID());
        if (landing == null) assign(player, match, true);
        else if (match.fieldRules && !match.kitted.containsKey(player.getUUID())) {
            ServerLevel arena = Ops.levelOf(player.getServer(), match.dim);
            if (arena != null) place(player, arena, findSafe(arena, landing.x, landing.z, player.getRandom()), landing.yaw);
        }
        // Вошёл в идущий матч — играет в выживании, как и все
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        kit(player, match);
        match.setDirty();
    }

    public static void onInteractEntity(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (isDowned(player)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getTarget() instanceof ServerPlayer target)) return;
        MatchData match = MatchData.get(player.getServer());
        if (!match.active) return;
        if (!match.downedPlayers.containsKey(target.getUUID())) return;
        // Проверяем: тиммейт?
        String playerCrew = match.playerCrew.getOrDefault(player.getUUID(), "");
        String targetCrew = match.playerCrew.getOrDefault(target.getUUID(), "");
        if (playerCrew.isEmpty() || !playerCrew.equals(targetCrew)) return;
        // Дефибриллятор поднимает мгновенно и полностью; при неудаче остаётся обычное поднятие.
        if (holdsDefib(player) && player.distanceToSqr(target) <= 9.0 && defib(target, player)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }
        // Проверяем дистанцию
        if (player.distanceToSqr(target) > 2.0) return;
        // Проверяем: уже идёт воскрешение?
        if (REVIVE.containsKey(target.getUUID())) return;
        // Начинаем воскрешение
        long standTime = Config.REVIVE_STAND_SECONDS.get() * 20L;
        REVIVE.put(target.getUUID(), new ReviveAttempt(player.getUUID(), player.level().getGameTime() + standTime));
        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.revive_stand", Config.REVIVE_STAND_SECONDS.get())));
        target.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.revive_stand_target", player.getGameProfile().getName(), Config.REVIVE_STAND_SECONDS.get())));
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }

    private static boolean fieldInteraction(ServerPlayer player, ServerLevel level, MatchData match,
                                            PlayerInteractEvent.RightClickBlock event) {
        String crew = match.playerCrew.get(player.getUUID());
        if (!match.active || !match.fieldRules || match.finalActive || crew == null || player.isSpectator()
                || !Str.dim(level).equals(match.dim) || !player.isShiftKeyDown()
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return false;
        BlockPos pos = event.getPos();
        MatchData.BeaconState state = beaconState(match, crew);
        BlockPos beacon = match.getBeacon(crew);
        if (state.destroyed) return false;
        if (beacon == null && level.getBlockState(pos).getBlock() instanceof BedBlock
                && canonicalBed(level, pos).equals(match.getBed(player.getUUID()))) {
            BlockPos foot = canonicalBed(level, pos);
            BlockPos site = foot.relative(level.getBlockState(foot).getValue(BedBlock.FACING).getOpposite());
            if (!match.inside(site) || !chestFits(level, site) || Towers.isNearGeneratedTower(level, site, 1)) {
                player.displayClientMessage(Component.translatable("bc.base.space"), true);
            } else if (level.setBlock(site, ModContent.BEACON.get().defaultBlockState(), 3)) {
                match.setBeacon(crew, site);
                state.integrity = state.maxIntegrity;
                player.sendSystemMessage(Component.translatable("bc.base.founded"));
                ModNetwork.syncFull(player);
            }
        } else if (beacon != null && beacon.distSqr(pos) <= 16 && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            state.supplyChest = pos.immutable();
            chest.getPersistentData().putLong("bcSupplyFor", beacon.asLong());
            chest.setChanged();
            match.setDirty();
            player.displayClientMessage(Component.translatable("bc.base.bound"), true);
        } else return false;
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        event.setCanceled(true);
        return true;
    }

    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (isDowned(player)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        MatchData match = MatchData.get(player.getServer());
        if (fieldInteraction(player, level, match, event)) return;
        if (!isContainer(level.getBlockState(event.getPos()).getBlock())) return;
        // Очередь лута не переживает рестарт сервера. На первом открытии безопасно
        // достраиваем содержимое POI по его сохранённому маркеру.
        if (match.active && Str.dim(level).equals(match.dim)
                && level.getBlockEntity(event.getPos()) instanceof RandomizableContainerBlockEntity box
                && !box.getPersistentData().getBoolean("bcLoot")) {
            String pool = box.getPersistentData().getString("bcLootPool");
            if (pool.startsWith("poi_")) {
                injectLoot(level, match, box, poiPool(pool.substring(4)), Config.POI_LOOT_ROLLS.get());
            } else if (pool.equals("tower")) {
                injectLoot(level, match, box, Config.CACHE_TOWER.get(), Config.TOWER_LOOT_ROLLS.get());
            }
        }
        TrapData data = TrapData.get(player.getServer());
        TrapData.Trap trap = data.at(Str.dim(level), event.getPos());
        if (trap != null) {
            int next = scanLogger(level, event.getPos(), trap.owner, trap.charges, trap.seen, player);
            if (next != trap.charges) {
                trap.charges = next;
                data.setDirty();
            }
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = event.getPos().relative(dir);
            if (!(level.getBlockEntity(neighbor) instanceof LoggerBlockEntity be)) continue;
            int next = scanLogger(level, neighbor, be.owner, be.charges, be.seen, player);
            if (next != be.charges) {
                be.charges = next;
                be.setChanged();
            }
        }
    }

    public static void onPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (isDowned(player)) {
            event.setCanceled(true);
            return;
        }
        MatchData match = MatchData.get(level.getServer());
        if (!match.active || !Str.dim(level).equals(match.dim)) return;
        Block block = event.getPlacedBlock().getBlock();
        if (block instanceof BedBlock) {
            if (match.finalActive || !match.playerCrew.containsKey(player.getUUID())) return;
            BlockPos foot = canonicalBed(event.getPos(), event.getPlacedBlock());
            if (bedPairValid(level, match, foot) && match.setBed(player.getUUID(), foot)) {
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.bed_placed")));
            }
        }
        if (block == ModContent.BEACON.get()) {
            if (match.fieldRules) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("bc.base.found_hint"), true);
                return;
            }
            String crew = match.playerCrew.getOrDefault(player.getUUID(), "");
            if (!crew.isEmpty()) {
                MatchData.BeaconState state = beaconState(match, crew);
                if (state.destroyed) {
                    event.setCanceled(true);
                    player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_destroyed_no_replace")));
                    return;
                }
                BlockPos existing = match.teamBeacons.get(crew);
                if (existing != null && level.getBlockState(existing).is(ModContent.BEACON.get())) {
                    event.setCanceled(true);
                    player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_exists")));
                    return;
                }
                match.setBeacon(crew, event.getPos());
                state.integrity = state.maxIntegrity;
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_placed", crew)));
                level.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                        Component.translatable("blackchannel.minigame.beacon_placed_announce",
                                player.getGameProfile().getName(), crew)), false);
            }
        }
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        MatchData match = MatchData.get(level.getServer());
        boolean matchDimension = Str.dim(level).equals(match.dim);
        Block block = event.getState().getBlock();
        ServerPlayer breaker = event.getPlayer() instanceof ServerPlayer sp ? sp : null;
        if (breaker != null && isDowned(breaker)) {
            event.setCanceled(true);
            return;
        }
        // Обработка слома кровати
        if (block instanceof BedBlock && match.active && matchDimension && breaker != null) {
            BlockPos foot = canonicalBed(event.getPos(), event.getState());
            List<UUID> owners = findBedOwners(level, match, foot);
            String breakerCrew = match.playerCrew.getOrDefault(breaker.getUUID(), "");
            String enemyCrew = "";
            for (UUID owner : owners) {
                String ownerCrew = match.playerCrew.getOrDefault(owner, "");
                if (enemyCrew.isEmpty() && !breakerCrew.equals(ownerCrew)) enemyCrew = ownerCrew;
                match.setBed(owner, null);
            }
            if (!enemyCrew.isEmpty()) {
                int pts = Config.SCORE_BED.get();
                if (pts > 0) {
                    match.addScore(breakerCrew, pts);
                    breaker.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.bed_destroyed", pts)));
                }
                level.getServer().getPlayerList().broadcastSystemMessage(Msg.paint(
                        Component.translatable("blackchannel.minigame.bed_destroyed_announce",
                                breaker.getGameProfile().getName(), colored(level.getServer(), enemyCrew))), false);
            }
        }
        // Обработка слома маяка отряда — нельзя сломать свой маяк
        if (block == ModContent.BEACON.get() && match.active && matchDimension && breaker != null) {
            BlockPos pos = event.getPos();
            String beaconCrew = findBeaconOwner(match, pos);
            if (beaconCrew != null) {
                String breakerCrew = match.playerCrew.getOrDefault(breaker.getUUID(), "");
                if (breakerCrew.isEmpty() || breaker.isSpectator() || match.permanentDead.contains(breaker.getUUID())
                        || match.downedPlayers.containsKey(breaker.getUUID())) {
                    event.setCanceled(true);
                    return;
                }
                if (!breakerCrew.equals(beaconCrew)) {
                    // Первые beaconShieldSeconds секунд маяк не ломается: он ещё в бункере, но щит честнее
                    long shieldLeft = beaconShieldLeft(match, level.getGameTime());
                    if (shieldLeft > 0L) {
                        event.setCanceled(true);
                        breaker.sendSystemMessage(Msg.paint(Component.translatable(
                                "blackchannel.minigame.beacon_shield_left", shieldLeft)));
                        warnBeaconAttack(level.getServer(), match, level, beaconCrew, pos, level.getGameTime());
                        return;
                    }
                    event.setCanceled(true);
                    damageBeacon(level, match, beaconCrew, 1, breaker);
                } else {
                    // Нельзя сломать свой маяк
                    event.setCanceled(true);
                    breaker.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.beacon_own")));
                }
            }
        }
        // Учёт ловушек в сундуках, как и раньше
        if (isContainer(block)) {
            TrapData.get(level.getServer()).removeAt(Str.dim(level), event.getPos());
        }
    }

    /** Имя команды с её цветом для чата. */
    private static Component colored(MinecraftServer server, String crew) {
        String label = crew == null || crew.isEmpty() ? "?" : teamLabel(server, crew);
        Teams.Team team = Teams.byId(crew);
        if (team != null) return Component.translatable("bc.team." + team.id()).withStyle(team.color());
        return Component.literal(label);
    }

    /** Убирает поставленные модом схроны: сундук и крышку над ним. */
    private static void removeCaches(ServerLevel level, MatchData match) {
        for (BlockPos pos : new ArrayList<>(match.cacheChests)) {
            if (pos == null) continue;
            // Схронов немного: чанк можно и загрузить, зато блок точно уберётся
            if (!level.isLoaded(pos)) level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest
                    && chest.getPersistentData().getBoolean("bcLoot")) {
                // Сначала вычищаем содержимое: иначе при замене блока лут вываливается на землю
                chest.clearContent();
                chest.setChanged();
            }
            // Оставляем на месте сундука каменистую землю, как и на крышке: ямы после матча не остаётся
            level.setBlock(pos, Blocks.COARSE_DIRT.defaultBlockState(), 3);
            // И подчищаем то, что всё-таки успело выпасть рядом
            removeDroppedItems(level, pos);
        }
        match.cacheChests.clear();
    }

    /**
     * Засыпает бункеры после матча: зал, шахту и люк заменяем землёй, чтобы в мире
     * не оставалось ни пещеры, ни лестницы, ни дырки на поверхности.
     */
    private static void removeBunkers(ServerLevel level, MatchData match) {
        for (int[] box : new ArrayList<>(match.bunkers)) {
            if (box == null || box.length != 4) continue;
            int cx = box[0];
            int cz = box[1];
            int floorY = box[2];
            int top = box[3];
            if (!level.isLoaded(new BlockPos(cx, Math.max(level.getMinBuildHeight(), floorY), cz))) {
                level.getChunk(cx >> 4, cz >> 4);
            }
            BlockState fill = Blocks.DIRT.defaultBlockState();
            // Зал: засыпаем весь объём коробки
            for (int x = cx - 3; x <= cx + 3; x++) {
                for (int z = cz - 3; z <= cz + 3; z++) {
                    for (int y = floorY; y <= floorY + 4; y++) {
                        level.setBlock(new BlockPos(x, y, z), fill, 2);
                    }
                }
            }
            // Шахта и люк: столб от верха коробки до поверхности, вместе с кирпичной стенкой
            int sx = cx - 2;
            int sz = cz - 2;
            for (int y = floorY + 5; y <= top - 1; y++) {
                level.setBlock(new BlockPos(sx, y, sz), fill, 2);
                level.setBlock(new BlockPos(sx - 1, y, sz), fill, 2);
            }
            level.setBlock(new BlockPos(sx, top - 1, sz), fill, 3);
        }
        match.bunkers.clear();
    }

    /** Убирает выпавшие предметы в кубе вокруг точки: от сундука не должно остаться ничего. */
    private static void removeDroppedItems(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos.getX() - 6.0, pos.getY() - 6.0, pos.getZ() - 6.0,
                pos.getX() + 7.0, pos.getY() + 7.0, pos.getZ() + 7.0);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box)) {
            item.discard();
        }
    }

    /** Убирает блоки маяков отряда из мира. */
    private static void removeBeacons(ServerLevel level, MatchData match) {
        for (BlockPos pos : new ArrayList<>(match.teamBeacons.values())) {
            if (pos == null) continue;
            // Маяков максимум по числу отрядов: чанк можно и загрузить, зато блок точно уберётся
            if (!level.isLoaded(pos)) level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (level.getBlockState(pos).getBlock() == ModContent.BEACON.get()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        if (!match.cleanupPending) match.teamBeacons.clear();
        match.beaconStates.clear();
        match.sectorIntel.clear();
    }

    private static List<UUID> findBedOwners(ServerLevel level, MatchData match, BlockPos foot) {
        List<UUID> owners = new ArrayList<>();
        if (foot == null) return owners;
        for (Map.Entry<UUID, BlockPos> e : match.bedPositions.entrySet()) {
            BlockPos savedFoot = canonicalBed(level, e.getValue());
            if (foot.equals(savedFoot)) owners.add(e.getKey());
        }
        return owners;
    }

    private static String findBeaconOwner(MatchData match, BlockPos pos) {
        for (Map.Entry<String, BlockPos> e : match.teamBeacons.entrySet()) {
            if (e.getValue().equals(pos)) return e.getKey();
        }
        return null;
    }

    public static boolean isContainer(Block block) {
        return block instanceof ChestBlock || block instanceof BarrelBlock;
    }

    public static void attachLogger(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) return;
        if (!(context.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = context.getClickedPos();
        TrapData data = TrapData.get(player.getServer());
        if (data.at(Str.dim(level), pos) != null) {
            player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.result.logger_full")), true);
            return;
        }
        ItemStack stack = context.getItemInHand();
        int charges = chargesOf(stack);
        if (charges <= 0) {
            player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.result.logger_dead")), true);
            return;
        }
        TrapData.Trap trap = new TrapData.Trap();
        trap.dim = Str.dim(level);
        trap.x = pos.getX();
        trap.y = pos.getY();
        trap.z = pos.getZ();
        trap.owner = player.getUUID();
        trap.charges = charges;
        data.traps.add(trap);
        data.setDirty();
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.result.logger_set")), true);
    }

    public static boolean scanBlock(ServerLevel level, BlockPos pos, UUID owner, List<UUID> seen) {
        if (owner == null) return false;
        int radius = Config.LOGGER_RADIUS.get();
        long r2 = (long) radius * radius;
        int before = seen.size();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > r2) continue;
            logOne(level, pos, owner, 1, seen, player, false);
        }
        return seen.size() != before;
    }

    public static int scanLogger(ServerLevel level, BlockPos pos, UUID owner, int charges, List<UUID> seen, ServerPlayer only) {
        if (charges <= 0 || owner == null) return charges;
        if (only != null) return logOne(level, pos, owner, charges, seen, only, true);
        int left = charges;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 12.25) continue;
            left = logOne(level, pos, owner, left, seen, player, true);
            if (left <= 0) break;
        }
        return left;
    }

    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.help")), false);
        return 1;
    }

    private static int forceStage(CommandSourceStack source, String stage) {
        MinecraftServer server = source.getServer();
        MatchData match = MatchData.get(server);
        if (!match.active) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.admin.no_match")));
            return 0;
        }
        if (!DEPLOY.isEmpty()) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.admin.stage_deploy")));
            return 0;
        }
        ServerLevel level = Ops.levelOf(server, match.dim);
        if (level == null) return 0;
        long now = level.getGameTime();
        long duration = mainDurationTicks();
        long finalDuration = Config.FINAL_DURATION_MINUTES.get() * 1200L;
        long elapsed;
        int wave;
        switch (stage) {
            case "early" -> { elapsed = 0L; wave = 0; }
            case "mid" -> { elapsed = duration / 3L + 1L; wave = 1; }
            case "late" -> { elapsed = duration * 2L / 3L + 1L; wave = 2; }
            case "final" -> { elapsed = duration; wave = 2; }
            default -> { return 0; }
        }
        match.matchStartTick = now - elapsed;
        match.matchEndTick = match.matchStartTick + duration;
        match.finalEndTick = match.matchEndTick + finalDuration;
        match.phase = stage.equals("final") ? 3 : wave;
        nextCacheTick = now;
        match.pvpFreeUntil = stage.equals("early")
                ? now + Config.PVP_FREE_SECONDS.get() * 20L : now;
        match.nodeActive = false;
        if (stage.equals("final")) enterFinal(server, match);
        else {
            match.finalActive = false;
            match.reconnectUntil.clear();
            applyBorder(level, match, false);
        }
        match.setDirty();
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.admin.stage_set",
                Component.translatable("blackchannel.stage." + stage))), true);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        MatchData match = MatchData.get(source.getServer());
        String crew = "-";
        if (source.getEntity() instanceof ServerPlayer player) {
            String code = NetData.get(player).profile(player.getUUID()).crew;
            crew = code == null || code.isEmpty() ? "-" : code;
        }
        long pvpFree = 0;
        ServerLevel level = Ops.levelOf(source.getServer(), match.dim);
        if (match.active && level != null) {
            pvpFree = Math.max(0, (match.pvpFreeUntil - level.getGameTime()) / 20L);
        }
        int online = teamsOnline(source.getServer());
        int gap = match.active && match.spread > 0
                ? match.spread
                : minSpread(match, online);
        String caches = match.active
                ? (match.cacheTick + match.starterCaches) + "/" + (match.cacheTotal + match.starterCaches)
                : Integer.toString(cacheCount(match));
        String center = match.centerSet ? match.centerX + " " + match.centerY + " " + match.centerZ : "-";
        String crewShown = crew;
        String state = match.active ? "on" : "off";
        long pvpLeft = pvpFree;
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.status",
                Component.translatable("blackchannel.minigame." + state), center, match.size, gap, crewShown, pvpLeft, caches)), false);
        return 1;
    }

    private static void flushTeamMenu(MinecraftServer server) {
        if (PENDING_TEAM_MENU.isEmpty()) return;
        int now = server.getTickCount();
        Iterator<Map.Entry<UUID, Integer>> it = PENDING_TEAM_MENU.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            if (entry.getValue() > now) continue;
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;
            if (MatchData.get(server).active) continue;
            ModNetwork.syncFull(player);
            ModNetwork.open(player, "team");
        }
    }

    private static int openTeamMenu(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.need_player")));
            return 0;
        }
        ModNetwork.syncFull(player);
        ModNetwork.open(player, "team");
        return 1;
    }

    /** Выбор команды из меню. Доступен только до старта матча. */
    public static void setTeam(ServerPlayer player, String teamId) {
        MatchData match = MatchData.get(player.getServer());
        if (match.active) {
            player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.team_locked")), true);
            return;
        }
        Teams.Team team = Teams.byId(teamId);
        if (team == null && !teamId.equals("solo")) return;
        NetData data = NetData.get(player);
        NetData.Profile profile = data.profile(player.getUUID());
        profile.crew = team == null ? "" : team.id();
        data.setDirty();
        player.getServer().getPlayerList().getPlayers().forEach(ModNetwork::syncFull);
        player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.minigame.team_set", team == null ? Component.translatable("bc.team.solo") : team.name())), true);
    }

    static int centerHere(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.need_player")));
            return 0;
        }
        BlockPos pos = player.blockPosition();
        return setCenter(source, player.serverLevel(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static int centerAt(CommandSourceStack source, int x, int y, int z) {
        return setCenter(source, source.getLevel(), x, y, z);
    }

    private static int setCenter(CommandSourceStack source, ServerLevel level, int x, int y, int z) {
        MatchData match = MatchData.get(source.getServer());
        if (match.active) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.already")));
            return 0;
        }
        match.centerSet = true;
        match.centerX = x;
        match.centerY = y;
        match.centerZ = z;
        match.dim = Str.dim(level);
        match.setDirty();
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.center_set", x, y, z, Str.dimShort(match.dim))), true);
        return 1;
    }

    private static int size(CommandSourceStack source, int blocks) {
        MatchData match = MatchData.get(source.getServer());
        if (match.active) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.already")));
            return 0;
        }
        match.size = blocks;
        match.setDirty();
        int online = teamsOnline(source.getServer());
        int gap = minSpread(match, online);
        int caches = cacheCount(match);
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.size_set", blocks, gap, caches)), true);
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        MatchData match = MatchData.get(server);
        List<String> issues = new ArrayList<>();
        if (!match.centerSet) issues.add("center is not configured");
        if (match.cleanupPending) issues.add("previous arena cleanup is pending");
        if (match.size < 256) issues.add("map size is below 256");
        if (Config.MATCH_DURATION_MINUTES.get() < 20 || Config.MATCH_DURATION_MINUTES.get() > 150) {
            issues.add("match duration must be 20..150 minutes");
        }
        ServerLevel level = Ops.levelOf(server, match.dim);
        if (level == null) issues.add("match dimension is unavailable: " + match.dim);
        if (match.active) {
            if (match.playerCrew.isEmpty()) issues.add("active match has no participants");
            if (!match.pendingBases.isEmpty() && DEPLOY.isEmpty()) issues.add("persisted deployment queue is not restored");
            for (var entry : match.teamBeacons.entrySet()) {
                MatchData.BeaconState state = beaconState(match, entry.getKey());
                if (state.destroyed || state.integrity <= 0) issues.add("live beacon has invalid integrity: " + entry.getKey());
                if (level != null && level.isLoaded(entry.getValue()) && !level.getBlockState(entry.getValue()).is(ModContent.BEACON.get())) {
                    issues.add("beacon block is missing: " + entry.getKey());
                }
            }
        }
        if (issues.isEmpty()) {
            source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.validation_ok")), false);
            return 1;
        }
        source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.validation_failed", issues.size())));
        for (String issue : issues) source.sendFailure(Component.literal("- " + issue).withStyle(ChatFormatting.RED));
        return 0;
    }

    static int start(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        MatchData match = MatchData.get(server);
        if (match.active) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.already")));
            return 0;
        }
        if (!match.centerSet || match.size < 256) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.need_setup")));
            return 0;
        }
        ServerLevel level = Ops.levelOf(server, match.dim);
        if (level == null) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.no_level")));
            return 0;
        }
        if (match.cleanupPending) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.cleanup_pending")));
            return 0;
        }
        if (server.getPlayerList().getPlayers().isEmpty()) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.no_players")));
            return 0;
        }
        try {
            Towers.destroyAll(level, match);
            InterestPoints.destroyAll(level, match);
            removeBeacons(level, match);
            removeBunkers(level, match);
            removeCaches(level, match);
            restoreBorder(level, match);
            restoreKeep(level, match);
        } catch (RuntimeException error) {
            match.cleanupPending = true;
            match.setDirty();
            BlackChannelMod.LOGGER.warn("BlackChannel: preflight cleanup failed; start aborted", error);
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.cleanup_pending")));
            return 0;
        }
        match.cleanupPending = false;
        // Каждая катка с чистого листа; скрытый signal id остаётся стабильным для escrow/sample ссылок.
        NetData netData = NetData.get(server);
        netData.resetMatchState();
        TrapData traps = TrapData.get(server);
        traps.traps.clear();
        traps.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            NetData.Profile prof = netData.profile(player.getUUID());
            prof.crypto = 0;
            prof.intel.clear();
            prof.beams.clear();
            prof.deanons.clear();
            prof.heard.clear();
            prof.cdTrace = 0;
            prof.cdDeanon = 0;
            prof.cdSwat = 0;
            prof.cdBomb = 0;
        }
        Map<String, List<ServerPlayer>> groups = new java.util.LinkedHashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String code = NetData.get(server).profile(player.getUUID()).crew;
            String key = code == null || code.isEmpty() ? "solo:" + player.getUUID() : "crew:" + code;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(player);
        }
        // Расстановка баз: безопасная область, запретная середина и минимальное расстояние между базами.
        // Только арифметика, без обращения к миру: точки проверяются на местности уже при высадке.
        Layout plan = layout(match, Math.max(1, groups.size()), level.getRandom());
        int gap = plan.distance();
        boolean cramped = plan.relaxed();
        match.spread = gap;
        match.drops.clear();
        match.anchors.clear();
        match.kitted.clear();
        match.teamScores.clear();
        match.stats.clear();
        // Маяки и схроны от прошлой игры: сначала убрать из мира, потом забыть координаты
        removeBeacons(level, match);
        removeBunkers(level, match);
        removeCaches(level, match);
        match.bedPositions.clear();
        match.downedPlayers.clear();
        match.reviveUsed.clear();
        match.permanentDead.clear();
        match.playerCrew.clear();
        match.playerColorIdx.clear();
        match.playerModeVersion = 1;
        match.eliminatedTeams.clear();
        Contracts.reset(match);
        PROTECT.clear();
        REVIVE.clear();
        LAST_HIT.clear();
        List<String> keys = new ArrayList<>(groups.keySet());
        List<int[]> spots = plan.spots();
        RandomSource random = level.getRandom();
        DEPLOY.clear();
        match.pendingBases.clear();
        BEACON_ALERT.clear();
        BEACON_PROXIMITY_ALERT.clear();
        BEACON_INTRUDERS.clear();
        BEACON_ROCKET_HITS.clear();
        resetChunkWait();
        PVP_WARN.clear();
        ALLY_WARN.clear();
        nextDeployTick = 0;
        nextCacheTick = level.getGameTime() + CACHE_START_DELAY;
        LOOT_QUEUE.clear();
        TOWER_LOOT_QUEUE.clear();
        POI_LOOT_QUEUE.clear();
        borderPending = true;
        // Генерацию чанков, постановку маяка и телепорт раскладываем по тикам:
        // десятки чанков в одном тике на обычном мире вешают сервер на минуты.
        for (int i = 0; i < keys.size(); i++) {
            int[] spot = spots.get(i);
            String key = keys.get(i);
            int colorIdx = i % TEAM_COLORS.size();
            String code = key.startsWith("crew:") ? key.substring(5) : key;
            match.teamScores.put(code, 0);
            match.teamColorIdx.put(code, colorIdx);
            // Смотрим в случайную сторону: по позе нельзя угадать, где центр и чужие базы
            float yaw = random.nextFloat() * 360f;
            match.anchors.put(key, MatchData.Drop.at(spot[0], match.centerY, spot[1], yaw));
            List<UUID> members = new ArrayList<>();
            for (ServerPlayer player : groups.get(key)) {
                members.add(player.getUUID());
                match.playerModes.putIfAbsent(player.getUUID(), player.gameMode.getGameModeForPlayer().getId());
                match.playerCrew.put(player.getUUID(), code);
                match.playerColorIdx.put(player.getUUID(), colorIdx);
                // До готовности чанка игрок остаётся в коротком безопасном состоянии загрузки.
                player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                resetWoundPose(player);
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20 * 30, 0, false, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 30, 10, false, false, false));
                player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.started_you", teamLabel(server, code), gap)));
                if (Config.PVP_FREE_SECONDS.get() > 0) {
                    player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.pvp_free", Config.PVP_FREE_SECONDS.get())));
                }
            }
            // Центр базы держим в середине чанка: постановка маяка не заденет соседние чанки
            int bx = (spot[0] & ~15) + 5;
            int bz = (spot[1] & ~15) + 5;
            DEPLOY.add(new PendingBase(code, bx, bz, yaw, members));
            match.pendingBases.add(new MatchData.PendingBase(code, bx, bz, yaw, members));
        }
        applyKeep(level, match, true);
        long startTick = level.getGameTime();
        match.matchStartTick = startTick;
        match.playersLeaked = false;
        match.beaconsLeaked = false;
        match.nodeActive = false;
        match.nextEventTick = 0L;
        match.silenceUntil = 0L;
        match.teamBeacons.clear();
        match.beaconStates.clear();
        match.sectorIntel.clear();
        match.pvpFreeUntil = startTick + Config.PVP_FREE_SECONDS.get() * 20L;
        match.nextAirdropTick = Config.AIRDROP_ENABLED.get()
                ? startTick + Config.AIRDROP_FIRST_MINUTE.get() * 1200L
                : 0L;
        scheduleDeadlines(match, startTick);
        match.phase = 0;
        match.schemaVersion = 2;
        match.finalActive = false;
        match.ended = false;
        match.fieldRules = true;
        match.reconnectUntil.clear();
        match.starterCaches = 0;
        match.decoys.clear();
        match.active = true;
        match.setDirty();
        applyTeamNametags(server, match);
        initScoreboard(server, match);
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.started", groups.size(), gap)), true);
        if (cramped) source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.cramped", gap)), true);
        announceMatchStart(server, match);
        prepareCaches(level, match);
        computeLootScale(match, server.getPlayerList().getPlayerCount());
        int firstWave = match.cacheTotal;
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.caches_prep",
                firstWave, match.cacheTotal)), true);
        return 1;
    }

    /**
     * Полигон: маленькая площадка рядом с игроком, чтобы потрогать терминал без катки.
     * Две смотровые вышки, стойка, экран и полный набор расходников.
     */
    private static int practice(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.players_only")));
            return 0;
        }
        ServerLevel level = (ServerLevel) player.level();
        BlockPos base = player.blockPosition().offset(0, 1, 0);
        PracticeArena.build(level, base);
        ItemStack phone = new ItemStack(ModContent.PHONE.get());
        phone.getOrCreateTag().putInt("Battery", 100);
        give(player, phone);
        give(player, new ItemStack(ModContent.LAPTOP.get()));
        give(player, new ItemStack(ModContent.RACK_ITEM.get()));
        give(player, new ItemStack(ModContent.DISH_ITEM.get()));
        give(player, new ItemStack(ModContent.CELL.get(), 3));
        player.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, player.getYRot(), 0f);
        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.practice_ready")));
        player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.practice_how")));
        return 1;
    }

    static int stop(CommandSourceStack source) {
        MatchData match = MatchData.get(source.getServer());
        if (!match.active) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.not_running")));
            return 0;
        }
        ServerLevel level = Ops.levelOf(source.getServer(), match.dim);
        match.active = false;
        if (level == null) {
            match.cleanupPending = true;
            match.setDirty();
            removeTeamNametags(source.getServer());
            clearScoreboard(source.getServer());
            hideStageBar();
            source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.cleanup_deferred")), true);
            return 1;
        }
        boolean cleanupOk = true;
        match.cleanupPending = true;
        match.setDirty();
        match.pvpFreeUntil = 0;
        match.spread = 0;
        DEPLOY.clear();
        resetChunkWait();
        PVP_WARN.clear();
        ALLY_WARN.clear();
        borderPending = false;
        nextDeployTick = 0;
        nextCacheTick = 0;
        LOOT_QUEUE.clear();
        TOWER_LOOT_QUEUE.clear();
        POI_LOOT_QUEUE.clear();
        match.matchEndTick = 0;
        match.finalEndTick = 0;
        match.phase = 0;
        match.pendingBases.clear();
        match.nextAirdropTick = 0;
        match.pendingAirdropColumn = null;
        match.nodeActive = false;
        match.silenceUntil = 0L;
        match.nextEventTick = 0L;
        // Вышки прошлой катки: снести из мира и забыть (раньше блоки оставались, если катка не была активна)
        try { Towers.destroyAll(level, match); }
        catch (Exception e) {
            BlackChannelMod.LOGGER.warn("BlackChannel: tower cleanup deferred", e);
            cleanupOk = false;
        }
        if (level != null) {
            try { InterestPoints.destroyAll(level, match); }
            catch (Exception e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: POI cleanup failed on stop", e); }
        } else if (!match.pois.isEmpty()) {
            match.poiCleanupPending = true;
        }
        match.finalActive = false;
        match.kitted.clear();
        match.teamScores.clear();
        match.bedPositions.clear();
        match.downedPlayers.clear();
        match.reviveUsed.clear();
        match.permanentDead.clear();
        match.playerCrew.clear();
        match.playerColorIdx.clear();
        match.eliminatedTeams.clear();
        PROTECT.clear();
        REVIVE.clear();
        LAST_HIT.clear();
        // Маяки убираем, пока карта teamBeacons ещё не очищена
        if (level != null) {
            try { removeBeacons(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: beacon cleanup deferred on stop", e); }
            try { removeBunkers(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: bunker cleanup deferred on stop", e); }
            try { removeCaches(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: cache cleanup deferred on stop", e); }
            try { restoreBorder(level, match); restoreKeep(level, match); }
            catch (RuntimeException e) { cleanupOk = false; BlackChannelMod.LOGGER.warn("BlackChannel: gamerule/border restore deferred", e); }
        }
        if (cleanupOk) {
            match.drops.clear();
            match.anchors.clear();
            match.teamBeacons.clear();
            match.beaconStates.clear();
            match.sectorIntel.clear();
        }
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            resetWoundPose(player);
            player.noPhysics = false;
            player.removeEffect(MobEffects.BLINDNESS);
            player.removeEffect(MobEffects.INVISIBILITY);
            restoreOriginalMode(player, match);
        }
        removeTeamNametags(source.getServer());
        clearScoreboard(source.getServer());
        hideStageBar();
        match.ended = false;
        match.cleanupPending = !cleanupOk || match.poiCleanupPending;
        match.setDirty();
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.stopped")));
        }
        source.sendSuccess(() -> Msg.paint(Component.translatable("blackchannel.minigame.stopped")), true);
        Duel.stopped(source.getServer());
        return 1;
    }

    private static void retryCleanup(MinecraftServer server, ServerLevel level, MatchData match) {
        try {
            Towers.destroyAll(level, match);
            InterestPoints.destroyAll(level, match);
            removeBeacons(level, match);
            removeBunkers(level, match);
            removeCaches(level, match);
            restoreBorder(level, match);
            restoreKeep(level, match);
            match.teamBeacons.clear();
            match.beaconStates.clear();
            match.sectorIntel.clear();
            match.cleanupPending = false;
            match.poiCleanupPending = false;
            match.setDirty();
            removeTeamNametags(server);
            clearScoreboard(server);
            hideStageBar();
            BlackChannelMod.LOGGER.info("BlackChannel: deferred match cleanup completed");
        } catch (RuntimeException error) {
            match.cleanupPending = true;
            match.setDirty();
            BlackChannelMod.LOGGER.warn("BlackChannel: deferred match cleanup will retry", error);
        }
    }

    private static void applyTeamNametags(MinecraftServer server, MatchData match) {
        removeTeamNametags(server);
        Scoreboard scoreboard = server.overworld().getScoreboard();
        Map<String, PlayerTeam> teams = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String crew = match.playerCrew.get(player.getUUID());
            if (crew == null || crew.isEmpty()) continue;
            PlayerTeam team = teams.get(crew);
            if (team == null) {
                team = scoreboard.addPlayerTeam(teamTag(crew));
                team.setNameTagVisibility(PlayerTeam.Visibility.HIDE_FOR_OTHER_TEAMS);
                team.setColor(scoreColor(match, crew));
                // Ванильная же защита от дружественного огня внутри команды
                team.setAllowFriendlyFire(false);
                teams.put(crew, team);
            }
            scoreboard.addPlayerToTeam(player.getGameProfile().getName(), team);
        }
    }

    private static String teamTag(String crew) {
        StringBuilder sb = new StringBuilder("bc_");
        for (int i = 0; i < crew.length() && sb.length() < 12; i++) {
            char c = crew.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_') sb.append(Character.toLowerCase(c));
        }
        sb.append('_').append(Math.abs(crew.hashCode()) % 97);
        return sb.toString();
    }

    private static void removeTeamNametags(MinecraftServer server) {
        if (server == null) return;
        Scoreboard scoreboard = server.overworld().getScoreboard();
        for (PlayerTeam team : new ArrayList<>(scoreboard.getPlayerTeams())) {
            if (team.getName().startsWith("bc_")) scoreboard.removePlayerTeam(team);
        }
    }

    private static void announceMatchStart(MinecraftServer server, MatchData match) {
        int minutes = Config.MATCH_DURATION_MINUTES.get();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.minigame.match_start", minutes)));
        }
        Announcer.voiceAll(server, "start");
    }

    private static void assign(ServerPlayer player, MatchData match, boolean teleport) {
        ServerLevel level = Ops.levelOf(player.getServer(), match.dim);
        if (level == null) return;
        String code = NetData.get(player).profile(player.getUUID()).crew;
        String key = code == null || code.isEmpty() ? "solo:" + player.getUUID() : "crew:" + code;
        MatchData.Drop anchor = match.anchors.get(key);
        if (anchor == null) {
            int[] spot = freeAnchor(level, match);
            anchor = MatchData.Drop.at(spot[0], match.centerY, spot[1], player.getRandom().nextFloat() * 360f);
            match.anchors.put(key, anchor);
        }
        float yaw = anchor.yaw;
        BlockPos feet = scatter(level, anchor.x, anchor.z, player.getRandom());
        match.drops.put(player.getUUID(), MatchData.Drop.at(feet.getX(), feet.getY(), feet.getZ(), yaw));
        if (teleport) place(player, level, feet, yaw);
        match.setDirty();
    }

    private static void kit(ServerPlayer player, MatchData match) {
        if (match.kitted.containsKey(player.getUUID())) return;
        // Чистый старт: пустой инвентарь, броня, эффекты и опыт
        player.getInventory().clearContent();
        player.getInventory().setChanged();
        player.removeAllEffects();
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0f);
        player.containerMenu.broadcastChanges();
        // Ни телефона, ни батарейки в наборе нет: терминал и питание надо добыть самому,
        // иначе связь перестаёт быть ценностью.
        give(player, new ItemStack(Items.RED_BED));
        if (match.fieldRules) give(player, new ItemStack(Items.OAK_LOG, 2));
        give(player, new ItemStack(Items.STONE_SHOVEL));
        give(player, new ItemStack(Items.STONE_HOE));
        give(player, new ItemStack(Items.STONE_AXE));
        give(player, new ItemStack(Items.STONE_PICKAXE));
        // Короткий bootstrap на первый схрон; полноценный детектор всё ещё надо скрафтить.
        ItemStack detector = new ItemStack(ModContent.DETECTOR.get());
        int starterUses = Math.min(12, detector.getMaxDamage());
        detector.setDamageValue(Math.max(0, detector.getMaxDamage() - starterUses));
        give(player, detector);
        give(player, new ItemStack(Items.BREAD, 2));
        match.kitted.put(player.getUUID(), true);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void place(ServerPlayer player, ServerLevel level, BlockPos feet, float yaw) {
        player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, 0f);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        protect(player, level.getGameTime() + 160L);
    }

    private static void restoreOriginalMode(ServerPlayer player, MatchData match) {
        Integer mode = match.playerModes.remove(player.getUUID());
        if (mode != null) {
            player.setGameMode(net.minecraft.world.level.GameType.byId(mode));
            match.setDirty();
        }
    }

    private static boolean placeAtBed(ServerPlayer player, ServerLevel level, BlockPos bed, long protectionTicks) {
        MatchData match = MatchData.get(player.getServer());
        BlockPos foot = canonicalBed(level, bed);
        if (!bedPairValid(level, match, foot)) return false;
        Direction facing = BedBlock.getBedOrientation(level, foot);
        if (facing == null) return false;
        var stand = BedBlock.findStandUpPosition(net.minecraft.world.entity.EntityType.PLAYER,
                level, foot, facing, player.getYRot());
        if (stand.isEmpty()) return false;
        Vec3 feet = stand.get();
        player.teleportTo(level, feet.x, feet.y, feet.z, player.getYRot(), 0f);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0f;
        protect(player, level.getGameTime() + protectionTicks);
        return true;
    }

    private static void protect(ServerPlayer player, long until) {
        PROTECT.put(player.getUUID(), until);
    }

    private static boolean shielded(ServerPlayer player) {
        Long until = PROTECT.get(player.getUUID());
        if (until == null) return false;
        if (player.serverLevel().getGameTime() >= until) {
            PROTECT.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /** Сколько отрядов (и соло) сейчас в игре: от этого зависит минимальное расстояние между базами. */
    private static int teamsOnline(MinecraftServer server) {
        Set<String> crews = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String code = NetData.get(server).profile(player.getUUID()).crew;
            crews.add(code == null || code.isEmpty() ? "solo:" + player.getUUID() : code);
        }
        return Math.max(2, crews.size());
    }

    /** Готовый план расстановки: точки баз и фактическое минимальное расстояние между ними. */
    private record Layout(List<int[]> spots, int distance, boolean relaxed) {}

    /** Отступ от барьера: 10% стороны карты. */
    private static int safeInset(MatchData match) {
        return Math.max(16, (int) Math.round(0.10 * Math.max(2, match.size)));
    }

    /** Запретная зона в центре карты: 15% стороны. */
    private static int coreRadius(MatchData match) {
        return Math.max(16, (int) Math.round(0.15 * Math.max(2, match.size)));
    }

    /**
     * Минимально допустимое расстояние между базами:
     * d = max(0.08N, min(0.45N, 0.60N / sqrt(K))).
     */
    private static int minSpread(MatchData match, int teams) {
        int n = Math.max(2, match.size);
        int k = Math.max(1, teams);
        double d = 0.60 * n / Math.sqrt(k);
        d = Math.min(0.45 * n, d);
        d = Math.max(0.08 * n, d);
        return (int) Math.round(d);
    }

    /**
     * Расстановка баз: случайные точки в безопасной области без запретной середины,
     * между любыми двумя базами — не меньше d (выборка по типу Poisson-disc).
     * Если впихнуть все команды с нужным d не выходит, d понемногу ослабляется.
     */
    private static Layout layout(MatchData match, int teams, RandomSource random) {
        if (teams <= 1) {
            List<int[]> single = new ArrayList<>();
            single.add(new int[]{match.centerX, match.centerZ});
            return new Layout(single, minSpread(match, 2), false);
        }
        int inset = safeInset(match);
        int core = coreRadius(match);
        int ideal = minSpread(match, teams);
        int floor = Math.max(32, (int) Math.round(0.04 * Math.max(2, match.size)));
        int d = ideal;
        for (int step = 0; step < 20 && d >= floor; step++) {
            List<int[]> spots = poisson(match, teams, d, inset, core, random);
            if (spots != null) return new Layout(spots, spotsMin(spots), d < ideal);
            d = (int) Math.round(d * 0.95);
        }
        // Даже ослабленный минимум не влез: раскладываем по кольцу и честно сообщаем админу
        List<int[]> ring = ring(match, teams, inset, core, random);
        return new Layout(ring, spotsMin(ring), true);
    }

    /** Фактическое минимальное расстояние между точками раскладки. */
    private static int spotsMin(List<int[]> spots) {
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < spots.size(); i++) {
            for (int j = i + 1; j < spots.size(); j++) {
                long dx = spots.get(i)[0] - spots.get(j)[0];
                long dz = spots.get(i)[1] - spots.get(j)[1];
                best = Math.min(best, (int) Math.round(Math.sqrt((double) (dx * dx + dz * dz))));
            }
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    /** Случайная выборка точек с гарантией минимального расстояния между ними. */
    private static List<int[]> poisson(MatchData match, int teams, int d, int inset, int core, RandomSource random) {
        int half = Math.max(8, match.size / 2 - inset);
        long need = (long) d * d;
        long coreSq = (long) core * core;
        List<int[]> spots = new ArrayList<>(teams);
        int limit = teams * 3000 + 4000;
        for (int attempt = 0; attempt < limit && spots.size() < teams; attempt++) {
            int x = match.centerX + random.nextInt(half * 2 + 1) - half;
            int z = match.centerZ + random.nextInt(half * 2 + 1) - half;
            long dxc = x - match.centerX;
            long dzc = z - match.centerZ;
            if (dxc * dxc + dzc * dzc < coreSq) continue;
            boolean clash = false;
            for (int[] other : spots) {
                long dx = other[0] - x;
                long dz = other[1] - z;
                if (dx * dx + dz * dz < need) {
                    clash = true;
                    break;
                }
            }
            if (clash) continue;
            spots.add(new int[]{x, z});
        }
        return spots.size() == teams ? spots : null;
    }

    /** Крайний случай: кольцо с случайным поворотом. */
    private static List<int[]> ring(MatchData match, int teams, int inset, int core, RandomSource random) {
        List<int[]> spots = new ArrayList<>(teams);
        double radius = Math.max(core + 16, match.size / 2.0 - inset - 0.05 * match.size);
        double start = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < teams; i++) {
            double ang = start + 2 * Math.PI * i / teams;
            int x = match.centerX + (int) Math.round(Math.cos(ang) * radius);
            int z = match.centerZ + (int) Math.round(Math.sin(ang) * radius);
            spots.add(clamp(match, x, z, inset));
        }
        return spots;
    }

    /** База для команды, пришедшей уже по ходу матча. */
    private static int[] freeAnchor(ServerLevel level, MatchData match) {
        int gap = Math.max(48, match.spread > 0 ? match.spread : match.baseGap());
        int inset = safeInset(match);
        int core = coreRadius(match);
        RandomSource random = level.getRandom();
        int half = Math.max(8, match.size / 2 - inset);
        for (int attempt = 0; attempt < 48; attempt++) {
            int x = match.centerX + random.nextInt(half * 2 + 1) - half;
            int z = match.centerZ + random.nextInt(half * 2 + 1) - half;
            long dxc = x - match.centerX;
            long dzc = z - match.centerZ;
            if (dxc * dxc + dzc * dzc < (long) core * core) continue;
            if (crowded(match, x, z, gap)) continue;
            return new int[]{x, z};
        }
        return clamp(match, match.centerX, match.centerZ, inset);
    }

    private static boolean crowded(MatchData match, int x, int z, int gap) {
        long need = (long) gap * gap;
        for (MatchData.Drop anchor : match.anchors.values()) {
            long dx = anchor.x - x;
            long dz = anchor.z - z;
            if (dx * dx + dz * dz < need) return true;
        }
        return false;
    }

    private static int[] clamp(MatchData match, int x, int z, int edge) {
        int half = Math.max(0, match.size / 2 - edge);
        return new int[]{
                Mth.clamp(x, match.centerX - half, match.centerX + half),
                Mth.clamp(z, match.centerZ - half, match.centerZ + half)
        };
    }

    private static BlockPos scatter(ServerLevel level, int x, int z, RandomSource random) {
        int dx = random.nextInt(17) - 8;
        int dz = random.nextInt(17) - 8;
        if (dx * dx + dz * dz < 16) {
            dx = 4 + random.nextInt(8);
            dz = random.nextInt(9) - 4;
        }
        return findSafe(level, x + dx, z + dz, random);
    }

    private static BlockPos findSafe(ServerLevel level, int x, int z, RandomSource random) {
        // Ищем только по уже загруженным чанкам: генерация нового чанка — самая тяжёлая операция на сервере
        for (int attempt = 0; attempt < 12; attempt++) {
            int sx = x + (attempt == 0 ? 0 : random.nextInt(25) - 12);
            int sz = z + (attempt == 0 ? 0 : random.nextInt(25) - 12);
            if (level.getChunkSource().getChunkNow(sx >> 4, sz >> 4) == null) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            BlockPos feet = new BlockPos(sx, y, sz);
            if (standable(level, feet)) return feet;
        }
        // Точка нужна прямо сейчас: один блокирующий запрос, без перебора и каскада генераций
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, Math.max(level.getMinBuildHeight() + 1, y), z);
    }

    /** То же, но только по загруженным чанкам: не провоцирует синхронную генерацию соседей. */
    private static boolean standableHere(ServerLevel level, BlockPos feet) {
        BlockPos ground = feet.below();
        BlockPos head = feet.above();
        if (level.getChunkSource().getChunkNow(feet.getX() >> 4, feet.getZ() >> 4) == null) return false;
        if (level.getChunkSource().getChunkNow(ground.getX() >> 4, ground.getZ() >> 4) == null) return false;
        if (level.getChunkSource().getChunkNow(head.getX() >> 4, head.getZ() >> 4) == null) return false;
        return standable(level, feet);
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockPos ground = feet.below();
        BlockPos head = feet.above();
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) return false;
        if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(ground).isEmpty()) return false;
        if (level.getBlockState(ground).is(Blocks.LAVA) || level.getBlockState(ground).is(Blocks.MAGMA_BLOCK)) return false;
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(head).getCollisionShape(level, head).isEmpty();
    }

    private static void applyBorder(ServerLevel level, MatchData match, boolean capture) {
        WorldBorder border = level.getWorldBorder();
        if (capture && !match.borderSaved) {
            match.previousWarning = border.getWarningBlocks();
            match.previousDamage = border.getDamagePerBlock();
            match.previousSafeZone = border.getDamageSafeZone();
            match.prevSize = border.getSize();
            match.prevCenterX = border.getCenterX();
            match.prevCenterZ = border.getCenterZ();
            match.borderSaved = true;
        }
        border.setCenter(match.centerX + 0.5, match.centerZ + 0.5);
        border.setSize(match.size);
        border.lerpSizeBetween(match.size, match.size, 0L);
        border.setWarningBlocks(16);
        border.setDamagePerBlock(0.2);
        border.setDamageSafeZone(0);
    }

    private static void restoreBorder(ServerLevel level, MatchData match) {
        if (!match.borderSaved) return;
        WorldBorder border = level.getWorldBorder();
        border.setCenter(match.prevCenterX, match.prevCenterZ);
        border.setSize(match.prevSize);
        border.lerpSizeBetween(match.prevSize, match.prevSize, 0L);
        border.setWarningBlocks(match.previousWarning);
        border.setDamagePerBlock(match.previousDamage);
        border.setDamageSafeZone(match.previousSafeZone);
        match.borderSaved = false;
    }

    private static void applyKeep(ServerLevel level, MatchData match, boolean capture) {
        GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        if (capture && !match.keepSaved) {
            match.prevKeepInv = rule.get();
            match.keepSaved = true;
        }
        rule.set(false, level.getServer());
    }

    private static void restoreKeep(ServerLevel level, MatchData match) {
        if (!match.keepSaved) return;
        level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(match.prevKeepInv, level.getServer());
        match.keepSaved = false;
    }

    /** Число схронов масштабируется только по площади карты. */
    public static int cacheCount(MatchData match) {
        int side = Math.max(2, match.size);
        double areaMillions = ((double) side * side) / 1_000_000.0D;
        double raw = Config.CACHES_PER_MILLION.get() * areaMillions;
        return Mth.clamp((int) Math.round(raw), CACHE_MIN, Config.CACHES_MAX.get());
    }

    private static boolean placeStarterCache(ServerLevel level, MatchData match, BlockPos landing) {
        int radius = Math.min(20, Config.DETECTOR_RADIUS.get() - 3);
        for (int r = radius; r >= 0; r--) {
            for (int dx = -r; dx <= r; dx++) {
                int dz = r - Math.abs(dx);
                for (int z = -dz; z <= dz; z += Math.max(1, 2 * dz)) {
                    BlockPos column = landing.offset(dx, 0, z);
                    if (!level.isLoaded(column)) continue;
                    BlockPos feet = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
                    BlockPos buried = feet.below();
                    if (!match.inside(feet) || !chestFits(level, feet) || level.getBlockEntity(buried) != null
                            || buried.distSqr(landing) > radius * radius) continue;
                    if (placeChest(level, match, feet, level.getRandom(), Config.CACHE_EARLY.get())) {
                        stockPhoneKit((ChestBlockEntity) level.getBlockEntity(buried));
                        return true;
                    }
                }
            }
        }
        // A roof made of block entities or an artificial landing can have no safe soil to excavate.
        for (BlockPos near : BlockPos.betweenClosed(landing.offset(-2, 0, -2), landing.offset(2, 2, 2))) {
            if (near.equals(landing) || !match.inside(near) || !level.isLoaded(near) || !level.isEmptyBlock(near)) continue;
            if (level.setBlock(near, Blocks.CHEST.defaultBlockState(), 3)
                    && level.getBlockEntity(near) instanceof ChestBlockEntity chest) {
                chest.setCustomName(Component.translatable("block.blackchannel.field_cache"));
                chest.getPersistentData().putBoolean("bcLoot", true);
                stockPhoneKit(chest);
                match.cacheChests.add(near.immutable());
                return true;
            }
        }
        return false;
    }

    private static void stockPhoneKit(ChestBlockEntity chest) {
        chest.setItem(0, new ItemStack(Items.COPPER_INGOT));
        chest.setItem(1, new ItemStack(Items.REDSTONE, 2));
        chest.setItem(2, new ItemStack(Items.GLASS_PANE));
        chest.setItem(3, new ItemStack(Items.IRON_INGOT));
        chest.setChanged();
    }

    private static void prepareCaches(ServerLevel level, MatchData match) {
        int count = cacheCount(match);
        RandomSource random = level.getRandom();
        List<BlockPos> positions = new ArrayList<>();
        // Только арифметика: чанки грузим потом, по одному за тик. Каждый схрон получает
        // собственный чанк, чтобы совпавшие случайные координаты не уменьшали реальную квоту.
        while (positions.size() + match.starterCaches < count) {
            BlockPos candidate = randomCachePosition(match, random, positions);
            if (candidate == null) break;
            positions.add(candidate);
        }
        match.cachePositions = positions.toArray(new BlockPos[0]);
        match.cacheTotal = positions.size();
        match.cacheTick = 0;
        match.cachePlacementRetries = 0;
        // Все заранее запланированные схроны доступны с начала LIVE; волна влияет только на их исходный loot pool.
        match.cacheWave = 2;
        // Для карты 1000x1000 по умолчанию это ровно 50 / 25 / 25.
        int early = (int) Math.round(match.cacheTotal * CACHE_EARLY_SHARE);
        int mid = Math.max(early, (int) Math.round(match.cacheTotal * (CACHE_EARLY_SHARE + CACHE_MID_SHARE)));
        match.cacheMarks = new int[]{Math.min(early, match.cacheTotal), Math.min(mid, match.cacheTotal), match.cacheTotal};
        match.setDirty();
        if (match.cacheTotal + match.starterCaches < count) {
            BlackChannelMod.LOGGER.warn("BlackChannel: planned only {}/{} unique cache chunks", match.cacheTotal + match.starterCaches, count);
        }
    }

    /** Случайная точка в ещё не занятом чанке, вдали от баз и других схронов. */
    private static BlockPos randomCachePosition(MatchData match, RandomSource random, Iterable<BlockPos> occupied) {
        int avoidBases = Math.min(150, Math.max(32, match.size / 8));
        int half = Math.max(8, match.size / 2 - 8);
        for (int attempt = 0; attempt < 512; attempt++) {
            int x = match.centerX + random.nextInt(half * 2 + 1) - half;
            int z = match.centerZ + random.nextInt(half * 2 + 1) - half;
            // Точка внутри чанка: проверка поверхности не дёргает соседние чанки.
            x = (x & ~15) + 2 + random.nextInt(12);
            z = (z & ~15) + 2 + random.nextInt(12);
            if (crowded(match, x, z, avoidBases)) continue;
            BlockPos candidate = new BlockPos(x, match.centerY, z);
            if (!match.inside(candidate) || InterestPoints.occupies(match, candidate, 8)) continue;
            boolean conflict = false;
            for (BlockPos other : occupied) {
                if (other == null) continue;
                if ((other.getX() >> 4) == (x >> 4) && (other.getZ() >> 4) == (z >> 4)) {
                    conflict = true;
                    break;
                }
                long dx = other.getX() - x;
                long dz = other.getZ() - z;
                if (dx * dx + dz * dz < 24L * 24L) {
                    conflict = true;
                    break;
                }
            }
            if (!conflict) return candidate;
        }
        return null;
    }

    /** Все запланированные позиции открыты сразу; cacheWave остаётся только legacy selector пула. */
    private static int waveTarget(MatchData match) {
        if (match.cacheMarks == null || match.cacheMarks.length != 3 || match.cacheMarks[2] <= 0) {
            // Старый мир без меток волн: считаем, что волна одна на все схроны
            return match.cacheTotal;
        }
        int wave = Mth.clamp(match.cacheWave, 0, 2);
        return match.cacheMarks[wave];
    }

    /** Доступно ли очередное запланированное место схрона. */
    private static boolean waveOpen(MatchData match) {
        return match.cacheTick < waveTarget(match);
    }

    /**
     * /minigame cache: поставить случайный схрон рядом с игроком.
     * В отличие от схронов катки сундук стоит открыто на земле: не надо копать, чтобы проверить.
     */
    private static int spawnCache(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.need_player")));
            return 0;
        }
        ServerLevel level = player.serverLevel();
        MatchData match = MatchData.get(source.getServer());
        RandomSource random = level.getRandom();
        BlockPos spot = nearbyChestSpot(level, player, random);
        if (spot == null) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.cache_no_room")));
            return 0;
        }
        // Сундук развёрнут к игроку, чтобы сразу было видно, что он не декоративный
        Direction facing = Direction.getNearest(
                player.getX() - (spot.getX() + 0.5D), 0.0D, player.getZ() - (spot.getZ() + 0.5D));
        level.setBlock(spot, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3);
        if (!(level.getBlockEntity(spot) instanceof ChestBlockEntity chest)) {
            source.sendFailure(Msg.paint(Component.translatable("blackchannel.minigame.cache_no_room")));
            return 0;
        }
        fill(chest, random, wavePool(match, level.getGameTime()));
        chest.setCustomName(Component.translatable("block.blackchannel.field_cache"));
        chest.getPersistentData().putBoolean("bcLoot", true);
        chest.setChanged();
        // Внутри катки схрон попадёт в общую уборку, вне катки останется в мире
        boolean tracked = match.active && Str.dim(level).equals(match.dim);
        if (tracked) {
            match.cacheChests.add(spot.immutable());
            match.setDirty();
        }
        source.sendSuccess(() -> Msg.paint(tracked
                ? Component.translatable("blackchannel.minigame.cache_ok", spot.getX(), spot.getY(), spot.getZ())
                : Component.translatable("blackchannel.minigame.cache_ok_free", spot.getX(), spot.getY(), spot.getZ())), true);
        return 1;
    }

    /** Ближайшее кольцо вокруг игрока, в котором помещается открытый сундук; точка берётся случайная. */
    private static BlockPos nearbyChestSpot(ServerLevel level, ServerPlayer player, RandomSource random) {
        BlockPos base = player.blockPosition();
        for (int r = 2; r <= 6; r++) {
            List<BlockPos> spots = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    // Только край кольца: внутренние точки уже проверены на меньшем радиусе
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        BlockPos pos = new BlockPos(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                        if (chestFits(level, pos)) spots.add(pos.immutable());
                    }
                }
            }
            if (!spots.isEmpty()) return spots.get(random.nextInt(spots.size()));
        }
        return null;
    }

    /** Место свободно, под ним твёрдая земля и нет воды или лавы. */
    static boolean chestFits(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !state.canBeReplaced()) return false;
        if (!level.getFluidState(pos).isEmpty()) return false;
        BlockPos ground = pos.below();
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) return false;
        return level.getFluidState(ground).isEmpty();
    }

    private static boolean placeChest(ServerLevel level, MatchData match, BlockPos feet, RandomSource random,
                                      List<? extends String> pool) {
        // Сундук под слоем каменистой земли
        BlockPos chestPos = feet.below();
        Direction facing = Direction.from2DDataValue(random.nextInt(4));
        BlockState oldGround = level.getBlockState(chestPos);
        BlockState oldCover = level.getBlockState(feet);
        if (!level.setBlock(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3)
                || !level.setBlock(feet, Blocks.COARSE_DIRT.defaultBlockState(), 3)
                || !(level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest)) {
            level.setBlock(chestPos, oldGround, 3);
            level.setBlock(feet, oldCover, 3);
            return false;
        }
        fill(chest, random, pool);
        chest.setCustomName(Component.translatable("block.blackchannel.field_cache"));
        chest.getPersistentData().putBoolean("bcLoot", true);
        chest.setChanged();
        // Запоминаем свой схрон: после матча его надо убрать из мира
        match.cacheChests.add(chestPos.immutable());
        match.setDirty();
        return true;
    }

    /** Добавляет ресурсы к ещё не раскрытому сундуку структуры, не удаляя ванильный лут. */
    private static void injectLoot(ServerLevel level, MatchData match, RandomizableContainerBlockEntity box,
                                   List<? extends String> pool, int rolls) {
        if (box.getPersistentData().getBoolean("bcLoot")) return;
        if (!match.inside(box.getBlockPos())) return;
        RandomSource random = level.getRandom();
        String source = box.getPersistentData().getString("bcLootPool");
        List<ItemStack> stacks = fieldLoot(source, pool, rolls, box.getPersistentData().getBoolean("bcRare"), random);
        if (stacks.isEmpty()) {
            box.getPersistentData().putBoolean("bcLoot", true);
            box.setChanged();
            return;
        }
        CompoundTag saved = box.saveWithoutMetadata();
        // 1.20.1 не отдаёт id таблицы методом. Он лежит в теге, пока сундук не открыли.
        boolean pendingLootTable = saved.contains("LootTable", Tag.TAG_STRING);
        if (pendingLootTable) {
            box.unpackLootTable(null);
        }
        addStacks(box, stacks);
        box.getPersistentData().putBoolean("bcLoot", true);
        box.setChanged();
    }

    private static List<ItemStack> fieldLoot(String source, List<? extends String> supply, int rolls,
                                              boolean reward, RandomSource random) {
        boolean warehouse = source.equals("poi_warehouse");
        boolean airdrop = source.equals("airdrop");
        boolean tech = source.equals("poi_power") || source.equals("tower");
        if (!warehouse && !airdrop && !tech) return rollLoot(supply, rolls, random);
        List<ItemStack> out = rollLoot(supply, rolls, random);
        if (reward) {
            List<? extends String> rare = tech ? Config.RARE_TECH.get()
                    : warehouse ? Config.WAREHOUSE_GUNS.get() : Config.AIRDROP_GUNS.get();
            int min = warehouse ? Config.WAREHOUSE_AMMO_MIN.get() : Config.AIRDROP_AMMO_MIN.get();
            int max = warehouse ? Config.WAREHOUSE_AMMO_MAX.get() : Config.AIRDROP_AMMO_MAX.get();
            out.addAll(rollLoot(rare, 1, random, min, Math.max(min, max)));
        }
        return out;
    }

    /** Один предмет пула: сколько выдать и с каким весом он попадается. */
    private record LootEntry(Item item, int min, int max, int weight, CompoundTag nbt) {}

    /** Пул по волне матча: первая треть — ранняя, вторая — средняя, дальше поздняя. */
    private static List<? extends String> wavePool(MatchData match, long now) {
        if (!match.active || match.matchEndTick <= match.matchStartTick) return Config.CACHE_MID.get();
        long length = match.matchEndTick - match.matchStartTick;
        long elapsed = Math.max(0L, now - match.matchStartTick);
        if (elapsed * 3L < length) return Config.CACHE_EARLY.get();
        if (elapsed * 3L < length * 2L) return Config.CACHE_MID.get();
        return Config.CACHE_LATE.get();
    }

    /** Плановый схрон не меняет тир лута, даже если его чанк загрузился с задержкой. */
    private static List<? extends String> plannedWavePool(MatchData match, int index) {
        if (match.cacheMarks == null || match.cacheMarks.length != 3) return Config.CACHE_EARLY.get();
        if (index < match.cacheMarks[0]) return Config.CACHE_EARLY.get();
        if (index < match.cacheMarks[1]) return Config.CACHE_MID.get();
        return Config.CACHE_LATE.get();
    }

    /**
     * Разбор строки пула: id, id*count, id*min-max, вес через собаку и NBT в фигурных скобках.
     * Примеры: minecraft:bread*2-4@16, tacz:modern_kinetic_gun{GunId=tacz:ak47}@8,
     * tacz:ammo{AmmoId=tacz:9mm}*24-48@14. NBT нужен ровно для оружия TACZ: там один предмет на все стволы.
     */
    private static LootEntry entryOf(String raw) {
        if (raw == null) return null;
        String spec = raw.trim();
        if (spec.isEmpty()) return null;
        int weight = 10;
        int at = spec.lastIndexOf('@');
        if (at >= 0) {
            try {
                weight = Math.max(1, Integer.parseInt(spec.substring(at + 1).trim()));
            } catch (NumberFormatException e) {
                return null;
            }
            spec = spec.substring(0, at).trim();
        }
        CompoundTag nbt = null;
        int brace = spec.indexOf('{');
        int close = spec.lastIndexOf('}');
        if (brace >= 0 && close > brace) {
            nbt = parseNbt(spec.substring(brace + 1, close));
            spec = (spec.substring(0, brace) + spec.substring(close + 1)).trim();
        }
        int min = 1;
        int max = 1;
        int star = spec.indexOf('*');
        if (star >= 0) {
            String num = spec.substring(star + 1).trim();
            spec = spec.substring(0, star).trim();
            try {
                int dash = num.indexOf('-');
                if (dash >= 0) {
                    min = Integer.parseInt(num.substring(0, dash).trim());
                    max = Integer.parseInt(num.substring(dash + 1).trim());
                } else {
                    min = Integer.parseInt(num);
                    max = min;
                }
            } catch (NumberFormatException e) {
                return null;
            }
            if (max < min) {
                int swap = min;
                min = max;
                max = swap;
            }
        }
        ResourceLocation id = ResourceLocation.tryParse(spec);
        if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) return null;
        Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == Items.AIR) return null;
        return new LootEntry(item, Math.max(1, Math.min(64, min)), Math.max(1, Math.min(64, max)),
                weight, nbt);
    }

    /** Простой разбор NBT из конфига: пары ключ=значение через запятую, значения строковые. */
    private static CompoundTag parseNbt(String body) {
        CompoundTag tag = new CompoundTag();
        for (String pair : body.split(",")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String key = pair.substring(0, eq).trim();
            String value = pair.substring(eq + 1).trim();
            if (key.isEmpty() || value.isEmpty()) continue;
            if (key.startsWith("\"")) key = key.substring(1);
            if (key.endsWith("\"")) key = key.substring(0, key.length() - 1);
            if (value.startsWith("\"")) value = value.substring(1);
            if (value.endsWith("\"")) value = value.substring(0, value.length() - 1);
            tag.putString(key, value);
        }
        return tag.getAllKeys().isEmpty() ? null : tag;
    }

    /** Случайная выборка по весам без повторов: чем больше вес строки, тем чаще предмет. */
    public static List<ItemStack> rollLoot(List<? extends String> lines, int count, RandomSource random) {
        return rollLoot(lines, count, random, 16, 32);
    }

    private static List<ItemStack> rollLoot(List<? extends String> lines, int count, RandomSource random,
                                             int ammoMin, int ammoMax) {
        List<LootEntry> pool = new ArrayList<>();
        if (lines != null) {
            for (String line : lines) {
                LootEntry entry = entryOf(line);
                if (entry != null) pool.add(entry);
            }
        }
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            int total = 0;
            for (LootEntry entry : pool) total += entry.weight();
            int pick = random.nextInt(Math.max(1, total));
            int idx = 0;
            for (int j = 0; j < pool.size(); j++) {
                pick -= pool.get(j).weight();
                if (pick < 0) {
                    idx = j;
                    break;
                }
            }
            LootEntry chosen = pool.remove(idx);
            int n = chosen.min() == chosen.max()
                    ? chosen.min()
                    : chosen.min() + random.nextInt(chosen.max() - chosen.min() + 1);
            // Стак тоже жирнее на больших катках, но оружие, броню и инструменты нельзя
            // насильно складывать по несколько штук в одном слоте.
            int scaled = (int) Math.round(n * stackScale());
            ItemStack stack = new ItemStack(chosen.item());
            // NBT копируем: у оружия TACZ именно в нём лежит, какой это ствол
            if (chosen.nbt() != null) stack.setTag(chosen.nbt().copy());
            stack.setCount(Mth.clamp(scaled, 1, stack.getMaxStackSize()));
            out.add(stack);
        }
        ensureAmmo(out, random, ammoMin, ammoMax);
        ensureDroneControls(out);
        ensureCompanion(out, "superbwarfare", "c4_bomb", "superbwarfare", "detonator");
        return out;
    }

    /** Карта «ствол TACZ → его патрон»: нужна, чтобы оружие никогда не выпадало без патронов. */
    private static final Map<String, String> GUN_AMMO = gunAmmo();

    private static Map<String, String> gunAmmo() {
        Map<String, String> map = new HashMap<>();
        ammoGroup(map, "9mm", "glock_17", "m9a4", "b93r", "cz75", "hk_mp5a5", "uzi");
        ammoGroup(map, "45acp", "m1911", "hk_mk23", "p320", "ump45", "vector45");
        ammoGroup(map, "50ae", "deagle", "timeless50");
        ammoGroup(map, "357mag", "rhino357", "deagle_golden");
        ammoGroup(map, "500mag", "taurus500");
        ammoGroup(map, "22wmr", "taurus943");
        ammoGroup(map, "762x39", "ak47", "rpk", "sks_tactical", "type_81");
        ammoGroup(map, "556x45", "m4a1", "m16a1", "m16a4", "hk416d", "scar_l", "aug", "g36k",
                "spr15hb", "m249");
        ammoGroup(map, "308", "scar_h", "hk_g3", "fn_fal", "mk14", "fn_evolys", "minigun");
        ammoGroup(map, "58x42", "qbz_95", "qbz_191");
        ammoGroup(map, "57x28", "p90");
        ammoGroup(map, "338", "ai_awp");
        ammoGroup(map, "30_06", "m700", "lonetrail");
        ammoGroup(map, "792x57", "kar98");
        ammoGroup(map, "45_70", "springfield1873");
        ammoGroup(map, "50bmg", "m95", "m107");
        ammoGroup(map, "12g", "aa12", "db_long", "db_short", "m870", "m1014", "spas_12");
        ammoGroup(map, "40mm", "m320");
        ammoGroup(map, "rpg_rocket", "rpg7");
        return map;
    }

    private static void ammoGroup(Map<String, String> map, String ammo, String... guns) {
        for (String gun : guns) map.put(gun, ammo);
    }

    /**
     * Ствол без патронов — это бесполезный кусок металла. Поэтому к любому выпавшему
     * оружию TACZ добиваем стак подходящих патронов, если их ещё нет в наборе.
     */
    private static void ensureAmmo(List<ItemStack> out, RandomSource random, int min, int max) {
        Item ammoItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("tacz", "ammo"));
        if (ammoItem == null || ammoItem == Items.AIR) return;
        for (ItemStack stack : new ArrayList<>(out)) {
            CompoundTag tag = stack.getTag();
            if (tag == null || !tag.contains("GunId", Tag.TAG_STRING)) continue;
            String gunId = tag.getString("GunId");
            String gun = gunId.contains(":") ? gunId.substring(gunId.indexOf(':') + 1) : gunId;
            String ammo = GUN_AMMO.get(gun);
            if (ammo == null) continue;
            boolean has = false;
            for (ItemStack other : out) {
                CompoundTag otherTag = other.getTag();
                if (other.getItem() == ammoItem && otherTag != null
                        && otherTag.contains("AmmoId", Tag.TAG_STRING)
                        && otherTag.getString("AmmoId").endsWith(":" + ammo)) {
                    has = true;
                    break;
                }
            }
            if (has) continue;
            CompoundTag ammoTag = new CompoundTag();
            ammoTag.putString("AmmoId", "tacz:" + ammo);
            int count = min + random.nextInt(max - min + 1);
            if (count == 0) continue;
            ItemStack ammoStack = new ItemStack(ammoItem, count);
            ammoStack.setTag(ammoTag);
            out.add(ammoStack);
        }
    }

    /** Drones found as loot are unusable without the matching control screen. */
    private static void ensureDroneControls(List<ItemStack> out) {
        ensureCompanion(out, "superbwarfare", "drone", "superbwarfare", "monitor");
        ensureCompanion(out, "sbw_ew_addon", "advanced_drone", "sbw_ew_addon", "advanced_monitor");
    }

    private static void ensureCompanion(List<ItemStack> out, String itemNamespace, String itemPath,
                                        String companionNamespace, String companionPath) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(itemNamespace, itemPath));
        Item companion = ForgeRegistries.ITEMS.getValue(new ResourceLocation(companionNamespace, companionPath));
        if (item == null || item == Items.AIR || companion == null || companion == Items.AIR) return;
        boolean hasItem = out.stream().anyMatch(stack -> stack.is(item));
        boolean hasCompanion = out.stream().anyMatch(stack -> stack.is(companion));
        if (hasItem && !hasCompanion) out.add(new ItemStack(companion));
    }

    private static void fill(ChestBlockEntity chest, RandomSource random, List<? extends String> pool) {
        int min = Math.max(1, Config.CACHE_ITEMS_MIN.get());
        int max = Math.max(min, Config.CACHE_ITEMS_MAX.get());
        int base = min == max ? min : min + random.nextInt(max - min + 1);
        // Число вещей растёт медленнее, чем стаки: 27 слотов в сундуке не резиновые
        int count = Math.max(min, (int) Math.round(base * itemsScale()));
        addStacks(chest, rollLoot(pool, count, random));
    }

    /** Во сколько раз больше вещей в сундуке. */
    private static double itemsScale() {
        return Math.sqrt(LOOT_SCALE);
    }

    /** Во сколько раз жирнее каждый стак. */
    private static double stackScale() {
        return Math.sqrt(LOOT_SCALE);
    }

    /**
     * Коэффициент лута: сколько вещей и стаков должно быть на схрон, чтобы каждому игроку
     * досталось столько же, сколько на эталонной катке 8 игроков / 1000×1000.
     * Схронов на игрока меньше — сундуки толще; карта больше — ещё немного добавки на дорогу.
     */
    private static void computeLootScale(MatchData match, int players) {
        if (!Config.LOOT_SCALING.get()) {
            LOOT_SCALE = 1.0;
            return;
        }
        int caches = Math.max(1, match.cacheTotal);
        double perPlayer = players / (double) caches;
        double bench = 8.0 / 50.0;
        double travel = Math.pow(Math.max(0.25, match.size / 1000.0), 0.2);
        double scale = (perPlayer / bench) * travel;
        LOOT_SCALE = Mth.clamp(scale, 0.5, Config.LOOT_SCALE_MAX.get());
        match.lootScale = LOOT_SCALE;
        logInfo("loot scale " + String.format("%.2f", LOOT_SCALE) + " for " + players + " players, " + caches + " caches");
    }

    private static void logInfo(String text) {
        BlackChannelMod.LOGGER.info("BlackChannel: {}", text);
    }

    private static void addStacks(RandomizableContainerBlockEntity box, List<ItemStack> stacks) {
        for (ItemStack source : stacks) {
            if (source == null || source.isEmpty()) continue;
            ItemStack remaining = source.copy();
            for (int slot = 0; slot < box.getContainerSize() && !remaining.isEmpty(); slot++) {
                ItemStack present = box.getItem(slot);
                if (present.isEmpty() || !ItemStack.isSameItemSameTags(present, remaining)) continue;
                int room = Math.max(0, present.getMaxStackSize() - present.getCount());
                if (room <= 0) continue;
                int moved = Math.min(room, remaining.getCount());
                present.grow(moved);
                remaining.shrink(moved);
            }
            while (!remaining.isEmpty()) {
                int empty = -1;
                for (int slot = 0; slot < box.getContainerSize(); slot++) {
                    if (box.getItem(slot).isEmpty()) {
                        empty = slot;
                        break;
                    }
                }
                if (empty < 0) break;
                int moved = Math.min(remaining.getCount(), remaining.getMaxStackSize());
                ItemStack placed = remaining.copy();
                placed.setCount(moved);
                box.setItem(empty, placed);
                remaining.shrink(moved);
            }
        }
    }

    private static int logOne(ServerLevel level, BlockPos pos, UUID owner, int charges, List<UUID> seen, ServerPlayer player, boolean consume) {
        if (player.getUUID().equals(owner) || seen.contains(player.getUUID())) return charges;
        if (consume && charges <= 0) return charges;
        NetData data = NetData.get(level.getServer());
        NetData.Profile self = data.profile(owner);
        NetData.Profile other = data.profile(player.getUUID());
        if (other.lastName == null || other.lastName.isEmpty()) other.lastName = player.getGameProfile().getName();
        if (self.crew != null && !self.crew.isEmpty() && self.crew.equals(other.crew)) return charges;
        seen.add(player.getUUID());
        int left = consume ? charges - 1 : charges;
        String shown = NetData.playerName(other);
        boolean fresh = Ops.noteHeard(self, other.handle, shown, false);
        data.setDirty();
        ServerPlayer ownerPlayer = level.getServer().getPlayerList().getPlayer(owner);
        if (fresh && ownerPlayer != null) {
            ownerPlayer.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.result.net_named", shown)));
            ModNetwork.syncFull(ownerPlayer);
        }
        if (other.ids) {
            player.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.chat.ids_logger", bearing(player, pos))));
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.MASTER, 0.8f, 0.6f);
        }
        return left;
    }

    private static String bearing(ServerPlayer from, BlockPos to) {
        double dx = to.getX() + 0.5 - from.getX();
        double dz = to.getZ() + 0.5 - from.getZ();
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return names[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }

    private static int chargesOf(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains("Charges")) return Mth.clamp(stack.getTag().getInt("Charges"), 0, 3);
        return 3;
    }

    private static boolean op(CommandSourceStack source) {
        return source.hasPermission(2);
    }

    public static String selfStatusFor(ServerPlayer player, MatchData match) {
        if (!match.active) return "";
        if (match.permanentDead.contains(player.getUUID())) return "dead";
        if (match.downedPlayers.containsKey(player.getUUID())) return "downed";
        if (match.finalActive) return "final";
        return "alive";
    }

    public static int selfDownedSeconds(ServerPlayer player, MatchData match) {
        MatchData.DownedState ds = match.getDowned(player.getUUID());
        if (ds == null) return 0;
        long elapsed = player.level().getGameTime() - ds.downedAtTick;
        int duration = Config.DOWNED_DURATION_TICKS.get();
        int left = (int) Math.max(0, (duration - elapsed) / 20L);
        return left;
    }
}
