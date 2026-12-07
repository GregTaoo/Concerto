package top.gregtao.concerto.core.http.netease;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.core.enums.SearchType;
import top.gregtao.concerto.core.http.HttpApiClient;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;
import top.gregtao.concerto.core.util.HashUtil;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Netease Cloud Music API backend compatible with self-hosted
 * neteasecloudmusicapienhanced/api-enhanced (NeteaseCloudMusicApi) servers.
 */
public class EnhancedNeteaseCloudApiBackend implements NeteaseCloudApiBackend {

    private static final Set<String> COOKIE_ATTRIBUTES = Set.of(
            "path", "expires", "max-age", "domain", "httponly", "secure", "samesite", "priority"
    );

    private final NeteaseCloudApiClient client;
    private final String baseUrl;

    public EnhancedNeteaseCloudApiBackend(NeteaseCloudApiClient client, String baseUrl) {
        this.client = client;
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public static String normalizeBaseUrl(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public String getBaseUrl() {
        return this.baseUrl;
    }

    private String endpoint(String path, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder(this.baseUrl).append(path);
        if (params != null && !params.isEmpty()) {
            sb.append('?');
            boolean first = true;
            for (Map.Entry<String, Object> entry : params.entrySet()) {
                if (entry.getValue() == null) continue;
                if (!first) sb.append('&');
                first = false;
                sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                        .append('=')
                        .append(URLEncoder.encode(String.valueOf(entry.getValue()), StandardCharsets.UTF_8));
            }
        }
        return sb.toString();
    }

    private JsonObject getJson(String path, Map<String, Object> params) {
        return HttpApiClient.parseJson(this.client.open().url(this.endpoint(path, params)).get());
    }

    private void applyResponseCookie(JsonObject object) {
        if (object == null || !object.has("cookie") || object.get("cookie").isJsonNull()) return;
        String cookieStr = object.get("cookie").getAsString();
        if (cookieStr == null || cookieStr.isBlank()) return;

        Map<String, String> cookies = new LinkedHashMap<>();
        for (String part : cookieStr.split(";")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) continue;
            String key = trimmed.substring(0, eq).trim();
            if (key.isEmpty() || COOKIE_ATTRIBUTES.contains(key.toLowerCase(Locale.ROOT))) continue;
            String value = trimmed.substring(eq + 1).trim();
            cookies.put(key, value);
        }
        if (cookies.isEmpty()) return;

        try {
            this.client.setCookies(this.baseUrl, cookies);
        } catch (Exception e) {
            Concerto.getLogger().warn("Failed to persist cookies from custom Netease API server: {}", e.getMessage());
        }
    }

    @Override
    public JsonObject getMusicLink(String id, NeteaseCloudMusic.Level level) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("id", id);
        params.put("level", level.asString());
        return this.getJson("/song/url/v1", params);
    }

    @Override
    public JsonObject getMusicDetail(String id) {
        return this.getJson("/song/detail", Map.of("ids", id));
    }

    @Override
    public JsonObject getLyrics(String id) {
        return this.getJson("/lyric", Map.of("id", id));
    }

    @Override
    public JsonObject sendPhoneCaptcha(String countryCode, String phoneNumber) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("ctcode", countryCode);
        params.put("phone", phoneNumber);
        params.put("timestamp", System.currentTimeMillis());
        return this.getJson("/captcha/sent", params);
    }

    @Override
    public JsonObject cellphoneLogin(String countryCode, String phoneNumber, boolean captcha, String code) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("countrycode", countryCode);
        params.put("phone", phoneNumber);
        if (captcha) {
            params.put("captcha", code);
        } else {
            params.put("md5_password", HashUtil.md5(code));
        }
        params.put("timestamp", System.currentTimeMillis());
        JsonObject object = this.getJson("/login/cellphone", params);
        this.applyResponseCookie(object);
        return object;
    }

    @Override
    public JsonObject emailPasswordLogin(String email, String password) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("email", email);
        params.put("md5_password", HashUtil.md5(password));
        params.put("timestamp", System.currentTimeMillis());
        JsonObject object = this.getJson("/login", params);
        this.applyResponseCookie(object);
        return object;
    }

    @Override
    public String generateQRCodeKey() {
        JsonObject object = this.getJson("/login/qr/key", Map.of("timestamp", System.currentTimeMillis()));
        if (object == null) return null;
        if (object.has("data") && object.get("data").isJsonObject()) {
            JsonElement key = object.getAsJsonObject("data").get("unikey");
            if (key != null && !key.isJsonNull()) return key.getAsString();
        }
        if (object.has("unikey") && !object.get("unikey").isJsonNull()) {
            return object.get("unikey").getAsString();
        }
        return null;
    }

    @Override
    public String getQRCodeLoginLink(String uniKey) {
        return "https://music.163.com/login?codekey=" + uniKey;
    }

    @Override
    public JsonObject getQRCodeStatus(String uniKey) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("key", uniKey);
        params.put("timestamp", System.currentTimeMillis());
        JsonObject object = this.getJson("/login/qr/check", params);
        this.applyResponseCookie(object);
        return object;
    }

    @Override
    public JsonObject getPlaylistDetail(String id) {
        return this.getJson("/playlist/detail", Map.of("id", id));
    }

    @Override
    public JsonObject getAlbumDetail(String id) {
        return this.getJson("/album", Map.of("id", id));
    }

    @Override
    public JsonObject search(String keyword, int page, SearchType type) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("keywords", keyword);
        params.put("offset", 30 * page);
        params.put("limit", 30);
        params.put("type", type.neteaseKey);
        return this.getJson("/cloudsearch", params);
    }

    @Override
    public JsonObject getDailyRecommendation() {
        return this.getJson("/recommend/songs", Map.of("timestamp", System.currentTimeMillis()));
    }

    @Override
    public JsonObject getUserAccount() {
        return this.getJson("/user/account", Map.of("timestamp", System.currentTimeMillis()));
    }

    @Override
    public JsonObject getUserDetail(long uid) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("uid", uid);
        params.put("timestamp", System.currentTimeMillis());
        return this.getJson("/user/detail", params);
    }

    @Override
    public JsonObject getUserPlaylists(long uid, int page) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("uid", uid);
        params.put("limit", 30);
        params.put("offset", 30 * page);
        params.put("timestamp", System.currentTimeMillis());
        return this.getJson("/user/playlist", params);
    }

    @Override
    public JsonObject likeMusic(String id, boolean like) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("id", id);
        params.put("like", like);
        params.put("timestamp", System.currentTimeMillis());
        return this.getJson("/like", params);
    }

    @Override
    public void logout() {
        this.getJson("/logout", Map.of("timestamp", System.currentTimeMillis()));
    }
}
