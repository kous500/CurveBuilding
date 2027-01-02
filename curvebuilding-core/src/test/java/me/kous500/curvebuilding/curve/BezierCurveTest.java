package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.math.Vector3;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import static me.kous500.curvebuilding.math.VectorAssertions.assertVector;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BezierCurveTest {
    private BezierCurve curve = BezierCurve.EMPTY;

    private CurvePoint point(int n) {
        return curve.points().get(n);
    }

    private void setPoints(int count) {
        for (int n = 1; n <= count; n++) {
            curve = curve.set(n, Part.POINT, Vector3.at((n - 1) * 10, 0, 0));
        }
    }

    @Test
    void movingPointMovesItsHandles() {
        setPoints(2);
        curve = curve.set(2, Part.F, Vector3.at(8, 0, 0));

        curve = curve.set(2, Part.POINT, Vector3.at(10, 5, 0));

        assertVector(10, 5, 0, point(2).point());
        assertVector(8, 5, 0, point(2).f());
    }

    @Test
    void settingFMirrorsBWhenNextPointExists() {
        setPoints(3);

        curve = curve.set(2, Part.F, Vector3.at(7, 1, 0));

        assertVector(13, -1, 0, point(2).b());
    }

    @Test
    void settingBMirrorsFWhenPreviousPointExists() {
        setPoints(3);

        curve = curve.set(2, Part.B, Vector3.at(14, 0, 0));

        assertVector(6, 0, 0, point(2).f());
    }

    @Test
    void mirroringKeepsLengthOfExistingHandle() {
        setPoints(3);
        curve = curve.set(2, Part.B, Vector3.at(14, 0, 0));

        curve = curve.set(2, Part.F, Vector3.at(10, 3, 0));

        // b points away from f but keeps its distance of 4 from the point
        assertVector(10, -4, 0, point(2).b());
    }

    @Test
    void handleIsNotMirroredAtEndOfCurve() {
        setPoints(2);

        curve = curve.set(2, Part.F, Vector3.at(8, 2, 0));

        assertNull(point(2).b());
    }

    @Test
    void addingNextPointCompletesPreviousB() {
        setPoints(2);
        curve = curve.set(2, Part.F, Vector3.at(8, 2, 0));

        curve = curve.set(3, Part.POINT, Vector3.at(20, 0, 0));

        assertVector(12, -2, 0, point(2).b());
    }

    @Test
    void clearingPointClearsItsHandles() {
        setPoints(2);
        curve = curve.set(2, Part.F, Vector3.at(8, 0, 0));

        curve = curve.clear(2, Part.POINT);

        assertTrue(curve.contains(2));
        assertEquals(CurvePoint.EMPTY, point(2));
    }

    @Test
    void clearingHandleKeepsPoint() {
        setPoints(2);
        curve = curve.set(2, Part.F, Vector3.at(8, 0, 0));

        curve = curve.clear(2, Part.F);

        assertVector(10, 0, 0, point(2).point());
        assertNull(point(2).f());
    }

    @Test
    void clearingAPointThatIsNotThereChangesNothing() {
        setPoints(2);

        assertEquals(curve, curve.clear(3, Part.POINT));
    }

    @Test
    void insertShiftsLaterPoints() {
        setPoints(3);

        curve = curve.insert(2, Vector3.at(5, 5, 0));

        assertEquals(4, curve.points().size());
        assertVector(5, 5, 0, point(2).point());
        assertVector(10, 0, 0, point(3).point());
        assertVector(20, 0, 0, point(4).point());
    }

    @Test
    void removeShiftsLaterPoints() {
        setPoints(3);

        curve = curve.remove(2);

        assertEquals(2, curve.points().size());
        assertVector(0, 0, 0, point(1).point());
        assertVector(20, 0, 0, point(2).point());
        assertFalse(curve.contains(3));
    }

    @Test
    void moveMovesEverySetPosition() {
        setPoints(2);
        curve = curve.set(2, Part.F, Vector3.at(8, 0, 0));

        curve = curve.move(Vector3.at(0, 3, -1));

        assertVector(0, 3, -1, point(1).point());
        assertVector(10, 3, -1, point(2).point());
        assertVector(8, 3, -1, point(2).f());
        assertNull(point(2).b());
    }

    @Test
    void pointsReadBeforeAChangeStayAsTheyWere() {
        setPoints(2);
        NavigableMap<Integer, CurvePoint> before = curve.points();

        curve = curve.move(Vector3.at(0, 3, 0));
        curve = curve.remove(1);

        assertEquals(2, before.size());
        assertVector(10, 0, 0, before.get(2).point());
        assertThrows(UnsupportedOperationException.class, () -> before.put(3, CurvePoint.EMPTY));
    }

    @Test
    void pointsGivenToTheCurveAreCopied() {
        NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
        BezierCurve empty = new BezierCurve(points);

        points.put(1, CurvePoint.EMPTY);

        assertTrue(empty.isEmpty());
    }

    @Test
    void positionIsNullWhenItIsNotSet() {
        setPoints(1);

        assertEquals(Vector3.at(0, 0, 0), curve.position(1, Part.POINT));
        assertNull(curve.position(1, Part.B));
        assertNull(curve.position(2, Part.POINT));
    }

    @Test
    void lastPointHasTheHighestNumber() {
        assertFalse(curve.isLast(1));
        curve = curve.set(2, Part.POINT, Vector3.at(0, 0, 0)).set(5, Part.POINT, Vector3.at(1, 0, 0));

        assertFalse(curve.isLast(2));
        assertFalse(curve.isLast(4));
        assertTrue(curve.isLast(5));
    }

    @Test
    void lengthIsThatOfAllSegments() {
        assertEquals(0, curve.length());
        setPoints(1);
        assertEquals(0, curve.length());
        setPoints(3);
        assertEquals(20, curve.length(), 1e-9);
    }

    @Nested
    class Segments {
        private final Vector3 a = Vector3.at(0, 64, 0);
        private final Vector3 aBack = Vector3.at(0, 64, 3);
        private final Vector3 b = Vector3.at(10, 64, 0);
        private final Vector3 bFront = Vector3.at(10, 64, -3);
        private final Vector3 c = Vector3.at(20, 64, 0);

        private static BezierSegment straight(Vector3 from, Vector3 to) {
            return new BezierSegment(from, from, to, to);
        }

        @Test
        void connectsConsecutivePositionsThroughTheirHandles() {
            NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
            points.put(1, new CurvePoint(a, null, aBack));
            points.put(2, new CurvePoint(b, bFront, null));

            assertEquals(List.of(new BezierSegment(a, aBack, bFront, b)), new BezierCurve(points).segments());
        }

        @Test
        void missingHandlesFallBackToTheirPositions() {
            NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
            points.put(1, new CurvePoint(a, null, null));
            points.put(2, new CurvePoint(b, null, null));
            points.put(3, new CurvePoint(c, null, null));

            assertEquals(List.of(straight(a, b), straight(b, c)), new BezierCurve(points).segments());
        }

        @Test
        void stopsAtTheFirstMissingPosition() {
            NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
            points.put(1, new CurvePoint(a, null, null));
            points.put(2, new CurvePoint(b, null, null));
            points.put(4, new CurvePoint(c, null, null));
            points.put(5, new CurvePoint(a, null, null));

            assertEquals(1, new BezierCurve(points).segments().size());

            points.put(3, new CurvePoint(null, bFront, null));
            assertEquals(1, new BezierCurve(points).segments().size());
        }

        @Test
        void hasNoSegmentsWithoutTwoPositions() {
            NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
            assertTrue(new BezierCurve(points).segments().isEmpty());

            points.put(1, new CurvePoint(a, null, null));
            assertTrue(new BezierCurve(points).segments().isEmpty());

            points.remove(1);
            points.put(2, new CurvePoint(b, null, null));
            assertTrue(new BezierCurve(points).segments().isEmpty());
        }
    }
}
