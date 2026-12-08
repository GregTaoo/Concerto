package top.gregtao.concerto.forge;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import top.gregtao.concerto.ConcertoServer;
import top.gregtao.concerto.bridge.MinecraftServerBridge;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.network.ConcertoPayload;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

@Mod(Concerto.MOD_ID)
public class ForgeMod {

    static class ForgeServerBridge implements MinecraftServerBridge {

        @Override
        public void registerCommand(CommandRegister register) {
            MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                    register.register(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection()));
        }

        @Override
        public void registerResourceReloadListener(ResourceLocation id, Consumer<ResourceManager> listener) {
            MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
                    event.addListener((ResourceManagerReloadListener) listener::accept));
        }

        @Override
        public void registerServerPayloadReceiver(ResourceLocation id, BiConsumer<ConcertoPayload, NetworkingContext> handler) {
            ForgeNetworking.setServerHandler((payload, player) ->
                    handler.accept(payload, new NetworkingContext(player, player.getServer())));
        }

        @Override
        public void sendPayload(ServerPlayer player, ConcertoPayload payload) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            payload.encode(buf);
            player.connection.send(new ClientboundCustomPayloadPacket(ConcertoPayload.ID, buf));
        }

        @Override
        public boolean isDedicatedServer() {
            return FMLEnvironment.dist == Dist.DEDICATED_SERVER;
        }
    }

    public ForgeMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        // Touch the channel during construction; Forge locks the registry afterwards
        ForgeNetworking.CHANNEL.getClass();
        // Same order as Fabric: common/server entrypoint first, then client
        ConcertoServer.initializeServer(new ForgeServerBridge());
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ForgeClient.initialize(modEventBus);
        }
    }
}
