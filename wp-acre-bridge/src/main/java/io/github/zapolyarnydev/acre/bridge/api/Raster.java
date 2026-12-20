package io.github.zapolyarnydev.acre.bridge.api;

import static io.github.zapolyarnydev.acre.bridge.api.Channel.MISSING;
import static org.pepsoft.worldpainter.Constants.TILE_SIZE_BITS;

import java.util.Arrays;
import java.util.concurrent.CancellationException;
import org.pepsoft.worldpainter.Dimension;

record Raster(Region area, Channel channel, int[] data) {
    static Raster capture(Dimension dimension, Region area, Channel channel, Mask mask) {
        int[] values = new int[area.cells()];
        Arrays.fill(values, MISSING);
        for (int start = area.z(); start < area.endZ(); ) {
            int top = start;
            int bottom = start + Math.min(area.endZ() - start, Math.max(1, 65536 / area.width()));
            Edt.run(
                    () -> {
                        for (int z = top; z < bottom; z++) {
                            for (int x = area.x(); x < area.endX(); x++) {
                                if (dimension.isTilePresent(
                                        x >> TILE_SIZE_BITS, z >> TILE_SIZE_BITS)) {
                                    values[area.index(x, z)] =
                                            channel.reader().read(dimension, x, z);
                                }
                            }
                        }
                    });
            start = bottom;
        }
        if (mask != Mask.ALL) {
            for (int z = area.z(); z < area.endZ(); z++) {
                if (Thread.currentThread().isInterrupted()) throw new CancellationException();
                for (int x = area.x(); x < area.endX(); x++) {
                    int i = area.index(x, z);
                    if (values[i] != MISSING && !mask.includes(x, z)) values[i] = MISSING;
                }
            }
        }
        return new Raster(area, channel, values);
    }

    int get(int x, int z) {
        return area.contains(x, z) ? data[area.index(x, z)] : MISSING;
    }

    Change map(HeightFunction transform) {
        int[] next = data.clone();
        for (int z = area.z(); z < area.endZ(); z++) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            for (int x = area.x(); x < area.endX(); x++) {
                int index = area.index(x, z);
                int old = data[index];
                if (old != MISSING) next[index] = (int) transform.apply(x, z, old);
            }
        }
        return new Change(this, next);
    }
}
