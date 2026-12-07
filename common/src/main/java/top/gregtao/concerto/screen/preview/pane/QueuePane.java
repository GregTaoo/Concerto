package top.gregtao.concerto.screen.preview.pane;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.preview.ConcertoWorkspaceScreen;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.*;

/**
 * Full-featured Queue (Main Playlist) pane:
 * - Case-insensitive substring filter (no regex crash)
 * - Drag-and-drop track reordering with visual cyan drop line
 * - Hover inline actions: Play, Rename (inline modal), Info (inline modal), Remove
 * - Double-click to play, Clear queue, quick switch to Import tab
 */
public class QueuePane implements WorkspacePane {

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<Pair<UUID, UiRect>> visibleRows = new ArrayList<>();

    private EditBox filterBox;
    private double scroll = 0;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    private UUID selectedId = null;
    private UUID lastClickedId = null;
    private long lastClickTime = 0;

    // Drag-to-reorder state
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
        this.filterBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 18,
                Component.translatable("concerto.screen.search"));
        this.filterBox.setMaxLength(128);
        this.filterBox.setValue(prev);
        this.filterBox.setResponder(v -> this.scroll = 0);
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

        UiRect inner = bounds.inset(UiTheme.SPACE_MD);
        UiRect[] topSplit = inner.splitTop(UiTheme.HEADER_HEIGHT, UiTheme.SPACE_SM);
        UiRect header = topSplit[0];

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

        Component titleComp = Component.translatable("concerto.preview.tab.queue");
        ui.drawText(titleComp, header.x(), header.y() + 6, UiTheme.TEXT_PRIMARY, false);
        ui.drawPixelBadge(header.x() + ui.fontWidth(titleComp) + 8, header.y() + 4,
                filtered.size() + "/" + allTracks.size(), UiTheme.CARD_BG, UiTheme.ACCENT_CYAN);
        ui.drawRightText(Component.translatable("concerto.preview.drag_hint").getString(),
                header.right(), header.y() + 6, UiTheme.TEXT_MUTED, false);
        ui.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), UiTheme.DIVIDER);

        int barY = inner.y() + UiTheme.HEADER_HEIGHT + 2;
        boolean canEdit = PlayerPermissions.canModifyMusicList();
        UiRect clearBtn = new UiRect(inner.right() - 56, barY, 56, 20);
        this.btn(ui, clearBtn, Component.translatable("concerto.screen.clear").getString(), mouseX, mouseY, false, canEdit, () -> {
            MusicPlayerHandler.INSTANCE.clear();
            this.host.showToast(Component.translatable("concerto.screen.clear").getString());
        });
        UiRect importBtn = new UiRect(clearBtn.x() - 62, barY, 58, 20);
        this.btn(ui, importBtn, "+ " + Component.translatable("concerto.screen.add").getString(), mouseX, mouseY, false, canEdit,
                () -> this.host.switchTab(ConcertoWorkspaceScreen.WorkspaceTab.IMPORT));

        if (this.filterBox != null) {
            this.filterBox.setPosition(inner.x(), barY + 1);
            this.filterBox.setWidth(Math.max(60, importBtn.x() - inner.x() - 6));
            this.filterBox.visible = true;
            this.filterBox.active = true;
        }

        int listTop = barY + 26;
        UiRect listRect = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));
        ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = listRect.inset(3);

        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = filtered.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

        UUID currentId = MusicPlayerHandler.INSTANCE.getCurrentIndex();
        ui.enableScissor(this.viewport);
        if (filtered.isEmpty()) {
            ui.drawCenteredText(Component.translatable("concerto.not_playing"),
                    this.viewport.centerX(), this.viewport.centerY() - 4, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < filtered.size(); i++) {
                int ry = this.viewport.y() + i * rowH - (int) this.scroll;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                Pair<UUID, Music> pair = filtered.get(i);
                UUID id = pair.getFirst();
                Music music = pair.getSecond();
                MusicMetaData meta = music.getMeta();
                boolean isPlaying = id.equals(currentId);
                boolean isSelected = id.equals(this.selectedId);
                boolean isDragged = this.dragging && id.equals(this.draggedId);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
                this.visibleRows.add(Pair.of(id, row));

                boolean hovered = !this.dragging && this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);

                int bg = isDragged ? UiTheme.ACCENT_CYAN_DIM
                        : isPlaying ? UiTheme.CARD_ACTIVE
                        : (hovered || isSelected ? UiTheme.CARD_HOVER : 0);
                if (bg != 0) ui.fill(row, bg);
                if (isPlaying) {
                    ui.fill(row.x(), row.y() + 2, row.x() + 2, row.bottom() - 2, UiTheme.ACCENT_MINT);
                }
                if (this.dragging && id.equals(this.dropBeforeId)) {
                    ui.fill(row.x(), row.y() - 1, row.right(), row.y() + 1, UiTheme.ACCENT_CYAN);
                }

                String idxLabel = isPlaying ? "▶" : String.valueOf(i + 1);
                ui.drawText(idxLabel, row.x() + 6, row.y() + 7, isPlaying ? UiTheme.ACCENT_MINT : UiTheme.TEXT_MUTED, false);

                int actionsW = hovered ? 82 : 44;
                int textX = row.x() + 24;
                int textW = Math.max(40, row.w() - 28 - actionsW);
                ui.drawEllipsizedText(meta.title(), textX, row.y() + 3, textW,
                        isPlaying ? UiTheme.ACCENT_CYAN : UiTheme.TEXT_PRIMARY, false);
                ui.drawEllipsizedText(meta.author(), textX, row.y() + 13, textW, UiTheme.TEXT_MUTED, false);

                if (hovered) {
                    int ax = row.right() - 78;
                    this.miniIcon(ui, new UiRect(ax, row.y() + 3, 18, 16), "▶", mouseX, mouseY, UiTheme.ACCENT_MINT,
                            () -> MusicPlayerHandler.INSTANCE.setCurrentIndex(id));
                    ax += 20;
                    if (canEdit) {
                        this.miniIcon(ui, new UiRect(ax, row.y() + 3, 18, 16), "✎", mouseX, mouseY, UiTheme.ACCENT_AMBER,
                                () -> this.host.openRenameTrack(id, music));
                    }
                    ax += 20;
                    this.miniIcon(ui, new UiRect(ax, row.y() + 3, 18, 16), "i", mouseX, mouseY, UiTheme.ACCENT_CYAN,
                            () -> this.host.openTrackInfo(music));
                    ax += 20;
                    if (canEdit) {
                        this.miniIcon(ui, new UiRect(ax, row.y() + 3, 18, 16), "✕", mouseX, mouseY, UiTheme.ACCENT_ROSE,
                                () -> MusicPlayerHandler.INSTANCE.removeAsync(id, () -> {}));
                    }
                } else {
                    String dur = meta.getDuration() != null ? meta.getDuration().toShortString() : "";
                    ui.drawRightText(dur, row.right() - 4, row.y() + 7, UiTheme.TEXT_MUTED, false);
                }

                this.clicks.add(Pair.of(row, () -> {
                    long now = System.currentTimeMillis();
                    if (id.equals(this.lastClickedId) && now - this.lastClickTime < 300L) {
                        MusicPlayerHandler.INSTANCE.setCurrentIndex(id);
                    }
                    this.selectedId = id;
                    this.lastClickedId = id;
                    this.lastClickTime = now;
                }));
            }
            if (this.dragging && this.dropBeforeId == null && !this.visibleRows.isEmpty()) {
                UiRect last = this.visibleRows.get(this.visibleRows.size() - 1).getSecond();
                ui.fill(last.x(), last.bottom(), last.right(), last.bottom() + 2, UiTheme.ACCENT_CYAN);
            }
        }
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);
    }

    private UUID findDropBefore(double mouseY) {
        for (Pair<UUID, UiRect> entry : this.visibleRows) {
            if (mouseY < entry.getSecond().centerY()) {
                return entry.getFirst();
            }
        }
        return null;
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawCenteredText(label, r.centerX(), r.centerY() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    private void miniIcon(UiGraphics ui, UiRect r, String icon, int mx, int my, int hoverCol, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        if (hov) ui.fill(r, UiTheme.PANEL_BG);
        ui.drawCenteredText(icon, r.centerX(), r.y() + 4, hov ? hoverCol : UiTheme.TEXT_SECONDARY, false);
        this.clicks.add(Pair.of(r, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        // Start potential drag on row body (excluding right action buttons)
        if (PlayerPermissions.canReorderMusicList() && this.viewport.contains(mouseX, mouseY)) {
            for (Pair<UUID, UiRect> entry : this.visibleRows) {
                UiRect row = entry.getSecond();
                if (row.contains(mouseX, mouseY) && mouseX < row.right() - 80) {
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
        if (button == 0 && this.draggedId != null && PlayerPermissions.canReorderMusicList()) {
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
        if (button == 0 && this.draggedId != null) {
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
        if (this.viewport.contains(mouseX, mouseY)) {
            this.scroll = Math.max(0, this.scroll - verticalDelta * 22.0);
            return true;
        }
        return false;
    }
}
