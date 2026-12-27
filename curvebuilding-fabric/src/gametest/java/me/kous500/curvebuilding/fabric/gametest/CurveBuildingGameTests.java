package me.kous500.curvebuilding.fabric.gametest;

import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.platform.permission.ActorSelectorLimits;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.RegionSelector;
import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.commands.bc.BcArguments;
import me.kous500.curvebuilding.commands.bc.BcEdit;
import me.kous500.curvebuilding.commands.pos.PosCommand;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PosData;
import me.kous500.curvebuilding.curve.PosManager;
import me.kous500.curvebuilding.curve.SavedCurves;
import me.kous500.curvebuilding.fabric.CurveBuildingFabric;
import me.kous500.curvebuilding.fabric.compat.FabricCompat;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.storage.PlayerStore;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.8 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
*///?}

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;

import static net.minecraft.commands.arguments.coordinates.Vec3Argument.vec3;

/**
 * Tests on a real server with WorldEdit, run with runGameTest. Each test gets an empty 8x8x8 area, and positions in
 * the tests are relative to it. The curve tests call what {@code //bcpos} and {@code //bc} call, with a fake player.
 * Each test has a {@code //$ game_test} line before its annotation, so that Stonecutter writes the annotation of the
 * Minecraft version (see {@code curvebuilding-fabric/build.gradle}).
 */
public class CurveBuildingGameTests {
    private static final int SIZE = 8;

