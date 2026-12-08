package top.gregtao.concerto.screen.modern.pane;

import com.google.gson.JsonElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.api.WithMetaData;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.config.PresetPlaylistsConfig;
import top.gregtao.concerto.core.enums.SearchType;
import top.gregtao.concerto.core.http.kugou.KuGouMusicApiClient;
import top.gregtao.concerto.core.http.netease.NeteaseCloudApiClient;
import top.gregtao.concerto.core.http.qq.QQMusicApiClient;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.list.FixedPlaylist;
import top.gregtao.concerto.core.music.list.Playlist;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.player.MusicPlayerHandler;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.room.ServerMusicAgentManager;
import top.gregtao.concerto.screen.modern.ConcertoWorkspaceScreen.OnlineSource;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Minimal, Minecraft-natural Music Library & Online Platforms pane.
 */
public class LibraryPane implements WorkspacePane {

    private enum SubMode { SEARCH, MY_PLAYLISTS }

    private static OnlineSource LAST_SOURCE = OnlineSource.NETEASE;

    private final WorkspaceHost host;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();
    private final List<WithMetaData> items = new ArrayList<>();

    private OnlineSource source = LAST_SOURCE;
    private SubMode subMode = SubMode.SEARCH;
    private SearchType searchType = SearchType.MUSIC;
    private int page = 0;

    private Playlist previewPlaylist = null;
    private final List<Music> previewTracks = new ArrayList<>();
    private volatile boolean loading = false;
    private final UiScrollbar scrollbar = new UiScrollbar();
    private int selectedIndex = -1;
    private int lastClickedIndex = -1;
    private long lastClickTime = 0;

    private EditBox searchBox;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    public LibraryPane(WorkspaceHost host) {
        this.host = host;
    }

