package me.kous500.curvebuilding.storage;

import me.kous500.curvebuilding.file.SafeFiles;
import me.kous500.curvebuilding.player.PlayerData;
import me.kous500.curvebuilding.player.PlayerStorage;
import me.kous500.curvebuilding.storage.PlayerFile.Contents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static me.kous500.curvebuilding.log.Log.console;

/**
 * Keeps the data of each player in their file, {@code players/<UUID>.json} in a folder (see {@link PlayerFile}). The
 * files are written on a thread of their own. The files that cannot be read are backed up in {@code backups/players}.
 */
public final class PlayerStore implements PlayerStorage {
    private final Path playersFolder;
    private final Path backupFolder;
    private final Clock clock;
    // What the file of each player who is on holds, or will hold once the newest change is written
    private final Map<UUID, Contents> loaded = new ConcurrentHashMap<>();
    // The newest contents of each player that are not written yet. They stay here until they are written, so that a
    // player who joins again before that gets them instead of the file.
    private final Map<UUID, Contents> pending = new ConcurrentHashMap<>();
    private final ExecutorService writer;

    /**
     * A store as {@link #start} gives, with the backups named after the time of {@code clock}, and the files written
     * by {@code writer}, which runs one task at a time in the order they are given.
     */
    PlayerStore(Path folder, Clock clock, ExecutorService writer) {
        this.playersFolder = folder.resolve("players");
        this.backupFolder = folder.resolve("backups").resolve("players");
        this.clock = clock;
        this.writer = writer;
    }

    /**
     * A store that keeps the data in the files in {@code folder}, with its thread. {@link #close} ends the thread.
     *
     * @param folder the folder that has {@code players} and {@code backups}
     * @return the store
     */
    public static PlayerStore start(Path folder) {
        // One thread, so that the files are written in the order of the changes
        ExecutorService writer = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "CurveBuilding player files");
            thread.setDaemon(true);
            return thread;
        });
        return new PlayerStore(folder, Clock.systemDefaultZone(), writer);
    }

    /**
     * Reads the file of {@code player}. When it is still waiting to be written, the data waiting is used.
     *
     * @param player the UUID of the player
     * @return the data, which is not writable when the file could not be read, or is in a newer format
     */
    @Override
    public Loaded read(UUID player) {
        Contents contents = pending.get(player);
        if (contents == null) {
            contents = PlayerFile.read(file(player), backupFolder, clock);
        }
        loaded.put(player, contents);
        return new Loaded(contents.data(), contents.writable());
    }

    @Override
    public void write(UUID player, PlayerData data) {
        Contents before = loaded.get(player);
        if (before == null || !before.writable()) {
            throw new IllegalStateException("The data of " + player + " was not read as writable");
        }
        Contents after = before.with(data);
        loaded.put(player, after);
        pending.put(player, after);
        // One task for each change; a task finds nothing to write when one before it wrote the newest contents
        writer.execute(() -> writeNewest(player));
    }

    @Override
    public void release(UUID player) {
        loaded.remove(player);
    }

    @Override
    public boolean awaitWrites(Duration timeout) {
        try {
            writer.submit(() -> {}).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (RejectedExecutionException e) {
            return writer.isTerminated();
        } catch (TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            throw new IllegalStateException("A task that does nothing failed", e);
        }
    }

    /**
     * Waits until the files waiting to be written are written, however long that takes. When the thread is interrupted
     * while it waits, the players whose files are not written yet are logged.
     */
    @Override
    public void close() {
        writer.shutdown();
        try {
            boolean isWritten = false;
            while (!isWritten) {
                isWritten = writer.awaitTermination(1, TimeUnit.MINUTES);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            console().warning("Stopped waiting for the files of these players to be written: " + pending.keySet());
        }
        loaded.clear();
    }

    /** The file of {@code player}. */
    Path file(UUID player) {
        return playersFolder.resolve(player + ".json");
    }

    private void writeNewest(UUID player) {
        Contents contents = pending.get(player);
        if (contents == null) return;
        writeFile(player, contents);
        pending.remove(player, contents);
    }

    private void writeFile(UUID player, Contents contents) {
        Path file = file(player);
        String text = PlayerFile.text(contents);
        if (text != null) {
            SafeFiles.write(file, text);
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            console().warning("Could not delete " + file, e);
        }
    }
}
