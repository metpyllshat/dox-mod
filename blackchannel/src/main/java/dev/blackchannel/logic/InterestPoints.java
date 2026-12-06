package dev.blackchannel.logic;

import dev.blackchannel.BlackChannelMod;
import dev.blackchannel.Config;
import dev.blackchannel.data.MatchData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Locale;

/** Compact industrial landmarks placed for one match and removed with it. */
public final class InterestPoints {
    public enum Type {
        GAS("gas", 13, 9, 8),
        WAREHOUSE("warehouse", 13, 11, 8),
        MINE("mine", 11, 9, 8),
        POWER("power", 11, 11, 11);

        private final String id;
        private final int width;
        private final int depth;
        private final int height;

        Type(String id, int width, int depth, int height) {
            this.id = id;
            this.width = width;
            this.depth = depth;
            this.height = height;
        }

        public String id() { return id; }

        static Type byId(String id) {
            if (id != null) {
                for (Type type : values()) if (type.id.equals(id.toLowerCase(Locale.ROOT))) return type;
            }
            return null;
        }
    }

    private static final int ATTEMPTS = 72;
    private static final int SEARCH_ROUNDS = 8;
    private static boolean chunkPending;

    private InterestPoints() {}

    /** Places at most one landmark per call so distant chunk generation cannot stall a tick. */
    public static boolean placeStep(ServerLevel level, MatchData match) {
        if (match.poiCleanupPending) return false;
        int configured = Config.POI_ENABLED.get() ? Config.POI_COPIES.get() : 0;
        int copies = configured <= 0 ? 0 : Math.min(configured, Math.max(1, match.size / 500));
        int total = Type.values().length * copies;
        if (total <= 0 || match.poiPlacementIndex >= total) return true;

        int index = match.poiPlacementIndex;
        Type type = Type.values()[index % Type.values().length];
        RandomSource random = RandomSource.create(level.getSeed()
                ^ ((long) match.centerX << 32) ^ match.centerZ ^ (0x9E3779B97F4A7C15L * (index + 1L))
                ^ (0xD1B54A32D192ED03L * (match.poiPlacementRetries + 1L)));
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            chunkPending = false;
            double baseAngle = Math.PI * 2.0 * index / Math.max(1, total);
            double arc = match.poiPlacementRetries < 3 ? Math.PI / Math.max(2, total / 2) : Math.PI * 2;
            double angle = baseAngle + (random.nextDouble() - 0.5D) * arc;
            double radius = Math.max(48.0D, match.size * (0.20D + random.nextDouble() * 0.18D));
            int x = match.centerX + (int) Math.round(Math.cos(angle) * radius);
            int z = match.centerZ + (int) Math.round(Math.sin(angle) * radius);
            // All current footprints fit inside one chunk; keep their load ticket and terrain check together.
            x = (x & ~15) + 8;
            z = (z & ~15) + 8;
            if (attempt < match.poiAttempt) continue;
            match.poiAttempt = attempt;
            boolean allowPlatform = match.poiPlacementRetries >= SEARCH_ROUNDS - 1;
            BlockPos site = findSite(level, match, type, x, z, allowPlatform);
            if (site == null) {
                if (chunkPending) return false;
                continue;
            }
            build(level, match, type, site);
            match.pois.add(new MatchData.PoiInfo(type.id, site.immutable()));
            match.poiPlacementIndex++;
            match.poiAttempt = 0;
            match.poiPlacementRetries = 0;
            match.setDirty();
            BlackChannelMod.LOGGER.info("BlackChannel: POI {} placed at {} {} {}", type.id, site.getX(), site.getY(), site.getZ());
            return match.poiPlacementIndex >= total;
        }

