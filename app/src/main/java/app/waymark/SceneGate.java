package app.waymark;

import java.util.function.BooleanSupplier;

/** One fixed collection window per automatic guess. Panning never moves its deadline. */
final class SceneGate {
    static final long INTERVAL=20_000L;
    private static final long FIRST=18_000L;
    private final int[][] views=new int[4][];
    private int count;
    private int[] anchor,submitted;
    private long stableSince,start,deadline,nextCheck;
    private volatile long session,revision;

    void cancelWindow() {
        session++;
        deadline=0;
        count=0;
    }

    void resetView() {
        anchor=null;
        submitted=null;
        revision++;
        cancelWindow();
    }

    void observe(int[] pixels,long now) {
        if(blank(pixels)) { resetView(); return; }
        if(submitted!=null && distance(submitted,pixels)>=35) revision++;
        if(anchor==null || distance(anchor,pixels)>12) {
            anchor=pixels;
            stableSince=now;
        }
    }

    long deadline() { return deadline; }
    boolean visible() { return anchor!=null; }

    // Return the deadline just closed, even when inference is still busy.
    long advance(long now) {
        if(anchor==null || (deadline!=0 && now<deadline)) return 0;
        long ended=deadline;
        start=ended==0 ? now : ended;
        deadline=ended==0 ? now+FIRST : ended+INTERVAL;
        if(deadline<=now) { start=now; deadline=now+INTERVAL; }
        count=0;
        nextCheck=now;
        return ended;
    }

    boolean automaticReady(long now) {
        if(anchor==null || deadline==0 || now<nextCheck || count==views.length) return false;
        if(now>=deadline-2500) return false;
        // For continuous movement, still try one frame in the first few seconds.
        if(now-stableSince<650 && (count>0 || now-start<3500)) return false;
        for(int i=0;i<count;i++) if(distance(views[i],anchor)<20) return false;
        return true;
    }

    BooleanSupplier collected(long now) {
        views[count++]=anchor;
        submitted=anchor;
        nextCheck=now+2000;
        long id=session;
        return () -> id==session;
    }

    long pollDelay(long now) {
        return deadline==0 ? 250 : Math.max(1,Math.min(250,deadline-now));
    }

    boolean changedAndStill(long now) {
        return submitted!=null && anchor!=null && now-stableSince>=1000
                && distance(anchor,submitted)>=30;
    }

    // A manual scan still refers to just the requested angle.
    BooleanSupplier submitted(long now) {
        cancelWindow();
        submitted=anchor;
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
