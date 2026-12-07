package top.gregtao.concerto.screen.preview.pane;

import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.api.Likeable;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.enums.OrderType;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.MusicTimestamp;
import top.gregtao.concerto.core.music.lyrics.Lyrics;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-featured Now Playing pane:
 * - Split (Cover + 32-band Pixel LED Equalizer + Synced Lyrics) or Full Lyrics view
 * - Hover time tooltip & drag-to-seek pixel progress bar
 * - Like/Dislike, Share to @a, Track Info modal, Transport controls & Order cycle
 */
public class NowPlayingPane implements WorkspacePane {

    private static final int SPECTRUM_BANDS = 32;

    private final WorkspaceHost host;
    private final float[] spectrumPeaks = new float[SPECTRUM_BANDS];
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private float lyricsScroll = 0f;
    private boolean lyricsOnly = !ClientConfig.INSTANCE.options.displayPlayerScreenCoverAndSpectrum;
    private boolean seekingProgress = false;
    private long dragPreviewMillis = -1L;
    private UiRect progressRect = new UiRect(0, 0, 0, 0);

    public NowPlayingPane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        this.progressRect = new UiRect(0, 0, 0, 0);

        UiRect inner = bounds.inset(UiTheme.SPACE_MD);
        UiRect[] headerSplit = inner.splitTop(UiTheme.HEADER_HEIGHT + 2, UiTheme.SPACE_SM);
        UiRect header = headerSplit[0];
        UiRect[] bodyDeck = headerSplit[1].splitBottom(46, UiTheme.SPACE_SM);
        UiRect body = bodyDeck[0];
        UiRect deck = bodyDeck[1];

        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        MusicMetaData meta = current != null ? current.getMeta() : null;

        // Top header: title + author + right quick action pills (View toggle, Like, Share, Info)
        int rightX = header.right();

        if (current != null) {
            UiRect infoBtn = new UiRect(rightX - 42, header.y() + 3, 42, 18);
            this.btn(ui, infoBtn, Component.translatable("concerto.screen.info").getString(), mouseX, mouseY, false, true,
                    () -> this.host.openTrackInfo(current));
            rightX = infoBtn.x() - 4;

            if (MusicDataPacket.isMusicSafe(current)) {
                UiRect shareBtn = new UiRect(rightX - 44, header.y() + 3, 44, 18);
                this.btn(ui, shareBtn, Component.translatable("concerto.screen.share").getString(), mouseX, mouseY, false, true,
                        () -> ConcertoRunner.run(() -> {
                            try {
                                ClientMusicNetworkHandler.sendC2SMusicData(new MusicDataPacket(current, "@a", false));
                                this.host.showToast("↗ " + meta.title());
                            } catch (Exception e) {
                                this.host.showToast(Component.translatable("concerto.share.error").getString());
                            }
                        }));
                rightX = shareBtn.x() - 4;
            }

            if (current instanceof Likeable likeable) {
                UiRect likeBtn = new UiRect(rightX - 20, header.y() + 3, 20, 18);
                this.btn(ui, likeBtn, "♥", mouseX, mouseY, false, true,
                        () -> ConcertoRunner.run(() -> {
                            boolean ok = likeable.likeIt();
                            this.host.showToast(ok ? "♥ " + meta.title() : Component.translatable("concerto.fail").getString());
                        }));
                rightX = likeBtn.x() - 4;
            }
        }

        String viewLabel = this.lyricsOnly
                ? Component.translatable("concerto.screen.player_view.cover").getString()
                : Component.translatable("concerto.screen.player_view.lyrics").getString();
        int viewW = Math.min(72, Math.max(44, ui.fontWidth(viewLabel) + 12));
        UiRect viewBtn = new UiRect(rightX - viewW, header.y() + 3, viewW, 18);
        this.btn(ui, viewBtn, viewLabel, mouseX, mouseY, this.lyricsOnly, true, () -> {
            this.lyricsOnly = !this.lyricsOnly;
            ClientConfig.INSTANCE.options.displayPlayerScreenCoverAndSpectrum = !this.lyricsOnly;
            ClientConfig.INSTANCE.writeOptions();
            this.lyricsScroll = 0f;
        });
        rightX = viewBtn.x() - 8;

