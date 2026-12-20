package io.github.zapolyarnydev.acre.bridge.api;

import org.pepsoft.worldpainter.Dimension;

@FunctionalInterface
interface CellReader {
    int read(Dimension dimension, int x, int z);
}
