/*
 * Ultra Game Mode+ Ultimate — MONSTER+ 3-Mode, KPL Esports Skin & Sidebar Tools Hook
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.hooks;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.RenderEffect;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.AdapterView;
import android.widget.HorizontalScrollView;
import android.widget.ViewAnimator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ultragamemode.plus.DeviceCapabilities;
import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.UltraGameModeEntry;
import com.ultragamemode.plus.security.StrVault;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.security.CodeSource;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.lang.ref.WeakReference;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.libxposed.api.XposedModule;

/**
 * Monster+ 3-Mode, KPL Esports Skin, Max Touch Sampling Rate,
 * 4D Shock, Bypass Charging, Game Filters & Sidebar Tools Hook (v10.1 Ultimate).
 *
 * Author: Rakibul Islam Rifat / Black Rose | Supports OriginOS 4/5/6/7 on iQOO & Vivo (Qualcomm & MediaTek).
 * KPL skin PNGs are bundled inside this APK's assets/kpl_skin/ and extracted automatically.
 */
public final class MonsterKplToolsHook {
    private static final String SYS_KPL_DIR = StrVault.s(StrVault.SYS_KPL_SKIN);
    private static final String TMP_KPL_DIR = StrVault.s(StrVault.TMP_KPL_SKIN);
    private static final String[] KPL_MODELS = {"PD2606", "PD2606F", "DPD2605"};
    private static final String[] GATE_CLASSES = {"yc.b", "tc.b"};
    private static final String[] THEME_CLASSES = {"yg.d", "tg.d"};
    private static volatile boolean sExtracting = false;

    private static final Set<String> PASS_THROUGH_FUNCS = new HashSet<>(Arrays.asList(
            "GAME_WATCH_HOOK", "game_watch_hook",
            "GAME_FILTER_FOR_IRIS", "game_filter_for_iris",
            "AI_RESOLUTION", "ai_resolution",
            "AUTO_RESOLUTION", "auto_resolution",
            "GAME_MANIPULATION_COMPETITION_PARAM", "game_manipulation_competition_param"
    ));

    private static volatile String sLastPublishedSidebarMode = "";

    private MonsterKplToolsHook() {}

    private static boolean bypassOn() {
        return UltraConf.getBool("persist.ugm.compat_bypass", false);
    }

    private static boolean monsterOn() {
        return UltraConf.getBool("persist.ugm.monster_3mode", true);
    }

    private static boolean kplOn() {
        return UltraConf.getBool("persist.ugm.kpl_skin", true);
    }

    private static boolean touchOn() {
        return DeviceCapabilities.detect(null).canUseTouchBoost(bypassOn())
                && UltraConf.getBool("persist.ugm.max_touch_rate", true);
    }

    private static boolean shockOn() {
        return DeviceCapabilities.detect(null).canUse4DShock(bypassOn())
                && UltraConf.getBool("persist.ugm.shock_4d", true);
    }

    private static boolean toolsOn() {
        return UltraConf.getBool("persist.ugm.sidebar_tools", true);
    }

    private static final int TAG_RED_THEME_HOOKED = 0x55474D52; // "UGMR"
    private static final ColorMatrixColorFilter PURE_RED_FILTER = new ColorMatrixColorFilter(
            new ColorMatrix(new float[]{
                    1.00f,  0.00f,  0.00f, 0f, 0f,
                   -0.72f,  1.00f,  0.72f, 0f, 0f,
                   -0.12f,  0.08f,  1.04f, 0f, 0f,
                    0.00f,  0.00f,  0.00f, 1f, 0f
            })
    );

    public static void hookGameCube(XposedModule mod, ClassLoader cl) {
        hookMonster3Mode(mod, cl);
        hookKplSkin(mod, cl);
        hookPureRedGameBarWindows(mod);
        hookTouchSamplingAndManipulation(mod, cl);
        hookSidebarToolsAndFilters(mod, cl);
        HookResolver.log("MonsterKplToolsHook v10.9 Pure Red (Root No-Fan + Accurate Smooth Ping ms) active.");
    }

    private static void hookMonster3Mode(XposedModule mod, ClassLoader cl) {
        final String msPkg = "com.vivo.gameassistant.homegui.sideslide.panels.performance.modeshift";

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "z0", MonsterKplToolsHook::monsterOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "I1", MonsterKplToolsHook::monsterOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "J1", MonsterKplToolsHook::monsterOn);
        HookResolver.hookReturnTrue(mod, cl, msPkg + ".a", "a", MonsterKplToolsHook::monsterOn);
        HookResolver.hookReturnTrue(mod, cl, msPkg + ".o", "j", MonsterKplToolsHook::monsterOn);

