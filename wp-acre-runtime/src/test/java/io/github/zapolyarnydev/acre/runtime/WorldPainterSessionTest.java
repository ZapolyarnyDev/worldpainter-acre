package io.github.zapolyarnydev.acre.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pepsoft.worldpainter.DefaultPlugin;
import org.pepsoft.worldpainter.World2;

class WorldPainterSessionTest {
    @Test
    void theBridgeSharesObjectsFromTheHostClassLoader() throws Exception {
        var world = new World2(DefaultPlugin.JAVA_ANVIL, 0, 256);
        var runtime = JavaSession.class.getProtectionDomain().getCodeSource().getLocation();
        var host = World2.class.getClassLoader();
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try (var loader = new IsolatedRuntimeLoader(runtime, host)) {
            var sessionType = loader.loadClass(JavaSession.class.getName());
            assertNotSame(JavaSession.class, sessionType);
            var constructor = sessionType.getConstructor(Map.class, List.class, List.class);
            try (var session =
                    (AutoCloseable)
                            constructor.newInstance(
                                    Map.of("world", world),
                                    List.of("org.pepsoft.worldpainter.*"),
                                    List.of(
                                            Path.of(
                                                    World2.class
                                                            .getProtectionDomain()
                                                            .getCodeSource()
                                                            .getLocation()
                                                            .toURI())))) {
                Object result =
                        sessionType
                                .getMethod("evaluate", String.class)
                                .invoke(
                                        session,
                                        "void rename(World2 w) {w.setName(\"Test Island\");} rename(world); world.getName()");
                assertEquals(
                        "completed",
                        result.getClass().getMethod("status").invoke(result),
                        result::toString);
                assertEquals(
                        "\"Test Island\"", result.getClass().getMethod("value").invoke(result));
                assertEquals("Test Island", world.getName());
                assertSame(original, Thread.currentThread().getContextClassLoader());
            }
        }
    }
}
