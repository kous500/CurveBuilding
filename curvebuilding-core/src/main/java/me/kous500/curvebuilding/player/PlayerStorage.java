package me.kous500.curvebuilding.player;

import java.time.Duration;
import java.util.UUID;

/** Where {@link Players} keeps the data of the players while they are away. It is called on one thread at a time. */
public interface PlayerStorage {
    /**
     * The data of a player, with whether changes of it are kept.
     *
     * @param data the data
     * @param writable whether changes of the data can be written
     */
    record Loaded(PlayerData data, boolean writable) {
    }

    /**
     * Reads the data of {@code player}, with everything given to {@link #write} before.
     *
     * @param player the UUID of the player
     * @return the data, empty for a player without any
     */
    Loaded read(UUID player);

    /**
     * Writes the data of {@code player}, without waiting until it is written.
     *
     * @param player the UUID of a player whose data was read as writable, and not released since
     * @param data the data
     */
    void write(UUID player, PlayerData data);

    /**
     * Forgets what is only needed until {@code player} leaves. What was given to {@link #write} is still written.
     *
     * @param player the UUID of the player
     */
    void release(UUID player);

    /**
     * Waits until everything given to {@link #write} before is written.
     *
     * @param timeout how long to wait at most
     * @return whether it was written in time
     */
    boolean awaitWrites(Duration timeout);

    /** Waits until everything given to {@link #write} is written, however long that takes. Nothing is written later. */
    void close();
}
