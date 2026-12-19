package io.github.zapolyarnydev.acre.runtime;

import lombok.experimental.UtilityClass;

@UtilityClass
class SessionOutput {
    private RoutedOutput out;
    private RoutedOutput err;
    private int readers;

    synchronized void enter(CapturedText stdout, CapturedText stderr) {
        if (readers == 0) {
            out = new RoutedOutput(System.out);
            err = new RoutedOutput(System.err);
            System.setOut(out.stream());
            System.setErr(err.stream());
        }
        readers++;
        out.route(stdout);
        err.route(stderr);
    }

    synchronized void leave() {
        out.restore();
        err.restore();
        if (--readers == 0) {
            if (System.out == out.stream()) System.setOut(out.original());
            if (System.err == err.stream()) System.setErr(err.original());
            out = null;
            err = null;
        }
    }
}
