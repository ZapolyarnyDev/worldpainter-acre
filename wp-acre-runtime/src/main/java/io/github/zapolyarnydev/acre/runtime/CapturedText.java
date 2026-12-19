package io.github.zapolyarnydev.acre.runtime;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

final class CapturedText extends OutputStream {
    private static final int LIMIT = 1 << 20;
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private boolean truncated;

    @Override
    public void write(int value) {
        if (bytes.size() < LIMIT) bytes.write(value);
        else truncated = true;
    }

    @Override
    public void write(byte[] buffer, int offset, int size) {
        int count = Math.min(size, LIMIT - bytes.size());
        bytes.write(buffer, offset, count);
        truncated |= count < size;
    }

    @Override
    public String toString() {
        return bytes.toString(StandardCharsets.UTF_8) + (truncated ? "\n[output truncated]" : "");
    }
}
