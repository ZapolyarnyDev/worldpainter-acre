package io.github.zapolyarnydev.acre.bridge.server;

import com.sun.net.httpserver.HttpExchange;
import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

record Request(HttpExchange exchange) {
    boolean is(String method, String path) {
        return method.equals(exchange.getRequestMethod()) && path.equals(path());
    }

    String path() {
        String raw = exchange.getRequestURI().getRawPath();
        if (!raw.startsWith(Protocol.ROOT + "/")) throw new NoSuchElementException("Unknown route");
        return raw.substring(Protocol.ROOT.length());
    }

    String code() throws IOException {
        String content = exchange.getRequestHeaders().getFirst("Content-Type");
        if (content == null || !content.split(";", 2)[0].equalsIgnoreCase(Protocol.JSON))
            throw new IllegalArgumentException("Expected application/json");
        byte[] data = exchange.getRequestBody().readNBytes(Protocol.MAX_REQUEST_BYTES + 1);
        if (data.length > Protocol.MAX_REQUEST_BYTES)
            throw new IllegalArgumentException("Payload too large");
        return Json.decode(new String(data, StandardCharsets.UTF_8), Submission.class).code();
    }

    void json(int status, Object value) throws IOException {
        byte[] bytes = Json.encode(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", Protocol.JSON + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    void error(int status, String message) throws IOException {
        json(status, new ErrorResponse(message));
    }
}
