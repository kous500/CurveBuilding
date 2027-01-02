package me.kous500.curvebuilding.player;

import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDataTest {
    private static final Vector3 A = Vector3.at(1, 2, 3);
    private static final Vector3 B = Vector3.at(4, 5, 6);
    private static final SavedCurve SAVED = new SavedCurve("world", null, BezierCurve.EMPTY);

    @Test
    void pointIsAddedToTheCurveInItsWorld() {
        PlayerData data = PlayerData.EMPTY.withPoint("world", 1, Part.POINT, A).withPoint("world", 2, Part.POINT, B);

        BezierCurve curve = BezierCurve.EMPTY.set(1, Part.POINT, A).set(2, Part.POINT, B);
        assertEquals(new PlacedCurve("world", curve), data.current());
        assertTrue(data.hasPoint(2));
        assertFalse(data.hasPoint(3));
        assertFalse(PlayerData.EMPTY.hasPoint(1));
    }

    @Test
    void pointInAnotherWorldStartsANewCurve() {
        PlayerData data = PlayerData.EMPTY.withPoint("world", 1, Part.POINT, A).withPoint("world", 2, Part.POINT, B);

        PlacedCurve expected = new PlacedCurve("world_nether", BezierCurve.EMPTY.set(2, Part.POINT, A));
        assertEquals(expected, data.withPoint("world_nether", 2, Part.POINT, A).current());
        assertEquals(expected, data.withInserted("world_nether", 2, A).current());
    }

    @Test
    void curveIsGivenOnlyInItsWorld() {
        PlayerData data = PlayerData.EMPTY.withPoint("world", 1, Part.POINT, A);

        assertEquals(BezierCurve.EMPTY.set(1, Part.POINT, A), data.curveIn("world"));
        assertEquals(BezierCurve.EMPTY, data.curveIn("world_nether"));
        assertEquals(BezierCurve.EMPTY, PlayerData.EMPTY.curveIn("world"));
    }

    @Test
    void savedCurvesStayWhenTheCurveChanges() {
        PlayerData data = PlayerData.EMPTY.withSaved("a", SAVED);

        assertEquals(Map.of("a", SAVED), data.withPoint("world", 1, Part.POINT, A).withCurrent(null).saved());
    }

    @Test
    void savedCurvesAreInTheOrderOfTheirNames() {
        PlayerData data = PlayerData.EMPTY.withSaved("b", SAVED).withSaved("a", SAVED).withSaved("B", SAVED);

        assertEquals(List.of("B", "a", "b"), List.copyOf(data.saved().keySet()));
        assertEquals(List.of("B", "b"), List.copyOf(data.withoutSaved("a").saved().keySet()));
        assertEquals(data, data.withoutSaved("c"));
    }

    @Test
    void curveIsNotSavedAsANameThatCannotBeUsed() {
        assertThrows(IllegalArgumentException.class, () -> PlayerData.EMPTY.withSaved("", SAVED));
    }

    @Test
    void savedCurvesCannotBeChangedInPlace() {
        assertThrows(UnsupportedOperationException.class, () -> PlayerData.EMPTY.saved().put("a", SAVED));
    }
}
