package io.github.zapolyarnydev.acre.bridge.execution;

import io.github.zapolyarnydev.acre.bridge.api.WorldApi;
import io.github.zapolyarnydev.acre.bridge.integration.EditorState;
import io.github.zapolyarnydev.acre.core.protocol.Progress;
import io.github.zapolyarnydev.acre.runtime.Evaluation;
import io.github.zapolyarnydev.acre.runtime.JavaSession;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

public final class SessionContext implements AutoCloseable {
    private final WorldApi api;
    private final JavaSession shell;

    public SessionContext(
            EditorState state,
            Path workspace,
            Consumer<Path> onArtifact,
            Consumer<Progress> onProgress,
            Object scriptingContext)
            throws IOException {
        Files.createDirectories(workspace);
        api = new WorldApi(state.world(), state.dimension(), onArtifact, workspace, onProgress);
        Map<String, Object> bindings = new LinkedHashMap<>();
        bindings.put("world", state.world());
        bindings.put("dimension", state.dimension());
        bindings.put("api", api);
        if (scriptingContext != null) bindings.put("wp", scriptingContext);
        shell =
                new JavaSession(
                        bindings,
                        List.of(
                                "org.pepsoft.worldpainter.*",
                                "org.pepsoft.worldpainter.layers.*",
                                "io.github.zapolyarnydev.acre.bridge.api.*",
                                "java.nio.file.*"),
                        List.of());
    }

    public Evaluation run(String code, boolean inspect) {
        if (inspect)
            return new Evaluation(
                    "completed", shell.inspect(code), "inspection", "", "", List.of());
        api.beforeExecution();
        try {
            return shell.evaluate(code);
        } finally {
            api.afterExecution();
        }
    }

    public void interrupt() {
        shell.interrupt();
    }

    @Override
    public void close() {
        shell.close();
    }
}
