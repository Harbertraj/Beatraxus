package com.beatraxus.app.util.patch;

import java.io.IOException;
import java.io.InputStream;

/**
 * Small bzip2 decompressor for one bzip2 stream (what BSDIFF40 patches contain).
 * Randomised blocks (an obsolete bzip2 0.9.0 feature) are not supported. The per-block CRC is not checked:
 * the caller verifies the SHA-256 of the final result instead.
 */
final class Bzip2InputStream extends InputStream {
    private static final int MAX_CODE_LEN = 20;
    private static final int GROUP_SIZE = 50;

    private final InputStream in;
    private final byte[] inBuf = new byte[64 * 1024];
    private int inPos;
    private int inLen;
    private long bitBuf;
    private int bitCount;

    private final int blockSizeMax;
    private int[] tt;

    private boolean streamEnded;
    private boolean blockDone = true;
    private int blockLen;
    private int outCount;
    private int tPos;

    // Run-length (first stage) decoding state.
    private int lastByte = -1;
    private int runLen;
    private int repeatByte;
    private int pendingRepeat;

    // Per-block Huffman state.
    private byte[] selectors;
    private int nSelectors;
    private int groupNo;
    private int groupPos;
    private int curGroup;
    private final int[][] limit = new int[6][MAX_CODE_LEN + 2];
    private final int[][] base = new int[6][MAX_CODE_LEN + 2];
    private final int[][] perm = new int[6][258];
    private final int[] minLen = new int[6];

    Bzip2InputStream(InputStream in) throws IOException {
        this.in = in;
        if (readBits(8) != 'B' || readBits(8) != 'Z' || readBits(8) != 'h') {
            throw new IOException("Not a bzip2 stream");
        }
        int level = readBits(8) - '0';
        if (level < 1 || level > 9) throw new IOException("Bad bzip2 block size");
        blockSizeMax = level * 100000;
    }

    private int readByte() throws IOException {
        if (inPos >= inLen) {
            inLen = in.read(inBuf, 0, inBuf.length);
            inPos = 0;
            if (inLen <= 0) {
                inLen = 0;
                return -1;
            }
        }
        return inBuf[inPos++] & 0xff;
    }

    private void fill(int n) throws IOException {
        while (bitCount < n) {
            int b = readByte();
            if (b < 0) throw new IOException("Unexpected end of bzip2 data");
            bitBuf = (bitBuf << 8) | b;
            bitCount += 8;
        }
    }

    private int readBits(int n) throws IOException {
        fill(n);
        bitCount -= n;
        int r = (int) ((bitBuf >>> bitCount) & ((1L << n) - 1));
        bitBuf &= (1L << bitCount) - 1;
        return r;
    }

    /** Reads the next block. Returns false when the end-of-stream marker was reached. */
    private boolean readBlock() throws IOException {
        int magicHi = readBits(24);
        int magicLo = readBits(24);
        if (magicHi == 0x177245 && magicLo == 0x385090) {
            readBits(16);
            readBits(16); // combined CRC
            streamEnded = true;
            return false;
        }
        if (magicHi != 0x314159 || magicLo != 0x265359) throw new IOException("Bad bzip2 block header");
        readBits(16);
        readBits(16); // block CRC
        if (readBits(1) != 0) throw new IOException("Randomised bzip2 blocks are not supported");
        int origPtr = readBits(24);

        // Which byte values are used.
        int used16 = readBits(16);
        byte[] mtf = new byte[256];
        int nInUse = 0;
        for (int i = 0; i < 16; i++) {
            if ((used16 & (0x8000 >> i)) != 0) {
                int bits = readBits(16);
                for (int j = 0; j < 16; j++) {
                    if ((bits & (0x8000 >> j)) != 0) mtf[nInUse++] = (byte) (i * 16 + j);
                }
            }
        }
        if (nInUse == 0) throw new IOException("Bad bzip2 symbol map");
        final int alphaSize = nInUse + 2;
        final int eob = nInUse + 1;

        int nGroups = readBits(3);
        if (nGroups < 2 || nGroups > 6) throw new IOException("Bad bzip2 table count");
        nSelectors = readBits(15);
        if (nSelectors < 1) throw new IOException("Bad bzip2 selector count");
        if (selectors == null || selectors.length < nSelectors) selectors = new byte[nSelectors];
        byte[] pos = new byte[nGroups];
        for (int i = 0; i < nGroups; i++) pos[i] = (byte) i;
        for (int i = 0; i < nSelectors; i++) {
            int j = 0;
            while (readBits(1) == 1) {
                if (++j >= nGroups) throw new IOException("Bad bzip2 selector");
            }
            byte v = pos[j];
            while (j > 0) {
                pos[j] = pos[j - 1];
                j--;
            }
            pos[0] = v;
            selectors[i] = v;
        }

        // Huffman code lengths -> decode tables.
        int[] len = new int[alphaSize];
        for (int t = 0; t < nGroups; t++) {
            int curr = readBits(5);
            for (int i = 0; i < alphaSize; i++) {
                while (true) {
                    if (curr < 1 || curr > MAX_CODE_LEN) throw new IOException("Bad bzip2 code length");
                    if (readBits(1) == 0) break;
                    curr += (readBits(1) == 0) ? 1 : -1;
                }
                len[i] = curr;
            }
            buildTable(t, len, alphaSize);
        }

        // Decode symbols (Huffman -> move-to-front -> zero-run lengths).
        if (tt == null) tt = new int[blockSizeMax];
        int[] unzftab = new int[256];
        int nblock = 0;
        groupNo = -1;
        groupPos = 0;
        int sym = nextSymbol(eob);
        while (sym != eob) {
            if (sym <= 1) {
                int es = -1;
                int n = 1;
                do {
                    if (n >= 2 * 1024 * 1024) throw new IOException("Bad bzip2 run");
                    es += (sym + 1) * n;
                    n <<= 1;
                    sym = nextSymbol(eob);
                } while (sym <= 1);
                es++;
                int uc = mtf[0] & 0xff;
                if (nblock + es > blockSizeMax) throw new IOException("bzip2 block overflow");
                unzftab[uc] += es;
                while (es-- > 0) tt[nblock++] = uc;
            } else {
                if (nblock >= blockSizeMax) throw new IOException("bzip2 block overflow");
                int idx = sym - 1;
                byte v = mtf[idx];
                System.arraycopy(mtf, 0, mtf, 1, idx);
                mtf[0] = v;
                int uc = v & 0xff;
                unzftab[uc]++;
                tt[nblock++] = uc;
                sym = nextSymbol(eob);
            }
        }
        if (nblock == 0 || origPtr >= nblock) throw new IOException("Bad bzip2 block");

        // Inverse Burrows-Wheeler transform.
        int[] cftab = new int[257];
        for (int i = 0; i < 256; i++) cftab[i + 1] = cftab[i] + unzftab[i];
        for (int i = 0; i < nblock; i++) {
            int uc = tt[i] & 0xff;
            tt[cftab[uc]] |= i << 8;
            cftab[uc]++;
        }
        tPos = tt[origPtr] >>> 8;
        blockLen = nblock;
        outCount = 0;
        lastByte = -1;
        runLen = 0;
        pendingRepeat = 0;
        return true;
    }

