package me.kous500.curvebuilding.commands.pos;

import me.kous500.curvebuilding.curve.SavedCurves;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Suggestions for the arguments of {@code //bcpos}, for the command suggestions of every platform.
 */
public final class PosCompletion {
    private PosCompletion() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * Suggestions for the last of {@code args}, the argument being typed, sorted. After a length, {@code shift}
     * suggests the length with each direction (for example {@code 5 back}), so both are filled in at once. The
     * coordinates of {@code set} and {@code insert} are suggested the same way (see {@link #addCoordinates}). After
     * {@code preset}, its subcommands are suggested, and then the names of the curves {@code player} saved (see
     * {@link #addNames}).
     *
     * @param player the UUID of the player who types, or null for no saved curves
     * @param args the arguments typed so far; the last one may be empty, or hold spaces when it is the name
     * @return the suggestions, or an empty list
     */
    public static List<String> complete(@Nullable UUID player, String[] args) {
        if (args.length == 0) return List.of();
        if (args.length >= 3 && PosSubcommand.of(args[0]) == PosSubcommand.PRESET) {
            PresetSubcommand subcommand = PresetSubcommand.of(args[1]);
            if (subcommand == null || subcommand.arguments == PresetSubcommand.Arguments.PAGE) return List.of();
            Collection<String> names = player != null ? SavedCurves.get(player).keySet() : List.of();
            return addNames(subcommand, args, names);
        }

        List<String> candidates = new ArrayList<>();
        String typed = args[args.length - 1];
        if (args.length == 1) {
            for (PosSubcommand subcommand : PosSubcommand.values()) {
                candidates.add(subcommand.label);
            }
        } else if (args.length == 2) {
            PosSubcommand subcommand = PosSubcommand.of(args[0]);
            if (subcommand != null) {
                switch (subcommand.arguments) {
                    case POS_TYPE, POS_TYPE_AND_POSITION -> addPositions(typed, candidates, new String[]{"f", "b"});
                    case POINT, POINT_AND_POSITION -> addPositions(typed, candidates, new String[0]);
                    case LENGTH_AND_DIRECTION -> {
                        if (typed.matches("[0-9]+")) {
                            for (Direction direction : Direction.values()) {
                                candidates.add(typed + " " + direction.label);
                            }
                        }
                    }
                    case PRESET -> {
                        for (PresetSubcommand presetSubcommand : PresetSubcommand.values()) {
                            candidates.add(presetSubcommand.label);
                        }
                    }
                    case NONE, PAGE -> { }
                }
            }
        } else if (args.length <= 5) {
            PosSubcommand subcommand = PosSubcommand.of(args[0]);
            if (subcommand != null && (subcommand.arguments == PosSubcommand.Arguments.POS_TYPE_AND_POSITION
                    || subcommand.arguments == PosSubcommand.Arguments.POINT_AND_POSITION)) {
                addCoordinates(args, candidates);
            }
        }
        return startingWith(typed, candidates);
    }

    /**
     * The coordinate being typed, with the ones after it. Before one is typed, or after {@code ~} alone, {@code ~},
     * {@code ~ ~} and so on up to the last coordinate. After a number, also one after {@code ~}, it with each number of
     * {@code ~} after it (for example {@code 100 ~} and {@code 100 ~ ~}). When the first coordinate uses {@code ^}, the
     * coordinate with all the rest as {@code ^} (for example {@code ^5 ^ ^}), as {@code ^} cannot be mixed with the
     * others; {@code ^} is not suggested otherwise.
     */
    private static void addCoordinates(String[] args, List<String> candidates) {
        String typed = args[args.length - 1];
        int after = 5 - args.length;
        boolean local = args.length == 3 ? typed.startsWith("^") : args[2].startsWith("^");
        if (local) {
            if (typed.isEmpty() || typed.startsWith("^")) {
                String first = typed.isEmpty() ? "^" : typed;
                if (typed.isEmpty() || after > 0) candidates.add(first + " ^".repeat(after));
            }
        } else if (typed.isEmpty() || typed.equals("~")) {
            for (int count = 1; count <= after + 1; count++) {
                candidates.add(String.join(" ", Collections.nCopies(count, "~")));
            }
        } else if (typed.matches("~?[0-9.-]+")) {
            for (int count = 1; count <= after; count++) {
                candidates.add(typed + " ~".repeat(count));
            }
        }
    }

    /**
     * Positions 1 to 9 for an empty argument. After a number, the number with each handle suffix (the first point has
     * no front handle), or with one more digit when there are no suffixes.
     */
    private static void addPositions(String typed, List<String> candidates, String[] suffixes) {
        if (typed.matches("[1-9][0-9]*")) {
            for (String suffix : suffixes) {
                if (!(typed + suffix).equals("1f")) candidates.add(typed + suffix);
            }
            if (suffixes.length == 0) {
                for (int digit = 0; digit <= 9; digit++) {
                    candidates.add(typed + digit);
                }
            }
        } else if (typed.isEmpty()) {
            for (int n = 1; n <= 9; n++) {
                candidates.add(String.valueOf(n));
            }
        }
    }

    /**
     * The names, as they are to be typed (see {@link CurveName#typed}), that start with the name typed so far, after
     * the options typed before it. The option of the subcommand is suggested instead when a {@code -} is typed where
     * the name would start, or right after the name, unless it is typed already. As Bukkit replaces only the last of
     * {@code args} with a suggestion, each suggestion is the text from where that argument starts; on Fabric, that is
     * the whole text after the subcommand, typed as one argument.
     */
    private static List<String> addNames(PresetSubcommand subcommand, String[] args, Collection<String> names) {
        String typed = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        String last = args[args.length - 1];
        String option = subcommand.suggestsOption ? "-" + subcommand.option : null;

        // The options before the name, each ended by a space
        boolean used = false;
        int start = skipSpaces(typed, 0);
        while (start < typed.length() && typed.charAt(start) == '-' && typed.indexOf(' ', start) >= 0) {
            int space = typed.indexOf(' ', start);
            used |= typed.substring(start, space).equals(option);
            start = skipSpaces(typed, space);
        }
        String before = typed.substring(0, start);
        String rest = typed.substring(start);

        List<String> candidates = new ArrayList<>();
        int nameEnd = nameEnd(rest);
        if (nameEnd >= 0) {
            String after = rest.substring(skipSpaces(rest, nameEnd));
            if (option != null && !used && !after.contains(" ")) {
                candidates.add(typed.substring(0, typed.length() - after.length()) + option);
            }
        } else if (rest.startsWith("-")) {
            if (option != null && !used) candidates.add(before + option);
        } else {
            for (String name : names) {
                candidates.add(before + CurveName.typed(name));
            }
        }

        List<String> suggestions = new ArrayList<>();
        for (String candidate : startingWith(typed, candidates)) {
            suggestions.add(candidate.substring(typed.length() - last.length()));
        }
        return suggestions;
    }

    /** Where the name at the start of {@code text} ends, when a space follows it, or -1 while it is being typed. */
    private static int nameEnd(String text) {
        int end = text.startsWith("\"") ? CurveName.closingQuote(text) + 1 : text.indexOf(' ');
        return end > 0 && end < text.length() && text.charAt(end) == ' ' ? end : -1;
    }

    /** The index of the first character of {@code text} from {@code from} that is not a space. */
    private static int skipSpaces(String text, int from) {
        int i = from;
        while (i < text.length() && text.charAt(i) == ' ') {
            i++;
        }
        return i;
    }

    /** The candidates that start with {@code typed}, ignoring case, sorted. */
    static List<String> startingWith(String typed, List<String> candidates) {
        List<String> matches = new ArrayList<>();
        for (String candidate : candidates) {
            if (candidate.regionMatches(true, 0, typed, 0, typed.length())) matches.add(candidate);
        }
        matches.sort(null);
        return matches;
    }
}
