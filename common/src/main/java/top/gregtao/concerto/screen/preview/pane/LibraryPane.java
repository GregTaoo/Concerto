package top.gregtao.concerto.screen.preview.pane;

import com.google.gson.JsonElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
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
import top.gregtao.concerto.screen.preview.ConcertoWorkspaceScreen.OnlineSource;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Unified Music Library & Online Platforms pane:
 * - Local | Netease | QQ | KuGou segmented tabs
 * - Sub-views: Search | My Playlists | Inline Playlist Detail (with <- Back breadcrumb)
 * - Netease Daily Recommendation & KuGou Lite Daily VIP right inside the pane
 * - Inline LoginModal trigger + Logout button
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

    // Inline Playlist Preview state (when non-null, replaces main list with breadcrumb <- Back)
    private Playlist previewPlaylist = null;
    private final List<Music> previewTracks = new ArrayList<>();
    private volatile boolean loading = false;
    private double scroll = 0;
    private int selectedIndex = -1;

    private EditBox searchBox;
    private UiRect viewport = new UiRect(0, 0, 0, 0);

    public LibraryPane(WorkspaceHost host) {
        this.host = host;
    }

    public void openPlaylistInline(Playlist playlist) {
        this.previewPlaylist = playlist;
        this.previewTracks.clear();
        this.scroll = 0;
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
        this.searchBox = new EditBox(Minecraft.getInstance().font, 0, 0, 140, 18,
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
        this.scroll = 0;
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
        this.scroll = 0;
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
        UiRect inner = bounds.inset(UiTheme.SPACE_MD);

        if (this.previewPlaylist != null) {
            this.renderPlaylistPreview(ui, inner, mouseX, mouseY);
            return;
        }

        // Row 1: Platform segmented tabs + Account pill
        int y = inner.y();
        int x = inner.x();
        for (OnlineSource src : OnlineSource.values()) {
            String lbl = Component.translatable(src.labelKey).getString();
            int w = Math.max(44, ui.fontWidth(lbl) + 12);
            this.btn(ui, new UiRect(x, y, w, 18), lbl, mouseX, mouseY, this.source == src, true, () -> this.switchSource(src));
            x += w + 4;
        }

        if (this.source != OnlineSource.LOCAL) {
            int rx = inner.right();
            boolean loggedIn = this.isLoggedIn();
            if (loggedIn) {
                UiRect logoutBtn = new UiRect(rx - 44, y, 44, 18);
                this.btn(ui, logoutBtn, Component.translatable("concerto.screen.logout").getString(), mouseX, mouseY, false, true, () -> {
                    ConcertoRunner.run(() -> {
                        switch (this.source) {
                            case NETEASE -> NeteaseCloudApiClient.LOCAL_USER.logout();
                            case QQ -> QQMusicApiClient.LOCAL_USER.logout();
                            case KUGOU -> KuGouMusicApiClient.LOCAL_USER.logout();
                            default -> {}
                        }
                    });
                    this.host.showToast(Component.translatable("concerto.screen.logout").getString());
                });
                rx = logoutBtn.x() - 4;
            }
            String accLbl = loggedIn
                    ? "● " + (this.accountName() != null && !this.accountName().isEmpty() ? this.accountName() : "User")
                    : Component.translatable("concerto.screen.login").getString();
            int accW = Math.min(96, Math.max(46, ui.fontWidth(accLbl) + 12));
            this.btn(ui, new UiRect(rx - accW, y, accW, 18), accLbl, mouseX, mouseY, loggedIn, true,
                    () -> this.host.openLoginModal(this.source, () -> {
                        if (this.subMode == SubMode.MY_PLAYLISTS) this.loadUserPlaylists();
                    }));
        }

        // Row 2: Sub-mode & Platform actions
        int row2Y = y + 23;
        int listTop = row2Y;
        if (this.source != OnlineSource.LOCAL) {
            int sx = inner.x();
            int modeW = 58;
            this.btn(ui, new UiRect(sx, row2Y, modeW, 18), Component.translatable("concerto.screen.search").getString(),
                    mouseX, mouseY, this.subMode == SubMode.SEARCH, true, () -> {
                        this.subMode = SubMode.SEARCH;
                        this.page = 0;
                        this.items.clear();
                    });
            sx += modeW + 4;
            this.btn(ui, new UiRect(sx, row2Y, 68, 18), Component.translatable("concerto.preview.my_playlists").getString(),
                    mouseX, mouseY, this.subMode == SubMode.MY_PLAYLISTS, true, () -> {
                        this.subMode = SubMode.MY_PLAYLISTS;
                        this.page = 0;
                        this.loadUserPlaylists();
                    });
            sx += 72;

            if (this.source == OnlineSource.NETEASE && this.isLoggedIn()) {
                String dailyLbl = Component.translatable("concerto.screen.daily_recommendation").getString();
                int dw = Math.min(82, ui.fontWidth(dailyLbl) + 12);
                this.btn(ui, new UiRect(sx, row2Y, dw, 18), dailyLbl, mouseX, mouseY, false, true, () -> {
                    this.loading = true;
                    ConcertoRunner.run(() -> {
                        FixedPlaylist fp = NeteaseCloudApiClient.INSTANCE.getDailyRecommendation();
                        Minecraft.getInstance().execute(() -> {
                            this.loading = false;
                            if (fp != null) this.openPlaylistInline(fp);
                            else this.host.showToast(Component.translatable("concerto.fail").getString());
                        });
                    });
                });
            } else if (this.source == OnlineSource.KUGOU && ClientConfig.INSTANCE.options.kuGouMusicLite && this.isLoggedIn()) {
                String vipLbl = Component.translatable("concerto.screen.daily_vip").getString();
                int vw = Math.min(82, ui.fontWidth(vipLbl) + 12);
                this.btn(ui, new UiRect(sx, row2Y, vw, 18), vipLbl, mouseX, mouseY, false, true, () ->
                        ConcertoRunner.run(() -> {
                            String res = KuGouMusicApiClient.INSTANCE.receiveVip()
                                    .map(o -> o.get("error_code")).map(JsonElement::getAsInt)
                                    .map(c -> c == 0 ? "success" : (c == 131001 ? "duplicate" : "failed")).orElse("failed");
                            this.host.showToast(Component.translatable("concerto.screen.daily_vip." + res).getString());
                        }));
            }

            // Pagination on right of Row 2
            UiRect nextBtn = new UiRect(inner.right() - 18, row2Y, 18, 18);
            UiRect prevBtn = new UiRect(nextBtn.x() - 20, row2Y, 18, 18);
            this.btn(ui, prevBtn, "<", mouseX, mouseY, false, this.page > 0, () -> {
                if (this.page > 0) {
                    this.page--;
                    if (this.subMode == SubMode.SEARCH) this.triggerSearch();
                    else this.loadUserPlaylists();
                }
            });
            this.btn(ui, nextBtn, ">", mouseX, mouseY, false, true, () -> {
                this.page++;
                if (this.subMode == SubMode.SEARCH) this.triggerSearch();
                else this.loadUserPlaylists();
            });
            ui.drawRightText("P" + (this.page + 1), prevBtn.x() - 4, row2Y + 5, UiTheme.TEXT_MUTED, false);

            listTop = row2Y + 23;
        }

        // Row 3: Search bar (only in SEARCH mode for online platforms)
        boolean showSearch = this.source != OnlineSource.LOCAL && this.subMode == SubMode.SEARCH;
        if (this.searchBox != null) {
            this.searchBox.visible = showSearch;
            this.searchBox.active = showSearch;
        }
        if (showSearch) {
            UiRect goBtn = new UiRect(inner.right() - 44, listTop, 44, 18);
            UiRect typeBtn = new UiRect(goBtn.x() - 56, listTop, 52, 18);
            this.btn(ui, typeBtn, this.searchType.getName(), mouseX, mouseY, false, true, () -> {
                SearchType[] vals = SearchType.values();
                this.searchType = vals[(this.searchType.ordinal() + 1) % vals.length];
                this.page = 0;
                this.triggerSearch();
            });
            this.btn(ui, goBtn, Component.translatable("concerto.screen.search").getString(), mouseX, mouseY, true, true, () -> {
                this.page = 0;
                this.triggerSearch();
            });
            if (this.searchBox != null) {
                this.searchBox.setPosition(inner.x(), listTop);
                this.searchBox.setWidth(Math.max(60, typeBtn.x() - inner.x() - 4));
            }
            listTop += 23;
        }

        // Results list
        UiRect listRect = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));
        ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = listRect.inset(3);
        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = this.items.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

        ui.enableScissor(this.viewport);
        if (this.loading) {
            ui.drawCenteredText(Component.translatable("concerto.loading"),
                    this.viewport.centerX(), this.viewport.centerY() - 4, UiTheme.ACCENT_CYAN, false);
        } else if (this.items.isEmpty()) {
            String hint = this.subMode == SubMode.MY_PLAYLISTS && !this.isLoggedIn()
                    ? Component.translatable("concerto.screen.login").getString()
                    : Component.translatable("concerto.preview.search_hint").getString();
            ui.drawCenteredText(hint, this.viewport.centerX(), this.viewport.centerY() - 4, UiTheme.TEXT_MUTED, false);
        } else {
            for (int i = 0; i < this.items.size(); i++) {
                int ry = this.viewport.y() + i * rowH - (int) this.scroll;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                WithMetaData item = this.items.get(i);
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov || i == this.selectedIndex) {
                    ui.fill(row, i == this.selectedIndex ? UiTheme.CARD_ACTIVE : UiTheme.CARD_HOVER);
                }

                String title = item.getMeta() != null ? item.getMeta().title() : "...";
                String author = item.getMeta() != null ? item.getMeta().author() : "";
                int textW = Math.max(40, row.w() - 78);
                ui.drawEllipsizedText(title, row.x() + 8, row.y() + 3, textW, UiTheme.TEXT_PRIMARY, false);
                ui.drawEllipsizedText(author, row.x() + 8, row.y() + 13, textW, UiTheme.TEXT_MUTED, false);

                if (hov || i == this.selectedIndex) {
                    this.miniIcon(ui, new UiRect(row.right() - 62, row.y() + 3, 18, 16), "▶", mouseX, mouseY, UiTheme.ACCENT_MINT,
                            () -> this.playItem(item));
                    this.miniIcon(ui, new UiRect(row.right() - 42, row.y() + 3, 18, 16), "+", mouseX, mouseY, UiTheme.ACCENT_CYAN,
                            () -> this.addItem(item));
                    this.miniIcon(ui, new UiRect(row.right() - 22, row.y() + 3, 18, 16), "i", mouseX, mouseY, UiTheme.TEXT_SECONDARY,
                            () -> this.inspectItem(item));
                }

                int idx = i;
                this.clicks.add(Pair.of(row, () -> this.selectedIndex = idx));
            }
        }
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);
    }

    private void renderPlaylistPreview(UiGraphics ui, UiRect inner, int mouseX, int mouseY) {
        // Header with <- Back breadcrumb + title + Play All / Add All / Save Local
        int y = inner.y();
        UiRect backBtn = new UiRect(inner.x(), y, 48, 18);
        this.btn(ui, backBtn, "← " + Component.translatable("concerto.preview.back").getString(), mouseX, mouseY, false, true, () -> {
            this.previewPlaylist = null;
            this.scroll = 0;
        });

        UiRect saveBtn = new UiRect(inner.right() - 56, y, 56, 18);
        this.btn(ui, saveBtn, Component.translatable("concerto.screen.save").getString(), mouseX, mouseY, false, true, () -> {
            ConcertoRunner.run(() -> {
                boolean ok = PresetPlaylistsConfig.saveToLocalPlaylists(this.previewPlaylist);
                this.host.showToast(Component.translatable(ok ? "concerto.success" : "concerto.fail").getString());
            });
        });
        UiRect addAllBtn = new UiRect(saveBtn.x() - 60, y, 56, 18);
        this.btn(ui, addAllBtn, "+ " + Component.translatable("concerto.screen.add").getString(), mouseX, mouseY, false, true, () -> {
            MusicPlayerHandler.INSTANCE.addMusicAsync(this.previewPlaylist::getList, false);
            this.host.showToast("+ " + this.previewPlaylist.getMeta().title());
        });

        String plTitle = this.previewPlaylist.getMeta() != null ? this.previewPlaylist.getMeta().title() : "";
        int tw = Math.max(40, addAllBtn.x() - backBtn.right() - 12);
        ui.drawEllipsizedText(plTitle, backBtn.right() + 6, y + 5, tw, UiTheme.ACCENT_CYAN, false);

        // Local filter EditBox
        int filterY = y + 23;
        if (this.searchBox != null) {
            this.searchBox.visible = true;
            this.searchBox.active = true;
            this.searchBox.setPosition(inner.x(), filterY);
            this.searchBox.setWidth(inner.w());
        }
        String filter = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<Music> shown = new ArrayList<>();
        for (Music m : this.previewTracks) {
            MusicMetaData meta = m.getMeta();
            if (filter.isEmpty() || meta.title().toLowerCase(Locale.ROOT).contains(filter)
                    || meta.author().toLowerCase(Locale.ROOT).contains(filter)) {
                shown.add(m);
            }
        }

        int listTop = filterY + 23;
        UiRect listRect = new UiRect(inner.x(), listTop, inner.w(), Math.max(20, inner.bottom() - listTop));
        ui.fillPixelPanel(listRect, UiTheme.CARD_BG, UiTheme.BORDER, false);
        this.viewport = listRect.inset(3);

        int rowH = UiTheme.ROW_HEIGHT;
        int contentH = shown.size() * rowH;
        this.scroll = Math.max(0, Math.min(Math.max(0, contentH - this.viewport.h()), this.scroll));

        ui.enableScissor(this.viewport);
        if (this.loading) {
            ui.drawCenteredText(Component.translatable("concerto.loading"),
                    this.viewport.centerX(), this.viewport.centerY() - 4, UiTheme.ACCENT_CYAN, false);
        } else {
            for (int i = 0; i < shown.size(); i++) {
                int ry = this.viewport.y() + i * rowH - (int) this.scroll;
                if (ry + rowH < this.viewport.y() || ry > this.viewport.bottom()) continue;

                Music m = shown.get(i);
                MusicMetaData meta = m.getMeta();
                UiRect row = new UiRect(this.viewport.x(), ry, this.viewport.w() - 6, rowH - 2);
                boolean hov = this.viewport.contains(mouseX, mouseY) && row.contains(mouseX, mouseY);
                if (hov) ui.fill(row, UiTheme.CARD_HOVER);

                ui.drawText(String.valueOf(i + 1), row.x() + 6, row.y() + 7, UiTheme.TEXT_MUTED, false);
                int textW = Math.max(40, row.w() - 94);
                ui.drawEllipsizedText(meta.title(), row.x() + 24, row.y() + 3, textW, UiTheme.TEXT_PRIMARY, false);
                ui.drawEllipsizedText(meta.author(), row.x() + 24, row.y() + 13, textW, UiTheme.TEXT_MUTED, false);

                if (hov) {
                    this.miniIcon(ui, new UiRect(row.right() - 62, row.y() + 3, 18, 16), "▶", mouseX, mouseY, UiTheme.ACCENT_MINT,
                            () -> this.playItem(m));
                    this.miniIcon(ui, new UiRect(row.right() - 42, row.y() + 3, 18, 16), "+", mouseX, mouseY, UiTheme.ACCENT_CYAN,
                            () -> this.addItem(m));
                    this.miniIcon(ui, new UiRect(row.right() - 22, row.y() + 3, 18, 16), "i", mouseX, mouseY, UiTheme.TEXT_SECONDARY,
                            () -> this.host.openTrackInfo(m));
                }
            }
        }
        ui.disableScissor();
        ui.drawScrollbar(this.viewport, contentH, this.scroll);
    }

    private void playItem(WithMetaData item) {
        if (item instanceof Music music) {
            if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) {
                ServerMusicAgentManager.clientAddMusic(music);
            } else {
                MusicPlayerHandler.INSTANCE.addMusicHereAsync(music, true);
            }
            this.host.showToast("▶ " + music.getMeta().title());
        } else if (item instanceof Playlist playlist) {
            this.openPlaylistInline(playlist);
        }
    }

    private void addItem(WithMetaData item) {
        if (item instanceof Music music) {
            MusicPlayerHandler.INSTANCE.addMusicAsync(music, false);
            this.host.showToast("+ " + music.getMeta().title());
        } else if (item instanceof Playlist playlist) {
            MusicPlayerHandler.INSTANCE.addMusicAsync(playlist::getList, false);
            this.host.showToast("+ " + playlist.getMeta().title());
        }
    }

    private void inspectItem(WithMetaData item) {
        if (item instanceof Music music) {
            this.host.openTrackInfo(music);
        } else if (item instanceof Playlist playlist) {
            this.openPlaylistInline(playlist);
        }
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawEllipsizedText(label, r.x() + Math.max(2, (r.w() - ui.fontWidth(label)) / 2), r.centerY() - 4, r.w() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    private void miniIcon(UiGraphics ui, UiRect r, String icon, int mx, int my, int hoverCol, Runnable onClick) {
        boolean hov = r.contains(mx, my);
        if (hov) ui.fill(r, UiTheme.PANEL_BG);
        ui.drawCenteredText(icon, r.centerX(), r.y() + 4, hov ? hoverCol : UiTheme.TEXT_SECONDARY, false);
        this.clicks.add(Pair.of(r, onClick));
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

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && this.previewPlaylist != null) {
            this.previewPlaylist = null;
            this.scroll = 0;
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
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
