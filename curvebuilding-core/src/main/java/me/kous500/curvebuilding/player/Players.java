package me.kous500.curvebuilding.player;

import me.kous500.curvebuilding.player.PlayerStorage.Loaded;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The data of the players, which is changed only with {@link #set}. It is read from a {@link PlayerStorage} when a
 * player joins, and written there each time it is set until they leave.
 *
 * <p>Call the methods that change something on the thread that runs the commands. {@link #get} can be called on any
 * thread.
 */
public final class Players {
    private static final Loaded NONE = new Loaded(PlayerData.EMPTY, false);

    private final PlayerStorage storage;
    private final Map<UUID, Loaded> entries = new ConcurrentHashMap<>();

    /**
     * No data yet, which is kept in {@code storage} while the players are away.
     *
     * @param storage where the data is kept, which {@link #close} closes
     */
    public Players(PlayerStorage storage) {
        this.storage = storage;
    }

    /**
     * No data yet, which is not kept while the players are away, such as while no server runs. The saved curves cannot
     * be changed.
     *
     * @return the players
     */
    public static Players inMemory() {
        return new Players(new NoStorage());
    }

    /**
     * Reads the data of {@code player}, in place of the data they have here.
     *
     * @param player the UUID of the player who joined
     */
    public void join(UUID player) {
        entries.put(player, storage.read(player));
    }

    /**
     * Removes the data of {@code player} from here. It is already written, or waiting to be.
     *
     * @param player the UUID of the player who left
     */
    public void leave(UUID player) {
        entries.remove(player);
        storage.release(player);
    }

    /**
     * The data of {@code player}.
     *
     * @param player the UUID of the player
     * @return the data, empty for a player who has not joined, unless it was set since
     */
    public PlayerData get(UUID player) {
        return entry(player).data();
    }

    /**
     * Replaces the data of {@code player}, and writes it, also when it is the same as before, as the last write may
     * have failed. For a player who has not joined, or whose data cannot be written, only the data here changes.
     *
     * @param player the UUID of the player
     * @param data the new data, with the same saved curves as before unless {@link #canSave}
     * @throws IllegalStateException when the saved curves changed although they cannot be saved
     */
    public void set(UUID player, PlayerData data) {
        Loaded before = entry(player);
        if (!before.writable() && !data.saved().equals(before.data().saved())) {
            throw new IllegalStateException("The saved curves of " + player + " cannot change");
        }
        entries.put(player, new Loaded(data, before.writable()));
        if (before.writable()) storage.write(player, data);
    }

    /**
     * Whether the saved curves of {@code player} can be changed.
     *
     * @param player the UUID of the player
     * @return false when they have not joined, or their data cannot be written
     */
    public boolean canSave(UUID player) {
        return entry(player).writable();
    }

    /**
     * Waits until the changes made before are written.
     *
     * @param timeout how long to wait at most
     * @return whether they were written in time
     */
    public boolean awaitWrites(Duration timeout) {
        return storage.awaitWrites(timeout);
    }

    /** Waits until the changes are written, however long that takes, and removes the data of every player from here. */
    public void close() {
        storage.close();
        entries.clear();
    }

    private Loaded entry(UUID player) {
        return entries.getOrDefault(player, NONE);
    }

    /** Keeps nothing. */
    private static final class NoStorage implements PlayerStorage {
        @Override
        public Loaded read(UUID player) {
            return NONE;
        }

        @Override
        public void write(UUID player, PlayerData data) {
            throw new IllegalStateException("The data of " + player + " was not read as writable");
        }

        @Override
        public void release(UUID player) {
        }

        @Override
        public boolean awaitWrites(Duration timeout) {
            return true;
        }

        @Override
        public void close() {
        }
    }
}
