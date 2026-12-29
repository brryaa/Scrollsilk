package app.scrollsilk.android;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

import static app.scrollsilk.android.Overlap.COLUMNS;
import static app.scrollsilk.android.Overlap.SAME;
import static app.scrollsilk.android.Overlap.UNCERTAIN;
import static app.scrollsilk.android.Overlap.displacement;
import static org.junit.Assert.assertEquals;

public class OverlapTest {
    private static final int HEIGHT = 960;

    private static Overlap.Signature list(int offset, boolean fixedBars, boolean numbered) {
        int[] pixels = new int[HEIGHT * COLUMNS];
        Arrays.fill(pixels, 0xffffffff);
        for (int y = 0; y < HEIGHT; y++) {
            int row = y * COLUMNS;
            int line = (y + offset) % 74;
            if (fixedBars && (y < 89 || y >= HEIGHT - 77)) {
                Arrays.fill(pixels, row, row + COLUMNS, y < 89 ? 0xff152d46 : 0xff006050);
            } else if (line >= 19 && line < 35) {
                for (int x = 5; x < 14; x++) {
                    if ((x + line) % 3 != 0) pixels[row + x] = 0xff354039;
                }
                // The only unique part of each otherwise identical item is the number.
                if (numbered) {
                    int id = (offset + y) / 74 + 1;
                    for (int bit = 0; bit < 6; bit++) {
                        if ((id & (1 << bit)) != 0) pixels[row + 15 + bit] = 0xff354039;
                    }
                }
            }
        }
        return new Overlap.Signature(pixels);
    }

    @Test public void sparseLabelsUnderFixedBars() {
        for (int shift : new int[]{1, 7, 74, 366, 370, 381, 591}) {
            assertEquals("shift " + shift, shift, displacement(list(0, true, true), list(shift, true, true)));
        }
    }

    @Test public void plainListAndLastSmallScroll() {
        assertEquals(384, displacement(list(0, false, true), list(384, false, true)));
        assertEquals(11, displacement(list(384, false, true), list(395, false, true)));
    }

    @Test public void repeatingTilesCannotProveDistance() {
        assertEquals(UNCERTAIN, displacement(list(0, true, false), list(345, true, false)));
    }

    @Test public void reverseOrJumpDoesNotAppend() {
        assertEquals(UNCERTAIN, displacement(list(483, true, true), list(112, true, true)));
        assertEquals(UNCERTAIN, displacement(list(0, true, true), list(920, true, true)));
    }

    @Test public void repeatedLabelsAtDifferentOffsetsAndSpeeds() {
        for (int sample = 0; sample < 180; sample++) {
            int offset = sample * 7;
            int delta = 1 + sample * 33 % 625;
            String where = "offset=" + offset + ", delta=" + delta;
            var before = list(offset, true, true);
            var after = list(offset + delta, true, true);
            assertEquals(where, delta, displacement(before, after));
            assertEquals("reverse " + where, UNCERTAIN, displacement(after, before));
            var jumped = list(offset + 740 + delta, true, true);
            assertEquals("jump " + where, UNCERTAIN, displacement(before, jumped));
        }
    }

    @Test public void smallLocalChangeDoesNotBreakScrolling() {
        int[] frame = list(350, true, true).pixels.clone();
        for (int y = 230; y < 234; y++) {
            Arrays.fill(frame, y * COLUMNS + 5, y * COLUMNS + 9, 0xff777777);
        }
        assertEquals(350, displacement(list(0, true, true), new Overlap.Signature(frame)));
    }

    @Test public void stationaryOrEmptyPage() {
        assertEquals(SAME, displacement(list(365, true, true), list(365, true, true)));
        int[] blank = new int[HEIGHT * COLUMNS];
        assertEquals(SAME, displacement(new Overlap.Signature(blank), new Overlap.Signature(blank.clone())));
        int[] white = blank.clone();
        Arrays.fill(white, -1);
        assertEquals(UNCERTAIN, displacement(new Overlap.Signature(blank), new Overlap.Signature(white)));
    }

    @Test public void changedToolbarDoesNotAppend() {
        int[] next = list(0, true, true).pixels.clone();
        Arrays.fill(next, 0, 72 * COLUMNS, 0xffaa2200);
        assertEquals(SAME, displacement(list(0, true, true), new Overlap.Signature(next)));
    }

    @Test public void unrelatedScreensFailClosed() {
        Random random = new Random(42);
        int[] other = random.ints(HEIGHT * COLUMNS).toArray();
        assertEquals(UNCERTAIN, displacement(list(0, true, true), new Overlap.Signature(other)));
    }
}
