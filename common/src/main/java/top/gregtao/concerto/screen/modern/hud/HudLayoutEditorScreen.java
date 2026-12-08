package top.gregtao.concerto.screen.modern.hud;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.compat.UiScreen;
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive full-screen HUD Layout Editor for Modern HUD:
 * - Drag Music Info Card or Lyrics Bar anywhere on screen over the live game world
 * - Automatically locks to the nearest 9-point screen anchor + integer pixel offset
 * - Magnetic center & edge-margin snapping (hold Shift to disable)
 * - Arrow keys nudge selected module by 1px (Shift+Arrow = 5px)
 */
public class HudLayoutEditorScreen extends UiScreen {

    private enum Module { CARD, LYRICS }

    private static final int SNAP_CENTER_TOL = 6;
    private static final int SNAP_EDGE_TOL = 5;

    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private Module selected = Module.CARD;
    private Module dragging = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    private UiRect cardRect = new UiRect(0, 0, 0, 0);
    private UiRect lyricsRect = new UiRect(0, 0, 0, 0);

    private boolean snappedCenterX = false;
    private boolean snappedCenterY = false;

    public HudLayoutEditorScreen(Screen parent) {
        super(Component.translatable("concerto.modern.hud.edit_layout"), parent);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Keep the live Minecraft world visible (no heavy blur) with a subtle dim scrim
        graphics.fill(0, 0, this.width, this.height, 0x36000000);
        UiGraphics ui = new UiGraphics(graphics, this.font);
        this.onRenderBackgroundLayer(ui, mouseX, mouseY, delta);
        this.onRenderForegroundLayer(ui, mouseX, mouseY, delta);
    }

