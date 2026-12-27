package me.kous500.curvebuilding.commands.pos;

import me.kous500.curvebuilding.commands.ArgumentException;
import me.kous500.curvebuilding.message.GameMessage;
import me.kous500.curvebuilding.message.Message;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurveNameTest {
    /**
     * The name in {@code input}, the text after the subcommand, split at each space as Spigot splits a command. The
     * name is to take the whole input.
     */
    private static String parse(String input) throws ArgumentException {
        String[] args = ("save " + input).split(" ");
        CurveName.Parsed parsed = CurveName.parse(args, 1);
        assertEquals(args.length, parsed.end(), input);
        return parsed.name();
    }

    private static ArgumentException error(String input) {
        return assertThrows(ArgumentException.class, () -> parse(input));
    }

    @TestFactory
    Stream<DynamicTest> namesAreReadAsTyped() {
        return Stream.of(
                new String[]{"赤い橋", "赤い橋"},
                new String[]{"a\"b\\c", "a\"b\\c"},
                new String[]{"\"赤い 橋\"", "赤い 橋"},
                new String[]{"\"a  b\"", "a  b"},
                new String[]{"\"say \\\"hi\\\"\"", "say \"hi\""},
                new String[]{"\"C:\\\\road\"", "C:\\road"},
                new String[]{"\"a\\nb\"", "a\nb"},
                new String[]{"\"\\u3042\\u00A7c\"", "あ§c"},
                new String[]{"\"\\uD83D\\uDE00\"", "😀"},
                new String[]{"\"a\\'b\"", "a'b"},
                new String[]{"\"-road\"", "-road"},
                new String[]{"\"x\"  ", "x"},
                new String[]{" x", "x"}
        ).map(test -> DynamicTest.dynamicTest(test[0], () -> assertEquals(test[1], parse(test[0]))));
    }

    @Test
    void argumentsAfterTheNameAreLeftToTheCommand() throws ArgumentException {
        assertEquals(new CurveName.Parsed("赤い", 2), CurveName.parse("save 赤い 橋".split(" "), 1));
        assertEquals(new CurveName.Parsed("a b", 3), CurveName.parse("save \"a b\" -o".split(" "), 1));
        assertEquals(new CurveName.Parsed("a", 2), CurveName.parse("save \"a\"  -o".split(" "), 1));
    }

    @Test
    void nameThatStartsWithADashIsToBeQuoted() {
        assertEquals(GameMessage.INCORRECT_ARGUMENT, error("-road").message());
    }

    @Test
    void quoteIsToBeClosed() {
        ArgumentException e = error("\"赤い 橋");
        assertEquals(GameMessage.QUOTE_NOT_CLOSED, e.message());
        assertEquals(2, e.index());
    }

    @Test
    void escapeThatCannotBeUsedIsShown() {
        ArgumentException e = error("\"a b\\qc\"");
        assertEquals(GameMessage.INVALID_ESCAPE, e.message());
        assertEquals(List.of('q'), e.args());
        assertEquals(2, e.index());

        for (String input : new String[]{"\"\\uZZZZ\"", "\"\\u00e\"", "\"\\U0001F600\"", "\"\\x41\""}) {
            assertEquals(GameMessage.INVALID_ESCAPE, error(input).message(), input);
        }
    }

    @Test
    void textRightAfterTheQuoteIsAnError() {
        ArgumentException e = error("\"a b\"c");
        assertEquals(GameMessage.EXPECTED_SEPARATOR, e.message());
        assertEquals(2, e.index());
        assertEquals(GameMessage.EXPECTED_SEPARATOR, error("\"赤い\"橋").message());
    }

    @Test
    void nameIsNotEmpty() {
        assertEquals(Message.POS_NAME_EMPTY, error("\"\"").message());
        assertEquals(GameMessage.INCORRECT_ARGUMENT, assertThrows(ArgumentException.class,
                () -> CurveName.parse(new String[]{"save"}, 1)).message());
    }

    @Test
    void nameHasAtMostTheMostCharactersCountedByCodePoint() throws ArgumentException {
        assertEquals("a".repeat(100), parse("a".repeat(100)));
        assertEquals("\uD83D\uDE00".repeat(100), parse("\uD83D\uDE00".repeat(100)));

        ArgumentException e = error("a".repeat(101));
        assertEquals(Message.POS_NAME_TOO_LONG, e.message());
        assertEquals(List.of(100), e.args());
    }

    @Test
    void halfOfASurrogatePairCannotBeSaved() {
        assertEquals(Message.POS_NAME_INVALID, error("\"\\uD83D\"").message());
    }

    @TestFactory
    Stream<DynamicTest> namesAreQuotedOnlyWhenNeeded() {
        return Stream.of(
                new String[]{"赤い橋", "赤い橋"},
                new String[]{"a\"b\\c", "a\"b\\c"},
                new String[]{"赤い 橋", "\"赤い 橋\""},
                new String[]{"-road", "\"-road\""},
                new String[]{"\"q", "\"\\\"q\""},
                new String[]{"a\nb", "\"a\\nb\""},
                new String[]{"§c赤", "\"\\u00a7c赤\""},
                new String[]{"a\u007fb", "\"a\\u007fb\""},
                new String[]{"\u0007", "\"\\u0007\""},
                // Each space but a single U+0020 is escaped, as the chat makes a run of spaces one U+0020
                new String[]{"a  b", "\"a \\u0020b\""},
                new String[]{"a   b", "\"a \\u0020\\u0020b\""},
                new String[]{"  a", "\" \\u0020a\""},
                new String[]{" 橋 ", "\" 橋 \""},
                new String[]{"赤い\u3000橋", "\"赤い\\u3000橋\""},
                new String[]{"\u3000橋", "\"\\u3000橋\""},
                new String[]{"x\u00a0y", "\"x\\u00a0y\""},
                new String[]{"a\u3000 b", "\"a\\u3000 b\""}
        ).map(test -> DynamicTest.dynamicTest(test[0], () -> assertEquals(test[1], CurveName.typed(test[0]))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"red bridge", "a  b", "a   b", "  a ", " 橋 ", "赤い\u3000橋", "\u3000橋", "x\u00a0y",
            "a\u3000 b", "a \u2003\u205f b", "a\tb\u2028c"})
    void typedNameIsReadBackAsTheNameAfterTheChatSendsIt(String name) throws ArgumentException {
        String command = "bcpos preset load " + CurveName.typed(name);
        String sent = sentFromChat(command);

        assertEquals(command, sent);
        assertEquals(name, parse(sent.substring("bcpos preset load ".length())));
    }

    /**
     * {@code command} as the chat of the client sends it when it is typed there: without the spaces at its ends, and
     * with each run of spaces (see {@link Character#isWhitespace}, and U+00A0) as one U+0020, as
     * {@code StringUtils.normalizeSpace} of Apache Commons Lang makes it.
     */
    private static String sentFromChat(String command) {
        StringBuilder sent = new StringBuilder();
        boolean inSpaces = false;
        for (char c : command.trim().toCharArray()) {
            if (Character.isWhitespace(c) || c == '\u00a0') {
                inSpaces = true;
                continue;
            }
            if (inSpaces && !sent.isEmpty()) sent.append(' ');
            inSpaces = false;
            sent.append(c);
        }
        return sent.toString();
    }

    @TestFactory
    Stream<DynamicTest> namesAreShownWithoutQuotesWithTheCharactersThatTheChatDoesNotShowEscaped() {
        return Stream.of(
                new String[]{"赤い 橋", "赤い 橋"},
                new String[]{"-road", "-road"},
                new String[]{"say \"hi\" C:\\road", "say \"hi\" C:\\road"},
                new String[]{"a\nb", "a\\u000ab"},
                new String[]{"§c赤\u007f", "\\u00a7c赤\\u007f"},
                new String[]{"\uD83D\uDE00", "\uD83D\uDE00"}
        ).map(test -> DynamicTest.dynamicTest(test[0], () -> assertEquals(test[1], CurveName.shown(test[0]))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"赤い橋", "赤い 橋", "-f", "\"", "say \"hi\"", "C:\\road", "a\nb\tc", "§c\u007f", "\u0000"})
    void typedNameIsReadBackAsTheName(String name) throws ArgumentException {
        assertEquals(name, parse(CurveName.typed(name)));
    }
}
