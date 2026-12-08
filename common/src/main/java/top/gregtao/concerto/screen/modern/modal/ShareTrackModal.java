package top.gregtao.concerto.screen.modern.modal;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Player picker for sharing a track: everyone online, or any set of online
 * players (one share request is sent per picked player).
 */
public class ShareTrackModal implements WorkspacePane {

    private static final String EVERYONE = "@a";
    private static final int ROW_H = 22;
    private static final int FACE = 16;

    private final WorkspaceHost host;
    private final Music music;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<Pair<UiRect, Runnable>> rowClicks = new ArrayList<>();
    private final UiScrollbar scrollbar = new UiScrollbar();

    private final Set<String> picked = new LinkedHashSet<>();
    private boolean everyone = false;

    private EditBox searchBox;
    private UiRect modalRect = new UiRect(0, 0, 0, 0);
    private UiRect listRect = new UiRect(0, 0, 0, 0);

    public ShareTrackModal(WorkspaceHost host, Music music) {
        this.host = host;
        this.music = music;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.searchBox = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 12,
                Component.translatable("concerto.modern.share.search"));
        this.searchBox.setMaxLength(32);
        host.registerEditBox(this.searchBox);
        host.focusEditBox(this.searchBox);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.searchBox != null) {
            host.removeEditBox(this.searchBox);
            this.searchBox = null;
        }
    }

    /** Every other listed online player, sorted by name. */
    private static List<PlayerInfo> onlinePlayers() {
        List<PlayerInfo> list = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener conn = mc.getConnection();
        if (conn == null) return list;
        String selfName = mc.player != null ? mc.player.getName().getString() : "";
        for (PlayerInfo info : conn.getListedOnlinePlayers()) {
            String name = info.getProfile().getName();
            if (name != null && !name.isEmpty() && !name.equals(selfName)) {
                list.add(info);
            }
        }
        list.sort(Comparator.comparing(info -> info.getProfile().getName().toLowerCase(Locale.ROOT)));
        return list;
    }

    private boolean hasSelection() {
        return this.everyone || !this.picked.isEmpty();
    }

    private void toggleEveryone() {
        this.everyone = !this.everyone;
        if (this.everyone) this.picked.clear();
    }

    private void togglePlayer(String name) {
        if (!this.picked.remove(name)) this.picked.add(name);
        this.everyone = false;
    }

    private void sendShare() {
        if (!this.hasSelection()) return;
        List<String> targets = this.everyone ? List.of(EVERYONE) : List.copyOf(this.picked);
        String title = this.music.getMeta() != null ? this.music.getMeta().title() : "";
        this.host.closeModal();
        ConcertoRunner.run(() -> {
            try {
                for (String target : targets) {
                    ClientMusicNetworkHandler.sendC2SMusicData(new MusicDataPacket(this.music, target, false));
                }
                this.host.showToast(Component.translatable("concerto.share.sent").getString());
            } catch (Exception e) {
                this.host.showToast(Component.translatable("concerto.share.error", title).getString());
            }
        });
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        this.rowClicks.clear();
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        int mw = Math.min(300, screenBounds.w() - 32);
        int mh = Math.min(250, screenBounds.h() - 32);
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);
        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);

        // Header: title, track line, close button
        UiRect closeBtn = new UiRect(inner.right() - 18, inner.y() - 2, 18, 18);
        ui.drawEllipsizedText(Component.translatable("concerto.modern.share.title").getString(),
                inner.x(), inner.y() + 2, inner.w() - 24, UiTheme.TEXT_PRIMARY, true);
        String track = this.music.getMeta() != null ? this.music.getMeta().title() : "";
        String author = this.music.getMeta() != null ? this.music.getMeta().author() : "";
        if (author != null && !author.isEmpty()) track = track + " - " + author;
        ui.drawEllipsizedText(track, inner.x(), inner.y() + 14, inner.w() - 24, UiTheme.TEXT_MUTED, false);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(closeBtn, this.host::closeModal));

        // Search
        UiRect searchRect = new UiRect(inner.x(), inner.y() + 30, inner.w(), UiTheme.CONTROL_HEIGHT);
        ui.drawInputBox(searchRect, this.searchBox, Component.translatable("concerto.modern.share.search").getString());

        // Footer: selection summary + buttons
        int btnY = inner.bottom() - UiTheme.CONTROL_HEIGHT;
        int shareW = 70, cancelW = 60;
        UiRect shareBtn = new UiRect(inner.right() - shareW, btnY, shareW, UiTheme.CONTROL_HEIGHT);
        UiRect cancelBtn = new UiRect(shareBtn.x() - 6 - cancelW, btnY, cancelW, UiTheme.CONTROL_HEIGHT);
        String summary = this.everyone ? Component.translatable("concerto.modern.share.selected_all").getString()
                : this.picked.isEmpty() ? Component.translatable("concerto.modern.share.pick_hint").getString()
                : Component.translatable("concerto.modern.share.selected", this.picked.size()).getString();
        ui.drawEllipsizedText(summary, inner.x(), ui.textCenterY(shareBtn), cancelBtn.x() - inner.x() - 6,
                this.hasSelection() ? UiTheme.TEXT_SECONDARY : UiTheme.TEXT_MUTED, false);
        ui.drawButton(cancelBtn, CommonComponents.GUI_CANCEL.getString(), cancelBtn.contains(mouseX, mouseY), false, true);
        ui.drawButton(shareBtn, Component.translatable("concerto.modern.share").getString(),
                this.hasSelection() && shareBtn.contains(mouseX, mouseY), true, this.hasSelection());
        this.clicks.add(Pair.of(cancelBtn, this.host::closeModal));
        if (this.hasSelection()) this.clicks.add(Pair.of(shareBtn, this::sendShare));

        // Player list
        int listTop = searchRect.bottom() + UiTheme.SPACE_SM;
        this.listRect = new UiRect(inner.x(), listTop, inner.w(), Math.max(ROW_H, btnY - UiTheme.SPACE_SM - listTop));
        ui.fillSurface(this.listRect, UiTheme.SURFACE_SUBTLE, UiTheme.HAIRLINE);

        List<PlayerInfo> all = onlinePlayers();
        String query = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<PlayerInfo> shown = new ArrayList<>();
        for (PlayerInfo info : all) {
            if (query.isEmpty() || info.getProfile().getName().toLowerCase(Locale.ROOT).contains(query)) shown.add(info);
        }

        UiRect viewport = this.listRect.inset(1);
        int contentH = (1 + shown.size()) * ROW_H + (shown.isEmpty() ? ROW_H : 0);
        this.scrollbar.updateBounds(viewport, contentH);
        int rowW = viewport.w() - (this.scrollbar.isScrollable() ? 6 : 0);
        int y = viewport.y() - this.scrollbar.scrollInt();

        ui.enableScissor(viewport);
        // "Everyone online" pinned as the first row
        UiRect allRow = new UiRect(viewport.x(), y, rowW, ROW_H);
        this.drawRow(ui, allRow, viewport, mouseX, mouseY, this.everyone,
                Component.translatable("concerto.modern.share.everyone").getString(),
                Component.translatable("concerto.modern.share.online_count", all.size()).getString(), null);
        this.addRowClick(allRow, viewport, this::toggleEveryone);
        y += ROW_H;

        if (shown.isEmpty()) {
            String empty = all.isEmpty()
                    ? Component.translatable("concerto.modern.share.no_players").getString()
                    : Component.translatable("concerto.modern.share.no_match").getString();
            ui.drawCenteredEllipsizedText(empty, new UiRect(viewport.x(), y, rowW, ROW_H), UiTheme.TEXT_MUTED, false);
        }
        for (PlayerInfo info : shown) {
            String name = info.getProfile().getName();
            UiRect row = new UiRect(viewport.x(), y, rowW, ROW_H);
            if (row.bottom() > viewport.y() && row.y() < viewport.bottom()) {
                this.drawRow(ui, row, viewport, mouseX, mouseY, this.picked.contains(name), name, null, info);
                this.addRowClick(row, viewport, () -> this.togglePlayer(name));
            }
            y += ROW_H;
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    private void addRowClick(UiRect row, UiRect viewport, Runnable action) {
        int top = Math.max(row.y(), viewport.y());
        int bottom = Math.min(row.bottom(), viewport.bottom());
        if (bottom > top) this.rowClicks.add(Pair.of(new UiRect(row.x(), top, row.w(), bottom - top), action));
    }

    private void drawRow(UiGraphics ui, UiRect row, UiRect viewport, int mouseX, int mouseY,
                         boolean checked, String label, String trailing, PlayerInfo face) {
        boolean hovered = row.contains(mouseX, mouseY) && viewport.contains(mouseX, mouseY);
        if (checked) ui.fill(row, UiTheme.SURFACE_ACTIVE);
        else if (hovered) ui.fill(row, UiTheme.SURFACE_HOVER);

        int iconX = row.x() + UiTheme.SPACE_SM;
        int iconY = row.y() + (row.h() - FACE) / 2;
        if (face != null) {
            ui.drawPlayerFace(face, iconX, iconY, FACE);
        } else {
            UiRect badge = new UiRect(iconX, iconY, FACE, FACE);
            ui.fillSurface(badge, UiTheme.BTN_HOVER, UiTheme.BORDER);
            ui.drawCenteredEllipsizedText("@", badge, UiTheme.TEXT_PRIMARY, false);
        }

        UiRect box = new UiRect(row.right() - UiTheme.SPACE_SM - 10, row.y() + (row.h() - 10) / 2, 10, 10);
        if (checked) {
            ui.fill(box, UiTheme.TEXT_PRIMARY);
            UiIcons.drawCheck(ui, box.centerX(), box.centerY(), 0xFF121212);
        } else {
            ui.drawBorder(box, hovered ? UiTheme.BORDER_FOCUS : UiTheme.BORDER_HOVER);
        }

        int textX = iconX + FACE + UiTheme.SPACE_SM;
        int textRight = box.x() - UiTheme.SPACE_SM;
        int textY = ui.textCenterY(row);
        if (trailing != null) {
            int tw = ui.fontWidth(trailing);
            ui.drawRightText(trailing, textRight, textY, UiTheme.TEXT_MUTED, false);
            textRight -= tw + UiTheme.SPACE_SM;
        }
        ui.drawEllipsizedText(label, textX, textY, textRight - textX,
                checked || hovered ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, checked);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (!this.modalRect.contains(mouseX, mouseY)) {
            this.host.closeModal();
            return true;
        }
        if (this.scrollbar.mouseClicked(mouseX, mouseY, button)) return true;
        for (Pair<UiRect, Runnable> click : this.clicks) {
            if (click.getFirst().contains(mouseX, mouseY)) {
                click.getSecond().run();
                return true;
            }
        }
        for (Pair<UiRect, Runnable> click : this.rowClicks) {
            if (click.getFirst().contains(mouseX, mouseY)) {
                click.getSecond().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return this.scrollbar.mouseDragged(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.scrollbar.mouseReleased(button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        return this.scrollbar.mouseScrolled(mouseX, mouseY, verticalDelta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            this.sendShare();
            return true;
        }
        return false;
    }
}
