package com.mono.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final class App {
        String label;
        ComponentName component;
    }

    private final List<App> apps = new ArrayList<>();
    private Set<String> favorites;
    private SharedPreferences prefs;
    private Icons icons;
    private LinearLayout list;
    private LinearLayout header;
    private ScrollView scroll;
    private TextView greeting;
    private TextView battery;
    private String letter; // null = home, "#"/"A".. = that letter

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mono", MODE_PRIVATE);
        icons = new Icons(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Waves(this));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        page.setPadding(dp(28), dp(36), dp(48), dp(8));

        header = buildHeader();
        page.addView(header);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = dp(28);
        page.addView(scroll, lp);
        root.addView(page);

        FrameLayout.LayoutParams side = new FrameLayout.LayoutParams(dp(36), dp(460),
                Gravity.END | Gravity.CENTER_VERTICAL);
        root.addView(buildAlphabet(), side);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        icons.reload();
        loadApps();
        updateHeader();
        letter = null;
        show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        letter = null;
        show();
    }

    @Override public void onBackPressed() {
        letter = null; // a home screen never closes
        show();
    }

    private LinearLayout buildHeader() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        greeting = text(18, Color.WHITE);
        box.addView(greeting);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(12), dp(20), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202020);
        bg.setCornerRadius(dp(24));
        card.setBackground(bg);

        TextClock time = new TextClock(this);
        time.setFormat12Hour("hh:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(60);
        time.setTextColor(Color.WHITE);
        time.setFontFeatureSettings("tnum");
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", 0));
        card.addView(time);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, MMM d");
        date.setFormat24Hour("EEE, MMM d");
        date.setTextSize(14);
        date.setTextColor(0xFFCCCCCC);
        card.addView(date);

        battery = text(14, 0xFFCCCCCC);
        card.addView(battery);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        box.addView(card, lp);
        return box;
    }

    private void updateHeader() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String part = hour >= 5 && hour < 12 ? "morning" : hour >= 12 && hour < 18 ? "afternoon" : "evening";
        greeting.setText("Good " + part);

        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        boolean charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        battery.setText("Battery " + (level * 100 / Math.max(scale, 1)) + "%" + (charging ? " · charging" : ""));
    }

    private View buildAlphabet() {
        final String letters = "★#ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        final LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < letters.length(); i++) {
            TextView t = text(11, 0xFFBBBBBB);
            t.setText(letters.substring(i, i + 1));
            t.setGravity(Gravity.CENTER);
            column.addView(t, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        column.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                int i = (int) (e.getY() / v.getHeight() * letters.length());
                i = Math.max(0, Math.min(letters.length() - 1, i));
                String next = i == 0 ? null : letters.substring(i, i + 1);
                if (next == null ? letter != null : !next.equals(letter)) {
                    letter = next;
                    show();
                }
            }
            return true;
        });
        return column;
    }

    private void loadApps() {
        apps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(query, 0)) {
            if (r.activityInfo.packageName.equals(getPackageName())) continue;
            App a = new App();
            a.label = r.loadLabel(getPackageManager()).toString();
            a.component = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            apps.add(a);
        }
        apps.sort((x, y) -> x.label.compareToIgnoreCase(y.label));
        favorites = new HashSet<>(prefs.getStringSet("favorites", new HashSet<>()));
    }

    private static String initial(String label) {
        if (label.isEmpty()) return "#";
        String c = label.substring(0, 1).toUpperCase(Locale.ROOT);
        return c.charAt(0) >= 'A' && c.charAt(0) <= 'Z' ? c : "#";
    }

    private void show() {
        list.removeAllViews();
        scroll.scrollTo(0, 0);
        header.setVisibility(letter == null ? View.VISIBLE : View.GONE);
        if (letter != null) {
            TextView title = text(32, Color.WHITE);
            title.setText(letter);
            list.addView(title);
        }
        for (App a : apps) {
            boolean wanted = letter == null
                    ? favorites.contains(a.component.flattenToString())
                    : initial(a.label).equals(letter);
            if (wanted) list.addView(row(a));
        }
        if (letter == null && favorites.isEmpty()) {
            TextView hint = text(16, 0xFFAAAAAA);
            hint.setText("Slide A–Z on the right.\nPress and hold an app to add it here."
                    + (icons.hasPack() ? "" : "\nInstall Lawnicons for the line logos."));
            list.addView(hint);
        }
    }

    private View row(App a) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(icons.get(a.component));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView name = text(17, Color.WHITE);
        name.setText(a.label);
        name.setPadding(dp(22), 0, 0, 0);
        row.addView(name);

        row.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(a.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                startActivity(i);
            } catch (RuntimeException e) {
                Toast.makeText(this, "Can't open " + a.label, Toast.LENGTH_SHORT).show();
            }
        });
        row.setOnLongClickListener(v -> {
            String key = a.component.flattenToString();
            boolean added = !favorites.remove(key);
            if (added) favorites.add(key);
            prefs.edit().putStringSet("favorites", new HashSet<>(favorites)).apply();
            Toast.makeText(this, a.label + (added ? " added to home" : " removed from home"),
                    Toast.LENGTH_SHORT).show();
            if (letter == null) show();
            return true;
        });
        return row;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
