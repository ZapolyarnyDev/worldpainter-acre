package io.github.zapolyarnydev.acre.bridge.execution;

import io.github.zapolyarnydev.acre.bridge.integration.*;
import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.runtime.Evaluation;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

public final class ManagedSession implements AutoCloseable {
    private static final int HISTORY_LIMIT = 40;
    private static final int HISTORY_TEXT_LIMIT = 8 * 1024 * 1024;
    private final UUID id;
    private final long created = System.currentTimeMillis();
    private final Path workspace;
    private final Object scripting;
    private final EditorState state;
    private final EditorAccess editor;
    private final Executor queue;
    private final Map<UUID, Execution> history = new LinkedHashMap<>();
    private volatile SessionContext context;
    private volatile Execution active;
    private boolean closed;
    private int count;

    public ManagedSession(
            UUID id,
            Path workspace,
            Object scripting,
            EditorState state,
            EditorAccess editor,
            Executor queue) {
        this.id = id;
        this.workspace = workspace;
        this.scripting = scripting;
        this.state = state;
        this.editor = editor;
        this.queue = queue;
    }

    public synchronized SessionInfo info() {
        return new SessionInfo(
                id,
                closed ? "closed" : active == null ? "ready" : active.snapshot().status(),
                created,
                count);
    }

    public synchronized List<HistoryEntry> history() {
        return history.values().stream()
                .map(
                        job -> {
                            ExecutionInfo info = job.snapshot();
                            return new HistoryEntry(
                                    info.id(),
                                    info.status(),
                                    job.getCode(),
                                    job.isInspection(),
                                    info.durationMs());
                        })
                .toList();
    }

    public synchronized List<Execution> executions() {
        return List.copyOf(history.values());
    }

    public synchronized Execution submit(String code, boolean inspect) {
        requireReady();
        if (code == null || (!inspect && code.isBlank()))
            throw new IllegalArgumentException("Code is required");
        while (history.size() >= HISTORY_LIMIT
                || (!history.isEmpty()
                        && history.values().stream().mapToLong(Execution::textLength).sum()
                                        + code.length()
                                > HISTORY_TEXT_LIMIT)) {
            history.remove(history.keySet().iterator().next());
        }
        Execution job = new Execution(id, code, inspect);
        history.put(job.getId(), job);
        active = job;
        count++;
        queue.execute(() -> run(job));
        return job;
    }

    private void run(Execution job) {
        Evaluation result = null;
        try {
            if (!job.start()) return;
            if (!state.matches(editor.current()))
                throw new IllegalStateException("World or dimension changed. Open a new session");
            if (context == null)
                context =
                        new SessionContext(
                                state,
                                workspace,
                                this::recordArtifact,
                                this::reportProgress,
                                scripting);
            if (!job.cancelled() && state.matches(editor.current()))
                result = context.run(job.getCode(), job.isInspection());
            else
                result =
                        new Evaluation(
                                "interrupted",
                                null,
                                null,
                                "",
                                "",
                                List.of("Session interrupted or editor changed"));
        } catch (Exception | LinkageError e) {
            result = new Evaluation("failed", null, null, "", "", List.of(e.toString()));
        } finally {
            Thread.interrupted();
            synchronized (this) {
                if (active == job) active = null;
                if (result != null) job.finish(result);
            }
        }
    }

    private void reportProgress(Progress progress) {
        Execution job = active;
        if (job != null) job.report(progress);
    }

    private void recordArtifact(Path path) {
        Execution job = active;
        if (job != null) job.addArtifact(path);
    }

    public synchronized void interrupt(Execution job) {
        if (active != job) return;
        if (job.cancel()) {
            if (context != null) context.interrupt();
        } else if (job.snapshot().finished()) active = null;
    }

    private void requireReady() {
        if (closed) throw new IllegalStateException("Session closed");
        if (active != null) throw new IllegalStateException("Session is busy");
    }

    public synchronized void reset() {
        requireReady();
        history.clear();
        count = 0;
        if (context != null) {
            queue.execute(context::close);
            context = null;
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        if (active != null) interrupt(active);
        queue.execute(
                () -> {
                    if (context != null) context.close();
                });
    }
}
