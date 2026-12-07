package top.gregtao.concerto.screen.preview.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.widget.URLImageWidget;

/**
 * Backend-agnostic 2D pixel-art drawing facade over Minecraft's GuiGraphics.
 *
 * Intentionally uses ONLY high-level public 2D primitives (fill, fillGradient,
 * drawString, scissor, widget render) with ZERO raw OpenGL / RenderSystem /
 * internal GuiRenderState access, ensuring clean forward compatibility with
 * Minecraft's future Vulkan / Blaze3D rendering pipeline and minimal diffs
 * across MC 1.20.1 ~ 26.3+.
 */
public final class UiGraphics {

    private final GuiGraphics raw;
    private final Font font;

    public UiGraphics(GuiGraphics raw, Font font) {
        this.raw = raw;
        this.font = font;
    }

    public GuiGraphics raw() {
        return this.raw;
    }

    public Font font() {
        return this.font;
    }

    public int fontWidth(String text) {
        return this.font.width(text);
    }

    public int fontWidth(Component text) {
        return this.font.width(text);
    }

    public int lineHeight() {
        return this.font.lineHeight;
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

    /**
     * Draws a crisp modern pixel-art panel with 1px chamfered corners,
     * 1px border, and an optional subtle top highlight bevel.
     */
    public void fillPixelPanel(UiRect r, int bg, int border, boolean topBevel) {
        if (r.w() < 4 || r.h() < 4) {
            this.fill(r, bg);
            return;
        }
        int x1 = r.x(), y1 = r.y(), x2 = r.right(), y2 = r.bottom();
        // Body with 1px notched corners
        this.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, bg);
        // 1px pixel border (chamfered corners)
        this.fill(x1 + 1, y1, x2 - 1, y1 + 1, border);
        this.fill(x1 + 1, y2 - 1, x2 - 1, y2, border);
        this.fill(x1, y1 + 1, x1 + 1, y2 - 1, border);
        this.fill(x2 - 1, y1 + 1, x2, y2 - 1, border);
        if (topBevel) {
            this.fill(x1 + 2, y1 + 1, x2 - 2, y1 + 2, UiTheme.BEVEL_TOP);
        }
    }

    /**
     * Draws a crisp modern pixel-art button with hover/active feedback.
     */
    public void fillPixelButton(UiRect r, boolean hovered, boolean active, boolean enabled) {
        int bg = !enabled ? UiTheme.PANEL_BG
                : active ? UiTheme.CARD_ACTIVE
                : hovered ? UiTheme.CARD_HOVER : UiTheme.CARD_BG;
        int border = !enabled ? UiTheme.DIVIDER
                : active ? UiTheme.BORDER_ACCENT
                : hovered ? UiTheme.BORDER_STRONG : UiTheme.BORDER;
        this.fillPixelPanel(r, bg, border, enabled && (hovered || active));
        if (active && enabled && r.h() >= 6) {
            // Left 2px pixel accent bar
            this.fill(r.x() + 1, r.y() + 3, r.x() + 3, r.bottom() - 3, UiTheme.ACCENT_CYAN);
        }
    }

    /**
     * Draws a compact pixel pill / badge and returns its total pixel width.
     */
    public int drawPixelBadge(int x, int y, String label, int bg, int textColor) {
        int w = this.fontWidth(label) + 8;
        int h = 13;
        this.fill(x + 1, y, x + w - 1, y + h, bg);
        this.fill(x, y + 1, x + w, y + h - 1, bg);
        this.drawText(label, x + 4, y + 3, textColor, false);
        return w;
    }

    /**
     * Draws a sleek pixel progress bar with buffered segment and pixel thumb.
     */
    public void drawPixelProgressBar(UiRect r, double progress, float buffered, boolean hovered) {
        int barH = hovered ? 6 : 4;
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
        if (hovered || clamped > 0.0) {
            int thumbX = Math.max(x1, Math.min(x2 - 2, fx - 1));
            int thumbPad = hovered ? 2 : 1;
            this.fill(thumbX, by - thumbPad, thumbX + 2, by + barH + thumbPad, UiTheme.TEXT_PRIMARY);
        }
    }

