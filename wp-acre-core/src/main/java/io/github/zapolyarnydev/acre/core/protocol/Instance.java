package io.github.zapolyarnydev.acre.core.protocol;

import java.net.URI;
import java.util.Objects;

public record Instance(long pid, int port, String token, String protocol) {
    public Instance {
        if (pid <= 0 || port <= 0 || port > 65535 || Objects.requireNonNull(token).isBlank())
            throw new IllegalArgumentException("Invalid bridge instance");
        Objects.requireNonNull(protocol);
    }

    public URI endpoint(String path) {
        return URI.create("http://" + Protocol.HOST + ":" + port + Protocol.ROOT + path);
    }

    @Override
    public String toString() {
        return "WorldPainter " + pid + " (" + protocol + ")";
    }
}
