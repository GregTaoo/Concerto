package top.gregtao.concerto.screen.modern.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;

import java.util.Locale;

/**
 * Modern, Minecraft-natural In-Game HUD Renderer:
 * - Compact translucent Music Info Card (rotating cover + marquee-scrolling title + artist/room + flush 2px progress line)
 * - Minimal Lyrics Bar (time-synced scrollable main + sub lyrics, auto-aligned to its 9-point anchor, optional translucent pill)
 * - Independent Modern HUD color tokens & lossless 9-point anchor positioning
 * - 100% Vulkan / Blaze3D safe (pure high-level GuiGraphics 2D primitives, zero GuiGraphicsAccessor)
 */
public final class ModernHudRenderer {

    public static final int CARD_WIDTH = 152;
    public static final int CARD_HEIGHT = 30;
    public static final int LYRICS_MIN_WIDTH = 160;

    private static float coverRotation = 0f;
    private static long lastRotationNanos = 0L;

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

    public static void render(GuiGraphics raw, int mouseX, int mouseY, float delta, boolean previewMode) {
        Minecraft mc = Minecraft.getInstance();
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;

        if (!previewMode) {
            if (!MusicPlayer.INSTANCE.isPlaying()) return;
            if (opt.hideWhenChat && mc.screen instanceof ChatScreen) return;
        }

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        UiGraphics ui = new UiGraphics(raw, mc.font);

        long now = System.nanoTime();
        boolean playing = MusicPlayer.INSTANCE.isPlaying() && !MusicPlayerHandler.INSTANCE.isPaused();
        if (playing && opt.coverImgRotate && lastRotationNanos > 0L) {
            double dtSec = Math.min(0.1, (now - lastRotationNanos) / 1_000_000_000.0);
            coverRotation = (float) ((coverRotation + dtSec * 18.0) % 360.0); // 18 deg/sec
        }
        lastRotationNanos = now;

        if (opt.displayMusicDetails || opt.displayCoverImg || opt.displayTimeProgress || previewMode) {
            renderMusicCard(ui, sw, sh, mouseX, mouseY, delta, previewMode);
        }
        if (opt.displayLyrics || opt.displaySubLyrics || previewMode) {
            renderLyricsBar(ui, sw, sh, previewMode);
        }
    }

    public static UiRect getCardRect(int screenW, int screenH) {
        return resolveAnchoredRect(ClientConfig.INSTANCE.modernHudCardPosSupplier, screenW, screenH, CARD_WIDTH, CARD_HEIGHT);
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
        ClientConfig config = ClientConfig.INSTANCE;
        ClientConfig.ClientConfigOptions opt = config.options;
        UiRect card = getCardRect(screenW, screenH);

        int bgCol = (int) config.modernHudBgColor.getNumber();
        int accentCol = (int) config.modernHudAccentColor.getNumber();

        ui.fillSurface(card, bgCol, UiTheme.HAIRLINE);

        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        MusicMetaData meta = current != null ? current.getMeta() : null;
        boolean hasRealTrack = meta != null && MusicPlayer.INSTANCE.isPlaying();

        int contentX = card.x() + 5;
        if (opt.displayCoverImg) {
            int coverSz = 20;
            UiRect coverRect = new UiRect(contentX, card.y() + 4, coverSz, coverSz);
            float rot = opt.coverImgRotate ? coverRotation : 0f;
            ui.renderCover(InGameHudRenderer.COVER_IMAGE, coverRect, hasRealTrack, rot, mouseX, mouseY, delta);
            contentX = coverRect.right() + 6;
        }

        int textW = Math.max(36, card.right() - contentX - 5);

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

        // Marquee-scrolling title (never awkwardly truncated!)
        if (opt.displayMusicDetails || previewMode) {
            int titleW = ui.fontWidth(title);
            if (titleW <= textW) {
                ui.drawText(title, contentX, card.y() + 4, UiTheme.TEXT_PRIMARY, opt.textShadow);
            } else {
                InGameHudRenderer.MUSIC_DETAIL_SCROLL.setMaxWidth(textW);
                InGameHudRenderer.MUSIC_DETAIL_SCROLL.setWidth(titleW);
                InGameHudRenderer.MUSIC_DETAIL_SCROLL.tick(opt.scrollingTextSpeed);
                ui.enableScissor(new UiRect(contentX, card.y() + 3, textW, 11));
                ui.drawText(title, contentX + InGameHudRenderer.MUSIC_DETAIL_SCROLL.getDx(), card.y() + 4, UiTheme.TEXT_PRIMARY, opt.textShadow);
                ui.disableScissor();
            }
        }

        long durMs = hasRealTrack ? MusicPlayer.INSTANCE.getEffectiveDurationMillis() : 225_000L;
        long curMs = hasRealTrack ? MusicPlayer.INSTANCE.getInterpolatedCurrentTimeMilliseconds() : 83_000L;
        double prog = hasRealTrack ? MusicPlayer.INSTANCE.progressPercentage : 0.37;

        int timeW = 0;
        if (opt.displayTimeProgress || previewMode) {
            String timeStr = MusicTimestamp.ofMilliseconds(curMs).toShortString()
                    + "/" + (durMs > 0 ? MusicTimestamp.ofMilliseconds(durMs).toShortString() : "--:--");
            timeW = ui.fontWidth(timeStr) + 4;
            ui.drawRightText(timeStr, card.right() - 5, card.y() + 15, UiTheme.TEXT_MUTED, false);

            // Sleek 2px progress line flush along the bottom edge of the card
            int barY = card.bottom() - 2;
            ui.fill(card.x() + 1, barY, card.right() - 1, card.bottom(), UiTheme.PROGRESS_BG);
            int fillW = (int) Math.round((card.w() - 2) * Math.max(0.0, Math.min(1.0, prog)));
            if (fillW > 0) {
                ui.fill(card.x() + 1, barY, card.x() + 1 + fillW, card.bottom(), accentCol);
            }
        }

        if ((opt.displayMusicDetails || previewMode) && !sub.isEmpty()) {
            int subW = Math.max(20, textW - timeW);
            ui.drawEllipsizedText(sub, contentX, card.y() + 15, subW, UiTheme.TEXT_SECONDARY, false);
        }

        return card;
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

        if (opt.modernHudLyricsBackground) {
            ui.fillSurface(box, (int) config.modernHudBgColor.getNumber(), UiTheme.HAIRLINE);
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
