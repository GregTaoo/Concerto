package top.gregtao.concerto.screen.modern.pane;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.Blaze3D;
import java.net.URI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.enums.TextAlignment;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.InGameHudRenderer;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.hud.HudLayoutEditorScreen;
import top.gregtao.concerto.screen.modern.hud.ModernHudRenderer;
import top.gregtao.concerto.screen.modern.ui.*;
import top.gregtao.concerto.util.ConcertoOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * Complete, Minecraft-natural categorized Settings pane with 100% parity to ConcertoOptions:
 * Audio | HUD (global toggles + per-element display/align/size/X%/X±px/Y%/Y±px) | Platforms | General.
 */
public class SettingsPane implements WorkspacePane {

    public enum Category {
        AUDIO("concerto.modern.settings.audio"),
        HUD("concerto.modern.settings.hud"),
        PLATFORMS("concerto.modern.settings.platforms"),
        GENERAL("concerto.modern.settings.general"),
        ABOUT("concerto.modern.settings.about");

        public final String labelKey;

        Category(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    public enum HudElement {
        LYRICS("lyrics", "concerto.options.display.lyrics", false),
        SUB_LYRICS("subLyrics", "concerto.options.display.subLyrics", false),
        DETAILS("musicDetails", "concerto.options.display.musicDetails", false),
        PROGRESS("timeProgress", "concerto.options.display.timeProgress", false),
        COVER("coverImg", "concerto.options.display.coverImg", true);

        public final String keyPrefix;
        public final String labelKey;
        public final boolean isCover;

        HudElement(String keyPrefix, String labelKey, boolean isCover) {
            this.keyPrefix = keyPrefix;
            this.labelKey = labelKey;
            this.isCover = isCover;
        }
    }

    private record SliderBinding(UiRect rect, double min, double max, DoubleConsumer onChange) {}

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<SliderBinding> sliders = new ArrayList<>();
    private final UiScrollbar scrollbar = new UiScrollbar();

    private Category category = Category.AUDIO;
    private HudElement hudElement = HudElement.LYRICS;
    private boolean liveHudPreview = false;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    private SliderBinding activeSlider = null;
    private EditBox neteaseApiBox;

    public SettingsPane(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.neteaseApiBox = new EditBox(Minecraft.getInstance().font, 0, 0, 200, 12,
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
        ConcertoOptions.INSTANCE.readOptions();
    }

    private static double[] parsePos(String posStr) {
        try {
            ClientConfig.PositionXYSupplier sup = new ClientConfig.PositionXYSupplier(posStr);
            return new double[] {
                    sup.getX().getPercentage() * 100.0,
                    sup.getX().getDelta(),
                    sup.getY().getPercentage() * 100.0,
                    sup.getY().getDelta()
            };
        } catch (Exception e) {
            return new double[] {50.0, 0.0, 50.0, 0.0};
        }
    }

    private static String formatAxis(double pct, double delta) {
        double p = Math.round(pct) / 100.0;
        int d = (int) Math.round(delta);
        if (d == 0) return String.format(Locale.ROOT, "%.2f", p);
        return String.format(Locale.ROOT, "%.2f%s%d", p, d > 0 ? "+" : "", d);
    }

    private static String formatPos(double xPct, double xDelta, double yPct, double yDelta) {
        return formatAxis(xPct, xDelta) + "," + formatAxis(yPct, yDelta);
    }

    private static String alignLabel(TextAlignment align) {
        return Component.translatable("concerto.options.align." + align.name().toLowerCase(Locale.ROOT)).getString();
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        this.sliders.clear();

        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);

        // Row 1: Clean text category tabs
        int x = inner.x();
        int y = inner.y();
        for (Category cat : Category.values()) {
            String lbl = Component.translatable(cat.labelKey).getString();
            int w = ui.fontWidth(lbl) + 14;
            UiRect tr = new UiRect(x, y, w, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(tr, lbl, this.category == cat, tr.contains(mouseX, mouseY), true);
            this.clicks.add(Pair.of(tr, () -> {
                this.category = cat;
                this.scrollbar.reset();
            }));
            x += w + 4;
        }
        ui.fill(inner.x(), y + UiTheme.CONTROL_HEIGHT, inner.right(), y + UiTheme.CONTROL_HEIGHT + 1, UiTheme.HAIRLINE);

        if (this.neteaseApiBox != null) {
            this.neteaseApiBox.visible = false;
            this.neteaseApiBox.active = false;
        }

        int listTop = y + UiTheme.CONTROL_HEIGHT + 6;
        ClientConfig.ClientConfigOptions opt = ClientConfig.INSTANCE.options;

        // Legacy HUD element sub-tab bar (only needed when Modern HUD is off)
        if (this.category == Category.HUD && !opt.modernHud) {
            int hx = inner.x();
            for (HudElement el : HudElement.values()) {
                String lbl = Component.translatable(el.labelKey).getString();
                int w = ui.fontWidth(lbl) + 12;
                UiRect tr = new UiRect(hx, listTop, w, UiTheme.CONTROL_HEIGHT);
                ui.drawTab(tr, lbl, this.hudElement == el, tr.contains(mouseX, mouseY), true);
                this.clicks.add(Pair.of(tr, () -> {
                    this.hudElement = el;
                    this.scrollbar.reset();
                }));
                hx += w + 2;
            }
            ui.fill(inner.x(), listTop + UiTheme.CONTROL_HEIGHT, inner.right(), listTop + UiTheme.CONTROL_HEIGHT + 1, UiTheme.HAIRLINE);
            listTop += UiTheme.CONTROL_HEIGHT + 6;
        }

        this.viewport = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));

        if (this.category == Category.PLATFORMS) {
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
                        opt.loudnessTargetLufs, -23.0, -11.0, String.format(Locale.ROOT, "%.1f LUFS", opt.loudnessTargetLufs), mouseX, mouseY,
                        v -> opt.loudnessTargetLufs = Math.round(v * 2.0) / 2.0));
                rows.add(() -> this.sliderRow(ui, 3, Component.translatable("concerto.options.loudnessMaxGainDb").getString(),
                        opt.loudnessMaxGainDb, 0.0, 20.0, String.format(Locale.ROOT, "%.1f dB", opt.loudnessMaxGainDb), mouseX, mouseY,
                        v -> opt.loudnessMaxGainDb = Math.round(v * 2.0) / 2.0));
                rows.add(() -> this.toggleRow(ui, 4, Component.translatable("concerto.modern.volume_follows_master").getString(),
                        opt.playerVolumeFollowsMaster, mouseX, mouseY, () -> {
                            opt.playerVolumeFollowsMaster = !opt.playerVolumeFollowsMaster;
                            ConcertoClient.syncPlayerVolume();
                            this.saveOptions();
                        }));
                rows.add(() -> this.sliderRow(ui, 5, Component.translatable("concerto.options.playbackHistorySize").getString(),
                        opt.playbackHistorySize, 25.0, 100.0, String.valueOf(opt.playbackHistorySize), mouseX, mouseY,
                        v -> opt.playbackHistorySize = (int) Math.round(v)));
                rows.add(() -> this.sliderRow(ui, 6, Component.translatable("concerto.modern.scrolling_speed").getString(),
                        opt.scrollingTextSpeed, 0.5, 3.0, String.format(Locale.ROOT, "%.1fx", opt.scrollingTextSpeed), mouseX, mouseY,
                        v -> opt.scrollingTextSpeed = (float) (Math.round(v * 10.0) / 10.0)));
            }
            case HUD -> this.buildHudRows(rows, ui, opt, mouseX, mouseY);
            case GENERAL -> {
                rows.add(() -> this.toggleRow(ui, 0, Component.translatable("concerto.options.confirmAfterReceived").getString(),
                        opt.confirmAfterReceived, mouseX, mouseY, () -> { opt.confirmAfterReceived = !opt.confirmAfterReceived; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 1, Component.translatable("concerto.options.joinAgentWhenInvited").getString(),
                        opt.joinAgentWhenInvited, mouseX, mouseY, () -> { opt.joinAgentWhenInvited = !opt.joinAgentWhenInvited; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 2, Component.translatable("concerto.options.handshakeRequired").getString(),
                        opt.handshakeRequired, mouseX, mouseY, () -> { opt.handshakeRequired = !opt.handshakeRequired; this.saveOptions(); }));
                rows.add(() -> this.toggleRow(ui, 3, Component.translatable("concerto.options.printRequestResults").getString(),
                        opt.printRequestResults, mouseX, mouseY, () -> { opt.printRequestResults = !opt.printRequestResults; this.saveOptions(); }));
                rows.add(() -> this.actionRow(ui, 4, Component.translatable("concerto.modern.disable_modern").getString(),
                        Component.translatable("concerto.modern.classic_ui").getString(), mouseX, mouseY,
                        () -> this.host.exitPreviewToClassic(true)));
                rows.add(() -> this.actionRow(ui, 5, Component.translatable("concerto.modern.reset_settings").getString(),
                        Component.translatable("concerto.reset").getString(), mouseX, mouseY, () -> {
                            ClientConfig.INSTANCE.resetOptions();
                            ClientConfig.INSTANCE.options.modernUi = true;
                            ClientConfig.INSTANCE.writeOptions();
                            this.host.showToast(Component.translatable("concerto.modern.reset_settings.done").getString());
                        }));
            }
            case ABOUT -> {
                String open = Component.translatable("concerto.modern.open").getString();
                rows.add(() -> this.actionRow(ui, 0, Component.translatable("concerto.report_bugs").getString(), open, mouseX, mouseY,
                        () -> Blaze3D.openUri(URI.create("https://github.com/GregTaoo/Concerto/issues"))));
                rows.add(() -> this.textRow(ui, 1, Component.translatable("concerto.thank_you").getString()));
                String[][] donations = {
                        {"concerto.donate.afdian", "https://afdian.com/a/gregtao"},
                        {"concerto.donate.ko-fi", "https://ko-fi.com/gregtao"},
                        {"concerto.donate.bilibili", "https://space.bilibili.com/491552285"},
                        {"concerto.donate.supporters", "https://github.com/GregTaoo/Concerto/blob/dev/supporters.md"}
                };
                for (int i = 0; i < donations.length; i++) {
                    int idx = 2 + i;
                    String key = donations[i][0], uri = donations[i][1];
                    rows.add(() -> this.actionRow(ui, idx, Component.translatable(key).getString(), open, mouseX, mouseY,
                            () -> Blaze3D.openUri(URI.create(uri))));
                }
            }
            default -> {}
        }

        int contentH = rows.size() * 28;
        this.scrollbar.updateBounds(this.viewport, contentH);
        ui.enableScissor(this.viewport);
        for (Runnable r : rows) r.run();
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);

