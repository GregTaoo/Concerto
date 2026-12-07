package top.gregtao.concerto.screen.modern.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.enums.TextAlignment;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.MusicTimestamp;
import top.gregtao.concerto.core.music.lyrics.Lyrics;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.UiIcons;
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;
import top.gregtao.concerto.screen.widget.URLImageWidget;

import java.util.Locale;

/**
 * Modern, Minecraft-natural In-Game HUD Renderer:
 * - Two persisted card styles:
 *   - COMPACT: ultra-clean minimal card (scrolling title + full-width artist + 2px progress line, no cover/timestamps)
 *   - FANCY: airy ultra-transparent glass card (rotating cover + scrolling title + artist + timestamps + live mini equalizer + progress line)
 * - Minimal Lyrics Bar with time-synced scrolling & auto 9-point alignment
 * - 100% Vulkan / Blaze3D safe (pure GuiGraphics 2D primitives, zero GuiGraphicsAccessor)
 */
public final class ModernHudRenderer {

    public static final int COMPACT_WIDTH = 156;
    public static final int COMPACT_HEIGHT = 26;
    public static final int FANCY_WIDTH = 180;
    public static final int FANCY_HEIGHT = 38;
    public static final int LYRICS_MIN_WIDTH = 160;

    private static final int MINI_SPECTRUM_BANDS = 12;
    private static final float[] MINI_BARS = new float[MINI_SPECTRUM_BANDS];
    private static final float[] MINI_PEAKS = new float[MINI_SPECTRUM_BANDS];

    private static URLImageWidget squareCover = null;
    private static String squareCoverUrl = "";

    private static float coverRotation = 0f;
    private static long lastFrameNanos = 0L;

    // Smooth wall-clock marquee scrollers (framerate-independent, short 1.2s pause)
    private static final MarqueeState TITLE_MARQUEE = new MarqueeState();
    private static final MarqueeState SUB_MARQUEE = new MarqueeState();

    private static final class MarqueeState {
        private String lastText = "";
        private double elapsedSec = 0.0;

        int offset(String text, int textWidth, int maxWidth, double dtSec, float speed) {
            if (text == null || textWidth <= maxWidth) {
                this.lastText = text != null ? text : "";
                this.elapsedSec = 0.0;
                return 0;
            }
            if (!text.equals(this.lastText)) {
                this.lastText = text;
                this.elapsedSec = 0.0;
            } else {
                this.elapsedSec += dtSec;
            }
            int overflow = textWidth - maxWidth;
            double pxPerSec = Math.max(10.0, 26.0 * Math.max(0.25f, speed));
            double pauseSec = 1.2;
            double travelSec = overflow / pxPerSec;
            double cycle = pauseSec + travelSec + pauseSec + travelSec;
            double t = this.elapsedSec % cycle;
            if (t < pauseSec) {
                return 0;
            }
            t -= pauseSec;
            if (t < travelSec) {
                return -(int) Math.round(t * pxPerSec);
            }
            t -= travelSec;
            if (t < pauseSec) {
                return -overflow;
            }
            t -= pauseSec;
            return -(int) Math.round(overflow - t * pxPerSec);
        }
    }

    private ModernHudRenderer() {}

    public static UiRect resolveAnchoredRect(ClientConfig.PositionXYSupplier sup, int screenW, int screenH, int boxW, int boxH) {
        double xp = sup.getX().getPercentage();
        double yp = sup.getY().getPercentage();
        int ax = (int) Math.round(screenW * xp) + sup.getX().getDelta();
        int ay = (int) Math.round(screenH * yp) + sup.getY().getDelta();

        int x = xp <= 0.25 ? ax : (xp >= 0.75 ? ax - boxW : ax - boxW / 2);
        int y = yp <= 0.25 ? ay : (yp >= 0.75 ? ay - boxH : ay - boxH / 2);

        x = Math.max(0, Math.min(Math.max(0, screenW - boxW), x));
        y = Math.max(0, Math.min(Math.max(0, screenH - boxH), y));
        return new UiRect(x, y, boxW, boxH);
    }

    public static String encodeAnchoredPos(UiRect box, int screenW, int screenH) {
        double cx = box.x() + box.w() / 2.0;
        double cy = box.y() + box.h() / 2.0;

        double xp;
        int xd;
        if (cx < screenW / 3.0) {
            xp = 0.0;
            xd = box.x();
        } else if (cx > screenW * 2.0 / 3.0) {
            xp = 1.0;
            xd = box.right() - screenW;
        } else {
            xp = 0.5;
            xd = (int) Math.round(cx - screenW / 2.0);
        }

        double yp;
        int yd;
        if (cy < screenH / 3.0) {
            yp = 0.0;
            yd = box.y();
        } else if (cy > screenH * 2.0 / 3.0) {
            yp = 1.0;
            yd = box.bottom() - screenH;
        } else {
            yp = 0.5;
            yd = (int) Math.round(cy - screenH / 2.0);
        }

        return formatAxis(xp, xd) + "," + formatAxis(yp, yd);
    }

