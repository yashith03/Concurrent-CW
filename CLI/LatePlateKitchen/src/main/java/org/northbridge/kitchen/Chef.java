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

    public Chef(
            String name,
            Station station,
            BlockingQueue<Order> queue,
            KitchenStats stats) {

        this.name = name;

        this.station = station;

        this.queue = queue;

        this.stats = stats;
    }

    public void stopChef(boolean finishPending) {

        drain = finishPending;

        stopping = true;
    }

    @Override
    public void run() {

        System.out.println(
                name + " started work.");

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
        }

        System.out.println(
                name + " finished work.");
    }

    private void cook(Order order)
            throws InterruptedException {

        System.out.println(
                name + " started Order "
                        + order.getId()
                        + " (" + station + ")");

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

        System.out.println(
                name + " completed Order "
                        + order.getId());
    }
}