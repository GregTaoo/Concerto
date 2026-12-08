package top.gregtao.concerto.screen.modern.ui;

import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;

/**
 * Minimal pixel-art volume icon button and upward-floating vertical slider popup.
 */
public final class PixelVolumePopup {

    private static final int POPUP_W = 28;
    private static final int POPUP_H = 92;

    private UiRect buttonRect = new UiRect(0, 0, 20, 20);
    private boolean open = false;
    private boolean dragging = false;

    public void setButtonRect(UiRect rect) {
        this.buttonRect = rect;
    }

    public boolean isOpen() {
        return this.open;
    }

    private UiRect popupRect() {
        return new UiRect(
                this.buttonRect.centerX() - POPUP_W / 2,
                Math.max(4, this.buttonRect.y() - POPUP_H - 4),
                POPUP_W,
                POPUP_H
        );
    }

    private UiRect trackRect(UiRect popup) {
        return new UiRect(popup.centerX() - 2, popup.y() + 18, 4, popup.h() - 26);
    }

    public void renderButton(UiGraphics ui, int mouseX, int mouseY) {
        boolean hov = this.buttonRect.contains(mouseX, mouseY);
        if (this.open) {
            ui.fillSurface(this.buttonRect, UiTheme.BTN_ACTIVE, UiTheme.BORDER_FOCUS);
        } else if (hov) {
            ui.fill(this.buttonRect, UiTheme.SURFACE_HOVER);
        }
        double vol = ClientConfig.INSTANCE.options.playerVolume;
        boolean muted = vol <= 0.001;
        int col = muted ? UiTheme.ACCENT_RED : (this.open || hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
        UiIcons.drawVolume(ui, this.buttonRect.centerX(), this.buttonRect.centerY(), muted, col);
    }

    public void renderPopup(UiGraphics ui, int mouseX, int mouseY) {
        if (!this.open) return;
        UiRect popup = this.popupRect();
        ui.fillSurface(popup, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        double vol = Math.max(0.0, Math.min(1.0, ClientConfig.INSTANCE.options.playerVolume));
        String pct = Math.round(vol * 100) + "";
        ui.drawCenteredText(pct, popup.centerX(), popup.y() + 5, UiTheme.TEXT_PRIMARY, false);

        UiRect track = this.trackRect(popup);
        ui.fill(track, UiTheme.PROGRESS_BG);
        int fillH = (int) Math.round(track.h() * vol);
        if (fillH > 0) {
            ui.fill(track.x(), track.bottom() - fillH, track.right(), track.bottom(), UiTheme.TEXT_PRIMARY);
        }
        int knobY = Math.max(track.y(), Math.min(track.bottom() - 3, track.bottom() - fillH - 1));
        ui.fill(track.x() - 3, knobY, track.right() + 3, knobY + 3, UiTheme.TEXT_PRIMARY);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (this.buttonRect.contains(mx, my)) {
            this.open = !this.open;
            return true;
        }
        if (this.open) {
            UiRect popup = this.popupRect();
            if (popup.contains(mx, my)) {
                this.dragging = true;
                this.updateVolume(my, this.trackRect(popup));
                return true;
            }
            this.open = false;
        }
        return false;
    }

    public boolean mouseDragged(double mx, double my, int button) {
        if (this.dragging && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.updateVolume(my, this.trackRect(this.popupRect()));
            return true;
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (this.dragging && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.dragging = false;
            ClientConfig.INSTANCE.writeOptions();
            return true;
        }
        return false;
    }

    private void updateVolume(double my, UiRect track) {
        if (track.h() <= 0) return;
        double ratio = 1.0 - (my - track.y()) / track.h();
        ClientConfig.INSTANCE.options.playerVolume = Math.max(0.0, Math.min(1.0, ratio));
        ConcertoClient.syncPlayerVolume();
    }
}
