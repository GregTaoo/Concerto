package top.gregtao.concerto.screen.modern.ui;

import top.gregtao.concerto.screen.modern.compat.UiGraphics;

/**
 * Mathematically centered, even-dimension pixel-art vector icons drawn purely
 * with 2D fill() rectangles. Every icon uses symmetric bounds around (cx, cy)
 * so margins are identical on all 4 sides inside even-sized buttons (18x18, 20x20, 24x20).
 */
public final class UiIcons {

    private UiIcons() {}

    /** 6x6 right-pointing play triangle centered at (cx, cy): [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawPlay(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 3, cy - 3, cx - 1, cy + 3, color);
        ui.fill(cx - 1, cy - 2, cx + 1, cy + 2, color);
        ui.fill(cx + 1, cy - 1, cx + 3, cy + 1, color);
    }

    /** 6x6 pause bars centered at (cx, cy): [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawPause(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 3, cy - 3, cx - 1, cy + 3, color);
        ui.fill(cx + 1, cy - 3, cx + 3, cy + 3, color);
    }

    /** 8x6 previous track icon (|<) centered at (cx, cy): [cx-4..cx+4) x [cy-3..cy+3). */
    public static void drawPrev(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 4, cy - 3, cx - 3, cy + 3, color);
        ui.fill(cx - 2, cy - 1, cx, cy + 1, color);
        ui.fill(cx, cy - 2, cx + 2, cy + 2, color);
        ui.fill(cx + 2, cy - 3, cx + 4, cy + 3, color);
    }

    /** 8x6 next track icon (>|) centered at (cx, cy): [cx-4..cx+4) x [cy-3..cy+3). */
    public static void drawNext(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 4, cy - 3, cx - 2, cy + 3, color);
        ui.fill(cx - 2, cy - 2, cx, cy + 2, color);
        ui.fill(cx, cy - 1, cx + 2, cy + 1, color);
        ui.fill(cx + 3, cy - 3, cx + 4, cy + 3, color);
    }

    /** 8x6 pixel speaker icon centered at (cx, cy): [cx-4..cx+4) x [cy-3..cy+3). */
    public static void drawVolume(UiGraphics ui, int cx, int cy, boolean muted, int color) {
        int x = cx - 4;
        int y = cy - 3;
        ui.fill(x, y + 2, x + 2, y + 4, color);
        ui.fill(x + 2, y + 1, x + 3, y + 5, color);
        ui.fill(x + 3, y, x + 4, y + 6, color);
        if (muted) {
            ui.fill(x + 5, y + 1, x + 6, y + 2, color);
            ui.fill(x + 7, y + 1, x + 8, y + 2, color);
            ui.fill(x + 6, y + 2, x + 7, y + 4, color);
            ui.fill(x + 5, y + 4, x + 6, y + 5, color);
            ui.fill(x + 7, y + 4, x + 8, y + 5, color);
        } else {
            ui.fill(x + 5, y + 2, x + 6, y + 4, color);
            ui.fill(x + 7, y + 1, x + 8, y + 5, color);
        }
    }

    /** Symmetric 6x6*scale eighth-note icon centered at (cx, cy). */
    public static void drawNote(UiGraphics ui, int cx, int cy, int scale, int color) {
        int s = Math.max(1, scale);
        int x = cx - 3 * s;
        int y = cy - 3 * s;
        ui.fill(x + 2 * s, y, x + 6 * s, y + s, color);
        ui.fill(x + 2 * s, y + s, x + 3 * s, y + 5 * s, color);
        ui.fill(x + 5 * s, y + s, x + 6 * s, y + 4 * s, color);
        ui.fill(x, y + 4 * s, x + 3 * s, y + 6 * s, color);
        ui.fill(x + 3 * s, y + 3 * s, x + 6 * s, y + 5 * s, color);
    }

    /** Symmetric 6x6 pixel X close icon: [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawClose(UiGraphics ui, int cx, int cy, int color) {
        for (int i = 0; i < 6; i++) {
            ui.fill(cx - 3 + i, cy - 3 + i, cx - 2 + i, cy - 2 + i, color);
            ui.fill(cx - 3 + i, cy + 2 - i, cx - 2 + i, cy + 3 - i, color);
        }
    }

    /** 7x5 pixel check mark: [cx-3..cx+4) x [cy-2..cy+3). */
    public static void drawCheck(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 3, cy, cx - 2, cy + 1, color);
        ui.fill(cx - 2, cy + 1, cx - 1, cy + 2, color);
        ui.fill(cx - 1, cy + 2, cx, cy + 3, color);
        ui.fill(cx, cy + 1, cx + 1, cy + 2, color);
        ui.fill(cx + 1, cy, cx + 2, cy + 1, color);
        ui.fill(cx + 2, cy - 1, cx + 3, cy, color);
        ui.fill(cx + 3, cy - 2, cx + 4, cy - 1, color);
    }

    /** Symmetric 6x6 pixel + icon: [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawPlus(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 3, cy - 1, cx + 3, cy + 1, color);
        ui.fill(cx - 1, cy - 3, cx + 1, cy + 3, color);
    }

    /** Symmetric 4x6 left chevron (<): [cx-2..cx+2) x [cy-3..cy+3). */
    public static void drawChevronLeft(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 2, cy - 1, cx - 1, cy + 1, color);
        ui.fill(cx - 1, cy - 2, cx, cy - 1, color);
        ui.fill(cx - 1, cy + 1, cx, cy + 2, color);
        ui.fill(cx, cy - 3, cx + 1, cy - 2, color);
        ui.fill(cx, cy + 2, cx + 1, cy + 3, color);
    }

    /** Symmetric 4x6 right chevron (>): [cx-2..cx+2) x [cy-3..cy+3). */
    public static void drawChevronRight(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx + 1, cy - 1, cx + 2, cy + 1, color);
        ui.fill(cx, cy - 2, cx + 1, cy - 1, color);
        ui.fill(cx, cy + 1, cx + 1, cy + 2, color);
        ui.fill(cx - 1, cy - 3, cx, cy - 2, color);
        ui.fill(cx - 1, cy + 2, cx, cy + 3, color);
    }

    /** Symmetric 6x6 pixel refresh icon: [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawRefresh(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 2, cy - 3, cx + 2, cy - 2, color);
        ui.fill(cx + 1, cy - 2, cx + 3, cy - 1, color);
        ui.fill(cx - 3, cy - 2, cx - 2, cy + 2, color);
        ui.fill(cx - 2, cy + 2, cx + 2, cy + 3, color);
        ui.fill(cx + 2, cy + 1, cx + 3, cy + 2, color);
    }

    /** Symmetric 8x6 pixel heart icon: [cx-4..cx+4) x [cy-3..cy+3). */
    public static void drawHeart(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 3, cy - 3, cx - 1, cy - 2, color);
        ui.fill(cx + 1, cy - 3, cx + 3, cy - 2, color);
        ui.fill(cx - 4, cy - 2, cx + 4, cy, color);
        ui.fill(cx - 3, cy, cx + 3, cy + 1, color);
        ui.fill(cx - 2, cy + 1, cx + 2, cy + 2, color);
        ui.fill(cx - 1, cy + 2, cx + 1, cy + 3, color);
    }

    /** Symmetric 2x6 pixel info (i) icon: [cx-1..cx+1) x [cy-3..cy+3). */
    public static void drawInfo(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 1, cy - 3, cx + 1, cy - 2, color);
        ui.fill(cx - 1, cy - 1, cx + 1, cy + 3, color);
    }

    /** Symmetric 6x6 pixel edit/pencil icon: [cx-3..cx+3) x [cy-3..cy+3). */
    public static void drawEdit(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx + 1, cy - 3, cx + 3, cy - 1, color);
        ui.fill(cx, cy - 2, cx + 2, cy, color);
        ui.fill(cx - 1, cy - 1, cx + 1, cy + 1, color);
        ui.fill(cx - 2, cy, cx, cy + 2, color);
        ui.fill(cx - 3, cy + 2, cx + 3, cy + 3, color);
    }

    /** Symmetric 8x8 pixel trash can icon: [cx-4..cx+4) x [cy-4..cy+4). */
    public static void drawTrash(UiGraphics ui, int cx, int cy, int color) {
        ui.fill(cx - 1, cy - 4, cx + 1, cy - 3, color); // handle
        ui.fill(cx - 4, cy - 3, cx + 4, cy - 2, color); // lid
        ui.fill(cx - 3, cy - 2, cx - 2, cy + 4, color); // left wall
        ui.fill(cx + 2, cy - 2, cx + 3, cy + 4, color); // right wall
        ui.fill(cx - 3, cy + 3, cx + 3, cy + 4, color); // bottom
    }
}
