package com.heenrick.stashmover.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.heenrick.stashmover.StashMoverAddon;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * State that several bots (several Minecraft windows on the same PC) share through one JSON file.
 * <p>
 * Every change happens while holding an OS file lock on {@code state.lock}, so two bots can never
 * claim the same chest at the same moment. If no folder is given the state only lives in memory
 * (good for a single bot).
 * <p>
 * What is stored:
 * <ul>
 *     <li>{@code claims}: "bot X is working on the chest at x,y,z until time T"</li>
 *     <li>{@code emptyUntil}: pickup containers that are known to be empty (until time T)</li>
 *     <li>{@code dropAssign}: which item each dropoff container is sorted for</li>
 *     <li>{@code dropFull}: dropoff containers that are full (until time T)</li>
 * </ul>
 */
public class SharedState {
    public static class Claim {
        public String owner;
        public long expires;

        public Claim() {}

        public Claim(String owner, long expires) {
            this.owner = owner;
            this.expires = expires;
        }
    }

    public static class Data {
        public Map<String, Claim> claims = new HashMap<>();
        public Map<String, Long> emptyUntil = new HashMap<>();
        public Map<String, String> dropAssign = new HashMap<>();
        public Map<String, Long> dropFull = new HashMap<>();

        void fixNulls() {
            if (claims == null) claims = new HashMap<>();
            if (emptyUntil == null) emptyUntil = new HashMap<>();
            if (dropAssign == null) dropAssign = new HashMap<>();
            if (dropFull == null) dropFull = new HashMap<>();
        }

        void prune(long now) {
            claims.values().removeIf(c -> c == null || c.expires < now);
            emptyUntil.values().removeIf(t -> t == null || t < now);
            dropFull.values().removeIf(t -> t == null || t < now);
        }
    }

    public static final long FOREVER = Long.MAX_VALUE / 4;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path dir;
    private Data cache = new Data();
    private long cacheTime = 0;

    /** @param dir folder for the shared file, or {@code null} to keep everything in memory */
    public SharedState(Path dir) {
        this.dir = dir;
    }

    public boolean usesFile() {
        return dir != null;
    }

    public Path folder() {
        return dir;
    }

    public static String key(BlockPos p) {
        return p.getX() + "," + p.getY() + "," + p.getZ();
    }

    /** Read-modify-write the shared data while holding the lock. */
    public synchronized <T> T update(Function<Data, T> change) {
        long now = System.currentTimeMillis();
        if (dir == null) {
            cache.prune(now);
            return change.apply(cache);
        }

        try {
            Files.createDirectories(dir);
            try (FileChannel channel = FileChannel.open(dir.resolve("state.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                Data data = readFile();
                data.prune(now);
                T result = change.apply(data);
                writeFile(data);
                cache = data;
                cacheTime = now;
                return result;
            }
        } catch (IOException | RuntimeException e) {
            StashMoverAddon.LOG.error("Stash Mover: could not use the shared file in {}", dir, e);
            return change.apply(cache);
        }
    }

    /** A recent read-only copy, re-read from disk at most once a second. Do not modify it. */
    public synchronized Data view() {
        long now = System.currentTimeMillis();
        if (dir != null && now - cacheTime > 1000) {
            try {
                cache = readFile();
            } catch (IOException | RuntimeException e) {
                StashMoverAddon.LOG.warn("Stash Mover: could not read the shared file", e);
            }
            cacheTime = now;
        }
        cache.prune(now);
        return cache;
    }

    /** Forget everything (claims, empty marks, sorting assignments). */
    public void reset() {
        update(d -> {
            d.claims.clear();
            d.emptyUntil.clear();
            d.dropAssign.clear();
            d.dropFull.clear();
            return null;
        });
    }

    private Data readFile() throws IOException {
        Path file = dir.resolve("state.json");
        if (!Files.exists(file)) return new Data();
        String json = Files.readString(file, StandardCharsets.UTF_8);
        Data data = json.isBlank() ? null : GSON.fromJson(json, Data.class);
        if (data == null) data = new Data();
        data.fixNulls();
        return data;
    }

    private void writeFile(Data data) throws IOException {
        Path file = dir.resolve("state.json");
        Path tmp = dir.resolve("state.json.tmp");
        Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8);
        // Atomic move so a bot that reads without the lock never sees a half-written file.
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
