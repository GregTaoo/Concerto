package top.gregtao.concerto.screen.modern.ui;

import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;

/**
 * Reusable, draggable vertical pixel scrollbar for all scrollable Preview UI lists.
 * Supports mouse wheel, click-on-track jump, and smooth thumb drag.
 */
public final class UiScrollbar {

    private static final int HIT_WIDTH = 8;

    private UiRect viewport = new UiRect(0, 0, 0, 0);
    private int contentHeight = 0;
    private double scroll = 0.0;
    private boolean dragging = false;
    private double dragGrabOffset = 0.0;

    public double scroll() {
        return this.scroll;
    }

    public int scrollInt() {
        return (int) Math.round(this.scroll);
    }

    public void reset() {
        this.scroll = 0.0;
        this.dragging = false;
    }

    public void setScroll(double value) {
        this.scroll = clamp(value);
    }

    public void updateBounds(UiRect viewport, int contentHeight) {
        this.viewport = viewport;
        this.contentHeight = Math.max(0, contentHeight);
        this.scroll = clamp(this.scroll);
    }

    public boolean isScrollable() {
        return this.viewport.h() > 0 && this.contentHeight > this.viewport.h();
    }

    private double maxScroll() {
        return Math.max(0.0, this.contentHeight - this.viewport.h());
    }

    private double clamp(double s) {
        return Math.max(0.0, Math.min(this.maxScroll(), s));
    }

    private UiRect hitRect() {
        return new UiRect(this.viewport.right() - HIT_WIDTH, this.viewport.y(), HIT_WIDTH, this.viewport.h());
    }

    private int thumbHeight() {
        if (!this.isScrollable()) return this.viewport.h();
        return Math.max(18, (int) Math.round((double) this.viewport.h() * this.viewport.h() / this.contentHeight));
    }

    private int thumbTop() {
        double max = this.maxScroll();
        if (max <= 0.0) return this.viewport.y();
        int travel = Math.max(1, this.viewport.h() - this.thumbHeight());
        return this.viewport.y() + (int) Math.round(travel * (this.scroll / max));
    }

    public void render(UiGraphics ui, int mouseX, int mouseY) {
        if (!this.isScrollable()) return;
        boolean hovered = this.dragging || this.hitRect().contains(mouseX, mouseY);
        int barW = hovered ? 4 : 2;
        int barX = this.viewport.right() - barW;
        ui.fill(barX, this.viewport.y(), barX + barW, this.viewport.bottom(), UiTheme.HAIRLINE);

        int ty = this.thumbTop();
        int th = this.thumbHeight();
        int thumbCol = this.dragging ? UiTheme.TEXT_PRIMARY
                : (hovered ? UiTheme.BORDER_FOCUS : UiTheme.BORDER_HOVER);
        ui.fill(barX, ty, barX + barW, ty + th, thumbCol);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !this.isScrollable()) return false;
        if (!this.hitRect().contains(mouseX, mouseY)) return false;

        int ty = this.thumbTop();
        int th = this.thumbHeight();
        if (mouseY >= ty && mouseY <= ty + th) {
            this.dragGrabOffset = mouseY - ty;
        } else {
            this.dragGrabOffset = th / 2.0;
            this.applyDrag(mouseY);
        }
        this.dragging = true;
        return true;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (this.dragging && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.applyDrag(mouseY);
            return true;
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (this.dragging && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.dragging = false;
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        if (this.viewport.contains(mouseX, mouseY) && this.isScrollable()) {
            this.scroll = clamp(this.scroll - verticalDelta * 22.0);
            return true;
        }
        return false;
    }

    private void applyDrag(double mouseY) {
        int travel = Math.max(1, this.viewport.h() - this.thumbHeight());
        double ratio = Math.max(0.0, Math.min(1.0, (mouseY - this.viewport.y() - this.dragGrabOffset) / travel));
        this.scroll = clamp(ratio * this.maxScroll());
    }
}
