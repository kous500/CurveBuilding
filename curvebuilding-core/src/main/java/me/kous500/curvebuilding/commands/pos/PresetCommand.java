package me.kous500.curvebuilding.commands.pos;

import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.commands.IntegerArgument;
import me.kous500.curvebuilding.commands.ShownLength;
import me.kous500.curvebuilding.config.Config;
import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.curve.UnknownCurve;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.message.Chat;
import me.kous500.curvebuilding.message.GameMessage;
import me.kous500.curvebuilding.message.Message;
import me.kous500.curvebuilding.player.PlayerData;
import me.kous500.curvebuilding.player.Players;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.UUID;

import static me.kous500.curvebuilding.commands.CommandArguments.read;
import static me.kous500.curvebuilding.commands.pos.CurveDetails.button;
import static me.kous500.curvebuilding.message.Messages.getMessage;
import static me.kous500.curvebuilding.worldedit.WorldeditAdapter.adapt;
import static me.kous500.curvebuilding.worldedit.WorldeditAdapter.getWorldId;

/**
 * Runs {@code //bcpos preset}, for the curves a player saves by name ({@link PlayerData#saved()}), with its
 * subcommands in {@link PresetSubcommand}. Names are shown as text without quotes (see {@link CurveName#shown}), and
 * put in the commands of the buttons as they are to be typed (see {@link CurveName#typed}).
 */
final class PresetCommand {
    /** The index in the arguments of {@code //bcpos} of the first argument after the subcommand of {@code preset}. */
    private static final int FIRST = 2;
    /** The command that the page buttons of {@code list} run, with {@code %page%} for the page. */
    private static final String LIST_PAGE = "//bcpos preset list %page%";

    private PresetCommand() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * The name typed after the subcommand.
     *
     * @param name the name
     * @param option whether the option of the subcommand was typed before it
     */
    private record Named(String name, boolean option) {
    }

    /**
     * Runs {@code //bcpos preset} with {@code args}, the arguments of {@code //bcpos}: the {@link PresetSubcommand} in
     * {@code args[1]}, then its arguments.
     */
    static void run(Player player, String[] args, Config config, Players players) throws ArgumentException {
        PresetSubcommand subcommand = read(args, 1, PresetSubcommand::parse);
        switch (subcommand) {
            case SAVE -> save(player, args, config, players);
            case LOAD -> load(player, args, players);
            case DELETE -> delete(player, args, players);
            case LIST -> list(player, args, players);
            case INFO -> info(player, args, players);
        }
    }

    /**
     * Saves the curve of {@code player} as the name in {@code args}, with the block they are in as its origin.
     * {@code -f} replaces a curve saved as that name before.
     */
    private static void save(Player player, String[] args, Config config, Players players) throws ArgumentException {
        Named named = named(PresetSubcommand.SAVE, args);
        String shown = CurveName.shown(named.name());
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        PlacedCurve current = data.current();
        if (current == null) {
            Chat.error(player, Message.POS_NO_CURVE);
            return;
        }
        if (!players.canSave(id)) {
            Chat.error(player, Message.POS_SAVE_UNAVAILABLE);
            return;
        }
        boolean replaces = data.saved().containsKey(named.name());
        if (replaces && !named.option()) {
            Chat.error(player, Message.POS_SAVE_EXISTS, shown);
            return;
        }
        if (!replaces && config.maxSavedCurves >= 0 && data.saved().size() >= config.maxSavedCurves) {
            Chat.error(player, Message.POS_SAVE_LIMIT, config.maxSavedCurves);
            return;
        }

        SavedCurve saved = new SavedCurve(current.world(), block(player), current.curve());
        players.set(id, data.withSaved(named.name(), saved));
        Chat.info(player, Message.POS_SAVED, shown);
    }

