package me.kous500.curvebuilding.message;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.format.Style;
import me.kous500.curvebuilding.config.YamlConfig;
import me.kous500.curvebuilding.config.YamlRewriter;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static me.kous500.curvebuilding.log.Log.console;

/**
 * The messages of a message file. A message missing from it comes from the file of the same name in the jar, or from
 * en-US.yml when the jar has no such file.
 */
public class Messages {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([0-9]+)}");
    private static @Nullable Messages current;

    private final YamlConfig file;

    private Messages(YamlConfig file) {
        this.file = file;
    }

    /**
     * Rewrites the message file {@code file} in the layout of its default file in the jar (see
     * {@link YamlRewriter#rewrite(Path, ClassLoader, String, Path, java.util.function.Consumer)}), then reads it. When
     * it does not exist, a warning is logged and the messages come from the jar.
     *
     * @param file the message file
     * @param jar the class loader that has the default message files
     * @param backupFolder the folder for the copy of the file before it is rewritten
     * @return the messages
     */
    public static Messages load(Path file, ClassLoader jar, Path backupFolder) {
        String sameName = "messages/" + file.getFileName();
        String defaults = jar.getResource(sameName) != null ? sameName : "messages/en-US.yml";
        if (!Files.exists(file)) {
            console().warning("The message file " + file + " does not exist, using " + defaults + " in the jar");
        }
        YamlRewriter.rewrite(file, jar, defaults, backupFolder, Messages::readAll);
        return new Messages(YamlConfig.load(file, jar, defaults));
    }

    private static void readAll(YamlConfig file) {
        for (Message message : Message.values()) {
            file.getString(message.path);
        }
    }

    /**
     * Makes {@code messages} the ones that {@link #getMessage} and {@link #getComponent} give from now on.
     *
     * @param messages the messages of the message file set in the config
     */
    public static void use(Messages messages) {
        current = messages;
    }

    /**
     * A message from the messages in use.
     *
     * @param message the message
     * @param args the values for {@code {0}}, {@code {1}}, ... in the message
     * @return the message with its values, or its path before any messages are used
     */
    public static String getMessage(Message message, Object... args) {
        Messages messages = current;
        return messages != null ? messages.get(message, args) : message.path;
    }

    /**
     * A message, with its placeholders filled in.
     *
     * @param message the message
     * @param args the values for {@code {0}}, {@code {1}}, ... in the message
     * @return the message with its values, or its path when neither the file nor the jar has it
     */
    public String get(Message message, Object... args) {
        String text = file.getString(message.path);
        return text != null ? replacePlaceholders(text, args) : message.path;
    }

    /**
     * A message from the messages in use, as a component: the text of the message in {@code style}, with each of
     * {@code args} as it is in place of its placeholder (see {@link #component}).
     *
     * @param message the message
     * @param style the style of the text of the message, which the values do not get
     * @param args the values for {@code {0}}, {@code {1}}, ... in the message
     * @return the message with its values, or its path in {@code style} before any messages are used or when neither
     *         the file nor the jar has it
     */
    public static TextComponent getComponent(Message message, Style style, Component... args) {
        Messages messages = current;
        String text = messages != null ? messages.file.getString(message.path) : null;
        return text != null ? component(text, style, args) : TextComponent.of(message.path, style);
    }

    /**
     * {@code message} with {@code {0}}, {@code {1}}, ... replaced with {@code args} in that order. A placeholder
     * without an argument stays as it is. The values are put in as they are, so a value with {@code {1}} in it, such
     * as a name a player typed, keeps it.
     *
     * @param message the text
     * @param args the values for the placeholders
     * @return the text with the values
     */
    static String replacePlaceholders(String message, Object... args) {
        StringBuilder text = new StringBuilder();
        split(message, args.length, text::append, index -> text.append(args[index]));
        return text.toString();
    }

    /**
     * {@code message} as a component: each part of it between the placeholders in {@code style}, and {@code args} as
     * they are in place of {@code {0}}, {@code {1}}, ... in that order. A placeholder without an argument stays in the
     * text, and the parts of the text are not read for placeholders again, as in {@link #replacePlaceholders}.
     *
     * @param message the text
     * @param style the style of the text
     * @param args the values for the placeholders
     * @return a component with no style of its own, which has the parts of the text that are not empty and the values
     */
    static TextComponent component(String message, Style style, Component... args) {
        TextComponent.Builder component = TextComponent.builder();
        split(message, args.length, text -> {
            if (!text.isEmpty()) component.append(TextComponent.of(text, style));
        }, index -> component.append(args[index]));
        return component.build();
    }

    /**
     * Goes through {@code message} in order: {@code text} gets each part of it between the placeholders that have an
     * argument, even an empty one, and {@code value} the index of the argument of each of those placeholders.
     *
     * @param arguments the number of arguments; a placeholder of a higher number is a part of the text
     */
    private static void split(String message, int arguments, Consumer<String> text, IntConsumer value) {
        Matcher placeholder = PLACEHOLDER.matcher(message);
        int start = 0;
        while (placeholder.find()) {
            String number = placeholder.group(1);
            // A number too long for an int has no argument either
            int index = number.length() < 10 ? Integer.parseInt(number) : -1;
            if (index < 0 || index >= arguments) continue;
            text.accept(message.substring(start, placeholder.start()));
            value.accept(index);
            start = placeholder.end();
        }
        text.accept(message.substring(start));
    }
}
