/*
 * Ultra Game Mode+ Ultimate — Unified Q-Chip Visual Engine Hook
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.hooks;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;

import com.ultragamemode.plus.DeviceCapabilities;
import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.StrVault;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.libxposed.api.XposedModule;

/**
 * Unified Q-Chip Visual Engine Hook (v8.0):
 *  - 144FPS / 120FPS / 90FPS Hardware/Software MEMC Frame Interpolation (in-memory profiles)
 *  - 1.5K Super Resolution (All Modes, in-memory zc.f injection + VSR whitelist)
 *  - VAA Hardware Anti-Flicker + Zero MEMC/VSR Mutual Exclusion
 *  - Ray Tracing FIXED: Fake color-washing Q2 LightRecon display matrix REMOVED completely!
 *    Optional native-only XPQ toggle strictly limited to genuine RT-capable games.
 *  - Strictly syncs ONLY apps selected in OriginOS Ultra Game Mode (supportGamesTable).
 */
public final class QChipDisplayHook {
    public static final String SELECTED_GAMES_FILENAME = "ultra_selected_games.txt";

    // Genuine Vivo native XPQ ray-tracing capable packages (never inject non-RT games into xpq!)
    private static final Set<String> NATIVE_XPQ_SAFE_GAMES = new HashSet<>(Arrays.asList(
            "com.tencent.tmgp.codev",
            "com.hypergryph.endfield",
            "com.miHoYo.Yuanshen",
            "com.miHoYo.ys.bilibili",
            "com.miHoYo.yuanshencb",
            "com.miHoYo.GenshinImpact",
            "com.tencent.mf.uam",
            "com.proximabeta.mf.uamo",
            "com.tencent.tmgp.dfm",
            "com.garena.game.df",
            "com.proxima.dfm",
            "com.netease.l22",
            "com.netease.l22.vivo",
            "com.netease.nsh",
            "com.netease.nsh.vivo",
            "com.kurogame.mingchao",
            "com.kurogame.wutheringwaves.global"
    ));

    private static volatile long sLastSyncMs = 0L;
    private static volatile boolean sConfSubscribed = false;

    private QChipDisplayHook() {}

    private static boolean bypassOn() {
        return UltraConf.getBool("persist.ugm.compat_bypass", false);
    }

    private static boolean memcOn() {
        return DeviceCapabilities.detect(null).canUseMemc(bypassOn())
                && UltraConf.getBool("persist.ugm.memc_enable", true);
    }

    private static int memcTargetFps() {
        int fps = UltraConf.getInt("persist.ugm.memc_target_fps", 144, 90, 144);
        if (fps <= 90) return 90;
        if (fps <= 120) return 120;
        return 144;
    }

    private static int memcSrcFpsFor(int target) {
        if (target >= 144) return 48;
        if (target >= 120) return 60;
        return 45;
    }

    private static boolean srOn() {
        return DeviceCapabilities.detect(null).canUseSuperRes(bypassOn())
                && UltraConf.getBool("persist.ugm.sr_enable", true);
    }

    private static boolean vaaOn() {
        return DeviceCapabilities.detect(null).canUseVaa(bypassOn())
                && UltraConf.getBool("persist.ugm.vaa_enable", true);
    }

    private static boolean nativeRtOnlyOn() {
        return DeviceCapabilities.detect(null).canUseNativeRt(bypassOn())
                && UltraConf.getBool("persist.ugm.native_rt_only", false);
    }

