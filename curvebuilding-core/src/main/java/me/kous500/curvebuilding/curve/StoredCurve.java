package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.math.BlockVector3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * A curve in the file of a player: the one they work on, or one they saved by name with {@code //bcpos preset save}.
 * Nothing here is changed after it is made, so it can be read on any thread.
 *
 * @param type the type of the curve, such as {@link #BEZIER}
 * @param world the ID of the world of the curve
 * @param origin the block the player was in when they saved it, or null for the curve they work on and when the file
 *         has none
 * @param points the points of a curve of the type {@link #BEZIER} by their number, or null for a type this version does
 *         not know
 * @param json the curve as it was read from the file, as JSON, so that it is written back as it was; null for a curve
 *         made since then, or one that was read in part
 */
public record StoredCurve(
        String type,
        String world,
        @Nullable BlockVector3 origin,
        @Nullable NavigableMap<Integer, CurvePoint> points,
        @Nullable String json) {
    /** The type of the curves of {@code //bcpos}, through the points and their handles. */
    public static final String BEZIER = "bezier";

    public StoredCurve {
        if (points != null) points = Collections.unmodifiableNavigableMap(new TreeMap<>(points));
    }

    /**
     * A curve of the type {@link #BEZIER}, made now.
     *
     * @param world the ID of the world of the curve
     * @param origin the block the player is in when they save it, or null for the curve they work on
     * @param points the points by their number, which this copies
     * @return the curve
     */
    public static StoredCurve bezier(
            String world,
            @Nullable BlockVector3 origin,
            NavigableMap<Integer, CurvePoint> points) {
        return new StoredCurve(BEZIER, world, origin, points, null);
    }
}
