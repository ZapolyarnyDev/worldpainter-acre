package io.github.zapolyarnydev.acre.bridge.api;

import static io.github.zapolyarnydev.acre.bridge.api.Channel.MISSING;
import static org.pepsoft.worldpainter.Constants.TILE_SIZE_BITS;

import java.util.Arrays;
import java.util.ConcurrentModificationException;
import org.pepsoft.worldpainter.Dimension;

record Change(Raster source, int[] target) {
    long bytes() {
        return (long) target.length * Integer.BYTES * 2;
    }

    boolean unchanged() {
        return Arrays.equals(source.data(), target);
    }

    void apply(Dimension dimension, boolean forward) {
        var from = forward ? source.data() : target;
        var to = forward ? target : source.data();
        var area = source.area();
        var channel = source.channel();
        for (int i = 0; i < from.length; i++) {
            if (from[i] == to[i]) continue;
            int x = area.x() + i % area.width(), z = area.z() + i / area.width();
            if (from[i] == MISSING
                    || to[i] == MISSING
                    || !dimension.isTilePresent(x >> TILE_SIZE_BITS, z >> TILE_SIZE_BITS)
                    || channel.reader().read(dimension, x, z) != from[i]) {
                throw new ConcurrentModificationException(
                        "World changed at " + x + ", " + z + " (" + channel.id() + ")");
            }
        }
        for (int i = 0; i < from.length; i++) {
            if (from[i] != to[i])
                channel.writer()
                        .write(
                                dimension,
                                area.x() + i % area.width(),
                                area.z() + i / area.width(),
                                to[i]);
        }
    }
}
