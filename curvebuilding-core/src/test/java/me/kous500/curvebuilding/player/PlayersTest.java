package me.kous500.curvebuilding.player;

import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayersTest {
    private static final UUID PLAYER = UUID.fromString("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0");
    private static final PlayerData WITH_POINT =
            PlayerData.EMPTY.withPoint("world", 1, Part.POINT, Vector3.at(1, 2, 3));
    private static final SavedCurve SAVED = new SavedCurve("world", null, BezierCurve.EMPTY);

    private final TestStorage storage = new TestStorage();
    private final Players players = new Players(storage);

    @Test
    void joiningReadsTheData() {
        storage.files.put(PLAYER, new PlayerStorage.Loaded(WITH_POINT, true));
        assertEquals(PlayerData.EMPTY, players.get(PLAYER));

        players.join(PLAYER);

        assertEquals(WITH_POINT, players.get(PLAYER));
        assertTrue(players.canSave(PLAYER));
        assertEquals(List.of(), storage.written);
    }

    @Test
    void dataIsWrittenEachTimeItIsSet() {
        players.join(PLAYER);

        players.set(PLAYER, WITH_POINT);
        players.set(PLAYER, WITH_POINT);
        players.set(PLAYER, WITH_POINT.withSaved("a", SAVED));

        assertEquals(List.of(WITH_POINT, WITH_POINT, WITH_POINT.withSaved("a", SAVED)), storage.written);
        assertEquals(WITH_POINT.withSaved("a", SAVED), players.get(PLAYER));
    }

    @Test
    void leavingRemovesTheDataFromHereOnly() {
        players.join(PLAYER);
        players.set(PLAYER, WITH_POINT);

        players.leave(PLAYER);

        assertEquals(PlayerData.EMPTY, players.get(PLAYER));
        assertFalse(players.canSave(PLAYER));
        assertEquals(List.of(PLAYER), storage.released);
        players.join(PLAYER);
        assertEquals(WITH_POINT, players.get(PLAYER));
    }

    @Test
    void playerWhoHasNotJoinedHasACurveThatIsNotWritten() {
        players.set(PLAYER, WITH_POINT);

        assertEquals(WITH_POINT, players.get(PLAYER));
        assertFalse(players.canSave(PLAYER));
        assertEquals(List.of(), storage.written);
    }

    @Test
    void savedCurvesThatCannotBeWrittenDoNotChange() {
        PlayerData data = PlayerData.EMPTY.withSaved("a", SAVED);
        storage.files.put(PLAYER, new PlayerStorage.Loaded(data, false));
        players.join(PLAYER);

        assertFalse(players.canSave(PLAYER));
        assertThrows(IllegalStateException.class, () -> players.set(PLAYER, data.withoutSaved("a")));
        assertEquals(data, players.get(PLAYER));

        PlayerData withPoint = data.withPoint("world", 1, Part.POINT, Vector3.at(1, 2, 3));
        players.set(PLAYER, withPoint);
        assertEquals(withPoint, players.get(PLAYER));
        assertEquals(List.of(), storage.written);
    }

    @Test
    void closingRemovesTheDataAndClosesTheStorage() {
        players.join(PLAYER);
        players.set(PLAYER, WITH_POINT);

        players.close();

        assertTrue(storage.isClosed);
        assertEquals(PlayerData.EMPTY, players.get(PLAYER));
        assertFalse(players.canSave(PLAYER));
        players.set(PLAYER, WITH_POINT);
        assertEquals(1, storage.written.size());
    }

    @Test
    void inMemoryThePlayersHaveACurveButCannotSaveIt() {
        Players inMemory = Players.inMemory();
        inMemory.join(PLAYER);

        inMemory.set(PLAYER, WITH_POINT);

        assertEquals(WITH_POINT, inMemory.get(PLAYER));
        assertFalse(inMemory.canSave(PLAYER));
        inMemory.leave(PLAYER);
        assertEquals(PlayerData.EMPTY, inMemory.get(PLAYER));
    }
}
