package top.gregtao.concerto.screen.preview;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.core.api.MusicJsonParsers;
import top.gregtao.concerto.core.api.UnsafeMusicException;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.music.LocalFileMusic;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.list.Playlist;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.screen.ConcertoIndexScreen;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.MusicAuditionScreen;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.compat.UiScreen;
import top.gregtao.concerto.screen.preview.modal.LoginModal;
import top.gregtao.concerto.screen.preview.modal.RenameTrackModal;
import top.gregtao.concerto.screen.preview.modal.TrackInfoModal;
import top.gregtao.concerto.screen.preview.pane.*;
import top.gregtao.concerto.screen.preview.ui.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/**
 * Complete Modern Pixel-Art Unified Workspace Shell (Preview).
 *
 * - 100% self-contained: every Concerto feature runs natively inside the
 *   pixel-art panes and inline modals without falling back to classic screens.
 * - 100% Vulkan / Blaze3D safe: zero OpenGL / RenderSystem / internal GuiRenderState calls.
 */
public class ConcertoWorkspaceScreen extends UiScreen implements WorkspaceHost {

    public enum WorkspaceTab {
        NOW_PLAYING("♪", "concerto.preview.tab.now_playing"),
        QUEUE("☰", "concerto.preview.tab.queue"),
        ONLINE("★", "concerto.preview.tab.online"),
        IMPORT("+", "concerto.preview.tab.import"),
        ROOMS("◈", "concerto.preview.tab.rooms"),
        SETTINGS("⚙", "concerto.preview.tab.settings");

        public final String icon;
        public final String titleKey;

        WorkspaceTab(String icon, String titleKey) {
            this.icon = icon;
            this.titleKey = titleKey;
        }
    }

    public enum OnlineSource {
        LOCAL("concerto.screen.local_playlists"),
        NETEASE("concerto.source.netease_cloud"),
        QQ("concerto.source.qq_music"),
        KUGOU("concerto.source.kugou_music");

        public final String labelKey;

        OnlineSource(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private static WorkspaceTab LAST_TAB = WorkspaceTab.NOW_PLAYING;

    private final Map<WorkspaceTab, WorkspacePane> panes = new EnumMap<>(WorkspaceTab.class);
    private final PixelVolumePopup volumePopup = new PixelVolumePopup();
    private final List<Pair<UiRect, Runnable>> shellClicks = new ArrayList<>();

    private WorkspaceTab activeTab;
    private WorkspacePane activeModal = null;

    private UiRect railRect = new UiRect(0, 0, 0, 0);
    private UiRect mainRect = new UiRect(0, 0, 0, 0);
    private UiRect miniBarRect = new UiRect(0, 0, 0, 0);
    private UiRect miniProgressRect = new UiRect(0, 0, 0, 0);
    private boolean seekingMini = false;
    private long miniDragMillis = -1L;

    private String toastMessage = "";
    private long toastUntil = 0L;

    public ConcertoWorkspaceScreen(WorkspaceTab initialTab, Screen parent) {
        super(Component.literal("Concerto"), parent);
        this.activeTab = initialTab != null ? initialTab : LAST_TAB;
        LAST_TAB = this.activeTab;

        this.panes.put(WorkspaceTab.NOW_PLAYING, new NowPlayingPane(this));
        this.panes.put(WorkspaceTab.QUEUE, new QueuePane(this));
        this.panes.put(WorkspaceTab.ONLINE, new LibraryPane(this));
        this.panes.put(WorkspaceTab.IMPORT, new ImportPane(this));
        this.panes.put(WorkspaceTab.ROOMS, new RoomsPane(this));
        this.panes.put(WorkspaceTab.SETTINGS, new SettingsPane(this));
    }

    public ConcertoWorkspaceScreen(Screen parent) {
        this(LAST_TAB, parent);
    }

    private WorkspacePane currentPane() {
        return this.panes.get(this.activeTab);
    }

    @Override
    protected void init() {
        super.init();
        this.computeShellRects();
        this.currentPane().onActivate(this);
        if (this.activeModal != null) {
            this.activeModal.onActivate(this);
        }
    }

    @Override
    public void removed() {
        if (this.activeModal != null) {
            this.activeModal.onDeactivate(this);
        }
        this.currentPane().onDeactivate(this);
        super.removed();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.activeModal != null) {
            this.activeModal.tick();
        }
        this.currentPane().tick();
    }

