package dev.blackchannel.logic;

import dev.blackchannel.Config;
import dev.blackchannel.block.NodeBlockEntity;
import dev.blackchannel.data.MatchData;
import dev.blackchannel.data.NetData;
import dev.blackchannel.menu.Menus;
import dev.blackchannel.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

public final class Sync {
    private Sync() {}

    public static CompoundTag full(ServerPlayer player) {
        CompoundTag tag = base(player, true);
        NetData data = NetData.get(player);
        NetData.Profile profile = data.profile(player.getUUID());
        MinecraftServer server = player.getServer();
        long now = Ops.now(server);
        tag.putString("resultKey", profile.resultKey == null ? "" : profile.resultKey);
        tag.putString("resultScope", profile.resultScope == null || profile.resultScope.isEmpty() ? "ops" : profile.resultScope);
        ListTag args = new ListTag();
        for (String arg : profile.resultArgs) args.add(StringTag.valueOf(data.displayName(profile, arg)));
        tag.put("resultArgs", args);
        tag.putString("channel", profile.channel);
        tag.putString("dm", profile.dm == null || profile.dm.isEmpty() ? "" : data.displayName(profile, profile.dm));
        tag.putInt("sat", profile.satCharges);
        tag.putInt("noise", Math.max(0, Math.min(100, profile.noise)));
        tag.putString("crew", profile.crew == null ? "" : profile.crew);
        tag.putBoolean("ids", profile.ids);
        MatchData contractMatch = MatchData.get(server);
        CompoundTag roster = new CompoundTag();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            String team = data.profile(online.getUUID()).crew;
            if (team != null && !team.isEmpty()) {
                String members = roster.getString(team);
                roster.putString(team, (members.isEmpty() ? "" : members + ", ") + online.getGameProfile().getName());
            }
        }
        tag.put("roster", roster);
        tag.put("contracts", Contracts.rowsFor(contractMatch,
                contractMatch.playerCrew.getOrDefault(player.getUUID(), ""), server.overworld().getGameTime()));
        tag.putBoolean("hard", profile.hardened);

        ListTag intel = new ListTag();
        for (NetData.Intel row : profile.intel) {
            CompoundTag c = new CompoundTag();
            c.putInt("id", row.id);
            c.putString("h", data.displayName(profile, row.handle));
            c.putString("dim", Str.dimShort(row.dim));
            c.putString("sector", Str.sector(contractMatch, row.x, row.z));
            c.putInt("e", row.err);
            c.putInt("age", bounded((now - row.tick) / 20L));
            c.putBoolean("stale", row.stale);
            intel.add(c);
        }
        tag.put("intel", intel);

        ListTag beams = new ListTag();
        for (NetData.Beam beam : profile.beams) {
            if (!beam.dim.equals(Str.dim(player.level()))) continue;
            CompoundTag c = new CompoundTag();
            c.putString("h", data.displayName(profile, beam.handle));
            c.putDouble("a", beam.angle);
            c.putDouble("w", beam.alpha);
            c.putInt("n", beam.samples);
            c.putInt("age", bounded((now - beam.tick) / 20L));
            c.putString("dim", Str.dimShort(beam.dim));
            c.putString("src", beam.source == null ? "TRACE" : beam.source);
            beams.add(c);
        }
        tag.put("beams", beams);

        ListTag dean = new ListTag();
        profile.deanons.forEach((handle, name) -> {
            CompoundTag c = new CompoundTag();
            c.putString("h", data.displayName(profile, handle));
            c.putString("n", name);
            dean.add(c);
        });
        tag.put("deanons", dean);
        ListTag heard = new ListTag();
        profile.heard.forEach((handle, name) -> {
            CompoundTag c = new CompoundTag();
            String shown = name == null || name.isBlank() ? data.displayName(profile, handle) : name;
            c.putString("h", shown);
            c.putString("n", shown);
            heard.add(c);
        });
        tag.put("heard", heard);

