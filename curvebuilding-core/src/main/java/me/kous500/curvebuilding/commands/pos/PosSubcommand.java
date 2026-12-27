package me.kous500.curvebuilding.commands.pos;

import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.message.GameMessage;
import org.jspecify.annotations.Nullable;

/**
 * The subcommands of {@code //bcpos} and the arguments each takes. The command and its suggestions on every
 * platform are built from this list.
 */
public enum PosSubcommand {
    CLEAR("clear", Arguments.POS_TYPE),
    CLEARALL("clearall", Arguments.NONE),
    INSERT("insert", Arguments.POINT_AND_POSITION),
    REMOVE("remove", Arguments.POINT),
    SET("set", Arguments.POS_TYPE_AND_POSITION),
    SHIFT("shift", Arguments.LENGTH_AND_DIRECTION),
    /** Shows the type, the world, the length and the points of the curve of the player, in pages. */
    INFO("info", Arguments.PAGE),
    /** The curves the player saved by name (see {@link PresetSubcommand}). */
    PRESET("preset", Arguments.PRESET);

    public enum Arguments {
        NONE(0),
        /** A point or one of its handles, such as {@code 2}, {@code 2f} or {@code 2b} (see {@link PosPoint}). */
        POS_TYPE(1),
        /** A point number only, such as {@code 2}. */
        POINT(1),
        /** A {@link #POS_TYPE}, then an optional position as {@link PosCoordinates}. */
        POS_TYPE_AND_POSITION(4),
        /** A {@link #POINT}, then an optional position as {@link PosCoordinates}. */
        POINT_AND_POSITION(4),
        /** A length, then an optional {@link Direction}. */
        LENGTH_AND_DIRECTION(2),
        /** An optional page number, from 1. */
        PAGE(1),
        /** A {@link PresetSubcommand}, then its arguments. */
        PRESET(-1);

        /** The most arguments after the subcommand, or -1 for {@link #PRESET}, whose names may hold spaces. */
        public final int max;

        Arguments(int max) {
            this.max = max;
        }
    }

    public final String label;
    public final Arguments arguments;

    PosSubcommand(String label, Arguments arguments) {
        this.label = label;
        this.arguments = arguments;
    }

    /**
     * The subcommand typed as {@code label}.
     *
     * @param label the subcommand as typed
     * @return the subcommand, or null when there is none of that name
     */
    public static @Nullable PosSubcommand of(String label) {
        for (PosSubcommand subcommand : values()) {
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
    public static PosSubcommand parse(String label) throws ArgumentException {
        PosSubcommand subcommand = of(label);
        if (subcommand == null) throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT);
        return subcommand;
    }
}
