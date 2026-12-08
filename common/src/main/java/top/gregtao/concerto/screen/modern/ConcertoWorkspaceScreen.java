package top.gregtao.concerto.screen.modern;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.util.ConcertoOptions;
import top.gregtao.concerto.core.api.MusicJsonParsers;
import top.gregtao.concerto.core.api.UnsafeMusicException;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.music.LocalFileMusic;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.MusicTimestamp;
import top.gregtao.concerto.core.music.list.Playlist;
import top.gregtao.concerto.core.player.MusicPlayer;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.screen.ConcertoIndexScreen;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.MusicAuditionScreen;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.compat.UiScreen;
import top.gregtao.concerto.screen.modern.modal.ConfirmActionModal;
import top.gregtao.concerto.screen.modern.modal.LoginModal;
import top.gregtao.concerto.screen.modern.modal.TextInputModal;
import top.gregtao.concerto.screen.modern.modal.ShareTrackModal;
import top.gregtao.concerto.screen.modern.modal.TrackInfoModal;
import top.gregtao.concerto.screen.modern.pane.*;
import top.gregtao.concerto.screen.modern.ui.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/**
 * Minimal, Minecraft-natural Unified Workspace Shell (Preview).
 *
 * Layout:
 * - Full-width translucent top bar with clean Minecraft-style text tabs & bottom indicator
 * - Open, centered main content canvas (no nested box-in-box clutter)
 * - Sleek bottom playback dock with flush top seek bar and pixel-drawn transport icons
 */
public class ConcertoWorkspaceScreen extends UiScreen implements WorkspaceHost {

    public enum WorkspaceTab {
        NOW_PLAYING("concerto.modern.tab.now_playing"),
        QUEUE("concerto.modern.tab.queue"),
        ONLINE("concerto.modern.tab.online"),
        IMPORT("concerto.modern.tab.import"),
        ROOMS("concerto.modern.tab.rooms"),
        SETTINGS("concerto.modern.tab.settings");

        public final String titleKey;

