package com.xlsyn.pillmask;

import android.content.Context;
import android.content.SharedPreferences;

/** 主题 DIY 配置：边距 / 遮罩形状 / 内外颜色透明度 / 三部件小组件 / 扫码上传壁纸 */
public final class DiyConfig {

    public static final String PREFS = "pillmask_diy";

    // 遮罩形状
    public static final int SHAPE_PILL = 0;
    public static final int SHAPE_RECT = 1;
    public static final int SHAPE_FULL = 2;
    public static final int SHAPE_SOLID = 3;

    // 部件类型
    public static final int W_NONE = 0;
    public static final int W_SPEED = 1;
    public static final int W_GEAR = 2;
    public static final int W_MUSIC = 3;
    public static final int W_APPLE = 4;

    public boolean enabled = false;
    public int shape = SHAPE_PILL;
    public float marginLeft = 0f;
    public float marginTop = 0f;
    public float marginRight = 0f;
    public float marginBottom = 0f;
    public int innerColor = 0x00000000;   // ARGB：透明，透出底层
    public int outerColor = 0xFF000000;   // ARGB：黑色
    public int innerColor2 = 0;           // 非 0：内渐变第二色
    public int outerColor2 = 0;           // 非 0：外渐变第二色
    public boolean innerShowMap = false;  // 内部区域透明，透出底层地图
    public boolean outerShowMap = false;  // 外部区域透明，透出底层地图
    public boolean innerShowWallpaper = false; // 内部区域显示上传的壁纸
    public boolean outerShowWallpaper = false; // 外部区域显示上传的壁纸
    public float glowDp = 0f;                  // DIY 形状边缘光晕（dp，0=关闭，0~30）
    public int appleColor = 0xFFFFFFFF;        // 「苹果图标 CarPlay Ultra」部件颜色，默认白色
    public int leftWidget = W_NONE;
    public int centerWidget = W_NONE;
    public int rightWidget = W_NONE;
    public float leftScale = 1f;
    public float centerScale = 1f;
    public float rightScale = 1f;
    public String wallpaperPath = "";
    public float speed = 0f;
    public String gear = "P";

    private static volatile DiyConfig instance;

    public static DiyConfig get(Context context) {
        if (instance == null) {
            synchronized (DiyConfig.class) {
                if (instance == null) {
                    instance = new DiyConfig();
                    instance.load(context);
                }
            }
        }
        return instance;
    }

    public void load(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        enabled = sp.getBoolean("enabled", false);
        shape = sp.getInt("shape", SHAPE_PILL);
        marginLeft = cl(sp.getFloat("margin_left", 0f), 0f, 0.45f);
        marginTop = cl(sp.getFloat("margin_top", 0f), 0f, 0.45f);
        marginRight = cl(sp.getFloat("margin_right", 0f), 0f, 0.45f);
        marginBottom = cl(sp.getFloat("margin_bottom", 0f), 0f, 0.45f);
        innerColor = sp.getInt("inner_color", 0x00000000);
        outerColor = sp.getInt("outer_color", 0xFF000000);
        innerColor2 = sp.getInt("inner_color2", 0);
        outerColor2 = sp.getInt("outer_color2", 0);
        innerShowMap = sp.getBoolean("inner_show_map", false);
        outerShowMap = sp.getBoolean("outer_show_map", false);
        innerShowWallpaper = sp.getBoolean("inner_show_wallpaper", wallpaperPath.length() > 0);
        outerShowWallpaper = sp.getBoolean("outer_show_wallpaper", false);
        glowDp = cl(sp.getFloat("glow_dp", 0f), 0f, 30f);
        appleColor = sp.getInt("apple_color", 0xFFFFFFFF);
        leftWidget = sp.getInt("widget_left", W_NONE);
        centerWidget = sp.getInt("widget_center", W_NONE);
        rightWidget = sp.getInt("widget_right", W_NONE);
        leftScale = cl(sp.getFloat("scale_left", 1f), 0.4f, 2.5f);
        centerScale = cl(sp.getFloat("scale_center", 1f), 0.4f, 2.5f);
        rightScale = cl(sp.getFloat("scale_right", 1f), 0.4f, 2.5f);
        wallpaperPath = sp.getString("wallpaper_path", "");
        speed = sp.getFloat("speed", 0f);
        gear = sp.getString("gear", "P");
    }

    public static void saveBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }
    public static void saveInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static void saveFloat(Context c, String k, float v) { sp(c).edit().putFloat(k, v).apply(); }
    public static void saveString(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void reload(Context c) {
        if (instance != null) {
            instance.load(c);
        }
    }

    public static void reset(Context c) {
        sp(c).edit().clear().apply();
        if (instance != null) {
            instance.load(c);
        }
    }

    public int widget(int slot) {
        return slot == 0 ? leftWidget : slot == 1 ? centerWidget : rightWidget;
    }

    private static float cl(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
