package me.kous500.curvebuilding.commands.bc;

import me.kous500.curvebuilding.curve.BezierSegment;
import me.kous500.curvebuilding.curve.CurvePoint;

import java.util.NavigableMap;

/** The length of a curve, as {@code //bc} measures it. */
public final class CurveLength {
    private CurveLength() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * The length of the curve through {@code points}, from point 1 to the point before the first one without a
     * position, measured as {@code //bc} measures it for a cross section of one column. A wider cross section splits
     * the curve into more pieces, which can measure it a tiny bit differently.
     *
     * @param points the points by their number
     * @return the length in blocks; 0 without two positions
     */
    public static double of(NavigableMap<Integer, CurvePoint> points) {
        CurvePieces pieces = new CurvePieces(0);
        double length = 0;
        for (BezierSegment segment : BezierSegment.through(points)) {
            length += pieces.along(segment).getLast().distance();
        }
        return length;
    }
}
