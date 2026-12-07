package top.gregtao.concerto.velocity.network;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;
import top.gregtao.concerto.core.api.MusicJsonParsers;
import top.gregtao.concerto.core.config.PresetPlaylistsConfig;
import top.gregtao.concerto.core.config.ServerConfig;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.velocity.ConcertoVelocityPlugin;
import top.gregtao.concerto.velocity.command.ConcertoServerCommand;
import top.gregtao.concerto.velocity.network.room.MusicRoomManager;
import top.gregtao.concerto.velocity.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.velocity.util.ComponentUtil;

import java.util.*;

public class ServerMusicNetworkHandler {

    public static final int WAIT_LIST_MAX_SIZE = 300;
    public static final Map<UUID, MusicDataPacket> WAIT_AUDITION = Collections.synchronizedMap(new LinkedHashMap<>());

    private static ProxyServer server() {
        return ConcertoVelocityPlugin.INSTANCE.getServer();
    }

    public static boolean hasAdminPermission(CommandSource source) {
        return source.hasPermission("concerto.admin");
    }

    private static String sourceName(@Nullable CommandSource source) {
        if (source == null) return "???";
        if (source instanceof Player player) return player.getUsername();
        return "CONSOLE";
    }

    public static void removeFirst() {
        Map.Entry<UUID, MusicDataPacket> removed = null;
        synchronized (WAIT_AUDITION) {
            Iterator<Map.Entry<UUID, MusicDataPacket>> iterator = WAIT_AUDITION.entrySet().iterator();
            if (iterator.hasNext()) {
                removed = iterator.next();
                iterator.remove();
            }
        }
        if (removed != null) {
            sendS2CAuditionSyncData(removed.getKey(), removed.getValue(), true);
        }
    }

    public static void generalReceiver(ConcertoPayload payload, Player sender) {
        switch (payload.channel) {
            case MUSIC_DATA -> musicDataReceiver(payload, sender);
            case MUSIC_ROOM -> MusicRoomManager.serverReceiver(payload, sender);
            case MUSIC_AGENT -> ServerMusicAgentManager.serverReceiver(payload, sender);
        }
    }

    public static void passAudition(@Nullable CommandSource auditor, UUID uuid) {
        MusicDataPacket packet = WAIT_AUDITION.remove(uuid);
        if (packet != null) {
            boolean success = sendS2CMusicData(packet, true);
            if (auditor != null) {
                if (success) {
                    auditor.sendMessage(Component.translatable("concerto.audit.pass",
                            Component.text(packet.from), Component.text(packet.music.getMeta().title())));
                } else {
                    auditor.sendMessage(Component.translatable("concerto.share.s2c_failed", Component.text(uuid.toString())));
                }
            }
            ConcertoVelocityPlugin.LOGGER.info("Auditor {} passed request from {}: {} to {}",
                    sourceName(auditor), packet.from, packet.music.getMeta().title(), packet.to);
            sendS2CAuditionSyncData(uuid, packet, true);
        } else if (auditor != null) {
            auditor.sendMessage(Component.translatable("concerto.audit.uuid_not_found"));
        }
    }

    public static void rejectAll(@Nullable CommandSource auditor) {
        List<MusicDataPacket> rejected;
        synchronized (WAIT_AUDITION) {
            rejected = new ArrayList<>(WAIT_AUDITION.values());
            WAIT_AUDITION.clear();
        }
        for (MusicDataPacket packet : rejected) {
            server().getPlayer(packet.from).ifPresent(player ->
                    player.sendMessage(Component.translatable("concerto.share.rejected",
                            Component.text(packet.music.getMeta().title()))));
        }
        if (auditor != null) {
            auditor.sendMessage(Component.translatable("concerto.audit.reject",
                    Component.text("ALL"), Component.text("ALL")));
        }
        ConcertoVelocityPlugin.LOGGER.info("Auditor {} rejected all request", sourceName(auditor));
    }

    public static void rejectAudition(@Nullable CommandSource auditor, UUID uuid) {
        MusicDataPacket packet = WAIT_AUDITION.remove(uuid);
        if (packet != null) {
            Optional<Player> player = server().getPlayer(packet.from);
            String title = packet.music.getMeta().title();
            player.ifPresent(p -> p.sendMessage(Component.translatable("concerto.share.rejected", Component.text(title))));
            if (auditor != null) {
                auditor.sendMessage(Component.translatable(
                        "concerto.audit.reject",
                        Component.text(player.map(Player::getUsername).orElse("an unknown player")),
                        Component.text(title)));
            }
            ConcertoVelocityPlugin.LOGGER.info("Auditor {} rejected request from {}: {} to {}",
                    sourceName(auditor), packet.from, title, packet.to);
            sendS2CAuditionSyncData(uuid, packet, true);
        } else if (auditor != null) {
            auditor.sendMessage(Component.translatable("concerto.audit.uuid_not_found"));
        }
    }

    public static void sendAuditionSyncPacket(UUID uuid, Player player, MusicDataPacket packet, boolean isDelete) {
        ConcertoPayload payload = new ConcertoPayload(ConcertoPayload.Channel.AUDITION_SYNC,
                (isDelete ? "DEL;" : "ADD;") + uuid + ";" +
                        (isDelete ? "QwQ" : Objects.requireNonNull(MusicJsonParsers.to(packet.music)).toString()));
        sendPluginMessage(player, payload);
    }

