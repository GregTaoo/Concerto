package top.gregtao.concerto.screen.modern.ui;

import net.minecraft.client.Minecraft;

/**
 * Horizontal ping-pong marquee state for text wider than its area.
 */
public class ScrollingText {
    public static int STOP_TICKS = 180;

    private int width = 0, maxWidth = 0;
    private float dx = 0, stopTicks = 0;
    private boolean stop = false, go_back = false;

    private void reset() {
        this.dx = 0;
        this.go_back = false;
        this.stop = true;
        this.stopTicks = STOP_TICKS;
    }

    public void setWidth(int width) {
        if (width != this.width) this.reset();
        this.width = width;
    }

    public void setMaxWidth(int maxWidth) {
        // 强制 Unicode 字体时，该宽度经常小范围变动，因此设置容许范围
        if (maxWidth > this.maxWidth + 5 || maxWidth < this.maxWidth - 5) this.reset();
        this.maxWidth = maxWidth;
    }

    public void tick(float speed) {
        if (this.width <= this.maxWidth) return;

        float delta = speed * 40f / Math.max(1, Minecraft.getInstance().getFps());
        if (this.stop) {
            this.stopTicks -= delta;
            if (this.stopTicks <= 0) {
                this.stop = false;
                this.go_back = !this.go_back;
            }
        } else {
            float limit = this.go_back ? 0 : (this.maxWidth - this.width);
            this.dx = this.go_back ? Math.min(limit, this.dx + delta) : Math.max(limit, this.dx - delta);
            if (this.dx == limit) {
                this.stop = true;
                this.stopTicks = STOP_TICKS;
            }
        }
    }

    public int getDx() {
        return this.width <= this.maxWidth ? (this.maxWidth - this.width) / 2 : (int) this.dx;
    }
}
