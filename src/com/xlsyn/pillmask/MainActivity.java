package com.xlsyn.pillmask;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.content.Intent;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.text.InputType;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * CarPlay Ultra主题 —— iOS 风格主界面：
 *  - 我的主题：列出 Themes.ALL（当前为第 1 个主题「地图主题」，带选中对勾与迷你预览）
 *  - 状态：运行状态 / 显示屏幕（纯状态，不显示运行日志）
 *  - 控制：启动、关闭、悬浮窗权限设置、开机自启动
 */
public class MainActivity extends Activity {

    private static final int REQ_OVERLAY = 1001;

    private static final int C_BG = 0xFFF2F2F7;
    private static final int C_CARD = 0xFFFFFFFF;
    private static final int C_TEXT = 0xFF000000;
    private static final int C_BODY = 0xFF1C1C1E;
    private static final int C_SUB = 0xFF8E8E93;
    private static final int C_HEADER = 0xFF6D6D72;
    private static final int C_BLUE = 0xFF007AFF;
    private static final int C_RED = 0xFFFF3B30;
    private static final int C_GREEN = 0xFF34C759;
    private static final int C_ORANGE = 0xFFFF9500;
    private static final int C_GRAY = 0xFFC7C7CC;
    private static final int C_SEP = 0xFFE5E5EA;

    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView statusText;
    private GradientDrawable statusDotDrawable;
    private TextView displayText;
    private TextView notifStatus;
    private IosSwitch bootSwitch;
    private IosSwitch diySwitch;
    private TextView diyShapeValue;
    private final TextView[] diyMarginValues = new TextView[4];
    private TextView diyInnerValue;
    private TextView diyOuterValue;
    private final TextView[] diyWidgetValues = new TextView[3];
    private final TextView[] diyScaleValues = new TextView[3];
    private TextView diyWallpaperValue;
    private IosSwitch diyInnerMapSwitch;
    private IosSwitch diyOuterMapSwitch;
    private IosSwitch diyInnerWallSwitch;
    private IosSwitch diyOuterWallSwitch;
    private TextView diyGlowValue;
    private TextView diyAppleValue;
    private View diyInnerSwatch;
    private View diyOuterSwatch;
    private View diyAppleSwatch;
    private TextView diySpeedValue;
    private TextView diyGearValue;
    private final List<Themes.Theme> themeItems = new ArrayList<Themes.Theme>();
    private final List<TextView> themeChecks = new ArrayList<TextView>();