    public static void sendS2CAuditionSyncData(UUID uuid, MusicDataPacket packet, boolean isDelete) {
        for (Player player : server().getAllPlayers()) {
            if (hasAdminPermission(player)) {
                sendAuditionSyncPacket(uuid, player, packet, isDelete);
            }
        }
    }

    public static void sendS2CAllAuditionData(Player player) {
        if (!hasAdminPermission(player)) return;
        List<Map.Entry<UUID, MusicDataPacket>> snapshot;
        synchronized (WAIT_AUDITION) {
            snapshot = new ArrayList<>(WAIT_AUDITION.entrySet());
        }
        for (Map.Entry<UUID, MusicDataPacket> entry : snapshot) {
            sendAuditionSyncPacket(entry.getKey(), player, entry.getValue(), false);
        }
    }

    public static void sendS2CPresetRadiosPacket(Player player) {
        ConcertoPayload payload = new ConcertoPayload(ConcertoPayload.Channel.PRESET_RADIOS,
                PresetPlaylistsConfig.PRESET_RADIOS.toString());
        sendPluginMessage(player, payload);
    }

    public static boolean sendS2CMusicData(MusicDataPacket packet, boolean audit) {
        if (!packet.isS2C) {
            throw new RuntimeException("Not an S2C music data packet");
        }

        ConcertoPayload payload = packet.toPacket();
        ConcertoVelocityPlugin.LOGGER.info("Trying to send music request to {}", packet.to);

        if (packet.to.equals("@a")) {
            for (Player target : server().getAllPlayers()) {
                sendPluginMessage(target, payload);
            }
        } else {
            Player target = server().getPlayer(packet.to).orElse(null);
            Player from = server().getPlayer(packet.from).orElse(null);
            if (target == null) {
                if (from != null) {
                    from.sendMessage(Component.translatable("concerto.share.s2c_player_not_found",
                            Component.text(packet.to)));
                }
                ConcertoVelocityPlugin.LOGGER.warn("Target not found, failed to send.");
                return false;
            } else {
                sendPluginMessage(target, payload);
                if (audit && from != null) {
                    from.sendMessage(Component.translatable("concerto.share.audition_passed",
                            Component.text(packet.to), Component.text(packet.music.getMeta().title())));
                }
            }
        }
        ConcertoVelocityPlugin.LOGGER.info("Successfully.");
        return true;
    }

    public static void musicDataReceiver(ConcertoPayload payload, Player sender) {
        try {
            MusicDataPacket packet = MusicDataPacket.fromPacket(payload, false);
            if (packet != null && packet.music != null) {
                if (!playerExist(packet.to)) {
                    sender.sendMessage(Component.translatable("concerto.share.c2s_player_not_found",
                            Component.text(packet.to)));
                    ConcertoVelocityPlugin.LOGGER.info("Received a music request from {} to an unknown player",
                            sender.getUsername());
                } else {
                    packet.from = sender.getUsername();
                    packet.isS2C = true;

                    boolean audit = ServerConfig.INSTANCE.options.auditionRequired && packet.to.equals("@a");
                    boolean success = true;

                    if (audit) {
                        UUID uuid = UUID.randomUUID();
                        for (Player player : server().getAllPlayers()) {
                            if (hasAdminPermission(player)) {
                                player.sendMessage(ComponentUtil.PAGE_SPLIT);
                                player.sendMessage(ConcertoServerCommand.chatMessageBuilder(
                                        uuid, packet.from, packet.music.getMeta().title()));
                                player.sendMessage(ComponentUtil.PAGE_SPLIT);
                                sendAuditionSyncPacket(uuid, player, packet, false);
                            }
                        }
                        WAIT_AUDITION.put(uuid, packet);
                        if (WAIT_AUDITION.size() > WAIT_LIST_MAX_SIZE) {
                            removeFirst();
                        }
                    } else {
                        success = sendS2CMusicData(packet, false);
                    }

                    sender.sendMessage(Component.translatable(
                            "concerto.share." + (success ? "success" : "failed") + (audit ? "_audit" : ""),
                            Component.text(packet.music.getMeta().title())));

                    MusicMetaData meta = packet.music.getMeta();
                    ConcertoVelocityPlugin.LOGGER.info("Received a music request {} - {} from {} to {}",
                            meta.getSource(), meta.title(), sender.getUsername(), packet.to);
                }
            } else {
                sender.sendMessage(Component.translatable("concerto.share.error"));
                ConcertoVelocityPlugin.LOGGER.warn("Received an unknown music data packet from {}",
                        sender.getUsername());
            }
        } catch (Exception e) {
            ConcertoVelocityPlugin.LOGGER.warn("Received an unsafe music data packet from {}",
                    sender.getUsername());
        }
    }

    public static void playerJoinHandshake(Player player) {
        ConcertoPayload payload = new ConcertoPayload(ConcertoPayload.Channel.HANDSHAKE,
                ConcertoPayload.HANDSHAKE_STRING + "CallJoin:" + player.getUsername()
                        + (ServerConfig.INSTANCE.options.serverMusicAgent
                        && ServerConfig.INSTANCE.options.agentInviteWhenJoin ? ":Invite" : ""));
        sendPluginMessage(player, payload);
        sendS2CAllAuditionData(player);
        sendS2CPresetRadiosPacket(player);
    }

    public static boolean playerExist(String name) {
        return name.equals("@a") || server().getPlayer(name).isPresent();
    }

    public static void sendPluginMessage(Player player, ConcertoPayload payload) {
        if (player != null && player.isActive()) {
            player.sendPluginMessage(ConcertoPayload.CHANNEL, payload.encode());
        }
    }
}
