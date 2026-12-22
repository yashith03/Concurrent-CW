package org.northbridge.hospital;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe bounded log hub that broadcasts real Java log lines to
 * Server-Sent Events (SSE) clients without blocking simulation threads.
 */
public class LiveLogHub {

    private static final int MAX_HISTORY = 200;
    private static final int MAX_CLIENT_QUEUE = 200;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final AtomicLong seq = new AtomicLong(0);
    private final Object historyLock = new Object();
    private final Deque<String> history = new ArrayDeque<>();
    private final CopyOnWriteArrayList<LinkedBlockingQueue<String>> subscribers = new CopyOnWriteArrayList<>();

    public void publish(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        String line = "[" + LocalTime.now().format(TIME_FMT) + "] " + message.replace('\n', ' ').replace('\r', ' ');
        long id = seq.incrementAndGet();
        String event = "id: " + id + "\ndata: " + line + "\n\n";

        synchronized (historyLock) {
            if (history.size() >= MAX_HISTORY) {
                history.removeFirst();
            }
            history.addLast(event);
        }

        // Non-blocking fan-out: slow clients drop oldest entry rather than blocking simulation threads.
        for (LinkedBlockingQueue<String> queue : subscribers) {
            if (!queue.offer(event)) {
                queue.poll();
                queue.offer(event);
            }
        }
    }

    public void stream(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.getResponseHeaders().set("Connection", "keep-alive");
        exchange.getResponseHeaders().set("X-Accel-Buffering", "no");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(200, 0);

        LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>(MAX_CLIENT_QUEUE);
        List<String> replay;
        synchronized (historyLock) {
            replay = new ArrayList<>(history);
            subscribers.add(queue);
        }

        long lastEventId = parseLastEventId(exchange);

        try (OutputStream os = exchange.getResponseBody()) {
            for (String ev : replay) {
                if (extractId(ev) > lastEventId) {
                    os.write(ev.getBytes(StandardCharsets.UTF_8));
                }
            }
            os.flush();

            while (!Thread.currentThread().isInterrupted()) {
                String ev = queue.poll(15, TimeUnit.SECONDS);
                if (ev == null) {
                    os.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } else {
                    os.write(ev.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }
            }
        } catch (IOException | InterruptedException ignored) {
            if (Thread.currentThread().isInterrupted()) {
                Thread.currentThread().interrupt();
            }
        } finally {
            subscribers.remove(queue);
        }
    }

    private long parseLastEventId(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Last-Event-ID");
        if (header == null || header.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private long extractId(String sseEvent) {
        if (!sseEvent.startsWith("id: ")) {
            return 0L;
        }
        int nl = sseEvent.indexOf('\n');
        if (nl <= 4) {
            return 0L;
        }
        try {
            return Long.parseLong(sseEvent.substring(4, nl).trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
