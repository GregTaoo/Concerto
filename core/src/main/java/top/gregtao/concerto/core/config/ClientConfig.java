package top.gregtao.concerto.core.config;

import com.google.gson.GsonBuilder;
import top.gregtao.concerto.core.enums.TextAlignment;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;
import top.gregtao.concerto.core.util.Vector2i;

public class ClientConfig extends ConfigFile {
    public static ClientConfig INSTANCE = new ClientConfig();

    public ClientConfigOptions options = new ClientConfigOptions();

    public PositionXYSupplier
            lyricsPosSupplier, subLyricsPosSupplier, musicDetailsPosSupplier, timeProgressPosSupplier, coverImgPosSupplier,
            modernHudCardPosSupplier, modernHudLyricsPosSupplier;

    public HexSupplier
            lyricsColor, subLyricsColor, musicDetailsColor, timeProgressTextColor, timeProgressColor, timeProgressBgColor,
            modernHudBgColor, modernHudAccentColor, modernLyricsColor, modernSubLyricsColor;

    public ClientConfig() {
        super("Concerto/client_config.json");
        this.readOptions();
    }

    public void readOptions() {
        String raw = this.read();
        this.options = new GsonBuilder().serializeNulls().create().fromJson(raw, ClientConfigOptions.class);
        this.options = this.options != null ? this.options : new ClientConfigOptions();
        this.writeOptions();

        MusicCacheManager.INSTANCE = new MusicCacheManager(this.options.maxCacheSize);
        CacheManager.IMAGE_CACHE_MANAGER = new CacheManager("images", this.options.maxCacheSize);
        this.parseOptions();
    }

    public void parseOptions() {
        this.lyricsPosSupplier = new PositionXYSupplier(this.options.lyricsPosition);
        this.subLyricsPosSupplier = new PositionXYSupplier(this.options.subLyricsPosition);
        this.musicDetailsPosSupplier = new PositionXYSupplier(this.options.musicDetailsPosition);
        this.timeProgressPosSupplier = new PositionXYSupplier(this.options.timeProgressPosition);
        this.coverImgPosSupplier = new PositionXYSupplier(this.options.coverImgPosition);
        this.modernHudCardPosSupplier = new PositionXYSupplier(this.options.modernHudCardPosition);
        this.modernHudLyricsPosSupplier = new PositionXYSupplier(this.options.modernHudLyricsPosition);

        this.lyricsColor = new HexSupplier(this.options.lyricsColor);
        this.subLyricsColor = new HexSupplier(this.options.subLyricsColor);
        this.musicDetailsColor = new HexSupplier(this.options.musicDetailsColor);
        this.timeProgressTextColor = new HexSupplier(this.options.timeProgressTextColor);
        this.timeProgressColor = new HexSupplier(this.options.timeProgressColor);
        this.timeProgressBgColor = new HexSupplier(this.options.timeProgressBgColor);
        this.modernHudBgColor = new HexSupplier(this.options.modernHudBgColor);
        this.modernHudAccentColor = new HexSupplier(this.options.modernHudAccentColor);
        this.modernLyricsColor = new HexSupplier(this.options.modernLyricsColor);
        this.modernSubLyricsColor = new HexSupplier(this.options.modernSubLyricsColor);
    }

    public void writeOptions() {
        this.write(new GsonBuilder().setPrettyPrinting().create().toJson(this.options, ClientConfigOptions.class));
    }

    public void resetOptions() {
        this.options = new ClientConfigOptions();
        this.parseOptions();
        this.writeOptions();
    }

    public static class ClientConfigOptions {
        public boolean confirmAfterReceived = true;
        public boolean hideWhenChat = true;
        public boolean printRequestResults = false;
        public boolean joinAgentWhenInvited = false;

        public int maxCacheSize = 1000 * 1000 * 100;
        public boolean registerMusicCommand = true;
        public float scrollingTextSpeed = 1.0f;
        public NeteaseCloudMusic.Level neteaseMusicQuality = NeteaseCloudMusic.Level.HIRES;

        public double playerVolume = 1.0;
        public boolean playerVolumeFollowsMaster = true;
        public int playbackHistorySize = 25;
        public PlaybackBackend playbackBackend = PlaybackBackend.JAVASOUND;
        public boolean displayPlayerScreenCoverAndSpectrum = true;

        // Loudness normalization (EBU R128 / BS.1770-4): each track is measured
        // and played back at `loudnessTargetLufs` integrated loudness, with the
        // applied gain capped at `loudnessMaxGainDb` and a limiter preventing
        // clipping when quiet tracks are boosted.
        public boolean loudnessNormalization = true;
        public double loudnessTargetLufs = -14.0;
        public double loudnessMaxGainDb = 15.0;

