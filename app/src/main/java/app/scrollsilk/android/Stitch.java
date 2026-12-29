package app.scrollsilk.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.UUID;

/** Owns crop buffers and runs entirely on the image worker. */
final class Stitch {
    static final int ADDED = 1;
    static final int LIMIT = 2;
    private static final int MAX_PIXELS = 15_000_000;
    private static final int MAX_HEIGHT = 16_000;
    private final ArrayList<Bitmap> strips = new ArrayList<>();
    private Overlap.Signature lastSignature;
    private Bitmap pending;
    private int pendingStart;
    private int height;
    private PreviewNotice notice = PreviewNotice.NORMAL;

    int add(Bitmap frame) {
        try {
            int width = frame.getWidth();
            int frameHeight = frame.getHeight();
            int allowed = Math.min(MAX_HEIGHT, MAX_PIXELS / width) - height;
            if (allowed <= 0) {
                notice = notice.onFinish(true);
                return LIMIT;
            }
            Overlap.Signature signature = sample(frame);
            int added = frameHeight;
            if (pending != null) {
                if (width != pending.getWidth() || frameHeight != pending.getHeight()) {
                    return Overlap.UNCERTAIN;
                }
                added = Overlap.displacement(lastSignature, signature);
                if (added <= 0) return added;

                // A lower strip of the new frame would include the footer on
                // every swipe. Join in the middle of the common content instead.
                // The old and new cuts refer to the same document coordinate.
                int cut = (frameHeight - added) / 2;
                int oldEnd = cut + added;
                Bitmap strip = Bitmap.createBitmap(pending, 0, pendingStart, width, oldEnd - pendingStart);
                strips.add(strip);
                if (strip != pending) pending.recycle();
                pendingStart = cut;
            }
            pending = frame;
            height += Math.min(allowed, added);
            lastSignature = signature;
            notice = PreviewNotice.forAppend(added, allowed);
            return notice == PreviewNotice.NORMAL ? ADDED : LIMIT;
        } finally {
            if (frame != pending) frame.recycle();
        }
    }

    private static Overlap.Signature sample(Bitmap frame) {
        int width = frame.getWidth();
        int height = frame.getHeight();
        int[] pixels = new int[height * Overlap.COLUMNS];
        int[] block = new int[width * 32];
        int inset = width / 50; // Ignore narrow edge indicators such as scrollbars.
        for (int top = 0; top < height; top += 32) {
            int rows = Math.min(32, height - top);
            frame.getPixels(block, 0, width, 0, top, width, rows);
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < Overlap.COLUMNS; x++) {
                    int source = inset + (width - 2 * inset) * (2 * x + 1) / (2 * Overlap.COLUMNS);
                    pixels[(top + y) * Overlap.COLUMNS + x] = block[y * width + source];
                }
            }
        }
        return new Overlap.Signature(pixels);
    }

    Result write(File directory) throws IOException {
        if (pending == null) return null;
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Preview directory");
        File[] stale = directory.listFiles(file -> file.lastModified() < System.currentTimeMillis() - 86_400_000L);
        if (stale != null) {
            for (File file : stale) file.delete();
        }

        File output = new File(directory, UUID.randomUUID() + ".png");
        int width = pending.getWidth();
        Bitmap merged = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        boolean complete = false;
        try {
            Canvas canvas = new Canvas(merged);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint();
            int y = 0;
            for (Bitmap strip : strips) {
                Rect destination = new Rect(0, y, width, y + strip.getHeight());
                canvas.drawBitmap(strip, null, destination, paint);
                y = destination.bottom;
                strip.recycle();
            }
            Rect tail = new Rect(0, pendingStart, width, pendingStart + height - y);
            canvas.drawBitmap(pending, tail, new Rect(0, y, width, height), paint);
            pending.recycle();
            try (FileOutputStream stream = new FileOutputStream(output)) {
                if (!merged.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw new IOException("PNG encoding failed");
                }
            }
            complete = true;
            return new Result(output.getName(), width, height, notice);
        } finally {
            merged.recycle();
            if (!complete) output.delete();
        }
    }

    void close() {
        for (Bitmap strip : strips) {
            if (!strip.isRecycled()) strip.recycle();
        }
        strips.clear();
        if (pending != null && !pending.isRecycled()) pending.recycle();
        pending = null;
        pendingStart = 0;
        height = 0;
        notice = PreviewNotice.NORMAL;
        lastSignature = null;
    }

    record Result(String name, int width, int height, PreviewNotice notice) {}
}
