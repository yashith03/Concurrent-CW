package org.northbridge.kitchen;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

public class Kitchen {

    private final BlockingQueue<Order> pizzaQueue =
            new ArrayBlockingQueue<>(100);

    private final BlockingQueue<Order> burgerQueue =
            new ArrayBlockingQueue<>(100);

    private final BlockingQueue<Order> noodleQueue =
            new ArrayBlockingQueue<>(100);

    private final KitchenStats stats =
            new KitchenStats();

    public void addOrder(Order order)
            throws InterruptedException {

        BlockingQueue<Order> queue =
                getQueue(order.getStation());

        queue.put(order);

        System.out.println(
                "Order " + order.getId()
                        + " received for "
                        + order.getStation());
    }

    public BlockingQueue<Order> getQueue(
            Station station) {

        if (station == Station.PIZZA) {
            return pizzaQueue;
        }

        if (station == Station.BURGER) {
            return burgerQueue;
        }

        return noodleQueue;
    }

    public KitchenStats getStats() {
        return stats;
    }
}