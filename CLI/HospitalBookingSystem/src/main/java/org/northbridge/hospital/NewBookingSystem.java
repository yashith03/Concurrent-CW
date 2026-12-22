package org.northbridge.hospital;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

public class NewBookingSystem {

    private static final int MAX_PRINTED_RECORDS = 60;

    public void processBookings(
            int patientCount,
            boolean showDetails)
            throws InterruptedException {

        if (patientCount < 0) {
            throw new IllegalArgumentException(
                    "Patient count cannot be negative.");
        }

        BookingStats stats = new BookingStats();

        long startTime = System.currentTimeMillis();

        List<Future<Boolean>> results =
                new ArrayList<>();

        Deque<String> lastRecords = new ArrayDeque<>();
        Object lock = new Object();

        Consumer<String> recordConsumer = showDetails
                ? message -> {
                    synchronized (lock) {
                        if (lastRecords.size() >= MAX_PRINTED_RECORDS) {
                            lastRecords.removeFirst();
                        }
                        lastRecords.addLast(message);
                    }
                }
                : null;

        try (ExecutorService executor =
                     Executors.newVirtualThreadPerTaskExecutor()) {

            // Submit all booking tasks
            for (int i = 1; i <= patientCount; i++) {

                BookingTask task = new BookingTask(
                        i,
                        stats,
                        showDetails,
                        recordConsumer);

                Future<Boolean> result =
                        executor.submit(task);

                results.add(result);
            }

            // Wait for all bookings
            for (Future<Boolean> result : results) {

                try {

                    result.get();

                } catch (ExecutionException e) {

                    stats.recordFailure();

                    System.out.println(
                            "Unexpected task error: "
                                    + e.getCause());
                }
            }
        }

        if (showDetails) {
            System.out.println("\n--- Last " + lastRecords.size() + " booking records ---");
            for (String line : lastRecords) {
                System.out.println(line);
            }
        }

        stats.displayResults(startTime);
    }
}