    private void computeShellRects() {
        UiRect root = new UiRect(0, 0, this.width, this.height).inset(UiTheme.SPACE_SM);
        boolean compact = this.width < UiTheme.COMPACT_BREAKPOINT;
        int railW = compact ? UiTheme.RAIL_WIDTH_COMPACT : UiTheme.RAIL_WIDTH_WIDE;

        UiRect[] cols = root.splitLeft(railW, UiTheme.SPACE_SM);
        this.railRect = cols[0];
        UiRect rightCol = cols[1];

        if (this.activeTab == WorkspaceTab.NOW_PLAYING) {
            this.mainRect = rightCol;
            this.miniBarRect = new UiRect(0, 0, 0, 0);
            UiRect inner = this.mainRect.inset(UiTheme.SPACE_MD);
            this.volumePopup.setButtonRect(new UiRect(inner.right() - 20, inner.bottom() - 26, 20, 20));
        } else {
            UiRect[] rows = rightCol.splitBottom(UiTheme.MINI_PLAYER_HEIGHT, UiTheme.SPACE_SM);
            this.mainRect = rows[0];
            this.miniBarRect = rows[1];
            UiRect inner = this.miniBarRect.inset(UiTheme.SPACE_SM);
            this.volumePopup.setButtonRect(new UiRect(inner.right() - 20, inner.centerY() - 10, 20, 20));
        }
    }

    // -------------------------------------------------------------------------
    // WorkspaceHost implementation
    // -------------------------------------------------------------------------

    @Override
    public Screen asScreen() {
        return this;
    }

    @Override
    public void switchTab(WorkspaceTab tab) {
        if (tab == null || this.activeTab == tab) return;
        this.currentPane().onDeactivate(this);
        this.activeTab = tab;
        LAST_TAB = tab;
        this.computeShellRects();
        this.currentPane().onActivate(this);
    }

    @Override
    public void showToast(String message) {
        this.toastMessage = message != null ? message : "";
        this.toastUntil = System.currentTimeMillis() + 3200L;
    }

    @Override
    public void openTrackInfo(Music music) {
        if (music == null) return;
        this.openModal(new TrackInfoModal(this, music));
    }

    @Override
    public void openRenameTrack(UUID uuid, Music music) {
        if (uuid == null || music == null) return;
        this.openModal(new RenameTrackModal(this, music.getMeta().title(), title -> {
            if (MusicPlayerHandler.INSTANCE.renameMusic(uuid, title)) {
                this.showToast("✎ " + title);
            }
        }));
    }

    @Override
    public void openPlaylistPreview(Playlist playlist) {
        if (playlist == null) return;
        this.closeModal();
        this.switchTab(WorkspaceTab.ONLINE);
        if (this.panes.get(WorkspaceTab.ONLINE) instanceof LibraryPane lib) {
            lib.openPlaylistInline(playlist);
        }
    }

    @Override
    public void openLoginModal(OnlineSource source, Runnable onSuccess) {
        this.openModal(new LoginModal(this, source, onSuccess));
    }

    private void openModal(WorkspacePane modal) {
        if (this.activeModal != null) {
            this.activeModal.onDeactivate(this);
        }
        this.activeModal = modal;
        modal.onActivate(this);
    }

    @Override
    public void closeModal() {
        if (this.activeModal != null) {
            this.activeModal.onDeactivate(this);
            this.activeModal = null;
        }
    }

    @Override
    public void registerEditBox(EditBox box) {
        this.addRenderableWidget(box);
    }

    @Override
    public void removeEditBox(EditBox box) {
        this.removeWidget(box);
    }

    @Override
    public void exitPreviewToClassic(boolean persistDisable) {
        if (persistDisable) {
            ClientConfig.INSTANCE.options.previewNewUi = false;
            ClientConfig.INSTANCE.writeOptions();
        }
        this.openScreen(new ConcertoIndexScreen(this.parent));
    }

