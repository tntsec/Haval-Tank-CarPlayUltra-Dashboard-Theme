package com.xlsyn.pillmask;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Enumeration;

/** 本地 HTTP 上传服务：手机扫码后打开页面上传图片，作为 DIY 壁纸 */
public final class WallpaperUploadServer {

    private static final String TAG = "WallpaperUpload";
    private static final int PORT = 8899;
    private static volatile WallpaperUploadServer instance;

    private final Context app;
    private final Handler main;
    private ServerSocket server;
    private Thread thread;
    private volatile boolean running;
    private String ip = "";

    private WallpaperUploadServer(Context context) {
        app = context.getApplicationContext();
        main = new Handler(Looper.getMainLooper());
    }

    public static WallpaperUploadServer get(Context context) {
        if (instance == null) {
            synchronized (WallpaperUploadServer.class) {
                if (instance == null) {
                    instance = new WallpaperUploadServer(context);
                }
            }
        }
        return instance;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        ip = detectIp();
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    server = new ServerSocket(PORT);
                    Log.i(TAG, "listening on " + ip + ":" + PORT);
                    while (running) {
                        Socket s = server.accept();
                        handle(s);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "server stopped: " + t);
                }
            }
        }, "wallpaper-upload");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        try {
            if (server != null) {
                server.close();
            }
        } catch (Throwable ignored) {
        }
        server = null;
        thread = null;
    }

    public String getUrl() {
        if (ip.length() == 0) {
            ip = detectIp();
        }
        return "http://" + ip + ":" + PORT + "/";
    }

    private static String detectIp() {
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> ia = ni.getInetAddresses();
                while (ia.hasMoreElements()) {
                    InetAddress a = ia.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "127.0.0.1";
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();
            StringBuilder head = new StringBuilder();
            int prev = -1;
            int cur;
            while ((cur = in.read()) != -1) {
                head.append((char) cur);
                if (prev == '\r' && cur == '\n' && head.length() >= 4) {
                    String tail = head.substring(head.length() - 4);
                    if (tail.equals("\r\n\r\n")) {
                        break;
                    }
                }
                prev = cur;
                if (head.length() > 16384) {
                    break;
                }
            }
            String[] headLines = head.toString().split("\r\n");
            String request = headLines.length > 0 ? headLines[0] : "";
            int length = 0;
            for (String line : headLines) {
                if (line.toLowerCase().startsWith("content-length:")) {
                    length = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
                }
            }
            if (request.startsWith("POST /upload")) {
                byte[] body = new byte[length];
                int off = 0;
                while (off < length) {
                    int n = in.read(body, off, length - off);
                    if (n < 0) {
                        break;
                    }
                    off += n;
                }
                File f = new File(app.getFilesDir(), "diy_wallpaper.jpg");
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(body, 0, off);
                fos.close();
                DiyConfig.saveString(app, "wallpaper_path", f.getAbsolutePath());
                DiyConfig.saveBool(app, "inner_show_wallpaper", true);
                DiyConfig.saveBool(app, "inner_show_map", false);
                DiyConfig.get(app).load(app);
                send(s, 200, "OK");
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                        i.setPackage(app.getPackageName());
                        i.putExtra("diy_reload", true);
                        app.sendBroadcast(i);
                    }
                });
                Log.i(TAG, "wallpaper saved " + off + " bytes -> " + f.getAbsolutePath());
            } else {
                send(s, 200, page());
            }
        } catch (Throwable t) {
            Log.w(TAG, "handle failed: " + t);
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void send(Socket s, int code, String body) throws Exception {
        byte[] b = body.getBytes("UTF-8");
        OutputStream os = s.getOutputStream();
        String status = code == 200 ? "OK" : "ERROR";
        String head = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: text/html; charset=UTF-8\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Connection: close\r\n\r\n";
        os.write(head.getBytes("UTF-8"));
        os.write(b);
        os.flush();
    }

    private String page() {
        return "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width'>"
                + "<title>CarPlayUltra 壁纸上传</title><style>"
                + "body{font-family:system-ui;background:#0b0f16;color:#fff;padding:24px;text-align:center}"
                + "h1{font-size:22px}input{display:block;margin:24px auto;max-width:320px}"
                + "button{background:#007AFF;color:#fff;border:0;border-radius:12px;padding:12px 28px;font-size:17px}"
                + "#msg{margin-top:20px;color:#9fb3c8}</style></head><body>"
                + "<h1>CarPlay Ultra 仪表主题</h1><p>上传图片作为 DIY 壁纸</p>"
                + "<input type='file' id='f' accept='image/*'>"
                + "<button onclick='up()'>上传并应用</button><div id='msg'></div>"
                + "<script>function up(){var f=document.getElementById('f').files[0];if(!f){alert('请先选择图片');return;}"
                + "fetch('/upload',{method:'POST',body:f}).then(r=>r.text()).then(t=>{document.getElementById('msg').innerText='已上传，'+t;});}"
                + "</script></body></html>";
    }
}
