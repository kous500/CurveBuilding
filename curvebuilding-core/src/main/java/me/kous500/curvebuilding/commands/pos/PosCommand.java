package me.kous500.curvebuilding.commands.pos;

import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.util.Location;
import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.commands.IntegerArgument;
import me.kous500.curvebuilding.config.Config;
import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.message.Chat;
import me.kous500.curvebuilding.message.GameMessage;
import me.kous500.curvebuilding.message.Message;
import me.kous500.curvebuilding.player.PlayerData;
import me.kous500.curvebuilding.player.Players;

import java.util.UUID;

import static me.kous500.curvebuilding.commands.CommandArguments.read;
import static me.kous500.curvebuilding.message.Messages.getMessage;
import static me.kous500.curvebuilding.worldedit.WorldeditAdapter.adapt;
import static me.kous500.curvebuilding.worldedit.WorldeditAdapter.getWorldId;

/**
 * Runs {@code //bcpos} on every platform, and replies to the player.
 */
public final class PosCommand {
    /** The index of the x coordinate in the arguments of {@code set} and {@code insert}. */
    private static final int COORDINATES = 2;

    private PosCommand() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * Runs {@code //bcpos} with {@code args}, or shows the error of the first argument that cannot be used.
     *
     * @param player the player who ran the command
     * @param args the arguments of the command
     * @param config the config in use
     * @param players the data of the players, which this changes
     * @return whether the arguments could be used
     */
    public static boolean posCommand(Player player, String[] args, Config config, Players players) {
        try {
            PosSubcommand subcommand = read(args, 0, PosSubcommand::parse);
            int max = subcommand.arguments.max;
            if (max >= 0 && args.length > 1 + max) {
                throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(1 + max);
            }

            switch (subcommand) {
                case CLEARALL -> clearAll(player, players);
                case CLEAR -> clear(player, args, config, players);
                case SET -> set(player, args, config, players);
                case INSERT -> insert(player, args, config, players);
                case REMOVE -> remove(player, args, config, players);
                case SHIFT -> shift(player, args, players);
                case INFO -> info(player, args, players);
                case PRESET -> PresetCommand.run(player, args, config, players);
            }
            return true;
        } catch (ArgumentException e) {
            e.show(player, "bcpos", args);
            return false;
        }
    }

    /** Removes the curve of {@code player}. Without one, nothing is shown. */
    private static void clearAll(Player player, Players players) {
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        if (data.current() == null) return;

        players.set(id, data.withCurrent(null));
        Chat.info(player, Message.POS_CLEAR_ALL);
    }

    /** Clears the point or the handle in {@code args}. When the curve does not have the point, nothing is shown. */
    private static void clear(Player player, String[] args, Config config, Players players) throws ArgumentException {
        PosPoint point = read(args, 1, text -> PosPoint.parse(text, config.maxPosValue));
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        PlacedCurve current = data.current();
        if (current == null || !data.hasPoint(point.n())) return;

        BezierCurve cleared = current.curve().clear(point.n(), point.part());
        players.set(id, data.withCurrent(current.with(cleared)));
        Chat.info(player, Message.POS_CLEAR, posToString(point.n(), point.part()));
    }

    /** Sets the point or the handle in {@code args} to the position after it (see {@link #position}). */
    private static void set(Player player, String[] args, Config config, Players players) throws ArgumentException {
        PosPoint point = read(args, 1, text -> PosPoint.parse(text, config.maxPosValue));
        Vector3 position = position(player, args);
        UUID id = player.getUniqueId();
        String world = getWorldId(player.getWorld());
        players.set(id, players.get(id).withPoint(world, point.n(), point.part(), position));
        showSet(player, point.n(), point.part(), position);
    }

    /** Inserts a point before the point in {@code args}, at the position after it (see {@link #position}). */
    private static void insert(Player player, String[] args, Config config, Players players) throws ArgumentException {
        int n = read(args, 1, text -> PosPoint.parseNumber(text, config.maxPosValue));
        Vector3 position = position(player, args);
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        if (!data.hasPoint(n)) {
            Chat.error(player, Message.POS_NOT_EXIST, n);
            return;
        }

        players.set(id, data.withInserted(getWorldId(player.getWorld()), n, position));
        showSet(player, n, Part.POINT, position);
    }

    /** Removes the point in {@code args}, so that the points after it move up by one number. */
    private static void remove(Player player, String[] args, Config config, Players players) throws ArgumentException {
        int n = read(args, 1, text -> PosPoint.parseNumber(text, config.maxPosValue));
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        PlacedCurve current = data.current();
        if (current == null || !data.hasPoint(n)) {
            Chat.error(player, Message.POS_NOT_EXIST, n);
            return;
        }

        players.set(id, data.withCurrent(current.with(current.curve().remove(n))));
        Chat.info(player, Message.POS_REMOVE, n);
    }

    /**
     * Moves the curve of {@code player} by the length and the direction in {@code args}, or the way they look without
     * a direction. Without a curve, nothing is shown.
     */
    private static void shift(Player player, String[] args, Players players) throws ArgumentException {
        int length = read(args, 1, text -> IntegerArgument.parse(text, 0));
        Direction direction = args.length > 2 ? read(args, 2, Direction::parse) : Direction.ME;
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        PlacedCurve current = data.current();
        if (current == null) return;

        Location location = player.getLocation();
        Vector3 offset = direction.offset(length, location.getYaw(), location.getPitch());
        players.set(id, data.withCurrent(current.with(current.curve().move(offset))));
        Chat.info(player, Message.POS_SHIFT);
    }

    /**
     * Shows {@code player} the page in {@code args}, or else the first, of the details of their curve (see
     * {@link CurveDetails#infoLines}), or that they have none.
     */
    private static void info(Player player, String[] args, Players players) throws ArgumentException {
        int page = args.length > 1 ? read(args, 1, text -> IntegerArgument.parse(text, 1)) : 1;
        PlacedCurve current = players.get(player.getUniqueId()).current();
        if (current == null) {
            Chat.error(player, Message.POS_NO_CURVE);
            return;
        }
        CurveDetails.showInfo(player, getMessage(Message.POS_INFO_CURRENT), "//bcpos info %page%",
                CurveDetails.infoLines(current.world(), null, current.curve()), page);
    }

    private static void showSet(Player player, int n, Part part, Vector3 position) {
        Chat.info(player, Message.POS_SET, posToString(n, part), position);
    }

    /**
     * The position at the coordinates after the point, as in {@code set 2 x y z}, or where the player stands when there
     * are none.
     */
    private static Vector3 position(Player player, String[] args) throws ArgumentException {
        Location location = player.getLocation();
        Vector3 feet = adapt(location.toVector());
        if (args.length <= COORDINATES) return PosCoordinates.standing(feet);
        return PosCoordinates.parse(args, COORDINATES).position(feet, location.getYaw(), location.getPitch());
    }

    private static String posToString(int n, Part part) {
        return switch (part) {
            case F -> getMessage(Message.POS_NF, n);
            case B -> getMessage(Message.POS_NB, n);
            case POINT -> getMessage(Message.POS_N, n);
        };
    }
}