    @Override
    public void importDraggedFiles(List<Path> paths) {
        if (paths == null || paths.isEmpty() || !PlayerPermissions.canModifyMusicList()) return;
        MusicPlayerHandler.INSTANCE.addMusicAsync(() -> {
            ArrayList<Music> list = new ArrayList<>();
            for (Path path : paths) {
                File file = path.toFile();
                try {
                    if (file.isDirectory()) {
                        list.addAll(LocalFileMusic.getMusicsInFolder(file));
                    } else if (path.toString().toLowerCase(Locale.ROOT).endsWith(".json")) {
                        try (FileInputStream in = new FileInputStream(file)) {
                            Playlist pl = MusicJsonParsers.fromPlaylist(new String(in.readAllBytes()));
                            if (pl != null) list.addAll(pl.getList());
                        }
                    } else {
                        list.add(new LocalFileMusic(file.getAbsolutePath()));
                    }
                } catch (IOException | UnsafeMusicException e) {
                    this.showToast(Component.translatable("concerto.error.invalid_path").getString());
                }
            }
            if (!list.isEmpty()) {
                this.showToast("+ " + list.size() + " tracks");
            }
            return list;
        }, true, () -> {});
    }

    @Override
    protected void onFilesDropped(List<Path> paths) {
        this.importDraggedFiles(paths);
    }

    // -------------------------------------------------------------------------
    // Rendering
    // -------------------------------------------------------------------------

    @Override
    protected void onRenderBackgroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {
        this.shellClicks.clear();
        this.miniProgressRect = new UiRect(0, 0, 0, 0);
        this.computeShellRects();

        int effMx = this.activeModal != null ? -1 : mouseX;
        int effMy = this.activeModal != null ? -1 : mouseY;

        this.renderNavigationRail(ui, effMx, effMy);
        ui.fillPixelPanel(this.mainRect, UiTheme.PANEL_BG, UiTheme.BORDER, true);
        this.currentPane().render(ui, this.mainRect, effMx, effMy, delta);

        if (this.activeTab != WorkspaceTab.NOW_PLAYING) {
            this.renderMiniPlayerBar(ui, effMx, effMy, delta);
        }
        this.volumePopup.renderButton(ui, effMx, effMy);
    }

    @Override
    protected void onRenderForegroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {
        if (this.activeModal != null) {
            this.activeModal.render(ui, new UiRect(0, 0, this.width, this.height), mouseX, mouseY, delta);
        } else {
            this.volumePopup.renderPopup(ui, mouseX, mouseY);
        }
        if (this.toastMessage != null && !this.toastMessage.isEmpty() && System.currentTimeMillis() < this.toastUntil) {
            int tw = ui.fontWidth(this.toastMessage) + 16;
            UiRect toast = new UiRect(this.mainRect.centerX() - tw / 2, this.mainRect.y() + 6, tw, 18);
            ui.fillPixelPanel(toast, UiTheme.CARD_ACTIVE, UiTheme.BORDER_ACCENT, true);
            ui.drawCenteredText(this.toastMessage, toast.centerX(), toast.y() + 5, UiTheme.TEXT_PRIMARY, false);
        }
    }