    public void openPlaylistInline(Playlist playlist) {
        this.previewPlaylist = playlist;
        this.previewTracks.clear();
        this.scrollbar.reset();
        this.selectedIndex = -1;
        this.loading = true;
        if (this.searchBox != null) this.searchBox.setValue("");
        playlist.load(() -> Minecraft.getInstance().execute(() -> {
            this.previewTracks.clear();
            this.previewTracks.addAll(playlist.getList());
            this.loading = false;
        }));
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        String prev = this.searchBox != null ? this.searchBox.getValue() : "";
        this.searchBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 12,
                Component.translatable("concerto.screen.search"));
        this.searchBox.setMaxLength(128);
        this.searchBox.setValue(prev);
        host.registerEditBox(this.searchBox);
        if (this.previewPlaylist == null && this.items.isEmpty()) {
            if (this.source == OnlineSource.LOCAL) {
                this.loadLocalPlaylists();
            } else if (this.subMode == SubMode.MY_PLAYLISTS && this.isLoggedIn()) {
                this.loadUserPlaylists();
            }
        }
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.searchBox != null) {
            host.removeEditBox(this.searchBox);
            this.searchBox = null;
        }
    }

    private boolean isLoggedIn() {
        return switch (this.source) {
            case NETEASE -> NeteaseCloudApiClient.LOCAL_USER.loggedIn;
            case QQ -> QQMusicApiClient.LOCAL_USER.loggedIn;
            case KUGOU -> KuGouMusicApiClient.LOCAL_USER.isLoggedIn();
            default -> false;
        };
    }

    private String accountName() {
        return switch (this.source) {
            case NETEASE -> NeteaseCloudApiClient.LOCAL_USER.nickname;
            case QQ -> QQMusicApiClient.LOCAL_USER.nickname;
            case KUGOU -> KuGouMusicApiClient.LOCAL_USER.getUserName();
            default -> "";
        };
    }

    private void switchSource(OnlineSource src) {
        this.source = src;
        LAST_SOURCE = src;
        this.previewPlaylist = null;
        this.page = 0;
        this.scrollbar.reset();
        this.selectedIndex = -1;
        this.items.clear();
        if (src == OnlineSource.LOCAL) {
            this.loadLocalPlaylists();
        } else if (this.subMode == SubMode.MY_PLAYLISTS) {
            if (this.isLoggedIn()) this.loadUserPlaylists();
        } else if (this.searchBox != null && !this.searchBox.getValue().isBlank()) {
            this.triggerSearch();
        }
    }

    private void loadLocalPlaylists() {
        this.loading = true;
        ConcertoRunner.run(() -> {
            PresetPlaylistsConfig.LOCAL_PLAYLISTS.read();
            List<Playlist> list = PresetPlaylistsConfig.LOCAL_PLAYLISTS.getRadios();
            Minecraft.getInstance().execute(() -> {
                this.items.clear();
                this.items.addAll(list);
                this.loading = false;
            });
        });
    }

    private void loadUserPlaylists() {
        if (!this.isLoggedIn()) {
            this.items.clear();
            return;
        }
        this.loading = true;
        OnlineSource src = this.source;
        int p = this.page;
        ConcertoRunner.run(() -> {
            List<WithMetaData> fetched = new ArrayList<>();
            try {
                switch (src) {
                    case NETEASE -> fetched.addAll(NeteaseCloudApiClient.LOCAL_USER.getUserPlaylists(p));
                    case QQ -> fetched.addAll(QQMusicApiClient.LOCAL_USER.getUserPlaylists());
                    case KUGOU -> fetched.addAll(KuGouMusicApiClient.LOCAL_USER.getUserPlaylists(p + 1));
                    default -> {}
                }
            } catch (Exception e) {
                ConcertoClient.LOGGER.warn("Failed loading user playlists: {}", e.getMessage());
            }
            Minecraft.getInstance().execute(() -> {
                this.items.clear();
                this.items.addAll(fetched);
                this.loading = false;
            });
        });
    }

    private void triggerSearch() {
        if (this.source == OnlineSource.LOCAL || this.searchBox == null) return;
        String kw = this.searchBox.getValue().trim();
        if (kw.isEmpty()) return;
        this.loading = true;
        this.selectedIndex = -1;
        this.scrollbar.reset();
        OnlineSource src = this.source;
        SearchType type = this.searchType;
        int p = this.page;

        ConcertoRunner.run(() -> {
            List<WithMetaData> fetched = new ArrayList<>();
            try {
                switch (src) {
                    case NETEASE -> {
                        switch (type) {
                            case MUSIC -> fetched.addAll(NeteaseCloudApiClient.INSTANCE.searchMusic(kw, p));
                            case PLAYLIST -> fetched.addAll(NeteaseCloudApiClient.INSTANCE.searchPlaylist(kw, p));
                            case ALBUM -> fetched.addAll(NeteaseCloudApiClient.INSTANCE.searchAlbum(kw, p));
                        }
                    }
                    case QQ -> {
                        switch (type) {
                            case MUSIC -> fetched.addAll(QQMusicApiClient.INSTANCE.searchMusic(kw, p));
                            case PLAYLIST -> fetched.addAll(QQMusicApiClient.INSTANCE.searchPlaylist(kw, p));
                            case ALBUM -> fetched.addAll(QQMusicApiClient.INSTANCE.searchAlbum(kw, p));
                        }
                    }
                    case KUGOU -> {
                        int kgPage = p + 1;
                        switch (type) {
                            case MUSIC -> fetched.addAll(KuGouMusicApiClient.INSTANCE.searchMusic(kw, kgPage));
                            case PLAYLIST -> fetched.addAll(KuGouMusicApiClient.INSTANCE.searchPlaylist(kw, kgPage));
                            case ALBUM -> fetched.addAll(KuGouMusicApiClient.INSTANCE.searchAlbum(kw, kgPage));
                        }
                    }
                    default -> {}
                }
            } catch (Exception e) {
                ConcertoClient.LOGGER.warn("Preview search error: {}", e.getMessage());
            }
            Minecraft.getInstance().execute(() -> {
                this.items.clear();
                this.items.addAll(fetched);
                this.loading = false;
            });
        });
    }

    @Override
    public void render(UiGraphics ui, UiRect bounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        UiRect inner = bounds.inset(0, UiTheme.SPACE_MD);

        if (this.previewPlaylist != null) {
            this.renderPlaylistPreview(ui, inner, mouseX, mouseY);
            return;
        }

        // Row 1: Clean text-tab platform bar + right-aligned account control
        int y = inner.y();
        int x = inner.x();
        for (OnlineSource src : OnlineSource.values()) {
            String lbl = Component.translatable(src.labelKey).getString();
            int w = ui.fontWidth(lbl) + 12;
            UiRect tr = new UiRect(x, y, w, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(tr, lbl, this.source == src, tr.contains(mouseX, mouseY), true);
            this.clicks.add(Pair.of(tr, () -> this.switchSource(src)));
            x += w + 2;
        }

        if (this.source != OnlineSource.LOCAL) {
            int rx = inner.right();
            boolean loggedIn = this.isLoggedIn();
            if (loggedIn) {
                String outLbl = Component.translatable("concerto.screen.logout").getString();
                int outW = ui.fontWidth(outLbl) + 10;
                UiRect logoutBtn = new UiRect(rx - outW, y, outW, UiTheme.CONTROL_HEIGHT);
                boolean outHov = logoutBtn.contains(mouseX, mouseY);
                if (outHov) ui.fill(logoutBtn, UiTheme.SURFACE_HOVER);
                ui.drawCenteredEllipsizedText(outLbl, logoutBtn, outHov ? UiTheme.ACCENT_RED : UiTheme.TEXT_MUTED, false);
                this.clicks.add(Pair.of(logoutBtn, () -> {
                    ConcertoRunner.run(() -> {
                        switch (this.source) {
                            case NETEASE -> NeteaseCloudApiClient.LOCAL_USER.logout();
                            case QQ -> QQMusicApiClient.LOCAL_USER.logout();
                            case KUGOU -> KuGouMusicApiClient.LOCAL_USER.logout();
                            default -> {}
                        }
                    });
                    this.host.showToast(outLbl);
                }));
                rx = logoutBtn.x() - 4;
            }
            String accName = loggedIn
                    ? (this.accountName() != null && !this.accountName().isEmpty() ? this.accountName() : Component.translatable("concerto.screen.user").getString())
                    : Component.translatable("concerto.screen.go_login").getString();
            int dotSpace = loggedIn ? 10 : 0;
            int accW = Math.min(96, ui.fontWidth(accName) + 12 + dotSpace);
            UiRect accBtn = new UiRect(rx - accW, y, accW, UiTheme.CONTROL_HEIGHT);
            boolean accHov = accBtn.contains(mouseX, mouseY);
            if (accHov) ui.fill(accBtn, UiTheme.SURFACE_HOVER);
            if (loggedIn) {
                int dotY = accBtn.centerY() - 2;
                ui.fill(accBtn.x() + 5, dotY, accBtn.x() + 9, dotY + 4, UiTheme.ACCENT_GREEN);
                ui.drawEllipsizedText(accName, accBtn.x() + 13, ui.textCenterY(accBtn), accBtn.w() - 16,
                        accHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, false);
            } else {
                ui.drawButton(accBtn, accName, accHov, false, true);
            }
            this.clicks.add(Pair.of(accBtn, () -> this.host.openLoginModal(this.source, () -> {
                if (this.subMode == SubMode.MY_PLAYLISTS) this.loadUserPlaylists();
            })));
        }

        ui.fill(inner.x(), y + UiTheme.CONTROL_HEIGHT, inner.right(), y + UiTheme.CONTROL_HEIGHT + 1, UiTheme.HAIRLINE);

        int nextY = y + UiTheme.CONTROL_HEIGHT + 6;
        if (this.source != OnlineSource.LOCAL) {
            // Row 2: Sub-mode tabs + platform actions + right-aligned pagination (< 1 >)
            int sx = inner.x();
            String searchLbl = Component.translatable("concerto.screen.search").getString();
            int sw = ui.fontWidth(searchLbl) + 12;
            UiRect sr = new UiRect(sx, nextY, sw, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(sr, searchLbl, this.subMode == SubMode.SEARCH, sr.contains(mouseX, mouseY), true);
            this.clicks.add(Pair.of(sr, () -> {
                this.subMode = SubMode.SEARCH;
                this.page = 0;
                this.items.clear();
            }));
            sx += sw + 4;

            String myLbl = Component.translatable("concerto.modern.my_playlists").getString();
            int mw = ui.fontWidth(myLbl) + 12;
            UiRect mr = new UiRect(sx, nextY, mw, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(mr, myLbl, this.subMode == SubMode.MY_PLAYLISTS, mr.contains(mouseX, mouseY), true);
            this.clicks.add(Pair.of(mr, () -> {
                this.subMode = SubMode.MY_PLAYLISTS;
                this.page = 0;
                this.loadUserPlaylists();
            }));
            sx += mw + 4;

            if (this.source == OnlineSource.NETEASE && this.isLoggedIn()) {
                String dailyLbl = Component.translatable("concerto.screen.daily_recommendation").getString();
                int dw = ui.fontWidth(dailyLbl) + 12;
                UiRect dr = new UiRect(sx, nextY, dw, UiTheme.CONTROL_HEIGHT);
                boolean dh = dr.contains(mouseX, mouseY);
                if (dh) ui.fill(dr, UiTheme.SURFACE_HOVER);
                ui.drawCenteredEllipsizedText(dailyLbl, dr, dh ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, false);
                this.clicks.add(Pair.of(dr, () -> {
                    this.loading = true;
                    ConcertoRunner.run(() -> {
                        FixedPlaylist fp = NeteaseCloudApiClient.INSTANCE.getDailyRecommendation();
                        Minecraft.getInstance().execute(() -> {
                            this.loading = false;
                            if (fp != null) this.openPlaylistInline(fp);
                            else this.host.showToast(Component.translatable("concerto.fail").getString());
                        });
                    });
                }));
            } else if (this.source == OnlineSource.KUGOU && ClientConfig.INSTANCE.options.kuGouMusicLite && this.isLoggedIn()) {
                String vipLbl = Component.translatable("concerto.screen.daily_vip").getString();
                int vw = ui.fontWidth(vipLbl) + 12;
                UiRect vr = new UiRect(sx, nextY, vw, UiTheme.CONTROL_HEIGHT);
                boolean vh = vr.contains(mouseX, mouseY);
                if (vh) ui.fill(vr, UiTheme.SURFACE_HOVER);
                ui.drawCenteredEllipsizedText(vipLbl, vr, vh ? UiTheme.ACCENT_GOLD : UiTheme.TEXT_SECONDARY, false);
                this.clicks.add(Pair.of(vr, () -> ConcertoRunner.run(() -> {
                    String res = KuGouMusicApiClient.INSTANCE.receiveVip()
                            .map(o -> o.get("error_code")).map(JsonElement::getAsInt)
                            .map(c -> c == 0 ? "success" : (c == 131001 ? "duplicate" : "failed")).orElse("failed");
                    this.host.showToast(Component.translatable("concerto.screen.daily_vip." + res).getString());
                })));
            }

            // Right-aligned pagination: <  1  >
            UiRect nextBtn = new UiRect(inner.right() - 18, nextY, 18, UiTheme.CONTROL_HEIGHT);
            String pageStr = String.valueOf(this.page + 1);
            int pW = Math.max(18, ui.fontWidth(pageStr) + 8);
            UiRect pageRect = new UiRect(nextBtn.x() - pW, nextY, pW, UiTheme.CONTROL_HEIGHT);
            UiRect prevBtn = new UiRect(pageRect.x() - 18, nextY, 18, UiTheme.CONTROL_HEIGHT);

            boolean prevEnabled = this.page > 0;
            boolean prevHov = prevEnabled && prevBtn.contains(mouseX, mouseY);
            if (prevHov) ui.fill(prevBtn, UiTheme.SURFACE_HOVER);
            UiIcons.drawChevronLeft(ui, prevBtn.centerX(), prevBtn.centerY(),
                    !prevEnabled ? UiTheme.TEXT_DISABLED : (prevHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
            if (prevEnabled) {
                this.clicks.add(Pair.of(prevBtn, () -> {
                    this.page--;
                    if (this.subMode == SubMode.SEARCH) this.triggerSearch();
                    else this.loadUserPlaylists();
                }));
            }

            ui.drawCenteredEllipsizedText(pageStr, pageRect, UiTheme.TEXT_MUTED, false);

            boolean nextHov = nextBtn.contains(mouseX, mouseY);
            if (nextHov) ui.fill(nextBtn, UiTheme.SURFACE_HOVER);
            UiIcons.drawChevronRight(ui, nextBtn.centerX(), nextBtn.centerY(),
                    nextHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY);
            this.clicks.add(Pair.of(nextBtn, () -> {
                this.page++;
                if (this.subMode == SubMode.SEARCH) this.triggerSearch();
                else this.loadUserPlaylists();
            }));

            nextY += UiTheme.CONTROL_HEIGHT + 6;
        }

        // Row 3: Unified 20px Search Bar (aligned edge-to-edge)
        boolean showSearch = this.source != OnlineSource.LOCAL && this.subMode == SubMode.SEARCH;
        if (!showSearch && this.searchBox != null) {
            this.searchBox.visible = false;
            this.searchBox.active = false;
        }
        if (showSearch) {
            String goLbl = Component.translatable("concerto.screen.search").getString();
            int goW = Math.max(46, ui.fontWidth(goLbl) + 14);
            UiRect goBtn = new UiRect(inner.right() - goW, nextY, goW, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(goBtn, goLbl, goBtn.contains(mouseX, mouseY), true, true);
            this.clicks.add(Pair.of(goBtn, () -> {
                this.page = 0;
                this.triggerSearch();
            }));

            String typeLbl = this.searchType.getName();
            int typeW = Math.max(46, ui.fontWidth(typeLbl) + 14);
            UiRect typeBtn = new UiRect(goBtn.x() - typeW - 4, nextY, typeW, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(typeBtn, typeLbl, typeBtn.contains(mouseX, mouseY), false, true);
            this.clicks.add(Pair.of(typeBtn, () -> {
                SearchType[] vals = SearchType.values();
                this.searchType = vals[(this.searchType.ordinal() + 1) % vals.length];
                this.page = 0;
                this.triggerSearch();
            }));

            UiRect inputRect = new UiRect(inner.x(), nextY, Math.max(60, typeBtn.x() - inner.x() - 4), UiTheme.CONTROL_HEIGHT);
            ui.drawInputBox(inputRect, this.searchBox, Component.translatable("concerto.modern.search_hint").getString());
            nextY += UiTheme.CONTROL_HEIGHT + 8;
        }

        // Open scrollable results list
        this.viewport = new UiRect(inner.x(), nextY, inner.w(), Math.max(20, inner.bottom() - nextY));
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = this.items.size() * rowH;
        this.scrollbar.updateBounds(this.viewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        ui.enableScissor(this.viewport);
        if (this.loading) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.loading").getString(),
                    this.viewport, UiTheme.TEXT_SECONDARY, false);
        } else if (this.items.isEmpty()) {
            String hint = this.source == OnlineSource.LOCAL
                    ? Component.translatable("concerto.modern.local_playlists_empty").getString()
                    : (this.subMode == SubMode.MY_PLAYLISTS && !this.isLoggedIn()
                            ? Component.translatable("concerto.screen.playlists.login_required").getString()
                            : Component.translatable("concerto.modern.search_hint").getString());
            ui.drawCenteredEllipsizedText(hint, this.viewport, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < this.items.size(); i++) {
                int ry = this.viewport.y() + i * rowH - scrollPx;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                WithMetaData item = this.items.get(i);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov || i == this.selectedIndex) {
                    ui.fill(row, i == this.selectedIndex ? UiTheme.SURFACE_ACTIVE : UiTheme.SURFACE_HOVER);
                }
                ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

                // Register row click FIRST so hover icons added after take priority!
                // Single-click selects the row; double-click opens playlist / plays track.
                int idx = i;
                this.clicks.add(Pair.of(row, () -> {
                    long now = System.currentTimeMillis();
                    if (idx == this.lastClickedIndex && now - this.lastClickTime < 350L) {
                        this.playItem(item);
                    }
                    this.selectedIndex = idx;
                    this.lastClickedIndex = idx;
                    this.lastClickTime = now;
                }));

                String title = item.getMeta() != null ? item.getMeta().title() : "...";
                String author = item.getMeta() != null ? item.getMeta().author() : "";
                int textW = Math.max(40, row.w() - 72);
                ui.drawEllipsizedText(title, row.x() + 6, row.y() + 4, textW, UiTheme.TEXT_PRIMARY, false);
                ui.drawEllipsizedText(author, row.x() + 6, row.y() + 14, textW, UiTheme.TEXT_MUTED, false);

                if (hov || i == this.selectedIndex) {
                    int ay = row.centerY() - 9;
                    boolean canDeleteLocal = this.source == OnlineSource.LOCAL && item instanceof Playlist;
                    int rightBase = canDeleteLocal ? row.right() - 80 : row.right() - 60;
                    this.rowIcon(ui, new UiRect(rightBase, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_GREEN,
                            (g, cx, cy, col) -> UiIcons.drawPlay(g, cx, cy, col), () -> this.playItem(item));
                    this.rowIcon(ui, new UiRect(rightBase + 20, ay, 18, 18), mouseX, mouseY, UiTheme.TEXT_PRIMARY,
                            (g, cx, cy, col) -> UiIcons.drawPlus(g, cx, cy, col), () -> this.addItem(item));
                    this.rowIcon(ui, new UiRect(rightBase + 40, ay, 18, 18), mouseX, mouseY, UiTheme.TEXT_PRIMARY,
                            (g, cx, cy, col) -> UiIcons.drawInfo(g, cx, cy, col), () -> this.inspectItem(item));
                    if (canDeleteLocal) {
                        Playlist localPl = (Playlist) item;
                        this.rowIcon(ui, new UiRect(rightBase + 60, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_RED,
                                (g, cx, cy, col) -> UiIcons.drawTrash(g, cx, cy, col), () -> {
                                    String plName = localPl.getMeta() != null ? localPl.getMeta().title() : "";
                                    this.host.openConfirmModal(
                                            Component.translatable("concerto.modern.local_playlist.delete_title").getString(),
                                            Component.translatable("concerto.modern.local_playlist.delete_confirm", plName).getString(),
                                            () -> ConcertoRunner.run(() -> {
                                                boolean ok = PresetPlaylistsConfig.LOCAL_PLAYLISTS.deleteLocalPlaylist(localPl);
                                                Minecraft.getInstance().execute(() -> {
                                                    this.items.remove(localPl);
                                                    this.selectedIndex = -1;
                                                    this.host.showToast(Component.translatable(ok
                                                            ? "concerto.modern.local_playlist.deleted"
                                                            : "concerto.fail", plName).getString());
                                                });
                                            })
                                    );
                                });
                    }
                }
            }
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    private void renderPlaylistPreview(UiGraphics ui, UiRect inner, int mouseX, int mouseY) {
        int y = inner.y();
        String backLbl = Component.translatable("concerto.modern.back").getString();
        int backW = Math.max(44, ui.fontWidth(backLbl) + 16);
        UiRect backBtn = new UiRect(inner.x(), y, backW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(backBtn, backLbl, backBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(backBtn, () -> {
            this.previewPlaylist = null;
            this.scrollbar.reset();
        }));

        String saveLbl = Component.translatable("concerto.playlist.save_local").getString();
        int saveW = Math.max(58, ui.fontWidth(saveLbl) + 14);
        UiRect saveBtn = new UiRect(inner.right() - saveW, y, saveW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(saveBtn, saveLbl, saveBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(saveBtn, () -> ConcertoRunner.run(() -> {
            boolean ok = PresetPlaylistsConfig.saveToLocalPlaylists(this.previewPlaylist);
            this.host.showToast(Component.translatable(ok
                    ? "concerto.playlist.save_local.success"
                    : "concerto.playlist.save_local.fail").getString());
        })));

        String addLbl = "+ " + Component.translatable("concerto.screen.add").getString();
        int addW = Math.max(48, ui.fontWidth(addLbl) + 14);
        UiRect addAllBtn = new UiRect(saveBtn.x() - addW - 4, y, addW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(addAllBtn, addLbl, addAllBtn.contains(mouseX, mouseY), true, true);
        this.clicks.add(Pair.of(addAllBtn, () -> {
            MusicPlayerHandler.INSTANCE.addMusicAsync(this.previewPlaylist::getList, false);
            this.host.showToast(Component.translatable("concerto.modern.toast.added", this.previewPlaylist.getMeta().title()).getString());
        }));

        String plTitle = this.previewPlaylist.getMeta() != null ? this.previewPlaylist.getMeta().title() : "";
        int tw = Math.max(40, addAllBtn.x() - backBtn.right() - 12);
        ui.drawEllipsizedText(plTitle, backBtn.right() + 8, ui.textCenterY(backBtn), tw, UiTheme.TEXT_PRIMARY, true);

        int filterY = y + UiTheme.CONTROL_HEIGHT + 6;
        UiRect filterRect = new UiRect(inner.x(), filterY, inner.w(), UiTheme.CONTROL_HEIGHT);
        ui.drawInputBox(filterRect, this.searchBox, Component.translatable("concerto.screen.search").getString());

        String filter = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<Music> shown = new ArrayList<>();
        for (Music m : this.previewTracks) {
            MusicMetaData meta = m.getMeta();
            if (filter.isEmpty() || meta.title().toLowerCase(Locale.ROOT).contains(filter)
                    || meta.author().toLowerCase(Locale.ROOT).contains(filter)) {
                shown.add(m);
            }
        }

        int listTop = filterY + UiTheme.CONTROL_HEIGHT + 6;
        this.viewport = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));

        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = shown.size() * rowH;
        this.scrollbar.updateBounds(this.viewport, contentH);
        int scrollPx = this.scrollbar.scrollInt();

        ui.enableScissor(this.viewport);
        if (this.loading) {
            ui.drawCenteredEllipsizedText(Component.translatable("concerto.loading").getString(),
                    this.viewport, UiTheme.TEXT_SECONDARY, false);
        } else {
            for (int i = 0; i < shown.size(); i++) {
                int ry = this.viewport.y() + i * rowH - scrollPx;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                Music m = shown.get(i);
                MusicMetaData meta = m.getMeta();
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 10, rowH);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov) ui.fill(row, UiTheme.SURFACE_HOVER);
                ui.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), UiTheme.ROW_DIVIDER);

                int idx = i;
                this.clicks.add(Pair.of(row, () -> {
                    long now = System.currentTimeMillis();
                    if (idx == this.lastClickedIndex && now - this.lastClickTime < 350L) {
                        this.playItem(m);
                    }
                    this.lastClickedIndex = idx;
                    this.lastClickTime = now;
                }));

                int idxW = Math.max(22, ui.fontWidth(String.valueOf(shown.size())) + 6);
                UiRect idxBox = new UiRect(row.x() + 4, row.y(), idxW, row.h());
                ui.drawCenteredText(String.valueOf(i + 1), idxBox.centerX(), ui.textCenterY(idxBox), UiTheme.TEXT_MUTED, false);
                int textX = idxBox.right() + 4;
                int textW = Math.max(40, row.right() - textX - 68);
                ui.drawEllipsizedText(meta.title(), textX, row.y() + 4, textW, UiTheme.TEXT_PRIMARY, false);
                ui.drawEllipsizedText(meta.author(), textX, row.y() + 14, textW, UiTheme.TEXT_MUTED, false);

                if (hov) {
                    int ay = row.centerY() - 9;
                    this.rowIcon(ui, new UiRect(row.right() - 60, ay, 18, 18), mouseX, mouseY, UiTheme.ACCENT_GREEN,
                            (g, cx, cy, col) -> UiIcons.drawPlay(g, cx, cy, col), () -> this.playItem(m));
                    this.rowIcon(ui, new UiRect(row.right() - 40, ay, 18, 18), mouseX, mouseY, UiTheme.TEXT_PRIMARY,
                            (g, cx, cy, col) -> UiIcons.drawPlus(g, cx, cy, col), () -> this.addItem(m));
                    this.rowIcon(ui, new UiRect(row.right() - 20, ay, 18, 18), mouseX, mouseY, UiTheme.TEXT_PRIMARY,
                            (g, cx, cy, col) -> UiIcons.drawInfo(g, cx, cy, col), () -> this.host.openTrackInfo(m));
                }
            }
        }
        ui.disableScissor();
        this.scrollbar.render(ui, mouseX, mouseY);
    }

    private void playItem(WithMetaData item) {
        if (item instanceof Music music) {
            if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) {
                ServerMusicAgentManager.clientAddMusic(music);
            } else {
                MusicPlayerHandler.INSTANCE.addMusicHereAsync(music, true, () -> {
                    if (MusicPlayerHandler.INSTANCE.isPaused()) {
                        MusicPlayerHandler.INSTANCE.tryForcePause(false);
                    }
                });
            }
            this.host.showToast(Component.translatable("concerto.modern.toast.playing", music.getMeta().title()).getString());
        } else if (item instanceof Playlist playlist) {
            this.openPlaylistInline(playlist);
        }
    }

    private void addItem(WithMetaData item) {
        if (item instanceof Music music) {
            MusicPlayerHandler.INSTANCE.addMusicAsync(music, false);
            this.host.showToast(Component.translatable("concerto.modern.toast.added", music.getMeta().title()).getString());
        } else if (item instanceof Playlist playlist) {
            MusicPlayerHandler.INSTANCE.addMusicAsync(playlist::getList, false);
            this.host.showToast(Component.translatable("concerto.modern.toast.added", playlist.getMeta().title()).getString());
        }
    }

    private void inspectItem(WithMetaData item) {
        if (item instanceof Music music) {
            this.host.openTrackInfo(music);
        } else if (item instanceof Playlist playlist) {
            this.openPlaylistInline(playlist);
        }
    }

    @FunctionalInterface
    private interface IconPainter {
        void paint(UiGraphics ui, int cx, int cy, int color);
    }

    private void rowIcon(UiGraphics ui, UiRect r, int mx, int my, int hoverCol, IconPainter painter, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        if (hov) ui.fill(r, UiTheme.SURFACE_ACTIVE);
        painter.paint(ui, r.centerX(), r.centerY(), hov ? hoverCol : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(r, onClick));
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

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && this.previewPlaylist != null) {
            this.previewPlaylist = null;
            this.scrollbar.reset();
            return true;
        }
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
                && this.previewPlaylist == null
                && this.source != OnlineSource.LOCAL
                && this.subMode == SubMode.SEARCH
                && this.searchBox != null && this.searchBox.isFocused()) {
            this.page = 0;
            this.triggerSearch();
            return true;
        }
        return false;
    }
}
