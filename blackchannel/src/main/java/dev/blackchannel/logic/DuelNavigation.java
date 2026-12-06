package dev.blackchannel.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** The unspawned walker supplies vanilla's terrain costs. The actual player walks each step. */
final class DuelNavigation {
    private final DuelPlayer bot;
    private final Zombie walker;
    private final GroundPathNavigation planner;
    private Path path;
    private BlockPos goal;
    private Vec3 sample;
    private int nextPlan, sampleAt, stalled;

    DuelNavigation(DuelPlayer bot) {
        this.bot = bot;
        walker = new Zombie(EntityType.ZOMBIE, bot.level());
        planner = (GroundPathNavigation) walker.getNavigation();
        planner.setCanFloat(true);
        planner.setCanOpenDoors(false);
    }

    boolean walk(BlockPos destination) {
        if (goal == null || goal.distSqr(destination) > 4) {
            goal = destination;
            path = null;
            nextPlan = 0;
            stalled = 0;
            sample = bot.position();
            sampleAt = bot.tickCount;
        }
        if (bot.tickCount - sampleAt >= 40) {
            stalled = bot.position().distanceToSqr(sample) < .8 ? stalled + 1 : 0;
            sample = bot.position();
            sampleAt = bot.tickCount;
            if (stalled >= 3) { reset(); return false; }
        }
        if (bot.tickCount >= nextPlan) {
            walker.setPos(bot.getX(), bot.getY(), bot.getZ());
            walker.setOnGround(bot.onGround());
            Vec3 delta = Vec3.atBottomCenterOf(destination).subtract(bot.position());
            BlockPos step = destination;
            if (delta.horizontalDistance() > 23) {
                var ahead = bot.position().add(delta.scale(23 / delta.horizontalDistance()));
                step = surface(BlockPos.containing(ahead));
            }
            path = planner.createPath(step, 0);
            nextPlan = bot.tickCount + 15;
        }
        Vec3 waypoint = Vec3.atBottomCenterOf(destination);
        if (path != null) {
            while (!path.isDone()) {
                var node = Vec3.atBottomCenterOf(path.getNextNodePos());
                if (node.subtract(bot.position()).horizontalDistanceSqr() > .36 || node.y > bot.getY() + .85) {
                    waypoint = node;
                    break;
                }
                path.advance();
            }
        }
        if (bot.onGround() && (path == null || path.isDone())) {
            Vec3 delta = waypoint.subtract(bot.position());
            Vec3 probe = bot.position().add(new Vec3(delta.x, 0, delta.z).normalize().scale(1.2));
            BlockPos foot = BlockPos.containing(probe);
            if (bot.level().getFluidState(foot).is(net.minecraft.tags.FluidTags.LAVA)
                    || (bot.level().isEmptyBlock(foot.below()) && bot.level().isEmptyBlock(foot.below(2))
                    && bot.level().isEmptyBlock(foot.below(3)))) { bot.halt(); return true; }
        }
        steer(waypoint, true);
        return true;
    }

    BlockPos surface(BlockPos at) {
        if (!bot.level().hasChunkAt(at)) return new BlockPos(at.getX(), bot.getBlockY(), at.getZ());
        return bot.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    void steer(Vec3 point, boolean sprint) {
        Vec3 delta = point.subtract(bot.position());
        bot.face(new Vec3(point.x, bot.getEyeY(), point.z));
        bot.setSprinting(sprint && !bot.isInWater());
        bot.zza = 1;
        bot.setJumping(bot.isInWater() || (bot.onGround() && (bot.horizontalCollision || delta.y > .55)));
    }

    void reset() { goal = null; path = null; bot.halt(); }
}