    //$ game_test
    @GameTest
    public void defaultFilesAreCopied(GameTestHelper helper) {
        // The files are copied from the mod jar at startup, also when a launcher starts the game (#64)
        Path folder = CurveBuildingFabric.DATA_FOLDER;
        for (String file : new String[]{"config.yml", "messages/en-US.yml", "messages/ja-JP.yml"}) {
            Path copy = folder.resolve(file);
            assertTrue(helper, Files.isRegularFile(copy), file + " was not copied to " + folder);
        }
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void commandsAreRegistered(GameTestHelper helper) {
        var root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();
        for (String command : new String[]{"/bc", "/bcpos", "curvebuilding"}) {
            assertTrue(helper, root.getChild(command) != null, "/" + command + " is not registered");
        }
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void commandsSuggestLikeBukkit(GameTestHelper helper) {
        assertSuggestions(helper, "//bcpos s", List.of("set", "shift"));
        assertSuggestions(helper, "//bcpos preset load -", List.of("-o"));
        // The name takes the rest of the input, so the option after it comes with the name
        assertSuggestions(helper, "//bcpos preset load road ", List.of("road -o"));
        assertSuggestions(helper, "//bcpos set 3", List.of("3b", "3f"));
        assertSuggestions(helper, "//bcpos insert ", List.of("1", "2", "3", "4", "5", "6", "7", "8", "9"));
        assertSuggestions(helper, "//bcpos shift 5 ", List.of());
        assertSuggestions(helper, "//bc -a", List.of("-ax", "-az"));

        // The length and a direction are filled in at once, and the result is a command that parses to the end
        String command = "//bcpos shift 5";
        Suggestion back = suggestions(helper, command).stream()
                .filter(suggestion -> suggestion.getText().equals("5 back")).findFirst().orElse(null);
        assertTrue(helper, back != null, "no \"5 back\" for " + command);
        String applied = back.apply(command);
        assertTrue(helper, applied.equals("//bcpos shift 5 back"), "\"5 back\" gave " + applied);
        boolean isParsed = !parse(helper, applied).getReader().canRead();
        assertTrue(helper, isParsed, applied + " does not parse");
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void commandsFromTheConsoleNeedAPlayer(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        for (String command : new String[]{"//bcpos clearall", "//bc"}) {
            CommandSyntaxException error = null;
            try {
                server.getCommands().getDispatcher().execute(parse(helper, command));
            } catch (CommandSyntaxException e) {
                error = e;
            }
            boolean needsPlayer = error != null && error.getType() == CommandSourceStack.ERROR_NOT_PLAYER;
            assertTrue(helper, needsPlayer, command + " from the console gave " + error);
        }
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void bcposRejectsArgumentsItDoesNotTake(GameTestHelper helper) {
        Player player = FabricCompat.adaptPlayer(newPlayer(helper));
        for (String[] args : new String[][]{{"set", "1", "extra"}, {"set", "3fx"}, {"insert", "1f"}}) {
            boolean isUsed = PosCommand.posCommand(player, args, CurveBuildingFabric.fabricConfig);
            assertTrue(helper, !isUsed, String.join(" ", args) + " was used");
        }
        assertTrue(helper, PosManager.get(player) == null, "a position was set");
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void commandsReadTheArgumentsAsTyped(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.run("//bcpos set 1", new BlockPos(1, 1, 3));
        curve.run("//bcpos set 2", new BlockPos(6, 1, 3));
        curve.run("//bc -a 0", new BlockPos(0, 1, 0));

        // The same curve as straightCurveCopiesTheSelection builds
        assertBlocks(helper, Blocks.STONE, List.of(
                new BlockPos(0, 1, 0),
                new BlockPos(1, 1, 3), new BlockPos(2, 1, 3), new BlockPos(3, 1, 3),
                new BlockPos(4, 1, 3), new BlockPos(5, 1, 3), new BlockPos(6, 1, 3)
        ));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void bcposSetsAtTheCoordinatesTyped(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        BlockPos first = helper.absolutePos(new BlockPos(2, 1, 3));
        // Written out in full, as Double.toString can use an exponent
        String x = BigDecimal.valueOf(first.getX() + 0.25).toPlainString();
        curve.run("//bcpos set 1 " + x + " " + first.getY() + " " + first.getZ(), new BlockPos(0, 1, 0));
        // The player stands in the middle of the block, so ~ counts from its center
        curve.run("//bcpos set 2 ~3 ~ ~", new BlockPos(1, 1, 5));
        curve.run("//bcpos insert 2 ~ ~1 ~", new BlockPos(4, 1, 4));

        assertPoint(helper, curve.player, 1, new Vec3(first.getX() + 0.25, first.getY(), first.getZ()), 0);
        assertPoint(helper, curve.player, 2, center(helper, new BlockPos(4, 2, 4)), 0);
        assertPoint(helper, curve.player, 3, center(helper, new BlockPos(4, 1, 5)), 0);
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void localCoordinatesAreThoseOfMinecraft(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        ServerPlayer serverPlayer = curve.serverPlayer;
        serverPlayer.setYRot(37);
        serverPlayer.setXRot(-20);
        curve.run("//bcpos set 1 ^1 ^2 ^5", new BlockPos(3, 1, 3));

        // Where Minecraft's own position argument puts the same coordinates, from half a block above the feet as
        // //bcpos counts. Some versions, such as 1.21.1, read its table of sines with float arithmetic, which can be
        // one step off.
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack()
                .withEntity(serverPlayer)
                .withPosition(serverPlayer.position().add(0, 0.5, 0))
                .withRotation(serverPlayer.getRotationVector());
        try {
            Vec3 expected = vec3(false).parse(new StringReader("^1 ^2 ^5")).getPosition(source);
            assertPoint(helper, curve.player, 1, expected, 0.01);
        } catch (CommandSyntaxException e) {
            fail(helper, "Minecraft cannot read the coordinates: " + e.getMessage());
        }
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void straightCurveCopiesTheSelection(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 3));
        curve.pos(2, Part.POINT, new BlockPos(6, 1, 3));
        curve.build();

        // The selection itself, then one block at each position from the start to the end
        assertBlocks(helper, Blocks.STONE, List.of(
                new BlockPos(0, 1, 0),
                new BlockPos(1, 1, 3), new BlockPos(2, 1, 3), new BlockPos(3, 1, 3),
                new BlockPos(4, 1, 3), new BlockPos(5, 1, 3), new BlockPos(6, 1, 3)
        ));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void bentCurveFollowsTheControlPoints(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 1));
        curve.pos(1, Part.B, new BlockPos(6, 1, 1));
        curve.pos(2, Part.POINT, new BlockPos(6, 1, 6));
        curve.pos(2, Part.F, new BlockPos(6, 1, 1));
        curve.build();

        // A quarter-circle-like arc from (1, 1, 1) to (6, 1, 6), bending towards the shared control point (6, 1, 1)
        assertBlocks(helper, Blocks.STONE, List.of(
                new BlockPos(0, 1, 0),
                new BlockPos(1, 1, 1), new BlockPos(2, 1, 1), new BlockPos(3, 1, 1), new BlockPos(4, 1, 1),
                new BlockPos(5, 1, 1), new BlockPos(5, 1, 2), new BlockPos(6, 1, 2), new BlockPos(6, 1, 3),
                new BlockPos(6, 1, 4), new BlockPos(6, 1, 5), new BlockPos(6, 1, 6)
        ));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void segmentBetweenPositionsAtTheSamePlaceIsSkipped(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 3));
        curve.pos(2, Part.POINT, new BlockPos(1, 1, 3));
        curve.pos(3, Part.POINT, new BlockPos(6, 1, 3));
        curve.build();

        // Nothing from position 1 to 2, then the same blocks as a straight curve from 2 to 3
        assertBlocks(helper, Blocks.STONE, List.of(
                new BlockPos(0, 1, 0),
                new BlockPos(1, 1, 3), new BlockPos(2, 1, 3), new BlockPos(3, 1, 3),
                new BlockPos(4, 1, 3), new BlockPos(5, 1, 3), new BlockPos(6, 1, 3)
        ));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void loopWithItsEndsAtTheSamePlaceIsBuilt(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 1));
        curve.pos(1, Part.B, new BlockPos(1, 1, 6));
        curve.pos(2, Part.POINT, new BlockPos(1, 1, 1));
        curve.pos(2, Part.F, new BlockPos(6, 1, 1));
        curve.build();

        // The loop goes out along the control points and back, so it places more than its two ends
        List<BlockPos> stone = blocks(helper, Blocks.STONE);
        boolean isLoop = stone.contains(new BlockPos(1, 1, 1)) && stone.size() > 4;
        assertTrue(helper, isLoop, "expected a loop from (1, 1, 1), found stone at " + stone);
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void curveLongerThanTheLimitIsNotBuilt(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 3));
        // Beyond curve.max-set-length (10000 by default)
        curve.pos(2, Part.POINT, new BlockPos(1 + 20000, 1, 3));
        curve.build();

        assertBlocks(helper, Blocks.STONE, List.of(new BlockPos(0, 1, 0)));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void builtCurveCanBeUndone(GameTestHelper helper) {
        Curve curve = new Curve(helper);
        curve.select(Blocks.STONE, new BlockPos(0, 1, 0));
        curve.pos(1, Part.POINT, new BlockPos(1, 1, 3));
        curve.pos(2, Part.POINT, new BlockPos(6, 1, 3));
        curve.build();
        curve.undo();

        assertBlocks(helper, Blocks.STONE, List.of(new BlockPos(0, 1, 0)));
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void curveIsKeptInTheFileOfThePlayer(GameTestHelper helper) {
        PlayerStore store = CurveBuildingFabric.playerStore();
        if (store == null) {
            fail(helper, "the curves of the players are not kept");
            return;
        }
        Curve curve = new Curve(helper);
        UUID uuid = curve.serverPlayer.getUUID();
        // A fake player does not join, so its curve is read as when a player joins
        store.load(uuid);
        curve.run("//bcpos set 1", new BlockPos(1, 1, 3));
        curve.run("//bcpos set 2", new BlockPos(6, 1, 3));
        PosData set = PosManager.get(curve.player);
        if (set == null) {
            fail(helper, "no curve was set");
            return;
        }
        NavigableMap<Integer, CurvePoint> points = set.points();

        assertTrue(helper, store.awaitWrites(Duration.ofSeconds(10)), "the file was not written in 10 seconds");
        Path file = helper.getLevel().getServer().getWorldPath(LevelResource.ROOT)
                .resolve("curvebuilding/players/" + uuid + ".json");
        assertTrue(helper, Files.isRegularFile(file), file + " was not written");

        store.unload(uuid);
        assertTrue(helper, PosManager.get(curve.player) == null, "the curve stayed after the player left");
        store.load(uuid);
        PosData read = PosManager.get(curve.player);
        store.unload(uuid);
        if (read == null) {
            fail(helper, "the curve was not read");
            return;
        }
        assertTrue(helper, read.isIn(curve.player.getWorld()), "the curve is not in its world");
        assertTrue(helper, read.points().equals(points), "read " + read.points() + ", set " + points);
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void reloadStartsOverFromTheFilesOfThePlayers(GameTestHelper helper) throws IOException {
        PlayerStore store = CurveBuildingFabric.playerStore();
        if (store == null) {
            fail(helper, "the curves of the players are not kept");
            return;
        }
        Curve curve = new Curve(helper);
        UUID uuid = curve.serverPlayer.getUUID();
        store.load(uuid);
        curve.run("//bcpos set 1", new BlockPos(1, 1, 3));
        PosData set = PosManager.get(curve.player);
        String world = set != null ? set.worldId() : null;
        assertTrue(helper, store.awaitWrites(Duration.ofSeconds(10)), "the file was not written in 10 seconds");
        if (world == null) {
            fail(helper, "no curve was set");
            return;
        }

        // The file as a server owner would change it by hand
        MinecraftServer server = helper.getLevel().getServer();
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("curvebuilding/players/" + uuid + ".json");
        Files.writeString(file, "{\"version\": 1, \"current\": {\"type\": \"bezier\", \"world\": "
                + new JsonPrimitive(world) + ", \"points\": {\"2\": {\"point\": [1.5, 2.5, 3.5]}}}}");
        try {
            server.getCommands().getDispatcher().execute("curvebuilding reload", server.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            fail(helper, "/curvebuilding reload failed: " + e.getMessage());
        }

        assertTrue(helper, PosManager.get(curve.player) == null, "the curve stayed after the reload");
        PlayerStore reloaded = CurveBuildingFabric.playerStore();
        if (reloaded == null || reloaded == store) {
            fail(helper, "the reload did not keep the curves in a new store");
            return;
        }
        // A fake player is not among the players who are on, so its file is read here, as when a player joins
        reloaded.load(uuid);
        PosData read = PosManager.get(curve.player);
        reloaded.unload(uuid);
        if (read == null) {
            fail(helper, "the curve in the file was not read");
            return;
        }
        NavigableMap<Integer, CurvePoint> expected = new TreeMap<>();
        expected.put(2, new CurvePoint(Vector3.at(1.5, 2.5, 3.5), null, null));
        assertTrue(helper, read.points().equals(expected), "read " + read.points() + " in place of " + expected);
        helper.succeed();
    }

    //$ game_test
    @GameTest
    public void savedCurveIsLoadedWhereThePlayerIs(GameTestHelper helper) {
        PlayerStore store = CurveBuildingFabric.playerStore();
        if (store == null) {
            fail(helper, "the curves of the players are not kept");
            return;
        }
        Curve curve = new Curve(helper);
        UUID uuid = curve.serverPlayer.getUUID();
        store.load(uuid);
        curve.run("//bcpos set 1", new BlockPos(1, 1, 3));
        curve.run("//bcpos set 2", new BlockPos(6, 1, 3));
        // Two spaces, which the name keeps in its quotes
        curve.run("//bcpos preset save \"red  bridge\"", new BlockPos(1, 1, 3));
        PosData set = PosManager.get(curve.player);
        assertTrue(helper, store.awaitWrites(Duration.ofSeconds(10)), "the file was not written in 10 seconds");
        store.unload(uuid);
        store.load(uuid);
        boolean isRead = SavedCurves.get(uuid).containsKey("red  bridge");

        curve.run("//bcpos preset load \"red  bridge\"", new BlockPos(4, 1, 5));
        PosData loaded = PosManager.get(curve.player);
        store.unload(uuid);
        assertTrue(helper, isRead, "the curve saved as \"red  bridge\" was not read from the file");
        if (set == null || loaded == null) {
            fail(helper, "no curve was set or loaded");
            return;
        }
        // Moved as far as the player moved from where they saved it
        NavigableMap<Integer, CurvePoint> expected = new TreeMap<>();
        set.points().forEach((n, point) -> expected.put(n, point.moved(Vector3.at(3, 0, 2))));
        assertTrue(helper, loaded.points().equals(expected), "loaded " + loaded.points() + " in place of " + expected);
        helper.succeed();
    }

    private static void assertBlocks(GameTestHelper helper, Block block, List<BlockPos> expected) {
        List<BlockPos> actual = blocks(helper, block);
        String message = "expected " + block + " at " + expected + ", found at " + actual;
        assertTrue(helper, actual.equals(expected), message);
    }

    /** The center of {@code block}, relative to the test. */
    private static Vec3 center(GameTestHelper helper, BlockPos block) {
        BlockPos absolute = helper.absolutePos(block);
        return new Vec3(absolute.getX() + 0.5, absolute.getY() + 0.5, absolute.getZ() + 0.5);
    }

    /** Checks that point {@code n} of the curve of {@code player} is at most {@code delta} from {@code expected}. */
    private static void assertPoint(GameTestHelper helper, Player player, int n, Vec3 expected, double delta) {
        PosData posData = PosManager.get(player);
        CurvePoint point = posData != null ? posData.points().get(n) : null;
        Vector3 position = point != null ? point.point() : null;
        boolean isThere = position != null && Math.abs(position.x() - expected.x()) <= delta
                && Math.abs(position.y() - expected.y()) <= delta && Math.abs(position.z() - expected.z()) <= delta;
        assertTrue(helper, isThere, "point " + n + " is at " + position + ", not at " + expected);
    }

    /**
     * Parses {@code command} as the server does for a player's chat input, skipping its first {@code /}, with the
     * permissions of the server console.
     */
    private static ParseResults<CommandSourceStack> parse(GameTestHelper helper, String command) {
        MinecraftServer server = helper.getLevel().getServer();
        StringReader reader = new StringReader(command);
        reader.skip();
        return server.getCommands().getDispatcher().parse(reader, server.createCommandSourceStack());
    }

    /** The suggestions the server sends back for {@code command} typed up to its end. */
    private static List<Suggestion> suggestions(GameTestHelper helper, String command) {
        MinecraftServer server = helper.getLevel().getServer();
        return server.getCommands().getDispatcher().getCompletionSuggestions(parse(helper, command)).join().getList();
    }

    private static void assertSuggestions(GameTestHelper helper, String command, List<String> expected) {
        List<String> found = suggestions(helper, command).stream().map(Suggestion::getText).toList();
        String message = "expected " + expected + " for " + command + ", found " + found;
        assertTrue(helper, found.equals(expected), message);
    }

    /** Every position in the test area with {@code block}, ordered by x, then y, then z. */
    private static List<BlockPos> blocks(GameTestHelper helper, Block block) {
        List<BlockPos> found = new ArrayList<>();
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (helper.getBlockState(pos).is(block)) found.add(pos);
                }
            }
        }
        return found;
    }

    // Minecraft 1.21.4 and older take the message of a failed check as text, 1.21.8 and later as a component
    private static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        //? if >=1.21.8 {
        helper.assertTrue(condition, Component.literal(message));
        //?} else {
        /*helper.assertTrue(condition, message);
        *///?}
    }

    private static void fail(GameTestHelper helper, String message) {
        //? if >=1.21.8 {
        helper.fail(Component.literal(message));
        //?} else {
        /*helper.fail(message);
        *///?}
    }

    /**
     * Returns a new fake player with a UUID of its own, so that what one test keeps for its player, such as the
     * curve positions, does not reach another test. {@link FakePlayer#get} reuses the player of the same profile.
     */
    private static ServerPlayer newPlayer(GameTestHelper helper) {
        return FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "test-player"));
    }

