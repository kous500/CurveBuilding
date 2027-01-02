package me.kous500.curvebuilding.fabric;

import me.kous500.curvebuilding.CurveBuilding;
import me.kous500.curvebuilding.commands.config.ConfigCommand;
import me.kous500.curvebuilding.config.ConfigFile;
import me.kous500.curvebuilding.fabric.commands.CurveBuildingCommand;
import me.kous500.curvebuilding.fabric.compat.FabricCompat;
import me.kous500.curvebuilding.fabric.config.FabricConfig;
import me.kous500.curvebuilding.fabric.network.PacketSender;
import me.kous500.curvebuilding.fabric.network.PosDataPayload;
import me.kous500.curvebuilding.player.Players;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static me.kous500.curvebuilding.CurveBuilding.loadResources;
import static me.kous500.curvebuilding.CurveBuilding.reloadPlayers;
import static me.kous500.curvebuilding.CurveBuilding.startPlayers;
import static me.kous500.curvebuilding.fabric.commands.Bc.setBcBuilder;
import static me.kous500.curvebuilding.fabric.commands.Pos.setPosBuilder;
import static me.kous500.curvebuilding.log.Log.setConsole;

/**
 * The mod on the server side, which is also there in single player: reads the files, registers the commands, keeps the
 * curves in the files of the players in the world folder and sends the positions to the clients.
 */
public class CurveBuildingFabric implements ModInitializer {
    /**
     * The folder of the config and the message files.
     */
    public static final Path DATA_FOLDER = Path.of("config/CurveBuilding");

    /**
     * The config read in {@link #onInitialize}, which runs before it is read, and read again by
     * {@code /curvebuilding}. The client reads it on its render thread.
     */
    @SuppressWarnings("NotNullFieldNotInitialized")
    public static volatile FabricConfig fabricConfig;

    private static volatile @Nullable MinecraftServer runningServer;
    private static volatile Players players = Players.inMemory();

    @Override
    public void onInitialize() {
        setConsole(new FabricConsole());

        reloadFiles();

        // render-preview is read by each client from its own config.yml, so a server can only change curve
        ConfigFile configFile = CurveBuilding.configFile(DATA_FOLDER, jar(), FabricConfig::new);
        ConfigCommand configCommand = new ConfigCommand(configFile, List.of("curve"), CurveBuildingFabric::reload);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            setPosBuilder(dispatcher, () -> fabricConfig, CurveBuildingFabric::players);
            setBcBuilder(dispatcher, () -> fabricConfig, CurveBuildingFabric::players);
            CurveBuildingCommand.register(
                    dispatcher,
                    CurveBuildingFabric::reload,
                    configCommand,
                    CurveBuildingFabric::players
            );
        });

        FabricCompat.registerClientboundPayload(PosDataPayload.ID, PosDataPayload.CODEC);

        PacketSender.start(CurveBuildingFabric::players);

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            runningServer = server;
            players = startPlayers(playersFolder(server));
        });
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> players.join(handler.getPlayer().getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> players.leave(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Players stopped = players;
            players = Players.inMemory();
            stopped.close();
            runningServer = null;
        });
    }

    /**
     * The data of the players of the server that is running.
     *
     * @return the players, which a reload replaces; none are kept while no server is running
     */
    public static Players players() {
        return players;
    }

    /**
     * Starts over: reads the config, the message file and the files of the players who are on again (see
     * {@link CurveBuilding#reloadPlayers}). The clients are not sent the curves.
     */
    private static void reload() {
        // Before the players are closed, so that they stay in use when this fails
        reloadFiles();
        MinecraftServer server = runningServer;
        if (server == null) return;
        List<UUID> online = server.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).toList();
        Players before = players;
        players = reloadPlayers(before, playersFolder(server), online);
    }

    /** The folder in the world folder of {@code server} that has the files of the players. */
    private static Path playersFolder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("curvebuilding").normalize();
    }

    /** Reads the config and the message file again. */
    private static void reloadFiles() {
        fabricConfig = loadResources(DATA_FOLDER, jar(), FabricConfig::new);
    }

    private static ClassLoader jar() {
        return CurveBuildingFabric.class.getClassLoader();
    }
}
