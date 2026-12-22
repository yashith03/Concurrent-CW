package org.northbridge.kitchen;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.function.Consumer;

public class Kitchen {

    private final BlockingQueue<Order> pizzaQueue =
            new ArrayBlockingQueue<>(100);

    private final BlockingQueue<Order> burgerQueue =
            new ArrayBlockingQueue<>(100);

    private final BlockingQueue<Order> noodleQueue =
            new ArrayBlockingQueue<>(100);

    private final KitchenStats stats =
            new KitchenStats();

    private volatile Consumer<String> eventListener;

    public void setEventListener(Consumer<String> eventListener) {
        this.eventListener = eventListener;
    }

    public void emitEvent(String message) {
        Consumer<String> listener = this.eventListener;
        if (listener != null) {
            listener.accept(message);
        }
    }

    public void addOrder(Order order)
            throws InterruptedException {

        BlockingQueue<Order> queue =
                getQueue(order.getStation());

        queue.put(order);

        stats.recordIncoming();

        String msg = "Order " + order.getId()
                + " received for "
                + order.getStation();

        System.out.println(msg);
        emitEvent(msg);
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