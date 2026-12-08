package top.gregtao.concerto.screen.modern.pane;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.core.api.UnsafeMusicException;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.music.*;
import top.gregtao.concerto.core.music.list.NeteaseCloudPlaylist;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.UiRect;
import top.gregtao.concerto.screen.modern.ui.UiTheme;
import top.gregtao.concerto.screen.modern.ui.WorkspaceHost;
import top.gregtao.concerto.screen.modern.ui.WorkspacePane;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal, Minecraft-natural Import / Manual Add pane for all 9 Concerto sources.
 */
public class ImportPane implements WorkspacePane {

    public enum ImportKind {
        LOCAL_FILE("concerto.screen.add.local_file", "C:/Music/song.mp3"),
        LOCAL_FOLDER("concerto.screen.add.local_file.folder", "C:/Music/Album"),
        HTTP_URL("concerto.screen.add.internet", "https://example.com/track.mp3"),
        NETEASE_SONG("concerto.screen.add.netease_cloud", "186016"),
        NETEASE_PLAYLIST("concerto.screen.add.netease_cloud.playlist", "Playlist ID"),
        NETEASE_ALBUM("concerto.screen.add.netease_cloud.album", "Album ID"),
        QQ_SONG("concerto.screen.add.qq", "Song MID"),
        KUGOU_SONG("concerto.screen.add.kugou", "EMixSongID / Hash"),
        BILIBILI("concerto.screen.add.bilibili", "BV1xx411c7mD");

        public final String labelKey;
        public final String placeholder;

        ImportKind(String labelKey, String placeholder) {
            this.labelKey = labelKey;
            this.placeholder = placeholder;
        }
    }

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private ImportKind selectedKind = ImportKind.LOCAL_FILE;
    private EditBox mainInput;
    private EditBox pageInput;

    public ImportPane(WorkspaceHost host) {
        this.host = host;
    }

