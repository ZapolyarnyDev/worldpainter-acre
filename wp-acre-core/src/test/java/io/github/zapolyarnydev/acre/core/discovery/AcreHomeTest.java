package io.github.zapolyarnydev.acre.core.discovery;

import static org.junit.jupiter.api.Assertions.*;

import io.github.zapolyarnydev.acre.core.protocol.*;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AcreHomeTest {
    @Test
    void onlyPublishesCurrentProcessCredentialsPrivately(@TempDir Path temp) throws Exception {
        AcreHome home = new AcreHome(temp);
        var instance =
                new Instance(
                        ProcessHandle.current().pid(), 8081, "example-secret", Protocol.VERSION);
        home.publish(instance);
        Path file = home.instance(instance.pid());
        if (Files.getFileAttributeView(file, PosixFileAttributeView.class) != null)
            assertEquals(
                    PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(file));
        else
            assertTrue(
                    Files.getFileAttributeView(file, AclFileAttributeView.class).getAcl().stream()
                            .anyMatch(entry -> entry.type() == AclEntryType.ALLOW));
        Files.writeString(home.instance(123), "{");
        Files.writeString(home.instance(124), Json.encode(instance));
        assertEquals(List.of(instance), home.discover());
        assertFalse(instance.toString().contains(instance.token()));
        assertEquals(
                "http://127.0.0.1:8081/api/v1/status", instance.endpoint("/status").toString());
    }

    @Test
    void malformedPayloadsAreRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> Json.decode("{code:'broken'}", Submission.class));
        assertThrows(IllegalArgumentException.class, () -> Json.decode("null", Submission.class));
        assertThrows(IllegalArgumentException.class, () -> new Progress(-1, "out of range"));
    }
}
