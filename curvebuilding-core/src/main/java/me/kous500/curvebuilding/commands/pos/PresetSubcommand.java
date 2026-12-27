package me.kous500.curvebuilding.commands.pos;

import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.message.GameMessage;
import org.jspecify.annotations.Nullable;

/**
 * The subcommands of {@code //bcpos preset}, for the curves a player saves by name, and the arguments each takes. The
 * command and its suggestions on every platform are built from this list.
 */
public enum PresetSubcommand {
    /** {@code -f} replaces a curve saved as the name before. */
    SAVE("save", Arguments.OPTION_AND_NAME, 'f', true),
    /** {@code -o} loads the curve where it was saved, in the world it was saved in, not moved to the player. */
    LOAD("load", Arguments.OPTION_AND_NAME, 'o', true),
    /**
     * {@code -c} asks first, with a button that deletes it. The delete buttons use it, so it is not suggested to those
     * who type.
     */
    DELETE("delete", Arguments.OPTION_AND_NAME, 'c', false),
    LIST("list", Arguments.PAGE),
    /** The name, then an optional page number, from 1. */
    INFO("info", Arguments.NAME_AND_PAGE);

    public enum Arguments {
        /** The name of a saved curve (see {@link CurveName}). */
        NAME,
        /** The name of a saved curve, with the {@link #option} of the subcommand after a {@code -} on either side. */
        OPTION_AND_NAME,
        /** An optional page number, from 1. */
        PAGE,
        /** The name of a saved curve, then an optional page number, from 1. */
        NAME_AND_PAGE
    }

    public final String label;
    public final Arguments arguments;
    /** The letter of the option of {@link Arguments#OPTION_AND_NAME}, or 0 for another subcommand. */
    public final char option;
    /** Whether the {@link #option} is suggested to those who type the command. */
    public final boolean suggestsOption;

    PresetSubcommand(String label, Arguments arguments) {
        this(label, arguments, (char) 0, false);
    }

    PresetSubcommand(String label, Arguments arguments, char option, boolean suggestsOption) {
        this.label = label;
        this.arguments = arguments;
        this.option = option;
        this.suggestsOption = suggestsOption;
    }

    /**
     * The subcommand typed as {@code label}.
     *
     * @param label the subcommand as typed
     * @return the subcommand, or null when there is none of that name
     */
    public static @Nullable PresetSubcommand of(String label) {
        for (PresetSubcommand subcommand : values()) {
            if (subcommand.label.equals(label)) return subcommand;
        }
        return null;
    }

    /**
     * Reads the subcommand typed as {@code label}.
     *
     * @param label the subcommand as typed
     * @return the subcommand
     * @throws ArgumentException when there is none of that name
     */
    public static PresetSubcommand parse(String label) throws ArgumentException {
        PresetSubcommand subcommand = of(label);
        if (subcommand == null) throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT);
        return subcommand;
    }
}
