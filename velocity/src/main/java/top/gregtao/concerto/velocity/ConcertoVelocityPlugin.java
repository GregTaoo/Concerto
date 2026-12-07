package top.gregtao.concerto.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.config.PresetPlaylistsConfig;
import top.gregtao.concerto.core.config.ServerConfig;
import top.gregtao.concerto.core.http.kugou.KuGouMusicApiClient;
import top.gregtao.concerto.core.http.netease.NeteaseCloudApiClient;
import top.gregtao.concerto.core.http.qq.QQMusicApiClient;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.room.agent.ServerMusicAgent;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.velocity.bridge.CoreBridgeImpl;
import top.gregtao.concerto.velocity.bridge.LoggerImpl;
import top.gregtao.concerto.velocity.command.ConcertoServerCommand;
import top.gregtao.concerto.velocity.network.ConcertoPayload;
import top.gregtao.concerto.velocity.network.ServerMusicNetworkHandler;
import top.gregtao.concerto.velocity.network.room.MusicRoomManager;
import top.gregtao.concerto.velocity.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.velocity.util.I18n;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class ConcertoVelocityPlugin {

    public static Logger LOGGER;
    public static final CoreBridgeImpl CORE_BRIDGE = new CoreBridgeImpl();
    public static final LoggerImpl.Factory LOGGER_FACTORY = new LoggerImpl.Factory();
    public static ConcertoVelocityPlugin INSTANCE;

    private final ProxyServer server;

    @Inject
    public ConcertoVelocityPlugin(ProxyServer server, Logger logger) {
        this.server = server;
        LOGGER = logger;
        INSTANCE = this;
    }

    public ProxyServer getServer() {
        return this.server;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        Concerto.registerCoreBridge(CORE_BRIDGE, LOGGER_FACTORY);

        CommandManager commandManager = this.server.getCommandManager();
        CommandMeta meta = commandManager.metaBuilder("concerto-server")
                .plugin(this)
                .build();
        commandManager.register(meta, ConcertoServerCommand.build(this.server));

        this.server.getChannelRegistrar().register(ConcertoPayload.CHANNEL);

        ServerMusicAgentManager.init();
        ConcertoRunner.run(ConcertoVelocityPlugin::reload);

        ClassLoader classLoader = this.getClass().getClassLoader();
        I18n.INSTANCE.loadFile(Locale.ENGLISH, classLoader.getResourceAsStream("assets/concerto/lang/en_us.json"));
        I18n.INSTANCE.loadFile(Locale.SIMPLIFIED_CHINESE, classLoader.getResourceAsStream("assets/concerto/lang/zh_cn.json"));
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        MusicRoom.ROOMS.clear();
        if (ServerMusicAgent.INSTANCE != null) {
            ServerMusicAgent.INSTANCE.dispose();
            ServerMusicAgent.INSTANCE = null;
        }
        ConcertoRunner.shutdown();
    }

    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent event) {
        // Only send the initial join handshake & agent invite when the player first connects to the proxy.
        // Switching between backend sub-servers keeps the client's Concerto state intact.
        if (event.getPreviousServer() != null) return;

        Player player = event.getPlayer();
        this.server.getScheduler()
                .buildTask(this, () -> {
                    if (player.isActive()) {
                        ServerMusicNetworkHandler.playerJoinHandshake(player);
                    }
                })
                .delay(3, TimeUnit.SECONDS)
                .schedule();
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        MusicRoom.serverOnPlayerDisconnect(event.getPlayer().getUsername(), MusicRoomManager.createServerBridge());
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(ConcertoPayload.CHANNEL)) return;
        // Consume concerto:main messages at the proxy so they are not forwarded to backend servers
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof Player player)) return;

        try {
            ConcertoPayload payload = ConcertoPayload.decode(event.getData());
            ServerMusicNetworkHandler.generalReceiver(payload, player);
        } catch (Exception e) {
            LOGGER.warn("Failed to decode Concerto payload from {}", player.getUsername(), e);
        }
    }

    public static void reload() {
        ServerConfig.INSTANCE.readOptions();
        ClientConfig.INSTANCE.options.kuGouMusicLite = ServerConfig.INSTANCE.options.kuGouMusicLite;
        ClientConfig.INSTANCE.options.neteaseApiServer = ServerConfig.INSTANCE.options.neteaseApiServer;
        PresetPlaylistsConfig.PRESET_RADIOS.read();
        NeteaseCloudApiClient.INSTANCE.readCookie();
        QQMusicApiClient.INSTANCE.readCookie();
        KuGouMusicApiClient.INSTANCE.readCookie();
    }
}
