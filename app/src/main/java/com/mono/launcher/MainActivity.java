package com.mono.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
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
    private boolean searching;
    private final Handler tick = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            updateMusic();
            tick.postDelayed(this, 2000);
        }
    };
    private LinearLayout music;
    private TextView song;
    private TextView artist;
    private Control playButton;
    private MediaController player;
    private TextView event;
    private float downX, downY;
    private int downScroll;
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
        waves.setStyle(prefs.getInt("style", 0));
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
                closeSearch();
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
        closeSearch();
        Notes.onChange = this::updateNotes;
        updateEvent();
        tick.removeCallbacks(poll);
        poll.run();
        waves.play();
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
        closeSearch();
        show();
    }

    @Override protected void onPause() {
        super.onPause();
        tick.removeCallbacks(poll);
        Notes.onChange = null;
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        updateEvent();
    }

    /** Pull down from the top of the home screen to search. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            downScroll = scroll.getScrollY();
        } else if (e.getActionMasked() == MotionEvent.ACTION_UP && letter == null && !editing && !searching
                && downScroll == 0 && downX < scroll.getWidth() && e.getY() - downY > dp(140)) {
            super.dispatchTouchEvent(e);
            openSearch();
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    @Override public void onBackPressed() {
        letter = null; // a home screen never closes
        editing = false;
        closeSearch();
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

        event = text(14, 0xFFDDDDDD);
        event.setPadding(dp(4), dp(12), dp(4), 0);
        event.setSingleLine(true);
        event.setEllipsize(TextUtils.TruncateAt.END);
        event.setVisibility(View.GONE);
        box.addView(event);

        music = new LinearLayout(this);
        music.setGravity(Gravity.CENTER_VERTICAL);
        music.setPadding(dp(16), dp(8), dp(4), dp(8));
        GradientDrawable outline = new GradientDrawable();
        outline.setStroke(dp(1), 0x55FFFFFF);
        outline.setCornerRadius(dp(24));
        music.setBackground(outline);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        song = text(14, Color.WHITE);
        artist = text(12, 0xFFAAAAAA);
        for (TextView t : new TextView[]{song, artist}) {
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            names.addView(t);
        }
        music.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        music.addView(musicButton(Control.PREVIOUS));
        playButton = musicButton(Control.PLAY);
        music.addView(playButton);
        music.addView(musicButton(Control.NEXT));
        music.setVisibility(View.GONE);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = dp(12);
        box.addView(music, mp);

        TextView search = text(14, 0xFFAAAAAA);
        search.setText("Search apps");
        search.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xCC202020);
        pill.setCornerRadius(dp(24));
        search.setBackground(pill);
        search.setOnClickListener(v -> openSearch());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(12);
        box.addView(search, sp);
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

    private void setNote(View row, App a) {
        TextView latest = row.findViewWithTag("note");
        TextView name = row.findViewWithTag("name");
        String line = Notes.latest.get(a.component.getPackageName());
        latest.setText(line);
        latest.setVisibility(line == null ? View.GONE : View.VISIBLE);
        name.setText(line == null ? a.label : a.label + "  •");
    }

    private void updateNotes() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (v.getTag() instanceof App) setNote(v, (App) v.getTag());
        }
        LinearLayout results = list.findViewWithTag("results");
        if (results != null) {
            for (int i = 0; i < results.getChildCount(); i++) {
                View v = results.getChildAt(i);
                setNote(v, (App) v.getTag());
            }
        }
    }

    private boolean notesAllowed() {
        String on = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return on != null && on.contains(getPackageName() + "/");
    }

    private void askNotes() {
        new AlertDialog.Builder(this)
                .setTitle("Notifications and music")
                .setMessage("Turn on Mono on the next screen. Message text will show on your home screen.\n\n"
                        + "If it says Restricted setting: phone Settings, Apps, Mono, the three dots, "
                        + "Allow restricted settings.")
                .setPositiveButton("Continue", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private Control musicButton(int kind) {
        Control button = new Control(this, kind);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        button.setOnClickListener(v -> {
            if (player == null) return;
            if (kind == Control.PREVIOUS) player.getTransportControls().skipToPrevious();
            else if (kind == Control.NEXT) player.getTransportControls().skipToNext();
            else if (isPlaying(player)) player.getTransportControls().pause();
            else player.getTransportControls().play();
            tick.postDelayed(this::updateMusic, 350);
        });
        return button;
    }

    private static boolean isPlaying(MediaController c) {
        PlaybackState state = c.getPlaybackState();
        return state != null && state.getState() == PlaybackState.STATE_PLAYING;
    }

    private void updateMusic() {
        player = null;
        if (notesAllowed()) {
            try {
                MediaSessionManager sessions = getSystemService(MediaSessionManager.class);
                for (MediaController c : sessions.getActiveSessions(new ComponentName(this, Notes.class))) {
                    if (player == null || isPlaying(c)) player = c;
                    if (isPlaying(c)) break;
                }
            } catch (SecurityException ignored) {
                // access not ready yet
            }
        }
        MediaMetadata data = player == null ? null : player.getMetadata();
        CharSequence title = data == null ? null : data.getText(MediaMetadata.METADATA_KEY_TITLE);
        if (title == null) {
            music.setVisibility(View.GONE);
            return;
        }
        song.setText(title);
        artist.setText(data.getText(MediaMetadata.METADATA_KEY_ARTIST));
        playButton.set(isPlaying(player) ? Control.PAUSE : Control.PLAY);
        music.setVisibility(View.VISIBLE);
    }

    private void updateEvent() {
        event.setVisibility(View.GONE);
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return;
        long now = System.currentTimeMillis();
        Uri.Builder range = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(range, now);
        ContentUris.appendId(range, now + 7L * 24 * 60 * 60 * 1000);
        String[] columns = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN};
        try (Cursor c = getContentResolver().query(range.build(), columns,
                "allDay=0 AND visible=1", null, "begin ASC")) {
            if (c == null || !c.moveToFirst()) return;
            long id = c.getLong(0);
            long begin = c.getLong(2);
            String time = DateFormat.getTimeFormat(this).format(new Date(begin));
            String day = android.text.format.DateUtils.isToday(begin)
                    ? "" : new SimpleDateFormat("EEE ", Locale.getDefault()).format(new Date(begin));
            event.setText("Next · " + day + time + " · " + c.getString(1));
            event.setVisibility(View.VISIBLE);
            event.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)));
                } catch (RuntimeException e) {
                    Toast.makeText(this, "No calendar app", Toast.LENGTH_SHORT).show();
                }
            });
        } catch (RuntimeException ignored) {
            // calendar not available
        }
    }

    private void openSearch() {
        searching = true;
        list.removeAllViews();
        scroll.scrollTo(0, 0);
        EditText input = new EditText(this);
        input.setHint("Search apps");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF777777);
        input.setTextSize(26);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        list.addView(input, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setTag("results");
        list.addView(results);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable t) {
                String q = t.toString().trim().toLowerCase(Locale.ROOT);
                results.removeAllViews();
                if (q.isEmpty()) return;
                for (App app : apps) {
                    if (app.label.toLowerCase(Locale.ROOT).contains(q)) results.addView(row(app));
                }
            }
        });
        input.setOnEditorActionListener((v, action, e) -> {
            if (results.getChildCount() > 0) results.getChildAt(0).performClick();
            return true;
        });
        input.requestFocus();
        input.postDelayed(() -> getSystemService(InputMethodManager.class)
                .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT), 120);
        animateScroll();
    }

    private void closeSearch() {
        if (!searching) return;
        searching = false;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(list.getWindowToken(), 0);
    }

    private void editFavorites() {
        editing = true;
        scroll.scrollTo(0, 0);
        show();
    }

    private void openSettings() {
        String[] options = {"Edit favorites", "Background", "Weather city", "Notifications and music",
                "Calendar events", "Home screen app"};
        new AlertDialog.Builder(this)
                .setTitle("Mono settings")
                .setItems(options, (d, which) -> {
                    if (which == 0) editFavorites();
                    else if (which == 1) chooseStyle();
                    else if (which == 2) askCity();
                    else if (which == 3) askNotes();
                    else if (which == 4) {
                        if (checkSelfPermission(Manifest.permission.READ_CALENDAR)
                                == PackageManager.PERMISSION_GRANTED) {
                            Toast.makeText(this, "Calendar is on", Toast.LENGTH_SHORT).show();
                        } else {
                            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 2);
                        }
                    } else chooseHome();
                })
                .show();
    }

    private void chooseStyle() {
        new AlertDialog.Builder(this)
                .setTitle("Background")
                .setSingleChoiceItems(Waves.STYLES, prefs.getInt("style", 0), (d, which) -> {
                    prefs.edit().putInt("style", which).apply();
                    waves.setStyle(which);
                    d.dismiss();
                })
                .show();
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
        if (searching) return; // typing: leave the results alone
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
            if (favorites.isEmpty()) homeStyleButton("Choose favorites", v -> editFavorites());
            if (!notesAllowed()) homeStyleButton("Allow notifications", v -> askNotes());
            if (!isDefaultHome()) homeButton("Set as my home screen");
            homeStyleButton("Settings", v -> openSettings());
            space(56);
            String current = "";
            for (App a : apps) {
                if (!initial(a.label).equals(current)) {
                    current = initial(a.label);
                    note(current);
                }
                list.addView(row(a));
            }
            homeStyleButton("Settings", v -> openSettings());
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
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(name);
        TextView latest = text(13, 0xFF999999);
        latest.setSingleLine(true);
        latest.setEllipsize(TextUtils.TruncateAt.END);
        latest.setPadding(dp(22), dp(2), 0, 0);
        words.addView(latest);
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        row.setTag(a);
        latest.setTag("note");
        name.setTag("name");
        setNote(row, a);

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
