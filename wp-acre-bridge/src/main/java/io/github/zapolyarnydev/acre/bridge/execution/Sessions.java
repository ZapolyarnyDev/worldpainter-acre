package io.github.zapolyarnydev.acre.bridge.execution;

import io.github.zapolyarnydev.acre.bridge.integration.*;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.SessionInfo;
import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

public final class Sessions implements AutoCloseable {
    private final Map<UUID, ManagedSession> sessions = new ConcurrentHashMap<>();
    private final ExecutorService queue =
            Executors.newSingleThreadExecutor(
                    action -> {
                        Thread t = new Thread(action, "wp-acre-execution");
                        t.setContextClassLoader(Sessions.class.getClassLoader());
                        t.setDaemon(true);
                        return t;
                    });
    private final EditorAccess editor;
    private final Object scripting;
    private final AcreHome home;
    private EditorState current;

    public Sessions(EditorAccess editor, Object scripting, AcreHome home) {
        this.editor = editor;
        this.scripting = scripting;
        this.home = home;
    }

    public synchronized void refresh(EditorState state) {
        if (current != null && !current.matches(state)) {
            sessions.values().forEach(ManagedSession::close);
            sessions.clear();
        }
        current = state;
    }

    public SessionInfo open() {
        EditorState state = editor.current();
        synchronized (this) {
            if (queue.isShutdown()) throw new IllegalStateException("Disconnected");
            refresh(state);
            if (state == null)
                throw new IllegalStateException("Open a world and select a dimension");
            if (sessions.size() >= 8)
                throw new IllegalStateException("Close an existing session first");
            UUID id = UUID.randomUUID();
            ManagedSession value =
                    new ManagedSession(id, home.workspace(id), scripting, state, editor, queue);
            sessions.put(id, value);
            return value.info();
        }
    }

    public List<SessionInfo> list() {
        return sessions.values().stream()
                .map(ManagedSession::info)
                .sorted(Comparator.comparingLong(SessionInfo::createdAt))
                .toList();
    }

    public ManagedSession get(UUID id) {
        return Optional.ofNullable(sessions.get(id))
                .orElseThrow(
                        () ->
                                new NoSuchElementException(
                                        "Session unavailable. Open a new session"));
    }

    public synchronized void remove(UUID id) {
        get(id).close();
        sessions.remove(id);
    }

    private java.util.stream.Stream<Execution> jobs() {
        return sessions.values().stream().flatMap(session -> session.executions().stream());
    }

    public Execution execution(UUID id) {
        return jobs().filter(job -> job.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Unknown execution"));
    }

    public Path artifact(UUID id) {
        return jobs().map(job -> job.artifact(id))
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Unknown artifact"));
    }

    @Override
    public synchronized void close() {
        if (queue.isShutdown()) return;
        sessions.values().forEach(ManagedSession::close);
        sessions.clear();
        queue.execute(
                () -> {
                    if (Sessions.class.getClassLoader() instanceof URLClassLoader loader
                            && "wp-acre-bridge".equals(loader.getName())) {
                        try {
                            loader.close();
                        } catch (IOException e) {
                            System.getLogger("wp-acre")
                                    .log(System.Logger.Level.WARNING, "Bridge cleanup failed", e);
                        }
                    }
                });
        queue.shutdown();
    }
}
