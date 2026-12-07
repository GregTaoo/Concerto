package top.gregtao.concerto.screen.preview.pane;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Categorized modern pixel-art Settings pane:
 * Audio & Playback | HUD | Platforms & Custom Netease API | General & Preview.
 */
public class SettingsPane implements WorkspacePane {

    public enum Category {
        AUDIO("concerto.preview.settings.audio"),
        HUD("concerto.preview.settings.hud"),
        PLATFORMS("concerto.preview.settings.platforms"),
        GENERAL("concerto.preview.settings.general");

        public final String labelKey;

        Category(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private record SliderBinding(UiRect rect, double min, double max, DoubleConsumer onChange) {}

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<SliderBinding> sliders = new ArrayList<>();

    private Category category = Category.AUDIO;
    private boolean liveHudPreview = false;
    private double scroll = 0;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    private SliderBinding activeSlider = null;
    private EditBox neteaseApiBox;

    public SettingsPane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.neteaseApiBox = new EditBox(Minecraft.getInstance().font, 0, 0, 200, 18,
                Component.literal("https://api.example.com/ncm/v1/"));
        this.neteaseApiBox.setMaxLength(512);
        String cur = ClientConfig.INSTANCE.options.neteaseApiServer;
        this.neteaseApiBox.setValue(cur != null ? cur : "");
        host.registerEditBox(this.neteaseApiBox);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.neteaseApiBox != null) {
            host.removeEditBox(this.neteaseApiBox);
            this.neteaseApiBox = null;
        }
        this.activeSlider = null;
    }