    /**
     * Gives {@code player} the curve saved as the name in {@code args}, in place of their curve. It goes into the world
     * they are in, moved as far as the block they are in is from its origin, or not moved without an origin. With
     * {@code -o}, it goes back into the world it was saved in, where it was saved.
     */
    private static void load(Player player, String[] args, Players players) throws ArgumentException {
        Named named = named(PresetSubcommand.LOAD, args);
        String shown = CurveName.shown(named.name());
        SavedCurve saved = find(player, named.name(), players);
        if (saved == null) return;
        PlacedCurve loaded = named.option()
                ? saved.original()
                : saved.at(getWorldId(player.getWorld()), block(player));
        if (loaded == null) {
            Chat.error(player, Message.POS_LOAD_UNKNOWN_TYPE, shown, saved.curve().type());
            return;
        }

        UUID id = player.getUniqueId();
        players.set(id, players.get(id).withCurrent(loaded));
        Chat.info(player, Message.POS_LOADED, shown);
    }

    /**
     * Removes the curve saved as the name in {@code args}. With {@code -c}, it is not removed yet: {@code player} is
     * asked first, with a button that removes it.
     */
    private static void delete(Player player, String[] args, Players players) throws ArgumentException {
        Named named = named(PresetSubcommand.DELETE, args);
        String name = named.name();
        UUID id = player.getUniqueId();
        PlayerData data = players.get(id);
        if (!players.canSave(id)) {
            Chat.error(player, Message.POS_SAVE_UNAVAILABLE);
        } else if (!data.saved().containsKey(name)) {
            Chat.error(player, Message.POS_SAVED_NOT_FOUND, CurveName.shown(name));
        } else if (named.option()) {
            player.printInfo(TextComponent.builder()
                    .append(getMessage(Message.POS_DELETE_CONFIRM, CurveName.shown(name)))
                    .append(TextComponent.space())
                    .append(button(Message.POS_DELETE_CONFIRM_BUTTON, TextColor.DARK_RED,
                            "//bcpos preset delete " + CurveName.typed(name)))
                    .build());
        } else {
            players.set(id, data.withoutSaved(name));
            Chat.info(player, Message.POS_DELETED, CurveName.shown(name));
        }
    }

    /**
     * Shows the page in {@code args}, or the first, of the saved curves in the order of their names, with buttons that
     * load each, show its details and delete it (see {@link #line}).
     */
    private static void list(Player player, String[] args, Players players) throws ArgumentException {
        if (args.length > FIRST + 1) throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(FIRST + 1);
        int page = args.length > FIRST ? read(args, FIRST, text -> IntegerArgument.parse(text, 1)) : 1;
        NavigableMap<String, SavedCurve> saved = players.get(player.getUniqueId()).saved();
        if (saved.isEmpty()) {
            Chat.info(player, Message.POS_LIST_EMPTY);
            return;
        }

        // Only the lines of the page shown are made, as each measures the length of its curve
        List<Map.Entry<String, SavedCurve>> curves = new ArrayList<>(saved.entrySet());
        CurveDetails.showPage(player, CurveDetails.pages(getMessage(Message.POS_LIST_TITLE, saved.size()), LIST_PAGE,
                curves.size(), number -> line(curves.get(number).getKey(), curves.get(number).getValue()), 0), page);
    }

    /**
     * Shows the page after the name in {@code args}, or the first, of the details of the curve saved as that name (see
     * {@link CurveDetails#infoLines}), under its name, then buttons that load it here and where it was saved, unless
     * this version cannot load it, and one that deletes it after asking.
     */
    private static void info(Player player, String[] args, Players players) throws ArgumentException {
        CurveName.Parsed parsed = CurveName.parse(args, FIRST);
        int page = 1;
        boolean hasPage = false;
        for (int i = parsed.end(); i < args.length; i++) {
            if (args[i].isEmpty()) continue;
            if (hasPage) throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(i);
            page = read(args, i, text -> IntegerArgument.parse(text, 1));
            hasPage = true;
        }
        String name = parsed.name();
        SavedCurve saved = find(player, name, players);
        if (saved == null) return;

        String typed = CurveName.typed(name);
        CurveDetails.showInfo(player, CurveName.shown(name), "//bcpos preset info " + typed + " %page%",
                CurveDetails.infoLines(saved.world(), saved.origin(), saved.curve()), page);

        TextComponent.Builder buttons = TextComponent.builder();
        if (saved.original() != null) {
            buttons.append(button(Message.POS_INFO_LOAD_HERE, TextColor.GOLD, "//bcpos preset load " + typed))
                    .append(TextComponent.space())
                    .append(button(Message.POS_INFO_LOAD_ORIGINAL, TextColor.GOLD,
                            "//bcpos preset load " + typed + " -o"))
                    .append(TextComponent.space());
        }
        player.print(buttons.append(deleteButton(typed)).build());
    }