    @Override
    protected void onRenderBackgroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {
        this.clicks.clear();

        // Subtle 3x3 guide grid while dragging
        if (this.dragging != null) {
            int t1x = this.width / 3;
            int t2x = this.width * 2 / 3;
            int t1y = this.height / 3;
            int t2y = this.height * 2 / 3;
            ui.fill(t1x, 0, t1x + 1, this.height, 0x16FFFFFF);
            ui.fill(t2x, 0, t2x + 1, this.height, 0x16FFFFFF);
            ui.fill(0, t1y, this.width, t1y + 1, 0x16FFFFFF);
            ui.fill(0, t2y, this.width, t2y + 1, 0x16FFFFFF);

            if (this.snappedCenterX) {
                ui.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x8855CC66);
            }
            if (this.snappedCenterY) {
                ui.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x8855CC66);
            }
        }

        // Render live Modern HUD modules in preview mode
        this.cardRect = ModernHudRenderer.renderMusicCard(ui, this.width, this.height, mouseX, mouseY, delta, true);
        this.lyricsRect = ModernHudRenderer.renderLyricsBar(ui, this.width, this.height, true);

        // Draw crisp interactive outlines & anchor coordinate badges
        this.drawModuleOverlay(ui, Module.CARD, this.cardRect,
                ClientConfig.INSTANCE.modernHudCardPosSupplier, mouseX, mouseY);
        this.drawModuleOverlay(ui, Module.LYRICS, this.lyricsRect,
                ClientConfig.INSTANCE.modernHudLyricsPosSupplier, mouseX, mouseY);

        // Compact floating top toolbar (avoids hotbar & bottom lyrics)
        String hint = Component.translatable("concerto.modern.hud.editor.hint").getString();
        int hintW = Math.min(this.width - 20, ui.fontWidth(hint) + 18);
        UiRect hintBar = new UiRect((this.width - hintW) / 2, 8, hintW, 18);
        ui.fillSurface(hintBar, UiTheme.SURFACE_MODAL, UiTheme.BORDER);
        ui.drawCenteredEllipsizedText(hint, hintBar, UiTheme.TEXT_SECONDARY, false);

        String resetLbl = Component.translatable("concerto.reset").getString();
        String saveLbl = Component.translatable("concerto.screen.save").getString();
        int resetW = Math.max(54, ui.fontWidth(resetLbl) + 16);
        int saveW = Math.max(54, ui.fontWidth(saveLbl) + 16);
        int totalBtnW = resetW + 6 + saveW;
        int bx = (this.width - totalBtnW) / 2;
        int by = hintBar.bottom() + 6;

        UiRect resetBtn = new UiRect(bx, by, resetW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(resetBtn, resetLbl, resetBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(resetBtn, () -> {
            ClientConfig.INSTANCE.options.modernHudCardPosition = "1.0-6,0.0+6";
            ClientConfig.INSTANCE.options.modernHudLyricsPosition = "0.5,1.0-48";
            ClientConfig.INSTANCE.parseOptions();
        }));

        UiRect saveBtn = new UiRect(resetBtn.right() + 6, by, saveW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(saveBtn, saveLbl, saveBtn.contains(mouseX, mouseY), true, true);
        this.clicks.add(Pair.of(saveBtn, () -> {
            ClientConfig.INSTANCE.writeOptions();
            this.onClose();
        }));
    }

    private void drawModuleOverlay(UiGraphics ui, Module mod, UiRect rect,
                                   ClientConfig.PositionXYSupplier sup, int mouseX, int mouseY) {
        boolean isDrag = this.dragging == mod;
        boolean isSel = this.selected == mod;
        boolean hov = rect.contains(mouseX, mouseY);
        int borderCol = isDrag ? UiTheme.ACCENT_GREEN
                : (isSel || hov ? UiTheme.BORDER_FOCUS : UiTheme.BORDER);
        UiRect frame = new UiRect(rect.x() - 1, rect.y() - 1, rect.w() + 2, rect.h() + 2);
        ui.drawBorder(frame, borderCol);

        if (isSel || hov || isDrag) {
            String name = Component.translatable(mod == Module.CARD
                    ? "concerto.modern.hud.editor.card"
                    : "concerto.modern.hud.editor.lyrics").getString();
            String anchor = Component.translatable(ModernHudRenderer.anchorNameKey(sup)).getString();
            String tag = name + " · " + anchor + " (" + sup.getX().getDelta() + ", " + sup.getY().getDelta() + ")";
            int tw = ui.fontWidth(tag) + 10;
            int tx = Math.max(4, Math.min(this.width - tw - 4, rect.centerX() - tw / 2));
            int ty = rect.y() > 22 ? rect.y() - 16 : rect.bottom() + 4;
            UiRect badge = new UiRect(tx, ty, tw, 14);
            ui.fillSurface(badge, UiTheme.SURFACE_MODAL, isDrag ? UiTheme.ACCENT_GREEN : UiTheme.BORDER);
            ui.drawCenteredEllipsizedText(tag, badge, isDrag ? UiTheme.ACCENT_GREEN : UiTheme.TEXT_PRIMARY, false);
        }
    }

    private void applyPosition(Module mod, int newX, int newY, int w, int h, boolean allowSnap) {
        this.snappedCenterX = false;
        this.snappedCenterY = false;

        int x = Math.max(0, Math.min(Math.max(0, this.width - w), newX));
        int y = Math.max(0, Math.min(Math.max(0, this.height - h), newY));

        if (allowSnap && !hasShiftDown()) {
            // Magnetic center & exact screen-edge (0px) snap
            int cx = x + w / 2;
            int cy = y + h / 2;
            if (Math.abs(cx - this.width / 2) <= SNAP_CENTER_TOL) {
                x = this.width / 2 - w / 2;
                this.snappedCenterX = true;
            } else if (x <= SNAP_EDGE_TOL) {
                x = 0;
            } else if (this.width - (x + w) <= SNAP_EDGE_TOL) {
                x = this.width - w;
            }

            if (Math.abs(cy - this.height / 2) <= SNAP_CENTER_TOL) {
                y = this.height / 2 - h / 2;
                this.snappedCenterY = true;
            } else if (y <= SNAP_EDGE_TOL) {
                y = 0;
            } else if (this.height - (y + h) <= SNAP_EDGE_TOL) {
                y = this.height - h;
            }
        }

        String encoded = ModernHudRenderer.encodeAnchoredPos(new UiRect(x, y, w, h), this.width, this.height);
        if (mod == Module.CARD) {
            ClientConfig.INSTANCE.options.modernHudCardPosition = encoded;
        } else {
            ClientConfig.INSTANCE.options.modernHudLyricsPosition = encoded;
        }
        ClientConfig.INSTANCE.parseOptions();
    }

    @Override
    protected boolean onMouseClick(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
                return true;
            }
        }
        if (this.cardRect.contains(mouseX, mouseY)) {
            this.selected = Module.CARD;
            this.dragging = Module.CARD;
            this.dragOffsetX = (int) mouseX - this.cardRect.x();
            this.dragOffsetY = (int) mouseY - this.cardRect.y();
            return true;
        }
        if (this.lyricsRect.contains(mouseX, mouseY)) {
            this.selected = Module.LYRICS;
            this.dragging = Module.LYRICS;
            this.dragOffsetX = (int) mouseX - this.lyricsRect.x();
            this.dragOffsetY = (int) mouseY - this.lyricsRect.y();
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseDrag(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.dragging != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            UiRect cur = this.dragging == Module.CARD ? this.cardRect : this.lyricsRect;
            this.applyPosition(this.dragging, (int) mouseX - this.dragOffsetX, (int) mouseY - this.dragOffsetY,
                    cur.w(), cur.h(), true);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onMouseRelease(double mouseX, double mouseY, int button) {
        if (this.dragging != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.dragging = null;
            this.snappedCenterX = false;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onKeyPress(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            ClientConfig.INSTANCE.writeOptions();
            this.onClose();
            return true;
        }
        int step = hasShiftDown() ? 5 : 1;
        UiRect cur = this.selected == Module.CARD ? this.cardRect : this.lyricsRect;
        return switch (keyCode) {
            case InputConstants.KEY_LEFT -> { this.applyPosition(this.selected, cur.x() - step, cur.y(), cur.w(), cur.h(), false); yield true; }
            case InputConstants.KEY_RIGHT -> { this.applyPosition(this.selected, cur.x() + step, cur.y(), cur.w(), cur.h(), false); yield true; }
            case InputConstants.KEY_UP -> { this.applyPosition(this.selected, cur.x(), cur.y() - step, cur.w(), cur.h(), false); yield true; }
            case InputConstants.KEY_DOWN -> { this.applyPosition(this.selected, cur.x(), cur.y() + step, cur.w(), cur.h(), false); yield true; }
            default -> false;
        };
    }
}
