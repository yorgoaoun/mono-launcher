package com.mono.launcher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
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
    private Waves waves;
    private TextView greeting;
    private TextView battery;
    private String letter; // null = home, "#"/"A".. = that letter

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mono", MODE_PRIVATE);
        icons = new Icons(this);

        FrameLayout root = new FrameLayout(this);
        waves = new Waves(this);
        root.addView(waves);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);
        page.setPadding(dp(28), dp(12), dp(48), 0);

        header = buildHeader();

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(24), 0, dp(40));
        list.setClipChildren(false);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> animateScroll());
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(page);

        Alphabet alphabet = new Alphabet(this, next -> {
            if (next == null ? letter != null : !next.equals(letter)) {
                letter = next;
                show();
            }
        });
        root.addView(alphabet, new FrameLayout.LayoutParams(dp(160), dp(470),
                Gravity.END | Gravity.CENTER_VERTICAL));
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
        if (letter == null) {
            list.addView(header);
            space(28);
            for (App a : apps) {
                if (favorites.contains(a.component.flattenToString())) list.addView(row(a));
            }
            if (favorites.isEmpty()) {
                note("Slide A–Z on the right.\nPress and hold an app to add it here."
                        + (icons.hasPack() ? "" : "\nInstall Lawnicons for the line logos."));
            }
            if (!isDefaultHome()) homeButton("Set as my home screen");
            space(56);
            String current = "";
            for (App a : apps) {
                if (!initial(a.label).equals(current)) {
                    current = initial(a.label);
                    note(current);
                }
                list.addView(row(a));
            }
            if (isDefaultHome()) homeButton("Change home screen app");
        } else {
            TextView title = text(32, Color.WHITE);
            title.setText(letter);
            list.addView(title);
            for (App a : apps) {
                if (initial(a.label).equals(letter)) list.addView(row(a));
            }
        }
        // rows rise in one after the other
        for (int i = 0; i < Math.min(list.getChildCount(), 14); i++) {
            View v = list.getChildAt(i);
            v.setTranslationY(dp(28));
            v.setScaleX(.92f);
            v.setScaleY(.92f);
            v.setPivotX(0);
            v.animate().translationY(0).scaleX(1).scaleY(1)
                    .setStartDelay(i * 22L).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        scroll.post(this::animateScroll);
    }

    /** Rows curve away and fade near the top and bottom edges while scrolling. */
    private void animateScroll() {
        int height = scroll.getHeight();
        if (height == 0) return;
        int y = scroll.getScrollY();
        waves.setShift(y);
        float edge = dp(90);
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            float middle = v.getTop() + v.getHeight() / 2f - y;
            float near = v == header
                    ? Math.min(1f, y / (float) Math.max(1, header.getHeight()))
                    : Math.max(0f, Math.min(1f, 1 - Math.min(middle, height - middle) / edge));
            v.setAlpha(1 - .85f * near);
            v.setTranslationX(v == header ? 0 : dp(36) * near * near);
        }
    }

    private boolean isDefaultHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && getPackageName().equals(r.activityInfo.packageName);
    }

    private void chooseHome() {
        if (!isDefaultHome() && Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = getSystemService(RoleManager.class);
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1);
                return;
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void homeButton(String label) {
        TextView b = text(15, Color.BLACK);
        b.setText(label);
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(24));
        b.setBackground(bg);
        b.setOnClickListener(v -> chooseHome());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(16);
        list.addView(b, lp);
    }

    private void note(String value) {
        TextView t = text(15, 0xFFAAAAAA);
        t.setText(value);
        t.setPadding(0, dp(12), 0, dp(4));
        list.addView(t);
    }

    private void space(int height) {
        list.addView(new View(this), new LinearLayout.LayoutParams(1, dp(height)));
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

        row.setOnTouchListener((v, e) -> { // shrink a little while pressed
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPivotX(0);
                v.animate().scaleX(.94f).scaleY(.94f).setStartDelay(0).setDuration(90).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(160).start();
            }
            return false;
        });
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
