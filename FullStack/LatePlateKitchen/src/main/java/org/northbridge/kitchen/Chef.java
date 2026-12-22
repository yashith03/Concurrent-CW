package org.northbridge.kitchen;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

public class Chef implements Runnable {

    private final String name;

    private final Station station;

    private final BlockingQueue<Order> queue;

    private final KitchenStats stats;

    private volatile boolean stopping = false;

    private volatile boolean drain = false;

    private volatile String status = "idle";

    private volatile int activeOrderId = 0;

    private final Kitchen kitchen;

    public Chef(
            String name,
            Station station,
            BlockingQueue<Order> queue,
            KitchenStats stats) {
        this(name, station, queue, stats, null);
    }

    public Chef(
            String name,
            Station station,
            BlockingQueue<Order> queue,
            KitchenStats stats,
            Kitchen kitchen) {

        this.name = name;

        this.station = station;

        this.queue = queue;

        this.stats = stats;

        this.kitchen = kitchen;
    }

    public String getName() {
        return name;
    }

    public Station getStation() {
        return station;
    }

    public String getStatus() {
        return status;
    }

    public int getActiveOrderId() {
        return activeOrderId;
    }

    public void stopChef(boolean finishPending) {

        drain = finishPending;

        stopping = true;
    }

    @Override
    public void run() {

        status = "waiting";

        System.out.println(
                name + " started work.");
        if (kitchen != null) {
            kitchen.emitEvent(name + " started work.");
        }

        try {

            while (!stopping
                    || (drain && !queue.isEmpty())) {

                Order order = queue.poll(
                        100,
                        TimeUnit.MILLISECONDS);

                if (order != null) {
                    cook(order);
                }
            }

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            System.out.println(
                    name + " interrupted.");
            if (kitchen != null) {
                kitchen.emitEvent(name + " interrupted.");
            }
        }

        activeOrderId = 0;
        status = "finished";

        System.out.println(
                name + " finished work.");
        if (kitchen != null) {
            kitchen.emitEvent(name + " finished work.");
        }
    }

    private void cook(Order order)
            throws InterruptedException {

        activeOrderId = order.getId();
        status = "cooking";

        String startMsg = name + " started Order "
                + order.getId()
                + " (" + station + ")";
        System.out.println(startMsg);
        if (kitchen != null) {
            kitchen.emitEvent(startMsg);
        }

        // Simulate 3 to 6 kitchen minutes
        int cookingMinutes =
                3 + (int)(Math.random() * 4);

        long millisPerMinute =
                stats.getTimeLimitMillis() / 15;

        long cookingMillis =
                cookingMinutes * millisPerMinute;

        Thread.sleep(
                Math.max(1, cookingMillis));

        stats.recordCompletion(order);

        String doneMsg = name + " completed Order "
                + order.getId();
        System.out.println(doneMsg);
        if (kitchen != null) {
            kitchen.emitEvent(doneMsg);
        }

        activeOrderId = 0;
        status = "waiting";
    }
}