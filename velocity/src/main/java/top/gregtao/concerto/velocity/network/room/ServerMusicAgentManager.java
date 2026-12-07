package top.gregtao.concerto.velocity.network.room;

import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import top.gregtao.concerto.core.room.agent.ServerMusicAgent;
import top.gregtao.concerto.velocity.ConcertoVelocityPlugin;
import top.gregtao.concerto.velocity.network.ConcertoPayload;
import top.gregtao.concerto.velocity.util.ComponentUtil;

public class ServerMusicAgentManager {

    public static void sendVote2Member(Player player) {
        player.sendMessage(ComponentUtil.PAGE_SPLIT);
        player.sendMessage(Component.translatable("concerto.agent.vote")
                .append(Component.text("  ["))
                .append(Component.translatable("concerto.accept")
                        .clickEvent(ClickEvent.runCommand("/musicroom agent vote true"))
                        .color(TextColor.color(5635925)))
                .append(Component.text("]"))
                .append(Component.text("  ["))
                .append(Component.translatable("concerto.reject")
                        .clickEvent(ClickEvent.runCommand("/musicroom agent vote false"))
                        .color(TextColor.color(16733525)))
                .append(Component.text("]")));
        player.sendMessage(ComponentUtil.PAGE_SPLIT);
    }

    public static void serverReceiver(ConcertoPayload payload, Player player) {
        String[] args = payload.string.split(":", 2);
        if (args.length != 2) {
            ConcertoVelocityPlugin.LOGGER.error("Invalid arguments for server receiver: {}", payload.string);
            return;
        }

        ServerMusicAgent.handleServerCommand(args[0], args[1], player.getUsername());
    }

    public static void init() {
        ServerMusicAgent.init(playerName ->
                ConcertoVelocityPlugin.INSTANCE.getServer().getPlayer(playerName)
                        .ifPresent(ServerMusicAgentManager::sendVote2Member),
                MusicRoomManager.createServerBridge());
    }
}
