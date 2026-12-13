package app.waymark;

import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.function.BooleanSupplier;

/** Confined to the capture thread. Owns one display for the entire consent session. */
final class Capture extends MediaProjection.Callback {
    interface Listener {
        void status(String title, String body);
        void submit(Frame scene,boolean add,long deadline,BooleanSupplier currentView);
        void finishWindow(long deadline);
        void stopped();
    }

    private final MediaProjection projection;
    private final Handler handler;
    private final Listener listener;
    private final int dpi;
    private final SceneGate gate = new SceneGate();
    private VirtualDisplay display;
    private ImageReader reader;
    private Bitmap current;
    private boolean visible = true, busy, closed, automatic;
    private long manualAt, compareAt;

    Capture(MediaProjection projection, Handler handler, Listener listener, int dpi, boolean auto) {
        this.projection = projection;
        this.handler = handler;
        this.listener = listener;
        this.dpi = dpi;
        automatic = auto;
    }

    void begin(int w, int h) {
        projection.registerCallback(this, handler);
        resize(w, h);
        handler.post(this::poll);
    }

    @Override public void onStop() { listener.stopped(); }

    @Override public void onCapturedContentResize(int width, int height) { resize(width, height); }

    void resize(int w, int h) {
        if (closed || w <= 0 || h <= 0) return;
        float scale = Math.min(1f, 1536f / Math.max(w,h));
        int width = Math.max(1, Math.round(w * scale));
        int height = Math.max(1, Math.round(h * scale));
        if (reader != null && reader.getWidth() == width && reader.getHeight() == height) return;
        clearFrame();
        ImageReader old = reader;
        try {
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
            if (display == null) {
                display = projection.createVirtualDisplay("Waymark",width,height,dpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
                if (display == null) throw new IllegalStateException("No virtual display");
            } else {
                display.resize(width,height,dpi);
                display.setSurface(reader.getSurface());
            }
        } catch (RuntimeException error) {
            listener.stopped();
        } finally {
            if (old != null) old.close();
        }
    }

    @Override public void onCapturedContentVisibilityChanged(boolean showing) {
        if (closed || showing == visible) return;
        visible = showing;
        clearFrame();
    }

    void waiting() {
        listener.status(automatic ? "Waiting for the game" : "Manual scans",
                automatic ? "Hold each angle briefly. First guess in about 18 seconds, then every 20." : "Tap Scan and return to the panorama.");
    }

    void request() {
        if (closed) return;
        gate.cancelWindow();
        compareAt = 0;
        manualAt = now() + 1800;
        listener.status("Scanning in 2 seconds", "Close the notification shade and show the game.");
    }

    void compare() {
        if (closed) return;
        gate.cancelWindow();
        manualAt = 0;
        compareAt = now()+1800;
        listener.status("Turn to another angle","Stay in this round. Hold the new view steady for one second.");
    }

    void finished(boolean reset) {
        busy = false;
        if (reset) gate.cancelWindow();
    }

    private long now() { return SystemClock.elapsedRealtime(); }

    private void poll() {
        if (closed) return;
        try {
            long time = now();
            try (Image image = reader.acquireLatestImage()) {
                if (image != null && visible) {
                    copy(image);
                    Frame.Box area=new Frame(packed,current.getWidth(),current.getHeight()).bounds();
                    if (area==null) gate.resetView();
                    else gate.observe(grid(current,area),time);
                }
            }
            boolean manual = manualAt != 0 && time >= manualAt;
            boolean auto = automatic && manualAt == 0 && compareAt == 0;
            boolean add = compareAt != 0 && time >= compareAt && gate.changedAndStill(time);
            if (auto) {
                long ended=gate.advance(time);
                if (ended!=0) listener.finishWindow(ended);
            }
            boolean scan = manual && gate.visible();
            boolean fresh = auto && gate.automaticReady(time);
            if (!busy && current != null && (add || scan || fresh)) {
                busy = true;
                compareAt = 0;
                BooleanSupplier valid=fresh?gate.collected(time):gate.submitted(time);
                manualAt = 0;
                listener.submit(new Frame(packed.clone(),current.getWidth(),current.getHeight()),add,fresh?gate.deadline():0,valid);
            } else if (compareAt!=0 && time>compareAt+12000) {
                compareAt=0;
                listener.status("No new angle","Tap Scan to start a fresh estimate.");
            } else if (manual && time > manualAt + 3200) {
                manualAt = 0;
                listener.status("No visible scene", "Show the game and try Scan again.");
            }
        } catch (RuntimeException e) {
            listener.stopped();
            return;
        }
        handler.postDelayed(this::poll, automatic ? gate.pollDelay(now()) : 350L);
    }

    private void copy(Image image) {
        int w = image.getWidth(), h = image.getHeight();
        Image.Plane plane = image.getPlanes()[0];
        if (plane.getPixelStride() != 4) throw new IllegalStateException("Expected RGBA");
        if (current == null) current = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        if (packed == null) packed = new int[w * h];
        readRgba(plane.getBuffer(),plane.getRowStride(),current,packed);
    }

    private int[] packed;

    // Bitmap's native storage can differ by runtime. setPixels takes explicit ARGB values.
    static void readRgba(ByteBuffer src, int stride, Bitmap target, int[] argb) {
        int width = target.getWidth(), height = target.getHeight();
        IntBuffer rows = src.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        for (int y = 0; y < height; y++) {
            // Some devices omit padding after the final row.
            rows.position(y * (stride / 4));
            rows.get(argb, y * width, width);
        }
        for (int i = 0; i < argb.length; i++) {
            int abgr = argb[i];
            argb[i] = (abgr & 0xff00ff00) | ((abgr & 255) << 16) | ((abgr >>> 16) & 255);
        }
        target.setPixels(argb,0,width,0,0,width,height);
    }

    private static int[] grid(Bitmap bitmap,Frame.Box area) {
        int[] data = new int[24 * 16];
        for (int y=0; y<16; y++) {
            for (int x=0; x<24; x++) {
                int px = area.left + (int)(area.width() * (0.08 + 0.84 * x / 23));
                int py = area.top + (int)(area.height() * (0.16 + 0.65 * y / 15));
                data[y*24+x] = bitmap.getPixel(px,py);
            }
        }
        return data;
    }

    private void clearFrame() {
        gate.resetView();
        if (current != null) current.recycle();
        current = null;
        packed = null;
    }

    void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        projection.unregisterCallback(this);
        if (display != null) display.release();
        if (reader != null) reader.close();
        clearFrame();
        projection.stop();
    }
}
