package app.waymark;

import android.os.Handler;
import android.os.SystemClock;
import java.util.function.Consumer;

/** Main thread only. Speak the first result immediately, then space out faster
 * results without accumulating a backlog when inference or TTS starts late. */
final class SpeechTimer {
    private final Handler handler;
    private final Consumer<String> output;
    private final Runnable deliver=this::deliver;
    private boolean ready;
    private long next;
    private String latest;

    SpeechTimer(Handler handler,Consumer<String> output) {
        this.handler=handler;
        this.output=output;
    }

    void ready() {
        ready=true;
        if (latest!=null) deliver();
    }

    void offer(String message,boolean automatic) {
        handler.removeCallbacks(deliver);
        latest=message.isEmpty() ? null : message;
        if (latest==null || !ready) return;
        long delay=next-SystemClock.elapsedRealtime();
        if (automatic && delay>0) handler.postDelayed(deliver,delay);
        else deliver();
    }

    void cancel() {
        handler.removeCallbacks(deliver);
        latest=null;
        next=0;
    }

    private void deliver() {
        if (latest==null) return;
        String message=latest;
        latest=null;
        next=SystemClock.elapsedRealtime()+SceneGate.INTERVAL;
        output.accept(message);
    }
}
