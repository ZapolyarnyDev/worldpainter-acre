package io.github.zapolyarnydev.acre.core.protocol;

import java.util.List;
import java.util.UUID;

public record ExecutionInfo(
        UUID id,
        UUID sessionId,
        String status,
        long durationMs,
        Progress progress,
        String value,
        String type,
        String stdout,
        String stderr,
        List<String> diagnostics,
        List<Artifact> artifacts) {
    public boolean finished() {
        return switch (status) {
            case "completed", "failed", "interrupted" -> true;
            default -> false;
        };
    }
}
