package io.github.zapolyarnydev.acre.cli.discovery;

import io.github.zapolyarnydev.acre.cli.client.BridgeClient;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.Instance;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public record Connections(AcreHome home) {
    private Path selected() {
        return home.root().resolve("selected-pid");
    }

    private Path currentSession(long pid) {
        return home.root().resolve("session-" + pid);
    }

    public void select(long pid) throws IOException {
        Files.writeString(selected(), Long.toString(pid));
    }

    public void select(long pid, UUID session) throws IOException {
        Files.writeString(currentSession(pid), session.toString());
    }

    public void forget(long pid, UUID id) throws IOException {
        var file = currentSession(pid);
        if (Files.exists(file)
                && (id == null || Files.readString(file).trim().equals(id.toString())))
            Files.deleteIfExists(file);
        if (id == null
                && Files.exists(selected())
                && Files.readString(selected()).trim().equals(Long.toString(pid)))
            Files.deleteIfExists(selected());
    }

    public UUID session(long pid, UUID explicit) throws IOException {
        if (explicit != null) return explicit;
        var file = currentSession(pid);
        if (!Files.exists(file)) throw new IllegalStateException("Run wp-acre session open first");
        return UUID.fromString(Files.readString(file).trim());
    }

    public BridgeClient client(Long pid) throws IOException {
        var list = home.discover();
        if (list.isEmpty())
            throw new IllegalStateException(
                    "Open a world and run Tools > Run script > "
                            + home.root().resolve("bridge/wp-acre.js"));
        if (pid == null && list.size() == 1) return new BridgeClient(list.get(0));
        if (pid == null && Files.exists(selected()))
            pid = Long.parseLong(Files.readString(selected()).trim());
        for (Instance item : list)
            if (Objects.equals(item.pid(), pid)) return new BridgeClient(item);
        throw new IllegalArgumentException(
                "Select --pid from " + list.stream().map(Instance::pid).toList());
    }
}
