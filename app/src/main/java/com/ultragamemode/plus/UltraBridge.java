/*
 * Ultra Game Mode+ Ultimate — Dual-Channel Live Bridge & Persistent Root Session Engine
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.compose.runtime.Immutable;

import com.topjohnwu.superuser.Shell;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.StrVault;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * Dual-channel live bridge for Ultra Game Mode+ v10.1 Ultimate (Author: Rakibul Islam Rifat / Black Rose):
 *  1. LSPosed API 102 RemotePreferences ("config") -> zero-latency live sync to GameCube/GameWatch hooks.
 *  2. Auto-Lifecycle Root Hardware Engine via persistent libsu global-mount-master session.
 */
public final class UltraBridge {
    private static final String PREFIX = UltraConf.PREFIX;
    private static final String TAG = UltraConf.TAG;

    public static final String ENGINE_SCRIPT_PATH = StrVault.s(StrVault.TMP_ENGINE_SH);
    public static final String ENGINE_CFG_PATH = StrVault.s(StrVault.TMP_ENGINE_CFG);
    public static final String TELEMETRY_PATH = StrVault.s(StrVault.TMP_TELEMETRY);
    public static final String ENGINE_PID_PATH = StrVault.s(StrVault.TMP_ENGINE_PID);

    public static final String[] ALL_KEYS = buildAllKeys();

    private static String[] buildAllKeys() {
        return new String[]{
                // Performance Engine & Compatibility
                "persist.ugm.perf_profile",
                "persist.ugm.compat_bypass",
                "persist.ugm.cpu_gov_perf",
                "persist.ugm.gpu_max_lock",
                "persist.ugm.ddr_bus_max",
                "persist.ugm.ufs_turbo",
                "persist.ugm.game_prio_boost",
                "persist.ugm.thermal_bypass",
                "persist.ugm.ram_clean_launch",
                // Display, Touch & Sidebar Tools
                "persist.ugm.memc_enable",
                "persist.ugm.memc_target_fps",
                "persist.ugm.sr_enable",
                "persist.ugm.vaa_enable",
                "persist.ugm.native_rt_only",
                "persist.ugm.monster_3mode",
                "persist.ugm.kpl_skin",
                "persist.ugm.bypass_charge",
                "persist.ugm.hw_bypass_gamebar",
                "persist.ugm.hw_bypass_auto_off_exit",
                "persist.ugm.thermal_cutoff_c",
                "persist.ugm.theme_mode",
                "persist.ugm.max_touch_rate",
                "persist.ugm.shock_4d",
                "persist.ugm.sidebar_tools",
                // GPU Engine & Display Settings
                "persist.ugm.gpu_panel_unlock",
                "persist.ugm.gpu_override_enable",
                "persist.ugm.gpu_preset",
                "persist.ugm.gpu_msaa",
                "persist.ugm.gpu_aniso",
                "persist.ugm.gpu_texq",
                "persist.ugm.gpu_lod",
                "persist.ugm.gpu_autovrs",
                "persist.ugm.gpu_disable_vsync",
                "persist.ugm.gpu_skip_param_val",
                "persist.ugm.gpu_downscale"
        };
    }

    @Immutable
    public static final class TelemetrySnapshot {
        public final boolean daemonRunning;
        public final String pid;
        public final String state;
        public final String thermalState;
        public final String profile;
        public final boolean inGameMode;
        public final String activePkg;
        public final int syncedGames;
        public final String soc;
        public final String model;
        public final String osVer;
        public final String gpuVendor;
        public final String cpuMhz;
        public final int gpuMhz;
        public final int gpuLoad;
        public final float battTempC;
        public final int cpuTempC;

        public TelemetrySnapshot(boolean daemonRunning, String pid, String state, String thermalState,
                                 String profile, boolean inGameMode, String activePkg, int syncedGames,
                                 String soc, String model, String osVer, String gpuVendor,
                                 String cpuMhz, int gpuMhz, int gpuLoad, float battTempC, int cpuTempC) {
            this.daemonRunning = daemonRunning;
            this.pid = pid;
            this.state = state;
            this.thermalState = thermalState;
            this.profile = profile;
            this.inGameMode = inGameMode;
            this.activePkg = activePkg;
            this.syncedGames = syncedGames;
            this.soc = soc;
            this.model = model;
            this.osVer = osVer;
            this.gpuVendor = gpuVendor;
            this.cpuMhz = cpuMhz;
            this.gpuMhz = gpuMhz;
            this.gpuLoad = gpuLoad;
            this.battTempC = battTempC;
            this.cpuTempC = cpuTempC;
        }
    }

    private static volatile Runnable onStateChanged;
    private static volatile SharedPreferences remotePrefs;
    private static volatile SharedPreferences localPrefs;
    private static volatile Context appCtx;
    private static volatile String frameworkName = "";
    private static volatile int frameworkApi = 0;
    private static volatile boolean rootChecked = false;
    private static volatile boolean rootAvailable = false;
    private static volatile String rootProvider = "";
    private static volatile Boolean suSupportsMountMaster = null;
    private static boolean listening = false;
    private static volatile long lastIdleProbeMs = 0L;
    private static volatile int cachedSyncedGames = 0;
    private static volatile float cachedBattC = 34.0f;
    private static volatile int cachedCpuC = 40;
    private static volatile int cachedGpuMhz = 0;
    private static volatile int cachedGpuLoad = 0;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ugm-root-io");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final java.lang.reflect.Method SYS_PROP_GET = resolveSysPropGet();