    /**
     * Draws a segmented pixel-art LED equalizer spectrum with falling peak-hold caps.
     * Built 100% from 2D fill() rectangles — completely Vulkan/Blaze3D safe.
     */
    public void drawPixelSpectrum(UiRect r, float[] bars, float[] peaks) {
        if (bars == null || bars.length == 0 || r.w() < 16 || r.h() < 12) return;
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
            float val = Math.max(0f, Math.min(1f, bars[i]));
            int bx = startX + i * (barW + gap);
            int litSegs = Math.round(val * maxSegs);

            for (int s = 0; s < litSegs; s++) {
                int sy2 = r.bottom() - s * step;
                int sy1 = sy2 - segH;
                if (sy1 < r.y()) break;
                float ratio = maxSegs <= 1 ? 1f : (float) s / (maxSegs - 1);
                int color = lerpArgb(UiTheme.SPECTRUM_BOTTOM, UiTheme.SPECTRUM_TOP, ratio);
                this.fill(bx, sy1, bx + barW, sy2, color);
            }

            if (peaks != null && i < peaks.length && peaks[i] > 0.02f) {
                int peakSeg = Math.min(maxSegs - 1, Math.round(peaks[i] * maxSegs));
                int py2 = r.bottom() - peakSeg * step;
                int py1 = Math.max(r.y(), py2 - segH);
                this.fill(bx, py1, bx + barW, py2, UiTheme.SPECTRUM_PEAK);
            }
        }
    }

    public void drawText(String text, int x, int y, int color, boolean shadow) {
        this.raw.drawString(this.font, text, x, y, color, shadow);
    }

    public void drawText(Component text, int x, int y, int color, boolean shadow) {
        this.raw.drawString(this.font, text, x, y, color, shadow);
    }

    public void drawCenteredText(String text, int centerX, int y, int color, boolean shadow) {
        this.drawText(text, centerX - this.fontWidth(text) / 2, y, color, shadow);
    }

    public void drawCenteredText(Component text, int centerX, int y, int color, boolean shadow) {
        this.drawText(text, centerX - this.fontWidth(text) / 2, y, color, shadow);
    }

    public void drawRightText(String text, int rightX, int y, int color, boolean shadow) {
        this.drawText(text, rightX - this.fontWidth(text), y, color, shadow);
    }

    public void drawEllipsizedText(String text, int x, int y, int maxWidth, int color, boolean shadow) {
        if (text == null || maxWidth <= 0) return;
        String shown = this.fontWidth(text) <= maxWidth
                ? text
                : this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - this.fontWidth("..."))) + "...";
        this.drawText(shown, x, y, color, shadow);
    }

    public void renderCover(URLImageWidget cover, UiRect frame, int mouseX, int mouseY, float delta) {
        this.fillPixelPanel(frame, UiTheme.CARD_BG, UiTheme.BORDER_STRONG, true);
        UiRect inner = frame.inset(2);
        if (cover != null && inner.w() > 4 && inner.h() > 4) {
            cover.setX(inner.x());
            cover.setY(inner.y());
            cover.setSize(inner.w(), inner.h());
            cover.render(this.raw, mouseX, mouseY, delta);
        } else {
            this.drawCenteredText("♪", frame.centerX(), frame.centerY() - 4, UiTheme.ACCENT_CYAN, false);
        }
    }

    /**
     * Draws a crisp modern pixel toggle switch (ON = mint/cyan, OFF = slate).
     */
    public void drawPixelToggle(UiRect r, boolean value, boolean hovered) {
        int bg = value ? UiTheme.ACCENT_MINT_DIM : UiTheme.PANEL_BG;
        int border = value ? UiTheme.ACCENT_MINT : (hovered ? UiTheme.BORDER_STRONG : UiTheme.BORDER);
        this.fillPixelPanel(r, bg, border, false);
        int knobW = Math.max(8, r.w() / 2 - 2);
        int kx = value ? r.right() - knobW - 2 : r.x() + 2;
        this.fill(kx, r.y() + 2, kx + knobW, r.bottom() - 2, value ? UiTheme.ACCENT_MINT : UiTheme.TEXT_MUTED);
    }

    /**
     * Draws a crisp horizontal pixel slider with value label.
     */
    public void drawPixelSlider(UiRect r, double ratio, String valueText, boolean hovered) {
        this.fillPixelPanel(r, UiTheme.PANEL_BG, hovered ? UiTheme.BORDER_ACCENT : UiTheme.BORDER, false);
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        int fillW = (int) Math.round((r.w() - 4) * clamped);
        if (fillW > 0) {
            this.fill(r.x() + 2, r.y() + 2, r.x() + 2 + fillW, r.bottom() - 2, UiTheme.ACCENT_CYAN_DIM);
            int thumbX = Math.min(r.right() - 4, r.x() + 2 + fillW - 1);
            this.fill(thumbX, r.y() + 2, thumbX + 2, r.bottom() - 2, UiTheme.ACCENT_CYAN);
        }
        if (valueText != null && !valueText.isEmpty()) {
            this.drawCenteredText(valueText, r.centerX(), r.centerY() - 4, UiTheme.TEXT_PRIMARY, false);
        }
    }

    /**
     * Draws a crisp pixel hover tooltip above or below the anchor point.
     */
    public void drawPixelTooltip(int centerX, int topY, String text, int maxScreenW) {
        int tw = this.fontWidth(text) + 10;
        int th = 14;
        int tx = Math.max(4, Math.min(maxScreenW - tw - 4, centerX - tw / 2));
        UiRect box = new UiRect(tx, topY, tw, th);
        this.fillPixelPanel(box, UiTheme.RAIL_BG, UiTheme.BORDER_ACCENT, false);
        this.drawCenteredText(text, box.centerX(), box.y() + 3, UiTheme.ACCENT_CYAN, false);
    }

    /**
     * Draws a thin 2px pixel scrollbar on the right edge of a viewport.
     */
    public void drawScrollbar(UiRect viewport, int contentHeight, double scroll) {
        if (contentHeight <= viewport.h() || viewport.h() <= 0) return;
        int trackX = viewport.right() - 3;
        this.fill(trackX, viewport.y(), trackX + 2, viewport.bottom(), UiTheme.DIVIDER);
        int thumbH = Math.max(16, viewport.h() * viewport.h() / contentHeight);
        int maxScroll = Math.max(1, contentHeight - viewport.h());
        int thumbY = viewport.y() + (int) Math.round((viewport.h() - thumbH) * Math.max(0.0, Math.min(1.0, scroll / maxScroll)));
        this.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, UiTheme.BORDER_STRONG);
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
