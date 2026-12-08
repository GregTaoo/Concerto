package top.gregtao.concerto.screen.modern.modal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.http.HttpApiClient;
import top.gregtao.concerto.core.http.kugou.KuGouMusicApiClient;
import top.gregtao.concerto.core.http.netease.NeteaseCloudApiClient;
import top.gregtao.concerto.core.http.qq.QQMusicApiClient;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.modern.ConcertoWorkspaceScreen.OnlineSource;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;
import top.gregtao.concerto.screen.modern.ui.RemoteImage;
import top.gregtao.concerto.util.QRCodeRenderer;

import java.net.http.HttpResponse;
import java.util.*;

/**
 * Minimal, Minecraft-natural inline login modal supporting QR / Password / Captcha / Cookie.
 */
public class LoginModal implements WorkspacePane {

    public enum Method {
        QR("concerto.screen.login.type.qrcode"),
        QR_WECHAT("concerto.screen.login.type.qrcode.wechat"),
        QR_QQ("concerto.screen.login.type.qrcode.qq"),
        PASSWORD("concerto.screen.login.type.password"),
        CAPTCHA("concerto.screen.login.type.captcha"),
        COOKIE("concerto.screen.login.type.cookie");

        public final String labelKey;

        Method(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private final WorkspaceHost host;
    private final OnlineSource source;
    private final Runnable onSuccess;
    private final List<Method> methods;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private Method activeMethod;
    private EditBox field1;
    private EditBox field2;
    private RemoteImage qrImage;

    private volatile String qrKey = null;
    private volatile boolean qrLoading = false;
    private volatile boolean busy = false;
    private volatile String statusText = "";
    private int pollTick = 0;
    private int captchaCooldown = 0;

    private UiRect modalRect = new UiRect(0, 0, 0, 0);

    public LoginModal(WorkspaceHost host, OnlineSource source, Runnable onSuccess) {
        this.host = host;
        this.source = source;
        this.onSuccess = onSuccess;
        this.methods = switch (source) {
            case QQ -> List.of(Method.QR_WECHAT, Method.QR_QQ, Method.COOKIE);
            case NETEASE, KUGOU -> List.of(Method.QR, Method.PASSWORD, Method.CAPTCHA, Method.COOKIE);
            default -> List.of(Method.COOKIE);
        };
        this.activeMethod = this.methods.get(0);
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.field1 = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 12, Component.empty());
        this.field1.setMaxLength(50000);
        this.field2 = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 12, Component.empty());
        this.field2.setMaxLength(256);
        host.registerEditBox(this.field1);
        host.registerEditBox(this.field2);

