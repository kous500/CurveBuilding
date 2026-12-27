package me.kous500.curvebuilding.commands.pos;

import com.google.gson.stream.JsonReader;
import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.curve.SavedCurves;
import me.kous500.curvebuilding.message.GameMessage;
import me.kous500.curvebuilding.message.Message;
import me.kous500.curvebuilding.storage.CurveJson;

import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.Locale;

/**
 * The name of a saved curve in the arguments of {@code //bcpos}. A name that does not start with {@code "} is the
 * argument as it is typed. One that does is read as a JSON string up to its closing {@code "}, so that it can hold
 * spaces and the escapes of JSON, such as {@code \"}, {@code \\}, {@code \n}, and a character by its four hex digits.
 */
public final class CurveName {
    /** The characters after a {@code \} in a JSON string, besides {@code u} and its four hex digits. */
    private static final String ESCAPES = "\"\\/bfnrt'";
    private static final String HEX_DIGITS = "0123456789abcdefABCDEF";

    private CurveName() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * A name read from the arguments.
     *
     * @param name the name
     * @param end the index of the first argument after it
     */
    public record Parsed(String name, int end) {
    }

    /**
     * Reads the name that starts at {@code args[from]}, after any empty arguments of more spaces. A quoted name goes on
     * into the next arguments up to its closing {@code "}, which is to end an argument.
     *
     * @param args the arguments of the command, split at each space
     * @param from the index of the first argument of the name
     * @return the name, which {@link SavedCurves#isValidName} accepts, and where the arguments after it start
     * @throws ArgumentException when there is no name or it cannot be read, with the index of the argument with the
     *         problem
     */
    public static Parsed parse(String[] args, int from) throws ArgumentException {
        int first = from;
        while (first < args.length && args[first].isEmpty()) {
            first++;
        }
        if (first == args.length || args[first].startsWith("-")) {
            throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(first);
        }

        Parsed parsed = args[first].startsWith("\"") ? quoted(args, first) : new Parsed(args[first], first + 1);
        String name = parsed.name();
        if (name.isEmpty()) throw new ArgumentException(Message.POS_NAME_EMPTY).at(first);
        if (name.codePointCount(0, name.length()) > SavedCurves.MAX_NAME_LENGTH) {
            throw new ArgumentException(Message.POS_NAME_TOO_LONG, SavedCurves.MAX_NAME_LENGTH).at(first);
        }
        if (!SavedCurves.isValidName(name)) throw new ArgumentException(Message.POS_NAME_INVALID).at(first);
        return parsed;
    }

    /**
     * Where the quoted name at the start of {@code text} ends.
     *
     * @param text the text, which starts with {@code "}
     * @return the index of the closing {@code "}, after the escapes, or -1 when it is not there yet
     */
    static int closingQuote(String text) {
        for (int i = 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') return i;
            if (c == '\\') i++;
        }
        return -1;
    }

    /**
     * {@code name} as it is to be typed, so that {@link #parse} reads it back, also after the chat of the client sends
     * it: as it is, unless it is empty, starts with {@code "} or {@code -}, or has a space of any kind (see
     * {@link #isSpace}) or a character that cannot be typed in the chat ({@code §}, U+0000 to U+001F and U+007F).
     * Those are written as a JSON string. In it, a character as a backslash, {@code u} and its four hex digits stands
     * for {@code §}, U+007F, each space but a single U+0020, and each U+0020 after another, as the chat makes a run of
     * spaces one U+0020 before it sends a command that is typed.
     *
     * @param name the name
     * @return the name to type, such as {@code bridge}, {@code "red bridge"} or <code>"a &#92;u0020b"</code>
     */
    public static String typed(String name) {
        if (!needsQuotes(name)) return name;
        // Gson escapes U+0000 to U+001F, U+2028 and U+2029, and leaves the rest of these as they are
        String quoted = CurveJson.quote(name);
        StringBuilder text = new StringBuilder(quoted.length());
        boolean afterSpace = false;
        for (int i = 0; i < quoted.length(); i++) {
            char c = quoted.charAt(i);
            boolean isU0020 = c == ' ';
            if (isU0020 ? afterSpace : isSpace(c) || c == '§' || c == 0x7f) {
                text.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            } else {
                text.append(c);
            }
            afterSpace = isU0020;
        }
        return text.toString();
    }

    /**
     * {@code name} as text to show, such as in a message: as it is, without quotes. Only the characters that the chat
     * does not show as they are, U+0000 to U+001F, U+007F and {@code §} (the sign of the format codes of Minecraft),
     * are written as a backslash, {@code u} and their four hex digits, such as <code>&#92;u000a</code> for a line
     * break.
     *
     * @param name the name
     * @return the text to show
     */
    public static String shown(String name) {
        StringBuilder text = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7f || c == '§') {
                text.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            } else {
                text.append(c);
            }
        }
        return text.toString();
    }

    private static boolean needsQuotes(String name) {
        if (name.isEmpty() || name.startsWith("\"") || name.startsWith("-")) return true;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (isSpace(c) || c == '§' || c < 0x20 || c == 0x7f) return true;
        }
        return false;
    }

    /**
     * Whether {@code c} is a space that the chat of the client changes in a command typed there: a character of
     * {@link Character#isWhitespace}, such as U+0020 and U+3000, or U+00A0. A run of them becomes one U+0020
     * ({@code StringUtils.normalizeSpace} of Apache Commons Lang, which Minecraft calls).
     */
    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || c == ' ';
    }

    /** The quoted name that starts at {@code args[first]}, which may go on into the next arguments. */
    private static Parsed quoted(String[] args, int first) throws ArgumentException {
        String text = String.join(" ", Arrays.copyOfRange(args, first, args.length));
        int end = -1;
        for (int i = 1; i < text.length() && end < 0; i++) {
            char c = text.charAt(i);
            if (c == '"') {
                end = i;
            } else if (c == '\\') {
                if (i + 1 == text.length()) break;
                char escape = text.charAt(i + 1);
                if (escape == 'u' ? !isHex(text, i + 2) : ESCAPES.indexOf(escape) < 0) {
                    throw new ArgumentException(GameMessage.INVALID_ESCAPE, escape).at(argumentAt(args, first, i));
                }
                i += escape == 'u' ? 5 : 1;
            }
        }
        if (end < 0) throw new ArgumentException(GameMessage.QUOTE_NOT_CLOSED).at(args.length - 1);
        if (end + 1 < text.length() && text.charAt(end + 1) != ' ') {
            throw new ArgumentException(GameMessage.EXPECTED_SEPARATOR).at(argumentAt(args, first, end + 1));
        }

        try (JsonReader reader = new JsonReader(new StringReader(text.substring(0, end + 1)))) {
            return new Parsed(reader.nextString(), argumentAt(args, first, end) + 1);
        } catch (IOException | NumberFormatException e) {
            // The text was checked above, so this is not expected
            throw new ArgumentException(GameMessage.INCORRECT_ARGUMENT).at(first);
        }
    }

    /** Whether the four characters of {@code text} from {@code start} are hex digits. */
    private static boolean isHex(String text, int start) {
        if (start + 4 > text.length()) return false;
        for (int i = start; i < start + 4; i++) {
            if (HEX_DIGITS.indexOf(text.charAt(i)) < 0) return false;
        }
        return true;
    }

    /** The index of the argument that has character {@code offset} of the arguments from {@code first} joined. */
    private static int argumentAt(String[] args, int first, int offset) {
        int start = 0;
        for (int i = first; i < args.length; i++) {
            start += args[i].length() + 1;
            if (offset < start) return i;
        }
        return args.length - 1;
    }
}
