package io.github.zapolyarnydev.acre.bridge.server;

import io.github.zapolyarnydev.acre.bridge.execution.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class SessionRoutes {
    private final Sessions sessions;

    void route(Request req) throws IOException {
        if (req.is("GET", "/sessions")) {
            req.json(200, sessions.list());
            return;
        }
        if (req.is("POST", "/sessions")) {
            req.json(201, sessions.open());
            return;
        }
        String[] parts = req.path().split("/", -1);
        if (parts.length < 3 || parts.length > 4) throw new NoSuchElementException("Unknown route");
        UUID id = UUID.fromString(parts[2]);
        String operation =
                req.exchange().getRequestMethod() + (parts.length == 4 ? "/" + parts[3] : "");
        switch (parts[1]) {
            case "sessions" -> session(req, id, operation);
            case "executions" -> execution(req, sessions.execution(id), operation);
            case "artifacts" -> {
                if (!operation.equals("GET")) throw new NoSuchElementException("Unknown route");
                download(req, sessions.artifact(id));
            }
            default -> throw new NoSuchElementException("Unknown route");
        }
    }

    private void session(Request req, UUID id, String operation) throws IOException {
        ManagedSession value = sessions.get(id);
        switch (operation) {
            case "GET" -> req.json(200, value.info());
            case "DELETE" -> {
                sessions.remove(id);
                req.json(200, value.info());
            }
            case "POST/reset" -> {
                value.reset();
                req.json(200, value.info());
            }
            case "GET/history" -> req.json(200, value.history());
            case "POST/executions", "POST/inspect" ->
                    req.json(
                            202,
                            value.submit(req.code(), operation.equals("POST/inspect")).snapshot());
            default -> throw new NoSuchElementException("Unknown session operation");
        }
    }

    private void execution(Request req, Execution job, String operation) throws IOException {
        switch (operation) {
            case "GET" -> req.json(200, job.snapshot());
            case "POST/interrupt" -> {
                sessions.get(job.snapshot().sessionId()).interrupt(job);
                req.json(200, job.snapshot());
            }
            case "GET/events" -> events(req, job);
            default -> throw new NoSuchElementException("Unknown execution operation");
        }
    }

    private void events(Request req, Execution job) throws IOException {
        var exchange = req.exchange();
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        exchange.sendResponseHeaders(200, 0);
        var stream = exchange.getResponseBody();
        var info = job.snapshot();
        try {
            while (true) {
                stream.write(
                        ("event: execution\ndata: " + Json.encode(info) + "\n\n")
                                .getBytes(StandardCharsets.UTF_8));
                stream.flush();
                if (info.finished()) return;
                info = job.next(info);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void download(Request req, Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
            throw new NoSuchElementException("Artifact no longer available");
        var exchange = req.exchange();
        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        path.toString().endsWith(".png")
                                ? "image/png"
                                : "application/octet-stream");
        exchange.sendResponseHeaders(200, Files.size(path));
        Files.copy(path, exchange.getResponseBody());
    }
}
