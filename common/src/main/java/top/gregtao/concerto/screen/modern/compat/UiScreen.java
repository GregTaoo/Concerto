package top.gregtao.concerto.screen.modern.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import top.gregtao.concerto.screen.modern.ui.UiTheme;

import java.nio.file.Path;
import java.util.List;

/**
 * Version-agnostic Screen adapter for the Concerto Preview UI.
 * Uses Minecraft's native blurred background + subtle neutral scrim so the UI
 * blends naturally with the game world and panorama.
 */
public abstract class UiScreen extends Screen {

    protected final Screen parent;

    protected UiScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    protected void openScreen(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    @Override
    public void onClose() {
        this.openScreen(this.parent);
    }

    @Override
    public void extractBackground(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        graphics.fill(0, 0, this.width, this.height, UiTheme.SCRIM);
        this.onRenderBackgroundLayer(new UiGraphics(graphics, this.font), mouseX, mouseY, delta);
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        this.onRenderForegroundLayer(new UiGraphics(graphics, this.font), mouseX, mouseY, delta);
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

    protected static boolean isShiftDown() {
        return Minecraft.getInstance().hasShiftDown();
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubled) {
        if (this.onMouseClick(event.x(), event.y(), event.button())) return true;
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(@NotNull MouseButtonEvent event, double dx, double dy) {
        if (this.onMouseDrag(event.x(), event.y(), event.button(), dx, dy)) return true;
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(@NotNull MouseButtonEvent event) {
        if (this.onMouseRelease(event.x(), event.y(), event.button())) return true;
        return super.mouseReleased(event);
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
    public boolean keyPressed(@NotNull KeyEvent event) {
        if (this.onKeyPress(event.key(), event.scancode(), event.modifiers())) return true;
        return super.keyPressed(event);
    }
}