        WorkspaceTab(String titleKey) {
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
    private static boolean MODERN_PROMPT_SHOWN_THIS_SESSION = false;

    /**
     * Opens a legacy screen, or once per game session prompts the player to try Modern UI
     * if Modern UI is still disabled. Safe to call from hotkeys or scheduled tasks.
     */
    public static void openLegacyWithPrompt(Screen legacyScreen, WorkspaceTab modernTab, Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        if (!MODERN_PROMPT_SHOWN_THIS_SESSION && !ClientConfig.INSTANCE.options.modernUi) {
            MODERN_PROMPT_SHOWN_THIS_SESSION = true;
            mc.setScreen(new ConfirmScreen(
                    accepted -> {
                        if (accepted) {
                            ClientConfig.INSTANCE.options.modernUi = true;
                            ClientConfig.INSTANCE.options.modernHud = true;
                            ClientConfig.INSTANCE.writeOptions();
                            ConcertoOptions.INSTANCE.readOptions();
                            mc.setScreen(new ConcertoWorkspaceScreen(modernTab, parent));
                        } else {
                            mc.setScreen(legacyScreen);
                        }
                    },
                    Component.translatable("concerto.modern.prompt.title"),
                    Component.translatable("concerto.modern.prompt.message"),
                    Component.translatable("concerto.modern.prompt.try"),
                    Component.translatable("concerto.modern.prompt.later")
            ));
        } else {
            mc.setScreen(legacyScreen);
        }
    }

    public static boolean shouldPromptModernUi() {
        return !MODERN_PROMPT_SHOWN_THIS_SESSION && !ClientConfig.INSTANCE.options.modernUi;
    }

    private final Map<WorkspaceTab, WorkspacePane> panes = new EnumMap<>(WorkspaceTab.class);
    private final PixelVolumePopup volumePopup = new PixelVolumePopup();
    private final List<Pair<UiRect, Runnable>> shellClicks = new ArrayList<>();
    private final List<EditBox> paneEditBoxes = new ArrayList<>();
    private final List<EditBox> modalEditBoxes = new ArrayList<>();
    private boolean registeringForModal = false;

    private WorkspaceTab activeTab;
    private WorkspacePane activeModal = null;

    private UiRect topBarRect = new UiRect(0, 0, 0, 0);
    private UiRect contentRect = new UiRect(0, 0, 0, 0);
    private UiRect dockRect = new UiRect(0, 0, 0, 0);
    private UiRect dockProgressHit = new UiRect(0, 0, 0, 0);
    private boolean seekingDock = false;
    private long dockDragMillis = -1L;

    private String toastMessage = "";
    private long toastUntil = 0L;
    private UiRect toastRect = new UiRect(0, 0, 0, 0);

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

    private UiRect centeredBand(int y, int h) {
        int marginX = this.width >= 520 ? 20 : 12;
        int w = Math.min(UiTheme.MAX_CONTENT_WIDTH, Math.max(240, this.width - marginX * 2));
        int x = (this.width - w) / 2;
        return new UiRect(x, y, w, h);
    }

    private void computeShellRects() {
        int topH = UiTheme.TOP_BAR_HEIGHT;
        this.topBarRect = new UiRect(0, 0, this.width, topH);

        if (this.activeTab == WorkspaceTab.NOW_PLAYING) {
            this.dockRect = new UiRect(0, 0, 0, 0);
            this.contentRect = this.centeredBand(topH, Math.max(80, this.height - topH));
            UiRect inner = this.contentRect.inset(0, UiTheme.SPACE_MD);
            this.volumePopup.setButtonRect(new UiRect(inner.right() - 20, inner.bottom() - 20, 20, 20));
        } else {
            int dockH = UiTheme.DOCK_HEIGHT;
            this.dockRect = new UiRect(0, this.height - dockH, this.width, dockH);
            this.contentRect = this.centeredBand(topH, Math.max(80, this.height - topH - dockH));
            UiRect dockInner = this.centeredBand(this.dockRect.y() + 2, dockH - 2);
            this.volumePopup.setButtonRect(new UiRect(dockInner.right() - 20, dockInner.centerY() - 10, 20, 20));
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
        this.toastUntil = System.currentTimeMillis() + 3000L;
    }

    @Override
    public void openTrackInfo(Music music) {
        if (music == null) return;
        this.openModal(new TrackInfoModal(this, music));
    }

    @Override
    public void openShareTrack(Music music) {
        if (music == null) return;
        this.openModal(new ShareTrackModal(this, music));
    }

    @Override
    public void openRenameTrack(UUID uuid, Music music) {
        if (uuid == null || music == null) return;
        this.openModal(new TextInputModal(
                this,
                "concerto.screen.edit_music_title",
                "concerto.screen.edit_music_title.hint",
                1024,
                music.getMeta().title(),
                title -> {
            if (MusicPlayerHandler.INSTANCE.renameMusic(uuid, title)) {
                this.showToast(Component.translatable("concerto.modern.toast.renamed", title).getString());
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

    @Override
    public void openConfirmModal(String title, String message, Runnable onConfirm) {
        this.openModal(new ConfirmActionModal(this, title, message, onConfirm));
    }

    @Override
    public void openTextInputModal(String titleKey, String hintKey, int maxLength, String initialValue,
                                   java.util.function.Consumer<String> onSave) {
        this.openModal(new TextInputModal(this, titleKey, hintKey, maxLength, initialValue, onSave));
    }

    private void openModal(WorkspacePane modal) {
        if (this.activeModal != null) {
            this.activeModal.onDeactivate(this);
        }
        this.setFocused(null);
        for (EditBox b : this.paneEditBoxes) {
            b.setFocused(false);
            b.active = false;
        }
        this.activeModal = modal;
        this.registeringForModal = true;
        try {
            modal.onActivate(this);
        } finally {
            this.registeringForModal = false;
        }
    }

    @Override
    public void closeModal() {
        if (this.activeModal != null) {
            this.activeModal.onDeactivate(this);
            this.activeModal = null;
        }
        this.setFocused(null);
        for (EditBox b : this.paneEditBoxes) {
            b.active = true;
        }
    }

    @Override
    public void registerEditBox(EditBox box) {
        UiGraphics.styleEditBox(box);
        if (this.registeringForModal) {
            this.modalEditBoxes.add(box);
            this.addWidget(box); // rendered on top of modal in onRenderForegroundLayer
        } else {
            this.paneEditBoxes.add(box);
            this.addRenderableWidget(box);
        }
    }

    @Override
    public void removeEditBox(EditBox box) {
        this.paneEditBoxes.remove(box);
        this.modalEditBoxes.remove(box);
        if (this.getFocused() == box) {
            this.setFocused(null);
        }
        this.removeWidget(box);
    }

    @Override
    public void focusEditBox(EditBox box) {
        if (box == null) return;
        for (EditBox b : this.paneEditBoxes) {
            if (b != box) b.setFocused(false);
        }
        for (EditBox b : this.modalEditBoxes) {
            if (b != box) b.setFocused(false);
        }
        box.setFocused(true);
        this.setFocused(box);
    }

    @Override
    public void exitPreviewToClassic(boolean persistDisable) {
        MODERN_PROMPT_SHOWN_THIS_SESSION = true;
        if (persistDisable) {
            ClientConfig.INSTANCE.options.modernUi = false;
            ClientConfig.INSTANCE.writeOptions();
            ConcertoOptions.INSTANCE.readOptions();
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
                this.showToast(Component.translatable("concerto.modern.added_tracks", list.size()).getString());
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
        this.dockProgressHit = new UiRect(0, 0, 0, 0);
        this.computeShellRects();

        int effMx = this.activeModal != null ? -1 : mouseX;
        int effMy = this.activeModal != null ? -1 : mouseY;

        this.renderTopBar(ui, effMx, effMy);
        this.currentPane().render(ui, this.contentRect, effMx, effMy, delta);

        if (this.activeTab != WorkspaceTab.NOW_PLAYING) {
            this.renderBottomDock(ui, effMx, effMy, delta);
        }
        this.volumePopup.renderButton(ui, effMx, effMy);
    }

    @Override
    protected void onRenderForegroundLayer(UiGraphics ui, int mouseX, int mouseY, float delta) {
        this.toastRect = new UiRect(0, 0, 0, 0);
        if (this.activeModal != null) {
            this.activeModal.render(ui, new UiRect(0, 0, this.width, this.height), mouseX, mouseY, delta);
            for (EditBox box : this.modalEditBoxes) {
                if (box.visible) {
                    box.render(ui.raw(), mouseX, mouseY, delta);
                }
            }
        } else {
            this.volumePopup.renderPopup(ui, mouseX, mouseY);
        }
        if (this.toastMessage != null && !this.toastMessage.isEmpty() && System.currentTimeMillis() < this.toastUntil) {
            int maxW = Math.min(240, this.width - 24);
            int tw = Math.min(maxW, ui.fontWidth(this.toastMessage) + 34);
            int th = 22;
            int tx = this.width - tw - 12;
            int ty = (this.activeTab == WorkspaceTab.NOW_PLAYING ? this.height - 56 : this.dockRect.y() - th - 8);
            UiRect toast = new UiRect(tx, ty, tw, th);
            this.toastRect = toast;
            boolean hov = toast.contains(mouseX, mouseY);
            ui.fillSurface(toast, UiTheme.SURFACE_MODAL, hov ? UiTheme.TEXT_PRIMARY : UiTheme.BORDER_FOCUS);
            ui.fill(toast.x() + 1, toast.y() + 1, toast.x() + 3, toast.bottom() - 1, UiTheme.ACCENT_GREEN);
            ui.drawEllipsizedText(this.toastMessage, toast.x() + 9, ui.textCenterY(toast), toast.w() - 28, UiTheme.TEXT_PRIMARY, true);
            UiRect closeBox = new UiRect(toast.right() - 18, toast.centerY() - 8, 16, 16);
            UiIcons.drawClose(ui, closeBox.centerX(), closeBox.centerY(),
                    closeBox.contains(mouseX, mouseY) ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        }
    }

    private void renderTopBar(UiGraphics ui, int mouseX, int mouseY) {
        ui.fill(this.topBarRect, UiTheme.BAR_BG);
        ui.fill(0, this.topBarRect.bottom() - 1, this.width, this.topBarRect.bottom(), UiTheme.HAIRLINE);

        UiRect bar = this.centeredBand(0, UiTheme.TOP_BAR_HEIGHT);

        // Right controls: Close (X) and Classic UI button
        UiRect closeBtn = new UiRect(bar.right() - 20, bar.centerY() - 10, 20, 20);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.shellClicks.add(Pair.of(closeBtn, this::onClose));

        String classicLbl = Component.translatable("concerto.modern.classic_ui").getString();
        int classicW = Math.min(54, ui.fontWidth(classicLbl) + 10);
        UiRect classicBtn = new UiRect(closeBtn.x() - classicW - 4, bar.centerY() - 9, classicW, 18);
        boolean classicHov = classicBtn.contains(mouseX, mouseY);
        if (classicHov) ui.fill(classicBtn, UiTheme.SURFACE_HOVER);
        ui.drawCenteredEllipsizedText(classicLbl, classicBtn, classicHov ? UiTheme.ACCENT_GOLD : UiTheme.TEXT_MUTED, false);
        this.shellClicks.add(Pair.of(classicBtn, () -> this.exitPreviewToClassic(true)));

        // Left: Clean Minecraft-style horizontal text tabs
        int x = bar.x();
        int maxTabsRight = classicBtn.x() - 8;
        int tabGap = 2;
        WorkspaceTab[] tabs = WorkspaceTab.values();

        // Measure natural widths; shrink padding slightly if narrow
        int totalNatural = 0;
        int[] widths = new int[tabs.length];
        for (int i = 0; i < tabs.length; i++) {
            String lbl = Component.translatable(tabs[i].titleKey).getString();
            if (tabs[i] == WorkspaceTab.ROOMS) {
                int pending = ClientMusicNetworkHandler.WAIT_CONFIRMATION.size() + MusicAuditionScreen.WAIT_AUDITION.size();
                if (pending > 0) lbl = lbl + " (" + pending + ")";
            }
            widths[i] = ui.fontWidth(lbl) + 14;
            totalNatural += widths[i] + tabGap;
        }
        int avail = Math.max(120, maxTabsRight - x);
        int extraPad = totalNatural > avail ? -6 : 0;

        for (int i = 0; i < tabs.length; i++) {
            WorkspaceTab tab = tabs[i];
            String lbl = Component.translatable(tab.titleKey).getString();
            if (tab == WorkspaceTab.ROOMS) {
                int pending = ClientMusicNetworkHandler.WAIT_CONFIRMATION.size() + MusicAuditionScreen.WAIT_AUDITION.size();
                if (pending > 0) lbl = lbl + " (" + pending + ")";
            }
            int w = Math.max(28, widths[i] + extraPad);
            if (x + w > maxTabsRight) {
                w = Math.max(20, maxTabsRight - x);
            }
            UiRect tabRect = new UiRect(x, 0, w, UiTheme.TOP_BAR_HEIGHT);
            boolean active = this.activeTab == tab;
            boolean hov = tabRect.contains(mouseX, mouseY);
            ui.drawTab(tabRect, lbl, active, hov, true);
            this.shellClicks.add(Pair.of(tabRect, () -> this.switchTab(tab)));
            x += w + tabGap;
        }
    }

    private void renderBottomDock(UiGraphics ui, int mouseX, int mouseY, float delta) {
        ui.fill(this.dockRect, UiTheme.BAR_BG);

        // Flush top progress bar (2px normal, 4px on hover) across the full dock width
        UiRect progHit = new UiRect(0, this.dockRect.y() - 3, this.width, 8);
        this.dockProgressHit = progHit;
        long dur = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        double prog = dur > 0
                ? (this.dockDragMillis >= 0 ? (double) this.dockDragMillis / dur : MusicPlayer.INSTANCE.progressPercentage)
                : 0.0;
        boolean progHov = dur > 0 && (this.seekingDock || progHit.contains(mouseX, mouseY));
        int barH = progHov ? 4 : 2;
        int by = this.dockRect.y();
        ui.fill(0, by, this.width, by + barH, UiTheme.PROGRESS_BG);
        float buf = MusicPlayer.INSTANCE.getBufferedPercentage();
        if (buf > 0f) {
            ui.fill(0, by, Math.round(this.width * Math.max(0f, Math.min(1f, buf))), by + barH, UiTheme.PROGRESS_BUF);
        }
        int fx = (int) Math.round(this.width * Math.max(0.0, Math.min(1.0, prog)));
        ui.fill(0, by, fx, by + barH, UiTheme.PROGRESS_FILL);
        if (progHov) {
            double ratio = Math.max(0.0, Math.min(1.0, (double) mouseX / this.width));
            long hoverMs = this.seekingDock && this.dockDragMillis >= 0 ? this.dockDragMillis : (long) (dur * ratio);
            ui.drawTooltip(mouseX, by - 18, MusicTimestamp.ofMilliseconds(hoverMs).toShortString(), this.width);
        }

        UiRect inner = this.centeredBand(this.dockRect.y() + 2, this.dockRect.h() - 2);

        // Left: 24x24 cover + vertically centered track info
        int thumbSz = 24;
        UiRect thumb = new UiRect(inner.x(), inner.centerY() - thumbSz / 2, thumbSz, thumbSz);
        Music current = MusicPlayerHandler.INSTANCE.getCurrentMusic();
        ui.renderCover(InGameHudRenderer.COVER_IMAGE, thumb, current != null, mouseX, mouseY, delta);

        // Right: pixel-drawn icon controls (prev, play/pause, next, [volume rendered separately])
        boolean hasTrack = current != null && (MusicPlayer.INSTANCE.started || MusicPlayer.INSTANCE.isOpened());
        boolean canControl = PlayerPermissions.canControlPlayback();
        boolean canPlayPause = canControl && hasTrack;
        boolean canPrev = PlayerPermissions.canChangeMusicIndex() && MusicPlayerHandler.INSTANCE.canPlayPrevious();
        boolean canNext = PlayerPermissions.canChangeMusicIndex() && !MusicPlayerHandler.INSTANCE.isEmpty();
        int ctrlY = inner.centerY() - 10;
        int volX = inner.right() - 20;
        UiRect nextBtn = new UiRect(volX - 24, ctrlY, 20, 20);
        UiRect playBtn = new UiRect(nextBtn.x() - 24, ctrlY, 20, 20);
        UiRect prevBtn = new UiRect(playBtn.x() - 24, ctrlY, 20, 20);

        this.dockIconBtn(ui, prevBtn, mouseX, mouseY, false, canPrev,
                (g, cx, cy, col) -> UiIcons.drawPrev(g, cx, cy, col),
                () -> MusicPlayerHandler.INSTANCE.playPreviousAsync());

        boolean paused = !hasTrack || MusicPlayerHandler.INSTANCE.isPaused();
        this.dockIconBtn(ui, playBtn, mouseX, mouseY, !paused, canPlayPause,
                (g, cx, cy, col) -> {
                    if (paused) UiIcons.drawPlay(g, cx, cy, col);
                    else UiIcons.drawPause(g, cx, cy, col);
                },
                () -> MusicPlayerHandler.INSTANCE.tryForcePause(!MusicPlayerHandler.INSTANCE.isPaused()));

        this.dockIconBtn(ui, nextBtn, mouseX, mouseY, false, canNext,
                (g, cx, cy, col) -> UiIcons.drawNext(g, cx, cy, col),
                () -> MusicPlayerHandler.INSTANCE.playNextAsync(1));

        // Track title & author vertically centered in the space between cover and controls
        int textX = thumb.right() + 8;
        int textW = Math.max(40, prevBtn.x() - textX - 10);
        UiRect infoHit = new UiRect(thumb.x(), inner.y(), thumbSz + 8 + textW, inner.h());
        if (current != null) {
            String title = current.getMeta().title();
            String author = current.getMeta().author();
            if (author != null && !author.isEmpty()) {
                ui.drawEllipsizedText(title, textX, inner.centerY() - 9, textW, UiTheme.TEXT_PRIMARY, true);
                ui.drawEllipsizedText(author, textX, inner.centerY() + 2, textW, UiTheme.TEXT_MUTED, false);
            } else {
                ui.drawEllipsizedText(title, textX, ui.textCenterY(inner), textW, UiTheme.TEXT_PRIMARY, true);
            }
        } else {
            ui.drawEllipsizedText(Component.translatable("concerto.not_playing").getString(),
                    textX, ui.textCenterY(inner), textW, UiTheme.TEXT_MUTED, false);
        }
        this.shellClicks.add(Pair.of(infoHit, () -> this.switchTab(WorkspaceTab.NOW_PLAYING)));
    }

    @FunctionalInterface
    private interface IconPainter {
        void paint(UiGraphics ui, int cx, int cy, int color);
    }

    private void dockIconBtn(UiGraphics ui, UiRect r, int mx, int my, boolean active, boolean enabled,
                             IconPainter painter, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        if (hov) {
            ui.fill(r, UiTheme.SURFACE_HOVER);
        } else if (active) {
            ui.fill(r, UiTheme.SURFACE_ACTIVE);
        }
        int col = !enabled ? UiTheme.TEXT_DISABLED
                : (hov || active ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
        painter.paint(ui, r.centerX(), r.centerY(), col);
        if (enabled && onClick != null) this.shellClicks.add(Pair.of(r, onClick));
    }

    private boolean seekDock(double mx, boolean commit) {
        long dur = MusicPlayer.INSTANCE.getEffectiveDurationMillis();
        if (dur <= 0 || this.width <= 0
                || !PlayerPermissions.canControlPlayback() || !MusicPlayer.INSTANCE.canSeekCurrentMusic()) {
            this.dockDragMillis = -1;
            return false;
        }
        double ratio = Math.max(0.0, Math.min(1.0, mx / this.width));
        long target = (long) (dur * ratio);
        if (commit) {
            this.dockDragMillis = -1;
            MusicPlayer.INSTANCE.seekToMillisecondsAsync(target);
        } else {
            this.dockDragMillis = target;
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Input Routing (Modal > VolumePopup > Dock/TopBar > ActivePane > EditBoxes)
    // -------------------------------------------------------------------------

    @Override
    protected boolean onMouseClick(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT && this.toastRect.w() > 0 && this.toastRect.contains(mouseX, mouseY)) {
            this.toastUntil = 0L;
            this.toastMessage = "";
            return true;
        }
        if (this.activeModal != null) {
            return this.activeModal.mouseClicked(mouseX, mouseY, button);
        }
        if (this.volumePopup.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && this.dockProgressHit.w() > 0 && this.dockProgressHit.contains(mouseX, mouseY)) {
            if (this.seekDock(mouseX, false)) {
                this.seekingDock = true;
                return true;
            }
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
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
        if (this.seekingDock && button == InputConstants.MOUSE_BUTTON_LEFT) {
            return this.seekDock(mouseX, false);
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
        if (this.seekingDock && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.seekingDock = false;
            return this.seekDock(mouseX, true);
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
