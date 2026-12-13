package com.mono.launcher;

import android.app.Notification;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.HashMap;
import java.util.Map;

/** Latest notification text per app. Kept in memory only. */
public class Notes extends NotificationListenerService {
    static final Map<String, String> latest = new HashMap<>(); // main thread only
    static Runnable onChange;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onListenerConnected() { rebuild(); }
    @Override public void onNotificationPosted(StatusBarNotification n) { rebuild(); }
    @Override public void onNotificationRemoved(StatusBarNotification n) { rebuild(); }

    @Override public void onListenerDisconnected() {
        main.post(() -> {
            latest.clear();
            if (onChange != null) onChange.run();
        });
    }

    private void rebuild() {
        Map<String, String> found = new HashMap<>();
        Map<String, Long> times = new HashMap<>();
        try {
            for (StatusBarNotification s : getActiveNotifications()) {
                Notification n = s.getNotification();
                if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY)) != 0) continue;
                if (n.visibility == Notification.VISIBILITY_SECRET) continue;
                CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                if (title == null && body == null) continue;
                Long seen = times.get(s.getPackageName());
                if (seen != null && seen > s.getPostTime()) continue;
                times.put(s.getPackageName(), s.getPostTime());
                String line = title == null ? body.toString()
                        : body == null ? title.toString() : title + ": " + body;
                found.put(s.getPackageName(), line.replace('\n', ' '));
            }
        } catch (RuntimeException e) {
            return; // access was just turned off
        }
        main.post(() -> {
            latest.clear();
            latest.putAll(found);
            if (onChange != null) onChange.run();
        });
    }
}
