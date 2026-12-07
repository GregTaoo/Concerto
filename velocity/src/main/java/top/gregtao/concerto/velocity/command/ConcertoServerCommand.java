package top.gregtao.concerto.velocity.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import top.gregtao.concerto.core.config.CacheManager;
import top.gregtao.concerto.core.http.kugou.KuGouMusicApiClient;
import top.gregtao.concerto.core.http.netease.NeteaseCloudApiClient;
import top.gregtao.concerto.core.http.qq.QQMusicApiClient;
import top.gregtao.concerto.core.room.agent.ServerMusicAgent;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.velocity.ConcertoVelocityPlugin;
import top.gregtao.concerto.velocity.network.MusicDataPacket;
import top.gregtao.concerto.velocity.network.ServerMusicNetworkHandler;
import top.gregtao.concerto.velocity.util.ComponentUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ConcertoServerCommand {

    public static BrigadierCommand build(ProxyServer server) {
        LiteralCommandNode<CommandSource> node = BrigadierCommand.literalArgumentBuilder("concerto-server")
                .then(
                        BrigadierCommand.literalArgumentBuilder("audit")
                                .requires(ServerMusicNetworkHandler::hasAdminPermission)
                                .then(
                                        BrigadierCommand.requiredArgumentBuilder("uuid", StringArgumentType.word())
                                                .executes(context -> {
                                                    UUID uuid = parseUuid(context.getSource(), StringArgumentType.getString(context, "uuid"));
                                                    if (uuid != null) {
                                                        ServerMusicNetworkHandler.passAudition(context.getSource(), uuid);
                                                    }
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                )
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("reject")
                                                .then(
                                                        BrigadierCommand.requiredArgumentBuilder("uuid", StringArgumentType.word())
                                                                .executes(context -> {
                                                                    UUID uuid = parseUuid(context.getSource(), StringArgumentType.getString(context, "uuid"));
                                                                    if (uuid != null) {
                                                                        ServerMusicNetworkHandler.rejectAudition(context.getSource(), uuid);
                                                                    }
                                                                    return Command.SINGLE_SUCCESS;
                                                                })
                                                )
                                                .then(
                                                        BrigadierCommand.literalArgumentBuilder("all")
                                                                .executes(context -> {
                                                                    ServerMusicNetworkHandler.rejectAll(context.getSource());
                                                                    return Command.SINGLE_SUCCESS;
                                                                })
                                                )
                                )
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("list")
                                                .then(
                                                        BrigadierCommand.requiredArgumentBuilder("page", IntegerArgumentType.integer(1))
                                                                .executes(context -> {
                                                                    CommandSource source = context.getSource();
                                                                    int requestedPage = IntegerArgumentType.getInteger(context, "page");
                                                                    ConcertoRunner.run(() -> {
                                                                        List<Map.Entry<UUID, MusicDataPacket>> entries;
                                                                        synchronized (ServerMusicNetworkHandler.WAIT_AUDITION) {
                                                                            entries = new ArrayList<>(ServerMusicNetworkHandler.WAIT_AUDITION.entrySet());
                                                                        }
                                                                        int maxPage = Math.max(1, (int) Math.ceil(entries.size() / 10f));
                                                                        int page = Math.min(requestedPage, maxPage);
                                                                        source.sendMessage(ComponentUtil.PAGE_SPLIT);
                                                                        int start = 10 * (page - 1);
                                                                        int end = Math.min(10 * page, entries.size());
                                                                        for (int i = start; i < end; ++i) {
                                                                            Map.Entry<UUID, MusicDataPacket> entry = entries.get(i);
                                                                            MusicDataPacket packet = entry.getValue();
                                                                            source.sendMessage(Component.text((i + 1) + ". ").append(chatMessageBuilder(
                                                                                    entry.getKey(), packet.from, packet.music.getMeta().title()
                                                                            )));
                                                                        }
                                                                        source.sendMessage(ComponentUtil.PAGE_SPLIT);
                                                                    });
                                                                    return Command.SINGLE_SUCCESS;
                                                                })
                                                )
                                )
                )
                .then(
                        BrigadierCommand.literalArgumentBuilder("reload")
                                .requires(ServerMusicNetworkHandler::hasAdminPermission)
                                .executes(context -> {
                                    ConcertoVelocityPlugin.reload();
                                    return Command.SINGLE_SUCCESS;
                                })
                )
                .then(
                        BrigadierCommand.literalArgumentBuilder("reload-cookie")
                                .requires(ServerMusicNetworkHandler::hasAdminPermission)
                                .executes(context -> {
                                    NeteaseCloudApiClient.INSTANCE.readCookie();
                                    QQMusicApiClient.INSTANCE.readCookie();
                                    KuGouMusicApiClient.INSTANCE.readCookie();
                                    return Command.SINGLE_SUCCESS;
                                })
                )
                .then(
                        BrigadierCommand.literalArgumentBuilder("clean-cache")
                                .requires(ServerMusicNetworkHandler::hasAdminPermission)
                                .executes(context -> {
                                    CacheManager.cleanAllCache();
                                    return Command.SINGLE_SUCCESS;
                                })
                )
                .then(
                        BrigadierCommand.literalArgumentBuilder("fetch-radios")
                                .requires(source -> source instanceof Player)
                                .executes(context -> {
                                    if (context.getSource() instanceof Player player) {
                                        ServerMusicNetworkHandler.sendS2CPresetRadiosPacket(player);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })
                )
                .then(
                        BrigadierCommand.literalArgumentBuilder("agent")
                                .requires(ServerMusicNetworkHandler::hasAdminPermission)
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("reset")
                                                .executes(context -> {
                                                    ServerMusicAgent.INSTANCE.reset();
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                )
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("cut")
                                                .executes(context -> {
                                                    ServerMusicAgent.INSTANCE.schedulePlayNext(0, false);
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                )
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("stop")
                                                .executes(context -> {
                                                    ServerMusicAgent.INSTANCE.stop();
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                )
                                .then(
                                        BrigadierCommand.literalArgumentBuilder("start")
                                                .executes(context -> {
                                                    ServerMusicAgent.INSTANCE.start();
                                                    return Command.SINGLE_SUCCESS;
                                                })
                                )
                )
                .build();

        return new BrigadierCommand(node);
    }

    private static UUID parseUuid(CommandSource source, String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            source.sendMessage(Component.translatable("concerto.audit.uuid_not_found"));
            return null;
        }
    }

    public static Component chatMessageBuilder(UUID uuid, String name, String title) {
        return Component.translatable("concerto.audit.message", Component.text(name), Component.text(title))
                .append(Component.text("  ["))
                .append(Component.translatable("concerto.accept")
                        .clickEvent(ClickEvent.runCommand("/concerto-server audit " + uuid))
                        .color(TextColor.color(5635925)))
                .append(Component.text("]"))
                .append(Component.text("  ["))
                .append(Component.translatable("concerto.reject")
                        .clickEvent(ClickEvent.runCommand("/concerto-server audit reject " + uuid))
                        .color(TextColor.color(16733525)))
                .append(Component.text("]"));
    }
}