        ListTag chat = new ListTag();
        String want = chatChannel(profile);
        int added = 0;
        for (int i = data.chat.size() - 1; i >= 0 && added < 36; i--) {
            NetData.ChatLine line = data.chat.get(i);
            if (!accept(player, profile, line, want)) continue;
            CompoundTag c = new CompoundTag();
            c.putString("f", data.displayName(profile, line.from));
            c.putString("t", line.text);
            c.putBoolean("e", line.encrypted);
            c.putInt("age", bounded((now - line.tick) / 20L));
            chat.add(0, c);
            added++;
        }
        tag.put("chat", chat);

        ListTag listings = new ListTag();
        for (NetData.Listing listing : data.listings) {
            CompoundTag c = new CompoundTag();
            c.putInt("id", listing.id);
            NetData.Profile seller = data.profileIfPresent(listing.seller);
            c.putString("seller", seller == null ? data.displayName(profile, listing.sellerHandle) : NetData.playerName(seller));
            c.putInt("price", listing.price);
            c.putBoolean("intel", listing.intel);
            c.putBoolean("blind", listing.blind);
            if (listing.blind) {
                // Вслепую: ни предмета, ни цены на глаз — только цена и «кот в мешке»
                c.putString("item", "?");
                c.putInt("count", 1);
            } else if (listing.intel) {
                c.putString("desc", data.displayName(profile, listing.handle));
                c.putString("dim", Str.dimShort(listing.dim));
                c.putBoolean("stale", listing.stale);
            } else {
                ItemStack stack = ItemStack.of(listing.stack);
                c.putString("item", Bridges.itemName(stack));
                c.putInt("count", Math.max(1, stack.getCount()));
                CompoundTag preview = previewStack(stack);
                if (!preview.isEmpty()) c.put("s", preview);
            }
            listings.add(c);
        }
        tag.put("listings", listings);

        ListTag logs = new ListTag();
        for (NetData.LogLine log : profile.logs) {
            CompoundTag c = new CompoundTag();
            c.putString("k", log.key);
            c.putString("a", data.displayName(profile, log.arg));
            c.putInt("age", bounded((now - log.tick) / 20L));
            logs.add(c);
        }
        tag.put("logs", logs);

        ListTag tracks = new ListTag();
        for (SignalEnv.Track track : SignalEnv.tracks(player, profile)) {
            CompoundTag c = new CompoundTag();
            c.putString("label", data.displayName(profile, track.label));
            c.putString("dim", Str.dimShort(track.dim));
            if (Str.dim(player.level()).equals(track.dim)) {
                long dx = track.x - player.blockPosition().getX();
                long dz = track.z - player.blockPosition().getZ();
                c.putString("dir", Str.direction(dx, dz));
                c.putInt("dist", (int) Math.sqrt(dx * dx + dz * dz));
            } else {
                c.putString("dir", "?");
                c.putInt("dist", -1);
            }
            c.putBoolean("live", track.live);
            tracks.add(c);
        }
        tag.put("trackers", tracks);

        tag.put("contacts", new ListTag());
        if (profile.optic != null && profile.optic.length == Optics.GRID * Optics.GRID) {
            tag.putByteArray("optic", profile.optic);
            if (profile.opticColor != null && profile.opticColor.length == profile.optic.length) tag.putIntArray("opticC", profile.opticColor);
            tag.putInt("opticHx", profile.opticHx);
            tag.putInt("opticHz", profile.opticHz);
            tag.putInt("opticConf", profile.opticConf);
            tag.putString("opticBear", profile.opticBearing == null ? "" : profile.opticBearing);
            tag.putString("opticBiome", profile.opticBiome == null ? "" : profile.opticBiome);
            tag.putString("opticHandle", profile.opticHandle == null ? "" : data.displayName(profile, profile.opticHandle));
            tag.putString("opticDim", profile.opticDim == null ? "" : profile.opticDim);
            tag.putInt("opticErr", profile.opticErr);
        }
        tag.put("peek", Optics.peekTag(profile));

