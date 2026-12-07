package top.gregtao.concerto.screen.preview.modal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.http.HttpApiClient;
import top.gregtao.concerto.core.http.kugou.KuGouMusicApiClient;
import top.gregtao.concerto.core.http.netease.NeteaseCloudApiClient;
import top.gregtao.concerto.core.http.qq.QQMusicApiClient;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.screen.preview.ConcertoWorkspaceScreen.OnlineSource;
import top.gregtao.concerto.screen.preview.compat.UiGraphics;
import top.gregtao.concerto.screen.preview.ui.UiRect;
import top.gregtao.concerto.screen.preview.ui.UiTheme;
import top.gregtao.concerto.screen.preview.ui.WorkspaceHost;
import top.gregtao.concerto.screen.preview.ui.WorkspacePane;
import top.gregtao.concerto.screen.widget.URLImageWidget;
import top.gregtao.concerto.util.QRCodeRenderer;

import java.net.http.HttpResponse;
import java.util.*;

/**
 * Inline modern pixel-art login modal supporting QR / Password / Captcha / Cookie
 * across Netease Cloud, QQ Music, and KuGou Music without kicking the player out.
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
    private URLImageWidget qrWidget;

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
        this.field1 = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 18, Component.empty());
        this.field1.setMaxLength(50000);
        this.field2 = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 18, Component.empty());
        this.field2.setMaxLength(256);
        host.registerEditBox(this.field1);
        host.registerEditBox(this.field2);

        this.qrWidget = new URLImageWidget(100, 100, 0, 0, null, false);
        this.selectMethod(this.activeMethod);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.field1 != null) host.removeEditBox(this.field1);
        if (this.field2 != null) host.removeEditBox(this.field2);
        if (this.qrWidget != null) this.qrWidget.close();
        this.field1 = null;
        this.field2 = null;
        this.qrWidget = null;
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
                if (key != null && pngBytes != null && this.qrWidget != null) {
                    String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes);
                    this.qrWidget.setUrl(dataUrl);
                    this.qrWidget.loadImage(false, false);
                    this.qrKey = key;
                    this.statusText = Component.translatable("concerto.screen.login.qrcode.waiting").getString();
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
        this.host.showToast("✓ " + Component.translatable("concerto.screen.login").getString());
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
                    if (ok) msg = "OK";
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
                this.statusText = "✓ Captcha sent";
            } catch (Exception e) {
                this.statusText = Component.translatable("concerto.fail").getString();
            }
        });
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        ui.fill(screenBounds, 0xA805080D);

        int mw = Math.min(340, screenBounds.w() - 32);
        int mh = Math.min(240, screenBounds.h() - 32);
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillPixelPanel(this.modalRect, UiTheme.RAIL_BG, UiTheme.BORDER_ACCENT, true);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        String title = Component.translatable("concerto.screen.login").getString() + " · "
                + Component.translatable(this.source.labelKey).getString();
        ui.drawEllipsizedText(title, inner.x(), inner.y() + 4, inner.w() - 28, UiTheme.ACCENT_CYAN, false);
        this.btn(ui, new UiRect(inner.right() - 20, inner.y(), 20, 18), "✕", mouseX, mouseY, false, true, this.host::closeModal);

        // Method tabs
        int tabY = inner.y() + 24;
        int tabW = (inner.w() - (this.methods.size() - 1) * 4) / this.methods.size();
        int tx = inner.x();
        for (Method m : this.methods) {
            UiRect tr = new UiRect(tx, tabY, tabW, 18);
            this.btn(ui, tr, Component.translatable(m.labelKey).getString(), mouseX, mouseY,
                    this.activeMethod == m, true, () -> this.selectMethod(m));
            tx += tabW + 4;
        }

        int bodyY = tabY + 26;
        boolean qr = this.isQrMethod(this.activeMethod);
        if (this.field1 != null) {
            this.field1.visible = !qr;
            this.field1.active = !qr;
        }
        if (this.field2 != null) {
            boolean showSecond = this.activeMethod == Method.PASSWORD || this.activeMethod == Method.CAPTCHA;
            this.field2.visible = showSecond;
            this.field2.active = showSecond;
        }

        if (qr) {
            int qrSize = Math.min(104, inner.bottom() - bodyY - 40);
            UiRect qrBox = new UiRect(inner.centerX() - qrSize / 2, bodyY, qrSize, qrSize);
            ui.renderCover(this.qrWidget, qrBox, mouseX, mouseY, delta);
            ui.drawCenteredText(this.statusText, inner.centerX(), qrBox.bottom() + 6, UiTheme.TEXT_SECONDARY, false);
            this.btn(ui, new UiRect(inner.centerX() - 40, inner.bottom() - 20, 80, 20),
                    Component.translatable("concerto.screen.refresh").getString(), mouseX, mouseY, false, !this.qrLoading, this::refreshQr);
        } else if (this.activeMethod == Method.COOKIE) {
            ui.drawText("Cookie Header:", inner.x(), bodyY, UiTheme.TEXT_SECONDARY, false);
            if (this.field1 != null) {
                this.field1.setPosition(inner.x(), bodyY + 14);
                this.field1.setWidth(inner.w());
            }
            ui.drawEllipsizedText(this.statusText, inner.x(), bodyY + 40, inner.w(), UiTheme.ACCENT_AMBER, false);
            this.btn(ui, new UiRect(inner.centerX() - 50, inner.bottom() - 20, 100, 20),
                    Component.translatable("concerto.screen.login.confirm").getString(), mouseX, mouseY, true, !this.busy, this::submitForm);
        } else {
            String l1 = this.activeMethod == Method.CAPTCHA
                    ? Component.translatable("concerto.screen.login.phone").getString()
                    : Component.translatable("concerto.screen.login.username").getString();
            String l2 = this.activeMethod == Method.CAPTCHA
                    ? Component.translatable("concerto.screen.login.captcha").getString()
                    : Component.translatable("concerto.screen.login.password").getString();
            ui.drawText(l1, inner.x(), bodyY, UiTheme.TEXT_SECONDARY, false);
            if (this.field1 != null) {
                int w1 = this.activeMethod == Method.CAPTCHA ? inner.w() - 74 : inner.w();
                this.field1.setPosition(inner.x(), bodyY + 12);
                this.field1.setWidth(w1);
                if (this.activeMethod == Method.CAPTCHA) {
                    String capLbl = this.captchaCooldown > 0 ? (this.captchaCooldown / 20) + "s"
                            : Component.translatable("concerto.screen.login.get_captcha").getString();
                    this.btn(ui, new UiRect(inner.right() - 70, bodyY + 11, 70, 20), capLbl,
                            mouseX, mouseY, false, this.captchaCooldown == 0, this::sendCaptcha);
                }
            }
            ui.drawText(l2, inner.x(), bodyY + 38, UiTheme.TEXT_SECONDARY, false);
            if (this.field2 != null) {
                this.field2.setPosition(inner.x(), bodyY + 50);
                this.field2.setWidth(inner.w());
            }
            ui.drawEllipsizedText(this.statusText, inner.x(), bodyY + 76, inner.w(), UiTheme.ACCENT_AMBER, false);
            this.btn(ui, new UiRect(inner.centerX() - 50, inner.bottom() - 20, 100, 20),
                    Component.translatable("concerto.screen.login.confirm").getString(), mouseX, mouseY, true, !this.busy, this::submitForm);
        }
    }

    private void btn(UiGraphics ui, UiRect r, String label, int mx, int my, boolean active, boolean enabled, Runnable onClick) {
        boolean hov = enabled && r.contains(mx, my);
        ui.fillPixelButton(r, hov, active, enabled);
        int col = !enabled ? UiTheme.TEXT_MUTED : (active ? UiTheme.ACCENT_CYAN : (hov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY));
        ui.drawEllipsizedText(label, r.x() + Math.max(2, (r.w() - ui.fontWidth(label)) / 2), r.centerY() - 4, r.w() - 4, col, false);
        if (enabled && onClick != null) this.clicks.add(Pair.of(r, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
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
        return false; // allow EditBox clicks
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.host.closeModal();
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !this.isQrMethod(this.activeMethod)) {
            this.submitForm();
            return true;
        }
        return false;
    }
}
