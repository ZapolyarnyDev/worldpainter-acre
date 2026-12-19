package io.github.zapolyarnydev.acre.core.discovery;

import static java.nio.file.StandardCopyOption.*;

import io.github.zapolyarnydev.acre.core.protocol.Instance;
import io.github.zapolyarnydev.acre.core.serialization.Json;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;

public record AcreHome(Path root) {
    public static AcreHome current() {
        return new AcreHome(Path.of(System.getProperty("user.home"), ".wp-acre"));
    }

    public Path instances() {
        return root.resolve("instances");
    }

    public Path instance(long pid) {
        return instances().resolve(pid + ".json");
    }

    public Path workspace(UUID id) {
        return root.resolve("sessions").resolve(id.toString());
    }

    public void publish(Instance instance) throws IOException {
        Path dir = Files.createDirectories(instances());
        Path temp = Files.createTempFile(dir, "instance-", ".tmp");
        try {
            protect(temp);
            Files.writeString(temp, Json.encode(instance));
            Files.move(temp, instance(instance.pid()), ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void protect(Path file) throws IOException {
        if (Files.getFileAttributeView(file, PosixFileAttributeView.class) != null) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            return;
        }
        AclFileAttributeView view = Files.getFileAttributeView(file, AclFileAttributeView.class);
        if (view == null) throw new IOException("Cannot protect bridge credentials");
        var owner =
                file.getFileSystem()
                        .getUserPrincipalLookupService()
                        .lookupPrincipalByName(System.getProperty("user.name"));
        view.setAcl(
                List.of(
                        AclEntry.newBuilder()
                                .setType(AclEntryType.ALLOW)
                                .setPrincipal(owner)
                                .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                                .build()));
    }

    public List<Instance> discover() throws IOException {
        if (!Files.isDirectory(instances())) return List.of();
        List<Instance> found = new ArrayList<>();
        try (var files = Files.newDirectoryStream(instances(), "*.json")) {
            for (Path file : files) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    Instance item = Json.decode(Files.readString(file), Instance.class);
                    if (file.equals(instance(item.pid()))
                            && ProcessHandle.of(item.pid())
                                    .filter(ProcessHandle::isAlive)
                                    .isPresent()) found.add(item);
                } catch (RuntimeException | IOException ignored) {
                    continue;
                }
            }
        }
        return List.copyOf(found);
    }
}
