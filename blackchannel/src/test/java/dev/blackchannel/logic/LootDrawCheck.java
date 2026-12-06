package dev.blackchannel.logic;

import java.util.Random;

public final class LootDrawCheck {
    public static void main(String[] args) {
        for (int chance : new int[]{0, 15, 100}) {
            Random random = new Random(92731);
            int found = 0;
            for (int building = 0; building < 10000; building++) {
                int slot = LootDraw.rewardChest(chance, 3, random::nextInt);
                if (slot < -1 || slot >= 3) throw new AssertionError("Invalid warehouse chest");
                if (slot >= 0) found++;
            }
            if (chance == 15 ? found < 1400 || found > 1600 : found != chance * 100)
                throw new AssertionError("Unexpected percentage: " + found);
            System.out.println("Warehouse " + chance + "%: " + found + " / 10000");
        }
    }
}
