package io.github.zapolyarnydev.acre.bridge.api;

import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import lombok.experimental.UtilityClass;

@UtilityClass
class Edt {
    static <T> T call(Supplier<T> operation) {
        if (SwingUtilities.isEventDispatchThread()) return operation.get();
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
        var task = new FutureTask<T>(operation::get);
        SwingUtilities.invokeLater(task);
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return task.get();
                } catch (InterruptedException ex) {
                    interrupted = true;
                } catch (ExecutionException ex) {
                    if (ex.getCause() instanceof RuntimeException runtime) throw runtime;
                    if (ex.getCause() instanceof Error error) throw error;
                    throw new IllegalStateException(ex.getCause());
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    static void run(Runnable task) {
        call(
                () -> {
                    task.run();
                    return null;
                });
    }
}