    private void renderNavigationRail(UiGraphics ui, int mouseX, int mouseY) {
        ui.fillPixelPanel(this.railRect, UiTheme.RAIL_BG, UiTheme.BORDER, true);
        boolean compact = this.railRect.w() <= UiTheme.RAIL_WIDTH_COMPACT;
        UiRect inner = this.railRect.inset(UiTheme.SPACE_SM);

        int y = inner.y() + 2;
        if (compact) {
            ui.drawCenteredText("♫", inner.centerX(), y + 2, UiTheme.ACCENT_CYAN, false);
        } else {
            ui.drawText("♫ CONCERTO", inner.x() + 2, y + 2, UiTheme.ACCENT_CYAN, false);
            ui.drawPixelBadge(inner.x() + 2, y + 14, "PREVIEW", UiTheme.ACCENT_CYAN_DIM, UiTheme.ACCENT_CYAN);
            y += 14;
        }
        y += 18;
        ui.fill(inner.x(), y, inner.right(), y + 1, UiTheme.DIVIDER);
        y += UiTheme.SPACE_SM;

        for (WorkspaceTab tab : WorkspaceTab.values()) {
            UiRect btn = new UiRect(inner.x(), y, inner.w(), 21);
            boolean active = this.activeTab == tab;
            boolean hovered = btn.contains(mouseX, mouseY);
            ui.fillPixelButton(btn, hovered, active, true);

            int textColor = active ? UiTheme.ACCENT_CYAN : (hovered ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
            if (compact) {
                ui.drawCenteredText(tab.icon, btn.centerX(), btn.y() + 6, textColor, false);
            } else {
                ui.drawText(tab.icon, btn.x() + 7, btn.y() + 6, textColor, false);
                String label = Component.translatable(tab.titleKey).getString();
                ui.drawEllipsizedText(label, btn.x() + 20, btn.y() + 6, btn.w() - 24, textColor, false);
            }

            if (tab == WorkspaceTab.ROOMS && !compact) {
                int pending = ClientMusicNetworkHandler.WAIT_CONFIRMATION.size() + MusicAuditionScreen.WAIT_AUDITION.size();
                if (pending > 0) {
                    String badge = String.valueOf(pending);
                    ui.drawPixelBadge(btn.right() - ui.fontWidth(badge) - 10, btn.y() + 4, badge,
                            UiTheme.ACCENT_AMBER, UiTheme.TEXT_ON_ACCENT);
                }
            }
            this.shellClicks.add(Pair.of(btn, () -> this.switchTab(tab)));
            y += 24;
        }

        // Bottom quick-exit to Classic UI
        UiRect classicBtn = new UiRect(inner.x(), inner.bottom() - 20, inner.w(), 20);
        boolean classicHover = classicBtn.contains(mouseX, mouseY);
        ui.fillPixelButton(classicBtn, classicHover, false, true);
        String classicLabel = compact ? "↩" : Component.translatable("concerto.preview.classic_ui").getString();
        ui.drawCenteredText(classicLabel, classicBtn.centerX(), classicBtn.y() + 6,
                classicHover ? UiTheme.ACCENT_AMBER : UiTheme.TEXT_MUTED, false);
        this.shellClicks.add(Pair.of(classicBtn, () -> this.exitPreviewToClassic(false)));
    }

    private void renderMiniPlayerBar(UiGraphics ui, int mouseX, int mouseY, float delta) {
        ui.fillPixelPanel(this.miniBarRect, UiTheme.MINI_BAR_BG, UiTheme.BORDER_STRONG, true);
        UiRect inner = this.miniBarRect.inset(UiTheme.SPACE_SM);

        int thumbSize = Math.min(30, inner.h());
        UiRect thumb = new UiRect(inner.x(), inner.centerY() - thumbSize / 2, thumbSize, thumbSize);
        ui.renderCover(InGameHudRenderer.COVER_IMAGE, thumb, mouseX, mouseY, delta);

        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        String title = current != null ? current.getMeta().title() : Component.translatable("concerto.not_playing").getString();
        String author = current != null ? current.getMeta().author() : "";

        int controlsW = 110;
        int infoW = Math.max(60, Math.min(148, inner.w() - thumbSize - controlsW - 32));
        UiRect infoHit = new UiRect(thumb.x(), inner.y(), thumbSize + 6 + infoW, inner.h());
        ui.drawEllipsizedText(title, thumb.right() + 6, inner.y() + 4, infoW, UiTheme.TEXT_PRIMARY, false);
        ui.drawEllipsizedText(author, thumb.right() + 6, inner.y() + 16, infoW, UiTheme.TEXT_MUTED, false);
        this.shellClicks.add(Pair.of(infoHit, () -> this.switchTab(WorkspaceTab.NOW_PLAYING)));

        boolean canControl = PlayerPermissions.canControlPlayback();
        int ctrlY = inner.centerY() - 10;
        int volX = inner.right() - 20;
        UiRect nextBtn = new UiRect(volX - 24, ctrlY, 20, 20);
        UiRect playBtn = new UiRect(nextBtn.x() - 24, ctrlY, 20, 20);
        UiRect prevBtn = new UiRect(playBtn.x() - 24, ctrlY, 20, 20);

        this.miniBtn(ui, prevBtn, "⏮", mouseX, mouseY, false, canControl, () -> MusicPlayerHandler.INSTANCE.playPreviousAsync());
        boolean paused = MusicPlayerHandler.INSTANCE.isPaused();
        this.miniBtn(ui, playBtn, paused ? "▶" : "⏸", mouseX, mouseY, !paused, canControl,
                () -> MusicPlayerHandler.INSTANCE.tryForcePause(!MusicPlayerHandler.INSTANCE.isPaused()));
        this.miniBtn(ui, nextBtn, "⏭", mouseX, mouseY, false, canControl, () -> MusicPlayerHandler.INSTANCE.playNextAsync(1));

        int barX = infoHit.right() + 8;
        int barW = prevBtn.x() - barX - 8;
        if (barW >= 36) {
            UiRect pRect = new UiRect(barX, inner.centerY() - 6, barW, 12);
            this.miniProgressRect = pRect;
            long dur = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
            double prog = dur > 0
                    ? (this.miniDragMillis >= 0 ? (double) this.miniDragMillis / dur : MusicPlayer.INSTANCE.progressPercentage)
                    : 0.0;
            ui.drawPixelProgressBar(pRect, prog, MusicPlayer.INSTANCE.getBufferedPercentage(),
                    this.seekingMini || pRect.contains(mouseX, mouseY));
        }
    }

    private void miniBtn(UiGraphics ui, UiRect r, String lbl, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        ui.drawCenteredText(lbl, r.centerX(), r.centerY() - 4,
                !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY)), false);
        if (enabled) this.shellClicks.add(Pair.of(r, onClick));
    }

