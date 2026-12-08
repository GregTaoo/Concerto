package top.gregtao.concerto.screen.modern.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.enums.TextAlignment;
import top.gregtao.concerto.screen.modern.ui.RemoteImage;
import top.gregtao.concerto.screen.modern.ui.UiIcons;
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;
import top.gregtao.concerto.util.ComponentUtil;

/**
 * Backend-agnostic 2D pixel-art drawing facade over Minecraft's GuiGraphics.
 *
 * Uses ONLY high-level public 2D primitives (fill, fillGradient, drawString,
 * scissor, widget render) with ZERO raw OpenGL / RenderSystem / internal
 * GuiRenderState access for clean Vulkan / Blaze3D forward compatibility.
 */
public final class UiGraphics {

    private final GuiGraphicsExtractor raw;
    private final Font font;

    public UiGraphics(GuiGraphicsExtractor raw, Font font) {
        this.raw = raw;
        this.font = font;
    }

    public GuiGraphicsExtractor raw() {
        return this.raw;
    }

    public Font font() {
        return this.font;
    }

    public int fontWidth(String text) {
        return text == null ? 0 : this.font.width(text);
    }

    public int fontWidth(Component text) {
        return text == null ? 0 : this.font.width(text);
    }

    public int lineHeight() {
        return this.font.lineHeight;
    }

