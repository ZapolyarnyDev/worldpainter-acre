package io.github.zapolyarnydev.acre.core.protocol;

import java.util.UUID;

public record Artifact(UUID id, String name, long size) {}
