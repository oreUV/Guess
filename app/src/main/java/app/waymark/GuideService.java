package app.waymark;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Bitmap;
import java.util.function.BooleanSupplier;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GuideService extends Service implements Capture.Listener {
    static final String START = "begin", STOP = "stop", SCAN = "scan", ADD = "add", CHANNEL = "guide";
    private static final int ID = 41;
    // Main-thread only. Never persist the location or a screenshot.
    static boolean running;
    static Bitmap preview;
    static String title = "", detail = "";
    static Runnable observer;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread frames = new HandlerThread("Frames");
    private final ExecutorService inference = Executors.newSingleThreadExecutor();
    private final AtomicBoolean ending = new AtomicBoolean();
    private Vision vision;
    private Vision.Round collecting=new Vision.Round(); // inference thread only
    private long collectingUntil;
    private Vision.Round lastRound=new Vision.Round(); // immutable snapshot on the main thread
    private long pendingDeadline,closedThrough,spokenThrough;
    private Runnable publishPending;
    private boolean strongOnly;
    private long canAddUntil;
    private final Runnable expire=() -> {
        canAddUntil=0;
        if (!ending.get()) getSystemService(NotificationManager.class).notify(ID,notification());
    };
    private Handler worker;
    private Capture capture;
    private TextToSpeech voice;
    private boolean voiceReady, voiceFailed;
    private final SpeechTimer speech=new SpeechTimer(main,this::speak);
    private boolean receiverRegistered;
    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { stopped(); }
    };

    static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Silent location guide",
                NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        channel.enableVibration(false);
        channel.enableLights(false);
        channel.setShowBadge(false);
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        if (STOP.equals(action)) {
            stopped();
        } else if (SCAN.equals(action) && capture != null) {
            speech.cancel();
            worker.post(capture::request);
        } else if (ADD.equals(action) && capture != null) {
            speech.cancel();
            if (canAddUntil>SystemClock.elapsedRealtime()) worker.post(capture::compare);
            else worker.post(capture::request);
        } else if (START.equals(action) && capture == null) {
            createChannel(this);
            title = "Starting screen guide";
            detail = "Switch to the game.";
            startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            try {
                Intent grant = intent.getParcelableExtra("grant");
                MediaProjection projection = getSystemService(MediaProjectionManager.class)
                        .getMediaProjection(Activity.RESULT_OK, grant);
                if (projection == null) throw new IllegalStateException();
                frames.start();
                worker = new Handler(frames.getLooper());
                SharedPreferences prefs = getSharedPreferences("guide",MODE_PRIVATE);
                strongOnly=prefs.getBoolean("strict",false);
                capture = new Capture(projection,worker,this,getResources().getDisplayMetrics().densityDpi,
                        prefs.getBoolean("auto",true));
                if (prefs.getBoolean("voice",true)) initVoice();
                registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
                receiverRegistered = true;
                running = true;
                // Start loading while the player switches back to the game.
                inference.execute(() -> {
                    if (ending.get()) return;
                    try { vision=new Vision(name -> getAssets().open(name)); }
                    catch (Exception | LinkageError error) {
                        status("Model loading failed","Waymark will retry on the next scan.");
                    }
                });
                Point size = screenSize();
                worker.post(() -> {
                    try {
                        capture.begin(size.x,size.y);
                        capture.waiting();
                    } catch (RuntimeException e) { stopped(); }
                });
                changed();
            } catch (RuntimeException e) {
                Toast.makeText(this,"Could not start sharing. Start a new session.",Toast.LENGTH_LONG).show();
                stopped();
            }
        } else if (capture == null) {
            stopped();
        }
        return START_NOT_STICKY;
    }

    private Point screenSize() {
        WindowManager wm = getSystemService(WindowManager.class);
        if (Build.VERSION.SDK_INT >= 30) {
            Rect bounds = wm.getMaximumWindowMetrics().getBounds();
            return new Point(bounds.width(),bounds.height());
        }
        Point size = new Point();
        wm.getDefaultDisplay().getRealSize(size);
        return size;
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (capture != null && Build.VERSION.SDK_INT < 34) {
            Point size = screenSize();
            worker.post(() -> capture.resize(size.x,size.y));
        }
    }

    private void initVoice() {
        voice = new TextToSpeech(this, result -> main.post(() -> {
            if (ending.get()) return;
            voiceReady = result == TextToSpeech.SUCCESS && voice.setLanguage(Locale.US) >= 0;
            voiceFailed = !voiceReady;
            if (voiceReady) {
                voice.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                speech.ready();
            } else {
                status(title,detail);
            }
        }));
    }

    private void speak(String message) {
        if (ending.get() || voice == null || message.isEmpty() || voiceFailed) return;
        if (voice.speak(message, TextToSpeech.QUEUE_FLUSH, null, "place") == TextToSpeech.ERROR)
            voiceFailed = true;
    }

    private Notification.Action action(String action, String label, int code) {
        Intent i = new Intent(this,GuideService.class).setAction(action);
        return new Notification.Action.Builder(null,label,
                PendingIntent.getService(this,code,i,PendingIntent.FLAG_IMMUTABLE)).build();
    }

    private Notification notification() {
        String body = detail + (voiceFailed ? " • English speech unavailable" : "");
        PendingIntent open = PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this,CHANNEL);
        if (Build.VERSION.SDK_INT >= 31)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        builder
                .setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setSmallIcon(R.drawable.compass).setColor(0xff207968)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open)
                .addAction(action(SCAN,"Scan",1));
        if (canAddUntil>SystemClock.elapsedRealtime()) builder.addAction(action(ADD,"Add view",3));
        return builder.addAction(action(STOP,"Stop",2))
                .setDeleteIntent(PendingIntent.getService(this,2,
                        new Intent(this,GuideService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE))
                .build();
    }

    private static void changed() { if (observer != null) observer.run(); }

    @Override public void status(String heading, String text) {
        display(heading,text,false);
    }

    void display(String heading,String text,boolean allowAdd) {
        main.post(() -> {
            if (ending.get()) return;
            main.removeCallbacks(expire);
            canAddUntil=allowAdd ? SystemClock.elapsedRealtime()+45000 : 0;
            if (allowAdd) main.postDelayed(expire,45000);
            title = heading;
            detail = text;
            getSystemService(NotificationManager.class).notify(ID,notification());
            changed();
        });
    }

    static Bitmap thumbnail(Frame frame) {
        if (frame==null) return null;
        Frame.Box crop=frame.street();
        int width=Math.min(480,crop.width());
        int height=Math.max(1,width*crop.height()/crop.width());
        return Bitmap.createBitmap(frame.thumbnail(crop,width,height),width,height,Bitmap.Config.ARGB_8888);
    }

    // The capture thread closes the window independently of inference. Keep
    // the latest completed aggregate so a last slow crop cannot delay speech.
    @Override public void finishWindow(long deadline) {
        main.post(() -> {
            if (ending.get()) return;
            closedThrough=deadline;
            if (pendingDeadline==deadline && publishPending!=null) {
                publishPending.run();
                publishPending=null;
            }
        });
    }

    void schedule(long deadline,Runnable publish) {
        if (deadline==0) { publish.run(); return; }
        if (deadline<=spokenThrough) return;
        Runnable once=() -> {
            spokenThrough=deadline;
            publish.run();
        };
        if (deadline<=closedThrough) once.run();
        else {
            pendingDeadline=deadline;
            publishPending=once;
        }
    }

    @Override public void submit(Frame frame,boolean add,long deadline,BooleanSupplier valid) {
        if (ending.get()) return;
        long started=SystemClock.elapsedRealtime();
        boolean auto=deadline!=0;
        if (!auto) status("Reading the scene","Checking the view and signs on this phone…");
        else main.post(() -> {
            if (!ending.get() && preview==null)
                status("Reading the scene","Pause briefly at each angle. I’ll combine up to four views.");
        });
        main.post(() -> {
            if (ending.get()) return;
            Vision.Round manual=add?lastRound.copy():new Vision.Round();
            inference.execute(() -> {
                boolean menu=false;
                try {
                    if (ending.get() || !valid.getAsBoolean()) return;
                    if (vision==null) vision=new Vision(name -> getAssets().open(name));
                    if (auto && collectingUntil!=deadline) {
                        collecting=new Vision.Round();
                        collectingUntil=deadline;
                    }
                    Vision.Round round=auto?collecting:manual;
                    Frame content=frame.content();
                    Estimate result=vision.analyzeContent(content,ending,round,round.size()>0);
                    if (result.title.equals("Waiting for a street view")) {
                        main.post(() -> {
                            if (!valid.getAsBoolean() || ending.get()) return;
                            publishPending=null;
                            speech.cancel();
                            lastRound=new Vision.Round();
                            preview=null;
                            status(result.title,result.detail);
                        });
                        collectingUntil=0;
                        menu=true;
                        return;
                    }
                    Vision.Round snapshot=round.copy();
                    Bitmap crop=thumbnail(content);
                    double seconds=(SystemClock.elapsedRealtime()-started)/1000d;
                    main.post(() -> {
                        if (ending.get() || !valid.getAsBoolean()) return;
                        schedule(deadline,() -> {
                            if (ending.get() || !valid.getAsBoolean()) return;
                            preview=crop;
                            lastRound=snapshot;
                            if (voice!=null && !voiceFailed)
                                speech.offer(result.announcement(strongOnly),auto,valid);
                            String count=snapshot.size()>1?snapshot.size()+" views  ·  ":"";
                            display(result.title,count+result.detail+String.format(Locale.US,"  ·  %.1f s",seconds),
                                    snapshot.size()<4);
                        });
                    });
                } catch (Exception | LinkageError error) {
                    status("Couldn’t analyze the view","Restart sharing and try a clear street view.");
                } finally {
                    boolean reset=menu;
                    if (!ending.get()) worker.post(() -> capture.finished(reset));
                }
            });
        });
    }

    @Override public void stopped() {
        if (ending.compareAndSet(false,true)) main.post(this::stopSelf);
    }

    @Override public void onDestroy() {
        ending.set(true);
        publishPending=null;
        speech.cancel();
        main.removeCallbacks(expire);
        if (receiverRegistered) unregisterReceiver(screenOff);
        if (voice != null) {
            voice.stop();
            voice.shutdown();
        }
        if (capture != null) worker.post(() -> {
            capture.close();
            frames.quitSafely();
        });
        inference.execute(() -> { if (vision != null) vision.close(); });
        inference.shutdown();
        stopForeground(STOP_FOREGROUND_REMOVE);
        running = false;
        preview=null;
        title = detail = "";
        changed();
        super.onDestroy();
    }
}
