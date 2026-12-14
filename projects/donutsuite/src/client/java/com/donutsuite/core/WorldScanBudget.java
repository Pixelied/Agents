package com.donutsuite.core;

/** Shared per-tick work budget divided evenly across active block scanners. */
public final class WorldScanBudget {
    private static final int MAX_BLOCK_CHECKS_PER_TICK = 24_000;
    private static int perScannerQuota = MAX_BLOCK_CHECKS_PER_TICK;

    private WorldScanBudget() { }

    public static void beginTick(int activeScanners) {
        perScannerQuota = activeScanners <= 0
                ? MAX_BLOCK_CHECKS_PER_TICK
                : Math.max(500, MAX_BLOCK_CHECKS_PER_TICK / activeScanners);
    }

    public static int perScannerQuota() {
        return perScannerQuota;
    }
}
