package io.github.zapolyarnydev.acre.bridge.api;

public record WorldStats(
        long columns, double minHeight, double maxHeight, double meanHeight, long flooded) {}
