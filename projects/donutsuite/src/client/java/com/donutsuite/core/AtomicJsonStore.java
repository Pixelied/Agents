package com.donutsuite.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** A complete JSON snapshot, written atomically with a validated last-good copy. */
public final class AtomicJsonStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;

    public AtomicJsonStore(Path file) { this.file = file.toAbsolutePath().normalize(); }
    public Path file() { return file; }
    private Path backup() { return file.resolveSibling(file.getFileName() + ".bak"); }

    public JsonObject read() throws IOException {
        if (!Files.exists(file)) return Files.exists(backup()) ? parse(backup()) : new JsonObject();
        try { return parse(file); }
        catch (IOException damaged) {
            if (!Files.exists(backup())) throw damaged;
            try { return parse(backup()); }
            catch (IOException backupDamaged) {
                damaged.addSuppressed(backupDamaged);
                throw damaged;
            }
        }
    }

    private static JsonObject parse(Path path) throws IOException {
        try {
            var root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new IOException("Expected a JSON object in " + path.getFileName());
            return root.getAsJsonObject();
        } catch (RuntimeException malformed) {
            throw new IOException("Invalid JSON in " + path.getFileName(), malformed);
        }
    }

    public synchronized void write(JsonObject snapshot) throws IOException {
        Files.createDirectories(file.getParent());
        byte[] bytes = (GSON.toJson(snapshot) + "\n").getBytes(StandardCharsets.UTF_8);
        Path temporary = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
            // Never replace a good recovery copy with a malformed current file.
            if (Files.exists(file)) {
                boolean currentValid;
                try { parse(file); currentValid = true; }
                catch (IOException damaged) { currentValid = false; }
                if (currentValid) Files.copy(file, backup(), StandardCopyOption.REPLACE_EXISTING);
            }
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temporary); }
    }
}
