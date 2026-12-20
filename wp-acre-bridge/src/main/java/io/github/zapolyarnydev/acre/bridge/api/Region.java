package io.github.zapolyarnydev.acre.bridge.api;

import java.awt.Rectangle;

public record Region(int x, int z, int width, int height) {
    public Region {
        if (width < 1 || height < 1)
            throw new IllegalArgumentException("Expected a non-empty region");
        Math.addExact(x, width);
        Math.addExact(z, height);
    }

    public int endX() {
        return x + width;
    }

    public int endZ() {
        return z + height;
    }

    public Rectangle rectangle() {
        return new Rectangle(x, z, width, height);
    }

    public boolean contains(int px, int pz) {
        return px >= x && px < endX() && pz >= z && pz < endZ();
    }

    int cells() {
        if ((long) width * height > 16_777_216L)
            throw new IllegalArgumentException(
                    "Use regions of at most 16,777,216 columns per edit");
        return width * height;
    }

    int index(int px, int pz) {
        return (pz - z) * width + (px - x);
    }
}
