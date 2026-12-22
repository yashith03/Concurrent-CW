package org.northbridge.kitchen;

public class ShiftManager {

    private final Kitchen kitchen;

    private final Chef[] chefs =
            new Chef[3];

    private final Thread[] threads =
            new Thread[3];

    public ShiftManager(Kitchen kitchen) {

        this.kitchen = kitchen;
    }

    public void startShift(String shiftName) {

        System.out.println(
                "\n===== " + shiftName
                        + " SHIFT STARTED =====");

        Station[] stations = Station.values();

        for (int i = 0; i < stations.length; i++) {

            Station station = stations[i];

            String name =
                    shiftName + " "
                            + station + " Chef";

            chefs[i] = new Chef(
                    name,
                    station,
                    kitchen.getQueue(station),
                    kitchen.getStats());

            threads[i] = new Thread(
                    chefs[i],
                    name);

            threads[i].start();
        }
    }

    public void endShift(boolean finishPending)
            throws InterruptedException {

        // Request all chefs to stop
        for (Chef chef : chefs) {

            chef.stopChef(finishPending);
        }

        // Wait for all chefs to finish
        for (Thread thread : threads) {

            thread.join();
        }

        System.out.println(
                "Shift handover completed.");
    }
}