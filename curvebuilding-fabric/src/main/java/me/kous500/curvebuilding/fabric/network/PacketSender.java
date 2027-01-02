package me.kous500.curvebuilding.fabric.network;

import me.kous500.curvebuilding.fabric.compat.FabricCompat;
import me.kous500.curvebuilding.player.Players;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

import static me.kous500.curvebuilding.worldedit.WorldeditAdapter.getWorldId;

/**
 * Sends the curve positions of each player to their client, which draws the preview from them.
 */
public class PacketSender {
    private static final int RESEND_INTERVAL_TICKS = 20;
    private static boolean started;

    /**
     * Resends the positions of the players who have any once a second, on the server thread.
     *
     * @param players gives the data of the players in use
     */
    public static void start(Supplier<Players> players) {
        if (started) return;
        started = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % RESEND_INTERVAL_TICKS != 0) return;
            // So that the preview follows a player into another world and back, and reaches them when they join again
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (players.get().get(player.getUUID()).current() != null) {
                    sendPosPacket(player, players.get());
                }
            }
        });
    }

    /**
     * Sends the positions of {@code player} in their current world. With none, it sends no positions, so that the
     * client stops drawing the ones it has, for example after all of them were cleared.
     *
     * @param player the player to send to
     * @param players the data of the players
     */
    public static void sendPosPacket(ServerPlayer player, Players players) {
        String world = getWorldId(FabricCompat.adaptPlayer(player).getWorld());
        ServerPlayNetworking.send(player, new PosDataPayload(players.get(player.getUUID()).curveIn(world)));
    }
}
