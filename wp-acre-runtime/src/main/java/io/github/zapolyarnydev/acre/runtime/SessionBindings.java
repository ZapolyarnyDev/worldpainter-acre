package io.github.zapolyarnydev.acre.runtime;

import java.util.Map;
import java.util.Objects;
import javax.lang.model.SourceVersion;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SessionBindings {
    private final ThreadLocal<Map<String, Object>> active = new ThreadLocal<>();

    public Object get(String name) {
        return Objects.requireNonNull(
                        active.get(), "Bindings are available during session setup only")
                .get(name);
    }

    void initialize(JavaSession session, Map<String, Object> bindings) {
        active.set(bindings);
        try {
            bindings.forEach(
                    (name, value) -> {
                        if (!SourceVersion.isIdentifier(name) || SourceVersion.isKeyword(name))
                            throw new IllegalArgumentException("Invalid binding name: " + name);
                        var type = value.getClass().getCanonicalName();
                        if (type == null)
                            throw new IllegalArgumentException(
                                    "Binding requires a named public type: " + name);
                        String source =
                                "%s %s = (%s) %s.get(\"%s\");"
                                        .formatted(
                                                type,
                                                name,
                                                type,
                                                SessionBindings.class.getName(),
                                                name);
                        session.initialize(source);
                    });
        } finally {
            active.remove();
        }
    }
}
