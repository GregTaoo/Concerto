package top.gregtao.concerto.screen.preview.ui;

/**
 * Immutable integer pixel rectangle with composable layout helpers.
 */
public record UiRect(int x, int y, int w, int h) {

    public int right() {
        return this.x + this.w;
    }

    public int bottom() {
        return this.y + this.h;
    }

    public int centerX() {
        return this.x + this.w / 2;
    }

    public int centerY() {
        return this.y + this.h / 2;
    }

    public boolean contains(double mx, double my) {
        return mx >= this.x && mx < this.right() && my >= this.y && my < this.bottom();
    }

    public UiRect inset(int pad) {
        return this.inset(pad, pad);
    }

    public UiRect inset(int px, int py) {
        return new UiRect(this.x + px, this.y + py, Math.max(0, this.w - px * 2), Math.max(0, this.h - py * 2));
    }

    public UiRect[] splitLeft(int leftWidth, int gap) {
        int lw = Math.min(leftWidth, this.w);
        int rx = this.x + lw + gap;
        int rw = Math.max(0, this.right() - rx);
        return new UiRect[]{
                new UiRect(this.x, this.y, lw, this.h),
                new UiRect(rx, this.y, rw, this.h)
        };
    }

    public UiRect[] splitRight(int rightWidth, int gap) {
        int rw = Math.min(rightWidth, this.w);
        int rx = this.right() - rw;
        int lw = Math.max(0, rx - gap - this.x);
        return new UiRect[]{
                new UiRect(this.x, this.y, lw, this.h),
                new UiRect(rx, this.y, rw, this.h)
        };
    }

    public UiRect[] splitTop(int topHeight, int gap) {
        int th = Math.min(topHeight, this.h);
        int by = this.y + th + gap;
        int bh = Math.max(0, this.bottom() - by);
        return new UiRect[]{
                new UiRect(this.x, this.y, this.w, th),
                new UiRect(this.x, by, this.w, bh)
        };
    }

    public UiRect[] splitBottom(int bottomHeight, int gap) {
        int bh = Math.min(bottomHeight, this.h);
        int by = this.bottom() - bh;
        int th = Math.max(0, by - gap - this.y);
        return new UiRect[]{
                new UiRect(this.x, this.y, this.w, th),
                new UiRect(this.x, by, this.w, bh)
        };
    }
}
