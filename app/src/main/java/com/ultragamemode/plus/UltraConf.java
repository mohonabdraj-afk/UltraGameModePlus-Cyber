/*
 * Ultra Game Mode+ Ultimate — Lock-Free Live Configuration Store
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus;

import android.content.SharedPreferences;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import com.ultragamemode.plus.security.StrVault;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import io.github.libxposed.api.XposedInterface;

/**
 * Lock-free live configuration store for Ultra Game Mode+ v8.0 hooks.
 * Syncs instantaneously from the MIUIX Liquid Glass UI via libxposed API 102 RemotePreferences,
 * with short-TTL SystemProperties fallback so root/boot changes apply immediately too.
 */
public final class UltraConf {
    public static final String GROUP = "config";
    public static final String PREFIX = "persist.ugm.";
    public static final String TAG = "UltraGameMode+";

    private static final String SENTINEL_EMPTY = "\u0000";
    private static final long FALLBACK_TTL_MS = 1000L;

    private static final List<Consumer<String>> SUBS = new CopyOnWriteArrayList<>();
    private static final ConcurrentHashMap<String, String> CACHE = new ConcurrentHashMap<>(64);
    private static final ConcurrentHashMap<String, Long> FALLBACK_TS = new ConcurrentHashMap<>(64);
    private static final Method SYS_PROP_GET = resolveSysPropGet();

    private static volatile SharedPreferences prefs;
    private static SharedPreferences.OnSharedPreferenceChangeListener listenerRef;

    private UltraConf() {}

    private static Method resolveSysPropGet() {
        try {
            return Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void init(XposedInterface xposed, final String processName) {
        try {
            SharedPreferences rp = xposed.getRemotePreferences(GROUP);
            prefs = rp;
            CACHE.clear();
            FALLBACK_TS.clear();
            if (rp == null || processName == null) return;

            final String restartCmd = restartCommandFor(processName);
            SharedPreferences.OnSharedPreferenceChangeListener listener = (sp, changedKey) -> {
                if (changedKey == null) return;
                CACHE.remove(changedKey);
                FALLBACK_TS.remove(changedKey);
                if (restartCmd != null && changedKey.equals(restartCmd)) {
                    Log.i(TAG, "Restart requested by Ultra Game Mode+ UI, exiting " + processName);
                    Process.killProcess(Process.myPid());
                    return;
                }
                if ("cmd_restart_all".equals(changedKey)) {
                    Log.i(TAG, "Full restart requested by Ultra Game Mode+ UI, exiting " + processName);
                    Process.killProcess(Process.myPid());
                    return;
                }
                for (Consumer<String> sub : SUBS) {
                    try {
                        sub.accept(changedKey);
                    } catch (Throwable t) {
                        Log.w(TAG, "Conf subscriber err for " + changedKey + ": " + t);
                    }
                }
            };
            listenerRef = listener;
            try {
                rp.registerOnSharedPreferenceChangeListener(listener);
            } catch (Throwable t) {
                Log.w(TAG, "registerOnSharedPreferenceChangeListener failed: " + t);
            }
        } catch (Throwable t) {
            Log.w(TAG, "RemotePreferences unavailable in " + processName + ": " + t);
        }
    }

    private static String restartCommandFor(String proc) {
        if (proc.startsWith(StrVault.s(StrVault.PKG_GAMECUBE))) return "cmd_restart_gamecube";
        if (proc.startsWith(StrVault.s(StrVault.PKG_GAMEWATCH))) return "cmd_restart_gamewatch";
        if (proc.startsWith(StrVault.s(StrVault.PKG_GAMESPACE))) return "cmd_restart_gamespace";
        return null;
    }

    public static void subscribe(Consumer<String> consumer) {
        if (consumer != null) SUBS.add(consumer);
    }

    public static String key(String prop) {
        return prop.startsWith(PREFIX) ? prop.substring(PREFIX.length()) : prop;
    }

    public static String get(String prop, String def) {
        String k = key(prop);
        String cached = CACHE.get(k);
        if (cached != null) {
            Long fallbackTs = FALLBACK_TS.get(k);
            if (fallbackTs == null || (SystemClock.uptimeMillis() - fallbackTs) < FALLBACK_TTL_MS) {
                return SENTINEL_EMPTY.equals(cached) ? def : cached;
            }
        }
        String resolved = null;
        boolean fromRemote = false;
        SharedPreferences rp = prefs;
        if (rp != null) {
            try {
                String v = rp.getString(k, null);
                if (v != null && !v.isEmpty()) {
                    resolved = v;
                    fromRemote = true;
                }
            } catch (Throwable ignored) {}
        }
        if (resolved == null && SYS_PROP_GET != null) {
            try {
                String v = (String) SYS_PROP_GET.invoke(null, prop, "");
                if (v != null && !v.isEmpty()) resolved = v;
            } catch (Throwable ignored) {}
        }
        CACHE.put(k, resolved != null ? resolved : SENTINEL_EMPTY);
        if (fromRemote) {
            FALLBACK_TS.remove(k);
        } else {
            FALLBACK_TS.put(k, SystemClock.uptimeMillis());
        }
        return resolved != null ? resolved : def;
    }

    public static boolean getBool(String prop, boolean def) {
        String s = get(prop, def ? "1" : "0").trim();
        return !("0".equals(s) || "false".equalsIgnoreCase(s));
    }

    public static float getFloat(String prop, float def, float min, float max) {
        try {
            float v = Float.parseFloat(get(prop, String.valueOf(def)).trim());
            if (!Float.isNaN(v) && !Float.isInfinite(v)) {
                return Math.max(min, Math.min(max, v));
            }
        } catch (Throwable ignored) {}
        return def;
    }

    public static int getInt(String prop, int def, int min, int max) {
        try {
            int v = Math.round(Float.parseFloat(get(prop, String.valueOf(def)).trim()));
            return Math.max(min, Math.min(max, v));
        } catch (Throwable ignored) {}
        return def;
    }
}
