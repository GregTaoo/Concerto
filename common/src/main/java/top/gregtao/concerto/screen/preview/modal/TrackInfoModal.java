package top.gregtao.concerto.screen.preview.modal;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import top.gregtao.concerto.core.api.Likeable;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.MusicTimestamp;
import top.gregtao.concerto.core.music.lyrics.Lyrics;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;
import top.gregtao.concerto.screen.widget.URLImageWidget;

import java.util.ArrayList;
import java.util.List;

/**
 * Inline modern pixel-art modal displaying track cover, metadata, scrollable lyrics,
 * and quick actions (Play, Add, Like, Share, Copy Link).
 */
public class TrackInfoModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final Music music;
    private final URLImageWidget coverWidget;
    private final List<String> lyricLines = new ArrayList<>();
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private volatile boolean loadingLyrics = true;
    private double scroll = 0;
    private UiRect modalRect = new UiRect(0, 0, 0, 0);
    private UiRect lyricsViewport = new UiRect(0, 0, 0, 0);

    public TrackInfoModal(WorkspaceHost host, Music music) {
        this.host = host;
        this.music = music;
        this.coverWidget = new URLImageWidget(64, 64, 0, 0, null, false);
        ConcertoRunner.run(() -> {
            if (!music.isMetaLoaded()) music.load();
            MusicMetaData meta = music.getMeta();
            if (meta != null && meta.headPictureUrl() != null && !meta.headPictureUrl().isEmpty()) {
                this.coverWidget.setUrl(meta.headPictureUrl());
                this.coverWidget.loadImage(true, false);
            }
            try {
                Pair<Lyrics, Lyrics> pair = music.getLyrics();
                List<String> lines = new ArrayList<>();
                if (pair != null && pair.getFirst() != null && !pair.getFirst().isEmpty()) {
                    for (Pair<MusicTimestamp, String> entry : pair.getFirst().getLyricBody()) {
                        lines.add(entry.getSecond());
                    }
                }
                Minecraft.getInstance().execute(() -> {
                    this.lyricLines.clear();
                    this.lyricLines.addAll(lines);
                    this.loadingLyrics = false;
                });
            } catch (Exception e) {
                this.loadingLyrics = false;
            }
        });
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        this.coverWidget.close();
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        // Dimmed backdrop
        ui.fill(screenBounds, 0xA805080D);

        int mw = Math.min(440, screenBounds.w() - 32);
        int mh = Math.min(270, screenBounds.h() - 32);
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillPixelPanel(this.modalRect, UiTheme.RAIL_BG, UiTheme.BORDER_ACCENT, true);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        UiRect[] topSplit = inner.splitTop(22, UiTheme.SPACE_SM);
        UiRect header = topSplit[0];
        UiRect[] bodyFooter = topSplit[1].splitBottom(24, UiTheme.SPACE_SM);
        UiRect body = bodyFooter[0];
        UiRect footer = bodyFooter[1];

        MusicMetaData meta = this.music.getMeta();
        String title = meta != null ? meta.title() : "...";
        ui.drawEllipsizedText(title, header.x(), header.y() + 4, header.w() - 28, UiTheme.ACCENT_CYAN, false);

        UiRect closeBtn = new UiRect(header.right() - 20, header.y(), 20, 18);
        this.btn(ui, closeBtn, "✕", mouseX, mouseY, false, true, this.host::closeModal);
        ui.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), UiTheme.DIVIDER);

        // Body: Left cover+meta | Right lyrics
        int leftW = Math.min(130, Math.max(96, body.w() * 34 / 100));
        UiRect[] cols = body.splitLeft(leftW, UiTheme.SPACE_MD);
        UiRect left = cols[0];
        UiRect right = cols[1];

        int coverSz = Math.min(left.w() - 8, Math.min(92, left.h() - 56));
        if (coverSz >= 32) {
            ui.renderCover(this.coverWidget, new UiRect(left.centerX() - coverSz / 2, left.y(), coverSz, coverSz), mouseX, mouseY, delta);
        }
        int my = left.y() + coverSz + 8;
        if (meta != null) {
            ui.drawEllipsizedText(meta.author(), left.x(), my, left.w(), UiTheme.TEXT_PRIMARY, false);
            my += 12;
            ui.drawEllipsizedText(meta.getSource(), left.x(), my, left.w(), UiTheme.TEXT_SECONDARY, false);
            my += 12;
            if (meta.getDuration() != null) {
                ui.drawText(meta.getDuration().toShortString(), left.x(), my, UiTheme.TEXT_MUTED, false);
            }
        }

        ui.fillPixelPanel(right, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.lyricsViewport = right.inset(6);
        int lineH = 13;
        int contentH = this.lyricLines.size() * lineH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.lyricsViewport.h()), this.scroll));

        ui.enableScissor(this.lyricsViewport);
        if (this.loadingLyrics) {
            ui.drawCenteredText(Component.translatable("concerto.loading"),
                    this.lyricsViewport.centerX(), this.lyricsViewport.centerY() - 4, UiTheme.ACCENT_CYAN, false);
        } else if (this.lyricLines.isEmpty()) {
            ui.drawCenteredText(Component.translatable("concerto.player.no_lyrics"),
                    this.lyricsViewport.centerX(), this.lyricsViewport.centerY() - 4, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < this.lyricLines.size(); i++) {
                int ly = this.lyricsViewport.y() + i * lineH - (int) this.scroll;
                if (ly + lineH < this.lyricsViewport.y() || ly > this.lyricsViewport.bottom()) continue;
                ui.drawEllipsizedText(this.lyricLines.get(i), this.lyricsViewport.x(), ly,
                        this.lyricsViewport.w() - 6, UiTheme.TEXT_SECONDARY, false);
            }
        }
        ui.disableScissor();
        ui.drawScrollbar(this.lyricsViewport, contentH, this.scroll);

        // Footer actions
        int fx = footer.x();
        int bw = 54;
        this.btn(ui, new UiRect(fx, footer.y() + 2, bw, 20), "▶ " + Component.translatable("concerto.screen.play").getString(),
                mouseX, mouseY, true, true, () -> {
                    if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) {
                        ServerMusicAgentManager.clientAddMusic(this.music);
                    } else {
                        MusicPlayerHandler.INSTANCE.addMusicHereAsync(this.music, true);
                    }
                    this.host.showToast("▶ " + title);
                    this.host.closeModal();
                });
        fx += bw + 4;

        this.btn(ui, new UiRect(fx, footer.y() + 2, bw, 20), "+ " + Component.translatable("concerto.screen.add").getString(),
                mouseX, mouseY, false, true, () -> {
                    MusicPlayerHandler.INSTANCE.addMusicAsync(this.music, false);
                    this.host.showToast("+ " + title);
                });
        fx += bw + 4;

        if (this.music instanceof Likeable likeable) {
            this.btn(ui, new UiRect(fx, footer.y() + 2, 24, 20), "♥", mouseX, mouseY, false, true,
                    () -> ConcertoRunner.run(() -> {
                        boolean ok = likeable.likeIt();
                        this.host.showToast(ok ? "♥ " + title : Component.translatable("concerto.fail").getString());
                    }));
            fx += 28;
        }

        if (MusicDataPacket.isMusicSafe(this.music)) {
            this.btn(ui, new UiRect(fx, footer.y() + 2, 52, 20), Component.translatable("concerto.screen.share").getString(),
                    mouseX, mouseY, false, true, () -> ConcertoRunner.run(() -> {
                        try {
                            ClientMusicNetworkHandler.sendC2SMusicData(new MusicDataPacket(this.music, "@a", false));
                            this.host.showToast("↗ " + title);
                        } catch (Exception e) {
                            this.host.showToast(Component.translatable("concerto.share.error").getString());
                        }
                    }));
            fx += 56;
        }

        String link = this.music.getLink();
        if (link != null && !link.isEmpty()) {
            this.btn(ui, new UiRect(footer.right() - 68, footer.y() + 2, 68, 20),
                    Component.translatable("concerto.screen.copy_link").getString(), mouseX, mouseY, false, true, () -> {
                        Minecraft.getInstance().keyboardHandler.setClipboard(link);
                        this.host.showToast(Component.translatable("concerto.screen.copy_link").getString());
                    });
        }
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawCenteredText(label, r.centerX(), r.centerY() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        if (!this.modalRect.contains(mouseX, mouseY)) {
            this.host.closeModal();
            return true;
        }
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        if (this.lyricsViewport.contains(mouseX, mouseY)) {
            this.scroll = Math.max(0, this.scroll - verticalDelta * 22.0);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        return false;
    }
}
