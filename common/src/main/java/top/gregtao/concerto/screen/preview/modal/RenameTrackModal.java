package top.gregtao.concerto.screen.preview.modal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Inline modern pixel-art modal for renaming a track in the main playlist.
 */
public class RenameTrackModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final String initialTitle;
    private final Consumer<String> onSave;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private EditBox inputBox;
    private UiRect modalRect = new UiRect(0, 0, 0, 0);

    public RenameTrackModal(WorkspaceHost host, String initialTitle, Consumer<String> onSave) {
        this.host = host;
        this.initialTitle = initialTitle != null ? initialTitle : "";
        this.onSave = onSave;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.inputBox = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 20,
                Component.translatable("concerto.screen.edit_music_title.hint"));
        this.inputBox.setMaxLength(1024);
        this.inputBox.setValue(this.initialTitle);
        this.inputBox.setFocused(true);
        host.registerEditBox(this.inputBox);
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
        ui.fill(screenBounds, 0xA805080D);

        int mw = Math.min(300, screenBounds.w() - 32);
        int mh = 94;
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillPixelPanel(this.modalRect, UiTheme.RAIL_BG, UiTheme.BORDER_ACCENT, true);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        ui.drawText(Component.translatable("concerto.screen.edit_music_title"), inner.x(), inner.y() + 2, UiTheme.ACCENT_CYAN, false);

        if (this.inputBox != null) {
            this.inputBox.setPosition(inner.x(), inner.y() + 18);
            this.inputBox.setWidth(inner.w());
            this.inputBox.visible = true;
            this.inputBox.active = true;
        }

        int btnY = inner.bottom() - 20;
        int btnW = (inner.w() - 6) / 2;
        this.btn(ui, new UiRect(inner.x(), btnY, btnW, 20), Component.translatable("concerto.screen.save").getString(),
                mouseX, mouseY, true, this::save);
        this.btn(ui, new UiRect(inner.x() + btnW + 6, btnY, btnW, 20), CommonComponents.GUI_CANCEL.getString(),
                mouseX, mouseY, false, this.host::closeModal);
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, true);
        ui.drawCenteredText(label, r.centerX(), r.centerY() - 4,
                active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY), false);
        this.clicks.add(Pair.of(r, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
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
        return false; // allow EditBox click through
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.save();
            return true;
        }
        return false;
    }
}
