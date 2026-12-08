package top.gregtao.concerto.forge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import top.gregtao.concerto.network.ConcertoPayload;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Raw custom-payload channel {@code concerto:main}. An event channel (not a
 * SimpleChannel) keeps the wire format identical to Fabric and Paper: no
 * discriminator byte is prepended, and the version predicates accept a missing
 * remote so vanilla / plugin servers stay joinable.
 */
final class ForgeNetworking {

    static final EventNetworkChannel CHANNEL = NetworkRegistry.ChannelBuilder.named(ConcertoPayload.ID)
            .networkProtocolVersion(() -> ConcertoPayload.VERSION)
            .clientAcceptedVersions(version -> true)
            .serverAcceptedVersions(version -> true)
            .eventNetworkChannel();

    private static volatile Consumer<ConcertoPayload> clientHandler;
    private static volatile BiConsumer<ConcertoPayload, ServerPlayer> serverHandler;

    static {
        CHANNEL.addListener(ForgeNetworking::onPayload);
    }

    private ForgeNetworking() {
    }

    static void setClientHandler(Consumer<ConcertoPayload> handler) {
        clientHandler = handler;
    }

    static void setServerHandler(BiConsumer<ConcertoPayload, ServerPlayer> handler) {
        serverHandler = handler;
    }

    private static void onPayload(NetworkEvent event) {
        FriendlyByteBuf buf = event.getPayload();
        if (buf == null) return;
        NetworkEvent.Context context = event.getSource().get();
        // Runs on the netty thread: decode before the buf is released, then hop
        // to the game thread like the other loaders do
        if (context.getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
            Consumer<ConcertoPayload> handler = clientHandler;
            if (handler != null) {
                ConcertoPayload payload = ConcertoPayload.decode(buf);
                context.enqueueWork(() -> handler.accept(payload));
            }
            context.setPacketHandled(true);
        } else if (context.getDirection() == NetworkDirection.PLAY_TO_SERVER) {
            BiConsumer<ConcertoPayload, ServerPlayer> handler = serverHandler;
            ServerPlayer player = context.getSender();
            if (handler != null && player != null) {
                ConcertoPayload payload = ConcertoPayload.decode(buf);
                context.enqueueWork(() -> handler.accept(payload, player));
            }
            context.setPacketHandled(true);
        }
    }
}
