/*
 * Ultra Game Mode+ Ultimate — Adreno GPU & Display Settings Engine
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.hooks;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.text.TextUtils;
import android.view.View;

import com.ultragamemode.plus.DeviceCapabilities;
import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.security.IntegrityGuard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.libxposed.api.XposedModule;

/**
 * Adreno GPU & Display Settings Engine (v8.0 — Completely Fixed & Upgraded):
 *  - Forcefully unlocks DISPLAY_SETTING / GpuPanelView on ALL iQOO devices (QCOM & MediaTek, OS 6 & OS 7).
 *  - Fixes ProfileManager.c/d + QualcommSaveStrategy (rb.e) + MTKSaveStrategy (rb.d) crash/no-op bugs.
 *  - Injects real hardware GLES & Vulkan Adreno QGL properties INCLUDING:
 *      * MaxSamples / ro.vendor.qcom.adreno.qgl.MaxSamples
 *      * TextureMaxAniso / ro.vendor.qcom.adreno.qgl.MaxTextureAnisotropy
 *      * TextureFilteringQuality / ro.vendor.qcom.adreno.qgl.TextureFilteringQuality
 *      * MipLodBias / ro.vendor.qcom.adreno.qgl.MipLodBias
 *      * DisablePrivateProfileData / ro.vendor.qcom.adreno.qgl.DisablePrivateProfileData (AutoVRS)
 *      * ForceSwapInterval (DisableVsync) & EsxParamValidationEnabled (FALSE)
 *  - Pre-generates binary <pkg>-gpu protobuf profiles for ALL Ultra Game Mode selected games so
 *    the game's Adreno driver picks them up at Frame 0 (fixes v7.4's launch race condition!).
 */
public final class AdrenoGpuHook {
    public static final String GLOBAL_GPU_CFG_KEY = "ultra_gpu_active_cfg";
    public static final String GPU_CFG_FILENAME = "ultra_gpu_cfg";
    private static volatile long sSuppressClearUntilMs = 0L;

    public static boolean isRelaunchSuppressActive() {
        return System.currentTimeMillis() < sSuppressClearUntilMs;
    }

    private AdrenoGpuHook() {}

    private static boolean bypassOn() {
        return UltraConf.getBool("persist.ugm.compat_bypass", false);
    }

    private static boolean panelUnlockOn() {
        return DeviceCapabilities.detect(null).canUseGpuPanel(bypassOn())
                && UltraConf.getBool("persist.ugm.gpu_panel_unlock", true);
    }

    private static boolean overrideOn() {
        // Strictly Qualcomm Adreno silicon only — never inject Adreno QGL overrides on MediaTek!
        return DeviceCapabilities.detect(null).canUseAdrenoQgl()
                && UltraConf.getBool("persist.ugm.gpu_override_enable", true);
    }

    public static void hookGameCube(XposedModule mod, ClassLoader cl) {
        // 1. Unlock DISPLAY_SETTING visibility & GPU Panel gates on BOTH Qualcomm (Adreno) and MediaTek (Mali)
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "c1", AdrenoGpuHook::panelUnlockOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "S", AdrenoGpuHook::panelUnlockOn, Context.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "R", AdrenoGpuHook::panelUnlockOn, Context.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "j0", AdrenoGpuHook::panelUnlockOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "i0", AdrenoGpuHook::panelUnlockOn, String.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "n0", AdrenoGpuHook::panelUnlockOn, Context.class);
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.gameassistant.utils.i0", "m0", AdrenoGpuHook::panelUnlockOn, Context.class);
        // Prevent GameCube from auto-wiping saved GPU profiles (QCOM A() & MTK z()) or hiding panel controls
        HookResolver.hookDoNothing(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView", "A", AdrenoGpuHook::panelUnlockOn);
        HookResolver.hookDoNothing(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView", "z", AdrenoGpuHook::panelUnlockOn);
        HookResolver.hookDoNothing(mod, cl, "com.vivo.gameassistant.CommunicationProvider", "C", AdrenoGpuHook::panelUnlockOn);
        HookResolver.hookDoNothing(mod, cl, "com.vivo.gameassistant.CommunicationProvider", "D", AdrenoGpuHook::panelUnlockOn);

        // Keep AutoVRS & Custom sliders visible inside GpuPanelView
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView", "H",
                new Class<?>[]{int.class}, chain -> {
                    if (panelUnlockOn()) {
                        int mode = HookResolver.getIntField(chain.getThisObject(), 0, "p");
                        if (mode != 3) {
                            return chain.proceed(new Object[]{0});
                        }
                    }
                    return chain.proceed();
                });

        // Crash guard for Vivo GameCube bug in r.n(String) printDisplaySettingsParameter (empty GPU list -> IndexOutOfBoundsException)
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "n", new Class<?>[]{String.class}, chain -> {
            try {
                return chain.proceed();
            } catch (IndexOutOfBoundsException e) {
                HookResolver.warn("Guarded GameCube r.n empty GPU profile list", e);
                return null;
            }
        });

