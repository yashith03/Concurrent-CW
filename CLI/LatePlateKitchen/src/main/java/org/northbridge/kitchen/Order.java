package org.northbridge.kitchen;

public class Order {

    private final int id;

    private final Station station;

    private final long arrivalTime;

    public Order(int id, Station station) {

        this.id = id;

        this.station = station;

        this.arrivalTime = System.currentTimeMillis();
    }

    public int getId() {
        return id;
    }

    public Station getStation() {
        return station;
    }

    public long getArrivalTime() {
        return arrivalTime;
    }
}