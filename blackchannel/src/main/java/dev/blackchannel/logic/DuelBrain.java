package dev.blackchannel.logic;

import dev.blackchannel.Config;
import dev.blackchannel.data.MatchData;
import dev.blackchannel.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.*;

import java.util.HashMap;
import java.util.Map;

final class DuelBrain {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private final DuelPlayer bot;
    private final DuelLog log;
    private final DuelNavigation nav;
    private final DuelWeapons weapons;
    private final DuelFort fort;
    private long alarmUntil;
    private final Map<BlockPos, Integer> skip = new HashMap<>();
    private BlockPos chest, lastSeen, patrol, raid, deck, leaving, airdrop;
    private int lastContact = -1000, baseRetry, raidTicks;
    private long visitedIntel = -1;
    private int elapsedTicks;
    private BlockPos signal, cover, baseApproach;
    private int scanAfter, digTicks, searchUntil;
    private boolean seenSinceSample;

    DuelBrain(DuelPlayer bot, DuelLog log) {
        this.bot = bot;
        this.log = log;
        nav = new DuelNavigation(bot);
        weapons = new DuelWeapons(bot);
        fort = new DuelFort(bot, nav, log);
    }

    void alarm() {
        long now = bot.level().getGameTime();
        if (now >= alarmUntil) log.event("Сработала тревога базы.");
        alarmUntil = now + 1200;
    }

    void announcedDrop(BlockPos spot) { airdrop = spot; }