        String title = meta != null ? meta.title() : Component.translatable("concerto.not_playing").getString();
        String author = meta != null ? meta.author() : "";
        int titleMaxW = Math.max(40, rightX - header.x());
        ui.drawEllipsizedText(title, header.x(), header.y() + 2, titleMaxW, UiTheme.TEXT_PRIMARY, false);
        if (!author.isEmpty()) {
            ui.drawEllipsizedText(author, header.x(), header.y() + 14, titleMaxW, UiTheme.TEXT_SECONDARY, false);
        }
        ui.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), UiTheme.DIVIDER);

        // Main body: Split (Cover + Pixel LED Equalizer | Lyrics) or Full Lyrics
        if (this.lyricsOnly) {
            ui.fillPixelPanel(body, UiTheme.CARD_BG, UiTheme.BORDER, false);
            this.renderLyricsPane(ui, body.inset(UiTheme.SPACE_MD), true);
        } else {
            boolean sideBySide = body.w() >= 290;
            UiRect coverArea;
            UiRect lyricsArea;
            if (sideBySide) {
                int leftW = Math.min(186, Math.max(128, body.w() * 42 / 100));
                UiRect[] parts = body.splitLeft(leftW, UiTheme.SPACE_MD);
                coverArea = parts[0];
                lyricsArea = parts[1];
            } else {
                UiRect[] parts = body.splitTop(Math.min(118, body.h() / 2), UiTheme.SPACE_SM);
                coverArea = parts[0];
                lyricsArea = parts[1];
            }

            ui.fillPixelPanel(coverArea, UiTheme.CARD_BG, UiTheme.BORDER, false);
            UiRect coverInner = coverArea.inset(UiTheme.SPACE_SM);
            int spectrumH = Math.min(48, Math.max(22, coverInner.h() / 3));
            int coverSize = Math.max(36, Math.min(coverInner.w() - 8, coverInner.h() - spectrumH - 12));
            UiRect coverFrame = new UiRect(coverInner.centerX() - coverSize / 2, coverInner.y() + 2, coverSize, coverSize);
            ui.renderCover(InGameHudRenderer.COVER_IMAGE, coverFrame, mouseX, mouseY, delta);

            MusicPlayer.INSTANCE.audioSpectrum.update();
            float[] bars = MusicPlayer.INSTANCE.audioSpectrum.getSpectrum(SPECTRUM_BANDS);
            boolean activeAudio = MusicPlayer.INSTANCE.isPlaying() && !MusicPlayerHandler.INSTANCE.isPaused();
            for (int i = 0; i < SPECTRUM_BANDS && i < bars.length; i++) {
                float v = activeAudio ? bars[i] : 0f;
                if (v >= this.spectrumPeaks[i]) {
                    this.spectrumPeaks[i] = v;
                } else {
                    this.spectrumPeaks[i] = Math.max(0f, this.spectrumPeaks[i] - delta * 0.02f);
                }
            }
            UiRect specRect = new UiRect(coverInner.x() + 2, coverInner.bottom() - spectrumH, coverInner.w() - 4, spectrumH);
            ui.drawPixelSpectrum(specRect, activeAudio ? bars : new float[SPECTRUM_BANDS], this.spectrumPeaks);

            ui.fillPixelPanel(lyricsArea, UiTheme.CARD_BG, UiTheme.BORDER, false);
            this.renderLyricsPane(ui, lyricsArea.inset(UiTheme.SPACE_SM), false);
        }

        // Bottom Transport Deck
        this.renderTransportDeck(ui, deck, mouseX, mouseY, bounds.right());
    }

    private void renderLyricsPane(UiGraphics ui, UiRect pane, boolean centered) {
        Lyrics lyrics = MusicPlayer.INSTANCE.currentLyrics;
        Lyrics subLyrics = MusicPlayer.INSTANCE.currentSubLyrics;
        if (lyrics == null || lyrics.isEmpty()) {
            ui.drawCenteredText(Component.translatable("concerto.player.no_lyrics"),
                    pane.centerX(), pane.centerY() - 4, UiTheme.TEXT_MUTED, false);
            return;
        }

        ArrayList<Pair<MusicTimestamp, String>> body = lyrics.getLyricBody();
        ArrayList<Pair<MusicTimestamp, String>> subBody = subLyrics != null ? subLyrics.getLyricBody() : null;
        int activeIndex = lyrics.getCurrentIndex();
        int lineH = subBody != null ? 24 : 15;
        int target = activeIndex * lineH - pane.h() / 2 + lineH / 2;
        this.lyricsScroll += (target - this.lyricsScroll) * 0.16f;

        ui.enableScissor(pane);
        int[] mapping = MusicPlayer.INSTANCE.currentSubLyricsMapping;
        for (int i = 0; i < body.size(); i++) {
            int y = pane.y() + i * lineH - (int) this.lyricsScroll;
            if (y < pane.y() - lineH || y > pane.bottom() + lineH) continue;

            boolean isActive = i == activeIndex;
            int color = isActive ? UiTheme.ACCENT_CYAN : UiTheme.TEXT_SECONDARY;
            String text = body.get(i).getSecond();
            if (centered && ui.fontWidth(text) <= pane.w() - 8) {
                ui.drawCenteredText(text, pane.centerX(), y, color, isActive);
            } else {
                ui.drawEllipsizedText(text, pane.x() + 4, y, pane.w() - 8, color, isActive);
            }

            if (subBody != null && mapping != null && i < mapping.length) {
                int subIdx = mapping[i];
                if (subIdx >= 0 && subIdx < subBody.size()) {
                    int subColor = isActive ? UiTheme.ACCENT_AMBER : UiTheme.TEXT_MUTED;
                    String subText = subBody.get(subIdx).getSecond();
                    if (centered && ui.fontWidth(subText) <= pane.w() - 8) {
                        ui.drawCenteredText(subText, pane.centerX(), y + 11, subColor, false);
                    } else {
                        ui.drawEllipsizedText(subText, pane.x() + 4, y + 11, pane.w() - 8, subColor, false);
                    }
                }
            }
        }
        ui.disableScissor();
    }

    private void renderTransportDeck(UiGraphics ui, UiRect deck, int mouseX, int mouseY, int maxRight) {
        long durationMs = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        long shownMs = this.dragPreviewMillis >= 0
                ? this.dragPreviewMillis
                : MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds();
        double progress = durationMs > 0
                ? (this.dragPreviewMillis >= 0 ? (double) this.dragPreviewMillis / durationMs : MusicPlayer.INSTANCE.progressPercentage)
                : 0.0;

        UiRect barRow = new UiRect(deck.x(), deck.y(), deck.w(), 14);
        String leftTime = MusicTimestamp.ofMilliseconds(shownMs).toShortString();
        String rightTime = durationMs > 0 ? MusicTimestamp.ofMilliseconds(durationMs).toShortString() : "--:--";
        int lw = ui.fontWidth(leftTime) + 6;
        int rw = ui.fontWidth(rightTime) + 6;
        ui.drawText(leftTime, barRow.x(), barRow.y() + 3, UiTheme.TEXT_SECONDARY, false);
        ui.drawRightText(rightTime, barRow.right(), barRow.y() + 3, UiTheme.TEXT_SECONDARY, false);

        UiRect pRect = new UiRect(barRow.x() + lw, barRow.y(), Math.max(20, barRow.w() - lw - rw), 14);
        this.progressRect = pRect;
        boolean hoveredBar = this.seekingProgress || pRect.contains(mouseX, mouseY);
        ui.drawPixelProgressBar(pRect, progress, MusicPlayer.INSTANCE.getBufferedPercentage(), hoveredBar);

        if (hoveredBar && durationMs > 0 && pRect.w() > 0) {
            double ratio = Math.max(0.0, Math.min(1.0, (double) (mouseX - pRect.x()) / pRect.w()));
            long hoverMs = this.seekingProgress && this.dragPreviewMillis >= 0
                    ? this.dragPreviewMillis : (long) (durationMs * ratio);
            ui.drawPixelTooltip(mouseX, pRect.y() - 16, MusicTimestamp.ofMilliseconds(hoverMs).toShortString(), maxRight);
        }

        int ctrlY = deck.y() + 20;
        boolean canControl = PlayerPermissions.canControlPlayback();
        int btnW = 24;
        int gap = 4;
        int groupW = btnW * 3 + gap * 2;
        int startX = deck.centerX() - groupW / 2;

        this.btn(ui, new UiRect(startX, ctrlY, btnW, 20), "⏮", mouseX, mouseY, false, canControl,
                () -> MusicPlayerHandler.INSTANCE.playPreviousAsync());

        boolean paused = MusicPlayerHandler.INSTANCE.isPaused();
        this.btn(ui, new UiRect(startX + btnW + gap, ctrlY, btnW, 20), paused ? "▶" : "⏸", mouseX, mouseY, !paused, canControl,
                () -> MusicPlayerHandler.INSTANCE.tryForcePause(!MusicPlayerHandler.INSTANCE.isPaused()));

        this.btn(ui, new UiRect(startX + (btnW + gap) * 2, ctrlY, btnW, 20), "⏭", mouseX, mouseY, false, canControl,
                () -> MusicPlayerHandler.INSTANCE.playNextAsync(1));

        OrderType order = MusicPlayerHandler.INSTANCE.getOrderType();
        int orderW = Math.min(96, Math.max(54, startX - deck.x() - 8));
        this.btn(ui, new UiRect(deck.x(), ctrlY, orderW, 20), order.getName(), mouseX, mouseY, false, canControl, () -> {
            OrderType[] vals = OrderType.values();
            MusicPlayerHandler.INSTANCE.setOrderType(vals[(order.ordinal() + 1) % vals.length]);
        });

        String hint = MusicPlayer.INSTANCE.isPreparing()
                ? Component.translatable("concerto.player.preparing").getString()
                : MusicPlayer.INSTANCE.isSeeking()
                ? Component.translatable("concerto.player.buffering").getString() : "";
        if (!hint.isEmpty()) {
            ui.drawRightText(hint, deck.right() - 26, ctrlY + 6, UiTheme.ACCENT_AMBER, false);
        }
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawCenteredText(label, r.centerX(), r.centerY() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    private boolean seekAt(double mouseX, boolean commit) {
        long durationMs = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        if (durationMs <= 0 || this.progressRect.w() <= 0
                || !PlayerPermissions.canControlPlayback() || !MusicPlayer.INSTANCE.canSeekCurrentMusic()) {
            this.dragPreviewMillis = -1;
            return false;
        }
        double ratio = Math.max(0.0, Math.min(1.0, (mouseX - this.progressRect.x()) / this.progressRect.w()));
        long targetMs = (long) (durationMs * ratio);
        if (commit) {
            this.dragPreviewMillis = -1;
            MusicPlayer.INSTANCE.seekToMillisecondsAsync(targetMs);
        } else {
            this.dragPreviewMillis = targetMs;
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (this.progressRect.w() > 0 && this.progressRect.contains(mouseX, mouseY)) {
            if (this.seekAt(mouseX, false)) {
                this.seekingProgress = true;
                return true;
            }
        }
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.seekingProgress && button == 0) {
            return this.seekAt(mouseX, false);
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.seekingProgress && button == 0) {
            this.seekingProgress = false;
            return this.seekAt(mouseX, true);
        }
        return false;
    }
}
