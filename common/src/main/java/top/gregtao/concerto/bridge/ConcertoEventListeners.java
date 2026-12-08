package top.gregtao.concerto.bridge;

import net.minecraft.client.Minecraft;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.event.ConcertoEvents;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.screen.modern.ui.CurrentCover;

public class ConcertoEventListeners {

    public static void registerClientListeners() {

        ConcertoEvents.ON_PLAYER_START.subscribe(() -> {
            Minecraft client = Minecraft.getInstance();
            client.getMusicManager().stopPlaying();
            ConcertoClient.syncPlayerVolume();
        });

        ConcertoEvents.ON_MUSIC_INFO_RESET.subscribe(() -> {
            CurrentCover.IMAGE.close();
            CurrentCover.IMAGE.setUrl(null);
        });

        ConcertoEvents.ON_MUSIC_INFO_UPDATE.subscribe(() -> {
            if (!MusicPlayer.INSTANCE.currentMeta.headPictureUrl().isEmpty()) {
                CurrentCover.IMAGE.setUrl(MusicPlayer.INSTANCE.currentMeta.headPictureUrl());
                // This event fires on the Concerto-Loader thread before the
                // engine gets the session; a synchronous download here (with
                // retries) would delay the start of audio by seconds
                CurrentCover.IMAGE.loadAsync(true, ClientConfig.INSTANCE.options.coverImgInCircle);
            }
        });
    }
}
