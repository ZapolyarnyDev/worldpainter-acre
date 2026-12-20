package io.github.zapolyarnydev.acre.bridge.api;

import static org.pepsoft.worldpainter.Constants.*;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import org.pepsoft.worldpainter.*;
import org.pepsoft.worldpainter.biomeschemes.CustomBiomeManager;
import org.pepsoft.worldpainter.layers.Biome;
import org.pepsoft.worldpainter.layers.Layer;
import org.pepsoft.worldpainter.layers.renderers.BiomeRenderer;

final class MapRenderer {
    private final WorldApi api;
    private final Region region;
    private final Mask mask;
    private final int step;
    private final BufferedImage pixels;

    MapRenderer(Selection selection, int maxSide) {
        if (maxSide <= 0 || maxSide > 4096)
            throw new IllegalArgumentException("Expected 1..4096 pixels");
        api = selection.api();
        region = selection.bounds();
        mask = selection.mask();
        step = 1 + (Math.max(region.width(), region.height()) - 1) / maxSide;
        pixels =
                new BufferedImage(
                        1 + (region.width() - 1) / step,
                        1 + (region.height() - 1) / step,
                        BufferedImage.TYPE_INT_ARGB);
    }

    Path render(RenderMode mode) {
        var biomes =
                Edt.call(
                        () -> {
                            var manager = new CustomBiomeManager();
                            var custom = api.dimension().getCustomBiomes();
                            if (custom != null) manager.setCustomBiomes(custom);
                            return manager;
                        });
        if (mode == RenderMode.TERRAIN) drawTerrain(biomes);
        else {
            var renderer =
                    mode == RenderMode.BIOME
                            ? new BiomeRenderer(biomes, ColourScheme.DEFAULT)
                            : null;
            draw(
                    (d, x, z) ->
                            switch (mode) {
                                case BIOME -> {
                                    int id = d.getLayerValueAt(Biome.INSTANCE, x, z);
                                    if (id == 255) id = d.getAutoBiome(x, z);
                                    yield renderer.getPixelColour(
                                            x, z, 0x444444, id >= 0 && id < 255 ? id : 255);
                                }
                                case HEIGHT ->
                                        gray(
                                                (d.getHeightAt(x, z) - d.getMinHeight())
                                                        / (d.getMaxHeight()
                                                                - d.getMinHeight()
                                                                - 1));
                                case WATER ->
                                        gray(
                                                (d.getWaterLevelAt(x, z) - d.getIntHeightAt(x, z))
                                                        / 32.0);
                                case SLOPE -> gray(Math.atan(d.getSlope(x, z)) * 2 / Math.PI);
                                default -> throw new IllegalArgumentException("Unknown mode");
                            });
        }
        return publish();
    }

    Path renderLayer(Layer layer) {
        var channel = Channel.layer(layer);
        draw(
                (d, x, z) ->
                        gray(
                                (double) channel.reader().read(d, x, z)
                                        / layer.getDataSize().maxValue));
        return publish();
    }

    private void draw(CellReader colour) {
        Dimension dimension = api.dimension();
        for (int py = 0; py < pixels.getHeight(); py += 32) {
            int start = py;
            Edt.run(
                    () -> {
                        for (int row = start;
                                row < Math.min(start + 32, pixels.getHeight());
                                row++) {
                            int z = region.z() + row * step;
                            for (int col = 0; col < pixels.getWidth(); col++) {
                                int x = region.x() + col * step;
                                if (dimension.isTilePresent(
                                        x >> TILE_SIZE_BITS, z >> TILE_SIZE_BITS))
                                    pixels.setRGB(
                                            col, row, 0xff000000 | colour.read(dimension, x, z));
                            }
                        }
                    });
        }
    }

    private void drawTerrain(CustomBiomeManager biomes) {
        var dimension = api.dimension();
        var renderer =
                Edt.call(
                        () ->
                                new TileRenderer(
                                        dimension, ColourScheme.DEFAULT, biomes, 0, true, null));
        var buffer = new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB);
        var tiles = Edt.call(() -> java.util.List.copyOf(dimension.getTileCoords()));
        for (var point : tiles) {
            int left = point.x * TILE_SIZE, top = point.y * TILE_SIZE;
            long dx = (long) left - region.x(), dz = (long) top - region.z();
            if (dx >= region.width()
                    || dz >= region.height()
                    || dx <= -TILE_SIZE
                    || dz <= -TILE_SIZE) continue;
            boolean found =
                    Edt.call(
                            () -> {
                                Tile tile = dimension.getTile(point);
                                if (tile == null) return false;
                                renderer.renderTile(tile, buffer, 0, 0);
                                return true;
                            });
            if (!found) continue;
            for (int y = (int) Math.max(0, (dz + step - 1) / step);
                    y < pixels.getHeight() && (long) y * step < dz + TILE_SIZE;
                    y++) {
                for (int x = (int) Math.max(0, (dx + step - 1) / step);
                        x < pixels.getWidth() && (long) x * step < dx + TILE_SIZE;
                        x++) {
                    pixels.setRGB(
                            x, y, buffer.getRGB((int) (x * step - dx), (int) (y * step - dz)));
                }
            }
        }
    }

    private Path publish() {
        if (mask != Mask.ALL)
            for (int row = 0; row < pixels.getHeight(); row++) {
                if (Thread.currentThread().isInterrupted()) throw new CancellationException();
                for (int col = 0; col < pixels.getWidth(); col++) {
                    if (!mask.includes(region.x() + col * step, region.z() + row * step))
                        pixels.setRGB(col, row, 0);
                }
            }
        return api.files().image(pixels);
    }

    private static int gray(double intensity) {
        return (int) Math.round(Math.max(0, Math.min(1, intensity)) * 255) * 0x010101;
    }
}
