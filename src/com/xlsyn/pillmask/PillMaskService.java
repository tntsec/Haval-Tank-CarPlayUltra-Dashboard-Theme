package com.xlsyn.pillmask;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;

/**
 * 药丸遮罩前台服务：
 *  - 找到分屏/副屏（displayId != 0 的显示设备），用 createDisplayContext(display) 得到该屏幕的 Context；
 *  - 取该屏幕的 WindowManager，addView 一个全屏 TYPE_APPLICATION_OVERLAY 窗口；
 *  - 监听显示设备热插拔，分屏重建时自动重新挂载。
 */
public class PillMaskService extends Service {

    private static final String TAG = "PillMask";

    public static final String ACTION_STOP = "com.xlsyn.pillmask.action.STOP";
    public static final String ACTION_CONFIG = "com.xlsyn.pillmask.action.CONFIG";
    public static final String PREFS = "pillmask";

    private static final String CHANNEL_ID = "pillmask";
    private static final int NOTIF_ID = 0x5049;

    /** 供 Activity 展示的运行状态 */
    public static volatile boolean sRunning = false;
    public static volatile String sStatus = "未启动";
    public static volatile int sDisplayId = -1;
    public static volatile String sDisplayDesc = "";
    private static volatile String sThemeId = "";

    private Handler handler;
    private DisplayManager displayManager;
    private SharedPreferences prefs;
    private WindowManager overlayWm;
    private PillMaskView overlayView;
    private WindowManager.LayoutParams overlayLp;

    private final Runnable rebuildTask = new Runnable() {
        @Override
        public void run() {
            rebuildOverlay();
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int displayId) {
            scheduleRebuild();
        }

        @Override
        public void onDisplayRemoved(int displayId) {
            scheduleRebuild();
        }

        @Override
        public void onDisplayChanged(int displayId) {
            scheduleRebuild();
        }
    };

