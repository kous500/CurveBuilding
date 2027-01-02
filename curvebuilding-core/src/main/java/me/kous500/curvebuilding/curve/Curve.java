package me.kous500.curvebuilding.curve;

/**
 * The shape of a curve, without the world it is in. Nothing here is changed after it is made, so it can be read on any
 * thread. A {@code switch} over the types without a {@code default} shows the places that a new type needs.
 */
public sealed interface Curve permits BezierCurve, UnknownCurve {
    /**
     * The type of the curve, as the files of the players name it.
     *
     * @return the type, such as {@link BezierCurve#TYPE}
     */
    String type();
}
