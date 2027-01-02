package me.kous500.curvebuilding.bukkit;

import me.kous500.curvebuilding.player.Players;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.function.Supplier;

/** Reads the data of a player from their file when they join, and removes it from memory when they leave. */
public final class PlayerFiles implements Listener {
    private final Supplier<Players> players;

    /**
     * Reads and removes the data with what {@code players} gives at the time.
     *
     * @param players gives the data of the players in use
     */
    public PlayerFiles(Supplier<Players> players) {
        this.players = players;
    }

    /**
     * Reads the data of the player who joined, before the other plugins see them join.
     *
     * @param event the join
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        players.get().join(event.getPlayer().getUniqueId());
    }

    /**
     * Removes the data of the player who left, after the other plugins see them leave.
     *
     * @param event the leave
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        players.get().leave(event.getPlayer().getUniqueId());
    }
}
