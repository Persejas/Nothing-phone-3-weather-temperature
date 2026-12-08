package com.example.glyphtemp;

/**
 * Draws the temperature screen into a raw 25x25 Glyph Matrix frame.
 * Each LED is 0 (off) .. 4095 (full brightness), row-major.
 * Pure Java (no Android types) so it can be previewed off-device.
 */
public final class MatrixRenderer {

    public static final int SIZE = 25;
    public static final int MAX = 4095;
    private static final int DIM = 900;

    // 5x7 digits
    private static final String[][] DIGITS = {
            {"01110", "10001", "10011", "10101", "11001", "10001", "01110"},
            {"00100", "01100", "00100", "00100", "00100", "00100", "01110"},
            {"01110", "10001", "00001", "00010", "00100", "01000", "11111"},
            {"11110", "00001", "00001", "01110", "00001", "00001", "11110"},
            {"00010", "00110", "01010", "10010", "11111", "00010", "00010"},
            {"11111", "10000", "11110", "00001", "00001", "10001", "01110"},
            {"00110", "01000", "10000", "11110", "10001", "10001", "01110"},
            {"11111", "00001", "00010", "00100", "01000", "01000", "01000"},
            {"01110", "10001", "10001", "01110", "10001", "10001", "01110"},
            {"01110", "10001", "10001", "01111", "00001", "00010", "01100"},
    };
    private static final String[] MINUS  = {"000", "000", "000", "111", "000", "000", "000"};
    private static final String[] DASH   = {"00000", "00000", "00000", "11111", "00000", "00000", "00000"};
    private static final String[] DEGREE = {"010", "101", "010", "000", "000", "000", "000"};
    private static final String[] DOT    = {"000", "000", "000", "010", "000", "000", "000"};

    private static final int TEXT_TOP = 6;      // big number rows 6..12
    private static final int GRAPH_TOP = 15;    // sparkline rows 15..20
    private static final int GRAPH_HEIGHT = 6;

    private MatrixRenderer() {}

    /**
     * @param temp     temperature to show (rounded), or null for "--°"
     * @param trend    upcoming hourly temperatures (first = now), may be null/empty
     * @param dimText  draw the number dimmer (used for "feels like")
     */
    public static int[] render(Double temp, double[] trend, boolean dimText) {
        int[] f = new int[SIZE * SIZE];
        int level = dimText ? 2200 : MAX;

        String[][] glyphs;
        if (temp == null) {
            glyphs = new String[][]{DASH, DASH, DEGREE};
        } else {
            long t = Math.round(temp);
            String s = Long.toString(Math.abs(t));
            glyphs = new String[s.length() + (t < 0 ? 1 : 0) + 1][];
            int i = 0;
            if (t < 0) glyphs[i++] = MINUS;
            for (char c : s.toCharArray()) glyphs[i++] = DIGITS[c - '0'];
            glyphs[i] = DEGREE;
        }
        drawGlyphs(f, glyphs, TEXT_TOP, level);

        if (trend != null && trend.length > 1) drawTrend(f, trend);
        return f;
    }

    /** Three dots while the first fetch is running. */
    public static int[] renderLoading(int phase) {
        int[] f = new int[SIZE * SIZE];
        String[][] g = {DOT, DOT, DOT};
        drawGlyphs(f, g, TEXT_TOP, DIM);
        // highlight one dot to animate
        int x = (SIZE - (3 * 3 + 2)) / 2 + (phase % 3) * 4 + 1;
        set(f, x, TEXT_TOP + 3, MAX);
        return f;
    }

    private static void drawGlyphs(int[] f, String[][] glyphs, int top, int level) {
        int width = -1;
        for (String[] g : glyphs) width += g[0].length() + 1;
        int x = (SIZE - width) / 2;
        for (String[] g : glyphs) {
            for (int r = 0; r < g.length; r++)
                for (int c = 0; c < g[r].length(); c++)
                    if (g[r].charAt(c) == '1') set(f, x + c, top + r, level);
            x += g[0].length() + 1;
        }
    }

    /** One column per hour; the current hour is bright, the rest dim. */
    private static void drawTrend(int[] f, double[] trend) {
        int n = Math.min(trend.length, 13);
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) { min = Math.min(min, trend[i]); max = Math.max(max, trend[i]); }
        double span = Math.max(max - min, 3.0);   // flat-ish days stay flat
        double mid = (max + min) / 2.0;
        int x0 = (SIZE - n) / 2;
        for (int i = 0; i < n; i++) {
            double norm = (trend[i] - (mid - span / 2.0)) / span;         // 0..1
            int y = GRAPH_TOP + (GRAPH_HEIGHT - 1) - (int) Math.round(norm * (GRAPH_HEIGHT - 1));
            set(f, x0 + i, y, i == 0 ? MAX : DIM);
        }
    }

    private static void set(int[] f, int x, int y, int v) {
        if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) return;
        f[y * SIZE + x] = v;
    }

    /** ASCII preview for debugging: '#' bright, '+' dim, '.' off, ' ' outside the round matrix. */
    public static String toAscii(int[] f) {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x - 12, dy = y - 12;
                if (dx * dx + dy * dy > 12.5 * 12.5) { sb.append("  "); continue; }
                int v = f[y * SIZE + x];
                sb.append(v == 0 ? ". " : v >= 2000 ? "# " : "+ ");
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
