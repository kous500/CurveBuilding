package me.kous500.curvebuilding.player;

import org.jspecify.annotations.NullMarked;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keeps the data of the players in a map in place of files, and records what is written. */
@NullMarked
public final class TestStorage implements PlayerStorage {
    /** What is read for each player; empty and writable for the others. */
    public final Map<UUID, Loaded> files = new HashMap<>();
    final List<PlayerData> written = new ArrayList<>();
    final List<UUID> released = new ArrayList<>();
    boolean isClosed;

    @Override
    public Loaded read(UUID player) {
        return files.getOrDefault(player, new Loaded(PlayerData.EMPTY, true));
    }

    @Override
    public void write(UUID player, PlayerData data) {
        files.put(player, new Loaded(data, true));
        written.add(data);
    }

    @Override
    public void release(UUID player) {
        released.add(player);
    }

    @Override
    public boolean awaitWrites(Duration timeout) {
        return true;
    }

    @Override
    public void close() {
        isClosed = true;
    }
}
