package me.kous500.curvebuilding.curve;

import me.kous500.curvebuilding.math.BlockVector3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedCurvesTest {
    private static final UUID PLAYER = UUID.randomUUID();
    private static final StoredCurve CURVE = StoredCurve.bezier("world", BlockVector3.at(0, 0, 0), new TreeMap<>());

    @AfterEach
    void tearDown() {
        SavedCurves.clear();
    }

    @Test
    void namesAreNotEmptyNorTooLongAndHaveNoHalfOfASurrogatePair() {
        assertTrue(SavedCurves.isValidName("赤い 橋"));
        assertTrue(SavedCurves.isValidName("😀"));
        assertTrue(SavedCurves.isValidName("\u0000"));
        assertTrue(SavedCurves.isValidName("\uD83D\uDE00".repeat(SavedCurves.MAX_NAME_LENGTH)));
        assertFalse(SavedCurves.isValidName("a".repeat(SavedCurves.MAX_NAME_LENGTH + 1)));
        assertFalse(SavedCurves.isValidName(""));
        assertFalse(SavedCurves.isValidName("a\uD83D"));
        assertFalse(SavedCurves.isValidName("\uDE00a"));
    }

    @Test
    void curvesAreInTheOrderOfTheirNames() {
        SavedCurves.set(PLAYER, Map.of("b", CURVE, "a", CURVE, "B", CURVE), true);

        assertEquals(List.of("B", "a", "b"), List.copyOf(SavedCurves.get(PLAYER).keySet()));
    }

    @Test
    void changesAreToldToTheListener() {
        List<UUID> changed = new ArrayList<>();
        Consumer<UUID> listener = changed::add;
        SavedCurves.setChangeListener(listener);
        SavedCurves.set(PLAYER, Map.of(), true);

        SavedCurves.put(PLAYER, "a", CURVE);
        assertTrue(SavedCurves.remove(PLAYER, "a"));
        assertFalse(SavedCurves.remove(PLAYER, "a"));

        assertEquals(List.of(PLAYER, PLAYER), changed);
        SavedCurves.removeChangeListener(listener);
    }

    @Test
    void curvesThatCannotChangeAreNotChanged() {
        assertThrows(IllegalStateException.class, () -> SavedCurves.put(PLAYER, "a", CURVE));
        SavedCurves.set(PLAYER, Map.of("a", CURVE), false);
        assertThrows(IllegalStateException.class, () -> SavedCurves.remove(PLAYER, "a"));
        assertEquals(Map.of("a", CURVE), SavedCurves.get(PLAYER));
    }
}
