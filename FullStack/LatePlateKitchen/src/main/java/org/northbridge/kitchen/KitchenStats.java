package org.northbridge.kitchen;

import java.util.concurrent.atomic.AtomicInteger;

public class KitchenStats {

    private final AtomicInteger completed =
            new AtomicInteger(0);

    private final AtomicInteger onTime =
            new AtomicInteger(0);

    private final AtomicInteger incoming =
            new AtomicInteger(0);

    private long timeLimitMillis = 250;

    public void recordIncoming() {
        incoming.incrementAndGet();
    }

    public int getIncomingCount() {
        return incoming.get();
    }

    public int getCompletedCount() {
        return completed.get();
    }

    public int getOnTimeCount() {
        return onTime.get();
    }

    public int getLateCount() {
        return completed.get() - onTime.get();
    }

    public double getOnTimeRate() {
        int total = completed.get();
        return total == 0 ? 0.0 : onTime.get() * 100.0 / total;
    }

    public boolean isTargetAchieved() {
        return completed.get() > 0 && getOnTimeRate() >= 95.0;
    }

    public void setShiftSeconds(int secondsPerShift) {

        // 12 hours = 720 simulated minutes
        // 15 minutes = 1/48 of a shift

        timeLimitMillis =
                secondsPerShift * 1000L / 48;
    }

    public long getTimeLimitMillis() {
        return timeLimitMillis;
    }

    public void recordCompletion(Order order) {

        long elapsed =
                System.currentTimeMillis()
                        - order.getArrivalTime();

        completed.incrementAndGet();

        if (elapsed <= timeLimitMillis) {
            onTime.incrementAndGet();
        }
    }

    public void displayResults() {

        int total = completed.get();

        int readyOnTime = onTime.get();

        double rate = total == 0
                ? 0
                : readyOnTime * 100.0 / total;

        System.out.println("\n===== KITCHEN RESULTS =====");

        System.out.println("Completed orders: " + total);

        System.out.println("On-time orders: " + readyOnTime);

        System.out.println(
                "Late orders: " + (total - readyOnTime));

        System.out.printf(
                "On-time rate: %.2f%%%n", rate);

        System.out.println("Target: 95%");

        if (total == 0) {

            System.out.println("No orders completed.");

        } else if (rate >= 95) {

            System.out.println("Target achieved.");

        } else {

            System.out.println("Target not achieved.");
        }
    }
}