    private static Class<?> findClassWithCtor(ClassLoader cl, Class<?>[] params, String... names) {
        for (String name : names) {
            Class<?> cls = HookResolver.findClass(cl, name);
            if (cls == null) continue;
            try {
                cls.getConstructor(params);
                return cls;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Class<?> resolveMemcConfigClass(ClassLoader cl) {
        try {
            Class<?> qsfv = HookResolver.findClass(cl,
                    "com.vivo.gameassistant.homegui.sideslide.panels.qchip.QSuperFrameView");
            if (qsfv != null) {
                for (java.lang.reflect.Field f : qsfv.getDeclaredFields()) {
                    Class<?> t = f.getType();
                    if (t.isPrimitive() || t.getName().startsWith("android.") || t.getName().startsWith("java.")) continue;
                    java.lang.reflect.Method me = HookResolver.findDeclaredMethod(t, "e");
                    java.lang.reflect.Method mj = HookResolver.findDeclaredMethod(t, "j");
                    if (me != null && me.getReturnType() == int.class
                            && mj != null && mj.getReturnType() == boolean.class) {
                        return t;
                    }
                }
            }
        } catch (Throwable ignored) {}
        for (String name : new String[]{"xc.b", "cd.b"}) {
            Class<?> cls = HookResolver.findClass(cl, name);
            if (cls != null) {
                java.lang.reflect.Method me = HookResolver.findDeclaredMethod(cls, "e");
                java.lang.reflect.Method mj = HookResolver.findDeclaredMethod(cls, "j");
                if (me != null && me.getReturnType() == int.class
                        && mj != null && mj.getReturnType() == boolean.class) {
                    return cls;
                }
            }
        }
        return null;
    }

    private static List<String> resolveMemcHelperPrefixes(ClassLoader cl) {
        LinkedHashSet<String> prefixes = new LinkedHashSet<>();
        try {
            Class<?> qsfv = HookResolver.findClass(cl,
                    "com.vivo.gameassistant.homegui.sideslide.panels.qchip.QSuperFrameView");
            if (qsfv != null) {
                for (java.lang.reflect.Field f : qsfv.getDeclaredFields()) {
                    Class<?> t = f.getType();
                    if (t.isPrimitive() || t.getName().startsWith("android.") || t.getName().startsWith("java.")) continue;
                    java.lang.reflect.Method me = HookResolver.findDeclaredMethod(t, "e", String.class);
                    if (me != null && me.getReturnType() != void.class && !me.getReturnType().isPrimitive()) {
                        int dot = t.getName().lastIndexOf('.');
                        if (dot > 0) prefixes.add(t.getName().substring(0, dot));
                    }
                }
            }
        } catch (Throwable ignored) {}
        prefixes.add("jf");
        prefixes.add("of");
        return new ArrayList<>(prefixes);
    }

    private static Object synthesizeMemcConfig(Class<?> cfgCls, String pkg) {
        if (cfgCls == null) return null;
        try {
            Object obj = HookResolver.newInstance(cfgCls, new Class<?>[0]);
            if (obj != null) {
                HookResolver.setIntField(obj, 1, "h");
                HookResolver.setBoolField(obj, false, "i");
                HookResolver.call(obj, "m", new Class<?>[]{int.class}, 1);
                HookResolver.call(obj, "q", new Class<?>[]{boolean.class}, Boolean.FALSE);
                if (!TextUtils.isEmpty(pkg)) {
                    HookResolver.setField(obj, pkg, "b");
                    HookResolver.setField(obj, pkg, "c");
                }
                return obj;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Class<?> resolveSuperResEntryClass(ClassLoader cl) {
        try {
            Class<?> srACls = HookResolver.findClass(cl, "com.vivo.gameassistant.superresolution.a");
            if (srACls != null) {
                for (java.lang.reflect.Method m : srACls.getDeclaredMethods()) {
                    if ("r".equals(m.getName()) && m.getParameterCount() == 1) {
                        Class<?> pt = m.getParameterTypes()[0];
                        if (!pt.isPrimitive() && !pt.getName().startsWith("java.")) return pt;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return findClassWithCtor(cl, new Class<?>[]{
                String.class, String.class, String.class,
                int.class, int.class, int.class, int.class, int.class,
                double.class, double.class, double.class, double.class,
                int.class, int.class, int.class, int.class,
                String.class, String.class, int.class, String.class, int.class
        }, "uc.e", "zc.e");
    }

    private static Class<?> resolveSuperResHolderClass(ClassLoader cl) {
        Class<?> entryCls = resolveSuperResEntryClass(cl);
        if (entryCls != null) {
            int dot = entryCls.getName().lastIndexOf('.');
            if (dot > 0) {
                Class<?> holder = HookResolver.findClass(cl, entryCls.getName().substring(0, dot) + ".f");
                if (holder != null && HookResolver.getStaticField(holder, "a") instanceof List) {
                    return holder;
                }
            }
        }
        for (String name : new String[]{"uc.f", "zc.f"}) {
            Class<?> holder = HookResolver.findClass(cl, name);
            if (holder != null && HookResolver.getStaticField(holder, "a") instanceof List) {
                return holder;
            }
        }
        return null;
    }

    private static Object buildFrameProfile(ClassLoader cl, String pkg) {
        try {
            String safePkg = TextUtils.isEmpty(pkg) ? "default" : pkg;
            int target = memcTargetFps();
            int src = memcSrcFpsFor(target);

            Class<?> itemCls = findClassWithCtor(cl, new Class<?>[]{int.class, int.class, int.class}, "tb.b", "yb.b");
            Class<?> entityCls = HookResolver.findClass(cl, "com.vivo.common.frameintersupportlist.entity.b");
            if (itemCls == null || entityCls == null) return null;

            Constructor<?> itemCtor = itemCls.getConstructor(int.class, int.class, int.class);
            List<Object> highList = new ArrayList<>();
            highList.add(itemCtor.newInstance(60, src, target));
            highList.add(itemCtor.newInstance(90, Math.min(72, target / 2), target));
            highList.add(itemCtor.newInstance(120, Math.min(72, target / 2), target));

            List<Object> powerList = new ArrayList<>();
            powerList.add(itemCtor.newInstance(60, 45, 90));
            powerList.add(itemCtor.newInstance(90, 60, 120));
            powerList.add(itemCtor.newInstance(120, 60, 120));

            Constructor<?> entCtor = entityCls.getConstructor(
                    String.class, String.class, String.class, int.class, boolean.class,
                    List.class, List.class, Map.class, double.class, double.class,
                    int.class, int.class, String.class, int.class, int.class, int.class, String.class);
            return entCtor.newInstance(
                    safePkg, safePkg, "vivo", 1, false,
                    highList, powerList, new HashMap<>(), 85.0d, 75.0d,
                    0, 0, "", target, src, target, "fixed"
            );
        } catch (Throwable t) {
            HookResolver.warn("MEMC profile synth skip", t);
            return null;
        }
    }

    private static Object buildSuperResEntry(ClassLoader cl, String pkg) {
        try {
            Class<?> entryCls = resolveSuperResEntryClass(cl);
            if (entryCls == null) return null;
            Constructor<?> c = entryCls.getConstructor(
                    String.class, String.class, String.class,
                    int.class, int.class, int.class, int.class, int.class,
                    double.class, double.class, double.class, double.class,
                    int.class, int.class, int.class, int.class,
                    String.class, String.class, int.class, String.class, int.class);
            return c.newInstance(
                    pkg, pkg, "#", 2, 72, 144, 72, 144,
                    85.0d, 75.0d, 85.0d, 75.0d,
                    1, 48, 144, 0, "1.5K", "", 0, "", 144
            );
        } catch (Throwable t) {
            HookResolver.warn("SR entry synth skip", t);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Object ensureSuperResEntry(ClassLoader cl, String pkg) {
        if (TextUtils.isEmpty(pkg)) return null;
        try {
            Class<?> holderCls = resolveSuperResHolderClass(cl);
            if (holderCls == null) return null;
            Object raw = HookResolver.getStaticField(holderCls, "a");
            if (!(raw instanceof List)) return null;
            List<Object> list = (List<Object>) raw;
            for (Object item : list) {
                if (item != null && pkg.equals(HookResolver.callNoArg(item, "s"))) {
                    if (HookResolver.getIntField(item, 0, "e") < 2) {
                        HookResolver.setIntField(item, 2, "e");
                    }
                    HookResolver.setIntField(item, 0, "q");
                    HookResolver.setIntField(item, 0, "t");
                    if (HookResolver.getIntField(item, 0, "f") <= 0) {
                        HookResolver.setIntField(item, 72, "f");
                    }
                    if (HookResolver.getIntField(item, 0, "g") <= 0) {
                        HookResolver.setIntField(item, 144, "g");
                    }
                    Object label = HookResolver.getField(item, "r");
                    if (!(label instanceof String) || ((String) label).isEmpty()) {
                        HookResolver.setField(item, "1.5K", "r");
                    }
                    return item;
                }
            }
            Object built = buildSuperResEntry(cl, pkg);
            if (built != null) list.add(built);
            return built;
        } catch (Throwable t) {
            HookResolver.warn("ensureSuperResEntry skip", t);
            return null;
        }
    }

    public static void syncSelectedGamesAsync(final Context ctx, final ClassLoader cl, boolean force) {
        if (ctx == null || IntegrityGuard.isTampered(ctx)) return;
        long now = System.currentTimeMillis();
        if (!force && (now - sLastSyncMs) < 12000L) return;
        sLastSyncMs = now;
        final Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        new Thread(() -> {
            try {
                ContentResolver cr = appCtx.getContentResolver();
                // Clear MEMC + SR / XPQ mutual exclusion so all Q-Chip panels work seamlessly
                HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_MEMC_VSR_MUTEX), "");
                HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_XPQ_CONFLICT), "");

                List<String> selected = HookResolver.readSelectedUltraGames(appCtx);
                if (selected.isEmpty()) return;

                StringBuilder sb = new StringBuilder();
                boolean doVaa = vaaOn();
                boolean doSr = srOn();
                boolean doRt = nativeRtOnlyOn();
                String wlVaa = StrVault.s(StrVault.SET_VAA_WHITELIST);
                String wlVsr = StrVault.s(StrVault.SET_VSR_WHITELIST);
                String wlXpq = StrVault.s(StrVault.SET_XPQ_WHITELIST);
                String xpqValKey = StrVault.s(StrVault.SET_XPQ_VAL_GC);

                if (!doRt) {
                    HookResolver.putGlobalIfChanged(cr, wlXpq, "");
                    Settings.Global.putInt(cr, xpqValKey, 0);
                    updateT0Cache(cl, "", "");
                }
                for (String pkg : selected) {
                    if (doVaa) HookResolver.ensureGlobalListContains(cr, wlVaa, pkg);
                    if (doSr) HookResolver.ensureGlobalListContains(cr, wlVsr, pkg);
                    if (doRt && NATIVE_XPQ_SAFE_GAMES.contains(pkg)) {
                        HookResolver.ensureGlobalListContains(cr, wlXpq, pkg);
                    }
                    sb.append(pkg).append('\n');
                }
                if (doRt) {
                    String xpqNow = Settings.Global.getString(cr, wlXpq);
                    updateT0Cache(cl, xpqNow != null ? xpqNow : "", "");
                }
                HookResolver.writeBridgeFile(appCtx, SELECTED_GAMES_FILENAME, sb.toString());
                HookResolver.log("Synced " + selected.size() + " Ultra Game Mode selected apps (VAA=" + doVaa + ", VSR=" + doSr + ", XPQ=" + doRt + ").");

                // Pre-sync Adreno GPU binary profiles for all Ultra Game Mode games so Frame 0 picks them up!
                if (cl != null) {
                    AdrenoGpuHook.preSyncSelectedGames(cl, appCtx, selected);
                }
            } catch (Throwable t) {
                HookResolver.warn("syncSelectedGamesAsync err", t);
            }
        }, "ugm-wl-sync").start();
    }

    private static void updateT0Cache(ClassLoader cl, String xpqList, String conflictList) {
        if (cl == null) return;
        try {
            Class<?> t0Cls = HookResolver.findClass(cl, "com.vivo.common.utils.t0");
            if (t0Cls == null) return;
            Object t0 = null;
            java.lang.reflect.Method me = HookResolver.findDeclaredMethod(t0Cls, "e");
            if (me != null && me.getReturnType() == t0Cls) {
                t0 = HookResolver.callStaticNoArg(t0Cls, "e");
            }
            if (t0 == null) {
                java.lang.reflect.Method md = HookResolver.findDeclaredMethod(t0Cls, "d");
                if (md != null && md.getReturnType() == t0Cls) {
                    t0 = HookResolver.callStaticNoArg(t0Cls, "d");
                }
            }
            if (t0 != null) {
                if (xpqList != null) HookResolver.setField(t0, xpqList, "a");
                if (conflictList != null) HookResolver.setField(t0, conflictList, "b");
            }
        } catch (Throwable ignored) {}
    }

    public static void hookGameCube(XposedModule mod, ClassLoader cl) {
        hookMemcGameCube(mod, cl);
        hookSuperResAndVaaGameCube(mod, cl);
        hookCleanRayTracingGuard(mod, cl);
        hookGameLifecycleSync(mod, cl);
        if (!sConfSubscribed) {
            sConfSubscribed = true;
            UltraConf.subscribe(k -> {
                if (k != null && (k.endsWith("native_rt_only") || k.endsWith("sr_enable")
                        || k.endsWith("vaa_enable") || k.endsWith("compat_bypass"))) {
                    Context c = HookResolver.resolveAssistantCtx(cl, null);
                    if (c != null) syncSelectedGamesAsync(c, cl, true);
                }
            });
        }
        HookResolver.log("QChipDisplayHook active.");
    }

    private static void hookMemcGameCube(XposedModule mod, ClassLoader cl) {
        // Core Q-Chip / MEMC support gates
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "o1", QChipDisplayHook::memcOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "R0", QChipDisplayHook::memcOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "S0", QChipDisplayHook::memcOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "v0", QChipDisplayHook::memcOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "w0", QChipDisplayHook::memcOn, String.class);

        final Class<?> memcCfgCls = resolveMemcConfigClass(cl);
        final List<String> memcPrefixes = resolveMemcHelperPrefixes(cl);
        final Class<?> stateCls = HookResolver.findClass(cl,
                "com.vivo.gameassistant.frameinterpolation.FrameInterpolationState");
        final Class<?> entityCls = HookResolver.findClass(cl,
                "com.vivo.common.frameintersupportlist.entity.b");

        final io.github.libxposed.api.XposedInterface.Hooker synthCfgHook = chain -> {
            Object res = chain.proceed();
            if (res != null || !memcOn()) return res;
            String pkg = chain.getArg(0) instanceof String ? (String) chain.getArg(0) : "";
            Class<?> targetCfg = memcCfgCls;
            if (targetCfg == null && chain.getExecutable() instanceof java.lang.reflect.Method) {
                Class<?> rt = ((java.lang.reflect.Method) chain.getExecutable()).getReturnType();
                if (!rt.isPrimitive() && rt != Object.class && rt != Void.TYPE) targetCfg = rt;
            }
            Object built = synthesizeMemcConfig(targetCfg, pkg);
            return built != null ? built : res;
        };

        for (String prefix : memcPrefixes) {
            Class<?> kCls = HookResolver.findClass(cl, prefix + ".k");
            if (kCls != null) {
                for (String mName : new String[]{"b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l"}) {
                    java.lang.reflect.Method m = HookResolver.findDeclaredMethod(kCls, mName, String.class);
                    if (m != null && m.getReturnType() == boolean.class) {
                        HookResolver.hookReturnTrue(mod, cl, prefix + ".k", mName, QChipDisplayHook::memcOn, String.class);
                    }
                }
            }

            // Synthesize xc.b / cd.b config object if null across all strategy delegates (jf.i/j/h/d, of.i/j/h/d)
            for (String suffix : new String[]{".i", ".j"}) {
                String helperCls = prefix + suffix;
                Class<?> hCls = HookResolver.findClass(cl, helperCls);
                if (hCls == null) continue;
                java.lang.reflect.Method eMethod = HookResolver.findDeclaredMethod(hCls, "e", String.class);
                if (eMethod != null && (memcCfgCls == null || eMethod.getReturnType() == memcCfgCls)) {
                    HookResolver.hook(mod, eMethod, synthCfgHook);
                }

                if (stateCls != null) {
                    HookResolver.hook(mod, cl, helperCls, "d",
                            new Class<?>[]{Context.class, int.class, int.class, int.class, stateCls},
                            chain -> {
                                Object res = chain.proceed();
                                if (!memcOn()) return res;
                                if (res instanceof int[]) {
                                    int[] arr = (int[]) res;
                                    if (arr.length >= 3 && arr[1] > 0 && arr[2] > 0) return res;
                                }
                                Object st = chain.getArg(4);
                                if (st != null && st.toString().contains("OPTIMIZE_POWER")) {
                                    return new int[]{30, 120, 60};
                                }
                                int tgt = memcTargetFps();
                                return new int[]{memcSrcFpsFor(tgt), tgt, 60};
                            });
                }

                HookResolver.hookReturnTrue(mod, cl, helperCls, "j", QChipDisplayHook::memcOn, String.class);
                HookResolver.hookReturnTrue(mod, cl, helperCls, "k", QChipDisplayHook::memcOn, String.class);
                HookResolver.hookReturnFalse(mod, cl, helperCls, "l", QChipDisplayHook::memcOn, String.class);
                HookResolver.hookReturnTrue(mod, cl, helperCls, "h", QChipDisplayHook::memcOn, int.class);
                HookResolver.hookReturnTrue(mod, cl, helperCls, "i", QChipDisplayHook::memcOn, int.class);
            }

            for (String suffix : new String[]{".h", ".d"}) {
                Class<?> hdCls = HookResolver.findClass(cl, prefix + suffix);
                if (hdCls == null) continue;
                java.lang.reflect.Method fMethod = HookResolver.findDeclaredMethod(hdCls, "f", String.class);
                if (fMethod != null && (memcCfgCls == null || fMethod.getReturnType() == memcCfgCls)) {
                    HookResolver.hook(mod, fMethod, synthCfgHook);
                }
            }

            // Upgrade or synthesize MEMC profile in-memory (no Magisk FrameInterConfigList.xml needed!)
            Class<?> jCls = HookResolver.findClass(cl, prefix + ".j");
            java.lang.reflect.Method yMethod = jCls != null ? HookResolver.findDeclaredMethod(jCls, "y", String.class) : null;
            if (yMethod != null && (entityCls == null || yMethod.getReturnType() == entityCls)) {
                HookResolver.hook(mod, yMethod, chain -> {
                    Object res = chain.proceed();
                    if (!memcOn()) return res;
                    String pkg = chain.getArg(0) instanceof String ? (String) chain.getArg(0) : "";
                    int target = memcTargetFps();
                    int src = memcSrcFpsFor(target);
                    if (res != null) {
                        try {
                            Class<?> itemCls = findClassWithCtor(cl,
                                    new Class<?>[]{int.class, int.class, int.class}, "tb.b", "yb.b");
                            if (itemCls != null) {
                                Constructor<?> itemCtor = itemCls.getConstructor(int.class, int.class, int.class);
                                Object kList = HookResolver.getField(res, "k");
                                if (!(kList instanceof List) || ((List<?>) kList).isEmpty()) {
                                    List<Object> hi = new ArrayList<>();
                                    hi.add(itemCtor.newInstance(60, src, target));
                                    hi.add(itemCtor.newInstance(90, Math.min(72, target / 2), target));
                                    hi.add(itemCtor.newInstance(120, Math.min(72, target / 2), target));
                                    HookResolver.setField(res, hi, "k");
                                }
                                Object lList = HookResolver.getField(res, "l");
                                if (!(lList instanceof List) || ((List<?>) lList).isEmpty()) {
                                    List<Object> lo = new ArrayList<>();
                                    lo.add(itemCtor.newInstance(60, 45, 90));
                                    lo.add(itemCtor.newInstance(90, 60, 120));
                                    lo.add(itemCtor.newInstance(120, 60, 120));
                                    HookResolver.setField(res, lo, "l");
                                }
                            }
                            HookResolver.setIntField(res, 0, "g");
                            if (HookResolver.getIntField(res, 0, "o") < target) {
                                HookResolver.setIntField(res, target, "o");
                            }
                        } catch (Throwable ignored) {}
                        return res;
                    }
                    Object built = buildFrameProfile(cl, pkg);
                    return built != null ? built : res;
                });
            }

            HookResolver.hookReturnTrue(mod, cl, prefix + ".h", "p", QChipDisplayHook::memcOn, String.class);
            HookResolver.hookReturnTrue(mod, cl, prefix + ".h", "q", QChipDisplayHook::memcOn, String.class);
            HookResolver.hookReturnFalse(mod, cl, prefix + ".h", "s", QChipDisplayHook::memcOn, String.class);
        }

        // Also guard frameinterpolation.k.l/m(String) returning xc.b/cd.b so no caller ever receives null
        Class<?> fiKCls = HookResolver.findClass(cl, "com.vivo.gameassistant.frameinterpolation.k");
        if (fiKCls != null && memcCfgCls != null) {
            for (String mName : new String[]{"l", "m"}) {
                java.lang.reflect.Method km = HookResolver.findDeclaredMethod(fiKCls, mName, String.class);
                if (km != null && km.getReturnType() == memcCfgCls) {
                    HookResolver.hook(mod, km, synthCfgHook);
                }
            }
        }

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "P0", QChipDisplayHook::memcOn, String.class, boolean.class);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "W0", QChipDisplayHook::memcOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "Q0", QChipDisplayHook::memcOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "X0", QChipDisplayHook::memcOn, double.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "V0", QChipDisplayHook::memcOn);
        HookResolver.hookDoNothing(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "s0", QChipDisplayHook::memcOn, int.class);

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.frameinterpolation.i", "m", QChipDisplayHook::memcOn, String.class);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.frameinterpolation.i", "j", QChipDisplayHook::memcOn, Context.class, String.class);
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.frameinterpolation.i", "g", new Class<?>[0], chain -> {
            if (!memcOn()) return chain.proceed();
            int tgt = memcTargetFps();
            return new int[]{memcSrcFpsFor(tgt), tgt};
        });

        Class<?> fiStateCls = HookResolver.findClass(cl, "com.vivo.gameassistant.frameinterpolation.FrameInterpolationState");
        if (fiStateCls != null) {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "z0",
                    new Class<?>[]{fiStateCls, String.class}, chain -> {
                        if (!memcOn()) return chain.proceed();
                        Object st = chain.getArg(0);
                        if (st != null && st.toString().contains("OPTIMIZE_POWER")) return 120;
                        return memcTargetFps();
                    });
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "B0",
                    new Class<?>[]{fiStateCls, String.class}, chain -> {
                        if (!memcOn()) return chain.proceed();
                        Object st = chain.getArg(0);
                        if (st != null && st.toString().contains("OPTIMIZE_POWER")) return new int[]{30, 120};
                        int tgt = memcTargetFps();
                        return new int[]{memcSrcFpsFor(tgt), tgt};
                    });
        }

        Class<?> reasonCls = HookResolver.findClass(cl, "com.vivo.gameassistant.frameinterpolation.ChangeFrameReason");
        if (reasonCls != null) {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.frameinterpolation.h", "u0",
                    new Class<?>[]{reasonCls}, chain -> {
                        if (memcOn()) {
                            Object r = chain.getArg(0);
                            if (r != null && r.toString().contains("OVERHEAT")) return null;
                        }
                        return chain.proceed();
                    });
        }