    private UltraBridge() {}

    private static java.lang.reflect.Method resolveSysPropGet() {
        try {
            return Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized void initForBackground(Context ctx) {
        if (ctx != null) {
            appCtx = ctx.getApplicationContext();
            if (localPrefs == null) {
                localPrefs = appCtx.getSharedPreferences("ugm_local_prefs", Context.MODE_PRIVATE);
            }
        }
    }

    public static synchronized void init(Context ctx, Runnable callback) {
        initForBackground(ctx);
        onStateChanged = callback;
        if (!listening) {
            listening = true;
            try {
                XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                    @Override
                    public void onServiceBind(XposedService service) {
                        try {
                            SharedPreferences rp = service.getRemotePreferences(UltraConf.GROUP);
                            remotePrefs = rp;
                            frameworkName = service.getFrameworkName();
                            frameworkApi = service.getApiVersion();
                            Log.i(TAG, "LSPosed bound: " + frameworkName + " API " + frameworkApi);
                            if (rp != null) seedRemoteIfEmpty(rp);
                        } catch (Throwable t) {
                            Log.w(TAG, "getRemotePreferences err: " + t);
                        }
                        notifyUi();
                    }

                    @Override
                    public void onServiceDied(XposedService service) {
                        remotePrefs = null;
                        notifyUi();
                    }
                });
            } catch (Throwable t) {
                Log.w(TAG, "XposedServiceHelper register err: " + t);
            }
            probeRoot(ok -> {
                if (ok && appCtx != null) {
                    // Deploy script & config cleanly; ONLY start engine if an Ultra Game Mode game is active right now!
                    if (isSystemInGameMode(appCtx)) {
                        autoStartEngineForGameAsync(appCtx, null, null);
                    } else {
                        deployAndSyncWithoutStartingAsync(appCtx, null);
                    }
                }
            });
        } else if (callback != null && (remotePrefs != null || rootChecked)) {
            MAIN.post(callback);
        }
    }

    public static void clearListener() {
        onStateChanged = null;
    }

