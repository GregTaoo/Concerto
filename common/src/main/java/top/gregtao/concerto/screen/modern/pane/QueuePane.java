package top.gregtao.concerto.screen.modern.pane;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.screen.modern.ConcertoWorkspaceScreen;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.*;

/**
 * Minimal, Minecraft-natural Queue pane:
 * - Single clean 20px toolbar (filter input + Add + Clear + track count)
 * - Open scrollable track list with subtle row dividers, drag-to-reorder, and pixel hover actions
 */
public class QueuePane implements WorkspacePane {

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<Pair<UUID, UiRect>> visibleRows = new ArrayList<>();

    private EditBox filterBox;
    private String lastFilter = "";
    private final UiScrollbar scrollbar = new UiScrollbar();
    private UiRect viewport = new UiRect(0, 0, 0, 0);
    private UiRect inputRect = new UiRect(0, 0, 0, 0);

    private UUID selectedId = null;
    private UUID lastClickedId = null;
    private long lastClickTime = 0;

    private UUID draggedId = null;
    private double dragStartY = 0;
    private boolean dragging = false;
    private UUID dropBeforeId = null;

    public QueuePane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        String prev = this.filterBox != null ? this.filterBox.getValue() : "";
        this.filterBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 12,
                Component.translatable("concerto.screen.search"));
        this.filterBox.setMaxLength(128);
        this.filterBox.setValue(prev);
        this.lastFilter = prev;
        this.filterBox.setResponder(v -> {
            if (!v.equals(this.lastFilter)) {
                this.lastFilter = v;
                this.scrollbar.reset();
            }
        });
        host.registerEditBox(this.filterBox);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.filterBox != null) {
            host.removeEditBox(this.filterBox);
            this.filterBox = null;
        }
        this.draggedId = null;
        this.dragging = false;
        this.dropBeforeId = null;
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        this.visibleRows.clear();

        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);

        List<Pair<UUID, Music>> allTracks = new ArrayList<>();
        MusicPlayerHandler.INSTANCE.getMusicList().forEach((id, m) -> allTracks.add(Pair.of(id, m)));
        String filter = this.filterBox != null ? this.filterBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<Pair<UUID, Music>> filtered = new ArrayList<>();
        for (Pair<UUID, Music> entry : allTracks) {
            MusicMetaData meta = entry.getSecond().getMeta();
            if (filter.isEmpty()
                    || meta.title().toLowerCase(Locale.ROOT).contains(filter)
                    || meta.author().toLowerCase(Locale.ROOT).contains(filter)) {
                filtered.add(entry);
            }
        }

        // Single clean toolbar row (exact 20px height)
        int barY = inner.y();
        boolean canEdit = PlayerPermissions.canModifyMusicList();

        String clearLbl = Component.translatable("concerto.screen.clear").getString();
        int clearW = Math.max(44, ui.fontWidth(clearLbl) + 14);
        UiRect clearBtn = new UiRect(inner.right() - clearW, barY, clearW, UiTheme.CONTROL_HEIGHT);
        boolean clearHov = canEdit && clearBtn.contains(mouseX, mouseY);
        ui.drawButton(clearBtn, clearLbl, clearHov, false, canEdit);
        if (canEdit) {
            this.clicks.add(Pair.of(clearBtn, () -> {
                MusicPlayerHandler.INSTANCE.clear();
                this.host.showToast(Component.translatable("concerto.player.clear").getString());
            }));
        }

        String addLbl = "+ " + Component.translatable("concerto.screen.add").getString();
        int addW = Math.max(48, ui.fontWidth(addLbl) + 14);
        UiRect addBtn = new UiRect(clearBtn.x() - addW - 4, barY, addW, UiTheme.CONTROL_HEIGHT);
        boolean addHov = canEdit && addBtn.contains(mouseX, mouseY);
        ui.drawButton(addBtn, addLbl, addHov, false, canEdit);
        if (canEdit) {
            this.clicks.add(Pair.of(addBtn, () -> this.host.switchTab(ConcertoWorkspaceScreen.WorkspaceTab.IMPORT)));
        }

        String countText = filter.isEmpty()
                ? String.valueOf(allTracks.size())
                : filtered.size() + "/" + allTracks.size();
        int countW = ui.fontWidth(countText) + 10;
        UiRect countRect = new UiRect(addBtn.x() - countW - 4, barY, countW, UiTheme.CONTROL_HEIGHT);
        ui.drawCenteredEllipsizedText(countText, countRect, UiTheme.TEXT_MUTED, false);

        UiRect inputRect = new UiRect(inner.x(), barY, Math.max(60, countRect.x() - inner.x() - 4), UiTheme.CONTROL_HEIGHT);
        this.inputRect = inputRect;
        ui.drawInputBox(inputRect, this.filterBox, Component.translatable("concerto.screen.search").getString());

        // Open scrollable list (no extra divider line below search bar)
        int listTop = barY + UiTheme.CONTROL_HEIGHT + 6;
        this.viewport = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));

        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = filtered.size() * rowH;
        this.scrollbar.updateBounds(this.viewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        UUID currentId = MusicPlayerHandler.INSTANCE.getCurrentIndex();
        ui.enableScissor(this.viewport);
        if (filtered.isEmpty()) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.not_playing").getString(),
                    this.viewport, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < filtered.size(); i++) {
                int ry = this.viewport.y() + i * rowH - scrollPx;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                Pair<UUID, Music> pair = filtered.get(i);
                UUID id = pair.getFirst();
                Music music = pair.getSecond();
                MusicMetaData meta = music.getMeta();
                boolean isPlaying = id.equals(currentId);
                boolean isSelected = id.equals(this.selectedId);
                boolean isDragged = this.dragging && id.equals(this.draggedId);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
                this.visibleRows.add(Pair.of(id, row));

                boolean hovered = !this.dragging && this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (isDragged) {
                    ui.fill(row, UiTheme.SURFACE_ACTIVE);
                } else if (isPlaying) {
                    ui.fill(row, UiTheme.ACCENT_GREEN_DIM);
                    ui.fill(row.x(), row.y() + 4, row.x() + 2, row.bottom() - 4, UiTheme.ACCENT_GREEN);
                } else if (hovered || isSelected) {
                    ui.fill(row, UiTheme.SURFACE_HOVER);
                }
                ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

                if (this.dragging && id.equals(this.dropBeforeId)) {
                    ui.fill(row.x(), row.y(), row.right(), row.y() + 2, UiTheme.TEXT_PRIMARY);
                }

                // Register row click BEFORE hover icons so reverse hit-testing gives icons priority!
                // Clamp hit area to viewport so partially scrolled rows above viewport never steal clicks.
                if (this.viewport.contains(mouseX, mouseY)) {
                    this.clicks.add(Pair.of(row, () -> {
                        long now = System.currentTimeMillis();
                        if (id.equals(this.lastClickedId) && now - this.lastClickTime < 350L) {
                            this.playTrack(id, music);
                        }
                        this.selectedId = id;
                        this.lastClickedId = id;
                        this.lastClickTime = now;
                    }));
                }

                // Track index or playing triangle (dynamic width so 3-4 digit indices never truncate)
                int idxW = Math.max(22, ui.fontWidth(String.valueOf(filtered.size())) + 6);
                UiRect idxBox = new UiRect(row.x() + 4, row.y(), idxW, row.h());
                if (isPlaying) {
                    UiIcons.drawPlay(ui, idxBox.centerX(), idxBox.centerY(), UiTheme.ACCENT_GREEN);
                } else {
                    ui.drawCenteredText(String.valueOf(i + 1), idxBox.centerX(), ui.textCenterY(idxBox), UiTheme.TEXT_MUTED, false);
                }

                int actionsW = hovered ? 84 : 42;
                int textX = idxBox.right() + 4;
                int textW = Math.max(40, row.right() - textX - actionsW - 4);
                ui.drawEllipsizedText(meta.title(), textX, row.y() + 4, textW,
                        isPlaying ? UiTheme.ACCENT_GREEN : UiTheme.TEXT_PRIMARY, isPlaying);
                ui.drawEllipsizedText(meta.author(), textX, row.y() + 14, textW, UiTheme.TEXT_MUTED, false);

                if (hovered) {
                    int ax = row.right() - 80;
                    int ay = row.centerY() - 9;
                    this.rowIcon(ui, new UiRect(ax, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_GREEN,
                            (g, cx, cy, col) -> UiIcons.drawPlay(g, cx, cy, col),
                            () -> this.playTrack(id, music));
                    ax += 20;
                    if (canEdit) {
                        this.rowIcon(ui, new UiRect(ax, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_GOLD,
                                (g, cx, cy, col) -> UiIcons.drawEdit(g, cx, cy, col),
                                () -> this.host.openRenameTrack(id, music));
                    }
                    ax += 20;
                    this.rowIcon(ui, new UiRect(ax, ay, 18, 18), mouseX, mouseY, UiTheme.TEXT_PRIMARY,
                            (g, cx, cy, col) -> UiIcons.drawInfo(g, cx, cy, col),
                            () -> this.host.openTrackInfo(music));
                    ax += 20;
                    if (canEdit) {
                        this.rowIcon(ui, new UiRect(ax, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_RED,
                                (g, cx, cy, col) -> UiIcons.drawTrash(g, cx, cy, col),
                                () -> MusicPlayerHandler.INSTANCE.removeAsync(id, () -> {}));
                    }
                } else {
                    String dur = meta.getDuration() != null ? meta.getDuration().toShortString() : "";
                    ui.drawRightText(dur, row.right() - 4, ui.textCenterY(row), UiTheme.TEXT_MUTED, false);
                }
            }
            if (this.dragging && this.dropBeforeId == null && !this.visibleRows.isEmpty()) {
                UiRect last = this.visibleRows.get(this.visibleRows.size() - 1).getSecond();
                ui.fill(last.x(), last.bottom() - 2, last.right(), last.bottom(), UiTheme.TEXT_PRIMARY);
            }
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    @FunctionalInterface
    private interface IconPainter {
        void paint(UiGraphics ui, int cx, int cy, int color);
    }

    private void rowIcon(UiGraphics ui, UiRect r, int mx, int my, int hoverCol, IconPainter painter, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        if (hov) ui.fill(r, UiTheme.SURFACE_ACTIVE);
        painter.paint(ui, r.centerX(), r.centerY(), hov ? hoverCol : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(r, onClick));
    }

    private void playTrack(UUID id, Music music) {
        if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) {
            ServerMusicAgentManager.clientAddMusic(music);
        } else {
            MusicPlayerHandler.INSTANCE.setCurrentIndex(id);
        }
    }

    private UUID findDropBefore(double mouseY) {
        for (Pair<UUID, UiRect> entry : this.visibleRows) {
            if (mouseY < entry.getSecond().centerY()) {
                return entry.getFirst();
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.scrollbar.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (this.inputRect.contains(mouseX, mouseY) && this.filterBox != null) {
            this.host.focusEditBox(this.filterBox);
            return false; // allow EditBox to position cursor too
        }
        if (PlayerPermissions.canReorderMusicList() && this.viewport.contains(mouseX, mouseY)) {
            for (Pair<UUID, UiRect> entry : this.visibleRows) {
                UiRect row = entry.getSecond();
                if (row.contains(mouseX, mouseY) && mouseX < row.right() - 84) {
                    this.draggedId = entry.getFirst();
                    this.dragStartY = mouseY;
                    this.dragging = false;
                    break;
                }
            }
        }
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.scrollbar.mouseDragged(mouseX, mouseY, button)) return true;
        if (button == InputConstants.MOUSE_BUTTON_LEFT && this.draggedId != null && PlayerPermissions.canReorderMusicList()) {
            if (!this.dragging && Math.abs(mouseY - this.dragStartY) >= 5.0) {
                this.dragging = true;
            }
            if (this.dragging) {
                this.dropBeforeId = this.findDropBefore(mouseY);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.scrollbar.mouseReleased(button)) return true;
        if (button == InputConstants.MOUSE_BUTTON_LEFT && this.draggedId != null) {
            UUID source = this.draggedId;
            boolean wasDragging = this.dragging;
            UUID before = this.dropBeforeId;
            this.draggedId = null;
            this.dragging = false;
            this.dropBeforeId = null;
            if (wasDragging && PlayerPermissions.canReorderMusicList()) {
                MusicPlayerHandler.INSTANCE.moveMusic(source, before);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        return this.scrollbar.mouseScrolled(mouseX, mouseY, verticalDelta);
    }
}
