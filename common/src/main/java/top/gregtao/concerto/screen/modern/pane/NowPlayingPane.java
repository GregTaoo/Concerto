package top.gregtao.concerto.screen.modern.pane;

import com.mojang.blaze3d.platform.InputConstants;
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
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal, Minecraft-natural Now Playing pane:
 * - Open two-column layout (vertically centered cover + title + equalizer | borderless synced lyrics)
 * - Clean transport strip with hover-seekable progress bar and pixel-drawn controls
 */
public class NowPlayingPane implements WorkspacePane {

    private static final int SPECTRUM_BANDS = 24;

    private final WorkspaceHost host;
    private final float[] spectrumBars = new float[SPECTRUM_BANDS];
    private final float[] spectrumPeaks = new float[SPECTRUM_BANDS];
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final InGameHudRenderer.ScrollingText titleScroll = new InGameHudRenderer.ScrollingText();

    private float rotationAngle = 0f;
    private long lastRotationNanos = 0L;
    private float lyricsScroll = 0f;
    private long manualScrollUntil = 0L;
    private UiRect lyricsViewport = new UiRect(0, 0, 0, 0);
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

        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);
        UiRect[] split = inner.splitBottom(44, UiTheme.SPACE_SM);
        UiRect body = split[0];
        UiRect deck = split[1];

        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        MusicMetaData meta = current != null ? current.getMeta() : null;

        if (this.lyricsOnly) {
            this.renderLyricsPane(ui, body, true);
        } else {
            int leftW = Math.min(200, Math.max(128, body.w() * 40 / 100));
            UiRect[] cols = body.splitLeft(leftW, 17);
            UiRect left = cols[0];
            UiRect right = cols[1];

            // Subtle vertical hairline aligned to the shared top/bottom of both columns
            int divX = left.right() + 8;
            int topAlignY = body.y() + 6;
            ui.fill(divX, topAlignY, divX + 1, body.bottom() - 6, UiTheme.HAIRLINE);

            // Left column: cover + title + author aligned to topAlignY, equalizer anchored at bottom
            long now = System.nanoTime();
            boolean activeAudio = current != null && MusicPlayer.INSTANCE.isPlaying()
                    && !MusicPlayer.INSTANCE.isSeeking() && !MusicPlayerHandler.INSTANCE.isPaused();
            if (activeAudio && ClientConfig.INSTANCE.options.coverImgRotate && this.lastRotationNanos > 0L) {
                double dtSec = Math.min(0.1, (now - this.lastRotationNanos) / 1_000_000_000.0);
                this.rotationAngle = (float) ((this.rotationAngle + dtSec * 18.0) % 360.0);
            }
            this.lastRotationNanos = now;
            int spectrumH = current != null ? 24 : 0;
            int textBlockH = (meta != null && meta.author() != null && !meta.author().isEmpty()) ? 24 : 12;
            int availForCoverAndText = (body.bottom() - 6) - topAlignY - (spectrumH > 0 ? spectrumH + 10 : 0);
            int maxCoverH = Math.max(44, availForCoverAndText - textBlockH - 10);
            int coverSz = Math.min(108, Math.min(left.w() - 16, maxCoverH));

            int groupH = coverSz + 10 + textBlockH;
            int extraSlack = Math.max(0, (availForCoverAndText - groupH) / 2);
            int groupTop = topAlignY + extraSlack;

            UiRect coverFrame = new UiRect(left.centerX() - coverSz / 2, groupTop, coverSz, coverSz);
            float rot = ClientConfig.INSTANCE.options.coverImgRotate ? this.rotationAngle : 0f;
            ui.renderCover(InGameHudRenderer.COVER_IMAGE, coverFrame, current != null, rot, mouseX, mouseY, delta);

            String title = meta != null ? meta.title() : Component.translatable("concerto.not_playing").getString();
            int titleY = coverFrame.bottom() + 10;
            int titleMaxW = Math.max(40, left.w() - 8);
            int titleW = ui.fontWidth(title);
            if (titleW <= titleMaxW) {
                ui.drawCenteredEllipsizedText(title, new UiRect(left.x(), titleY, left.w(), 10),
                        current != null ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, current != null);
            } else {
                this.titleScroll.setMaxWidth(titleMaxW);
                this.titleScroll.setWidth(titleW);
                this.titleScroll.tick(ClientConfig.INSTANCE.options.scrollingTextSpeed);
                int tx = left.x() + 4;
                ui.enableScissor(new UiRect(tx, titleY - 1, titleMaxW, 12));
                ui.drawText(title, tx + this.titleScroll.getDx(), titleY, UiTheme.TEXT_PRIMARY, true);
                ui.disableScissor();
            }

            if (meta != null && meta.author() != null && !meta.author().isEmpty()) {
                ui.drawCenteredEllipsizedText(meta.author(), new UiRect(left.x(), titleY + 12, left.w(), 10),
                        UiTheme.TEXT_SECONDARY, false);
            }

            if (current != null) {
                MusicPlayer.INSTANCE.audioSpectrum.update();
                float[] raw = MusicPlayer.INSTANCE.audioSpectrum.getSpectrum(SPECTRUM_BANDS);
                for (int i = 0; i < SPECTRUM_BANDS; i++) {
                    float rawVal = (activeAudio && i < raw.length && !Float.isNaN(raw[i])) ? Math.max(0f, raw[i]) : 0f;
                    float scaled = rawVal > 0f ? Math.min(1f, (float) (0.9 * Math.log10(1.0 + rawVal * 60.0))) : 0f;
                    this.spectrumBars[i] += (scaled - this.spectrumBars[i]) * 0.45f;
                    if (this.spectrumBars[i] >= this.spectrumPeaks[i]) {
                        this.spectrumPeaks[i] = this.spectrumBars[i];
                    } else {
                        this.spectrumPeaks[i] = Math.max(0f, this.spectrumPeaks[i] - delta * 0.025f);
                    }
                }
                UiRect specRect = new UiRect(left.x() + 6, body.bottom() - 6 - spectrumH, left.w() - 12, spectrumH);
                ui.drawPixelSpectrum(specRect, this.spectrumBars, this.spectrumPeaks);
            }

            // Right column: full-height lyrics starting at the exact same topAlignY
            UiRect lyricsRect = new UiRect(right.x(), topAlignY, right.w(), Math.max(20, (body.bottom() - 6) - topAlignY));
            this.renderLyricsPane(ui, lyricsRect, false);
        }

        // Bottom Transport Strip (includes View / Share / Info actions cleanly on the right)
        this.renderTransportDeck(ui, new UiRect(deck.x(), deck.y() + 4, deck.w(), deck.h() - 4), current, mouseX, mouseY, bounds.right() + 20);
    }

    private void renderLyricsPane(UiGraphics ui, UiRect pane, boolean centered) {
        this.lyricsViewport = pane;
        Lyrics lyrics = MusicPlayer.INSTANCE.currentLyrics;
        Lyrics subLyrics = MusicPlayer.INSTANCE.currentSubLyrics;
        if (lyrics == null || lyrics.isEmpty()) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.player.no_lyrics").getString(),
                    pane, UiTheme.TEXT_MUTED, false);
            return;
        }

        ArrayList<Pair<MusicTimestamp, String>> body = lyrics.getLyricBody();
        ArrayList<Pair<MusicTimestamp, String>> subBody = subLyrics != null ? subLyrics.getLyricBody() : null;
        int activeIndex = lyrics.getCurrentIndex();
        int lineH = subBody != null ? 24 : 16;
        if (System.currentTimeMillis() >= this.manualScrollUntil) {
            int target = activeIndex * lineH - pane.h() / 2 + lineH / 2;
            this.lyricsScroll += (target - this.lyricsScroll) * 0.16f;
        }

        long nowMs = MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds();
        MusicTimestamp dur = MusicPlayer.INSTANCE.currentMeta == null ? null : MusicPlayer.INSTANCE.currentMeta.getDuration();
        top.gregtao.concerto.core.enums.TextAlignment align = centered
                ? top.gregtao.concerto.core.enums.TextAlignment.CENTER
                : top.gregtao.concerto.core.enums.TextAlignment.LEFT;
        int areaX = pane.x() + 2;
        int areaW = Math.max(20, pane.w() - 4);
        int anchorX = centered ? pane.centerX() : areaX;

        ui.enableScissor(pane);
        int[] mapping = MusicPlayer.INSTANCE.currentSubLyricsMapping;
        for (int i = 0; i < body.size(); i++) {
            int y = pane.y() + i * lineH - (int) this.lyricsScroll;
            if (y < pane.y() - lineH || y > pane.bottom() + lineH) continue;

            boolean isActive = i == activeIndex;
            int color = isActive ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED;
            String text = body.get(i).getSecond();
            if (isActive && ui.fontWidth(text) > areaW) {
                long ls = lyrics.getLineStartMilliseconds(i);
                long le = lyrics.getLineEndMilliseconds(i, dur);
                InGameHudRenderer.renderTimedScrollableText(ui.raw(), Component.literal(text), align,
                        anchorX, y, areaX, areaW, ls, nowMs, le, color, true);
            } else if (centered && ui.fontWidth(text) <= areaW) {
                ui.drawCenteredText(text, pane.centerX(), y, color, isActive);
            } else {
                ui.drawEllipsizedText(text, areaX, y, areaW, color, isActive);
            }

            if (subBody != null && mapping != null && i < mapping.length) {
                int subIdx = mapping[i];
                if (subIdx >= 0 && subIdx < subBody.size()) {
                    int subColor = isActive ? UiTheme.TEXT_SECONDARY : UiTheme.TEXT_DISABLED;
                    String subText = subBody.get(subIdx).getSecond();
                    if (isActive && ui.fontWidth(subText) > areaW) {
                        long sls = subLyrics.getLineStartMilliseconds(subIdx);
                        long sle = subLyrics.getLineEndMilliseconds(subIdx, dur);
                        InGameHudRenderer.renderTimedScrollableText(ui.raw(), Component.literal(subText), align,
                                anchorX, y + 11, areaX, areaW, sls, nowMs, sle, subColor, false);
                    } else if (centered && ui.fontWidth(subText) <= areaW) {
                        ui.drawCenteredText(subText, pane.centerX(), y + 11, subColor, false);
                    } else {
                        ui.drawEllipsizedText(subText, areaX, y + 11, areaW, subColor, false);
                    }
                }
            }
        }
        ui.disableScissor();
    }

    private void renderTransportDeck(UiGraphics ui, UiRect deck, Music current, int mouseX, int mouseY, int maxRight) {
        long durationMs = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        long shownMs = this.dragPreviewMillis >= 0
                ? this.dragPreviewMillis
                : MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds();
        double progress = durationMs > 0
                ? (this.dragPreviewMillis >= 0 ? (double) this.dragPreviewMillis / durationMs : MusicPlayer.INSTANCE.progressPercentage)
                : 0.0;

        UiRect barRow = new UiRect(deck.x(), deck.y(), deck.w(), 12);
        String leftTime = MusicTimestamp.ofMilliseconds(shownMs).toShortString();
        String rightTime = durationMs > 0 ? MusicTimestamp.ofMilliseconds(durationMs).toShortString() : "--:--";
        int lw = ui.fontWidth(leftTime) + 8;
        int rw = ui.fontWidth(rightTime) + 8;
        int timeY = ui.textCenterY(barRow);
        ui.drawText(leftTime, barRow.x(), timeY, UiTheme.TEXT_MUTED, false);
        ui.drawRightText(rightTime, barRow.right(), timeY, UiTheme.TEXT_MUTED, false);

        UiRect pRect = new UiRect(barRow.x() + lw, barRow.y(), Math.max(20, barRow.w() - lw - rw), 12);
        this.progressRect = pRect;
        boolean hoveredBar = durationMs > 0 && (this.seekingProgress || pRect.contains(mouseX, mouseY));
        ui.drawProgressBar(pRect, progress, MusicPlayer.INSTANCE.getBufferedPercentage(), hoveredBar);

        if (hoveredBar && pRect.w() > 0) {
            double ratio = Math.max(0.0, Math.min(1.0, (double) (mouseX - pRect.x()) / pRect.w()));
            long hoverMs = this.seekingProgress && this.dragPreviewMillis >= 0
                    ? this.dragPreviewMillis : (long) (durationMs * ratio);
            ui.drawTooltip(mouseX, pRect.y() - 16, MusicTimestamp.ofMilliseconds(hoverMs).toShortString(), maxRight);
        }

        int ctrlY = deck.bottom() - 20;
        boolean hasTrack = current != null && (MusicPlayer.INSTANCE.started || MusicPlayer.INSTANCE.isOpened());
        boolean canPlayPause = PlayerPermissions.canControlPlayback() && hasTrack;
        boolean canPrev = PlayerPermissions.canChangeMusicIndex() && MusicPlayerHandler.INSTANCE.canPlayPrevious();
        boolean canNext = PlayerPermissions.canChangeMusicIndex() && !MusicPlayerHandler.INSTANCE.isEmpty();
        boolean canOrder = PlayerPermissions.canChangeOrderType();
        int btnW = 24;
        int gap = 6;
        int groupW = btnW * 3 + gap * 2;
        int startX = deck.centerX() - groupW / 2;

        UiRect prevRect = new UiRect(startX, ctrlY, btnW, 20);
        this.iconBtn(ui, prevRect, mouseX, mouseY, false, canPrev,
                (g, cx, cy, col) -> UiIcons.drawPrev(g, cx, cy, col),
                () -> MusicPlayerHandler.INSTANCE.playPreviousAsync());

        boolean paused = !hasTrack || MusicPlayerHandler.INSTANCE.isPaused();
        UiRect playRect = new UiRect(startX + btnW + gap, ctrlY, btnW, 20);
        this.iconBtn(ui, playRect, mouseX, mouseY, true, canPlayPause,
                (g, cx, cy, col) -> {
                    if (paused) UiIcons.drawPlay(g, cx, cy, col);
                    else UiIcons.drawPause(g, cx, cy, col);
                },
                () -> MusicPlayerHandler.INSTANCE.tryForcePause(!MusicPlayerHandler.INSTANCE.isPaused()));

        UiRect nextRect = new UiRect(startX + (btnW + gap) * 2, ctrlY, btnW, 20);
        this.iconBtn(ui, nextRect, mouseX, mouseY, false, canNext,
                (g, cx, cy, col) -> UiIcons.drawNext(g, cx, cy, col),
                () -> MusicPlayerHandler.INSTANCE.playNextAsync(1));

        OrderType order = MusicPlayerHandler.INSTANCE.getOrderType();
        String orderLbl = order.getName();
        int orderW = Math.min(startX - deck.x() - 8, Math.max(44, ui.fontWidth(orderLbl) + 14));
        UiRect orderRect = new UiRect(deck.x(), ctrlY, orderW, 20);
        boolean orderHov = canOrder && orderRect.contains(mouseX, mouseY);
        ui.drawButton(orderRect, orderLbl, orderHov, false, canOrder);
        if (canOrder) {
            this.clicks.add(Pair.of(orderRect, () -> {
                OrderType[] vals = OrderType.values();
                MusicPlayerHandler.INSTANCE.setOrderType(vals[(order.ordinal() + 1) % vals.length]);
            }));
        }

        // Right side of transport row: View toggle, Share, Info (sits cleanly left of Volume icon)
        int rx = deck.right() - 24;
        int minRightStart = nextRect.right() + 8;

        if (current != null) {
            String infoLbl = Component.translatable("concerto.screen.info").getString();
            int iw = ui.fontWidth(infoLbl) + 10;
            if (rx - iw >= minRightStart) {
                UiRect infoBtn = new UiRect(rx - iw, ctrlY, iw, 20);
                this.ghostBtn(ui, infoBtn, infoLbl, mouseX, mouseY, false, () -> this.host.openTrackInfo(current));
                rx = infoBtn.x() - 4;
            }
            if (MusicDataPacket.isMusicSafe(current)) {
                String shareLbl = Component.translatable("concerto.modern.share").getString();
                int sw = ui.fontWidth(shareLbl) + 10;
                if (rx - sw >= minRightStart) {
                    UiRect shareBtn = new UiRect(rx - sw, ctrlY, sw, 20);
                    this.ghostBtn(ui, shareBtn, shareLbl, mouseX, mouseY, false, () -> this.host.openShareTrack(current));
                    rx = shareBtn.x() - 4;
                }
            }
        }

        String viewLbl = this.lyricsOnly
                ? Component.translatable("concerto.screen.player_view.cover").getString()
                : Component.translatable("concerto.screen.player_view.lyrics").getString();
        int vw = ui.fontWidth(viewLbl) + 10;
        if (rx - vw >= minRightStart) {
            UiRect viewBtn = new UiRect(rx - vw, ctrlY, vw, 20);
            this.ghostBtn(ui, viewBtn, viewLbl, mouseX, mouseY, this.lyricsOnly, () -> {
                this.lyricsOnly = !this.lyricsOnly;
                ClientConfig.INSTANCE.options.displayPlayerScreenCoverAndSpectrum = !this.lyricsOnly;
                ClientConfig.INSTANCE.writeOptions();
                this.lyricsScroll = 0f;
            });
            rx = viewBtn.x() - 6;
        }

        String hint = MusicPlayer.INSTANCE.isPreparing()
                ? Component.translatable("concerto.player.preparing").getString()
                : MusicPlayer.INSTANCE.isSeeking()
                ? Component.translatable("concerto.player.buffering").getString() : "";
        if (!hint.isEmpty() && rx - ui.fontWidth(hint) >= minRightStart) {
            ui.drawRightText(hint, rx, ui.textCenterY(orderRect), UiTheme.ACCENT_GOLD, false);
        }
    }

    @FunctionalInterface
    private interface IconPainter {
        void paint(UiGraphics ui, int cx, int cy, int color);
    }

    private void iconBtn(UiGraphics ui, UiRect r, int mx, int my, boolean framed, boolean enabled,
                         IconPainter painter, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        if (framed) {
            ui.fillSurface(r, hov ? UiTheme.BTN_ACTIVE : UiTheme.BTN_BG,
                    hov ? UiTheme.BORDER_FOCUS : UiTheme.BORDER);
        } else if (hov) {
            ui.fill(r, UiTheme.SURFACE_HOVER);
        }
        int col = !enabled ? UiTheme.TEXT_DISABLED
                : (hov || framed ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
        painter.paint(ui, r.centerX(), r.centerY(), col);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    private void ghostBtn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        if (hov || active) {
            ui.fill(r, active ? UiTheme.SURFACE_ACTIVE : UiTheme.SURFACE_HOVER);
        }
        ui.drawCenteredEllipsizedText(label, r,
                active || hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, active);
        this.clicks.add(Pair.of(r, onClick));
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
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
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
        if (this.seekingProgress && button == InputConstants.MOUSE_BUTTON_LEFT) {
            return this.seekAt(mouseX, false);
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        if (this.lyricsViewport.contains(mouseX, mouseY)) {
            this.lyricsScroll -= (float) (verticalDelta * 22.0);
            this.manualScrollUntil = System.currentTimeMillis() + 3000L;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.seekingProgress && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.seekingProgress = false;
            return this.seekAt(mouseX, true);
        }
        return false;
    }
}