        if (player.containerMenu instanceof Menus.RackMenu menu && player.level().getBlockEntity(menu.pos) instanceof NodeBlockEntity be) {
            tag.putInt("rackCharge", be.charge);
            tag.putBoolean("rackHackable", be.owner != null && !be.owner.equals(player.getUUID()));
        }
        putMatchState(tag, player, profile, now);
        return tag;
    }

    public static CompoundTag status(ServerPlayer player) {
        NetData.Profile profile = NetData.get(player).profile(player.getUUID());
        CompoundTag tag = base(player, profile.radarHud);
        tag.putBoolean("radarHud", profile.radarHud);
        putMatchState(tag, player, profile, player.level().getGameTime());
        return tag;
    }

    private static CompoundTag base(ServerPlayer player, boolean includeBlips) {
        NetData.Profile profile = NetData.get(player).profile(player.getUUID());
        MinecraftServer server = player.getServer();
        long now = Ops.now(server);
        CompoundTag tag = new CompoundTag();
        tag.putString("handle", NetData.playerName(profile));
        tag.putString("name", profile.lastName);
        tag.putInt("crypto", profile.crypto);
        tag.putInt("vpn", profile.vpn);
        tag.putBoolean("airplane", profile.airplane);
        tag.putBoolean("dnd", profile.dnd);
        tag.putInt("battery", Devices.battery(player));
        tag.putInt("signal", SignalEnv.signalBars(player, profile));
        tag.putInt("noise", Math.max(0, Math.min(100, profile.noise)));
        tag.putInt("emp", bounded(profile.empUntil - now));
        tag.putInt("bomb", bounded(profile.bombUntil - now));
        tag.putBoolean("jammed", SignalEnv.jammed(player.serverLevel(), player.blockPosition()));
        tag.putBoolean("faraday", SignalEnv.faraday(player.serverLevel(), player.blockPosition()));
        SignalEnv.Link link = SignalEnv.link(player, profile);
        tag.putBoolean("uplink", link.mode != SignalEnv.Link.Mode.NONE);
        tag.putBoolean("dish", link.dish);
        tag.putBoolean("radarHud", profile.radarHud);
        tag.putInt("cdT", secs(profile.cdTrace, now));
        tag.putInt("cdD", secs(profile.cdDeanon, now));
        tag.putInt("cdS", secs(profile.cdSwat, now));
        tag.putInt("cdB", secs(profile.cdBomb, now));
        tag.putInt("toastId", profile.toastId);
        tag.putString("toastKey", profile.toastKey == null ? "" : profile.toastKey);
        tag.putString("toastArg", profile.toastArg == null ? "" : profile.toastArg);
        int localRange = SignalEnv.radarRange(player, profile);
        tag.putInt("radarR", link.mode == SignalEnv.Link.Mode.NONE ? localRange : Math.max(localRange, SignalEnv.structureRange(player, profile)));
        putCfg(tag, player.getAbilities().instabuild ? 0 : Ops.traceCost(profile, now));
        putStrikes(tag, player, profile);
        if (includeBlips) putBlips(tag, player, profile);
        else tag.put("blips", new ListTag());
        return tag;
    }

    private static CompoundTag previewStack(ItemStack stack) {
        if (stack.isEmpty()) return new CompoundTag();
        ItemStack shown = new ItemStack(stack.getItem(), Math.max(1, Math.min(64, stack.getCount())));
        if (stack.isDamageableItem()) shown.setDamageValue(stack.getDamageValue());
        CompoundTag src = stack.getTag();
        if (src != null) {
            CompoundTag dst = shown.getOrCreateTag();
            copyKey(src, dst, "Enchantments");
            copyKey(src, dst, "StoredEnchantments");
            copyKey(src, dst, "display");
            copyKey(src, dst, "Potion");
            copyKey(src, dst, "CustomPotionEffects");
            copyKey(src, dst, "CustomPotionColor");
            copyKey(src, dst, "Trim");
            copyKey(src, dst, "AttributeModifiers");
            if (src.getBoolean("Unbreakable")) dst.putBoolean("Unbreakable", true);
        }
        return shown.save(new CompoundTag());
    }

    private static void copyKey(CompoundTag src, CompoundTag dst, String key) {
        if (src.contains(key)) dst.put(key, src.get(key).copy());
    }

    private static void putCfg(CompoundTag tag, int traceCost) {
        CompoundTag cfg = new CompoundTag();
        cfg.putInt("traceBase", Config.TRACE_BASE.get());
        cfg.putInt("traceVpnMul", (int) Math.round(Config.TRACE_VPN_MUL.get() * 100.0));
        cfg.putInt("traceVpnDeep", (int) Math.round(Config.TRACE_VPN_DEEP.get() * 100.0));
        cfg.putInt("traceStale", Config.TRACE_STALE.get());
        cfg.putInt("traceFail", Config.TRACE_FAIL.get());
        cfg.putInt("traceFailVpn", Config.TRACE_FAIL_VPN.get());
        cfg.putInt("traceFailDeep", Config.TRACE_FAIL_DEEP.get());
        cfg.putInt("traceCost", traceCost);
        cfg.putInt("deanonCost", Config.DEANON_COST.get());
        cfg.putInt("swatCost", Config.SWAT_COST.get());
        cfg.putInt("swatContract", Config.SWAT_CONTRACT_COST.get());
        cfg.putInt("swatDelay", Config.SWAT_DELAY.get());
        cfg.putInt("bombCost", Config.BOMB_COST.get());
        cfg.putInt("uavCost", Config.UAV_COST.get());
        cfg.putInt("uavRange", Config.UAV_RANGE.get());
        cfg.putInt("uavError", Config.UAV_ERROR.get());
        cfg.putInt("opticCost", Config.OPTIC_COST.get());
        cfg.putInt("peekCost", Config.PEEK_COST.get());
        cfg.putInt("radarPhone", Config.RADAR_PHONE.get());
        cfg.putInt("radarLaptop", Config.RADAR_LAPTOP.get());
        cfg.putInt("dishBonus", Config.DISH_RADAR_BONUS.get());
        cfg.putInt("structure", Config.STRUCTURE_RADAR.get());
        cfg.putInt("structurePhone", Config.STRUCTURE_PHONE.get());
        cfg.putInt("towerCam", Config.TOWER_CAM_COST.get());
        cfg.putInt("towerScan", Config.TOWER_SCAN_COST.get());
        cfg.putInt("refundVpn", Catalog.refundPerItem("vpn"));
        cfg.putInt("refundDeep", Catalog.refundPerItem("deep"));
        cfg.putInt("refundIds", Catalog.refundPerItem("ids"));
        cfg.putInt("refundHarden", Catalog.refundPerItem("harden"));
        for (Catalog.Entry entry : Catalog.entries()) {
            cfg.putInt("price." + entry.id(), entry.price());
            cfg.putInt("count." + entry.id(), entry.count());
        }
        tag.put("cfg", cfg);
        tag.put("floodLines", floodList(Config.FLOOD_LINES.get(), 24));
        tag.put("floodImages", floodList(Config.FLOOD_IMAGES.get(), 8));
    }

    private static ListTag floodList(java.util.List<? extends String> src, int max) {
        ListTag list = new ListTag();
        if (src == null) return list;
        int n = 0;
        for (String s : src) {
            if (s == null || s.isBlank()) continue;
            list.add(StringTag.valueOf(s.length() > 80 ? s.substring(0, 80) : s));
            if (++n >= max) break;
        }
        return list;
    }

    private static void putBlips(CompoundTag tag, ServerPlayer player, NetData.Profile profile) {
        ListTag blips = new ListTag();
        for (SignalEnv.Blip blip : SignalEnv.blips(player, profile)) {
            CompoundTag c = new CompoundTag();
            c.putInt("dx", blip.dx);
            c.putInt("dz", blip.dz);
            c.putInt("dist", blip.dist);
            c.putInt("range", blip.range);
            c.putString("kind", blip.kind);
            c.putString("label", blip.label);
            blips.add(c);
        }
        // Objective-маяки берём из MatchData: автоматически построенный блок не имеет owner/charge в BE.
        MatchData match = MatchData.get(player.getServer());
        int beaconRange = SignalEnv.radarRange(player, profile);
        if (match.active && beaconRange > 0) {
            String playerCrew = match.playerCrew.getOrDefault(player.getUUID(), "");
            for (Map.Entry<String, BlockPos> entry : match.teamBeacons.entrySet()) {
                String crew = entry.getKey();
                BlockPos beaconPos = entry.getValue();
                if (!Str.dim(player.level()).equals(match.dim)) continue;
                boolean own = crew.equals(playerCrew);
                if (!own && !tag.getBoolean("uplink")) continue;
                addBaseContact(blips, player, beaconPos, beaconRange, own ? "ownbeacon" : "enemybeacon",
                        own || !match.fieldRules ? crew : "?", !own && match.fieldRules);
            }
            if (match.fieldRules && Str.dim(player.level()).equals(match.dim)) {
                match.decoys.forEach((pos, decoy) -> {
                    if (!decoy.active(player.level().getGameTime()) || !tag.getBoolean("uplink") && !player.getUUID().equals(decoy.owner()) && !playerCrew.equals(match.playerCrew.get(decoy.owner()))) return;
                    boolean known = player.getUUID().equals(decoy.owner()) || playerCrew.equals(match.playerCrew.get(decoy.owner()))
                            || profile.ids && pos.closerToCenterThan(player.position(), 24);
                    addBaseContact(blips, player, pos, beaconRange, known ? "decoy" : "enemybeacon",
                            known ? "decoy" : "?", !known);
                });
            }
        }
        tag.put("blips", blips);
    }

    private static void addBaseContact(ListTag list, ServerPlayer viewer, BlockPos pos, int range,
                                       String kind, String label, boolean coarse) {
        BlockPos origin = viewer.blockPosition();
        long dx = (long) pos.getX() - origin.getX(), dz = (long) pos.getZ() - origin.getZ();
        if (dx * dx + dz * dz > (long) range * range) return;
        if (coarse) {
            dx = (long) Math.floorDiv(pos.getX(), 32) * 32 + 16 - origin.getX();
            dz = (long) Math.floorDiv(pos.getZ(), 32) * 32 + 16 - origin.getZ();
        }
        CompoundTag row = new CompoundTag();
        row.putInt("dx", (int) dx);
        row.putInt("dz", (int) dz);
        row.putInt("dist", (int) Math.hypot(dx, dz));
        row.putInt("range", range);
        row.putString("kind", kind);
        row.putString("label", label);
        list.add(row);
    }

    private static void putStrikes(CompoundTag tag, ServerPlayer player, NetData.Profile profile) {
        int best = 0;
        int own = 0;
        for (NetData.Strike strike : NetData.get(player).strikes) {
            if (strike.attacker.equals(player.getUUID())) own = Math.max(own, strike.ticksLeft);
            boolean target = strike.target.equals(player.getUUID());
            boolean close = Str.dim(player.level()).equals(strike.dim) && horiz(player, strike) <= 48;
            if ((target || close) && strike.ticksLeft > best) {
                best = strike.ticksLeft;
            }
        }
        tag.putInt("strikeT", best);
        tag.putInt("ownStrikeT", own);
    }

    private static boolean accept(ServerPlayer player, NetData.Profile profile, NetData.ChatLine line, String want) {
        if (!want.equals(line.channel)) return false;
        if ("local".equals(want)) {
            if (!Str.dim(player.level()).equals(line.dim)) return false;
            long dx = player.blockPosition().getX() - line.x;
            long dz = player.blockPosition().getZ() - line.z;
            return dx * dx + dz * dz <= 96L * 96L;
        }
        return true;
    }

    private static String chatChannel(NetData.Profile profile) {
        if ("dm".equals(profile.channel)) return dm(profile.handle, profile.dm);
        if ("local".equals(profile.channel)) return "local";
        return "darknet";
    }

    private static String dm(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        if (a.compareTo(b) <= 0) return "dm:" + a + ":" + b;
        return "dm:" + b + ":" + a;
    }

    private static int secs(long ready, long now) {
        return ready <= now ? 0 : bounded((ready - now + 19L) / 20L);
    }

    private static int bounded(long value) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, value));
    }

    private static double horiz(ServerPlayer player, NetData.Strike strike) {
        double dx = player.getX() - strike.x;
        double dz = player.getZ() - strike.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void putMatchState(CompoundTag tag, ServerPlayer player, NetData.Profile profile, long now) {
        MatchData match = MatchData.get(player.getServer());
        if (!match.active) {
            CompoundTag idle = new CompoundTag();
            idle.putInt("size", match.size);
            tag.put("match", idle);
            return;
        }
        ServerLevel matchLevel = Ops.levelOf(player.getServer(), match.dim);
        long matchTime = matchLevel == null ? player.level().getGameTime() : matchLevel.getGameTime();
        long endTick = match.finalEndTick + (match.fieldRules && match.finalActive && matchTime >= match.finalEndTick ? 1200 : 0);
        int timeLeftSec = (int) Math.max(0, (endTick - matchTime) / 20L);
        CompoundTag m = new CompoundTag();
        m.putBoolean("on", true);
        m.putBoolean("fieldRules", match.fieldRules);
        m.putBoolean("overtime", match.finalActive && matchTime >= match.finalEndTick);
        m.putBoolean("ended", false);
        m.putBoolean("final", match.finalActive);
        m.putInt("phase", match.phase);
        m.putInt("timeLeft", timeLeftSec);
        m.putInt("centerX", match.centerX);
        m.putInt("centerZ", match.centerZ);
        m.putInt("size", match.size);
        m.putString("selfStatus", Minigame.selfStatusFor(player, match));
        m.putInt("selfDowned", Minigame.selfDownedSeconds(player, match));

        // Team scores & alive
        java.util.Map<String, Integer> teamTotal = new java.util.HashMap<>();
        java.util.Map<String, Integer> teamAlive = new java.util.HashMap<>();
        int aliveCount = 0;
        for (var entry : match.playerCrew.entrySet()) {
            String code = entry.getValue();
            if (code == null || code.isEmpty()) continue;
            teamTotal.merge(code, 1, Integer::sum);
            boolean dead = match.permanentDead.contains(entry.getKey());
            if (!dead) {
                teamAlive.merge(code, 1, Integer::sum);
                aliveCount++;
            }
        }
        m.putInt("alive", aliveCount);
        m.putBoolean("nodeActive", match.nodeActive);
        m.putInt("nodeX", match.nodeX);
        m.putInt("nodeZ", match.nodeZ);
        m.putInt("contractIn", (int) Math.max(0L, (match.nextContractTick - matchTime) / 20L));
        m.putInt("airIn", (int) Math.max(0L, (match.nextAirdropTick - matchTime) / 20L));
        m.putInt("pvpIn", secs(match.pvpFreeUntil, matchTime));
        m.putInt("shieldIn", (int) Minigame.beaconShieldLeft(match, matchTime));
        ListTag towers = new ListTag();
        String ownCrew = match.playerCrew.getOrDefault(player.getUUID(), profile.crew == null ? "" : profile.crew);
        if (!ownCrew.isEmpty()) {
            MatchData.BeaconState beacon = Minigame.beaconState(match, ownCrew);
            m.putInt("beaconTier", beacon.tier);
            BlockPos base = match.getBeacon(ownCrew);
            m.putBoolean("founded", base != null);
            m.putBoolean("baseLost", beacon.destroyed);
            m.putString("ownCrew", ownCrew);
            if (Minigame.landingRespawn(match, ownCrew, matchTime))
                m.putInt("landingIn", secs(match.matchStartTick + Minigame.LANDING_GRACE, matchTime));
            Minigame.putBeaconDetails(m, player, match, ownCrew, base);
            m.putInt("beaconHp", base == null ? 0 : beacon.integrity);
            m.putInt("beaconMax", base == null ? 0 : beacon.maxIntegrity);
        }
        long towerNow = matchLevel == null ? player.level().getGameTime() : matchLevel.getGameTime();
        StrategicMap.prune(match, towerNow);
        if (player.containerMenu instanceof Menus.PhoneMenu && Str.dim(player.level()).equals(match.dim)) {
            ListTag pois = new ListTag();
            for (MatchData.PoiInfo info : match.pois) {
                CompoundTag poi = new CompoundTag();
                poi.putString("type", info.type);
                poi.putInt("x", info.pos.getX());
                poi.putInt("z", info.pos.getZ());
                pois.add(poi);
            }
            m.put("pois", pois);
            for (dev.blackchannel.data.MatchData.TowerInfo inf : match.towerInfos) {
                CompoundTag c = new CompoundTag();
                c.putInt("x", inf.pos.getX());
                c.putInt("z", inf.pos.getZ());
                c.putString("owner", inf.owner == null ? "" : inf.owner);
                c.putBoolean("own", !ownCrew.isEmpty() && ownCrew.equals(inf.owner));
                c.putLong("dis", Math.max(0L, inf.disabledUntil - towerNow));
                towers.add(c);
            }
        }
        m.put("towers", towers);
        ListTag sectors = new ListTag();
        if (player.containerMenu instanceof Menus.PhoneMenu && !ownCrew.isEmpty()) {
            java.util.Map<Long, int[]> aggregate = new java.util.LinkedHashMap<>();
            for (MatchData.SectorIntel intel : match.sectorIntel) {
                if (!ownCrew.equals(intel.crew) || intel.expiresTick <= towerNow) continue;
                long key = ((long) intel.col << 32) ^ (intel.row & 0xffffffffL);
                int[] values = aggregate.computeIfAbsent(key,
                        ignored -> new int[]{intel.col, intel.row, 0, 0, Integer.MAX_VALUE});
                values[2] = Math.max(values[2], intel.players);
                values[3] = Math.max(values[3], intel.beacons);
                values[4] = Math.min(values[4], (int) Math.max(0L, (towerNow - intel.seenTick) / 20L));
            }
            for (int[] values : aggregate.values()) {
                CompoundTag c = new CompoundTag();
                c.putInt("col", values[0]);
                c.putInt("row", values[1]);
                c.putInt("players", values[2]);
                c.putInt("beacons", values[3]);
                c.putInt("age", values[4]);
                sectors.add(c);
            }
        }
        m.put("sectors", sectors);
        ListTag teams = new ListTag();
        for (String code : match.teamScores.keySet()) {
            CompoundTag t = new CompoundTag();
            t.putString("code", code);
            if (code.startsWith("solo:")) t.putString("label", Minigame.teamLabel(player.getServer(), code));
            t.putInt("score", match.teamScores.getOrDefault(code, 0));
            t.putInt("colorIdx", match.teamColorIdx.getOrDefault(code, 11));
            t.putInt("alive", teamAlive.getOrDefault(code, 0));
            t.putInt("total", teamTotal.getOrDefault(code, 0));
            teams.add(t);
        }
        m.put("teams", teams);
        tag.put("match", m);
    }
}
