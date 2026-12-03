package dev.tfcourse;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;

public final class App {

    private static final Instant STARTED = Instant.now();

    public static void main(String[] args) throws IOException {
        Config config = Config.fromEnv();
        NoteStore store = config.dbConfigured()
                ? PostgresNoteStore.connect(config)
                : new MemoryNoteStore();

        HttpServer server = HttpServer.create(new InetSocketAddress(config.port()), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", ex -> handle(ex, () -> route(ex, config, store)));
        server.start();

        log("Notes app %s started on port %d (env=%s, storage=%s)",
                config.version(), config.port(), config.environment(), store.kind());
    }

    private static void route(HttpExchange ex, Config config, NoteStore store) throws Exception {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();

        switch (path) {
            case "/" -> {
                requireMethod(method, "GET");
                send(ex, 200, Json.object(
                        "app", "notes",
                        "version", config.version(),
                        "environment", config.environment(),
                        "greeting", config.greeting(),
                        "hostname", hostname(),
                        "storage", store.kind(),
                        "uptimeSeconds", Duration.between(STARTED, Instant.now()).toSeconds()));
            }
            case "/health" -> {
                requireMethod(method, "GET");
                boolean healthy = store.healthy();
                send(ex, healthy ? 200 : 503, Json.object(
                        "status", healthy ? "UP" : "DOWN",
                        "storage", store.kind()));
            }
            case "/notes" -> {
                if (method.equals("GET")) {
                    send(ex, 200, Json.array(store.all().stream().map(Note::toJson).toList()));
                } else if (method.equals("POST")) {
                    String text = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).strip();
                    if (text.isEmpty()) {
                        send(ex, 400, Json.object("error", "request body must be non-empty text"));
                        return;
                    }
                    send(ex, 201, store.add(text).toJson());
                } else {
                    throw new MethodNotAllowed();
                }
            }
            default -> send(ex, 404, Json.object("error", "not found"));
        }
    }

    private interface Handler {
        void run() throws Exception;
    }

    private static final class MethodNotAllowed extends RuntimeException {
    }

    private static void requireMethod(String actual, String expected) {
        if (!actual.equals(expected)) throw new MethodNotAllowed();
    }

    private static void handle(HttpExchange ex, Handler handler) {
        try (ex) {
            try {
                handler.run();
            } catch (MethodNotAllowed e) {
                send(ex, 405, Json.object("error", "method not allowed"));
            } catch (Exception e) {
                log("ERROR %s %s: %s", ex.getRequestMethod(), ex.getRequestURI(), e);
                send(ex, 500, Json.object("error", "internal error"));
            }
            log("%s %s -> %d", ex.getRequestMethod(), ex.getRequestURI(), ex.getResponseCode());
        } catch (IOException e) {
            log("ERROR writing response: %s", e);
        }
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] body = (json + "\n").getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }

    private static String hostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (IOException e) {
            return "unknown";
        }
    }

    static void log(String format, Object... args) {
        System.out.printf("%s %s%n", Instant.now(), format.formatted(args));
    }

    record Note(long id, String text, Instant createdAt) {
        String toJson() {
            return Json.object("id", id, "text", text, "createdAt", createdAt.toString());
        }
    }

    interface NoteStore {
        String kind();

        boolean healthy();

        List<Note> all() throws Exception;

        Note add(String text) throws Exception;
    }
}
