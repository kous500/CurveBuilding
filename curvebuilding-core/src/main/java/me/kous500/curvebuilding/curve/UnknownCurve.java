package me.kous500.curvebuilding.curve;

/**
 * A curve of a type this version does not know, which is only kept, so that a version that knows it can use it.
 *
 * @param type the type of the curve
 * @param json the whole curve as it was read from the file, as JSON, with its type and its world
 */
public record UnknownCurve(String type, String json) implements Curve {
}
