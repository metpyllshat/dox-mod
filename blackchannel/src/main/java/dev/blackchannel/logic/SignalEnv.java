package dev.blackchannel.logic;

import dev.blackchannel.Config;
import dev.blackchannel.block.NodeBlock;
import dev.blackchannel.block.NodeBlockEntity;
import dev.blackchannel.data.MatchData;
import dev.blackchannel.data.NetData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

public final class SignalEnv {
    public static final List<Sphere> JAMMERS = new ArrayList<>();

    private SignalEnv() {}

    public static final class Sphere {
        public final String dim;
        public final int x, y, z, r;

        public Sphere(String dim, int x, int y, int z, int r) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
        }
    }

    public static final class Link {
        public enum Mode { NONE, RACK, DISH, SAT }
        public Mode mode = Mode.NONE;
        public BlockPos rack;
        public boolean dish;
    }

    public static final class Blip {
        public final int dx, dz, dist, range;
        public final String kind, label;

        public Blip(int dx, int dz, int dist, int range, String kind, String label) {
            this.dx = dx;
            this.dz = dz;
            this.dist = dist;
            this.range = range;
            this.kind = kind;
            this.label = label;
        }
    }

    public static final class Track {
        public final String label, dim;
        public final int x, y, z;
        public final boolean live;

        public Track(String label, String dim, int x, int y, int z, boolean live) {
            this.label = label;
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.live = live;
        }
    }

    public static void refreshJammers(MinecraftServer server) {
        JAMMERS.clear();
        for (ServerLevel level : server.getAllLevels()) {
            int range = Config.JAMMER_RANGE.get();
            NodeBlockEntity.each(level, be -> {
                if (be.kind() == NodeBlock.Kind.JAMMER && be.powered()) {
                    BlockPos pos = be.getBlockPos();
                    JAMMERS.add(new Sphere(Str.dim(level), pos.getX(), pos.getY(), pos.getZ(), range));
                }
            });
        }
        if (Config.HOOK_JAMMER.get()) Bridges.collectEwJammers(server, JAMMERS);
    }

    public static boolean jammed(ServerLevel level, BlockPos pos) {
        String dim = Str.dim(level);
        for (Sphere sphere : JAMMERS) {
            if (!sphere.dim.equals(dim)) continue;
            double dx = pos.getX() - sphere.x;
            double dy = pos.getY() - sphere.y;
            double dz = pos.getZ() - sphere.z;
            if (dx * dx + dy * dy + dz * dz <= (double) sphere.r * sphere.r) return true;
        }
        return false;
    }

    public static boolean faraday(ServerLevel level, BlockPos pos) {
        int range = Config.FARADAY_RANGE.get();
        long r2 = (long) range * range;
        boolean[] hit = {false};
        NodeBlockEntity.each(level, be -> {
            if (be.kind() == NodeBlock.Kind.FARADAY && be.powered() && be.getBlockPos().distSqr(pos) <= r2) hit[0] = true;
        });
        return hit[0];
    }

    public static boolean emp(NetData.Profile profile, MinecraftServer server) {
        return server != null && Ops.now(server) < profile.empUntil;
    }

    public static boolean friendly(NetData.Profile self, UUID owner, MinecraftServer server) {
        if (owner == null) return false;
        if (self.id.equals(owner)) return true;
        NetData.Profile other = NetData.get(server).profiles.get(owner);
        return other != null && !self.crew.isEmpty() && self.crew.equals(other.crew);
    }

    public static boolean deepCave(ServerLevel level, BlockPos pos) {
        if (pos.getY() > -40) return false;
        // глубокая пещера глушит любой сигнал, если над головой непрозрачный потолок
        return !level.canSeeSky(pos.above(8));
    }

    public static boolean transmitting(ServerPlayer player, NetData.Profile profile) {
        if (player.isSpectator() || MatchData.get(player.getServer()).permanentDead.contains(player.getUUID())) return false;
        if (profile.airplane || emp(profile, player.getServer()) || Ops.silent(player)) return false;
        if (!Devices.hasDevice(player) || Devices.battery(player) <= 0) return false;
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        if (deepCave(level, pos)) return false;
        return !jammed(level, pos) && !faraday(level, pos);
    }

    public static Link link(ServerPlayer player, NetData.Profile profile) {
        Link link = new Link();
        MatchData match = MatchData.get(player.getServer());
        if (player.isSpectator() || match.permanentDead.contains(player.getUUID()) || Ops.silent(player)
                || profile.airplane || emp(profile, player.getServer()) || !Devices.hasDevice(player) || Devices.battery(player) <= 0) {
            return link;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        if (deepCave(level, pos) || jammed(level, pos) || faraday(level, pos)) return link;
        int uplink = Config.UPLINK_RANGE.get();
        long uplink2 = (long) uplink * uplink;
        int dishRange = Config.DISH_RANGE.get();
        long dish2 = (long) dishRange * dishRange;
        NodeBlockEntity.each(level, be -> {
            if (be.kind() != NodeBlock.Kind.RACK || !be.powered() || !friendly(profile, be.owner, player.getServer())) return;
            if (silenced(level, be.getBlockPos())) return;
            if (be.getBlockPos().distSqr(pos) <= uplink2) {
                link.mode = Link.Mode.RACK;
                link.rack = be.getBlockPos();
            }
        });
        if (link.mode == Link.Mode.NONE) {
            NodeBlockEntity.each(level, dish -> {
                if (dish.kind() != NodeBlock.Kind.DISH || !dish.powered() || !friendly(profile, dish.owner, player.getServer())) return;
                if (silenced(level, dish.getBlockPos()) || dish.getBlockPos().distSqr(pos) > dish2) return;
                NodeBlockEntity.each(level, rack -> {
                    if (rack.kind() == NodeBlock.Kind.RACK && rack.powered() && !silenced(level, rack.getBlockPos())
                            && friendly(profile, rack.owner, player.getServer())
                            && rack.getBlockPos().distSqr(dish.getBlockPos()) <= 32L * 32L) {
                        link.mode = Link.Mode.DISH;
                        link.rack = rack.getBlockPos();
                        link.dish = true;
                    }
                });
            });
        }
        // Своя вышка рядом работает как аплинк и тарелку сразу
        if (link.mode == Link.Mode.NONE && towerNear(player, profile, Config.TOWER_LINK_RADIUS.get())) {
            link.mode = Link.Mode.DISH;
            link.dish = true;
        }
        if (link.mode == Link.Mode.NONE && profile.satCharges > 0) link.mode = Link.Mode.SAT;
        link.dish = link.dish || dishNear(player, profile, 96);
        return link;
    }

    public static boolean dishNear(ServerPlayer player, NetData.Profile profile, int range) {
        long r2 = (long) range * range;
        boolean[] hit = {false};
        NodeBlockEntity.each(player.serverLevel(), be -> {
            if (be.kind() == NodeBlock.Kind.DISH && be.powered() && !silenced(player.serverLevel(), be.getBlockPos())
                    && friendly(profile, be.owner, player.getServer())
                    && be.getBlockPos().distSqr(player.blockPosition()) <= r2) {
                hit[0] = true;
            }
        });
        return hit[0];
    }

    public static int radarRange(ServerPlayer player, NetData.Profile profile) {
        if (!radarOperational(player, profile)) return 0;
        int range = 0;
        if (Devices.battery(player, dev.blackchannel.registry.ModContent.PHONE.get()) > 0) range = Config.RADAR_PHONE.get();
        if (Devices.battery(player, dev.blackchannel.registry.ModContent.LAPTOP.get()) > 0) range = Math.max(range, Config.RADAR_LAPTOP.get());
        if (dishNear(player, profile, 128)) range += Config.DISH_RADAR_BONUS.get();
        if (range > 0 && towerNear(player, profile, Config.TOWER_LINK_RADIUS.get())) range += Config.TOWER_RADAR_BONUS.get();
        return range;
    }

    /** Есть ли рядом (в радиусе) своя рабочая вышка отряда игрока. */
    public static boolean towerNear(ServerPlayer player, NetData.Profile profile, int radius) {
        MatchData match = MatchData.get(player.getServer());
        if (!match.active || !Str.dim(player.level()).equals(match.dim)) return false;
        String crew = match.playerCrew.getOrDefault(player.getUUID(), profile.crew == null ? "" : profile.crew);
        if (crew.isEmpty()) return false;
        long now = player.serverLevel().getGameTime();
        long r2 = (long) radius * radius;
        for (MatchData.TowerInfo info : match.towerInfos) {
            if (!crew.equals(info.owner) || info.disabledUntil > now) continue;
            if (player.blockPosition().distSqr(info.pos) <= r2) return true;
        }
        return false;
    }

    public static int structureRange(ServerPlayer player, NetData.Profile profile) {
        if (radarRange(player, profile) <= 0) return 0;
        int range = Devices.battery(player, dev.blackchannel.registry.ModContent.LAPTOP.get()) > 0
                ? Config.STRUCTURE_RADAR.get() : Config.STRUCTURE_PHONE.get();
        if (dishNear(player, profile, 128)) range += Config.DISH_RADAR_BONUS.get();
        return range;
    }

    public static boolean silenced(ServerLevel level, BlockPos pos) {
        return jammed(level, pos) || faraday(level, pos);
    }

    public static boolean radarOperational(ServerPlayer player, NetData.Profile profile) {
        if (player == null || profile == null || player.isSpectator()) return false;
        MatchData match = MatchData.get(player.getServer());
        if (match.permanentDead.contains(player.getUUID())) return false;
        if (profile.airplane || emp(profile, player.getServer()) || Ops.silent(player)) return false;
        if (Devices.battery(player, dev.blackchannel.registry.ModContent.PHONE.get()) <= 0
                && Devices.battery(player, dev.blackchannel.registry.ModContent.LAPTOP.get()) <= 0) return false;
        BlockPos pos = player.blockPosition();
        return !deepCave(player.serverLevel(), pos) && !jammed(player.serverLevel(), pos) && !faraday(player.serverLevel(), pos);
    }

    public static boolean localSilenced(ServerLevel level, BlockPos pos) {
        int jam = Config.JAMMER_RANGE.get();
        long jam2 = (long) jam * jam;
        int cage = Config.FARADAY_RANGE.get();
        long cage2 = (long) cage * cage;
        boolean[] hit = {false};
        NodeBlockEntity.each(level, be -> {
            if (!be.powered()) return;
            double dist = be.getBlockPos().distSqr(pos);
            if (be.kind() == NodeBlock.Kind.JAMMER && dist <= jam2) hit[0] = true;
            if (be.kind() == NodeBlock.Kind.FARADAY && dist <= cage2) hit[0] = true;
        });
        return hit[0];
    }

    public static int signalBars(ServerPlayer player, NetData.Profile profile) {
        if (player.isSpectator() || Ops.silent(player) || !Devices.hasDevice(player) || Devices.battery(player) <= 0
                || profile.airplane || emp(profile, player.getServer())) return 0;
        if (jammed(player.serverLevel(), player.blockPosition()) || faraday(player.serverLevel(), player.blockPosition())) return 1;
        Link link = link(player, profile);
        if (link.mode == Link.Mode.NONE) return transmitting(player, profile) ? 2 : 1;
        return link.dish ? 4 : 3;
    }

    public static void applyEmp(ServerLevel level, BlockPos pos, int radius, int seconds, String source) {
        if (level == null || radius <= 0 || seconds <= 0) return;
        MinecraftServer server = level.getServer();
        long now = Ops.now(server);
        long r2 = (long) radius * radius;
        Vec3 center = Vec3.atCenterOf(pos);
        List<UUID> hit = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) > r2) continue;
            NetData data = NetData.get(server);
            NetData.Profile profile = data.profile(player.getUUID());
            int dur = profile.hardened ? Math.max(4, seconds / 2) : seconds;
            profile.empUntil = Math.max(profile.empUntil, now + dur * 20);
            profile.bombUntil = Math.min(profile.bombUntil, now);
            if (profile.hardened) Devices.setAll(player, Math.max(30, Devices.battery(player)));
            else Devices.setAll(player, 0);
            if (player.containerMenu instanceof dev.blackchannel.menu.Menus.PhoneMenu
                    || player.containerMenu instanceof dev.blackchannel.menu.Menus.LaptopMenu) {
                player.closeContainer();
            }
            player.displayClientMessage(Msg.paint(Component.translatable("blackchannel.chat.emp")), true);
            player.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.MASTER, 0.8f, 0.5f);
            hit.add(player.getUUID());
            data.setDirty();
        }
        long game = level.getGameTime();
        NodeBlockEntity.each(level, be -> {
            if (be.getBlockPos().distSqr(pos) > r2) return;
            int drain = 45;
            long until = game + seconds * 20L;
            if (be.owner != null) {
                NetData.Profile owner = NetData.get(server).profiles.get(be.owner);
                if (owner != null && owner.hardened) {
                    drain = 20;
                    until = game + Math.max(4, seconds / 2) * 20L;
                }
            }
            be.reboot(until, drain);
        });
        NetData data = NetData.get(server);
        Iterator<NetData.Strike> it = data.strikes.iterator();
        while (it.hasNext()) {
            NetData.Strike strike = it.next();
            boolean aim = strike.dim.equals(Str.dim(level)) && dist2(strike.x, strike.y, strike.z, pos) <= r2;
            boolean attacker = hit.contains(strike.attacker);
            if (!aim && !attacker) continue;
            it.remove();
            ServerPlayer a = server.getPlayerList().getPlayer(strike.attacker);
            ServerPlayer t = server.getPlayerList().getPlayer(strike.target);
            if (a != null) a.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.chat.strike_abort")));
            if (t != null) t.sendSystemMessage(Msg.paint(Component.translatable("blackchannel.chat.strike_abort")));
        }
        level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.4f, 0.4f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 40, radius / 6.0, 0.6, radius / 6.0, 0.05);
        // Вышки используют тот же радиус, длительность и измерение, что и сам импульс.
        try {
            Towers.pulse(dev.blackchannel.data.MatchData.get(server), level, pos, radius, seconds);
        } catch (RuntimeException e) {
            // удар не должен рушиться из-за вышек, но сбой должен быть виден в логе
            dev.blackchannel.BlackChannelMod.LOGGER.warn("EMP towers pulse failed: {}", e.toString());
        }
        data.setDirty();
    }

    private static long dist2(int x, int y, int z, BlockPos pos) {
        long dx = x - pos.getX();
        long dy = y - pos.getY();
        long dz = z - pos.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    public static List<Blip> blips(ServerPlayer viewer, NetData.Profile self) {
        List<Blip> out = new ArrayList<>();
        int range = radarRange(viewer, self);
        if (range <= 0) return out;
        ServerLevel level = viewer.serverLevel();
        // Игроков ловит только тот, у кого есть сеть: стойка-аплинк, тарелка или спутник.
        // Автономный телефон показывает собственное оборудование в локальном радиусе.
        boolean linked = link(viewer, self).mode != Link.Mode.NONE;
        if (!linked && Config.RADAR_NEEDS_UPLINK.get()) {
            addStructures(out, viewer, self, viewer.getServer(), level, false);
            return out.size() > 48 ? out.subList(0, 48) : out;
        }
        long r2 = (long) range * range;
        MinecraftServer server = viewer.getServer();
        MatchData match = MatchData.get(server);
        List<ServerPlayer> players = new ArrayList<>(level.players());
        players.sort(java.util.Comparator.comparingDouble(viewer::distanceToSqr));
        for (ServerPlayer other : players) {
            if (other == viewer) continue;
            NetData.Profile op = NetData.get(server).profile(other.getUUID());
            if (!transmitting(other, op)) continue;
            double d2 = viewer.distanceToSqr(other);
            if (d2 > r2) continue;
            int dx = (int) (other.getX() - viewer.getX());
            int dz = (int) (other.getZ() - viewer.getZ());
            String kind = !self.crew.isEmpty() && self.crew.equals(op.crew) ? "friend" : "player";
            if (op.vpn > 0 && "player".equals(kind)) {
                int seed = (int) (Ops.now(server) / 40L) ^ op.id.hashCode();
                net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(seed);
                int noise = 18 * op.vpn;
                dx += random.nextInt(noise * 2 + 1) - noise;
                dz += random.nextInt(noise * 2 + 1) - noise;
            }
            if (match.active && match.fieldRules && "player".equals(kind)) {
                BlockPos origin = viewer.blockPosition();
                dx = Math.floorDiv(origin.getX() + dx, 16) * 16 + 8 - origin.getX();
                dz = Math.floorDiv(origin.getZ() + dz, 16) * 16 + 8 - origin.getZ();
            }
            String label = NetData.playerName(op);
            int shownDist = (int) Math.sqrt((long) dx * dx + (long) dz * dz);
            out.add(new Blip(dx, dz, shownDist, range, kind, label));
            if (out.size() >= 24) break;
        }
        if (Config.HOOK_DRONE.get()) {
            List<net.minecraft.world.entity.Entity> drones = level.getEntities(viewer, viewer.getBoundingBox().inflate(range),
                    e -> e.getClass().getName().contains("DroneEntity") && viewer.distanceToSqr(e) <= r2);
            drones.sort(java.util.Comparator.comparingDouble(viewer::distanceToSqr));
            for (net.minecraft.world.entity.Entity entity : drones) {
                int dx = (int) (entity.getX() - viewer.getX());
                int dz = (int) (entity.getZ() - viewer.getZ());
                out.add(new Blip(dx, dz, (int) Math.sqrt(viewer.distanceToSqr(entity)), range, "drone", "uav"));
                if (out.size() >= 32) break;
            }
        }
        NodeBlockEntity.each(level, be -> {
            if (!be.powered()) return;
            int dx = be.getBlockPos().getX() - viewer.blockPosition().getX();
            int dz = be.getBlockPos().getZ() - viewer.blockPosition().getZ();
            int dist = (int) Math.sqrt(be.getBlockPos().distSqr(viewer.blockPosition()));
            if (dist > range) return;
            if (be.kind() == NodeBlock.Kind.BEACON) {
                return; // MatchData is the authoritative source for objective beacons.
            } else if (be.kind() == NodeBlock.Kind.DECOY) {
                boolean own = be.owner != null && be.owner.equals(self.id);
                if (match.active && match.fieldRules) return;
                boolean revealed = self.ids && dist <= 24;
                String kind = own || revealed ? "decoy" : "player";
                String label = own || revealed ? "decoy" : "?";
                out.add(new Blip(dx, dz, dist, range, kind, label));
            }
        });
        addStructures(out, viewer, self, server, level, linked);
        return out.size() > 48 ? out.subList(0, 48) : out;
    }

    private static void addStructures(List<Blip> out, ServerPlayer viewer, NetData.Profile self, MinecraftServer server, ServerLevel level, boolean linked) {
        int range = linked ? structureRange(viewer, self) : radarRange(viewer, self);
        if (range <= 0) return;
        BlockPos origin = viewer.blockPosition();
        NodeBlockEntity.each(level, be -> {
            if (!be.powered() || out.size() >= 48) return;
            int dist = (int) Math.sqrt(be.getBlockPos().distSqr(origin));
            if (dist > range) return;
            boolean own = friendly(self, be.owner, server);
            if (!linked && (!own || be.kind() == NodeBlock.Kind.JAMMER)) return;
            int dx = be.getBlockPos().getX() - origin.getX();
            int dz = be.getBlockPos().getZ() - origin.getZ();
            switch (be.kind()) {
                case RACK, DISH -> {
                    if (silenced(level, be.getBlockPos())) return;
                    String kind = be.kind() == NodeBlock.Kind.RACK ? "rack" : "dish";
                    out.add(new Blip(dx, dz, dist, range, own ? "own" + kind : kind, own ? "own" : "?"));
                }
                case JAMMER -> out.add(new Blip(dx, dz, dist, range, "jammer", own ? "own" : "?"));
                case FARADAY -> {
                    if (!own) return;
                    out.add(new Blip(dx, dz, dist, range, "cage", "own"));
                }
                default -> { }
            }
        });
        if (!linked) return;
        for (Bridges.Station station : Bridges.foreign()) {
            if (out.size() >= 48) return;
            if (!station.dim().equals(Str.dim(level))) continue;
            long dx = station.x() - origin.getX();
            long dz = station.z() - origin.getZ();
            long dy = station.y() - origin.getY();
            int dist = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > range) continue;
            BlockPos pos = new BlockPos(station.x(), station.y(), station.z());
            if (!"jammer".equals(station.kind()) && silenced(level, pos)) continue;
            if ("cage".equals(station.kind())) continue;
            out.add(new Blip((int) dx, (int) dz, dist, range, station.kind(), station.label()));
        }
    }

    public static List<Track> tracks(ServerPlayer viewer, NetData.Profile self) {
        List<Track> out = new ArrayList<>();
        MinecraftServer server = viewer.getServer();
        long now = Ops.now(server);
        for (NetData.Profile other : NetData.get(server).profiles.values()) {
            for (NetData.Bug bug : other.bugs) {
                if (!self.id.equals(bug.owner) || bug.expireTick < now) continue;
                ServerPlayer live = server.getPlayerList().getPlayer(other.id);
                boolean audible = live != null && transmitting(live, other);
                int x = audible ? live.blockPosition().getX() : other.lastX;
                int y = audible ? live.blockPosition().getY() : other.lastY;
                int z = audible ? live.blockPosition().getZ() : other.lastZ;
                String dim = audible ? Str.dim(live.level()) : other.lastDim;
                out.add(new Track(other.handle, dim, x, y, z, audible));
            }
        }
        for (NetData.BlockBug bug : NetData.get(server).blockBugs) {
            if (!self.id.equals(bug.owner) || bug.expireTick < now) continue;
            ServerLevel level = Ops.levelOf(server, bug.dim);
            boolean audible = level != null && !jammed(level, new BlockPos(bug.x, bug.y, bug.z)) && !faraday(level, new BlockPos(bug.x, bug.y, bug.z));
            out.add(new Track(bug.ownerHandle.isEmpty() ? "bug" : "bug", bug.dim, bug.x, bug.y, bug.z, audible));
        }
        return out;
    }
}