    void tick(MatchData match, ServerPlayer enemy) {
        if (enemy == null) { bot.halt(); return; }
        boolean fighting = bot.isAlive() && !bot.isSpectator() && !Minigame.isDowned(bot);
        boolean sees = fighting && enemy.level() == bot.level() && enemy.isAlive() && !enemy.isSpectator()
                && !enemy.isInvisible() && bot.distanceToSqr(enemy) < 64 * 64 && bot.hasLineOfSight(enemy);
        if (sees) {
            if (log.firstContact < 0) log.firstContact = log.seconds;
            if (bot.tickCount - lastContact > 100) log.fights++;
            lastContact = bot.tickCount;
            lastSeen = enemy.blockPosition();
            seenSinceSample = true;
        }
        if (++elapsedTicks % 20 == 0) {
            log.second(seenSinceSample);
            seenSinceSample = false;
            skip.values().removeIf(until -> until <= bot.tickCount);
        }
        if (!fighting) {
            log.goal("Жду возвращения в бой.");
            nav.reset();
            weapons.lower();
            if (Minigame.isDowned(bot) && bot.tickCount % 20 == 0 && bot.equip(s -> s.is(ModContent.DEFIB.get()))) Minigame.selfDefib(bot);
            return;
        }
        String crew = match.playerCrew.get(bot.getUUID());
        if (crew == null) { bot.halt(); return; }
        var home = match.getBeacon(crew);
        boolean alarm = !match.finalActive && home != null && bot.level().getGameTime() < alarmUntil;
        if (alarm && (!sees || !nearby(home, 22) || bot.level().getGameTime() < match.pvpFreeUntil || Minigame.isDowned(enemy))) {
            weapons.lower();
            if (bot.isUsingItem()) bot.stopUsingItem();
            if (leaving == null) for (var t : match.towerInfos) {
                if (flatDistance(t.pos) < 5.8 && bot.getY() > t.pos.getY()+2) { leaving=t.pos; deck=null; break; }
            }
            if (leaving != null && leaveTower()) return;
            log.goal("Тревога. Возвращаюсь защищать свой маяк.");
            if (!nearby(home, 5)) nav.walk(home);
            else {
                bot.halt();
                if (bot.tickCount % 15 == 0) bot.setYRot(bot.getYRot()+55);
            }
            return;
        }
        if (sees && bot.level().getGameTime() >= match.pvpFreeUntil && !Minigame.isDowned(enemy)) {
            if (bot.isUsingItem() && !bot.getUseItem().is(Items.BOW)) bot.stopUsingItem();
            log.goal("Вижу соперника и вступаю в бой.");
            if (bot.distanceToSqr(enemy) > 7 && bot.distanceToSqr(enemy) <= 40 * 40 && weapons.ranged(enemy, log)) return;
            weapons.lower();
            bot.equip(s -> s.getItem() instanceof SwordItem || s.getItem() instanceof AxeItem);
            if (bot.distanceToSqr(enemy) > 2.85 * 2.85) nav.walk(enemy.blockPosition());
            else {
                bot.halt();
                bot.face(enemy.getEyePosition());
                if (bot.getAttackStrengthScale(.5f) >= .94f) { bot.attack(enemy); bot.swing(HAND); }
            }
            return;
        }
        weapons.lower();
        if (bot.isUsingItem()) { bot.halt(); return; }
        if (bot.getFoodData().getFoodLevel() <= 16 && bot.equip(ItemStack::isEdible)) {
            log.goal("Ем, пока вокруг тихо.");
            bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), HAND);
            return;
        }
        if (!match.finalActive && match.fieldRules && match.getBeacon(crew) == null && !match.beaconState(crew).destroyed
                && bot.tickCount >= baseRetry && foundBase(match, crew)) return;
        if (!match.finalActive && fort.secure(match, home, match.getBed(bot.getUUID()))) return;
        if (bot.tickCount % 10 == 0 && raid == null) {
            for (var e : match.teamBeacons.entrySet()) {
                if (!crew.equals(e.getKey()) && available(e.getValue()) && nearby(e.getValue(), 28) && visible(e.getValue())) {
                    raid = e.getValue(); break;
                }
            }
        }
        if (raid != null && raid(match)) return;
        if (!sees && lastSeen != null && (nearby(lastSeen, 3) || bot.tickCount - lastContact >= 110)) lastSeen = null;
        if (lastSeen != null && !sees) {
            log.goal("Проверяю место, где потерял соперника из виду.");
            if (!nav.walk(lastSeen)) lastSeen = null;
            return;
        }
        if (deck != null) {
            var held = match.towerInfos.stream().filter(t -> t.pos.equals(deck)).findFirst().orElse(null);
            if (held == null || flatDistance(deck) > 6 || bot.getY() < deck.getY() + 3) deck = null;
            else if (match.finalActive || crew.equals(held.owner)) {
                if (crew.equals(held.owner)) log.event("Вышка под контролем моей команды.");
                leaving = deck;
                deck = null;
            }
        }
        if (leaving != null && leaveTower()) return;
        if (match.finalActive) {
            int radius = (int)Math.min(12, bot.level().getWorldBorder().getSize() / 4);
            patrol(match, Math.max(1, radius));
            return;
        }
        if (bot.tickCount % 12 == 0 && chest == null) chest = discoverChest();
        if (chest != null && loot()) return;
        if (!log.armed && log.loot == 0 && log.seconds < 90 && searchCache()) return;
        if (airdrop != null && available(airdrop)) {
            log.goal("Иду к объявленному сбросу груза.");
            if (nearby(airdrop, 4)) { chest = airdrop; airdrop = null; }
            else if (!move(airdrop, airdrop)) airdrop = null;
            return;
        }
        long now = bot.level().getGameTime();
        var intel = match.sectorIntel.stream().filter(i -> crew.equals(i.crew) && i.expiresTick > now && i.seenTick > visitedIntel)
                .max(java.util.Comparator.comparingLong(i -> i.seenTick)).orElse(null);
        if (intel != null) {
            int x = (int)Math.floor(match.centerX + ((intel.col + .5) / StrategicMap.GRID - .5) * match.size);
            int z = (int)Math.floor(match.centerZ + ((intel.row + .5) / StrategicMap.GRID - .5) * match.size);
            var sector = nav.surface(new BlockPos(x, bot.getBlockY(), z));
            log.goal("Ищу противника по засечке в секторе " + StrategicMap.name(intel.col, intel.row) + ".");
            if (nearby(sector, 5) || !available(sector) || !move(sector, sector)) visitedIntel = intel.seenTick;
            return;
        }
        var targetTower = match.towerInfos.stream().filter(t -> !crew.equals(t.owner) && available(t.pos)
                && t.disabledUntil <= bot.level().getGameTime()).min(java.util.Comparator.comparingDouble(t -> distance(t.pos))).orElse(null);
        var poi = match.pois.stream().filter(p -> available(p.pos))
                .min(java.util.Comparator.comparingDouble(p -> distance(p.pos))).orElse(null);
        if (targetTower != null && (poi == null || distance(targetTower.pos) < distance(poi.pos) * 1.8) && tower(targetTower, crew)) return;
        if (poi != null) {
            log.goal("Ищу припасы в точке интереса.");
            BlockPos inside = poi.pos.offset(0, 2, -2);
            if (nearby(inside, 2.4)) {
                chest = discoverChest();
                skip.put(poi.pos, bot.tickCount + 1800);
            } else move(inside, poi.pos);
            return;
        }
        patrol(match, Math.max(10, Math.min(match.size / 3, 75)));
    }

    private boolean foundBase(MatchData match, String crew) {
        BlockPos bed = match.getBed(bot.getUUID());
        if (bed != null) {
            if (!nearby(bed, 4)) {
                log.goal("Возвращаюсь к кровати, чтобы основать базу.");
                if (!move(bed, bed)) baseRetry = bot.tickCount + 200;
                return true;
            }
            if (!bot.equip(ItemStack::isEmpty)) return false;
            bot.halt();
            bot.setShiftKeyDown(true);
            try { click(bed); } finally { bot.setShiftKeyDown(false); }
            if (match.getBeacon(crew) != null) log.event("Основал базу у своей кровати.");
            baseRetry = bot.tickCount + 100;
            return true;
        }
        if (!bot.equip(s -> s.getItem() instanceof BedItem)) return false;
        if (baseApproach != null && !nearby(baseApproach, 1.15)) {
            log.goal("Иду на ровное место для базы.");
            if (!move(baseApproach, baseApproach)) baseApproach = null;
            return true;
        }
        baseApproach = null;
        log.goal("Выбираю место для кровати и маяка.");
        var level = bot.serverLevel();
        for (BlockPos foot : BlockPos.withinManhattan(bot.blockPosition(), 3, 2, 3)) {
            if (!nearby(foot, 3.8) || foot.distSqr(bot.blockPosition()) < 2) continue;
            var contact = Vec3.atBottomCenterOf(foot);
            bot.face(contact);
            Direction facing = bot.getDirection();
            if (!baseFits(match, foot, facing)) continue;
            bot.halt();
            var hit = new BlockHitResult(contact, Direction.UP, foot.below(), false);
            bot.gameMode.useItemOn(bot, level, bot.getMainHandItem(), HAND, hit);
            if (level.getBlockState(foot).getBlock() instanceof BedBlock) {
                if (match.getBed(bot.getUUID()) == null) match.setBed(bot.getUUID(), foot.immutable());
                return true;
            }
        }
        for (BlockPos column : BlockPos.withinManhattan(bot.blockPosition(), 8, 0, 8)) {
            BlockPos stand = nav.surface(column);
            if (!available(stand) || !match.inside(stand) || !Minigame.chestFits(level, stand)
                    || nearby(stand, 2) || Math.abs(stand.getY() - bot.getBlockY()) > 3) continue;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (!baseFits(match, stand.relative(dir, 2), dir)) continue;
                baseApproach = stand.immutable();
                return true;
            }
        }
        baseRetry = bot.tickCount + 50;
        return false;
    }

    private boolean baseFits(MatchData match, BlockPos foot, Direction facing) {
        var level = bot.serverLevel();
        for (int i = -1; i <= 1; i++) {
            BlockPos pos = foot.relative(facing, i);
            if (!match.inside(pos) || !Minigame.chestFits(level, pos)
                    || !level.getBlockState(pos.above()).canBeReplaced()
                    || bot.getBoundingBox().intersects(new AABB(pos))) return false;
        }
        return !Towers.isNearGeneratedTower(level, foot.relative(facing.getOpposite()), 1);
    }

    private boolean raid(MatchData m) {
        long shieldEnd = m.matchStartTick + Config.BEACON_SHIELD_SECONDS.get() * 20L;
        if (!bot.level().getBlockState(raid).is(ModContent.BEACON.get()) || bot.level().getGameTime() < shieldEnd) {
            skip.put(raid, bot.tickCount + 100); raid = null; raidTicks = 0; return false;
        }
        log.goal("Атакую обнаруженный маяк противника.");
        if (!nearby(raid, 4) || !visible(raid)) {
            raidTicks = 0;
            if (!move(raid, raid)) raid = null;
        } else {
            bot.halt(); bot.face(Vec3.atCenterOf(raid));
            var state = bot.level().getBlockState(raid);
            if (raidTicks == 0) {
                var pick = bot.getInventory().items.stream().filter(s -> s.getItem() instanceof PickaxeItem)
                        .max(java.util.Comparator.comparingDouble(s -> s.getDestroySpeed(state) * (s.isCorrectToolForDrops(state) ? 3.33 : 1)))
                        .orElse(ItemStack.EMPTY);
                if (!pick.isEmpty()) bot.equip(s -> s == pick);
            }
            if (++raidTicks * state.getDestroyProgress(bot, bot.level(), raid) >= 1) {
                bot.gameMode.destroyBlock(raid);
                if (!bot.level().getBlockState(raid).is(ModContent.BEACON.get())) log.event("Разрушил обнаруженный маяк противника.");
                raidTicks = 0;
            }
            if (bot.tickCount % 5 == 0) bot.swing(HAND);
        }
        return true;
    }

    private boolean tower(MatchData.TowerInfo t, String crew) {
        var base = t.pos;
        var terminal = Towers.terminalPos(t);
        if (nearby(terminal, 4) && visible(terminal)) {
            log.goal(crew.equals(t.owner) ? "Вышка уже наша." : "Взламываю терминал вышки.");
            deck = base;
            bot.halt();
            if (!crew.equals(t.owner)) {
                if (bot.tickCount % 12 == 0 && bot.equip(ItemStack::isEmpty)) click(terminal);
            } else leaving = base;
            if (bot.getY() >= base.getY() + Towers.HEIGHT && bot.onClimbable())
                nav.steer(Vec3.atBottomCenterOf(base.offset(1, Towers.HEIGHT + 2, 0)), false);
            return true;
        }
        log.goal("Иду захватывать вышку связи.");
        double shaft = flatDistance(base);
        if (shaft < .88 && bot.getY() < terminal.getY()) {
            nav.steer(Vec3.atBottomCenterOf(base.west()), false);
            bot.setJumping(true);
        } else if (bot.getY() < base.getY() + 4 && flatDistance(base.east(2)) < 1.15) {
            nav.steer(Vec3.atBottomCenterOf(base.above()), false);
        } else if (!move(base.offset(2, 1, 0), base)) return false;
        return true;
    }

    private boolean leaveTower() {
        var base = leaving;
        if (bot.getY() <= base.getY() + 1.6) {
            if (flatDistance(base) >= 1.6) { leaving = null; return false; }
            nav.steer(Vec3.atBottomCenterOf(base.offset(3, 1, 0)), false);
        } else if (flatDistance(base) <= .24) bot.halt();
        else {
            nav.steer(Vec3.atCenterOf(base), false);
            bot.zza = (float)Math.min(.8, flatDistance(base));
            bot.setJumping(false);
        }
        log.goal("Спускаюсь с вышки.");
        return true;
    }

    void detectorReading(long distance, int bearing, boolean here) {
        Vec3 forward = Vec3.directionFromRotation(0, bot.getYRot() + bearing * 45);
        signal = here ? bot.blockPosition() : BlockPos.containing(bot.position().add(forward.scale(distance)));
        searchUntil = bot.tickCount + 130;
    }

    private boolean searchCache() {
        if (bot.tickCount >= scanAfter && (signal == null || nearby(signal, 5) || bot.tickCount >= searchUntil) && cover == null) {
            if (!bot.equip(s -> s.is(ModContent.DETECTOR.get()))) return false;
            signal = null;
            bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), HAND);
            scanAfter = bot.tickCount + (signal == null ? 180 : 45);
        }
        if (signal == null || bot.tickCount > searchUntil + 50) { cover = null; return false; }
        log.goal("Ищу стартовый схрон по стрелке металлоискателя.");
        if (cover == null && nearby(signal, 5) && bot.tickCount % 4 == 0) {
            for (var p : BlockPos.withinManhattan(bot.blockPosition(), 4, 2, 4)) {
                if (p.distSqr(signal) <= 12 && nearby(p, 4) && visible(p)
                        && bot.level().getBlockState(p).is(net.minecraft.world.level.block.Blocks.COARSE_DIRT)) {
                    cover = p.immutable();
                    digTicks = 0;
                    break;
                }
            }
        }
        if (cover == null) {
            if (!nearby(signal, 1.5)) {
                if (!nav.walk(signal)) signal = null;
            } else bot.halt();
            return true;
        }
        if (!nearby(cover, 4) || !visible(cover)) { cover = null; return true; }
        bot.halt();
        bot.equip(s -> s.getItem() instanceof ShovelItem);
        bot.face(Vec3.atCenterOf(cover));
        var state = bot.level().getBlockState(cover);
        if (bot.tickCount % 5 == 0) bot.swing(HAND);
        if (++digTicks * state.getDestroyProgress(bot, bot.level(), cover) >= 1) {
            if (bot.gameMode.destroyBlock(cover) && bot.level().getBlockEntity(cover.below()) instanceof ChestBlockEntity) {
                chest = cover.below();
                log.event("Вскрыл схрон по сигналу детектора.");
            }
            cover = null;
            signal = null;
        }
        return true;
    }

    private BlockPos discoverChest() {
        BlockPos closest = null;
        var level = bot.serverLevel();
        var origin = bot.chunkPosition();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            var chunk = level.getChunkSource().getChunkNow(origin.x + dx, origin.z + dz);
            if (chunk == null) continue;
            for (var entry : chunk.getBlockEntities().entrySet()) {
                var pos = entry.getKey();
                if (entry.getValue() instanceof ChestBlockEntity && available(pos) && nearby(pos, 16)
                        && (closest == null || distance(pos) < distance(closest)) && visible(pos)) closest = pos;
            }
        }
        return closest;
    }

    private boolean loot() {
        if (!(bot.level().getBlockEntity(chest) instanceof ChestBlockEntity)) { chest = null; return false; }
        log.goal("Проверяю сундук с припасами.");
        if (!nearby(chest, 3.8) || !visible(chest)) {
            if (!move(chest, chest)) chest = null;
            return true;
        }
        bot.halt();
        click(chest);
        if (bot.containerMenu instanceof ChestMenu menu) {
            boolean took = false;
            for (int i = 0; i < menu.getContainer().getContainerSize(); i++)
                if (menu.getSlot(i).hasItem() && !menu.quickMoveStack(bot, i).isEmpty()) took = true;
            if (took) { log.loot++; log.event("Забрал добычу из сундука."); }
            bot.closeContainer();
        }
        skip.put(chest, bot.tickCount + 6000);
        chest = null;
        return true;
    }

    private void patrol(MatchData m, int radius) {
        log.goal(m.finalActive ? "Держусь в финальной зоне и ищу соперника." : "Проверяю подходы к центру арены.");
        if (patrol == null || nearby(patrol, 3) || Math.abs(patrol.getX() - m.centerX) > radius || Math.abs(patrol.getZ() - m.centerZ) > radius) {
            int x = m.centerX + bot.getRandom().nextInt(2 * radius + 1) - radius;
            int z = m.centerZ + bot.getRandom().nextInt(2 * radius + 1) - radius;
            patrol = nav.surface(new BlockPos(x, bot.getBlockY(), z));
        }
        if (!move(patrol, patrol)) patrol = null;
    }

    private boolean move(BlockPos destination, BlockPos landmark) {
        if (nav.walk(destination)) return true;
        skip.put(landmark, bot.tickCount + 600);
        log.blocked++;
        log.event("Не прошёл к цели " + landmark.toShortString() + ", меняю маршрут.");
        return false;
    }

    private void click(BlockPos pos) {
        var hit = ray(pos);
        if (!hit.getBlockPos().equals(pos) || hit.getType() != HitResult.Type.BLOCK) return;
        bot.face(hit.getLocation());
        bot.gameMode.useItemOn(bot, bot.serverLevel(), bot.getMainHandItem(), HAND, hit);
        bot.swing(HAND);
    }

    private BlockHitResult ray(BlockPos pos) {
        return bot.level().clip(new ClipContext(bot.getEyePosition(), Vec3.atCenterOf(pos).add(0,-.12,0),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, bot));
    }
    private boolean visible(BlockPos pos) { var hit = ray(pos); return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos); }
    private double distance(BlockPos p) { return bot.distanceToSqr(Vec3.atCenterOf(p)); }
    private boolean nearby(BlockPos p, double r) { return distance(p) <= r*r; }
    private double flatDistance(BlockPos p) { return Vec3.atCenterOf(p).subtract(bot.position()).horizontalDistance(); }
    private boolean available(BlockPos p) { return skip.getOrDefault(p, 0) <= bot.tickCount; }
}