        public boolean displayLyrics = true;
        public String lyricsPosition = "0.5,1-70";
        public TextAlignment lyricsAlignment = TextAlignment.CENTER;
        public String lyricsColor = "#ff00aaaa";

        public boolean displaySubLyrics = true;
        public String subLyricsPosition = "0.5,1-60";
        public TextAlignment subLyricsAlignment = TextAlignment.CENTER;
        public String subLyricsColor = "#ffffaa00";

        public boolean displayMusicDetails = true;
        public String musicDetailsPosition = "1-30,0+5";
        public TextAlignment musicDetailsAlignment = TextAlignment.RIGHT;
        public String musicDetailsColor = "#ffffffff";

        public boolean displayTimeProgress = true;
        public String timeProgressPosition = "1-30,0+15";
        public TextAlignment timeProgressAlignment = TextAlignment.RIGHT;
        public String timeProgressTextColor = "#ffffffff";
        public String timeProgressColor = "#ff0155bc";
        public String timeProgressBgColor = "#ffa1c7f6";

        public boolean displayCoverImg = true;
        public int coverImgSize = 25;
        public String coverImgPosition = "1-25,0";
        public boolean coverImgInCircle = true;
        public boolean coverImgRotate = true;

        public boolean textShadow = true;
        public boolean handshakeRequired = true;

        // 是否为概念版
        public boolean kuGouMusicLite = false;

        // 是否自动领取酷狗每日VIP
        public boolean autoGetKuGouDailyVIP = false;

        // 自定义网易云音乐 API 服务器地址（兼容 neteasecloudmusicapienhanced/api-enhanced），留空则直连官方接口
        public String neteaseApiServer = "";

        // 现代极简统一工作台界面与 Modern HUD 配置（与经典配色完全独立）
        public boolean modernUi = false;
        public boolean modernHud = false;
        public ModernHudStyle modernHudStyle = ModernHudStyle.COMPACT;
        public String modernHudCardPosition = "1.0-6,0.0+6";
        public String modernHudLyricsPosition = "0.5,1.0-48";
        public boolean modernHudLyricsBackground = false;
        public String modernHudBgColor = "#48000000";
        public String modernHudAccentColor = "#ccffffff";
        public String modernLyricsColor = "#fff5f5f5";
        public String modernSubLyricsColor = "#bbcccccc";
    }

    public enum ModernHudStyle {
        COMPACT,
        FANCY
    }

    public enum PlaybackBackend {
        JAVASOUND,
        OPENAL
    }

    public static class PositionXYSupplier {
        private final PositionSupplier x, y;

        public PositionXYSupplier(String str) {
            String[] strings = str.split(",");
            this.x = new PositionSupplier(strings[0]);
            this.y = new PositionSupplier(strings[1]);
        }

        public int getX(int width) {
            return this.x.getPosition(width);
        }

        public int getY(int height) {
            return this.y.getPosition(height);
        }

        public Vector2i getPos(int width, int height) {
            return new Vector2i(this.getX(width), this.getY(height));
        }

        public PositionSupplier getX() {
            return this.x;
        }

        public PositionSupplier getY() {
            return this.y;
        }
    }

    public static class PositionSupplier {
        private float percentage;
        private int delta = 0;

        public PositionSupplier(String str) {
            try {
                if (str.contains("+")) {
                    String[] strings = str.split("\\+");
                    this.percentage = Float.parseFloat(strings[0]);
                    this.delta = Integer.parseInt(strings[1]);
                } else if (str.contains("-")) {
                    String[] strings = str.split("-");
                    this.percentage = Float.parseFloat(strings[0]);
                    this.delta = -Integer.parseInt(strings[1]);
                } else {
                    this.percentage = Float.parseFloat(str);
                }
            } catch (NumberFormatException | IndexOutOfBoundsException e) {
                this.percentage = this.delta = 0;
            }
        }

        public int getPosition(int total) {
            return (int) (total * this.percentage) + this.delta;
        }

        public double getPercentage() {
            return this.percentage;
        }

        public int getDelta() {
            return this.delta;
        }
    }

    public static class HexSupplier {
        public long number;

        public HexSupplier(String str) {
            try {
                str = str.toLowerCase();
                str = str.startsWith("0x") ? str.substring(2) : str;
                str = str.startsWith("#") ? str.substring(1) : str;
                this.number = Long.parseLong(str, 16);
            } catch (IndexOutOfBoundsException | NumberFormatException e) {
                this.number = 0xffffffffL;
            }
        }

        public long getNumber() {
            return this.number;
        }
    }
}