        HookResolver.hook(mod, cl, msPkg + ".a", "f", new Class<?>[]{boolean.class}, chain -> {
            if (monsterOn()) return chain.proceed(new Object[]{Boolean.TRUE});
            return chain.proceed();
        });
        HookResolver.hook(mod, cl, msPkg + ".ModeShiftBar", "f0", new Class<?>[]{boolean.class}, chain -> {
            if (monsterOn()) return chain.proceed(new Object[]{Boolean.TRUE});
            return chain.proceed();
        });
        HookResolver.hook(mod, cl, msPkg + ".ModeShiftBar", "onAttachedToWindow", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            if (monsterOn()) {
                HookResolver.call(chain.getThisObject(), "f0", new Class<?>[]{boolean.class}, Boolean.TRUE);
            }
            try {
                Object self = chain.getThisObject();
                if (self instanceof View) {
                    final View v = (View) self;
                    attachFlagshipRedAndFanGuard(v.getRootView());
                }
            } catch (Throwable ignored) {}
            return r;
        });
        HookResolver.hook(mod, cl, msPkg + ".ModeShiftBar", "getRealEnhancedModeStr", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            if (!monsterOn()) return r;
            try {
                Context ctx = (Context) HookResolver.callNoArg(chain.getThisObject(), "getContext");
                Class<?> aCls = HookResolver.findClass(cl, msPkg + ".a");
                Object inst = HookResolver.callStaticNoArg(aCls, "b");
                Object label = (ctx != null && inst != null)
                        ? HookResolver.call(inst, "d", new Class<?>[]{Context.class}, ctx)
                        : null;
                if (label instanceof String && !((String) label).isEmpty()) return label;
            } catch (Throwable ignored) {}
            return r;
        });

        Class<?> modeTypeCls = HookResolver.findClass(cl, msPkg + ".ModeType");
        if (modeTypeCls != null) {
            final Object mPlus = HookResolver.getStaticField(modeTypeCls, "MONSTER_PLUS");
            final Object mBase = HookResolver.getStaticField(modeTypeCls, "MONSTER");
            final Object mEnh = HookResolver.getStaticField(modeTypeCls, "ENHANCED");
            if (mPlus != null) {
                HookResolver.hookReturnConst(mod, cl, msPkg + ".a", "e", mPlus, MonsterKplToolsHook::monsterOn);
                HookResolver.hook(mod, cl, msPkg + ".o", "g", new Class<?>[]{String.class}, chain -> {
                    Object res = chain.proceed();
                    if (monsterOn() && (res == mBase || res == mEnh)) return mPlus;
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".o", "w", new Class<?>[]{modeTypeCls}, chain -> {
                    Object a0 = chain.getArg(0);
                    Object eff = (monsterOn() && (a0 == mBase || a0 == mEnh)) ? mPlus : a0;
                    Object res = (eff != a0) ? chain.proceed(new Object[]{eff}) : chain.proceed();
                    publishSidebarMode(cl, eff);
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".o", "p", new Class<?>[]{modeTypeCls}, chain -> {
                    Object a0 = chain.getArg(0);
                    if (monsterOn() && (a0 == mBase || a0 == mEnh)) {
                        return chain.proceed(new Object[]{mPlus});
                    }
                    return chain.proceed();
                });
                HookResolver.hook(mod, cl, msPkg + ".o", "v", new Class<?>[]{boolean.class}, chain -> {
                    Object res = chain.proceed();
                    boolean on = Boolean.TRUE.equals(chain.getArg(0));
                    if (on) {
                        publishSidebarModeName(cl, "monster_plus");
                    }
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".m", "I0", new Class<?>[]{int.class}, chain -> {
                    Object res = chain.proceed();
                    int idx = chain.getArg(0) instanceof Integer ? (Integer) chain.getArg(0) : -1;
                    if (idx == 0) publishSidebarModeName(cl, "battery");
                    else if (idx == 1) publishSidebarModeName(cl, "balanced");
                    else if (idx == 2) publishSidebarModeName(cl, "monster_plus");
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".m", "D0", new Class<?>[]{modeTypeCls, int.class}, chain -> {
                    Object res = chain.proceed();
                    publishSidebarMode(cl, chain.getArg(0));
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".m", "x0", new Class<?>[]{modeTypeCls}, chain -> {
                    Object res = chain.proceed();
                    publishSidebarMode(cl, chain.getArg(0));
                    return res;
                });
                HookResolver.hook(mod, cl, msPkg + ".o", "s", new Class<?>[]{String.class, modeTypeCls}, chain -> {
                    Object a1 = chain.getArg(1);
                    if (monsterOn() && (a1 == mBase || a1 == mEnh)) {
                        return chain.proceed(new Object[]{chain.getArg(0), mPlus});
                    }
                    return chain.proceed();
                });
                for (String m : new String[]{"c0", "J"}) {
                    HookResolver.hook(mod, cl, msPkg + ".ModeShiftBar", m, new Class<?>[]{modeTypeCls}, chain -> {
                        Object a0 = chain.getArg(0);
                        if (monsterOn() && (a0 == mBase || a0 == mEnh)) {
                            return chain.proceed(new Object[]{mPlus});
                        }
                        return chain.proceed();
                    });
                }
            }
        }
    }

    public static void syncCurrentSidebarMode(ClassLoader cl) {
        try {
            Class<?> oCls = HookResolver.findClass(cl,
                    "com.vivo.gameassistant.homegui.sideslide.panels.performance.modeshift.o");
            Object inst = HookResolver.callStaticNoArg(oCls, "f");
            Object mode = inst != null ? HookResolver.callNoArg(inst, "l") : null;
            if (mode != null) {
                publishSidebarMode(cl, mode);
            }
        } catch (Throwable ignored) {}
    }

    public static void clearSidebarMode(Context ctx) {
        sLastPublishedSidebarMode = "";
        if (ctx == null) return;
        HookResolver.putGlobalIfChanged(ctx.getContentResolver(), "ugm_sidebar_mode", "");
    }

    private static void publishSidebarMode(ClassLoader cl, Object modeTypeObj) {
        if (modeTypeObj == null) return;
        String name = modeTypeObj.toString();
        String mapped;
        if ("POWER_SAVING".equals(name)) {
            mapped = "battery";
        } else if ("MONSTER_PLUS".equals(name) || "MONSTER".equals(name)
                || "BOOST_PLUS".equals(name) || "ENHANCED".equals(name)) {
            mapped = "monster_plus";
        } else {
            mapped = "balanced";
        }
        publishSidebarModeName(cl, mapped);
    }

    private static void publishSidebarModeName(ClassLoader cl, String modeName) {
        try {
            if (modeName == null) return;
            Context ctx = HookResolver.resolveAssistantCtx(cl, null);
            if (ctx != null) {
                HookResolver.putGlobalIfChanged(ctx.getContentResolver(), "ugm_sidebar_mode", modeName);
                if (!modeName.equals(sLastPublishedSidebarMode)) {
                    sLastPublishedSidebarMode = modeName;
                    HookResolver.log("Sidebar mode -> " + modeName);
                    // Wake engine immediately (bypass 2.5s debounce) on sidebar mode change inside active game
                    if (android.provider.Settings.System.getInt(ctx.getContentResolver(), "is_game_mode", 0) == 1) {
                        QChipDisplayHook.notifyEngineGameState(ctx, true, HookResolver.resolveActiveGamePkg(cl, ""), true);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void hookKplSkin(XposedModule mod, ClassLoader cl) {
        // Do NOT spoof PD2606 (cooling-fan phone model); use native gate + hardware Pure-Red RenderEffect instead!
        hookKplGate(mod, cl);
        hookKplSkinAssets(mod, cl);
        kickAssetRelease(HookResolver.resolveAssistantCtx(cl, null));
    }

    private static void hookPureRedGameBarWindows(XposedModule mod) {
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            for (Method m : wmg.getDeclaredMethods()) {
                if (!"addView".equals(m.getName())) continue;
                Class<?>[] pts = m.getParameterTypes();
                if (pts.length >= 2 && View.class.isAssignableFrom(pts[0])) {
                    HookResolver.hook(mod, m, chain -> {
                        Object res = chain.proceed();
                        try {
                            Object a0 = chain.getArg(0);
                            if (a0 instanceof View) {
                                attachFlagshipRedAndFanGuard((View) a0);
                            }
                        } catch (Throwable ignored) {}
                        return res;
                    });
                }
            }
            HookResolver.log("Pure-Red GameBar Window hook installed.");
        } catch (Throwable t) {
            HookResolver.warn("WindowManagerGlobal addView hook skip", t);
        }
    }

    private static boolean hookKplGate(XposedModule mod, ClassLoader cl) {
        for (String clsName : GATE_CLASSES) {
            Class<?> cls = HookResolver.findClass(cl, clsName);
            Method m = HookResolver.findDeclaredMethod(cls, "f");
            if (m != null && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                if (HookResolver.hook(mod, m, chain -> kplOn() ? Boolean.TRUE : chain.proceed())) {
                    HookResolver.log("KPL gate hooked: " + clsName + ".f()");
                    return true;
                }
            }
        }
        return false;
    }

    private static void hookKplSkinAssets(XposedModule mod, ClassLoader cl) {
        for (String clsName : THEME_CLASSES) {
            Class<?> cls = HookResolver.findClass(cl, clsName);
            Method m = HookResolver.findDeclaredMethod(cls, "v");
            if (m != null && m.getReturnType() == String.class) {
                if (HookResolver.hook(mod, m, chain -> {
                    Object res = chain.proceed();
                    if (!kplOn()) return res;
                    Context ctx = HookResolver.resolveAssistantCtx(cl, null);
                    String alt = altDir(ctx);
                    if (alt != null) return alt;
                    kickAssetRelease(ctx);
                    alt = altDir(ctx);
                    if (alt != null) return alt;
                    return res;
                })) {
                    HookResolver.log("KPL assets dir hooked: " + clsName + ".v()");
                    return;
                }
            }
        }
    }

    private static void hookTouchSamplingAndManipulation(XposedModule mod, ClassLoader cl) {
        final String srPkg = "com.vivo.gameassistant.homegui.sideslide.panels.performance.samplingrate";

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "b2", MonsterKplToolsHook::touchOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "d2", MonsterKplToolsHook::touchOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "V", MonsterKplToolsHook::touchOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "L0", MonsterKplToolsHook::touchOn);

        for (String m : new String[]{"d", "e", "f", "g"}) {
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.gamemanipulation.a", m, MonsterKplToolsHook::touchOn);
        }
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.gamemanipulation.b", "g", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.gamemanipulation.b", "f", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.gamemanipulation.b", "i", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.gamemanipulation.b", "j", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.gamemanipulation.b", "l", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.gamemanipulation.f", "h", MonsterKplToolsHook::touchOn, String.class);

        HookResolver.hookReturnTrue(mod, cl, srPkg + ".i", "o", MonsterKplToolsHook::touchOn, String.class);
        HookResolver.hookReturnFalse(mod, cl, srPkg + ".i", "d", MonsterKplToolsHook::touchOn, String.class);

        HookResolver.hook(mod, cl, srPkg + ".i", "f", new Class<?>[]{String.class}, chain -> {
            Object res = chain.proceed();
            if (!touchOn()) return res;
            return Math.max(res instanceof Integer ? (Integer) res : 1, readDeviceMaxTouchLevel(cl));
        });
        HookResolver.hook(mod, cl, srPkg + ".i", "i", new Class<?>[]{Context.class}, chain -> {
            Object res = chain.proceed();
            if (!touchOn()) return res;
            return Math.max(res instanceof Integer ? (Integer) res : 1, readDeviceMaxTouchLevel(cl));
        });
        HookResolver.hook(mod, cl, srPkg + ".i", "l", new Class<?>[]{Context.class}, chain -> {
            Object res = chain.proceed();
            if (!touchOn()) return res;
            try {
                Context ctx = chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null;
                String pkg = HookResolver.resolveActiveGamePkg(cl, "");
                if (ctx != null && !pkg.isEmpty()) {
                    Class<?> bCls = HookResolver.findClass(cl, "com.vivo.common.gamemanipulation.b");
                    Object inst = HookResolver.callStaticNoArg(bCls, "d");
                    if (inst != null && Boolean.TRUE.equals(HookResolver.call(inst, "e", new Class<?>[]{Context.class, String.class}, ctx, pkg))) {
                        return Math.max(res instanceof Integer ? (Integer) res : -1, readDeviceMaxTouchLevel(cl));
                    }
                }
            } catch (Throwable ignored) {}
            return res;
        });

        // Lazy-init TouchScreenManager reflection guard
        HookResolver.hook(mod, cl, srPkg + ".i", "r", new Class<?>[]{int.class}, chain -> {
            if (touchOn()) {
                try {
                    Object self = chain.getThisObject();
                    if (HookResolver.getField(self, "a") == null || HookResolver.getField(self, "b") == null) {
                        Class<?> tsm = Class.forName("com.vivo.framework.touchscreen.TouchScreenManager");
                        Object inst = tsm.getMethod("getInstance").invoke(null);
                        HookResolver.setField(self, tsm, "a");
                        HookResolver.setField(self, inst, "b");
                    }
                } catch (Throwable ignored) {}
            }
            return chain.proceed();
        });

        // Guard samplingrate.c null fields
        Class<?> srtCls = HookResolver.findClass(cl, srPkg + ".SamplingRateType");
        if (srtCls != null) {
            io.github.libxposed.api.XposedInterface.Hooker initGuard = chain -> {
                try {
                    Object self = chain.getThisObject();
                    if (HookResolver.getField(self, "a") == null || HookResolver.getField(self, "c") == null) {
                        Context ctx = HookResolver.resolveAssistantCtx(cl, null);
                        if (ctx != null) {
                            HookResolver.setField(self, ctx, "a");
                            Class<?> gson = HookResolver.findClass(cl, "com.google.gson.Gson");
                            if (gson != null) HookResolver.setField(self, HookResolver.newInstance(gson, new Class<?>[0]), "c");
                            Class<?> ca = HookResolver.findClass(cl, srPkg + ".c$a");
                            if (ca != null) {
                                Object tok = HookResolver.newInstance(ca, new Class<?>[]{self.getClass()}, self);
                                if (tok != null) HookResolver.setField(self, HookResolver.callNoArg(tok, "getType"), "b");
                            }
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            };
            HookResolver.hook(mod, cl, srPkg + ".c", "f", new Class<?>[]{String.class}, initGuard);
            HookResolver.hook(mod, cl, srPkg + ".c", "k", new Class<?>[]{String.class, srtCls}, initGuard);
            HookResolver.hook(mod, cl, srPkg + ".c", "l", new Class<?>[]{String.class, srtCls}, initGuard);
        }
    }

    private static int readDeviceMaxTouchLevel(ClassLoader cl) {
        try {
            Class<?> aCls = HookResolver.findClass(cl, "com.vivo.common.a");
            Object inst = HookResolver.callStaticNoArg(aCls, "q");
            Object lvl = inst != null ? HookResolver.callNoArg(inst, "I") : null;
            if (lvl instanceof Integer) return Math.max((Integer) lvl, 1);
        } catch (Throwable ignored) {}
        return 1;
    }

    private static void hookSidebarToolsAndFilters(XposedModule mod, ClassLoader cl) {
        // 4D Shock & Esports Mode
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "I0", MonsterKplToolsHook::shockOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "h1", MonsterKplToolsHook::shockOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "x0", MonsterKplToolsHook::shockOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.electronic.a", "e", MonsterKplToolsHook::toolsOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.electronic.a", "d", MonsterKplToolsHook::toolsOn);

        // Sidebar SupportFlags (rh.k in GameCube 15.0.08+, wh.k in older builds)
        for (String flagsName : new String[]{"rh.k", "wh.k"}) {
            Class<?> flagsCls = HookResolver.findClass(cl, flagsName);
            if (flagsCls == null) continue;
            try {
                flagsCls.getDeclaredConstructor(String.class,
                        boolean.class, boolean.class, boolean.class, boolean.class,
                        boolean.class, boolean.class, boolean.class, boolean.class);
            } catch (Throwable ignored) {
                continue;
            }
            HookResolver.hookAllCtors(mod, flagsCls, chain -> {
                if (toolsOn()) {
                    Object[] args = chain.getArgs().toArray();
                    if (args.length >= 9) {
                        args[1] = Boolean.TRUE;
                        args[2] = Boolean.TRUE;
                        args[3] = Boolean.TRUE;
                        args[4] = Boolean.TRUE;
                        args[5] = Boolean.TRUE;
                        args[7] = Boolean.TRUE;
                        args[8] = Boolean.TRUE;
                        return chain.proceed(args);
                    }
                }
                return chain.proceed();
            });
            for (String m : new String[]{"a", "c", "d", "e", "f", "g", "h"}) {
                HookResolver.hookReturnTrue(mod, cl, flagsName, m, MonsterKplToolsHook::toolsOn);
            }
            break;
        }

        // Game Filters, Display Enhance, Camera, Audio Spatializer, Chronometer, Bypass Charge
        // Fan-safe smart hooks: auto-detect & return FALSE if any obfuscated method checks cooling fan!
        for (String m : new String[]{"i1", "j1", "k1", "A1", "p1", "L1", "y0", "Q0", "g1",
                "X1", "P1", "M1", "J0", "i2", "F0", "m1", "Q1", "q0", "w1", "x1"}) {
            hookToolBoolFanSafe(mod, cl, "com.vivo.common.a", m);
        }
        for (String m : new String[]{"W0", "G0", "t1", "Y1", "Z1", "B1", "C1", "D0"}) {
            hookToolBoolFanSafe(mod, cl, "com.vivo.common.a", m, Context.class);
        }
        HookResolver.hookReturnConst(mod, cl, "com.vivo.common.a", "A", 0, MonsterKplToolsHook::toolsOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.common.a", "a0", MonsterKplToolsHook::toolsOn, String.class);

        // Keep Game Filter & Display Enhance running without fake overheat cutoff
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.gamefilter.a", "m0", MonsterKplToolsHook::toolsOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.gamefilter.a", "n0", MonsterKplToolsHook::toolsOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.gamefilter.a", "U", MonsterKplToolsHook::toolsOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.displayenhance.a", "U", MonsterKplToolsHook::toolsOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.displayenhance.b", "U", MonsterKplToolsHook::toolsOn);

        // Guard null UniversalFilterBean in cg.d (15.0.08+) or hg.d (older)
        Class<?> gfbCls = HookResolver.findClass(cl, "com.vivo.gameassistant.gamefilter.bean.GameFilterBean");
        if (gfbCls != null) {
            io.github.libxposed.api.XposedInterface.Hooker beanGuard = chain -> {
                try {
                    for (Object arg : chain.getArgs()) {
                        if (gfbCls.isInstance(arg)) {
                            if (HookResolver.callNoArg(arg, "getUniversalFilterBean") == null) {
                                Object def = HookResolver.callNoArg(chain.getThisObject(), "e");
                                if (def != null) {
                                    HookResolver.call(arg, "setUniversalFilterBean", new Class<?>[]{def.getClass()}, def);
                                }
                            }
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
                return chain.proceed();
            };
            for (String fgName : new String[]{"cg.d", "hg.d"}) {
                HookResolver.hook(mod, cl, fgName, "c", new Class<?>[]{gfbCls, String.class, Context.class}, beanGuard);
                HookResolver.hook(mod, cl, fgName, "f", new Class<?>[]{Context.class, gfbCls, String.class, boolean.class, boolean.class}, beanGuard);
            }
        }

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "z1", MonsterKplToolsHook::toolsOn, Context.class, String.class);
        if (!HookResolver.hookReturnTrue(mod, cl, "lg.l", "b", MonsterKplToolsHook::toolsOn, Context.class, String.class)) {
            HookResolver.hookReturnTrue(mod, cl, "qg.l", "b", MonsterKplToolsHook::toolsOn, Context.class, String.class);
        }
        hookToolBoolFanSafe(mod, cl, "com.vivo.gameassistant.utils.i0", "Z0", String.class);
        for (String m : new String[]{"t0", "a1", "b1", "d1", "e1"}) {
            hookToolBoolFanSafe(mod, cl, "com.vivo.gameassistant.utils.i0", m, Context.class);
        }
        if (!HookResolver.hookReturnTrue(mod, cl, "ok.b", "Z", MonsterKplToolsHook::toolsOn)) {
            HookResolver.hookReturnTrue(mod, cl, "tk.b", "Z", MonsterKplToolsHook::toolsOn);
        }
        if (!HookResolver.hookReturnTrue(mod, cl, "qf.a", "c", MonsterKplToolsHook::toolsOn, String.class)) {
            HookResolver.hookReturnTrue(mod, cl, "vf.a", "c", MonsterKplToolsHook::toolsOn, String.class);
        }
        if (!HookResolver.hookReturnTrue(mod, cl, "me.d", "r", MonsterKplToolsHook::toolsOn, String.class)) {
            HookResolver.hookReturnTrue(mod, cl, "re.d", "r", MonsterKplToolsHook::toolsOn, String.class);
        }

        // ConfiguredFunction & SupportListUtils (yc.b/wc.b in 15.0.08+, dd.b/bd.b in older) allowlist
        Class<?> cfCls = HookResolver.findClass(cl, "com.vivo.common.supportlist.pojo.ConfiguredFunction");
        if (cfCls != null) {
            io.github.libxposed.api.XposedInterface.Hooker cfHook = chain -> {
                if (toolsOn() && chain.getArg(0) != null) {
                    Boolean classified = classifyFunction(chain.getArg(0).toString());
                    if (classified != null) return classified;
                }
                return chain.proceed();
            };
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.utils.i0", "W0", new Class<?>[]{cfCls, String.class}, cfHook);
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.utils.i0", "p0", new Class<?>[]{cfCls, String.class}, cfHook);
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.utils.i0", "q0", new Class<?>[]{cfCls}, cfHook);
        }

        io.github.libxposed.api.XposedInterface.Hooker supportListHook = chain -> {
            if (toolsOn() && chain.getArg(0) instanceof String) {
                Boolean classified = classifyFunction((String) chain.getArg(0));
                if (classified != null) return classified;
            }
            return chain.proceed();
        };
        Class<?> wcCls = HookResolver.findClass(cl, "wc.b");
        if (wcCls != null && HookResolver.findDeclaredMethod(HookResolver.findClass(cl, "yc.b"), "j", String.class, String.class, wcCls) != null) {
            HookResolver.hook(mod, cl, "yc.b", "e", new Class<?>[]{String.class, String.class, wcCls}, supportListHook);
            HookResolver.hook(mod, cl, "yc.b", "j", new Class<?>[]{String.class, String.class, wcCls}, supportListHook);
            HookResolver.hook(mod, cl, "yc.b", "f", new Class<?>[]{String.class, wcCls}, supportListHook);
            HookResolver.hook(mod, cl, "yc.b", "h", new Class<?>[]{String.class, wcCls}, supportListHook);
        }
        Class<?> bdCls = HookResolver.findClass(cl, "bd.b");
        if (bdCls != null && HookResolver.findDeclaredMethod(HookResolver.findClass(cl, "dd.b"), "j", String.class, String.class, bdCls) != null) {
            HookResolver.hook(mod, cl, "dd.b", "f", new Class<?>[]{String.class, String.class, bdCls}, supportListHook);
            HookResolver.hook(mod, cl, "dd.b", "j", new Class<?>[]{String.class, String.class, bdCls}, supportListHook);
            HookResolver.hook(mod, cl, "dd.b", "i", new Class<?>[]{String.class, bdCls}, supportListHook);
        }
    }

    private static final ConcurrentHashMap<String, Boolean> sDetectedFanMethods = new ConcurrentHashMap<>();

    private static boolean isFanKeyword(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        String low = raw.toLowerCase();
        return low.contains("cooling_fan") || low.contains("coolingfan") || low.contains("air_cool")
                || low.contains("active_cool") || low.contains("cooler") || low.contains("back_clip")
                || low.contains("backclip") || low.contains("fan_") || low.contains("_fan")
                || low.contains(".fan") || low.contains("gamefan") || low.contains("fancard")
                || low.contains("fanview") || low.contains("fansetting") || low.contains("fancontrol")
                || low.contains("turbine") || low.contains("blower") || low.contains("radiator")
                || low.contains("heat_dissip") || low.contains("air_duct") || low.contains("wind_cool");
    }

    private static void hookToolBoolFanSafe(XposedModule mod, ClassLoader cl, String clsName,
                                            String methodName, Class<?>... params) {
        final String key = clsName + "#" + methodName;
        HookResolver.hook(mod, cl, clsName, methodName, params, chain -> {
            Boolean knownFan = sDetectedFanMethods.get(key);
            if (Boolean.TRUE.equals(knownFan)) {
                return Boolean.FALSE;
            }
            if (!toolsOn()) {
                return chain.proceed();
            }
            if (knownFan == null) {
                boolean fanCaller = false;
                try {
                    StackTraceElement[] st = Thread.currentThread().getStackTrace();
                    int limit = Math.min(st.length, 16);
                    for (int i = 2; i < limit; i++) {
                        if (isFanKeyword(st[i].getClassName()) || isFanKeyword(st[i].getMethodName())) {
                            fanCaller = true;
                            break;
                        }
                    }
                } catch (Throwable ignored) {}

                if (fanCaller) {
                    sDetectedFanMethods.put(key, Boolean.TRUE);
                    HookResolver.log("Root blocked fan gate (caller): " + key);
                    return Boolean.FALSE;
                }

                // Probe native implementation ONCE while snooping SystemProperties keys
                StringBuilder snoop = new StringBuilder(128);
                UltraGameModeEntry.PROP_SNOOP.set(snoop);
                try {
                    chain.proceed();
                } catch (Throwable ignored) {
                } finally {
                    UltraGameModeEntry.PROP_SNOOP.remove();
                }
                if (isFanKeyword(snoop.toString())) {
                    sDetectedFanMethods.put(key, Boolean.TRUE);
                    HookResolver.log("Root blocked fan gate (prop): " + key + " -> " + snoop);
                    return Boolean.FALSE;
                }
                sDetectedFanMethods.put(key, Boolean.FALSE);
            }
            return Boolean.TRUE;
        });
    }

    private static Boolean classifyFunction(String fn) {
        if (fn == null) return null;
        String up = fn.toUpperCase();
        if (up.contains("BLACK_LIST") || up.contains("BLACK_IRIS") || up.contains("HIGH_FPS_LIMIT")
                || up.contains("COOLING") || up.contains("COOLER") || up.contains("AIR_COOL")
                || up.contains("ACTIVE_COOL") || up.contains("BACK_CLIP") || up.contains("BACKCLIP")
                || up.contains("FAN") || up.contains("TURBINE") || up.contains("BLOWER")
                || up.contains("WIND") || up.contains("RADIATOR") || up.contains("HEAT_DISSIP")
                || up.contains("AIR_DUCT") || up.contains("VENT")) {
            return Boolean.FALSE;
        }
        if (up.contains("RAY_TRAC") || up.contains("XPQ") || up.contains("LIGHT_TRACK")) {
            return UltraConf.getBool("persist.ugm.native_rt_only", false);
        }
        if (PASS_THROUGH_FUNCS.contains(fn) || PASS_THROUGH_FUNCS.contains(up)) {
            return null;
        }
        // Strict allowlist for known beneficial GameBar features; pass-through unknown hardware features to stock ROM!
        if (up.contains("MONSTER") || up.contains("KPL") || up.contains("TOUCH")
                || up.contains("SAMPLING") || up.contains("MANIPUL") || up.contains("FILTER")
                || up.contains("DISPLAY") || up.contains("ENHANCE") || up.contains("AUDIO")
                || up.contains("SOUND") || up.contains("VOICE") || up.contains("SHOCK")
                || up.contains("VIBRAT") || up.contains("BYPASS") || up.contains("DIRECT_CHARGE")
                || up.contains("MEMC") || up.contains("FRAME") || up.contains("INTERP")
                || up.contains("SUPER_RES") || up.contains("VSR") || up.contains("VAA")
                || up.contains("ESPORT") || up.contains("CAMERA") || up.contains("CHRO")
                || up.contains("GPU") || up.contains("FPS") || up.contains("NETWORK")
                || up.contains("HAWKEYE") || up.contains("HDR") || up.contains("RATIO")
                || up.contains("RECORD") || up.contains("SCREENSHOT") || up.contains("BRIGHTNESS")
                || up.contains("SMALL_WINDOW") || up.contains("NOTI") || up.contains("CALL")
                || up.contains("MISTOUCH") || up.contains("LOCK") || up.contains("EYE_CARE")
                || up.contains("GESTURE") || up.contains("OFFSCREEN") || up.contains("SUSPEND")
                || up.contains("PROJECTION") || up.contains("GAME_PAD") || up.contains("PLAY_MATE")
                || up.contains("DEATH_REPLAY") || up.contains("HIGHLIGHT")) {
            return Boolean.TRUE;
        }
        return null;
    }

    private static final String SKIN_MARKER = ".red_v104_ready";

    private static boolean dirReady(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        if (!new File(dir, SKIN_MARKER).isFile()) return false;
        File[] files = dir.listFiles();
        return files != null && files.length > 10;
    }

    private static String altDir(Context ctx) {
        if (dirReady(new File(TMP_KPL_DIR))) return TMP_KPL_DIR + "/";
        if (ctx != null) {
            File f = new File(ctx.getFilesDir(), "kpl_skin_red");
            if (dirReady(f)) return f.getAbsolutePath() + "/";
        }
        return null;
    }

    private static final int TAG_PING_VIEW = 0x55474D50; // "UGMP"
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean PING_LOOP_RUNNING = new AtomicBoolean(false);
    private static volatile WeakReference<TextView> sActivePingView = new WeakReference<>(null);
    private static volatile WeakReference<View> sActiveAnchorView = new WeakReference<>(null);
    private static volatile boolean sLoggedPingNetErr = false;
    private static volatile int sLastPingMs = -1;
    private static final int[] sPingWindow = new int[]{-1, -1, -1};
    private static int sPingWindowPos = 0;
    private static int sPingWindowCount = 0;
    private static volatile InetAddress sCachedVultrSg = null;
    private static volatile long sCachedVultrTs = 0L;
    private static volatile InetAddress sCachedAwsSg = null;
    private static volatile long sCachedAwsTs = 0L;

    private static int dp(Context ctx, float dp) {
        if (ctx == null || ctx.getResources() == null) return Math.round(dp * 3f);
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    private static void attachFlagshipRedAndFanGuard(final View root) {
        if (root == null) return;
        applyPureRedEffect(root);

        final Runnable refreshTask = () -> {
            applyPureRedEffect(root);
            hideFanIfStillPresent(root);
            attachOrRefreshPingUnderFps(root);
        };
        root.post(refreshTask);
        root.postDelayed(refreshTask, 200L);

        if (Boolean.TRUE.equals(root.getTag(TAG_RED_THEME_HOOKED))) return;
        root.setTag(TAG_RED_THEME_HOOKED, Boolean.TRUE);

        final boolean[] scheduled = new boolean[]{false};
        final Runnable debounced = () -> {
            scheduled[0] = false;
            applyPureRedEffect(root);
            hideFanIfStillPresent(root);
            attachOrRefreshPingUnderFps(root);
        };

        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (!scheduled[0]) {
                    scheduled[0] = true;
                    root.postDelayed(debounced, 120L);
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void applyPureRedEffect(View root) {
        if (root == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        try {
            if (kplOn()) {
                root.setRenderEffect(RenderEffect.createColorFilterEffect(PURE_RED_FILTER));
            } else {
                root.setRenderEffect(null);
            }
        } catch (Throwable ignored) {}
    }

    // =========================================================================
    // Safe, Non-Destructive Cooling Fan Cleanup Fallback (Zero Blank Panel!)
    // =========================================================================
    private static void hideFanIfStillPresent(View root) {
        if (root == null || !root.isAttachedToWindow()) return;
        try {
            int rootH = root.getHeight();
            java.util.ArrayList<TextView> titleViews = new java.util.ArrayList<>(2);
            java.util.ArrayList<View> bodyAnchors = new java.util.ArrayList<>(4);
            scanFanElements(root, titleViews, bodyAnchors, 0);
            if (titleViews.isEmpty() && bodyAnchors.isEmpty()) return;

            // 1. Cleanly hide "Cooling fan settings" title + its right-side '>' chevron arrow
            for (TextView tv : titleViews) {
                if (tv.getVisibility() == View.GONE) continue;
                View smallRow = findSmallSafeFanContainer(root, tv, rootH, dp(tv.getContext(), 76));
                if (smallRow != null) {
                    smallRow.setVisibility(View.GONE);
                } else {
                    // Flat ConstraintLayout case: hide the title TextView AND its same-row '>' ImageView sibling!
                    hideSameRowArrowSibling(tv);
                    tv.setVisibility(View.GONE);
                }
            }

            // 2. Cleanly hide the fan control card (turbine + Quiet/Smart/Fast + Off/On)
            for (View anchor : bodyAnchors) {
                if (anchor.getVisibility() == View.GONE) continue;
                View card = findSmallSafeFanContainer(root, anchor, rootH, rootH > 0 ? (int) (rootH * 0.42f) : 600);
                if (card != null) {
                    card.setVisibility(View.GONE);
                } else if (!containsProtectedPanelContent(anchor, 0)) {
                    anchor.setVisibility(View.GONE);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void scanFanElements(View v, java.util.List<TextView> titles,
                                        java.util.List<View> bodies, int depth) {
        if (v == null || depth > 28 || v.getVisibility() == View.GONE) return;
        if (v.getTag() != null && v.getTag().equals(TAG_PING_VIEW)) return;

        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs != null) {
                String t = cs.toString().trim().toLowerCase();
                if (t.contains("cooling fan") || t.contains("散热风扇") || t.contains("风冷散热")) {
                    titles.add(tv);
                    return;
                }
                if (t.contains("fan turns on/off") || t.contains("auto control on. fan")
                        || t.contains("auto control off. fan")) {
                    bodies.add(tv);
                    return;
                }
            }
        }
        if (isFanKeyword(v.getClass().getName())) {
            bodies.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                scanFanElements(vg.getChildAt(i), titles, bodies, depth + 1);
            }
        }
    }

    private static View findSmallSafeFanContainer(View root, View leaf, int rootH, int maxAllowedH) {
        View best = null;
        View cur = leaf;
        for (int step = 0; step < 5; step++) {
            android.view.ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) break;
            ViewGroup parent = (ViewGroup) p;
            if (parent == root || isScrollOrListContainer(parent)) break;
            if (containsProtectedPanelContent(parent, 0)) break;
            int ph = parent.getHeight();
            if (rootH > 0 && ph > maxAllowedH) break;
            if (countViews(parent, 26) > 24) break;
            best = parent;
            cur = parent;
        }
        return best;
    }

    private static void hideSameRowArrowSibling(TextView titleTv) {
        try {
            android.view.ViewParent p = titleTv.getParent();
            if (!(p instanceof ViewGroup)) return;
            ViewGroup parent = (ViewGroup) p;
            int titleCy = (titleTv.getTop() + titleTv.getBottom()) / 2;
            int tolY = dp(titleTv.getContext(), 22);
            int maxArrowSize = dp(titleTv.getContext(), 48);
            int count = parent.getChildCount();
            for (int i = 0; i < count; i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib == titleTv || sib.getVisibility() == View.GONE) continue;
                if (sib instanceof ImageView || (!(sib instanceof ViewGroup) && !(sib instanceof TextView))) {
                    int sibCy = (sib.getTop() + sib.getBottom()) / 2;
                    int sw = sib.getWidth();
                    int sh = sib.getHeight();
                    if (Math.abs(sibCy - titleCy) <= tolY && sw > 0 && sw <= maxArrowSize && sh > 0 && sh <= maxArrowSize) {
                        if (sib.getLeft() >= titleTv.getLeft()) {
                            sib.setVisibility(View.GONE);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static int countViews(View v, int cap) {
        if (v == null) return 0;
        int total = 1;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                total += countViews(vg.getChildAt(i), cap - total);
                if (total >= cap) return total;
            }
        }
        return total;
    }

    private static boolean isScrollOrListContainer(View v) {
        if (v instanceof ScrollView || v instanceof HorizontalScrollView) return true;
        String cn = v.getClass().getName().toLowerCase();
        return cn.contains("scrollview") || cn.contains("recyclerview") || cn.contains("viewpager") || cn.contains("listview");
    }

    private static boolean containsProtectedPanelContent(View v, int depth) {
        if (v == null || depth > 20) return false;
        if (v.getTag() != null && v.getTag().equals(TAG_PING_VIEW)) return true;
        String cn = v.getClass().getName().toLowerCase();
        if (cn.contains("modeshift") || cn.contains("samplingrate") || cn.contains("qchip") || cn.contains("qsuper")
                || cn.contains("gpupanel") || cn.contains("dock")) {
            return true;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String t = cs.toString().trim().toLowerCase();
                if (t.contains("battery saver") || t.contains("balanced") || t.contains("monster")
                        || t.contains("game duration") || t.contains("battery remaining")
                        || t.contains("performance panel") || t.contains("game tools")
                        || t.contains("display settings") || t.contains("super resolution")
                        || t.contains("touch sampling") || t.contains("touch response")
                        || t.contains("sensitivity") || t.contains("frame interpolation")
                        || t.contains("bypass") || t.contains("esports") || t.contains("vibration")
                        || t.contains("brightness") || t.contains("network") || t.contains("voice")
                        || t.equals("cpu") || t.equals("gpu") || t.equals("fps")) {
                    return true;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsProtectedPanelContent(vg.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    // =========================================================================
    // Live Real-Time Network Latency (ms) Directly Below FPS in GameBar (v10.8)
    // =========================================================================
    private static void attachOrRefreshPingUnderFps(final View root) {
        if (root == null || !root.isAttachedToWindow()) return;
        try {
            final TextView fpsLabel = findExactTextLabel(root, "FPS", 0);
            final TextView cpuLabel = fpsLabel == null ? findExactTextLabel(root, "CPU", 0) : null;
            final TextView gpuLabel = fpsLabel == null ? findExactTextLabel(root, "GPU", 0) : null;
            final View anchor = fpsLabel != null ? fpsLabel : cpuLabel;

            View existing = root.findViewWithTag(TAG_PING_VIEW);
            if (existing instanceof TextView) {
                TextView ptv = (TextView) existing;
                boolean anchorVisible = anchor != null && anchor.isShown();
                if (!anchorVisible) {
                    if (ptv.getVisibility() != View.GONE) ptv.setVisibility(View.GONE);
                    return;
                }
                if (ptv.getVisibility() != View.VISIBLE) ptv.setVisibility(View.VISIBLE);
                alignPingView(ptv, anchor, fpsLabel, cpuLabel, gpuLabel);
                sActivePingView = new WeakReference<>(ptv);
                sActiveAnchorView = new WeakReference<>(anchor);
                kickPingLoop();
                return;
            }

            if (anchor == null || !anchor.isShown()) return;
            if (fpsLabel == null && gpuLabel == null) return;

            final ViewGroup host = resolveSafePingHost(root, anchor);
            if (host == null) return;
            if (host.findViewWithTag(TAG_PING_VIEW) != null) return;

            final Context ctx = host.getContext();
            host.setClipChildren(false);
            host.setClipToPadding(false);

            final TextView pingTv = new TextView(ctx);
            pingTv.setTag(TAG_PING_VIEW);
            pingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            pingTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            pingTv.setSingleLine(true);
            pingTv.setIncludeFontPadding(false);
            pingTv.setGravity(Gravity.CENTER);
            pingTv.setElevation(dp(ctx, 8));
            applyPingTextAndColor(pingTv, sLastPingMs);

            ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            host.addView(pingTv, lp);

            final Runnable alignTask = () -> alignPingView(pingTv, anchor, fpsLabel, cpuLabel, gpuLabel);
            View.OnLayoutChangeListener lcl = (v, l, t, r, b, ol, ot, or2, ob) -> alignTask.run();
            anchor.addOnLayoutChangeListener(lcl);
            host.addOnLayoutChangeListener(lcl);
            pingTv.addOnLayoutChangeListener(lcl);
            pingTv.post(alignTask);
            pingTv.postDelayed(alignTask, 120L);

            sActivePingView = new WeakReference<>(pingTv);
            sActiveAnchorView = new WeakReference<>(anchor);
            kickPingLoop();
            HookResolver.log("Attached live ms latency badge below FPS in host=" + host.getClass().getSimpleName());
        } catch (Throwable t) {
            HookResolver.warn("attachOrRefreshPingUnderFps err", t);
        }
    }

    /**
     * Walks UP from the FPS/CPU label to find a safe non-clipping, non-switcher,
     * non-LinearLayout container (e.g., ConstraintLayout / RelativeLayout / FrameLayout)
     * that spans the top Performance Panel gauge area.
     */
    private static ViewGroup resolveSafePingHost(View root, View anchor) {
        ViewGroup fallback = null;
        int minW = dp(anchor.getContext(), 140);
        int minH = dp(anchor.getContext(), 85);

        android.view.ViewParent p = anchor.getParent();
        int steps = 0;
        while (p instanceof ViewGroup && steps < 14) {
            ViewGroup vg = (ViewGroup) p;
            boolean unsafe = (vg instanceof LinearLayout)
                    || (vg instanceof ViewAnimator)
                    || (vg instanceof AdapterView)
                    || isScrollOrListContainer(vg);
            if (!unsafe) {
                if (fallback == null) fallback = vg;
                if (vg.getWidth() >= minW && vg.getHeight() >= minH) {
                    return vg;
                }
            }
            if (vg == root) break;
            p = vg.getParent();
            steps++;
        }
        if (fallback != null) return fallback;
        if (root instanceof ViewGroup && !(root instanceof LinearLayout) && !(root instanceof ViewAnimator)) {
            return (ViewGroup) root;
        }
        return null;
    }

    private static void alignPingView(TextView pingTv, View anchor,
                                      TextView fpsLabel, TextView cpuLabel, TextView gpuLabel) {
        if (pingTv == null || anchor == null) return;
        if (!pingTv.isAttachedToWindow() || !anchor.isAttachedToWindow()) return;
        if (!anchor.isShown()) {
            if (pingTv.getVisibility() != View.GONE) pingTv.setVisibility(View.GONE);
            return;
        }
        if (pingTv.getVisibility() != View.VISIBLE) pingTv.setVisibility(View.VISIBLE);

        android.view.ViewParent hp = pingTv.getParent();
        if (!(hp instanceof ViewGroup)) return;
        ViewGroup host = (ViewGroup) hp;

        int pw = pingTv.getWidth();
        int ph = pingTv.getHeight();
        if (pw <= 0 || ph <= 0) {
            pingTv.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            );
            pw = pingTv.getMeasuredWidth();
            ph = pingTv.getMeasuredHeight();
        }
        if (pw <= 0 || ph <= 0) return;

        int[] hostPos = new int[2];
        host.getLocationInWindow(hostPos);
        Context ctx = pingTv.getContext();

        float targetCenterWinX;
        float targetTopWinY;

        if (fpsLabel != null && fpsLabel.isShown() && fpsLabel.getWidth() > 0) {
            int[] lPos = new int[2];
            fpsLabel.getLocationInWindow(lPos);
            targetCenterWinX = lPos[0] + fpsLabel.getWidth() * 0.5f;

            // Optional exact FPS digit TextView right below "FPS"
            TextView fpsNum = scanNumericBelow(host, fpsLabel);
            if (fpsNum != null && fpsNum.getHeight() > 0) {
                int[] nPos = new int[2];
                fpsNum.getLocationInWindow(nPos);
                targetTopWinY = nPos[1] + fpsNum.getHeight() + dp(ctx, 3);
            } else {
                // Works even when Vivo renders "89" with a custom non-TextView rolling digit widget!
                targetTopWinY = lPos[1] + fpsLabel.getHeight() + dp(ctx, 32);
            }
        } else if (cpuLabel != null && gpuLabel != null && cpuLabel.isShown() && gpuLabel.isShown()) {
            int[] cPos = new int[2];
            int[] gPos = new int[2];
            cpuLabel.getLocationInWindow(cPos);
            gpuLabel.getLocationInWindow(gPos);
            float cCx = cPos[0] + cpuLabel.getWidth() * 0.5f;
            float gCx = gPos[0] + gpuLabel.getWidth() * 0.5f;
            targetCenterWinX = (cCx + gCx) * 0.5f;
            targetTopWinY = Math.max(cPos[1], gPos[1]) + dp(ctx, 52);
        } else {
            return;
        }

        // Clamp cleanly above "Game duration" row so it NEVER overlaps lower metrics
        TextView gdTv = findContainingTextLabel(host, "game duration", "游戏时长", 0);
        if (gdTv != null && gdTv.isShown() && gdTv.getHeight() > 0) {
            int[] gdPos = new int[2];
            gdTv.getLocationInWindow(gdPos);
            float maxTopY = gdPos[1] - ph - dp(ctx, 4);
            if (maxTopY > hostPos[1] && targetTopWinY > maxTopY) {
                targetTopWinY = maxTopY;
            }
        }

        float localCenterX = targetCenterWinX - hostPos[0];
        float localTopY = targetTopWinY - hostPos[1];

        pingTv.setTranslationX(localCenterX - pw * 0.5f - pingTv.getLeft());
        pingTv.setTranslationY(localTopY - pingTv.getTop());
    }

    private static TextView findExactTextLabel(View v, String exact, int depth) {
        if (v == null || depth > 30 || v.getVisibility() == View.GONE) return null;
        if (v.getTag() != null && v.getTag().equals(TAG_PING_VIEW)) return null;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && exact.equalsIgnoreCase(cs.toString().trim())) {
                return (TextView) v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextView found = findExactTextLabel(vg.getChildAt(i), exact, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findContainingTextLabel(View v, String sub1, String sub2, int depth) {
        if (v == null || depth > 16 || v.getVisibility() == View.GONE) return null;
        if (v.getTag() != null && v.getTag().equals(TAG_PING_VIEW)) return null;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String low = cs.toString().trim().toLowerCase();
                if (low.contains(sub1) || low.contains(sub2)) {
                    return (TextView) v;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextView found = findContainingTextLabel(vg.getChildAt(i), sub1, sub2, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView scanNumericBelow(ViewGroup group, TextView fpsLabel) {
        int[] lPos = new int[2];
        fpsLabel.getLocationInWindow(lPos);
        int lCx = lPos[0] + fpsLabel.getWidth() / 2;
        int lTop = lPos[1];
        int lBottom = lPos[1] + fpsLabel.getHeight();
        int maxDx = dp(fpsLabel.getContext(), 40);
        int maxDy = dp(fpsLabel.getContext(), 64);

        TextView best = null;
        int bestDist = Integer.MAX_VALUE;
        java.util.ArrayList<TextView> allTvs = new java.util.ArrayList<>(24);
        collectVisibleTextViews(group, allTvs, 0);
        for (TextView tv : allTvs) {
            if (tv == fpsLabel) continue;
            if (tv.getTag() != null && tv.getTag().equals(TAG_PING_VIEW)) continue;
            CharSequence cs = tv.getText();
            if (cs == null) continue;
            String s = cs.toString().trim();
            if (s.isEmpty() || s.length() > 3) continue;
            boolean digits = true;
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (ch < '0' || ch > '9') {
                    digits = false;
                    break;
                }
            }
            if (!digits) continue;
            int[] pos = new int[2];
            tv.getLocationInWindow(pos);
            int cx = pos[0] + tv.getWidth() / 2;
            int dx = Math.abs(cx - lCx);
            int dy = pos[1] - lBottom;
            if (dx <= maxDx && pos[1] >= lTop && dy <= maxDy) {
                int dist = dx + Math.max(0, dy);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = tv;
                }
            }
        }
        return best;
    }

    private static void collectVisibleTextViews(View v, java.util.List<TextView> out, int depth) {
        if (v == null || depth > 12 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            out.add((TextView) v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectVisibleTextViews(vg.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static void applyPingTextAndColor(TextView tv, int ms) {
        if (tv == null) return;
        String text = ms >= 0 ? (ms + " ms") : "-- ms";
        int color;
        if (ms < 0) {
            color = 0xFFAAAAB4; // Soft silver gray while probing
        } else if (ms <= 80) {
            color = 0xFF38E878; // Neon emerald green (matches PUBG Asia green <=80ms)
        } else if (ms <= 120) {
            color = 0xFFF0F5FF; // Crisp flagship ice-white
        } else {
            color = 0xFFFF2E3B; // Flagship crimson red
        }
        if (!text.equals(tv.getText().toString())) {
            tv.setText(text);
        }
        tv.setTextColor(color);
    }

    private static void kickPingLoop() {
        if (!PING_LOOP_RUNNING.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    TextView tv = sActivePingView.get();
                    View anchor = sActiveAnchorView.get();
                    if (tv == null || anchor == null
                            || !tv.isAttachedToWindow() || !anchor.isAttachedToWindow()
                            || !anchor.isShown()) {
                        break;
                    }
                    final int ms = measureRealLatencyMs();
                    sLastPingMs = ms;
                    final TextView target = sActivePingView.get();
                    final View curAnchor = sActiveAnchorView.get();
                    if (target == null || curAnchor == null
                            || !target.isAttachedToWindow() || !curAnchor.isAttachedToWindow()
                            || !curAnchor.isShown()) {
                        break;
                    }
                    MAIN_HANDLER.post(() -> {
                        if (target.isAttachedToWindow() && curAnchor.isAttachedToWindow() && curAnchor.isShown()) {
                            applyPingTextAndColor(target, ms);
                        }
                    });
                    Thread.sleep(1500L);
                }
            } catch (Throwable ignored) {
            } finally {
                sPingWindowCount = 0;
                sPingWindowPos = 0;
                PING_LOOP_RUNNING.set(false);
            }
        }, "ugm-live-ping");
        t.setDaemon(true);
        t.start();
    }

    private static int pushAndMedianPing(int sampleMs) {
        if (sampleMs < 0) return -1;
        sPingWindow[sPingWindowPos] = sampleMs;
        sPingWindowPos = (sPingWindowPos + 1) % 3;
        if (sPingWindowCount < 3) sPingWindowCount++;
        if (sPingWindowCount == 1) return sampleMs;
        if (sPingWindowCount == 2) {
            return (sPingWindow[0] + sPingWindow[1]) / 2;
        }
        int a = sPingWindow[0];
        int b = sPingWindow[1];
        int c = sPingWindow[2];
        if (a > b) { int t = a; a = b; b = t; }
        if (b > c) { int t = b; b = c; c = t; }
        if (a > b) { int t = a; a = b; b = t; }
        return b;
    }

    /**
     * Measures accurate Singapore gaming route RTT (ms):
     * 1. Primary: sgp-ping.vultr.com:80 (dedicated SG ping node, ~58-65ms, ~1ms jitter)
     * 2. Fallback 1: dynamodb.ap-southeast-1.amazonaws.com:443 (AWS SG, ~74ms, ~1ms jitter)
     * 3. Fallback 2: 8.8.8.8:53 (Google DNS stable fallback)
     * Uses a 2-probe burst min(p1, p2) to eliminate Android Wi-Fi Power-Save wakeup spikes
     * (+40-50ms) and a 3-sample median filter for rock-solid PUBG-matched stability.
     */
    private static int measureRealLatencyMs() {
        int raw = probeBurstMin(resolveVultrSg(), 80, 1000);
        if (raw < 0) {
            raw = probeBurstMin(resolveAwsSg(), 443, 1000);
        }
        if (raw < 0) {
            raw = tcpConnectRttMs("8.8.8.8", 53, 900);
        }
        if (raw < 0) {
            if (!sLoggedPingNetErr) {
                sLoggedPingNetErr = true;
                HookResolver.log("Live ping probe unreachable (check GameCube network access).");
            }
            return -1;
        }
        return pushAndMedianPing(raw);
    }

    private static InetAddress resolveVultrSg() {
        try {
            long now = SystemClock.elapsedRealtime();
            InetAddress cur = sCachedVultrSg;
            if (cur == null || (now - sCachedVultrTs) > 600_000L) {
                cur = InetAddress.getByName("sgp-ping.vultr.com");
                sCachedVultrSg = cur;
                sCachedVultrTs = now;
            }
            return cur;
        } catch (Throwable ignored) {
            return sCachedVultrSg;
        }
    }

    private static InetAddress resolveAwsSg() {
        try {
            long now = SystemClock.elapsedRealtime();
            InetAddress cur = sCachedAwsSg;
            if (cur == null || (now - sCachedAwsTs) > 600_000L) {
                cur = InetAddress.getByName("dynamodb.ap-southeast-1.amazonaws.com");
                sCachedAwsSg = cur;
                sCachedAwsTs = now;
            }
            return cur;
        } catch (Throwable ignored) {
            return sCachedAwsSg;
        }
    }

    /**
     * Fires 2 quick TCP SYN->SYN-ACK probes (60ms apart). If Wi-Fi was in PSM sleep on probe 1,
     * probe 2 runs while the radio is fully awake and returns true network RTT.
     */
    private static int probeBurstMin(InetAddress addr, int port, int timeoutMs) {
        if (addr == null) return -1;
        int p1 = tcpConnectRttMs(addr, port, timeoutMs);
        if (p1 < 0) return -1;
        try {
            Thread.sleep(60L);
        } catch (InterruptedException ignored) {
            return p1;
        }
        int p2 = tcpConnectRttMs(addr, port, timeoutMs);
        if (p2 < 0) return p1;
        return Math.min(p1, p2);
    }

    private static int tcpConnectRttMs(InetAddress addr, int port, int timeoutMs) {
        if (addr == null) return -1;
        InetSocketAddress dst = new InetSocketAddress(addr, port);
        try (Socket s = new Socket()) {
            s.setTcpNoDelay(true);
            long start = SystemClock.elapsedRealtime();
            s.connect(dst, timeoutMs);
            return (int) Math.max(1L, SystemClock.elapsedRealtime() - start);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static int tcpConnectRttMs(String host, int port, int timeoutMs) {
        try {
            InetAddress addr = InetAddress.getByName(host);
            return tcpConnectRttMs(addr, port, timeoutMs);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void kickAssetRelease(final Context ctx) {
        if (sExtracting || altDir(ctx) != null) return;
        sExtracting = true;
        new Thread(() -> {
            try {
                if (extractKplAssets(new File(TMP_KPL_DIR))) {
                    HookResolver.log("Extracted bundled KPL skin to " + TMP_KPL_DIR);
                } else if (ctx != null) {
                    File local = new File(ctx.getFilesDir(), "kpl_skin_red");
                    if (extractKplAssets(local)) {
                        HookResolver.log("Extracted bundled KPL skin to " + local.getAbsolutePath());
                    }
                }
            } finally {
                sExtracting = false;
            }
        }, "ugm-kpl-extract").start();
    }

    private static boolean extractKplAssets(File destDir) {
        File apk = moduleApk();
        if (apk == null || !apk.isFile() || destDir == null) return false;
        try (ZipFile zf = new ZipFile(apk)) {
            destDir.mkdirs();
            destDir.setReadable(true, false);
            destDir.setExecutable(true, false);

            byte[] buf = new byte[8192];
            int count = 0;
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry ze = entries.nextElement();
                String name = ze.getName();
                if (!name.startsWith("assets/kpl_skin/") || ze.isDirectory()) continue;
                File out = new File(destDir, name.substring("assets/kpl_skin/".length()));
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                    parent.setReadable(true, false);
                    parent.setExecutable(true, false);
                }
                try (InputStream in = zf.getInputStream(ze);
                     FileOutputStream fos = new FileOutputStream(out)) {
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
                out.setReadable(true, false);
                count++;
            }
            if (count > 0) {
                File marker = new File(destDir, SKIN_MARKER);
                try (FileOutputStream mf = new FileOutputStream(marker)) {
                    mf.write('1');
                }
                marker.setReadable(true, false);
            }
            return count > 0 && dirReady(destDir);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static File moduleApk() {
        try {
            CodeSource cs = UltraGameModeEntry.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                return new File(cs.getLocation().toURI());
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
