package io.github.zapolyarnydev.acre.bridge.execution;

import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.runtime.Evaluation;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.Getter;

public final class Execution {
    @Getter private final UUID id = UUID.randomUUID();
    private final UUID sessionId;
    @Getter private final String code;
    @Getter private final boolean inspection;
    private final Map<UUID, Path> paths = new LinkedHashMap<>();
    private final List<Artifact> artifacts = new ArrayList<>();
    private String status = "queued";
    private long started;
    private long elapsed;
    private Evaluation result;
    private Progress progress;

    public Execution(UUID sessionId, String code, boolean inspection) {
        this.sessionId = sessionId;
        this.code = code;
        this.inspection = inspection;
    }

    public synchronized boolean start() {
        if (!status.equals("queued")) return false;
        started = System.nanoTime();
        status = "running";
        notifyAll();
        return true;
    }

    synchronized long textLength() {
        if (result == null) return code.length();
        return (long) code.length()
                + result.stdout().length()
                + result.stderr().length()
                + Objects.toString(result.value(), "").length()
                + result.diagnostics().stream().mapToLong(String::length).sum();
    }

    public synchronized void report(Progress update) {
        if (!status.equals("running")) return;
        progress = update;
        notifyAll();
    }

    public synchronized void addArtifact(Path file) {
        if (!status.equals("running") || artifacts.size() >= 64) return;
        try {
            UUID artifact = UUID.randomUUID();
            Path path = file.toRealPath();
            if (!Files.isRegularFile(path)) throw new IOException("Not a file");
            paths.put(artifact, path);
            artifacts.add(new Artifact(artifact, path.getFileName().toString(), Files.size(path)));
            notifyAll();
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid artifact", e);
        }
    }

    public synchronized Path artifact(UUID artifact) {
        return paths.get(artifact);
    }

    public synchronized void finish(Evaluation value) {
        elapsed = duration();
        result = value;
        status = status.equals("interrupting") ? "interrupted" : value.status();
        notifyAll();
    }

    public synchronized boolean cancel() {
        if (status.equals("queued")) {
            status = "interrupted";
            notifyAll();
            return false;
        }
        if (!status.equals("running")) return false;
        status = "interrupting";
        notifyAll();
        return true;
    }

    public synchronized boolean cancelled() {
        return status.equals("interrupting") || status.equals("interrupted");
    }

    private long duration() {
        return started == 0 ? 0 : TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    public synchronized ExecutionInfo snapshot() {
        return new ExecutionInfo(
                id,
                sessionId,
                status,
                result == null ? duration() : elapsed,
                progress,
                result == null ? null : result.value(),
                result == null ? null : result.type(),
                result == null ? "" : result.stdout(),
                result == null ? "" : result.stderr(),
                result == null ? List.of() : result.diagnostics(),
                List.copyOf(artifacts));
    }

    public synchronized ExecutionInfo next(ExecutionInfo previous) throws InterruptedException {
        if (status.equals(previous.status())
                && Objects.equals(progress, previous.progress())
                && artifacts.size() == previous.artifacts().size()
                && !previous.finished()) wait(5000);
        return snapshot();
    }
}
