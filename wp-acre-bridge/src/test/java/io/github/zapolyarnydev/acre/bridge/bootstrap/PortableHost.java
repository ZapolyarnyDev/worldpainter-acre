package io.github.zapolyarnydev.acre.bridge.bootstrap;

import io.github.zapolyarnydev.acre.bridge.integration.EditorState;
import io.github.zapolyarnydev.acre.bridge.server.BridgeServer;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import java.nio.file.Path;
import lombok.experimental.UtilityClass;
import org.pepsoft.worldpainter.*;
import org.pepsoft.worldpainter.tools.scripts.ScriptingContext;

@UtilityClass
public class PortableHost {
    public static AutoCloseable open(Path temp) throws Exception {
        var factory =
                TileFactoryFactory.createFlatTileFactory(
                        17, Terrain.GRASS, 0, 256, 64, 62, false, false);
        var world = new World2(DefaultPlugin.JAVA_ANVIL, 17L, factory);
        var dim = world.getDimension(Dimension.Anchor.NORMAL_DETAIL);
        dim.addTile(factory.createTile(0, 0));
        var bridge =
                new BridgeServer(
                        new AcreHome(temp),
                        () -> new EditorState(world, dim),
                        new ScriptingContext(false),
                        () -> {});
        bridge.start();
        return bridge;
    }
}
