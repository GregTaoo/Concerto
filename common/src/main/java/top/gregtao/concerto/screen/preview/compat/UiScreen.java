package top.gregtao.concerto.screen.preview.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import top.gregtao.concerto.screen.preview.ui.UiTheme;

import java.nio.file.Path;
import java.util.List;

/**
 * Version-agnostic Screen adapter for the Concerto Preview UI.
 * Subclasses override onRender / onMouseClick / onMouseDrag / onMouseRelease /
 * onMouseScroll / onKeyPress so MC 1.20.1 ~ 26.3+ signature changes stay
 * isolated inside this single file.
 */
public abstract class UiScreen extends Screen {

    protected final Screen parent;

    protected UiScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    protected void openScreen(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    public void onClose() {
        this.openScreen(this.parent);
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, UiTheme.BACKDROP);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.renderBackground(graphics, mouseX, mouseY, delta);
        UiGraphics ui = new UiGraphics(graphics, this.font);
        this.onRenderBackgroundLayer(ui, mouseX, mouseY, delta);
        super.render(graphics, mouseX, mouseY, delta);
        this.onRenderForegroundLayer(ui, mouseX, mouseY, delta);
    }

    protected void onRenderBackgroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {}

    protected void onRenderForegroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {}

    protected boolean onMouseClick(double mouseX, double mouseY, int button) {
        return false;
    }

    protected boolean onMouseDrag(double mouseX, double mouseY, int button, double dx, double dy) {
        return false;
    }

    protected boolean onMouseRelease(double mouseX, double mouseY, int button) {
        return false;
    }

    protected boolean onMouseScroll(double mouseX, double mouseY, double verticalDelta) {
        return false;
    }

    protected boolean onKeyPress(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.onMouseClick(mouseX, mouseY, button)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.onMouseDrag(mouseX, mouseY, button, dx, dy)) return true;
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.onMouseRelease(mouseX, mouseY, button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.onMouseScroll(mouseX, mouseY, verticalAmount)) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    protected void onFilesDropped(List<Path> paths) {}

    @Override
    public void onFilesDrop(List<Path> paths) {
        this.onFilesDropped(paths);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.onKeyPress(keyCode, scanCode, modifiers)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
