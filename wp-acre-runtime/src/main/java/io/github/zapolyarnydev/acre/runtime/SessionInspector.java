package io.github.zapolyarnydev.acre.runtime;

import java.util.StringJoiner;
import java.util.stream.Collectors;
import jdk.jshell.JShell;
import jdk.jshell.SourceCodeAnalysis;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class SessionInspector {
    private final JShell shell;

    String inspect(String query) {
        String expression = query.strip();
        if (expression.isEmpty()) return summary();
        var analysis = shell.sourceCodeAnalysis();
        String type = analysis.analyzeType(expression, expression.length());
        var signatures =
                analysis.documentation(expression, expression.length(), false).stream()
                        .map(SourceCodeAnalysis.Documentation::signature)
                        .collect(Collectors.joining("\n"));
        String prefix = expression.endsWith(".") ? expression : expression + ".";
        String members =
                analysis.completionSuggestions(prefix, prefix.length(), new int[1]).stream()
                        .map(SourceCodeAnalysis.Suggestion::continuation)
                        .distinct()
                        .sorted()
                        .collect(Collectors.joining("\n"));
        StringJoiner result = new StringJoiner("\n");
        if (type != null) result.add(type);
        if (!signatures.isBlank()) result.add(signatures);
        if (!members.isBlank()) result.add(members);
        return result.toString();
    }

    private String summary() {
        StringJoiner result = new StringJoiner("\n");
        shell.variables().forEach(v -> result.add(v.typeName() + " " + v.name()));
        shell.methods().forEach(m -> result.add(m.name() + m.signature()));
        shell.types().forEach(t -> result.add(t.name()));
        return result.toString();
    }
}
