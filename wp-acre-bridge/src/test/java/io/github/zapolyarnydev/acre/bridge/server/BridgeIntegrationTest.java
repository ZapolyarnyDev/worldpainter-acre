package io.github.zapolyarnydev.acre.bridge.server;

import static org.junit.jupiter.api.Assertions.*;

import io.github.zapolyarnydev.acre.bridge.integration.EditorState;
import io.github.zapolyarnydev.acre.cli.WpAcre;
import io.github.zapolyarnydev.acre.cli.client.BridgeClient;
import io.github.zapolyarnydev.acre.core.discovery.AcreHome;
import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.net.http.*;
import java.nio.file.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.pepsoft.worldpainter.*;
import org.pepsoft.worldpainter.tools.scripts.ScriptingContext;

@Timeout(value = 90, unit = TimeUnit.SECONDS)
class BridgeIntegrationTest {
    private final CountDownLatch disconnected = new CountDownLatch(1);
    @TempDir Path temp;
    private AcreHome home;
    private EditorState editor;
    private BridgeServer server;
    private BridgeClient client;
    private Instance instance;

    @BeforeEach
    void open() throws Exception {
        var factory =
                TileFactoryFactory.createFlatTileFactory(
                        17, Terrain.GRASS, 0, 256, 64, 62, false, false);
        var world = new World2(DefaultPlugin.JAVA_ANVIL, 17L, factory);
        var dim = world.getDimension(Dimension.Anchor.NORMAL_DETAIL);
        dim.addTile(factory.createTile(0, 0));
        editor = new EditorState(world, dim);
        home = new AcreHome(temp);
        server =
                new BridgeServer(
                        home,
                        () -> editor,
                        new ScriptingContext(false),
                        () -> {
                            server.close();
                            disconnected.countDown();
                        });
        server.start();
        instance = home.discover().get(0);
        client = new BridgeClient(instance);
    }

    @AfterEach
    void close() throws Exception {
        if (server != null) server.close();
        assertTrue(home.discover().isEmpty());
    }

    private void command(String... args) {
        assertEquals(0, new WpAcre(home).execute(args));
    }

    @Test
    void cliChangesLiveWorldAndDownloadsPreview() throws Exception {
        command("connect", "--json");
        command("session", "open");
        command("exec", "int radius = 8;");
        var selected = Json.decode(client.get("/sessions"), SessionInfo[].class)[0].id();
        var job =
                client.submit(
                        selected,
                        "api.progress(50,\"Working\"); Thread.sleep(250); radius",
                        false,
                        true);
        var result = client.follow(job.id());
        assertEquals(new Progress(50, "Working"), result.progress());
        assertEquals("8", result.value());
        command("events", job.id().toString());
        command("exec", "api.circle(20,20,radius).raise(12,Brush.radial(20,20,radius));");
        assertEquals(76, editor.dimension().getHeightAt(20, 20));
        command("inspect", "api");
        var id = Json.decode(client.get("/sessions"), SessionInfo[].class)[0].id();
        var image =
                client.submit(id, "api.region(0,0,64,64).render(RenderMode.HEIGHT)", false, false);
        assertEquals("completed", image.status(), image.toString());
        Path png = temp.resolve("preview.png");
        command("artifact", image.artifacts().get(0).id().toString(), png.toString());
        assertEquals(64, ImageIO.read(png.toFile()).getWidth());
        command("exec", "api.undo()");
        assertEquals(64, editor.dimension().getHeightAt(20, 20));
        command("session", "reset");
        assertEquals("failed", client.submit(id, "radius", false, false).status());
        command("session", "close");
        assertEquals("[]", client.get("/sessions"));
    }

    @Test
    void fileAndSessionCommandsKeepSeparateState() throws Exception {
        command("session", "open", "--json");
        var id = Json.decode(client.get("/sessions"), SessionInfo[].class)[0].id();
        var file =
                Files.writeString(
                        temp.resolve("hill.java"), "String title = \"Остров\";\nint level = 72;");
        command("run", file.toString(), "--json");
        command("inspect");
        command("session", "open");
        command("session", "list", "--json");
        command("session", "use", id.toString());
        command("exec", "api.region(3,3,1,1).flatten(level);");
        assertEquals(72, editor.dimension().getIntHeightAt(3, 3));
        assertTrue(client.get("/sessions/" + id + "/history").contains("Остров"));
        command("history", "--session", id.toString(), "--json");
        command("session", "close", "--session", id.toString());
        assertEquals(1, Json.decode(client.get("/sessions"), SessionInfo[].class).length);
        command("disconnect");
        assertTrue(disconnected.await(5, TimeUnit.SECONDS));
        assertTrue(home.discover().isEmpty());
    }

    @Test
    void rejectsUnauthenticatedAndBrowserRequests() throws Exception {
        var http = HttpClient.newHttpClient();
        var request =
                HttpRequest.newBuilder(instance.endpoint("/sessions"))
                        .POST(HttpRequest.BodyPublishers.noBody());
        assertEquals(
                403,
                http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode());
        request.header("Authorization", "Bearer " + instance.token())
                .header("Origin", "http://localhost");
        assertEquals(
                403,
                http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode());
        assertEquals("[]", client.get("/sessions"));
    }

    @Test
    void changeDetachesSessionsAndInterruptsRunningWork() throws Exception {
        var session = Json.decode(client.post("/sessions"), SessionInfo.class).id();
        var task = client.submit(session, "Thread.sleep(15000);", false, true);
        client.post("/executions/" + task.id() + "/interrupt");
        assertEquals("interrupted", client.follow(task.id()).status());
        editor = null;
        server.refresh(null);
        assertEquals("[]", client.get("/sessions"));
        assertThrows(java.io.IOException.class, () -> client.post("/sessions"));
    }
}
