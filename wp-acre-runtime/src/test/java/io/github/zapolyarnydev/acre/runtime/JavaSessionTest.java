package io.github.zapolyarnydev.acre.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class JavaSessionTest {
    @Test
    void persistentSessionSupportsMultilineClassesAndReassignment() {
        try (var session = new JavaSession(Map.of(), List.of("java.util.*"), List.of())) {
            assertCompleted(
                    session.evaluate(
                            "int base=3; int add(int n){return n+base;} class Box{ int size(){ return add(4); } }"));
            var result = session.evaluate("base=7; var box=new Box();\nbox.size()");
            assertCompleted(result);
            assertEquals("11", result.value());
            assertEquals("int", result.type());
            assertCompleted(session.evaluate("int add(int n){return n*base;}"));
            assertEquals("28", session.evaluate("add(4)").value());
            assertEquals("28", session.evaluate("List.of(add(4)).get(0)").value());
        }
    }

    @Test
    void streamsAreCapturedAndRestoredOnException() {
        var out = System.out;
        var err = System.err;
        try (var session = new JavaSession(Map.of(), List.of(), List.of())) {
            var result =
                    session.evaluate(
                            "System.out.print(\"Привет!\"); System.err.print(42); throw new IllegalStateException(\"failed\");");
            assertEquals("failed", result.status(), result::toString);
            assertEquals("Привет!", result.stdout());
            assertEquals("42", result.stderr());
            assertTrue(result.diagnostics().get(0).contains("IllegalStateException: failed"));
            assertSame(out, System.out);
            assertSame(err, System.err);
            assertEquals("", session.evaluate("1+2").stdout());
        }
    }

    @Test
    void errorsStopEvaluationAndSessionRemainsUsable() {
        try (var session = new JavaSession(Map.of(), List.of(), List.of())) {
            var failed = session.evaluate("int saved=1; int x=missing; saved=4;");
            assertEquals("failed", failed.status());
            assertTrue(String.join("\n", failed.diagnostics()).contains("missing"));
            assertEquals("1", session.evaluate("saved").value());
            assertEquals("failed", session.evaluate("void incomplete(){").status());
            assertCompleted(session.evaluate(" // no code\n"));
        }
    }

    @Test
    void inspectionDoesNotExecuteTheExpression() {
        var counter = new AtomicInteger();
        try (var session = new JavaSession(Map.of("counter", counter), List.of(), List.of())) {
            assertTrue(session.inspect("").contains("counter"));
            assertTrue(session.inspect("counter").contains("incrementAndGet"));
            session.inspect("counter.incrementAndGet()");
            assertEquals(0, counter.get());
        }
    }

    @Test
    void interruptStopsSleepingCodeAndPreservesSession() throws Exception {
        var started = new CountDownLatch(1);
        var worker = Executors.newSingleThreadExecutor();
        try (var session = new JavaSession(Map.of("started", started), List.of(), List.of())) {
            var future =
                    worker.submit(
                            () -> session.evaluate("started.countDown(); Thread.sleep(30000);"));
            assertTrue(started.await(10, TimeUnit.SECONDS));
            session.interrupt();
            assertEquals("interrupted", future.get(10, TimeUnit.SECONDS).status());
            assertCompleted(session.evaluate("1+2"));
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    void largeTerrainDataIsSummarisedWithoutLosingTheOriginalArray() {
        try (var session = new JavaSession(Map.of(), List.of(), List.of())) {
            var result = session.evaluate("var heights = new float[1048576];");
            assertCompleted(result);
            assertEquals("float[1048576] { … }", result.value());
            assertEquals("1048576", session.evaluate("heights.length").value());
            var output = session.evaluate("System.out.print(\"a\".repeat(2_000_000));");
            assertCompleted(output);
            assertTrue(output.stdout().endsWith("[output truncated]"));
            assertNull(session.evaluate("int x=1; void foo(){").value());
        }
    }

    @Test
    void evaluationsAndTheirBindingsStayIndependent() throws Exception {
        var latch = new CountDownLatch(2);
        var workers = Executors.newFixedThreadPool(2);
        try (var first = new JavaSession(Map.of("latch", latch, "n", 1), List.of(), List.of());
                var second =
                        new JavaSession(Map.of("latch", latch, "n", 2), List.of(), List.of())) {
            String code =
                    "{ latch.countDown(); if(latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) System.out.print(n); }";
            var a = workers.submit(() -> first.evaluate(code));
            var b = workers.submit(() -> second.evaluate(code));
            assertEquals("1", a.get(20, TimeUnit.SECONDS).stdout());
            assertEquals("2", b.get(20, TimeUnit.SECONDS).stdout());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void closingIsIdempotent() {
        var session = new JavaSession(Map.of(), List.of(), List.of());
        session.close();
        session.close();
        assertThrows(IllegalStateException.class, () -> session.evaluate("1"));
    }

    private static void assertCompleted(Evaluation result) {
        assertEquals("completed", result.status(), result::toString);
    }
}
