package io.github.zapolyarnydev.acre.bridge.api;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.pepsoft.worldpainter.Dimension;

@RequiredArgsConstructor
final class EditHistory {
    private static final long MAX_BYTES = 128L * 1024 * 1024;
    private static final int MAX_STEPS = 32;
    private final Dimension dimension;
    private final Deque<List<Change>> undo = new ArrayDeque<>();
    private final Deque<List<Change>> redo = new ArrayDeque<>();
    private final List<Change> pending = new ArrayList<>();
    private long bytes;
    private boolean executing;
    private boolean overflow;

    void begin() {
        if (executing) throw new IllegalStateException("Execution already active");
        executing = true;
        dimension.armSavePoint();
    }

    void end() {
        finish();
        executing = false;
    }

    private void finish() {
        if (!pending.isEmpty()) undo.addLast(List.copyOf(pending));
        pending.clear();
        overflow = false;
        dimension.armSavePoint();
    }

    void record(List<Change> edits) {
        var changed = edits.stream().filter(c -> !c.unchanged()).toList();
        if (changed.isEmpty()) return;
        if (!executing) dimension.armSavePoint();
        apply(changed, true);
        while (!redo.isEmpty()) forget(redo.removeFirst());
        for (Change change : changed) {
            if (overflow) break;
            bytes += change.bytes();
            while (!undo.isEmpty() && (bytes > MAX_BYTES || undo.size() >= MAX_STEPS))
                forget(undo.removeFirst());
            if (bytes > MAX_BYTES) {
                pending.clear();
                bytes = 0;
                overflow = true;
            } else pending.add(change);
        }
        if (!executing) finish();
    }

    boolean replay(boolean forward) {
        finish();
        var from = forward ? redo : undo;
        var to = forward ? undo : redo;
        if (from.isEmpty()) return false;
        apply(from.getLast(), forward);
        to.addLast(from.removeLast());
        dimension.armSavePoint();
        return true;
    }

    private void forget(List<Change> changes) {
        for (Change change : changes) bytes -= change.bytes();
    }

    private void apply(List<Change> changes, boolean forward) {
        boolean suppress = !dimension.isEventsInhibited();
        if (suppress) dimension.setEventsInhibited(true);
        var applied = new ArrayDeque<Change>();
        try {
            for (int i = 0; i < changes.size(); i++) {
                var change = changes.get(forward ? i : changes.size() - 1 - i);
                change.apply(dimension, forward);
                applied.addLast(change);
            }
        } catch (RuntimeException e) {
            while (!applied.isEmpty()) applied.removeLast().apply(dimension, !forward);
            throw e;
        } finally {
            if (suppress) dimension.setEventsInhibited(false);
        }
    }
}
