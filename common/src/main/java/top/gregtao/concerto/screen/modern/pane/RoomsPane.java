package top.gregtao.concerto.screen.modern.pane;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.list.Playlist;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.network.room.MusicRoomManager;
import top.gregtao.concerto.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.*;
import java.util.function.Consumer;

/**
 * Minimal, Minecraft-natural Multiplayer & Server pane.
 */
public class RoomsPane implements WorkspacePane {

    public enum SubTab {
        ROOMS("concerto.screen.rooms"),
        RADIOS("concerto.screen.preset_radios"),
        CONFIRM("concerto.screen.confirmation"),
        AUDIT("concerto.screen.audition");

        public final String labelKey;

        SubTab(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<MusicRoom.RoomSummary> discoveredRooms = new ArrayList<>();
    private Runnable roomListListener;

    private SubTab subTab = SubTab.ROOMS;
    private EditBox roomNameBox;
    private final UiScrollbar scrollbar = new UiScrollbar();
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    public RoomsPane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.roomNameBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 12,
                Component.translatable("concerto.room.name_hint"));
        this.roomNameBox.setMaxLength(MusicRoom.MAX_ROOM_NAME_LENGTH);
        host.registerEditBox(this.roomNameBox);

        this.roomListListener = () -> Minecraft.getInstance().execute(() -> {
            this.discoveredRooms.clear();
            this.discoveredRooms.addAll(MusicRoom.clientRoomList);
        });
        MusicRoom.clientRoomListListener = this.roomListListener;
        if (ConcertoClient.isServerAvailable() && MusicRoom.clientGetState() == MusicRoom.ClientState.LOCAL) {
            MusicRoomManager.clientRequestList();
        }
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (MusicRoom.clientRoomListListener == this.roomListListener) {
            MusicRoom.clientRoomListListener = null;
        }
        if (this.roomNameBox != null) {
            host.removeEditBox(this.roomNameBox);
            this.roomNameBox = null;
        }
    }

