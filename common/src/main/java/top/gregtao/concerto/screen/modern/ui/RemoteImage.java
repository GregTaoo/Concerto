package top.gregtao.concerto.screen.modern.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import top.gregtao.concerto.ConcertoClient;
import top.gregtao.concerto.core.Concerto;
import top.gregtao.concerto.core.config.CacheManager;
import top.gregtao.concerto.core.util.ConcertoRunner;
import top.gregtao.concerto.core.util.HashUtil;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.Base64;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * A remote (or data: URL) image backed by a dynamic GUI texture.
 *
 * <p>Downloading, decoding and caching run on the caller's thread (use {@link #loadAsync} from the
 * render thread); the texture itself is only created, replaced and released on the render thread.
 * Every load and {@link #close()} starts a new generation, so a download that finishes after the image
 * was closed or reloaded is discarded instead of registering an orphaned texture.</p>
 */
public final class RemoteImage implements AutoCloseable {

    /** Upper bound for either texture dimension; keeps a single cover at most 1 MiB of texture memory. */
    public static final int MAX_TEXTURE_SIZE = 512;

    private static final AtomicInteger NEXT_ID = new AtomicInteger();

    public enum State {
        EMPTY,
        LOADING,
        READY,
        FAILED
    }

    private final ResourceLocation textureId =
            ResourceLocation.fromNamespaceAndPath(Concerto.MOD_ID, "remote_image_" + NEXT_ID.getAndIncrement());
    private final AtomicInteger generation = new AtomicInteger();
    private volatile String url;
    private volatile State state = State.EMPTY;
    private volatile int textureWidth;
    private volatile int textureHeight;
    /** Render thread only. */
    private DynamicTexture texture;

    public RemoteImage(int textureWidth, int textureHeight) {
        this.setTextureSize(textureWidth, textureHeight);
    }

    public ResourceLocation textureId() {
        return this.textureId;
    }

    public State state() {
        return this.state;
    }

    /** Render thread only: whether {@link #textureId()} currently refers to a loaded texture. */
    public boolean isReady() {
        return this.state == State.READY && this.texture != null;
    }

    public String getUrl() {
        return this.url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public int textureWidth() {
        return this.textureWidth;
    }

    public int textureHeight() {
        return this.textureHeight;
    }

    /** Resolution used by the next load; clamped to [1, {@link #MAX_TEXTURE_SIZE}]. */
    public void setTextureSize(int width, int height) {
        this.textureWidth = Math.max(1, Math.min(MAX_TEXTURE_SIZE, width));
        this.textureHeight = Math.max(1, Math.min(MAX_TEXTURE_SIZE, height));
    }

    public void loadAsync(boolean useCache, boolean cropCircle) {
        int gen = this.beginLoad();
        if (gen < 0) return;
        String target = this.url;
        ConcertoRunner.run(() -> this.load(gen, target, RemoteImage::readImageFromUrl, useCache, cropCircle));
    }

    /** Blocking load; call it from a worker thread, never from the render thread. */
    public void load(boolean useCache, boolean cropCircle) {
        int gen = this.beginLoad();
        if (gen < 0) return;
        this.load(gen, this.url, RemoteImage::readImageFromUrl, useCache, cropCircle);
    }

    /** Blocking load with custom image bytes, e.g. a login QR code fetched with session headers. */
    public void load(Function<String, byte[]> imageSupplier, boolean useCache) {
        int gen = this.beginLoad();
        if (gen < 0) return;
        this.load(gen, this.url, u -> {
            byte[] bytes = imageSupplier.apply(u);
            if (bytes == null) throw new IOException("No image data: " + u);
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) throw new IOException("Unsupported image format: " + u);
            return image;
        }, useCache, false);
    }

    private int beginLoad() {
        if (this.url == null) return -1;
        this.state = State.LOADING;
        return this.generation.incrementAndGet();
    }

    @FunctionalInterface
    private interface ImageReader {
        BufferedImage read(String url) throws IOException;
    }

    private void load(int gen, String target, ImageReader reader, boolean useCache, boolean cropCircle) {
        try {
            int w = this.textureWidth, h = this.textureHeight;
            String cacheName = cacheFileName(target);
            BufferedImage image;
            if (useCache && CacheManager.IMAGE_CACHE_MANAGER.exists(cacheName)) {
                image = resizeImage(ImageIO.read(CacheManager.IMAGE_CACHE_MANAGER.getChild(cacheName)), w, h);
            } else {
                image = resizeImage(reader.read(target), w, h);
                if (useCache) writeCacheFile(cacheName, image);
            }
            if (cropCircle) image = cropCircleImage(image);
            this.upload(gen, toNativeImage(image));
        } catch (IOException | RuntimeException e) {
            ConcertoClient.LOGGER.error("Error while loading image: {}", target, e);
            if (this.generation.get() == gen) this.state = State.FAILED;
        }
    }

    private void upload(int gen, NativeImage nativeImage) {
        Minecraft.getInstance().execute(() -> {
            if (this.generation.get() != gen) {
                nativeImage.close();
                return;
            }
            // register() closes the texture previously bound to this id
            this.texture = new DynamicTexture(this.textureId::toString, nativeImage);
            Minecraft.getInstance().getTextureManager().register(this.textureId, this.texture);
            this.state = State.READY;
        });
    }

    /**
     * Drops the texture and cancels in-flight loads. The image stays reusable: a later load simply
     * starts a new generation.
     */
    @Override
    public void close() {
        this.generation.incrementAndGet();
        this.state = State.EMPTY;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            this.releaseTexture();
        } else {
            mc.execute(this::releaseTexture);
        }
    }

    private void releaseTexture() {
        if (this.texture == null) return;
        this.texture = null;
        // release() also closes the texture; closing it again here would be a double free
        Minecraft.getInstance().getTextureManager().release(this.textureId);
    }

    public static String cacheFileName(String url) {
        return url == null ? null : HashUtil.md5(url) + ".png";
    }

    public static BufferedImage resizeImage(BufferedImage originalImage, int targetWidth, int targetHeight) {
        int sourceWidth = originalImage.getWidth();
        int sourceHeight = originalImage.getHeight();
        if (sourceWidth == targetWidth && sourceHeight == targetHeight) return originalImage;

        int sourceSize = Math.min(sourceWidth, sourceHeight);
        int sourceX = (sourceWidth - sourceSize) / 2;
        int sourceY = (sourceHeight - sourceSize) / 2;
        BufferedImage outputImage = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = outputImage.createGraphics();
        graphics.drawImage(originalImage, 0, 0, targetWidth, targetHeight,
                sourceX, sourceY, sourceX + sourceSize, sourceY + sourceSize, null);
        graphics.dispose();
        return outputImage;
    }

    public static BufferedImage cropCircleImage(BufferedImage inputImage) {
        int width = inputImage.getWidth();
        int height = inputImage.getHeight();
        int diameter = Math.min(width, height);

        BufferedImage output = new BufferedImage(diameter, diameter, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = output.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setClip(new Ellipse2D.Float(0, 0, diameter, diameter));
        g2.drawImage(inputImage, -(width - diameter) / 2, -(height - diameter) / 2, null);
        g2.dispose();
        return output;
    }

    public static NativeImage toNativeImage(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
    }

    public static BufferedImage readImageFromUrl(String url) throws IOException {
        if (url.regionMatches(true, 0, "data:", 0, 5)) {
            // Embedded artwork of local files; java.net.URL has no data: handler
            int comma = url.indexOf(',');
            if (comma < 0 || !url.substring(0, comma).endsWith(";base64")) {
                throw new IOException("Unsupported data URL");
            }
            try {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(
                        Base64.getMimeDecoder().decode(url.substring(comma + 1))));
                if (image == null) throw new IOException("Unsupported embedded image format");
                return image;
            } catch (IllegalArgumentException e) {
                throw new IOException("Malformed data URL", e);
            }
        }
        for (int i = 0; i < 5; ++i) {
            try {
                BufferedImage image = ImageIO.read(URI.create(url).toURL());
                if (image != null) return image;
            } catch (Exception e) {
                ConcertoClient.LOGGER.warn("Error reading image from URL: {}", url);
            }
        }
        throw new IOException("Error reading image from URL: " + url);
    }

    private static void writeCacheFile(String fileName, BufferedImage image) throws IOException {
        if (fileName == null) return;
        // JPEG has no alpha channel: flatten onto white first
        BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgbImage.createGraphics();
        g.drawImage(image, 0, 0, Color.WHITE, null);
        g.dispose();

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) throw new IllegalStateException("No JPEG writers available");
        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.8f);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(outputStream)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(rgbImage, null, null), param);
        } finally {
            writer.dispose();
        }
        CacheManager.IMAGE_CACHE_MANAGER.addFile(fileName, new ByteArrayInputStream(outputStream.toByteArray()));
    }

}
