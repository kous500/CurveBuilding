package me.kous500.curvebuilding.fabric.commands;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;

/** The arguments typed after a command name, split at the spaces, as Bukkit passes them to a command. */
final class CommandInput {
    private CommandInput() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /** The arguments of the command being run, as typed; core reads them, not the values Brigadier parsed. */
    static String[] arguments(CommandContext<CommandSourceStack> context) {
        int commandEnd = context.getNodes().getFirst().getRange().getEnd();
        return split(context.getInput().substring(commandEnd));
    }

    /**
     * {@code text}, the input after the command name, split at each space after the one that ends the name, as Spigot
     * splits a command: more spaces in a row leave empty arguments between them, so that a quoted name keeps its
     * spaces (see {@link me.kous500.curvebuilding.commands.pos.CurveName}), and the empty ones at the end are dropped.
     * Brigadier takes one space between its arguments, so only a name, which takes the rest of the input, can have
     * more.
     */
    static String[] split(String text) {
        String arguments = text.startsWith(" ") ? text.substring(1) : text;
        return arguments.isEmpty() ? new String[0] : arguments.split(" ");
    }
}
