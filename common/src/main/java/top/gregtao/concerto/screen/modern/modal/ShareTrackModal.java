package top.gregtao.concerto.screen.modern.modal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import top.gregtao.concerto.core.music.Music;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.Pair;
import top.gregtao.concerto.network.ClientMusicNetworkHandler;
import top.gregtao.concerto.network.MusicDataPacket;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Clean inline modal for choosing who to share a track with (@a or any online player).
 */
public class ShareTrackModal implements WorkspacePane {

    private final WorkspaceHost host;
    private final Music music;
    private final List<Pair<UiRect, Runnable>> clicks = new ArrayList<>();

    private EditBox targetBox;
    private UiRect modalRect = new UiRect(0, 0, 0, 0);

    public ShareTrackModal(WorkspaceHost host, Music music) {
        this.host = host;
        this.music = music;
    }

    @Override
    public void onActivate(WorkspaceHost host) {
        this.targetBox = new EditBox(Minecraft.getInstance().font, 0, 0, 220, 12,
                Component.translatable("concerto.modern.share.target_hint"));
        this.targetBox.setMaxLength(64);
        this.targetBox.setValue("@a");
        host.registerEditBox(this.targetBox);
        host.focusEditBox(this.targetBox);
    }

    @Override
    public void onDeactivate(WorkspaceHost host) {
        if (this.targetBox != null) {
            host.removeEditBox(this.targetBox);
            this.targetBox = null;
        }
    }

    private List<String> onlineTargets() {
        List<String> list = new ArrayList<>();
        list.add("@a");
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        String selfName = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.getName().getString() : "";
        if (conn != null) {
            for (PlayerInfo info : conn.getListedOnlinePlayers()) {
                String name = info.getProfile().getName();
                if (name != null && !name.isEmpty() && !name.equals(selfName) && !list.contains(name)) {
                    list.add(name);
                    if (list.size() >= 8) break;
                }
            }
        }
        return list;
    }

    private void sendShare() {
        if (this.targetBox == null) return;
        String target = this.targetBox.getValue().trim();
        if (target.isEmpty()) return;
        String title = this.music.getMeta() != null ? this.music.getMeta().title() : "";
        this.host.closeModal();
        ConcertoRunner.run(() -> {
            try {
                ClientMusicNetworkHandler.sendC2SMusicData(new MusicDataPacket(this.music, target, false));
                this.host.showToast(Component.translatable("concerto.share.sent").getString());
            } catch (Exception e) {
                this.host.showToast(Component.translatable("concerto.share.error", title).getString());
            }
        });
    }

    @Override
    public void render(UiGraphics ui, UiRect screenBounds, int mouseX, int mouseY, float delta) {
        this.clicks.clear();
        ui.fill(screenBounds, UiTheme.MODAL_DIM);

        List<String> targets = this.onlineTargets();
        int mw = Math.min(320, screenBounds.w() - 32);
        int mh = targets.size() > 1 ? 132 : 106;
        this.modalRect = new UiRect(screenBounds.centerX() - mw / 2, screenBounds.centerY() - mh / 2, mw, mh);
        ui.fillSurface(this.modalRect, UiTheme.SURFACE_MODAL, UiTheme.BORDER_HOVER);

        UiRect inner = this.modalRect.inset(UiTheme.SPACE_MD);
        String trackTitle = this.music.getMeta() != null ? this.music.getMeta().title() : "";
        String headerTitle = Component.translatable("concerto.modern.share").getString()
                + (trackTitle.isEmpty() ? "" : " · " + trackTitle);
        UiRect headRow = new UiRect(inner.x(), inner.y(), inner.w(), 18);
        ui.drawEllipsizedText(headerTitle, headRow.x(), ui.textCenterY(headRow), headRow.w() - 24, UiTheme.TEXT_PRIMARY, true);

        UiRect closeBtn = new UiRect(headRow.right() - 18, headRow.y(), 18, 18);
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        if (closeHov) ui.fill(closeBtn, UiTheme.SURFACE_HOVER);
        UiIcons.drawClose(ui, closeBtn.centerX(), closeBtn.centerY(), closeHov ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED);
        this.clicks.add(Pair.of(closeBtn, this.host::closeModal));

        int y = inner.y() + 24;
        // Quick-select chips (@a + online players)
        int cx = inner.x();
        String curVal = this.targetBox != null ? this.targetBox.getValue().trim() : "";
        for (String target : targets) {
            String lbl = target.equals("@a")
                    ? Component.translatable("concerto.modern.share.all_players").getString()
                    : target;
            int cw = Math.min(110, ui.fontWidth(lbl) + 12);
            if (cx + cw > inner.right()) break;
            UiRect chip = new UiRect(cx, y, cw, 18);
            ui.drawButton(chip, lbl, chip.contains(mouseX, mouseY), target.equals(curVal), true);
            this.clicks.add(Pair.of(chip, () -> {
                if (this.targetBox != null) this.targetBox.setValue(target);
            }));
            cx += cw + 4;
        }

        int inputY = y + 24;
        UiRect inputRect = new UiRect(inner.x(), inputY, inner.w(), UiTheme.CONTROL_HEIGHT);
        ui.drawInputBox(inputRect, this.targetBox, Component.translatable("concerto.modern.share.target_hint").getString());

        int btnY = inner.bottom() - UiTheme.CONTROL_HEIGHT;
        int btnW = (inner.w() - 6) / 2;
        UiRect sendBtn = new UiRect(inner.x(), btnY, btnW, UiTheme.CONTROL_HEIGHT);
        UiRect cancelBtn = new UiRect(inner.right() - btnW, btnY, btnW, UiTheme.CONTROL_HEIGHT);
        ui.drawButton(sendBtn, Component.translatable("concerto.modern.share").getString(),
                sendBtn.contains(mouseX, mouseY), true, true);
        ui.drawButton(cancelBtn, CommonComponents.GUI_CANCEL.getString(),
                cancelBtn.contains(mouseX, mouseY), false, true);
        this.clicks.add(Pair.of(sendBtn, this::sendShare));
        this.clicks.add(Pair.of(cancelBtn, this.host::closeModal));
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
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            this.sendShare();
            return true;
        }
        return false;
    }
}
