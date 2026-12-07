package top.gregtao.concerto.screen.preview.ui;

import top.gregtao.concerto.screen.preview.compat.UiGraphics;

/**
 * Lifecycle and input contract for each workspace tab pane or inline modal.
 */
public interface WorkspacePane {

    default void onActivate(WorkspaceHost host) {}

    default void onDeactivate(WorkspaceHost host) {}

    default void tick() {}

    void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta);

    default boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return false;
    }

    default boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        return false;
    }

    default boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }
}
