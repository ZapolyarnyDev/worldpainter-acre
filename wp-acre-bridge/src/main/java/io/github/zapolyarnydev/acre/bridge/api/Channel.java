package io.github.zapolyarnydev.acre.bridge.api;

import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.Terrain;
import org.pepsoft.worldpainter.layers.Biome;
import org.pepsoft.worldpainter.layers.Layer;

record Channel(String id, CellReader reader, CellWriter writer) {
    private static final Terrain[] TERRAINS = Terrain.values();
    static final Channel HEIGHT =
            new Channel("height", Dimension::getRawHeightAt, Dimension::setRawHeightAt);
    static final Channel TERRAIN =
            new Channel(
                    "terrain",
                    (d, x, z) -> d.getTerrainAt(x, z).ordinal(),
                    (d, x, z, t) -> d.setTerrainAt(x, z, TERRAINS[t]));
    static final Channel WATER =
            new Channel("water", Dimension::getWaterLevelAt, Dimension::setWaterLevelAt);
    static final Channel BIOME = layer(Biome.INSTANCE);
    static final int MISSING = Integer.MIN_VALUE;

    static Channel layer(Layer layer) {
        String id = "layer:" + layer.getId();
        return switch (layer.getDataSize()) {
            case BIT, BIT_PER_CHUNK ->
                    new Channel(
                            id,
                            (d, x, z) -> d.getBitLayerValueAt(layer, x, z) ? 1 : 0,
                            (d, x, z, v) -> d.setBitLayerValueAt(layer, x, z, v != 0));
            case NIBBLE, BYTE ->
                    new Channel(
                            id,
                            (d, x, z) -> d.getLayerValueAt(layer, x, z),
                            (d, x, z, v) -> d.setLayerValueAt(layer, x, z, v));
            default -> throw new IllegalArgumentException("Unsupported layer: " + layer);
        };
    }
}
