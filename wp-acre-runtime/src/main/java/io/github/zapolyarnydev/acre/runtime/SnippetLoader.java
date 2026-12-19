package io.github.zapolyarnydev.acre.runtime;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.HashMap;
import java.util.Map;
import jdk.jshell.execution.LoaderDelegate;
import jdk.jshell.spi.ExecutionControl.ClassBytecodes;
import jdk.jshell.spi.ExecutionControl.ClassInstallException;
import jdk.jshell.spi.ExecutionControl.InternalException;

final class SnippetLoader extends URLClassLoader implements LoaderDelegate {
    private final Map<String, byte[]> pending = new HashMap<>();

    SnippetLoader() {
        super(new URL[0], JavaSession.class.getClassLoader());
    }

    @Override
    public void load(ClassBytecodes[] bytecodes) throws ClassInstallException {
        boolean[] loaded = new boolean[bytecodes.length];
        classesRedefined(bytecodes);
        try {
            for (int i = 0; i < bytecodes.length; i++) {
                Class<?> type = loadClass(bytecodes[i].name());
                loaded[i] = true;
                type.getDeclaredMethods();
            }
        } catch (ClassNotFoundException | LinkageError | SecurityException ex) {
            throw new ClassInstallException(ex.toString(), loaded);
        } finally {
            pending.clear();
        }
    }

    @Override
    public void classesRedefined(ClassBytecodes[] bytecodes) {
        for (var definition : bytecodes) {
            pending.put(definition.name(), definition.bytecodes());
        }
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> installed = findLoadedClass(name);
            if (installed != null) return installed;
            byte[] code = pending.remove(name);
            return code == null ? super.findClass(name) : defineClass(name, code, 0, code.length);
        }
    }

    @Override
    public void addToClasspath(String path) throws InternalException {
        for (String file : path.split(File.pathSeparator)) {
            try {
                addURL(new File(file).toURI().toURL());
            } catch (java.net.MalformedURLException e) {
                throw new InternalException(e.getMessage());
            }
        }
    }
}
