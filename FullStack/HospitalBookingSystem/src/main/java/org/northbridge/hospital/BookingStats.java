package org.northbridge.hospital;

import java.util.concurrent.atomic.AtomicInteger;

public class BookingStats {

    private final AtomicInteger successful =
            new AtomicInteger(0);

    private final AtomicInteger failed =
            new AtomicInteger(0);

    public void recordSuccess() {
        successful.incrementAndGet();
    }

    public void recordFailure() {
        failed.incrementAndGet();
    }

    public int getSuccessfulCount() {
        return successful.get();
    }

    public int getFailedCount() {
        return failed.get();
    }

    public int getProcessedCount() {
        return successful.get() + failed.get();
    }

    public double getSuccessRate() {
        int successCount = successful.get();
        int total = successCount + failed.get();
        return total == 0 ? 0.0 : successCount * 100.0 / total;
    }

    public void displayResults(long startTime) {

        int successCount = successful.get();

        int failureCount = failed.get();

        int total = successCount + failureCount;

        double successRate = total == 0
                ? 0
                : successCount * 100.0 / total;

        // Calculate execution time in seconds
        double seconds =
                (System.currentTimeMillis() - startTime) / 1000.0;

        System.out.println("\n===== BOOKING RESULTS =====");

        System.out.println("Total patients processed: " + total);

        System.out.println("Successful bookings: " + successCount);

        System.out.println("Failed bookings: " + failureCount);

        System.out.printf(
                "Success rate: %.2f%%%n", successRate);

        System.out.printf(
                "Total execution time: %.2f seconds%n", seconds);
    }
}