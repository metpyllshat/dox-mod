package dev.blackchannel.event;

import dev.blackchannel.BlackChannelMod;
import dev.blackchannel.Config;
import dev.blackchannel.api.BlackChannelAPI;
import dev.blackchannel.block.NodeBlockEntity;
import dev.blackchannel.logic.Bridges;
import dev.blackchannel.logic.Minigame;
import dev.blackchannel.logic.Ops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.Locale;

@Mod.EventBusSubscriber(modid = BlackChannelMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GameEvents {
    private GameEvents() {}

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Ops.tick(server);
        Minigame.tick(server);
        dev.blackchannel.logic.Duel.tick(server);
        dev.blackchannel.logic.Towers.tickChunkResync(server);
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item && event.getLevel() instanceof ServerLevel level) {
            dev.blackchannel.logic.Ops.migrateIdentityItem(level.getServer(), item.getItem());
        }
        String name = event.getEntity().getClass().getName().toLowerCase(Locale.ROOT);
        if (name.contains("entityblast") || name.contains("emp")) Bridges.watch(event.getEntity());
    }

    @SubscribeEvent
    public static void explode(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        // Щит маяка: в первые минуты взрыв его не снимает
        Minigame.onExplode(event);
        dev.blackchannel.logic.Towers.onExplosion(level, event.getExplosion().getPosition(), event.getAffectedBlocks());
        if (!Config.HOOK_EMP.get()) return;
        Entity exploder = event.getExplosion().getExploder();
        if (exploder == null) return;
        if (!exploder.getClass().getName().toLowerCase(Locale.ROOT).contains("emp")) return;
        Vec3 pos = event.getExplosion().getPosition();
        BlackChannelAPI.pulse(level, BlockPos.containing(pos.x, pos.y, pos.z), Config.EMP_RADIUS.get(), Config.EMP_SECONDS.get());
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        dev.blackchannel.logic.Duel.shutdown(event.getServer());
        dev.blackchannel.logic.Towers.discardAllCameras(event.getServer());
        dev.blackchannel.logic.Towers.resetRuntime(null);
        Minigame.resetRuntime(event.getServer());
        NodeBlockEntity.clearIndex();
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        dev.blackchannel.logic.Towers.resetRuntime(dev.blackchannel.data.MatchData.get(event.getServer()));
        Minigame.onServerStarted(event.getServer());
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        Minigame.onHurt(event);
        // Сначала применяются PvP/щитовые правила мини-игры. Отменённый урон камеру не сбрасывает.
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && event.getAmount() > 0f) {
            dev.blackchannel.logic.Towers.camHurt(player);
        }
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.camExit(player)) {
            event.setCanceled(true);
            return;
        }
        Minigame.onAttack(event);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) dev.blackchannel.logic.Towers.restoreCam(player);
        Minigame.onDeath(event);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dev.blackchannel.logic.Towers.restoreCam(player);
            Minigame.onRespawn(player);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer original) {
            dev.blackchannel.logic.Towers.disconnectCamera(original);
        }
    }

    @SubscribeEvent
    public static void trackPlayer(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer subject)
            dev.blackchannel.net.ModNetwork.syncWound(viewer, subject);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dev.blackchannel.logic.Ops.migrateIdentityItems(player);
            Minigame.onLogin(player);
            dev.blackchannel.net.ModNetwork.syncWound(player, player);
            dev.blackchannel.logic.Towers.restoreCam(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) dev.blackchannel.logic.Towers.disconnectCamera(player);
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dev.blackchannel.logic.Towers.restoreCam(player);
            dev.blackchannel.net.ModNetwork.syncStatus(player);
        }
    }

    @SubscribeEvent
    public static void containerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (net.minecraft.world.inventory.Slot slot : event.getContainer().slots) {
            if (dev.blackchannel.logic.Ops.migrateIdentityItem(player.getServer(), slot.getItem())) slot.setChanged();
        }
    }

    @SubscribeEvent
    public static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        // Во время обзора с вышки блоки не трогаем, клик выводит из обзора
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.isCamActive(player)) {
            dev.blackchannel.logic.Towers.camExit(player);
            event.setCanceled(true);
            return;
        }
        Minigame.onUseBlock(event);
    }

    @SubscribeEvent
    public static void useItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.isCamActive(player)) {
            dev.blackchannel.logic.Towers.camExit(player);
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !Minigame.isDowned(player)) return;
        // Лежачий может дёрнуть дефибриллятор на себе
        if (Minigame.holdsDefib(player) && Minigame.selfDefib(player)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.isCamActive(player)) {
            dev.blackchannel.logic.Towers.camExit(player);
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            if (event.getLevel() instanceof ServerLevel level
                    && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) {
                dev.blackchannel.logic.Towers.terminalHit(player, event.getPos());
                event.setCanceled(true);
                return;
            }
            Minigame.onBeaconHit(player, event.getPos());
        }
        if (event.getEntity() instanceof ServerPlayer player && Minigame.isDowned(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        if (!event.getState().is(dev.blackchannel.registry.ModContent.BEACON.get())) return;
        // Hard-cap enchanted and modded pickaxes so an objective beacon still takes roughly 15 seconds.
        event.setNewSpeed(Math.min(event.getNewSpeed(), 6.0f));
    }

    @SubscribeEvent
    public static void interactSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.camExit(player)) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && Minigame.isDowned(player)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void toss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !Minigame.isDowned(player)) return;
        // Forge has already removed this stack from its slot. Leave any overflow in the world.
        var remainder = event.getEntity().getItem().copy();
        var inventory = player.getInventory();
        if (player.getMainHandItem().isEmpty()) {
            inventory.setItem(inventory.selected, remainder);
            event.setCanceled(true);
        } else {
            inventory.add(remainder);
            if (remainder.isEmpty()) event.setCanceled(true);
            else event.getEntity().setItem(remainder);
        }
        inventory.setChanged();
        player.containerMenu.broadcastFullState();
    }

    @SubscribeEvent
    public static void useStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && Minigame.isDowned(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void interactEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.camExit(player)) {
            event.setCanceled(true);
            return;
        }
        Minigame.onInteractEntity(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void broken(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && dev.blackchannel.logic.Towers.isCamActive(player)) {
            event.setCanceled(true);
            return;
        }
        if (event.getLevel() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) {
            event.setCanceled(true);
            return;
        }
        Minigame.onBreak(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placed(EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) {
            event.setCanceled(true);
            return;
        }
        Minigame.onPlace(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void multiPlaced(BlockEvent.EntityMultiPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (var snapshot : event.getReplacedBlockSnapshots()) {
            if (dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, snapshot.getPos())) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void livingDestroy(LivingDestroyBlockEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void toolModify(BlockEvent.BlockToolModificationEvent event) {
        if (event.getLevel() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isGeneratedTowerPart(level, event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void piston(PistonEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level
                && dev.blackchannel.logic.Towers.isNearGeneratedTower(level, event.getPos(), 14)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        Minigame.onLivingTick(event);
    }

    @SubscribeEvent
    public static void chunk(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        Minigame.onChunk(level, chunk);
    }
}
