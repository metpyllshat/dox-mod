package dev.blackchannel.logic;

import dev.blackchannel.data.MatchData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Chooses missing cover from the actual site and uses the player's 2x2 crafting grid. */
final class DuelFort {
    private final DuelPlayer bot;
    private final DuelNavigation nav;
    private final DuelLog log;
    private final Map<BlockPos, Integer> retry = new HashMap<>();
    private BlockPos approach;
    private int nextAction, nextInspection, approachSince;

    DuelFort(DuelPlayer bot, DuelNavigation nav, DuelLog log) {
        this.bot = bot;
        this.nav = nav;
        this.log = log;
    }

    boolean secure(MatchData match, BlockPos home, BlockPos bed) {
        if (bed == null || home == null || bot.tickCount < nextInspection
                || bot.distanceToSqr(Vec3.atCenterOf(home)) > 20 * 20) return false;
        if (bot.tickCount < nextAction) return true;
        Direction entry = Direction.getNearest(bed.getX() - home.getX(), 0, bed.getZ() - home.getZ());
        BlockPos first = null, target = null;
        BlockHitResult hit = null;
        for (int height = 0; height < 2 && hit == null; height++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (side == entry) continue;
                BlockPos pos = home.relative(side).above(height);
                if (!match.inside(pos) || !bot.level().getBlockState(pos).canBeReplaced()
                        || !bot.level().getFluidState(pos).isEmpty()
                        || !bot.level().getBlockState(pos.below()).isFaceSturdy(bot.level(), pos.below(), Direction.UP)) continue;
                if (retry.getOrDefault(pos, 0) > bot.tickCount) continue;
                if (first == null) first = pos;
                if (!bot.getBoundingBox().intersects(new AABB(pos))) hit = placementFace(pos);
                if (hit != null) { target = pos; break; }
            }
        }
        if (first == null) {
            nextInspection = bot.tickCount + 40;
            approach = null;
            return false;
        }
        if (!bot.equip(s -> s.is(ItemTags.PLANKS) && s.getItem() instanceof BlockItem)) {
            if (!craftPlanks()) { nextInspection = bot.tickCount + 100; return false; }
            log.goal("Делаю доски для защиты маяка.");
            nextAction = bot.tickCount + 5;
            return true;
        }
        log.goal("Закрываю открытые стороны маяка, оставляю проход к кровати.");
        if (hit == null) {
            Direction side = Direction.getNearest(first.getX() - home.getX(), 0, first.getZ() - home.getZ());
            BlockPos stand = home.relative(side, 2);
            if (!stand.equals(approach)) { approach = stand; approachSince = bot.tickCount; nav.reset(); }
            if (!nav.walk(stand) || bot.tickCount - approachSince > 90) {
                retry.put(first, bot.tickCount + 60);
                approach = null;
            }
            return true;
        }
        approach = null;
        bot.halt();
        bot.face(hit.getLocation());
        bot.setShiftKeyDown(true);
        try {
            bot.gameMode.useItemOn(bot, bot.serverLevel(), bot.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        } finally {
            bot.setShiftKeyDown(false);
        }
        if (bot.level().getBlockState(target).canBeReplaced()) retry.put(target, bot.tickCount + 60);
        else {
            bot.swing(InteractionHand.MAIN_HAND);
            log.event("Поставил защитный блок у маяка.");
        }
        nextAction = bot.tickCount + 6;
        return true;
    }

    private BlockHitResult placementFace(BlockPos target) {
        Vec3 eyes = bot.getEyePosition();
        for (Direction side : Direction.values()) {
            BlockPos support = target.relative(side);
            if (bot.level().getBlockState(support).getCollisionShape(bot.level(), support).isEmpty()) continue;
            Vec3 inward = Vec3.atLowerCornerOf(side.getNormal());
            Vec3 point = Vec3.atCenterOf(target).add(inward.scale(.5));
            if (eyes.distanceToSqr(point) > 4.5 * 4.5) continue;
            BlockHitResult hit = bot.level().clip(new ClipContext(eyes, point.add(inward.scale(.02)),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, bot));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support)
                    && hit.getDirection() == side.getOpposite()) return hit;
        }
        return null;
    }

    private boolean craftPlanks() {
        var menu = bot.inventoryMenu;
        if (bot.containerMenu != menu || !menu.getCarried().isEmpty()) return false;
        for (int i = 1; i <= 4; i++) if (menu.getSlot(i).hasItem()) return false;
        for (int i = 9; i < 45; i++) {
            ItemStack source = menu.getSlot(i).getItem();
            if (!source.is(ItemTags.LOGS)) continue;
            int count = Math.min(2, source.getCount());
            menu.clicked(i, 0, ClickType.PICKUP, bot);
            for (int j = 0; j < count; j++) menu.clicked(1, 1, ClickType.PICKUP, bot);
            if (!menu.getCarried().isEmpty()) menu.clicked(i, 0, ClickType.PICKUP, bot);
            if (menu.getSlot(0).getItem().is(ItemTags.PLANKS)) menu.clicked(0, 0, ClickType.QUICK_MOVE, bot);
            boolean crafted = menu.getSlot(1).getItem().getCount() < count;
            if (menu.getSlot(1).hasItem()) {
                menu.clicked(1, 0, ClickType.PICKUP, bot);
                menu.clicked(i, 0, ClickType.PICKUP, bot);
            }
            return crafted;
        }
        return false;
    }
}