    public static boolean isSystemInGameMode(Context ctx) {
        if (ctx == null) return false;
        try {
            return Settings.System.getInt(ctx.getContentResolver(), "is_game_mode", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void seedRemoteIfEmpty(SharedPreferences rp) {
        IO.execute(() -> {
            try {
                Map<String, ?> existing = rp.getAll();
                if (existing != null && !existing.isEmpty()) return;
                Map<String, String> defs = buildResetDefaults();
                SharedPreferences.Editor ed = rp.edit();
                for (Map.Entry<String, String> e : defs.entrySet()) {
                    String localVal = localPrefs != null ? localPrefs.getString(rk(e.getKey()), null) : null;
                    ed.putString(rk(e.getKey()), localVal != null ? localVal : e.getValue());
                }
                ed.apply();
                notifyUi();
            } catch (Throwable ignored) {}
        });
    }

    private static void notifyUi() {
        Runnable r = onStateChanged;
        if (r != null) MAIN.post(r);
    }

    public static boolean isLspActive() {
        return remotePrefs != null;
    }

    public static String getFrameworkInfo() {
        if (remotePrefs == null) {
            Context c = appCtx;
            return c != null ? c.getString(R.string.env_not_active) : "Not Active";
        }
        String name = (frameworkName == null || frameworkName.isEmpty()) ? "LSPosed" : frameworkName;
        return frameworkApi > 0 ? name + " (API " + frameworkApi + ")" : name;
    }

    public static boolean isRootChecked() { return rootChecked; }
    public static boolean isRootAvailable() { return rootAvailable; }

    public static String getRootLabel() {
        Context c = appCtx;
        if (!rootChecked) return c != null ? c.getString(R.string.env_root_checking) : "Checking...";
        if (!rootAvailable) return c != null ? c.getString(R.string.env_root_unavailable) : "Unavailable";
        if (rootProvider.isEmpty()) {
            return c != null ? c.getString(R.string.env_root_granted) : "Granted";
        }
        return c != null ? c.getString(R.string.env_root_granted_fmt, rootProvider) : "Granted (" + rootProvider + ")";
    }

    public static void probeRoot(Consumer<Boolean> cb) {
        IO.execute(() -> {
            ensureRootProbedLocked();
            notifyUi();
            if (cb != null) MAIN.post(() -> cb.accept(rootAvailable));
        });
    }

    private static void ensureRootProbedLocked() {
        if (IntegrityGuard.isTampered(appCtx)) {
            rootAvailable = false;
            rootProvider = "";
            rootChecked = true;
            return;
        }
        if (rootChecked && rootAvailable) return;
        String out = execSuOutput("id; su -v 2>/dev/null || true", 4500L);
        boolean ok = out != null && out.contains("uid=0");
        rootAvailable = ok;
        if (ok) {
            String low = out.toLowerCase(Locale.US);
            if (low.contains("kernelsu") || low.contains("ksu")) rootProvider = "KernelSU";
            else if (low.contains("apatch")) rootProvider = "APatch";
            else if (low.contains("magisk")) rootProvider = "Magisk";
            else rootProvider = "su";
        } else {
            rootProvider = "";
        }
        rootChecked = true;
    }

    private static String rk(String key) {
        return key.startsWith(PREFIX) ? key.substring(PREFIX.length()) : key;
    }

    public static String get(String key, String def) {
        SharedPreferences rp = remotePrefs;
        if (rp != null) {
            try {
                String v = rp.getString(rk(key), null);
                if (v != null && !v.isEmpty()) return v;
            } catch (Throwable ignored) {}
        }
        SharedPreferences lp = localPrefs;
        if (lp != null) {
            try {
                String v = lp.getString(rk(key), null);
                if (v != null && !v.isEmpty()) return v;
            } catch (Throwable ignored) {}
        }
        return readSysProp(key, def);
    }

    public static boolean getBool(String key, boolean def) {
        String s = get(key, def ? "1" : "0").trim();
        return !("0".equals(s) || "false".equalsIgnoreCase(s));
    }

    public static float getFloat(String key, float def) {
        try {
            float v = Float.parseFloat(get(key, String.valueOf(def)).trim());
            return Float.isNaN(v) ? def : v;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static boolean isWhitelistKey(String key) {
        return "persist.ugm.native_rt_only".equals(key)
                || "persist.ugm.sr_enable".equals(key)
                || "persist.ugm.vaa_enable".equals(key)
                || "persist.ugm.compat_bypass".equals(key);
    }

    public static boolean set(String key, String value) {
        if (key == null || value == null) return false;
        if (!key.matches("persist\\.ugm\\.[a-z0-9_]+") || !value.matches("[A-Za-z0-9._+-]{1,48}")) {
            Log.w(TAG, "Rejected invalid key/value: " + key + "=" + value);
            return false;
        }
        boolean wrote = false;
        SharedPreferences lp = localPrefs;
        if (lp != null) {
            lp.edit().putString(rk(key), value).apply();
            wrote = true;
        }
        SharedPreferences rp = remotePrefs;
        if (rp != null) {
            try {
                rp.edit().putString(rk(key), value).apply();
                wrote = true;
            } catch (Throwable t) {
                Log.w(TAG, "Remote prefs write err: " + t);
            }
        }
        if (rootAvailable) {
            final boolean syncWl = isWhitelistKey(key);
            syncEngineConfigAsync();
            IO.execute(() -> {
                execSu("setprop " + key + " " + value, 3500L);
                if (syncWl) {
                    execSu("/system/bin/sh " + ENGINE_SCRIPT_PATH + " --sync-whitelists >/dev/null 2>&1 || true", 5000L);
                }
            });
            return true;
        }
        return wrote;
    }

    public static boolean applyBatch(Map<String, String> entries) {
        if (entries == null || entries.isEmpty()) return true;
        boolean wrote = false;
        boolean needWhitelistSync = false;
        SharedPreferences lp = localPrefs;
        SharedPreferences.Editor led = lp != null ? lp.edit() : null;
        SharedPreferences rp = remotePrefs;
        SharedPreferences.Editor red = rp != null ? rp.edit() : null;
        StringBuilder propsCmd = new StringBuilder();

        for (Map.Entry<String, String> e : entries.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            if (k == null || v == null) continue;
            if (!k.matches("persist\\.ugm\\.[a-z0-9_]+") || !v.matches("[A-Za-z0-9._+-]{1,48}")) continue;
            if (isWhitelistKey(k)) needWhitelistSync = true;
            if (led != null) led.putString(rk(k), v);
            if (red != null) red.putString(rk(k), v);
            propsCmd.append("setprop ").append(k).append(' ').append(v).append("; ");
        }
        if (led != null) { led.apply(); wrote = true; }
        if (red != null) {
            try { red.apply(); wrote = true; } catch (Throwable ignored) {}
        }
        if (rootAvailable) {
            syncEngineConfigAsync();
            final String cmd = propsCmd.toString();
            final boolean syncWl = needWhitelistSync;
            if (!cmd.isEmpty() || syncWl) {
                IO.execute(() -> {
                    if (!cmd.isEmpty()) execSu(cmd, 6000L);
                    if (syncWl) {
                        execSu("/system/bin/sh " + ENGINE_SCRIPT_PATH + " --sync-whitelists >/dev/null 2>&1 || true", 5000L);
                    }
                });
            }
            return true;
        }
        return wrote;
    }

    public static void syncEngineConfigAsync() {
        if (!rootAvailable) return;
        IO.execute(UltraBridge::writeEngineConfigLocked);
    }

    private static void writeEngineConfigLocked() {
        try {
            StringBuilder env = new StringBuilder(512);
            env.append("CFG_PERF_PROFILE=").append(safeToken(get("persist.ugm.perf_profile", "overdrive"))).append('\n');
            env.append("CFG_COMPAT_BYPASS=").append(getBool("persist.ugm.compat_bypass", false) ? "1" : "0").append('\n');
            env.append("CFG_CPU_GOV_PERF=").append(getBool("persist.ugm.cpu_gov_perf", true) ? "1" : "0").append('\n');
            env.append("CFG_GPU_MAX_LOCK=").append(getBool("persist.ugm.gpu_max_lock", true) ? "1" : "0").append('\n');
            env.append("CFG_DDR_BUS_MAX=").append(getBool("persist.ugm.ddr_bus_max", true) ? "1" : "0").append('\n');
            env.append("CFG_UFS_TURBO=").append(getBool("persist.ugm.ufs_turbo", true) ? "1" : "0").append('\n');
            env.append("CFG_GAME_PRIO_BOOST=").append(getBool("persist.ugm.game_prio_boost", true) ? "1" : "0").append('\n');
            env.append("CFG_THERMAL_BYPASS=").append(getBool("persist.ugm.thermal_bypass", true) ? "1" : "0").append('\n');
            env.append("CFG_THERMAL_CUTOFF_C=").append(safeToken(get("persist.ugm.thermal_cutoff_c", "90"))).append('\n');
            env.append("CFG_BATT_CUTOFF_C10=460").append('\n');
            env.append("CFG_RAM_CLEAN_LAUNCH=").append(getBool("persist.ugm.ram_clean_launch", false) ? "1" : "0").append('\n');
            env.append("CFG_GPU_OVERRIDE=").append(getBool("persist.ugm.gpu_override_enable", true) ? "1" : "0").append('\n');
            env.append("CFG_GPU_PRESET=").append(safeToken(get("persist.ugm.gpu_preset", "balanced"))).append('\n');
            env.append("CFG_GPU_MSAA=").append(safeToken(get("persist.ugm.gpu_msaa", "off"))).append('\n');
            env.append("CFG_GPU_ANISO=").append(safeToken(get("persist.ugm.gpu_aniso", "off"))).append('\n');
            env.append("CFG_GPU_TEXQ=").append(safeToken(get("persist.ugm.gpu_texq", "Default"))).append('\n');
            env.append("CFG_GPU_LOD=").append(safeToken(get("persist.ugm.gpu_lod", "0.0"))).append('\n');
            env.append("CFG_GPU_AUTOVRS=").append(getBool("persist.ugm.gpu_autovrs", true) ? "1" : "0").append('\n');
            env.append("CFG_GPU_DISABLE_VSYNC=").append(getBool("persist.ugm.gpu_disable_vsync", false) ? "1" : "0").append('\n');
            env.append("CFG_GPU_SKIP_PVAL=").append(getBool("persist.ugm.gpu_skip_param_val", true) ? "1" : "0").append('\n');
            env.append("CFG_GPU_DOWNSCALE=").append(safeToken(get("persist.ugm.gpu_downscale", "off"))).append('\n');
            env.append("CFG_MONSTER_3MODE=").append(getBool("persist.ugm.monster_3mode", true) ? "1" : "0").append('\n');
            env.append("CFG_KPL_SKIN=").append(getBool("persist.ugm.kpl_skin", true) ? "1" : "0").append('\n');
            env.append("CFG_BYPASS_CHARGE=").append(getBool("persist.ugm.bypass_charge", true) ? "1" : "0").append('\n');
            env.append("CFG_MEMC_ENABLE=").append(getBool("persist.ugm.memc_enable", true) ? "1" : "0").append('\n');
            env.append("CFG_SR_ENABLE=").append(getBool("persist.ugm.sr_enable", true) ? "1" : "0").append('\n');
            env.append("CFG_VAA_ENABLE=").append(getBool("persist.ugm.vaa_enable", true) ? "1" : "0").append('\n');
            env.append("CFG_NATIVE_RT_ONLY=").append(getBool("persist.ugm.native_rt_only", false) ? "1" : "0").append('\n');

            Context ctx = appCtx;
            if (ctx != null) {
                File tmp = new File(ctx.getFilesDir(), "ugm_config.env");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(env.toString().getBytes(StandardCharsets.UTF_8));
                }
                execSu("cp -f '" + tmp.getAbsolutePath() + "' " + ENGINE_CFG_PATH + " && chmod 0644 " + ENGINE_CFG_PATH, 4000L);
            }
        } catch (Throwable t) {
            Log.w(TAG, "writeEngineConfigLocked err: " + t);
        }
    }

    private static File extractEngineScriptLocked(Context c) throws Exception {
        File localScript = new File(c.getFilesDir(), "ultra_engine.sh");
        try (InputStream in = c.getAssets().open("engine/ultra_engine.sh");
             FileOutputStream fos = new FileOutputStream(localScript)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
        }
        return localScript;
    }

    /**
     * Deploys engine script + config + one-shot capability/whitelist sync WITHOUT leaving any daemon running.
     * If a stale daemon is running while outside Ultra Game Mode, stops it cleanly so engine stays OFF.
     */
    public static void deployAndSyncWithoutStartingAsync(Context ctx, Consumer<Boolean> cb) {
        final Context c = ctx != null ? ctx.getApplicationContext() : appCtx;
        IO.execute(() -> {
            boolean ok = false;
            try {
                if (c != null) {
                    ensureRootProbedLocked();
                    if (rootAvailable) {
                        File localScript = extractEngineScriptLocked(c);
                        writeEngineConfigLocked();
                        if (isSystemInGameMode(c)) {
                            ok = launchEngineLocked(localScript, false);
                        } else {
                            // Stop any leftover engine cleanly and perform one-shot props/whitelist sync only
                            String cmd = "cp -f '" + localScript.getAbsolutePath() + "' " + ENGINE_SCRIPT_PATH
                                    + " && chmod 0755 " + ENGINE_SCRIPT_PATH
                                    + " && sh " + ENGINE_SCRIPT_PATH + " --sync-only";
                            ok = execSu(cmd, 12000L);
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "deployAndSyncWithoutStartingAsync err: " + t);
            }
            final boolean res = ok;
            if (cb != null) MAIN.post(() -> cb.accept(res));
        });
    }

    /**
     * Auto-starts the standalone root engine strictly when an Ultra Game Mode game starts!
     * Runs inside global mount namespace (su -mm) so GameCube DB/files & /data/vendor/gpu are accessible.
     */
    public static void autoStartEngineForGameAsync(Context ctx, String pkg, Consumer<Boolean> cb) {
        final Context c = ctx != null ? ctx.getApplicationContext() : appCtx;
        IO.execute(() -> {
            boolean ok = false;
            try {
                if (c != null) {
                    ensureRootProbedLocked();
                    if (rootAvailable) {
                        File localScript = extractEngineScriptLocked(c);
                        writeEngineConfigLocked();
                        ok = launchEngineLocked(localScript, false);
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "autoStartEngineForGameAsync err: " + t);
            }
            final boolean res = ok;
            if (cb != null) MAIN.post(() -> cb.accept(res));
        });
    }

    private static boolean launchEngineLocked(File localScript, boolean forceRestart) {
        if (!forceRestart) {
            String alive = execSuOutput(
                    "PID=$(cat " + ENGINE_PID_PATH + " 2>/dev/null); "
                            + "[ -n \"$PID\" ] && kill -0 \"$PID\" 2>/dev/null && echo ALIVE || echo DEAD",
                    3000L);
            if (alive != null && alive.contains("ALIVE")) {
                execSu("cp -f '" + localScript.getAbsolutePath() + "' " + ENGINE_SCRIPT_PATH
                        + " && chmod 0755 " + ENGINE_SCRIPT_PATH, 3000L);
                return true;
            }
        }
        String cmd = "cp -f '" + localScript.getAbsolutePath() + "' " + ENGINE_SCRIPT_PATH
                + " && chmod 0755 " + ENGINE_SCRIPT_PATH
                + " && (if command -v setsid >/dev/null 2>&1; then setsid sh " + ENGINE_SCRIPT_PATH
                + " </dev/null >/dev/null 2>&1 & else nohup sh " + ENGINE_SCRIPT_PATH
                + " </dev/null >/dev/null 2>&1 & fi)";
        return execSu(cmd, 6000L);
    }

    /**
     * Auto-stops the engine cleanly when exiting Ultra Game Mode (signals SIGTERM so trap restores stock clocks).
     */
    public static void autoStopEngineAsync(Consumer<Boolean> cb) {
        IO.execute(() -> {
            ensureRootProbedLocked();
            boolean ok = false;
            if (rootAvailable) {
                ok = execSu(
                        "PID=$(cat " + ENGINE_PID_PATH + " 2>/dev/null); "
                                + "[ -n \"$PID\" ] && kill -TERM \"$PID\" 2>/dev/null || true",
                        4000L);
            }
            final boolean res = ok;
            if (cb != null) MAIN.post(() -> cb.accept(res));
        });
    }

    public static void readTelemetryAsync(Consumer<TelemetrySnapshot> cb) {
        IO.execute(() -> {
            TelemetrySnapshot snap = readTelemetrySync();
            if (cb != null) MAIN.post(() -> cb.accept(snap));
        });
    }

    private static TelemetrySnapshot readTelemetrySync() {
        Map<String, String> kv = new LinkedHashMap<>();
        try {
            File f = new File(TELEMETRY_PATH);
            if (f.isFile() && f.canRead()) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        int eq = line.indexOf('=');
                        if (eq > 0) kv.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                    }
                }
            } else if (rootAvailable) {
                String raw = execSuOutput("cat " + TELEMETRY_PATH + " 2>/dev/null", 2000L);
                if (raw != null) {
                    for (String line : raw.split("\n")) {
                        int eq = line.indexOf('=');
                        if (eq > 0) kv.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                    }
                }
            }
        } catch (Throwable ignored) {}

        String pid = kv.getOrDefault("pid", "");
        boolean alive = false;
        if (!pid.isEmpty()) {
            alive = new File("/proc/" + pid).isDirectory();
            if (!alive && rootAvailable) {
                String check = execSuOutput("kill -0 " + pid + " 2>/dev/null && echo 1 || echo 0", 1500L);
                alive = check != null && check.trim().equals("1");
            }
        }

        String soc = kv.getOrDefault("soc", readSysProp("ro.soc.model", readSysProp("ro.board.platform", Build.HARDWARE)));
        String model = kv.getOrDefault("model", Build.MODEL);
        String osVer = kv.getOrDefault("os", readSysProp("ro.vivo.os.build.display.id", "OriginOS"));
        String kgslPath = StrVault.s(StrVault.SYS_KGSL);
        String gpuVendor = kv.getOrDefault("gpu_vendor", new File(kgslPath).isDirectory() ? "Adreno" : "Auto");
        String state = alive ? kv.getOrDefault("state", "GAME_BALANCED") : "OFF";
        String thermal = alive ? kv.getOrDefault("thermal", "stock") : "stock";
        String profile = kv.getOrDefault("profile", get("persist.ugm.perf_profile", "overdrive"));
        boolean inGame = alive ? "1".equals(kv.get("game_mode")) : isSystemInGameMode(appCtx);
        String activePkg = alive ? kv.getOrDefault("active_pkg", "") : "";
        int synced = parseInt(kv.get("synced_games"), 0);
        String cpuMhz = alive ? kv.getOrDefault("cpu_mhz", "") : "";
        int gpuMhz = parseInt(kv.get("gpu_mhz"), 0);
        int gpuLoad = parseInt(kv.get("gpu_load"), 0);
        float battC = kv.containsKey("batt_c10") ? (parseInt(kv.get("batt_c10"), 340) / 10.0f) : cachedBattC;
        int cpuC = kv.containsKey("cpu_c") ? parseInt(kv.get("cpu_c"), 42) : cachedCpuC;

        // When engine is OFF, refresh live sensors & UGM game count periodically via persistent root shell!
        if (!alive && rootAvailable) {
            long now = System.currentTimeMillis();
            if (now - lastIdleProbeMs >= 3500L || synced == 0) {
                lastIdleProbeMs = now;
                String battTempNode = StrVault.s(StrVault.SYS_BATT_TEMP);
                String thermalDir = StrVault.s(StrVault.SYS_THERMAL);
                String deSel = StrVault.s(StrVault.DE_SEL_GAMES_FILE);
                String ceSel = StrVault.s(StrVault.CE_SEL_GAMES_FILE);
                String gcDb = StrVault.s(StrVault.DB_PATH_GC_DATA);
                String sqlCount = StrVault.s(StrVault.SQL_COUNT_ULTRA_GAMES);
                String probe = execSuOutput(
                        "BT=''; read -r BT < " + battTempNode + " 2>/dev/null; "
                                + "CT=40; typeset -l tp 2>/dev/null || true; "
                                + "for tz in " + thermalDir + "/thermal_zone*; do "
                                + "[ -r \"$tz/type\" ] || continue; read -r tp < \"$tz/type\" 2>/dev/null; "
                                + "case \"$tp\" in *cpu*|*tsens*|*soc*|*mtktscpu*) t=''; read -r t < \"$tz/temp\" 2>/dev/null; "
                                + "case \"$t\" in ''|*[!0-9]*) continue ;; esac; "
                                + "[ \"$t\" -gt 1000 ] && c=$((t/1000)) || c=\"$t\"; "
                                + "[ \"$c\" -lt 130 ] && [ \"$c\" -gt \"$CT\" ] && CT=\"$c\" ;; esac; done; "
                                + "GM=0; GL=0; if [ -d " + kgslPath + " ]; then "
                                + "gf=''; read -r gf < " + kgslPath + "/gpuclk 2>/dev/null; [ -n \"$gf\" ] && GM=$((gf/1000000)); "
                                + "gl=''; read -r gl < " + kgslPath + "/gpu_busy_percentage 2>/dev/null; gl=\"${gl//[!0-9]/}\"; [ -n \"$gl\" ] && GL=\"$gl\"; "
                                + "elif [ -r /sys/kernel/ged/hal/current_freqency ]; then "
                                + "gf=''; read -r gf < /sys/kernel/ged/hal/current_freqency 2>/dev/null; gf=\"${gf%% *}\"; "
                                + "case \"$gf\" in ''|*[!0-9]*) ;; *) [ \"$gf\" -gt 10000 ] && GM=$((gf/1000)) || GM=\"$gf\" ;; esac; "
                                + "fi; "
                                + "SC=0; if [ -s " + deSel + " ]; then "
                                + "SC=$(grep -c '[^[:space:]]' " + deSel + " 2>/dev/null); "
                                + "elif [ -s " + ceSel + " ]; then "
                                + "SC=$(grep -c '[^[:space:]]' " + ceSel + " 2>/dev/null); "
                                + "elif [ -f " + gcDb + " ] && command -v sqlite3 >/dev/null 2>&1; then "
                                + "SC=$(sqlite3 -cmd '.timeout 1200' " + gcDb + " \"" + sqlCount + ";\" 2>/dev/null); fi; "
                                + "echo \"bt=$BT ct=$CT gm=$GM gl=$GL sc=$SC\"",
                        2500L);
                if (probe != null) {
                    for (String tok : probe.trim().split("\\s+")) {
                        if (tok.startsWith("bt=")) {
                            int v = parseInt(tok.substring(3), -1);
                            if (v > 0) cachedBattC = v / 10.0f;
                        } else if (tok.startsWith("ct=")) {
                            int v = parseInt(tok.substring(3), -1);
                            if (v > 0) cachedCpuC = v;
                        } else if (tok.startsWith("gm=")) {
                            cachedGpuMhz = parseInt(tok.substring(3), 0);
                        } else if (tok.startsWith("gl=")) {
                            cachedGpuLoad = parseInt(tok.substring(3), 0);
                        } else if (tok.startsWith("sc=")) {
                            cachedSyncedGames = parseInt(tok.substring(3), 0);
                        }
                    }
                }
            }
            battC = cachedBattC;
            cpuC = cachedCpuC;
            gpuMhz = cachedGpuMhz;
            gpuLoad = cachedGpuLoad;
            if (synced == 0) synced = cachedSyncedGames;
        } else if (synced > 0) {
            cachedSyncedGames = synced;
        }

        return new TelemetrySnapshot(alive, pid, state, thermal, profile, inGame, activePkg,
                synced, soc, model, osVer, gpuVendor, cpuMhz, gpuMhz, gpuLoad, battC, cpuC);
    }

    public static void restartTargetApps(String cmdKey, String rootCmd, Consumer<Boolean> cb) {
        boolean sentLsp = false;
        SharedPreferences rp = remotePrefs;
        if (rp != null && cmdKey != null && !cmdKey.isEmpty()) {
            try {
                rp.edit().putString(cmdKey, String.valueOf(System.currentTimeMillis())).apply();
                sentLsp = true;
            } catch (Throwable ignored) {}
        }
        final boolean lspOk = sentLsp;
        if (rootAvailable && rootCmd != null && !rootCmd.isEmpty()) {
            IO.execute(() -> {
                boolean suOk = execSu(rootCmd, 5000L);
                if (cb != null) MAIN.post(() -> cb.accept(suOk || lspOk));
            });
        } else if (cb != null) {
            MAIN.post(() -> cb.accept(lspOk));
        }
    }

    public static void readDiagnosticsAsync(Consumer<String> cb) {
        IO.execute(() -> {
            StringBuilder sb = new StringBuilder();
            String logs = rootAvailable
                    ? execSuOutput("logcat -d -t 250 -s UltraGameMode+:* | tail -n 32", 4000L)
                    : null;
            if (logs == null || logs.trim().isEmpty()) {
                Context c = appCtx;
                if (c != null) {
                    sb.append(c.getString(R.string.hook_diag_empty));
                } else {
                    sb.append("No Ultra Game Mode+ hook logs yet.");
                }
            } else {
                sb.append(logs.trim());
            }
            final String out = sb.toString();
            if (cb != null) MAIN.post(() -> cb.accept(out));
        });
    }

    public static Map<String, String> buildResetDefaults() {
        DeviceCapabilities caps = DeviceCapabilities.detect(appCtx);
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        // Performance Engine & Compatibility
        m.put("persist.ugm.perf_profile", "overdrive");
        m.put("persist.ugm.compat_bypass", "0");
        m.put("persist.ugm.cpu_gov_perf", "1");
        m.put("persist.ugm.gpu_max_lock", "1");
        m.put("persist.ugm.ddr_bus_max", "1");
        m.put("persist.ugm.ufs_turbo", "1");
        m.put("persist.ugm.game_prio_boost", "1");
        m.put("persist.ugm.thermal_bypass", "1");
        m.put("persist.ugm.ram_clean_launch", "0");
        // Display, Touch & Sidebar Tools (strictly default ON only when device supports it!)
        m.put("persist.ugm.memc_enable", caps.hasQChip ? "1" : "0");
        m.put("persist.ugm.memc_target_fps", "144");
        m.put("persist.ugm.sr_enable", caps.hasSuperRes ? "1" : "0");
        m.put("persist.ugm.vaa_enable", caps.hasVaa ? "1" : "0");
        m.put("persist.ugm.native_rt_only", "0");
        m.put("persist.ugm.monster_3mode", "1");
        m.put("persist.ugm.kpl_skin", "1");
        m.put("persist.ugm.bypass_charge", caps.hasBypassCharge ? "1" : "0");
        m.put("persist.ugm.hw_bypass_gamebar", caps.hasDirectDriveNode ? "1" : "0");
        m.put("persist.ugm.hw_bypass_auto_off_exit", "0");
        m.put("persist.ugm.thermal_cutoff_c", "90");
        m.put("persist.ugm.theme_mode", "dark");
        m.put("persist.ugm.max_touch_rate", caps.hasTouchBoost ? "1" : "0");
        m.put("persist.ugm.shock_4d", caps.has4DShock ? "1" : "0");
        m.put("persist.ugm.sidebar_tools", "1");
        // GPU Engine & Display Settings
        m.put("persist.ugm.gpu_panel_unlock", "1");
        m.put("persist.ugm.gpu_override_enable", caps.hasAdrenoGpu ? "1" : "0");
        m.put("persist.ugm.gpu_preset", "balanced");
        m.put("persist.ugm.gpu_msaa", "off");
        m.put("persist.ugm.gpu_aniso", "off");
        m.put("persist.ugm.gpu_texq", "Default");
        m.put("persist.ugm.gpu_lod", "0.0");
        m.put("persist.ugm.gpu_autovrs", "1");
        m.put("persist.ugm.gpu_disable_vsync", "0");
        m.put("persist.ugm.gpu_skip_param_val", "1");
        m.put("persist.ugm.gpu_downscale", "off");
        return m;
    }

    public static File backupFile(Context ctx) {
        File dir = ctx.getExternalFilesDir(null);
        if (dir == null) dir = ctx.getFilesDir();
        return new File(dir, "ultragamemode_backup.json");
    }

    public static boolean saveBackup(Context ctx) {
        try {
            JSONObject jo = new JSONObject();
            Map<String, String> defs = buildResetDefaults();
            for (String k : ALL_KEYS) {
                jo.put(k, get(k, defs.getOrDefault(k, "")));
            }
            try (FileOutputStream fos = new FileOutputStream(backupFile(ctx))) {
                fos.write(jo.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "saveBackup err: " + t);
            return false;
        }
    }

    public static int loadBackup(Context ctx) {
        try {
            File f = backupFile(ctx);
            if (!f.isFile()) return -1;
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream fis = new FileInputStream(f)) {
                int off = 0;
                while (off < buf.length) {
                    int n = fis.read(buf, off, buf.length - off);
                    if (n < 0) break;
                    off += n;
                }
            }
            JSONObject jo = new JSONObject(new String(buf, StandardCharsets.UTF_8));
            LinkedHashMap<String, String> map = new LinkedHashMap<>();
            Iterator<String> it = jo.keys();
            while (it.hasNext()) {
                String k = it.next();
                String v = jo.optString(k, "");
                if (k.matches("persist\\.ugm\\.[a-z0-9_]+") && v.matches("[A-Za-z0-9._+-]{1,48}")) {
                    map.put(k, v);
                }
            }
            if (!map.isEmpty() && applyBatch(map)) return map.size();
            return 0;
        } catch (Throwable t) {
            Log.w(TAG, "loadBackup err: " + t);
            return -2;
        }
    }

    private static String safeToken(String s) {
        if (s == null) return "";
        return s.replaceAll("[^A-Za-z0-9._+-]", "");
    }

    private static int parseInt(String s, int def) {
        if (s == null || s.isEmpty()) return def;
        try { return Integer.parseInt(s.trim()); } catch (Throwable ignored) { return def; }
    }

    private static String readSysProp(String key, String def) {
        if (SYS_PROP_GET == null) return def;
        try {
            String v = (String) SYS_PROP_GET.invoke(null, key, def);
            return (v != null && !v.isEmpty()) ? v : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static String[] buildSuCmd(String cmd) {
        if (suSupportsMountMaster == null) {
            // Probe once whether su supports -mm (global mount namespace, required on Android 11+ KSU/Magisk)
            Process p = null;
            try {
                p = Runtime.getRuntime().exec(new String[]{"su", "-mm", "-c", "id"});
                boolean finished = p.waitFor(2500L, TimeUnit.MILLISECONDS);
                suSupportsMountMaster = finished && p.exitValue() == 0;
            } catch (Throwable ignored) {
                suSupportsMountMaster = false;
            } finally {
                if (p != null) { try { p.destroy(); } catch (Throwable ignored) {} }
            }
        }
        return Boolean.TRUE.equals(suSupportsMountMaster)
                ? new String[]{"su", "-mm", "-c", cmd}
                : new String[]{"su", "-c", cmd};
    }

    private static boolean execSu(String cmd, long timeoutMs) {
        if (IntegrityGuard.isTampered(appCtx)) return false;
        // Prefer libsu's persistent global-mount-master root shell (zero fork churn & zero leaked pipes)
        try {
            Shell shell = Shell.getShell();
            if (shell.isRoot()) {
                return Shell.cmd(cmd).exec().isSuccess();
            }
        } catch (Throwable ignored) {
        }
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(buildSuCmd(cmd));
            if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (p != null) { try { p.destroy(); } catch (Throwable ignored) {} }
        }
    }

    private static String execSuOutput(String cmd, long timeoutMs) {
        if (IntegrityGuard.isTampered(appCtx)) return null;
        try {
            Shell shell = Shell.getShell();
            if (shell.isRoot()) {
                Shell.Result res = Shell.cmd(cmd).exec();
                StringBuilder sb = new StringBuilder();
                for (String line : res.getOut()) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } catch (Throwable ignored) {
        }
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(buildSuCmd(cmd));
            final Process proc = p;
            final StringBuilder sb = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append('\n');
                } catch (Throwable ignored) {}
            }, "ugm-su-drain");
            reader.setDaemon(true);
            reader.start();
            if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                reader.join(250L);
                return null;
            }
            reader.join(400L);
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (p != null) { try { p.destroy(); } catch (Throwable ignored) {} }
        }
    }
}