    private final BroadcastReceiver configReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (ACTION_STOP.equals(action)) {
                stopSelf();
                return;
            }
            if (ACTION_CONFIG.equals(action)) {
                handleConfig(intent);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);

        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());

        displayManager.registerDisplayListener(displayListener, handler);
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_STOP);
        filter.addAction(ACTION_CONFIG);
        registerReceiver(configReceiver, filter);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        rebuildOverlay();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        try {
            displayManager.unregisterDisplayListener(displayListener);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(configReceiver);
        } catch (Throwable ignored) {
        }
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        sRunning = false;
        sStatus = "已停止";
        super.onDestroy();
    }

    private void scheduleRebuild() {
        handler.removeCallbacks(rebuildTask);
        handler.postDelayed(rebuildTask, 500L);
    }

    /** 解析 adb 广播下发的配置：可调药丸比例、圈宽、颜色、目标屏 */
    private void handleConfig(Intent intent) {
        Bundle b = intent.getExtras();
        if (b == null) {
            return;
        }
        SharedPreferences.Editor ed = prefs.edit();
        boolean dirtyView = false;
        boolean dirtyDisplay = false;

        Float f;
        f = getFloat(b, "w_ratio");
        if (f != null) { ed.putFloat("w_ratio", f); dirtyView = true; }
        f = getFloat(b, "h_ratio");
        if (f != null) { ed.putFloat("h_ratio", f); dirtyView = true; }
        f = getFloat(b, "radius_ratio");
        if (f != null) { ed.putFloat("radius_ratio", f); dirtyView = true; }
        f = getFloat(b, "ring_dp");
        if (f != null) { ed.putFloat("ring_dp", f); dirtyView = true; }
        f = getFloat(b, "glow_dp");
        if (f != null) { ed.putFloat("glow_dp", f); dirtyView = true; }
        f = getFloat(b, "glow_alpha");
        if (f != null) { ed.putFloat("glow_alpha", f); dirtyView = true; }

        Integer color = getColor(b, "ring_color");
        if (color != null) { ed.putInt("ring_color", color); dirtyView = true; }
        color = getColor(b, "glow_color");
        if (color != null) { ed.putInt("glow_color", color); dirtyView = true; }

        // DIY 参数：头像边距、形状、内外颜色透明度、部件与缩放、上传壁纸
        Float df;
        df = getFloat(b, "diy_margin_left");
        if (df != null) { DiyConfig.saveFloat(this, "margin_left", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_top");
        if (df != null) { DiyConfig.saveFloat(this, "margin_top", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_right");
        if (df != null) { DiyConfig.saveFloat(this, "margin_right", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_bottom");
        if (df != null) { DiyConfig.saveFloat(this, "margin_bottom", df / 100f); dirtyView = true; }
        Integer di;
        di = getInt(b, "diy_shape");
        if (di != null) { DiyConfig.saveInt(this, "shape", di); dirtyView = true; }
        Integer dc = getColor(b, "diy_inner_color");
        if (dc != null) { DiyConfig.saveInt(this, "inner_color", dc); dirtyView = true; }
        dc = getColor(b, "diy_outer_color");
        if (dc != null) { DiyConfig.saveInt(this, "outer_color", dc); dirtyView = true; }
        dc = getColor(b, "diy_inner_color2");
        if (dc != null) { DiyConfig.saveInt(this, "inner_color2", dc); dirtyView = true; }
        dc = getColor(b, "diy_outer_color2");
        if (dc != null) { DiyConfig.saveInt(this, "outer_color2", dc); dirtyView = true; }
        di = getInt(b, "diy_widget_left");
        if (di != null) { DiyConfig.saveInt(this, "widget_left", di); dirtyView = true; }
        di = getInt(b, "diy_widget_center");
        if (di != null) { DiyConfig.saveInt(this, "widget_center", di); dirtyView = true; }
        di = getInt(b, "diy_widget_right");
        if (di != null) { DiyConfig.saveInt(this, "widget_right", di); dirtyView = true; }
        df = getFloat(b, "diy_scale_left");
        if (df != null) { DiyConfig.saveFloat(this, "scale_left", df); dirtyView = true; }
        df = getFloat(b, "diy_scale_center");
        if (df != null) { DiyConfig.saveFloat(this, "scale_center", df); dirtyView = true; }
        df = getFloat(b, "diy_scale_right");
        if (df != null) { DiyConfig.saveFloat(this, "scale_right", df); dirtyView = true; }
        if (b.containsKey("diy_wallpaper")) {
            Object wp = b.get("diy_wallpaper");
            if (wp instanceof String) { DiyConfig.saveString(this, "wallpaper_path", (String) wp); dirtyView = true; }
        }
        if (b.getBoolean("diy_reset", false)) { DiyConfig.reset(this); dirtyView = true; }
        if (b.getBoolean("diy_enabled", false)) { DiyConfig.saveBool(this, "enabled", true); dirtyView = true; }
        if (b.getBoolean("diy_disabled", false)) { DiyConfig.saveBool(this, "enabled", false); dirtyView = true; }
        if (b.containsKey("diy_inner_show_map")) {
            DiyConfig.saveBool(this, "inner_show_map", b.getBoolean("diy_inner_show_map")); dirtyView = true;
        }
        if (b.containsKey("diy_outer_show_map")) {
            DiyConfig.saveBool(this, "outer_show_map", b.getBoolean("diy_outer_show_map")); dirtyView = true;
        }
        if (b.containsKey("diy_inner_show_wallpaper")) {
            DiyConfig.saveBool(this, "inner_show_wallpaper", b.getBoolean("diy_inner_show_wallpaper")); dirtyView = true;
        }
        if (b.containsKey("diy_outer_show_wallpaper")) {
            DiyConfig.saveBool(this, "outer_show_wallpaper", b.getBoolean("diy_outer_show_wallpaper")); dirtyView = true;
        }
        df = getFloat(b, "diy_glow_dp");
        if (df != null) { DiyConfig.saveFloat(this, "glow_dp", df); dirtyView = true; }
        dc = getColor(b, "diy_apple_color");
        if (dc != null) { DiyConfig.saveInt(this, "apple_color", dc); dirtyView = true; }
        if (b.getBoolean("diy_reload", false)) { DiyConfig.reload(this); dirtyView = true; }
        df = getFloat(b, "speed");
        if (df != null) { DiyConfig.saveFloat(this, "speed", df); dirtyView = true; }
        String gear = b.getString("gear");
        if (gear != null) { DiyConfig.saveString(this, "gear", gear); dirtyView = true; }

        Integer forceId = getInt(b, "target_display_id");
        if (forceId != null) { ed.putInt("target_display_id", forceId); dirtyDisplay = true; }
        if (b.getBoolean("auto_target", false)) { ed.putInt("target_display_id", -1); dirtyDisplay = true; }
        if (b.getBoolean("reset", false)) {
            ed.remove("w_ratio"); ed.remove("h_ratio"); ed.remove("radius_ratio");
            ed.remove("ring_dp"); ed.remove("glow_dp"); ed.remove("ring_color");
            ed.remove("glow_color"); ed.remove("glow_alpha"); ed.remove("target_display_id");
            dirtyView = true;
            dirtyDisplay = true;
        }
        if (b.containsKey("theme_id")) {
            Object tid = b.get("theme_id");
            if (tid instanceof String) {
                Themes.select(this, (String) tid);
                dirtyDisplay = true;
            }
        }
        ed.apply();

        Log.i(TAG, "CONFIG applied: dirtyView=" + dirtyView + " dirtyDisplay=" + dirtyDisplay);
        if (dirtyDisplay) {
            scheduleRebuild();
        } else if (dirtyView && overlayView != null) {
            overlayView.applyPrefs(prefs);
        }
    }

    private static Float getFloat(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).floatValue();
        }
        if (o instanceof String) {
            try {
                return Float.parseFloat((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Integer getInt(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return Integer.parseInt((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Integer getColor(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return Color.parseColor((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private void rebuildOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            removeOverlay();
            sStatus = "需要悬浮窗权限";
            updateNotification();
            return;
        }
        Display target = pickTargetDisplay();
        if (target == null) {
            removeOverlay();
            sStatus = "未检测到分屏";
            updateNotification();
            return;
        }
        final Themes.Theme theme = Themes.current(this);
        if (overlayView != null && sDisplayId == target.getDisplayId() && theme.id.equals(sThemeId)) {
            overlayView.applyPrefs(prefs);
            sStatus = "运行中";
            updateNotification();
            return;
        }
        removeOverlay();
        try {
            Context displayContext = createDisplayContext(target);
            WindowManager wm = (WindowManager) displayContext.getSystemService(Context.WINDOW_SERVICE);
            PillMaskView view = new PillMaskView(displayContext, theme, prefs);
            WindowManager.LayoutParams lp = buildLayoutParams();
            wm.addView(view, lp);
            overlayWm = wm;
            overlayView = view;
            overlayLp = lp;
            sDisplayId = target.getDisplayId();
            sThemeId = theme.id;
            sDisplayDesc = target.getName() + " · " + target.getWidth() + "×" + target.getHeight();
            sRunning = true;
            sStatus = "运行中";
            Log.i(TAG, "overlay attached: displayId=" + sDisplayId + " theme=" + theme.id
                    + " lp=" + lp.width + "x" + lp.height + " type=" + lp.type);
        } catch (Throwable t) {
            removeOverlay();
            sStatus = "挂载失败";
            Log.e(TAG, "addView on secondary display failed", t);
        }
        updateNotification();
    }

    private void removeOverlay() {
        if (overlayWm != null && overlayView != null) {
            try {
                overlayWm.removeViewImmediate(overlayView);
            } catch (Throwable t) {
                Log.w(TAG, "removeView failed: " + t);
            }
        }
        overlayWm = null;
        overlayView = null;
        overlayLp = null;
        sDisplayId = -1;
        sThemeId = "";
        sDisplayDesc = "";
        sRunning = false;
    }

    private static String describe(Display d) {
        return "displayId=" + d.getDisplayId() + " \"" + d.getName() + "\" " + d.getWidth() + "x" + d.getHeight();
    }

    /**
     * 选择目标屏幕：默认取 getDisplays() 中第一个非默认屏（即分屏/副屏）；
     * 可通过 prefs 的 target_display_id 强制指定。
     */
    private Display pickTargetDisplay() {
        int forced = prefs.getInt("target_display_id", -1);
        Display[] displays = displayManager.getDisplays();
        Display fallback = null;
        for (Display d : displays) {
            if (d == null) {
                continue;
            }
            int id = d.getDisplayId();
            if (id == Display.DEFAULT_DISPLAY) {
                continue;
            }
            if (forced >= 0 && id == forced) {
                return d;
            }
            if (forced >= 0) {
                continue;
            }
            if (fallback == null) {
                fallback = d;
            }
            // 名字里带“叠加/overlay/virtual/副屏/secondary”的优先
            String name = d.getName() == null ? "" : d.getName().toLowerCase();
            if (name.contains("叠加") || name.contains("overlay") || name.contains("virtual")
                    || name.contains("副屏") || name.contains("secondary")) {
                return d;
            }
        }
        return forced >= 0 ? null : fallback;
    }

    private WindowManager.LayoutParams buildLayoutParams() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = 0;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        lp.alpha = 1f;
        lp.dimAmount = 0f;
        lp.windowAnimations = 0;
        lp.setTitle("PillMask");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.setFitInsetsTypes(0);
        }
        return lp;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "哈弗坦克CarPlayUltra仪表盘主题", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, buildNotification());
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(R.drawable.ic_stat_pill)
                .setContentTitle("Haval Tank CarPlayUltra Dashboard Theme · 运行中")
                .setContentText(sStatus)
                .setOngoing(true)
                .build();
    }
}
