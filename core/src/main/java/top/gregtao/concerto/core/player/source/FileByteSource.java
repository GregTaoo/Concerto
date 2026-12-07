package top.gregtao.concerto.core.player.source;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Uses {@link RandomAccessFile} instead of a {@code FileChannel}, whose reads
 * close the whole channel when the reading thread is interrupted.
 */
public class FileByteSource implements AudioByteSource {

    private final RandomAccessFile file;
    private final long length;

    public FileByteSource(File file) throws IOException {
        this.file = new RandomAccessFile(file, "r");
        this.length = this.file.length();
    }

    @Override
    public int read(long position, byte[] buffer, int offset, int length) throws IOException {
        if (position >= this.length) return -1;
        synchronized (this.file) {
            this.file.seek(position);
            return this.file.read(buffer, offset, length);
        }
    }

    @Override
    public long length() {
        return this.length;
    }

    @Override
    public long availableTo() {
        return this.length;
    }

    @Override
    public boolean isComplete() {
        return true;
    }

    @Override
    public boolean awaitAvailable(long position, int count, long timeoutMillis) {
        return true;
    }

    @Override
    public void close() throws IOException {
        synchronized (this.file) {
            this.file.close();
        }
    }
}
