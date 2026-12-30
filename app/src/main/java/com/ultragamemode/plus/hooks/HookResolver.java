/*
 * Ultra Game Mode+ Ultimate — Crash-Safe Multi-OS Hook & Reflection Toolkit
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.hooks;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.StrVault;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Crash-safe, multi-OS (OriginOS 6 + OriginOS 7), multi-device hook & reflection toolkit
 * built strictly on libxposed API 102 with PROTECTIVE exception mode.
 *
 * Guardrails enforced everywhere:
 *  - Never hooks abstract, native, bridge, or synthetic methods.
 *  - Never assumes a single GameCube build's obfuscated name without graceful fallback.
 *  - Never crashes when classes/fields are absent on OriginOS 6 or non-flagship iQOO models.
 */
public final class HookResolver {
    public static final String TAG = UltraConf.TAG;
    private static volatile Handler sMainHandler;
    private static final ExecutorService BG_IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ugm-hook-io");
        t.setDaemon(true);
        return t;
    });

    private HookResolver() {}

    public static void log(String msg) {
        Log.i(TAG, msg);
    }

    public static void warn(String msg, Throwable t) {
        if (t == null) Log.w(TAG, msg);
        else Log.w(TAG, msg + ": " + t.getClass().getSimpleName() + ": " + t.getMessage());
    }

    public static void postMain(Runnable r, long delayMs) {
        if (r == null) return;
        Handler h = sMainHandler;
        if (h == null) {
            Looper lp = Looper.getMainLooper();
            if (lp == null) return;
            h = new Handler(lp);
            sMainHandler = h;
        }
        if (delayMs <= 0L) h.post(r);
        else h.postDelayed(r, delayMs);
    }

    public static Class<?> findClass(ClassLoader cl, String name) {
        if (name == null || name.isEmpty()) return null;
        try {
            return cl != null ? Class.forName(name, false, cl) : Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Class<?> findFirstClass(ClassLoader cl, String... names) {
        for (String n : names) {
            Class<?> c = findClass(cl, n);
            if (c != null) return c;
        }
        return null;
    }

    public static boolean isHookable(Method m) {
        if (m == null) return false;
        int mod = m.getModifiers();
        return !Modifier.isAbstract(mod) && !Modifier.isNative(mod)
                && !m.isSynthetic() && !m.isBridge();
    }

    public static Method findDeclaredMethod(Class<?> cls, String name, Class<?>... params) {
        if (cls == null || name == null) return null;
        try {
            Method m = cls.getDeclaredMethod(name, params);
            if (isHookable(m)) {
                m.setAccessible(true);
                return m;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static Method findMethodHierarchy(Class<?> cls, String name, Class<?>... params) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            Method m = findDeclaredMethod(c, name, params);
            if (m != null) return m;
            c = c.getSuperclass();
        }
        return null;
    }

    public static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    public static Object getField(Object obj, String... names) {
        if (obj == null) return null;
        for (String n : names) {
            Field f = findField(obj.getClass(), n);
            if (f != null) {
                try { return f.get(obj); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    public static int getIntField(Object obj, int def, String... names) {
        if (obj == null) return def;
        for (String n : names) {
            Field f = findField(obj.getClass(), n);
            if (f != null) {
                try { return f.getInt(obj); } catch (Throwable ignored) {}
            }
        }
        return def;
    }

    public static void setField(Object obj, Object val, String... names) {
        if (obj == null) return;
        for (String n : names) {
            Field f = findField(obj.getClass(), n);
            if (f != null) {
                try { f.set(obj, val); return; } catch (Throwable ignored) {}
            }
        }
    }

    public static void setIntField(Object obj, int val, String... names) {
        if (obj == null) return;
        for (String n : names) {
            Field f = findField(obj.getClass(), n);
            if (f != null) {
                try { f.setInt(obj, val); return; } catch (Throwable ignored) {}
            }
        }
    }

    public static void setBoolField(Object obj, boolean val, String... names) {
        if (obj == null) return;
        for (String n : names) {
            Field f = findField(obj.getClass(), n);
            if (f != null) {
                try { f.setBoolean(obj, val); return; } catch (Throwable ignored) {}
            }
        }
    }

    public static Object getStaticField(Class<?> cls, String... names) {
        if (cls == null) return null;
        for (String n : names) {
            Field f = findField(cls, n);
            if (f != null && Modifier.isStatic(f.getModifiers())) {
                try { return f.get(null); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    public static Object call(Object target, String name, Class<?>[] types, Object... args) {
        if (target == null) return null;
        Method m = findMethodHierarchy(target.getClass(), name, types);
        if (m == null) return null;
        try { return m.invoke(target, args); } catch (Throwable ignored) { return null; }
    }

    public static Object callNoArg(Object target, String name) {
        return call(target, name, new Class<?>[0]);
    }

    public static Object callStatic(Class<?> cls, String name, Class<?>[] types, Object... args) {
        if (cls == null) return null;
        Method m = findMethodHierarchy(cls, name, types);
        if (m == null || !Modifier.isStatic(m.getModifiers())) return null;
        try { return m.invoke(null, args); } catch (Throwable ignored) { return null; }
    }

    public static Object callStaticNoArg(Class<?> cls, String name) {
        return callStatic(cls, name, new Class<?>[0]);
    }

    public static Object newInstance(Class<?> cls, Class<?>[] types, Object... args) {
        if (cls == null) return null;
        try {
            Constructor<?> c = cls.getDeclaredConstructor(types);
            c.setAccessible(true);
            return c.newInstance(args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean hook(XposedModule mod, Method m, XposedInterface.Hooker hooker) {
        if (mod == null || !isHookable(m) || hooker == null) return false;
        final String targetLabel = m.getDeclaringClass().getName() + "." + m.getName();
        final XposedInterface.Hooker safeHooker = chain -> {
            try {
                return hooker.intercept(chain);
            } catch (Throwable t) {
                warn("Hook callback recovered on " + targetLabel, t);
                return chain.proceed();
            }
        };
        try {
            mod.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(safeHooker);
            return true;
        } catch (Throwable t) {
            warn("Hook failed on " + targetLabel, t);
            return false;
        }
    }

    public static boolean hook(XposedModule mod, ClassLoader cl, String clsName, String methodName,
                               Class<?>[] params, XposedInterface.Hooker hooker) {
        Class<?> cls = findClass(cl, clsName);
        if (cls == null) return false;
        Method m = findMethodHierarchy(cls, methodName, params);
        return hook(mod, m, hooker);
    }

    public static boolean hookCtor(XposedModule mod, Constructor<?> c, XposedInterface.Hooker hooker) {
        if (mod == null || c == null || hooker == null) return false;
        final String targetLabel = c.getDeclaringClass().getName() + ".<init>";
        final XposedInterface.Hooker safeHooker = chain -> {
            try {
                return hooker.intercept(chain);
            } catch (Throwable t) {
                warn("Ctor callback recovered on " + targetLabel, t);
                return chain.proceed();
            }
        };
        try {
            c.setAccessible(true);
            mod.hook(c)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(safeHooker);
            return true;
        } catch (Throwable t) {
            warn("Ctor hook failed on " + targetLabel, t);
            return false;
        }
    }

    public static int hookAllCtors(XposedModule mod, Class<?> cls, XposedInterface.Hooker hooker) {
        if (mod == null || cls == null || hooker == null) return 0;
        int n = 0;
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            if (!c.isSynthetic() && hookCtor(mod, c, hooker)) n++;
        }
        return n;
    }

    public static boolean hookReturnConst(XposedModule mod, ClassLoader cl, String clsName,
                                          String methodName, Object value, BooleanSupplier gate,
                                          Class<?>... params) {
        return hook(mod, cl, clsName, methodName, params, chain -> {
            if (gate == null || gate.getAsBoolean()) return value;
            return chain.proceed();
        });
    }

    public static boolean hookReturnTrue(XposedModule mod, ClassLoader cl, String clsName,
                                         String methodName, BooleanSupplier gate, Class<?>... params) {
        return hookReturnConst(mod, cl, clsName, methodName, Boolean.TRUE, gate, params);
    }

    public static boolean hookReturnFalse(XposedModule mod, ClassLoader cl, String clsName,
                                          String methodName, BooleanSupplier gate, Class<?>... params) {
        return hookReturnConst(mod, cl, clsName, methodName, Boolean.FALSE, gate, params);
    }

    public static boolean hookDoNothing(XposedModule mod, ClassLoader cl, String clsName,
                                        String methodName, BooleanSupplier gate, Class<?>... params) {
        return hook(mod, cl, clsName, methodName, params, chain -> {
            if (gate == null || gate.getAsBoolean()) return null;
            return chain.proceed();
        });
    }

    /**
     * Find all hookable methods on a class matching exact return type & parameter list (for OS6/OS7 resilience).
     */
    public static List<Method> findMethodsBySignature(Class<?> cls, Class<?> retType, Class<?>... params) {
        List<Method> out = new ArrayList<>();
        if (cls == null) return out;
        for (Method m : cls.getDeclaredMethods()) {
            if (!isHookable(m)) continue;
            if (retType != null && m.getReturnType() != retType) continue;
            if (Arrays.equals(m.getParameterTypes(), params)) {
                m.setAccessible(true);
                out.add(m);
            }
        }
        return out;
    }

    /**
     * Resolve GameCube's AssistantUIService context safely across OS6 and OS7 builds.
     */
    public static Context resolveAssistantCtx(ClassLoader cl, Context candidate) {
        if (candidate != null) return candidate;
        Class<?> svc = findClass(cl, "com.vivo.gameassistant.AssistantUIService");
        if (svc != null) {
            Object ctx = getStaticField(svc, "f", "f25826f", "sContext", "mContext");
            if (ctx instanceof Context) return (Context) ctx;
            for (Field f : svc.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && Context.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(null);
                        if (v instanceof Context) return (Context) v;
                    } catch (Throwable ignored) {}
                }
            }
        }
        try {
            Class<?> aah = Class.forName("android.app.ActivityThread");
            Object app = aah.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Resolve active foreground game package from GameCube's AssistantManager (r.V().U0()).
     * Includes field-scan fallback for OriginOS 6 / newer builds.
     */
    public static String resolveActiveGamePkg(ClassLoader cl, String fallback) {
        if (!TextUtils.isEmpty(fallback)) return fallback;
        try {
            Class<?> mgrCls = findClass(cl, "com.vivo.gameassistant.r");
            if (mgrCls != null) {
                Object mgr = callStaticNoArg(mgrCls, "V");
                if (mgr != null) {
                    Object pkg = callNoArg(mgr, "U0");
                    if (pkg instanceof String && !TextUtils.isEmpty((String) pkg)) {
                        return (String) pkg;
                    }
                    Object pf = getField(mgr, "P", "mCurGamePkg", "mCurrentPkg");
                    if (pf instanceof String && !TextUtils.isEmpty((String) pf)) {
                        return (String) pf;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    /**
     * Read ONLY the apps the user selected inside OriginOS's native Ultra Game Mode database.
     * Uses read-only NO_LOCALIZED_COLLATORS mode, package validation, deduplication, and guaranteed close.
     */
    public static List<String> readSelectedUltraGames(Context context) {
        List<String> out = new ArrayList<>();
        if (context == null || IntegrityGuard.isTampered(context)) return out;
        File dbFile = null;
        try {
            dbFile = context.getDatabasePath(StrVault.s(StrVault.DB_NAME_GAMECUBE));
            if (dbFile == null || !dbFile.isFile()) {
                dbFile = new File(StrVault.s(StrVault.DB_PATH_GC_DATA));
            }
            if (!dbFile.isFile()) {
                dbFile = new File(StrVault.s(StrVault.DB_PATH_GC_USER0));
            }
            if (!dbFile.isFile()) {
                dbFile = new File(StrVault.s(StrVault.DB_PATH_GC_DE));
            }
        } catch (Throwable ignored) {}
        if (dbFile == null || !dbFile.isFile() || !dbFile.canRead()) return out;

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            int flags = SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS;
            db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null, flags);
            cursor = db.rawQuery(StrVault.s(StrVault.SQL_SELECT_ULTRA_GAMES), null);
            Set<String> set = new LinkedHashSet<>();
            while (cursor != null && cursor.moveToNext()) {
                String p = cursor.getString(0);
                if (p != null) {
                    String t = p.trim();
                    if (isValidPackageName(t)) set.add(t);
                }
            }
            out.addAll(set);
        } catch (Throwable t) {
            warn("readSelectedUltraGames skip", t);
        } finally {
            if (cursor != null) { try { cursor.close(); } catch (Throwable ignored) {} }
            if (db != null) { try { db.close(); } catch (Throwable ignored) {} }
        }
        probeSupportDimensionDb(context);
        return out;
    }

    private static boolean isValidPackageName(String pkg) {
        if (pkg == null || pkg.length() < 3 || pkg.length() > 160 || pkg.indexOf('.') <= 0) return false;
        for (int i = 0; i < pkg.length(); i++) {
            char ch = pkg.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '.' || ch == '_';
            if (!ok) return false;
        }
        return true;
    }

    /**
     * Safely verifies support_dimension_list.db readability without holding locks or leaking cursors.
     */
    private static void probeSupportDimensionDb(Context context) {
        if (context == null) return;
        File dimFile = null;
        try {
            dimFile = context.getDatabasePath(StrVault.s(StrVault.DB_NAME_SUPPORT_DIM));
            if (dimFile == null || !dimFile.isFile()) {
                dimFile = new File(StrVault.s(StrVault.DB_PATH_DIM_DATA));
            }
            if (!dimFile.isFile()) {
                dimFile = new File(StrVault.s(StrVault.DB_PATH_DIM_USER0));
            }
            if (!dimFile.isFile()) {
                dimFile = new File(StrVault.s(StrVault.DB_PATH_DIM_DE));
            }
        } catch (Throwable ignored) {}
        if (dimFile == null || !dimFile.isFile() || !dimFile.canRead()) return;

        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            int flags = SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS;
            db = SQLiteDatabase.openDatabase(dimFile.getAbsolutePath(), null, flags);
            cursor = db.rawQuery(StrVault.s(StrVault.SQL_DIM_TABLES), null);
            if (cursor != null) cursor.getCount();
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) { try { cursor.close(); } catch (Throwable ignored) {} }
            if (db != null) { try { db.close(); } catch (Throwable ignored) {} }
        }
    }

    public static void putSystemIfChanged(ContentResolver cr, String key, String val) {
        if (cr == null || key == null || val == null) return;
        try {
            String cur = Settings.System.getString(cr, key);
            if (!val.equals(cur)) Settings.System.putString(cr, key, val);
        } catch (Throwable ignored) {}
    }

    public static void putGlobalIfChanged(ContentResolver cr, String key, String val) {
        if (cr == null || key == null || val == null) return;
        try {
            String cur = Settings.Global.getString(cr, key);
            if (!val.equals(cur)) Settings.Global.putString(cr, key, val);
        } catch (Throwable ignored) {}
    }

    public static void ensureGlobalListContains(ContentResolver cr, String key, String pkg) {
        if (cr == null || TextUtils.isEmpty(key) || TextUtils.isEmpty(pkg)) return;
        try {
            String cur = Settings.Global.getString(cr, key);
            if (cur == null || "null".equals(cur)) cur = "";
            if ((";" + cur + ";").contains(";" + pkg + ";")) return;
            String next = cur.isEmpty() ? pkg : (cur + ";" + pkg);
            Settings.Global.putString(cr, key, next);
        } catch (Throwable ignored) {}
    }

    public static void removeFromGlobalList(ContentResolver cr, String key, String pkg) {
        if (cr == null || TextUtils.isEmpty(key) || TextUtils.isEmpty(pkg)) return;
        try {
            String cur = Settings.Global.getString(cr, key);
            if (TextUtils.isEmpty(cur) || !(";" + cur + ";").contains(";" + pkg + ";")) return;
            StringBuilder sb = new StringBuilder();
            for (String item : cur.split(";")) {
                String t = item.trim();
                if (t.isEmpty() || t.equals(pkg)) continue;
                if (sb.length() > 0) sb.append(';');
                sb.append(t);
            }
            Settings.Global.putString(cr, key, sb.toString());
        } catch (Throwable ignored) {}
    }

    public static void filterGlobalList(ContentResolver cr, String key, Set<String> allowSet) {
        if (cr == null || TextUtils.isEmpty(key)) return;
        try {
            String cur = Settings.Global.getString(cr, key);
            if (TextUtils.isEmpty(cur)) return;
            StringBuilder sb = new StringBuilder();
            for (String item : cur.split(";")) {
                String t = item.trim();
                if (t.isEmpty() || (allowSet != null && !allowSet.contains(t))) continue;
                if (sb.length() > 0) sb.append(';');
                sb.append(t);
            }
            String next = sb.toString();
            if (!next.equals(cur)) Settings.Global.putString(cr, key, next);
        } catch (Throwable ignored) {}
    }

    public static void writeBridgeFileAsync(final Context ctx, final String filename, final String content) {
        if (ctx == null || filename == null || content == null) return;
        final Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        BG_IO.execute(() -> writeBridgeFile(appCtx, filename, content));
    }

    public static void writeBridgeFile(Context ctx, String filename, String content) {
        if (ctx == null || filename == null || content == null) return;
        try {
            Context de = ctx.createDeviceProtectedStorageContext();
            if (de != null && de.getFilesDir() != null) {
                writeAtomic(new File(de.getFilesDir(), filename), content);
            }
        } catch (Throwable ignored) {}
        try {
            if (ctx.getFilesDir() != null) {
                writeAtomic(new File(ctx.getFilesDir(), filename), content);
            }
        } catch (Throwable ignored) {}
    }

    private static void writeAtomic(File target, String content) {
        if (target == null) return;
        File tmp = new File(target.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.getFD().sync();
        } catch (Throwable ignored) {
            return;
        }
        tmp.setReadable(true, false);
        if (!tmp.renameTo(target)) {
            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
            } catch (Throwable ignored) {}
            tmp.delete();
        }
        target.setReadable(true, false);
    }
}
