package io.github.zapolyarnydev.acre.runtime;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

final class RoutedOutput extends OutputStream {
    private final ThreadLocal<OutputStream> target = new ThreadLocal<>();
    private final PrintStream original;
    private final PrintStream stream;

    RoutedOutput(PrintStream original) {
        this.original = original;
        this.stream = new PrintStream(this, true, StandardCharsets.UTF_8);
    }

    PrintStream stream() {
        return stream;
    }

    PrintStream original() {
        return original;
    }

    void route(OutputStream sink) {
        target.set(sink);
    }

    void restore() {
        target.remove();
    }

    private OutputStream destination() {
        OutputStream sink = target.get();
        return sink == null ? original : sink;
    }

    @Override
    public void write(int value) throws IOException {
        destination().write(value);
    }

    @Override
    public void write(byte[] bytes, int off, int len) throws IOException {
        destination().write(bytes, off, len);
    }

    @Override
    public void flush() throws IOException {
        destination().flush();
    }
}
