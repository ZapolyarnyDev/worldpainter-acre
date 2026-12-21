package io.github.zapolyarnydev.acre.bridge.api;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.pepsoft.util.undo.UndoManager;
import org.pepsoft.worldpainter.*;
import org.pepsoft.worldpainter.layers.Biome;
import org.pepsoft.worldpainter.layers.Frost;
import org.pepsoft.worldpainter.plugins.WPPluginManager;

class WorldApiTest {
    @TempDir Path work;
    private WorldApi api;
    private final List<Path> images = new ArrayList<>();

    @BeforeEach
    void prepare() {
        long seed = 17;
        var factory =
                TileFactoryFactory.createFlatTileFactory(
                        seed, Terrain.GRASS, 0, 256, 64, 62, false, false);
        var world = new World2(DefaultPlugin.JAVA_ANVIL, seed, factory);
        var surface = world.getDimension(Dimension.Anchor.NORMAL_DETAIL);
        surface.addTile(factory.createTile(0, 0));
        surface.addTile(factory.createTile(-1, 0));
        api = new WorldApi(world, surface, images::add, work);
    }

    @Test
    void changesAndSnapshots() {
        assertEquals(new Region(-128, 0, 256, 128), api.bounds());
        var area = api.circle(0, 7, 3);
        assertEquals(29, area.stats().columns());
        var saved = area.snapshot(Frost.INSTANCE);
        api.beforeExecution();
        area.raise(10, Brush.radial(0, 7, 3))
                .layer(Frost.INSTANCE, 1)
                .biome(4)
                .water(72)
                .terrain(Terrain.STONE);
        area.whereHeight(70, 80).raise(2);
        api.afterExecution();
        assertEquals(76, api.height(0, 7));
        assertEquals(64, api.height(0, 10));
        assertTrue(api.dimension().getBitLayerValueAt(Frost.INSTANCE, -2, 7));
        assertEquals(4, api.dimension().getLayerValueAt(Biome.INSTANCE, -2, 7));
        assertEquals(Terrain.STONE, api.dimension().getTerrainAt(1, 7));
        assertEquals(29L, saved.diff().get("water"));
        assertTrue(api.undo());
        assertTrue(saved.diff().values().stream().allMatch(n -> n == 0));
        assertTrue(api.redo());
        assertEquals(76, api.height(0, 7));
        saved.restore();
        assertEquals(64, api.height(0, 7));
    }

    @Test
    void integratesWithNativeUndo() {
        var history = new UndoManager();
        var dim = api.dimension();
        dim.registerUndoManager(history);
        api.beforeExecution();
        api.region(0, 0, 3, 3).raise(10).water(90);
        api.afterExecution();
        assertTrue(Edt.call(history::undo));
        assertEquals(64, api.height(0, 0));
        assertEquals(62, dim.getWaterLevelAt(0, 0));
    }

    @Test
    void staleEditCannotOverwriteUserChanges() {
        api.region(1, 1, 1, 1).raise(4);
        api.dimension().setHeightAt(1, 1, 84);
        assertThrows(ConcurrentModificationException.class, api::undo);
        assertEquals(84, api.height(1, 1));
        assertFalse(api.dimension().isEventsInhibited());
    }

    @Test
    void customBrushAndMask() {
        var noise = Brush.noise(44, 16, 2);
        var selected = api.region(-2, -2, 6, 6).where((x, z) -> x >= 1);
        assertEquals(12, selected.stats().columns());
        selected.mapHeight((x, z, h) -> h + x + z).smooth(0.5).raise(20, noise);
        assertEquals(64, api.height(0, 0));
        assertTrue(api.height(1, 1) > 64);
        assertThrows(IllegalArgumentException.class, () -> selected.raise(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> selected.biome(300));
        assertThrows(IllegalArgumentException.class, () -> api.files().resolve("../file"));
    }

    @Test
    void rendersSelectedRegion() throws Exception {
        var area = api.circle(0, 20, 7);
        area.biome(4).layer(Frost.INSTANCE, 1);
        for (var mode : RenderMode.values()) {
            Path path = area.render(mode);
            var image = ImageIO.read(path.toFile());
            assertEquals(15, image.getWidth());
            assertEquals(0, image.getRGB(0, 0));
            assertNotEquals(0, image.getRGB(7, 7));
        }
        area.renderLayer(Frost.INSTANCE);
        assertEquals(RenderMode.values().length + 1, images.size());
    }

    @Test
    void cataloguesAndInterruptCleanup() {
        assertTrue(api.layers().contains(Frost.INSTANCE));
        assertEquals("Automatic", api.biomes().get(255));
        api.beforeExecution();
        Thread.currentThread().interrupt();
        try {
            api.afterExecution();
        } finally {
            Thread.interrupted();
        }
        api.beforeExecution();
        api.afterExecution();
    }

    @Test
    void exportsMinecraftWorld() throws Exception {
        if (WPPluginManager.getInstance() == null)
            WPPluginManager.initialise(null, WPContext.INSTANCE);
        var detached = api.files().create("Islands", 25, 1, 1, 64, 62);
        var destination = detached.files().export("test-map");
        assertTrue(Files.size(destination.resolve("level.dat")) > 0);
        assertTrue(Files.size(destination.resolve("region/r.0.0.mca")) > 0);
        assertThrows(FileAlreadyExistsException.class, () -> detached.files().export("test-map"));
    }

    @Test
    void savesCopyAndReopensIt() throws Exception {
        var other = api.files().create("Islands", 25, 1, 1, 52, 61);
        var path = other.files().save("map");
        assertTrue(Files.size(path) > 0);
        assertThrows(FileAlreadyExistsException.class, () -> other.files().save("map"));
        assertEquals(52, api.files().open("map.world").height(5, 5));
        assertEquals(64, api.height(5, 5));
    }
}
