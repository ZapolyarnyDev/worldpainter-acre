package io.github.zapolyarnydev.acre.runtime;

import java.net.URL;
import java.net.URLClassLoader;

final class IsolatedRuntimeLoader extends URLClassLoader {
    IsolatedRuntimeLoader(URL runtime, ClassLoader host) {
        super(new URL[] {runtime}, host);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(JavaSession.class.getPackageName() + "."))
            return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null) type = findClass(name);
            if (resolve) resolveClass(type);
            return type;
        }
    }
}
