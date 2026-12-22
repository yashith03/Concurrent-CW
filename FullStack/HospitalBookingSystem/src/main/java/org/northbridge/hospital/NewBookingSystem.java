package org.northbridge.hospital;

import java.util.ArrayList;
import java.util.List;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class NewBookingSystem {

    public void processBookings(
            int patientCount,
            boolean showDetails)
            throws InterruptedException {
        processBookings(patientCount, showDetails, new BookingStats(), null);
    }

    public void processBookings(
            int patientCount,
            boolean showDetails,
            BookingStats stats,
            BookingTask.ResultListener listener)
            throws InterruptedException {

        if (patientCount < 0) {
            throw new IllegalArgumentException(
                    "Patient count cannot be negative.");
        }

        long startTime = System.currentTimeMillis();

        List<Future<Boolean>> results =
                new ArrayList<>();

        try (ExecutorService executor =
                     Executors.newVirtualThreadPerTaskExecutor()) {

            // Submit all booking tasks
            for (int i = 1; i <= patientCount; i++) {

                BookingTask task = new BookingTask(
                        i,
                        stats,
                        showDetails,
                        listener);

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

        stats.displayResults(startTime);
    }
}