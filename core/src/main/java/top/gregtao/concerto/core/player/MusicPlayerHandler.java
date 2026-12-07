package top.gregtao.concerto.core.player;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.ArtworkFactory;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.core.api.CacheableMusic;
import top.gregtao.concerto.core.api.LazyLoadable;
import top.gregtao.concerto.core.api.MusicJsonParsers;
import top.gregtao.concerto.core.config.ClientConfig;
import top.gregtao.concerto.core.enums.OrderType;
import top.gregtao.concerto.core.event.ConcertoEvents;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.music.meta.music.MusicMetaData;
import top.gregtao.concerto.core.music.meta.music.TimelessMusicMetaData;
import top.gregtao.concerto.core.network.SyncRecord;
import top.gregtao.concerto.core.room.MusicRoom;
import top.gregtao.concerto.core.util.ConcertoRunner;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public class MusicPlayerHandler {

    public static MusicPlayerHandler INSTANCE = new MusicPlayerHandler();

    private final SyncRecord<MusicPlayerState> localRecord;
    private boolean forcePaused = false;

    public MusicPlayerHandler() {
        this.localRecord = SyncRecord.createLocalRecord(new MusicPlayerState());
        this.registerSyncRecordListeners(this.localRecord);
    }

    public MusicPlayerHandler(ConcertoPlayerList musics, UUID currentIndex, OrderType orderType) {
        this(musics, currentIndex, orderType, List.of());
    }

    public MusicPlayerHandler(ConcertoPlayerList musics, UUID currentIndex, OrderType orderType,
                              List<UUID> playbackHistory) {
        loadInThreadPool(musics.snapshotMusics());

        MusicPlayerState state = new MusicPlayerState(musics, currentIndex, orderType, true, playbackHistory);
        this.localRecord = SyncRecord.createLocalRecord(state);
        this.registerSyncRecordListeners(this.localRecord);
    }

    public SyncRecord<MusicPlayerState> getState() {
        SyncRecord<MusicPlayerState> remote = Concerto.getCoreBridge().getCurrentPlayerState();
        return remote == null ? this.localRecord : remote;
    }

    public boolean isForcePaused() {
        return this.forcePaused;
    }

    // The synced state is authoritative and the engine's pause command is
    // idempotent, so no gating on the engine's momentary state: a pause that
    // arrives while a track is still loading must not be dropped.
    private void forcePause() {
        this.forcePaused = true;
        this.setPaused(true);
        MusicPlayer.INSTANCE.internalPause();
    }

    private void forceResume() {
        this.forcePaused = false;
        this.setPaused(false);
        MusicPlayer.INSTANCE.internalResume();
    }

    // Explicit user intent always lands on the synced state. The old version
    // had a dead branch: resuming while not force-paused (the cold-start
    // default, state.paused == true) was a complete no-op, so the very first
    // "play" click did nothing while the button still flipped to "pause".
    public void tryForcePause(boolean paused) {
        if (paused) {
            this.forcePause();
        } else {
            this.forceResume();
        }
    }

    private void registerSyncRecordListeners(SyncRecord<MusicPlayerState> record) {
        record.addListener(MusicPlayerState.MUSIC_LIST, (o, state, oldVal, newVal) -> {
            UUID current = state.currentIndex;
            ConcertoPlayerList list = state.musicList;

            UUID next = current;
            if (list.isEmpty()) {
                next = null;
            } else if (!list.contains(current)) {
                next = state.orderType == OrderType.REVERSED ? list.lastUuid() : list.firstUuid();
            }

            if (!Objects.equals(next, current)) {
                UUID finalNext = next;
                o.set((s) -> {
                    s.setCurrentIndex(finalNext, this.historyLimit());
                    return s;
                }, List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PLAYBACK_HISTORY));
            }

            ConcertoEvents.ON_MUSIC_LIST_UPDATE.emit();
        });

        record.addListener(MusicPlayerState.CURRENT_INDEX, (o, state, oldVal, newVal) -> {
            UUID current = state.currentIndex;
            if (current == null) {
                if (MusicPlayer.INSTANCE.started) {
                    MusicPlayer.INSTANCE.stop();
                }
                return;
            }

            if (!state.musicList.contains(current)) return;

            Music targetMusic = state.musicList.get(current);
            if (targetMusic == null) return;

            MusicPlayer.INSTANCE.internalPlayMusic(targetMusic);
        });

        record.addListener(MusicPlayerState.PAUSED, (o, state, oldVal, newVal) -> {
            if (INSTANCE != null && INSTANCE.forcePaused) {
                if (!state.paused) return; // a local force-pause overrides remote resumes
            }

            if (state.paused) {
                MusicPlayer.INSTANCE.internalPause();
            } else {
                MusicPlayer.INSTANCE.internalResume();
            }
        });

        record.addListener(MusicPlayerState.ORDER_TYPE, (o, state, oldVal, newVal) ->
                ConcertoEvents.ON_PLAYER_ORDER_UPDATE.emit(state.orderType));
    }

    public void clear() {
        this.getState().set(
                (state) -> new MusicPlayerState(),
                List.of(MusicPlayerState.MUSIC_LIST, MusicPlayerState.PAUSED, MusicPlayerState.ORDER_TYPE,
                        MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PLAYBACK_HISTORY)
        );
        this.writeConfig();
    }

    public boolean isPaused() {
        return this.isForcePaused() || this.getState().get().paused;
    }

    public void setPaused(boolean paused) {
        if (this.getState().get().paused != paused) {
            this.getState().set((state) -> {
                state.paused = paused;
                return state;
            }, List.of(MusicPlayerState.PAUSED));
        }
    }

    public boolean addMusic(Music music, boolean skip) {
        // Load outside the state lock: the render thread reads the state every frame
        if (!music.isLoaded()) music.load();
        this.getState().set((state) -> {
            UUID added = state.musicList.addLast(music);
            if (skip) state.setCurrentIndex(added, this.historyLimit());
            return state;
        }, skip ? List.of(MusicPlayerState.MUSIC_LIST, MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PLAYBACK_HISTORY) : List.of(MusicPlayerState.MUSIC_LIST));
        this.writeConfig();

        return true;
    }

    public void addMusicAsync(Music music, boolean skip, Runnable callback) {
        ConcertoRunner.run(() -> this.addMusic(music, skip), callback);
    }

    public void addMusicAsync(Music music, boolean skip) {
        ConcertoRunner.run(() -> this.addMusic(music, skip));
    }

    public boolean addMusic(List<Music> musics, boolean skip) {
        if (skip) this.forcePaused = false;
        // Loading metadata can take seconds for large folders. Doing it inside the
        // state lock froze the render thread, which reads the state every frame, so
        // list the tracks first (they show as loading) and fill them in afterwards.
        // The track that starts playing needs its metadata up front.
        if (skip && !musics.isEmpty() && !musics.get(0).isLoaded()) musics.get(0).load();
        this.getState().set((state) -> {
            List<UUID> ids = state.musicList.addAllLast(musics);
            if (skip && !ids.isEmpty()) state.setCurrentIndex(ids.get(0), this.historyLimit());
            return state;
        }, skip ? List.of(MusicPlayerState.MUSIC_LIST, MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PLAYBACK_HISTORY) : List.of(MusicPlayerState.MUSIC_LIST));
        this.writeConfig();
        loadInThreadPool(musics);
        this.writeConfig();

        return true;
    }

    public void addMusicAsync(List<Music> musics, boolean skip, Runnable callback) {
        ConcertoRunner.run(() -> this.addMusic(musics, skip), callback);
    }

    public void addMusicAsync(Supplier<List<Music>> musics, boolean skip, Runnable callback) {
        ConcertoRunner.run(() -> this.addMusic(musics.get(), skip), callback);
    }

    public void addMusicAsync(List<Music> musics, boolean skip) {
        ConcertoRunner.run(() -> this.addMusic(musics, skip));
    }

    public void addMusicAsync(Supplier<List<Music>> musics, boolean skip) {
        ConcertoRunner.run(() -> this.addMusic(musics.get(), skip));
    }

    public void addMusicHere(Music music, boolean skip) {
        if (!music.isLoaded()) music.load();
        if (skip) this.forcePaused = false;
        this.getState().set((state) -> {
            UUID inserted;
            if (state.currentIndex == null || !state.musicList.contains(state.currentIndex)) {
                inserted = state.musicList.addLast(music);
            } else {
                List<UUID> ids = state.musicList.addAfter(state.currentIndex, List.of(music));
                inserted = ids.isEmpty() ? state.musicList.addLast(music) : ids.get(0);
            }
            if (skip || state.currentIndex == null) {
                state.setCurrentIndex(inserted, this.historyLimit());
            }
            return state;
        }, skip ? List.of(MusicPlayerState.MUSIC_LIST, MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PLAYBACK_HISTORY) : List.of(MusicPlayerState.MUSIC_LIST));
        this.writeConfig();
    }

    public void addMusicHereAsync(Music music, boolean skip, Runnable callback) {
        ConcertoRunner.run(() -> this.addMusicHere(music, skip), callback);
    }

    public void addMusicHereAsync(Music music, boolean skip) {
        ConcertoRunner.run(() -> this.addMusicHere(music, skip));
    }

    public void start() {
        this.playNextAsync(0);
    }

    public void stop() {
        ConcertoRunner.run(() -> this.setCurrentIndex(null));
    }

    public void playNext(int forward) {
        MusicPlayerState currentState = this.getState().get();
        if (currentState.musicList.isEmpty()) {
            this.stop();
            return;
        }

        // Skipping means "I want to hear the next track": a lingering local
        // force-pause would silently re-pause it right after it loads while
        // the UI claims it's playing
        this.forcePaused = false;
        this.getState().set((state) -> {
            state.setCurrentIndex(this.getNextUuid(state, forward), this.historyLimit());
            state.paused = false;
            return state;
        }, List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PAUSED, MusicPlayerState.PLAYBACK_HISTORY));

        this.writeConfig();
    }

    public void playNextAsync(int forward) {
        ConcertoRunner.run(() -> this.playNext(forward));
    }

    /** Restores the local playlist after leaving a room without starting playback. */
    public void restoreLocalPlaybackPaused() {
        this.forcePaused = true;
        this.localRecord.set((state) -> {
            state.setCurrentIndex(this.getNextUuid(state, 0), this.historyLimit());
            state.paused = true;
            return state;
        }, List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PAUSED, MusicPlayerState.PLAYBACK_HISTORY));
    }

    public boolean canPlayPrevious() {
        return MusicRoom.clientGetState() != MusicRoom.ClientState.MUSIC_AGENT
                && this.getState().get().getPreviousIndex(this.historyLimit()) != null;
    }

    public void playPrevious() {
        if (MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT) return;
        if (this.getState().get().getPreviousIndex(this.historyLimit()) == null) return;

        this.forcePaused = false;
        this.getState().set((s) -> {
            if (s.popPreviousIndex(this.historyLimit()) == null) return s;
            s.paused = false;
            return s;
        }, List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PAUSED, MusicPlayerState.PLAYBACK_HISTORY));
        this.writeConfig();
    }

    public void playPreviousAsync() {
        ConcertoRunner.run(this::playPrevious);
    }

    public void remove(UUID uuid) {
        MusicPlayerState state = this.getState().get();
        if (uuid == null || !state.musicList.contains(uuid)) return;

        this.getState().set((s) -> {
                    UUID replacement = s.currentIndex;
                    if (Objects.equals(s.currentIndex, uuid)) {
                        replacement = pickReplacementAfterRemove(s, uuid);
                    }
                    s.removeFromPlaybackHistory(uuid);
                    s.musicList.remove(uuid);
                    s.setCurrentIndex(replacement, this.historyLimit());
                    return s;
                }, (s) ->
                        Objects.equals(s.currentIndex, uuid) ?
                                List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.MUSIC_LIST, MusicPlayerState.PLAYBACK_HISTORY) :
                                List.of(MusicPlayerState.MUSIC_LIST, MusicPlayerState.PLAYBACK_HISTORY)
        );
        this.writeConfig();
    }

    public boolean renameMusic(UUID uuid, String title) {
        String trimmedTitle = title == null ? "" : title.trim();
        if (trimmedTitle.isEmpty()) return false;

        AtomicBoolean renamed = new AtomicBoolean(false);
        this.getState().set((state) -> {
            Music music = state.musicList.get(uuid);
            if (music == null || !music.isMetaLoaded() || !(music.getMeta() instanceof TimelessMusicMetaData meta)) {
                return state;
            }
            meta.setTitle(trimmedTitle);
            renamed.set(true);
            return state;
        }, List.of(MusicPlayerState.MUSIC_LIST));
        if (renamed.get()) {
            MusicPlayer.INSTANCE.updateDisplayTexts();
            this.writeConfig();
        }
        return renamed.get();
    }

    public void removeAsync(UUID uuid, Runnable callback) {
        ConcertoRunner.run(() -> this.remove(uuid), callback);
    }

    public boolean moveMusic(UUID uuid, UUID beforeUuid) {
        if (!PlayerPermissions.canReorderMusicList()) return false;

        AtomicBoolean moved = new AtomicBoolean(false);
        this.getState().set(state -> {
            moved.set(state.musicList.moveBefore(uuid, beforeUuid));
            return state;
        }, List.of(MusicPlayerState.MUSIC_LIST));
        if (moved.get()) this.writeConfig();
        return moved.get();
    }

    private UUID getNextUuid(MusicPlayerState state, int forward) {
        if (state.musicList.isEmpty()) return null;

        UUID cur = state.currentIndex;
        if (cur == null || !state.musicList.contains(cur)) {
            cur = switch (state.orderType) {
                case LOOP, NORMAL -> state.musicList.firstUuid();
                case RANDOM -> state.musicList.randomUuid();
                case REVERSED -> state.musicList.lastUuid();
            };
            if (cur == null) return null;
        }

        if (forward == 0) return cur;

        return switch (state.orderType) {
            case LOOP -> cur;
            case RANDOM -> state.musicList.randomUuid();
            case NORMAL -> advanceCircular(state.musicList, cur, true, Math.abs(forward));
            case REVERSED -> advanceCircular(state.musicList, cur, false, Math.abs(forward));
        };
    }

    private int historyLimit() {
        return this.getState() == this.localRecord
                ? Math.max(25, ClientConfig.INSTANCE.options.playbackHistorySize) : 25;
    }

    private UUID advanceCircular(ConcertoPlayerList list, UUID start, boolean nextDir, int steps) {
        UUID cur = start;
        for (int i = 0; i < steps; i++) {
            UUID n = nextDir ? list.nextUuid(cur) : list.previousUuid(cur);
            if (n == null) {
                n = nextDir ? list.firstUuid() : list.lastUuid();
            }
            cur = n;
        }
        return cur;
    }

    private UUID pickReplacementAfterRemove(MusicPlayerState state, UUID removing) {
        UUID next = state.musicList.nextUuid(removing);
        UUID prev = state.musicList.previousUuid(removing);
        if (state.orderType == OrderType.REVERSED) {
            return prev != null ? prev : next;
        }
        return next != null ? next : prev;
    }

    public String[] getDisplayTexts() {
        return MusicPlayer.INSTANCE.getDisplayTexts();
    }

    public Music getCurrentMusic() {
        return MusicPlayer.INSTANCE.currentMusic;
    }

    public UUID getCurrentIndex() {
        return this.getState().get().currentIndex;
    }

    public ConcertoPlayerList getMusicList() {
        return this.getState().get().musicList;
    }

    public OrderType getOrderType() {
        return this.getState().get().orderType;
    }

    public boolean isEmpty() {
        return this.getState().get().musicList.isEmpty();
    }

    public void setOrderType(OrderType type) {
        this.getState().set((s) -> {
            s.orderType = type;
            return s;
        }, List.of(MusicPlayerState.ORDER_TYPE));
        this.writeConfig();
    }

    public void setCurrentIndex(UUID uuid) {
        if (uuid != null) this.forcePaused = false; // picking a track implies "play it"
        this.getState().set((state) -> {
            state.setCurrentIndex(uuid == null ? null : (state.musicList.contains(uuid) ? uuid : state.musicList.firstUuid()),
                    this.historyLimit());
            state.paused = false;
            return state;
        }, List.of(MusicPlayerState.CURRENT_INDEX, MusicPlayerState.PAUSED, MusicPlayerState.PLAYBACK_HISTORY));
    }

    public static void reloadConfig(Runnable callback) {
        ConcertoRunner.run(() ->
                MusicPlayerHandler.INSTANCE = MusicJsonParsers.fromRaw(Concerto.MUSIC_CONFIG.read()), callback);
    }

    public void writeConfig() {
        if (this.getState() == this.localRecord) {
            Concerto.MUSIC_CONFIG.write(MusicJsonParsers.toRaw(this));
        }
    }

    private static final Pattern ILLEGAL_CHARS = Pattern.compile("[\\\\/:*?\"<>|]");

    public static String filenameFilter(String str) {
        return ILLEGAL_CHARS.matcher(str).replaceAll(" ");
    }

    public static <T extends LazyLoadable> void loadInThreadPool(List<T> objects) {
        if (objects.isEmpty()) return;
        ExecutorService service = Executors.newFixedThreadPool(Math.min(objects.size(), 32),
                ConcertoRunner.daemonThreadFactory("Concerto-Lazy-Loader"));
        objects.forEach(obj -> {
            if (!obj.isLoaded()) service.submit(() -> obj.load());
        });
        service.shutdown();
        boolean finished = false;
        try {
            finished = service.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!finished) {
            service.shutdownNow(); // don't leave stuck loads running (and their threads alive) forever
        }
    }

    public static void downloadMusics(List<Music> musics) {
        downloadMusics(musics, null);
    }

    /** onComplete receives (succeeded, failed) counts once every download finished. */
    public static void downloadMusics(List<Music> musics, BiConsumer<Integer, Integer> onComplete) {
        ConcertoRunner.run(() -> {
            AtomicInteger succeeded = new AtomicInteger(), failed = new AtomicInteger();
            File folder = new File("Concerto/Downloads");
            if (!folder.exists() || !folder.isDirectory()) {
                if (folder.mkdirs()) {
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                } else {
                    if (onComplete != null) onComplete.accept(0, musics.size());
                    return;
                }
            }
            ExecutorService service = Executors.newFixedThreadPool(16,
                    ConcertoRunner.daemonThreadFactory("Concerto-Downloader"));
            musics.forEach(music -> {
                if (music instanceof CacheableMusic cacheableMusic) {
                    service.submit(() -> {
                        MusicMetaData metaData = music.getMeta();
                        String filename = filenameFilter(metaData.title() + " - " + metaData.author() + " - " + metaData.getSource());
                        File file = folder.toPath().resolve(filename + "." + cacheableMusic.getSuffix()).toFile();
                        File lrcFile = folder.toPath().resolve(filename + ".lrc").toFile();
                        try {
                            if (!file.exists()) {
                                if (file.createNewFile()) {
                                    try (FileOutputStream stream = new FileOutputStream(file)) {
                                        stream.write(music.getMusicSource().readAllBytes());
                                    }
                                }
                                Concerto.getLogger().info("Downloaded: {}", filename);
                            }
                            String lyrics = music.getLyrics().getFirst().toString();
                            try {
                                AudioFile audioFile = AudioFileIO.read(file);
                                Tag tag = audioFile.getTagOrCreateAndSetDefault();
                                tag.setField(FieldKey.TITLE, metaData.title());
                                tag.setField(FieldKey.ARTISTS, metaData.author());
                                tag.setField(FieldKey.LYRICS, lyrics);
                                if (!metaData.headPictureUrl().isEmpty()) {
                                    tag.setField(ArtworkFactory.createLinkedArtworkFromURL(metaData.headPictureUrl()));
                                }
                                audioFile.commit();
                            } catch (Exception e) {
                                Concerto.getLogger().warn("Cannot write tags into file: {}", file);
                            }
                            if (!lrcFile.exists()) {
                                if (lrcFile.createNewFile()) {
                                    try (FileOutputStream stream = new FileOutputStream(lrcFile)) {
                                        stream.write(lyrics.getBytes(StandardCharsets.UTF_8));
                                    }
                                }
                                Concerto.getLogger().info("Downloaded LRC: {}", filename);
                            }
                            succeeded.incrementAndGet();
                        } catch (Exception e) {
                            failed.incrementAndGet();
                            Concerto.getLogger().error("{} - {}", e, file.getAbsolutePath());
                        }
                    });
                } else {
                    failed.incrementAndGet();
                    Concerto.getLogger().info("Detected non-cacheable music");
                }
            });
            service.shutdown();
            boolean finished = false;
            try {
                // Bounded: an unbounded await on a hung download used to pin this
                // worker (and the whole batch) forever
                finished = service.awaitTermination(15, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (!finished) {
                service.shutdownNow();
                Concerto.getLogger().warn("Download batch did not finish within 15 minutes, aborted the remaining downloads");
            }
            // Keep the callback contract: it always fires, with never-started
            // downloads counted as failures
            if (onComplete != null) onComplete.accept(succeeded.get(), musics.size() - succeeded.get());
        });
    }
}
