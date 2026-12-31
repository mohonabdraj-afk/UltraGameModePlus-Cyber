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
import android.widget.HorizontalScrollView;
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
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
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
        HookResolver.log("MonsterKplToolsHook v10.6 Pure Red (No-Fan) active.");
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
        for (String m : new String[]{"i1", "j1", "k1", "A1", "p1", "L1", "y0", "Q0", "g1",
                "X1", "P1", "M1", "J0", "i2", "F0", "m1", "Q1", "q0", "w1", "x1"}) {
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", m, MonsterKplToolsHook::toolsOn);
        }
        for (String m : new String[]{"W0", "G0", "t1", "Y1", "Z1", "B1", "C1", "D0"}) {
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", m, MonsterKplToolsHook::toolsOn, Context.class);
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
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "Z0", MonsterKplToolsHook::toolsOn, String.class);
        for (String m : new String[]{"t0", "a1", "b1", "d1", "e1"}) {
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", m, MonsterKplToolsHook::toolsOn, Context.class);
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

    private static Boolean classifyFunction(String fn) {
        if (fn == null) return null;
        String up = fn.toUpperCase();
        if (up.contains("BLACK_LIST") || up.contains("BLACK_IRIS") || up.contains("HIGH_FPS_LIMIT")
                || up.contains("COOLING_FAN") || up.contains("COOLINGFAN") || up.contains("AIR_COOL")
                || up.contains("COOLER") || up.contains("BACK_CLIP") || up.contains("BACKCLIP")
                || up.contains("FAN_") || up.contains("_FAN") || up.equals("FAN")
                || up.contains("TURBINE") || up.contains("BLOWER") || up.contains("WIND")
                || up.contains("HEAT_DISSIP") || up.contains("AIR_DUCT") || up.contains("ACTIVE_COOL")) {
            return Boolean.FALSE;
        }
        if (up.contains("RAY_TRAC") || up.contains("XPQ") || up.contains("LIGHT_TRACK")) {
            return UltraConf.getBool("persist.ugm.native_rt_only", false);
        }
        if (PASS_THROUGH_FUNCS.contains(fn) || PASS_THROUGH_FUNCS.contains(up)) {
            return null;
        }
        return Boolean.TRUE;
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

    private static final int TAG_FAN_HIDDEN = 0x55474D46; // "UGMF"
    private static final Set<View> HIDDEN_FAN_VIEWS = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>())
    );

    private static void attachFlagshipRedAndFanGuard(final View root) {
        if (root == null) return;
        applyPureRedEffect(root);
        hideOnlyCoolingFanCard(root);

        final Runnable scanTask = () -> {
            applyPureRedEffect(root);
            hideOnlyCoolingFanCard(root);
        };
        root.post(scanTask);
        root.postDelayed(scanTask, 150L);
        root.postDelayed(scanTask, 450L);

        if (Boolean.TRUE.equals(root.getTag(TAG_RED_THEME_HOOKED))) return;
        root.setTag(TAG_RED_THEME_HOOKED, Boolean.TRUE);

        // Trailing-edge debounced layout scanner (NEVER drops the final layout after slide-in/tab-switch!)
        final boolean[] scanScheduled = new boolean[]{false};
        final Runnable debouncedScan = new Runnable() {
            @Override
            public void run() {
                scanScheduled[0] = false;
                applyPureRedEffect(root);
                hideOnlyCoolingFanCard(root);
            }
        };

        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    enforceHiddenFanViews();
                    if (!scanScheduled[0]) {
                        scanScheduled[0] = true;
                        root.postDelayed(debouncedScan, 60L);
                    }
                }
            });
            // PreDraw O(1) lock: if GameCube flips a hidden fan card back to VISIBLE on a 1s telemetry tick,
            // snap it right back to GONE before a single frame renders!
            root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    enforceHiddenFanViews();
                    return true;
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void enforceHiddenFanViews() {
        try {
            synchronized (HIDDEN_FAN_VIEWS) {
                for (View v : HIDDEN_FAN_VIEWS) {
                    if (v != null && v.getVisibility() != View.GONE) {
                        v.setVisibility(View.GONE);
                    }
                }
            }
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

    /**
     * Surgical Cooling Fan card removal (v10.6):
     * 1. Scans up to depth 36 across the entire GameBar tree for cooling-fan class names,
     *    resource IDs, or exact "Cooling fan settings" / "Fan turns on/off" TextViews.
     * 2. Walks up ONLY while the container has ZERO protected Performance Panel content
     *    (never hides ModeShiftBar, gauges, Touch Sampling, Q-Chip, or ScrollView/RecyclerView).
     * 3. If Vivo placed fan rows directly inside a shared container, also hides the companion
     *    fan controls (turbine, Quiet/Smart/Fast slider, Off/On switch) inside that container
     *    while leaving every non-fan item 100% untouched.
     * 4. Locks every hidden fan view so telemetry refreshes can never make it reappear.
     */
    private static void hideOnlyCoolingFanCard(View root) {
        if (root == null) return;
        try {
            java.util.ArrayList<View> fanAnchors = new java.util.ArrayList<>(8);
            findCoolingFanAnchors(root, fanAnchors, 0);
            if (fanAnchors.isEmpty()) return;

            for (View anchor : fanAnchors) {
                View target = resolveExactFanCard(root, anchor);
                if (target != null && target != root && !containsProtectedPanelContent(target, 0)) {
                    hideFanViewPermanently(target);
                    hideAdjacentDividerAbove(target);
                }
            }

            // Second pass: if any companion fan controls (turbine / Quiet-Smart-Fast / Off-On) sit as
            // direct siblings in the same container (because the parent also holds ModeShiftBar),
            // hide ONLY those fan companion leaves without touching protected items.
            java.util.ArrayList<View> companions = new java.util.ArrayList<>(8);
            findFanCompanionViews(root, companions, 0);
            for (View comp : companions) {
                View target = resolveExactFanCard(root, comp);
                if (target != null && target != root && !containsProtectedPanelContent(target, 0)) {
                    hideFanViewPermanently(target);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void hideFanViewPermanently(View v) {
        if (v == null) return;
        boolean firstTime = !Boolean.TRUE.equals(v.getTag(TAG_FAN_HIDDEN));
        v.setTag(TAG_FAN_HIDDEN, Boolean.TRUE);
        HIDDEN_FAN_VIEWS.add(v);
        if (v.getVisibility() != View.GONE) {
            v.setVisibility(View.GONE);
        }
        v.setAlpha(0f);
        try {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null && lp.height != 0) {
                lp.height = 0;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    mlp.topMargin = 0;
                    mlp.bottomMargin = 0;
                }
                v.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {}
        if (firstTime) {
            HookResolver.log("Hid cooling fan view: " + v.getClass().getSimpleName());
        }
    }

    private static void hideAdjacentDividerAbove(View target) {
        try {
            android.view.ViewParent p = target.getParent();
            if (!(p instanceof ViewGroup)) return;
            ViewGroup vg = (ViewGroup) p;
            int idx = vg.indexOfChild(target);
            if (idx <= 0) return;
            View prev = vg.getChildAt(idx - 1);
            if (prev == null || prev instanceof ViewGroup || prev instanceof TextView) return;
            int h = prev.getHeight();
            ViewGroup.LayoutParams lp = prev.getLayoutParams();
            int lph = lp != null ? lp.height : -1;
            if ((h > 0 && h <= 8) || (lph > 0 && lph <= 8)) {
                hideFanViewPermanently(prev);
            }
        } catch (Throwable ignored) {}
    }

    private static void findCoolingFanAnchors(View v, java.util.List<View> out, int depth) {
        if (v == null || depth > 36) return;
        if (v.getVisibility() == View.GONE && Boolean.TRUE.equals(v.getTag(TAG_FAN_HIDDEN))) return;

        if (isExplicitFanClassOrId(v)) {
            out.add(v);
            return;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String t = cs.toString().toLowerCase();
                if (t.contains("cooling fan") || t.contains("fan turns on/off")
                        || t.contains("auto control on. fan") || t.contains("auto control off. fan")
                        || t.contains("散热风扇") || t.contains("风冷散热") || t.contains("散热器设置")) {
                    out.add(v);
                    return;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                findCoolingFanAnchors(vg.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static void findFanCompanionViews(View v, java.util.List<View> out, int depth) {
        if (v == null || depth > 36) return;
        if (v.getVisibility() == View.GONE) return;

        if (isExplicitFanClassOrId(v)) {
            out.add(v);
            return;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String t = cs.toString().trim().toLowerCase();
                if ("quiet".equals(t) || "smart".equals(t) || "fast".equals(t)
                        || "静音".equals(t) || "智能".equals(t) || "极速".equals(t)
                        || t.contains("fan turns on/off") || t.contains("auto control")) {
                    out.add(v);
                    return;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                findFanCompanionViews(vg.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static boolean isExplicitFanClassOrId(View v) {
        String cn = v.getClass().getName().toLowerCase();
        if (cn.contains("coolingfan") || cn.contains("cooling_fan")
                || cn.contains("fancontrol") || cn.contains("fansetting")
                || cn.contains("fancard") || cn.contains("fanview")
                || cn.contains("gamefan") || cn.contains("turbine")
                || cn.contains("coolerview") || cn.contains("coolersetting")) {
            return true;
        }
        try {
            int id = v.getId();
            if (id != View.NO_ID && v.getResources() != null) {
                String entry = v.getResources().getResourceEntryName(id).toLowerCase();
                if (entry.contains("cooling_fan") || entry.contains("coolingfan")
                        || entry.contains("fan_setting") || entry.contains("fan_card")
                        || entry.contains("fan_layout") || entry.contains("fan_container")
                        || entry.contains("fan_panel") || entry.contains("fan_root")
                        || entry.contains("fan_view") || entry.contains("fan_switch")
                        || entry.contains("fan_slider") || entry.contains("fan_blade")
                        || entry.contains("fan_turbine") || entry.contains("fan_gear")
                        || entry.contains("fan_mode") || entry.contains("fan_auto")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static View resolveExactFanCard(View root, View leaf) {
        View cur = leaf;
        for (int step = 0; step < 10; step++) {
            if (cur == null || cur == root) break;
            android.view.ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) break;
            ViewGroup parent = (ViewGroup) p;
            if (parent == root) break;
            if (isScrollOrListContainer(parent)) break;
            if (containsProtectedPanelContent(parent, 0)) break;
            cur = parent;
        }
        return cur;
    }

    private static boolean isScrollOrListContainer(View v) {
        if (v instanceof ScrollView || v instanceof HorizontalScrollView) return true;
        String cn = v.getClass().getName().toLowerCase();
        return cn.contains("scrollview") || cn.contains("recyclerview") || cn.contains("viewpager") || cn.contains("listview");
    }

    private static boolean containsProtectedPanelContent(View v, int depth) {
        if (v == null || depth > 24) return false;
        String cn = v.getClass().getName().toLowerCase();
        if (cn.contains("modeshift") || cn.contains("samplingrate") || cn.contains("qchip") || cn.contains("qsuper")
                || cn.contains("gpupanel") || cn.contains("dock")) {
            return true;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String t = cs.toString().toLowerCase();
                if (t.contains("battery saver") || t.contains("balanced") || t.contains("monster")
                        || t.contains("game duration") || t.contains("battery remaining")
                        || t.contains("performance panel") || t.contains("game tools")
                        || t.contains("touch sampling") || t.contains("touch response") || t.contains("sensitivity")
                        || t.contains("frame interpolation") || t.contains("super resolution")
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
