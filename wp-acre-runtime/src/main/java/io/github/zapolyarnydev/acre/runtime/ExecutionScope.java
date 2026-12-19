package io.github.zapolyarnydev.acre.runtime;

import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
final class ExecutionScope {
    private final CapturedText stdout = new CapturedText();
    private final CapturedText stderr = new CapturedText();
    private volatile boolean cancelled;

    @Getter(lombok.AccessLevel.NONE)
    private Thread executing;

    synchronized void cancel() {
        cancelled = true;
        if (executing != null) executing.interrupt();
    }

    synchronized void enter() throws InterruptedException {
        if (cancelled) throw new InterruptedException("Execution cancelled");
        executing = Thread.currentThread();
        SessionOutput.enter(stdout, stderr);
    }

    synchronized void leave() {
        executing = null;
        SessionOutput.leave();
        if (cancelled) Thread.interrupted();
    }
}
