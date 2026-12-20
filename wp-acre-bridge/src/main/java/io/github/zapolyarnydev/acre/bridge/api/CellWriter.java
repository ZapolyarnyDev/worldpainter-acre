package io.github.zapolyarnydev.acre.bridge.api;

import org.pepsoft.worldpainter.Dimension;

@FunctionalInterface
interface CellWriter {
    void write(Dimension dimension, int x, int z, int value);
}