    private boolean seekMini(double mx, boolean commit) {
        long dur = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        if (dur <= 0 || this.miniProgressRect.w() <= 0
                || !PlayerPermissions.canControlPlayback() || !MusicPlayer.INSTANCE.canSeekCurrentMusic()) {
            this.miniDragMillis = -1;
            return false;
        }
        double ratio = Math.max(0.0, Math.min(1.0, (mx - this.miniProgressRect.x()) / this.miniProgressRect.w()));
        long target = (long) (dur * ratio);
        if (commit) {
            this.miniDragMillis = -1;
            MusicPlayer.INSTANCE.seekToMillisecondsAsync(target);
        } else {
            this.miniDragMillis = target;
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Input Routing (Modal > VolumePopup > MiniBar/Shell > ActivePane > EditBoxes)
    // -------------------------------------------------------------------------

    @Override
    protected boolean onMouseClick(double mouseX, double mouseY, int button) {
        if (this.activeModal != null) {
            return this.activeModal.mouseClicked(mouseX, mouseY, button);
        }
        if (this.volumePopup.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && this.miniProgressRect.w() > 0 && this.miniProgressRect.contains(mouseX, mouseY)) {
            if (this.seekMini(mouseX, false)) {
                this.seekingMini = true;
                return true;
            }
        }
        if (button == 0) {
            for (int i = this.shellClicks.size() - 1; i >= 0; i--) {
                if (this.shellClicks.get(i).getFirst().contains(mouseX, mouseY)) {
                    this.shellClicks.get(i).getSecond().run();
                    return true;
                }
            }
        }
        return this.currentPane().mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean onMouseDrag(double mouseX, double mouseY, int button, double dx, double dy) {
        if (this.activeModal != null) {
            return this.activeModal.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        if (this.volumePopup.mouseDragged(mouseX, mouseY, button)) {
            return true;
        }
        if (this.seekingMini && button == 0) {
            return this.seekMini(mouseX, false);
        }
        return this.currentPane().mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    protected boolean onMouseRelease(double mouseX, double mouseY, int button) {
        if (this.activeModal != null) {
            return this.activeModal.mouseReleased(mouseX, mouseY, button);
        }
        if (this.volumePopup.mouseReleased(button)) {
            return true;
        }
        if (this.seekingMini && button == 0) {
            this.seekingMini = false;
            return this.seekMini(mouseX, true);
        }
        return this.currentPane().mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean onMouseScroll(double mouseX, double mouseY, double verticalDelta) {
        if (this.activeModal != null) {
            return this.activeModal.mouseScrolled(mouseX, mouseY, verticalDelta);
        }
        return this.currentPane().mouseScrolled(mouseX, mouseY, verticalDelta);
    }

    @Override
    protected boolean onKeyPress(int keyCode, int scanCode, int modifiers) {
        if (this.activeModal != null) {
            if (this.activeModal.keyPressed(keyCode, scanCode, modifiers)) return true;
        }
        return this.currentPane().keyPressed(keyCode, scanCode, modifiers);
    }
}
