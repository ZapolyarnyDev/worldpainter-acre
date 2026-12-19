package io.github.zapolyarnydev.acre.runtime;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import jdk.jshell.JShell;

public final class JavaSession implements AutoCloseable {
    private final SnippetLoader loader = new SnippetLoader();
    private final ReentrantLock access = new ReentrantLock();
    private final JShell shell;
    private volatile ExecutionScope active;
    private volatile boolean closed;
    private boolean disposed;

    public JavaSession(Map<String, Object> bindings, List<String> imports, List<Path> classpath) {
        shell =
                JShell.builder()
                        .executionEngine(new LocalEngine(loader, () -> active), Map.of())
                        .build();
        try {
            var variables = Map.copyOf(bindings);
            String cp = SessionClasspath.resolve(variables.values(), classpath);
            if (!cp.isBlank()) shell.addToClasspath(cp);
            for (String target : imports) initialize("import " + target + ";");
            SessionBindings.initialize(this, variables);
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    void initialize(String source) {
        var result = evaluate(source);
        if (!result.status().equals("completed")) {
            throw new IllegalArgumentException(
                    "Unable to initialize "
                            + source
                            + ": "
                            + String.join("\n", result.diagnostics()));
        }
    }

    public Evaluation evaluate(String code) {
        Objects.requireNonNull(code);
        return inSession(
                () -> {
                    var scope = new ExecutionScope();
                    active = scope;
                    try {
                        if (closed) scope.cancel();
                        return new SnippetEvaluator(shell, scope).run(code);
                    } finally {
                        active = null;
                    }
                });
    }

    public String inspect(String expression) {
        return inSession(() -> new SessionInspector(shell).inspect(expression));
    }

    public void interrupt() {
        var scope = active;
        if (scope != null) scope.cancel();
    }

    private <T> T inSession(Supplier<T> operation) {
        if (!access.tryLock()) throw new IllegalStateException("Session in use");
        var thread = Thread.currentThread();
        var previous = thread.getContextClassLoader();
        try {
            if (closed) throw new IllegalStateException("Session closed");
            thread.setContextClassLoader(loader);
            return operation.get();
        } finally {
            thread.setContextClassLoader(previous);
            access.unlock();
            if (closed) close();
        }
    }

    @Override
    public void close() {
        closed = true;
        interrupt();
        if (!access.tryLock()) return;
        try {
            if (!disposed) {
                disposed = true;
                shell.close();
                loader.close();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            access.unlock();
        }
    }
}
