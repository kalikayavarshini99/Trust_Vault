package com.trustvault.audit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Local development anchor: one create-only file per checkpoint. Production uses
 * {@link S3AnchorStore} with S3 Object Lock, which the application cannot delete or overwrite.
 */
public class LocalAnchorStore implements AnchorStore {

    private final Path directory;

    public LocalAnchorStore(Path directory) throws IOException {
        this.directory = directory.toAbsolutePath().normalize();
        Files.createDirectories(this.directory);
    }

    @Override
    public void write(Checkpoint checkpoint) throws IOException {
        try {
            Files.writeString(directory.resolve(checkpoint.objectName()), checkpoint.serialize(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (FileAlreadyExistsException alreadyAnchored) {
            // Same sequence number already anchored (for example after a restart): keep the original.
        }
    }

    @Override
    public List<Checkpoint> readAll() throws IOException {
        List<Checkpoint> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(p -> p.getFileName().toString().startsWith("checkpoint-")).sorted().toList()) {
                result.add(Checkpoint.parse(Files.readString(file, StandardCharsets.UTF_8)));
            }
        }
        return result;
    }
}
