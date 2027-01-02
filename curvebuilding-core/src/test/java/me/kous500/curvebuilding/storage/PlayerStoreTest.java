package me.kous500.curvebuilding.storage;

import me.kous500.curvebuilding.RecordingConsole;
import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.log.Console;
import me.kous500.curvebuilding.log.Log;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.player.PlayerData;
import me.kous500.curvebuilding.player.Players;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps the data of the players in their files, as {@link Players} uses the store. */
class PlayerStoreTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final UUID PLAYER = UUID.fromString("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0");

    @TempDir
    Path temp;

    private Path file;
    private ExecutorService writer;
    private Players players;
    private Console previousConsole;
    private RecordingConsole console;

    @BeforeEach
    void setUp() {
        previousConsole = Log.console();
        console = new RecordingConsole();
        Log.setConsole(console);
        file = temp.resolve("players/0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0.json");
        writer = Executors.newSingleThreadExecutor();
        players = new Players(new PlayerStore(temp, Clock.systemUTC(), writer));
    }

    @AfterEach
    void tearDown() {
        players.close();
        Log.setConsole(previousConsole);
    }

    @Test
    void changedCurveIsWrittenAndReadWhenThePlayerJoinsAgain() throws IOException {
        players.join(PLAYER);
        assertNull(players.get(PLAYER).current());

        change(curve(1));
        assertTrue(players.awaitWrites(TIMEOUT));
        assertTrue(Files.readString(file).contains("\"point\": [1.0, 2.0, 3.0]"));

        players.leave(PLAYER);
        assertNull(players.get(PLAYER).current());
        players.join(PLAYER);

        assertEquals(curve(1), players.get(PLAYER).current());
        assertEquals(List.of(), console.entries);
    }

    @Test
    void newestCurveIsWrittenLast() throws IOException {
        players.join(PLAYER);

        for (int x = 1; x <= 50; x++) {
            change(curve(x));
        }
        assertTrue(players.awaitWrites(TIMEOUT));

        assertTrue(Files.readString(file).contains("\"point\": [50.0, 2.0, 3.0]"));
    }

    @Test
    void playerWhoJoinsBeforeTheFileIsWrittenGetsTheNewestCurve() {
        CountDownLatch release = blockWriter();
        players.join(PLAYER);
        change(curve(1));
        players.leave(PLAYER);

        players.join(PLAYER);

        assertFalse(Files.exists(file));
        assertEquals(curve(1), players.get(PLAYER).current());
        release.countDown();
        assertTrue(players.awaitWrites(TIMEOUT));
        assertTrue(Files.exists(file));
    }

    @Test
    void removedCurveRemovesTheFile() {
        players.join(PLAYER);
        change(curve(1));
        assertTrue(players.awaitWrites(TIMEOUT));

        change(null);
        assertTrue(players.awaitWrites(TIMEOUT));

        assertFalse(Files.exists(file));
    }

    @Test
    void otherEntriesStayWhenTheCurveChanges() throws IOException {
        write("{\"version\": 1, \"note\": {\"a\": 1}}");
        players.join(PLAYER);

        change(curve(1));
        assertTrue(players.awaitWrites(TIMEOUT));
        change(null);
        assertTrue(players.awaitWrites(TIMEOUT));

        assertEquals("""
                {
                  "version": 1,
                  "note": {
                    "a": 1
                  }
                }
                """, Files.readString(file));
    }

    @Test
    void fileOfANewerVersionIsNotWritten() throws IOException {
        String text = "{\"version\": 2}";
        write(text);
        players.join(PLAYER);

        change(curve(1));
        change(null);
        assertTrue(players.awaitWrites(TIMEOUT));

        assertEquals(text, Files.readString(file));
    }

    @Test
    void curveOfAPlayerWhoIsNotLoadedIsNotWritten() {
        change(curve(1));
        assertTrue(players.awaitWrites(TIMEOUT));

        assertFalse(Files.exists(file));
    }

    @Test
    void changesAfterClosingAreNotWritten() {
        players.join(PLAYER);
        players.close();

        change(curve(1));

        assertFalse(Files.exists(file));
    }

    @Test
    void curveSavedAgainAfterAFailedWriteIsWritten() throws IOException {
        // A file in the place of the folder, so that nothing can be written into it
        Path folder = file.getParent();
        Files.createFile(folder);
        players.join(PLAYER);
        SavedCurve saved = new SavedCurve("world", null, BezierCurve.EMPTY);
        players.set(PLAYER, players.get(PLAYER).withSaved("a", saved));
        assertTrue(players.awaitWrites(TIMEOUT));
        assertEquals(1, console.entries.size());
        Files.delete(folder);

        players.set(PLAYER, players.get(PLAYER).withSaved("a", saved));
        assertTrue(players.awaitWrites(TIMEOUT));

        players.leave(PLAYER);
        players.join(PLAYER);
        assertEquals(Set.of("a"), players.get(PLAYER).saved().keySet());
    }

    @Test
    void storeWritesTheFilesWaitingWhenItCloses() {
        players.join(PLAYER);
        change(curve(1));

        players.close();

        assertTrue(Files.exists(file));
    }

    @Test
    void closeWaitsUntilTheFilesAreWritten() throws InterruptedException {
        CountDownLatch release = blockWriter();
        players.join(PLAYER);
        change(curve(1));

        Thread closing = new Thread(players::close);
        closing.start();
        closing.join(500);
        assertTrue(closing.isAlive(), "close returned before the file was written");
        assertFalse(Files.exists(file));

        release.countDown();
        closing.join(TIMEOUT.toMillis());
        assertFalse(closing.isAlive(), "close did not return after the file was written");
        assertTrue(Files.exists(file));
        assertEquals(List.of(), console.entries);
    }

    @Test
    void savedCurvesAreReadWhenThePlayerJoinsAndWrittenWhenTheyChange() throws IOException {
        write("{\"version\": 1, \"saved\": {\"a\": {\"type\": \"bezier\", \"world\": \"w\", \"points\": {}}}}");
        players.join(PLAYER);
        assertEquals(Set.of("a"), players.get(PLAYER).saved().keySet());
        assertTrue(players.canSave(PLAYER));

        SavedCurve saved = new SavedCurve("world", BlockVector3.at(1, 2, 3), curve(1).curve());
        players.set(PLAYER, players.get(PLAYER).withSaved("b", saved).withoutSaved("a"));
        assertTrue(players.awaitWrites(TIMEOUT));

        assertEquals("""
                {
                  "version": 1,
                  "saved": {
                    "b": {
                      "type": "bezier",
                      "world": "world",
                      "origin": [1, 2, 3],
                      "points": {
                        "1": {
                          "point": [1.0, 2.0, 3.0]
                        }
                      }
                    }
                  }
                }
                """, Files.readString(file));
        players.leave(PLAYER);
        assertEquals(PlayerData.EMPTY, players.get(PLAYER));
        players.join(PLAYER);
        assertEquals(Set.of("b"), players.get(PLAYER).saved().keySet());
    }

    @Test
    void curveOfATypeThisVersionDoesNotKnowStaysWhenTheSavedCurvesChange() throws IOException {
        write("""
                {"version": 1, "current": {"type": "arc", "world": "w", "radius": 1},
                 "saved": {"a": {"type": "bezier", "world": "w", "points": {}}}}
                """);
        players.join(PLAYER);
        assertNull(players.get(PLAYER).current());

        players.set(PLAYER, players.get(PLAYER).withoutSaved("a"));
        assertTrue(players.awaitWrites(TIMEOUT));

        assertEquals("""
                {
                  "version": 1,
                  "current": {
                    "type": "arc",
                    "world": "w",
                    "radius": 1
                  }
                }
                """, Files.readString(file));
    }

    @Test
    void curveKeepsItsOtherEntriesUntilItChanges() throws IOException {
        write("""
                {"version": 1, "current": {"type": "bezier", "world": "world", "note": 1, "points": {}}}
                """);
        players.join(PLAYER);

        SavedCurve saved = new SavedCurve("world", null, BezierCurve.EMPTY);
        players.set(PLAYER, players.get(PLAYER).withSaved("a", saved));
        assertTrue(players.awaitWrites(TIMEOUT));
        assertTrue(Files.readString(file).contains("\"note\": 1"));

        change(curve(1));
        assertTrue(players.awaitWrites(TIMEOUT));
        assertFalse(Files.readString(file).contains("\"note\": 1"));
    }

    @Test
    void savedCurvesStayWhenTheCurveChanges() throws IOException {
        write("{\"version\": 1, \"saved\": {\"a\": {\"type\": \"bezier\", \"world\": \"w\", \"points\": {}}}}");
        players.join(PLAYER);

        change(curve(1));
        change(null);
        assertTrue(players.awaitWrites(TIMEOUT));

        assertEquals("""
                {
                  "version": 1,
                  "saved": {
                    "a": {
                      "type": "bezier",
                      "world": "w",
                      "points": {}
                    }
                  }
                }
                """, Files.readString(file));
    }

    @Test
    void savedCurvesOfAFileThatIsNotWrittenCannotChange() throws IOException {
        write("{\"version\": 2}");

        players.join(PLAYER);

        assertFalse(players.canSave(PLAYER));
    }

    /** Keeps the writer busy, so that no file is written until the latch it returns is counted down. */
    private CountDownLatch blockWriter() {
        CountDownLatch release = new CountDownLatch(1);
        writer.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        return release;
    }

    /** Gives the player {@code curve} to work on. */
    private void change(@Nullable PlacedCurve curve) {
        players.set(PLAYER, players.get(PLAYER).withCurrent(curve));
    }

    private static PlacedCurve curve(int x) {
        return new PlacedCurve("world", BezierCurve.EMPTY.set(1, Part.POINT, Vector3.at(x, 2, 3)));
    }

    private void write(String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
