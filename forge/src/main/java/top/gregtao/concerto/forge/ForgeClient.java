package top.gregtao.concerto.forge;

import io.netty.buffer.Unpooled;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.bridge.MinecraftClientBridge;
import top.gregtao.concerto.network.ConcertoPayload;

import java.util.function.Consumer;

final class ForgeClient {

    static class ForgeClientBridge implements MinecraftClientBridge {

        private final IEventBus modEventBus;

        ForgeClientBridge(IEventBus modEventBus) {
            this.modEventBus = modEventBus;
        }

        @Override
        public void registerClientCommand(ClientCommandRegister register) {
            MinecraftForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) ->
                    register.register(event.getDispatcher(), event.getBuildContext()));
        }

        @Override
        public void registerResourceReloadListener(ResourceLocation id, Consumer<ResourceManager> listener) {
            this.modEventBus.addListener((RegisterClientReloadListenersEvent event) ->
                    event.registerReloadListener((ResourceManagerReloadListener) listener::accept));
        }

        @Override
        public KeyMapping registerKeyMapping(KeyMapping keyMapping) {
            this.modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(keyMapping));
            return keyMapping;
        }

        @Override
        public void registerEndOfTickListener(Consumer<Minecraft> listener) {
            MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
                if (event.phase == TickEvent.Phase.END) {
                    listener.accept(Minecraft.getInstance());
                }
            });
        }

        @Override
        public void registerClientPayloadReceiver(ResourceLocation id, Consumer<ConcertoPayload> handler) {
            ForgeNetworking.setClientHandler(handler);
        }

        @Override
        public void sendPayload(ConcertoPayload payload) {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection == null || !ForgeNetworking.CHANNEL.isRemotePresent(connection.getConnection())) {
                return;
            }
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            payload.encode(buf);
            connection.send(new ServerboundCustomPayloadPacket(ConcertoPayload.ID, buf));
        }
    }

    private ForgeClient() {
    }

    static void initialize(IEventBus modEventBus) {
        ConcertoClient.initializeClient(new ForgeClientBridge(modEventBus));
    }
}