    public static String anchorNameKey(ClientConfig.PositionXYSupplier sup) {
        double xp = sup.getX().getPercentage();
        double yp = sup.getY().getPercentage();
        String v = yp <= 0.25 ? "t" : (yp >= 0.75 ? "b" : "m");
        String h = xp <= 0.25 ? "l" : (xp >= 0.75 ? "r" : "c");
        return "concerto.modern.hud.anchor." + v + h;
    }

    private static String formatAxis(double pct, int delta) {
        if (delta == 0) return String.format(Locale.ROOT, "%.1f", pct);
        return String.format(Locale.ROOT, "%.1f%s%d", pct, delta > 0 ? "+" : "", delta);
    }

    private static double stepFrameDeltaSec() {
        long now = System.nanoTime();
        double dt = lastFrameNanos > 0L ? Math.min(0.1, (now - lastFrameNanos) / 1_000_000_000.0) : 0.0;
        lastFrameNanos = now;
        return dt;
    }

    public static void render(GuiGraphicsExtractor raw, int mouseX, int mouseY, float delta, boolean previewMode) {
        Minecraft mc = Minecraft.getInstance();
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;

        if (!previewMode) {
            if (!MusicPlayer.INSTANCE.isPlaying()) return;
            if (opt.hideWhenChat && mc.gui.screen() instanceof ChatScreen) return;
        }

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        UiGraphics ui = new UiGraphics(raw, mc.font);

        double dtSec = stepFrameDeltaSec();
        boolean playing = MusicPlayer.INSTANCE.isPlaying() && !MusicPlayerHandler.INSTANCE.isPaused();
        if (playing && opt.coverImgRotate) {
            coverRotation = (float) ((coverRotation + dtSec * 18.0) % 360.0);
        }

        if (opt.displayMusicDetails || opt.displayCoverImg || opt.displayTimeProgress || previewMode) {
            renderMusicCardInternal(ui, sw, sh, mouseX, mouseY, delta, dtSec, previewMode);
        }
        if (opt.displayLyrics || opt.displaySubLyrics || previewMode) {
            renderLyricsBar(ui, sw, sh, previewMode);
        }
    }

    public static UiRect getCardRect(int screenW, int screenH) {
        boolean fancy = ClientConfig.INSTANCE.options.modernHudStyle == ClientConfig.ModernHudStyle.FANCY;
        int w = fancy ? FANCY_WIDTH : COMPACT_WIDTH;
        int h = fancy ? FANCY_HEIGHT : COMPACT_HEIGHT;
        return resolveAnchoredRect(ClientConfig.INSTANCE.modernHudCardPosSupplier, screenW, screenH, w, h);
    }

    public static UiRect getLyricsRect(UiGraphics ui, int screenW, int screenH, boolean previewMode) {
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;
        String[] texts = getLyricLines(previewMode);
        int mainW = opt.displayLyrics && !texts[0].isEmpty() ? ui.fontWidth(texts[0]) : 0;
        int subW = opt.displaySubLyrics && !texts[1].isEmpty() ? ui.fontWidth(texts[1]) : 0;
        int boxW = Math.min(screenW - 24, Math.max(LYRICS_MIN_WIDTH, Math.max(mainW, subW) + 20));
        boolean hasSub = (opt.displaySubLyrics && !texts[1].isEmpty()) || previewMode;
        int boxH = hasSub ? 26 : 16;
        return resolveAnchoredRect(config.modernHudLyricsPosSupplier, screenW, screenH, boxW, boxH);
    }

    private static String[] getLyricLines(boolean previewMode) {
        if (MusicPlayer.INSTANCE.isPlaying()) {
            String[] texts = MusicPlayerHandler.INSTANCE.getDisplayTexts();
            String l1 = texts.length > 0 && texts[0] != null ? texts[0] : "";
            String l2 = texts.length > 1 && texts[1] != null ? texts[1] : "";
            if (!l1.isEmpty() || !l2.isEmpty() || !previewMode) {
                return new String[]{l1, l2};
            }
        }
        if (previewMode) {
            return new String[]{
                    Component.translatable("concerto.modern.hud.editor.sample_lyric").getString(),
                    Component.translatable("concerto.modern.hud.editor.sample_sub_lyric").getString()
            };
        }
        return new String[]{"", ""};
    }

