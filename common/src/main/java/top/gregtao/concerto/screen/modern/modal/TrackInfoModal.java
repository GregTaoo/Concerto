package top.gregtao.concerto.screen.modern.modal;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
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
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;
import top.gregtao.concerto.screen.widget.URLImageWidget;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal, Minecraft-natural inline modal displaying track cover, metadata,
 * scrollable lyrics, and quick actions.
 */
public class TrackInfoModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final Music music;
    private final URLImageWidget coverWidget;
    private final List<String> lyricLines = new ArrayList<>();
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private volatile boolean loadingLyrics = true;
    private final UiScrollbar scrollbar = new UiScrollbar();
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
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        int mw = Math.min(440, screenBounds.w() - 32);
        int mh = Math.min(256, screenBounds.h() - 32);
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        UiRect[] topSplit = inner.splitTop(22, UiTheme.SPACE_SM);
        UiRect header = topSplit[0];
        UiRect[] bodyFooter = topSplit[1].splitBottom(24, UiTheme.SPACE_SM);
        UiRect body = bodyFooter[0];
        UiRect footer = bodyFooter[1];

        MusicMetaData meta = this.music.getMeta();
        String title = meta != null ? meta.title() : "...";
        ui.drawEllipsizedText(title, header.x(), ui.textCenterY(header), header.w() - 26, UiTheme.TEXT_PRIMARY, true);

        UiRect closeBtn = new UiRect(header.right() - 20, header.centerY() - 10, 20, 20);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(closeBtn, this.host::closeModal));
        ui.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), UiTheme.HAIRLINE);

        int leftW = Math.min(130, Math.max(96, body.w() * 34 / 100));
        UiRect[] cols = body.splitLeft(leftW, 13);
        UiRect left = cols[0];
        UiRect right = cols[1];
        ui.fill(left.right() + 6, body.y(), left.right() + 7, body.bottom(), UiTheme.HAIRLINE);

        int coverSz = Math.min(left.w() - 4, Math.min(92, left.h() - 52));
        if (coverSz >= 32) {
            ui.renderCover(this.coverWidget, new UiRect(left.centerX() - coverSz / 2, left.y(), coverSz, coverSz),
                    meta != null && meta.headPictureUrl() != null && !meta.headPictureUrl().isEmpty(), mouseX, mouseY, delta);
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

        this.lyricsViewport = right;
        int lineH = 14;
        int contentH = this.lyricLines.size() * lineH;
        this.scrollbar.updateBounds(this.lyricsViewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        ui.enableScissor(this.lyricsViewport);
        if (this.loadingLyrics) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.loading").getString(),
                    this.lyricsViewport, UiTheme.TEXT_SECONDARY, false);
        } else if (this.lyricLines.isEmpty()) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.player.no_lyrics").getString(),
                    this.lyricsViewport, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < this.lyricLines.size(); i++) {
                int ly = this.lyricsViewport.y() + i * lineH - scrollPx;
                if (ly + lineH < this.lyricsViewport.y() || ly > this.lyricsViewport.bottom()) continue;
                ui.drawEllipsizedText(this.lyricLines.get(i), this.lyricsViewport.x(), ly,
                        this.lyricsViewport.w() - 10, UiTheme.TEXT_SECONDARY, false);
            }
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);

        ui.fill(footer.x(), footer.y() - 3, footer.right(), footer.y() - 2, UiTheme.HAIRLINE);
        int fx = footer.x();
        int fy = footer.bottom() - UiTheme.CONTROL_HEIGHT;

        String playLbl = Component.translatable("concerto.screen.play").getString();
        int playW = Math.max(48, ui.fontWidth(playLbl) + 14);
        UiRect playBtn = new UiRect(fx, fy, playW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(playBtn, playLbl, playBtn.contains(mouseX, mouseY), true, true);
        this.clicks.add(Pair.of(playBtn, () -> {
            if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) {
                ServerMusicAgentManager.clientAddMusic(this.music);
            } else {
                MusicPlayerHandler.INSTANCE.addMusicHereAsync(this.music, true, () -> {
                    if (MusicPlayerHandler.INSTANCE.isPaused()) {
                        MusicPlayerHandler.INSTANCE.tryForcePause(false);
                    }
                });
            }
            this.host.showToast(Component.translatable("concerto.modern.toast.playing", title).getString());
            this.host.closeModal();
        }));
        fx += playW + 4;

        String addLbl = "+ " + Component.translatable("concerto.screen.add").getString();
        int addW = Math.max(48, ui.fontWidth(addLbl) + 14);
        UiRect addBtn = new UiRect(fx, fy, addW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(addBtn, addLbl, addBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(addBtn, () -> {
            MusicPlayerHandler.INSTANCE.addMusicAsync(this.music, false);
            this.host.showToast(Component.translatable("concerto.modern.toast.added", title).getString());
        }));
        fx += addW + 4;

        if (MusicDataPacket.isMusicSafe(this.music)) {
            String shareLbl = Component.translatable("concerto.modern.share").getString();
            int sw = Math.max(44, ui.fontWidth(shareLbl) + 14);
            UiRect shareBtn = new UiRect(fx, fy, sw, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(shareBtn, shareLbl, shareBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(shareBtn, () -> this.host.openShareTrack(this.music)));
        }

        String link = this.music.getLink();
        if (link != null && !link.isEmpty()) {
            String copyLbl = Component.translatable("concerto.screen.copy_link").getString();
            int cw = Math.max(58, ui.fontWidth(copyLbl) + 14);
            UiRect copyBtn = new UiRect(footer.right() - cw, fy, cw, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(copyBtn, copyLbl, copyBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(copyBtn, () -> {
                Minecraft.getInstance().keyboardHandler.setClipboard(link);
                this.host.showToast(Component.translatable("concerto.modern.toast.copied").getString());
            }));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (this.scrollbar.mouseClicked(mouseX, mouseY, button)) return true;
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
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return this.scrollbar.mouseDragged(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.scrollbar.mouseReleased(button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        this.scrollbar.mouseScrolled(mouseX, mouseY, verticalDelta);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        return false;
    }
}
