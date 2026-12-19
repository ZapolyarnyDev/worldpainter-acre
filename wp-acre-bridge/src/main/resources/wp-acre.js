(function () {
    "use strict";

    var File = Java.type("java.io.File");
    var ModuleLayer = Java.type("java.lang.ModuleLayer");
    var JOptionPane = Java.type("javax.swing.JOptionPane");
    var SwingUtilities = Java.type("javax.swing.SwingUtilities");
    var Thread = Java.type("java.lang.Thread");
    var URLClassLoader = Java.type("java.net.URLClassLoader");
    var JavaObject = Java.type("java.lang.Object");

    function confirmConnection() {
        var accepted = false;
        function ask() {
            var options = Java.to(["Connect", "Cancel"], "java.lang.String[]");
            accepted = JOptionPane.showOptionDialog(
                null,
                "Allow wp-acre to run Java code in WorldPainter?\n\n" +
                "Connected local agents can change this world and access files\n" +
                "with your account permissions. Only connect agents you trust.\n\n" +
                "Use Stop in the wp-acre window to disconnect.",
                "wp-acre",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE,
                null,
                options,
                options[1]
            ) === 0;
        }
        if (SwingUtilities.isEventDispatchThread()) {
            ask();
        } else {
            SwingUtilities.invokeAndWait(ask);
        }
        return accepted;
    }

    function libraries() {
        var directory = new File(scriptDir, "lib");
        var files = directory.listFiles();
        var urls = [];
        for (var i = 0; files && i < files.length; ++i) {
            if (files[i].isFile() && files[i].getName().endsWith(".jar")) {
                urls.push(files[i].toURI().toURL());
            }
        }
        if (!urls.length) {
            throw new Error("Missing wp-acre libraries in " + directory + ". Run setup again.");
        }
        return Java.to(urls, "java.net.URL[]");
    }

    if (typeof world === "undefined" || !world || typeof dimension === "undefined" || !dimension) {
        throw new Error("Open a world and run wp-acre.js from Tools > Run script.");
    }
    ["jdk.jshell", "jdk.compiler", "jdk.httpserver"].forEach(function (name) {
        if (!ModuleLayer.boot().findModule(name).isPresent()) {
            throw new Error("Missing " + name + ". Restart WorldPainter using a full JDK 17 or newer.");
        }
    });

    var urls = libraries();
    if (!confirmConnection()) {
        print("wp-acre connection cancelled.");
        return;
    }
    var thread = Thread.currentThread();
    var previous = thread.getContextClassLoader();
    var loader = new URLClassLoader("wp-acre-bridge", urls, wp.getClass().getClassLoader());
    try {
        thread.setContextClassLoader(loader);
        var bridge = loader.loadClass("io.github.zapolyarnydev.acre.bridge.WorldPainterBridge");
        var signature = Java.to([JavaObject.class, JavaObject.class, JavaObject.class], "java.lang.Class[]");
        var argumentsArray = Java.to([world, dimension, wp], "java.lang.Object[]");
        bridge.getMethod("start", signature).invoke(null, argumentsArray);
    } catch (error) {
        loader.close();
        var cause = error instanceof Java.type("java.lang.reflect.InvocationTargetException")
            ? error.getCause() : error;
        throw new Error("wp-acre could not connect: " + cause);
    } finally {
        thread.setContextClassLoader(previous);
    }
    print("wp-acre is running. Close this script window and run wp-acre connect.");
}());
