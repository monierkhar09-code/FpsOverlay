package com.fpsoverlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FpsService extends Service {
    private WindowManager wm;
    private TextView view;
    private HandlerThread thread;
    private Handler worker;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private String layer;
    private long lastScan;
    private int zeroCount;
    private boolean denied;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("fps", "FPS", NotificationManager.IMPORTANCE_MIN));
        }
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "fps") : new Notification.Builder(this);
        Notification n = nb.setContentTitle("FPS Overlay চলছে")
                .setSmallIcon(android.R.drawable.ic_menu_info_details).build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }

        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        view = new TextView(this);
        view.setTextColor(Color.WHITE);
        view.setTextSize(14);
        view.setBackgroundColor(0x88000000);
        view.setPadding(12, 4, 12, 4);
        view.setText("--");
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 8; lp.y = 8;
        wm.addView(view, lp);

        running = true;
        thread = new HandlerThread("fps", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(loop);
    }

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            int fps;
            try { fps = measure(); } catch (Throwable t) { fps = -1; }
            final int f = fps;
            ui.post(() -> {
                if (view == null) return;
                view.setText(f < 0 ? "--" : String.valueOf(f));
            });
            worker.postDelayed(this, 1000);
        }
    };

    private int measure() throws Exception {
        long now = System.nanoTime();
        boolean need = layer == null
                ? now - lastScan > 3_000_000_000L
                : (now - lastScan > 20_000_000_000L || zeroCount >= 3);
        if (need) {
            List<String> names = run("dumpsys", "SurfaceFlinger", "--list");
            lastScan = now;
            zeroCount = 0;
            denied = names.isEmpty() || looksDenied(names);
            layer = denied ? null : pick(names);
        }
        if (layer == null) return denied ? -1 : 0;
        int fps = count(run("dumpsys", "SurfaceFlinger", "--latency", layer), System.nanoTime());
        zeroCount = fps == 0 ? zeroCount + 1 : 0;
        return fps;
    }

    private static boolean looksDenied(List<String> lines) {
        for (int i = 0; i < Math.min(lines.size(), 5); i++) {
            String s = lines.get(i).toLowerCase(Locale.US);
            if (s.contains("permission denial") || s.contains("securityexception")
                    || s.contains("denied") || s.contains("can't find service")) return true;
        }
        return false;
    }

    private String pick(List<String> names) throws Exception {
        String best = null; int bestFps = 0; int checked = 0;
        for (String n : names) {
            if (!(n.contains("/") || n.startsWith("SurfaceView"))) continue;
            if (n.contains("systemui") || n.contains("StatusBar") || n.contains("NavigationBar")
                    || n.contains("Wallpaper") || n.contains("Bounds") || n.contains("ScreenDecor")
                    || n.contains("Splash") || n.contains("Background for")
                    || n.contains(getPackageName())) continue;
            if (++checked > 12) break;
            int f = count(run("dumpsys", "SurfaceFlinger", "--latency", n), System.nanoTime());
            if (f > bestFps) { bestFps = f; best = n; }
        }
        return best;
    }

    private static int count(List<String> lines, long now) {
        int c = 0;
        for (int i = 1; i < lines.size(); i++) {
            String[] t = lines.get(i).trim().split("\\s+");
            if (t.length < 3) continue;
            try {
                long v = Long.parseLong(t[1]);
                if (v <= 0 || v == Long.MAX_VALUE) continue;
                if (v > now - 1_000_000_000L && v <= now + 50_000_000L) c++;
            } catch (NumberFormatException ignored) { }
        }
        return c;
    }

    static List<String> run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String l;
            while ((l = r.readLine()) != null) out.add(l);
        }
        p.waitFor();
        return out;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.removeCallbacksAndMessages(null);
        if (thread != null) thread.quit();
        if (view != null) { try { wm.removeView(view); } catch (Exception ignored) { } view = null; }
        super.onDestroy();
    }
}