    /** Sets up and builds a curve for a new fake player, the way the commands do. */
    private static final class Curve {
        private final GameTestHelper helper;
        private final ServerPlayer serverPlayer;
        private final Player player;

        Curve(GameTestHelper helper) {
            this.helper = helper;
            this.serverPlayer = newPlayer(helper);
            this.player = FabricCompat.adaptPlayer(serverPlayer);
        }

        /** Places {@code block} at {@code pos} and selects it with WorldEdit, as //pos1 and //pos2 would. */
        void select(Block block, BlockPos pos) {
            helper.setBlock(pos, block);
            BlockPos absolute = helper.absolutePos(pos);
            BlockVector3 vector = BlockVector3.at(absolute.getX(), absolute.getY(), absolute.getZ());
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(player);
            RegionSelector selector = session.getRegionSelector(player.getWorld());
            selector.selectPrimary(vector, ActorSelectorLimits.forActor(player));
            selector.selectSecondary(vector, ActorSelectorLimits.forActor(player));
        }

        /** Sets {@code part} of curve position {@code n} where the player stands, as //bcpos does. */
        void pos(int n, Part part, BlockPos pos) {
            BlockPos absolute = helper.absolutePos(pos);
            serverPlayer.setPos(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5);
            PosManager.addPos(player, n, part);
        }

        /** Builds the curve, as //bc without arguments does. */
        void build(String... arguments) {
            try {
                BcEdit.build(
                        player,
                        BcArguments.parse(arguments),
                        CurveBuildingFabric.fabricConfig,
                        PosManager.get(player),
                        ignored -> { }
                );
            } catch (ArgumentException e) {
                fail(helper, "invalid arguments: " + String.join(" ", arguments));
            }
        }

        /** Runs {@code command}, such as {@code //bcpos set 1}, as the player standing at {@code pos}. */
        void run(String command, BlockPos pos) {
            BlockPos absolute = helper.absolutePos(pos);
            serverPlayer.setPos(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5);
            MinecraftServer server = helper.getLevel().getServer();
            CommandSourceStack source = server.createCommandSourceStack().withEntity(serverPlayer);
            try {
                // The first "/" is the one typed in the chat
                server.getCommands().getDispatcher().execute(command.substring(1), source);
            } catch (CommandSyntaxException e) {
                fail(helper, command + " failed: " + e.getMessage());
            }
        }

        /** Undoes the last change of the player, as //undo does. */
        void undo() {
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(player);
            assertTrue(helper, session.undo(null, player) != null, "nothing to undo");
        }
    }
}