    /** Strips trailing colons and parenthetical hints from legacy form labels for clean tile display. */
    private static String cleanLabel(String key) {
        String raw = Component.translatable(key).getString().trim();
        raw = raw.replaceAll("[:：]\\s*$", "");
        int paren = raw.indexOf('（');
        if (paren > 0) raw = raw.substring(0, paren).trim();
        int asciiParen = raw.indexOf('(');
        if (asciiParen > 0) raw = raw.substring(0, asciiParen).trim();
        return raw;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.mainInput = new EditBox(Minecraft.getInstance().font, 0, 0, 200, 12, Component.empty());
        this.mainInput.setMaxLength(1024);
        this.pageInput = new EditBox(Minecraft.getInstance().font, 0, 0, 48, 12, Component.empty());
        this.pageInput.setMaxLength(16);
        host.registerEditBox(this.mainInput);
        host.registerEditBox(this.pageInput);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.mainInput != null) host.removeEditBox(this.mainInput);
        if (this.pageInput != null) host.removeEditBox(this.pageInput);
        this.mainInput = null;
        this.pageInput = null;
    }

    private void submit() {
        if (this.mainInput == null || !PlayerPermissions.canModifyMusicList()) return;
        String val = this.mainInput.getValue().trim();
        if (val.isEmpty()) return;

        try {
            Runnable resumeIfPaused = () -> {
                if (MusicPlayerHandler.INSTANCE.isPaused()) {
                    MusicPlayerHandler.INSTANCE.tryForcePause(false);
                }
            };
            switch (this.selectedKind) {
                case LOCAL_FILE -> {
                    MusicPlayerHandler.INSTANCE.addMusicHere(new LocalFileMusic(val), true);
                    resumeIfPaused.run();
                    this.host.showToast("+ " + val);
                }
                case LOCAL_FOLDER -> ConcertoRunner.run(() -> {
                    ArrayList<Music> list = LocalFileMusic.getMusicsInFolder(new File(val));
                    MusicPlayerHandler.INSTANCE.addMusicAsync(list, true, resumeIfPaused);
                    this.host.showToast(Component.translatable("concerto.modern.added_tracks", list.size()).getString());
                });
                case HTTP_URL -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new HttpFileMusic(val), true, resumeIfPaused);
                    this.host.showToast("+ HTTP");
                }
                case NETEASE_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(
                            new NeteaseCloudMusic(val, ClientConfig.INSTANCE.options.neteaseMusicQuality), true, resumeIfPaused);
                    this.host.showToast("+ Netease #" + val);
                }
                case NETEASE_PLAYLIST -> this.host.openPlaylistPreview(new NeteaseCloudPlaylist(val, false));
                case NETEASE_ALBUM -> this.host.openPlaylistPreview(new NeteaseCloudPlaylist(val, true));
                case QQ_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new QQMusic(val), true, resumeIfPaused);
                    this.host.showToast("+ QQ " + val);
                }
                case KUGOU_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new KuGouMusic(val, true), true, resumeIfPaused);
                    this.host.showToast("+ KuGou " + val);
                }
                case BILIBILI -> {
                    String pageText = this.pageInput != null ? this.pageInput.getValue().trim() : "";
                    Integer page = pageText.isEmpty() ? null : Integer.parseInt(pageText.replaceFirst("(?i)^p", ""));
                    if (page != null && page < 1) throw new IllegalArgumentException("Page must be >= 1");
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new BilibiliMusic(val, page), true, resumeIfPaused);
                    this.host.showToast("+ Bilibili " + val);
                }
            }
            this.mainInput.setValue("");
            if (this.pageInput != null) this.pageInput.setValue("");
        } catch (UnsafeMusicException e) {
            this.host.showToast(Component.translatable("concerto.error.invalid_path").getString());
        } catch (Exception e) {
            this.host.showToast(Component.translatable("concerto.fail").getString());
        }
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);

        // 3x3 clean source selector grid (aligned edge-to-edge)
        int cols = 3;
        int gap = 4;
        int cellH = 22;
        int baseW = (inner.w() - gap * (cols - 1)) / cols;
        int extra = inner.w() - (baseW * cols + gap * (cols - 1));
        ImportKind[] kinds = ImportKind.values();

        int gridTop = inner.y();
        for (int i = 0; i < kinds.length; i++) {
            int r = i / cols;
            int c = i % cols;
            int cx = inner.x() + c * (baseW + gap);
            int cw = baseW + (c == cols - 1 ? extra : 0);
            UiRect cell = new UiRect(cx, gridTop + r * (cellH + gap), cw, cellH);
            ImportKind k = kinds[i];
            boolean active = this.selectedKind == k;
            boolean hov = cell.contains(mouseX, mouseY);
            ui.drawButton(cell, cleanLabel(k.labelKey), hov, active, true);
            this.clicks.add(Pair.of(cell, () -> this.selectedKind = k));
        }

        // Open input row directly below (no nested card box!)
        int sectionY = gridTop + 3 * (cellH + gap) + 12;
        ui.fill(inner.x(), sectionY - 6, inner.right(), sectionY - 5, UiTheme.HAIRLINE);

        String fullPrompt = Component.translatable(this.selectedKind.labelKey).getString().replaceAll("[:：]\\s*$", "");
        ui.drawText(fullPrompt, inner.x(), sectionY, UiTheme.TEXT_SECONDARY, false);

        boolean isBili = this.selectedKind == ImportKind.BILIBILI;
        int inputY = sectionY + 14;
        int addW = 58;
        int pageW = isBili ? 44 : 0;
        int mainW = Math.max(80, inner.w() - addW - (isBili ? pageW + 8 : 4));

        UiRect mainRect = new UiRect(inner.x(), inputY, mainW, UiTheme.CONTROL_HEIGHT);
        ui.drawInputBox(mainRect, this.mainInput, this.selectedKind.placeholder);

        if (this.pageInput != null) {
            if (isBili) {
                UiRect pageRect = new UiRect(mainRect.right() + 4, inputY, pageW, UiTheme.CONTROL_HEIGHT);
                ui.drawInputBox(pageRect, this.pageInput, "P1");
            } else {
                this.pageInput.visible = false;
                this.pageInput.active = false;
            }
        }

        boolean canModify = PlayerPermissions.canModifyMusicList();
        UiRect addBtn = new UiRect(inner.right() - addW, inputY, addW, UiTheme.CONTROL_HEIGHT);
        boolean addHov = canModify && addBtn.contains(mouseX, mouseY);
        ui.drawButton(addBtn, Component.translatable("concerto.screen.add").getString(), addHov, true, canModify);
        if (canModify) this.clicks.add(Pair.of(addBtn, this::submit));

        // Subtle drag-and-drop hint text (no extra box!)
        int hintY = inputY + UiTheme.CONTROL_HEIGHT + 12;
        if (hintY + 10 <= inner.bottom()) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.modern.drop_zone").getString(),
                    new UiRect(inner.x(), hintY, inner.w(), 12), UiTheme.TEXT_MUTED, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
                && ((this.mainInput != null && this.mainInput.isFocused())
                || (this.pageInput != null && this.pageInput.isFocused()))) {
            this.submit();
            return true;
        }
        return false;
    }
}
