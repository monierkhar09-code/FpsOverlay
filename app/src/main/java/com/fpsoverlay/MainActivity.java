package com.fpsoverlay;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        TextView info = new TextView(this);
        info.setTextSize(15);
        info.setText("১) একবার এই কমান্ড দিয়ে DUMP পারমিশন দাও:\n\n"
                + "adb shell pm grant com.fpsoverlay android.permission.DUMP\n\n"
                + "২) \"Overlay অনুমতি\" দাও\n"
                + "৩) \"চালু করো\" চাপো, তারপর গেম খোলো।\n"
                + "৪) কাজ না করলে \"টেস্ট\" চেপে নিচের লেখার স্ক্রিনশট পাঠাও।");
        info.setTextIsSelectable(true);
        root.addView(info);

        Button perm = new Button(this);
        perm.setText("Overlay অনুমতি");
        perm.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()))));
        root.addView(perm);

        Button start = new Button(this);
        start.setText("চালু করো");
        start.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) { perm.performClick(); return; }
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            }
            Intent i = new Intent(this, FpsService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        });
        root.addView(start);

        Button stop = new Button(this);
        stop.setText("বন্ধ করো");
        stop.setOnClickListener(v -> stopService(new Intent(this, FpsService.class)));
        root.addView(stop);

        TextView out = new TextView(this);
        out.setTextSize(12);
        out.setTextIsSelectable(true);

        Button test = new Button(this);
        test.setText("টেস্ট");
        test.setOnClickListener(v -> {
            out.setText("...");
            new Thread(() -> {
                String r;
                boolean granted = checkSelfPermission("android.permission.DUMP")
                        == PackageManager.PERMISSION_GRANTED;
                try {
                    List<String> l = FpsService.run("dumpsys", "SurfaceFlinger", "--list");
                    StringBuilder sb = new StringBuilder("DUMP পারমিশন: " + (granted ? "আছে" : "নেই")
                            + "\nলাইন সংখ্যা: " + l.size() + "\n");
                    for (int i = 0; i < Math.min(l.size(), 12); i++) sb.append(l.get(i)).append('\n');
                    r = sb.toString();
                } catch (Exception e) {
                    r = "DUMP পারমিশন: " + (granted ? "আছে" : "নেই") + "\nএরর: " + e;
                }
                final String res = r;
                runOnUiThread(() -> out.setText(res));
            }).start();
        });
        root.addView(test);
        root.addView(out);

        setContentView(sv);
    }
}
