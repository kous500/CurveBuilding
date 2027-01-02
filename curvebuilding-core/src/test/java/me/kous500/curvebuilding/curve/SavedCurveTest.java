package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedCurveTest {
    private static final BezierCurve CURVE = BezierCurve.EMPTY.set(1, Part.POINT, Vector3.at(0.5, 64.5, 0.5));

    @Test
    void namesAreNotEmptyNorTooLongAndHaveNoHalfOfASurrogatePair() {
        assertTrue(SavedCurve.isValidName("赤い 橋"));
        assertTrue(SavedCurve.isValidName("😀"));
        assertTrue(SavedCurve.isValidName("\u0000"));
        assertTrue(SavedCurve.isValidName("\uD83D\uDE00".repeat(SavedCurve.MAX_NAME_LENGTH)));
        assertFalse(SavedCurve.isValidName("a".repeat(SavedCurve.MAX_NAME_LENGTH + 1)));
        assertFalse(SavedCurve.isValidName(""));
        assertFalse(SavedCurve.isValidName("a\uD83D"));
        assertFalse(SavedCurve.isValidName("\uDE00a"));
    }

    @Test
    void curveIsMovedAsFarAsTheBlockIsFromItsOrigin() {
        SavedCurve saved = new SavedCurve("world", BlockVector3.at(1, 64, 2), CURVE);

        PlacedCurve moved = new PlacedCurve("world_nether", CURVE.move(Vector3.at(9, 1, -4)));
        assertEquals(moved, saved.at("world_nether", BlockVector3.at(10, 65, -2)));
        assertEquals(new PlacedCurve("world", CURVE), saved.original());
    }

    @Test
    void curveWithoutAnOriginIsNotMoved() {
        SavedCurve saved = new SavedCurve("world", null, CURVE);

        assertEquals(new PlacedCurve("world_nether", CURVE), saved.at("world_nether", BlockVector3.at(10, 65, -2)));
    }

    @Test
    void curveOfAnUnknownTypeCannotBePlaced() {
        SavedCurve saved = new SavedCurve("world", null, new UnknownCurve("arc", "{}"));

        assertNull(saved.at("world", BlockVector3.at(0, 0, 0)));
        assertNull(saved.original());
    }
}
