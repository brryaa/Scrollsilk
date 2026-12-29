package app.scrollsilk.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class PreviewNoticeTest {
    @Test public void confirmedEnd() {
        assertSame(PreviewNotice.NORMAL, PreviewNotice.forAppend(23, 80).onFinish(false));
    }
    @Test public void manualFinishDoesNotClaimTheWholePage() {
        assertEquals(R.string.preview, PreviewNotice.NORMAL.onFinish(false).title);
        assertEquals(R.string.save, PreviewNotice.NORMAL.onFinish(false).saveLabel);
    }
    @Test public void extraRowsActuallyLost() {
        PreviewNotice p = PreviewNotice.forAppend(81, 80);
        assertEquals(R.string.trimmed, p.title);
        assertEquals(R.string.save_partial, p.saveLabel);
        assertSame(p, p.onFinish(true));
    }
    @Test public void exactFitDoesNotProveLoss() {
        assertSame(PreviewNotice.UNCERTAIN, PreviewNotice.forAppend(80, 80));
    }
    @Test public void noRoomToSample() {
        assertSame(PreviewNotice.UNCERTAIN, PreviewNotice.forAppend(0, 0));
    }
    @Test public void timeOrFrameLimitAndAlignmentFailure() {
        PreviewNotice p = PreviewNotice.NORMAL.onFinish(true);
        assertEquals(R.string.uncertain, p.title);
        assertEquals(R.string.save_current, p.saveLabel);
    }
    @Test public void restoreAfterRotation() {
        for (PreviewNotice p : PreviewNotice.values()) assertSame(p, PreviewNotice.fromName(p.name()));
    }
    @Test public void legacyIntentDoesNotInventTruncation() {
        assertSame(PreviewNotice.NORMAL, PreviewNotice.fromName(null));
        assertSame(PreviewNotice.NORMAL, PreviewNotice.fromName("unexpected"));
    }
}
