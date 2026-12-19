package io.github.zapolyarnydev.acre.runtime;

import java.util.List;
import org.jetbrains.annotations.Nullable;

public record Evaluation(
        String status,
        @Nullable String value,
        @Nullable String type,
        String stdout,
        String stderr,
        List<String> diagnostics) {
    public Evaluation {
        diagnostics = List.copyOf(diagnostics);
    }
}