    private void saveOptions() {
        ClientConfig.INSTANCE.parseOptions();
        ClientConfig.INSTANCE.writeOptions();
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        this.sliders.clear();

        UiRect inner = bounds.inset(UiTheme.SPACE_MD);

        // Top category tabs
        int x = inner.x();
        int y = inner.y();
        for (Category cat : Category.values()) {
            String lbl = Component.translatable(cat.labelKey).getString();
            int w = Math.max(52, ui.fontWidth(lbl) + 14);
            this.btn(ui, new UiRect(x, y, w, 18), lbl, mouseX, mouseY, this.category == cat, () -> {
                this.category = cat;
                this.scroll = 0;
            });
            x += w + 4;
        }
        ui.fill(inner.x(), y + 23, inner.right(), y + 24, UiTheme.DIVIDER);

        if (this.neteaseApiBox != null) {
            this.neteaseApiBox.visible = false;
            this.neteaseApiBox.active = false;
        }

        UiRect panel = new UiRect(inner.x(), y + 28, inner.w(), Math.max(20, inner.bottom() - (y + 28)));
        ui.fillPixelPanel(panel, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = panel.inset(6);

        ClientConfig.ClientConfigOptions opt = ClientConfig.INSTANCE.options;
        int rowH = 26;
        int contentH;

        if (this.category == Category.PLATFORMS) {
            // Platform tab uses an EditBox (not scissored), render directly
            this.renderPlatformsTab(ui, this.viewport, opt, mouseX, mouseY);
            return;
        }

        List<Runnable> rows = new ArrayList<>();
        switch (this.category) {
            case AUDIO -> {
                rows.add(() -> this.toggleRow(ui, 0, Component.translatable("concerto.options.openalBackend").getString(),
                        opt.playbackBackend == ClientConfig.PlaybackBackend.OPENAL, mouseX, mouseY, () -> {
                            opt.playbackBackend = opt.playbackBackend == ClientConfig.PlaybackBackend.OPENAL
                                    ? ClientConfig.PlaybackBackend.JAVASOUND : ClientConfig.PlaybackBackend.OPENAL;
                            this.saveOptions();
                        }));
                rows.add(() -> this.toggleRow(ui, 1, Component.translatable("concerto.options.loudnessNormalization").getString(),
                        opt.loudnessNormalization, mouseX, mouseY, () -> {
                            opt.loudnessNormalization = !opt.loudnessNormalization;
                            this.saveOptions();
                        }));
                rows.add(() -> this.sliderRow(ui, 2, Component.translatable("concerto.options.loudnessTargetLufs").getString(),
                        opt.loudnessTargetLufs, -24.0, -8.0, String.format("%.1f LUFS", opt.loudnessTargetLufs), mouseX, mouseY,
                        v -> opt.loudnessTargetLufs = Math.round(v * 2.0) / 2.0));
                rows.add(() -> this.sliderRow(ui, 3, Component.translatable("concerto.options.loudnessMaxGainDb").getString(),
                        opt.loudnessMaxGainDb, 0.0, 24.0, String.format("%.1f dB", opt.loudnessMaxGainDb), mouseX, mouseY,
                        v -> opt.loudnessMaxGainDb = Math.round(v * 2.0) / 2.0));
                rows.add(() -> this.toggleRow(ui, 4, Component.translatable("concerto.preview.volume_follows_master").getString(),
                        opt.playerVolumeFollowsMaster, mouseX, mouseY, () -> {
                            opt.playerVolumeFollowsMaster = !opt.playerVolumeFollowsMaster;
                            ConcertoClient.syncPlayerVolume();
                            this.saveOptions();
                        }));
                rows.add(() -> this.sliderRow(ui, 5, Component.translatable("concerto.options.playbackHistorySize").getString(),
                        opt.playbackHistorySize, 10.0, 100.0, String.valueOf(opt.playbackHistorySize), mouseX, mouseY,
                        v -> opt.playbackHistorySize = (int) Math.round(v)));
            }
            case HUD -> {
                rows.add(() -> this.toggleRow(ui, 0, Component.translatable("concerto.preview.hud_live_preview").getString(),
                        this.liveHudPreview, mouseX, mouseY, () -> this.liveHudPreview = !this.liveHudPreview));
                rows.add(() -> this.toggleRow(ui, 1, Component.translatable("concerto.options.display.lyrics").getString(),
                        opt.displayLyrics, mouseX, mouseY, () -> { opt.displayLyrics = !opt.displayLyrics; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 2, Component.translatable("concerto.options.display.subLyrics").getString(),
                        opt.displaySubLyrics, mouseX, mouseY, () -> { opt.displaySubLyrics = !opt.displaySubLyrics; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 3, Component.translatable("concerto.options.display.musicDetails").getString(),
                        opt.displayMusicDetails, mouseX, mouseY, () -> { opt.displayMusicDetails = !opt.displayMusicDetails; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 4, Component.translatable("concerto.options.display.timeProgress").getString(),
                        opt.displayTimeProgress, mouseX, mouseY, () -> { opt.displayTimeProgress = !opt.displayTimeProgress; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 5, Component.translatable("concerto.options.display.coverImg").getString(),
                        opt.displayCoverImg, mouseX, mouseY, () -> { opt.displayCoverImg = !opt.displayCoverImg; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 6, Component.translatable("concerto.options.coverImgInCircle").getString(),
                        opt.coverImgInCircle, mouseX, mouseY, () -> { opt.coverImgInCircle = !opt.coverImgInCircle; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 7, Component.translatable("concerto.options.coverImgRotate").getString(),
                        opt.coverImgRotate, mouseX, mouseY, () -> { opt.coverImgRotate = !opt.coverImgRotate; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 8, Component.translatable("concerto.options.textShadow").getString(),
                        opt.textShadow, mouseX, mouseY, () -> { opt.textShadow = !opt.textShadow; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 9, Component.translatable("concerto.options.hideWhenChat").getString(),
                        opt.hideWhenChat, mouseX, mouseY, () -> { opt.hideWhenChat = !opt.hideWhenChat; this.saveOptions(); }));
            }
            case GENERAL -> {
                rows.add(() -> this.toggleRow(ui, 0, Component.translatable("concerto.options.confirmAfterReceived").getString(),
                        opt.confirmAfterReceived, mouseX, mouseY, () -> { opt.confirmAfterReceived = !opt.confirmAfterReceived; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 1, Component.translatable("concerto.options.joinAgentWhenInvited").getString(),
                        opt.joinAgentWhenInvited, mouseX, mouseY, () -> { opt.joinAgentWhenInvited = !opt.joinAgentWhenInvited; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 2, Component.translatable("concerto.options.handshakeRequired").getString(),
                        opt.handshakeRequired, mouseX, mouseY, () -> { opt.handshakeRequired = !opt.handshakeRequired; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 3, Component.translatable("concerto.options.printRequestResults").getString(),
                        opt.printRequestResults, mouseX, mouseY, () -> { opt.printRequestResults = !opt.printRequestResults; this.saveOptions(); }));
                rows.add(() -> this.actionRow(ui, 4, Component.translatable("concerto.preview.disable_preview").getString(),
                        Component.translatable("concerto.preview.classic_ui").getString(), mouseX, mouseY,
                        () -> this.host.exitPreviewToClassic(true)));
                rows.add(() -> this.actionRow(ui, 5, Component.translatable("concerto.reset").getString(),
                        Component.translatable("concerto.reset").getString(), mouseX, mouseY, () -> {
                            ClientConfig.INSTANCE.resetOptions();
                            ClientConfig.INSTANCE.options.previewNewUi = true;
                            ClientConfig.INSTANCE.writeOptions();
                            this.host.showToast(Component.translatable("concerto.reset").getString());
                        }));
            }
            default -> {}
        }

        contentH = rows.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));
        ui.enableScissor(this.viewport);
        for (Runnable r : rows) r.run();
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);

        if (this.category == Category.HUD && this.liveHudPreview) {
            InGameHudRenderer.render(ui.raw(), mouseX, mouseY, delta);
        }
    }

    private void renderPlatformsTab(UiGraphics ui, UiRect vp, ClientConfig.ClientConfigOptions opt, int mouseX, int mouseY) {
        int y = vp.y();

        // Row 1: Netease Music Quality cycle
        UiRect qRow = new UiRect(vp.x(), y, vp.w(), 24);
        ui.drawText("Netease Audio Quality", qRow.x() + 4, qRow.y() + 7, UiTheme.TEXT_PRIMARY, false);
        UiRect qBtn = new UiRect(qRow.right() - 96, qRow.y() + 2, 92, 18);
        this.btn(ui, qBtn, opt.neteaseMusicQuality.name(), mouseX, mouseY, true, () -> {
            NeteaseCloudMusic.Level[] vals = NeteaseCloudMusic.Level.values();
            opt.neteaseMusicQuality = vals[(opt.neteaseMusicQuality.ordinal() + 1) % vals.length];
            this.saveOptions();
        });
        y += 30;

        // Row 2: Custom Netease API Server URL (Issue #120)
        ui.drawText(Component.translatable("concerto.preview.netease_api_server"), vp.x() + 4, y, UiTheme.ACCENT_CYAN, false);
        y += 14;
        UiRect saveApiBtn = new UiRect(vp.right() - 56, y, 52, 18);
        this.btn(ui, saveApiBtn, Component.translatable("concerto.screen.save").getString(), mouseX, mouseY, true, () -> {
            if (this.neteaseApiBox != null) {
                opt.neteaseApiServer = this.neteaseApiBox.getValue().trim();
                this.saveOptions();
                this.host.showToast(opt.neteaseApiServer.isEmpty() ? "Official Netease API" : "Custom API saved");
            }
        });
        if (this.neteaseApiBox != null) {
            this.neteaseApiBox.visible = true;
            this.neteaseApiBox.active = true;
            this.neteaseApiBox.setPosition(vp.x() + 4, y);
            this.neteaseApiBox.setWidth(Math.max(80, saveApiBtn.x() - vp.x() - 10));
        }
        y += 28;

        // Row 3 & 4: KuGou options
        UiRect kgLite = new UiRect(vp.x(), y, vp.w(), 24);
        ui.drawText(Component.translatable("concerto.options.kugouIsLite"), kgLite.x() + 4, kgLite.y() + 7, UiTheme.TEXT_PRIMARY, false);
        UiRect t1 = new UiRect(kgLite.right() - 40, kgLite.y() + 3, 36, 16);
        ui.drawPixelToggle(t1, opt.kuGouMusicLite, t1.contains(mouseX, mouseY));
        this.clicks.add(Pair.of(t1, () -> { opt.kuGouMusicLite = !opt.kuGouMusicLite; this.saveOptions(); }));
        y += 26;

        UiRect kgVip = new UiRect(vp.x(), y, vp.w(), 24);
        ui.drawText(Component.translatable("concerto.options.autoGetKuGouDailyVIP"), kgVip.x() + 4, kgVip.y() + 7, UiTheme.TEXT_PRIMARY, false);
        UiRect t2 = new UiRect(kgVip.right() - 40, kgVip.y() + 3, 36, 16);
        ui.drawPixelToggle(t2, opt.autoGetKuGouDailyVIP, t2.contains(mouseX, mouseY));
        this.clicks.add(Pair.of(t2, () -> { opt.autoGetKuGouDailyVIP = !opt.autoGetKuGouDailyVIP; this.saveOptions(); }));
    }

    private UiRect rowRect(int idx) {
        int ry = this.viewport.y() + idx * 26 - (int) this.scroll;
        return new UiRect(this.viewport.x(), ry, this.viewport.w() - 8, 22);
    }

    private void toggleRow(UiGraphics ui, int idx, String label, boolean val, int mx, int my, Runnable onToggle) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.drawEllipsizedText(label, r.x() + 4, r.y() + 7, r.w() - 52, UiTheme.TEXT_PRIMARY, false);
        UiRect tr = new UiRect(r.right() - 38, r.y() + 3, 36, 16);
        boolean hov = this.viewport.contains(mx, my) && tr.contains(mx, my);
        ui.drawPixelToggle(tr, val, hov);
        if (this.viewport.contains(mx, my)) this.clicks.add(Pair.of(tr, onToggle));
    }

    private void sliderRow(UiGraphics ui, int idx, String label, double val, double min, double max, String valText,
                           int mx, int my, DoubleConsumer onChange) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        int sliderW = Math.min(130, Math.max(76, r.w() * 42 / 100));
        ui.drawEllipsizedText(label, r.x() + 4, r.y() + 7, r.w() - sliderW - 12, UiTheme.TEXT_PRIMARY, false);
        UiRect sr = new UiRect(r.right() - sliderW - 2, r.y() + 3, sliderW, 16);
        double ratio = (val - min) / (max - min);
        boolean hov = this.viewport.contains(mx, my) && sr.contains(mx, my);
        ui.drawPixelSlider(sr, ratio, valText, hov);
        if (this.viewport.contains(mx, my)) this.sliders.add(new SliderBinding(sr, min, max, onChange));
    }

    private void actionRow(UiGraphics ui, int idx, String label, String btnText, int mx, int my, Runnable onClick) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.drawEllipsizedText(label, r.x() + 4, r.y() + 7, r.w() - 96, UiTheme.TEXT_PRIMARY, false);
        UiRect br = new UiRect(r.right() - 86, r.y() + 2, 84, 18);
        if (this.viewport.contains(mx, my)) {
            this.btn(ui, br, btnText, mx, my, false, onClick);
        } else {
            ui.fillPixelButton(br, false, false, true);
            ui.drawCenteredText(btnText, br.centerX(), br.centerY() - 4, UiTheme.TEXT_SECONDARY, false);
        }
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, true);
        ui.drawCenteredText(label, r.centerX(), r.centerY() - 4,
                active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY), false);
        this.clicks.add(Pair.of(r, onClick));
    }

    private void applySlider(SliderBinding s, double mx) {
        double ratio = Math.max(0.0, Math.min(1.0, (mx - s.rect().x()) / s.rect().w()));
        s.onChange().accept(s.min() + (s.max() - s.min()) * ratio);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        for (SliderBinding s : this.sliders) {
            if (s.rect().contains(mouseX, mouseY)) {
                this.activeSlider = s;
                this.applySlider(s, mouseX);
                return true;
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
        if (this.activeSlider != null && button == 0) {
            this.applySlider(this.activeSlider, mouseX);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.activeSlider != null && button == 0) {
            this.activeSlider = null;
            this.saveOptions();
            return true;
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
