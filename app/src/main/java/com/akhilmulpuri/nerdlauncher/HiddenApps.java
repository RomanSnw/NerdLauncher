package com.akhilmulpuri.nerdlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Persists user-hidden app package names in SharedPreferences. */
final class HiddenApps {
    private static final String PREFS = "hidden_apps";
    private static final String KEY_PACKAGES = "packages";

    private final SharedPreferences prefs;

    HiddenApps(Context c) {
        prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    Set<String> all() {
        return new HashSet<>(prefs.getStringSet(KEY_PACKAGES, Collections.emptySet()));
    }

    void hide(String pkg) {
        Set<String> next = all();
        if (next.add(pkg)) {
            prefs.edit().putStringSet(KEY_PACKAGES, next).apply();
        }
    }

    void show(Collection<String> pkgs) {
        Set<String> next = all();
        if (next.removeAll(pkgs)) {
            prefs.edit().putStringSet(KEY_PACKAGES, next).apply();
        }
    }

    void showAll() {
        prefs.edit().putStringSet(KEY_PACKAGES, Collections.emptySet()).apply();
    }
}
