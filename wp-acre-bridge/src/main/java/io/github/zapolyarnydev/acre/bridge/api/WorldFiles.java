package io.github.zapolyarnydev.acre.bridge.api;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.pepsoft.util.ProgressReceiver;
import org.pepsoft.worldpainter.*;
import org.pepsoft.worldpainter.exporting.WorldExportSettings;
import org.pepsoft.worldpainter.plugins.PlatformManager;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class WorldFiles {
    private final World2 world;
    private final Path directory;
    private final Consumer<Path> publish;

    public Path directory() {
        return directory;
    }

    public Path resolve(String name) {
        var destination = directory.resolve(name).normalize();
        if (!destination.startsWith(directory) || destination.equals(directory))
            throw new IllegalArgumentException("Use a path inside " + directory);
        for (Path path = destination; !path.equals(directory); path = path.getParent())
            if (Files.isSymbolicLink(path))
                throw new IllegalArgumentException("Symbolic link in path");
        return destination;
    }

    public String read(String name) throws IOException {
        return Files.readString(resolve(name));
    }

    public Path write(String name, String text) throws IOException {
        Path path = resolve(name);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text, StandardOpenOption.CREATE_NEW);
        publish.accept(path);
        return path;
    }

    public BufferedImage readImage(String name) throws IOException {
        var image = ImageIO.read(resolve(name).toFile());
        if (image == null) throw new IOException("Unknown image format");
        return image;
    }

    public Path image(BufferedImage image) {
        var path = resolve(UUID.randomUUID() + ".png");
        try {
            Files.createDirectories(path.getParent());
            try (var out = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
                if (!ImageIO.write(image, "PNG", out))
                    throw new IOException("PNG writer unavailable");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        publish.accept(path);
        return path;
    }

    public Path save(String name) throws IOException {
        Path path = resolve(name.endsWith(".world") ? name : name + ".world");
        Files.createDirectories(path.getParent());
        try (var stream = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            saveTo(stream);
        }
        publish.accept(path);
        return path;
    }

    private void saveTo(OutputStream stream) throws IOException {
        try {
            Edt.run(
                    () -> {
                        try {
                            new WorldIO(world).save(stream);
                        } catch (IOException ex) {
                            throw new UncheckedIOException(ex);
                        }
                    });
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
    }

    public WorldApi open(String name) throws IOException, UnloadableWorldException {
        try (var in = Files.newInputStream(resolve(name))) {
            return detached(load(in));
        }
    }

    private World2 load(InputStream in) throws IOException, UnloadableWorldException {
        WorldIO io = new WorldIO();
        io.load(in);
        return io.getWorld();
    }

    private World2 exportCopy() throws IOException {
        var buffer = new ByteArrayOutputStream();
        try {
            saveTo(buffer);
            return load(new ByteArrayInputStream(buffer.toByteArray()));
        } catch (UnloadableWorldException ex) {
            throw new IOException("Unable to create export snapshot", ex);
        }
    }

    public WorldApi create(
            String name, long seed, int tilesX, int tilesZ, int height, int waterLevel) {
        if (tilesX < 1 || tilesZ < 1 || (long) tilesX * tilesZ > 4096)
            throw new IllegalArgumentException("Expected 1..4096 tiles");
        if (height < 0 || height > 255 || waterLevel < 0 || waterLevel > 255)
            throw new IllegalArgumentException("Expected 0..255");
        var factory =
                TileFactoryFactory.createFlatTileFactory(
                        seed, Terrain.GRASS, 0, 256, height, waterLevel, false, false);
        var result = new World2(DefaultPlugin.JAVA_ANVIL, seed, factory);
        result.setName(name);
        var surface = result.getDimension(Dimension.Anchor.NORMAL_DETAIL);
        for (int x = 0; x < tilesX; x++)
            for (int z = 0; z < tilesZ; z++) surface.addTile(factory.createTile(x, z));
        return detached(result);
    }

    public Path export(String name) throws IOException, ProgressReceiver.OperationCancelled {
        if (!name.matches("[a-zA-Z0-9_-]+"))
            throw new IllegalArgumentException("Use letters, numbers, hyphens and underscores");
        Path path = resolve(name);
        Files.createDirectories(directory);
        if (Files.exists(path)) throw new FileAlreadyExistsException(path.toString());
        var exporter =
                PlatformManager.getInstance()
                        .getExporter(exportCopy(), WorldExportSettings.EXPORT_EVERYTHING);
        exporter.export(directory.toFile(), name, null, null);
        return path;
    }

    private WorldApi detached(World2 other) {
        return new WorldApi(
                other, other.getDimension(Dimension.Anchor.NORMAL_DETAIL), publish, directory);
    }
}
