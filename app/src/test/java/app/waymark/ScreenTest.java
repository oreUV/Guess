package app.waymark;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.content.Intent;
import android.os.Looper;
import org.robolectric.shadows.ShadowActivity;
import static org.robolectric.Shadows.shadowOf;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Switch;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
    private static <T> T first(View root, Class<T> type) {
        if (type == root.getClass()) return type.cast(root);
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i=0; i<group.getChildCount(); i++) {
                T found = first(group.getChildAt(i),type);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void opensGuideWithoutAccount() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = activity.findViewById(android.R.id.content);
        if (System.getProperty("screen.file") != null) {
            Bitmap image = Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
            image.eraseColor(0xff091c21);
            root.draw(new Canvas(image));
            try (FileOutputStream out = new FileOutputStream(System.getProperty("screen.file"))) {
                image.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
        Switch voice = first(root,Switch.class);
        assertTrue(voice.isChecked());
        voice.performClick();
        assertFalse(activity.getSharedPreferences("guide",0).getBoolean("voice",true));
        Button start = first(root,Button.class);
        assertEquals("Start sharing",start.getText().toString());
    }

    @Test public void createsSilentChannel() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        NotificationChannel channel = activity.getSystemService(NotificationManager.class)
                .getNotificationChannel(GuideService.CHANNEL);
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.getImportance());
        assertNull(channel.getSound());
        assertFalse(channel.shouldVibrate());
    }

    @Test public void waitsForCaptureConsent() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(activity.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Button start = first(activity.findViewById(android.R.id.content),Button.class);
        assertEquals("Start sharing",start.getText().toString());
        start.performClick();
        AlertDialog disclosure = ShadowAlertDialog.getLatestAlertDialog();
        disclosure.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        ShadowActivity.IntentForResult consent = shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(consent);
        activity.onActivityResult(consent.requestCode,Activity.RESULT_CANCELED,null);
        assertNull(shadowOf(activity.getApplication()).getNextStartedService());
        activity.onActivityResult(consent.requestCode,Activity.RESULT_OK,new Intent());
        Intent startGuide = shadowOf(activity.getApplication()).getNextStartedService();
        assertEquals(GuideService.START,startGuide.getAction());
        assertTrue(startGuide.hasExtra("grant"));
    }

    @Test public void updatesGuessWithScanAndStopActions() {
        GuideService service = Robolectric.buildService(GuideService.class).create().get();
        GuideService.createChannel(service);
        service.status("Paris, France","City landmark · Eiffel Tower");
        shadowOf(Looper.getMainLooper()).idle();
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        Notification result = shadowOf(manager).getAllNotifications().get(0);
        assertEquals("Paris, France",result.extras.getString(Notification.EXTRA_TITLE));
        assertEquals("City landmark · Eiffel Tower",result.extras.getString(Notification.EXTRA_TEXT));
        assertEquals("Scan",result.actions[0].title);
        assertEquals("Stop",result.actions[1].title);
        service.onDestroy();
    }

    @Test public void dropsRowPaddingAndPreservesPixelOrder() {
        ByteBuffer src = ByteBuffer.wrap(new byte[]{
                -1, 0, 0, -1, 99, 99, 99, 99,
                0, -1, 0, -1
        });
        Bitmap target = Bitmap.createBitmap(1,2,Bitmap.Config.ARGB_8888);
        Capture.readRgba(src,8,target,new int[2]);
        assertEquals(0xffff0000,target.getPixel(0,0));
        assertEquals(0xff00ff00,target.getPixel(0,1));
    }

    @Test public void addViewExpiresAndFreshStatusResetsIt() {
        GuideService service=Robolectric.buildService(GuideService.class).create().get();
        GuideService.createChannel(service);
        NotificationManager manager=service.getSystemService(NotificationManager.class);
        service.display("France","Strong country match",true);
        shadowOf(Looper.getMainLooper()).idle();
        Notification result=shadowOf(manager).getAllNotifications().get(0);
        assertEquals(3,result.actions.length);
        assertEquals("Add view",result.actions[1].title);
        assertEquals("Stop",result.actions[2].title);
        shadowOf(Looper.getMainLooper()).idleFor(46,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(2,shadowOf(manager).getAllNotifications().get(0).actions.length);
        service.display("France","4 views",false);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2,shadowOf(manager).getAllNotifications().get(0).actions.length);
        service.onDestroy();
    }

    @Test public void timerSpeaksFirstGuessNowAndThenAtTwentySeconds() {
        java.util.List<String> calls=new java.util.ArrayList<>();
        SpeechTimer timer=new SpeechTimer(new android.os.Handler(Looper.getMainLooper()),calls::add);
        timer.ready();
        timer.offer("Italy",true);
        assertEquals(1,calls.size());
        shadowOf(Looper.getMainLooper()).idleFor(18,java.util.concurrent.TimeUnit.SECONDS);
        timer.offer("Italy",true);
        shadowOf(Looper.getMainLooper()).idleFor(1999,java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1,calls.size());
        shadowOf(Looper.getMainLooper()).idleFor(1,java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(java.util.Arrays.asList("Italy","Italy"),calls);
        shadowOf(Looper.getMainLooper()).idleFor(21,java.util.concurrent.TimeUnit.SECONDS);
        timer.offer("Japan",true);
        assertEquals(3,calls.size());
        timer.offer("France",true);
        timer.cancel();
        shadowOf(Looper.getMainLooper()).idleFor(20,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(3,calls.size());
    }

    @Test public void delayedEngineUsesLatestAndManualScanBypassesWait() {
        java.util.List<String> calls=new java.util.ArrayList<>();
        SpeechTimer timer=new SpeechTimer(new android.os.Handler(Looper.getMainLooper()),calls::add);
        timer.offer("Old",true);
        timer.offer("New",true);
        assertTrue(calls.isEmpty());
        timer.ready();
        timer.offer("Queued",true);
        timer.offer("Manual",false);
        shadowOf(Looper.getMainLooper()).idleFor(20,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(java.util.Arrays.asList("New","Manual"),calls);
    }

    @Test public void strictFilterIsOptIn() {
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        ViewGroup controls=(ViewGroup)first(activity.findViewById(android.R.id.content),Switch.class)
                .getParent().getParent();
        Switch strong=first(controls.getChildAt(2),Switch.class);
        assertEquals("Strong matches only",strong.getContentDescription().toString());
        assertFalse(strong.isChecked());
        strong.performClick();
        assertTrue(activity.getSharedPreferences("guide",0).getBoolean("strict",false));
    }

    @Test public void swipeCancelsQueuedSpeech() {
        java.util.List<String> calls=new java.util.ArrayList<>();
        SpeechTimer timer=new SpeechTimer(new android.os.Handler(Looper.getMainLooper()),calls::add);
        SceneGate gate=new SceneGate();
        gate.observe(new int[]{0,0xffffff},0);
        timer.ready();
        timer.offer("First",true);
        timer.offer("Old scene",true,gate.submitted(10));
        gate.observe(new int[]{0xffffff,0},500);
        shadowOf(Looper.getMainLooper()).idleFor(21,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(java.util.Collections.singletonList("First"),calls);
    }

    @Test public void previewUsesPrimaryCropAndClearsAtStop() {
        GuideService service=Robolectric.buildService(GuideService.class).create().get();
        MainActivity activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        int[] rgb=new int[100*200];
        rgb[44*100]=0xff2255aa;
        Bitmap bitmap=GuideService.thumbnail(new Frame(rgb,100,200));
        assertEquals(112,bitmap.getHeight());
        assertEquals(0xff2255aa,bitmap.getPixel(0,0));
        GuideService.preview=bitmap;
        GuideService.running=true;
        GuideService.observer.run();
        android.widget.ImageView preview=activity.findViewById(android.R.id.content)
                .findViewWithTag("lastScan");
        assertEquals(View.VISIBLE,preview.getVisibility());
        assertNotNull(preview.getDrawable());
        service.onDestroy();
        assertNull(GuideService.preview);
        assertNull(preview.getDrawable());
        assertEquals(View.GONE,preview.getVisibility());
    }

    @Test public void reportsLatestCompleteAggregateOnceEvenIfLastFrameIsLate() {
        GuideService service=Robolectric.buildService(GuideService.class).create().get();
        java.util.List<Integer> calls=new java.util.ArrayList<>();
        service.schedule(18000,()->calls.add(1));
        service.schedule(18000,()->calls.add(2));
        assertTrue(calls.isEmpty());
        service.finishWindow(18000);
        shadowOf(Looper.getMainLooper()).idle();
        service.schedule(18000,()->calls.add(3));
        assertEquals(java.util.Collections.singletonList(2),calls);
        service.schedule(38000,()->calls.add(4));
        service.finishWindow(38000);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(java.util.Arrays.asList(2,4),calls);
        service.onDestroy();
    }

    @Test public void automaticTurnRetainsSpeechButHidingCancelsIt() {
        java.util.List<String> calls=new java.util.ArrayList<>();
        SpeechTimer timer=new SpeechTimer(new android.os.Handler(Looper.getMainLooper()),calls::add);
        SceneGate gate=new SceneGate();
        gate.observe(new int[]{0,0xffffff},0);
        gate.advance(0);
        timer.offer("California",true,gate.collected(800));
        gate.observe(new int[]{0xffffff,0},2400);
        timer.ready();
        assertEquals(java.util.Collections.singletonList("California"),calls);
        timer.offer("Ontario",true,gate.collected(3300));
        gate.resetView();
        shadowOf(Looper.getMainLooper()).idleFor(21,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(1,calls.size());
    }
}
