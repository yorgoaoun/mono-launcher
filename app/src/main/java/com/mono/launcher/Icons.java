package com.mono.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import org.xmlpull.v1.XmlPullParser;
import java.util.HashMap;
import java.util.Map;

/** White line logos: Lawnicons first, then the app's one-color icon, then a traced outline. */
class Icons {
    private static final String PACK = "app.lawnchair.lawnicons";
    private final Context context;
    private final Map<String, String> names = new HashMap<>();
    private final Map<String, Drawable> cache = new HashMap<>();
    private Resources pack;
    private long packVersion = -1;

    Icons(Context c) { context = c; reload(); }

    boolean hasPack() { return pack != null; }

    void reload() {
        long version = 0;
        try {
            version = context.getPackageManager().getPackageInfo(PACK, 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException ignored) {
            // not installed
        }
        if (version == packVersion) return; // keep the drawn icons, so scrolling stays smooth
        packVersion = version;
        names.clear();
        cache.clear();
        pack = null;
        try {
            Resources r = context.getPackageManager().getResourcesForApplication(PACK);
            int id = r.getIdentifier("appfilter", "xml", PACK);
            if (id == 0) return;
            XmlPullParser x = r.getXml(id);
            for (int e = x.next(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
                if (e != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
                String component = x.getAttributeValue(null, "component");
                String drawable = x.getAttributeValue(null, "drawable");
                if (component == null || drawable == null) continue;
                names.put(component, drawable);
                int slash = component.indexOf('/');
                if (component.startsWith("ComponentInfo{") && slash > 0) {
                    names.put(component.substring(14, slash), drawable); // by package
                }
            }
            pack = r;
        } catch (PackageManager.NameNotFoundException | java.io.IOException
                 | org.xmlpull.v1.XmlPullParserException ignored) {
            // no icon pack: fallbacks are used
        }
    }

    Drawable get(ComponentName app) {
        String key = app.flattenToString();
        Drawable d = cache.get(key);
        if (d == null) {
            d = fromPack(app);
            if (d == null) d = fromApp(app);
            cache.put(key, d);
        }
        return d;
    }

    private Drawable fromPack(ComponentName app) {
        if (pack == null) return null;
        String name = names.get("ComponentInfo{" + app.getPackageName() + "/" + app.getClassName() + "}");
        if (name == null) name = names.get(app.getPackageName());
        if (name == null) return null;
        int id = pack.getIdentifier(name, "drawable", PACK);
        if (id == 0) return null;
        Drawable d = pack.getDrawable(id, null).mutate();
        if (d instanceof AdaptiveIconDrawable) {
            Drawable fg = Build.VERSION.SDK_INT >= 33 ? ((AdaptiveIconDrawable) d).getMonochrome() : null;
            if (fg == null) fg = ((AdaptiveIconDrawable) d).getForeground();
            d = new InsetDrawable(fg, -0.25f);
        }
        d.setTint(0xFFFFFFFF);
        return d;
    }

    private Drawable fromApp(ComponentName app) {
        PackageManager pm = context.getPackageManager();
        Drawable d;
        try {
            d = pm.getActivityIcon(app);
        } catch (PackageManager.NameNotFoundException e) {
            d = pm.getDefaultActivityIcon();
        }
        if (Build.VERSION.SDK_INT >= 33 && d instanceof AdaptiveIconDrawable) {
            Drawable mono = ((AdaptiveIconDrawable) d).getMonochrome();
            if (mono != null) {
                mono = mono.mutate();
                mono.setTint(0xFFFFFFFF);
                return new InsetDrawable(mono, -0.25f);
            }
        }
        return outline(d);
    }

    private Drawable outline(Drawable d) {
        int n = 144;
        Bitmap in = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(in);
        d.setBounds(0, 0, n, n);
        d.draw(c);
        int[] p = new int[n * n];
        in.getPixels(p, 0, n, 0, 0, n, n);
        int[] v = new int[n * n];
        for (int i = 0; i < p.length; i++) {
            int a = p[i] >>> 24;
            int grey = (((p[i] >> 16) & 255) * 3 + ((p[i] >> 8) & 255) * 6 + (p[i] & 255)) / 10;
            v[i] = a < 128 ? 0 : 64 + grey * 3 / 4; // transparent stays apart from black
        }
        int[] out = new int[n * n];
        for (int y = 1; y < n - 2; y++) {
            for (int x = 1; x < n - 2; x++) {
                int i = y * n + x;
                if (Math.abs(v[i] - v[i + 2]) + Math.abs(v[i] - v[i + 2 * n]) > 40) {
                    out[i] = out[i + 1] = out[i + n] = 0xFFFFFFFF;
                }
            }
        }
        Bitmap b = Bitmap.createBitmap(out, n, n, Bitmap.Config.ARGB_8888);
        return new BitmapDrawable(context.getResources(), b);
    }
}
