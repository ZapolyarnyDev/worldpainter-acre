package io.github.zapolyarnydev.acre.bridge.execution;

import java.util.UUID;

public record HistoryEntry(
        UUID id, String status, String code, boolean inspection, long durationMs) {}
