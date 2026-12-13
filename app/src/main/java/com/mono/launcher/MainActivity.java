package com.mono.launcher;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final class App {
        String label;
        ComponentName component;
    }

    private final List<App> apps = new ArrayList<>();
    private final List<String> favorites = new ArrayList<>(); // in your order
    private boolean editing;
    private Weather weather;
    private Weather.Icon weatherIcon;
    private TextView temperature;
    private TextView place;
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
        weather = new Weather(prefs);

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
                editing = false;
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
        updateWeather();
        weather.refresh(ok -> updateWeather());
        letter = null;
        editing = false;
        if (favorites.isEmpty() && !prefs.getBoolean("asked", false)) {
            editing = true; // first time: ask which apps go first
            prefs.edit().putBoolean("asked", true).apply();
        }
        show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        letter = null;
        editing = false;
        show();
    }

    @Override public void onBackPressed() {
        letter = null; // a home screen never closes
        editing = false;
        show();
    }

    private LinearLayout buildHeader() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        greeting = text(18, Color.WHITE);
        box.addView(greeting);

        LinearLayout clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);

        TextClock time = new TextClock(this);
        time.setFormat12Hour("hh:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(52);
        time.setTextColor(Color.WHITE);
        time.setFontFeatureSettings("tnum");
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", 0));
        clock.addView(time);

        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE, MMM d");
        date.setFormat24Hour("EEE, MMM d");
        date.setTextSize(14);
        date.setTextColor(0xFFCCCCCC);
        clock.addView(date);

        battery = text(14, 0xFFCCCCCC);
        clock.addView(battery);

        LinearLayout sky = new LinearLayout(this);
        sky.setOrientation(LinearLayout.VERTICAL);
        sky.setGravity(Gravity.CENTER_HORIZONTAL);
        sky.setPadding(dp(8), 0, 0, 0);
        weatherIcon = new Weather.Icon(this);
        sky.addView(weatherIcon, new LinearLayout.LayoutParams(dp(30), dp(30)));
        temperature = text(24, Color.WHITE);
        sky.addView(temperature);
        place = text(12, 0xFFAAAAAA);
        place.setGravity(Gravity.CENTER);
        sky.addView(place);
        sky.setOnClickListener(v -> askCity());

        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(12), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202020);
        bg.setCornerRadius(dp(24));
        card.setBackground(bg);
        card.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(sky, new LinearLayout.LayoutParams(dp(92), -2));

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

    private void updateWeather() {
        boolean set = !weather.city().isEmpty();
        weatherIcon.set(weather.code(), weather.day());
        temperature.setText(set ? weather.temperature() : "+");
        String condition = weather.condition();
        place.setText(!set ? "Add city" : condition.isEmpty() ? weather.city() : condition + "\n" + weather.city());
    }

    private void askCity() {
        EditText input = new EditText(this);
        input.setHint("City name, like Beirut");
        input.setSingleLine(true);
        input.setText(weather.city());
        new AlertDialog.Builder(this)
                .setTitle("Weather city")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    weather.setCity(name, ok -> {
                        updateWeather();
                        if (!ok) Toast.makeText(this, "Couldn't get the weather. Check the city and internet.",
                                Toast.LENGTH_LONG).show();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveFavorites() {
        prefs.edit().putString("order", String.join("\n", favorites)).remove("favorites").apply();
    }

    private App find(String key) {
        for (App a : apps) {
            if (a.component.flattenToString().equals(key)) return a;
        }
        return null;
    }

    private void toggleFavorite(String key) {
        if (!favorites.remove(key)) favorites.add(key);
        saveFavorites();
    }

    /** Pick which apps go first, and in what order. */
    private void showEditor() {
        int at = scroll.getScrollY();
        list.removeAllViews();
        TextView title = text(26, Color.WHITE);
        title.setText("Your favorites");
        list.addView(title);
        note("Tap an app to add it. Use ↑ to move it up.");
        homeStyleButton("Done", v -> {
            editing = false;
            scroll.scrollTo(0, 0);
            show();
        });
        space(12);
        for (int i = 0; i < favorites.size(); i++) {
            App a = find(favorites.get(i));
            if (a == null) continue; // uninstalled
            final int index = i;
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(editorRow(a, ""), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(control("↑", v -> {
                if (index == 0) return;
                Collections.swap(favorites, index, index - 1);
                saveFavorites();
                showEditor();
            }));
            line.addView(control("✕", v -> {
                favorites.remove(index);
                saveFavorites();
                showEditor();
            }));
            list.addView(line);
        }
        note("All apps");
        for (App a : apps) {
            String key = a.component.flattenToString();
            if (favorites.contains(key)) continue;
            View r = editorRow(a, "   +");
            r.setOnClickListener(v -> {
                toggleFavorite(key);
                showEditor();
            });
            list.addView(r);
        }
        scroll.post(() -> {
            scroll.scrollTo(0, at);
            animateScroll();
        });
    }

    private View editorRow(App a, String suffix) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(icons.get(a.component));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView name = text(16, Color.WHITE);
        name.setText(a.label + suffix);
        name.setSingleLine(true);
        name.setPadding(dp(18), 0, 0, 0);
        row.addView(name);
        return row;
    }

    private View control(String symbol, View.OnClickListener click) {
        TextView t = text(20, Color.WHITE);
        t.setText(symbol);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(44)));
        return t;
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
        favorites.clear();
        String order = prefs.getString("order", null);
        if (order == null) { // favorites saved by the previous version
            favorites.addAll(prefs.getStringSet("favorites", new HashSet<>()));
        } else if (!order.isEmpty()) {
            Collections.addAll(favorites, order.split("\n"));
        }
    }

    private static String initial(String label) {
        if (label.isEmpty()) return "#";
        String c = label.substring(0, 1).toUpperCase(Locale.ROOT);
        return c.charAt(0) >= 'A' && c.charAt(0) <= 'Z' ? c : "#";
    }

    private void show() {
        if (editing) {
            showEditor();
            return;
        }
        list.removeAllViews();
        scroll.scrollTo(0, 0);
        if (letter == null) {
            list.addView(header);
            space(28);
            for (String key : favorites) {
                App a = find(key);
                if (a != null) list.addView(row(a));
            }
            if (favorites.isEmpty()) {
                note("Slide A–Z on the right.\nPress and hold an app to add it here."
                        + (icons.hasPack() ? "" : "\nInstall Lawnicons for the line logos."));
            }
            homeStyleButton(favorites.isEmpty() ? "Choose favorites" : "Edit favorites", v -> {
                editing = true;
                scroll.scrollTo(0, 0);
                show();
            });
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
        homeStyleButton(label, v -> chooseHome());
    }

    private void homeStyleButton(String label, View.OnClickListener click) {
        TextView b = text(15, Color.BLACK);
        b.setText(label);
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(24));
        b.setBackground(bg);
        b.setOnClickListener(click);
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
            toggleFavorite(key);
            boolean added = favorites.contains(key);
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
