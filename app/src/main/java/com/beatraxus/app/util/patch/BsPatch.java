package com.beatraxus.app.util.patch;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/**
 * Applies a BSDIFF40 patch (the format used by the release workflow's APK patches) to an old file and writes
 * the new file. Pure Java, no native code. The caller must check the SHA-256 of the result.
 */
public final class BsPatch {
    public interface Progress {
        void onProgress(long done, long total);
    }

    private static final long MAX_NEW_SIZE = 1L << 31; // 2 GiB, far above any APK

    private BsPatch() {}

    public static void apply(File oldFile, File patchFile, File newFile, Progress progress) throws IOException {
        List<Closeable> open = new ArrayList<>();
        boolean ok = false;
        try {
            RandomAccessFile patch = new RandomAccessFile(patchFile, "r");
            open.add(patch);
            byte[] header = new byte[32];
            patch.readFully(header);
            String magic = new String(header, 0, 8, "US-ASCII");
            if (!"BSDIFF40".equals(magic)) throw new IOException("Not a BSDIFF40 patch");
            long ctrlLen = offtin(header, 8);
            long diffLen = offtin(header, 16);
            long newSize = offtin(header, 24);
            long patchSize = patch.length();
            if (ctrlLen < 0 || diffLen < 0 || newSize < 0 || newSize > MAX_NEW_SIZE
                    || 32 + ctrlLen + diffLen > patchSize) {
                throw new IOException("Corrupt patch header");
            }

            InputStream ctrl = new Bzip2InputStream(slice(patchFile, 32, ctrlLen, open));
            InputStream diff = new Bzip2InputStream(slice(patchFile, 32 + ctrlLen, diffLen, open));
            InputStream extra = new Bzip2InputStream(
                    slice(patchFile, 32 + ctrlLen + diffLen, patchSize - 32 - ctrlLen - diffLen, open));
            open.add(ctrl);
            open.add(diff);
            open.add(extra);

            RandomAccessFile old = new RandomAccessFile(oldFile, "r");
            open.add(old);
            long oldSize = old.length();

            OutputStream out = new BufferedOutputStream(new FileOutputStream(newFile), 1 << 16);
            open.add(out);

            byte[] buf = new byte[64 * 1024];
            byte[] oldBuf = new byte[64 * 1024];
            byte[] c = new byte[24];
            long oldPos = 0;
            long newPos = 0;
            while (newPos < newSize) {
                readFully(ctrl, c, 24);
                long x = offtin(c, 0);
                long y = offtin(c, 8);
                long z = offtin(c, 16);
                if (x < 0 || y < 0 || x > newSize - newPos || y > newSize - newPos - x) {
                    throw new IOException("Corrupt patch control data");
                }

                long remaining = x;
                while (remaining > 0) {
                    int n = (int) Math.min(remaining, buf.length);
                    readFully(diff, buf, n);
                    long start = Math.max(oldPos, 0);
                    long end = Math.min(oldPos + n, oldSize);
                    if (end > start) {
                        int cnt = (int) (end - start);
                        old.seek(start);
                        old.readFully(oldBuf, 0, cnt);
                        int off = (int) (start - oldPos);
                        for (int i = 0; i < cnt; i++) buf[off + i] += oldBuf[i];
                    }
                    out.write(buf, 0, n);
                    oldPos += n;
                    newPos += n;
                    remaining -= n;
                }

                remaining = y;
                while (remaining > 0) {
                    int n = (int) Math.min(remaining, buf.length);
                    readFully(extra, buf, n);
                    out.write(buf, 0, n);
                    newPos += n;
                    remaining -= n;
                }
                if (Math.abs(z) > (1L << 40) || Math.abs(oldPos) > (1L << 40)) {
                    throw new IOException("Corrupt patch offset");
                }
                oldPos += z;
                if (progress != null) progress.onProgress(newPos, newSize);
            }
            out.flush();
            ok = true;
        } finally {
            IOException failure = null;
            for (int i = open.size() - 1; i >= 0; i--) {
                try {
                    open.get(i).close();
                } catch (IOException e) {
                    if (failure == null) failure = e;
                }
            }
            if (!ok) {
                //noinspection ResultOfMethodCallIgnored
                newFile.delete();
            } else if (failure != null) {
                newFile.delete();
                throw failure;
            }
        }
    }

    private static InputStream slice(File file, long offset, long length, List<Closeable> open) throws IOException {
        FileInputStream fis = new FileInputStream(file);
        open.add(fis);
        fis.getChannel().position(offset);
        return new Limited(fis, length);
    }

    private static void readFully(InputStream in, byte[] b, int n) throws IOException {
        int done = 0;
        while (done < n) {
            int r = in.read(b, done, n - done);
            if (r < 0) throw new IOException("Patch data ended early");
            done += r;
        }
    }

    /** Sign-and-magnitude little-endian 64-bit integer, as used by bsdiff. */
    static long offtin(byte[] b, int o) {
        long y = b[o + 7] & 0x7f;
        for (int i = 6; i >= 0; i--) y = y * 256 + (b[o + i] & 0xff);
        if ((b[o + 7] & 0x80) != 0) y = -y;
        return y;
    }

    private static final class Limited extends InputStream {
        private final InputStream in;
        private long left;

        Limited(InputStream in, long left) {
            this.in = in;
            this.left = left;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n <= 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int r = in.read(b, off, (int) Math.min(len, left));
            if (r > 0) left -= r;
            return r;
        }

        @Override
        public void close() {}
    }
}
