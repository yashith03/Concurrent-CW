package org.northbridge.hospital;

import java.util.concurrent.Callable;

public class BookingTask implements Callable<Boolean> {

    @FunctionalInterface
    public interface ResultListener {
        void onResult(int patientId, boolean success, String message, long durationMs);
    }

    private final int patientId;

    private final BookingStats stats;

    private final boolean showDetails;

    private final ResultListener listener;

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
            ResultListener listener) {

        this.patientId = patientId;

        this.stats = stats;

        this.showDetails = showDetails;

        this.listener = listener;
    }

    @Override
    public Boolean call() {

        long taskStart = System.currentTimeMillis();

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

            long durationMs = System.currentTimeMillis() - taskStart;

            if (listener != null) {
                listener.onResult(patientId, true, "Booking successful", durationMs);
            }

            if (showDetails) {
                System.out.println(
                        "Patient " + patientId
                                + ": Booking successful");
            }

            return true;

        } catch (InterruptedException e) {

            stats.recordFailure();

            Thread.currentThread().interrupt();

            long durationMs = System.currentTimeMillis() - taskStart;

            if (listener != null) {
                listener.onResult(patientId, false, "Booking interrupted", durationMs);
            }

            if (showDetails) {
                System.out.println(
                        "Patient " + patientId
                                + ": Booking interrupted");
            }

            return false;

        } catch (RuntimeException e) {

            stats.recordFailure();

            long durationMs = System.currentTimeMillis() - taskStart;

            if (listener != null) {
                listener.onResult(patientId, false, e.getMessage(), durationMs);
            }

            if (showDetails) {
                System.out.println(
                        "Patient " + patientId
                                + ": Booking failed - "
                                + e.getMessage());
            }

            return false;
        }
    }

    private int randomDelay() {

        return 100 + (int)(Math.random() * 201);
    }
}