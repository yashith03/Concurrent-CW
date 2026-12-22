package org.northbridge.hospital;

import java.util.Scanner;

public class Main {

    public static void main(String[] args) {

        boolean consoleMode = false;
        int port = 8080;

        for (String arg : args) {
            if ("--console".equalsIgnoreCase(arg)) {
                consoleMode = true;
            } else if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            }
        }

        if (!consoleMode) {
            try {
                HospitalWebServer server = new HospitalWebServer();
                server.start(port);
                // Keep JVM alive while HttpServer serves requests
                Thread.currentThread().join();
            } catch (Exception e) {
                System.err.println("Failed to start web server: " + e.getMessage());
            }
            return;
        }

        try (Scanner scanner = new Scanner(System.in)) {

            System.out.println("===== PATIENT BOOKING SYSTEM =====");

            int patientCount = readPatientCount(scanner);

            boolean showDetails = readShowDetails(scanner);

            if (patientCount > 1000 && showDetails) {
                System.out.println(
                        "Warning: Printing many results may be slow.");
            }

            System.out.println(
                    "\nStarting " + patientCount + " bookings...");

            NewBookingSystem system = new NewBookingSystem();

            try {
                system.processBookings(patientCount, showDetails);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.out.println("Booking system interrupted.");
            }
        }
    }

    private static int readPatientCount(Scanner scanner) {

        while (true) {

            System.out.print("Enter number of patients: ");

            String input = scanner.nextLine().trim();

            try {

                int count = Integer.parseInt(input);

                if (count > 0) {
                    return count;
                }

                System.out.println(
                        "Please enter a number greater than 0.");

            } catch (NumberFormatException e) {

                System.out.println(
                        "Invalid input. Enter a whole number.");
            }
        }
    }

    private static boolean readShowDetails(Scanner scanner) {

        while (true) {

            System.out.print("Show individual results? (y/n): ");

            String input = scanner.nextLine().trim();

            if (input.equalsIgnoreCase("y")) {
                return true;
            }

            if (input.equalsIgnoreCase("n")) {
                return false;
            }

            System.out.println("Please enter y or n.");
        }
    }
}