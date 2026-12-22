package org.northbridge.kitchen;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class KitchenWebServer {

    private static final int MAX_EVENTS = 60;
    private static final int MAX_HANDOVERS = 20;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile String status = "idle";
    private volatile String currentShift = "—";
    private volatile int shiftIndex = 0;
    private volatile int numberOfShifts = 2;
    private volatile int secondsPerShift = 12;
    private volatile long startTimeMillis = 0L;
    private volatile long endTimeMillis = 0L;
    private volatile String errorMessage = "";

    private volatile Kitchen currentKitchen = new Kitchen();
    private volatile ShiftManager currentShiftManager = new ShiftManager(currentKitchen);

    private final Object logLock = new Object();
    private final Deque<String> events = new ArrayDeque<>();
    private final Deque<String> handoverMessages = new ArrayDeque<>();
    private final LiveLogHub logHub = new LiveLogHub();

    private HttpServer server;

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/api/kitchen/run", this::handleRun);
        server.createContext("/api/kitchen/status", this::handleStatus);
        server.createContext("/api/logs/stream", logHub::stream);
        server.createContext("/", this::handleStatic);

        server.start();
        String msg = "LatePlateKitchen web server running at http://127.0.0.1:" + port;
        System.out.println(msg);
        logHub.publish(msg);
        System.out.println("Press Ctrl+C to stop.");
    }

    private void handleRun(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        if (running.get()) {
            sendJson(exchange, 409, "{\"error\":\"A kitchen simulation is already running.\"}");
            return;
        }

        String body = readBody(exchange);
        int requestedShifts = parseIntField(body, "numberOfShifts", 2);
        int requestedSeconds = parseIntField(body, "secondsPerShift", 12);

        if (requestedShifts < 1 || requestedShifts > 10) {
            sendJson(exchange, 400, "{\"error\":\"Number of shifts must be between 1 and 10.\"}");
            return;
        }
        if (requestedSeconds < 6 || requestedSeconds > 60) {
            sendJson(exchange, 400, "{\"error\":\"Seconds per shift must be between 6 and 60.\"}");
            return;
        }

        if (!running.compareAndSet(false, true)) {
            sendJson(exchange, 409, "{\"error\":\"A kitchen simulation is already running.\"}");
            return;
        }

        Kitchen kitchen = new Kitchen();
        kitchen.getStats().setShiftSeconds(requestedSeconds);
        kitchen.setEventListener(this::recordEvent);

        ShiftManager shiftManager = new ShiftManager(kitchen);

        currentKitchen = kitchen;
        currentShiftManager = shiftManager;
        numberOfShifts = requestedShifts;
        secondsPerShift = requestedSeconds;
        shiftIndex = 0;
        currentShift = "Day";
        errorMessage = "";
        status = "running";
        startTimeMillis = System.currentTimeMillis();
        endTimeMillis = 0L;

        synchronized (logLock) {
            events.clear();
            handoverMessages.clear();
        }

        Thread runner = new Thread(() -> {
            OrderGenerator generator = new OrderGenerator(kitchen);
            Thread generatorThread = new Thread(generator, "Order Generator");
            boolean shiftActive = false;

            try {
                for (int i = 0; i < requestedShifts; i++) {
                    String shiftName = (i % 2 == 0) ? "Day" : "Night";
                    shiftIndex = i + 1;
                    currentShift = shiftName;

                    shiftManager.startShift(shiftName);
                    shiftActive = true;

                    if (i == 0) {
                        generatorThread.start();
                    }

                    Thread.sleep(requestedSeconds * 1000L);

                    boolean lastShift = (i == requestedShifts - 1);
                    if (lastShift) {
                        generator.stopGenerating();
                        generatorThread.interrupt();
                        generatorThread.join();

                        recordHandover("Final " + shiftName + " shift ending — draining remaining queued orders.");
                        shiftManager.endShift(true);
                        recordHandover("All stations finished draining remaining orders.");
                    } else {
                        String nextShift = (shiftName.equals("Day")) ? "Night" : "Day";
                        recordHandover(shiftName + " shift ending — handing over to " + nextShift + " shift (queues preserved).");
                        shiftManager.endShift(false);
                        recordHandover("Handover to " + nextShift + " shift complete.");
                    }
                    shiftActive = false;
                }

                kitchen.getStats().displayResults();
                endTimeMillis = System.currentTimeMillis();
                status = "completed";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                endTimeMillis = System.currentTimeMillis();
                errorMessage = "Kitchen simulation was interrupted.";
                status = "error";
            } catch (Throwable t) {
                endTimeMillis = System.currentTimeMillis();
                errorMessage = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                status = "error";
            } finally {
                generator.stopGenerating();
                generatorThread.interrupt();
                try {
                    generatorThread.join();
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                if (shiftActive) {
                    try {
                        shiftManager.endShift(false);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
                running.set(false);
            }
        }, "kitchen-simulation-runner");
        runner.start();

        sendJson(exchange, 202,
                "{\"status\":\"running\",\"numberOfShifts\":" + requestedShifts
                        + ",\"secondsPerShift\":" + requestedSeconds + "}");
    }

    private void handleStatus(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        Kitchen kitchen = currentKitchen;
        KitchenStats stats = kitchen.getStats();
        Chef[] chefs = currentShiftManager.getChefs();
        Station[] stations = Station.values();

        long now = endTimeMillis > 0 ? endTimeMillis : System.currentTimeMillis();
        double elapsedSeconds = startTimeMillis == 0 ? 0.0 : (now - startTimeMillis) / 1000.0;

        List<String> eventsCopy;
        List<String> handoversCopy;
        synchronized (logLock) {
            eventsCopy = new ArrayList<>(events);
            handoversCopy = new ArrayList<>(handoverMessages);
        }

        StringBuilder sb = new StringBuilder(2048);
        sb.append('{');
        sb.append("\"status\":\"").append(escapeJson(status)).append("\",");
        sb.append("\"currentShift\":\"").append(escapeJson(currentShift)).append("\",");
        sb.append("\"shiftIndex\":").append(shiftIndex).append(',');
        sb.append("\"numberOfShifts\":").append(numberOfShifts).append(',');
        sb.append("\"secondsPerShift\":").append(secondsPerShift).append(',');
        sb.append("\"elapsedSeconds\":").append(String.format("%.2f", elapsedSeconds)).append(',');
        sb.append("\"incomingOrders\":").append(stats.getIncomingCount()).append(',');
        sb.append("\"completedOrders\":").append(stats.getCompletedCount()).append(',');
        sb.append("\"onTimeOrders\":").append(stats.getOnTimeCount()).append(',');
        sb.append("\"lateOrders\":").append(stats.getLateCount()).append(',');
        sb.append("\"onTimeRate\":").append(String.format("%.2f", stats.getOnTimeRate())).append(',');
        sb.append("\"targetAchieved\":").append(stats.isTargetAchieved()).append(',');
        sb.append("\"error\":\"").append(escapeJson(errorMessage)).append("\",");

        sb.append("\"stations\":[");
        for (int i = 0; i < stations.length; i++) {
            Station st = stations[i];
            Chef chef = i < chefs.length ? chefs[i] : null;
            int queueSize = kitchen.getQueue(st).size();
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"station\":\"").append(st.name()).append("\",")
              .append("\"chefName\":\"").append(escapeJson(chef != null ? chef.getName() : "Not started")).append("\",")
              .append("\"state\":\"").append(escapeJson(chef != null ? chef.getStatus() : "idle")).append("\",")
              .append("\"activeOrderId\":").append(chef != null ? chef.getActiveOrderId() : 0).append(',')
              .append("\"queueSize\":").append(queueSize)
              .append('}');
        }
        sb.append("],\"handoverMessages\":[");
        for (int i = handoversCopy.size() - 1; i >= 0; i--) {
            if (i < handoversCopy.size() - 1) sb.append(',');
            sb.append('"').append(escapeJson(handoversCopy.get(i))).append('"');
        }
        sb.append("],\"events\":[");
        for (int i = eventsCopy.size() - 1; i >= 0; i--) {
            if (i < eventsCopy.size() - 1) sb.append(',');
            sb.append('"').append(escapeJson(eventsCopy.get(i))).append('"');
        }
        sb.append("]}");

        sendJson(exchange, 200, sb.toString());
    }

    private void recordEvent(String message) {
        synchronized (logLock) {
            if (events.size() >= MAX_EVENTS) {
                events.removeFirst();
            }
            events.addLast(message);
        }
        logHub.publish(message);
    }

    private void recordHandover(String message) {
        synchronized (logLock) {
            if (handoverMessages.size() >= MAX_HANDOVERS) {
                handoverMessages.removeFirst();
            }
            handoverMessages.addLast(message);
        }
        recordEvent(message);
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path == null || path.isEmpty() || "/".equals(path)) {
            path = "/index.html";
        }
        if (path.contains("..")) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }
        InputStream stream = getClass().getResourceAsStream("/web" + path);
        if (stream == null && !path.startsWith("/api/")) {
            stream = getClass().getResourceAsStream("/web/index.html");
            path = "/index.html";
        }
        if (stream == null) {
            String msg = "Frontend build not found in classpath (/web). Run npm run build and copy dist/ to src/main/resources/web/.";
            byte[] bytes = msg.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            exchange.sendResponseHeaders(404, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            return;
        }
        try (InputStream in = stream) {
            byte[] bytes = in.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", contentType(path));
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private static String contentType(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".html")) return "text/html; charset=utf-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    private static void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static void sendJson(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int parseIntField(String json, String field, int fallback) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*(-?\\d+)");
        Matcher m = p.matcher(json);
        if (!m.find()) return fallback;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
