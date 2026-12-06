package dev.blackchannel.logic;

import java.util.function.IntUnaryOperator;

/** Each building draws once, before any of its containers can be opened. */
public final class LootDraw {
    private LootDraw() {}

    public static int rewardChest(int percent, int chestCount, IntUnaryOperator nextInt) {
        if (chestCount < 1 || percent <= 0 || nextInt.applyAsInt(100) >= percent) return -1;
        return nextInt.applyAsInt(chestCount);
    }
}
