package com.mivorashop.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java ISO/IEC 18004 QR Code (Byte mode, ECC Level L, Versions 1..10) SVG renderer.
 * Zero external dependencies. Encodes real scannable UPI Intent payment URIs per order.
 */
@Service
public class QrCodeSvgService {

    // Total codewords & ECC codewords per block & number of blocks (ECC Level L, single-block V1..V6 + V7..V10)
    // For versions 1..10: {version, totalDataCw, ecCwPerBlock, numBlocksG1, dataCwG1, numBlocksG2, dataCwG2}
    private static final int[][] VERSION_PARAMS = {
            null,
            {1,  19,  7, 1, 19, 0,  0},
            {2,  34, 10, 1, 34, 0,  0},
            {3,  55, 15, 1, 55, 0,  0},
            {4,  80, 20, 1, 80, 0,  0},
            {5, 108, 26, 1, 108, 0,  0},
            {6, 136, 18, 2, 68, 0,  0},
            {7, 156, 20, 2, 78, 0,  0},
            {8, 194, 24, 2, 97, 0,  0},
            {9, 232, 30, 2, 116, 0,  0},
            {10, 274, 18, 2, 68, 2, 69}
    };

    private static final int[][] ALIGN_CENTERS = {
            null, {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34},
            {6, 22, 38}, {6, 24, 42}, {6, 26, 46}, {6, 28, 50}
    };

    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            EXP[i + 255] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11d;
        }
    }

    public String renderSvg(String payload, int pixelSize) {
        boolean[][] matrix = encode(payload);
        int n = matrix.length;
        int quiet = 4;
        int total = n + quiet * 2;
        StringBuilder path = new StringBuilder();
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (matrix[r][c]) {
                    path.append("M").append(c + quiet).append(",").append(r + quiet).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + total + " " + total
                + "\" width=\"" + pixelSize + "\" height=\"" + pixelSize
                + "\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"Dynamic UPI QR Code\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#FFFFFF\"/>"
                + "<path d=\"" + path + "\" fill=\"#064E3B\"/>"
                + "</svg>";
    }

    public boolean[][] encode(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int version = pickVersion(data.length);
        int[] p = VERSION_PARAMS[version];
        int dataCapBits = p[1] * 8;

        // Build bit buffer (Byte mode: 0100)
        List<Boolean> bits = new ArrayList<>();
        appendBits(bits, 0b0100, 4);
        appendBits(bits, data.length, version <= 9 ? 8 : 16);
        for (byte b : data) appendBits(bits, b & 0xFF, 8);
        int terminator = Math.min(4, dataCapBits - bits.size());
        appendBits(bits, 0, terminator);
        while (bits.size() % 8 != 0) bits.add(false);

        int[] padBytes = {0xEC, 0x11};
        int padIdx = 0;
        while (bits.size() < dataCapBits) {
            appendBits(bits, padBytes[padIdx % 2], 8);
            padIdx++;
        }

        byte[] dataCodewords = new byte[p[1]];
        for (int i = 0; i < dataCodewords.length; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) val = (val << 1) | (bits.get(i * 8 + b) ? 1 : 0);
            dataCodewords[i] = (byte) val;
        }

        // Split blocks, compute RS ECC, interleave
        int ecLen = p[2], g1Blocks = p[3], g1Len = p[4], g2Blocks = p[5], g2Len = p[6];
        int totalBlocks = g1Blocks + g2Blocks;
        byte[][] dBlocks = new byte[totalBlocks][];
        byte[][] eBlocks = new byte[totalBlocks][];
        int offset = 0;
        for (int b = 0; b < g1Blocks; b++) {
            dBlocks[b] = Arrays.copyOfRange(dataCodewords, offset, offset + g1Len);
            eBlocks[b] = rsCompute(dBlocks[b], ecLen);
            offset += g1Len;
        }
        for (int b = 0; b < g2Blocks; b++) {
            int idx = g1Blocks + b;
            dBlocks[idx] = Arrays.copyOfRange(dataCodewords, offset, offset + g2Len);
            eBlocks[idx] = rsCompute(dBlocks[idx], ecLen);
            offset += g2Len;
        }

        List<Byte> interleaved = new ArrayList<>();
        int maxData = Math.max(g1Len, g2Len);
        for (int i = 0; i < maxData; i++) {
            for (int b = 0; b < totalBlocks; b++) {
                if (i < dBlocks[b].length) interleaved.add(dBlocks[b][i]);
            }
        }
        for (int i = 0; i < ecLen; i++) {
            for (int b = 0; b < totalBlocks; b++) interleaved.add(eBlocks[b][i]);
        }

        List<Boolean> stream = new ArrayList<>();
        for (byte cw : interleaved) appendBits(stream, cw & 0xFF, 8);

        int size = 17 + version * 4;
        boolean[][] m = new boolean[size][size];
        boolean[][] reserved = new boolean[size][size];

        drawFinder(m, reserved, 0, 0);
        drawFinder(m, reserved, 0, size - 7);
        drawFinder(m, reserved, size - 7, 0);

        for (int i = 8; i < size - 8; i++) {
            m[6][i] = (i % 2 == 0); reserved[6][i] = true;
            m[i][6] = (i % 2 == 0); reserved[i][6] = true;
        }

        int[] centers = ALIGN_CENTERS[version];
        for (int r : centers) {
            for (int c : centers) {
                if ((r == 6 && c == 6) || (r == 6 && c == size - 7) || (r == size - 7 && c == 6)) continue;
                drawAlignment(m, reserved, r, c);
            }
        }

        // Reserve format info & dark module
        for (int i = 0; i < 9; i++) {
            reserved[8][i] = true;
            reserved[i][8] = true;
        }
        for (int i = 0; i < 8; i++) {
            reserved[8][size - 1 - i] = true;
            reserved[size - 1 - i][8] = true;
        }
        m[size - 8][8] = true;
        reserved[size - 8][8] = true;

        // Reserve version info for V7+
        if (version >= 7) {
            int vInfo = versionInfoBits(version);
            for (int i = 0; i < 18; i++) {
                boolean bit = ((vInfo >>> i) & 1) == 1;
                int a = size - 11 + i % 3;
                int b = i / 3;
                m[a][b] = bit; reserved[a][b] = true;
                m[b][a] = bit; reserved[b][a] = true;
            }
        }

        // Place data bits in zig-zag
        int bitIdx = 0;
        boolean up = true;
        for (int col = size - 1; col > 0; col -= 2) {
            if (col == 6) col--;
            for (int i = 0; i < size; i++) {
                int r = up ? (size - 1 - i) : i;
                for (int dc = 0; dc < 2; dc++) {
                    int c = col - dc;
                    if (!reserved[r][c]) {
                        boolean bit = bitIdx < stream.size() && stream.get(bitIdx++);
                        // Apply mask pattern 0: (r + c) % 2 == 0
                        m[r][c] = bit ^ (((r + c) % 2) == 0);
                    }
                }
            }
            up = !up;
        }

        // Write format info for ECC L (01) + mask 0 (000) -> 0b01000 = 8
        int fmt = formatBits(0b01, 0);
        for (int i = 0; i <= 5; i++) m[8][i] = ((fmt >>> (14 - i)) & 1) == 1;
        m[8][7] = ((fmt >>> 8) & 1) == 1;
        m[8][8] = ((fmt >>> 7) & 1) == 1;
        m[7][8] = ((fmt >>> 6) & 1) == 1;
        for (int i = 9; i <= 14; i++) m[14 - i][8] = ((fmt >>> (14 - i)) & 1) == 1;

        for (int i = 0; i < 8; i++) m[size - 1 - i][8] = ((fmt >>> (14 - i)) & 1) == 1;
        for (int i = 8; i < 15; i++) m[8][size - 15 + i] = ((fmt >>> (14 - i)) & 1) == 1;

        return m;
    }

    private int pickVersion(int byteLen) {
        for (int v = 1; v <= 10; v++) {
            int headerBits = 4 + (v <= 9 ? 8 : 16);
            int availBytes = (VERSION_PARAMS[v][1] * 8 - headerBits) / 8;
            if (byteLen <= availBytes) return v;
        }
        throw new IllegalArgumentException("QR payload exceeds max capacity (version 10): " + byteLen + " bytes");
    }

    private void drawFinder(boolean[][] m, boolean[][] res, int top, int left) {
        int n = m.length;
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = top + dr, c = left + dc;
                if (r < 0 || r >= n || c < 0 || c >= n) continue;
                boolean inside = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
                boolean border = dr == 0 || dr == 6 || dc == 0 || dc == 6;
                boolean center = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
                m[r][c] = inside && (border || center);
                res[r][c] = true;
            }
        }
    }

    private void drawAlignment(boolean[][] m, boolean[][] res, int cr, int cc) {
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                boolean dark = Math.max(Math.abs(dr), Math.abs(dc)) == 2 || (dr == 0 && dc == 0);
                m[cr + dr][cc + dc] = dark;
                res[cr + dr][cc + dc] = true;
            }
        }
    }

    private int formatBits(int ecBits, int mask) {
        int data = (ecBits << 3) | mask;
        int rem = data << 10;
        int gen = 0x537;
        for (int i = 14; i >= 10; i--) {
            if (((rem >>> i) & 1) != 0) rem ^= gen << (i - 10);
        }
        return ((data << 10) | rem) ^ 0x5412;
    }

    private int versionInfoBits(int version) {
        int rem = version << 12;
        int gen = 0x1F25;
        for (int i = 17; i >= 12; i--) {
            if (((rem >>> i) & 1) != 0) rem ^= gen << (i - 12);
        }
        return (version << 12) | rem;
    }

    private byte[] rsCompute(byte[] data, int ecLen) {
        int[] gen = {1};
        for (int i = 0; i < ecLen; i++) {
            gen = polyMul(gen, new int[]{1, EXP[i]});
        }
        int[] buf = new int[data.length + ecLen];
        for (int i = 0; i < data.length; i++) buf[i] = data[i] & 0xFF;
        for (int i = 0; i < data.length; i++) {
            int factor = buf[i];
            if (factor != 0) {
                for (int j = 0; j < gen.length; j++) {
                    buf[i + j] ^= gfMul(gen[j], factor);
                }
            }
        }
        byte[] ec = new byte[ecLen];
        for (int i = 0; i < ecLen; i++) ec[i] = (byte) buf[data.length + i];
        return ec;
    }

    private int[] polyMul(int[] a, int[] b) {
        int[] out = new int[a.length + b.length - 1];
        for (int i = 0; i < a.length; i++) {
            for (int j = 0; j < b.length; j++) {
                out[i + j] ^= gfMul(a[i], b[j]);
            }
        }
        return out;
    }

    private int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return EXP[LOG[a] + LOG[b]];
    }

    private void appendBits(List<Boolean> out, int val, int count) {
        for (int i = count - 1; i >= 0; i--) out.add(((val >>> i) & 1) == 1);
    }
}
