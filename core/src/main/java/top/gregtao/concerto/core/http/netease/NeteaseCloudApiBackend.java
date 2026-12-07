package top.gregtao.concerto.core.http.netease;

import com.google.gson.JsonObject;
import top.gregtao.concerto.core.enums.SearchType;
import top.gregtao.concerto.core.music.NeteaseCloudMusic;

public interface NeteaseCloudApiBackend {

    JsonObject getMusicLink(String id, NeteaseCloudMusic.Level level);

    JsonObject getMusicDetail(String id);

    JsonObject getLyrics(String id);

    JsonObject sendPhoneCaptcha(String countryCode, String phoneNumber);

    JsonObject cellphoneLogin(String countryCode, String phoneNumber, boolean captcha, String code);

    JsonObject emailPasswordLogin(String email, String password);

    String generateQRCodeKey();

    String getQRCodeLoginLink(String uniKey);

    JsonObject getQRCodeStatus(String uniKey);

    JsonObject getPlaylistDetail(String id);

    JsonObject getAlbumDetail(String id);

    JsonObject search(String keyword, int page, SearchType type);

    JsonObject getDailyRecommendation();

    JsonObject getUserAccount();

    JsonObject getUserDetail(long uid);

    JsonObject getUserPlaylists(long uid, int page);

    JsonObject likeMusic(String id, boolean like);

    void logout();
}