        // Crash guard for RxJava AISR list loader (q$b.a in GameCube 15.0.08+, q$b.subscribe in older builds)
        io.github.libxposed.api.XposedInterface.Hooker aisrGuard = chain -> {
            Object emitter = chain.getArg(0);
            if (emitter == null) return null;
            List<Object> items = new ArrayList<>();
            try {
                Class<?> qCls = HookResolver.findClass(cl, "com.vivo.gameassistant.utils.q");
                Object helper = HookResolver.getStaticField(qCls, "b");
                Object mapObj = helper != null ? HookResolver.callNoArg(helper, "d") : null;
                if (mapObj != null) {
                    Object szObj = HookResolver.callNoArg(mapObj, "size");
                    int sz = szObj instanceof Integer ? (Integer) szObj : 0;
                    Class<?> infoCls = HookResolver.findClass(cl, "com.vivo.gameassistant.controlpanel.AppAisrInfo");
                    for (int i = 0; i < sz; i++) {
                        Object val = HookResolver.call(mapObj, "valueAt", new Class<?>[]{int.class}, i);
                        if (val != null) {
                            Object pkg = HookResolver.getField(val, "d");
                            if (pkg instanceof String && !TextUtils.isEmpty((String) pkg)) {
                                Object info = HookResolver.newInstance(infoCls, new Class<?>[]{String.class, boolean.class}, pkg, Boolean.FALSE);
                                if (info != null) {
                                    Object flag = HookResolver.call(helper, "e", new Class<?>[]{val.getClass()}, val);
                                    if (flag instanceof Boolean) {
                                        HookResolver.call(info, "W", new Class<?>[]{boolean.class}, flag);
                                    }
                                    items.add(info);
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
            HookResolver.call(emitter, "onNext", new Class<?>[]{Object.class}, items);
            HookResolver.callNoArg(emitter, "onComplete");
            return null;
        };
        Class<?> emitterCls = HookResolver.findClass(cl, "io.reactivex.ObservableEmitter");
        if (emitterCls != null) {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.utils.q$b", "subscribe",
                    new Class<?>[]{emitterCls}, aisrGuard);
        }
        Class<?> obfEmitterCls = HookResolver.findClass(cl, "io.reactivex.m");
        if (obfEmitterCls != null) {
            HookResolver.hook(mod, cl, "com.vivo.gameassistant.utils.q$b", "a",
                    new Class<?>[]{obfEmitterCls}, aisrGuard);
        }

        // 2. Forcefully handle DISPLAY_SETTING tap in sidebar SwitchPresenter (ai.d0.c in 15.0.08+, fi.d0.d in older)
        Class<?> switchItemCls = HookResolver.findClass(cl,
                "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.model.j");
        if (switchItemCls != null) {
            io.github.libxposed.api.XposedInterface.Hooker displaySettingHook = chain -> {
                if (!panelUnlockOn()) return chain.proceed();
                try {
                    Object item = chain.getArg(0);
                    Object typeObj = item != null ? HookResolver.callNoArg(item, "o") : null;
                    if (typeObj != null && "DISPLAY_SETTING".equals(typeObj.toString())) {
                        Object self = chain.getThisObject();
                        // Collapse sidebar cleanly (field b or f39037b)
                        Object edgeView = HookResolver.getField(self, "b", "f39037b");
                        if (edgeView != null) HookResolver.callNoArg(edgeView, "b");
                        // Open GpuPanelView via ze.b (15.0.08+) or ef.b (older)
                        Object panelCtrl = HookResolver.getField(self, "i", "f39044i");
                        if (panelCtrl == null) {
                            Class<?> ctrlCls = null;
                            for (String cname : new String[]{"ze.b", "ef.b"}) {
                                Class<?> cand = HookResolver.findClass(cl, cname);
                                if (cand != null && HookResolver.findDeclaredMethod(cand, "c", long.class) != null) {
                                    ctrlCls = cand;
                                    break;
                                }
                            }
                            if (ctrlCls != null) {
                                panelCtrl = HookResolver.newInstance(ctrlCls, new Class<?>[0]);
                                HookResolver.setField(self, panelCtrl, "i", "f39044i");
                            }
                        }
                        if (panelCtrl != null) {
                            HookResolver.call(panelCtrl, "c", new Class<?>[]{long.class}, 180L);
                            return null;
                        }
                    }
                } catch (Throwable t) {
                    HookResolver.warn("DISPLAY_SETTING bypass err", t);
                }
                return chain.proceed();
            };
            if (!HookResolver.hook(mod, cl, "ai.d0", "c", new Class<?>[]{switchItemCls, View.class}, displaySettingHook)) {
                HookResolver.hook(mod, cl, "fi.d0", "d", new Class<?>[]{switchItemCls, View.class}, displaySettingHook);
            }
        }

        // 3. Bulletproof Qualcomm ProfileManager.c (save + enrich with VSYNC/ParamVal + publish) & .d (sync)
        HookResolver.hook(mod, cl, "com.qti.acg.gpuprofile_manager.ProfileManager", "c",
                new Class<?>[]{Context.class, String.class, List.class}, chain -> {
                    try {
                        Context ctx = HookResolver.resolveAssistantCtx(cl,
                                chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null);
                        String pkg = chain.getArg(1) instanceof String ? (String) chain.getArg(1) : "";
                        @SuppressWarnings("unchecked")
                        List<Map<String, String>> rawList = (List<Map<String, String>>) chain.getArg(2);
                        if (ctx == null || TextUtils.isEmpty(pkg)) return Boolean.FALSE;

                        List<HashMap<String, String>> cleanList = sanitizeAndEnrichProfiles(rawList);
                        boolean saved = writeProtobufAndNativeSave(cl, ctx, pkg, cleanList);

                        if (!cleanList.isEmpty()) {
                            Map<String, String> gles = cleanList.get(0);
                            publishProfile(
                                    ctx, pkg,
                                    readSavedGpuMode(cl, ctx, pkg),
                                    safeStr(gles.get("MaxSamples")),
                                    safeStr(gles.get("TextureMaxAniso")),
                                    safeStr(gles.get("TextureFilteringQuality")),
                                    safeStr(gles.get("MipLodBias")),
                                    "FALSE".equalsIgnoreCase(safeStr(gles.get("DisablePrivateProfileData"))),
                                    "DisableVsync".equalsIgnoreCase(safeStr(gles.get("ForceSwapInterval"))),
                                    "FALSE".equalsIgnoreCase(safeStr(gles.get("EsxParamValidationEnabled"))),
                                    false
                            );
                        }
                        return saved || Boolean.TRUE;
                    } catch (Throwable t) {
                        HookResolver.warn("ProfileManager.c err", t);
                        return Boolean.FALSE;
                    }
                });

        HookResolver.hook(mod, cl, "com.qti.acg.gpuprofile_manager.ProfileManager", "d",
                new Class<?>[]{Context.class}, chain -> {
                    try {
                        Context ctx = HookResolver.resolveAssistantCtx(cl,
                                chain.getArg(0) instanceof Context ? (Context) chain.getArg(0) : null);
                        if (ctx != null) {
                            Class<?> bCls = HookResolver.findClass(cl, "com.qti.acg.gpuprofile_manager.b");
                            if (bCls != null) HookResolver.callStatic(bCls, "c", new Class<?>[]{Context.class}, ctx);
                        }
                    } catch (Throwable ignored) {}
                    return Boolean.TRUE;
                });

        // 4. Fix GpuPanelView Confirm & Apply-Now dialogs (a = restart now, b = save for next launch)
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView$a", "onClick",
                new Class<?>[]{DialogInterface.class, int.class}, chain -> {
                    handleGpuPanelConfirm(cl, chain.getThisObject(), true);
                    return null;
                });
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView$b", "onClick",
                new Class<?>[]{DialogInterface.class, int.class}, chain -> {
                    handleGpuPanelConfirm(cl, chain.getThisObject(), false);
                    return null;
                });

        // Safe game relaunch when user taps "Apply & Restart"
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.controlpanel.GpuPanelView", "B",
                new Class<?>[]{String.class}, chain -> {
                    try {
                        String pkg = chain.getArg(0) instanceof String ? (String) chain.getArg(0) : "";
                        Object self = chain.getThisObject();
                        Context ctx = (Context) HookResolver.callNoArg(self, "getContext");
                        if (ctx != null && !TextUtils.isEmpty(pkg)) {
                            Class<?> mCls = HookResolver.findClass(cl, "com.vivo.common.utils.m");
                            Object existing = HookResolver.callStatic(mCls, "k0", new Class<?>[]{Context.class, String.class}, ctx, pkg);
                            if (existing == null) {
                                Class<?> i0Cls = HookResolver.findClass(cl, "com.vivo.gameassistant.utils.i0");
                                HookResolver.callStatic(i0Cls, "u1", new Class<?>[]{Context.class, String.class}, ctx, pkg);
                                Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
                                if (launch != null) {
                                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                    ctx.startActivity(launch);
                                }
                                return null;
                            }
                        }
                    } catch (Throwable ignored) {}
                    return chain.proceed();
                });

        // 5. Auto-apply active UI or GameCube GPU profile on game entry / exit
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "I2", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            applyActiveProfileForAssistantMgr(cl, chain.getThisObject(), false);
            return r;
        });
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "E2", new Class<?>[0], chain -> {
            Object r = chain.proceed();
            applyActiveProfileForAssistantMgr(cl, chain.getThisObject(), false);
            return r;
        });
        HookResolver.hook(mod, cl, "com.vivo.gameassistant.r", "O",
                new Class<?>[]{int.class, String.class, String.class}, chain -> {
                    Object r = chain.proceed();
                    try {
                        if (System.currentTimeMillis() < sSuppressClearUntilMs) return r;
                        Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "U"));
                        clearActiveProfile(ctx);
                    } catch (Throwable ignored) {}
                    return r;
                });

        HookResolver.log("GpuHook active (" + DeviceCapabilities.detect(null).gpuVendor + ").");
    }

    private static List<HashMap<String, String>> sanitizeAndEnrichProfiles(List<Map<String, String>> rawList) {
        List<HashMap<String, String>> out = new ArrayList<>();
        boolean disableVsync = UltraConf.getBool("persist.ugm.gpu_disable_vsync", false);
        boolean skipParamVal = UltraConf.getBool("persist.ugm.gpu_skip_param_val", true);

        if (rawList != null) {
            for (Map<String, String> src : rawList) {
                if (src == null) continue;
                HashMap<String, String> copy = new HashMap<>();
                for (Map.Entry<String, String> e : src.entrySet()) {
                    if (e.getKey() != null) {
                        copy.put(e.getKey(), e.getValue() != null ? e.getValue() : "");
                    }
                }
                String api = safeStr(copy.get("api"));
                if ("GLES".equalsIgnoreCase(api)) {
                    if (disableVsync) copy.put("ForceSwapInterval", "DisableVsync");
                    if (skipParamVal) copy.put("EsxParamValidationEnabled", "FALSE");
                }
                out.add(copy);
            }
        }
        return out;
    }

    private static boolean writeProtobufAndNativeSave(ClassLoader cl, Context ctx, String pkg,
                                                      List<HashMap<String, String>> profiles) {
        try {
            Class<?> helperA = HookResolver.findClass(cl, "com.qti.acg.gpuprofile_manager.a");
            if (helperA == null) return false;
            Object existing = HookResolver.callStatic(helperA, "g", new Class<?>[]{Context.class, String.class}, ctx, pkg);
            Object merged = HookResolver.callStatic(helperA, "e", new Class<?>[]{Object.class, List.class}, existing, profiles);
            if (merged == null) {
                // Method signature might use exact protobuf class rather than Object
                for (java.lang.reflect.Method m : helperA.getDeclaredMethods()) {
                    if ("e".equals(m.getName()) && m.getParameterCount() == 2) {
                        m.setAccessible(true);
                        merged = m.invoke(null, existing, profiles);
                        break;
                    }
                }
            }
            if (merged != null) {
                for (java.lang.reflect.Method m : helperA.getDeclaredMethods()) {
                    if ("h".equals(m.getName()) && m.getParameterCount() == 3) {
                        m.setAccessible(true);
                        m.invoke(null, ctx, pkg, merged);
                        break;
                    }
                }
            }
            Class<?> ioCls = HookResolver.findClass(cl, "com.qti.acg.gpuprofile_manager.ProfileIOUtils");
            Class<?> pmCls = HookResolver.findClass(cl, "com.qti.acg.gpuprofile_manager.ProfileManager");
            Object pathObj = HookResolver.callStatic(ioCls, "h", new Class<?>[]{Context.class, String.class}, ctx, pkg);
            if (pathObj instanceof String && pmCls != null) {
                HookResolver.callStatic(pmCls, "nativeSaveProfile", new Class<?>[]{String.class}, pathObj);
            }
            return true;
        } catch (Throwable t) {
            HookResolver.warn("writeProtobufAndNativeSave err for " + pkg, t);
            return false;
        }
    }

    /**
     * Build a real Qualcomm GLES + Vulkan profile list from Ultra Game Mode+ UI settings
     * and write <pkg>-gpu binary protobufs for ALL Ultra Game Mode selected games so
     * libGLESv2_adreno.so / vulkan.adreno.so loads them at Frame 0!
     */
    public static void preSyncSelectedGames(ClassLoader cl, Context ctx, List<String> selectedPkgs) {
        if (cl == null || ctx == null || selectedPkgs == null || selectedPkgs.isEmpty()) return;
        if (!overrideOn()) return;
        try {
            GpuProfileSpec spec = buildSpecFromConf();
            if (!spec.hasAnyOverride()) return;
            List<HashMap<String, String>> protoList = spec.toProfileList();
            for (String pkg : selectedPkgs) {
                if (!TextUtils.isEmpty(pkg)) {
                    writeProtobufAndNativeSave(cl, ctx, pkg, protoList);
                }
            }
            HookResolver.log("Pre-synced Adreno GLES+Vulkan protobuf profiles for " + selectedPkgs.size() + " Ultra Game Mode games.");
        } catch (Throwable t) {
            HookResolver.warn("preSyncSelectedGames err", t);
        }
    }

    private static void handleGpuPanelConfirm(ClassLoader cl, Object listenerObj, boolean relaunch) {
        try {
            String pkg = (String) HookResolver.getField(listenerObj, "a", "f26421a", "f26423a", "f26500a");
            Object panelView = HookResolver.getField(listenerObj, "b", "f26422b", "f26424b", "f26501b");
            if ((pkg == null || panelView == null) && listenerObj != null) {
                for (java.lang.reflect.Field f : listenerObj.getClass().getDeclaredFields()) {
                    f.setAccessible(true);
                    Object v = f.get(listenerObj);
                    if (pkg == null && v instanceof String) pkg = (String) v;
                    else if (panelView == null && v instanceof View) panelView = v;
                }
            }
            if (panelView == null || TextUtils.isEmpty(pkg)) return;

            Context rawCtx = (Context) HookResolver.callNoArg(panelView, "getContext");
            Context ctx = HookResolver.resolveAssistantCtx(cl, rawCtx);
            int mode = HookResolver.getIntField(panelView, 0, "p");

            boolean aisrChecked = false;
            try {
                Object sw = HookResolver.getField(panelView, "s");
                if (sw != null && mode == 3 && Boolean.TRUE.equals(HookResolver.callNoArg(sw, "isChecked"))) {
                    aisrChecked = true;
                }
            } catch (Throwable ignored) {}

            // Dismiss overlay window cleanly (i0.m() in 15.0.08+, i0.n() in older builds)
            try {
                Class<?> winCls = HookResolver.findClass(cl, "com.vivo.gameassistant.i0");
                Object wm = null;
                if (winCls != null) {
                    for (String mName : new String[]{"m", "n"}) {
                        java.lang.reflect.Method gm = HookResolver.findDeclaredMethod(winCls, mName);
                        if (gm != null && gm.getReturnType() == winCls) {
                            wm = HookResolver.callStaticNoArg(winCls, mName);
                            break;
                        }
                    }
                }
                if (wm != null) HookResolver.call(wm, "x", new Class<?>[]{View.class}, panelView);
            } catch (Throwable ignored) {}

            // Persist selected mode in GameCube prefs & invoke GpuPanelView.G(mode)
            if (ctx != null) {
                Class<?> mCls = HookResolver.findClass(cl, "com.vivo.common.utils.m");
                HookResolver.callStatic(mCls, "g", new Class<?>[]{String.class, String.class, Context.class},
                        pkg, String.valueOf(mode), ctx);
            }
            HookResolver.call(panelView, "G", new Class<?>[]{int.class}, mode);
            applySavedProfileForGame(cl, ctx, pkg, mode, true);

            // Sync AISR toggle
            try {
                Class<?> qCls = HookResolver.findClass(cl, "com.vivo.gameassistant.utils.q");
                HookResolver.callStatic(qCls, "g", new Class<?>[]{int.class, String.class}, aisrChecked ? 1 : 0, pkg);
            } catch (Throwable ignored) {}

            if (relaunch) {
                sSuppressClearUntilMs = System.currentTimeMillis() + 6500L;
                final Object pv = panelView;
                final String p = pkg;
                HookResolver.postMain(() -> HookResolver.call(pv, "B", new Class<?>[]{String.class}, p), 1100L);
            }
        } catch (Throwable t) {
            HookResolver.warn("handleGpuPanelConfirm err", t);
        }
    }

    private static void applyActiveProfileForAssistantMgr(ClassLoader cl, Object mgr, boolean userSaved) {
        try {
            Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(mgr, "U"));
            String pkg = HookResolver.resolveActiveGamePkg(cl, (String) HookResolver.getField(mgr, "P"));
            if (ctx == null || TextUtils.isEmpty(pkg)) return;

            if (overrideOn()) {
                GpuProfileSpec spec = buildSpecFromConf();
                writeProtobufAndNativeSave(cl, ctx, pkg, spec.toProfileList());
                publishProfile(ctx, pkg, spec.modeInt, spec.msaa, spec.aniso, spec.texq, spec.lod,
                        spec.autoVrs, spec.disableVsync, spec.skipParamVal, userSaved);
            } else {
                applySavedProfileForGame(cl, ctx, pkg, readSavedGpuMode(cl, ctx, pkg), userSaved);
            }
        } catch (Throwable ignored) {}
    }

    private static void applySavedProfileForGame(ClassLoader cl, Context ctx, String pkg, int mode, boolean userSaved) {
        if (ctx == null || TextUtils.isEmpty(pkg)) return;
        String msaa = "", aniso = "", texq = "", lod = "";
        boolean autoVrs = UltraConf.getBool("persist.ugm.gpu_autovrs", true);
        boolean disableVsync = UltraConf.getBool("persist.ugm.gpu_disable_vsync", false);
        boolean skipParamVal = UltraConf.getBool("persist.ugm.gpu_skip_param_val", true);

        if (mode == 1) { // High Quality
            msaa = "4"; aniso = "4.0"; texq = "Default"; lod = "-1.0";
        } else if (mode == 2) { // Low Power / Performance
            msaa = ""; aniso = "1.0"; texq = "Fastest"; lod = "1.0";
        } else if (mode == 3) { // Custom saved in ProfileManager
            try {
                Class<?> pmCls = HookResolver.findClass(cl, "com.qti.acg.gpuprofile_manager.ProfileManager");
                Object res = HookResolver.callStatic(pmCls, "b", new Class<?>[]{Context.class, String.class}, ctx, pkg);
                if (res instanceof List && !((List<?>) res).isEmpty() && ((List<?>) res).get(0) instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, String> m = (Map<String, String>) ((List<?>) res).get(0);
                    msaa = safeStr(m.get("MaxSamples"));
                    aniso = safeStr(m.get("TextureMaxAniso"));
                    texq = safeStr(m.get("TextureFilteringQuality"));
                    lod = safeStr(m.get("MipLodBias"));
                    autoVrs = "FALSE".equalsIgnoreCase(safeStr(m.get("DisablePrivateProfileData")));
                }
            } catch (Throwable ignored) {}
        } else if (overrideOn()) {
            GpuProfileSpec spec = buildSpecFromConf();
            msaa = spec.msaa; aniso = spec.aniso; texq = spec.texq; lod = spec.lod;
            autoVrs = spec.autoVrs; disableVsync = spec.disableVsync; skipParamVal = spec.skipParamVal;
        }

        publishProfile(ctx, pkg, mode, msaa, aniso, texq, lod, autoVrs, disableVsync, skipParamVal, userSaved);
    }

    private static GpuProfileSpec buildSpecFromConf() {
        String preset = UltraConf.get("persist.ugm.gpu_preset", "balanced").toLowerCase();
        String msaa, aniso, texq, lod;
        int modeInt;
        if ("quality".equals(preset)) {
            modeInt = 1; msaa = "4"; aniso = "8.0"; texq = "Default"; lod = "-1.0";
        } else if ("performance".equals(preset)) {
            modeInt = 2; msaa = "1"; aniso = "1.0"; texq = "Fastest"; lod = "1.0";
        } else if ("custom".equals(preset)) {
            modeInt = 3;
            String m = UltraConf.get("persist.ugm.gpu_msaa", "off");
            msaa = "off".equalsIgnoreCase(m) ? "" : m;
            String a = UltraConf.get("persist.ugm.gpu_aniso", "off");
            aniso = "off".equalsIgnoreCase(a) ? "" : a;
            texq = UltraConf.get("persist.ugm.gpu_texq", "Default");
            lod = UltraConf.get("persist.ugm.gpu_lod", "0.0");
        } else {
            // Balanced preset leaves native app rendering defaults untouched!
            modeInt = 0; msaa = ""; aniso = ""; texq = ""; lod = "";
        }
        boolean autoVrs = UltraConf.getBool("persist.ugm.gpu_autovrs", true);
        boolean disableVsync = UltraConf.getBool("persist.ugm.gpu_disable_vsync", false);
        boolean skipParamVal = UltraConf.getBool("persist.ugm.gpu_skip_param_val", true);
        return new GpuProfileSpec(modeInt, msaa, aniso, texq, lod, autoVrs, disableVsync, skipParamVal);
    }

    private static final class GpuProfileSpec {
        final int modeInt;
        final String msaa, aniso, texq, lod;
        final boolean autoVrs, disableVsync, skipParamVal;

        GpuProfileSpec(int modeInt, String msaa, String aniso, String texq, String lod,
                       boolean autoVrs, boolean disableVsync, boolean skipParamVal) {
            this.modeInt = modeInt;
            this.msaa = msaa;
            this.aniso = aniso;
            this.texq = texq;
            this.lod = lod;
            this.autoVrs = autoVrs;
            this.disableVsync = disableVsync;
            this.skipParamVal = skipParamVal;
        }

        boolean hasAnyOverride() {
            return !msaa.isEmpty() || !aniso.isEmpty() || (!texq.isEmpty() && !"Default".equals(texq))
                    || (!lod.isEmpty() && !"0.0".equals(lod)) || autoVrs || disableVsync || skipParamVal;
        }

        List<HashMap<String, String>> toProfileList() {
            HashMap<String, String> gles = new HashMap<>();
            gles.put("api", "GLES");
            if (!msaa.isEmpty()) gles.put("MaxSamples", msaa);
            if (!aniso.isEmpty()) gles.put("TextureMaxAniso", aniso);
            if (!texq.isEmpty()) gles.put("TextureFilteringQuality", texq);
            if (!lod.isEmpty()) gles.put("MipLodBias", lod);
            gles.put("DisablePrivateProfileData", autoVrs ? "FALSE" : "TRUE");
            if (disableVsync) gles.put("ForceSwapInterval", "DisableVsync");
            if (skipParamVal) gles.put("EsxParamValidationEnabled", "FALSE");

            HashMap<String, String> vk = new HashMap<>();
            vk.put("api", "Vulkan");
            if (!msaa.isEmpty()) vk.put("ro.vendor.qcom.adreno.qgl.MaxSamples", msaa);
            if (!aniso.isEmpty()) vk.put("ro.vendor.qcom.adreno.qgl.MaxTextureAnisotropy", aniso);
            if (!texq.isEmpty()) vk.put("ro.vendor.qcom.adreno.qgl.TextureFilteringQuality", texq);
            if (!lod.isEmpty()) vk.put("ro.vendor.qcom.adreno.qgl.MipLodBias", lod);
            vk.put("ro.vendor.qcom.adreno.qgl.DisablePrivateProfileData", autoVrs ? "FALSE" : "TRUE");

            List<HashMap<String, String>> list = new ArrayList<>(2);
            list.add(gles);
            list.add(vk);
            return list;
        }
    }

    private static void publishProfile(Context ctx, String pkg, int mode,
                                       String msaa, String aniso, String texq, String lod,
                                       boolean autoVrs, boolean disableVsync, boolean skipParamVal,
                                       boolean userSaved) {
        if (ctx == null || TextUtils.isEmpty(pkg) || IntegrityGuard.isTampered(ctx)) return;
        String dsRatio = UltraConf.get("persist.ugm.gpu_downscale", "off");
        String cfg = "pkg=" + sanitize(pkg)
                + "|mode=" + mode
                + "|msaa=" + sanitize(msaa)
                + "|aniso=" + sanitize(aniso)
                + "|texq=" + sanitize(texq)
                + "|lod=" + sanitize(lod)
                + "|vrs=" + (autoVrs ? "1" : "0")
                + "|vsync=" + (disableVsync ? "1" : "0")
                + "|pval=" + (skipParamVal ? "1" : "0")
                + "|dsratio=" + sanitize(dsRatio)
                + "|ds=" + (userSaved ? "1" : "0");
        HookResolver.putGlobalIfChanged(ctx.getContentResolver(), GLOBAL_GPU_CFG_KEY, cfg);
        HookResolver.writeBridgeFileAsync(ctx, GPU_CFG_FILENAME, cfg + "\n");
        HookResolver.log("Adreno GPU active -> " + cfg);
    }

    private static void clearActiveProfile(Context ctx) {
        if (ctx == null || IntegrityGuard.isTampered(ctx)) return;
        HookResolver.putGlobalIfChanged(ctx.getContentResolver(), GLOBAL_GPU_CFG_KEY, "off");
        HookResolver.writeBridgeFileAsync(ctx, GPU_CFG_FILENAME, "off\n");
    }

    private static int readSavedGpuMode(ClassLoader cl, Context ctx, String pkg) {
        try {
            Class<?> mCls = HookResolver.findClass(cl, "com.vivo.common.utils.m");
            Object res = HookResolver.callStatic(mCls, "Y", new Class<?>[]{Context.class, String.class}, ctx, pkg);
            if (res instanceof Integer) return (Integer) res;
        } catch (Throwable ignored) {}
        return 0;
    }

    private static String safeStr(String s) {
        return s == null ? "" : s.trim();
    }

    private static String sanitize(String s) {
        return safeStr(s).replace("|", "").replace("\n", "").replace("\r", "");
    }
}
