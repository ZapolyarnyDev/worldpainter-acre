package io.github.zapolyarnydev.acre.cli;

import io.github.zapolyarnydev.acre.core.protocol.SessionInfo;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.util.UUID;
import picocli.CommandLine.*;

@Command(
        name = "session",
        description = "Manage persistent JShell sessions",
        mixinStandardHelpOptions = true)
public final class SessionCommands {
    @ParentCommand private WpAcre root;

    @Command(description = "Create and select a session")
    void open() throws Exception {
        var client = root.client();
        String result = client.post("/sessions");
        root.connections().select(client.pid(), Json.decode(result, SessionInfo.class).id());
        root.print(result);
    }

    @Command(description = "List sessions")
    void list() throws Exception {
        root.print(root.client().get("/sessions"));
    }

    @Command(description = "Select an existing session")
    void use(@Parameters UUID id) throws Exception {
        var client = root.client();
        String result = client.get("/sessions/" + id);
        root.connections().select(client.pid(), id);
        root.print(result);
    }

    @Command(description = "Reset JShell and clear history")
    void reset() throws Exception {
        var client = root.client();
        root.print(client.post("/sessions/" + root.session(client) + "/reset"));
    }

    @Command(description = "Release a session")
    void close() throws Exception {
        var client = root.client();
        UUID id = root.session(client);
        root.print(client.send("DELETE", "/sessions/" + id, null));
        root.connections().forget(client.pid(), id);
    }
}
