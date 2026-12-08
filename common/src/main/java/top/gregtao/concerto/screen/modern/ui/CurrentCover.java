package top.gregtao.concerto.screen.modern.ui;

/**
 * Cover art of the track that is currently playing, shared by the HUD, the workspace dock and Now Playing.
 * Loaded by the music-info listeners whenever the current track changes.
 */
public final class CurrentCover {

    public static final RemoteImage IMAGE = new RemoteImage(320, 320);

    private CurrentCover() {
    }
}