    private boolean autoStartDone = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(Themes.PREFS, MODE_PRIVATE);
        styleWindow();
        setContentView(buildUi());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!autoStartDone) {
                    autoStartDone = true;
                    if (Settings.canDrawOverlays(MainActivity.this) && !PillMaskService.sRunning) {
                        startMask();
                    }
                }
            }
        }, 300L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void styleWindow() {
        Window w = getWindow();
        w.setStatusBarColor(C_BG);
        w.setNavigationBarColor(C_BG);
        View decor = w.getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    // ---------------- UI 构建 ----------------

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(C_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(28));
        scroll.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        // 大标题
        TextView title = tv("Haval Tank CarPlayUltra Dashboard Theme", 30f, C_TEXT, true);
        root.addView(title);
        TextView sub = tv("哈弗坦克CarPlayUltra仪表盘主题 · v3.0 · 六大主题 + 主题DIY", 13f, C_SUB, false);
        sub.setPadding(0, dp(2), 0, dp(2));
        sub.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sub);

        // ---- 我的主题 ----
        addSectionHeader(root, "我的主题");
        final Themes.Theme current = Themes.current(this);
        LinearLayout themeCard = card();
        for (int i = 0; i < Themes.ALL.length; i++) {
            final Themes.Theme t = Themes.ALL[i];
            if (i > 0) {
                themeCard.addView(separator());
            }
            LinearLayout row = rowBase();
            row.addView(new ThemeThumbView(this, t), new LinearLayout.LayoutParams(dp(56), dp(40)));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = tv(t.name, 17f, C_BODY, false);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView desc = tv(t.desc, 13f, C_SUB, false);
            desc.setPadding(0, dp(1), 0, 0);
            texts.addView(name);
            texts.addView(desc);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(12);
            row.addView(texts, tlp);

            TextView check = tv("✓", 20f, C_BLUE, true);
            check.setVisibility(t.id.equals(current.id) ? View.VISIBLE : View.INVISIBLE);
            row.addView(check);
            themeItems.add(t);
            themeChecks.add(check);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTheme(t);
                }
            });
            themeCard.addView(row);
        }
        root.addView(themeCard);
        TextView themeNote = tv("已安装 " + Themes.ALL.length + " 个主题 · 更多主题设计中", 12f, C_SUB, false);
        themeNote.setPadding(dp(4), dp(7), 0, 0);
        root.addView(themeNote);

        // ---- 主题DIY ----
        addDiyUi(root);

        // ---- 状态 ----
        addSectionHeader(root, "状态");
        LinearLayout statusCard = card();

        LinearLayout stRow = rowBase();
        stRow.addView(tv("运行状态", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout stRight = new LinearLayout(this);
        stRight.setOrientation(LinearLayout.HORIZONTAL);
        stRight.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        statusDotDrawable = new GradientDrawable();
        statusDotDrawable.setShape(GradientDrawable.OVAL);
        statusDotDrawable.setColor(C_GRAY);
        dot.setBackground(statusDotDrawable);
        stRight.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        statusText = tv("未运行", 15f, C_BODY, false);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.leftMargin = dp(6);
        stRight.addView(statusText, stLp);
        stRow.addView(stRight);
        statusCard.addView(stRow);
        statusCard.addView(separator());

        LinearLayout dpRow = rowBase();
        dpRow.addView(tv("显示屏幕", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        displayText = tv("—", 15f, C_SUB, false);
        dpRow.addView(displayText);
        statusCard.addView(dpRow);
        root.addView(statusCard);

        // ---- 控制 ----
        addSectionHeader(root, "控制");
        LinearLayout ctrlCard = card();
        ctrlCard.setPadding(dp(12), dp(12), dp(12), dp(12));

        Button btnStart = flatButton("启动", C_BLUE, 0xFFFFFFFF);
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show();
                    openOverlaySettings();
                    return;
                }
                startMask();
            }
        });
        ctrlCard.addView(btnStart);

        Button btnStop = flatButton("关闭", 0xFFF2F2F7, C_RED);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        stopLp.topMargin = dp(10);
        btnStop.setLayoutParams(stopLp);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopMask();
            }
        });
        ctrlCard.addView(btnStop);
        root.addView(ctrlCard);

        // 权限设置 + 开机自启动
        LinearLayout miscCard = card();

        LinearLayout permRow = rowBase();
        permRow.addView(tv("悬浮窗权限设置", 17f, C_BLUE, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        permRow.addView(tv("›", 22f, C_GRAY, false));
        permRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOverlaySettings();
            }
        });
        miscCard.addView(permRow);
        miscCard.addView(separator());

        LinearLayout notifRow = rowBase();
        LinearLayout notifTexts = new LinearLayout(this);
        notifTexts.setOrientation(LinearLayout.VERTICAL);
        TextView notifTitle = tv("通知使用权", 17f, C_BODY, false);
        TextView notifDesc = tv("读取爱趣听 / QQ音乐 / 汽水音乐 / 网易云 / 酷我 / 酷狗封面", 11f, C_SUB, false);
        notifDesc.setPadding(0, dp(1), 0, 0);
        notifTexts.addView(notifTitle);
        notifTexts.addView(notifDesc);
        notifRow.addView(notifTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        notifStatus = tv("未授权", 15f, C_ORANGE, false);
        notifRow.addView(notifStatus);
        notifRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNotificationListenerSettings();
            }
        });
        miscCard.addView(notifRow);
        miscCard.addView(separator());

        LinearLayout bootRow = rowBase();
        bootRow.addView(tv("开机自启动", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bootSwitch = new IosSwitch(this);
        bootSwitch.setChecked(prefs.getBoolean("boot_autostart", false), false);
        bootSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                prefs.edit().putBoolean("boot_autostart", checked).apply();
                Toast.makeText(MainActivity.this, checked ? "已开启开机自启动" : "已关闭开机自启动", Toast.LENGTH_SHORT).show();
            }
        });
        bootRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean nv = !bootSwitch.isChecked();
                bootSwitch.setChecked(nv, true);
                prefs.edit().putBoolean("boot_autostart", nv).apply();
                Toast.makeText(MainActivity.this, nv ? "已开启开机自启动" : "已关闭开机自启动", Toast.LENGTH_SHORT).show();
            }
        });
        bootRow.addView(bootSwitch);
        miscCard.addView(bootRow);
        root.addView(miscCard);

        return scroll;
    }

    // ----------------主题DIY UI----------------

    private void refreshDiy() {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        if (diySwitch != null) diySwitch.setChecked(d.enabled, false);
        if (diyShapeValue != null) diyShapeValue.setText(shapeName(d.shape));
        float[] margins = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        for (int i = 0; i < 4; i++) {
            if (diyMarginValues[i] != null) diyMarginValues[i].setText(Math.round(margins[i] * 100f) + "%");
        }
        if (diyInnerValue != null) diyInnerValue.setText(colorLabel(d.innerColor, d.innerColor2));
        if (diyOuterValue != null) diyOuterValue.setText(colorLabel(d.outerColor, d.outerColor2));
        int[] types = {d.leftWidget, d.centerWidget, d.rightWidget};
        float[] scales = {d.leftScale, d.centerScale, d.rightScale};
        for (int i = 0; i < 3; i++) {
            if (diyWidgetValues[i] != null) diyWidgetValues[i].setText(widgetName(types[i]) + " ▾");
            if (diyScaleValues[i] != null) diyScaleValues[i].setText(String.format("%.1fx", scales[i]));
        }
        if (diyInnerMapSwitch != null) diyInnerMapSwitch.setChecked(d.innerShowMap, false);
        if (diyOuterMapSwitch != null) diyOuterMapSwitch.setChecked(d.outerShowMap, false);
        if (diyInnerWallSwitch != null) diyInnerWallSwitch.setChecked(d.innerShowWallpaper, false);
        if (diyOuterWallSwitch != null) diyOuterWallSwitch.setChecked(d.outerShowWallpaper, false);
        if (diyWallpaperValue != null) {
            diyWallpaperValue.setText(d.wallpaperPath.length() > 0 ? "已设置壁纸" : "未设置 · 扫码上传");
        }
        if (diySpeedValue != null) diySpeedValue.setText(Math.round(d.speed) + " km/h");
        if (diyGlowValue != null) diyGlowValue.setText(Math.round(d.glowDp) + "dp");
        if (diyAppleValue != null) diyAppleValue.setText(colorLabel(d.appleColor, 0));
        if (diyInnerSwatch != null) diyInnerSwatch.setBackground(makeColorDrawable(d.innerColor, d.innerColor2));
        if (diyOuterSwatch != null) diyOuterSwatch.setBackground(makeColorDrawable(d.outerColor, d.outerColor2));
        if (diyAppleSwatch != null) diyAppleSwatch.setBackground(makeColorDrawable(d.appleColor, 0));
        if (diyGearValue != null) diyGearValue.setText(d.gear == null ? "P" : d.gear);
    }

    private void addDiyUi(LinearLayout root) {
        addSectionHeader(root, "主题DIY");
        final DiyConfig d = DiyConfig.get(this);
        d.load(this);
        LinearLayout card = card();

        LinearLayout modeRow = rowBase();
        modeRow.addView(tv("DIY 模式", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        diySwitch = new IosSwitch(this);
        diySwitch.setChecked(d.enabled, false);
        diySwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "enabled", checked);
                applyDiy();
            }
        });
        modeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                diySwitch.setChecked(!diySwitch.isChecked(), true);
            }
        });
        modeRow.addView(diySwitch);
        card.addView(modeRow);
        card.addView(separator());

        LinearLayout shapeRow = rowBase();
        shapeRow.addView(tv("遮罩形状", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        diyShapeValue = tv(shapeName(d.shape), 15f, C_BLUE, false);
        shapeRow.addView(diyShapeValue);
        shapeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("遮罩形状")
                        .setItems(new String[]{"药丸", "长方形", "全屏", "纯色"}, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                DiyConfig.saveInt(MainActivity.this, "shape", which);
                                diyShapeValue.setText(shapeName(which));
                                applyDiy();
                            }
                        })
                        .show();
            }
        });
        card.addView(shapeRow);
        card.addView(separator());

        addMarginsRow(card, d);
        card.addView(separator());

        addColorsRow(card, d);
        card.addView(separator());

        addWidgetsRow(card, d);
        card.addView(separator());

        addValuesRow(card, d);
        card.addView(separator());

        LinearLayout wpRow = rowBase();
        LinearLayout wpTexts = new LinearLayout(this);
        wpTexts.setOrientation(LinearLayout.VERTICAL);
        wpTexts.addView(tv("扫码上传壁纸", 17f, C_BODY, false));
        diyWallpaperValue = tv(d.wallpaperPath.length() > 0 ? "已设置壁纸" : "未设置 · 扫码上传", 12f, C_SUB, false);
        diyWallpaperValue.setPadding(0, dp(1), 0, 0);
        wpTexts.addView(diyWallpaperValue);
        wpRow.addView(wpTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        wpRow.addView(tv("›", 22f, C_GRAY, false));
        wpRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showQrDialog();
            }
        });
        card.addView(wpRow);
        root.addView(card);
    }

    /** 上下左右边距 + 光晕调节放在同一行：五列，每列「− 数值 +」点击加减 */
    private void addMarginsRow(LinearLayout card, DiyConfig d) {
        final String[] labels = {"左", "上", "右", "下", "光晕"};
        final String[] keys = {"margin_left", "margin_top", "margin_right", "margin_bottom"};
        final float[] vals = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(8), dp(6), dp(4));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(2), 0, dp(2), 0);
            TextView lab = tv(labels[i], 13f, i == 4 ? C_BLUE : C_SUB, false);
            lab.setGravity(Gravity.CENTER);
            col.addView(lab, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            if (i < 4) {
                diyMarginValues[i] = tv(Math.round(vals[i] * 100f) + "%", 14f, C_BLUE, false);
                col.addView(stepperRow(diyMarginValues[i], new Runnable() {
                    @Override public void run() { stepMargin(idx, keys[idx], -1); }
                }, new Runnable() {
                    @Override public void run() { stepMargin(idx, keys[idx], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            } else {
                diyGlowValue = tv(Math.round(d.glowDp) + "dp", 14f, C_BLUE, false);
                col.addView(stepperRow(diyGlowValue, new Runnable() {
                    @Override public void run() { stepGlow(-1); }
                }, new Runnable() {
                    @Override public void run() { stepGlow(1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(row);
    }

    private void stepMargin(int idx, String key, int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        float[] arr = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        int cur = Math.round(arr[idx] * 100f) + delta;
        cur = Math.max(0, Math.min(45, cur));
        DiyConfig.saveFloat(this, key, cur / 100f);
        diyMarginValues[idx].setText(cur + "%");
        applyDiy();
    }

    private void stepGlow(int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        int cur = Math.max(0, Math.min(30, Math.round(d.glowDp) + delta));
        DiyConfig.saveFloat(this, "glow_dp", (float) cur);
        diyGlowValue.setText(cur + "dp");
        applyDiy();
    }

    private void stepScale(int idx, String key, int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        float[] arr = {d.leftScale, d.centerScale, d.rightScale};
        int cur = Math.round(arr[idx] * 10f) + delta;
        cur = Math.max(4, Math.min(25, cur));
        DiyConfig.saveFloat(this, key, cur / 10f);
        diyScaleValues[idx].setText(String.format("%.1fx", cur / 10f));
        applyDiy();
    }

    private View stepBtn(final String text, final Runnable action) {
        TextView b = tv(text, 18f, C_BLUE, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFEEF1F5);
        g.setCornerRadius(dp(8));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private LinearLayout stepperRow(final TextView value, final Runnable minus, final Runnable plus) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(stepBtn("−", minus));
        value.setGravity(Gravity.CENTER);
        r.addView(value, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(stepBtn("+", plus));
        return r;
    }

    /** 内部/外部颜色 + 内部/外部显示地图 + 内部/外部显示壁纸 同一行（六列） */
    private void addColorsRow(LinearLayout card, DiyConfig d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.addView(makeColorCell("内部颜色", true, d.innerColor, d.innerColor2),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(6)));
        row.addView(makeColorCell("外部颜色", false, d.outerColor, d.outerColor2),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(6)));
        diyInnerMapSwitch = new IosSwitch(this);
        diyInnerMapSwitch.setChecked(d.innerShowMap, false);
        diyInnerMapSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "inner_show_map", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("内部显示地图", diyInnerMapSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(6)));
        diyOuterMapSwitch = new IosSwitch(this);
        diyOuterMapSwitch.setChecked(d.outerShowMap, false);
        diyOuterMapSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "outer_show_map", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("外部显示地图", diyOuterMapSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(6)));
        diyInnerWallSwitch = new IosSwitch(this);
        diyInnerWallSwitch.setChecked(d.innerShowWallpaper, false);
        diyInnerWallSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "inner_show_wallpaper", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("内部显示壁纸", diyInnerWallSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(6)));
        diyOuterWallSwitch = new IosSwitch(this);
        diyOuterWallSwitch.setChecked(d.outerShowWallpaper, false);
        diyOuterWallSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "outer_show_wallpaper", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("外部显示壁纸", diyOuterWallSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
    }

    private LinearLayout makeColorCell(String label, final boolean inner, int c1, int c2) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        View sw = new View(this);
        sw.setBackground(makeColorDrawable(c1, c2));
        if (inner) diyInnerSwatch = sw; else diyOuterSwatch = sw;
        col.addView(sw, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(26)));
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setPadding(0, dp(4), 0, 0);
        line.addView(tv(label, 13f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = tv(colorLabel(c1, c2), 11f, C_BLUE, false);
        if (inner) diyInnerValue = val; else diyOuterValue = val;
        line.addView(val);
        col.addView(line);
        col.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showColorDialog(inner ? 0 : 1);
            }
        });
        return col;
    }

    private View gap(int wdp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(wdp), dp(1)));
        return v;
    }

    /** 内部/外部显示地图：标签 + iOS 开关 */
    private LinearLayout makeMapCell(String label, IosSwitch sw) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER);
        TextView t = tv(label, 11f, C_BODY, false);
        t.setMaxLines(2);
        labelRow.addView(t);
        col.addView(labelRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));
        col.addView(sw);
        return col;
    }

    /** 左中右三个部件 + 图标颜色放在同一行；各列类型可选 无/速度/挡位/音乐/苹果图标 + 缩放加减 */
    private void addWidgetsRow(LinearLayout card, DiyConfig d) {
        final String[] labels = {"左部件", "中部件", "右部件"};
        final int[] types = {d.leftWidget, d.centerWidget, d.rightWidget};
        final float[] scales = {d.leftScale, d.centerScale, d.rightScale};
        final String[] typeKeys = {"widget_left", "widget_center", "widget_right"};
        final String[] scaleKeys = {"scale_left", "scale_center", "scale_right"};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(8), dp(6), dp(6));
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(dp(3), 0, dp(3), 0);
            if (i < 3) {
                col.addView(tv(labels[i], 12f, C_SUB, false));
                diyWidgetValues[i] = tv(widgetName(types[i]) + " ▾", 15f, C_BLUE, false);
                diyWidgetValues[i].setPadding(dp(4), dp(2), dp(4), dp(2));
                diyWidgetValues[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(labels[idx])
                                .setItems(new String[]{"无", "速度", "挡位", "音乐", "苹果图标"}, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        DiyConfig.saveInt(MainActivity.this, typeKeys[idx], which);
                                        diyWidgetValues[idx].setText(widgetName(which) + " ▾");
                                        applyDiy();
                                    }
                                })
                                .show();
                    }
                });
                col.addView(diyWidgetValues[i]);
                diyScaleValues[i] = tv(String.format("%.1fx", scales[i]), 14f, C_BLUE, false);
                col.addView(stepperRow(diyScaleValues[i], new Runnable() {
                    @Override public void run() { stepScale(idx, scaleKeys[idx], -1); }
                }, new Runnable() {
                    @Override public void run() { stepScale(idx, scaleKeys[idx], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            } else {
                col.addView(tv("图标颜色", 12f, C_SUB, false));
                View sw = new View(this);
                sw.setBackground(makeColorDrawable(d.appleColor, 0));
                diyAppleSwatch = sw;
                col.addView(sw, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)));
                diyAppleValue = tv(colorLabel(d.appleColor, 0), 11f, C_BLUE, false);
                diyAppleValue.setPadding(0, dp(4), 0, 0);
                col.addView(diyAppleValue);
                col.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showColorDialog(2); }
                });
            }
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(row);
    }

    /** 车速、挡位放同一行 */
    private void addValuesRow(LinearLayout card, DiyConfig d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout speedBox = new LinearLayout(this);
        speedBox.setOrientation(LinearLayout.HORIZONTAL);
        speedBox.setGravity(Gravity.CENTER_VERTICAL);
        speedBox.addView(tv("车速", 14f, C_BODY, false));
        diySpeedValue = tv(String.valueOf(Math.round(d.speed)) + " km/h", 14f, C_BLUE, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        speedBox.addView(diySpeedValue, slp);
        speedBox.setPadding(dp(8), dp(10), dp(8), dp(10));
        speedBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showValueDialog("车速数值", "speed", String.valueOf(Math.round(DiyConfig.get(MainActivity.this).speed))); }
        });
        row.addView(speedBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout gearBox = new LinearLayout(this);
        gearBox.setOrientation(LinearLayout.HORIZONTAL);
        gearBox.setGravity(Gravity.CENTER_VERTICAL);
        gearBox.addView(tv("挡位", 14f, C_BODY, false));
        diyGearValue = tv(d.gear == null ? "P" : d.gear, 14f, C_BLUE, false);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = dp(8);
        gearBox.addView(diyGearValue, glp);
        gearBox.setPadding(dp(8), dp(10), dp(8), dp(10));
        gearBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showValueDialog("挡位数值", "gear", DiyConfig.get(MainActivity.this).gear); }
        });
        row.addView(gearBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
    }

    private void showValueDialog(final String title, final String key, String current) {
        final EditText et = new EditText(this);
        et.setText(current);
        et.setInputType(key.equals("speed") ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL : InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String v = et.getText().toString();
                        Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                        i.setPackage(getPackageName());
                        if (key.equals("speed")) {
                            try { i.putExtra("speed", Float.parseFloat(v)); } catch (Throwable t) { return; }
                        } else {
                            i.putExtra("gear", v);
                        }
                        sendBroadcast(i);
                        Toast.makeText(MainActivity.this, "已设置" + title, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private GradientDrawable makeColorDrawable(int c1, int c2) {
        GradientDrawable g = new GradientDrawable();
        if (c2 != 0) {
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            g.setColors(new int[]{c1, c2});
        } else {
            g.setColor(c1);
        }
        g.setCornerRadius(dp(7));
        g.setStroke(dp(1), 0x33000000);
        return g;
    }

    private static String colorLabel(int c1, int c2) {
        if (c2 != 0) {
            return "渐变";
        }
        return hexArgb(c1);
    }

    private void applyColorPreview(View preview, TextView text, int c1, int c2) {
        preview.setBackground(makeColorDrawable(c1, c2));
        text.setText("当前：" + hexArgb(c1) + (c2 != 0 ? " → " + hexArgb(c2) : "") + "（" + colorLabel(c1, c2) + "）");
    }

    private void showColorDialog(final int mode) {
        final boolean inner = mode == 0;
        final boolean isApple = mode == 2;
        final DiyConfig d = DiyConfig.get(this);
        d.load(this);
        final int startColor = isApple ? d.appleColor : (inner ? d.innerColor : d.outerColor);
        final int startColor2 = isApple ? 0 : (inner ? d.innerColor2 : d.outerColor2);
        final int[] sel = {startColor, startColor2};
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(4));

        final View preview = new View(this);
        preview.setBackground(makeColorDrawable(sel[0], sel[1]));
        box.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30)));
        final TextView previewText = tv("", 12f, C_SUB, false);
        previewText.setPadding(0, dp(4), 0, dp(8));
        box.addView(previewText);
        applyColorPreview(preview, previewText, sel[0], sel[1]);

        final int[] alphaCur = {(startColor >>> 24) & 0xFF};
        final TextView alphaText = tv(String.valueOf(alphaCur[0]), 15f, C_BLUE, false);
        box.addView(tv("色盘（点选）", 12f, C_SUB, false));
        final ColorPaletteView pal = new ColorPaletteView(this);
        pal.setOnColorPickListener(new ColorPaletteView.OnColorPickListener() {
            @Override
            public void onPick(int color) {
                sel[0] = (alphaCur[0] << 24) | (color & 0xFFFFFF);
                sel[1] = 0;
                applyColorPreview(preview, previewText, sel[0], sel[1]);
            }
        });
        box.addView(pal, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)));

        box.addView(tv("透明度（0 透明 / 255 不透明，点 − / + 每次 5）", 12f, C_SUB, false));
        box.addView(stepperRow(alphaText, new Runnable() {
            @Override public void run() { changeDialogAlpha(alphaCur, -5, alphaText, sel, preview, previewText); }
        }, new Runnable() {
            @Override public void run() { changeDialogAlpha(alphaCur, 5, alphaText, sel, preview, previewText); }
        }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        box.addView(tv("常用颜色", 12f, C_SUB, false));
        LinearLayout commonRow = new LinearLayout(this);
        commonRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] commons = {0xFFFFFFFF, 0xFF000000, 0xFF8E8E93, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00,
                0xFF34C759, 0xFF32D5C8, 0xFF007AFF, 0xFFAF52DE, 0xFFFF2D55, 0x00000000};
        for (int i = 0; i < commons.length; i++) {
            final int c = commons[i];
            View sw = new View(this);
            sw.setBackground(makeColorDrawable(c, 0));
            sw.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sel[0] = c == 0 ? 0x00000000 : ((alphaCur[0] << 24) | (c & 0xFFFFFF));
                    sel[1] = 0;
                    applyColorPreview(preview, previewText, sel[0], sel[1]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(26), 1f);
            lp.setMargins(dp(2), dp(3), dp(2), dp(3));
            commonRow.addView(sw, lp);
        }
        box.addView(commonRow);

        box.addView(tv("推荐渐变色", 12f, C_SUB, false));
        final int[][] grads = {
                {0xFF0E7B7E, 0xFF084F54}, {0xFF422D66, 0xFF140E26}, {0xFFF7971E, 0xFFFFD200},
                {0xFF2193B0, 0xFF6DD5ED}, {0xFF8E2DE2, 0xFF4A00E0}, {0xFF11998E, 0xFF38EF7D}
        };
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout gr = new LinearLayout(this);
            gr.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 3; col++) {
                final int[] pair = grads[rowIdx * 3 + col];
                View sw = new View(this);
                sw.setBackground(makeColorDrawable(pair[0], pair[1]));
                sw.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sel[0] = pair[0];
                        sel[1] = isApple ? 0 : pair[1];
                        alphaCur[0] = 255;
                        alphaText.setText("255");
                        applyColorPreview(preview, previewText, sel[0], sel[1]);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(24), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                gr.addView(sw, lp);
            }
            box.addView(gr);
        }
        scroll.addView(box);

        new AlertDialog.Builder(this)
                .setTitle(isApple ? "苹果图标颜色" : (inner ? "内部颜色/透明度" : "外部颜色/透明度"))
                .setView(scroll)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (isApple) {
                            DiyConfig.saveInt(MainActivity.this, "apple_color", sel[0]);
                            if (diyAppleValue != null) diyAppleValue.setText(colorLabel(sel[0], 0));
                        } else {
                            String key = inner ? "inner_color" : "outer_color";
                            String key2 = inner ? "inner_color2" : "outer_color2";
                            DiyConfig.saveInt(MainActivity.this, key, sel[0]);
                            DiyConfig.saveInt(MainActivity.this, key2, sel[1]);
                            if (inner) diyInnerValue.setText(colorLabel(sel[0], sel[1]));
                            else diyOuterValue.setText(colorLabel(sel[0], sel[1]));
                        }
                        applyDiy();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void changeDialogAlpha(int[] alphaCur, int delta, TextView alphaText, int[] sel,
                                   View preview, TextView previewText) {
        alphaCur[0] = Math.max(0, Math.min(255, alphaCur[0] + delta));
        alphaText.setText(String.valueOf(alphaCur[0]));
        int a = alphaCur[0] << 24;
        sel[0] = a | (sel[0] & 0xFFFFFF);
        if (sel[1] != 0) {
            sel[1] = a | (sel[1] & 0xFFFFFF);
        }
        applyColorPreview(preview, previewText, sel[0], sel[1]);
    }

    private void showQrDialog() {
        WallpaperUploadServer server = WallpaperUploadServer.get(this);
        server.start();
        String url = server.getUrl();
        Bitmap qr = QrCodec.encode(url, dp(220));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(qr);
            box.addView(iv);
        }
        TextView t = tv("手机扫码打开上传页：", 15f, C_BODY, false);
        t.setPadding(0, dp(10), 0, 0);
        box.addView(t);
        TextView u = tv(url, 13f, C_BLUE, false);
        box.addView(u);
        TextView hint = tv("手机与模拟器需在同一网络；上传后自动应用为 DIY 壁纸", 12f, C_SUB, false);
        hint.setPadding(0, dp(8), 0, 0);
        box.addView(hint);
        new AlertDialog.Builder(this)
                .setTitle("扫码上传壁纸")
                .setView(box)
                .setPositiveButton("关闭", null)
                .setNeutralButton("清除壁纸", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        DiyConfig.saveString(MainActivity.this, "wallpaper_path", "");
                        if (diyWallpaperValue != null) diyWallpaperValue.setText("未设置 · 扫码上传");
                        applyDiy();
                    }
                })
                .show();
    }

    private void applyDiy() {
        DiyConfig.reload(this);
        Intent i = new Intent(PillMaskService.ACTION_CONFIG);
        i.setPackage(getPackageName());
        i.putExtra("diy_reload", true);
        sendBroadcast(i);
    }

    private static String shapeName(int shape) {
        return shape == DiyConfig.SHAPE_RECT ? "长方形" : shape == DiyConfig.SHAPE_FULL ? "全屏"
                : shape == DiyConfig.SHAPE_SOLID ? "纯色" : "药丸";
    }

    private static String widgetName(int type) {
        return type == DiyConfig.W_SPEED ? "速度" : type == DiyConfig.W_GEAR ? "挡位"
                : type == DiyConfig.W_MUSIC ? "音乐" : type == DiyConfig.W_APPLE ? "苹果图标" : "无";
    }

    private static String hexArgb(int argb) {
        return "#" + String.format("%08X", argb);
    }

    private void addSectionHeader(LinearLayout root, String text) {
        TextView t = tv(text, 13f, C_HEADER, false);
        t.setPadding(dp(4), dp(22), 0, 0);
        root.addView(t);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(C_CARD);
        g.setCornerRadius(dp(14));
        c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout rowBase() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(54));
        r.setPadding(dp(16), dp(10), dp(16), dp(10));
        r.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private View separator() {
        View v = new View(this);
        v.setBackgroundColor(C_SEP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.leftMargin = dp(16);
        v.setLayoutParams(lp);
        return v;
    }

    private Button flatButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        b.setStateListAnimator(null);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50)));
        return b;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ---------------- 行为 ----------------

    private void selectTheme(Themes.Theme t) {
        boolean changed = !t.id.equals(Themes.current(this).id);
        if (!changed) {
            return;
        }
        Themes.select(this, t.id);
        for (int i = 0; i < themeItems.size(); i++) {
            themeChecks.get(i).setVisibility(themeItems.get(i).id.equals(t.id) ? View.VISIBLE : View.INVISIBLE);
        }
        if (PillMaskService.sRunning) {
            startMask();
        }
    }

    private void startMask() {
        Intent i = new Intent(this, PillMaskService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 400L);
    }

    private void stopMask() {
        stopService(new Intent(this, PillMaskService.class));
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 300L);
    }

    private boolean isNotificationListenerGranted() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            return enabled != null && enabled.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void openNotificationListenerSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开通知使用权设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Throwable ignored) {
                Toast.makeText(this, "无法打开悬浮窗权限设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void refresh() {
        boolean perm = Settings.canDrawOverlays(this);
        String st;
        int dotColor;
        if (!perm) {
            st = "需要悬浮窗权限";
            dotColor = C_ORANGE;
        } else if (PillMaskService.sRunning) {
            st = "运行中";
            dotColor = C_GREEN;
        } else {
            st = "未运行";
            dotColor = C_GRAY;
        }
        if (statusText != null) {
            statusText.setText(st);
        }
        if (statusDotDrawable != null) {
            statusDotDrawable.setColor(dotColor);
        }
        if (displayText != null) {
            if (PillMaskService.sRunning && PillMaskService.sDisplayDesc != null
                    && PillMaskService.sDisplayDesc.length() > 0) {
                displayText.setText(PillMaskService.sDisplayDesc);
                displayText.setTextColor(C_BODY);
            } else {
                displayText.setText("—");
                displayText.setTextColor(C_SUB);
            }
        }
        if (notifStatus != null) {
            boolean granted = isNotificationListenerGranted();
            notifStatus.setText(granted ? "已授权" : "未授权");
            notifStatus.setTextColor(granted ? C_GREEN : C_ORANGE);
        }
        if (bootSwitch != null) {
            bootSwitch.setChecked(prefs.getBoolean("boot_autostart", false), false);
        }
        refreshDiy();
    }
}
