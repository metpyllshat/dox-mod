package dev.blackchannel;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

public final class Config {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue SWAT_ENABLED;
    public static final ForgeConfigSpec.BooleanValue SWAT_BREAKS;
    public static final ForgeConfigSpec.BooleanValue SWAT_FIRE;
    public static final ForgeConfigSpec.BooleanValue BOMB_ENABLED;
    public static final ForgeConfigSpec.BooleanValue RUMOR_ENABLED;
    public static final ForgeConfigSpec.BooleanValue HOOK_EMP;
    public static final ForgeConfigSpec.BooleanValue HOOK_JAMMER;
    public static final ForgeConfigSpec.BooleanValue HOOK_DRONE;
    public static final ForgeConfigSpec.BooleanValue LOG_OPS;

    public static final ForgeConfigSpec.IntValue TRACE_CD;
    public static final ForgeConfigSpec.IntValue DEANON_CD;
    public static final ForgeConfigSpec.IntValue SWAT_CD;
    public static final ForgeConfigSpec.IntValue BOMB_CD;
    public static final ForgeConfigSpec.IntValue SWAT_DELAY;
    public static final ForgeConfigSpec.IntValue EMP_SECONDS;
    public static final ForgeConfigSpec.IntValue EMP_RADIUS;
    public static final ForgeConfigSpec.IntValue DRONE_EMP_RADIUS;
    public static final ForgeConfigSpec.IntValue INTEL_STALE;
    public static final ForgeConfigSpec.IntValue MEMORY;
    public static final ForgeConfigSpec.IntValue MESH_RANGE;
    public static final ForgeConfigSpec.IntValue UPLINK_RANGE;
    public static final ForgeConfigSpec.IntValue DISH_RANGE;
    public static final ForgeConfigSpec.IntValue JAMMER_RANGE;
    public static final ForgeConfigSpec.IntValue FARADAY_RANGE;
    public static final ForgeConfigSpec.IntValue RADAR_PHONE;
    public static final ForgeConfigSpec.IntValue RADAR_LAPTOP;
    public static final ForgeConfigSpec.BooleanValue RADAR_NEEDS_UPLINK;
    public static final ForgeConfigSpec.IntValue CRYPTO_PER_MIN;
    public static final ForgeConfigSpec.IntValue RACK_MINT_RANGE;
    public static final ForgeConfigSpec.IntValue TRACE_BASE;
    public static final ForgeConfigSpec.DoubleValue TRACE_VPN_MUL;
    public static final ForgeConfigSpec.DoubleValue TRACE_VPN_DEEP;
    public static final ForgeConfigSpec.IntValue TRACE_STALE;
    public static final ForgeConfigSpec.IntValue TRACE_FAIL;
    public static final ForgeConfigSpec.IntValue TRACE_FAIL_VPN;
    public static final ForgeConfigSpec.IntValue TRACE_FAIL_DEEP;
    public static final ForgeConfigSpec.IntValue TRACE_COST;
    public static final ForgeConfigSpec.IntValue DEANON_COST;
    public static final ForgeConfigSpec.IntValue SWAT_COST;
    public static final ForgeConfigSpec.IntValue SWAT_CONTRACT_COST;
    public static final ForgeConfigSpec.IntValue BOMB_COST;
    public static final ForgeConfigSpec.IntValue UAV_COST;
    public static final ForgeConfigSpec.IntValue UAV_RANGE;
    public static final ForgeConfigSpec.IntValue UAV_ERROR;
    public static final ForgeConfigSpec.IntValue OPTIC_COST;
    public static final ForgeConfigSpec.IntValue PEEK_COST;
    public static final ForgeConfigSpec.IntValue OPTIC_CD;
    public static final ForgeConfigSpec.IntValue PEEK_CD;
    public static final ForgeConfigSpec.IntValue DISH_RADAR_BONUS;
    public static final ForgeConfigSpec.IntValue STRUCTURE_RADAR;
    public static final ForgeConfigSpec.IntValue STRUCTURE_PHONE;
    public static final ForgeConfigSpec.IntValue LOGGER_RADIUS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_EARLY;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_MID;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_LATE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_AIRDROP;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_DUNGEON;
    public static final ForgeConfigSpec.BooleanValue POI_ENABLED;
    public static final ForgeConfigSpec.IntValue POI_COPIES;
    public static final ForgeConfigSpec.IntValue POI_BASE_DISTANCE;
    public static final ForgeConfigSpec.IntValue POI_SPACING;
    public static final ForgeConfigSpec.IntValue POI_LOOT_ROLLS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> POI_GAS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> POI_WAREHOUSE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> POI_MINE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> POI_POWER;
    public static final ForgeConfigSpec.DoubleValue SWAT_POWER;
    public static final ForgeConfigSpec.DoubleValue FLOOD_VOLUME;
    public static final ForgeConfigSpec.IntValue FLOOD_SOUND_TICKS;
    public static final ForgeConfigSpec.IntValue FLOOD_CHAT_TICKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> FLOOD_LINES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> FLOOD_SOUNDS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> FLOOD_IMAGES;
    public static final ForgeConfigSpec.IntValue MATCH_DURATION_MINUTES;
    public static final ForgeConfigSpec.IntValue FINAL_DURATION_MINUTES;
    public static final ForgeConfigSpec.IntValue SCORE_KILL;
    public static final ForgeConfigSpec.IntValue SCORE_BED;
    public static final ForgeConfigSpec.IntValue SCORE_BEACON;
    public static final ForgeConfigSpec.IntValue REVIVE_STAND_SECONDS;
    public static final ForgeConfigSpec.IntValue DOWNED_DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue PVP_FREE_SECONDS;
    public static final ForgeConfigSpec.BooleanValue LOOT_SCALING;
    public static final ForgeConfigSpec.DoubleValue LOOT_SCALE_MAX;
    public static final ForgeConfigSpec.IntValue CACHE_ITEMS_MIN;
    public static final ForgeConfigSpec.IntValue CACHE_ITEMS_MAX;
    public static final ForgeConfigSpec.DoubleValue CACHES_PER_MILLION;
    public static final ForgeConfigSpec.IntValue CACHES_MAX;
    public static final ForgeConfigSpec.BooleanValue AIRDROP_ENABLED;
    public static final ForgeConfigSpec.IntValue AIRDROP_FIRST_MINUTE;
    public static final ForgeConfigSpec.IntValue AIRDROP_INTERVAL_MINUTES;
    public static final ForgeConfigSpec.IntValue AIRDROP_ITEMS;
    public static final ForgeConfigSpec.IntValue CONTRACT_MINUTES;
    public static final ForgeConfigSpec.IntValue CONTRACT_REFRESH_MINUTES;
    public static final ForgeConfigSpec.IntValue BEACON_SHIELD_SECONDS;
    public static final ForgeConfigSpec.IntValue BEACON_ALERT_RADIUS;
    public static final ForgeConfigSpec.IntValue BEACON_ALERT_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue BEACON_BASE_INTEGRITY;
    public static final ForgeConfigSpec.IntValue BEACON_INTEGRITY_PER_TIER;
    public static final ForgeConfigSpec.IntValue BEACON_REPAIR_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.IntValue BEACON_REPAIR_ITEM_COUNT;
    public static final ForgeConfigSpec.ConfigValue<String> BEACON_REPAIR_ITEM;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> BEACON_TIER2_COST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> BEACON_TIER3_COST;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> BEACON_ROCKET_ENTITIES;
    public static final ForgeConfigSpec.BooleanValue TRACE_SCALE_MAP;
    public static final ForgeConfigSpec.IntValue TRACE_MAP_REF;
    public static final ForgeConfigSpec.BooleanValue TRACE_AVERAGE;
    public static final ForgeConfigSpec.DoubleValue TRACE_BEAM_DEGREES;
    public static final ForgeConfigSpec.DoubleValue LEAK_PLAYERS_AT;
    public static final ForgeConfigSpec.DoubleValue LEAK_BEACONS_AT;
    public static final ForgeConfigSpec.IntValue LEAK_SCATTER_PERCENT;
    public static final ForgeConfigSpec.IntValue TOWER_COUNT;
    public static final ForgeConfigSpec.BooleanValue TOWER_LOOT;
    public static final ForgeConfigSpec.IntValue TOWER_LOOT_ROLLS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CACHE_TOWER;
    public static final ForgeConfigSpec.IntValue TOWER_LINK_RADIUS;
    public static final ForgeConfigSpec.IntValue TOWER_RADAR_BONUS;
    public static final ForgeConfigSpec.IntValue TOWER_PELENG_RADIUS;
    public static final ForgeConfigSpec.IntValue TOWER_SECTOR_RADIUS;
    public static final ForgeConfigSpec.IntValue TOWER_CHAT_RADIUS;
    public static final ForgeConfigSpec.IntValue TOWER_INTERCEPT_RADIUS;
    public static final ForgeConfigSpec.IntValue DETECTOR_RADIUS;
    public static final ForgeConfigSpec.IntValue DETECTOR_USES;
    public static final ForgeConfigSpec.IntValue TOWER_CRYPTO_PER_MIN;
    public static final ForgeConfigSpec.IntValue TOWER_HACK_SECONDS;
    public static final ForgeConfigSpec.IntValue TOWER_DISABLE_SECONDS;
    /** Урон током тому, кто ломает терминал вышки (за удар, не чаще раза в секунду). */
    public static final ForgeConfigSpec.DoubleValue TOWER_SHOCK_DAMAGE;
    /** На сколько секунд отключается вышка, если её терминал сломали. */
    public static final ForgeConfigSpec.IntValue TOWER_BREAK_DISABLE_SECONDS;
    public static final ForgeConfigSpec.IntValue TOWER_CAM_COST;
    public static final ForgeConfigSpec.IntValue TOWER_CAM_CHUNK_RADIUS;
    public static final ForgeConfigSpec.IntValue TOWER_SCAN_COST;
    public static final ForgeConfigSpec.IntValue TOWER_SECTOR_SECONDS;
    public static final ForgeConfigSpec.BooleanValue EVENT_ENABLED;
    public static final ForgeConfigSpec.IntValue EVENT_FIRST_MINUTE;
    public static final ForgeConfigSpec.IntValue EVENT_INTERVAL_MINUTES;
    public static final ForgeConfigSpec.BooleanValue AUCTION_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DEATH_DROP_CONSUMABLES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DEATH_KEEP_ITEMS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DEATH_KEEP_TAGS;
    public static final ForgeConfigSpec.IntValue DEATH_CRYPTO_LOSS_PERCENT;
    public static final ForgeConfigSpec.IntValue NODE_MINUTES_BEFORE_END;

