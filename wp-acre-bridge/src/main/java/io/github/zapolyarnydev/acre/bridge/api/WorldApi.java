package io.github.zapolyarnydev.acre.bridge.api;

import static org.pepsoft.worldpainter.Constants.TILE_SIZE;

import io.github.zapolyarnydev.acre.core.protocol.Progress;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.pepsoft.worldpainter.DefaultPlugin;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.World2;
import org.pepsoft.worldpainter.biomeschemes.StaticBiomeInfo;
import org.pepsoft.worldpainter.layers.Biome;
import org.pepsoft.worldpainter.layers.Layer;

public final class WorldApi {
    @Getter
    @Accessors(fluent = true)
    private final World2 world;

    @Getter
    @Accessors(fluent = true)
    private final Dimension dimension;

    @Getter
    @Accessors(fluent = true)
    private final WorldFiles files;

    private final EditHistory history;
    private final Consumer<Progress> progress;

    public WorldApi(World2 world, Dimension dimension, Consumer<Path> onArtifact, Path workDir) {
        this(world, dimension, onArtifact, workDir, update -> {});
    }

    public WorldApi(
            World2 world,
            Dimension dimension,
            Consumer<Path> onArtifact,
            Path workDir,
            Consumer<Progress> progress) {
        this.progress = Objects.requireNonNull(progress);
        this.world = Objects.requireNonNull(world);
        this.dimension = Objects.requireNonNull(dimension);
        if (dimension.getWorld() != world)
            throw new IllegalArgumentException("Dimension belongs to another world");
        history = new EditHistory(dimension);
        files =
                new WorldFiles(
                        world,
                        Objects.requireNonNull(workDir).toAbsolutePath().normalize(),
                        Objects.requireNonNull(onArtifact));
    }

    public void progress(int percent, String message) {
        progress.accept(new Progress(percent, message));
    }

    public void beforeExecution() {
        Edt.run(history::begin);
    }

    public void afterExecution() {
        boolean interrupted = Thread.interrupted();
        try {
            Edt.run(history::end);
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    public Set<Layer> layers() {
        return Edt.call(
                () -> {
                    var layers = dimension.getAllLayers(false);
                    layers.addAll(new DefaultPlugin().getLayers());
                    layers.addAll(dimension.getCustomLayers());
                    layers.add(Biome.INSTANCE);
                    return Set.copyOf(layers);
                });
    }

    public Map<Integer, String> biomes() {
        return Edt.call(
                () -> {
                    var names = new LinkedHashMap<Integer, String>();
                    var scheme = StaticBiomeInfo.INSTANCE;
                    for (int id = 0; id < scheme.getBiomeCount(); id++) {
                        if (scheme.isBiomePresent(id)) names.put(id, scheme.getBiomeName(id));
                    }
                    if (dimension.getCustomBiomes() != null)
                        dimension.getCustomBiomes().forEach(b -> names.put(b.getId(), b.getName()));
                    names.put(255, "Automatic");
                    return java.util.Collections.unmodifiableMap(names);
                });
    }

    void apply(List<Change> changes) {
        Edt.run(() -> history.record(changes));
    }

    public boolean undo() {
        return Edt.call(() -> history.replay(false));
    }

    public boolean redo() {
        return Edt.call(() -> history.replay(true));
    }

    public Region bounds() {
        return Edt.call(
                () -> {
                    if (dimension.getTileCount() == 0)
                        throw new IllegalStateException("Dimension has no tiles");
                    var tiles = dimension.getExtent();
                    return new Region(
                            Math.multiplyExact(tiles.x, TILE_SIZE),
                            Math.multiplyExact(tiles.y, TILE_SIZE),
                            Math.multiplyExact(tiles.width, TILE_SIZE),
                            Math.multiplyExact(tiles.height, TILE_SIZE));
                });
    }

    public Selection all() {
        return select(bounds());
    }

    public Selection region(int x, int z, int width, int height) {
        return select(new Region(x, z, width, height));
    }

    public Selection select(Region area) {
        return new Selection(this, area, Mask.ALL);
    }

    public Selection circle(int x, int z, int radius) {
        Mask mask = Mask.circle(x, z, radius);
        int size = Math.addExact(Math.multiplyExact(radius, 2), 1);
        return region(Math.subtractExact(x, radius), Math.subtractExact(z, radius), size, size)
                .where(mask);
    }

    public double height(int x, int z) {
        int value = Edt.call(() -> dimension.getRawHeightAt(x, z));
        if (value == Channel.MISSING) throw new IllegalArgumentException("Missing tile");
        return dimension.getMinHeight() + value / 256.0;
    }

    public WorldStats stats() {
        return all().stats();
    }

    public Snapshot snapshot(Layer... extra) {
        return all().snapshot(extra);
    }

    public Path render() {
        return all().render();
    }

    public Path render(RenderMode mode) {
        return all().render(mode);
    }
}
