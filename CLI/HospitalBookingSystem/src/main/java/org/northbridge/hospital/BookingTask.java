package org.northbridge.hospital;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

public class BookingTask implements Callable<Boolean> {

    private final int patientId;

    private final BookingStats stats;

    private final boolean showDetails;

    private final Consumer<String> resultConsumer;

    public BookingTask(
            int patientId,
            BookingStats stats,
            boolean showDetails) {
        this(patientId, stats, showDetails, null);
    }

    public BookingTask(
            int patientId,
            BookingStats stats,
            boolean showDetails,
            Consumer<String> resultConsumer) {

        this.patientId = patientId;

        this.stats = stats;

        this.showDetails = showDetails;

        this.resultConsumer = resultConsumer;
    }

    private void emit(String message) {
        if (!showDetails) {
            return;
        }
        if (resultConsumer != null) {
            resultConsumer.accept(message);
        } else {
            System.out.println(message);
        }
    }

    @Override
    public Boolean call() {

        try {

            // Simulate patient records service
            Thread.sleep(randomDelay());

            // Simulate scheduling service
            Thread.sleep(randomDelay());

            // Simulate a 5% chance of failure
            boolean success = Math.random() >= 0.05;

            if (!success) {
                throw new IllegalStateException(
                        "Scheduling service unavailable");
            }

            // Simulate confirmation service
            Thread.sleep(randomDelay());

            stats.recordSuccess();

            emit("Patient " + patientId + ": Booking successful");

            return true;

        } catch (InterruptedException e) {

            stats.recordFailure();

            Thread.currentThread().interrupt();

            emit("Patient " + patientId + ": Booking interrupted");

            return false;

        } catch (RuntimeException e) {

            stats.recordFailure();

            emit("Patient " + patientId + ": Booking failed - " + e.getMessage());

            return false;
        }
    }

    private int randomDelay() {

        return 100 + (int)(Math.random() * 201);
    }
}