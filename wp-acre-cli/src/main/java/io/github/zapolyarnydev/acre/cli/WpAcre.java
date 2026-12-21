package io.github.zapolyarnydev.acre.cli;

import io.github.zapolyarnydev.acre.cli.client.BridgeClient;
import io.github.zapolyarnydev.acre.cli.discovery.Connections;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import picocli.CommandLine;
import picocli.CommandLine.*;

@Command(
        name = "wp-acre",
        description = "Run trusted Java in an open WorldPainter editor",
        mixinStandardHelpOptions = true,
        subcommands = {SessionCommands.class, HelpCommand.class})
public final class WpAcre implements Runnable {
    @Option(names = "--pid", scope = ScopeType.INHERIT, description = "WorldPainter process ID")
    private Long pid;

    @Option(
            names = {"-s", "--session"},
            scope = ScopeType.INHERIT,
            description = "Session UUID")
    private UUID selected;

    @Option(names = "--json", scope = ScopeType.INHERIT, description = "Machine-readable output")
    private boolean json;

    @Spec private Model.CommandSpec spec;
    private final Connections connections;

    public WpAcre(AcreHome home) {
        connections = new Connections(home);
    }

    public static void main(String[] args) {
        System.exit(new WpAcre(AcreHome.current()).execute(args));
    }

    public int execute(String... args) {
        CommandLine line = new CommandLine(this);
        line.getCommandSpec().version("wp-acre " + version());
        line.setParameterExceptionHandler(
                (error, arguments) -> {
                    if (Arrays.asList(arguments).contains("--json")) {
                        line.getOut().println(Json.encode(new ErrorResponse(error.getMessage())));
                    } else {
                        line.getErr().println(error.getMessage());
                        error.getCommandLine().usage(line.getErr());
                    }
                    return 2;
                });
        line.setExecutionExceptionHandler(
                (e, cmd, parse) -> {
                    String message = Objects.toString(e.getMessage(), e.getClass().getSimpleName());
                    if (json) cmd.getOut().println(Json.encode(new ErrorResponse(message)));
                    else cmd.getErr().println("wp-acre: " + message);
                    return 1;
                });
        return line.execute(args);
    }

    private static String version() {
        return Objects.toString(
                WpAcre.class.getPackage().getImplementationVersion(), "development");
    }

    @Override
    public void run() {
        spec.commandLine().usage(spec.commandLine().getOut());
    }

    Connections connections() {
        return connections;
    }

    BridgeClient client() throws IOException {
        return connections.client(pid);
    }

    UUID session(BridgeClient client) throws IOException {
        return connections.session(client.pid(), selected);
    }

    void print(String result) {
        spec.commandLine().getOut().println(json ? result : Json.pretty(result));
    }

    @Command(description = "Check local prerequisites and discover running bridges")
    void doctor() throws Exception {
        var home = connections.home();
        var instances = home.discover();
        var state = new LinkedHashMap<String, Object>();
        state.put("version", version());
        state.put(
                "jdkModules",
                List.of("jdk.jshell", "jdk.compiler", "jdk.httpserver").stream()
                        .filter(name -> ModuleLayer.boot().findModule(name).isPresent())
                        .toList());
        state.put("java", Runtime.version().toString());
        state.put("protocol", Protocol.VERSION);
        state.put("home", home.root().toString());
        state.put("script", home.root().resolve("bridge/wp-acre.js").toString());
        state.put("installed", Files.isRegularFile(home.root().resolve("bridge/wp-acre.js")));
        state.put("instances", instances.stream().map(Instance::pid).toList());
        if (instances.isEmpty())
            state.put("next", "Open WorldPainter > Tools > Run script... and select wp-acre.js");
        print(Json.encode(state));
    }

    @Command(description = "Select a running editor")
    void connect() throws Exception {
        var client = client();
        var result = client.get("/status");
        connections.select(client.pid());
        print(result);
    }

    @Command(description = "Show connection status")
    void status() throws Exception {
        print(client().get("/status"));
    }

    @Command(description = "Describe the active world")
    void world() throws Exception {
        print(client().get("/world"));
    }

    @Command(description = "Show bridge capabilities")
    void capabilities() throws Exception {
        print(client().get("/capabilities"));
    }

    @Command(description = "Stop the bridge in the selected editor")
    void disconnect() throws Exception {
        var client = client();
        print(client.post("/disconnect"));
        connections.forget(client.pid(), null);
    }

    @Command(description = "Evaluate Java from arguments or stdin")
    int exec(
            @Parameters(arity = "0..*", paramLabel = "CODE") String[] code,
            @Option(names = "--async") boolean async)
            throws Exception {
        String source =
                code == null || code.length == 0 || Arrays.equals(code, new String[] {"-"})
                        ? new String(
                                System.in.readNBytes(Protocol.MAX_REQUEST_BYTES + 1),
                                StandardCharsets.UTF_8)
                        : String.join(" ", code);
        return evaluate(source, false, async);
    }

    @Command(description = "Evaluate a UTF-8 Java snippet file")
    int run(@Parameters Path file, @Option(names = "--async") boolean async) throws Exception {
        if (Files.size(file) > Protocol.MAX_REQUEST_BYTES)
            throw new IOException("File exceeds 2 MiB");
        return evaluate(Files.readString(file), false, async);
    }

    @Command(description = "List bindings or inspect a Java expression")
    int inspect(@Parameters(arity = "0..1", defaultValue = "") String expression) throws Exception {
        return evaluate(expression, true, false);
    }

    private int evaluate(String code, boolean inspect, boolean async) throws Exception {
        var client = client();
        return report(client.submit(session(client), code, inspect, async));
    }

    @Command(description = "Show execution history")
    void history() throws Exception {
        var client = client();
        print(client.get("/sessions/" + session(client) + "/history"));
    }

    @Command(description = "Read an execution result")
    int result(@Parameters UUID id, @Option(names = "--wait") boolean wait) throws Exception {
        var client = client();
        return report(
                wait
                        ? client.follow(id)
                        : Json.decode(client.get("/executions/" + id), ExecutionInfo.class));
    }

    @Command(description = "Watch execution updates as newline-delimited JSON")
    int events(@Parameters UUID id) throws Exception {
        var out = spec.commandLine().getOut();
        return exitStatus(
                client().follow(
                                id,
                                update -> {
                                    out.println(Json.encode(update));
                                    out.flush();
                                }));
    }

    @Command(description = "Request cooperative interruption")
    void interrupt(@Parameters UUID id) throws Exception {
        print(client().post("/executions/" + id + "/interrupt"));
    }

    @Command(description = "Download an artifact to a new file")
    void artifact(@Parameters(index = "0") UUID id, @Parameters(index = "1") Path file)
            throws Exception {
        client().download(id, file);
        print(Json.encode(Map.of("path", file.toAbsolutePath().toString())));
    }

    private int report(ExecutionInfo info) {
        if (json || !info.finished()) print(Json.encode(info));
        else {
            var out = spec.commandLine().getOut();
            var err = spec.commandLine().getErr();
            out.print(info.stdout());
            err.print(info.stderr());
            if (info.value() != null) out.println(info.value());
            info.diagnostics().forEach(err::println);
            info.artifacts().forEach(file -> out.println(file.id() + " " + file.name()));
            if (!info.status().equals("completed")) err.println(info.status());
            out.flush();
            err.flush();
        }
        return exitStatus(info);
    }

    private static int exitStatus(ExecutionInfo info) {
        return switch (info.status()) {
            case "failed" -> 1;
            case "interrupted" -> 130;
            default -> 0;
        };
    }
}
