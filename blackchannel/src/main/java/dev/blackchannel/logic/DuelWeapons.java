package dev.blackchannel.logic;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IGun;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

final class DuelWeapons {
    private final DuelPlayer bot;
    private ItemStack drawn = ItemStack.EMPTY;
    private int nextShot, dryUntil;
    DuelWeapons(DuelPlayer bot) { this.bot = bot; }

    static void kit(ServerPlayer player) {
        if (ModList.get().isLoaded("tacz")) TaCZ.kit(player);
        else {
            give(player, new ItemStack(Items.BOW));
            give(player, new ItemStack(Items.ARROW, 24));
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    void lower() {
        if (!drawn.isEmpty() && ModList.get().isLoaded("tacz")) TaCZ.lower(bot);
        if (bot.isUsingItem() && bot.getUseItem().is(Items.BOW)) bot.stopUsingItem();
        drawn = ItemStack.EMPTY;
    }

    boolean ranged(ServerPlayer enemy, DuelLog log) {
        if (bot.tickCount >= dryUntil && ModList.get().isLoaded("tacz") && bot.equip(TaCZ::usable)) {
            var gun = bot.getMainHandItem();
            bot.halt();
            bot.face(enemy.position().add(0, enemy.getBbHeight() * .62, 0));
            if (drawn != gun) {
                drawn = gun;
                TaCZ.draw(bot);
                nextShot = bot.tickCount + 12;
            }
            strafe(enemy);
            if (bot.tickCount >= nextShot) {
                nextShot = bot.tickCount + 7 + bot.getRandom().nextInt(6);
                if (!TaCZ.shoot(bot, log)) { dryUntil = bot.tickCount + 80; lower(); return false; }
            }
            return true;
        }
        if (!bot.equip(s -> s.is(Items.BOW)) || bot.getProjectile(bot.getMainHandItem()).isEmpty()) return false;
        bot.halt();
        bot.face(enemy.position().add(0, enemy.getBbHeight() * .55 + .025 * bot.distanceTo(enemy), 0));
        if (!bot.isUsingItem()) bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND);
        else if (bot.getTicksUsingItem() >= 20) { bot.releaseUsingItem(); log.shots++; log.setDirty(); }
        return true;
    }

    private void strafe(ServerPlayer enemy) {
        if (!bot.onGround() || bot.distanceToSqr(enemy) < 25 || bot.tickCount % 64 >= 40) return;
        int side = (bot.tickCount / 32) % 2 == 0 ? 1 : -1;
        var offset = net.minecraft.world.phys.Vec3.directionFromRotation(0, bot.getYRot() - 90).scale(side * 1.4);
        var nextFoot = net.minecraft.core.BlockPos.containing(bot.position().add(offset));
        var level = bot.serverLevel();
        if (level.getBlockState(nextFoot.below()).isFaceSturdy(level, nextFoot.below(), net.minecraft.core.Direction.UP)
                && level.noCollision(bot, bot.getBoundingBox().move(offset))) bot.xxa = side * .7f;
    }

    // Kept in a separate class so the same mod also loads in worlds without TaCZ.
    private static final class TaCZ {
        static void kit(ServerPlayer player) {
            ItemStack pistol = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("tacz", "modern_kinetic_gun")));
            var api = IGun.getIGunOrNull(pistol);
            api.setGunId(pistol, new ResourceLocation("tacz", "glock_17"));
            api.setCurrentAmmoCount(pistol, 8);
            api.setBulletInBarrel(pistol, true);
            give(player, pistol);
            ItemStack rounds = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("tacz", "ammo")), 18);
            rounds.getOrCreateTag().putString("AmmoId", "tacz:9mm");
            give(player, rounds);
        }
        static boolean usable(ItemStack s) { return IGun.getIGunOrNull(s) != null; }
        static void draw(DuelPlayer p) { IGunOperator.fromLivingEntity(p).draw(p::getMainHandItem); }
        static void lower(DuelPlayer p) { IGunOperator.fromLivingEntity(p).aim(false); }
        static boolean shoot(DuelPlayer p, DuelLog log) {
            var op = IGunOperator.fromLivingEntity(p);
            op.aim(true);
            float pitch = p.getXRot() + (float)p.getRandom().triangle(0, 1.4);
            float yaw = p.getYRot() + (float)p.getRandom().triangle(0, 1.4);
            switch (op.shoot(() -> pitch, () -> yaw)) {
                case SUCCESS -> { log.shots++; log.setDirty(); }
                case NO_AMMO -> {
                    var stack = p.getMainHandItem();
                    if (!(stack.getItem() instanceof com.tacz.guns.api.item.gun.AbstractGunItem gun) || !gun.canReload(p, stack)) return false;
                    op.reload();
                }
                case NEED_BOLT -> op.bolt();
                case NOT_DRAW -> draw(p);
                default -> { }
            }
            return true;
        }
    }
}
