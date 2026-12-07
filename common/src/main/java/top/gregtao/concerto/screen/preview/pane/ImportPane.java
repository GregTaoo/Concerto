package top.gregtao.concerto.screen.preview.pane;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import top.gregtao.concerto.core.api.UnsafeMusicException;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.music.*;
import top.gregtao.concerto.core.music.list.NeteaseCloudPlaylist;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.player.PlayerPermissions;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Modern pixel-art Import / Manual Add pane supporting all 9 Concerto sources:
 * Local File, Folder, HTTP URL, Netease Song/Playlist/Album, QQ, KuGou, Bilibili (BVID + Page),
 * plus drag-and-drop file import hint.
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
        KUGOU_SONG("concerto.screen.add.kugou", "Track Hash / ID"),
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

    @Override
    public void onActivate(WorkspaceHost host) {
        this.mainInput = new EditBox(Minecraft.getInstance().font, 0, 0, 200, 20, Component.empty());
        this.mainInput.setMaxLength(1024);
        this.pageInput = new EditBox(Minecraft.getInstance().font, 0, 0, 56, 20, Component.literal("P1"));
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
            switch (this.selectedKind) {
                case LOCAL_FILE -> {
                    MusicPlayerHandler.INSTANCE.addMusicHere(new LocalFileMusic(val), true);
                    this.host.showToast("+ " + val);
                }
                case LOCAL_FOLDER -> {
                    ConcertoRunner.run(() -> {
                        ArrayList<Music> list = LocalFileMusic.getMusicsInFolder(new File(val));
                        MusicPlayerHandler.INSTANCE.addMusicAsync(list, true, () -> {});
                        this.host.showToast("+ " + list.size() + " tracks");
                    });
                }
                case HTTP_URL -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new HttpFileMusic(val), true, () -> {});
                    this.host.showToast("+ HTTP");
                }
                case NETEASE_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(
                            new NeteaseCloudMusic(val, ClientConfig.INSTANCE.options.neteaseMusicQuality), true, () -> {});
                    this.host.showToast("+ Netease #" + val);
                }
                case NETEASE_PLAYLIST -> {
                    NeteaseCloudPlaylist pl = new NeteaseCloudPlaylist(val, false);
                    this.host.openPlaylistPreview(pl);
                }
                case NETEASE_ALBUM -> {
                    // Fixed: isAlbum = true (classic AddMusicScreen accidentally passed false)
                    NeteaseCloudPlaylist pl = new NeteaseCloudPlaylist(val, true);
                    this.host.openPlaylistPreview(pl);
                }
                case QQ_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new QQMusic(val), true, () -> {});
                    this.host.showToast("+ QQ " + val);
                }
                case KUGOU_SONG -> {
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new KuGouMusic(val, true), true, () -> {});
                    this.host.showToast("+ KuGou " + val);
                }
                case BILIBILI -> {
                    String pageText = this.pageInput != null ? this.pageInput.getValue().trim() : "";
                    Integer page = pageText.isEmpty() ? null : Integer.parseInt(pageText.replaceFirst("(?i)^p", ""));
                    if (page != null && page < 1) throw new IllegalArgumentException("Page must be >= 1");
                    MusicPlayerHandler.INSTANCE.addMusicHereAsync(new BilibiliMusic(val, page), true, () -> {});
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
        UiRect inner = bounds.inset(UiTheme.SPACE_MD);

        ui.drawText(Component.translatable("concerto.screen.manual_add"), inner.x(), inner.y() + 6, UiTheme.TEXT_PRIMARY, false);
        ui.fill(inner.x(), inner.y() + UiTheme.HEADER_HEIGHT - 1, inner.right(), inner.y() + UiTheme.HEADER_HEIGHT, UiTheme.DIVIDER);

        // Source selector grid (3 columns x 3 rows)
        int gridTop = inner.y() + UiTheme.HEADER_HEIGHT + 2;
        int cols = 3;
        int gap = 3;
        int cellW = (inner.w() - gap * (cols - 1)) / cols;
        int cellH = 19;
        ImportKind[] kinds = ImportKind.values();
        for (int i = 0; i < kinds.length; i++) {
            int r = i / cols;
            int c = i % cols;
            UiRect cell = new UiRect(inner.x() + c * (cellW + gap), gridTop + r * (cellH + gap), cellW, cellH);
            ImportKind k = kinds[i];
            boolean active = this.selectedKind == k;
            boolean hov = cell.contains(mouseX, mouseY);
            ui.fillPixelButton(cell, hov, active, true);
            String lbl = Component.translatable(k.labelKey).getString();
            ui.drawEllipsizedText(lbl, cell.x() + 6, cell.centerY() - 4, cell.w() - 12,
                    active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY), false);
            this.clicks.add(Pair.of(cell, () -> {
                this.selectedKind = k;
                if (this.mainInput != null) {
                    this.mainInput.setHint(Component.literal(k.placeholder));
                }
            }));
        }

        // Input card
        int cardY = gridTop + 3 * (cellH + gap) + UiTheme.SPACE_SM;
        int cardH = Math.min(50, Math.max(38, inner.bottom() - cardY));
        UiRect inputCard = new UiRect(inner.x(), cardY, inner.w(), cardH);
        ui.fillPixelPanel(inputCard, UiTheme.CARD_BG, UiTheme.BORDER, false);
        UiRect cardIn = inputCard.inset(UiTheme.SPACE_SM);

        ui.drawText(Component.translatable(this.selectedKind.labelKey), cardIn.x(), cardIn.y(), UiTheme.ACCENT_CYAN, false);

        boolean isBili = this.selectedKind == ImportKind.BILIBILI;
        int inputY = cardIn.y() + 13;
        int addW = 64;
        int pageW = isBili ? 46 : 0;
        int mainW = Math.max(80, cardIn.w() - addW - (isBili ? pageW + 8 : 4));

        if (this.mainInput != null) {
            this.mainInput.visible = true;
            this.mainInput.active = true;
            this.mainInput.setPosition(cardIn.x(), inputY);
            this.mainInput.setWidth(mainW);
            this.mainInput.setHint(Component.literal(this.selectedKind.placeholder));
        }
        if (this.pageInput != null) {
            this.pageInput.visible = isBili;
            this.pageInput.active = isBili;
            if (isBili) {
                this.pageInput.setPosition(cardIn.x() + mainW + 4, inputY);
                this.pageInput.setWidth(pageW);
            }
        }

        boolean canModify = PlayerPermissions.canModifyMusicList();
        UiRect addBtn = new UiRect(cardIn.right() - addW, inputY, addW, 20);
        boolean addHov = canModify && addBtn.contains(mouseX, mouseY);
        ui.fillPixelButton(addBtn, addHov, true, canModify);
        ui.drawCenteredText(Component.translatable("concerto.screen.add"), addBtn.centerX(), addBtn.centerY() - 4,
                canModify ? UiTheme.ACCENT_CYAN : UiTheme.TEXT_MUTED, false);
        if (canModify) this.clicks.add(Pair.of(addBtn, this::submit));

        // Drag-and-drop dropzone banner (only render if enough space remains inside inner bounds)
        int dropY = inputCard.bottom() + UiTheme.SPACE_SM;
        int dropH = inner.bottom() - dropY;
        if (dropH >= 16) {
            UiRect dropRect = new UiRect(inner.x(), dropY, inner.w(), dropH);
            ui.fillPixelPanel(dropRect, UiTheme.PANEL_BG, UiTheme.DIVIDER, false);
            ui.drawCenteredText(Component.translatable("concerto.preview.drop_zone"),
                    dropRect.centerX(), dropRect.centerY() - 4, UiTheme.TEXT_MUTED, false);
        }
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && ((this.mainInput != null && this.mainInput.isFocused())
                || (this.pageInput != null && this.pageInput.isFocused()))) {
            this.submit();
            return true;
        }
        return false;
    }
}