    public static UiRect renderMusicCard(UiGraphics ui, int screenW, int screenH, int mouseX, int mouseY, float delta, boolean previewMode) {
        double dtSec = stepFrameDeltaSec();
        boolean playing = MusicPlayer.INSTANCE.isPlaying() && !MusicPlayerHandler.INSTANCE.isPaused();
        if (playing && ClientConfig.INSTANCE.options.coverImgRotate) {
            coverRotation = (float) ((coverRotation + dtSec * 18.0) % 360.0);
        }
        return renderMusicCardInternal(ui, screenW, screenH, mouseX, mouseY, delta, dtSec, previewMode);
    }

    private static UiRect renderMusicCardInternal(UiGraphics ui, int screenW, int screenH, int mouseX, int mouseY,
                                                  float delta, double dtSec, boolean previewMode) {
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;
        boolean fancy = opt.modernHudStyle == ClientConfig.ModernHudStyle.FANCY;
        UiRect card = getCardRect(screenW, screenH);

        int bgCol = (int) config.modernHudBgColor.getNumber();
        int accentCol = (int) config.modernHudAccentColor.getNumber();

        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        MusicMetaData meta = current != null ? current.getMeta() : null;
        boolean hasRealTrack = meta != null && MusicPlayer.INSTANCE.isPlaying();

        String title;
        String sub;
        if (hasRealTrack) {
            title = meta.title();
            String roomTag = "";
            if (MusicPlayer.INSTANCE.isPlayingTemp) {
                MusicRoom.ClientState st = MusicRoom.clientGetState();
                if (st == MusicRoom.ClientState.MUSIC_AGENT) {
                    roomTag = " · " + Component.translatable("concerto.agent").getString();
                } else if (st == MusicRoom.ClientState.MUSIC_ROOM) {
                    roomTag = " · " + Component.translatable("concerto.room").getString();
                }
            }
            sub = (meta.author() != null ? meta.author() : "") + roomTag;
        } else {
            title = Component.translatable("concerto.modern.hud.editor.sample_title").getString();
            sub = Component.translatable("concerto.modern.hud.editor.sample_author").getString();
        }

        long durMs = hasRealTrack ? MusicPlayer.INSTANCE.getEffectiveDurationMillis() : 225_000L;
        long curMs = hasRealTrack ? MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds() : 83_000L;
        double prog = hasRealTrack ? MusicPlayer.INSTANCE.progressPercentage : 0.37;

        // Unified ultra-transparent glass backdrop for both COMPACT and FANCY styles
        int cardAlpha = Math.min((bgCol >>> 24) & 0xFF, 0x44);
        int cardBg = (cardAlpha << 24) | (bgCol & 0x00FFFFFF);
        ui.fill(card, cardBg);
        ui.fill(card.x(), card.y(), card.right(), card.y() + 1, UiTheme.HAIRLINE);

        if (!fancy) {
            // COMPACT STYLE: flush square cover filling the left square + scrolling title & artist + 2px progress line
            int textX = card.x() + 6;
            if (opt.displayCoverImg || previewMode) {
                int coverSz = card.h() - 3; // 23px flush square above the 2px bottom progress line
                UiRect coverRect = new UiRect(card.x(), card.y() + 1, coverSz, coverSz);
                renderFlushSquareCover(ui, coverRect, meta, hasRealTrack, mouseX, mouseY, delta);
                textX = coverRect.right() + 6;
            }
            int textW = Math.max(36, card.right() - textX - 5);

            if (opt.displayMusicDetails || previewMode) {
                drawMarquee(ui, TITLE_MARQUEE, title, textX, card.y() + 3, textW,
                        UiTheme.TEXT_PRIMARY, opt.textShadow, dtSec, opt.scrollingTextSpeed);
                if (!sub.isEmpty()) {
                    drawMarquee(ui, SUB_MARQUEE, sub, textX, card.y() + 13, textW,
                            UiTheme.TEXT_SECONDARY, false, dtSec, opt.scrollingTextSpeed);
                }
            }
            if (opt.displayTimeProgress || previewMode) {
                int barY = card.bottom() - 2;
                ui.fill(card.x(), barY, card.right(), card.bottom(), UiTheme.PROGRESS_BG);
                int fillW = (int) Math.round(card.w() * Math.max(0.0, Math.min(1.0, prog)));
                if (fillW > 0) {
                    ui.fill(card.x(), barY, card.x() + fillW, card.bottom(), accentCol);
                }
            } else {
                ui.fill(card.x(), card.bottom() - 1, card.right(), card.bottom(), UiTheme.HAIRLINE);
            }
            return card;
        }

        // FANCY STYLE: uniform 4px outer padding on all 4 sides (cover, title, spectrum, timestamp)
        int pad = 4;
        int contentX = card.x() + pad;
        if (opt.displayCoverImg || previewMode) {
            int coverSz = card.h() - pad * 2; // 30x30 on 38px card -> exact 4px top/bottom/left padding
            UiRect coverRect = new UiRect(contentX, card.y() + pad, coverSz, coverSz);
            float rot = opt.coverImgRotate ? coverRotation : 0f;
            ui.renderCover(InGameHudRenderer.COVER_IMAGE, coverRect, hasRealTrack, rot, mouseX, mouseY, delta);
            contentX = coverRect.right() + 6;
        }

        int textW = Math.max(40, card.right() - contentX - pad);

        if (opt.displayMusicDetails || previewMode) {
            drawMarquee(ui, TITLE_MARQUEE, title, contentX, card.y() + pad, textW,
                    UiTheme.TEXT_PRIMARY, true, dtSec, opt.scrollingTextSpeed);
        }

        // Row 2: Artist on left + exact-fit 12-band mini equalizer (12*2 + 11*1 = 35px) aligned to right pad
        int specW = MINI_SPECTRUM_BANDS * 2 + (MINI_SPECTRUM_BANDS - 1);
        int subW = Math.max(24, textW - specW - 6);
        if ((opt.displayMusicDetails || previewMode) && !sub.isEmpty()) {
            drawMarquee(ui, SUB_MARQUEE, sub, contentX, card.y() + 15, subW,
                    UiTheme.TEXT_SECONDARY, opt.textShadow, dtSec, opt.scrollingTextSpeed);
        }

        // Live mini pixel equalizer in Fancy mode
        boolean activeAudio = hasRealTrack && !MusicPlayerHandler.INSTANCE.isPaused();
        if (activeAudio) {
            MusicPlayer.INSTANCE.audioSpectrum.update();
        }
        float[] rawSpec = activeAudio ? MusicPlayer.INSTANCE.audioSpectrum.getSpectrum(MINI_SPECTRUM_BANDS) : null;
        for (int i = 0; i < MINI_SPECTRUM_BANDS; i++) {
            float rv = (rawSpec != null && i < rawSpec.length && !Float.isNaN(rawSpec[i])) ? Math.max(0f, rawSpec[i]) : 0f;
            float scaled = rv > 0f ? Math.min(1f, (float) (0.9 * Math.log10(1.0 + rv * 60.0))) : 0f;
            MINI_BARS[i] += (scaled - MINI_BARS[i]) * 0.45f;
            if (MINI_BARS[i] >= MINI_PEAKS[i]) MINI_PEAKS[i] = MINI_BARS[i];
            else MINI_PEAKS[i] = Math.max(0f, MINI_PEAKS[i] - (float) (dtSec * 0.6));
        }
        ui.drawPixelSpectrum(new UiRect(card.right() - pad - specW, card.y() + 14, specW, 10), MINI_BARS, MINI_PEAKS);

        // Row 3: Sleek 2px progress bar + timestamp aligned to right & bottom pad
        if (opt.displayTimeProgress || previewMode) {
            String curStr = MusicTimestamp.ofMilliseconds(curMs).toShortString();
            String durStr = durMs > 0 ? MusicTimestamp.ofMilliseconds(durMs).toShortString() : "--:--";
            String timeStr = curStr + " / " + durStr;
            int timeW = ui.fontWidth(timeStr);
            int barW = Math.max(24, textW - timeW - 6);
            int barY = card.bottom() - pad - 5;

            ui.fill(contentX, barY, contentX + barW, barY + 2, UiTheme.PROGRESS_BG);
            int fillW = (int) Math.round(barW * Math.max(0.0, Math.min(1.0, prog)));
            if (fillW > 0) {
                ui.fill(contentX, barY, contentX + fillW, barY + 2, accentCol);
            }
            ui.drawRightText(timeStr, card.right() - pad, card.bottom() - pad - 8, UiTheme.TEXT_MUTED, opt.textShadow);
        }

        // Flush 1px bottom hairline
        ui.fill(card.x(), card.bottom() - 1, card.right(), card.bottom(), UiTheme.HAIRLINE);
        return card;
    }

