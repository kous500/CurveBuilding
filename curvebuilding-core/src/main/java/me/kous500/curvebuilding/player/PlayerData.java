package me.kous500.curvebuilding.player;

import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.math.Vector3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * What is kept for one player. Each change gives new data, and this one stays as it is, so it can be read on any
 * thread.
 *
 * @param current the curve the player works on with {@code //bcpos}, or null when they have none
 * @param saved the curves they saved with {@code //bcpos preset save} by their name, in the order of the names, in a
 *         map that is never changed
 */
public record PlayerData(@Nullable PlacedCurve current, NavigableMap<String, SavedCurve> saved) {
    /** The data of a player who has no curve. */
    public static final PlayerData EMPTY = new PlayerData(null, Collections.emptyNavigableMap());

    /**
     * Data with {@code current} and {@code saved}.
     *
     * @param current the curve the player works on, or null
     * @param saved the saved curves by their name, which this copies
     */
    public PlayerData {
        saved = Collections.unmodifiableNavigableMap(new TreeMap<>(saved));
    }

    /**
     * Whether the curve the player works on has a point {@code n}, even with nothing set.
     *
     * @param n the point number
     * @return whether it is there; false without a curve
     */
    public boolean hasPoint(int n) {
        return current != null && current.curve().contains(n);
    }

    /**
     * The curve the player works on when it is in {@code world}.
     *
     * @param world the ID of the world
     * @return the curve, or one without points when they have none in that world
     */
    public BezierCurve curveIn(String world) {
        return current != null && current.isIn(world) ? current.curve() : BezierCurve.EMPTY;
    }

    /**
     * This data with {@code current} as the curve the player works on.
     *
     * @param current the curve, or null for none
     * @return the changed data
     */
    public PlayerData withCurrent(@Nullable PlacedCurve current) {
        return new PlayerData(current, saved);
    }

    /**
     * This data with {@code part} of point {@code n} set (see {@link BezierCurve#set}). A point in another world than
     * the curve starts a new curve.
     *
     * @param world the ID of the world of the point
     * @param n the point number
     * @param part the part to set
     * @param position its position
     * @return the changed data
     */
    public PlayerData withPoint(String world, int n, Part part, Vector3 position) {
        return withCurrent(new PlacedCurve(world, curveIn(world).set(n, part, position)));
    }

    /**
     * This data with a new point {@code n} before the point that has that number (see {@link BezierCurve#insert}). A
     * point in another world than the curve starts a new curve.
     *
     * @param world the ID of the world of the point
     * @param n the number of the new point
     * @param position its position
     * @return the changed data
     */
    public PlayerData withInserted(String world, int n, Vector3 position) {
        return withCurrent(new PlacedCurve(world, curveIn(world).insert(n, position)));
    }

    /**
     * This data with {@code curve} saved as {@code name}, in place of a curve saved as that name before.
     *
     * @param name the name, which {@link SavedCurve#isValidName} accepts
     * @param curve the curve
     * @return the changed data
     */
    public PlayerData withSaved(String name, SavedCurve curve) {
        if (!SavedCurve.isValidName(name)) {
            throw new IllegalArgumentException("Invalid name of a saved curve: " + name);
        }
        NavigableMap<String, SavedCurve> next = new TreeMap<>(saved);
        next.put(name, curve);
        return new PlayerData(current, next);
    }

    /**
     * This data without the curve saved as {@code name}.
     *
     * @param name the name
     * @return the changed data
     */
    public PlayerData withoutSaved(String name) {
        NavigableMap<String, SavedCurve> next = new TreeMap<>(saved);
        next.remove(name);
        return new PlayerData(current, next);
    }
}
