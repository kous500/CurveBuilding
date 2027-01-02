package me.kous500.curvebuilding.commands.pos;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.ClickEvent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import me.kous500.curvebuilding.config.Config;
import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.curve.UnknownCurve;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.player.PlayerStorage;
import me.kous500.curvebuilding.player.Players;
import me.kous500.curvebuilding.player.TestStorage;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import static me.kous500.curvebuilding.commands.pos.PosCommand.posCommand;
import static me.kous500.curvebuilding.commands.pos.TestPlayer.ID;
import static me.kous500.curvebuilding.commands.pos.TestPlayer.plainText;
import static me.kous500.curvebuilding.commands.pos.TestPlayer.world;
import static me.kous500.curvebuilding.math.VectorAssertions.assertVector;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code //bcpos preset} and {@code //bcpos info}. Each message is its key followed by its values (see
 * {@link TestPlayer#useMessageKeys}).
 */
class PresetCommandTest {
    @TempDir
    Path temp;

    private final TestPlayer tester = new TestPlayer();
    private final List<String> chat = tester.chat;
    private final List<Component> printed = tester.printed;
    private final Config config = new Config();
    private final TestStorage storage = new TestStorage();
    private final Players players = new Players(storage);

    @BeforeEach
    void setUp() throws IOException {
        TestPlayer.useMessageKeys(temp);
        config.maxPosValue = 100;
        config.maxSavedCurves = 1000;
        players.join(ID);
    }

    @AfterEach
    void tearDown() {
        TestPlayer.useNoMessages();
    }

    @Test
    void savedCurveKeepsTheBlockThePlayerIsIn() {
        run("set", "1", "100.5", "64.5", "-194.5");

        run("preset", "save", "\"red", "bridge\"");

        SavedCurve saved = saved("red bridge");
        assertEquals(BlockVector3.at(100, 64, -200), saved.origin());
        assertEquals("world", saved.world());
        assertEquals(curve().curve(), saved.curve());
        assertEquals("pos-saved red bridge", chat.getLast());
    }

    @Test
    void sameNameIsReplacedOnlyWithTheOption() {
        run("set", "1");
        run("preset", "save", "road");
        run("set", "1", "5", "70", "5");

        run("preset", "save", "road");
        assertEquals("pos-save-exists road", chat.getLast());
        assertVector(100.5, 64.5, -199.5, savedPoints("road").get(1).point());

        run("preset", "save", "-f", "road");
        assertVector(5, 70, 5, savedPoints("road").get(1).point());
    }

    @Test
    void saveNeedsACurveAndRoomAndAFileThatIsWritten() {
        run("preset", "save", "a");
        assertEquals("pos-no-curve", chat.getLast());

        run("set", "1");
        config.maxSavedCurves = 1;
        run("preset", "save", "a");
        run("preset", "save", "b");
        assertEquals("pos-save-limit 1", chat.getLast());
        run("preset", "save", "-f", "a");
        assertEquals("pos-saved a", chat.getLast());

        storage.files.put(ID, new PlayerStorage.Loaded(players.get(ID), false));
        players.join(ID);
        run("preset", "save", "-f", "a");
        assertEquals("pos-save-unavailable", chat.getLast());
        run("preset", "delete", "a");
        assertEquals("pos-save-unavailable", chat.getLast());
    }

    @Test
    void optionsAreUsedOnceBeforeOrAfterTheName() {
        assertFalse(run("preset", "save", "-x", "a"));
        assertFalse(run("preset", "load", "-f", "a"));
        assertFalse(run("preset", "delete", "-o", "a"));
        assertFalse(run("preset", "save", "-f", "-f", "a"));
        assertFalse(run("preset", "save", "-f", "a", "-f"));
        assertFalse(run("preset", "save", "-ff", "a"));
        assertFalse(run("preset", "save", "a", "b"));
        assertFalse(run("preset", "save", "a", "-x"));
        assertFalse(run("preset", "delete", "a", "-o"));
        assertTrue(run("preset", "save", "-f", "\"-f\""));
        assertTrue(run("preset", "save", "\"-f\"", "-f"));
    }

    @Test
    void optionAfterTheNameIsTheSameAsBeforeIt() {
        save("road", BlockVector3.at(100, 64, 200), Vector3.at(100.5, 64.5, 205.5));
        tester.feet = Vector3.at(0, 70, 0);
        run("set", "1");

        run("preset", "load", "road", "-o");
        assertVector(100.5, 64.5, 205.5, curve().curve().position(1, Part.POINT));
        run("preset", "load", "\"road\"", "-o");
        assertVector(100.5, 64.5, 205.5, curve().curve().position(1, Part.POINT));

        run("preset", "save", "road");
        assertEquals("pos-save-exists road", chat.getLast());
        run("preset", "save", "road", "-f");
        assertEquals("pos-saved road", chat.getLast());
    }

    @Test
    void loadMovesTheCurveAsFarAsThePlayerIsFromItsOrigin() {
        save("road", BlockVector3.at(100, 64, 200), Vector3.at(100.5, 64.5, 205.5));
        tester.feet = Vector3.at(0.25, 70, 0.75);

        run("preset", "load", "road");

        PlacedCurve curve = curve();
        assertEquals("world", curve.world());
        assertVector(0.5, 70.5, 5.5, curve.curve().position(1, Part.POINT));
        assertVector(2.5, 70.5, 5.5, curve.curve().position(1, Part.F));
        assertEquals("pos-loaded road", chat.getLast());
    }

    @Test
    void loadWithTheOptionOrWithoutAnOriginKeepsTheCoordinates() {
        save("road", BlockVector3.at(100, 64, 200), Vector3.at(100.5, 64.5, 205.5));
        put("old", new SavedCurve("world", null, BezierCurve.EMPTY.set(1, Part.POINT, Vector3.at(1, 2, 3))));
        tester.feet = Vector3.at(0, 70, 0);

        run("preset", "load", "-o", "road");
        assertVector(100.5, 64.5, 205.5, curve().curve().position(1, Part.POINT));
        run("preset", "load", "old");
        assertVector(1, 2, 3, curve().curve().position(1, Part.POINT));
        assertEquals("pos-loaded old", chat.getLast());
    }

    @Test
    void loadGoesIntoTheWorldThePlayerIsIn() {
        save("road", BlockVector3.at(0, 0, 0), Vector3.at(0.5, 64.5, 0.5));
        tester.world = world("world_nether");

        run("preset", "load", "road");

        assertEquals("world_nether", curve().world());
    }

    @Test
    void loadWithTheOptionGoesBackIntoTheWorldItWasSavedIn() {
        save("road", BlockVector3.at(0, 0, 0), Vector3.at(0.5, 64.5, 0.5));
        tester.world = world("world_nether");

        run("preset", "load", "-o", "road");

        assertEquals("world", curve().world());
        assertVector(0.5, 64.5, 0.5, curve().curve().position(1, Part.POINT));
        assertEquals("pos-loaded road", chat.getLast());
    }

    @Test
    void curveOfAnUnknownTypeIsNotLoaded() {
        put("arc", new SavedCurve("world", null, new UnknownCurve("arc", "{\"type\":\"arc\",\"world\":\"w\"}")));

        run("preset", "load", "arc");
        assertEquals("pos-load-unknown-type arc arc", chat.getLast());
        run("preset", "load", "none");
        assertEquals("pos-saved-not-found none", chat.getLast());
    }

    @Test
    void deleteRemovesTheCurve() {
        save("road", BlockVector3.at(0, 0, 0), Vector3.at(0.5, 64.5, 0.5));

        run("preset", "delete", "road");
        assertEquals(Map.of(), players.get(ID).saved());
        assertEquals("pos-deleted road", chat.getLast());
        run("preset", "delete", "road");
        assertEquals("pos-saved-not-found road", chat.getLast());
    }

    @Test
    void deleteWithTheOptionAsksFirstWithAButtonThatDeletes() {
        save("red bridge", BlockVector3.at(0, 0, 0), Vector3.at(0.5, 64.5, 0.5));

        run("preset", "delete", "\"red bridge\"", "-c");

        assertTrue(players.get(ID).saved().containsKey("red bridge"));
        assertEquals("pos-delete-confirm red bridge pos-delete-confirm-button", chat.getLast());
        TextComponent button = part(tester.lastInfo, "pos-delete-confirm-button");
        assertEquals(TextColor.DARK_RED, button.color());
        List<String> commands = new ArrayList<>();
        collectCommands(button, commands);
        assertEquals(List.of("//bcpos preset delete \"red bridge\""), commands);

        run("preset", "delete", "-c", "none");
        assertEquals("pos-saved-not-found none", chat.getLast());
    }

    @Test
    void infoShowsTheSavedCurveUnderItsNameWithEachPointOnItsOwnLine() {
        save("red bridge", BlockVector3.at(100, 64, 200), Vector3.at(0.5, 64.5, 0.5));
        NavigableMap<Integer, CurvePoint> points = new TreeMap<>(savedPoints("red bridge"));
        points.put(2, new CurvePoint(Vector3.at(10.5, 64.5, 0.5), null, null));
        points.put(3, CurvePoint.EMPTY);
        put("red bridge", new SavedCurve("world", BlockVector3.at(100, 64, 200), new BezierCurve(points)));

        run("preset", "info", "\"red bridge\"");

        Component box = printed.get(printed.size() - 2);
        String text = plainText(box);
        assertTrue(text.contains(" red bridge "), text);
        assertTrue(text.contains(String.join("\n",
                "pos-info-type bezier",
                "pos-info-world world",
                "pos-info-origin 100, 64, 200",
                "pos-info-length 10.0",
                "pos-info-points-title",
                "  1: (0.5, 64.5, 0.5)",
                "    f: (2.5, 64.5, 0.5)",
                "  2: (10.5, 64.5, 0.5)",
                "  3: pos-info-no-position")), text);
        // The text of each line in gray, and its value in white
        assertEquals(TextColor.GRAY, part(box, "pos-info-type ").color());
        assertEquals(TextColor.WHITE, part(box, "bezier").color());
        assertEquals(TextColor.GRAY, part(box, "    f: ").color());
        assertEquals(TextColor.WHITE, part(box, "(2.5, 64.5, 0.5)").color());

        // The buttons follow the box
        Component buttons = printed.getLast();
        assertEquals("pos-info-load-here pos-info-load-original pos-delete-button", plainText(buttons));
        List<String> commands = new ArrayList<>();
        collectCommands(buttons, commands);
        assertEquals(List.of("//bcpos preset load \"red bridge\"", "//bcpos preset load \"red bridge\" -o",
                "//bcpos preset delete \"red bridge\" -c"), commands);
        TextComponent delete = part(buttons, "pos-delete-button");
        assertEquals(TextColor.DARK_RED, delete.color());
        assertEquals("pos-link-hover", hoverText(delete));
    }

    @Test
    void infoShowsEveryPointInPagesOfFifteenLines() {
        put("long", longCurve());

        // The type, the world, the origin, the length and the heading take 5 lines, so the first page has 10 points
        run("preset", "info", "long");
        String first = plainText(printed.get(printed.size() - 2));
        assertTrue(first.contains("  10: (10.5, 64.5, 0.5)") && !first.contains("  11: "), first);
        List<String> commands = new ArrayList<>();
        collectCommands(printed.get(printed.size() - 2), commands);
        assertTrue(commands.contains("//bcpos preset info long 2"), String.valueOf(commands));

        run("preset", "info", "long", "2");
        String second = plainText(printed.get(printed.size() - 2));
        assertTrue(second.contains("  11: (11.5, 64.5, 0.5)") && second.contains("  20: (20.5, 64.5, 0.5)"), second);
        assertFalse(second.contains("pos-info-type "), second);

        assertFalse(run("preset", "info", "long", "x"));
        assertFalse(run("preset", "info", "long", "2", "3"));
    }

    @Test
    void infoShowsTheCurveAsItWasReadWithOnlyTheDeleteButtonForATypeThatCannotBeLoaded() {
        put("arc", new SavedCurve("w", null, new UnknownCurve("arc",
                "{\"type\":\"arc\",\"world\":\"w\",\"points\":{\"1\":{\"point\":[1.50,2e3,-0]}}}")));

        run("preset", "info", "arc");

        String text = plainText(printed.get(printed.size() - 2));
        assertTrue(text.contains(String.join("\n",
                "pos-info-type arc",
                "pos-info-world w",
                "pos-length-unknown",
                "pos-info-points {\"1\":{\"point\":[1.50,2e3,-0]}}")), text);
        List<String> commands = new ArrayList<>();
        collectCommands(printed.getLast(), commands);
        assertEquals(List.of("//bcpos preset delete arc -c"), commands);
    }

    @Test
    void infoDoesNotCutACharacterOfTwoHalvesInTwo() {
        // {"1":" is 6 characters, so the first half of the emoji is the last of the characters shown
        String points = "{\"1\":\"" + "a".repeat(CurveDetails.MAX_POINTS_SHOWN - 7) + "\uD83D\uDE00\"}";
        put("arc", new SavedCurve("w", null, new UnknownCurve("arc",
                "{\"type\":\"arc\",\"world\":\"w\",\"points\":" + points + "}")));

        run("preset", "info", "arc");

        String text = plainText(printed.get(printed.size() - 2));
        int start = text.indexOf("pos-info-points ");
        int end = text.indexOf('\n', start);
        String line = end < 0 ? text.substring(start) : text.substring(start, end);
        assertEquals("pos-info-points " + points.substring(0, CurveDetails.MAX_POINTS_SHOWN - 1) + "…", line);
    }

    @Test
    void infoShowsOnlyTheCurveOfThePlayer() {
        run("info");
        assertEquals("pos-no-curve", chat.getLast());
        assertFalse(run("info", "road"));
        assertFalse(run("preset", "info"));

        run("set", "1", "0.5", "64.5", "0.5");
        run("info");

        String text = plainText(printed.getLast());
        assertTrue(text.contains(" pos-info-current "), text);
        assertTrue(text.contains(String.join("\n",
                "pos-info-type bezier",
                "pos-info-world world",
                "pos-info-length 0.0",
                "pos-info-points-title",
                "  1: (0.5, 64.5, 0.5)")), text);
    }

    @Test
    void listCutsTheDetailsOffUnderThePointerAfterTheLinesOfAPageOfInfo() {
        put("long", longCurve());

        run("preset", "list");

        // The type, the world, the origin, the length and the heading take 5 lines, so 10 points are shown
        List<String> lines = hoverText(lineWith(printed.getLast(), "long")).lines().toList();
        assertEquals(CurveDetails.INFO_LINES_PER_PAGE + 1, lines.size());
        assertEquals("  10: (10.5, 64.5, 0.5)", lines.get(CurveDetails.INFO_LINES_PER_PAGE - 1));
        assertEquals("…", lines.getLast());
    }

    @Test
    void listHasButtonsThatLoadEachCurveAndShowItsDetails() {
        save("red bridge", BlockVector3.at(100, 64, 200), Vector3.at(0.5, 64.5, 0.5));
        put("arc", new SavedCurve("w", null, new UnknownCurve("arc", "{\"type\":\"arc\",\"world\":\"w\"}")));

        run("preset", "list");

        String text = plainText(printed.getLast());
        assertTrue(text.contains("pos-list-title 2"), text);
        assertTrue(text.contains("\npos-list-load pos-list-info pos-delete-button arc  arc  pos-length-unknown\n"),
                text);
        assertTrue(text.contains(
                "pos-list-load pos-list-info pos-delete-button red bridge  bezier  pos-list-length 0.0"), text);
        // The name apart from the type and the length
        assertEquals(TextColor.DARK_GREEN, part(printed.getLast(), "red bridge").color());
        assertEquals(TextColor.GRAY, part(printed.getLast(), "  bezier  pos-list-length 0.0").color());
        TextComponent button = part(printed.getLast(), "pos-list-load");
        assertEquals(TextColor.GOLD, button.color());
        assertEquals("pos-link-hover", hoverText(button));
        assertEquals(TextColor.DARK_RED, part(printed.getLast(), "pos-delete-button").color());
        List<String> commands = new ArrayList<>();
        collectCommands(printed.getLast(), commands);
        assertTrue(commands.containsAll(List.of(
                "//bcpos preset load arc", "//bcpos preset info arc", "//bcpos preset delete arc -c",
                "//bcpos preset load \"red bridge\"", "//bcpos preset info \"red bridge\"",
                "//bcpos preset delete \"red bridge\" -c")), String.valueOf(commands));
    }

    @Test
    void listShowsTheDetailsOfEachCurveUnderThePointerButNotOverTheButtons() {
        save("road", BlockVector3.at(100, 64, 200), Vector3.at(0.5, 64.5, 0.5));

        run("preset", "list");

        Component line = lineWith(printed.getLast(), "road");
        String details = hoverText(line);
        assertEquals(String.join("\n",
                "pos-info-type bezier",
                "pos-info-world world",
                "pos-info-origin 100, 64, 200",
                "pos-info-length 0.0",
                "pos-info-points-title",
                "  1: (0.5, 64.5, 0.5)",
                "    f: (2.5, 64.5, 0.5)"), details);
        assertTrue(!details.contains("road") && !details.contains("pos-info-load-here"), details);
    }

    @Test
    void presetNeedsOneOfItsSubcommands() {
        assertFalse(run("preset"));
        assertFalse(run("preset", "x", "road"));
        assertFalse(run("preset", "list", "1", "2"));
    }

    @Test
    void listWithoutSavedCurvesSaysSo() {
        run("preset", "list");
        assertEquals("pos-list-empty", chat.getLast());
        assertFalse(run("preset", "list", "0"));
    }

    private PlacedCurve curve() {
        PlacedCurve curve = players.get(ID).current();
        assertNotNull(curve);
        return curve;
    }

    private SavedCurve saved(String name) {
        SavedCurve curve = players.get(ID).saved().get(name);
        assertNotNull(curve);
        return curve;
    }

    private NavigableMap<Integer, CurvePoint> savedPoints(String name) {
        return assertInstanceOf(BezierCurve.class, saved(name).curve()).points();
    }

    private void put(String name, SavedCurve curve) {
        players.set(ID, players.get(ID).withSaved(name, curve));
    }

    private void save(String name, BlockVector3 origin, Vector3 point) {
        BezierCurve curve = BezierCurve.EMPTY.set(1, Part.POINT, point).set(1, Part.F, point.add(2, 0, 0));
        put(name, new SavedCurve("world", origin, curve));
    }

    /** A curve with 20 points, whose details take more than one page. */
    private static SavedCurve longCurve() {
        BezierCurve curve = BezierCurve.EMPTY;
        for (int n = 1; n <= 20; n++) {
            curve = curve.set(n, Part.POINT, Vector3.at(n + 0.5, 64.5, 0.5));
        }
        return new SavedCurve("world", BlockVector3.at(0, 0, 0), curve);
    }

    private boolean run(String... args) {
        return posCommand(tester.player, args, config, players);
    }

    /** The part of {@code component}, or of its children, that is the text {@code content}. */
    private static TextComponent part(Component component, String content) {
        TextComponent part = find(component, content);
        assertNotNull(part, content);
        return part;
    }

    private static @Nullable TextComponent find(Component component, String content) {
        if (component instanceof TextComponent text && text.content().equals(content)) return text;
        for (Component child : component.children()) {
            TextComponent found = find(child, content);
            if (found != null) return found;
        }
        return null;
    }

    /** The plain text that {@code component} shows under the pointer. */
    private static String hoverText(Component component) {
        HoverEvent hover = component.hoverEvent();
        assertNotNull(hover);
        return plainText(hover.value());
    }

    /** The part of {@code component} that holds the text {@code content} and has its own hover. */
    private static Component lineWith(Component component, String content) {
        if (component.hoverEvent() != null && plainText(component).contains(content)
                && !(component instanceof TextComponent text && text.content().equals(content))) {
            return component;
        }
        for (Component child : component.children()) {
            try {
                return lineWith(child, content);
            } catch (AssertionError e) {
                // Not in this child
            }
        }
        throw new AssertionError("No part with " + content + " and a hover");
    }

    private static void collectCommands(Component component, List<String> commands) {
        ClickEvent click = component.clickEvent();
        if (click != null && click.action() == ClickEvent.Action.RUN_COMMAND) commands.add(click.value());
        for (Component child : component.children()) {
            collectCommands(child, commands);
        }
    }
}
