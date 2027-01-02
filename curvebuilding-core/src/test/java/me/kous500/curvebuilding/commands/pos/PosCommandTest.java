package me.kous500.curvebuilding.commands.pos;

import me.kous500.curvebuilding.config.Config;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.player.Players;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.NavigableMap;

import static me.kous500.curvebuilding.commands.pos.PosCommand.posCommand;
import static me.kous500.curvebuilding.commands.pos.TestPlayer.world;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What each subcommand of {@code //bcpos} does to the curve of the player, and what it says. */
class PosCommandTest {
    private static final Vector3 A = Vector3.at(0.5, 64.5, 0.5);
    private static final Vector3 B = Vector3.at(10.5, 64.5, 0.5);
    private static final Vector3 C = Vector3.at(20.5, 64.5, 0.5);
    private static final Vector3 NEW = Vector3.at(5.5, 70.5, 5.5);

    @TempDir
    Path temp;

    private final TestPlayer tester = new TestPlayer();
    private final Config config = new Config();
    private final Players players = Players.inMemory();

    @BeforeEach
    void setUp() throws IOException {
        TestPlayer.useMessageKeys(temp);
        config.maxPosValue = 100;
    }

    @AfterEach
    void tearDown() {
        TestPlayer.useNoMessages();
    }

    @Test
    void setStartsACurveWhereThePlayerStands() {
        tester.feet = Vector3.at(3.2, 64.9, -7.3);

        run("set", "2");

        assertEquals("world", curve().world());
        assertEquals(List.of(2), numbers());
        assertEquals(Vector3.at(3, 64.5, -7.5), position(2));
        assertEquals(List.of("pos-set pos-N 2 (3.0, 64.5, -7.5)"), tester.chat);
    }

    @Test
    void setAddsToTheCurveInTheSameWorld() {
        setPoints(A, B);

        set(3, C);
        run("set", "3f", "18.5", "66.5", "0.5");

        assertEquals(List.of(A, B, C), positions());
        assertEquals(Vector3.at(18.5, 66.5, 0.5), points().get(3).f());
        assertEquals("pos-set pos-Nf 3 (18.5, 66.5, 0.5)", tester.chat.getLast());
    }

    @Test
    void setMovesTheHandlesWithTheirPoint() {
        setPoints(A, B);
        run("set", "2f", "8.5", "64.5", "0.5");

        run("set", "2", "10.5", "74.5", "0.5");

        assertEquals(Vector3.at(8.5, 74.5, 0.5), points().get(2).f());
    }

    @Test
    void setInAnotherWorldStartsANewCurve() {
        setPoints(A, B, C);
        tester.world = world("world_nether");

        set(2, NEW);

        assertEquals("world_nether", curve().world());
        assertEquals(List.of(2), numbers());
        assertEquals(NEW, position(2));
    }

    @Test
    void insertPutsThePointBeforeTheOneWithItsNumber() {
        setPoints(A, B, C);

        insert(2);

        assertEquals(List.of(A, NEW, B, C), positions());
        assertEquals(List.of("pos-set pos-N 2 (5.5, 70.5, 5.5)"), tester.chat);
    }

    @Test
    void insertedPointCompletesTheHandlesOfThePointBefore() {
        setPoints(A, B);
        run("set", "2f", "8.5", "64.5", "0.5");
        set(3, C);
        run("clear", "2b");

        insert(3);

        assertEquals(Vector3.at(12.5, 64.5, 0.5), points().get(2).b());
    }

    @Test
    void insertNeedsAPointWithTheNumber() {
        insert(1);
        assertNoCurve();
        assertEquals(List.of("pos-not-exist 1"), tester.chat);

        setPoints(A, B);
        insert(3);
        assertEquals(List.of(A, B), positions());
        assertEquals(List.of("pos-not-exist 3"), tester.chat);
    }

    @Test
    void insertInAnotherWorldLeavesOnlyTheNewPoint() {
        setPoints(A, B, C);
        tester.world = world("world_nether");

        insert(4);
        assertEquals("world", curve().world());
        assertEquals(List.of(A, B, C), positions());

        insert(2);
        assertEquals("world_nether", curve().world());
        assertEquals(List.of(2), numbers());
        assertEquals(NEW, position(2));
    }

    @Test
    void removeGivesTheLaterPointsTheNumbersBefore() {
        setPoints(A, B, C);

        run("remove", "2");
        assertEquals(List.of(A, C), positions());
        assertEquals(List.of(1, 2), numbers());
        assertEquals("pos-remove 2", tester.chat.getLast());

        run("remove", "3");
        assertEquals(List.of(A, C), positions());
        assertEquals("pos-not-exist 3", tester.chat.getLast());
    }

    @Test
    void removingTheOnlyPointLeavesACurveWithoutPoints() {
        setPoints(A);

        run("remove", "1");

        assertEquals("world", curve().world());
        assertEquals(List.of(), numbers());
        run("clearall");
        assertEquals("pos-clear-all", tester.chat.getLast());
    }

    @Test
    void removeWithoutACurveSaysThatThePointDoesNotExist() {
        run("remove", "1");

        assertNoCurve();
        assertEquals(List.of("pos-not-exist 1"), tester.chat);
    }

    @Test
    void clearKeepsTheNumberOfThePoint() {
        setPoints(A, B);
        run("set", "2f", "8.5", "64.5", "0.5");
        tester.chat.clear();

        run("clear", "2f");
        assertEquals(new CurvePoint(B, null, null), points().get(2));
        run("set", "2f", "8.5", "64.5", "0.5");
        run("clear", "2");
        assertEquals(CurvePoint.EMPTY, points().get(2));
        // The point is still there, so clearing it once more says the same
        run("clear", "2");

        assertEquals(List.of("pos-clear pos-Nf 2", "pos-set pos-Nf 2 (8.5, 64.5, 0.5)", "pos-clear pos-N 2",
                "pos-clear pos-N 2"), tester.chat);
    }

    @Test
    void clearOfAPointThatIsNotThereSaysNothing() {
        assertTrue(run("clear", "1"));
        assertNoCurve();

        setPoints(A);
        assertTrue(run("clear", "2"));
        assertEquals(List.of(A), positions());
        assertEquals(List.of(), tester.chat);
    }

    @Test
    void clearAllRemovesTheCurve() {
        setPoints(A, B);

        run("clearall");
        assertNoCurve();
        assertEquals(List.of("pos-clear-all"), tester.chat);

        assertTrue(run("clearall"));
        assertEquals(List.of("pos-clear-all"), tester.chat);
    }

    @Test
    void shiftMovesEveryPointAndHandle() {
        assertTrue(run("shift", "5", "east"));
        assertNoCurve();
        assertEquals(List.of(), tester.chat);

        setPoints(A, B);
        run("set", "2f", "8.5", "64.5", "0.5");
        run("shift", "5", "east");

        assertEquals(List.of(A.add(5, 0, 0), B.add(5, 0, 0)), positions());
        assertEquals(Vector3.at(13.5, 64.5, 0.5), points().get(2).f());
        assertEquals("pos-shift", tester.chat.getLast());
    }

    @Test
    void curveInAnotherWorldIsChangedWhereItIs() {
        setPoints(A, B, C);
        tester.world = world("world_nether");

        run("shift", "5", "east");
        run("remove", "2");
        run("clear", "2");

        assertEquals("world", curve().world());
        assertEquals(List.of(1, 2), numbers());
        assertEquals(A.add(5, 0, 0), position(1));
        assertNull(position(2));
        run("clearall");
        assertNoCurve();
    }

    @Test
    void argumentsThatCannotBeUsedChangeNothing() {
        setPoints(A);

        assertFalse(run("set", "2", "x", "64", "0"));
        assertFalse(run("insert", "1", "x", "64", "0"));
        assertFalse(run("remove", "x"));
        assertFalse(run("clearall", "1"));

        assertEquals(List.of(A), positions());
    }

    private boolean run(String... args) {
        return posCommand(tester.player, args, config, players);
    }

    /** Sets the points from 1 to {@code positions}, and forgets what was said. */
    private void setPoints(Vector3... positions) {
        for (int i = 0; i < positions.length; i++) {
            set(i + 1, positions[i]);
        }
        tester.chat.clear();
    }

    private void set(int n, Vector3 position) {
        assertTrue(runAt("set", n, position));
    }

    /** Inserts {@link #NEW} as point {@code n}. */
    private void insert(int n) {
        assertTrue(runAt("insert", n, NEW));
    }

    private boolean runAt(String subcommand, int n, Vector3 position) {
        return run(subcommand, String.valueOf(n), String.valueOf(position.x()), String.valueOf(position.y()),
                String.valueOf(position.z()));
    }

    private void assertNoCurve() {
        assertNull(players.get(TestPlayer.ID).current());
    }

    private PlacedCurve curve() {
        PlacedCurve curve = players.get(TestPlayer.ID).current();
        assertNotNull(curve);
        return curve;
    }

    private NavigableMap<Integer, CurvePoint> points() {
        return curve().curve().points();
    }

    private List<Integer> numbers() {
        return List.copyOf(points().keySet());
    }

    private Vector3 position(int n) {
        return points().get(n).point();
    }

    private List<Vector3> positions() {
        return points().values().stream().map(CurvePoint::point).toList();
    }
}
