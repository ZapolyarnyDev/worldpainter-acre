package io.github.zapolyarnydev.acre.bridge.api;

import static io.github.zapolyarnydev.acre.bridge.api.Channel.MISSING;

import java.nio.file.Path;
import java.util.*;
import lombok.NonNull;
import org.pepsoft.worldpainter.Terrain;
import org.pepsoft.worldpainter.layers.Biome;
import org.pepsoft.worldpainter.layers.Layer;

public record Selection(@NonNull WorldApi api, @NonNull Region bounds, @NonNull Mask mask) {
    public Selection where(Mask filter) {
        return new Selection(api, bounds, mask.and(filter));
    }

    public Selection whereHeight(double min, double max) {
        if (!Double.isFinite(min) || !Double.isFinite(max) || min > max)
            throw new IllegalArgumentException("Invalid range");
        Raster heights = read(Channel.HEIGHT);
        return where(
                (x, z) -> {
                    int h = heights.get(x, z);
                    return h != MISSING && height(h) >= min && height(h) <= max;
                });
    }

    public Selection whereLayer(Layer layer, int value) {
        Raster data = read(Channel.layer(layer));
        return where((x, z) -> data.get(x, z) == value);
    }

    public Selection whereTerrain(Terrain terrain) {
        Raster data = read(Channel.TERRAIN);
        return where((x, z) -> data.get(x, z) == terrain.ordinal());
    }

    public Selection raise(double amount) {
        return raise(amount, Brush.FULL);
    }

    public Selection raise(double amount, Brush brush) {
        return mapHeight((x, z, h) -> h + amount * brush.weight(x, z));
    }

    public Selection flatten(double height) {
        return mapHeight((x, z, h) -> height);
    }

    public Selection flatten(double height, Brush brush) {
        return mapHeight((x, z, h) -> h + (height - h) * brush.weight(x, z));
    }

    public Selection mapHeight(HeightFunction transform) {
        return edit(
                read(Channel.HEIGHT), (x, z, raw) -> rawHeight(transform.apply(x, z, height(raw))));
    }

    public Selection smooth(double strength) {
        if (!(strength >= 0 && strength <= 1)) throw new IllegalArgumentException("Expected 0..1");
        Raster heights = read(Channel.HEIGHT);
        return edit(
                heights,
                (x, z, raw) -> {
                    double sum = 0;
                    int samples = 0;
                    for (int dz = -1; dz <= 1; dz++)
                        for (int dx = -1; dx <= 1; dx++) {
                            int v = heights.get(x + dx, z + dz);
                            if (v != MISSING) {
                                sum += v;
                                samples++;
                            }
                        }
                    return Math.round(raw + (sum / samples - raw) * strength);
                });
    }

    public Selection water(int level) {
        if (level < api.dimension().getMinHeight() || level >= api.dimension().getMaxHeight())
            throw new IllegalArgumentException("Water level outside build height");
        return edit(read(Channel.WATER), (x, z, v) -> level);
    }

    public Selection terrain(Terrain terrain) {
        return edit(read(Channel.TERRAIN), (x, z, v) -> terrain.ordinal());
    }

    public Selection biome(int id) {
        return layer(Biome.INSTANCE, id);
    }

    public Selection layer(Layer layer, int value) {
        if (value < 0 || value > layer.getDataSize().maxValue)
            throw new IllegalArgumentException("Invalid layer value");
        return edit(read(Channel.layer(layer)), (x, z, v) -> value);
    }

    public Snapshot snapshot(Layer... extra) {
        var fields =
                new ArrayList<>(
                        List.of(Channel.HEIGHT, Channel.TERRAIN, Channel.WATER, Channel.BIOME));
        Arrays.stream(extra)
                .distinct()
                .filter(l -> !l.equals(Biome.INSTANCE))
                .map(Channel::layer)
                .forEach(fields::add);
        return new Snapshot(api, bounds, mask, fields);
    }

    public WorldStats stats() {
        var values = new DoubleSummaryStatistics();
        long flooded = 0;
        var heights = read(Channel.HEIGHT).data();
        var water = read(Channel.WATER).data();
        for (int i = 0; i < heights.length; i++) {
            if (heights[i] == MISSING) continue;
            double h = height(heights[i]);
            values.accept(h);
            if (Math.round(h) < water[i]) flooded++;
        }
        if (values.getCount() == 0) throw new IllegalStateException("No selected columns");
        return new WorldStats(
                values.getCount(), values.getMin(), values.getMax(), values.getAverage(), flooded);
    }

    public Path render() {
        return render(RenderMode.TERRAIN);
    }

    public Path render(RenderMode mode) {
        return render(mode, 2048);
    }

    public Path render(RenderMode mode, int maxSide) {
        return new MapRenderer(this, maxSide).render(mode);
    }

    public Path renderLayer(Layer layer) {
        return new MapRenderer(this, 2048).renderLayer(layer);
    }

    private Raster read(Channel channel) {
        return Raster.capture(api.dimension(), bounds, channel, mask);
    }

    private double height(double raw) {
        return api.dimension().getMinHeight() + raw / 256;
    }

    private int rawHeight(double elevation) {
        if (!Double.isFinite(elevation)) throw new IllegalArgumentException("Non-finite elevation");
        double bounded =
                Math.max(
                        api.dimension().getMinHeight(),
                        Math.min(elevation, api.dimension().getMaxHeight() - 1));
        return (int) Math.round((bounded - api.dimension().getMinHeight()) * 256);
    }

    private Selection edit(Raster raster, HeightFunction mapping) {
        api.apply(List.of(raster.map(mapping)));
        return this;
    }
}
