package io.github.zapolyarnydev.acre.runtime;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.experimental.UtilityClass;

@UtilityClass
class SessionClasspath {
    String resolve(Collection<Object> bindings, List<Path> requested) {
        Set<Path> paths = new LinkedHashSet<>();
        addClass(paths, JavaSession.class);
        bindings.forEach(value -> addClass(paths, value.getClass()));
        for (ClassLoader loader = JavaSession.class.getClassLoader();
                loader != null;
                loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (URL url : urls.getURLs()) addLocation(paths, url);
            }
        }
        paths.addAll(requested);
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }

    private void addClass(Set<Path> paths, Class<?> type) {
        var source = type.getProtectionDomain().getCodeSource();
        if (source != null) addLocation(paths, source.getLocation());
    }

    private void addLocation(Set<Path> paths, URL location) {
        if ("file".equals(location.getProtocol())) {
            try {
                paths.add(Path.of(location.toURI()));
            } catch (URISyntaxException e) {
                throw new IllegalArgumentException("Invalid classpath URL " + location, e);
            }
        }
    }
}