    /** Exact vertical center Y for an 8px MC glyph inside a rect. */
    public int textCenterY(UiRect rect) {
        return rect.y() + (rect.h() - 8) / 2;
    }

    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if (x2 > x1 && y2 > y1) {
            this.raw.fill(x1, y1, x2, y2, argb);
        }
    }

    public void fill(UiRect rect, int argb) {
        this.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), argb);
    }

    public void fillGradient(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb) {
        if (x2 > x1 && y2 > y1) {
            this.raw.fillGradient(x1, y1, x2, y2, topArgb, bottomArgb);
        }
    }

    public void enableScissor(UiRect rect) {
        this.raw.enableScissor(rect.x(), rect.y(), rect.right(), rect.bottom());
    }

    public void disableScissor() {
        this.raw.disableScissor();
    }

    /** Draws a crisp 1px rectangular border. */
    public void drawBorder(UiRect r, int argb) {
        if (r.w() < 2 || r.h() < 2) return;
        this.fill(r.x(), r.y(), r.right(), r.y() + 1, argb);
        this.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), argb);
        this.fill(r.x(), r.y() + 1, r.x() + 1, r.bottom() - 1, argb);
        this.fill(r.right() - 1, r.y() + 1, r.right(), r.bottom() - 1, argb);
    }

    /** Draws a clean flat panel with optional 1px border. */
    public void fillSurface(UiRect r, int bg, int border) {
        this.fill(r, bg);
        if (border != 0) {
            this.drawBorder(r, border);
        }
    }

    /**
     * Draws a clean Minecraft-natural flat button (no crooked left accent bars).
     */
    public void drawButton(UiRect r, String label, boolean hovered, boolean primary, boolean enabled) {
        int bg = !enabled ? UiTheme.BTN_DISABLED
                : primary ? (hovered ? UiTheme.BTN_ACTIVE : UiTheme.BTN_HOVER)
                : (hovered ? UiTheme.BTN_HOVER : UiTheme.BTN_BG);
        int border = !enabled ? UiTheme.HAIRLINE
                : (hovered || primary) ? UiTheme.BORDER_FOCUS : UiTheme.BORDER;
        this.fillSurface(r, bg, border);
        int textColor = !enabled ? UiTheme.TEXT_DISABLED
                : (hovered || primary) ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY;
        this.drawCenteredEllipsizedText(label, r, textColor, enabled && (hovered || primary));
    }

    /**
     * Draws a clean Minecraft-style text tab with a crisp 2px bottom underline when active.
     */
    public void drawTab(UiRect r, String label, boolean active, boolean hovered, boolean enabled) {
        if (hovered && enabled && !active) {
            this.fill(r, UiTheme.SURFACE_HOVER);
        }
        int textColor = !enabled ? UiTheme.TEXT_DISABLED
                : active ? UiTheme.TEXT_PRIMARY
                : (hovered ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
        this.drawCenteredEllipsizedText(label, r, textColor, active);
        if (active && enabled) {
            this.fill(r.x() + 2, r.bottom() - 2, r.right() - 2, r.bottom(), UiTheme.ACCENT);
        }
    }

    /** Draws a player's skin face (with hat layer) as a size x size square. */
    public void drawPlayerFace(PlayerInfo info, int x, int y, int size) {
        PlayerFaceExtractor.extractRenderState(this.raw, info.getSkin(), x, y, size);
    }

    /**
     * Styles a vanilla EditBox to be borderless so it integrates seamlessly
     * with our translucent Minecraft input frame.
     */
    public static void styleEditBox(EditBox box) {
        if (box == null) return;
        box.setBordered(false);
        box.setTextColor(UiTheme.TEXT_PRIMARY);
        box.setTextColorUneditable(UiTheme.TEXT_MUTED);
    }

    /**
     * Draws a clean translucent input box and positions the borderless EditBox
     * so its text sits on the exact same vertical baseline as adjacent 20px buttons.
     */
    public void drawInputBox(UiRect r, EditBox box, String placeholder) {
        boolean focused = box != null && box.isFocused();
        this.fillSurface(r, UiTheme.SURFACE_INPUT, focused ? UiTheme.BORDER_FOCUS : UiTheme.BORDER);
        if (box != null) {
            box.visible = true;
            box.active = true;
            box.setPosition(r.x() + 6, this.textCenterY(r));
            box.setWidth(Math.max(16, r.w() - 12));
            box.setHeight(12);
            if (!focused && box.getValue().isEmpty() && placeholder != null && !placeholder.isEmpty()) {
                this.drawEllipsizedText(placeholder, r.x() + 6, this.textCenterY(r), r.w() - 12, UiTheme.TEXT_MUTED, false);
            }
        }
    }

    /**
     * Draws a sleek minimal progress bar (2px normal, 4px on hover).
     */
    public void drawProgressBar(UiRect r, double progress, float buffered, boolean hovered) {
        int barH = hovered ? 4 : 2;
        int by = r.centerY() - barH / 2;
        int x1 = r.x(), x2 = r.right();
        this.fill(x1, by, x2, by + barH, UiTheme.PROGRESS_BG);
        if (buffered > 0f) {
            int bx = x1 + Math.round(r.w() * Math.max(0f, Math.min(1f, buffered)));
            this.fill(x1, by, bx, by + barH, UiTheme.PROGRESS_BUF);
        }
        double clamped = Math.max(0.0, Math.min(1.0, progress));
        int fx = x1 + (int) Math.round(r.w() * clamped);
        this.fill(x1, by, fx, by + barH, UiTheme.PROGRESS_FILL);
        if (hovered) {
            int thumbX = Math.max(x1, Math.min(x2 - 4, fx - 2));
            this.fill(thumbX, by - 2, thumbX + 4, by + barH + 2, UiTheme.TEXT_PRIMARY);
        }
    }

    /**
     * Draws a minimal segmented pixel equalizer (monochrome white with subtle emerald peak caps).
     * Expects normalized [0..1] values; draws a subtle 1px baseline floor for each band.
     */
    public void drawPixelSpectrum(UiRect r, float[] bars, float[] peaks) {
        if (bars == null || bars.length == 0 || r.w() < 16 || r.h() < 10) return;
        int count = bars.length;
        int gap = r.w() >= count * 5 ? 2 : 1;
        int barW = Math.max(2, (r.w() - gap * (count - 1)) / count);
        int totalW = count * barW + (count - 1) * gap;
        int startX = r.x() + (r.w() - totalW) / 2;

        int segH = 2;
        int segGap = 1;
        int step = segH + segGap;
        int maxSegs = Math.max(1, r.h() / step);

        for (int i = 0; i < count; i++) {
            float val = Float.isNaN(bars[i]) ? 0f : Math.max(0f, Math.min(1f, bars[i]));
            int bx = startX + i * (barW + gap);
            int litSegs = Math.round(val * maxSegs);

            // Subtle baseline tick so equalizer stays visually grounded in quiet passages
            this.fill(bx, r.bottom() - 1, bx + barW, r.bottom(), UiTheme.BORDER);

            for (int s = 0; s < litSegs; s++) {
                int sy2 = r.bottom() - s * step;
                int sy1 = sy2 - segH;
                if (sy1 < r.y()) break;
                float ratio = maxSegs <= 1 ? 1f : (float) s / (maxSegs - 1);
                int color = lerpArgb(UiTheme.SPECTRUM_BOTTOM, UiTheme.SPECTRUM_TOP, ratio);
                this.fill(bx, sy1, bx + barW, sy2, color);
            }

            if (peaks != null && i < peaks.length && peaks[i] > 0.04f) {
                int peakSeg = Math.min(maxSegs - 1, Math.round(peaks[i] * maxSegs));
                int py2 = r.bottom() - peakSeg * step;
                int py1 = Math.max(r.y(), py2 - segH);
                this.fill(bx, py1, bx + barW, py2, UiTheme.SPECTRUM_PEAK);
            }
        }
    }

    public void drawText(String text, int x, int y, int color, boolean shadow) {
        if (text != null) {
            this.raw.text(this.font, text, x, y, color, shadow);
        }
    }

    public void drawText(Component text, int x, int y, int color, boolean shadow) {
        if (text != null) {
            this.raw.text(this.font, text, x, y, color, shadow);
        }
    }

    public void drawCenteredText(String text, int centerX, int y, int color, boolean shadow) {
        if (text != null) {
            this.drawText(text, centerX - this.fontWidth(text) / 2, y, color, shadow);
        }
    }

    public void drawCenteredText(Component text, int centerX, int y, int color, boolean shadow) {
        if (text != null) {
            this.drawText(text, centerX - this.fontWidth(text) / 2, y, color, shadow);
        }
    }

    public void drawRightText(String text, int rightX, int y, int color, boolean shadow) {
        if (text != null) {
            this.drawText(text, rightX - this.fontWidth(text), y, color, shadow);
        }
    }

    public void drawEllipsizedText(String text, int x, int y, int maxWidth, int color, boolean shadow) {
        if (text == null || maxWidth <= 0) return;
        String shown = this.fontWidth(text) <= maxWidth
                ? text
                : this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - this.fontWidth("..."))) + "...";
        this.drawText(shown, x, y, color, shadow);
    }

    /** Draws text mathematically centered both horizontally and vertically inside rect, with ellipsis if needed. */
    public void drawCenteredEllipsizedText(String text, UiRect rect, int color, boolean shadow) {
        if (text == null || rect.w() <= 4) return;
        int maxW = rect.w() - 6;
        String shown = this.fontWidth(text) <= maxW
                ? text
                : this.font.plainSubstrByWidth(text, Math.max(0, maxW - this.fontWidth("..."))) + "...";
        int tx = rect.centerX() - this.fontWidth(shown) / 2;
        this.drawText(shown, tx, this.textCenterY(rect), color, shadow);
    }

    /**
     * Draws a loaded {@link RemoteImage} scaled into {@code rect}. Does nothing while the image is not ready.
     */
    public void drawImage(RemoteImage image, UiRect rect) {
        if (image == null || !image.isReady() || rect.w() <= 0 || rect.h() <= 0) return;
        int tw = image.textureWidth(), th = image.textureHeight();
        this.raw.blit(RenderPipelines.GUI_TEXTURED, image.textureId(), rect.x(), rect.y(), 0, 0,
                rect.w(), rect.h(), tw, th, tw, th);
    }

    /**
     * Draws a single line of text; if it is wider than {@code areaWidth} it scrolls across the area in sync with
     * the time window [startMs, endMs] (used for timed lyric lines).
     */
    public void drawTimedScrollingText(Component text, TextAlignment align, int x, int y, int areaX, int areaWidth,
                                       long startMs, long currentMs, long endMs, int color, boolean shadow) {
        int textWidth = this.font.width(text);
        if (textWidth <= areaWidth) {
            this.raw.text(this.font, text, ComponentUtil.getTextRenderX(text, align, this.font, x), y, color, shadow);
            return;
        }
        long duration = Math.max(1L, endMs - startMs);
        float scrollingDuration = Math.max(1f, duration * 0.9f);
        float progress = Math.max(0f, Math.min(1f, (currentMs - startMs) / scrollingDuration));
        int offset = Math.round((areaWidth - textWidth) * progress);

        this.raw.enableScissor(areaX, y, areaX + areaWidth, y + this.font.lineHeight);
        this.raw.text(this.font, text, areaX + offset, y, color, shadow);
        this.raw.disableScissor();
    }

    /**
     * Renders album cover art or a clean pixel music-note placeholder when no image is loaded.
     */
    public void renderCover(RemoteImage cover, UiRect frame, boolean hasTrack) {
        this.renderCover(cover, frame, hasTrack, 0f);
    }

    /**
     * Renders album cover art with optional 2D disc rotation (pure GuiGraphics 2D pose, Vulkan-safe).
     */
    public void renderCover(RemoteImage cover, UiRect frame, boolean hasTrack, float rotationDeg) {
        boolean circular = hasTrack && cover != null && ClientConfig.INSTANCE.options.coverImgInCircle;
        if (!circular) {
            this.fillSurface(frame, UiTheme.SURFACE_SUBTLE, UiTheme.BORDER);
        }
        UiRect inner = circular ? frame : frame.inset(1);
        if (hasTrack && cover != null && cover.isReady() && inner.w() > 4 && inner.h() > 4) {
            if (rotationDeg != 0f) {
                Matrix3x2fStack pose = this.raw.pose();
                pose.pushMatrix();
                float cx = inner.x() + inner.w() / 2f;
                float cy = inner.y() + inner.h() / 2f;
                pose.translate(cx, cy);
                pose.rotate(rotationDeg * (float) Math.PI / 180f);
                pose.translate(-cx, -cy);
                this.drawImage(cover, inner);
                pose.popMatrix();
            } else {
                this.drawImage(cover, inner);
            }
        } else {
            int scale = frame.w() >= 64 ? 3 : (frame.w() >= 36 ? 2 : 1);
            UiIcons.drawNote(this, frame.centerX(), frame.centerY(), scale, UiTheme.TEXT_MUTED);
        }
    }

    /**
     * Draws a clean Minecraft-natural pixel toggle pill (ON = subtle emerald, OFF = stone).
     */
    public void drawToggle(UiRect r, boolean value, boolean hovered) {
        int bg = value ? UiTheme.ACCENT_GREEN_DIM : UiTheme.SURFACE_INPUT;
        int border = hovered ? UiTheme.BORDER_FOCUS : (value ? UiTheme.ACCENT_GREEN : UiTheme.BORDER);
        this.fillSurface(r, bg, border);
        int knobW = Math.max(8, r.w() / 2 - 3);
        int kx = value ? r.right() - knobW - 2 : r.x() + 2;
        this.fill(kx, r.y() + 2, kx + knobW, r.bottom() - 2, value ? UiTheme.ACCENT_GREEN : UiTheme.TEXT_MUTED);
    }

    /**
     * Draws a clean horizontal pixel slider track WITHOUT overlapping text.
     */
    public void drawSliderTrack(UiRect trackArea, double ratio, boolean hovered) {
        int barH = 4;
        int by = trackArea.centerY() - barH / 2;
        this.fill(trackArea.x(), by, trackArea.right(), by + barH, UiTheme.PROGRESS_BG);
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        int fillW = (int) Math.round(trackArea.w() * clamped);
        if (fillW > 0) {
            this.fill(trackArea.x(), by, trackArea.x() + fillW, by + barH, UiTheme.TEXT_PRIMARY);
        }
        int thumbW = 4;
        int thumbX = Math.max(trackArea.x(), Math.min(trackArea.right() - thumbW, trackArea.x() + fillW - thumbW / 2));
        int thumbTop = trackArea.centerY() - 5;
        this.fill(thumbX, thumbTop, thumbX + thumbW, thumbTop + 10,
                hovered ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
    }

    /** Draws a compact dark tooltip above the cursor. */
    public void drawTooltip(int centerX, int topY, String text, int maxScreenW) {
        int tw = this.fontWidth(text) + 10;
        int th = 14;
        int tx = Math.max(4, Math.min(maxScreenW - tw - 4, centerX - tw / 2));
        UiRect box = new UiRect(tx, topY, tw, th);
        this.fillSurface(box, UiTheme.SURFACE_MODAL, UiTheme.BORDER);
        this.drawCenteredEllipsizedText(text, box, UiTheme.TEXT_PRIMARY, false);
    }

    /** Draws a thin 2px scrollbar along the right edge of a viewport. */
    public void drawScrollbar(UiRect viewport, int contentHeight, double scroll) {
        if (contentHeight <= viewport.h() || viewport.h() <= 0) return;
        int trackX = viewport.right() - 2;
        this.fill(trackX, viewport.y(), trackX + 2, viewport.bottom(), UiTheme.HAIRLINE);
        int thumbH = Math.max(16, viewport.h() * viewport.h() / contentHeight);
        int maxScroll = Math.max(1, contentHeight - viewport.h());
        int thumbY = viewport.y() + (int) Math.round((viewport.h() - thumbH) * Math.max(0.0, Math.min(1.0, scroll / maxScroll)));
        this.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, UiTheme.BORDER_HOVER);
    }

    private static int lerpArgb(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
