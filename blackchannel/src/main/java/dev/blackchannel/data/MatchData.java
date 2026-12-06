package dev.blackchannel.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MatchData extends SavedData {
    public int schemaVersion = 2;
    /** 0 early, 1 mid, 2 late, 3 final. */
    public int phase;
    public boolean active;
    public boolean fieldRules;
    public final Map<UUID, Long> reconnectUntil = new HashMap<>();
    public int starterCaches;
    public record Decoy(UUID owner, long rebootUntil, long expires) {
        public boolean active(long now) { return now >= rebootUntil && now < expires; }
    }
    public final Map<BlockPos, Decoy> decoys = new HashMap<>();
    public double previousDamage = 0.2, previousSafeZone = 5;
    public int previousWarning = 5;
    public boolean centerSet;
    public int centerX;
    public int centerY;
    public int centerZ;
    public String dim = "";
    public int size;
    public long pvpFreeUntil;
    /** Тик старта матча: от него считаются трети и финал. */
    public long matchStartTick;
    /** Фактическое минимальное расстояние между базами в этом матче. */
    public int spread;
    /** Публикация координат игроков на 1/3 матча. */
    public boolean playersLeaked;
    /** Публикация точных координат маяков на 2/3 матча. */
    public boolean beaconsLeaked;
    /** Узел в центре карты: включается перед концом финала и даёт очки за удержание. */
    public boolean nodeActive;
    public int nodeX, nodeZ;
    /** События вечера: когда следующее и до какого тика эфир молчит. */
    public long nextEventTick;
    public long silenceUntil;
    /** Вышки связи: ставим один раз за матч, чтобы не строить их повторно. */
    public boolean towersPlaced;
    public int towerClockVersion;
    public final java.util.List<BlockPos> towers = new java.util.ArrayList<>();
    public final java.util.List<TowerInfo> towerInfos = new java.util.ArrayList<>();
    public final java.util.List<PendingBase> pendingBases = new java.util.ArrayList<>();
    public final java.util.List<SectorIntel> sectorIntel = new java.util.ArrayList<>();
    public static final class SectorIntel {
        public String crew = "", source = "";
        public int col, row, players, beacons;
        public long seenTick, expiresTick;

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("crew", crew); tag.putString("source", source);
            tag.putInt("col", col); tag.putInt("row", row);
            tag.putInt("players", players); tag.putInt("beacons", beacons);
            tag.putLong("seen", seenTick); tag.putLong("expires", expiresTick);
            return tag;
        }

        public static SectorIntel load(CompoundTag tag) {
            SectorIntel intel = new SectorIntel();
            intel.crew = tag.getString("crew"); intel.source = tag.getString("source");
            intel.col = tag.getInt("col"); intel.row = tag.getInt("row");
            intel.players = tag.getInt("players"); intel.beacons = tag.getInt("beacons");
            intel.seenTick = tag.getLong("seen"); intel.expiresTick = tag.getLong("expires");
            return intel;
        }
    }
    public static final class PendingBase {
        public String crew = "";
        public int x, z;
        public int resolvedX, resolvedY, resolvedZ;
        public boolean resolved;
        public boolean starterPlaced;
        public float yaw;
        public final java.util.List<UUID> players = new java.util.ArrayList<>();

        public PendingBase() {}
        public PendingBase(String crew, int x, int z, float yaw, java.util.List<UUID> players) {
            this.crew = crew == null ? "" : crew;
            this.x = x;
            this.z = z;
            this.yaw = yaw;
            if (players != null) this.players.addAll(players);
        }
    }
    public static final class TowerInfo {
        public BlockPos pos;
        public String owner = "";
        public long disabledUntil;
        public long nextCryptoTick;
        public long nextSectorTick;
        public long hackStartTick;
        public int hackDuration;
        public UUID hacker;
        public String hackCrew = "";
        public TowerInfo(BlockPos pos) { this.pos = pos; }
    }
    /** Процедурные точки интереса: АЗС, склад, шахта и котельная. */
    public boolean poisPlaced;
    public boolean poiCleanupPending;
    public boolean cleanupPending;
    public int poiPlacementIndex, poiAttempt;
    public int poiPlacementRetries;
    public final List<PoiInfo> pois = new ArrayList<>();
    public static final class PoiInfo {
        public final String type;
        public final BlockPos pos;
        public PoiInfo(String type, BlockPos pos) {
            this.type = type == null ? "" : type;
            this.pos = pos;
        }
    }
    /** Тик следующего аирдропа. Ноль — аирдропы выключены. */
    public long nextAirdropTick;
    // An unfinished chunk request can choose a fresh column when the world reloads.
    public BlockPos pendingAirdropColumn;
    /** Когда отрядам добавятся новые задания (общий таймер). */
    public long nextContractTick;
    /** Бункеры баз: {x, z, нижний слой, верхний слой}. После матча их засыпаем. */
    public final List<int[]> bunkers = new ArrayList<>();
    public boolean borderSaved;
    public double prevSize = 5.9999968E7;
    public double prevCenterX;
    public double prevCenterZ;
    public boolean keepSaved;
    public boolean prevKeepInv;
    public final Map<UUID, Drop> drops = new HashMap<>();
    public final Map<String, Drop> anchors = new HashMap<>();
    public final Map<UUID, Boolean> kitted = new HashMap<>();

    // Match timing (ticks)
    public long matchEndTick;
    public long finalEndTick;
    public boolean finalActive;
    public boolean ended;

    // Team state
    public final Map<String, Integer> teamScores = new HashMap<>();
    public final Map<String, BlockPos> teamBeacons = new HashMap<>();
    public final Map<String, BeaconState> beaconStates = new HashMap<>();
    public final Map<String, Integer> teamColorIdx = new HashMap<>();
    public final Set<String> eliminatedTeams = new HashSet<>();

    public static final class BeaconState {
        public int tier = 1;
        public int integrity;
        public int maxIntegrity;
        public long lastDamageTick;
        public boolean destroyed;
        public BlockPos supplyChest;

        public CompoundTag save(String crew) {
            CompoundTag tag = new CompoundTag();
            tag.putString("crew", crew);
            tag.putInt("tier", tier);
            tag.putInt("hp", integrity);
            tag.putInt("max", maxIntegrity);
            tag.putLong("damage", lastDamageTick);
            if (supplyChest != null) tag.putLong("supplyChest", supplyChest.asLong());
            tag.putBoolean("destroyed", destroyed);
            return tag;
        }

        public static BeaconState load(CompoundTag tag) {
            BeaconState state = new BeaconState();
            state.tier = Math.max(1, tag.getInt("tier"));
            state.integrity = Math.max(0, tag.getInt("hp"));
            state.maxIntegrity = Math.max(0, tag.getInt("max"));
            state.lastDamageTick = tag.getLong("damage");
            if (tag.contains("supplyChest")) state.supplyChest = BlockPos.of(tag.getLong("supplyChest"));
            state.destroyed = tag.getBoolean("destroyed");
            return state;
        }
    }

    // Контракты отрядов: живут одну катку, сбрасываются на старте
    public final List<Contract> contracts = new ArrayList<>();
    public int contractSeq = 1;

    // Player beds & state
    public final Map<UUID, BlockPos> bedPositions = new HashMap<>();
    public final Map<UUID, DownedState> downedPlayers = new HashMap<>();
    public final Set<UUID> reviveUsed = new HashSet<>();
    public final Set<UUID> permanentDead = new HashSet<>();
    public final Map<UUID, String> playerCrew = new HashMap<>();
    public final Map<UUID, Integer> playerColorIdx = new HashMap<>();
    public final Map<UUID, Integer> playerModes = new HashMap<>();
    public int playerModeVersion;

    // Статистика катки (показывается в сводке)
    public final Map<UUID, Stats> stats = new HashMap<>();
    public static class Stats {
        public int traces, towers, kills, deaths, cryptoEarned;
        public String title = "";
    }
    public Stats stats(UUID id) { return stats.computeIfAbsent(id, k -> new Stats()); }

    // Пошаговое размещение схронов
    public int cacheTick;
    /** Число подряд отклонённых позиций для текущего схрона. */
    public int cachePlacementRetries;
    public int cacheTotal;
    /** Множитель наполнения одного схрона под размер текущей катки. */
    public double lootScale = 1.0;
    /** Текущая волна схронов: 0 — ранняя, 1 — средняя, 2 — поздняя. */
    public int cacheWave;
    /** Границы волн в массиве cachePositions: {конец ранней, конец средней, конец поздней}. */
    public int[] cacheMarks = new int[]{0, 0, 0};
    public BlockPos[] cachePositions = new BlockPos[0];
    /** Поставленные модом схроны: после матча их надо убрать из мира. */
    public final List<BlockPos> cacheChests = new ArrayList<>();

    public static MatchData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MatchData::load, MatchData::new, "blackchannel_match");
    }

    public static MatchData load(CompoundTag tag) {
        MatchData data = new MatchData();
        data.schemaVersion = tag.contains("schemaVersion") ? tag.getInt("schemaVersion") : 1;
        data.fieldRules = tag.getBoolean("fieldRules");
        data.starterCaches = tag.getInt("starterCaches");
        ListTag decoys = tag.getList("decoys", Tag.TAG_COMPOUND);
        for (int i = 0; i < decoys.size(); i++) {
            CompoundTag row = decoys.getCompound(i);
            if (row.hasUUID("owner")) data.decoys.put(BlockPos.of(row.getLong("pos")),
                    new Decoy(row.getUUID("owner"), row.getLong("reboot"), row.getLong("expires")));
        }
        CompoundTag reconnect = tag.getCompound("reconnectUntil");
        for (String id : reconnect.getAllKeys()) data.reconnectUntil.put(UUID.fromString(id), reconnect.getLong(id));
        if (tag.contains("previousDamage")) {
            data.previousDamage = tag.getDouble("previousDamage");
            data.previousSafeZone = tag.getDouble("previousSafeZone");
            data.previousWarning = tag.getInt("previousWarning");
        }
        data.phase = tag.getInt("phase");
        data.active = tag.getBoolean("active");
        data.centerSet = tag.getBoolean("centerSet");
        data.centerX = tag.getInt("cx");
        data.centerY = tag.getInt("cy");
        data.centerZ = tag.getInt("cz");
        data.dim = tag.getString("dim");
        data.size = tag.getInt("size");
        data.pvpFreeUntil = tag.getLong("pvpFree");
        data.matchStartTick = tag.getLong("matchStart");
        data.spread = tag.getInt("spread");
        data.playersLeaked = tag.getBoolean("leakPlayers");
        data.beaconsLeaked = tag.getBoolean("leakBeacons");
        data.nodeActive = tag.getBoolean("nodeActive");
        data.nodeX = tag.getInt("nodeX");
        data.nodeZ = tag.getInt("nodeZ");
        data.nextEventTick = tag.getLong("nextEvent");
        data.silenceUntil = tag.getLong("silenceUntil");
        data.towersPlaced = tag.getBoolean("towersPlaced");
        data.towerClockVersion = tag.getInt("towerClockVersion");
        for (long packed : tag.getLongArray("towers")) data.towers.add(BlockPos.of(packed));
        ListTag ti = tag.getList("towerInfos", Tag.TAG_COMPOUND);
        for (int i = 0; i < ti.size(); i++) {
            CompoundTag c = ti.getCompound(i);
            TowerInfo inf = new TowerInfo(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
            inf.owner = c.getString("owner");
            inf.disabledUntil = c.getLong("dis");
            inf.nextCryptoTick = c.getLong("nc");
            inf.nextSectorTick = c.getLong("ns");
            inf.hackStartTick = c.getLong("hs");
            inf.hackDuration = c.getInt("hd");
            if (c.hasUUID("hp")) inf.hacker = c.getUUID("hp");
            inf.hackCrew = c.getString("hc");
            data.towerInfos.add(inf);
        }
        // миграция: если старые towers есть, а infos нет — создать
        if (data.towerInfos.isEmpty() && !data.towers.isEmpty()) { for (BlockPos pos : data.towers) data.towerInfos.add(new TowerInfo(pos)); }
        ListTag pending = tag.getList("pendingBases", Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            CompoundTag row = pending.getCompound(i);
            PendingBase base = new PendingBase();
            base.crew = row.getString("crew");
            base.x = row.getInt("x");
            base.z = row.getInt("z");
            base.yaw = row.getFloat("yaw");
            base.starterPlaced = row.getBoolean("starterPlaced");
            base.resolved = row.getBoolean("resolved");
            base.resolvedX = row.getInt("resolvedX");
            base.resolvedY = row.getInt("resolvedY");
            base.resolvedZ = row.getInt("resolvedZ");
            ListTag players = row.getList("players", Tag.TAG_COMPOUND);
            for (int j = 0; j < players.size(); j++) {
                CompoundTag player = players.getCompound(j);
                if (player.hasUUID("id")) base.players.add(player.getUUID("id"));
            }
            if (!base.crew.isEmpty()) data.pendingBases.add(base);
        }
        ListTag sectors = tag.getList("sectorIntel", Tag.TAG_COMPOUND);
        for (int i = 0; i < sectors.size(); i++) {
            SectorIntel intel = SectorIntel.load(sectors.getCompound(i));
            if (!intel.crew.isEmpty()) data.sectorIntel.add(intel);
        }
        data.poisPlaced = tag.getBoolean("poisPlaced");
        data.poiCleanupPending = tag.getBoolean("poiCleanupPending");
        data.cleanupPending = tag.getBoolean("cleanupPending");
        data.poiAttempt = tag.getInt("poiAttempt");
        data.poiPlacementIndex = tag.getInt("poiPlacementIndex");
        data.poiPlacementRetries = tag.getInt("poiPlacementRetries");
        ListTag poiList = tag.getList("pois", Tag.TAG_COMPOUND);
        for (int i = 0; i < poiList.size(); i++) {
            CompoundTag c = poiList.getCompound(i);
            data.pois.add(new PoiInfo(c.getString("type"),
                    new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"))));
        }
        data.nextAirdropTick = tag.getLong("nextAirdrop");
        data.nextContractTick = tag.getLong("nextContract");
        data.bunkers.clear();
        for (Tag element : tag.getList("bunkers", Tag.TAG_INT_ARRAY)) {
            int[] box = ((IntArrayTag) element).getAsIntArray();
            if (box.length == 4) data.bunkers.add(box);
        }
        data.borderSaved = tag.getBoolean("borderSaved");
        data.prevSize = tag.contains("prevSize") ? tag.getDouble("prevSize") : 5.9999968E7;
        data.prevCenterX = tag.getDouble("prevCx");
        data.prevCenterZ = tag.getDouble("prevCz");
        data.keepSaved = tag.getBoolean("keepSaved");
        data.prevKeepInv = tag.getBoolean("prevKeep");
        data.matchEndTick = tag.getLong("matchEnd");
        data.finalEndTick = tag.getLong("finalEnd");
        data.finalActive = tag.getBoolean("finalActive");
        readDrops(tag.getList("drops", Tag.TAG_COMPOUND), data.drops);
        ListTag anchors = tag.getList("anchors", Tag.TAG_COMPOUND);
        for (int i = 0; i < anchors.size(); i++) {
            CompoundTag row = anchors.getCompound(i);
            data.anchors.put(row.getString("key"), Drop.load(row));
        }
        ListTag kits = tag.getList("kits", Tag.TAG_COMPOUND);
        for (int i = 0; i < kits.size(); i++) {
            CompoundTag row = kits.getCompound(i);
            if (row.hasUUID("id")) data.kitted.put(row.getUUID("id"), true);
        }
        readScores(tag.getList("scores", Tag.TAG_COMPOUND), data.teamScores);
        readBeacons(tag.getList("beacons", Tag.TAG_COMPOUND), data.teamBeacons);
        ListTag beaconStates = tag.getList("beaconStates", Tag.TAG_COMPOUND);
        for (int i = 0; i < beaconStates.size(); i++) {
            CompoundTag row = beaconStates.getCompound(i);
            String crew = row.getString("crew");
            if (!crew.isEmpty()) data.beaconStates.put(crew, BeaconState.load(row));
        }
        readColorIdx(tag.getList("colors", Tag.TAG_COMPOUND), data.teamColorIdx);
        readBeds(tag.getList("beds", Tag.TAG_COMPOUND), data.bedPositions);
        readDowned(tag.getList("downed", Tag.TAG_COMPOUND), data.downedPlayers);
        readUUIDSet(tag.getList("reviveUsed", Tag.TAG_COMPOUND), data.reviveUsed, "id");
        readUUIDSet(tag.getList("dead", Tag.TAG_COMPOUND), data.permanentDead, "id");
        readUUIDMap(tag.getList("crew", Tag.TAG_COMPOUND), data.playerCrew);
        readUUIDIntMap(tag.getList("pcolors", Tag.TAG_COMPOUND), data.playerColorIdx);
        readUUIDIntMap(tag.getList("pmodes", Tag.TAG_COMPOUND), data.playerModes);
        data.playerModeVersion = tag.getInt("pmodeVersion");
        ListTag stats = tag.getList("stats", Tag.TAG_COMPOUND);
        for (int i = 0; i < stats.size(); i++) {
            CompoundTag row = stats.getCompound(i);
            if (!row.hasUUID("id")) continue;
            Stats value = new Stats();
            value.traces = row.getInt("traces");
            value.towers = row.getInt("towers");
            value.kills = row.getInt("kills");
            value.deaths = row.getInt("deaths");
            value.cryptoEarned = row.getInt("crypto");
            value.title = row.getString("title");
            data.stats.put(row.getUUID("id"), value);
        }
        data.cacheTick = tag.getInt("cacheTick");
        data.cachePlacementRetries = tag.getInt("cachePlacementRetries");
        data.cacheTotal = tag.getInt("cacheTotal");
        data.cacheWave = tag.getInt("cacheWave");
        data.lootScale = tag.contains("lootScale") ? tag.getDouble("lootScale") : 1.0;
        if (tag.contains("cacheMarks")) {
            int[] marks = tag.getIntArray("cacheMarks");
            if (marks.length == 3) data.cacheMarks = marks;
        }
        ListTag cpos = tag.getList("cachePos", Tag.TAG_COMPOUND);
        data.cachePositions = new BlockPos[cpos.size()];
        for (int i = 0; i < cpos.size(); i++) {
            CompoundTag c = cpos.getCompound(i);
            data.cachePositions[i] = new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
        }
        ListTag chests = tag.getList("cacheChests", Tag.TAG_COMPOUND);
        for (int i = 0; i < chests.size(); i++) {
            CompoundTag c = chests.getCompound(i);
            data.cacheChests.add(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
        }
        ListTag elim = tag.getList("eliminated", Tag.TAG_STRING);
        for (int i = 0; i < elim.size(); i++) data.eliminatedTeams.add(elim.getString(i));
        ListTag contracts = tag.getList("contracts", Tag.TAG_COMPOUND);
        for (int i = 0; i < contracts.size(); i++) data.contracts.add(Contract.load(contracts.getCompound(i)));
        data.contractSeq = Math.max(1, tag.getInt("contractSeq"));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("schemaVersion", 2);
        tag.putBoolean("fieldRules", fieldRules);
        tag.putInt("starterCaches", starterCaches);
        ListTag contacts = new ListTag();
        decoys.forEach((pos, decoy) -> {
            CompoundTag row = new CompoundTag();
            row.putLong("pos", pos.asLong());
            row.putUUID("owner", decoy.owner());
            row.putLong("reboot", decoy.rebootUntil());
            row.putLong("expires", decoy.expires());
            contacts.add(row);
        });
        tag.put("decoys", contacts);
        tag.putDouble("previousDamage", previousDamage);
        tag.putDouble("previousSafeZone", previousSafeZone);
        tag.putInt("previousWarning", previousWarning);
        CompoundTag reconnect = new CompoundTag();
        reconnectUntil.forEach((id, until) -> reconnect.putLong(id.toString(), until));
        tag.put("reconnectUntil", reconnect);
        tag.putInt("phase", phase);
        tag.putBoolean("active", active);
        tag.putBoolean("centerSet", centerSet);
        tag.putInt("cx", centerX);
        tag.putInt("cy", centerY);
        tag.putInt("cz", centerZ);
        tag.putString("dim", dim == null ? "" : dim);
        tag.putInt("size", size);
        tag.putLong("pvpFree", pvpFreeUntil);
        tag.putLong("matchStart", matchStartTick);
        tag.putInt("spread", spread);
        tag.putBoolean("leakPlayers", playersLeaked);
        tag.putBoolean("leakBeacons", beaconsLeaked);
        tag.putBoolean("nodeActive", nodeActive);
        tag.putInt("nodeX", nodeX);
        tag.putInt("nodeZ", nodeZ);
        tag.putLong("nextEvent", nextEventTick);
        tag.putLong("silenceUntil", silenceUntil);
        tag.putBoolean("towersPlaced", towersPlaced);
        tag.putInt("towerClockVersion", towerClockVersion);
        long[] packed = new long[towers.size()];
        for (int i = 0; i < towers.size(); i++) packed[i] = towers.get(i).asLong();
        tag.putLongArray("towers", packed);
        ListTag tInfos = new ListTag();
        for (TowerInfo inf : towerInfos) {
            CompoundTag c = new CompoundTag();
            c.putInt("x", inf.pos.getX());
            c.putInt("y", inf.pos.getY());
            c.putInt("z", inf.pos.getZ());
            c.putString("owner", inf.owner == null ? "" : inf.owner);
            c.putLong("dis", inf.disabledUntil);
            c.putLong("nc", inf.nextCryptoTick);
            c.putLong("ns", inf.nextSectorTick);
            c.putLong("hs", inf.hackStartTick);
            c.putInt("hd", inf.hackDuration);
            if (inf.hacker != null) c.putUUID("hp", inf.hacker);
            c.putString("hc", inf.hackCrew == null ? "" : inf.hackCrew);
            tInfos.add(c);
        }
        tag.put("towerInfos", tInfos);
        ListTag pending = new ListTag();
        for (PendingBase base : pendingBases) {
            CompoundTag row = new CompoundTag();
            row.putString("crew", base.crew);
            row.putInt("x", base.x);
            row.putInt("z", base.z);
            row.putFloat("yaw", base.yaw);
            row.putBoolean("starterPlaced", base.starterPlaced);
            row.putBoolean("resolved", base.resolved);
            row.putInt("resolvedX", base.resolvedX);
            row.putInt("resolvedY", base.resolvedY);
            row.putInt("resolvedZ", base.resolvedZ);
            ListTag players = new ListTag();
            for (UUID id : base.players) {
                CompoundTag player = new CompoundTag();
                player.putUUID("id", id);
                players.add(player);
            }
            row.put("players", players);
            pending.add(row);
        }
        tag.put("pendingBases", pending);
        ListTag sectors = new ListTag();
        for (SectorIntel intel : sectorIntel) sectors.add(intel.save());
        tag.put("sectorIntel", sectors);
        tag.putBoolean("poisPlaced", poisPlaced);
        tag.putBoolean("poiCleanupPending", poiCleanupPending);
        tag.putBoolean("cleanupPending", cleanupPending);
        tag.putInt("poiAttempt", poiAttempt);
        tag.putInt("poiPlacementIndex", poiPlacementIndex);
        tag.putInt("poiPlacementRetries", poiPlacementRetries);
        ListTag poiList = new ListTag();
        for (PoiInfo info : pois) {
            if (info == null || info.pos == null) continue;
            CompoundTag c = new CompoundTag();
            c.putString("type", info.type);
            c.putInt("x", info.pos.getX());
            c.putInt("y", info.pos.getY());
            c.putInt("z", info.pos.getZ());
            poiList.add(c);
        }
        tag.put("pois", poiList);
        tag.putLong("nextAirdrop", nextAirdropTick);
        tag.putLong("nextContract", nextContractTick);
        ListTag bunkers = new ListTag();
        for (int[] box : this.bunkers) bunkers.add(new IntArrayTag(box));
        tag.put("bunkers", bunkers);
        tag.putBoolean("borderSaved", borderSaved);
        tag.putDouble("prevSize", prevSize);
        tag.putDouble("prevCx", prevCenterX);
        tag.putDouble("prevCz", prevCenterZ);
        tag.putBoolean("keepSaved", keepSaved);
        tag.putBoolean("prevKeep", prevKeepInv);
        tag.putLong("matchEnd", matchEndTick);
        tag.putLong("finalEnd", finalEndTick);
        tag.putBoolean("finalActive", finalActive);
        ListTag drops = new ListTag();
        for (Map.Entry<UUID, Drop> entry : this.drops.entrySet()) drops.add(entry.getValue().save(entry.getKey()));
        tag.put("drops", drops);
        ListTag anchors = new ListTag();
        for (Map.Entry<String, Drop> entry : this.anchors.entrySet()) {
            CompoundTag row = entry.getValue().save(null);
            row.putString("key", entry.getKey());
            anchors.add(row);
        }
        tag.put("anchors", anchors);
        ListTag kits = new ListTag();
        for (UUID id : kitted.keySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("id", id);
            kits.add(row);
        }
        tag.put("kits", kits);
        tag.put("scores", writeScores(teamScores));
        tag.put("beacons", writeBeacons(teamBeacons));
        ListTag beaconStates = new ListTag();
        for (var entry : this.beaconStates.entrySet()) beaconStates.add(entry.getValue().save(entry.getKey()));
        tag.put("beaconStates", beaconStates);
        tag.put("colors", writeColorIdx(teamColorIdx));
        tag.put("beds", writeBeds(bedPositions));
        tag.put("downed", writeDowned(downedPlayers));
        tag.put("reviveUsed", writeUUIDSet(reviveUsed, "id"));
        tag.put("dead", writeUUIDSet(permanentDead, "id"));
        tag.put("crew", writeUUIDMap(playerCrew));
        tag.put("pcolors", writeUUIDIntMap(playerColorIdx));
        tag.put("pmodes", writeUUIDIntMap(playerModes));
        tag.putInt("pmodeVersion", playerModeVersion);
        ListTag stats = new ListTag();
        for (Map.Entry<UUID, Stats> entry : this.stats.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("id", entry.getKey());
            Stats value = entry.getValue();
            row.putInt("traces", value.traces);
            row.putInt("towers", value.towers);
            row.putInt("kills", value.kills);
            row.putInt("deaths", value.deaths);
            row.putInt("crypto", value.cryptoEarned);
            row.putString("title", value.title == null ? "" : value.title);
            stats.add(row);
        }
        tag.put("stats", stats);
        tag.putInt("cacheTick", cacheTick);
        tag.putInt("cachePlacementRetries", cachePlacementRetries);
        tag.putInt("cacheTotal", cacheTotal);
        tag.putInt("cacheWave", cacheWave);
        tag.putDouble("lootScale", lootScale);
        tag.putIntArray("cacheMarks", cacheMarks);
        ListTag cpos = new ListTag();
        for (BlockPos p : cachePositions) {
            if (p == null) {
                CompoundTag c = new CompoundTag();
                c.putInt("x", 0); c.putInt("y", 0); c.putInt("z", 0);
                cpos.add(c);
            } else {
                CompoundTag c = new CompoundTag();
                c.putInt("x", p.getX()); c.putInt("y", p.getY()); c.putInt("z", p.getZ());
                cpos.add(c);
            }
        }
        tag.put("cachePos", cpos);
        ListTag chests = new ListTag();
        for (BlockPos p : cacheChests) {
            if (p == null) continue;
            CompoundTag c = new CompoundTag();
            c.putInt("x", p.getX());
            c.putInt("y", p.getY());
            c.putInt("z", p.getZ());
            chests.add(c);
        }
        tag.put("cacheChests", chests);
        ListTag elim = new ListTag();
        for (String code : eliminatedTeams) elim.add(net.minecraft.nbt.StringTag.valueOf(code));
        tag.put("eliminated", elim);
        ListTag contractList = new ListTag();
        for (Contract contract : contracts) contractList.add(contract.save());
        tag.put("contracts", contractList);
        tag.putInt("contractSeq", contractSeq);
        return tag;
    }

    public boolean inside(BlockPos pos) {
        if (size < 2) return true;
        int half = size / 2;
        return Math.abs(pos.getX() - centerX) <= half && Math.abs(pos.getZ() - centerZ) <= half;
    }

    public int baseGap() {
        if (size < 1) return 80;
        return Math.max(80, size * 400 / 2500);
    }

    public int getScore(String crew) {
        if (crew == null || crew.isEmpty()) return 0;
        return teamScores.getOrDefault(crew, 0);
    }

    public int getAliveCount(MinecraftServer server) {
        int alive = 0;
        for (UUID id : playerCrew.keySet()) {
            if (!permanentDead.contains(id) && !downedPlayers.containsKey(id)) {
                alive++;
            }
        }
        return alive;
    }

    /** Команда ещё в игре: есть хотя бы один игрок, который не погиб окончательно. */
    public boolean teamAlive(String crew) {
        if (crew == null || crew.isEmpty()) return false;
        for (Map.Entry<UUID, String> e : playerCrew.entrySet()) {
            if (!e.getValue().equals(crew)) continue;
            if (!permanentDead.contains(e.getKey())) return true;
        }
        return false;
    }

    /** Коды команд, которые ещё в игре. */
    public Set<String> aliveTeams() {
        Set<String> out = new HashSet<>();
        for (String crew : teamScores.keySet()) {
            if (teamAlive(crew)) out.add(crew);
        }
        return out;
    }

    public void addScore(String crew, int delta) {
        if (crew == null || crew.isEmpty()) return;
        teamScores.merge(crew, delta, Integer::sum);
        setDirty();
    }

    public boolean setBed(UUID player, BlockPos pos) {
        BlockPos next = pos == null ? null : pos.immutable();
        BlockPos previous = bedPositions.get(player);
        if (java.util.Objects.equals(previous, next)) return false;
        if (next == null) bedPositions.remove(player);
        else bedPositions.put(player, next);
        setDirty();
        return true;
    }

    public BlockPos getBed(UUID player) {
        return bedPositions.get(player);
    }

    public void setBeacon(String crew, BlockPos pos) {
        if (pos == null) teamBeacons.remove(crew);
        else teamBeacons.put(crew, pos.immutable());
        setDirty();
    }

    public BlockPos getBeacon(String crew) {
        return teamBeacons.get(crew);
    }

    public BeaconState beaconState(String crew) {
        return beaconStates.computeIfAbsent(crew == null ? "" : crew, key -> new BeaconState());
    }

    public void down(UUID player, DownedState state) {
        downedPlayers.put(player, state);
    }

    public DownedState getDowned(UUID player) {
        return downedPlayers.get(player);
    }

    public void clearDowned(UUID player) {
        downedPlayers.remove(player);
    }

    private static void readDrops(ListTag list, Map<UUID, Drop> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            if (!row.hasUUID("id")) continue;
            into.put(row.getUUID("id"), Drop.load(row));
        }
    }

    private static void readScores(ListTag list, Map<String, Integer> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            into.put(c.getString("k"), c.getInt("s"));
        }
    }

    private static ListTag writeScores(Map<String, Integer> map) {
        ListTag out = new ListTag();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("k", e.getKey());
            c.putInt("s", e.getValue());
            out.add(c);
        }
        return out;
    }

    private static void readBeacons(ListTag list, Map<String, BlockPos> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            into.put(c.getString("k"), new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
        }
    }

    private static ListTag writeBeacons(Map<String, BlockPos> map) {
        ListTag out = new ListTag();
        for (Map.Entry<String, BlockPos> e : map.entrySet()) {
            BlockPos p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putString("k", e.getKey());
            c.putInt("x", p.getX());
            c.putInt("y", p.getY());
            c.putInt("z", p.getZ());
            out.add(c);
        }
        return out;
    }

    private static void readColorIdx(ListTag list, Map<String, Integer> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            into.put(c.getString("k"), c.getInt("v"));
        }
    }

    private static ListTag writeColorIdx(Map<String, Integer> map) {
        ListTag out = new ListTag();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("k", e.getKey());
            c.putInt("v", e.getValue());
            out.add(c);
        }
        return out;
    }

    private static void readBeds(ListTag list, Map<UUID, BlockPos> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.hasUUID("id")) into.put(c.getUUID("id"), new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
        }
    }

    private static ListTag writeBeds(Map<UUID, BlockPos> map) {
        ListTag out = new ListTag();
        for (Map.Entry<UUID, BlockPos> e : map.entrySet()) {
            BlockPos p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            c.putInt("x", p.getX());
            c.putInt("y", p.getY());
            c.putInt("z", p.getZ());
            out.add(c);
        }
        return out;
    }

    private static void readDowned(ListTag list, Map<UUID, DownedState> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (!c.hasUUID("id")) continue;
            DownedState s = new DownedState();
            s.downedAtTick = c.getLong("t");
            s.killerHandle = c.getString("kh");
            s.killerCrew = c.getString("kc");
            s.pos = new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
            s.x = c.contains("px") ? c.getDouble("px") : s.pos.getX() + 0.5D;
            s.y = c.contains("py") ? c.getDouble("py") : s.pos.getY();
            s.z = c.contains("pz") ? c.getDouble("pz") : s.pos.getZ() + 0.5D;
            s.yaw = c.getFloat("yaw");
            s.dim = c.getString("d");
            s.respawnKind = c.getString("rk");
            if (c.contains("rx")) s.respawnPos = new BlockPos(c.getInt("rx"), c.getInt("ry"), c.getInt("rz"));
            into.put(c.getUUID("id"), s);
        }
    }

    private static ListTag writeDowned(Map<UUID, DownedState> map) {
        ListTag out = new ListTag();
        for (Map.Entry<UUID, DownedState> e : map.entrySet()) {
            DownedState s = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            c.putLong("t", s.downedAtTick);
            c.putString("kh", s.killerHandle == null ? "" : s.killerHandle);
            c.putString("kc", s.killerCrew == null ? "" : s.killerCrew);
            c.putInt("x", s.pos.getX());
            c.putInt("y", s.pos.getY());
            c.putInt("z", s.pos.getZ());
            c.putDouble("px", s.x);
            c.putDouble("py", s.y);
            c.putDouble("pz", s.z);
            c.putFloat("yaw", s.yaw);
            c.putString("d", s.dim == null ? "" : s.dim);
            c.putString("rk", s.respawnKind == null ? "" : s.respawnKind);
            if (s.respawnPos != null) {
                c.putInt("rx", s.respawnPos.getX());
                c.putInt("ry", s.respawnPos.getY());
                c.putInt("rz", s.respawnPos.getZ());
            }
            out.add(c);
        }
        return out;
    }

    private static void readUUIDSet(ListTag list, Set<UUID> into, String keyName) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.hasUUID(keyName)) into.add(c.getUUID(keyName));
        }
    }

    private static ListTag writeUUIDSet(Set<UUID> set, String keyName) {
        ListTag out = new ListTag();
        for (UUID id : set) {
            CompoundTag c = new CompoundTag();
            c.putUUID(keyName, id);
            out.add(c);
        }
        return out;
    }

    private static void readUUIDMap(ListTag list, Map<UUID, String> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.hasUUID("id")) into.put(c.getUUID("id"), c.getString("v"));
        }
    }

    private static ListTag writeUUIDMap(Map<UUID, String> map) {
        ListTag out = new ListTag();
        for (Map.Entry<UUID, String> e : map.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            c.putString("v", e.getValue() == null ? "" : e.getValue());
            out.add(c);
        }
        return out;
    }

    private static void readUUIDIntMap(ListTag list, Map<UUID, Integer> into) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (c.hasUUID("id")) into.put(c.getUUID("id"), c.getInt("v"));
        }
    }

    private static ListTag writeUUIDIntMap(Map<UUID, Integer> map) {
        ListTag out = new ListTag();
        for (Map.Entry<UUID, Integer> e : map.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.getKey());
            c.putInt("v", e.getValue());
            out.add(c);
        }
        return out;
    }

    public static final class Drop {
        public int x;
        public int y;
        public int z;
        public float yaw;

        public CompoundTag save(UUID id) {
            CompoundTag tag = new CompoundTag();
            if (id != null) tag.putUUID("id", id);
            tag.putInt("x", x);
            tag.putInt("y", y);
            tag.putInt("z", z);
            tag.putFloat("yaw", yaw);
            return tag;
        }

        public static Drop load(CompoundTag tag) {
            Drop drop = new Drop();
            drop.x = tag.getInt("x");
            drop.y = tag.getInt("y");
            drop.z = tag.getInt("z");
            drop.yaw = tag.getFloat("yaw");
            return drop;
        }

        public static Drop at(int x, int y, int z, float yaw) {
            Drop drop = new Drop();
            drop.x = x;
            drop.y = y;
            drop.z = z;
            drop.yaw = yaw;
            return drop;
        }
    }

    public static final class DownedState {
        public long downedAtTick;
        public String killerHandle = "";
        public String killerCrew = "";
        public BlockPos pos;
        public double x, y, z;
        public float yaw;
        public String dim = "";
        /** Куда игрок вернётся после ранения: кровать или маяк. */
        public BlockPos respawnPos;
        /** "bed" или "beacon". */
        public String respawnKind = "";
    }
}
