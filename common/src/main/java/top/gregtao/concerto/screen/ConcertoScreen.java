package top.gregtao.concerto.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import top.gregtao.concerto.core.room.MusicRoom;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ConcertoScreen extends Screen {
    public static final int STANDARD_CONTENT_MARGIN = 20;
    protected static final int STANDARD_ACTION_GAP = 2;
    private final Screen parent;
    private MultiLineTextWidget message;
    private int alertGeneration = 0;

    public static Component getTextWithColor(Component text, ChatFormatting color) {
        List<Component> textList = text.toFlatList(Style.EMPTY.withColor(color));
        return textList.isEmpty() ? text : textList.get(0);
    }

    protected static Component playActionLabel() {
        return Component.translatable(MusicRoom.clientGetState() == MusicRoom.ClientState.MUSIC_AGENT
                ? "concerto.screen.request" : "concerto.screen.play");
    }

    public ConcertoScreen(Component title, Screen parent) {
        super(getTextWithColor(title, ChatFormatting.DARK_AQUA));
        this.parent = parent;
    }
    protected final int standardContentX() {
        return STANDARD_CONTENT_MARGIN;
    }

    protected final int standardContentRight() {
        return this.width - STANDARD_CONTENT_MARGIN;
    }

    protected final int standardContentWidth() {
        return this.width - STANDARD_CONTENT_MARGIN * 2;
    }

    protected final int standardBottomActionY() {
        return this.height - 30;
    }


    // Callable from any thread. Each alert supersedes the previous one; an
    // older alert's expiry timer must not clear a newer alert early.
    public void displayAlert(Component text) {
        Minecraft.getInstance().execute(() -> {
            this.message.setMessage(text);
            this.initTabNavigation();
            this.message.visible = true;
            int generation = ++this.alertGeneration;
            CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(() -> Minecraft.getInstance().execute(() -> {
                if (generation != this.alertGeneration) return;
                this.message.setMessage(Component.empty());
                this.message.visible = false;
            }));
        });
    }

    @Override
    protected void init() {
        super.init();

        if (!(this instanceof AcknowledgmentScreen)) {
            Component text = Component.translatable("concerto.donate");
            int width = this.font.width(text);
            this.addRenderableWidget(
                    new PlainTextButton(this.width - 5 - width, 5, width,
                            this.font.lineHeight,
                            text, button -> Minecraft.getInstance().setScreen(new AcknowledgmentScreen(this)),
                            this.font)
            );
        }

        this.message = this.addWidget(new MultiLineTextWidget(
                Component.empty(), this.font).setCentered(true));
        this.message.visible = false;
        this.initTabNavigation();
    }

    protected void initTabNavigation() {
        if (this.message != null) {
            this.message.setMaxWidth(this.width - 24);
            this.message.setPosition(this.width / 2 - this.message.getWidth() / 2,
                    this.height / 2 - this.font.lineHeight / 2);
        }
    }

    protected Screen getParent() {
        return this.parent;
    }

    @Override
    public void onClose() {
        // Don't call Screen#onClose: it sets the screen to null first, which grabs
        // the mouse in-game and recenters the cursor before the parent reopens
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    public void render(GuiGraphics matrices, int mouseX, int mouseY, float delta) {
        // Unlike newer versions, Screen.render does not draw a background in 1.20.1.
        this.renderBackground(matrices);
        this.renderWidgets(matrices, mouseX, mouseY, delta);
    }

    /** Renders Screen-managed controls after manually rendered list content. */
    protected final void renderWidgets(GuiGraphics matrices, int mouseX, int mouseY, float delta) {
        super.render(matrices, mouseX, mouseY, delta);
        matrices.drawCenteredString(this.font, this.title, this.width / 2, 5, 0xffffffff);
        if (this.message.visible) {
            // FocusableTextWidget is 1.20.3+; reproduce its backdrop panel by hand
            matrices.fill(this.message.getX() - 12, this.message.getY() - 12,
                    this.message.getX() + this.message.getWidth() + 12,
                    this.message.getY() + this.message.getHeight() + 12, 0xA0000000);
        }
        this.message.render(matrices, mouseX, mouseY, delta);
    }
}
