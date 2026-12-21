package io.github.zapolyarnydev.acre.cli.client;

import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Consumer;

public final class BridgeClient {
    private final Instance instance;
    private final HttpClient http =
            HttpClient.newBuilder()
                    .proxy(HttpClient.Builder.NO_PROXY)
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();

    public BridgeClient(Instance instance) {
        if (!Protocol.VERSION.equals(instance.protocol()))
            throw new IllegalStateException("Incompatible bridge protocol. Update wp-acre");
        this.instance = instance;
    }

    public long pid() {
        return instance.pid();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(instance.endpoint(path))
                .timeout(Duration.ofSeconds(25))
                .header("Authorization", "Bearer " + instance.token());
    }

    public String get(String path) throws IOException, InterruptedException {
        return send("GET", path, null);
    }

    public String post(String path) throws IOException, InterruptedException {
        return send("POST", path, null);
    }

    public String send(String method, String path, Object payload)
            throws IOException, InterruptedException {
        String body = payload == null ? "" : Json.encode(payload);
        if (body.getBytes(StandardCharsets.UTF_8).length > Protocol.MAX_REQUEST_BYTES)
            throw new IllegalArgumentException("Request exceeds 2 MiB");
        var query =
                request(path)
                        .header("Content-Type", Protocol.JSON)
                        .method(method, HttpRequest.BodyPublishers.ofString(body))
                        .build();
        var reply = http.send(query, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (reply.statusCode() / 100 != 2)
            throw new IOException(Json.decode(reply.body(), ErrorResponse.class).error());
        return reply.body();
    }

    public ExecutionInfo submit(UUID session, String code, boolean inspect, boolean async)
            throws IOException, InterruptedException {
        String path = "/sessions/" + session + (inspect ? "/inspect" : "/executions");
        var result = Json.decode(send("POST", path, new Submission(code)), ExecutionInfo.class);
        if (async || result.finished()) return result;
        return follow(result.id());
    }

    public ExecutionInfo follow(UUID id) throws IOException, InterruptedException {
        return follow(id, update -> {});
    }

    public ExecutionInfo follow(UUID id, Consumer<ExecutionInfo> receive)
            throws IOException, InterruptedException {
        var events = request("/executions/" + id + "/events").GET().build();
        var response = http.send(events, HttpResponse.BodyHandlers.ofLines());
        try (var lines = response.body()) {
            if (response.statusCode() != 200) throw new IOException("Cannot read events for " + id);
            var updates =
                    lines.filter(line -> line.startsWith("data: "))
                            .map(line -> Json.decode(line.substring(6), ExecutionInfo.class))
                            .iterator();
            while (updates.hasNext()) {
                ExecutionInfo info = updates.next();
                receive.accept(info);
                if (info.finished()) return info;
            }
            throw new IOException("Lost connection to execution " + id);
        }
    }

    public void download(UUID id, Path output) throws IOException, InterruptedException {
        var response =
                http.send(
                        request("/artifacts/" + id).GET().build(),
                        HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream stream = response.body()) {
            if (response.statusCode() != 200) throw new IOException("Artifact unavailable: " + id);
            Files.copy(stream, output);
        }
    }
}