    private static void renderFlushSquareCover(UiGraphics ui, UiRect coverRect, MusicMetaData meta, boolean hasRealTrack,
                                               int mouseX, int mouseY, float delta) {
        String url = (hasRealTrack && meta != null && meta.headPictureUrl() != null) ? meta.headPictureUrl() : "";
        if (!url.equals(squareCoverUrl)) {
            squareCoverUrl = url;
            if (squareCover != null) {
                squareCover.close();
                squareCover = null;
            }
            if (!url.isEmpty()) {
                squareCover = new URLImageWidget(coverRect.w(), coverRect.h(), coverRect.x(), coverRect.y(), url, false);
                squareCover.loadImage(true, false);
            }
        }
        ui.fill(coverRect, UiTheme.SURFACE_SUBTLE);
        if (hasRealTrack && squareCover != null) {
            squareCover.setX(coverRect.x());
            squareCover.setY(coverRect.y());
            squareCover.setSize(coverRect.w(), coverRect.h());
            squareCover.extractRenderState(ui.raw(), mouseX, mouseY, delta);
        } else {
            UiIcons.drawNote(ui, coverRect.centerX(), coverRect.centerY(), 1, UiTheme.TEXT_MUTED);
        }
    }

    private static void drawMarquee(UiGraphics ui, MarqueeState state, String text, int x, int y, int maxW,
                                    int color, boolean shadow, double dtSec, float speed) {
        if (text == null || text.isEmpty() || maxW <= 0) return;
        int tw = ui.fontWidth(text);
        if (tw <= maxW) {
            state.offset(text, tw, maxW, dtSec, speed);
            ui.drawText(text, x, y, color, shadow);
            return;
        }
        int dx = state.offset(text, tw, maxW, dtSec, speed);
        ui.enableScissor(new UiRect(x, y - 1, maxW, 11));
        ui.drawText(text, x + dx, y, color, shadow);
        ui.disableScissor();
    }

