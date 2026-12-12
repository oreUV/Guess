package app.waymark;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

public final class MainActivity extends Activity {
    private static final int NOTIFY = 12, SHARE = 13;
    private static final int INK=0xff091c21, PANEL=0xff112f36, TEXT=0xfff0f8f4,
            MUTED=0xffabc6c6, MINT=0xff91f1cc, PEACH=0xffffc187;
    private TextView status, heading, detail;
    private Button primary;
    private ImageView preview;
    private LinearLayout options;
    private SharedPreferences prefs;
    private final Runnable update = this::refresh;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        prefs = getSharedPreferences("guide", MODE_PRIVATE);
        // Clear the encrypted token if this installation was updated from 1.0.
        if (prefs.contains("cipher")) prefs.edit().remove("cipher").remove("iv").apply();
        GuideService.createChannel(this);
        ScrollView scroll = new ScrollView(this);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets pad = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
                return insets;
            });
        }
        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        LinearLayout body = column();
        body.setPadding(dp(20),dp(14),dp(20),dp(24));
        frame.addView(body,new FrameLayout.LayoutParams(
                getResources().getConfiguration().screenWidthDp > 540 ? dp(540) : MATCH_PARENT,
                WRAP_CONTENT,Gravity.CENTER_HORIZONTAL));

        LinearLayout bar = row();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.icon);
        bar.addView(icon,dp(39),dp(39));
        TextView brand = text("Waymark",23,TEXT,true);
        brand.setPadding(dp(9),0,0,0);
        bar.addView(brand,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        status = text("",12,MINT,true);
        status.setPadding(dp(13),dp(6),dp(13),dp(6));
        bar.addView(status);
        body.addView(bar);

        LinearLayout card = column();
        card.setBackground(round(PANEL,22));
        card.setClipToOutline(true);
        add(body,card,18);
        FrameLayout artwork=new FrameLayout(this);
        artwork.addView(new Vista(this),MATCH_PARENT,MATCH_PARENT);
        preview=new ImageView(this);
        preview.setTag("lastScan");
        preview.setContentDescription("Last street crop analyzed");
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(INK);
        artwork.addView(preview,MATCH_PARENT,MATCH_PARENT);
        card.addView(artwork, MATCH_PARENT,
                dp(Math.round((Math.min(540,getResources().getConfiguration().screenWidthDp)-40)*.417f)));
        LinearLayout info = column();
        info.setPadding(dp(19),dp(16),dp(19),dp(20));
        card.addView(info);
        heading = text("",23,TEXT,true);
        detail = text("",14,MUTED,false);
        info.addView(heading);
        add(info,detail,6);

        TextView label = text("SESSION SETTINGS",11,MINT,true);
        label.setLetterSpacing(.13f);
        add(body,label,23);
        options = column();
        options.setBackground(round(PANEL,20));
        add(body,options,10);
        toggle("Spoken guesses", "Read results aloud in English", "voice");
        divider();
        toggle("Strong matches only", "Keep tentative guesses silent", "strong");
        divider();
        toggle("Automatic scans", "15-second audio interval", "auto");
        divider();
        LinearLayout engine = settingRow();
        LinearLayout labels = column();
        labels.addView(text("Offline recognition",16,TEXT,true));
        add(labels,text("55 country labels · 237 profiles",13,MUTED,false),2);
        engine.addView(labels,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        engine.addView(text("Offline",13,MINT,true));

        primary = new Button(this);
        primary.setAllCaps(false);
        primary.setTextSize(17);
        primary.setTypeface(Typeface.DEFAULT_BOLD);
        primary.setTextColor(INK);
        primary.setMinHeight(dp(56));
        primary.setOnClickListener(v -> {
            if (GuideService.running) {
                startService(new Intent(this,GuideService.class).setAction(GuideService.STOP));
            }
            else startGuide();
        });
        add(body,primary,19);
        TextView note = text("Scan starts fresh. Use Add view only in the same round.",13,MUTED,false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(6),0,dp(6),0);
        add(body,note,12);
        setContentView(scroll);
        refresh();
    }

    private int dp(int units) { return Math.round(units*getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }
    private LinearLayout row() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    private TextView text(String value,int sp,int color,boolean strong) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (strong) v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setLineSpacing(dp(2),1f);
        return v;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(color);
        return d;
    }
    private void add(LinearLayout parent, View child,int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }
    private void divider() {
        View line = new View(this);
        line.setBackgroundColor(0xff28464b);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT,1);
        params.setMargins(dp(18),0,dp(18),0);
        options.addView(line,params);
    }
    private LinearLayout settingRow() {
        LinearLayout line = row();
        line.setPadding(dp(18),dp(12),dp(18),dp(12));
        line.setMinimumHeight(dp(70));
        line.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2091f1cc),null,round(TEXT,17)));
        options.addView(line);
        return line;
    }
    private void toggle(String title,String subtitle,String setting) {
        LinearLayout line = settingRow();
        LinearLayout labels = column();
        labels.addView(text(title,16,TEXT,true));
        add(labels,text(subtitle,13,MUTED,false),2);
        line.addView(labels,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        Switch control = new Switch(this);
        control.setContentDescription(title);
        control.setChecked(prefs.getBoolean(setting,true));
        control.setOnCheckedChangeListener((v,checked) -> prefs.edit().putBoolean(setting,checked).apply());
        line.addView(control);
        line.setOnClickListener(v -> control.toggle());
    }

    @Override protected void onResume() {
        super.onResume();
        GuideService.observer = update;
        refresh();
    }
    @Override protected void onPause() {
        if (GuideService.observer == update) GuideService.observer = null;
        preview.setImageDrawable(null);
        super.onPause();
    }
    private void refresh() {
        boolean live = GuideService.running;
        preview.setImageDrawable(live && GuideService.preview!=null
                ? new BitmapDrawable(getResources(),GuideService.preview) : null);
        preview.setVisibility(live && GuideService.preview!=null ? View.VISIBLE : View.GONE);
        status.setText(live ? "●  Live" : "Idle");
        status.setTextColor(live ? MINT : MUTED);
        status.setBackground(round(live ? 0xff18483f : PANEL,22));
        heading.setText(live ? GuideService.title : "Screen guide");
        detail.setText(live ? GuideService.detail :
                "Hold the view steady. If no match comes through, turn toward a sign. Tap the notification to see the last scan.");
        primary.setText(live ? "Stop sharing" : "Start sharing");
        primary.setBackground(new RippleDrawable(ColorStateList.valueOf(0x26091c21),
                round(live ? PEACH : MINT,18),null));
        options.setAlpha(live ? .56f : 1f);
        enable(options,!live);
    }
    private void enable(View v,boolean enabled) {
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) enable(group.getChildAt(i),enabled);
        }
    }

    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_LONG).show(); }

    private void startGuide() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("requested",false)) {
            prefs.edit().putBoolean("requested",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled() ||
                manager.getNotificationChannel(GuideService.CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            new AlertDialog.Builder(this).setTitle("Allow silent notifications")
                    .setMessage("The notification shows guesses and gives you Scan and Stop controls.")
                    .setPositiveButton("Settings",(d,w) -> startActivity(
                            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())))
                    .setNegativeButton("Cancel",null).show();
            return;
        }
        String mode = prefs.getBoolean("auto",true)
                ? "Waymark scans the first visible view and checks again after 15 seconds. Strong mode can check new angles sooner. Automatic audio is spaced at least 15 seconds apart."
                : "Use Scan or Add view in the notification to capture a frame.";
        new AlertDialog.Builder(this).setTitle("Share the game screen")
                .setMessage(mode + " Recognition runs on your phone. The latest crop stays in memory until you stop. No images are uploaded.\n\n"
                        + "Select GeoGuessr alone if offered. Full-screen sharing can include messages, "
                        + "notifications and other apps. Stop sharing before switching away.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Continue",(d,w) -> startActivityForResult(
                        getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),SHARE)).show();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (request == NOTIFY) startGuide();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request != SHARE || result != RESULT_OK || data == null) return;
        Intent start = new Intent(this,GuideService.class).setAction(GuideService.START)
                .putExtra("grant",data);
        try {
            startForegroundService(start);
        } catch (RuntimeException e) { toast("Couldn’t start sharing. Please try again."); }
    }
}
