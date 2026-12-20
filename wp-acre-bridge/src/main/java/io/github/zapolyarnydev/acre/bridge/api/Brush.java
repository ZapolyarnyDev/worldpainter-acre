package io.github.zapolyarnydev.acre.bridge.api;

import static org.pepsoft.worldpainter.Constants.LARGE_BLOBS;

import org.pepsoft.worldpainter.heightMaps.NoiseHeightMap;

@FunctionalInterface
public interface Brush {
    Brush FULL = (x, z) -> 1;

    double weight(int x, int z);

    static Brush radial(int cx, int cz, double radius) {
        if (!Double.isFinite(radius) || radius <= 0)
            throw new IllegalArgumentException("Expected a positive radius");
        return (x, z) -> {
            double t = Math.min(1, Math.hypot((double) x - cx, (double) z - cz) / radius);
            return 1 - t * t * (3 - 2 * t);
        };
    }

    static Brush noise(long seed, double scale, int octaves) {
        if (!Double.isFinite(scale) || scale <= 0 || octaves < 1 || octaves > 10)
            throw new IllegalArgumentException("Expected positive scale and 1..10 octaves");
        var noise = new NoiseHeightMap(1.0, scale / LARGE_BLOBS, octaves, seed);
        return noise::getValue;
    }

    default Brush multiply(Brush other) {
        return (x, z) -> weight(x, z) * other.weight(x, z);
    }

    default Mask above(double threshold) {
        return (x, z) -> weight(x, z) >= threshold;
    }
}
