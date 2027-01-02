package me.kous500.curvebuilding.commands.pos;

import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;
import com.sk89q.worldedit.world.World;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.message.Messages;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A player for the commands, who records the messages they are sent. */
final class TestPlayer {
    static final UUID ID = UUID.fromString("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0");
    private static final Path EN_US = Path.of("..", "curvebuilding-bukkit", "src", "main", "resources", "messages",
            "en-US.yml");
    private static final Pattern MESSAGE = Pattern.compile(" {2}([A-Za-z-]+): \"(.*)\"");
    private static final Pattern PLACEHOLDER = Pattern.compile("[{][0-9]+}");

    final List<String> chat = new ArrayList<>();
    final List<Component> printed = new ArrayList<>();
    Component lastInfo = TextComponent.empty();
    World world = world("world");
    Vector3 feet = Vector3.at(100.5, 64, -199.5);
    final Player player = player();

    /**
     * Makes each message its key followed by its values in order, such as {@code pos-saved road}, from a message file
     * made from the placeholders of en-US.yml. {@link #useNoMessages} undoes it.
     */
    static void useMessageKeys(Path folder) throws IOException {
        StringBuilder messages = new StringBuilder("messages:\n");
        for (String line : Files.readAllLines(EN_US)) {
            Matcher message = MESSAGE.matcher(line);
            if (!message.matches()) continue;
            Set<String> placeholders = new TreeSet<>();
            Matcher placeholder = PLACEHOLDER.matcher(message.group(2));
            while (placeholder.find()) {
                placeholders.add(placeholder.group());
            }
            messages.append("  ").append(message.group(1)).append(": \"").append(message.group(1));
            placeholders.forEach(text -> messages.append(' ').append(text));
            messages.append("\"\n");
        }
        Path jar = folder.resolve("jar");
        Files.createDirectories(jar.resolve("messages"));
        Files.writeString(jar.resolve("messages/en-US.yml"), messages);
        Path file = folder.resolve("en-US.yml");
        Files.writeString(file, messages);
        try (URLClassLoader loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            Messages.use(Messages.load(file, loader, folder.resolve("backups")));
        }
    }

    @SuppressWarnings("DataFlowIssue") // The other tests use no message file
    static void useNoMessages() {
        Messages.use(null);
    }

    /** A world with only its ID. */
    static World world(String id) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> id;
                }
        );
    }

    /** The text of {@code component} and its children, with the arguments of a translatable one after its key. */
    static String plainText(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof TextComponent textComponent) {
            text.append(textComponent.content());
        } else if (component instanceof TranslatableComponent translatable) {
            text.append(translatable.key());
            for (Component arg : translatable.args()) {
                text.append(' ').append(plainText(arg));
            }
        }
        for (Component child : component.children()) {
            text.append(plainText(child));
        }
        return text.toString();
    }

    /** A player at {@link #feet} in {@link #world}. */
    private Player player() {
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "player";
                    case "getUniqueId" -> ID;
                    case "getWorld" -> world;
                    case "getLocation" -> new Location(world, feet.x(), feet.y(), feet.z());
                    case "printInfo", "printError" -> {
                        lastInfo = (Component) args[0];
                        chat.add(plainText(lastInfo));
                        yield null;
                    }
                    case "print" -> {
                        if (args[0] instanceof Component component) printed.add(component);
                        yield null;
                    }
                    default -> null;
                }
        );
    }
}
