package top.gregtao.concerto.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import top.gregtao.concerto.bridge.MinecraftClientBridge;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.screen.ConcertoIndexScreen;
import top.gregtao.concerto.screen.MusicPlayerScreen;
import top.gregtao.concerto.screen.modern.ConcertoWorkspaceScreen;

public class ConcertoHotkeys {

    public static KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Concerto.MOD_ID, "hotkey"));

    public static KeyMapping MAIN_PLAYLIST, INDEX_SCREEN, NEXT_MUSIC, PAUSE_RESUME;

    public static void register(MinecraftClientBridge bridge) {
        MAIN_PLAYLIST = bridge.registerKeyMapping(new KeyMapping(
                "concerto.hotkey.main_music_list",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_U,
                CATEGORY
        ));
        INDEX_SCREEN = bridge.registerKeyMapping(new KeyMapping(
                "concerto.hotkey.index",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_I,
                CATEGORY
        ));
        NEXT_MUSIC = bridge.registerKeyMapping(new KeyMapping(
                "concerto.screen.next",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_N,
                CATEGORY
        ));
        PAUSE_RESUME = bridge.registerKeyMapping(new KeyMapping(
                "concerto.screen.pause_resume",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                CATEGORY
        ));
        bridge.registerEndOfTickListener(client -> {
            if (MAIN_PLAYLIST.consumeClick()) {
                if (ClientConfig.INSTANCE.options.modernUi) {
                    client.gui.setScreen(new ConcertoWorkspaceScreen(ConcertoWorkspaceScreen.WorkspaceTab.NOW_PLAYING, null));
                } else {
                    ConcertoWorkspaceScreen.openLegacyWithPrompt(
                            new MusicPlayerScreen(null),
                            ConcertoWorkspaceScreen.WorkspaceTab.NOW_PLAYING,
                            null
                    );
                }
            } else if (INDEX_SCREEN.consumeClick()) {
                if (ClientConfig.INSTANCE.options.modernUi) {
                    client.gui.setScreen(new ConcertoWorkspaceScreen(ConcertoWorkspaceScreen.WorkspaceTab.QUEUE, null));
                } else {
                    ConcertoWorkspaceScreen.openLegacyWithPrompt(
                            new ConcertoIndexScreen(null),
                            ConcertoWorkspaceScreen.WorkspaceTab.QUEUE,
                            null
                    );
                }
            } else if (NEXT_MUSIC.consumeClick()) {
                MusicPlayerHandler.INSTANCE.playNextAsync(1);
            } else if (PAUSE_RESUME.consumeClick()) {
                if (MusicPlayer.INSTANCE.started) {
                    boolean paused = MusicPlayerHandler.INSTANCE.isPaused();
                    MusicPlayerHandler.INSTANCE.tryForcePause(!paused);
                }
            }
        });
    }
}
