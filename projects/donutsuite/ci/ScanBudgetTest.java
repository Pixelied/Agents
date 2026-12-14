import com.donutsuite.core.WorldScanBudget;

public final class ScanBudgetTest {
    public static void main(String[] args) {
        check(0, 24000);
        check(1, 24000);
        check(2, 12000);
        check(3, 8000);
        for (int i = 1; i <= 17; i++) {
            WorldScanBudget.beginTick(i);
            int quota = WorldScanBudget.perScannerQuota();
            if (quota <= 0 || quota * i > 24000)
                throw new AssertionError("Invalid global quota for " + i + " scanners: " + quota);
        }
        WorldScanBudget.beginTick(0);
        if (WorldScanBudget.perScannerQuota() != 24000) throw new AssertionError("Budget did not reset");
        System.out.println("Shared scan budget tests passed.");
    }

    private static void check(int scanners, int expected) {
        WorldScanBudget.beginTick(scanners);
        if (WorldScanBudget.perScannerQuota() != expected)
            throw new AssertionError("Incorrect quota: " + scanners);
    }
}