        // Write clean Q-Chip/Iris MEMC settings preserving real gameIndex and PID!
        HookResolver.hook(mod, cl, "com.vivo.common.utils.s0", "b",
                new Class<?>[]{Context.class, boolean.class, int.class, int.class, int[].class, int[].class, int[].class},
                chain -> {
                    if (!memcOn()) return chain.proceed();
                    Object a0 = chain.getArg(0);
                    Object a1 = chain.getArg(1);
                    if (!(a0 instanceof Context) || !(a1 instanceof Boolean)) return chain.proceed();
                    Context ctx = (Context) a0;
                    boolean on = (Boolean) a1;
                    int gameIdx = chain.getArg(2) instanceof Integer ? (Integer) chain.getArg(2) : 1;
                    int pid = chain.getArg(3) instanceof Integer ? (Integer) chain.getArg(3) : 0;
                    ContentResolver cr = ctx.getContentResolver();
                    if (on) {
                        int safeIdx = gameIdx >= 0 ? gameIdx : 1;
                        int tgt = memcTargetFps();
                        if (chain.getArg(5) instanceof int[]) {
                            int[] req = (int[]) chain.getArg(5);
                            int mx = 0;
                            for (int v : req) if (v > mx) mx = v;
                            if (mx > 0 && mx < tgt) tgt = mx;
                        }
                        int src = memcSrcFpsFor(tgt);
                        String spec = "1:" + safeIdx + ":" + pid + ":" + src + ":" + tgt;
                        HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_GC_FRAME_INTERP), spec);
                        HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_NOVA_MEMC_STATUS), "1");
                        String touchRate = UltraConf.getBool("persist.ugm.max_touch_rate", true) ? "180" : "0";
                        HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_MEMC_TOUCH_RATE), touchRate);
                        HookResolver.log("MEMC ON -> " + spec);
                    } else {
                        String offSpec = "0:-1:" + pid + ":0:0";
                        HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_GC_FRAME_INTERP), offSpec);
                        HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_NOVA_MEMC_STATUS), "0");
                        HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_MEMC_TOUCH_RATE), "0");
                    }
                    return null;
                });
    }

    private static void hookSuperResAndVaaGameCube(XposedModule mod, ClassLoader cl) {
        // VAA & SR feature unlock gates
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "N0", () -> srOn() || vaaOn());
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.utils.o0", "i", QChipDisplayHook::vaaOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.utils.o0", "j", QChipDisplayHook::vaaOn, Context.class, String.class);
        HookResolver.hookReturnConst(mod, cl, "com.vivo.gameassistant.frameinterpolation.i", "b", "1", QChipDisplayHook::srOn, Context.class, String.class);

        // Remove VAA/SR mutual exclusion checks
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.common.algorithem.b", "f", () -> srOn() || vaaOn(), Context.class, String.class, String.class);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.common.algorithem.b", "g", () -> srOn() || vaaOn(), Context.class, String.class, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.algorithem.b", "b", () -> srOn() || vaaOn(), String.class, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.algorithem.b", "h", () -> srOn() || vaaOn(), Context.class, String.class);

        // VAA switch handler — ensure active game is in vaa_whitelist_apps (e2 in GameCube 15.0.08+, b2 in older builds)
        Class<?> srMgrCls = HookResolver.findClass(cl, "com.vivo.gameassistant.superresolution.m");
        final boolean newSrLayout = srMgrCls != null
                && HookResolver.findDeclaredMethod(srMgrCls, "w1", String.class, boolean.class) != null;

        io.github.libxposed.api.XposedInterface.Hooker vaaSwitchHook = chain -> {
            if (vaaOn()) {
                try {
                    Object self = chain.getThisObject();
                    Object ctxObj = HookResolver.getField(self, "a");
                    Context ctx = HookResolver.resolveAssistantCtx(cl, ctxObj instanceof Context ? (Context) ctxObj : null);
                    String pkgField = newSrLayout ? "m" : "k";
                    Object rawPkg = HookResolver.getField(self, pkgField);
                    String pkg = HookResolver.resolveActiveGamePkg(cl, rawPkg instanceof String ? (String) rawPkg : "");
                    if (!TextUtils.isEmpty(pkg)) HookResolver.setField(self, pkg, pkgField);
                    int lvl = chain.getArg(0) instanceof Integer ? (Integer) chain.getArg(0) : 0;
                    if (lvl > 0 && ctx != null && !TextUtils.isEmpty(pkg)) {
                        HookResolver.ensureGlobalListContains(ctx.getContentResolver(), StrVault.s(StrVault.SET_VAA_WHITELIST), pkg);
                    }
                } catch (Throwable ignored) {}
            }
            return chain.proceed();
        };
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m",
                newSrLayout ? "e2" : "b2", new Class<?>[]{int.class, boolean.class}, vaaSwitchHook);

        // Super Resolution unlock hooks (all modes, zero Magisk XML needed!)
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "k1", QChipDisplayHook::srOn, Context.class, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "u0", QChipDisplayHook::srOn, String.class);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.utils.i0", "l1", QChipDisplayHook::srOn, String.class);

        HookResolver.hook(mod, cl, "com.vivo.gameassistant.homegui.sideslide.panels.qchip.QSuperResolutionView", "h",
                new Class<?>[0], chain -> {
                    if (!srOn()) return chain.proceed();
                    try {
                        Class<?> rCls = HookResolver.findClass(cl, "com.vivo.gameassistant.r");
                        Object mgr = HookResolver.callStaticNoArg(rCls, "V");
                        Object srMgr = mgr != null ? HookResolver.callNoArg(mgr, "D0") : null;
                        int state = 0;
                        if (srMgr != null) {
                            String stateMethod = newSrLayout ? "g1" : "f1";
                            Object cur = HookResolver.callNoArg(srMgr, stateMethod);
                            if (cur instanceof Integer) state = (Integer) cur;
                        }
                        HookResolver.call(chain.getThisObject(), "setCurrentUI", new Class<?>[]{int.class}, state);
                        return null;
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });

        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.r", "d", QChipDisplayHook::srOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.r", "e", QChipDisplayHook::srOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.r", "f", QChipDisplayHook::srOn, String.class);
        // superresolution.a.m() is abstract — hook its concrete subclasses (s, t) directly!
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.s", "m", QChipDisplayHook::srOn);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.t", "m", QChipDisplayHook::srOn);

        if (newSrLayout) {
            // GameCube 15.0.08+ (Android 17 / OriginOS 7) layout
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "R1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "M1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "E1", QChipDisplayHook::srOn);
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "C1", QChipDisplayHook::srOn, String.class, boolean.class);
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "b1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "O1", QChipDisplayHook::srOn, int.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "D1", QChipDisplayHook::srOn, int.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "P1", QChipDisplayHook::srOn, String.class, int.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "Q1", QChipDisplayHook::srOn, String.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "F1", QChipDisplayHook::srOn, String.class);
            HookResolver.hookReturnConst(mod, cl, "com.vivo.gameassistant.superresolution.m", "h1", 0, QChipDisplayHook::srOn, String.class);
        } else {
            // Legacy OriginOS 6 / early OriginOS 7 layout
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "Q1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "L1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "D1", QChipDisplayHook::srOn);
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "B1", QChipDisplayHook::srOn, String.class, boolean.class);
            HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.superresolution.m", "b1", QChipDisplayHook::srOn);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "N1", QChipDisplayHook::srOn, int.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "O1", QChipDisplayHook::srOn, String.class, int.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "P1", QChipDisplayHook::srOn, String.class);
            HookResolver.hookReturnFalse(mod, cl, "com.vivo.gameassistant.superresolution.m", "E1", QChipDisplayHook::srOn, String.class);
            HookResolver.hookReturnConst(mod, cl, "com.vivo.gameassistant.superresolution.m", "g1", 0, QChipDisplayHook::srOn, String.class);
        }

        io.github.libxposed.api.XposedInterface.Hooker srEnableHook = chain -> {
            if (srOn()) {
                try {
                    Context ctx = HookResolver.resolveAssistantCtx(cl, chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null);
                    String pkg = HookResolver.resolveActiveGamePkg(cl, chain.getArg(1) instanceof String ? (String) chain.getArg(1) : "");
                    if (Boolean.TRUE.equals(chain.getArg(2)) && ctx != null && !TextUtils.isEmpty(pkg)) {
                        HookResolver.ensureGlobalListContains(ctx.getContentResolver(), StrVault.s(StrVault.SET_VSR_WHITELIST), pkg);
                    }
                } catch (Throwable ignored) {}
            }
            return chain.proceed();
        };
        if (newSrLayout) {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m", "b2",
                    new Class<?>[]{Context.class, String.class, boolean.class, boolean.class}, srEnableHook);
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m", "g2",
                    new Class<?>[]{Context.class, String.class, boolean.class, boolean.class}, srEnableHook);
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m", "h2",
                    new Class<?>[]{Context.class, String.class, boolean.class, boolean.class}, srEnableHook);
        } else {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m", "d2",
                    new Class<?>[]{Context.class, String.class, boolean.class, boolean.class}, srEnableHook);
        }

        final Class<?> srACls = HookResolver.findClass(cl, "com.vivo.gameassistant.superresolution.a");
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.superresolution.m", newSrLayout ? "w1" : "v1",
                new Class<?>[]{String.class, boolean.class}, chain -> {
                    if (srOn()) {
                        String pkg = chain.getArg(0) instanceof String ? (String) chain.getArg(0) : "";
                        Object entry = ensureSuperResEntry(cl, pkg);
                        if (entry != null) {
                            Object holder = HookResolver.getField(chain.getThisObject(), newSrLayout ? "C" : "A");
                            if ((holder == null || (srACls != null && !srACls.isInstance(holder)))
                                    && srACls != null && chain.getThisObject() != null) {
                                for (java.lang.reflect.Field f : chain.getThisObject().getClass().getDeclaredFields()) {
                                    if (srACls.isAssignableFrom(f.getType())) {
                                        try {
                                            f.setAccessible(true);
                                            holder = f.get(chain.getThisObject());
                                            if (holder != null) break;
                                        } catch (Throwable ignored) {}
                                    }
                                }
                            }
                            if (holder != null) {
                                HookResolver.call(holder, "r", new Class<?>[]{entry.getClass()}, entry);
                            }
                        }
                    }
                    return chain.proceed();
                });
    }

    /**
     * Ray Tracing FIX (v8.0):
     * Completely REMOVES v7.4's fake display-matrix color-wash ("Q2 Light Reconstruction").
     * Strictly allows genuine Vivo XPQ ONLY on natively RT-capable games if user enables Native RT,
     * and scrubs non-RT games out of xpq_whitelist_apps so colors stay 100% pure and crash-free!
     */
    private static void hookCleanRayTracingGuard(XposedModule mod, ClassLoader cl) {
        Class<?> t0Cls = HookResolver.findClass(cl, "com.vivo.common.utils.t0");
        boolean newT0 = t0Cls != null && HookResolver.findDeclaredMethod(
                t0Cls, "n", Context.class, int.class, String.class, boolean.class) != null;

        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.utils.t0", "k", QChipDisplayHook::nativeRtOnlyOn);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.utils.t0", newT0 ? "m" : "j",
                QChipDisplayHook::nativeRtOnlyOn, Context.class);
        HookResolver.hookReturnFalse(mod, cl, "com.vivo.common.utils.t0", newT0 ? "h" : "g",
                QChipDisplayHook::nativeRtOnlyOn, Context.class, String.class);
        HookResolver.hook(mod, cl, "com.vivo.common.utils.t0", newT0 ? "l" : "i",
                new Class<?>[]{Context.class, String.class}, chain -> {
                    if (nativeRtOnlyOn()) return Boolean.TRUE;
                    return Boolean.FALSE;
                });

        HookResolver.hook(mod, cl, "com.vivo.common.utils.t0", newT0 ? "n" : "m",
                new Class<?>[]{Context.class, int.class, String.class, boolean.class}, chain -> {
                    Context ctx = HookResolver.resolveAssistantCtx(cl, chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null);
                    int val = chain.getArg(1) instanceof Integer ? (Integer) chain.getArg(1) : 0;
                    String pkg = HookResolver.resolveActiveGamePkg(cl, chain.getArg(2) instanceof String ? (String) chain.getArg(2) : "");
                    if (ctx == null) return null;
                    ContentResolver cr = ctx.getContentResolver();
                    if (val > 0 && nativeRtOnlyOn()) {
                        if (!TextUtils.isEmpty(pkg)) {
                            HookResolver.ensureGlobalListContains(cr, StrVault.s(StrVault.SET_XPQ_WHITELIST), pkg);
                        }
                        Settings.Global.putInt(cr, StrVault.s(StrVault.SET_XPQ_VAL_GC), val);
                        HookResolver.log("Native XPQ RT ON -> " + pkg);
                    } else {
                        Settings.Global.putInt(cr, StrVault.s(StrVault.SET_XPQ_VAL_GC), 0);
                    }
                    // NEVER call ec.b.l(ctx, 8, ...) color-wash matrix!
                    return null;
                });

        // Expose all Ultra Game Mode games in GameCube Settings -> Ray Tracing (LightTrackFragment)
        HookResolver.hook(mod, cl, "com.vivo.common.utils.t0", newT0 ? "f" : "e",
                new Class<?>[]{Context.class}, chain -> {
                    if (!nativeRtOnlyOn()) return new ArrayList<String>();
                    Object orig = chain.proceed();
                    LinkedHashSet<String> out = new LinkedHashSet<>();
                    if (orig instanceof List<?>) {
                        for (Object item : (List<?>) orig) {
                            if (item instanceof String && !((String) item).isEmpty()) out.add((String) item);
                        }
                    }
                    Context ctx = chain.getArg(0) instanceof Context ? (Context) chain.getArg(0)
                            : HookResolver.resolveAssistantCtx(cl, null);
                    if (ctx != null) {
                        out.addAll(HookResolver.readSelectedUltraGames(ctx));
                    }
                    String curPkg = HookResolver.resolveActiveGamePkg(cl, "");
                    if (!TextUtils.isEmpty(curPkg)) out.add(curPkg);
                    return new ArrayList<>(out);
                });

        // Bypass LightTrackController 44C thermal auto-off gate when Native RT is enabled (kj.d.u0 in 15.0.08+, pj.d.v0 in older)
        HookResolver.hookReturnFalse(mod, cl, "kj.d", "u0", QChipDisplayHook::nativeRtOnlyOn, double.class);
        HookResolver.hookReturnFalse(mod, cl, "pj.d", "v0", QChipDisplayHook::nativeRtOnlyOn, double.class);

        // Live-sync Ray Tracing card visibility inside GameBar Q Chip Zone on every swipe-open
        HookResolver.hook(mod, cl,
                "com.vivo.gameassistant.homegui.sideslide.panels.qchip.QChipContentView",
                "onAttachedToWindow", new Class<?>[0], chain -> {
                    Object res = chain.proceed();
                    try {
                        Object self = chain.getThisObject();
                        Object ltCard = HookResolver.getField(self, "y");
                        if (ltCard instanceof View) {
                            if (nativeRtOnlyOn()) {
                                ((View) ltCard).setVisibility(View.VISIBLE);
                                HookResolver.callNoArg(self, "k");
                            } else {
                                ((View) ltCard).setVisibility(View.GONE);
                            }
                        }
                    } catch (Throwable ignored) {}
                    return res;
                });
    }

    private static volatile long sLastTriggerStartMs = 0L;
    private static volatile String sLastTriggerPkg = "";

    public static void notifyEngineGameState(Context ctx, boolean inGame, String pkg) {
        notifyEngineGameState(ctx, inGame, pkg, false);
    }

    public static void notifyEngineGameState(Context ctx, boolean inGame, String pkg, boolean bypassDebounce) {
        if (ctx == null || IntegrityGuard.isTampered(ctx)) return;
        try {
            long now = System.currentTimeMillis();
            String safePkg = pkg != null ? pkg : "";
            if (!bypassDebounce && inGame && safePkg.equals(sLastTriggerPkg) && (now - sLastTriggerStartMs) < 2500L) {
                return;
            }
            if (inGame) {
                sLastTriggerStartMs = now;
                sLastTriggerPkg = safePkg;
            } else {
                sLastTriggerPkg = "";
            }
            android.content.Intent intent = new android.content.Intent(StrVault.s(StrVault.ACTION_GAME_STATE));
            intent.setComponent(new android.content.ComponentName(
                    StrVault.s(StrVault.PKG_SELF), StrVault.s(StrVault.CLS_TRIGGER_RECEIVER)));
            intent.putExtra("in_game", inGame);
            intent.putExtra("pkg", safePkg);
            intent.addFlags(android.content.Intent.FLAG_INCLUDE_STOPPED_PACKAGES
                    | android.content.Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable t) {
            HookResolver.warn("notifyEngineGameState err", t);
        }
    }

    private static void hookGameLifecycleSync(XposedModule mod, ClassLoader cl) {
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "F2",
                new Class<?>[]{boolean.class, String.class}, chain -> {
                    boolean entering = Boolean.TRUE.equals(chain.getArg(0));
                    String pkg = chain.getArg(1) instanceof String ? (String) chain.getArg(1) : "";
                    Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "U"));
                    if (vaaOn() && entering) {
                        try {
                            if (ctx != null && !TextUtils.isEmpty(pkg)) {
                                HookResolver.ensureGlobalListContains(ctx.getContentResolver(), StrVault.s(StrVault.SET_VAA_WHITELIST), pkg);
                            }
                        } catch (Throwable ignored) {}
                    }
                    Object r = chain.proceed();
                    try {
                        if (entering && ctx != null) {
                            notifyEngineGameState(ctx, true, HookResolver.resolveActiveGamePkg(cl, pkg));
                        }
                    } catch (Throwable ignored) {}
                    return r;
                });

        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "I2", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            try {
                Object self = chain.getThisObject();
                Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(self, "U"));
                String pkg = HookResolver.resolveActiveGamePkg(cl, (String) HookResolver.getField(self, "P"));
                MonsterKplToolsHook.syncCurrentSidebarMode(cl);
                syncSelectedGamesAsync(ctx, cl, false);
                notifyEngineGameState(ctx, true, pkg);
            } catch (Throwable ignored) {}
            return r;
        });

        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "E2", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            try {
                Object self = chain.getThisObject();
                Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(self, "U"));
                String pkg = HookResolver.resolveActiveGamePkg(cl, (String) HookResolver.getField(self, "P"));
                MonsterKplToolsHook.syncCurrentSidebarMode(cl);
                syncSelectedGamesAsync(ctx, cl, false);
                notifyEngineGameState(ctx, true, pkg);
            } catch (Throwable ignored) {}
            return r;
        });

        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "O",
                new Class<?>[]{int.class, String.class, String.class}, chain -> {
                    Object r = chain.proceed();
                    try {
                        Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "U"));
                        if (ctx != null && !AdrenoGpuHook.isRelaunchSuppressActive()) {
                            MonsterKplToolsHook.clearSidebarMode(ctx);
                            notifyEngineGameState(ctx, false, "");
                        }
                    } catch (Throwable ignored) {}
                    return r;
                });
    }

    public static void hookGameWatch(XposedModule mod, ClassLoader cl) {
        // Bypass Q2/Iris frame-drop thermal throttle commands inside GameWatch
        HookResolver.hook(mod, cl, "p2.h", "g", new Class<?>[]{int.class, int[].class}, chain -> {
            if (memcOn() && chain.getArg(0) instanceof Integer && (Integer) chain.getArg(0) == 34004480) {
                return 0;
            }
            return chain.proceed();
        });

        Class<?> mfInner = HookResolver.findClass(cl, "m0.f$a");
        if (mfInner != null) {
            HookResolver.hookReturnConst(mod, cl, "m0.f", "k", 0L, QChipDisplayHook::memcOn, mfInner);
        }

        HookResolver.hookReturnFalse(mod, cl, "j0.l", "y0", QChipDisplayHook::memcOn, double.class, boolean.class);
        Class<?> z0Cls = HookResolver.findClass(cl, "j0.z0");
        if (z0Cls != null) {
            for (java.lang.reflect.Method tm : HookResolver.findMethodsBySignature(
                    z0Cls, boolean.class, double.class, boolean.class)) {
                HookResolver.hook(mod, tm, chain -> memcOn() ? Boolean.FALSE : chain.proceed());
            }
        }

        HookResolver.hook(mod, cl, "j0.l$a", "onChange", new Class<?>[]{boolean.class, Uri.class}, chain -> {
            if (memcOn()) {
                try {
                    Class<?> da = HookResolver.findClass(cl, "d.a");
                    Object ctxObj = HookResolver.callStaticNoArg(da, "e");
                    if (ctxObj instanceof Context) {
                        ContentResolver cr = ((Context) ctxObj).getContentResolver();
                        String spec = Settings.System.getString(cr, StrVault.s(StrVault.SET_GC_FRAME_INTERP));
                        if (spec != null) {
                            if (spec.startsWith("1:1:0:")) {
                                HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_NOVA_MEMC_STATUS), "1");
                                String touchRate = UltraConf.getBool("persist.ugm.max_touch_rate", true) ? "180" : "0";
                                HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_MEMC_TOUCH_RATE), touchRate);
                            } else if (spec.startsWith("0:")) {
                                HookResolver.putSystemIfChanged(cr, StrVault.s(StrVault.SET_NOVA_MEMC_STATUS), "0");
                                HookResolver.putGlobalIfChanged(cr, StrVault.s(StrVault.SET_MEMC_TOUCH_RATE), "0");
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            return chain.proceed();
        });

        HookResolver.log("QChipDisplayHook GameWatch hooks active.");
    }
}
