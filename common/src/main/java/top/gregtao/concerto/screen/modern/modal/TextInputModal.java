package top.gregtao.concerto.screen.modern.modal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;
import top.gregtao.concerto.screen.modern.ui.WorkspaceHost;
import top.gregtao.concerto.screen.modern.ui.WorkspacePane;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Minimal, Minecraft-natural modal for single-line text input (e.g. renaming tracks or rooms).
 */
public class TextInputModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final String titleKey;
    private final String hintKey;
    private final int maxLength;
    private final String initialValue;
    private final Consumer<String> onSave;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private EditBox inputBox;
    private UiRect modalRect = new UiRect(0, 0, 0, 0);
    private UiRect inputRect = new UiRect(0, 0, 0, 0);

    public TextInputModal(WorkspaceHost host, String titleKey, String hintKey, int maxLength,
                          String initialValue, Consumer<String> onSave) {
        this.host = host;
        this.titleKey = titleKey;
        this.hintKey = hintKey;
        this.maxLength = maxLength;
        this.initialValue = initialValue != null ? initialValue : "";
        this.onSave = onSave;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.inputBox = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 12,
                Component.translatable(this.hintKey));
        this.inputBox.setMaxLength(this.maxLength);
        this.inputBox.setValue(this.initialValue);
        host.registerEditBox(this.inputBox);
        host.focusEditBox(this.inputBox);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.inputBox != null) {
            host.removeEditBox(this.inputBox);
            this.inputBox = null;
        }
    }

    private void save() {
        if (this.inputBox == null) return;
        String val = this.inputBox.getValue().trim();
        if (val.isEmpty()) return;
        this.onSave.accept(val);
        this.host.closeModal();
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        int mw = Math.min(300, screenBounds.w() - 32);
        int mh = 92;
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        ui.drawText(Component.translatable(this.titleKey), inner.x(), inner.y(), UiTheme.TEXT_PRIMARY, true);

        UiRect inputRect = new UiRect(inner.x(), inner.y() + 18, inner.w(), UiTheme.CONTROL_HEIGHT);
        this.inputRect = inputRect;
        ui.drawInputBox(inputRect, this.inputBox, Component.translatable(this.hintKey).getString());

        int btnY = inner.bottom() - UiTheme.CONTROL_HEIGHT;
        int btnW = (inner.w() - 6) / 2;
        UiRect saveBtn = new UiRect(inner.x(), btnY, btnW, UiTheme.CONTROL_HEIGHT);
        UiRect cancelBtn = new UiRect(inner.right() - btnW, btnY, btnW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(saveBtn, Component.translatable("concerto.screen.save").getString(), saveBtn.contains(mouseX, mouseY), true, true);
        ui.drawButton(cancelBtn, CommonComponents.GUI_CANCEL.getString(), cancelBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(saveBtn, this::save));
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
        if (this.inputRect.contains(mouseX, mouseY) && this.inputBox != null) {
            this.host.focusEditBox(this.inputBox);
            return false;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            this.save();
            return true;
        }
        return false;
    }
}
