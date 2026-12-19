package io.github.zapolyarnydev.acre.bridge.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.jar.JarOutputStream;
import javax.script.Compilable;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pepsoft.worldpainter.tools.scripts.ScriptingContext;

public final class ScriptBootstrapTest {
    private final ScriptEngine engine = new ScriptEngineManager().getEngineByExtension("js");
    private final StringWriter output = new StringWriter();
    private final Object dimension = new Object();
    private final ScriptingContext context = new ScriptingContext(false);
    private String script;
    private boolean started;

    @BeforeEach
    void prepare(@TempDir Path home) throws IOException {
        try (InputStream resource = getClass().getResourceAsStream("/wp-acre.js")) {
            script =
                    new String(
                            Objects.requireNonNull(resource).readAllBytes(),
                            StandardCharsets.UTF_8);
        }
        Path library = Files.createDirectory(home.resolve("lib")).resolve("fixture.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            jar.finish();
        }
        engine.getContext().setWriter(output);
        engine.put("scriptDir", home.toString());
        engine.put("wp", context);
    }

    @Test
    void missingWorldIsRejectedBeforeConfirmation() {
        var exception = assertThrows(ScriptException.class, () -> evaluate(script));
        assertTrue(exception.getMessage().contains("Open a world"));
    }

    @Test
    void cancellationDoesNotLoadBridge() throws ScriptException {
        withConfirmation(1);
        assertFalse(started);
        assertTrue(output.toString().contains("cancelled"));
    }

    @Test
    void confirmedLaunchForwardsBindingsAndRestoresContextLoader() throws ScriptException {
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        withConfirmation(0);
        assertTrue(started);
        assertSame(original, Thread.currentThread().getContextClassLoader());
    }

    private void evaluate(String source) throws ScriptException {
        ((Compilable) engine).compile(source).eval();
    }

    private void withConfirmation(int choice) throws ScriptException {
        engine.put("world", this);
        engine.put("dimension", dimension);
        engine.put("choice", choice);
        evaluate(
                script.replace(
                                "Java.type(\"javax.swing.JOptionPane\")",
                                """
                ({DEFAULT_OPTION: -1, WARNING_MESSAGE: 2, showOptionDialog: function() {
                    if (!SwingUtilities.isEventDispatchThread()) throw new Error('Expected EDT');
                    return choice;
                }})
                """)
                        .replace(
                                "io.github.zapolyarnydev.acre.bridge.WorldPainterBridge",
                                getClass().getName()));
    }

    public static void start(Object world, Object dimension, Object wp) throws IOException {
        ScriptBootstrapTest fixture = (ScriptBootstrapTest) world;
        assertSame(fixture.dimension, dimension);
        assertSame(fixture.context, wp);
        try (var loader = (URLClassLoader) Thread.currentThread().getContextClassLoader()) {
            assertEquals("wp-acre-bridge", loader.getName());
            assertEquals(1, loader.getURLs().length);
            assertSame(wp.getClass().getClassLoader(), loader.getParent());
            fixture.started = true;
        }
    }
}
