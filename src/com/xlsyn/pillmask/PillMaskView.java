package com.xlsyn.pillmask;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.text.TextPaint;

/**
 * 药丸遮罩视图，支持两种主题样式：
 *  - STYLE_MAP（地图主题）：整屏黑 + 药丸透明孔透出底层地图 + 细亮线 + 纵向渐变光晕
 *  - STYLE_WHITE（纯白主题）：孔外纯黑、孔内纯白不透明；中间 Apple 标志 + “CarPlay Ultra” 字样，
 *    右侧小方块显示网易云音乐当前封面（无封面/无权限时为蓝色渐变占位块）
 */
public class PillMaskView extends View {

    private static final int GLOW_PASSES = 12;
    private static final String APPLE_PATH_D = "M318.7 268.7c-.2-36.7 16.4-64.4 50-84.8-18.8-26.9-47.2-41.7-84.7-44.6-35.5-2.8-74.3 20.7-88.5 20.7-15 0-49.4-19.7-76.4-19.7C63.3 141.2 4 184.8 4 273.5q0 39.3 14.4 81.2c12.8 36.7 59 126.7 107.2 125.2 25.2-.6 43-17.9 75.8-17.9 31.8 0 48.3 17.9 76.4 17.9 48.6-.7 90.4-82.5 102.6-119.3-65.2-30.7-61.7-90-61.7-91.9zm-56.6-164.2c27.3-32.4 24.8-61.9 24-72.5-24.1 1.4-52 16.4-67.9 34.9-17.5 19.8-27.8 44.3-25.6 71.9 26.1 2 49.9-11.4 69.5-34.3z";

    private final Themes.Theme theme;
    private final Paint maskPaint = new Paint();
    private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint logoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coverPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint musicTitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint musicArtistPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path maskPath = new Path();
    private final Path coverClip = new Path();
    private final Path pillPath = new Path();
    private final RectF pillRect = new RectF();
    private final RectF coverDst = new RectF();
    private final Rect srcRect = new Rect();
    private final float density;

    private float wRatio;
    private float hRatio;
    private float radiusRatio;
    private float ringDp;
    private float glowDp;
    private int ringColor;
    private int glowColor;
    private float glowAlpha;
    private float[] glowStops;
    private float[] glowFactors;
    private DiyConfig diy;
    private Bitmap diyWallpaper;
    private String diyWallpaperPath = "";

    // 纯白主题缓存
    private Path applePath;
    private float appleH = -1f;
    private Bitmap wallpaperBitmap;
    private int[] wallpaperGlowColors; // 从壁纸采样出的光晕/边框颜色（5 档，对应 glowStops）

    // 封面轮询
    private volatile boolean polling;
    private Thread pollThread;

    public PillMaskView(Context context, Themes.Theme theme, SharedPreferences sp) {
        super(context);
        this.theme = theme;
        density = context.getResources().getDisplayMetrics().density;
        maskPaint.setColor(Color.BLACK);
        maskPaint.setStyle(Paint.Style.FILL);
        whitePaint.setColor(Color.WHITE);
        whitePaint.setStyle(Paint.Style.FILL);
        blackPaint.setColor(Color.BLACK);
        blackPaint.setStyle(Paint.Style.FILL);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeJoin(Paint.Join.ROUND);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
        logoPaint.setColor(0xFF111111);
        logoPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(0xFF1C1C1E);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setLetterSpacing(-0.01f);
        cardPaint.setColor(0xE6161C24);
        cardPaint.setStyle(Paint.Style.FILL);
        cardStrokePaint.setColor(0x66FFFFFF);
        cardStrokePaint.setStyle(Paint.Style.STROKE);
        cardStrokePaint.setStrokeWidth(1.2f * density);
        musicTitlePaint.setColor(Color.WHITE);
        musicTitlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        musicArtistPaint.setColor(0xC8C8D0);
        if (theme.wallpaperResId != 0) {
            wallpaperBitmap = BitmapFactory.decodeResource(getResources(), theme.wallpaperResId);
            wallpaperGlowColors = sampleWallpaperColors(wallpaperBitmap);
        }
        applyPrefs(sp);
    }

