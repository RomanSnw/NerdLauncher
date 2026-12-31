package com.akhilmulpuri.nerdlauncher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Lightweight background-process cleaner for Android TV.
 * Uses KILL_BACKGROUND_PROCESSES (no root, no background services) plus a shortcut
 * to Android's App Info screen for full Force Stop on persistent apps.
 */
final class ProcessCleaner {

    static final class PurgeResult {
        final int count;
        final long beforeAvailBytes;
        final long afterAvailBytes;

        PurgeResult(int count, long beforeAvailBytes, long afterAvailBytes) {
            this.count = count;
            this.beforeAvailBytes = beforeAvailBytes;
            this.afterAvailBytes = afterAvailBytes;
        }

        long freedMb() {
            return Math.max(0L, (afterAvailBytes - beforeAvailBytes) / (1024L * 1024L));
        }
    }

    private ProcessCleaner() {
    }

    static long availMemBytes(ActivityManager am) {
        if (am == null) return 0L;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem;
    }

    static long totalMemBytes(ActivityManager am) {
        if (am == null) return 0L;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem;
    }

    /** Sends killBackgroundProcesses to all given packages except this launcher. */
    static PurgeResult purgeAll(Context ctx, Collection<String> packages) {
        ActivityManager am = ctx.getSystemService(ActivityManager.class);
        long before = availMemBytes(am);
        int killed = 0;
        if (am != null && packages != null) {
            String self = ctx.getPackageName();
            Set<String> seen = new HashSet<>();
            for (String pkg : packages) {
                if (pkg == null || pkg.isEmpty() || pkg.equals(self) || !seen.add(pkg)) continue;
                try {
                    am.killBackgroundProcesses(pkg);
                    killed++;
                } catch (RuntimeException ignored) {
                }
            }
        }
        long after = availMemBytes(am);
        return new PurgeResult(killed, before, after);
    }

    /** Requests background termination of a single package. */
    static boolean killOne(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals(ctx.getPackageName())) return false;
        ActivityManager am = ctx.getSystemService(ActivityManager.class);
        if (am == null) return false;
        try {
            am.killBackgroundProcesses(pkg);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Opens Android's App Info screen where the user can invoke Force Stop directly. */
    static boolean openAppDetails(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