    /**
     * The name after the subcommand in {@code args}, and whether the option of the subcommand was typed before or
     * after it. Each argument besides the name that starts with {@code -} is an option, so a name that starts with one
     * is to be quoted.
     */
    private static Named named(PresetSubcommand subcommand, String[] args) throws ArgumentException {
        boolean option = false;
        int i = FIRST;
        for (; i < args.length && (args[i].isEmpty() || args[i].startsWith("-")); i++) {
            if (!args[i].isEmpty()) option = readOption(subcommand, args, i, option);
        }
        CurveName.Parsed name = CurveName.parse(args, i);
        for (i = name.end(); i < args.length; i++) {
            if (args[i].isEmpty()) continue;
            if (!args[i].startsWith("-")) throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(i);
            option = readOption(subcommand, args, i, option);
        }
        return new Named(name.name(), option);
    }

    /**
     * Reads {@code args[i]}, which starts with {@code -}, as the option of {@code subcommand}.
     *
     * @param used whether the option was typed before
     * @return true, as the option is used
     * @throws ArgumentException when it is not the option, or the option was typed before
     */
    private static boolean readOption(PresetSubcommand subcommand, String[] args, int i, boolean used)
            throws ArgumentException {
        if (subcommand.option == 0 || used || !args[i].equals("-" + subcommand.option)) {
            throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(i);
        }
        return true;
    }

    /** The curve {@code player} saved as {@code name}, or null after telling them there is none. */
    private static @Nullable SavedCurve find(Player player, String name, Players players) {
        SavedCurve saved = players.get(player.getUniqueId()).saved().get(name);
        if (saved == null) Chat.error(player, Message.POS_SAVED_NOT_FOUND, CurveName.shown(name));
        return saved;
    }

    /**
     * A line of {@code list}: the buttons, then the name, the type and the length of {@code saved}, which show its
     * details under the pointer (see {@link CurveDetails#hover}).
     */
    private static Component line(String name, SavedCurve saved) {
        String typed = CurveName.typed(name);
        String length = switch (saved.curve()) {
            case BezierCurve bezier -> getMessage(Message.POS_LIST_LENGTH, ShownLength.rounded(bezier.length()));
            case UnknownCurve ignored -> getMessage(Message.POS_LENGTH_UNKNOWN);
        };
        Component text = TextComponent.builder()
                .append(TextComponent.of(CurveName.shown(name), TextColor.DARK_GREEN))
                .append(TextComponent.of("  " + saved.curve().type() + "  " + length, TextColor.GRAY))
                .hoverEvent(HoverEvent.showText(CurveDetails.hover(saved)))
                .build();
        return TextComponent.builder()
                .append(button(Message.POS_LIST_LOAD, TextColor.GOLD, "//bcpos preset load " + typed))
                .append(TextComponent.space())
                .append(button(Message.POS_LIST_INFO, TextColor.GOLD, "//bcpos preset info " + typed))
                .append(TextComponent.space())
                .append(deleteButton(typed))
                .append(TextComponent.space())
                .append(text)
                .build();
    }

    /** The button that asks to delete the curve {@code typed} names, and has a button that deletes it. */
    private static Component deleteButton(String typed) {
        return button(Message.POS_DELETE_BUTTON, TextColor.DARK_RED, "//bcpos preset delete " + typed + " -c");
    }

    /** The block {@code player} is in. */
    private static BlockVector3 block(Player player) {
        return adapt(player.getLocation().toVector()).toBlockPoint();
    }
}