    public void applyPrefs(SharedPreferences sp) {
        wRatio = clamp(sp.getFloat("w_ratio", theme.wRatio), 0.20f, 1.00f);
        hRatio = clamp(sp.getFloat("h_ratio", theme.hRatio), 0.20f, 1.00f);
        radiusRatio = clamp(sp.getFloat("radius_ratio", theme.radiusRatio), 0.0f, 0.5f);
        ringDp = clamp(sp.getFloat("ring_dp", theme.ringDp), 0.0f, 30.0f);
        glowDp = clamp(sp.getFloat("glow_dp", theme.glowDp), 0.0f, 80.0f);
        ringColor = sp.getInt("ring_color", theme.ringColor);
        glowColor = sp.getInt("glow_color", theme.glowColor);
        glowAlpha = clamp(sp.getFloat("glow_alpha", theme.glowAlpha), 0.0f, 255.0f);
        glowStops = theme.glowStops;
        glowFactors = theme.glowFactors;
        diy = DiyConfig.get(getContext());
        diy.load(getContext());
        if (diy.wallpaperPath != null && !diy.wallpaperPath.equals(diyWallpaperPath)) {
            diyWallpaperPath = diy.wallpaperPath;
            diyWallpaper = null;
            if (diyWallpaperPath.length() > 0) {
                try {
                    diyWallpaper = BitmapFactory.decodeFile(diyWallpaperPath);
                } catch (Throwable ignored) {
                }
            }
        }
        invalidate();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (theme.style == Themes.STYLE_WHITE || theme.style == Themes.STYLE_TEAL
                || theme.style == Themes.STYLE_WALLPAPER || theme.style == Themes.STYLE_MAP_MUSIC
                || theme.style == Themes.STYLE_PURPLE) {
            startPolling();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopPolling();
        super.onDetachedFromWindow();
    }

    private void startPolling() {
        if (polling) {
            return;
        }
        polling = true;
        final Context app = getContext().getApplicationContext();
        pollThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (polling) {
                    String keyBefore = NowPlaying.lastKey;
                    Bitmap coverBefore = NowPlaying.cover;
                    NowPlaying.refresh(app);
                    if (coverBefore != NowPlaying.cover || !keyBefore.equals(NowPlaying.lastKey)) {
                        postInvalidate();
                    }
                    try {
                        Thread.sleep(2000L);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        }, "nowplaying-poll");
        pollThread.setDaemon(true);
        pollThread.start();
    }

    private void stopPolling() {
        polling = false;
        pollThread = null;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        appleH = -1f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int W = getWidth();
        final int H = getHeight();
        if (W <= 0 || H <= 0) {
            return;
        }
        if (diy != null && diy.enabled) {
            drawDiy(canvas, W, H);
        } else if (theme.style == Themes.STYLE_MAP || theme.style == Themes.STYLE_MAP_MUSIC) {
            drawMap(canvas, W, H);
        } else {
            drawSolid(canvas, W, H);
        }
    }

    // ---------------- 地图主题 ----------------

    private void drawMap(Canvas canvas, int W, int H) {
        final float pw = W * wRatio;
        final float ph = H * hRatio;
        final float radius = ph * radiusRatio;
        pillRect.set((W - pw) / 2f, (H - ph) / 2f, (W + pw) / 2f, (H + ph) / 2f);

        maskPath.reset();
        maskPath.setFillType(Path.FillType.EVEN_ODD);
        maskPath.addRect(0f, 0f, (float) W, (float) H, Path.Direction.CW);
        maskPath.addRoundRect(pillRect, radius, radius, Path.Direction.CCW);
        canvas.drawPath(maskPath, maskPaint);

        final float ringPx = ringDp * density;
        final float glowPx = glowDp * density;
        final int gr = Color.red(glowColor);
        final int gg = Color.green(glowColor);
        final int gb = Color.blue(glowColor);
        if (glowPx > 0f && glowStops != null && glowFactors != null) {
            final int n = Math.min(glowStops.length, glowFactors.length);
            for (int i = 0; i < GLOW_PASSES; i++) {
                float t = (i + 1f) / GLOW_PASSES;
                float sw = ringPx + glowPx * t;
                float fade = (1f - t) * (1f - t);
                int baseA = (int) (glowAlpha * fade) + 2;
                int[] colors = new int[n];
                for (int k = 0; k < n; k++) {
                    int a = Math.max(1, Math.min(255, (int) (baseA * glowFactors[k])));
                    int src = glowColorAt(k);
                    colors[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                }
                LinearGradient grad = new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                        colors, glowStops, Shader.TileMode.CLAMP);
                glowPaint.setStrokeWidth(Math.max(sw, 1f));
                glowPaint.setShader(grad);
                glowPaint.setColor(Color.WHITE);
                canvas.drawRoundRect(pillRect, radius, radius, glowPaint);
            }
            glowPaint.setShader(null);
        }
        if (ringPx > 0f) {
            ringPaint.setStrokeWidth(ringPx);
            ringPaint.setColor(ringColor);
            canvas.drawRoundRect(pillRect, radius, radius, ringPaint);
        }
        if (theme.style == Themes.STYLE_MAP_MUSIC) {
            drawMusicCard(canvas, pw, ph);
        }
    }

    /** 地图音乐主题：药丸右侧只显示网易云音乐封面（圆角方块，无卡片/文字） */
    private void drawMusicCard(Canvas canvas, float pw, float ph) {
        final float coverSize = pw * 0.180f;
        final float coverCx = pillRect.right - pw * 0.150f;
        final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
        drawCover(canvas, dst, coverSize * 0.18f);
    }

    /** 从壁纸纵向 5 个位置采样颜色（每处横向取一段平均），用作光晕/边框渐变色 */
    private int[] sampleWallpaperColors(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) {
            return null;
        }
        final int bw = bmp.getWidth();
        final int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) {
            return null;
        }
        final float[] fr = {0f, 0.25f, 0.5f, 0.75f, 1f};
        int[] out = new int[fr.length];
        for (int k = 0; k < fr.length; k++) {
            long r = 0, g = 0, b = 0;
            int cnt = 0;
            int y0 = Math.max(0, Math.min(bh - 1, (int) (bh * fr[k])));
            int step = Math.max(1, bw / 40);
            for (int x = Math.max(0, bw / 4); x < bw * 3 / 4; x += step) {
                for (int dy = -2; dy <= 2; dy++) {
                    int y = Math.max(0, Math.min(bh - 1, y0 + dy));
                    int c = bmp.getPixel(x, y);
                    r += Color.red(c);
                    g += Color.green(c);
                    b += Color.blue(c);
                    cnt++;
                }
            }
            if (cnt > 0) {
                out[k] = brighten(Color.rgb((int) (r / cnt), (int) (g / cnt), (int) (b / cnt)));
            } else {
                out[k] = 0xFF888888;
            }
        }
        return out;
    }

    /** 提亮并向白色混合，保证采样色在黑底上能发出可见光晕 */
    private static int brighten(int c) {
        int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        r = (int) (r + (255 - r) * 0.28f);
        g = (int) (g + (255 - g) * 0.28f);
        b = (int) (b + (255 - b) * 0.28f);
        return Color.rgb(r, g, b);
    }

    /** 按位置取光晕/边框颜色：壁纸主题用采样色，青绿主题用预设渐变，其余用单色 */
    private int glowColorAt(int k) {
        if (theme.glowFromWallpaper && wallpaperGlowColors != null && k < wallpaperGlowColors.length) {
            return wallpaperGlowColors[k];
        }
        if (theme.gradientColors != null && k < theme.gradientColors.length) {
            return theme.gradientColors[k];
        }
        return glowColor;
    }

    // ---------------- 纯色主题（纯白 / 青绿） ----------------

    private void drawSolid(Canvas canvas, int W, int H) {
        final float pw = W * wRatio;
        final float ph = H * hRatio;
        final float radius = ph * radiusRatio;
        pillRect.set((W - pw) / 2f, (H - ph) / 2f, (W + pw) / 2f, (H + ph) / 2f);

        // 孔外纯黑，孔内不透明底色（纯白 / 青绿）
        canvas.drawRect(0f, 0f, (float) W, (float) H, blackPaint);

        // 青绿主题：药丸外圈渐变光晕（左右两端最亮、上下边最淡），与地图主题同一套纵向渐变
        if ((theme.style == Themes.STYLE_TEAL || theme.style == Themes.STYLE_WALLPAPER
                || theme.style == Themes.STYLE_PURPLE)
                && glowDp > 0f && glowStops != null && glowFactors != null) {
            final float ringPx = ringDp * density;
            final float glowPx = glowDp * density;
            final int gr = Color.red(glowColor);
            final int gg = Color.green(glowColor);
            final int gb = Color.blue(glowColor);
            final int n = Math.min(glowStops.length, glowFactors.length);
            for (int i = 0; i < GLOW_PASSES; i++) {
                float t = (i + 1f) / GLOW_PASSES;
                float sw = ringPx + glowPx * t;
                float fade = (1f - t) * (1f - t);
                int baseA = (int) (glowAlpha * fade) + 2;
                int[] colors = new int[n];
                for (int k = 0; k < n; k++) {
                    int a = Math.max(1, Math.min(255, (int) (baseA * glowFactors[k])));
                    int src = glowColorAt(k);
                    colors[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                }
                LinearGradient grad = new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                        colors, glowStops, Shader.TileMode.CLAMP);
                glowPaint.setStrokeWidth(Math.max(sw, 1f));
                glowPaint.setShader(grad);
                glowPaint.setColor(Color.WHITE);
                canvas.drawRoundRect(pillRect, radius, radius, glowPaint);
            }
            glowPaint.setShader(null);
        }

        if (theme.wallpaperResId != 0 && wallpaperBitmap != null) {
            // 壁纸主题：药丸内部铺用户提供的壁纸（center-crop 填满胶囊）
            pillPath.reset();
            pillPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(pillPath);
            float bw = wallpaperBitmap.getWidth();
            float bh = wallpaperBitmap.getHeight();
            if (bw > 0f && bh > 0f) {
                float sc = Math.max(pw / bw, ph / bh);
                float sw = pw / sc;
                float sh = ph / sc;
                float sx0 = (bw - sw) / 2f;
                float sy0 = (bh - sh) / 2f;
                srcRect.set((int) sx0, (int) sy0, (int) (sx0 + sw), (int) (sy0 + sh));
                canvas.drawBitmap(wallpaperBitmap, srcRect, pillRect, coverPaint);
            }
            canvas.restore();
        } else {
            if (theme.pillColorTop == theme.pillColorBottom) {
                whitePaint.setShader(null);
                whitePaint.setColor(theme.pillColorTop);
            } else if (theme.diagonalFill) {
                // 左上正常 → 右下更暗的斜向渐变
                whitePaint.setShader(new LinearGradient(pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                        new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
            } else if (theme.horizontalFill) {
                whitePaint.setShader(new LinearGradient(pillRect.left, 0f, pillRect.right, 0f,
                        new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
            } else {
                whitePaint.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                        new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
            }
            canvas.drawRoundRect(pillRect, radius, radius, whitePaint);
            whitePaint.setShader(null);
        }

        // 青绿主题：药丸边缘细亮线
        if ((theme.style == Themes.STYLE_TEAL || theme.style == Themes.STYLE_WALLPAPER
                || theme.style == Themes.STYLE_PURPLE) && ringDp > 0f) {
            ringPaint.setStrokeWidth(ringDp * density);
            if (glowStops != null && glowFactors != null
                    && (theme.gradientColors != null || wallpaperGlowColors != null)) {
                int n = Math.min(glowStops.length, glowFactors.length);
                int[] rim = new int[n];
                for (int k = 0; k < n; k++) {
                    int src = glowColorAt(k);
                    int a = Math.max(20, Math.min(255, (int) (255f * glowFactors[k])));
                    rim[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                }
                ringPaint.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                        rim, glowStops, Shader.TileMode.CLAMP));
            } else {
                ringPaint.setColor(ringColor);
            }
            canvas.drawRoundRect(pillRect, radius, radius, ringPaint);
            ringPaint.setShader(null);
        }

        if (theme.style == Themes.STYLE_WHITE) {
            // 纯白主题：中间 Apple 标志 + “CarPlay Ultra”，右侧封面方块
            drawLogoAndText(canvas, pw, ph);
            final float coverSize = pw * 0.170f;
            final float coverCx = pillRect.right - pw * 0.155f;
            final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                    coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
            drawCover(canvas, dst, coverSize * 0.18f);
        } else if (theme.style == Themes.STYLE_TEAL) {
            // 青绿主题：无标志文字，封面居中并放大
            final float coverSize = pw * 0.230f;
            final RectF dst = new RectF(pillRect.centerX() - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                    pillRect.centerX() + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
            drawCover(canvas, dst, coverSize * 0.15f);
        } else if (theme.style == Themes.STYLE_PURPLE) {
            // 紫色心情：无标志文字，封面放右侧
            final float coverSize = pw * 0.170f;
            final float coverCx = pillRect.right - pw * 0.150f;
            final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                    coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
            drawCover(canvas, dst, coverSize * 0.18f);
        } else if (theme.style == Themes.STYLE_WALLPAPER) {
            // 壁纸主题：无标志文字，封面缩小移到右侧
            final float coverSize = pw * 0.130f;
            final float coverCx = pillRect.right - pw * 0.150f;
            final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                    coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
            drawCover(canvas, dst, coverSize * 0.18f);
        }
    }

    /** 中间：Apple 标志 + “CarPlay Ultra” 字样（整体在药丸内居中，略左移与右侧方块视觉平衡） */
    private void drawLogoAndText(Canvas canvas, float pw, float ph) {
        float logoH = ph * 0.160f;
        float logoW = logoH * 384f / 512f;
        textPaint.setTextSize(ph * 0.130f);
        final String label = "CarPlay Ultra";
        float tw = textPaint.measureText(label);
        float gap = ph * 0.040f;
        float total = logoW + gap + tw;
        float maxTotal = pw * 0.55f;
        if (total > maxTotal) {
            float k = maxTotal / total;
            logoH *= k;
            logoW *= k;
            textPaint.setTextSize(textPaint.getTextSize() * k);
            tw *= k;
            gap *= k;
            total = logoW + gap + tw;
        }
        if (applePath == null || Math.abs(appleH - logoH) > 0.01f) {
            applePath = SvgPath.parse(APPLE_PATH_D);
            Matrix m = new Matrix();
            float s = logoH / 512f;
            m.postScale(s, s);
            m.postTranslate(-384f * s / 2f, -512f * s / 2f);
            applePath.transform(m);
            appleH = logoH;
        }
        final float groupCx = pillRect.centerX() - pw * 0.01f;
        final float startX = groupCx - total / 2f;
        canvas.save();
        canvas.translate(startX + logoW / 2f, pillRect.centerY());
        canvas.drawPath(applePath, logoPaint);
        canvas.restore();
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, startX + logoW + gap, baseline, textPaint);
    }

    /** 圆角方形封面：网易云当前封面 center-crop；无封面时蓝色渐变占位 */
    private void drawCover(Canvas canvas, RectF dst, float cornerRadius) {
        coverClip.reset();
        coverClip.addRoundRect(dst, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(coverClip);
        Bitmap bmp = NowPlaying.cover;
        final float size = dst.width();
        if (bmp != null && !bmp.isRecycled()) {
            float bw = bmp.getWidth();
            float bh = bmp.getHeight();
            if (bw > 0f && bh > 0f) {
                float sc = Math.max(size / bw, size / bh);
                float sw = size / sc;
                float sh = size / sc;
                float sx0 = (bw - sw) / 2f;
                float sy0 = (bh - sh) / 2f;
                srcRect.set((int) sx0, (int) sy0, (int) (sx0 + sw), (int) (sy0 + sh));
                canvas.drawBitmap(bmp, srcRect, dst, coverPaint);
            }
        } else {
            placeholderPaint.setShader(new LinearGradient(dst.left, dst.top, dst.right, dst.bottom,
                    new int[]{0xFFDCEBFC, 0xFFB4D2F6, 0xFF7FAEEB, 0xFF5589D9}, null, Shader.TileMode.CLAMP));
            canvas.drawPaint(placeholderPaint);
            placeholderPaint.setShader(null);
        }
        canvas.restore();
    }

    // ----------------主题 DIY----------------

    private void drawDiy(Canvas canvas, int W, int H) {
        if (diy.shape == DiyConfig.SHAPE_SOLID) {
            // 纯色：整屏用内部颜色铺满（支持渐变），不画外遮罩/壁纸/边距
            Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
            solid.setStyle(Paint.Style.FILL);
            if (diy.innerColor2 != 0) {
                solid.setShader(new LinearGradient(0f, 0f, (float) W, (float) H,
                        new int[]{diy.innerColor, diy.innerColor2}, null, Shader.TileMode.CLAMP));
            } else {
                solid.setColor(diy.innerColor);
            }
            if (!diy.innerShowMap) {
                if (diy.innerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                    drawDiyWallpaper(canvas, new RectF(0f, 0f, (float) W, (float) H), 0f, false);
                } else {
                    canvas.drawRect(0f, 0f, (float) W, (float) H, solid);
                }
            }
            pillRect.set(0f, 0f, (float) W, (float) H);
            final float colW = W / 3f;
            drawDiyWidget(canvas, 0, colW, diy.leftWidget, diy.leftScale, pillRect);
            drawDiyWidget(canvas, 1, colW, diy.centerWidget, diy.centerScale, pillRect);
            drawDiyWidget(canvas, 2, colW, diy.rightWidget, diy.rightScale, pillRect);
            return;
        }
        final float ml = diy.marginLeft * W;
        final float mt = diy.marginTop * H;
        final float mr = diy.marginRight * W;
        final float mb = diy.marginBottom * H;
        float l = ml, t = mt, r = W - mr, b = H - mb;
        if (diy.shape == DiyConfig.SHAPE_FULL) {
            l = 0f; t = 0f; r = (float) W; b = (float) H;
        }
        if (r - l < 10f || b - t < 10f) {
            l = 0f; t = 0f; r = (float) W; b = (float) H;
        }
        pillRect.set(l, t, r, b);

        final float radius = diy.shape == DiyConfig.SHAPE_PILL ? (b - t) / 2f
                : (diy.shape == DiyConfig.SHAPE_RECT ? 18f * density : 0f);
        Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (diy.outerColor2 != 0) {
            outer.setShader(new LinearGradient(0f, 0f, 0f, (float) H,
                    new int[]{diy.outerColor, diy.outerColor2}, null, Shader.TileMode.CLAMP));
        } else {
            outer.setColor(diy.outerColor);
        }
        outer.setStyle(Paint.Style.FILL);
        if (!diy.outerShowMap) {
            if (diy.outerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                drawDiyWallpaper(canvas, new RectF(0f, 0f, (float) W, (float) H), 0f, false);
            } else {
                canvas.drawRect(0f, 0f, (float) W, (float) H, outer);
            }
        }

        // DIY 边缘光晕（可调 0~30dp，左右亮上下淡颜色渐变）
        if (diy.glowDp > 0f) {
            final float glowPx = diy.glowDp * density;
            int rgb = diy.innerColor & 0xFFFFFF;
            if (rgb == 0) {
                rgb = 0x35C8FF;
            }
            final int gr = (rgb >> 16) & 0xFF, gg = (rgb >> 8) & 0xFF, gb = rgb & 0xFF;
            final float[] gStops = {0f, 0.25f, 0.5f, 0.75f, 1f};
            final float[] gFactors = {0.15f, 0.5f, 1f, 0.5f, 0.15f};
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeJoin(Paint.Join.ROUND);
            final int passes = 12;
            for (int i = 0; i < passes; i++) {
                float gt = (i + 1f) / passes;
                float sw = Math.max(glowPx * (0.2f + 1.3f * gt), 1f);
                float fade = (1f - gt) * (1f - gt);
                int baseA = (int) (diy.glowDp * 14f * fade) + 2;
                int[] cols = new int[gStops.length];
                for (int k = 0; k < cols.length; k++) {
                    int a = Math.max(1, Math.min(255, (int) (baseA * gFactors[k])));
                    cols[k] = Color.argb(a, gr, gg, gb);
                }
                glow.setStrokeWidth(sw);
                glow.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                        cols, gStops, Shader.TileMode.CLAMP));
                glow.setColor(Color.WHITE);
                canvas.drawRoundRect(pillRect, radius, radius, glow);
            }
            glow.setShader(null);
        }

        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (diy.innerColor2 != 0) {
            inner.setShader(new LinearGradient(pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                    new int[]{diy.innerColor, diy.innerColor2}, null, Shader.TileMode.CLAMP));
        } else {
            inner.setColor(diy.innerColor);
        }
        inner.setStyle(Paint.Style.FILL);
        if (!diy.innerShowMap) {
            if (diy.innerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                drawDiyWallpaper(canvas, pillRect, radius, true);
            } else {
                canvas.drawRoundRect(pillRect, radius, radius, inner);
            }
        }

        final float colW = pillRect.width() / 3f;
        drawDiyWidget(canvas, 0, colW, diy.leftWidget, diy.leftScale, pillRect);
        drawDiyWidget(canvas, 1, colW, diy.centerWidget, diy.centerScale, pillRect);
        drawDiyWidget(canvas, 2, colW, diy.rightWidget, diy.rightScale, pillRect);
    }

    /** DIY 部件：苹果图标 + “CarPlay Ultra”，颜色可配（默认白色），居中在部件原点 */
    private void drawAppleWidget(Canvas canvas, float colW, float rectH, int color) {
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(color);
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        float textSize = Math.min(rectH * 0.10f, colW * 0.075f);
        tp.setTextSize(textSize);
        final String label = "CarPlay Ultra";
        float tw = tp.measureText(label);
        float logoH = Math.min(rectH * 0.14f, colW * 0.11f);
        float logoW = logoH * 384f / 512f;
        float gap = logoH * 0.22f;
        float total = logoW + gap + tw;
        float maxW = colW * 0.86f;
        if (maxW > 0f && total > maxW) {
            float k = maxW / total;
            logoH *= k;
            logoW *= k;
            gap *= k;
            textSize *= k;
            tp.setTextSize(textSize);
            tw *= k;
            total = maxW;
        }
        if (applePath == null || Math.abs(appleH - logoH) > 0.01f) {
            applePath = SvgPath.parse(APPLE_PATH_D);
            Matrix m = new Matrix();
            float sc = logoH / 512f;
            m.postScale(sc, sc);
            m.postTranslate(-384f * sc / 2f, -512f * sc / 2f);
            applePath.transform(m);
            appleH = logoH;
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        float startX = -total / 2f;
        canvas.save();
        canvas.translate(startX + logoW / 2f, 0f);
        canvas.drawPath(applePath, p);
        canvas.restore();
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = -(fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, startX + logoW + gap, baseline, tp);
    }

    /** 把 DIY 壁纸 center-crop 画到 dst（可选圆角裁剪） */
    private void drawDiyWallpaper(Canvas canvas, RectF dst, float radius, boolean rounded) {
        if (diyWallpaper == null || diyWallpaper.isRecycled()) {
            return;
        }
        if (rounded) {
            pillPath.reset();
            pillPath.addRoundRect(dst, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(pillPath);
        }
        float bw = diyWallpaper.getWidth(), bh = diyWallpaper.getHeight();
        if (bw > 0 && bh > 0) {
            float sc = Math.max(dst.width() / bw, dst.height() / bh);
            float sw = dst.width() / sc, sh = dst.height() / sc;
            float sx0 = (bw - sw) / 2f, sy0 = (bh - sh) / 2f;
            srcRect.set((int) sx0, (int) sy0, (int) (sx0 + sw), (int) (sy0 + sh));
            canvas.drawBitmap(diyWallpaper, srcRect, dst, coverPaint);
        }
        if (rounded) {
            canvas.restore();
        }
    }

    private void drawDiyWidget(Canvas canvas, int slot, float colW, int type, float scale, RectF rect) {
        if (type == DiyConfig.W_NONE || colW <= 0f) {
            return;
        }
        final float cx = rect.left + colW * (slot + 0.5f);
        final float cy = rect.centerY();
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        if (type == DiyConfig.W_SPEED) {
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Math.min(colW * 0.42f, rect.height() * 0.20f));
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            String s = String.valueOf(Math.round(diy.speed));
            Paint.FontMetrics fm = p.getFontMetrics();
            canvas.drawText(s, 0f, -(fm.descent + fm.ascent) / 2f, p);
            p.setTextSize(p.getTextSize() * 0.42f);
            Paint.FontMetrics fm2 = p.getFontMetrics();
            canvas.drawText("km/h", 0f, p.getTextSize() * 1.05f - (fm2.descent + fm2.ascent) / 2f, p);
        } else if (type == DiyConfig.W_GEAR) {
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Math.min(colW * 0.55f, rect.height() * 0.28f));
            p.setTypeface(Typeface.DEFAULT_BOLD);
            Paint.FontMetrics fm = p.getFontMetrics();
            canvas.drawText(diy.gear == null ? "P" : diy.gear, 0f, -(fm.descent + fm.ascent) / 2f, p);
        } else if (type == DiyConfig.W_MUSIC) {
            float size = Math.min(colW * 0.72f, rect.height() * 0.42f);
            RectF dst = new RectF(-size / 2f, -size / 2f, size / 2f, size / 2f);
            drawCover(canvas, dst, size * 0.16f);
        } else if (type == DiyConfig.W_APPLE) {
            drawAppleWidget(canvas, colW, rect.height(), diy.appleColor);
        }
        canvas.restore();
    }

}
