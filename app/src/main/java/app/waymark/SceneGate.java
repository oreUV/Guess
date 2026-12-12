package app.waymark;

/** Exclude blank frames. Regular scans also work on an unchanged panorama. */
final class SceneGate {
    static final long INTERVAL = 15_000L;
    private static final long RECHECK = INTERVAL/3;
    private int[] anchor, submitted;
    private long stableSince, nextAuto, nextCheck;

    private volatile long revision;
    private boolean pending;

    void resetView() {
        anchor=null;
        invalidate();
    }

    private void invalidate() {
        if (pending) revision++;
        pending=false;
    }

    void retry(long now) {
        nextAuto=nextCheck=now+350;
    }

    void observe(int[] pixels, long now) {
        if (blank(pixels)) {
            resetView();
            return;
        }
        if (pending && distance(submitted,pixels)>=35) invalidate();
        if (anchor == null || distance(anchor, pixels) > 12) {
            anchor = pixels;
            stableSince = now;
        }
    }

    boolean ready(long now, boolean manual) {
        return anchor != null && (manual || now >= nextAuto);
    }

    // Between regular scans a newly settled angle can supply better clues.
    // Never use identical frames as corroboration, or merge different rounds.
    boolean newAngleReady(long now) {
        return now>=nextCheck && changedAndStill(now);
    }

    // Wake at the deadline even when it falls between two frame polls.
    long pollDelay(long now) {
        return nextAuto>now ? Math.min(350L,nextAuto-now) : 350L;
    }

    boolean changedAndStill(long now) {
        return submitted!=null && anchor!=null && now-stableSince>=1000
                && distance(anchor,submitted)>=30;
    }

    // Check again when inference ends and just before delayed audio starts.
    java.util.function.BooleanSupplier submitted(long now) {
        submitted = anchor;
        nextAuto = now + INTERVAL;
        nextCheck = now + RECHECK;
        pending=true;
        long id=++revision;
        return () -> revision==id;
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