        match.poiAttempt = 0;
        match.poiPlacementRetries++;
        if (match.poiPlacementRetries < SEARCH_ROUNDS) {
            BlackChannelMod.LOGGER.warn("BlackChannel: POI {} site search retry {}/{}",
                    type.id, match.poiPlacementRetries, SEARCH_ROUNDS);
            match.setDirty();
            return false;
        }
        BlackChannelMod.LOGGER.warn("BlackChannel: POI {} found no suitable site after {} rounds",
                type.id, SEARCH_ROUNDS);
        match.poiPlacementRetries = 0;
        match.poiPlacementIndex++;
        match.setDirty();
        return match.poiPlacementIndex >= total;
    }

    private static BlockPos findSite(ServerLevel level, MatchData match, Type type, int x, int z, boolean allowPlatform) {
        int hx = type.width / 2;
        int hz = type.depth / 2;
        int half = match.size / 2 - Math.max(hx, hz) - 8;
        if (Math.abs(x - match.centerX) > half || Math.abs(z - match.centerZ) > half) return null;
        int baseDistance = Math.min(Config.POI_BASE_DISTANCE.get(), Math.max(40, match.size / 4));
        int towerSpacing = Math.min(Config.POI_SPACING.get(), Math.max(32, match.size / 5));
        int poiSpacing = Math.min(Config.POI_SPACING.get(), Math.max(48, match.size / 3));
        double relax = Math.max(0.35, 1 - match.poiPlacementRetries * 0.1);
        towerSpacing = Math.max(22, (int) (towerSpacing * relax));
        poiSpacing = Math.max(32, (int) (poiSpacing * relax));
        baseDistance = Math.max(32, (int) (baseDistance * relax));
        for (BlockPos beacon : match.teamBeacons.values()) if (flatDistance(beacon, x, z) < baseDistance) return null;
        if (nearBase(match, x, z, baseDistance)) return null;
        for (BlockPos tower : match.towers) {
            if (flatDistance(tower, x, z) < towerSpacing) return null;
        }
        for (MatchData.PoiInfo info : match.pois) {
            if (info != null && info.pos != null && flatDistance(info.pos, x, z) < poiSpacing) return null;
        }
        // Cache positions are planned before POIs and may be placed in a later wave.
        for (BlockPos cache : match.cachePositions) {
            if (cache != null && Math.abs(cache.getX() - x) <= hx + 8 && Math.abs(cache.getZ() - z) <= hz + 8) {
                return null;
            }
        }

        int minChunkX = (x - hx) >> 4;
        int maxChunkX = (x + hx) >> 4;
        int minChunkZ = (z - hz) >> 4;
        int maxChunkZ = (z + hz) >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int status = Minigame.chunkStatus(level, cx, cz);
                if (status != Minigame.CHUNK_READY) {
                    chunkPending = status == Minigame.CHUNK_WAIT;
                    return null;
                }
                level.getChunk(cx, cz);
            }
        }

        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                BlockPos ground = new BlockPos(x + dx, y, z + dz);
                BlockState state = level.getBlockState(ground);
                if (!allowPlatform && (!state.getFluidState().isEmpty()
                        || !state.isFaceSturdy(level, ground, Direction.UP))) return null;
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
        }
        if ((!allowPlatform && maxY - minY > 1) || maxY + type.height + 2 >= level.getMaxBuildHeight()) return null;

        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                for (int dy = 1; dy <= type.height + 1; dy++) {
                    BlockPos check = new BlockPos(x + dx, maxY + dy, z + dz);
                    BlockState state = level.getBlockState(check);
                    if (level.getBlockEntity(check) != null || !replaceable(state)) return null;
                }
            }
        }
        return new BlockPos(x, maxY, z);
    }

    private static boolean replaceable(BlockState state) {
        return state.isAir() || state.canBeReplaced() || state.is(BlockTags.LEAVES);
    }

    private static boolean nearBase(MatchData match, int x, int z, int distance) {
        for (MatchData.Drop drop : match.anchors.values()) {
            if (drop != null && Math.hypot(drop.x - x, drop.z - z) < distance) return true;
        }
        return false;
    }

    public static boolean occupies(MatchData match, BlockPos pos, int margin) {
        if (match == null || pos == null) return false;
        for (MatchData.PoiInfo info : match.pois) {
            if (info == null || info.pos == null) continue;
            Type type = Type.byId(info.type);
            if (type == null) continue;
            if (Math.abs(pos.getX() - info.pos.getX()) <= type.width / 2 + margin
                    && Math.abs(pos.getZ() - info.pos.getZ()) <= type.depth / 2 + margin) return true;
        }
        return false;
    }

    private static double flatDistance(BlockPos pos, int x, int z) {
        return Math.hypot(pos.getX() - x, pos.getZ() - z);
    }

    private static void build(ServerLevel level, MatchData match, Type type, BlockPos site) {
        clearVolume(level, site, type);
        switch (type) {
            case GAS -> buildGas(level, site);
            case WAREHOUSE -> buildWarehouse(level, site);
            case MINE -> buildMine(level, site);
            case POWER -> buildPower(level, site);
        }
        BlockPos[] chests = switch (type) {
            case WAREHOUSE -> new BlockPos[]{site.offset(-4, 2, 3), site.offset(4, 2, 4), site.offset(4, 2, -3)};
            case POWER -> new BlockPos[]{site.offset(-4, 2, 4), site.offset(0, 2, 4)};
            case GAS -> new BlockPos[]{site.offset(5, 2, 3), site.offset(2, 2, 3)};
            case MINE -> new BlockPos[]{site.offset(-1, 2, 3), site.offset(1, 2, 3)};
        };
        int chance = switch (type) {
            case WAREHOUSE -> Config.WAREHOUSE_CHANCE.get();
            case POWER -> Config.POWER_CHANCE.get();
            default -> 0;
        };
        int reward = LootDraw.rewardChest(chance, chests.length, level.getRandom()::nextInt);
        for (int i = 0; i < chests.length; i++) chest(level, chests[i], type, i == reward);
    }

    private static void clearVolume(ServerLevel level, BlockPos site, Type type) {
        int hx = type.width / 2;
        int hz = type.depth / 2;
        for (int x = -hx; x <= hx; x++) {
            for (int z = -hz; z <= hz; z++) {
                for (int y = 1; y <= type.height + 1; y++) set(level, site, x, y, z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void buildGas(ServerLevel level, BlockPos o) {
        fill(level, o, -6, 1, -4, 6, 1, 4, Blocks.SMOOTH_STONE.defaultBlockState());
        // Shop at the back, with a service exit and a large front window.
        fill(level, o, 1, 2, 0, 6, 5, 4, Blocks.WHITE_CONCRETE.defaultBlockState());
        fill(level, o, 2, 2, 1, 5, 4, 3, Blocks.AIR.defaultBlockState());
        fill(level, o, 2, 2, 0, 2, 3, 0, Blocks.AIR.defaultBlockState());
        fill(level, o, 4, 3, 0, 5, 4, 0, Blocks.GLASS_PANE.defaultBlockState());
        fill(level, o, 5, 2, 4, 5, 3, 4, Blocks.AIR.defaultBlockState());
        fill(level, o, 1, 5, 0, 6, 5, 4, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, 2, 6, 1, 5, 6, 3, Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
        fill(level, o, 3, 2, 2, 5, 2, 2, Blocks.POLISHED_ANDESITE.defaultBlockState());

        // Red/white canopy and two exposed fuel pumps create the combat lane.
        fill(level, o, -6, 6, -3, 0, 6, 2, Blocks.WHITE_CONCRETE.defaultBlockState());
        fill(level, o, -6, 6, -3, 0, 6, -3, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, -6, 6, 2, 0, 6, 2, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, -6, 6, -3, -6, 6, 2, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, 0, 6, -3, 0, 6, 2, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, -5, 2, -2, -5, 5, -2, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, -1, 2, 1, -1, 5, 1, Blocks.IRON_BARS.defaultBlockState());
        pump(level, o, -4, 2, 0);
        pump(level, o, -1, 2, -1);
        fill(level, o, 5, 2, -3, 6, 7, -3, Blocks.RED_CONCRETE.defaultBlockState());
        fill(level, o, 5, 4, -3, 6, 5, -3, Blocks.WHITE_CONCRETE.defaultBlockState());
    }

    private static void pump(ServerLevel level, BlockPos o, int x, int y, int z) {
        set(level, o, x, y, z, Blocks.RED_CONCRETE.defaultBlockState());
        set(level, o, x, y + 1, z, Blocks.WHITE_CONCRETE.defaultBlockState());
        set(level, o, x, y + 2, z, Blocks.IRON_TRAPDOOR.defaultBlockState());
    }

    private static void buildWarehouse(ServerLevel level, BlockPos o) {
        fill(level, o, -6, 1, -5, 6, 1, 5, Blocks.STONE_BRICKS.defaultBlockState());
        // Brick lower walls, grey upper walls and orange belt make it readable from afar.
        for (int y = 2; y <= 6; y++) {
            BlockState wall = y <= 4 ? Blocks.BRICKS.defaultBlockState()
                    : (y == 6 ? Blocks.ORANGE_CONCRETE.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState());
            fill(level, o, -6, y, -5, 6, y, -5, wall);
            fill(level, o, -6, y, 5, 6, y, 5, wall);
            fill(level, o, -6, y, -5, -6, y, 5, wall);
            fill(level, o, 6, y, -5, 6, y, 5, wall);
        }
        fill(level, o, -2, 2, -5, 2, 5, -5, Blocks.AIR.defaultBlockState());
        fill(level, o, 6, 2, 2, 6, 3, 3, Blocks.AIR.defaultBlockState());
        fill(level, o, -6, 7, -5, 6, 7, 5, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        // Two rack rows leave a long, dangerous central firing lane.
        rack(level, o, -4, -1, -1, 3);
        rack(level, o, 3, -1, 4, 3);
        fill(level, o, 2, 2, 3, 5, 4, 4, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, 3, 2, 3, 4, 3, 4, Blocks.GLASS_PANE.defaultBlockState());
        set(level, o, 2, 2, 3, Blocks.AIR.defaultBlockState());
        set(level, o, -4, 2, 2, Blocks.HAY_BLOCK.defaultBlockState());
        set(level, o, 4, 2, -2, Blocks.OAK_PLANKS.defaultBlockState());
    }

    private static void rack(ServerLevel level, BlockPos o, int x1, int z1, int x2, int z2) {
        fill(level, o, x1, 2, z1, x1, 5, z2, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        fill(level, o, x2, 2, z1, x2, 5, z2, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        fill(level, o, x1, 3, z1, x2, 3, z2, Blocks.SPRUCE_SLAB.defaultBlockState());
        fill(level, o, x1, 5, z1, x2, 5, z2, Blocks.SPRUCE_SLAB.defaultBlockState());
    }

    private static void buildMine(ServerLevel level, BlockPos o) {
        fill(level, o, -5, 1, -4, 5, 1, 4, Blocks.GRAVEL.defaultBlockState());
        // Artificial rock mound, then carve a main tunnel and a side escape.
        fill(level, o, -5, 2, -1, 5, 3, 4, Blocks.STONE.defaultBlockState());
        fill(level, o, -4, 4, 0, 4, 5, 4, Blocks.COBBLESTONE.defaultBlockState());
        fill(level, o, -2, 6, 2, 2, 7, 4, Blocks.ANDESITE.defaultBlockState());
        fill(level, o, -2, 2, -2, 2, 4, 3, Blocks.AIR.defaultBlockState());
        fill(level, o, 2, 2, 2, 5, 3, 3, Blocks.AIR.defaultBlockState());
        fill(level, o, 0, 2, -4, 0, 2, 3, Blocks.RAIL.defaultBlockState());
        for (int z : new int[]{-1, 2}) {
            fill(level, o, -2, 2, z, -2, 5, z, Blocks.SPRUCE_LOG.defaultBlockState());
            fill(level, o, 2, 2, z, 2, 5, z, Blocks.SPRUCE_LOG.defaultBlockState());
            fill(level, o, -2, 5, z, 2, 5, z, Blocks.SPRUCE_LOG.defaultBlockState());
        }
        fill(level, o, -3, 2, -3, -3, 7, -3, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        fill(level, o, 3, 2, -3, 3, 7, -3, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        fill(level, o, -3, 7, -3, 3, 7, -3, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        fill(level, o, 0, 5, -3, 0, 6, -3, Blocks.CHAIN.defaultBlockState());
        set(level, o, 0, 4, -3, Blocks.GRINDSTONE.defaultBlockState());
    }

    private static void buildPower(ServerLevel level, BlockPos o) {
        fill(level, o, -5, 1, -5, 5, 1, 5, Blocks.GRAVEL.defaultBlockState());
        // Boiler house with two exits.
        fill(level, o, -5, 2, -1, 1, 6, 5, Blocks.BRICKS.defaultBlockState());
        fill(level, o, -4, 2, 0, 0, 5, 4, Blocks.AIR.defaultBlockState());
        fill(level, o, -3, 2, -1, -3, 3, -1, Blocks.AIR.defaultBlockState());
        fill(level, o, 1, 2, 3, 1, 3, 3, Blocks.AIR.defaultBlockState());
        fill(level, o, -5, 7, -1, 1, 7, 5, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        set(level, o, -3, 2, 2, Blocks.BLAST_FURNACE.defaultBlockState());
        set(level, o, -1, 2, 2, Blocks.BLAST_FURNACE.defaultBlockState());
        fill(level, o, -3, 3, 2, -3, 5, 2, Blocks.CUT_COPPER.defaultBlockState());
        fill(level, o, -1, 3, 2, -1, 5, 2, Blocks.CUT_COPPER.defaultBlockState());
        set(level, o, -2, 1, 2, Blocks.MAGMA_BLOCK.defaultBlockState());
        // Twin smokestacks are the landmark silhouette.
        fill(level, o, -4, 8, 4, -4, 10, 4, Blocks.BRICKS.defaultBlockState());
        fill(level, o, 0, 8, 4, 0, 10, 4, Blocks.BRICKS.defaultBlockState());
        set(level, o, -4, 11, 4, Blocks.CAMPFIRE.defaultBlockState());
        set(level, o, 0, 11, 4, Blocks.CAMPFIRE.defaultBlockState());

        // Fenced substation yard and waist-high transformer cover.
        fill(level, o, -5, 2, -5, 5, 3, -5, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, -5, 2, -5, -5, 3, 5, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, 5, 2, -5, 5, 3, 5, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, 2, 2, 5, 5, 3, 5, Blocks.IRON_BARS.defaultBlockState());
        fill(level, o, 2, 2, -5, 3, 3, -5, Blocks.AIR.defaultBlockState());
        transformer(level, o, 3, -1);
        transformer(level, o, 3, 2);
    }

    private static void transformer(ServerLevel level, BlockPos o, int x, int z) {
        fill(level, o, x, 2, z, x + 1, 2, z + 1, Blocks.POLISHED_ANDESITE.defaultBlockState());
        fill(level, o, x, 3, z, x + 1, 3, z + 1, Blocks.CUT_COPPER.defaultBlockState());
        set(level, o, x, 4, z, Blocks.LIGHTNING_ROD.defaultBlockState());
        set(level, o, x + 1, 4, z + 1, Blocks.LIGHTNING_ROD.defaultBlockState());
    }

    private static void chest(ServerLevel level, BlockPos pos, Type type, boolean rare) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), 3);
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
        chest.setCustomName(Component.translatable("container.blackchannel.poi." + type.id));
        chest.getPersistentData().putBoolean("bcRare", rare);
        chest.getPersistentData().putString("bcLootPool", "poi_" + type.id);
        chest.setChanged();
        Minigame.queuePoiLoot(pos, type.id);
    }

    public static void destroyAll(ServerLevel level, MatchData match) {
        ArrayList<MatchData.PoiInfo> remaining = new ArrayList<>();
        for (MatchData.PoiInfo info : match.pois) {
            if (info == null || info.pos == null) continue;
            Type type = Type.byId(info.type);
            if (type == null) {
                BlackChannelMod.LOGGER.warn("BlackChannel: forgetting unknown POI type {} at {}", info.type, info.pos);
                continue;
            }
            try {
                int hx = type.width / 2;
                int hz = type.depth / 2;
                for (int cx = (info.pos.getX() - hx) >> 4; cx <= (info.pos.getX() + hx) >> 4; cx++) {
                    for (int cz = (info.pos.getZ() - hz) >> 4; cz <= (info.pos.getZ() + hz) >> 4; cz++) level.getChunk(cx, cz);
                }
                clearVolume(level, info.pos, type);
                AABB area = new AABB(info.pos.getX() - hx - 1, info.pos.getY(), info.pos.getZ() - hz - 1,
                        info.pos.getX() + hx + 2, info.pos.getY() + type.height + 3, info.pos.getZ() + hz + 2);
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area)) item.discard();
            } catch (RuntimeException error) {
                remaining.add(info);
                BlackChannelMod.LOGGER.warn("BlackChannel: failed to remove POI {} at {}", info.type, info.pos, error);
            }
        }
        match.pois.clear();
        match.pois.addAll(remaining);
        if (remaining.isEmpty()) {
            match.poiPlacementIndex = 0;
            match.poiAttempt = 0;
            match.poiPlacementRetries = 0;
            match.poisPlaced = false;
            match.poiCleanupPending = false;
        } else {
            // Keep the records for the next cleanup attempt instead of orphaning structures.
            match.poisPlaced = true;
            match.poiCleanupPending = true;
        }
        match.setDirty();
    }

    private static BlockPos local(BlockPos origin, int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    private static void set(ServerLevel level, BlockPos origin, int x, int y, int z, BlockState state) {
        BlockPos pos = local(origin, x, y, z);
        if (state.isAir() && level.getBlockEntity(pos) instanceof Container container) {
            container.clearContent();
        }
        level.setBlock(pos, state, 3);
    }

    private static void fill(ServerLevel level, BlockPos origin, int x1, int y1, int z1,
                             int x2, int y2, int z2, BlockState state) {
        int minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
        int minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) set(level, origin, x, y, z, state);
            }
        }
    }
}
