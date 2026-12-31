package com.akhilmulpuri.nerdlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** User's app order (A-Z until they move something), plus the hold-menu helpers. */
final class AppOrder {
    private final SharedPreferences prefs;

    AppOrder(Context c) {
        prefs = c.getSharedPreferences("order", Context.MODE_PRIVATE);
    }

    /** Expects an A-Z list. Saved order goes first; apps not in it (new installs) follow, still A-Z. */
    <T> void apply(List<T> apps, Function<T, String> pkg) {
        String s = prefs.getString("list", "");
        if (s.isEmpty()) return;
        String[] parts = s.split(",");
        Map<String, Integer> pos = new HashMap<>(parts.length * 2);
        for (int i = 0; i < parts.length; i++) pos.put(parts[i], i);
        apps.sort(Comparator.comparingInt(a -> {
            Integer i = pos.get(pkg.apply(a));
            return i == null ? Integer.MAX_VALUE : i;
        }));
    }

    <T> void save(List<T> apps, Function<T, String> pkg) {
        StringBuilder b = new StringBuilder(apps.size() * 24);
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) b.append(',');
            b.append(pkg.apply(apps.get(i)));
        }
        prefs.edit().putString("list", b.toString()).apply();
    }

    /** System apps can't be uninstalled, only user-installed ones. */
    static boolean removable(Context c, String pkg) {
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            return (ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static void uninstall(Context c, String pkg) {
        try {
            c.startActivity(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException ignored) {
        }
    }
}
