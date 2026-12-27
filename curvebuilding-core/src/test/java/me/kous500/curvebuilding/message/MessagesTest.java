package me.kous500.curvebuilding.message;

import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.format.Style;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MessagesTest {
    private static final Style GRAY = Style.of(TextColor.GRAY);

    @Test
    void replacesPlaceholdersInOrder() {
        assertEquals("5 blocks, 2.5 m", Messages.replacePlaceholders("{0} blocks, {1} m", 5, 2.5));
    }

    @Test
    void replacesEveryOccurrence() {
        assertEquals("a-a", Messages.replacePlaceholders("{0}-{0}", "a"));
    }

    @Test
    void keepsPlaceholdersWithoutArguments() {
        assertEquals("a {1}", Messages.replacePlaceholders("{0} {1}", "a"));
        assertEquals("{99999999999} $1", Messages.replacePlaceholders("{99999999999} {0}", "$1"));
    }

    @Test
    void putsInValuesAsTheyAre() {
        assertEquals("{1} and x", Messages.replacePlaceholders("{0} and {1}", "{1}", "x"));
    }

    @Test
    void componentHasTheTextInTheStyleAndTheValuesWithTheirOwnStyle() {
        TextComponent length = TextComponent.of("5", TextColor.WHITE);
        TextComponent plain = TextComponent.of("m");

        TextComponent component = Messages.component("Length: {0} blocks, {1}", GRAY, length, plain);

        assertNull(component.color());
        assertEquals("", component.content());
        assertEquals(List.of(TextComponent.of("Length: ", GRAY), length, TextComponent.of(" blocks, ", GRAY), plain),
                component.children());
    }

    @Test
    void componentLeavesOutEmptyPartsOfTheText() {
        TextComponent value = TextComponent.of("x");

        assertEquals(List.of(value, value), Messages.component("{0}{0}", GRAY, value).children());
        assertEquals(List.of(TextComponent.of("No value", GRAY)), Messages.component("No value", GRAY).children());
    }

    @Test
    void componentKeepsPlaceholdersWithoutArgumentsInTheText() {
        TextComponent value = TextComponent.of("a");

        assertEquals(List.of(value, TextComponent.of(" {1} {99999999999}", GRAY)),
                Messages.component("{0} {1} {99999999999}", GRAY, value).children());
    }

    @Test
    void componentIsThePathInTheStyleBeforeAnyMessagesAreUsed() {
        assertEquals(TextComponent.of(Message.POS_INFO_TYPE.path, GRAY),
                Messages.getComponent(Message.POS_INFO_TYPE, GRAY, TextComponent.of("x")));
    }
}
