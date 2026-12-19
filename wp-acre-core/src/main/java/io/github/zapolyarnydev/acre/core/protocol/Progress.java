package io.github.zapolyarnydev.acre.core.protocol;

import java.util.Objects;

public record Progress(int percent, String message) {
    public Progress {
        if (percent < 0 || percent > 100)
            throw new IllegalArgumentException("Expected progress from 0 to 100");
        if (Objects.requireNonNull(message).length() > 1024)
            throw new IllegalArgumentException("Progress message exceeds 1024 characters");
    }
}
