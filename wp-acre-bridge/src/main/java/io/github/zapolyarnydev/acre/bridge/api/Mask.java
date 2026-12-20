package io.github.zapolyarnydev.acre.bridge.api;

import java.awt.image.BufferedImage;
import java.util.Objects;

@FunctionalInterface
public interface Mask {
    Mask ALL = (x, z) -> true;

    boolean includes(int x, int z);

    default Mask and(Mask other) {
        Objects.requireNonNull(other);
        return (x, z) -> includes(x, z) && other.includes(x, z);
    }

    default Mask or(Mask other) {
        Objects.requireNonNull(other);
        return (x, z) -> includes(x, z) || other.includes(x, z);
    }

    default Mask not() {
        return (x, z) -> !includes(x, z);
    }

    static Mask circle(int centerX, int centerZ, int radius) {
        if (radius < 0) throw new IllegalArgumentException("Negative radius");
        return (x, z) -> {
            double dx = (double) x - centerX, dz = (double) z - centerZ;
            return dx * dx + dz * dz <= (double) radius * radius;
        };
    }

    static Mask image(BufferedImage image, int left, int top, int threshold) {
        var area = new Region(left, top, image.getWidth(), image.getHeight());
        if (threshold < 0 || threshold > 255) throw new IllegalArgumentException("Expected 0..255");
        return (x, z) -> {
            if (!area.contains(x, z)) return false;
            int pixel = image.getRGB(x - left, z - top);
            return (pixel >>> 24) != 0
                    && ((pixel >>> 16 & 255) * 299
                                    + (pixel >>> 8 & 255) * 587
                                    + (pixel & 255) * 114)
                            >= threshold * 1000;
        };
    }
}
