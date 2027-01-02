package me.kous500.curvebuilding.bukkit.commands;

import me.kous500.curvebuilding.commands.bc.BcCompletion;
import me.kous500.curvebuilding.commands.bc.EditRunner;
import me.kous500.curvebuilding.config.Config;
import me.kous500.curvebuilding.message.Message;
import me.kous500.curvebuilding.player.Players;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Supplier;

import static com.sk89q.worldedit.bukkit.BukkitAdapter.adapt;
import static me.kous500.curvebuilding.commands.bc.BcCommand.bcCommand;
import static me.kous500.curvebuilding.message.Messages.getMessage;

/**
 * The command {@code //bc} on Bukkit.
 */
public class Bc implements TabExecutor {
    private final Supplier<Config> config;
    private final Supplier<Players> players;
    private final EditRunner runner = FaweQueue.find();

    /**
     * The command, which reads the config and the players in use from {@code config} and {@code players} each time it
     * runs.
     *
     * @param config gives the config in use
     * @param players gives the data of the players in use
     */
    public Bc(Supplier<Config> config, Supplier<Players> players) {
        this.config = config;
        this.players = players;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // An error was already shown, so Bukkit should not add the usage from plugin.yml
        if (sender instanceof Player player) {
            bcCommand(adapt(player), args, config.get(), players.get(), runner);
        } else {
            sender.sendMessage(getMessage(Message.NON_PLAYER_EXECUTION));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        return BcCompletion.complete(args);
    }
}
