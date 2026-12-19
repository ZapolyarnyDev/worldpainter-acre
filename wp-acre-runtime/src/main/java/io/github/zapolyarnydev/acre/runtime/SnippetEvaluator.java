package io.github.zapolyarnydev.acre.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import jdk.jshell.EvalException;
import jdk.jshell.ExpressionSnippet;
import jdk.jshell.JShell;
import jdk.jshell.JShellException;
import jdk.jshell.Snippet;
import jdk.jshell.SnippetEvent;
import jdk.jshell.SourceCodeAnalysis;
import jdk.jshell.VarSnippet;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class SnippetEvaluator {
    private final JShell shell;
    private final ExecutionScope scope;
    private final List<String> diagnostics = new ArrayList<>();
    private String value;
    private String type;

    Evaluation run(String code) {
        var analysis = shell.sourceCodeAnalysis();
        String remaining = code;
        boolean failed = false;
        while (!scope.cancelled() && !remaining.isBlank()) {
            var part = analysis.analyzeCompletion(remaining);
            if (part.completeness() == SourceCodeAnalysis.Completeness.EMPTY) break;
            if (!part.completeness().isComplete()
                    || part.source() == null
                    || remaining.equals(part.remaining())) {
                diagnostics.add("Incomplete Java snippet");
                value = null;
                type = null;
                failed = true;
                break;
            }
            remaining = part.remaining();
            if (!execute(part.source())) {
                failed = true;
                break;
            }
        }
        String status = scope.cancelled() ? "interrupted" : failed ? "failed" : "completed";
        return new Evaluation(
                status,
                value,
                type,
                scope.stdout().toString(),
                scope.stderr().toString(),
                diagnostics);
    }

    private boolean execute(String source) {
        for (SnippetEvent event : shell.eval(source)) {
            if (event.causeSnippet() != null) continue;
            var snippet = event.snippet();
            shell.diagnostics(snippet)
                    .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                    .forEach(diagnostics::add);
            value = null;
            type = null;
            if (event.status() == Snippet.Status.REJECTED) {
                if (diagnostics.isEmpty()) diagnostics.add("JShell rejected the snippet");
                return false;
            }
            if (event.exception() != null) {
                JShellException failure = event.exception();
                String name =
                        failure instanceof EvalException ex
                                ? ex.getExceptionClassName()
                                : failure.getClass().getName();
                diagnostics.add(name + ": " + failure.getMessage());
                return false;
            }
            if (snippet.subKind().hasValue()) {
                value = event.value();
                if (snippet instanceof VarSnippet var) type = var.typeName();
                if (snippet instanceof ExpressionSnippet expression) type = expression.typeName();
            }
        }
        return true;
    }
}