    private static final ForgeConfigSpec.IntValue PACE_VERSION;
    private static final ForgeConfigSpec.IntValue LOOT_VERSION;
    public static final ForgeConfigSpec.IntValue WAREHOUSE_CHANCE;
    public static final ForgeConfigSpec.IntValue POWER_CHANCE;
    public static final ForgeConfigSpec.IntValue TOWER_CHANCE;
    public static final ForgeConfigSpec.IntValue AIRDROP_CHANCE;
    public static final ForgeConfigSpec.IntValue WAREHOUSE_AMMO_MIN;
    public static final ForgeConfigSpec.IntValue WAREHOUSE_AMMO_MAX;
    public static final ForgeConfigSpec.IntValue AIRDROP_AMMO_MIN;
    public static final ForgeConfigSpec.IntValue AIRDROP_AMMO_MAX;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> WAREHOUSE_GUNS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> RARE_TECH;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> AIRDROP_GUNS;
    public static final java.util.Map<String, ForgeConfigSpec.IntValue> SHOP_PRICES = new java.util.LinkedHashMap<>();
    public static final java.util.Map<String, ForgeConfigSpec.IntValue> SHOP_COUNTS = new java.util.LinkedHashMap<>();

    /** Split old mixed reward tables once, preserving server-specific supply weights and settings. */
    static void migrateLoot(net.minecraftforge.fml.event.config.ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() != SPEC) return;
        if (LOOT_VERSION.get() >= 1) {
            migratePace(event);
            return;
        }
        List<? extends String> warehouse = POI_WAREHOUSE.get();
        if (warehouse.equals(List.of(
                "tacz:modern_kinetic_gun{GunId=tacz:ak47}@6",
                "tacz:modern_kinetic_gun{GunId=tacz:m4a1}@6",
                "tacz:modern_kinetic_gun{GunId=tacz:scar_l}@5",
                "tacz:modern_kinetic_gun{GunId=tacz:hk416d}@5",
                "tacz:modern_kinetic_gun{GunId=tacz:sks_tactical}@4",
                "tacz:modern_kinetic_gun{GunId=tacz:vector45}@4",
                "tacz:modern_kinetic_gun{GunId=tacz:hk_mp5a5}@6",
                "tacz:modern_kinetic_gun{GunId=tacz:m870}@5",
                "tacz:ammo{AmmoId=tacz:556x45}*30-60@11",
                "tacz:ammo{AmmoId=tacz:762x39}*30-60@11",
                "tacz:ammo{AmmoId=tacz:9mm}*30-60@9",
                "tacz:ammo{AmmoId=tacz:45acp}*24-48@7",
                "superbwarfare:us_chest_iotv@6",
                "superbwarfare:ru_chest_6b43@6",
                "superbwarfare:ru_helmet_6b47@7",
                "superbwarfare:us_helmet_pasgt@7",
                "superbwarfare:ge_helmet_m_35@4",
                "superbwarfare:armor_plate*1-2@7",
                "superbwarfare:repair_tool@6",
                "superbwarfare:medical_kit*1-2@7",
                "superbwarfare:crowbar@5",
                "superbwarfare:m18_smoke_grenade*1-2@5",
                "superbwarfare:parachute@3",
                "blackchannel:defibrillator@4",
                "tacz:attachment{AttachmentId=tacz:scope_acog_ta31}@4",
                "tacz:attachment{AttachmentId=tacz:scope_elcan_4x}@4",
                "tacz:attachment{AttachmentId=tacz:muzzle_silencer_mirage}@3",
                "tacz:attachment{AttachmentId=tacz:extended_mag_2}@4",
                "tacz:attachment{AttachmentId=tacz:extended_mag_3}@3",
                "minecraft:iron_ingot*4-8@5",
                "superbwarfare:primer*2-4@4"
        ))) {
            POI_WAREHOUSE.set(POI_WAREHOUSE.getDefault());
            if (POI_LOOT_ROLLS.get() == 3) POI_LOOT_ROLLS.set(2);
        } else if (warehouse.stream().anyMatch(line -> line.contains("GunId="))) {
            POI_WAREHOUSE.set(warehouse.stream().filter(line -> !line.contains("GunId=")).toList());
        }
        if (CACHE_AIRDROP.get().stream().anyMatch(line -> line.contains("GunId="))) {
            java.util.Set<String> legacyAmmo = java.util.Set.of("tacz:ammo{AmmoId=tacz:556x45}*60-120@12", "tacz:ammo{AmmoId=tacz:762x39}*60-120@12", "tacz:ammo{AmmoId=tacz:9mm}*60-120@10");
            CACHE_AIRDROP.set(CACHE_AIRDROP.get().stream()
                    .filter(line -> !line.contains("GunId=") && !legacyAmmo.contains(line)).toList());
            if (AIRDROP_ITEMS.get() == 4) AIRDROP_ITEMS.set(3);
            if (AIRDROP_FIRST_MINUTE.get() == 30) AIRDROP_FIRST_MINUTE.set(40);
        }
        java.util.Set<String> advanced = new java.util.HashSet<>();
        for (String line : RARE_TECH.getDefault()) advanced.add(lootItemId(line));
        advanced.add("superbwarfare:monitor");
        POI_POWER.set(POI_POWER.get().stream().filter(line -> !advanced.contains(lootItemId(line))).toList());
        CACHE_TOWER.set(CACHE_TOWER.get().stream().filter(line -> !advanced.contains(lootItemId(line))).toList());
        LOOT_VERSION.set(1);
        migratePace(event);
        event.getConfig().save();
    }

    private static void migratePace(net.minecraftforge.fml.event.config.ModConfigEvent.Loading event) {
        if (PACE_VERSION.get() >= 2) return;
        if (PACE_VERSION.get() < 1) migrateOldPace();
        if (AIRDROP_FIRST_MINUTE.get() == 8) AIRDROP_FIRST_MINUTE.set(3);
        PACE_VERSION.set(2);
        event.getConfig().save();
    }

    private static void migrateOldPace() {
        if (MATCH_DURATION_MINUTES.get() == 135) MATCH_DURATION_MINUTES.set(45);
        if (FINAL_DURATION_MINUTES.get() == 15) FINAL_DURATION_MINUTES.set(8);
        if (REVIVE_STAND_SECONDS.get() == 10) REVIVE_STAND_SECONDS.set(5);
        if (DOWNED_DURATION_TICKS.get() == 600) DOWNED_DURATION_TICKS.set(360);
        if (PVP_FREE_SECONDS.get() == 90) PVP_FREE_SECONDS.set(45);
        if (BEACON_SHIELD_SECONDS.get() == 600) BEACON_SHIELD_SECONDS.set(180);
        if (AIRDROP_FIRST_MINUTE.get() == 40) AIRDROP_FIRST_MINUTE.set(8);
        if (AIRDROP_INTERVAL_MINUTES.get() == 25) AIRDROP_INTERVAL_MINUTES.set(9);
        if (TOWER_HACK_SECONDS.get() == 20) TOWER_HACK_SECONDS.set(12);
        if (EVENT_FIRST_MINUTE.get() == 15) EVENT_FIRST_MINUTE.set(6);
        if (BEACON_TIER2_COST.get().equals(List.of("minecraft:iron_ingot*64", "minecraft:copper_ingot*32", "minecraft:redstone*16")))
            BEACON_TIER2_COST.set(BEACON_TIER2_COST.getDefault());
        if (BEACON_TIER3_COST.get().equals(List.of("minecraft:iron_block*32", "minecraft:diamond*8", "minecraft:obsidian*32")))
            BEACON_TIER3_COST.set(BEACON_TIER3_COST.getDefault());
        if (BEACON_REPAIR_ITEM_COUNT.get() == 8 && BEACON_REPAIR_ITEM.get().equals("minecraft:iron_ingot"))
            BEACON_REPAIR_ITEM_COUNT.set(5);

    }

    private static String lootItemId(String row) {
        return row.split("[{*@]", 2)[0].trim();
    }

    private static boolean balancedTechLoot(Object value) {
        if (!(value instanceof String entry)) return false;
        return !entry.contains("sbw_ew_addon:advanced_drone")
                && !entry.contains("sbw_ew_addon:advanced_monitor")
                && !entry.contains("electrodynamics:jetpack");
    }

    /** Запрещённые строки не проходят загрузку даже после ручного редактирования конфига. */
    private static boolean balancedAirdropLoot(Object value) {
        if (!balancedTechLoot(value)) return false;
        String entry = (String) value;
        return !entry.contains("GunId=tacz:ai_awp")
                && !entry.contains("GunId=tacz:m107")
                && !entry.contains("GunId=tacz:m95")
                && !entry.contains("GunId=tacz:minigun")
                && !entry.contains("GunId=tacz:rpg7")
                && !entry.contains("GunId=tacz:aa12")
                && !entry.contains("GunId=tacz:timeless50")
                && !entry.contains("minecraft:elytra")
                && !entry.contains("minecraft:enchanted_golden_apple")
                && !entry.contains("minecraft:netherite_ingot")
                && !entry.contains("electrodynamics:railgunplasma")
                && !entry.contains("electrodynamics:compositearmor")
                && !entry.contains("nuclearscience:reinforcedhazmat")
                && !entry.contains("ballistix:missile")
                && !entry.contains("ballistix:rocketlauncher")
                && !entry.contains("sbw_ew_addon:electromagnetic_gun")
                && !entry.contains("superbwarfare:us_chest_iotv")
                && !entry.contains("superbwarfare:ru_chest_6b43")
                && !entry.contains("superbwarfare:us_helmet_pasgt")
                && !entry.contains("superbwarfare:ru_helmet_6b47");
    }

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("ops");
        b.comment("Ложный огневой вызов бьёт по сохранённой отметке, не по телу игрока. Это не ядерный удар.");
        SWAT_ENABLED = b.define("swatEnabled", true);
        SWAT_BREAKS = b.define("swatBreaksBlocks", true);
        SWAT_FIRE = b.define("swatSetsFire", false);
        SWAT_POWER = b.defineInRange("swatPower", 3.0, 0.0, 8.0);
        SWAT_DELAY = b.defineInRange("swatDelaySeconds", 50, 5, 300);
        SWAT_CD = b.defineInRange("swatCooldownSeconds", 180, 0, 3600);
        BOMB_ENABLED = b.define("bombEnabled", true);
        BOMB_CD = b.defineInRange("bombCooldownSeconds", 75, 0, 3600);
        TRACE_CD = b.defineInRange("traceCooldownSeconds", 40, 0, 3600);
        b.comment("Погрешность TRACE. Ключ traceScatter, не старый traceBaseError: тот файл больше не читается, чтобы дефолт 500 доехал до уже созданных конфигов. 500 — намёк на биом. Обычный VPN умножает базу на traceVpnMul, глубокий на traceVpnDeep. Старый ключ traceVpnError больше не читается. Своя тарелка ужимает число. Старая отметка добавляет traceStaleError.");
        TRACE_BASE = b.defineInRange("traceScatter", 500, 0, 2000);
        TRACE_VPN_MUL = b.defineInRange("traceVpnMul", 1.5D, 1.0D, 8.0D);
        TRACE_VPN_DEEP = b.defineInRange("traceVpnDeepMul", 2.0D, 1.0D, 8.0D);
        TRACE_STALE = b.defineInRange("traceStaleError", 40, 0, 2000);
        TRACE_FAIL = b.defineInRange("traceFailPercent", 5, 0, 100);
        TRACE_FAIL_VPN = b.defineInRange("traceFailVpnPercent", 12, 0, 100);
        TRACE_FAIL_DEEP = b.defineInRange("traceFailDeepPercent", 35, 0, 100);
        TRACE_COST = b.defineInRange("traceCost", 2, 0, 5000);
        DEANON_COST = b.defineInRange("deanonCost", 4, 0, 5000);
        SWAT_COST = b.defineInRange("swatCost", 40, 0, 5000);
        SWAT_CONTRACT_COST = b.defineInRange("swatContractCost", 8, 0, 5000);
        BOMB_COST = b.defineInRange("bombCost", 3, 0, 5000);
        UAV_COST = b.defineInRange("uavCost", 3, 0, 5000);
        UAV_RANGE = b.defineInRange("uavRange", 96, 8, 256);
        UAV_ERROR = b.defineInRange("uavError", 30, 0, 2000);
        OPTIC_COST = b.defineInRange("opticCost", 6, 0, 5000);
        PEEK_COST = b.defineInRange("peekCost", 8, 0, 5000);
        OPTIC_CD = b.defineInRange("opticCooldownSeconds", 45, 0, 3600);
        PEEK_CD = b.defineInRange("peekCooldownSeconds", 60, 0, 3600);
        DEANON_CD = b.defineInRange("deanonCooldownSeconds", 60, 0, 3600);
        INTEL_STALE = b.defineInRange("intelStaleSeconds", 240, 30, 3600);
        MEMORY = b.defineInRange("memorySeconds", 180, 10, 3600);
        LOG_OPS = b.define("logOps", true);
        b.pop();

        b.push("signal");
        MESH_RANGE = b.defineInRange("meshRange", 96, 16, 512);
        UPLINK_RANGE = b.defineInRange("uplinkRange", 72, 8, 512);
        DISH_RANGE = b.defineInRange("dishRange", 720, 64, 4096);
        JAMMER_RANGE = b.defineInRange("jammerRange", 32, 4, 128);
        FARADAY_RANGE = b.defineInRange("faradayRange", 8, 2, 32);
        RADAR_PHONE = b.defineInRange("radarPhone", 52, 8, 256);
        RADAR_LAPTOP = b.defineInRange("radarLaptop", 110, 16, 512);
        b.comment("Радар видит игроков только при живой сети: стойка-аплинк рядом, тарелка или спутник. "
                + "Без сети телефон ловит только чужие узлы и структуры. false — старое поведение, "
                + "когда хватало одного заряженного телефона.");
        RADAR_NEEDS_UPLINK = b.define("radarNeedsUplink", true);
        b.comment("Поставленный блок приманки пишет позывные в этом радиусе. Координат не даёт.");
        LOGGER_RADIUS = b.defineInRange("loggerRadius", 50, 8, 128);
        DISH_RADAR_BONUS = b.defineInRange("dishRadarBonus", 80, 0, 512);
        b.comment("Дальность, на которой радар видит стойки, тарелки, глушилки и чужие радиоузлы. Игроков это не удлиняет.");
        STRUCTURE_RADAR = b.defineInRange("structureRadar", 360, 32, 2048);
        STRUCTURE_PHONE = b.defineInRange("structureRadarPhone", 180, 16, 2048);
        CRYPTO_PER_MIN = b.defineInRange("cryptoPerMinute", 4, 0, 64);
        b.comment("Один чекан на владельца в этом радиусе. Дальняя база чеканит отдельно. Потолок кошелька 5000.");
        RACK_MINT_RANGE = b.defineInRange("rackMintRange", 96, 16, 512);
        b.pop();

        b.push("integration");
        b.comment("ЭМИ Ballistix и побочный импульс ЭМИ-пушки EW гасят телефоны. Глушилки EW глушат канал. Дроны Superb Warfare видны на радаре.");
        HOOK_EMP = b.define("hookEmp", true);
        HOOK_JAMMER = b.define("hookEwJammers", true);
        HOOK_DRONE = b.define("hookDrones", true);
        EMP_SECONDS = b.defineInRange("empShutdownSeconds", 28, 1, 180);
        EMP_RADIUS = b.defineInRange("ballistixEmpRadius", 40, 4, 128);
        DRONE_EMP_RADIUS = b.defineInRange("droneEmpCollateralRadius", 16, 4, 64);
        b.pop();

        b.push("flood");
        b.comment("Текст, звуки и картинки флуда. Пустой floodLines оставляет короткие встроенные фразы. Звук — id события, например minecraft:block.note_block.bit. Картинка — путь ресурса. Свои PNG кладутся в config/blackchannel/flood, не больше 4 файлов по 48 КБ.");
        FLOOD_LINES = b.defineList("floodLines", List.of(
                "НЕИЗВЕСТНЫЙ НОМЕР",
                "ЛИНИЯ ЗАНЯТА",
                "ПОТОК ПАКЕТОВ",
                "ОБРАТНЫЙ ВЫЗОВ СОРВАН",
                "SIM ЗАБЛОКИРОВАНА",
                "ПЕТЛЯ МАРШРУТА",
                "КАНАЛ ПЕРЕГРУЖЕН",
                "ПОВТОРИТЕ КОД",
                "СООБЩЕНИЕ НЕ ДОСТАВЛЕНО",
                "ВАМ ЗВОНИЛИ 14 РАЗ",
                "СРОЧНО ПЕРЕЗВОНИТЕ",
                "БАЛАНС ОТРИЦАТЕЛЬНЫЙ"
        ), o -> o instanceof String);
        FLOOD_SOUNDS = b.defineList("floodSounds", List.of(
                "minecraft:block.note_block.bit",
                "minecraft:block.note_block.pling",
                "minecraft:block.note_block.bell",
                "minecraft:entity.experience_orb.pickup",
                "minecraft:block.amethyst_block.chime",
                "minecraft:entity.villager.no"
        ), o -> o instanceof String);
        FLOOD_IMAGES = b.defineList("floodImages", List.of(
                "blackchannel:textures/flood/noise.png",
                "blackchannel:textures/flood/warn.png"
        ), o -> o instanceof String);
        FLOOD_VOLUME = b.defineInRange("floodSoundVolume", 0.7D, 0.0D, 1.0D);
        FLOOD_SOUND_TICKS = b.defineInRange("floodSoundTicks", 10, 2, 200);
        FLOOD_CHAT_TICKS = b.defineInRange("floodChatTicks", 15, 5, 200);
        b.pop();

        b.push("caches");
        b.comment("Лут схронов. Строка: modid:item, modid:item*count или modid:item*min-max, "
                + "плюс необязательный вес через собаку: modid:item*1-2@25. Вес по умолчанию 10. "
                + "Нет предмета в сборке — строка пропускается. Лут выбирается по весам, а не по категориям: "
                + "чем больше вес, тем чаще предмет. Радиоактивных изотопов здесь нет. "
                + "Предметам с NBT (оружие и навесное TaCZ) можно задать теги в фигурных скобках: "
                + "tacz:modern_kinetic_gun{GunId=tacz:ak47}@7, tacz:attachment{AttachmentId=tacz:scope_t1}.");
        b.comment("Ранняя волна: только сырьё для телефона, аплинка, боеприпасов и первого техэтапа. "
                + "Готовое снаряжение вынесено в точки интереса.");
        CACHE_EARLY = b.defineList("cacheEarlyResourcesDense", List.of(
                "minecraft:iron_ingot*8-16@18",
                "minecraft:raw_iron*3-7@4",
                "minecraft:iron_nugget*8-18@6",
                "minecraft:copper_ingot*16-30@18",
                "minecraft:raw_copper*4-8@8",
                "minecraft:redstone*10-20@18",
                "minecraft:lapis_lazuli*6-12@9",
                "minecraft:gold_ingot*4-8@7",
                "minecraft:gold_nugget*6-14@5",
                "minecraft:gunpowder*8-14@18",
                "minecraft:quartz*3-7@5",
                "minecraft:amethyst_shard*2-5@4",
                "minecraft:coal*12-24@10",
                "minecraft:flint*5-10@5",
                "minecraft:sugar*4-8@4",
                "minecraft:string*3-7@4",
                "minecraft:glass*6-12@4",
                "minecraft:glass_pane*4-8@5",
                "minecraft:paper*4-10@7",
                "minecraft:leather*2-5@4",
                "electrodynamics:dustsulfur*5-10@6",
                "electrodynamics:dustniter*5-10@6",
                "electrodynamics:circuitbasic*1-3@3",
                "electrodynamics:platecopper*2-5@5",
                "electrodynamics:battery*1-2@3",
                "electrodynamics:ingotsteel*2-4@3",
                "superbwarfare:copper_plate*2-5@4",
                "superbwarfare:cell*1-2@4",
                "superbwarfare:common_material_pack@2",
                "blackchannel:battery_cell*1-2@4"
        ), o -> o instanceof String);
        b.comment("Средняя волна: увеличенные стаки и промышленные полуфабрикаты для брони, взрывчатки и ракет.");
        CACHE_MID = b.defineList("cacheMidResourcesDense", List.of(
                "minecraft:iron_ingot*14-26@18",
                "minecraft:raw_iron*4-9@4",
                "minecraft:copper_ingot*22-38@20",
                "minecraft:raw_copper*5-10@8",
                "minecraft:redstone*16-28@18",
                "minecraft:lapis_lazuli*8-16@9",
                "minecraft:gold_ingot*6-12@8",
                "minecraft:gunpowder*12-20@18",
                "minecraft:quartz*5-10@6",
                "minecraft:amethyst_shard*3-7@5",
                "minecraft:coal*14-28@7",
                "minecraft:ender_pearl*1-2@4",
                "minecraft:blaze_rod*1-2@3",
                "minecraft:obsidian*3-6@4",
                "minecraft:slime_ball*2-4@3",
                "electrodynamics:dustsulfur*7-14@8",
                "electrodynamics:dustniter*7-14@8",
                "electrodynamics:platesteel*3-7@5",
                "electrodynamics:platecopper*4-8@5",
                "electrodynamics:platelead*2-5@4",
                "electrodynamics:circuitbasic*2-4@5",
                "electrodynamics:circuitadvanced*1-2@3",
                "electrodynamics:motor*1-2@3",
                "electrodynamics:coil*1-3@3",
                "superbwarfare:common_material_pack*1-2@4",
                "superbwarfare:steel_ingot*4-8@6",
                "superbwarfare:cell*2-4@5",
                "superbwarfare:motor*1-2@3",
                "superbwarfare:propeller*1-2@3",
                "superbwarfare:high_energy_explosives*2-4@4",
                "superbwarfare:primer*3-7@4",
                "superbwarfare:grain*2-4@3",
                "superbwarfare:fusee@2"
        ), o -> o instanceof String);
        b.comment("Поздняя волна: крупные сырьевые стаки и редкие компоненты финальных проектов, но не готовое оружие.");
        CACHE_LATE = b.defineList("cacheLateResourcesDense", List.of(
                "minecraft:iron_ingot*20-36@18",
                "minecraft:raw_iron*6-12@4",
                "minecraft:copper_ingot*28-48@20",
                "minecraft:raw_copper*6-14@8",
                "minecraft:redstone*22-36@18",
                "minecraft:lapis_lazuli*12-22@9",
                "minecraft:gold_ingot*9-18@9",
                "minecraft:gunpowder*18-30@20",
                "minecraft:quartz*8-16@8",
                "minecraft:amethyst_shard*5-10@7",
                "minecraft:diamond*1-3@3",
                "minecraft:ender_eye*1-3@4",
                "minecraft:netherite_scrap*1-2@2",
                "electrodynamics:dustsulfur*12-22@8",
                "electrodynamics:dustniter*12-22@8",
                "electrodynamics:platesteel*6-12@6",
                "electrodynamics:circuitbasic*3-6@5",
                "electrodynamics:circuitadvanced*2-4@6",
                "electrodynamics:circuitelite*1-2@3",
                "electrodynamics:lithiumbattery*1-2@3",
                "electrodynamics:platehslasteel*2-5@4",
                "electrodynamics:platetitaniumcarbide*1-3@2",
                "electrodynamics:motor*1-2@4",
                "superbwarfare:rare_material_pack*1-2@5",
                "superbwarfare:epic_material_pack@2",
                "superbwarfare:grain*3-7@5",
                "superbwarfare:fusee*1-2@3",
                "superbwarfare:intelligent_chip*1-2@4",
                "superbwarfare:seeker*1-2@4",
                "superbwarfare:missile_engine*1-2@4",
                "superbwarfare:cannon_core@2",
                "superbwarfare:laser_unit*1-2@2",
                "superbwarfare:medium_battery_pack@3",
                "superbwarfare:high_energy_explosives*2-5@5",
                "superbwarfare:he_head@2"
        ), o -> o instanceof String);
        b.comment("Аирдроп: сбрасывается по расписанию в случайную точку карты, координаты видят все. Только верхушка лута.");
        CACHE_AIRDROP = b.defineList("cacheAirdropBalanced", List.of(
                "minecraft:iron_chestplate@7",
                "minecraft:iron_leggings@7",
                "minecraft:iron_helmet@8",
                "minecraft:shield@6",
                "superbwarfare:medical_kit*2-3@10",
                "superbwarfare:repair_tool@8",
                "superbwarfare:armor_plate*1-2@7",
                "superbwarfare:primer*3-5@6",
                "electrodynamics:circuitbasic*3-5@6",
                "electrodynamics:ingotlead*6-10@6",
                "blackchannel:battery_cell*3-5@6",
                "minecraft:iron_ingot*16-32@6"
        ), Config::balancedAirdropLoot);
        b.comment("Лут в чужие сундуки и данжи внутри зоны: небольшие стаки сырья, без готовой экипировки.");
        CACHE_DUNGEON = b.defineList("cacheDungeonResources", List.of(
                "minecraft:bread*1-4@12",
                "minecraft:iron_ingot*2-6@10",
                "minecraft:copper_ingot*3-8@10",
                "minecraft:redstone*2-8@8",
                "minecraft:gunpowder*1-3@8",
                "minecraft:lapis_lazuli*2-5@6",
                "minecraft:gold_ingot*1-3@5",
                "minecraft:quartz*1-4@5",
                "minecraft:amethyst_shard*1-3@4"
        ), o -> o instanceof String);
        b.comment("Сколько предметов выпадает в одном схроне: случайное число от минимума до максимума.");
        b.comment("Базовые значения лута рассчитаны на 8 игроков и 50 схронов. При более плотной расстановке "
                + "каждый схрон становится скромнее, чтобы общая экономика не удваивалась. false — масштаб не применяется.");
        LOOT_SCALING = b.define("lootScaling", true);
        b.comment("Верхний предел коэффициента: во столько раз максимум дороже может стать схрон.");
        LOOT_SCALE_MAX = b.defineInRange("lootScaleMax", 3.0D, 1.0D, 6.0D);
        CACHE_ITEMS_MIN = b.defineInRange("resourceCacheItemsMin", 4, 1, 12);
        CACHE_ITEMS_MAX = b.defineInRange("resourceCacheItemsMax", 8, 1, 12);
        b.comment("Средняя плотность схронов на миллион блоков площади. 100 означает примерно один схрон "
                + "на область 100x100 и не зависит от числа игроков или отрядов.");
        CACHES_PER_MILLION = b.defineInRange("resourceCachesPerMillionBlocks", 100.0D, 100.0D, 500.0D);
        CACHES_MAX = b.defineInRange("resourceCachesMaxDense", 512, 512, 2048);
        b.comment("Первый аирдроп появляется ближе к центру через airdropFirstMinute минут. Последующие — по всей карте каждые airdropIntervalMinutes. Координаты видят все.");
        AIRDROP_ENABLED = b.define("airdropEnabled", true);
        AIRDROP_FIRST_MINUTE = b.defineInRange("airdropFirstMinute", 3, 1, 180);
        AIRDROP_INTERVAL_MINUTES = b.defineInRange("airdropIntervalMinutes", 9, 5, 180);
        AIRDROP_ITEMS = b.defineInRange("airdropItems", 3, 1, 4);
        b.comment("Контракты отряда: сколько минут живёт задание до замены. Выполненное платит сразу, отчаянное — вдвое.");
        CONTRACT_MINUTES = b.defineInRange("contractMinutes", 10, 3, 60);
        b.comment("Как часто отряду добавляются новые задания (до трёх открытых).");
        CONTRACT_REFRESH_MINUTES = b.defineInRange("contractRefreshMinutes", 5, 1, 60);
        b.pop();

        b.push("pointsOfInterest");
        b.comment("Четыре типа процедурных объектов с тематическим лутом. Все сундуки доступны сразу.");
        POI_ENABLED = b.define("enabled", true);
        b.comment("Максимум копий каждого типа: на 500 блоков карты берётся одна копия, но не больше этого значения. По умолчанию 4 POI на 500, 8 на 1000 и 12 на 1500+.");
        POI_COPIES = b.defineInRange("maxCopiesPerType", 3, 0, 5);
        b.comment("Предпочтительные дистанции; на картах меньше 600 блоков автоматически уменьшаются, чтобы POI вообще поместились.");
        POI_BASE_DISTANCE = b.defineInRange("preferredBaseDistance", 150, 64, 512);
        POI_SPACING = b.defineInRange("preferredSpacing", 120, 48, 512);
        POI_LOOT_ROLLS = b.defineInRange("poiLootRolls", 2, 1, 3);
        POI_GAS = b.defineList("gasStationEquipmentBalanced", List.of(
                "minecraft:bread*2-6@10",
                "minecraft:apple*2-4@6",
                "minecraft:cooked_beef*1-3@4",
                "blackchannel:battery_cell*2-4@10",
                "superbwarfare:charging_station@5",
                "electrodynamics:battery*1-2@8",
                "voltaic:wrench@7",
                "electrodynamics:motor*1-2@6",
                "electrodynamics:coil*2-5@6",
                "electrodynamics:platecopper*2-5@5",
                "minecraft:coal*4-10@8",
                "superbwarfare:m18_smoke_grenade*1-2@6",
                "superbwarfare:medical_kit@6",
                "sbw_ew_addon:radio@7",
                "blackchannel:burner_phone@6",
                "blackchannel:burner_sim*1-2@7",
                "minecraft:iron_ingot*2-6@6"
        ), o -> o instanceof String);
        POI_WAREHOUSE = b.defineList("warehouseEquipmentBalanced", List.of(
                "minecraft:iron_ingot*4-8@16",
                "minecraft:copper_ingot*4-8@12",
                "minecraft:leather*2-5@10",
                "minecraft:string*2-5@9",
                "superbwarfare:primer*2-4@8",
                "superbwarfare:armor_plate@5",
                "superbwarfare:repair_tool@4",
                "superbwarfare:medical_kit@7",
                "superbwarfare:crowbar@3",
                "superbwarfare:m18_smoke_grenade@4",
                "tacz:attachment{AttachmentId=tacz:extended_mag_2}@3"
        ), o -> o instanceof String);
        POI_MINE = b.defineList("mineEquipmentBalanced", List.of(
                "minecraft:diamond_pickaxe@5",
                "minecraft:iron_pickaxe@8",
                "blackchannel:metal_detector@9",
                "electrodynamics:seismicscanner@6",
                "electrodynamics:electricdrill@4",
                "nuclearscience:geigercounter@5",
                "nuclearscience:antidote*1-2@5",
                "nuclearscience:iodinetablet*2-4@4",
                "voltaic:wrench@5",
                "superbwarfare:defuser@4",
                "superbwarfare:military_shovel@4",
                "ballistix:proximitydetector@4",
                "ballistix:defuser@4",
                "minecraft:raw_iron*4-8@8",
                "minecraft:raw_copper*4-8@8",
                "minecraft:raw_gold*2-4@5",
                "minecraft:gunpowder*4-8@6",
                "electrodynamics:ingotlead*1-3@4",
                "minecraft:torch*8-16@6"
        ), o -> o instanceof String);
        POI_POWER = b.defineList("powerStationEquipmentBalanced", List.of(
                "sbw_ew_addon:radio@8",
                "sbw_ew_addon:portable_jammer@7",
                "sbw_ew_addon:jammer@5",
                "sbw_ew_addon:direction_finder@7",
                "sbw_ew_addon:drone_interceptor@5",
                "sbw_ew_addon:phased_array_module*1-2@6",
                "sbw_ew_addon:fiber_optic_cable*8-24@8",
                "sbw_ew_addon:drone_net@6",
                "electrodynamics:electricbaton@5",
                "electrodynamics:battery*1-2@8",
                "electrodynamics:circuitbasic*2-4@6",
                "electrodynamics:coil*2-4@6",
                "blackchannel:battery_cell*2-5@8",
                "blackchannel:ids_module@6",
                "blackchannel:emp_hardening@6",
                "blackchannel:trace_logger@6",
                "blackchannel:decoy_beacon@5",
                "blackchannel:uplink_rack@4",
                "blackchannel:signal_jammer@5",
                "blackchannel:faraday_anchor@5",
                "blackchannel:sigint_dish@3",
                "ballistix:radargun@4",
                "ballistix:proximitydetector@3"
        ), Config::balancedTechLoot);
        b.pop();

        b.push("world");
        RUMOR_ENABLED = b.define("rumors", false);
        b.pop();

        b.push("match");
        b.comment("Полная длительность матча вместе с финалом. Включает финал. Для небольшой группы по умолчанию 45 минут.");
        MATCH_DURATION_MINUTES = b.defineInRange("matchDurationMinutes", 45, 20, 150);
        b.comment("Отсутствие PvP в начале матча, в секундах: игроки не могут ранить друг друга, удар даже не проходит. Мобы, падение, огонь и лава бьют как обычно. Отсчёт от старта матча, 0 — PvP сразу.");
        PVP_FREE_SECONDS = b.defineInRange("pvpFreeSeconds", 45, 0, 7200);
        b.comment("Последние минуты общей длительности: респаун отключён, смерть перманентная.");
        FINAL_DURATION_MINUTES = b.defineInRange("finalDurationMinutes", 8, 5, 30);
        b.comment("Очки — это не цель катки, а только способ выбрать победителя, если после финала живы несколько отрядов. Цель — сломать все чужие маяки и выжить.");
        SCORE_KILL = b.defineInRange("scoreKill", 2, 0, 100);
        SCORE_BED = b.defineInRange("scoreBed", 3, 0, 100);
        b.comment("Сломанный маяк стоит дорого: это и есть главная цель катки.");
        SCORE_BEACON = b.defineInRange("scoreBeacon", 8, 0, 100);
        REVIVE_STAND_SECONDS = b.defineInRange("reviveStandSeconds", 5, 3, 60);
        DOWNED_DURATION_TICKS = b.defineInRange("downedDurationTicks", 360, 200, 1200);
        b.comment("Сколько секунд от старта маяк отряда нельзя сломать: защита от раннего рейда. 0 — без щита.");
        BEACON_SHIELD_SECONDS = b.defineInRange("beaconShieldSeconds", 180, 0, 7200);
        b.comment("Радиус предупреждения о противнике у маяка. 0 — выключить датчик.");
        BEACON_ALERT_RADIUS = b.defineInRange("beaconAlertRadius", 20, 0, 128);
        b.comment("Минимальная пауза между повторными предупреждениями датчика маяка.");
        BEACON_ALERT_COOLDOWN_SECONDS = b.defineInRange("beaconAlertCooldownSeconds", 20, 3, 300);
        b.comment("Базовое число сегментов прочности маяка первого уровня.");
        BEACON_BASE_INTEGRITY = b.defineInRange("beaconBaseIntegrity", 3, 1, 20);
        b.comment("Дополнительные сегменты прочности за каждый уровень после первого.");
        BEACON_INTEGRITY_PER_TIER = b.defineInRange("beaconIntegrityPerTier", 1, 0, 10);
        b.comment("Сколько секунд после урона нельзя ремонтировать маяк.");
        BEACON_REPAIR_COOLDOWN_SECONDS = b.defineInRange("beaconRepairCooldownSeconds", 30, 0, 300);
        b.comment("Предмет и количество для ремонта одного сегмента.");
        BEACON_REPAIR_ITEM = b.define("beaconRepairItem", "minecraft:iron_ingot");
        BEACON_REPAIR_ITEM_COUNT = b.defineInRange("beaconRepairItemCount", 5, 1, 64);
        b.comment("Атомарная стоимость уровней маяка. Формат item*count; уровни усиливают только сам маяк.");
        BEACON_TIER2_COST = b.defineList("beaconTier2Cost",
                List.of("minecraft:iron_ingot*20", "minecraft:copper_ingot*12", "minecraft:redstone*8"), o -> o instanceof String);
        BEACON_TIER3_COST = b.defineList("beaconTier3Cost",
                List.of("minecraft:iron_ingot*40", "minecraft:gold_ingot*6", "minecraft:diamond*2"), o -> o instanceof String);
        b.comment("Entity registry IDs ракет, которые снимают один сегмент маяка. Остальные взрывы ядро не повреждают.");
        BEACON_ROCKET_ENTITIES = b.defineList("beaconRocketEntities", List.of(
                "superbwarfare:rpg_rocket_standard", "superbwarfare:rpg_rocket_tbg",
                "superbwarfare:javelin_missile", "superbwarfare:small_rocket",
                "superbwarfare:medium_rocket", "superbwarfare:wire_guide_missile",
                "superbwarfare:agm_65", "superbwarfare:kh_39"), o -> o instanceof String);
        b.comment("Правила предметов для ранее начатых матчей. В новых матчах сохраняются хотбар и надетая броня.");
        DEATH_DROP_CONSUMABLES = b.define("deathDropConsumables", true);
        b.comment("Дополнительные registry IDs предметов, которые считаются оружием/критическим оборудованием и не выпадают.");
        DEATH_KEEP_ITEMS = b.defineList("deathKeepItems", List.of(
                "tacz:modern_kinetic_gun", "tacz:attachment",
                "blackchannel:burner_phone", "blackchannel:field_laptop", "blackchannel:defibrillator",
                "ballistix:rocketlauncher", "ballistix:radargun", "sbw_ew_addon:electromagnetic_gun"), o -> o instanceof String);
        b.comment("Дополнительные item tags оружия/брони, которые не выпадают.");
        DEATH_KEEP_TAGS = b.defineList("deathKeepTags", List.of(
                "superbwarfare:gun", "superbwarfare:military_armor", "superbwarfare:military_armor_heavy"), o -> o instanceof String);
        b.comment("Сколько процентов кошелька теряется при окончательной смерти (в спектатор). 0 — не терять.");
        DEATH_CRYPTO_LOSS_PERCENT = b.defineInRange("deathCryptoLossPercent", 25, 0, 100);
        b.pop();

        b.push("intel");
        b.comment("TRACE даёт пеленг: направление на источник с угловой погрешностью. Чтобы получить точку, нужно два-три замера с разных мест — они пересекаются.");
        b.comment("Погрешность TRACE берётся из traceScatter и домножается на корень из (сторона карты / traceMapRefBlocks). false — погрешность одинаковая на любой карте.");
        TRACE_SCALE_MAP = b.define("traceScaleWithMap", true);
        b.comment("Размер карты, для которого настроен traceScatter. На 2500 при 1000 погрешность вырастает в 1.58 раза.");
        TRACE_MAP_REF = b.defineInRange("traceMapRefBlocks", 1000, 200, 8000);
        b.comment("Ширина пеленга в градусах на карте traceMapRefBlocks: половина угла, в котором лежит цель. 10 — на 800 блоках это ±140.");
        TRACE_BEAM_DEGREES = b.defineInRange("traceBeamDegrees", 10.0D, 2.0D, 40.0D);
        b.comment("Повторные TRACE по одной цели усредняются: каждый следующий замер режет погрешность на треть, но не больше четырёх раз. Платить всё равно за каждый.");
        TRACE_AVERAGE = b.define("traceAveraging", true);
        b.comment("Доля катки, на которой всем утекают координаты всех игроков с погрешностью (0.5 — половина матча).");
        LEAK_PLAYERS_AT = b.defineInRange("leakPlayersAt", 0.5D, 0.05D, 1.0D);
        b.comment("Доля катки, на которой всем утекают координаты всех маяков отрядов с погрешностью (0.75 — три четверти матча).");
        LEAK_BEACONS_AT = b.defineInRange("leakBeaconsAt", 0.75D, 0.05D, 1.0D);
        b.comment("Погрешность утечек в процентах от стороны карты: 8 — это ±200 блоков на карте 2500.");
        LEAK_SCATTER_PERCENT = b.defineInRange("leakScatterPercent", 8, 0, 40);
        b.pop();

        b.push("towers");
        b.comment("Вышки связи: высокие мачты на карте, на верхней площадке лежит хороший лут. На них видно половину карты, поэтому за них драка. 0 — не ставить.");
        TOWER_COUNT = b.defineInRange("towerCount", 6, 0, 12);
        b.comment("Класть ли на верхнюю площадку вышки контейнер с технологическим лутом.");
        TOWER_LOOT = b.define("towerLoot", true);
        b.comment("Число обычных выдач в сундуке вышки. Редкая техника разыгрывается отдельно.");
        TOWER_LOOT_ROLLS = b.defineInRange("towerTechnologyRolls", 6, 1, 12);
        b.comment("Лут вышки: связь, наблюдение, дроны и РЭБ. Формат как у остальных пулов: предмет*мин-макс@вес.");
        CACHE_TOWER = b.defineList("towerTechnologyLootBalanced", List.of(
                "sbw_ew_addon:radio*1-2@12",
                "sbw_ew_addon:portable_jammer@8",
                "sbw_ew_addon:direction_finder@8",
                "sbw_ew_addon:jammer@5",
                "sbw_ew_addon:phased_array_module*1-2@6",
                "sbw_ew_addon:fiber_optic_cable*8-24@9",
                "sbw_ew_addon:drone_net@6",
                "sbw_ew_addon:drone_interceptor@5",
                "superbwarfare:charging_station@3",
                "electrodynamics:battery*1-2@8",
                "electrodynamics:circuitbasic*1-3@6",
                "blackchannel:burner_phone@8",
                "blackchannel:battery_cell*1-3@8",
                "blackchannel:uplink_rack@4",
                "blackchannel:sigint_dish@4",
                "blackchannel:signal_jammer@5",
                "blackchannel:faraday_anchor@5",
                "blackchannel:trace_logger@6",
                "blackchannel:ids_module@6",
                "blackchannel:emp_hardening@6",
                "ballistix:radargun@4",
                "ballistix:proximitydetector@3"
        ), Config::balancedTechLoot);
        b.comment("Вышка работает как аплинк и тарелка: в этом радиусе от своей вышки связь есть.");
        TOWER_LINK_RADIUS = b.defineInRange("towerLinkRadius", 96, 16, 512);
        b.comment("Прибавка к радару телефона/ноутбука рядом со своей вышкой (в блоках).");
        TOWER_RADAR_BONUS = b.defineInRange("towerRadarBonus", 120, 0, 512);
        b.comment("Что даёт вышка: пеленг на любой шум 400, карта сектора 600 раз в 60с, крипта 2/мин, чат отряда 800 без стойки, перехват чужих действий");
        TOWER_PELENG_RADIUS = b.defineInRange("towerPelengRadius", 400, 32, 2048);
        TOWER_SECTOR_RADIUS = b.defineInRange("towerSectorRadius", 600, 32, 2048);
        TOWER_SECTOR_SECONDS = b.defineInRange("towerSectorSeconds", 60, 10, 600);
        TOWER_CHAT_RADIUS = b.defineInRange("towerChatRadius", 800, 32, 2048);
        TOWER_INTERCEPT_RADIUS = b.defineInRange("towerInterceptRadius", 400, 32, 2048);
        b.comment("Металлоискатель: на каком расстоянии в блоках он замечает схрон.");
        DETECTOR_RADIUS = b.defineInRange("detectorRadius", 50, 8, 200);
        b.comment("Металлоискатель: сколько раз его можно использовать до поломки.");
        DETECTOR_USES = b.defineInRange("detectorUses", 40, 1, 500);
        TOWER_CRYPTO_PER_MIN = b.defineInRange("towerCryptoPerMin", 2, 0, 100);
        TOWER_HACK_SECONDS = b.defineInRange("towerHackSeconds", 12, 2, 120);
        TOWER_DISABLE_SECONDS = b.defineInRange("towerDisableSeconds", 300, 10, 3600);
        TOWER_SHOCK_DAMAGE = b.defineInRange("towerShockDamage", 2.0D, 0.0D, 20.0D);
        TOWER_BREAK_DISABLE_SECONDS = b.defineInRange("towerBreakDisableSeconds", 120, 10, 1800);
        b.comment("Платные действия с вышки: камера и скан");
        TOWER_CAM_COST = b.defineInRange("towerCamCost", 6, 0, 100);
        b.comment("Радиус чанков, вручную передаваемых удалённой камере: 2 означает окно 5x5. Значения выше 3 не допускаются из-за сетевой нагрузки.");
        TOWER_CAM_CHUNK_RADIUS = b.defineInRange("towerCamChunkRadius", 2, 1, 3);
        TOWER_SCAN_COST = b.defineInRange("towerScanCost", 4, 0, 100);
        b.pop();

        b.push("events");
        b.comment("События вечера: раз в eventIntervalMinutes канал объявляет ЭМИ-шторм, тишину, аукцион или сводку. false — не проводить.");
        EVENT_ENABLED = b.define("eventsEnabled", true);
        EVENT_FIRST_MINUTE = b.defineInRange("eventFirstMinute", 6, 1, 180);
        EVENT_INTERVAL_MINUTES = b.defineInRange("eventIntervalMinutes", 12, 5, 180);
        b.comment("Аукцион: раз в катку на рынок выставляется лот, который никто не видит до покупки. Торгуются вслепую.");
        AUCTION_ENABLED = b.define("auctionEnabled", true);
        b.comment("Только ранее начатые матчи. Узел: терминал в центре карты включается за nodeMinutesBeforeEnd минут до конца финала и даёт очки за удержание. 0 — не включать.");
        NODE_MINUTES_BEFORE_END = b.defineInRange("nodeMinutesBeforeEnd", 10, 0, 60);
        b.pop();

        b.push("tempo");
        PACE_VERSION = b.defineInRange("version", 0, 0, 2);
        b.pop();
        b.push("lootBalance");
        LOOT_VERSION = b.defineInRange("version", 0, 0, 1);
        WAREHOUSE_CHANCE = b.defineInRange("warehouseGunChance", 15, 0, 100);
        POWER_CHANCE = b.defineInRange("powerRareChance", 15, 0, 100);
        TOWER_CHANCE = b.defineInRange("towerRareChance", 30, 0, 100);
        AIRDROP_CHANCE = b.defineInRange("airdropGunChance", 60, 0, 100);
        WAREHOUSE_AMMO_MIN = b.defineInRange("warehouseAmmoMin", 6, 0, 64);
        WAREHOUSE_AMMO_MAX = b.defineInRange("warehouseAmmoMax", 10, 0, 64);
        AIRDROP_AMMO_MIN = b.defineInRange("airdropAmmoMin", 16, 0, 64);
        AIRDROP_AMMO_MAX = b.defineInRange("airdropAmmoMax", 32, 0, 64);
        WAREHOUSE_GUNS = b.defineListAllowEmpty(java.util.List.of("warehouseGuns"), List.of(
                "tacz:modern_kinetic_gun{GunId=tacz:glock_17}@1",
                "tacz:modern_kinetic_gun{GunId=tacz:m1911}@1"
        ), Config::balancedAirdropLoot);
        RARE_TECH = b.defineListAllowEmpty(java.util.List.of("advancedEquipment"), List.of(
                "superbwarfare:drone@5",
                "superbwarfare:thermal_imaging_goggles@4",
                "electrodynamics:nightvisiongoggles@5",
                "blackchannel:deep_vpn@4",
                "blackchannel:satellite_firmware@2",
                "blackchannel:field_laptop@6",
                "sbw_ew_addon:electromagnetic_gun@3"
        ), Config::balancedTechLoot);
        AIRDROP_GUNS = b.defineListAllowEmpty(java.util.List.of("airdropGuns"), List.of(
                "tacz:modern_kinetic_gun{GunId=tacz:ak47}@8",
                "tacz:modern_kinetic_gun{GunId=tacz:m4a1}@8",
                "tacz:modern_kinetic_gun{GunId=tacz:scar_l}@7",
                "tacz:modern_kinetic_gun{GunId=tacz:hk416d}@7",
                "tacz:modern_kinetic_gun{GunId=tacz:hk_mp5a5}@9",
                "tacz:modern_kinetic_gun{GunId=tacz:m870}@7"
        ), Config::balancedAirdropLoot);
        b.pop();
        b.push("shop");
        for (var entry : dev.blackchannel.logic.Catalog.products()) {
            SHOP_PRICES.put(entry.id(), b.defineInRange(entry.id() + "Price", entry.price(), 1, 5000));
            SHOP_COUNTS.put(entry.id(), b.defineInRange(entry.id() + "Count", entry.count(), 1, 64));
        }
        b.pop();

        SPEC = b.build();
    }

    private Config() {}
}
