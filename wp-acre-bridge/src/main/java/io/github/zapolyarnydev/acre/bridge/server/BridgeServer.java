package io.github.zapolyarnydev.acre.bridge.server;

import com.sun.net.httpserver.*;
import io.github.zapolyarnydev.acre.bridge.execution.Sessions;
import io.github.zapolyarnydev.acre.bridge.integration.*;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;

public final class BridgeServer implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService workers;
    private final EditorAccess editor;
    private final Sessions sessions;
    private final SessionRoutes routes;
    private final Instance instance;
    private final AcreHome home;
    private final Runnable disconnect;
    private final AtomicBoolean closed = new AtomicBoolean();

    public BridgeServer(
            AcreHome home, EditorAccess editor, Object scriptingContext, Runnable disconnect)
            throws IOException {
        this.home = home;
        this.editor = editor;
        this.disconnect = disconnect;
        sessions = new Sessions(editor, scriptingContext, home);
        routes = new SessionRoutes(sessions);
        server = HttpServer.create(new InetSocketAddress(Protocol.HOST, 0), 16);
        byte[] token = new byte[32];
        new SecureRandom().nextBytes(token);
        instance =
                new Instance(
                        ProcessHandle.current().pid(),
                        server.getAddress().getPort(),
                        HexFormat.of().formatHex(token),
                        Protocol.VERSION);
        workers =
                new ThreadPoolExecutor(
                        4,
                        16,
                        30,
                        TimeUnit.SECONDS,
                        new SynchronousQueue<>(),
                        action -> {
                            Thread thread = new Thread(action, "wp-acre-http");
                            thread.setDaemon(true);
                            return thread;
                        });
        server.setExecutor(workers);
        server.createContext("/", this::handle);
    }

    public void start() throws IOException {
        server.start();
        try {
            home.publish(instance);
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    public void refresh(EditorState state) {
        sessions.refresh(state);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            var request = new Request(exchange);
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            if (!authorized(exchange)) {
                request.error(403, "Unauthorized");
                return;
            }
            try {
                route(request);
            } catch (NoSuchElementException e) {
                request.error(404, e.getMessage());
            } catch (IllegalArgumentException e) {
                request.error(400, e.getMessage());
            } catch (IllegalStateException | RejectedExecutionException e) {
                request.error(409, e.getMessage());
            } catch (RuntimeException e) {
                request.error(500, "Bridge error: " + e.getClass().getSimpleName());
            }
        }
    }

    private boolean authorized(HttpExchange exchange) {
        var headers = exchange.getRequestHeaders();
        String token = headers.getFirst("Authorization");
        return exchange.getRemoteAddress().getAddress().isLoopbackAddress()
                && (Protocol.HOST + ":" + instance.port()).equals(headers.getFirst("Host"))
                && !headers.containsKey("Origin")
                && !headers.containsKey("Sec-Fetch-Site")
                && token != null
                && MessageDigest.isEqual(
                        ("Bearer " + instance.token()).getBytes(StandardCharsets.UTF_8),
                        token.getBytes(StandardCharsets.UTF_8));
    }

    private void route(Request req) throws IOException {
        if (req.is("GET", "/status")) {
            req.json(
                    200,
                    Map.of(
                            "protocol",
                            Protocol.VERSION,
                            "pid",
                            instance.pid(),
                            "sessions",
                            sessions.list().size(),
                            "connected",
                            true));
        } else if (req.is("GET", "/capabilities")) {
            req.json(
                    200,
                    Map.of(
                            "language",
                            "java",
                            "runtime",
                            Runtime.version().feature(),
                            "maxRequestBytes",
                            Protocol.MAX_REQUEST_BYTES,
                            "features",
                            List.of(
                                    "sessions",
                                    "inspect",
                                    "interrupt",
                                    "history",
                                    "artifacts",
                                    "events",
                                    "render")));
        } else if (req.is("GET", "/world")) {
            EditorState state = editor.current();
            req.json(200, state == null ? Map.of("open", false) : state.describe());
        } else if (req.is("POST", "/disconnect")) {
            req.json(200, Map.of("connected", false));
            req.exchange().getResponseBody().close();
            SwingUtilities.invokeLater(disconnect);
        } else routes.route(req);
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        server.stop(0);
        workers.shutdownNow();
        sessions.close();
        Path file = home.instance(instance.pid());
        try {
            if (Files.exists(file) && Files.readString(file).contains(instance.token()))
                Files.deleteIfExists(file);
        } catch (IOException e) {
            System.getLogger("wp-acre")
                    .log(
                            System.Logger.Level.WARNING,
                            "Could not remove stale bridge information",
                            e);
        }
    }
}
