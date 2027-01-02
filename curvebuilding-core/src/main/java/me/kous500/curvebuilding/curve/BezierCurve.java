package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.math.Vector3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import static java.util.Objects.requireNonNullElse;

/**
 * The curve of {@code //bcpos}, through points and their handles. Each change gives a new curve, and this one stays as
 * it is.
 *
 * @param points the points by their number, from 1, in a map that is never changed
 */
public record BezierCurve(NavigableMap<Integer, CurvePoint> points) implements Curve {
    /** The type of these curves. */
    public static final String TYPE = "bezier";
    /** A curve without points. */
    public static final BezierCurve EMPTY = new BezierCurve(Collections.emptyNavigableMap());

    /**
     * A curve with {@code points}.
     *
     * @param points the points by their number, which this copies
     */
    public BezierCurve {
        points = Collections.unmodifiableNavigableMap(new TreeMap<>(points));
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Whether the curve has no points, not even one with nothing set.
     *
     * @return whether it has none
     */
    public boolean isEmpty() {
        return points.isEmpty();
    }

    /**
     * Whether point {@code n} is there, even with nothing set.
     *
     * @param n the point number
     * @return whether it is there
     */
    public boolean contains(int n) {
        return points.containsKey(n);
    }

    /**
     * The position of {@code part} of point {@code n}.
     *
     * @param n the point number
     * @param part the point or one of its handles
     * @return the position, or null when it is not set or there is no point {@code n}
     */
    public @Nullable Vector3 position(int n, Part part) {
        CurvePoint point = points.get(n);
        return point != null ? point.get(part) : null;
    }

    /**
     * Whether point {@code n} has the highest number.
     *
     * @param n the point number
     * @return whether it is the last point
     */
    public boolean isLast(int n) {
        return !points.isEmpty() && points.lastKey() == n;
    }

    /**
     * The segments through points 1, 2, ..., one for each two points in a row. The segment from point n - 1 to n goes
     * through handle b of n - 1 and handle f of n; a handle that is not set is at its point. Stops at the first point
     * that is not set.
     *
     * @return the segments in order, empty with fewer than two points
     */
    public List<BezierSegment> segments() {
        List<BezierSegment> segments = new ArrayList<>();
        CurvePoint first = points.get(1);
        if (first == null || first.point() == null) return segments;

        Vector3 before = first.point();
        Vector3 beforeHandle = requireNonNullElse(first.b(), before);
        for (int n = 2; n <= points.lastKey(); n++) {
            CurvePoint p = points.get(n);
            if (p == null || p.point() == null) break;

            Vector3 point = p.point();
            segments.add(new BezierSegment(before, beforeHandle, requireNonNullElse(p.f(), point), point));
            before = point;
            beforeHandle = requireNonNullElse(p.b(), point);
        }
        return segments;
    }

    /**
     * The length of the {@link #segments}, measured as {@code //bc} measures it for a cross section of one column. A
     * wider cross section splits the curve into more pieces, which can measure it a tiny bit differently.
     *
     * @return the length in blocks; 0 without a segment
     */
    public double length() {
        CurvePieces pieces = new CurvePieces(0);
        double length = 0;
        for (BezierSegment segment : segments()) {
            length += pieces.along(segment).getLast().distance();
        }
        return length;
    }

    /**
     * This curve with {@code part} of point {@code n} at {@code position}. Moving a point moves its handles with it.
     * Setting a handle of a point between two others points the other handle the opposite way, so that the curve goes
     * through smoothly; the same is done for the handle of the previous point when its next point is set.
     *
     * @param n the point number
     * @param part the part to set
     * @param position its position
     * @return the changed curve
     */
    public BezierCurve set(int n, Part part, Vector3 position) {
        NavigableMap<Integer, CurvePoint> next = new TreeMap<>(points);
        CurvePoint current = next.getOrDefault(n, CurvePoint.EMPTY);
        CurvePoint after = next.get(n + 1);
        CurvePoint before = next.get(n - 1);

        if (part == Part.POINT && current.point() != null) {
            current = current.moved(position.subtract(current.point()));
        }
        current = current.with(part, position);

        if (part == Part.F && hasPoint(after) && current.point() != null) {
            current = current.with(Part.B, opposite(current.point(), position, current.b()));
        } else if (part == Part.B && hasPoint(before) && current.point() != null) {
            current = current.with(Part.F, opposite(current.point(), position, current.f()));
        }
        next.put(n, current);

        boolean beforeHasOnlyF = before != null && before.f() != null && before.b() == null;
        if (part == Part.POINT && beforeHasOnlyF && before.point() != null) {
            next.put(n - 1, before.with(Part.B, opposite(before.point(), before.f(), null)));
        }
        return new BezierCurve(next);
    }

    /**
     * This curve with {@code part} of point {@code n} cleared. Clearing the point clears its handles too, and keeps
     * its number.
     *
     * @param n the point number
     * @param part the part to clear
     * @return the changed curve, or this one without a point {@code n}
     */
    public BezierCurve clear(int n, Part part) {
        CurvePoint current = points.get(n);
        if (current == null) return this;

        NavigableMap<Integer, CurvePoint> next = new TreeMap<>(points);
        next.put(n, part == Part.POINT ? CurvePoint.EMPTY : current.with(part, null));
        return new BezierCurve(next);
    }

    /**
     * This curve with a new point {@code n} at {@code position}: the points from {@code n} on get the next numbers,
     * and then the point is set as {@link #set} does.
     *
     * @param n the number of the new point
     * @param position its position
     * @return the changed curve
     */
    public BezierCurve insert(int n, Vector3 position) {
        NavigableMap<Integer, CurvePoint> next = new TreeMap<>();
        for (Map.Entry<Integer, CurvePoint> entry : points.entrySet()) {
            next.put(entry.getKey() < n ? entry.getKey() : entry.getKey() + 1, entry.getValue());
        }
        return new BezierCurve(next).set(n, Part.POINT, position);
    }

    /**
     * This curve without point {@code n}: the points after it get the numbers before.
     *
     * @param n the number of the point to remove
     * @return the changed curve
     */
    public BezierCurve remove(int n) {
        NavigableMap<Integer, CurvePoint> next = new TreeMap<>();
        for (Map.Entry<Integer, CurvePoint> entry : points.entrySet()) {
            if (entry.getKey() < n) {
                next.put(entry.getKey(), entry.getValue());
            } else if (entry.getKey() > n) {
                next.put(entry.getKey() - 1, entry.getValue());
            }
        }
        return new BezierCurve(next);
    }

    /**
     * This curve with every point and handle moved by {@code offset}.
     *
     * @param offset how far to move
     * @return the moved curve
     */
    public BezierCurve move(Vector3 offset) {
        NavigableMap<Integer, CurvePoint> next = new TreeMap<>();
        points.forEach((n, point) -> next.put(n, point.moved(offset)));
        return new BezierCurve(next);
    }

    private static boolean hasPoint(@Nullable CurvePoint point) {
        return point != null && point.point() != null;
    }

    /**
     * The handle opposite to {@code handle} around {@code point}: as far as {@code current}, the handle it replaces, or
     * as far as {@code handle} when there is none.
     */
    private static Vector3 opposite(Vector3 point, Vector3 handle, @Nullable Vector3 current) {
        Vector3 toHandle = handle.subtract(point);
        if (current == null) {
            return point.subtract(toHandle);
        }
        return point.add(toHandle.withLength(-point.distance(current)));
    }
}
