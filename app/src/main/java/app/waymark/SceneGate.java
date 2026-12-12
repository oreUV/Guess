package app.waymark;

/** Exclude blank frames. Only Add view requires a different, steady angle. */
final class SceneGate {
    static final long INTERVAL = 10_000L;
    private int[] anchor, submitted;
    private long stableSince, nextAuto;

    void resetView() { anchor = null; }

    void observe(int[] pixels, long now) {
        if (blank(pixels)) {
            resetView();
        } else if (anchor == null || distance(anchor, pixels) > 12) {
            anchor = pixels;
            stableSince = now;
        }
    }

    boolean ready(long now, boolean manual) {
        return anchor != null && (manual || now >= nextAuto);
    }

    // Wake at the deadline even when it falls between two frame polls.
    long pollDelay(long now) {
        return nextAuto>now ? Math.min(350L,nextAuto-now) : 350L;
    }

    boolean changedAndStill(long now) {
        return submitted!=null && anchor!=null && now-stableSince>=1000
                && distance(anchor,submitted)>=30;
    }

    void submitted(long now) {
        submitted = anchor;
        nextAuto = now + INTERVAL;
    }

    private static boolean blank(int[] pixels) {
        int min = 255, max = 0;
        for (int p : pixels) {
            int luma = (((p >> 16) & 255) + 2 * ((p >> 8) & 255) + (p & 255)) / 4;
            min = Math.min(min, luma);
            max = Math.max(max, luma);
        }
        return max - min < 22;
    }

    private static int distance(int[] a, int[] b) {
        int delta = 0;
        for (int i = 0; i < a.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8)
                delta += Math.abs(((a[i] >> shift) & 255) - ((b[i] >> shift) & 255));
        }
        return delta / (3 * a.length);
    }
}
