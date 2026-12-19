package io.github.zapolyarnydev.acre.bridge.integration;

import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import org.pepsoft.worldpainter.Dimension;
import org.pepsoft.worldpainter.World2;

@FunctionalInterface
public interface EditorAccess extends Supplier<EditorState> {
    static EditorAccess live(Object app) throws ReflectiveOperationException {
        var world = app.getClass().getMethod("getWorld");
        var dimension = app.getClass().getMethod("getDimension");
        return () -> {
            try {
                World2 current = (World2) world.invoke(app);
                Dimension selected = (Dimension) dimension.invoke(app);
                return current == null || selected == null
                        ? null
                        : new EditorState(current, selected);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Editor unavailable", e);
            }
        };
    }

    default EditorState current() {
        if (SwingUtilities.isEventDispatchThread()) return get();
        FutureTask<EditorState> task = new FutureTask<>(this::get);
        SwingUtilities.invokeLater(task);
        try {
            return task.get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Editor is not responding", e);
        }
    }
}
