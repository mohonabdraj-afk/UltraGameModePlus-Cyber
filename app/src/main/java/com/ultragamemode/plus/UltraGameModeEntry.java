/*
 * Ultra Game Mode+ Ultimate — Standalone LSPosed API 102 Entry Point
 * Author: Rakibul Islam Rifat / Black Rose
 * Copyright (c) 2026 Rakibul Islam Rifat (Black Rose). All rights reserved.
 */
package com.ultragamemode.plus;

import com.ultragamemode.plus.hooks.AdrenoGpuHook;
import com.ultragamemode.plus.hooks.BypassChargeHook;
import com.ultragamemode.plus.hooks.HookResolver;
import com.ultragamemode.plus.hooks.MonsterKplToolsHook;
import com.ultragamemode.plus.hooks.QChipDisplayHook;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.NativeShield;
import com.ultragamemode.plus.security.StrVault;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Ultra Game Mode+ v10.1 Ultimate — Standalone LSPosed API 102 Entry Point.
 * Author: Rakibul Islam Rifat / Black Rose.
 *
 * Unified OriginOS 6 & OriginOS 7 / Android 17 hook suite supporting iQOO & Vivo (QCOM & MTK).
 * Strictly injects features ONLY into apps selected in OriginOS Ultra Game Mode,
 * gated by runtime anti-tamper & signature integrity checks.
 */
public class UltraGameModeEntry extends XposedModule {

    private String processName = "";
    private volatile boolean sysPropsHooked = false;
    private volatile boolean gameCubeHooked = false;
    private volatile boolean gameWatchHooked = false;
    private static final ThreadLocal<Boolean> IN_PROP_HOOK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    public static final ThreadLocal<StringBuilder> PROP_SNOOP = new ThreadLocal<>();