    private void buildTable(int t, int[] length, int alphaSize) throws IOException {
        int min = 32;
        int max = 0;
        for (int i = 0; i < alphaSize; i++) {
            if (length[i] > max) max = length[i];
            if (length[i] < min) min = length[i];
        }
        minLen[t] = min;
        int[] b = base[t];
        int[] l = limit[t];
        int[] p = perm[t];
        int pp = 0;
        for (int i = min; i <= max; i++) {
            for (int j = 0; j < alphaSize; j++) if (length[j] == i) p[pp++] = j;
        }
        java.util.Arrays.fill(b, 0);
        java.util.Arrays.fill(l, 0);
        for (int i = 0; i < alphaSize; i++) b[length[i] + 1]++;
        for (int i = 1; i < b.length; i++) b[i] += b[i - 1];
        int vec = 0;
        for (int i = min; i <= max; i++) {
            vec += b[i + 1] - b[i];
            l[i] = vec - 1;
            vec <<= 1;
        }
        for (int i = min + 1; i <= max; i++) b[i] = ((l[i - 1] + 1) << 1) - b[i];
        // Codes longer than max never match: make their limit unreachable.
        for (int i = max + 1; i < l.length; i++) l[i] = Integer.MAX_VALUE;
    }

    private int nextSymbol(int eob) throws IOException {
        if (groupPos == 0) {
            if (++groupNo >= nSelectors) throw new IOException("bzip2 selectors exhausted");
            groupPos = GROUP_SIZE;
            curGroup = selectors[groupNo];
        }
        groupPos--;
        final int g = curGroup;
        fill(MAX_CODE_LEN);
        int zn = minLen[g];
        int zvec = (int) ((bitBuf >>> (bitCount - zn)) & ((1L << zn) - 1));
        final int[] l = limit[g];
        while (zvec > l[zn]) {
            if (++zn > MAX_CODE_LEN) throw new IOException("Bad bzip2 Huffman code");
            zvec = (int) ((bitBuf >>> (bitCount - zn)) & ((1L << zn) - 1));
        }
        bitCount -= zn;
        bitBuf &= (1L << bitCount) - 1;
        int idx = zvec - base[g][zn];
        if (idx < 0 || idx >= 258) throw new IOException("Bad bzip2 Huffman code");
        return perm[g][idx];
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int n = read(one, 0, 1);
        return n <= 0 ? -1 : one[0] & 0xff;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) return 0;
        int n = 0;
        while (n < len) {
            if (pendingRepeat > 0) {
                b[off + n++] = (byte) repeatByte;
                pendingRepeat--;
                continue;
            }
            if (blockDone) {
                if (streamEnded) break;
                if (!readBlock()) break;
                blockDone = false;
                continue;
            }
            if (outCount >= blockLen) {
                blockDone = true;
                continue;
            }
            outCount++;
            tPos = tt[tPos];
            int ch = tPos & 0xff;
            tPos >>>= 8;
            if (runLen == 4) {
                repeatByte = lastByte;
                pendingRepeat = ch;
                runLen = 0;
                lastByte = -1;
                continue;
            }
            if (ch == lastByte) {
                runLen++;
            } else {
                runLen = 1;
                lastByte = ch;
            }
            b[off + n++] = (byte) ch;
        }
        return n == 0 ? -1 : n;
    }

    @Override
    public void close() throws IOException {
        in.close();
    }
}
