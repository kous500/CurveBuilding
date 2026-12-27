package me.kous500.curvebuilding.curve;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * The curves that each player who is on saved by name, which {@code //bcpos preset save} and
 * {@code //bcpos preset delete} change. They are there while the file of the player is read, from when they join until
 * they leave.
 */
public final class SavedCurves {
    /** The most characters, counted by code point, in the name of a saved curve. */
    public static final int MAX_NAME_LENGTH = 100;

    private static final Map<UUID, Shelf> SHELVES = new ConcurrentHashMap<>();
    private static final AtomicReference<@Nullable Consumer<UUID>> CHANGE_LISTENER = new AtomicReference<>();

    /**
     * The saved curves of one player. Nothing here is changed after it is made.
     *
     * @param curves the curves by their name, in the order of the names
     * @param changeable whether they can be changed: false when the file of the player is not written
     */
    private record Shelf(NavigableMap<String, StoredCurve> curves, boolean changeable) {
        Shelf {
            curves = Collections.unmodifiableNavigableMap(new TreeMap<>(curves));
        }
    }

    private SavedCurves() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * Whether {@code name} can be the name of a saved curve: it is not empty, has at most {@link #MAX_NAME_LENGTH}
     * characters, and can be written in UTF-8, so it has no half of a surrogate pair without the other half.
     *
     * @param name the name
     * @return whether it can be used
     */
    public static boolean isValidName(String name) {
        if (name.isEmpty() || name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < name.length() && Character.isLowSurrogate(name.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The saved curves of {@code player}.
     *
     * @param player the UUID of the player
     * @return the curves by their name, in the order of the names, in a map that is never changed; empty when they
     *         have none or their file is not read
     */
    public static NavigableMap<String, StoredCurve> get(UUID player) {
        Shelf shelf = SHELVES.get(player);
        return shelf != null ? shelf.curves() : Collections.emptyNavigableMap();
    }

    /**
     * Whether the saved curves of {@code player} can be changed.
     *
     * @param player the UUID of the player
     * @return false when their file is not read, or is not written because it could not be read or is in a newer
     *         format
     */
    public static boolean isChangeable(UUID player) {
        Shelf shelf = SHELVES.get(player);
        return shelf != null && shelf.changeable();
    }

    /**
     * Saves {@code curve} as {@code name} for {@code player}, in place of a curve saved as that name before.
     *
     * @param player the UUID of the player, whose saved curves {@link #isChangeable}
     * @param name the name, which {@link #isValidName} accepts
     * @param curve the curve
     */
    public static void put(UUID player, String name, StoredCurve curve) {
        if (!isValidName(name)) throw new IllegalArgumentException("Invalid name of a saved curve: " + name);
        checkChangeable(player);
        NavigableMap<String, StoredCurve> curves = new TreeMap<>(get(player));
        curves.put(name, curve);
        SHELVES.put(player, new Shelf(curves, true));
        changed(player);
    }

    /**
     * Removes the curve that {@code player} saved as {@code name}.
     *
     * @param player the UUID of the player, whose saved curves {@link #isChangeable}
     * @param name the name
     * @return whether there was such a curve
     */
    public static boolean remove(UUID player, String name) {
        checkChangeable(player);
        NavigableMap<String, StoredCurve> curves = new TreeMap<>(get(player));
        if (curves.remove(name) == null) return false;
        SHELVES.put(player, new Shelf(curves, true));
        changed(player);
        return true;
    }

    /**
     * Gives {@code player} the saved curves {@code curves}, such as those read from their file. The change listener
     * is not told.
     *
     * @param player the UUID of the player
     * @param curves the curves by their name
     * @param changeable whether they can be changed, as their file is written
     */
    public static void set(UUID player, Map<String, StoredCurve> curves, boolean changeable) {
        SHELVES.put(player, new Shelf(new TreeMap<>(curves), changeable));
    }

    /**
     * Removes the saved curves of {@code player}, who left. The change listener is not told.
     *
     * @param player the UUID of the player
     */
    public static void unset(UUID player) {
        SHELVES.remove(player);
    }

    /**
     * Removes the saved curves of every player. The change listener is not told.
     */
    public static void clear() {
        SHELVES.clear();
    }

    /**
     * Tells {@code listener} the UUID of a player right after {@link #put} or {@link #remove} changes their saved
     * curves, on the thread that changed them. There is one listener at a time.
     *
     * @param listener the listener, which replaces the one set before
     */
    public static void setChangeListener(Consumer<UUID> listener) {
        CHANGE_LISTENER.set(listener);
    }

    /**
     * Removes {@code listener}, when it is still the one set.
     *
     * @param listener the listener to remove
     */
    public static void removeChangeListener(Consumer<UUID> listener) {
        CHANGE_LISTENER.compareAndSet(listener, null);
    }

    private static void checkChangeable(UUID player) {
        if (!isChangeable(player)) throw new IllegalStateException("The saved curves of " + player + " cannot change");
    }

    private static void changed(UUID player) {
        Consumer<UUID> listener = CHANGE_LISTENER.get();
        if (listener != null) listener.accept(player);
    }
}