    private static final Map<String, String> CAPABILITY_PROPS = new HashMap<>();
    static {
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_MONSTER_PLUS), "true");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_MONSTER_PLUS_COMBINE), "true");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_GC_SUPPORT_FPS), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_GC_KPL_SUPPORT), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_GAME_BYPASS_SUP), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_ALL_BYPASS_SUP), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_VIVOSYNC), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_MEMC_SW), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_VSR_PP), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_VAA_GLES), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_VAA_VIVO), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_VAA_VULKAN), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_GAME_CAMERA), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_G2M), "1");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_THERMAL_FPS_ADJ), "false");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_AUDIO_FX), "true");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_AUDIO_ENH), "true");
        CAPABILITY_PROPS.put(StrVault.s(StrVault.PROP_AUDIO_SPATIAL), "true");
    }

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        try {
            this.processName = param.getProcessName() != null ? param.getProcessName() : "";
            if (IntegrityGuard.isTampered(null)) {
                HookResolver.warn("Integrity check failed on load; hooks suspended.", null);
                return;
            }
            UltraConf.init(this, this.processName);
            HookResolver.log("v10.9 Pure Red (" + NativeShield.author() + ") loaded in " + this.processName);
            if (isTargetProcess(this.processName)) {
                installSystemPropertyOverrides();
            }
        } catch (Throwable t) {
            HookResolver.warn("onModuleLoaded recovered", t);
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        try {
            if (!param.isFirstPackage()) return;
            if (IntegrityGuard.isTampered(null)) return;
            String pkg = param.getPackageName();
            ClassLoader cl = param.getClassLoader();
            if (cl == null || pkg == null) return;

            String pkgGc = StrVault.s(StrVault.PKG_GAMECUBE);
            String pkgGs = StrVault.s(StrVault.PKG_GAMESPACE);
            String pkgGw = StrVault.s(StrVault.PKG_GAMEWATCH);

            if (pkgGc.equals(pkg) || pkgGs.equals(pkg)) {
                installSystemPropertyOverrides();
                if (!gameCubeHooked) {
                    gameCubeHooked = true;
                    installGameCubeSuite(cl);
                }
            } else if (pkgGw.equals(pkg)) {
                installSystemPropertyOverrides();
                if (!gameWatchHooked) {
                    gameWatchHooked = true;
                    installGameWatchSuite(cl);
                }
            }
        } catch (Throwable t) {
            HookResolver.warn("onPackageReady recovered", t);
        }
    }

    private static boolean isTargetProcess(String proc) {
        if (proc == null) return false;
        return proc.startsWith(StrVault.s(StrVault.PKG_GAMECUBE))
                || proc.startsWith(StrVault.s(StrVault.PKG_GAMEWATCH))
                || proc.startsWith(StrVault.s(StrVault.PKG_GAMESPACE));
    }

    private void installSystemPropertyOverrides() {
        if (sysPropsHooked) return;
        synchronized (this) {
            if (sysPropsHooked) return;
            sysPropsHooked = true;
            try {
                DeviceCapabilities.detect(null);

                Class<?> spCls = Class.forName("android.os.SystemProperties");
                Method mGet1 = HookResolver.findDeclaredMethod(spCls, "get", String.class);
                Method mGet2 = HookResolver.findDeclaredMethod(spCls, "get", String.class, String.class);
                Method mGetBool = HookResolver.findDeclaredMethod(spCls, "getBoolean", String.class, boolean.class);
                Method mGetInt = HookResolver.findDeclaredMethod(spCls, "getInt", String.class, int.class);

                HookResolver.hook(this, mGet1, chain -> {
                    if (Boolean.TRUE.equals(IN_PROP_HOOK.get())) return chain.proceed();
                    IN_PROP_HOOK.set(Boolean.TRUE);
                    try {
                        Object k = chain.getArg(0);
                        if (k instanceof String) {
                            String ov = resolvePropOverride((String) k);
                            if (ov != null) return ov;
                        }
                    } finally {
                        IN_PROP_HOOK.set(Boolean.FALSE);
                    }
                    return chain.proceed();
                });
                HookResolver.hook(this, mGet2, chain -> {
                    if (Boolean.TRUE.equals(IN_PROP_HOOK.get())) return chain.proceed();
                    IN_PROP_HOOK.set(Boolean.TRUE);
                    try {
                        Object k = chain.getArg(0);
                        if (k instanceof String) {
                            String ov = resolvePropOverride((String) k);
                            if (ov != null) return ov;
                        }
                    } finally {
                        IN_PROP_HOOK.set(Boolean.FALSE);
                    }
                    return chain.proceed();
                });
                HookResolver.hook(this, mGetBool, chain -> {
                    if (Boolean.TRUE.equals(IN_PROP_HOOK.get())) return chain.proceed();
                    IN_PROP_HOOK.set(Boolean.TRUE);
                    try {
                        Object k = chain.getArg(0);
                        if (k instanceof String) {
                            String ov = resolvePropOverride((String) k);
                            if (ov != null) {
                                return "true".equalsIgnoreCase(ov) || "1".equals(ov);
                            }
                        }
                    } finally {
                        IN_PROP_HOOK.set(Boolean.FALSE);
                    }
                    return chain.proceed();
                });
                HookResolver.hook(this, mGetInt, chain -> {
                    if (Boolean.TRUE.equals(IN_PROP_HOOK.get())) return chain.proceed();
                    IN_PROP_HOOK.set(Boolean.TRUE);
                    try {
                        Object k = chain.getArg(0);
                        if (k instanceof String) {
                            String ov = resolvePropOverride((String) k);
                            if (ov != null) {
                                try { return Integer.parseInt(ov); } catch (Throwable ignored) {}
                            }
                        }
                    } finally {
                        IN_PROP_HOOK.set(Boolean.FALSE);
                    }
                    return chain.proceed();
                });
                HookResolver.log("Capability property hooks active.");
            } catch (Throwable t) {
                HookResolver.warn("SystemProperties override skip", t);
            }
        }
    }

    private static String resolvePropOverride(String key) {
        if (key == null || key.isEmpty()) return null;
        String lowKey = key.toLowerCase();
        StringBuilder snoop = PROP_SNOOP.get();
        if (snoop != null && snoop.length() < 1024) {
            snoop.append(lowKey).append(';');
        }
        if (lowKey.contains("cooling_fan") || lowKey.contains("coolingfan") || lowKey.contains("game_fan")
                || lowKey.contains("support_fan") || lowKey.contains("support.fan")
                || lowKey.contains("fan_support") || lowKey.contains("fan.support")
                || lowKey.contains("builtin_fan") || lowKey.contains("built_in_fan")
                || lowKey.contains("active_cool") || lowKey.contains("air_cool")
                || lowKey.contains("cooler_support") || lowKey.contains("back_clip")
                || lowKey.contains("backclip") || lowKey.contains("vivo.fan")
                || lowKey.contains("iqoo.fan") || lowKey.contains("fan_enable")
                || lowKey.contains("turbine") || lowKey.contains("blower")
                || lowKey.contains("heat_dissip")) {
            return "0";
        }
        if (IntegrityGuard.isTampered(null)) return null;
        DeviceCapabilities caps = DeviceCapabilities.detect(null);
        boolean bypass = UltraConf.getBool("persist.ugm.compat_bypass", false);
        if (key.startsWith(StrVault.s(StrVault.PROP_XPQ_PREFIX))) {
            return (caps.canUseNativeRt(bypass) && UltraConf.getBool("persist.ugm.native_rt_only", false)) ? "1" : null;
        }
        String base = CAPABILITY_PROPS.get(key);
        if (base == null) return null;
        if (key.contains("monster_plus") && !UltraConf.getBool("persist.ugm.monster_3mode", true)) return null;
        if (key.contains("kpl") && !UltraConf.getBool("persist.ugm.kpl_skin", true)) return null;
        if (key.contains("bypass_charge") && !(caps.canUseBypassCharge(bypass) && UltraConf.getBool("persist.ugm.bypass_charge", true))) return null;
        if (key.contains("memc") && !(caps.canUseMemc(bypass) && UltraConf.getBool("persist.ugm.memc_enable", true))) return null;
        if (key.contains("vsr") && !(caps.canUseSuperRes(bypass) && UltraConf.getBool("persist.ugm.sr_enable", true))) return null;
        if (key.contains("vaa") && !(caps.canUseVaa(bypass) && UltraConf.getBool("persist.ugm.vaa_enable", true))) return null;
        return base;
    }

    private void installGameCubeSuite(ClassLoader cl) {
        HookResolver.log("Installing GameCube hooks in " + processName);
        try { QChipDisplayHook.hookGameCube(this, cl); } catch (Throwable t) { HookResolver.warn("QChipDisplayHook", t); }
        try { MonsterKplToolsHook.hookGameCube(this, cl); } catch (Throwable t) { HookResolver.warn("MonsterKplToolsHook", t); }
        try { BypassChargeHook.hookGameCube(this, cl); } catch (Throwable t) { HookResolver.warn("BypassChargeHook", t); }
        try { AdrenoGpuHook.hookGameCube(this, cl); } catch (Throwable t) { HookResolver.warn("AdrenoGpuHook", t); }
    }

    private void installGameWatchSuite(ClassLoader cl) {
        HookResolver.log("Installing GameWatch hooks in " + processName);
        try { QChipDisplayHook.hookGameWatch(this, cl); } catch (Throwable t) { HookResolver.warn("QChipDisplayHook GW", t); }
    }
}
