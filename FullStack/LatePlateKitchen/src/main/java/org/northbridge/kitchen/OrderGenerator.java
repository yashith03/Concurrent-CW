package org.northbridge.kitchen;

public class OrderGenerator implements Runnable {

    private final Kitchen kitchen;

    private volatile boolean running = true;

    public OrderGenerator(Kitchen kitchen) {

        this.kitchen = kitchen;
    }

    public void stopGenerating() {

        running = false;
    }

    @Override
    public void run() {

        int orderId = 1;

        Station[] stations = Station.values();

        try {

            while (running) {

                // Select a random station
                int index =
                        (int)(Math.random() * stations.length);

                Station station = stations[index];

                Order order =
                        new Order(orderId, station);

                kitchen.addOrder(order);

                orderId++;

                // Random arrival after 6 to 24 minutes
                int arrivalMinutes =
                        6 + (int)(Math.random() * 19);

                long millisPerMinute =
                        kitchen.getStats()
                                .getTimeLimitMillis() / 15;

                long delayMillis =
                        arrivalMinutes * millisPerMinute;

                Thread.sleep(
                        Math.max(1, delayMillis));
            }

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();
        }

        System.out.println(
                "Order generator stopped.");
    }
}