        if (this.category == Category.HUD && this.liveHudPreview) {
            if (opt.modernHud) {
                ModernHudRenderer.render(ui.raw(), mouseX, mouseY, delta, true);
            } else {
                InGameHudRenderer.render(ui.raw(), mouseX, mouseY, delta);
            }
        }
    }

    private static final String[] BG_COLOR_PRESETS = {"#48000000", "#66000000", "#28000000", "#66141c24", "#661c1814"};
    private static final String[] ACCENT_COLOR_PRESETS = {"#ccffffff", "#ff55cc66", "#ff7cc4fa", "#ffe5c07b", "#ffe06c75"};
    private static final String[] LYRICS_COLOR_PRESETS = {"#fff5f5f5", "#ff7cc4fa", "#ffe5c07b", "#ff7ee787", "#ffffd1dc"};
    private static final String[] SUB_LYRICS_COLOR_PRESETS = {"#bbcccccc", "#88a0a0a0", "#dde5c07b", "#cca8d8ff", "#eeffffff"};

    private void buildHudRows(List<Runnable> rows, UiGraphics ui, ClientConfig.ClientConfigOptions opt, int mx, int my) {
        int idx = 0;
        final int iMod = idx++;
        rows.add(() -> this.toggleRow(ui, iMod, Component.translatable("concerto.options.modernHud").getString(),
                opt.modernHud, mx, my, () -> {
                    opt.modernHud = !opt.modernHud;
                    this.scrollbar.reset();
                    this.saveOptions();
                }));

        if (opt.modernHud) {
            final int iStyle = idx++;
            boolean isFancy = opt.modernHudStyle == ClientConfig.ModernHudStyle.FANCY;
            String styleLbl = Component.translatable(isFancy
                    ? "concerto.modern.hud.style.fancy"
                    : "concerto.modern.hud.style.compact").getString();
            rows.add(() -> this.actionRow(ui, iStyle, Component.translatable("concerto.modern.hud.style").getString(),
                    styleLbl, mx, my, () -> {
                        opt.modernHudStyle = isFancy
                                ? ClientConfig.ModernHudStyle.COMPACT
                                : ClientConfig.ModernHudStyle.FANCY;
                        this.saveOptions();
                    }));

            final int iEdit = idx++;
            rows.add(() -> this.actionRow(ui, iEdit, Component.translatable("concerto.modern.hud.edit_layout").getString(),
                    Component.translatable("concerto.modern.hud.edit_button").getString(), mx, my,
                    () -> Minecraft.getInstance().gui.setScreen(new HudLayoutEditorScreen(this.host.asScreen()))));

            final int iPrev = idx++;
            rows.add(() -> this.toggleRow(ui, iPrev, Component.translatable("concerto.modern.hud_live_preview").getString(),
                    this.liveHudPreview, mx, my, () -> this.liveHudPreview = !this.liveHudPreview));

            final int iBgPill = idx++;
            rows.add(() -> this.toggleRow(ui, iBgPill, Component.translatable("concerto.modern.hud.lyrics_bg").getString(),
                    opt.modernHudLyricsBackground, mx, my, () -> { opt.modernHudLyricsBackground = !opt.modernHudLyricsBackground; this.saveOptions(); }));

            final int iColBg = idx++;
            rows.add(() -> this.colorSwatchRow(ui, iColBg, Component.translatable("concerto.modern.hud.color.bg").getString(),
                    opt.modernHudBgColor, BG_COLOR_PRESETS, mx, my, c -> { opt.modernHudBgColor = c; this.saveOptions(); }));

            final int iColAcc = idx++;
            rows.add(() -> this.colorSwatchRow(ui, iColAcc, Component.translatable("concerto.modern.hud.color.accent").getString(),
                    opt.modernHudAccentColor, ACCENT_COLOR_PRESETS, mx, my, c -> { opt.modernHudAccentColor = c; this.saveOptions(); }));

            final int iColLyr = idx++;
            rows.add(() -> this.colorSwatchRow(ui, iColLyr, Component.translatable("concerto.modern.hud.color.lyrics").getString(),
                    opt.modernLyricsColor, LYRICS_COLOR_PRESETS, mx, my, c -> { opt.modernLyricsColor = c; this.saveOptions(); }));

            final int iColSub = idx++;
            rows.add(() -> this.colorSwatchRow(ui, iColSub, Component.translatable("concerto.modern.hud.color.sub_lyrics").getString(),
                    opt.modernSubLyricsColor, SUB_LYRICS_COLOR_PRESETS, mx, my, c -> { opt.modernSubLyricsColor = c; this.saveOptions(); }));

            final int iL = idx++;
            rows.add(() -> this.toggleRow(ui, iL, Component.translatable("concerto.options.display.lyrics").getString(),
                    opt.displayLyrics, mx, my, () -> { opt.displayLyrics = !opt.displayLyrics; this.saveOptions(); }));
            final int iSL = idx++;
            rows.add(() -> this.toggleRow(ui, iSL, Component.translatable("concerto.options.display.subLyrics").getString(),
                    opt.displaySubLyrics, mx, my, () -> { opt.displaySubLyrics = !opt.displaySubLyrics; this.saveOptions(); }));
            final int iDet = idx++;
            rows.add(() -> this.toggleRow(ui, iDet, Component.translatable("concerto.options.display.musicDetails").getString(),
                    opt.displayMusicDetails, mx, my, () -> { opt.displayMusicDetails = !opt.displayMusicDetails; this.saveOptions(); }));
            final int iProg = idx++;
            rows.add(() -> this.toggleRow(ui, iProg, Component.translatable("concerto.options.display.timeProgress").getString(),
                    opt.displayTimeProgress, mx, my, () -> { opt.displayTimeProgress = !opt.displayTimeProgress; this.saveOptions(); }));
            final int iCov = idx++;
            rows.add(() -> this.toggleRow(ui, iCov, Component.translatable("concerto.options.display.coverImg").getString(),
                    opt.displayCoverImg, mx, my, () -> { opt.displayCoverImg = !opt.displayCoverImg; this.saveOptions(); }));
            final int iCir = idx++;
            rows.add(() -> this.toggleRow(ui, iCir, Component.translatable("concerto.options.coverImgInCircle").getString(),
                    opt.coverImgInCircle, mx, my, () -> { opt.coverImgInCircle = !opt.coverImgInCircle; this.saveOptions(); }));
            final int iRot = idx++;
            rows.add(() -> this.toggleRow(ui, iRot, Component.translatable("concerto.options.coverImgRotate").getString(),
                    opt.coverImgRotate, mx, my, () -> { opt.coverImgRotate = !opt.coverImgRotate; this.saveOptions(); }));
            final int iSh = idx++;
            rows.add(() -> this.toggleRow(ui, iSh, Component.translatable("concerto.options.textShadow").getString(),
                    opt.textShadow, mx, my, () -> { opt.textShadow = !opt.textShadow; this.saveOptions(); }));
            final int iCh = idx;
            rows.add(() -> this.toggleRow(ui, iCh, Component.translatable("concerto.options.hideWhenChat").getString(),
                    opt.hideWhenChat, mx, my, () -> { opt.hideWhenChat = !opt.hideWhenChat; this.saveOptions(); }));
            return;
        }

        HudElement el = this.hudElement;
        String prefix = el.keyPrefix;
        String currentPos = switch (el) {
            case LYRICS -> opt.lyricsPosition;
            case SUB_LYRICS -> opt.subLyricsPosition;
            case DETAILS -> opt.musicDetailsPosition;
            case PROGRESS -> opt.timeProgressPosition;
            case COVER -> opt.coverImgPosition;
        };
        double[] pos = parsePos(currentPos);

        final int i0 = idx++;
        rows.add(() -> this.toggleRow(ui, i0, Component.translatable("concerto.modern.hud_live_preview").getString(),
                this.liveHudPreview, mx, my, () -> this.liveHudPreview = !this.liveHudPreview));

        final int i1 = idx++;
        boolean displayVal = switch (el) {
            case LYRICS -> opt.displayLyrics;
            case SUB_LYRICS -> opt.displaySubLyrics;
            case DETAILS -> opt.displayMusicDetails;
            case PROGRESS -> opt.displayTimeProgress;
            case COVER -> opt.displayCoverImg;
        };
        rows.add(() -> this.toggleRow(ui, i1, Component.translatable(el.labelKey).getString(), displayVal, mx, my, () -> {
            switch (el) {
                case LYRICS -> opt.displayLyrics = !opt.displayLyrics;
                case SUB_LYRICS -> opt.displaySubLyrics = !opt.displaySubLyrics;
                case DETAILS -> opt.displayMusicDetails = !opt.displayMusicDetails;
                case PROGRESS -> opt.displayTimeProgress = !opt.displayTimeProgress;
                case COVER -> opt.displayCoverImg = !opt.displayCoverImg;
            }
            this.saveOptions();
        }));

        if (el.isCover) {
            final int iSz = idx++;
            rows.add(() -> this.sliderRow(ui, iSz, Component.translatable("concerto.options.size.coverImg").getString(),
                    opt.coverImgSize, 10.0, 120.0, opt.coverImgSize + "px", mx, my,
                    v -> { opt.coverImgSize = (int) Math.round(v); ClientConfig.INSTANCE.parseOptions(); }));
            final int iCir = idx++;
            rows.add(() -> this.toggleRow(ui, iCir, Component.translatable("concerto.options.coverImgInCircle").getString(),
                    opt.coverImgInCircle, mx, my, () -> { opt.coverImgInCircle = !opt.coverImgInCircle; this.saveOptions(); }));
            final int iRot = idx++;
            rows.add(() -> this.toggleRow(ui, iRot, Component.translatable("concerto.options.coverImgRotate").getString(),
                    opt.coverImgRotate, mx, my, () -> { opt.coverImgRotate = !opt.coverImgRotate; this.saveOptions(); }));
        } else {
            final int iAlign = idx++;
            TextAlignment curAlign = switch (el) {
                case LYRICS -> opt.lyricsAlignment;
                case SUB_LYRICS -> opt.subLyricsAlignment;
                case DETAILS -> opt.musicDetailsAlignment;
                case PROGRESS -> opt.timeProgressAlignment;
                default -> TextAlignment.CENTER;
            };
            rows.add(() -> this.actionRow(ui, iAlign, Component.translatable("concerto.options.align." + prefix).getString(),
                    alignLabel(curAlign), mx, my, () -> {
                        TextAlignment[] vals = TextAlignment.values();
                        TextAlignment next = vals[(curAlign.ordinal() + 1) % vals.length];
                        switch (el) {
                            case LYRICS -> opt.lyricsAlignment = next;
                            case SUB_LYRICS -> opt.subLyricsAlignment = next;
                            case DETAILS -> opt.musicDetailsAlignment = next;
                            case PROGRESS -> opt.timeProgressAlignment = next;
                            default -> {}
                        }
                        this.saveOptions();
                    }));
        }

        final int iXp = idx++;
        rows.add(() -> this.sliderRow(ui, iXp, Component.translatable("concerto.options.posXPercent." + prefix).getString(),
                pos[0], 0.0, 100.0, Math.round(pos[0]) + "%", mx, my,
                v -> this.setHudPos(el, opt, v, pos[1], pos[2], pos[3])));

        final int iXd = idx++;
        rows.add(() -> this.sliderRow(ui, iXd, Component.translatable("concerto.options.posXDelta." + prefix).getString(),
                pos[1], -200.0, 200.0, Math.round(pos[1]) + "px", mx, my,
                v -> this.setHudPos(el, opt, pos[0], v, pos[2], pos[3])));

        final int iYp = idx++;
        rows.add(() -> this.sliderRow(ui, iYp, Component.translatable("concerto.options.posYPercent." + prefix).getString(),
                pos[2], 0.0, 100.0, Math.round(pos[2]) + "%", mx, my,
                v -> this.setHudPos(el, opt, pos[0], pos[1], v, pos[3])));

        final int iYd = idx++;
        rows.add(() -> this.sliderRow(ui, iYd, Component.translatable("concerto.options.posYDelta." + prefix).getString(),
                pos[3], -200.0, 200.0, Math.round(pos[3]) + "px", mx, my,
                v -> this.setHudPos(el, opt, pos[0], pos[1], pos[2], v)));

        final int iShadow = idx++;
        rows.add(() -> this.toggleRow(ui, iShadow, Component.translatable("concerto.options.textShadow").getString(),
                opt.textShadow, mx, my, () -> { opt.textShadow = !opt.textShadow; this.saveOptions(); }));

        final int iChat = idx;
        rows.add(() -> this.toggleRow(ui, iChat, Component.translatable("concerto.options.hideWhenChat").getString(),
                opt.hideWhenChat, mx, my, () -> { opt.hideWhenChat = !opt.hideWhenChat; this.saveOptions(); }));
    }

    private void setHudPos(HudElement el, ClientConfig.ClientConfigOptions opt, double xp, double xd, double yp, double yd) {
        String formatted = formatPos(xp, xd, yp, yd);
        switch (el) {
            case LYRICS -> opt.lyricsPosition = formatted;
            case SUB_LYRICS -> opt.subLyricsPosition = formatted;
            case DETAILS -> opt.musicDetailsPosition = formatted;
            case PROGRESS -> opt.timeProgressPosition = formatted;
            case COVER -> opt.coverImgPosition = formatted;
        }
        ClientConfig.INSTANCE.parseOptions();
    }

    private void renderPlatformsTab(UiGraphics ui, UiRect vp, ClientConfig.ClientConfigOptions opt, int mouseX, int mouseY) {
        int y = vp.y();

        UiRect qRow = new UiRect(vp.x(), y, vp.w(), 28);
        ui.drawText(Component.translatable("concerto.modern.netease_quality"), qRow.x() + 2, ui.textCenterY(qRow), UiTheme.TEXT_PRIMARY, false);
        UiRect qBtn = new UiRect(qRow.right() - 88, qRow.centerY() - 10, 88, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(qBtn, opt.neteaseMusicQuality.name(), qBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(qBtn, () -> {
            NeteaseCloudMusic.Level[] vals = NeteaseCloudMusic.Level.values();
            opt.neteaseMusicQuality = vals[(opt.neteaseMusicQuality.ordinal() + 1) % vals.length];
            this.saveOptions();
        }));
        ui.fill(qRow.x(), qRow.bottom() - 1, qRow.right(), qRow.bottom(), UiTheme.ROW_DIVIDER);
        y += 32;

        ui.drawText(Component.translatable("concerto.modern.netease_api_server"), vp.x() + 2, y, UiTheme.TEXT_SECONDARY, false);
        y += 14;
        String saveLbl = Component.translatable("concerto.screen.save").getString();
        int saveW = Math.max(48, ui.fontWidth(saveLbl) + 14);
        UiRect saveApiBtn = new UiRect(vp.right() - saveW, y, saveW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(saveApiBtn, saveLbl, saveApiBtn.contains(mouseX, mouseY), true, true);
        this.clicks.add(Pair.of(saveApiBtn, () -> {
            if (this.neteaseApiBox != null) {
                opt.neteaseApiServer = this.neteaseApiBox.getValue().trim();
                this.saveOptions();
                this.host.showToast(Component.translatable(opt.neteaseApiServer.isEmpty()
                        ? "concerto.modern.netease_api_official"
                        : "concerto.modern.netease_api_saved").getString());
            }
        }));
        UiRect apiRect = new UiRect(vp.x(), y, Math.max(80, saveApiBtn.x() - vp.x() - 4), UiTheme.CONTROL_HEIGHT);
        ui.drawInputBox(apiRect, this.neteaseApiBox, "https://api.example.com/ncm/v1/");
        y += 28;
        ui.fill(vp.x(), y - 2, vp.right(), y - 1, UiTheme.ROW_DIVIDER);

        UiRect kgLite = new UiRect(vp.x(), y, vp.w(), 28);
        ui.drawText(Component.translatable("concerto.options.kugouIsLite"), kgLite.x() + 2, ui.textCenterY(kgLite), UiTheme.TEXT_PRIMARY, false);
        UiRect t1 = new UiRect(kgLite.right() - 34, kgLite.centerY() - 8, 34, 16);
        ui.drawToggle(t1, opt.kuGouMusicLite, t1.contains(mouseX, mouseY));
        this.clicks.add(Pair.of(t1, () -> { opt.kuGouMusicLite = !opt.kuGouMusicLite; this.saveOptions(); }));
        ui.fill(kgLite.x(), kgLite.bottom() - 1, kgLite.right(), kgLite.bottom(), UiTheme.ROW_DIVIDER);
        y += 28;

        UiRect kgVip = new UiRect(vp.x(), y, vp.w(), 28);
        ui.drawText(Component.translatable("concerto.options.autoGetKuGouDailyVIP"), kgVip.x() + 2, ui.textCenterY(kgVip), UiTheme.TEXT_PRIMARY, false);
        UiRect t2 = new UiRect(kgVip.right() - 34, kgVip.centerY() - 8, 34, 16);
        ui.drawToggle(t2, opt.autoGetKuGouDailyVIP, t2.contains(mouseX, mouseY));
        this.clicks.add(Pair.of(t2, () -> { opt.autoGetKuGouDailyVIP = !opt.autoGetKuGouDailyVIP; this.saveOptions(); }));
        ui.fill(kgVip.x(), kgVip.bottom() - 1, kgVip.right(), kgVip.bottom(), UiTheme.ROW_DIVIDER);
    }

    private UiRect rowRect(int idx) {
        int ry = this.viewport.y() + idx * 28 - this.scrollbar.scrollInt();
        return new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, 28);
    }

    private void toggleRow(UiGraphics ui, int idx, String label, boolean val, int mx, int my, Runnable onToggle) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), UiTheme.ROW_DIVIDER);
        ui.drawEllipsizedText(label, r.x() + 2, ui.textCenterY(r), r.w() - 48, UiTheme.TEXT_PRIMARY, false);
        UiRect tr = new UiRect(r.right() - 34, r.centerY() - 8, 34, 16);
        boolean hov = this.viewport.contains(mx, my) && tr.contains(mx, my);
        ui.drawToggle(tr, val, hov);
        if (this.viewport.contains(mx, my)) this.clicks.add(Pair.of(tr, onToggle));
    }

    private void sliderRow(UiGraphics ui, int idx, String label, double val, double min, double max, String valText,
                           int mx, int my, DoubleConsumer onChange) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), UiTheme.ROW_DIVIDER);

        int valColW = 54;
        int trackW = Math.min(120, Math.max(68, r.w() * 34 / 100));
        int trackRight = r.right() - valColW - 8;
        UiRect trackRect = new UiRect(trackRight - trackW, r.centerY() - 7, trackW, 14);

        ui.drawEllipsizedText(label, r.x() + 2, ui.textCenterY(r), Math.max(40, trackRect.x() - r.x() - 10), UiTheme.TEXT_PRIMARY, false);
        double ratio = (val - min) / (max - min);
        boolean hov = this.viewport.contains(mx, my) && trackRect.contains(mx, my);
        ui.drawSliderTrack(trackRect, ratio, hov || (this.activeSlider != null && this.activeSlider.rect().equals(trackRect)));
        ui.drawRightText(valText, r.right(), ui.textCenterY(r), UiTheme.TEXT_SECONDARY, false);
        if (this.viewport.contains(mx, my)) this.sliders.add(new SliderBinding(trackRect, min, max, onChange));
    }

    private void colorSwatchRow(UiGraphics ui, int idx, String label, String currentHex, String[] presets,
                                int mx, int my, java.util.function.Consumer<String> onSelect) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), UiTheme.ROW_DIVIDER);
        int swSize = 16;
        int gap = 4;
        int totalW = presets.length * swSize + (presets.length - 1) * gap;
        ui.drawEllipsizedText(label, r.x() + 2, ui.textCenterY(r), r.w() - totalW - 12, UiTheme.TEXT_PRIMARY, false);
        int sx = r.right() - totalW;
        int sy = r.centerY() - swSize / 2;
        for (String hex : presets) {
            UiRect sw = new UiRect(sx, sy, swSize, swSize);
            boolean active = hex.equalsIgnoreCase(currentHex);
            boolean hov = this.viewport.contains(mx, my) && sw.contains(mx, my);
            int col = (int) new ClientConfig.HexSupplier(hex).getNumber();
            // Ensure swatch is visible even for low-alpha backgrounds by drawing over dark base
            ui.fill(sw, 0xFF1E1E1E);
            ui.fill(sw.inset(1), col);
            ui.drawBorder(sw, active ? UiTheme.TEXT_PRIMARY : (hov ? UiTheme.BORDER_FOCUS : UiTheme.BORDER));
            if (this.viewport.contains(mx, my)) {
                this.clicks.add(Pair.of(sw, () -> onSelect.accept(hex)));
            }
            sx += swSize + gap;
        }
    }

    private void textRow(UiGraphics ui, int idx, String text) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), UiTheme.ROW_DIVIDER);
        ui.drawEllipsizedText(text, r.x() + 2, ui.textCenterY(r), r.w() - 4, UiTheme.TEXT_SECONDARY, false);
    }

    private void actionRow(UiGraphics ui, int idx, String label, String btnText, int mx, int my, Runnable onClick) {
        UiRect r = this.rowRect(idx);
        if (r.bottom() < this.viewport.y() || r.y() > this.viewport.bottom()) return;
        ui.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), UiTheme.ROW_DIVIDER);
        int bw = Math.max(64, ui.fontWidth(btnText) + 16);
        ui.drawEllipsizedText(label, r.x() + 2, ui.textCenterY(r), r.w() - bw - 12, UiTheme.TEXT_PRIMARY, false);
        UiRect br = new UiRect(r.right() - bw, r.centerY() - 10, bw, UiTheme.CONTROL_HEIGHT);
        boolean hov = this.viewport.contains(mx, my) && br.contains(mx, my);
        ui.drawButton(br, btnText, hov, false, true);
        if (this.viewport.contains(mx, my)) this.clicks.add(Pair.of(br, onClick));
    }

    private void applySlider(SliderBinding s, double mx) {
        double ratio = Math.max(0.0, Math.min(1.0, (mx - s.rect().x()) / s.rect().w()));
        s.onChange().accept(s.min() + (s.max() - s.min()) * ratio);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.scrollbar.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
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
        if (this.scrollbar.mouseDragged(mouseX, mouseY, button)) return true;
        if (this.activeSlider != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.applySlider(this.activeSlider, mouseX);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.scrollbar.mouseReleased(button)) return true;
        if (this.activeSlider != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.activeSlider = null;
            this.saveOptions();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double verticalDelta) {
        return this.scrollbar.mouseScrolled(mouseX, mouseY, verticalDelta);
    }
}
