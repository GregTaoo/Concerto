package top.gregtao.concerto.screen.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.screen.modern.compat.UiGraphics;
import top.gregtao.concerto.screen.modern.ui.RemoteImage;
import top.gregtao.concerto.screen.modern.ui.UiRect;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Legacy-screen widget around a {@link RemoteImage}: adds the outline and the empty / loading / failed labels.
 */
public class URLImageWidget implements Renderable, LayoutElement, AutoCloseable {

    /** Texture pixels per GUI pixel for images this widget loads itself. */
    private static final int TEXTURE_SCALE = 16;

    protected int width;
    protected int height;
    private int x;
    private int y;
    private final RemoteImage image;
    private final boolean ownsImage;
    private boolean border = true;

    public URLImageWidget(int width, int height, int x, int y, String url) {
        this.height = height;
        this.width = width;
        this.x = x;
        this.y = y;
        this.image = new RemoteImage(width * TEXTURE_SCALE, height * TEXTURE_SCALE);
        this.image.setUrl(url);
        this.ownsImage = true;
    }

    public URLImageWidget(int width, int height, int x, int y, String url, boolean border) {
        this(width, height, x, y, url);
        this.border = border;
    }

    /** Displays an image owned and loaded elsewhere; {@link #close()} leaves it untouched. */
    public URLImageWidget(RemoteImage sharedImage, int width, int height, boolean border) {
        this.width = width;
        this.height = height;
        this.image = sharedImage;
        this.ownsImage = false;
        this.border = border;
    }

    public String getUrl() {
        return this.image.getUrl();
    }

    public void setUrl(String url) {
        this.image.setUrl(url);
    }

    private void syncTextureSize() {
        if (this.ownsImage) this.image.setTextureSize(this.width * TEXTURE_SCALE, this.height * TEXTURE_SCALE);
    }

    public void loadImage() {
        this.loadImage(true, false);
    }

    public void loadImage(boolean useCache, boolean cropCircle) {
        this.syncTextureSize();
        this.image.load(useCache, cropCircle);
    }

    public void loadImageAsync(boolean useCache, boolean cropCircle) {
        ConcertoRunner.run(() -> this.loadImage(useCache, cropCircle));
    }

    public void loadImage(Function<String, byte[]> imageSupplier) {
        this.loadImage(imageSupplier, true);
    }

    public void loadImage(Function<String, byte[]> imageSupplier, boolean useCache) {
        this.syncTextureSize();
        this.image.load(imageSupplier, useCache);
    }

    @Override
    public void close() {
        if (this.ownsImage) this.image.close();
    }

    @Override
    public void extractRenderState(@NotNull GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (this.border) context.outline(this.x, this.y, this.width, this.height, 0xffffffff);
        Font font = Minecraft.getInstance().font;
        if (this.image.isReady()) {
            new UiGraphics(context, font).drawImage(this.image, new UiRect(this.x, this.y, this.width, this.height));
            return;
        }
        String key = switch (this.image.state()) {
            case LOADING -> "concerto.screen.loading";
            case FAILED -> "concerto.fail";
            default -> "concerto.screen.url_image.empty";
        };
        context.centeredText(font, Component.translatable(key),
                this.x + this.width / 2, this.y + (this.height - font.lineHeight) / 2, 0xffffffff);
    }

    @Override
    public void setX(int x) {
        this.x = x;
    }

    @Override
    public void setY(int y) {
        this.y = y;
    }

    @Override
    public int getX() {
        return this.x;
    }

    @Override
    public int getY() {
        return this.y;
    }

    @Override
    public int getWidth() {
        return this.width;
    }

    @Override
    public int getHeight() {
        return this.height;
    }

    public void setSize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    @Override
    public void visitWidgets(Consumer<AbstractWidget> consumer) {
    }
}
