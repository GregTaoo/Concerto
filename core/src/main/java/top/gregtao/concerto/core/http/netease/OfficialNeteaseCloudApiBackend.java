package top.gregtao.concerto.core.http.netease;

import com.google.gson.JsonObject;
import top.gregtao.concerto.core.enums.SearchType;
import top.gregtao.concerto.core.http.HttpApiClient;
import top.gregtao.concerto.core.http.HttpRequestBuilder;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;
import top.gregtao.concerto.core.util.HashUtil;

import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;

public class OfficialNeteaseCloudApiBackend implements NeteaseCloudApiBackend {

    private final NeteaseCloudApiClient client;

    public OfficialNeteaseCloudApiBackend(NeteaseCloudApiClient client) {
        this.client = client;
    }

    @Override
    public JsonObject getMusicLink(String id, NeteaseCloudMusic.Level level) {
        String url = "http://music.163.com/api/song/enhance/player/url/v1?encodeType=mp3&ids=[" + id + "]&level=" + level.asString();
        return HttpApiClient.parseJson(this.client.open().url(url).get());
    }

    @Override
    public JsonObject getMusicDetail(String id) {
        String url = "http://music.163.com/api/v3/song/detail?c=%5B%7B%22id%22%3A%20" + id + "%7D%5D";
        return HttpApiClient.parseJson(this.client.open().url(url).get());
    }

    @Override
    public JsonObject getLyrics(String id) {
        String url = "http://music.163.com/api/song/lyric?id=" + id + "&lv=0&tv=0";
        return HttpApiClient.parseJson(this.client.open().url(url).get());
    }

    @Override
    public JsonObject sendPhoneCaptcha(String countryCode, String phoneNumber) {
        String path = "/api/middle/captcha/sent/v1";
        return HttpApiClient.parseJson(this.client.open()
                .url("https://interfacepc.music.163.com/eapi/middle/captcha/sent/v1")
                .post(
                        HttpResponse.BodyHandlers.ofString(),
                        HttpRequestBuilder.ContentType.FORM,
                        NeteaseCloudApiCrypto.eapiForm(path, Map.of(
                                "ctcode", countryCode,
                                "secrete", "music_middleuser_pclogin",
                                "cellphone", phoneNumber,
                                "scene", "0"
                        ))
                ));
    }

    @Override
    public JsonObject cellphoneLogin(String countryCode, String phoneNumber, boolean captcha, String code) {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "1");
        data.put("https", "true");
        data.put("phone", phoneNumber);
        data.put("countrycode", countryCode);
        data.put("remember", "true");
        data.put("secureCaptcha", "");
        data.put(captcha ? "captcha" : "password", captcha ? code : HashUtil.md5(code));
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/weapi/w/login/cellphone")
                .post(
                        HttpResponse.BodyHandlers.ofString(),
                        HttpRequestBuilder.ContentType.FORM,
                        NeteaseCloudApiCrypto.weapiForm(data)
                ));
    }

    @Override
    public JsonObject emailPasswordLogin(String email, String password) {
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/weapi/w/login")
                .post(
                        HttpResponse.BodyHandlers.ofString(),
                        HttpRequestBuilder.ContentType.FORM,
                        NeteaseCloudApiCrypto.weapiForm(Map.of(
                                "type", "0",
                                "https", "true",
                                "username", email,
                                "password", HashUtil.md5(password),
                                "rememberLogin", "true"
                        ))
                ));
    }

    @Override
    public String generateQRCodeKey() {
        String url = "http://music.163.com/api/login/qrcode/unikey?type=1";
        JsonObject object = HttpApiClient.parseJson(this.client.open().url(url).get());
        if (object == null || !object.has("unikey") || object.get("unikey").isJsonNull()) return null;
        return object.get("unikey").getAsString();
    }

    @Override
    public String getQRCodeLoginLink(String uniKey) {
        return "http://music.163.com/login?codekey=" + uniKey;
    }

    @Override
    public JsonObject getQRCodeStatus(String uniKey) {
        return HttpApiClient.parseJson(this.client.open()
                .url("http://music.163.com/api/login/qrcode/client/login?type=1&key=" + uniKey)
                .get());
    }

    @Override
    public JsonObject getPlaylistDetail(String id) {
        String url = "http://music.163.com/api/v6/playlist/detail?id=" + id + "&n=1000000";
        return HttpApiClient.parseJson(this.client.open().url(url).get());
    }

    @Override
    public JsonObject getAlbumDetail(String id) {
        return HttpApiClient.parseJson(this.client.open().url("http://music.163.com/api/v1/album/" + id).get());
    }

    @Override
    public JsonObject search(String keyword, int page, SearchType type) {
        return HttpApiClient.parseJson(this.client.open()
                .url("http://music.163.com/api/cloudsearch/pc/")
                .post(
                        HttpResponse.BodyHandlers.ofString(),
                        HttpRequestBuilder.ContentType.FORM,
                        Map.of("s", keyword, "offset", 30 * page, "limit", 30, "type", type.neteaseKey, "total", true)
                ));
    }

    @Override
    public JsonObject getDailyRecommendation() {
        return HttpApiClient.parseJson(this.client.open()
                .url("http://music.163.com/api/v3/discovery/recommend/songs")
                .post());
    }

    @Override
    public JsonObject getUserAccount() {
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/api/w/nuser/account/get")
                .post());
    }

    @Override
    public JsonObject getUserDetail(long uid) {
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/api/v1/user/detail/" + uid)
                .post());
    }

    @Override
    public JsonObject getUserPlaylists(long uid, int page) {
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/api/user/playlist")
                .post(
                        HttpResponse.BodyHandlers.ofString(),
                        HttpRequestBuilder.ContentType.FORM,
                        Map.of("uid", uid, "limit", 30, "offset", 30 * page, "includeVideo", true)
                ));
    }

    @Override
    public JsonObject likeMusic(String id, boolean like) {
        return HttpApiClient.parseJson(this.client.open()
                .url("https://music.163.com/api/radio/like", Map.of(
                        "alg", "itembased",
                        "trackId", id,
                        "like", like
                ))
                .post());
    }

    @Override
    public void logout() {
        this.client.open().url("https://music.163.com/api/logout").get();
    }
}
