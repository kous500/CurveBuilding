package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;

/**
 * A curve that a player saved by name with {@code //bcpos preset save}. Nothing here is changed after it is made, so
 * it can be read on any thread.
 *
 * @param world the ID of the world it was saved in
 * @param origin the block the player was in when they saved it, or null when the file has none
 * @param curve the curve
 */
public record SavedCurve(String world, @Nullable BlockVector3 origin, Curve curve) {
    /** The most characters, counted by code point, in the name of a saved curve. */
    public static final int MAX_NAME_LENGTH = 100;

    /**
     * Whether {@code name} can be the name of a saved curve: it is not empty, has at most {@link #MAX_NAME_LENGTH}
     * characters, and can be written in UTF-8, so it has no half of a surrogate pair without the other half.
     *
     * @param name the name
     * @return whether it can be used
     */
    public static boolean isValidName(String name) {
        if (name.isEmpty() || name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) return false;
        return StandardCharsets.UTF_8.newEncoder().canEncode(name);
    }

    /**
     * The curve in {@code world}, moved as far as {@code block} is from its origin, or not moved without an origin.
     *
     * @param world the ID of the world to put it into
     * @param block the block that takes the place of the origin
     * @return the curve there, or null for a type that this version does not know
     */
    public @Nullable PlacedCurve at(String world, BlockVector3 block) {
        if (!(curve instanceof BezierCurve bezier)) return null;
        if (origin == null) return new PlacedCurve(world, bezier);
        Vector3 offset = Vector3.at(block.x() - origin.x(), block.y() - origin.y(), block.z() - origin.z());
        return new PlacedCurve(world, bezier.move(offset));
    }

    /**
     * The curve in the world and at the place it was saved in.
     *
     * @return the curve there, or null for a type that this version does not know
     */
    public @Nullable PlacedCurve original() {
        return curve instanceof BezierCurve bezier ? new PlacedCurve(world, bezier) : null;
    }
}
