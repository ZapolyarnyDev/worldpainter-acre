package io.github.zapolyarnydev.acre.runtime;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.Supplier;
import jdk.jshell.execution.DirectExecutionControl;
import jdk.jshell.spi.ExecutionControl;
import jdk.jshell.spi.ExecutionControlProvider;
import jdk.jshell.spi.ExecutionEnv;

final class LocalEngine extends DirectExecutionControl implements ExecutionControlProvider {
    private static final int MAX_ELEMENTS = 256;
    private static final int MAX_CHARACTERS = 65536;
    private final Supplier<ExecutionScope> active;

    LocalEngine(SnippetLoader loader, Supplier<ExecutionScope> active) {
        super(loader);
        this.active = active;
    }

    @Override
    public String name() {
        return "wp-acre";
    }

    @Override
    public ExecutionControl generate(ExecutionEnv env, Map<String, String> parameters) {
        return this;
    }

    @Override
    protected String invoke(Method method) throws Exception {
        var scope = active.get();
        scope.enter();
        try {
            return display(method.invoke(null));
        } finally {
            scope.leave();
        }
    }

    private static String display(Object result) {
        if (result != null && result.getClass().isArray()) {
            int length = Array.getLength(result);
            var component = result.getClass().getComponentType();
            if (length > MAX_ELEMENTS || component.isArray()) {
                return component.getTypeName() + "[" + length + "] { … }";
            }
        }
        if (result instanceof String text && text.length() > MAX_CHARACTERS) {
            return valueString(text.substring(0, MAX_CHARACTERS)) + " …";
        }
        String text = valueString(result);
        return text != null && text.length() > MAX_CHARACTERS
                ? text.substring(0, MAX_CHARACTERS) + " …"
                : text;
    }
}
