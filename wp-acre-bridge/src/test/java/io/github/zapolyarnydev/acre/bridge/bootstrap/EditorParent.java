package io.github.zapolyarnydev.acre.bridge.bootstrap;

final class EditorParent extends ClassLoader {
    EditorParent() {
        super(EditorParent.class.getClassLoader());
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (name.startsWith("io.github.zapolyarnydev.acre.") || name.startsWith("com.google.gson."))
            throw new ClassNotFoundException(name);
        return super.loadClass(name, resolve);
    }
}