        this.qrImage = new RemoteImage(RemoteImage.MAX_TEXTURE_SIZE, RemoteImage.MAX_TEXTURE_SIZE);
        this.selectMethod(this.activeMethod);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.field1 != null) host.removeEditBox(this.field1);
        if (this.field2 != null) host.removeEditBox(this.field2);
        if (this.qrImage != null) this.qrImage.close();
        this.field1 = null;
        this.field2 = null;
        this.qrImage = null;
    }

    private boolean isQrMethod(Method m) {
        return m == Method.QR || m == Method.QR_WECHAT || m == Method.QR_QQ;
    }

    private void selectMethod(Method m) {
        this.activeMethod = m;
        this.statusText = "";
        this.qrKey = null;
        this.pollTick = 0;
        if (this.field1 != null) this.field1.setValue("");
        if (this.field2 != null) this.field2.setValue("");
        if (this.isQrMethod(m)) {
            this.refreshQr();
        }
    }

    private void refreshQr() {
        this.qrLoading = true;
        this.qrKey = null;
        this.statusText = Component.translatable("concerto.loading").getString();
        Method m = this.activeMethod;
        ConcertoRunner.run(() -> {
            try {
                byte[] pngBytes;
                String key;
                if (this.source == OnlineSource.NETEASE) {
                    key = NeteaseCloudApiClient.INSTANCE.generateQRCodeKey();
                    pngBytes = key != null ? QRCodeRenderer.generateQRCode(NeteaseCloudApiClient.INSTANCE.getQRCodeLoginLink(key)) : null;
                } else if (this.source == OnlineSource.KUGOU) {
                    key = KuGouMusicApiClient.INSTANCE.generateQRCodeKey();
                    pngBytes = key != null ? QRCodeRenderer.generateQRCode(KuGouMusicApiClient.INSTANCE.getQRCodeLoginLink(key)) : null;
                } else if (m == Method.QR_WECHAT) {
                    key = QQMusicApiClient.INSTANCE.getWeChatQRKey();
                    pngBytes = key != null ? QRCodeRenderer.generateQRCode(QQMusicApiClient.INSTANCE.combineWeChatQRLink(key)) : null;
                } else {
                    key = QQMusicApiClient.INSTANCE.getQQLoginQRLink();
                    pngBytes = key != null ? QQMusicApiClient.INSTANCE.openQQLoginApi().url(key).get(HttpResponse.BodyHandlers.ofByteArray()).body() : null;
                }
                RemoteImage qr = this.qrImage; // may be cleared concurrently by onDeactivate
                if (key != null && pngBytes != null && qr != null) {
                    String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes);
                    qr.setUrl(dataUrl);
                    qr.load(false, false);
                    this.qrKey = key;
                    this.statusText = Component.translatable("concerto.modern.qr_waiting").getString();
                } else {
                    this.statusText = Component.translatable("concerto.fail").getString();
                }
            } catch (Exception e) {
                ConcertoClient.LOGGER.warn("Preview QR load failed: {}", e.getMessage());
                this.statusText = Component.translatable("concerto.fail").getString();
            } finally {
                this.qrLoading = false;
            }
        });
    }

    @Override
    public void tick() {
        if (this.captchaCooldown > 0) this.captchaCooldown--;
        if (!this.isQrMethod(this.activeMethod) || this.qrKey == null || this.qrLoading || this.busy) return;
        this.pollTick++;
        if (this.pollTick % 40 != 0) return;

        String key = this.qrKey;
        Method m = this.activeMethod;
        this.busy = true;
        ConcertoRunner.run(() -> {
            try {
                boolean success = false;
                boolean expired = false;
                if (this.source == OnlineSource.NETEASE) {
                    Pair<Integer, String> pair = NeteaseCloudApiClient.INSTANCE.getQRCodeStatus(key);
                    int code = pair.getFirst();
                    if (code == 800) expired = true;
                    else if (code == 803) {
                        NeteaseCloudApiClient.LOCAL_USER.updateLoginStatus();
                        success = true;
                    }
                } else if (this.source == OnlineSource.KUGOU) {
                    Optional<JsonObject> opt = KuGouMusicApiClient.INSTANCE.getQRCodeStatus(key);
                    Optional<JsonObject> dataOpt = opt.map(j -> j.getAsJsonObject("data"));
                    int st = dataOpt.map(d -> d.get("status")).map(JsonElement::getAsInt).orElse(0);
                    if (st == 0) expired = true;
                    else if (st == 4) {
                        long uid = dataOpt.map(d -> d.get("userid")).map(JsonElement::getAsLong).orElseThrow();
                        String token = dataOpt.map(d -> d.get("token")).map(JsonElement::getAsString).orElseThrow();
                        this.applyKuGouSession(uid, token);
                        success = true;
                    }
                } else if (m == Method.QR_WECHAT) {
                    Pair<Integer, String> pair = QQMusicApiClient.INSTANCE.getWeChatQRStatus(key);
                    int code = pair.getFirst();
                    if (code == 402) expired = true;
                    else if (code == 405) {
                        QQMusicApiClient.INSTANCE.setWxLoginCookies(pair.getSecond());
                        QQMusicApiClient.LOCAL_USER.updateLoginStatus();
                        success = true;
                    }
                } else {
                    Pair<Integer, String> pair = QQMusicApiClient.INSTANCE.getQQLoginQRStatus();
                    int code = pair.getFirst();
                    if (code == 65) expired = true;
                    else if (code == 0) {
                        QQMusicApiClient.INSTANCE.setQQLoginCookies(pair.getSecond());
                        QQMusicApiClient.LOCAL_USER.updateLoginStatus();
                        success = true;
                    }
                }

                if (success) {
                    Minecraft.getInstance().execute(this::completeLogin);
                } else if (expired) {
                    this.qrKey = null;
                    this.statusText = Component.translatable("concerto.screen.login.qrcode.expired").getString();
                }
            } catch (Exception e) {
                ConcertoClient.LOGGER.warn("Preview QR poll error: {}", e.getMessage());
            } finally {
                this.busy = false;
            }
        });
    }

    private void applyKuGouSession(long uid, String token) {
        KuGouMusicApiClient.LOCAL_USER.setUserId(uid);
        KuGouMusicApiClient.INSTANCE.clearCookie();
        KuGouMusicApiClient.INSTANCE.setCookies("https://www.kugou.com/", new HashMap<>(Map.of(
                "userid", String.valueOf(uid),
                "token", token
        )));
        KuGouMusicApiClient.LOCAL_USER.updateLoginStatusAndDfid();
        KuGouMusicApiClient.LOCAL_USER.updateVIPStatus();
    }

    private void completeLogin() {
        this.host.showToast(Component.translatable("concerto.screen.login.success").getString());
        this.host.closeModal();
        if (this.onSuccess != null) this.onSuccess.run();
    }

    private void submitForm() {
        if (this.busy || this.field1 == null) return;
        String v1 = this.field1.getValue().trim();
        String v2 = this.field2 != null ? this.field2.getValue().trim() : "";
        if (v1.isEmpty()) return;

        this.busy = true;
        this.statusText = Component.translatable("concerto.loading").getString();
        Method m = this.activeMethod;
        ConcertoRunner.run(() -> {
            try {
                boolean ok = false;
                String msg = Component.translatable("concerto.fail").getString();
                if (m == Method.COOKIE) {
                    ok = this.applyCookieHeader(v1);
                    if (ok) msg = Component.translatable("concerto.success").getString();
                } else if (m == Method.PASSWORD) {
                    if (this.source == OnlineSource.NETEASE) {
                        Pair<Integer, String> res = v1.contains("@")
                                ? NeteaseCloudApiClient.INSTANCE.emailPasswordLogin(v1, v2)
                                : NeteaseCloudApiClient.INSTANCE.cellphoneLogin(v1, false, v2);
                        ok = res != null && res.getFirst() == 200;
                        if (res != null && res.getSecond() != null) msg = res.getSecond();
                    } else if (this.source == OnlineSource.KUGOU) {
                        Optional<Pair<Long, String>> opt = KuGouMusicApiClient.INSTANCE.login(v1, v2);
                        if (opt.isPresent()) {
                            this.applyKuGouSession(opt.get().getFirst(), opt.get().getSecond());
                            ok = true;
                        }
                    }
                } else if (m == Method.CAPTCHA) {
                    if (this.source == OnlineSource.NETEASE) {
                        Pair<Integer, String> res = NeteaseCloudApiClient.INSTANCE.cellphoneLogin(v1, true, v2);
                        ok = res != null && res.getFirst() == 200;
                        if (res != null && res.getSecond() != null) msg = res.getSecond();
                    } else if (this.source == OnlineSource.KUGOU) {
                        Optional<Pair<Long, String>> opt = KuGouMusicApiClient.INSTANCE.cellphoneLogin(v1, v2);
                        if (opt.isPresent()) {
                            this.applyKuGouSession(opt.get().getFirst(), opt.get().getSecond());
                            ok = true;
                        }
                    }
                }
                if (ok) {
                    Minecraft.getInstance().execute(this::completeLogin);
                } else {
                    this.statusText = msg;
                }
            } catch (Exception e) {
                this.statusText = Component.translatable("concerto.fail").getString();
            } finally {
                this.busy = false;
            }
        });
    }

    private boolean applyCookieHeader(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String part : raw.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                String k = part.substring(0, eq).trim();
                String v = part.substring(eq + 1).trim();
                if (!k.isEmpty()) map.put(k, v);
            }
        }
        if (map.isEmpty()) return false;
        try {
            HttpApiClient client = switch (this.source) {
                case NETEASE -> NeteaseCloudApiClient.INSTANCE;
                case QQ -> QQMusicApiClient.INSTANCE;
                case KUGOU -> KuGouMusicApiClient.INSTANCE;
                default -> null;
            };
            if (client == null) return false;
            List<String> urls = switch (this.source) {
                case NETEASE -> List.of("http://music.163.com", "https://music.163.com");
                case QQ -> List.of("https://y.qq.com", "https://u.y.qq.com");
                case KUGOU -> List.of("https://www.kugou.com/");
                default -> List.of();
            };
            for (String u : urls) {
                client.setCookies(u, map);
            }
            return switch (this.source) {
                case NETEASE -> NeteaseCloudApiClient.LOCAL_USER.updateLoginStatus();
                case QQ -> QQMusicApiClient.LOCAL_USER.updateLoginStatus();
                case KUGOU -> {
                    boolean u = KuGouMusicApiClient.LOCAL_USER.updateLoginStatusAndDfid();
                    if (u) KuGouMusicApiClient.LOCAL_USER.updateVIPStatus();
                    yield u;
                }
                default -> false;
            };
        } catch (Exception e) {
            return false;
        }
    }

    private void sendCaptcha() {
        if (this.captchaCooldown > 0 || this.field1 == null) return;
        String phone = this.field1.getValue().trim();
        if (phone.isEmpty()) return;
        this.captchaCooldown = 400;
        ConcertoRunner.run(() -> {
            try {
                if (this.source == OnlineSource.NETEASE) {
                    NeteaseCloudApiClient.INSTANCE.sendPhoneCaptcha(phone);
                } else if (this.source == OnlineSource.KUGOU) {
                    KuGouMusicApiClient.INSTANCE.sendPhoneCaptcha(phone);
                }
                this.statusText = Component.translatable("concerto.captcha.163.success").getString();
            } catch (Exception e) {
                this.statusText = Component.translatable("concerto.fail").getString();
            }
        });
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        int mw = Math.min(340, screenBounds.w() - 32);
        int mh = Math.min(230, screenBounds.h() - 32);
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        String title = Component.translatable("concerto.modern.login_title").getString() + " · "
                + Component.translatable(this.source.labelKey).getString();
        UiRect headRow = new UiRect(inner.x(), inner.y(), inner.w(), 20);
        ui.drawEllipsizedText(title, headRow.x(), ui.textCenterY(headRow), headRow.w() - 26, UiTheme.TEXT_PRIMARY, true);
        UiRect closeBtn = new UiRect(headRow.right() - 20, headRow.y(), 20, 20);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(closeBtn, this.host::closeModal));

        int tabY = inner.y() + 24;
        int tabW = inner.w() / this.methods.size();
        int tx = inner.x();
        for (Method m : this.methods) {
            UiRect tr = new UiRect(tx, tabY, tabW, UiTheme.CONTROL_HEIGHT);
            ui.drawTab(tr, Component.translatable(m.labelKey).getString(), this.activeMethod == m, tr.contains(mouseX, mouseY), true);
            this.clicks.add(Pair.of(tr, () -> this.selectMethod(m)));
            tx += tabW;
        }
        ui.fill(inner.x(), tabY + UiTheme.CONTROL_HEIGHT, inner.right(), tabY + UiTheme.CONTROL_HEIGHT + 1, UiTheme.HAIRLINE);

        int bodyY = tabY + UiTheme.CONTROL_HEIGHT + 8;
        boolean qr = this.isQrMethod(this.activeMethod);
        if (qr) {
            if (this.field1 != null) { this.field1.visible = false; this.field1.active = false; }
            if (this.field2 != null) { this.field2.visible = false; this.field2.active = false; }

            int qrSize = Math.min(96, inner.bottom() - bodyY - 40);
            UiRect qrBox = new UiRect(inner.centerX() - qrSize / 2, bodyY, qrSize, qrSize);
            ui.renderCover(this.qrImage, qrBox, this.qrKey != null);
            ui.drawCenteredText(this.statusText, inner.centerX(), qrBox.bottom() + 6, UiTheme.TEXT_SECONDARY, false);
            UiRect refBtn = new UiRect(inner.centerX() - 40, inner.bottom() - UiTheme.CONTROL_HEIGHT, 80, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(refBtn, Component.translatable("concerto.refresh").getString(),
                    !this.qrLoading && refBtn.contains(mouseX, mouseY), false, !this.qrLoading);
            if (!this.qrLoading) this.clicks.add(Pair.of(refBtn, this::refreshQr));
        } else if (this.activeMethod == Method.COOKIE) {
            if (this.field2 != null) { this.field2.visible = false; this.field2.active = false; }
            ui.drawText(Component.translatable("concerto.screen.login.type.cookie"), inner.x(), bodyY, UiTheme.TEXT_SECONDARY, false);
            ui.drawInputBox(new UiRect(inner.x(), bodyY + 14, inner.w(), UiTheme.CONTROL_HEIGHT), this.field1, "key1=value1; key2=value2;");
            ui.drawEllipsizedText(this.statusText, inner.x(), bodyY + 42, inner.w(), UiTheme.ACCENT_GOLD, false);
            UiRect okBtn = new UiRect(inner.centerX() - 50, inner.bottom() - UiTheme.CONTROL_HEIGHT, 100, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(okBtn, Component.translatable("concerto.screen.login.confirm").getString(),
                    !this.busy && okBtn.contains(mouseX, mouseY), true, !this.busy);
            if (!this.busy) this.clicks.add(Pair.of(okBtn, this::submitForm));
        } else {
            String l1 = Component.translatable("concerto.screen.login.username").getString().replaceAll("[:：]\\s*$", "");
            String l2 = Component.translatable(this.activeMethod == Method.CAPTCHA
                    ? "concerto.screen.login.captcha" : "concerto.screen.login.password").getString().replaceAll("[:：]\\s*$", "");
            ui.drawText(l1, inner.x(), bodyY, UiTheme.TEXT_SECONDARY, false);
            int w1 = this.activeMethod == Method.CAPTCHA ? inner.w() - 74 : inner.w();
            ui.drawInputBox(new UiRect(inner.x(), bodyY + 13, w1, UiTheme.CONTROL_HEIGHT), this.field1, "");
            if (this.activeMethod == Method.CAPTCHA) {
                String capLbl = this.captchaCooldown > 0 ? (this.captchaCooldown / 20) + "s"
                        : Component.translatable("concerto.screen.login.get_captcha").getString();
                UiRect capBtn = new UiRect(inner.right() - 70, bodyY + 13, 70, UiTheme.CONTROL_HEIGHT);
                ui.drawButton(capBtn, capLbl, this.captchaCooldown == 0 && capBtn.contains(mouseX, mouseY),
                        false, this.captchaCooldown == 0);
                if (this.captchaCooldown == 0) this.clicks.add(Pair.of(capBtn, this::sendCaptcha));
            }
            ui.drawText(l2, inner.x(), bodyY + 40, UiTheme.TEXT_SECONDARY, false);
            ui.drawInputBox(new UiRect(inner.x(), bodyY + 53, inner.w(), UiTheme.CONTROL_HEIGHT), this.field2, "");
            ui.drawEllipsizedText(this.statusText, inner.x(), bodyY + 80, inner.w(), UiTheme.ACCENT_GOLD, false);
            UiRect okBtn = new UiRect(inner.centerX() - 50, inner.bottom() - UiTheme.CONTROL_HEIGHT, 100, UiTheme.CONTROL_HEIGHT);
            ui.drawButton(okBtn, Component.translatable("concerto.screen.login.confirm").getString(),
                    !this.busy && okBtn.contains(mouseX, mouseY), true, !this.busy);
            if (!this.busy) this.clicks.add(Pair.of(okBtn, this::submitForm));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (!this.modalRect.contains(mouseX, mouseY)) {
            this.host.closeModal();
            return true;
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) && !this.isQrMethod(this.activeMethod)) {
            this.submitForm();
            return true;
        }
        return false;
    }
}
