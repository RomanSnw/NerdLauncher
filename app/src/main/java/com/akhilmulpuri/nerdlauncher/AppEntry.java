package com.akhilmulpuri.nerdlauncher;

import android.content.ComponentName;

import java.util.Locale;

/** Immutable model for a single launchable app tile. */
final class AppEntry {
    final String pkg;
    final String originalLabel;
    final String label;
    final String labelUpper;
    final ComponentName cn;
    final int color;
    final boolean sideloaded;

    AppEntry(String pkg, String originalLabel, String label, ComponentName cn, int color, boolean sideloaded) {
        this.pkg = pkg;
        this.originalLabel = originalLabel;
        this.label = label;
        this.labelUpper = label.toUpperCase(Locale.ROOT);
        this.cn = cn;
        this.color = color;
        this.sideloaded = sideloaded;
    }
}
