package org.northbridge.kitchen;

import java.util.Scanner;

public class Main {

    public static void main(String[] args) {

        boolean consoleMode = false;
        int port = 8081;

        for (String arg : args) {
            if ("--console".equalsIgnoreCase(arg)) {
                consoleMode = true;
            } else if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            }
        }

        if (!consoleMode) {
            try {
                KitchenWebServer server = new KitchenWebServer();
                server.start(port);
                Thread.currentThread().join();
            } catch (Exception e) {
                System.err.println("Failed to start web server: " + e.getMessage());
            }
            return;
        }

        try (Scanner scanner = new Scanner(System.in)) {

            System.out.println(
                    "===== THE LATE PLATE KITCHEN =====");

            System.out.println("1. Quick demonstration");

            System.out.println("2. Custom simulation");

            System.out.println("3. Exit");

            int choice = readNumber(
                    scanner,
                    "Select option: ",
                    1,
                    3);

            if (choice == 3) {

                System.out.println(
                        "Exiting kitchen system.");

                return;
            }

            int numberOfShifts = 2;

            int secondsPerShift = 12;

            if (choice == 2) {

                numberOfShifts = readNumber(
                        scanner,
                        "Enter number of shifts (1-10): ",
                        1,
                        10);

                secondsPerShift = readNumber(
                        scanner,
                        "Enter seconds per shift (6-60): ",
                        6,
                        60);
            }

            try {

                runSimulation(
                        numberOfShifts,
                        secondsPerShift);

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();

                System.out.println(
                        "Kitchen simulation interrupted.");
            }
        }
    }

    private static void runSimulation(
            int numberOfShifts,
            int secondsPerShift)
            throws InterruptedException {

        Kitchen kitchen = new Kitchen();

        kitchen.getStats()
                .setShiftSeconds(secondsPerShift);

        ShiftManager shiftManager =
                new ShiftManager(kitchen);

        OrderGenerator generator =
                new OrderGenerator(kitchen);

        Thread generatorThread =
                new Thread(
                        generator,
                        "Order Generator");

        System.out.println(
                "\n===== SIMULATION SETTINGS =====");

        System.out.println(
                "Number of shifts: " + numberOfShifts);

        System.out.println(
                "Seconds per shift: " + secondsPerShift);

        System.out.println(
                "Each shift represents 12 kitchen hours.");

        boolean shiftActive = false;

        try {

            for (int i = 0; i < numberOfShifts; i++) {

                String shiftName;

                if (i % 2 == 0) {

                    shiftName = "Day";

                } else {

                    shiftName = "Night";
                }

                // Start three specialised chefs
                shiftManager.startShift(shiftName);

                shiftActive = true;

                // Start order arrivals once
                if (i == 0) {

                    generatorThread.start();
                }

                // Simulate a 12-hour shift
                Thread.sleep(
                        secondsPerShift * 1000L);

                boolean lastShift =
                        i == numberOfShifts - 1;

                if (lastShift) {

                    // Stop accepting new orders
                    generator.stopGenerating();

                    generatorThread.interrupt();

                    generatorThread.join();

                    // Finish remaining orders
                    shiftManager.endShift(true);

                } else {

                    // Preserve queued orders
                    // for the next shift
                    shiftManager.endShift(false);
                }

                shiftActive = false;
            }

            kitchen.getStats().displayResults();

        } finally {

            // Stop the generator if the simulation is interrupted
            generator.stopGenerating();
            generatorThread.interrupt();

            boolean interrupted = false;

            try {
                generatorThread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }

            if (shiftActive) {

                try {

                    shiftManager.endShift(false);

                } catch (InterruptedException e) {

                    interrupted = true;
                }
            }

            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static int readNumber(
            Scanner scanner,
            String message,
            int min,
            int max) {

        while (true) {

            System.out.print(message);

            String input = scanner.nextLine().trim();

            try {

                int number = Integer.parseInt(input);

                if (number >= min && number <= max) {

                    return number;
                }

                System.out.println(
                        "Enter a number between "
                                + min + " and " + max + ".");

            } catch (NumberFormatException e) {

                System.out.println(
                        "Invalid input. Enter a whole number.");
            }
        }
    }
}