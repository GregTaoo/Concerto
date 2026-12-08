package top.gregtao.concerto.screen.modern.modal;

import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable minimal confirmation modal (e.g. for deleting a local playlist).
 */
public class ConfirmActionModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final String title;
    private final String message;
    private final Runnable onConfirm;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private UiRect modalRect = new UiRect(0, 0, 0, 0);

    public ConfirmActionModal(WorkspaceHost host, String title, String message, Runnable onConfirm) {
        this.host = host;
        this.title = title != null ? title : "";
        this.message = message != null ? message : "";
        this.onConfirm = onConfirm;
    }

    private void confirm() {
        this.host.closeModal();
        if (this.onConfirm != null) {
            this.onConfirm.run();
        }
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        int mw = Math.min(310, screenBounds.w() - 32);
        int mh = 88;
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        UiRect head = new UiRect(inner.x(), inner.y(), inner.w(), 16);
        ui.drawEllipsizedText(this.title, head.x(), ui.textCenterY(head), head.w() - 22, UiTheme.TEXT_PRIMARY, true);

        UiRect closeBtn = new UiRect(head.right() - 16, head.y(), 16, 16);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(closeBtn, this.host::closeModal));

        ui.drawEllipsizedText(this.message, inner.x(), inner.y() + 24, inner.w(), UiTheme.TEXT_SECONDARY, false);

        int btnY = inner.bottom() - UiTheme.CONTROL_HEIGHT;
        int btnW = (inner.w() - 6) / 2;
        UiRect okBtn = new UiRect(inner.x(), btnY, btnW, UiTheme.CONTROL_HEIGHT);
        UiRect cancelBtn = new UiRect(inner.right() - btnW, btnY, btnW, UiTheme.CONTROL_HEIGHT);

        ui.drawButton(okBtn, Component.translatable("concerto.screen.delete").getString(),
                okBtn.contains(mouseX, mouseY), true, true);
        ui.drawButton(cancelBtn, CommonComponents.GUI_CANCEL.getString(),
                cancelBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(okBtn, this::confirm));
        this.clicks.add(Pair.of(cancelBtn, this.host::closeModal));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (!this.modalRect.contains(mouseX, mouseY)) {
            this.host.closeModal();
            return true;
        }
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            this.confirm();
            return true;
        }
        return false;
    }
}
