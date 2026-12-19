package io.github.zapolyarnydev.acre.core.protocol;

import java.util.UUID;

public record SessionInfo(UUID id, String status, long createdAt, int executions) {}