    private void sendCommand(String cmd) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) {
            p.connection.sendCommand(cmd);
        }
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);

        // Row 1: Clean text sub-tabs + right-aligned minimal status indicator
        int x = inner.x();
        int y = inner.y();
        boolean serverOk = ConcertoClient.isServerAvailable();
        boolean isOp = Minecraft.getInstance().player != null
                && Minecraft.getInstance().player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);

        String statusTxt = Component.translatable(serverOk ? "concerto.modern.status.online" : "concerto.modern.status.local").getString();
        int statusW = ui.fontWidth(statusTxt) + 12;
        int tabsMaxRight = inner.right() - statusW - 8;

        for (SubTab tab : SubTab.values()) {
            String lbl = Component.translatable(tab.labelKey).getString();
            int count = tab == SubTab.CONFIRM ? ClientMusicNetworkHandler.WAIT_CONFIRMATION.size()
                    : (tab == SubTab.AUDIT ? ClientMusicNetworkHandler.WAIT_AUDITION.size() : 0);
            if (count > 0) lbl = lbl + " (" + count + ")";
            int w = ui.fontWidth(lbl) + 10;
            if (x + w > tabsMaxRight) w = Math.max(32, tabsMaxRight - x);
            boolean enabled = tab == SubTab.CONFIRM || (tab == SubTab.AUDIT ? (serverOk && isOp) : serverOk);
            UiRect tr = new UiRect(x, y, w, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(tr, lbl, this.subTab == tab, tr.contains(mouseX, mouseY), enabled);
            if (enabled) {
                this.clicks.add(Pair.of(tr, () -> {
                    this.subTab = tab;
                    this.scrollbar.reset();
                    if (tab == SubTab.ROOMS && MusicRoom.clientGetState() == MusicRoom.ClientState.LOCAL) {
                        MusicRoomManager.clientRequestList();
                    }
                }));
            }
            x += w + 2;
        }

        // Minimal status dot + label on right
        int dotX = inner.right() - statusW + 2;
        int dotY = y + UiTheme.CONTROL_HEIGHT / 2 - 2;
        ui.fill(dotX, dotY, dotX + 4, dotY + 4, serverOk ? UiTheme.ACCENT_GREEN : UiTheme.TEXT_MUTED);
        ui.drawRightText(statusTxt, inner.right(), ui.textCenterY(new UiRect(0, y, 0, UiTheme.CONTROL_HEIGHT)),
                serverOk ? UiTheme.ACCENT_GREEN : UiTheme.TEXT_MUTED, false);

        ui.fill(inner.x(), y + UiTheme.CONTROL_HEIGHT, inner.right(), y + UiTheme.CONTROL_HEIGHT + 1, UiTheme.HAIRLINE);

        UiRect body = new UiRect(inner.x(), y + UiTheme.CONTROL_HEIGHT + 8, inner.w(),
                Math.max(20, inner.bottom() - (y + UiTheme.CONTROL_HEIGHT + 8)));
        if (this.roomNameBox != null) {
            this.roomNameBox.visible = false;
            this.roomNameBox.active = false;
        }

        switch (this.subTab) {
            case ROOMS -> this.renderRoomsSubTab(ui, body, mouseX, mouseY);
            case RADIOS -> this.renderRadiosSubTab(ui, body, mouseX, mouseY);
            case CONFIRM -> this.renderConfirmSubTab(ui, body, mouseX, mouseY);
            case AUDIT -> this.renderAuditSubTab(ui, body, mouseX, mouseY);
        }
    }

    private void renderRoomsSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        MusicRoom.ClientState state = MusicRoom.clientGetState();
        if (state == MusicRoom.ClientState.LOCAL) {
            int y = body.y();
            String agentLbl = Component.translatable("concerto.screen.agent.join").getString();
            int agentW = Math.max(70, ui.fontWidth(agentLbl) + 14);
            UiRect agentBtn = new UiRect(body.right() - agentW, y, agentW, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(agentBtn, agentLbl, agentBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(agentBtn, ServerMusicAgentManager::clientJoin));

            UiRect refreshBtn = new UiRect(agentBtn.x() - 24, y, 20, UiTheme.CONTROL_HEIGHT);
            boolean refHov = refreshBtn.contains(mouseX, mouseY);
            ui.fillSurface(refreshBtn, refHov ? UiTheme.BTN_HOVER : UiTheme.BTN_BG,
                    refHov ? UiTheme.BORDER_FOCUS : UiTheme.BORDER);
            UiIcons.drawRefresh(ui, refreshBtn.centerX(), refreshBtn.centerY(),
                    refHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
            this.clicks.add(Pair.of(refreshBtn, MusicRoomManager::clientRequestList));

            String createLbl = Component.translatable("concerto.screen.create").getString();
            int createW = Math.max(44, ui.fontWidth(createLbl) + 14);
            UiRect createBtn = new UiRect(refreshBtn.x() - createW - 4, y, createW, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(createBtn, createLbl, createBtn.contains(mouseX, mouseY), true, true);
            this.clicks.add(Pair.of(createBtn, () -> {
                String name = this.roomNameBox != null ? this.roomNameBox.getValue().trim() : "";
                if (name.isEmpty()) MusicRoomManager.clientCreate();
                else MusicRoomManager.clientCreate(name);
            }));

            UiRect inputRect = new UiRect(body.x(), y, Math.max(60, createBtn.x() - body.x() - 4), UiTheme.CONTROL_HEIGHT);
            ui.drawInputBox(inputRect, this.roomNameBox, Component.translatable("concerto.room.name_hint").getString());

            int listTop = y + UiTheme.CONTROL_HEIGHT + 6;
            this.viewport = new UiRect(body.x(), listTop, body.w(), Math.max(20, body.bottom() - listTop));
            int rowH = UiTheme.ROW_HEIGHT;
            int contentH = this.discoveredRooms.size() * rowH;
            this.scrollbar.updateBounds(this.viewport, contentH);
            int scrollPx = this.scrollbar.scrollInt();

            ui.enableScissor(this.viewport);
            if (this.discoveredRooms.isEmpty()) {
                ui.drawCenteredEllipsizedText(Component.translatable("concerto.room.list.empty").getString(),
                        this.viewport, UiTheme.TEXT_MUTED, false);
            } else {
                for (int i = 0; i < this.discoveredRooms.size(); i++) {
                    int ry = this.viewport.y() + i * rowH - scrollPx;
                    if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
                    MusicRoom.RoomSummary room = this.discoveredRooms.get(i);
                    UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
                    boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                    if (hov) ui.fill(row, UiTheme.SURFACE_HOVER);
                    ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

                    ui.drawEllipsizedText(room.name(), row.x() + 6, row.y() + 4, row.w() - 64, UiTheme.TEXT_PRIMARY, false);
                    ui.drawEllipsizedText(room.owner() + " · " + room.memberCount(), row.x() + 6, row.y() + 14,
                            row.w() - 64, UiTheme.TEXT_MUTED, false);

                    UiRect joinBtn = new UiRect(row.right() - 48, row.centerY() - 9, 44, 18);
                    ui.drawButton(joinBtn, Component.translatable("concerto.room.list.join").getString(),
                            room.joinable() && joinBtn.contains(mouseX, mouseY), room.joinable(), room.joinable());
                    if (room.joinable()) {
                        this.clicks.add(Pair.of(joinBtn, () -> MusicRoomManager.clientJoin(room.uuid().toString())));
                    }
                }
            }
            ui.disableScissor();
            this.scrollbar.render(ui, mouseX, mouseY);
        } else {
            boolean agent = state == MusicRoom.ClientState.MUSIC_AGENT;
            MusicRoom.MusicRoomState room = MusicRoom.clientGetRoomState();
            int perm = MusicRoom.CLIENT_ROOM != null ? MusicRoom.CLIENT_ROOM.permission : 0;
            boolean canEdit = !agent && perm >= 2 && room != null;
            boolean isOwner = !agent && perm >= 3;

            int y = body.y();
            String quitLbl = Component.translatable(isOwner ? "concerto.room.dissolve" : "concerto.screen.quit").getString();
            int quitW = Math.max(52, ui.fontWidth(quitLbl) + 14);
            UiRect quitBtn = new UiRect(body.right() - quitW, y, quitW, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(quitBtn, quitLbl, quitBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(quitBtn, () -> {
                if (agent) ServerMusicAgentManager.clientQuit();
                else if (isOwner) MusicRoomManager.clientRemove();
                else MusicRoomManager.clientQuit();
            }));

            int rightBound = quitBtn.x() - 4;
            if (!agent && MusicRoom.CLIENT_ROOM != null) {
                String uuid = MusicRoom.CLIENT_ROOM.uuid.toString();
                String copyLbl = Component.translatable("concerto.modern.room.copy_uuid").getString();
                int cw = Math.max(50, ui.fontWidth(copyLbl) + 14);
                UiRect copyBtn = new UiRect(rightBound - cw, y, cw, UiTheme.CONTROL_HEIGHT);
                ui.drawButton(copyBtn, copyLbl, copyBtn.contains(mouseX, mouseY), false, true);
                this.clicks.add(Pair.of(copyBtn, () -> {
                    Minecraft.getInstance().keyboardHandler.setClipboard(uuid);
                    this.host.showToast(Component.translatable("concerto.room.uuid_copied").getString());
                }));
                rightBound = copyBtn.x() - 4;
            }
            if (canEdit) {
                String joinLbl = Component.translatable("concerto.room.joinable").getString();
                int jw = Math.max(50, ui.fontWidth(joinLbl) + 14);
                UiRect joinToggle = new UiRect(rightBound - jw, y, jw, UiTheme.CONTROL_HEIGHT);
                ui.drawButton(joinToggle, joinLbl, joinToggle.contains(mouseX, mouseY), room.joinable, true);
                this.clicks.add(Pair.of(joinToggle, () -> MusicRoom.clientSetRoomInfo(null, room.visible, !room.joinable)));

                String visLbl = Component.translatable("concerto.room.visible").getString();
                int vw = Math.max(50, ui.fontWidth(visLbl) + 14);
                UiRect visToggle = new UiRect(joinToggle.x() - vw - 4, y, vw, UiTheme.CONTROL_HEIGHT);
                ui.drawButton(visToggle, visLbl, visToggle.contains(mouseX, mouseY), room.visible, true);
                this.clicks.add(Pair.of(visToggle, () -> MusicRoom.clientSetRoomInfo(null, !room.visible, room.joinable)));

                rightBound = visToggle.x() - 6;
            }

            String headerText = agent ? Component.translatable("concerto.agent").getString()
                    : (room != null ? room.roomName : Component.translatable("concerto.room").getString());
            int maxHeaderW = Math.max(30, rightBound - body.x() - (canEdit ? 24 : 0));
            ui.drawEllipsizedText(headerText, body.x(), ui.textCenterY(new UiRect(0, y, 0, UiTheme.CONTROL_HEIGHT)),
                    maxHeaderW, UiTheme.TEXT_PRIMARY, true);
            if (canEdit) {
                int editX = Math.min(body.x() + ui.fontWidth(headerText) + 6, rightBound - 20);
                UiRect editBtn = new UiRect(editX, y, 20, UiTheme.CONTROL_HEIGHT);
                boolean editHov = editBtn.contains(mouseX, mouseY);
                ui.fillSurface(editBtn, editHov ? UiTheme.BTN_HOVER : UiTheme.BTN_BG,
                        editHov ? UiTheme.BORDER_FOCUS : UiTheme.BORDER);
                UiIcons.drawEdit(ui, editBtn.centerX(), editBtn.centerY(),
                        editHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
                this.clicks.add(Pair.of(editBtn, () -> this.host.openTextInputModal(
                        "concerto.room.rename",
                        "concerto.room.name_hint",
                        MusicRoom.MAX_ROOM_NAME_LENGTH,
                        room.roomName,
                        newName -> MusicRoom.clientSetRoomInfo(newName, room.visible, room.joinable)
                )));
            }

            List<Pair<String, Integer>> members = new ArrayList<>();
            if (room != null) {
                room.members.forEach((n, p) -> members.add(Pair.of(n, p)));
                members.sort(Comparator.<Pair<String, Integer>>comparingInt(m -> -m.getSecond()).thenComparing(Pair::getFirst));
            }
            int listTop = y + UiTheme.CONTROL_HEIGHT + 6;
            this.viewport = new UiRect(body.x(), listTop, body.w(), Math.max(20, body.bottom() - listTop));
            int rowH = 24;
            int contentH = members.size() * rowH;
            this.scrollbar.updateBounds(this.viewport, contentH);
            int scrollPx = this.scrollbar.scrollInt();

            ui.enableScissor(this.viewport);
            for (int i = 0; i < members.size(); i++) {
                int ry = this.viewport.y() + i * rowH - scrollPx;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
                Pair<String, Integer> mem = members.get(i);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov) ui.fill(row, UiTheme.SURFACE_HOVER);
                ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

                String roleKey = mem.getSecond() >= 3 ? "concerto.room.perm.owner"
                        : (mem.getSecond() >= 2 ? "concerto.room.perm.op" : "concerto.room.perm.member");
                int ty = ui.textCenterY(row);
                ui.drawText(mem.getFirst(), row.x() + 6, ty, UiTheme.TEXT_PRIMARY, false);
                ui.drawText(Component.translatable(roleKey).getString(),
                        row.x() + ui.fontWidth(mem.getFirst()) + 16, ty, UiTheme.TEXT_MUTED, false);

                if (isOwner && mem.getSecond() < 3) {
                    String opLbl = Component.translatable(mem.getSecond() >= 2 ? "concerto.room.op.unset" : "concerto.room.op.set").getString();
                    int ow = Math.max(54, ui.fontWidth(opLbl) + 12);
                    UiRect opBtn = new UiRect(row.right() - ow - 2, row.centerY() - 9, ow, 18);
                    ui.drawButton(opBtn, opLbl, opBtn.contains(mouseX, mouseY), false, true);
                    this.clicks.add(Pair.of(opBtn, () -> MusicRoomManager.clientSetOp(mem.getFirst())));
                }
            }
            ui.disableScissor();
            this.scrollbar.render(ui, mouseX, mouseY);
        }
    }

    private void renderRadiosSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        String refLbl = Component.translatable("concerto.refresh").getString();
        int refW = Math.max(48, ui.fontWidth(refLbl) + 14);
        UiRect refreshBtn = new UiRect(body.right() - refW, y, refW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(refreshBtn, refLbl, refreshBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(refreshBtn, () -> this.sendCommand("concerto-server fetch-radios")));
        ui.drawText(Component.translatable("concerto.screen.preset_radios"), body.x(), ui.textCenterY(refreshBtn), UiTheme.TEXT_SECONDARY, false);

        List<Playlist> radios = ConcertoClient.presetRadios;
        int listTop = y + UiTheme.CONTROL_HEIGHT + 6;
        this.viewport = new UiRect(body.x(), listTop, body.w(), Math.max(20, body.bottom() - listTop));
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = radios.size() * rowH;
        this.scrollbar.updateBounds(this.viewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        ui.enableScissor(this.viewport);
        for (int i = 0; i < radios.size(); i++) {
            int ry = this.viewport.y() + i * rowH - scrollPx;
            if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
            Playlist pl = radios.get(i);
            UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
            boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
            if (hov) ui.fill(row, UiTheme.SURFACE_HOVER);
            ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

            this.clicks.add(Pair.of(row, () -> this.host.openPlaylistPreview(pl)));
            ui.drawEllipsizedText(pl.getMeta().title(), row.x() + 6, row.y() + 4, row.w() - 56, UiTheme.TEXT_PRIMARY, false);
            ui.drawEllipsizedText(pl.getMeta().author(), row.x() + 6, row.y() + 14, row.w() - 56, UiTheme.TEXT_MUTED, false);
            UiRect openBtn = new UiRect(row.right() - 46, row.centerY() - 9, 44, 18);
            ui.drawButton(openBtn, Component.translatable("concerto.screen.info").getString(),
                    openBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(openBtn, () -> this.host.openPlaylistPreview(pl)));
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    private void renderConfirmSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        boolean hasItems = !ClientMusicNetworkHandler.WAIT_CONFIRMATION.isEmpty();
        String rejLbl = Component.translatable("concerto.reject.all").getString();
        int rejW = Math.max(58, ui.fontWidth(rejLbl) + 14);
        UiRect rejAll = new UiRect(body.right() - rejW, y, rejW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(rejAll, rejLbl, hasItems && rejAll.contains(mouseX, mouseY), false, hasItems);
        if (hasItems) {
            this.clicks.add(Pair.of(rejAll, () -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) ClientMusicNetworkHandler.rejectAll(mc.player, mc);
            }));
        }
        ui.drawText(Component.translatable("concerto.screen.confirmation"), body.x(), ui.textCenterY(rejAll), UiTheme.TEXT_SECONDARY, false);

        List<Map.Entry<UUID, MusicDataPacket>> entries = new ArrayList<>(ClientMusicNetworkHandler.WAIT_CONFIRMATION.entrySet());
        this.renderUuidQueue(ui, new UiRect(body.x(), y + UiTheme.CONTROL_HEIGHT + 8, body.w(),
                        Math.max(20, body.bottom() - (y + UiTheme.CONTROL_HEIGHT + 8))),
                entries.stream().map(e -> Pair.of(e.getKey(), e.getValue().music)).toList(),
                mouseX, mouseY,
                id -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player != null) ClientMusicNetworkHandler.accept(mc.player, id, mc);
                },
                id -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player != null) ClientMusicNetworkHandler.reject(mc.player, id, mc);
                });
    }

    private void renderAuditSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        boolean hasItems = !ClientMusicNetworkHandler.WAIT_AUDITION.isEmpty();
        String rejLbl = Component.translatable("concerto.reject.all").getString();
        int rejW = Math.max(58, ui.fontWidth(rejLbl) + 14);
        UiRect rejAll = new UiRect(body.right() - rejW, y, rejW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(rejAll, rejLbl, hasItems && rejAll.contains(mouseX, mouseY), false, hasItems);
        if (hasItems) {
            this.clicks.add(Pair.of(rejAll, () -> {
                this.sendCommand("concerto-server audit reject all");
                ClientMusicNetworkHandler.WAIT_AUDITION.clear();
            }));
        }
        ui.drawText(Component.translatable("concerto.screen.audition"), body.x(), ui.textCenterY(rejAll), UiTheme.TEXT_SECONDARY, false);

        List<Pair<UUID, Music>> entries = new ArrayList<>();
        ClientMusicNetworkHandler.WAIT_AUDITION.forEach((id, m) -> entries.add(Pair.of(id, m)));
        this.renderUuidQueue(ui, new UiRect(body.x(), y + UiTheme.CONTROL_HEIGHT + 8, body.w(),
                        Math.max(20, body.bottom() - (y + UiTheme.CONTROL_HEIGHT + 8))),
                entries, mouseX, mouseY,
                id -> {
                    this.sendCommand("concerto-server audit " + id);
                    ClientMusicNetworkHandler.WAIT_AUDITION.remove(id);
                },
                id -> {
                    this.sendCommand("concerto-server audit reject " + id);
                    ClientMusicNetworkHandler.WAIT_AUDITION.remove(id);
                });
    }

    private void renderUuidQueue(UiGraphics ui, UiRect listArea, List<Pair<UUID, Music>> list, int mouseX, int mouseY,
                                 Consumer<UUID> onAccept, Consumer<UUID> onReject) {
        this.viewport = new UiRect(listArea.x(), listArea.y(), listArea.w(), Math.max(20, listArea.h()));
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = list.size() * rowH;
        this.scrollbar.updateBounds(this.viewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        ui.enableScissor(this.viewport);
        for (int i = 0; i < list.size(); i++) {
            int ry = this.viewport.y() + i * rowH - scrollPx;
            if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
            Pair<UUID, Music> entry = list.get(i);
            UUID id = entry.getFirst();
            Music m = entry.getSecond();
            UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
            boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
            if (hov) ui.fill(row, UiTheme.SURFACE_HOVER);
            ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

            ui.drawEllipsizedText(m.getMeta().title(), row.x() + 6, row.y() + 4, row.w() - 96, UiTheme.TEXT_PRIMARY, false);
            ui.drawEllipsizedText(m.getMeta().getSource(), row.x() + 6, row.y() + 14, row.w() - 96, UiTheme.TEXT_MUTED, false);

            UiRect accBtn = new UiRect(row.right() - 88, row.centerY() - 9, 40, 18);
            UiRect rejBtn = new UiRect(row.right() - 44, row.centerY() - 9, 40, 18);
            ui.drawButton(accBtn, Component.translatable("concerto.accept").getString(), accBtn.contains(mouseX, mouseY), true, true);
            ui.drawButton(rejBtn, Component.translatable("concerto.reject").getString(), rejBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(accBtn, () -> onAccept.accept(id)));
            this.clicks.add(Pair.of(rejBtn, () -> onReject.accept(id)));
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.scrollbar.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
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
}
