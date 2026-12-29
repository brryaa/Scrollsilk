package app.scrollsilk.android;

import java.util.Arrays;

/** Finds vertical motion in the body of a scrolling window. */
final class Overlap {
    static final int UNCERTAIN = -1;
    static final int SAME = 0;
    static final int COLUMNS = 96;
    private static final int CANDIDATES = 8;
    private static final int STEP = 9;

    /** One row per source pixel so the final displacement is never rounded. */
    static final class Signature {
        final int[] pixels;
        private final int[] contrast;

        Signature(int[] pixels) {
            this.pixels = pixels;
            contrast = new int[pixels.length / COLUMNS];
            for (int y = 2; y < contrast.length; y++) {
                int sum = 0;
                for (int i = y * COLUMNS + 1; i < (y + 1) * COLUMNS; i++) {
                    sum += Math.max(distance(pixels[i], pixels[i - 1]),
                            distance(pixels[i], pixels[i - 2 * COLUMNS]));
                }
                contrast[y] = sum;
            }
        }
    }

    static int displacement(Signature previous, Signature next) {
        int height = previous.contrast.length;
        if (height != next.contrast.length) return UNCERTAIN;
        if (Arrays.equals(previous.pixels, next.pixels)) return SAME;

        // Include zero so that a blinking cursor or a changing toolbar cannot
        // make a worse, non-zero alignment look like downward progress.
        int maxShift = height * 3 / 4;
        double[] coarse = new double[maxShift + 1];
        for (int shift = 0; shift <= maxShift; shift++) {
            coarse[shift] = score(previous, next, height, shift, STEP);
        }

        // Refine distinct peaks using every row. Sparse labels can fall between
        // coarse samples, so don't rely on a coarse score for the final decision.
        int best = UNCERTAIN;
        double error = Double.POSITIVE_INFINITY;
        double other = Double.POSITIVE_INFINITY;
        for (int i = 0; i < CANDIDATES; i++) {
            int candidate = 0;
            for (int s = 1; s <= maxShift; s++) {
                if (coarse[s] < coarse[candidate]) candidate = s;
            }
            if (!Double.isFinite(coarse[candidate])) break;
            int start = Math.max(0, candidate - 2);
            int end = Math.min(maxShift, candidate + 2);
            Arrays.fill(coarse, start, end + 1, Double.POSITIVE_INFINITY);
            int peak = candidate;
            double refined = Double.POSITIVE_INFINITY;
            for (int shift = start; shift <= end; shift++) {
                double value = score(previous, next, height, shift, 1);
                if (value < refined) {
                    refined = value;
                    peak = shift;
                }
            }
            if (refined < error) {
                other = error;
                error = refined;
                best = peak;
            } else {
                other = Math.min(other, refined);
            }
        }
        if (best == SAME && error <= .04) return SAME;
        // Require a distinct winner: when moving backwards, the wrong copy
        // of a recurring list row can still have a low absolute error.
        if (error > .18 || other < .012 + 2 * error) return UNCERTAIN;
        return best;
    }

    private static double score(Signature previous, Signature next, int height, int shift, int step) {
        int overlap = height - shift;
        // These margins exclude the next header and the previous footer,
        // including bars that aren't exposed in the accessibility tree.
        int margin = Math.min(height / 6, overlap / 3);
        int signal = 0;
        int error = 0;
        int alignedSignal = 0;
        int rows = 0;
        for (int y = Math.max(2, margin); y < overlap - margin; y += step) {
            int p = (y + shift) * COLUMNS;
            int n = y * COLUMNS;
            int detail = previous.contrast[y + shift] + next.contrast[y];
            int difference = 0;
            for (int x = 0; x < COLUMNS; x++) {
                difference += distance(previous.pixels[p + x], next.pixels[n + x]);
            }
            signal += detail;
            error += difference;
            if (difference * 50 <= detail) alignedSignal += detail;
            rows++;
        }
        // Blank space is not evidence of a match. Normalize by visible details
        // rather than by screen area so short text on white still contributes.
        if (signal < Math.max(512, rows * COLUMNS)) return Double.POSITIVE_INFINITY;
        // A few changed rows are fine. Slight discrepancies on every label
        // usually mean we found the same layout but different list items.
        if (step == 1 && alignedSignal * 2 < signal) return Double.POSITIVE_INFINITY;
        return 2.0 * error / signal;
    }

    private static int distance(int a, int b) {
        if (a == b) return 0;
        int rgb = Math.abs((a & 255) - (b & 255))
                + Math.abs(((a >>> 8) & 255) - ((b >>> 8) & 255))
                + Math.abs(((a >>> 16) & 255) - ((b >>> 16) & 255));
        return Math.min(150, Math.max(0, rgb - 6));
    }
}
