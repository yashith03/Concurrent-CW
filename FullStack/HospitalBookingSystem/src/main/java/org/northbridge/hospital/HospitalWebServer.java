package org.northbridge.hospital;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HospitalWebServer {

    private static final int MAX_PATIENT_COUNT = 500_000;
    private static final byte OUTCOME_PENDING = 0;
    private static final byte OUTCOME_SUCCESS = 1;
    private static final byte OUTCOME_FAILED = 2;

    private static final byte REASON_NONE = 0;
    private static final byte REASON_SCHEDULING = 1;
    private static final byte REASON_INTERRUPTED = 2;

    /**
     * Compact, memory-efficient storage for all booking outcomes of the latest run.
     * For 250,000 patients: ~1 MB total (250 KB outcome + 500 KB duration + 250 KB reasonCode).
     */
    private static final class RunStorage {
        final long runId;
        final int capacity;
        final byte[] outcome;
        final short[] durationMs;
        final byte[] reasonCode;

        RunStorage(long runId, int capacity) {
            this.runId = runId;
            this.capacity = capacity;
            this.outcome = new byte[capacity];
            this.durationMs = new short[capacity];
            this.reasonCode = new byte[capacity];
        }

        void record(int patientId, boolean success, String message, long duration) {
            int idx = patientId - 1;
            if (idx < 0 || idx >= capacity) {
                return;
            }
            durationMs[idx] = (short) Math.min(Short.MAX_VALUE, Math.max(0L, duration));
            if (success) {
                reasonCode[idx] = REASON_NONE;
                outcome[idx] = OUTCOME_SUCCESS;
            } else {
                if (message != null && message.contains("interrupted")) {
                    reasonCode[idx] = REASON_INTERRUPTED;
                } else {
                    reasonCode[idx] = REASON_SCHEDULING;
                }
                outcome[idx] = OUTCOME_FAILED;
            }
        }

        String reasonFor(int idx) {
            byte out = outcome[idx];
            if (out == OUTCOME_SUCCESS) return "Booking successful";
            byte code = reasonCode[idx];
            if (code == REASON_INTERRUPTED) return "Booking interrupted";
            return "Scheduling service unavailable";
        }
    }

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong runIdCounter = new AtomicLong(0);

    private volatile String status = "idle";
    private volatile long currentRunId = 0L;
    private volatile int patientCount = 0;
    private volatile boolean showDetails = true;
    private volatile String errorMessage = "";
    private volatile long startTimeMillis = 0L;
    private volatile long endTimeMillis = 0L;
    private volatile BookingStats currentStats = new BookingStats();
    private volatile RunStorage currentStorage = null;

    private final Object metricsLock = new Object();
    private final List<Integer> throughputHistory = new ArrayList<>();
    private final LiveLogHub logHub = new LiveLogHub();
    private int lastSampleProcessed = 0;
    private long lastSampleTimeMillis = 0L;

    private HttpServer server;

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/api/bookings/run", this::handleRun);
        server.createContext("/api/bookings/status", this::handleStatus);
        server.createContext("/api/bookings/results", this::handleResults);
        server.createContext("/api/logs/stream", logHub::stream);
        server.createContext("/", this::handleStatic);

        server.start();
        String msg = "HospitalBookingSystem web server running at http://127.0.0.1:" + port;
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
            sendJson(exchange, 409, "{\"error\":\"A booking simulation is already running.\"}");
            return;
        }

        String body = readBody(exchange);
        int requestedCount = parseIntField(body, "patientCount", -1);
        boolean requestedShowDetails = parseBooleanField(body, "showDetails", true);

        if (requestedCount < 1 || requestedCount > MAX_PATIENT_COUNT) {
            sendJson(exchange, 400,
                    "{\"error\":\"Patient count must be between 1 and " + MAX_PATIENT_COUNT + ".\"}");
            return;
        }

        if (!running.compareAndSet(false, true)) {
            sendJson(exchange, 409, "{\"error\":\"A booking simulation is already running.\"}");
            return;
        }

        long newRunId = runIdCounter.incrementAndGet();
        BookingStats stats = new BookingStats();
        RunStorage storage = new RunStorage(newRunId, requestedCount);

        currentRunId = newRunId;
        currentStats = stats;
        currentStorage = storage;
        patientCount = requestedCount;
        showDetails = requestedShowDetails;
        errorMessage = "";
        status = "running";
        startTimeMillis = System.currentTimeMillis();
        endTimeMillis = 0L;

        synchronized (metricsLock) {
            throughputHistory.clear();
            lastSampleProcessed = 0;
            lastSampleTimeMillis = startTimeMillis;
        }

        final int milestoneStep = Math.max(1, requestedCount / 10);
        final boolean streamPerPatient = requestedCount <= 50 && requestedShowDetails;

        BookingTask.ResultListener listener = (id, success, msg, durationMs) -> {
            storage.record(id, success, msg, durationMs);
            if (streamPerPatient) {
                logHub.publish("Patient " + id + ": " + (success ? "Booking successful (" + durationMs + " ms)" : "Booking failed - " + msg));
            } else if (id % milestoneStep == 0) {
                int done = stats.getProcessedCount();
                logHub.publish("Progress: " + done + " / " + requestedCount + " processed (ok=" + stats.getSuccessfulCount() + ", failed=" + stats.getFailedCount() + ")");
            }
        };

        Thread worker = new Thread(() -> {
            try {
                logHub.publish("Run #" + newRunId + ": starting " + requestedCount + " bookings with virtual threads...");
                boolean printToConsole = requestedCount <= 50 && requestedShowDetails;
                NewBookingSystem system = new NewBookingSystem();
                system.processBookings(requestedCount, printToConsole, stats, listener);
                endTimeMillis = System.currentTimeMillis();
                recordThroughputPoint(stats.getProcessedCount(), endTimeMillis);
                if (!streamPerPatient && requestedCount > 0) {
                    int startIdx = Math.max(0, storage.capacity - 60);
                    String header = "--- Last " + (storage.capacity - startIdx) + " booking records ---";
                    System.out.println(header);
                    logHub.publish(header);
                    for (int i = startIdx; i < storage.capacity; i++) {
                        if (storage.outcome[i] == OUTCOME_PENDING) continue;
                        int pid = i + 1;
                        boolean ok = storage.outcome[i] == OUTCOME_SUCCESS;
                        int dur = storage.durationMs[i] & 0xFFFF;
                        String line = "Patient " + pid + ": "
                                + (ok ? "Booking successful (" + dur + " ms)" : "Booking failed - " + storage.reasonFor(i));
                        System.out.println(line);
                        logHub.publish(line);
                    }
                }
                double secs = (endTimeMillis - startTimeMillis) / 1000.0;
                logHub.publish(String.format(
                        "Run #%d completed: total=%d, ok=%d, failed=%d, rate=%.2f%%, time=%.2fs",
                        newRunId,
                        stats.getProcessedCount(),
                        stats.getSuccessfulCount(),
                        stats.getFailedCount(),
                        stats.getSuccessRate(),
                        secs));
                status = "completed";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                endTimeMillis = System.currentTimeMillis();
                errorMessage = "Booking simulation was interrupted.";
                logHub.publish("ERROR: " + errorMessage);
                status = "error";
            } catch (Throwable t) {
                endTimeMillis = System.currentTimeMillis();
                errorMessage = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                logHub.publish("ERROR: " + errorMessage);
                status = "error";
            } finally {
                running.set(false);
            }
        }, "hospital-simulation-runner");
        worker.start();

        sendJson(exchange, 202, "{\"status\":\"running\",\"runId\":" + newRunId + ",\"patientCount\":" + requestedCount + "}");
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

        BookingStats stats = currentStats;
        RunStorage storage = currentStorage;
        int successful = stats.getSuccessfulCount();
        int failed = stats.getFailedCount();
        int processed = successful + failed;
        double successRate = processed == 0 ? 0.0 : successful * 100.0 / processed;

        long now = endTimeMillis > 0 ? endTimeMillis : System.currentTimeMillis();
        double elapsedSeconds = startTimeMillis == 0 ? 0.0 : (now - startTimeMillis) / 1000.0;
        if ("running".equals(status)) {
            recordThroughputPoint(processed, now);
        }
        int throughputPerSec = elapsedSeconds > 0.05 ? (int) Math.round(processed / elapsedSeconds) : 0;

        List<Integer> historyCopy;
        synchronized (metricsLock) {
            historyCopy = new ArrayList<>(throughputHistory);
        }

        StringBuilder sb = new StringBuilder(1024);
        sb.append('{');
        sb.append("\"status\":\"").append(escapeJson(status)).append("\",");
        sb.append("\"runId\":").append(currentRunId).append(',');
        sb.append("\"patientCount\":").append(patientCount).append(',');
        sb.append("\"showDetails\":").append(showDetails).append(',');
        sb.append("\"processed\":").append(processed).append(',');
        sb.append("\"successful\":").append(successful).append(',');
        sb.append("\"failed\":").append(failed).append(',');
        sb.append("\"pending\":").append(Math.max(0, patientCount - processed)).append(',');
        sb.append("\"successRate\":").append(String.format("%.2f", successRate)).append(',');
        sb.append("\"elapsedSeconds\":").append(String.format("%.2f", elapsedSeconds)).append(',');
        sb.append("\"throughputPerSec\":").append(throughputPerSec).append(',');
        sb.append("\"error\":\"").append(escapeJson(errorMessage)).append("\",");
        sb.append("\"retentionNote\":\"Retains all records for the latest simulation run only (~1 MB per 250k patients).\",");
        sb.append("\"throughputHistory\":[");
        for (int i = 0; i < historyCopy.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(historyCopy.get(i));
        }
        sb.append("],\"recentSuccess\":");
        appendPreview(sb, storage, OUTCOME_SUCCESS, 3);
        sb.append(",\"recentFailed\":");
        appendPreview(sb, storage, OUTCOME_FAILED, 3);
        sb.append('}');

        sendJson(exchange, 200, sb.toString());
    }

    private void handleResults(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        int page = parseIntSafe(query.get("page"), 0);
        int size = parseIntSafe(query.get("size"), 50);
        String statusParam = query.getOrDefault("status", "ALL").trim().toUpperCase();
        String search = query.getOrDefault("search", "").trim().toUpperCase();
        String runIdParam = query.get("runId");

        if (page < 0) {
            sendJson(exchange, 400, "{\"error\":\"Parameter 'page' must be >= 0.\"}");
            return;
        }
        if (size != 50 && size != 100 && size != 200) {
            sendJson(exchange, 400, "{\"error\":\"Parameter 'size' must be 50, 100, or 200.\"}");
            return;
        }
        if (!"ALL".equals(statusParam) && !"SUCCESS".equals(statusParam) && !"FAILED".equals(statusParam)) {
            sendJson(exchange, 400, "{\"error\":\"Parameter 'status' must be ALL, SUCCESS, or FAILED.\"}");
            return;
        }

        RunStorage storage = currentStorage;
        if (storage == null) {
            sendJson(exchange, 200, "{\"runId\":0,\"patientCount\":0,\"page\":" + page
                    + ",\"size\":" + size + ",\"status\":\"" + statusParam
                    + "\",\"totalMatching\":0,\"totalCompleted\":0,\"results\":[]}");
            return;
        }

        if (runIdParam != null && !runIdParam.isBlank()) {
            long requestedRunId = parseLongSafe(runIdParam, -1L);
            if (requestedRunId != storage.runId) {
                sendJson(exchange, 404,
                        "{\"error\":\"Requested runId is no longer retained. Only the latest run (#"
                                + storage.runId + ") is kept in memory.\"}");
                return;
            }
        }

        int startOffset = page * size;
        int endOffset = startOffset + size;
        int totalMatching = 0;
        int totalCompleted = 0;

        StringBuilder items = new StringBuilder(4096);
        items.append('[');
        boolean firstItem = true;

        for (int i = 0; i < storage.capacity; i++) {
            byte out = storage.outcome[i];
            if (out == OUTCOME_PENDING) {
                continue;
            }
            totalCompleted++;

            boolean isSuccess = (out == OUTCOME_SUCCESS);
            if ("SUCCESS".equals(statusParam) && !isSuccess) {
                continue;
            }
            if ("FAILED".equals(statusParam) && isSuccess) {
                continue;
            }

            int patientId = i + 1;
            if (!search.isEmpty()) {
                String idStr = String.valueOf(patientId);
                String formatted = String.format("P-%06d", patientId);
                if (!idStr.contains(search) && !formatted.contains(search)) {
                    continue;
                }
            }

            if (totalMatching >= startOffset && totalMatching < endOffset) {
                if (!firstItem) items.append(',');
                firstItem = false;
                items.append('{')
                     .append("\"patientId\":").append(patientId).append(',')
                     .append("\"formattedId\":\"").append(String.format("P-%06d", patientId)).append("\",")
                     .append("\"success\":").append(isSuccess).append(',')
                     .append("\"message\":\"").append(escapeJson(storage.reasonFor(i))).append("\",")
                     .append("\"durationMs\":").append(storage.durationMs[i] & 0xFFFF)
                     .append('}');
            }
            totalMatching++;
        }
        items.append(']');

        StringBuilder resp = new StringBuilder(items.length() + 256);
        resp.append('{')
            .append("\"runId\":").append(storage.runId).append(',')
            .append("\"patientCount\":").append(storage.capacity).append(',')
            .append("\"page\":").append(page).append(',')
            .append("\"size\":").append(size).append(',')
            .append("\"status\":\"").append(statusParam).append("\",")
            .append("\"search\":\"").append(escapeJson(search)).append("\",")
            .append("\"totalMatching\":").append(totalMatching).append(',')
            .append("\"totalCompleted\":").append(totalCompleted).append(',')
            .append("\"results\":").append(items)
            .append('}');

        sendJson(exchange, 200, resp.toString());
    }

    private void appendPreview(StringBuilder sb, RunStorage storage, byte targetOutcome, int limit) {
        sb.append('[');
        if (storage != null) {
            int added = 0;
            for (int i = storage.capacity - 1; i >= 0 && added < limit; i--) {
                if (storage.outcome[i] == targetOutcome) {
                    if (added > 0) sb.append(',');
                    int patientId = i + 1;
                    boolean isSuccess = (targetOutcome == OUTCOME_SUCCESS);
                    sb.append('{')
                      .append("\"patientId\":").append(patientId).append(',')
                      .append("\"formattedId\":\"").append(String.format("P-%06d", patientId)).append("\",")
                      .append("\"success\":").append(isSuccess).append(',')
                      .append("\"message\":\"").append(escapeJson(storage.reasonFor(i))).append("\",")
                      .append("\"durationMs\":").append(storage.durationMs[i] & 0xFFFF)
                      .append('}');
                    added++;
                }
            }
        }
        sb.append(']');
    }

    private void recordThroughputPoint(int processed, long now) {
        synchronized (metricsLock) {
            long dt = now - lastSampleTimeMillis;
            if (dt >= 500 || (endTimeMillis > 0 && processed > lastSampleProcessed)) {
                int delta = Math.max(0, processed - lastSampleProcessed);
                int rate = dt > 0 ? (int) Math.round(delta * 1000.0 / dt) : delta;
                throughputHistory.add(rate);
                if (throughputHistory.size() > 20) {
                    throughputHistory.remove(0);
                }
                lastSampleProcessed = processed;
                lastSampleTimeMillis = now;
            }
        }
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
        return m.find() ? parseIntSafe(m.group(1), fallback) : fallback;
    }

    private static boolean parseBooleanField(String json, String field, boolean fallback) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*(true|false)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(json);
        return m.find() ? Boolean.parseBoolean(m.group(1)) : fallback;
    }

    private static int parseIntSafe(String value, int fallback) {
        if (value == null) return fallback;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLongSafe(String value, long fallback) {
        if (value == null) return fallback;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) return map;
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