    public static UiRect renderLyricsBar(UiGraphics ui, int screenW, int screenH, boolean previewMode) {
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;
        String[] texts = getLyricLines(previewMode);
        String mainLine = opt.displayLyrics ? texts[0] : "";
        String subLine = opt.displaySubLyrics ? texts[1] : "";

        UiRect box = getLyricsRect(ui, screenW, screenH, previewMode);
        if (mainLine.isEmpty() && subLine.isEmpty()) {
            return box;
        }

        double xp = config.modernHudLyricsPosSupplier.getX().getPercentage();
        TextAlignment align = xp <= 0.25 ? TextAlignment.LEFT : (xp >= 0.75 ? TextAlignment.RIGHT : TextAlignment.CENTER);
        int anchorX = switch (align) {
            case LEFT -> box.x() + 6;
            case RIGHT -> box.right() - 6;
            case CENTER -> box.centerX();
        };
        int areaX = box.x() + 6;
        int areaW = Math.max(20, box.w() - 12);

        int mainCol = (int) config.modernLyricsColor.getNumber();
        int subCol = (int) config.modernSubLyricsColor.getNumber();
        long nowMs = MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds();
        MusicTimestamp dur = MusicPlayer.INSTANCE.currentMeta == null ? null : MusicPlayer.INSTANCE.currentMeta.getDuration();

        int y1 = subLine.isEmpty() ? ui.textCenterY(box) : box.y() + 3;
        if (!mainLine.isEmpty()) {
            long[] t = lineTimes(MusicPlayer.INSTANCE.currentLyrics, nowMs, dur);
            InGameHudRenderer.renderTimedScrollableText(ui.raw(), Component.literal(mainLine), align,
                    anchorX, y1, areaX, areaW, t[0], nowMs, t[1], mainCol, opt.textShadow);
        }
        if (!subLine.isEmpty()) {
            long[] t = lineTimes(MusicPlayer.INSTANCE.currentSubLyrics, nowMs, dur);
            InGameHudRenderer.renderTimedScrollableText(ui.raw(), Component.literal(subLine), align,
                    anchorX, y1 + 11, areaX, areaW, t[0], nowMs, t[1], subCol, opt.textShadow);
        }
        return box;
    }

    private static long[] lineTimes(Lyrics lyrics, long nowMs, MusicTimestamp dur) {
        if (lyrics == null || lyrics.isEmpty()) return new long[]{nowMs, nowMs};
        int idx = lyrics.getCurrentIndex();
        return new long[]{
                lyrics.getLineStartMilliseconds(idx),
                lyrics.getLineEndMilliseconds(idx, dur)
        };
    }
}
