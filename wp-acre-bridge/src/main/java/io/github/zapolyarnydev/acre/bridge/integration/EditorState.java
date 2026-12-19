package io.github.zapolyarnydev.acre.bridge.integration;

import java.util.Map;
import java.util.Objects;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.World2;

public record EditorState(World2 world, Dimension dimension) {
    public EditorState {
        Objects.requireNonNull(world, "Open a world first");
        Objects.requireNonNull(dimension, "Select a dimension first");
        if (dimension.getWorld() != world)
            throw new IllegalArgumentException("Dimension belongs to a different world");
    }

    public boolean matches(EditorState other) {
        return other != null && world == other.world && dimension == other.dimension;
    }

    public Map<String, Object> describe() {
        return Map.of(
                "name",
                String.valueOf(world.getName()),
                "dimension",
                String.valueOf(dimension.getName()),
                "tiles",
                dimension.getTileCount(),
                "minHeight",
                dimension.getMinHeight(),
                "maxHeight",
                dimension.getMaxHeight(),
                "change",
                dimension.getChangeNo());
    }
}
