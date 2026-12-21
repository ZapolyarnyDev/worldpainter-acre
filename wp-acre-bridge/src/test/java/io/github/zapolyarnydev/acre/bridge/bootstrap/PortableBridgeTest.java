package io.github.zapolyarnydev.acre.bridge.bootstrap;

import static org.junit.jupiter.api.Assertions.*;

import io.github.zapolyarnydev.acre.cli.client.BridgeClient;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.SessionInfo;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

@EnabledIfSystemProperty(named = "wp.libs", matches = ".+")
class PortableBridgeTest {
    @Test
    void liveBindingsAcrossJarBoundaries(@TempDir Path temp) throws Exception {
        var host = new EditorParent();
        Path bridge = Path.of(System.getProperty("wp.bridge"));
        assertTrue(Files.isRegularFile(bridge.resolve("wp-acre.js")));
        var bridgeLibs = jars(bridge.resolve("lib"));
        bridgeLibs.add(PortableHost.class.getProtectionDomain().getCodeSource().getLocation());
        var thread = Thread.currentThread();
        var original = thread.getContextClassLoader();
        try (var plugin = new URLClassLoader(bridgeLibs.toArray(URL[]::new), host)) {
            thread.setContextClassLoader(host);
            var app = host.loadClass("org.pepsoft.worldpainter.App");
            assertTrue(
                    Path.of(app.getProtectionDomain().getCodeSource().getLocation().toURI())
                            .startsWith(System.getProperty("wp.libs")));
            assertNotNull(app.getMethod("getInstanceIfExists"));
            assertNotNull(app.getMethod("getDimension"));
            assertNotNull(app.getMethod("getWorld"));
            thread.setContextClassLoader(plugin);
            var entry = plugin.loadClass(PortableHost.class.getName());
            try (var server =
                    (AutoCloseable) entry.getMethod("open", Path.class).invoke(null, temp)) {
                var client = new BridgeClient(new AcreHome(temp).discover().get(0));
                var id = Json.decode(client.post("/sessions"), SessionInfo.class).id();
                var result =
                        client.submit(
                                id,
                                "api.region(1,1,6,6).raise(7); dimension.getIntHeightAt(2,2)",
                                false,
                                false);
                assertEquals("71", result.value(), result.toString());
                assertEquals("true", client.submit(id, "api.undo()", false, false).value());
            }
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    private static List<URL> jars(Path dir) throws Exception {
        List<URL> urls = new ArrayList<>();
        try (var jars = Files.newDirectoryStream(dir, "*.jar")) {
            for (Path path : jars) urls.add(path.toUri().toURL());
        }
        return urls;
    }
}
