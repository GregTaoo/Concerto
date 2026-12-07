package top.gregtao.concerto.screen.preview.pane;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.list.Playlist;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.network.room.MusicRoomManager;
import top.gregtao.concerto.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.screen.MusicAuditionScreen;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.*;
import java.util.function.Consumer;

/**
 * Complete inline Multiplayer & Server pane:
 * Sub-tabs: Music Rooms (Discovery/Create/In-Room Members/Settings/Agent) | Preset Radios | Confirmations | OP Audition.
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
    private double scroll = 0;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    public RoomsPane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.roomNameBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 18,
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
        UiRect inner = bounds.inset(UiTheme.SPACE_MD);

        // Top segmented sub-tabs
        int x = inner.x();
        int y = inner.y();
        boolean serverOk = ConcertoClient.isServerAvailable();
        boolean isOp = Minecraft.getInstance().player != null && Minecraft.getInstance().player.hasPermissions(2);

        for (SubTab tab : SubTab.values()) {
            String lbl = Component.translatable(tab.labelKey).getString();
            int count = tab == SubTab.CONFIRM ? ClientMusicNetworkHandler.WAIT_CONFIRMATION.size()
                    : (tab == SubTab.AUDIT ? MusicAuditionScreen.WAIT_AUDITION.size() : 0);
            if (count > 0) lbl = lbl + " (" + count + ")";
            int w = Math.max(48, ui.fontWidth(lbl) + 12);
            boolean enabled = tab == SubTab.CONFIRM || (tab == SubTab.AUDIT ? (serverOk && isOp) : serverOk);
            this.btn(ui, new UiRect(x, y, w, 18), lbl, mouseX, mouseY, this.subTab == tab, enabled, () -> {
                this.subTab = tab;
                this.scroll = 0;
                if (tab == SubTab.ROOMS && MusicRoom.clientGetState() == MusicRoom.ClientState.LOCAL) {
                    MusicRoomManager.clientRequestList();
                }
            });
            x += w + 4;
        }

        String status = serverOk ? "● ONLINE" : "○ LOCAL";
        ui.drawPixelBadge(inner.right() - ui.fontWidth(status) - 10, y + 2, status,
                serverOk ? UiTheme.ACCENT_MINT_DIM : UiTheme.CARD_BG,
                serverOk ? UiTheme.ACCENT_MINT : UiTheme.TEXT_MUTED);
        ui.fill(inner.x(), y + 23, inner.right(), y + 24, UiTheme.DIVIDER);

        UiRect body = new UiRect(inner.x(), y + 28, inner.w(), Math.max(20, inner.bottom() - (y + 28)));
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
            // Discovery mode: top create bar + room list + Join Agent button
            int y = body.y();
            UiRect agentBtn = new UiRect(body.right() - 86, y, 86, 18);
            this.btn(ui, agentBtn, Component.translatable("concerto.screen.agent.join").getString(), mouseX, mouseY, false, true,
                    ServerMusicAgentManager::clientJoin);
            UiRect refreshBtn = new UiRect(agentBtn.x() - 22, y, 18, 18);
            this.btn(ui, refreshBtn, "↻", mouseX, mouseY, false, true, MusicRoomManager::clientRequestList);
            UiRect createBtn = new UiRect(refreshBtn.x() - 48, y, 44, 18);
            this.btn(ui, createBtn, Component.translatable("concerto.screen.create").getString(), mouseX, mouseY, true, true, () -> {
                String name = this.roomNameBox != null ? this.roomNameBox.getValue().trim() : "";
                if (name.isEmpty()) MusicRoomManager.clientCreate();
                else MusicRoomManager.clientCreate(name);
            });
            if (this.roomNameBox != null) {
                this.roomNameBox.visible = true;
                this.roomNameBox.active = true;
                this.roomNameBox.setPosition(body.x(), y);
                this.roomNameBox.setWidth(Math.max(60, createBtn.x() - body.x() - 4));
            }

            UiRect listRect = new UiRect(body.x(), y + 24, body.w(), Math.max(20, body.bottom() - (y + 24)));
            ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
            this.viewport = listRect.inset(3);
            int rowH = UiTheme.ROW_HEIGHT;
            int contentH = this.discoveredRooms.size() * rowH;
            this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

            ui.enableScissor(this.viewport);
            if (this.discoveredRooms.isEmpty()) {
                ui.drawCenteredText(Component.translatable("concerto.room.list.empty"),
                        this.viewport.centerX(), this.viewport.centerY() - 4, UiTheme.TEXT_MUTED, false);
            } else {
                for (int i = 0; i < this.discoveredRooms.size(); i++) {
                    int ry = this.viewport.y() + i * rowH - (int) this.scroll;
                    if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
                    MusicRoom.RoomSummary room = this.discoveredRooms.get(i);
                    UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
                    boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                    if (hov) ui.fill(row, UiTheme.CARD_HOVER);

                    ui.drawEllipsizedText(room.name(), row.x() + 8, row.y() + 3, row.w() - 72, UiTheme.TEXT_PRIMARY, false);
                    ui.drawEllipsizedText(room.owner() + " · " + room.memberCount(), row.x() + 8, row.y() + 13,
                            row.w() - 72, UiTheme.TEXT_MUTED, false);

                    UiRect joinBtn = new UiRect(row.right() - 48, row.y() + 3, 44, 16);
                    this.btn(ui, joinBtn, Component.translatable("concerto.room.list.join").getString(), mouseX, mouseY,
                            room.joinable(), room.joinable(), () -> MusicRoomManager.clientJoin(room.uuid().toString()));
                }
            }
            ui.disableScissor();
            ui.drawScrollbar(this.viewport, contentH, this.scroll);
        } else {
            // In-Room / Agent view
            boolean agent = state == MusicRoom.ClientState.MUSIC_AGENT;
            MusicRoom.MusicRoomState room = MusicRoom.clientGetRoomState();
            int perm = MusicRoom.CLIENT_ROOM != null ? MusicRoom.CLIENT_ROOM.permission : 0;
            boolean canEdit = !agent && perm >= 2 && room != null;
            boolean isOwner = !agent && perm >= 3;

            int y = body.y();
            String headerText = agent ? Component.translatable("concerto.agent").getString()
                    : (room != null ? room.roomName : "Music Room");
            ui.drawText(headerText, body.x(), y + 4, UiTheme.ACCENT_CYAN, false);

            // Quit / Dissolve button
            String quitLbl = Component.translatable(isOwner ? "concerto.room.dissolve" : "concerto.screen.quit").getString();
            UiRect quitBtn = new UiRect(body.right() - 68, y, 68, 18);
            this.btn(ui, quitBtn, quitLbl, mouseX, mouseY, false, true, () -> {
                if (agent) ServerMusicAgentManager.clientQuit();
                else if (isOwner) MusicRoomManager.clientRemove();
                else MusicRoomManager.clientQuit();
            });

            if (canEdit) {
                UiRect joinToggle = new UiRect(quitBtn.x() - 66, y, 62, 18);
                this.btn(ui, joinToggle, Component.translatable("concerto.room.joinable").getString(), mouseX, mouseY,
                        room.joinable, true, () -> MusicRoom.clientSetRoomInfo(null, room.visible, !room.joinable));
                UiRect visToggle = new UiRect(joinToggle.x() - 66, y, 62, 18);
                this.btn(ui, visToggle, Component.translatable("concerto.room.visible").getString(), mouseX, mouseY,
                        room.visible, true, () -> MusicRoom.clientSetRoomInfo(null, !room.visible, room.joinable));
            }

            // Members list
            List<Pair<String, Integer>> members = new ArrayList<>();
            if (room != null) {
                room.members.forEach((n, p) -> members.add(Pair.of(n, p)));
                members.sort(Comparator.<Pair<String, Integer>>comparingInt(m -> -m.getSecond()).thenComparing(Pair::getFirst));
            }
            UiRect listRect = new UiRect(body.x(), y + 24, body.w(), Math.max(20, body.bottom() - (y + 24)));
            ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
            this.viewport = listRect.inset(3);
            int rowH = 22;
            int contentH = members.size() * rowH;
            this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

            ui.enableScissor(this.viewport);
            for (int i = 0; i < members.size(); i++) {
                int ry = this.viewport.y() + i * rowH - (int) this.scroll;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
                Pair<String, Integer> mem = members.get(i);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov) ui.fill(row, UiTheme.CARD_HOVER);

                String roleKey = mem.getSecond() >= 3 ? "concerto.room.perm.owner"
                        : (mem.getSecond() >= 2 ? "concerto.room.perm.op" : "concerto.room.perm.member");
                ui.drawText(mem.getFirst(), row.x() + 8, row.y() + 6, UiTheme.TEXT_PRIMARY, false);
                ui.drawPixelBadge(row.x() + ui.fontWidth(mem.getFirst()) + 16, row.y() + 3,
                        Component.translatable(roleKey).getString(), UiTheme.PANEL_BG, UiTheme.ACCENT_CYAN);

                if (isOwner && mem.getSecond() < 3) {
                    String opLbl = Component.translatable(mem.getSecond() >= 2 ? "concerto.room.op.unset" : "concerto.room.op.set").getString();
                    UiRect opBtn = new UiRect(row.right() - 68, row.y() + 2, 64, 16);
                    this.btn(ui, opBtn, opLbl, mouseX, mouseY, false, true, () -> MusicRoomManager.clientSetOp(mem.getFirst()));
                }
            }
            ui.disableScissor();
            ui.drawScrollbar(this.viewport, contentH, this.scroll);
        }
    }

    private void renderRadiosSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        UiRect refreshBtn = new UiRect(body.right() - 60, y, 60, 18);
        this.btn(ui, refreshBtn, Component.translatable("concerto.screen.refresh").getString(), mouseX, mouseY, false, true,
                () -> this.sendCommand("concerto-server fetch-radios"));
        ui.drawText(Component.translatable("concerto.screen.preset_radios"), body.x(), y + 4, UiTheme.TEXT_SECONDARY, false);

        List<Playlist> radios = ConcertoClient.presetRadios;
        UiRect listRect = new UiRect(body.x(), y + 24, body.w(), Math.max(20, body.bottom() - (y + 24)));
        ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = listRect.inset(3);
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = radios.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

        ui.enableScissor(this.viewport);
        for (int i = 0; i < radios.size(); i++) {
            int ry = this.viewport.y() + i * rowH - (int) this.scroll;
            if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
            Playlist pl = radios.get(i);
            UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
            boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
            if (hov) ui.fill(row, UiTheme.CARD_HOVER);

            ui.drawEllipsizedText(pl.getMeta().title(), row.x() + 8, row.y() + 3, row.w() - 60, UiTheme.TEXT_PRIMARY, false);
            ui.drawEllipsizedText(pl.getMeta().author(), row.x() + 8, row.y() + 13, row.w() - 60, UiTheme.TEXT_MUTED, false);
            this.btn(ui, new UiRect(row.right() - 48, row.y() + 3, 44, 16), Component.translatable("concerto.screen.info").getString(),
                    mouseX, mouseY, false, true, () -> this.host.openPlaylistPreview(pl));
        }
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);
    }

    private void renderConfirmSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        UiRect rejAll = new UiRect(body.right() - 72, y, 72, 18);
        this.btn(ui, rejAll, Component.translatable("concerto.screen.reject_all").getString(), mouseX, mouseY, false,
                !ClientMusicNetworkHandler.WAIT_CONFIRMATION.isEmpty(), () -> this.sendCommand("sharemusic reject all"));
        ui.drawText(Component.translatable("concerto.screen.confirmation"), body.x(), y + 4, UiTheme.TEXT_SECONDARY, false);

        List<Map.Entry<UUID, MusicDataPacket>> entries = new ArrayList<>(ClientMusicNetworkHandler.WAIT_CONFIRMATION.entrySet());
        this.renderUuidQueue(ui, new UiRect(body.x(), y + 24, body.w(), Math.max(20, body.bottom() - (y + 24))),
                entries.stream().map(e -> Pair.of(e.getKey(), e.getValue().music)).toList(),
                mouseX, mouseY,
                id -> this.sendCommand("sharemusic accept " + id),
                id -> this.sendCommand("sharemusic reject " + id));
    }

    private void renderAuditSubTab(UiGraphics ui, UiRect body, int mouseX, int mouseY) {
        int y = body.y();
        UiRect rejAll = new UiRect(body.right() - 72, y, 72, 18);
        this.btn(ui, rejAll, Component.translatable("concerto.screen.reject_all").getString(), mouseX, mouseY, false,
                !MusicAuditionScreen.WAIT_AUDITION.isEmpty(), () -> this.sendCommand("concerto-server audit reject all"));
        ui.drawText(Component.translatable("concerto.screen.audition"), body.x(), y + 4, UiTheme.TEXT_SECONDARY, false);

        List<Pair<UUID, Music>> entries = new ArrayList<>();
        MusicAuditionScreen.WAIT_AUDITION.forEach((id, m) -> entries.add(Pair.of(id, m)));
        this.renderUuidQueue(ui, new UiRect(body.x(), y + 24, body.w(), Math.max(20, body.bottom() - (y + 24))),
                entries, mouseX, mouseY,
                id -> this.sendCommand("concerto-server audit " + id),
                id -> this.sendCommand("concerto-server audit reject " + id));
    }

    private void renderUuidQueue(UiGraphics ui, UiRect listRect, List<Pair<UUID, Music>> list, int mouseX, int mouseY,
                                 Consumer<UUID> onAccept, Consumer<UUID> onReject) {
        ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = listRect.inset(3);
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = list.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

        ui.enableScissor(this.viewport);
        for (int i = 0; i < list.size(); i++) {
            int ry = this.viewport.y() + i * rowH - (int) this.scroll;
            if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;
            Pair<UUID, Music> entry = list.get(i);
            UUID id = entry.getFirst();
            Music m = entry.getSecond();
            UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
            boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
            if (hov) ui.fill(row, UiTheme.CARD_HOVER);

            ui.drawEllipsizedText(m.getMeta().title(), row.x() + 8, row.y() + 3, row.w() - 96, UiTheme.TEXT_PRIMARY, false);
            ui.drawEllipsizedText(m.getMeta().getSource(), row.x() + 8, row.y() + 13, row.w() - 96, UiTheme.TEXT_MUTED, false);

            this.btn(ui, new UiRect(row.right() - 88, row.y() + 3, 40, 16), Component.translatable("concerto.accept").getString(),
                    mouseX, mouseY, true, true, () -> onAccept.accept(id));
            this.btn(ui, new UiRect(row.right() - 44, row.y() + 3, 40, 16), Component.translatable("concerto.reject").getString(),
                    mouseX, mouseY, false, true, () -> onReject.accept(id));
        }
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawEllipsizedText(label, r.x() + Math.max(2, (r.w() - ui.fontWidth(label)) / 2), r.centerY() - 4, r.w() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        for (int i = this.clicks.size() - 1; i >= 0; i--) {
            if (this.clicks.get(i).getFirst().contains(mouseX, mouseY)) {
                this.clicks.get(i).getSecond().run();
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
