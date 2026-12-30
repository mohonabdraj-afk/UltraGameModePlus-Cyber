/*
 * Ultra Game Mode+ Ultimate — GameBar Hardware Direct Drive Hook
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.hooks;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.provider.Settings;
import android.widget.Toast;

import com.ultragamemode.plus.DeviceCapabilities;
import com.ultragamemode.plus.UltraConf;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.StrVault;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * GameBar Hardware Direct Drive Hook (v10.0 Ultimate):
 *
 * Intercepts Vivo GameCube's native DirectChargeController (if.c) so tapping the
 * Bypass Charging / Direct Power Supply icon in the GameBar activates our true hardware
 * Direct Drive bypass (/sys/class/cms_class/disable_charge) with mandatory USB + >=25%
 * battery safety guardrails and 5-second watchdog, keeping the GameBar icon 100% synced!
 *
 * Non-destructive: when disabled in Ultra Game Mode+ settings, GameBar behaves 100% natively.
 */
public final class BypassChargeHook {
    public static final String ACTION_HW_BYPASS = StrVault.s(StrVault.ACTION_HW_BYPASS);
    public static final String GLOBAL_HW_BYPASS_ACTIVE = "ugm_hw_bypass_active";
    private static final int MIN_SAFE_BATTERY_PCT = 25;

    private BypassChargeHook() {}

    private static boolean hwGamebarRoutingOn() {
        DeviceCapabilities caps = DeviceCapabilities.detect(null);
        boolean compat = UltraConf.getBool("persist.ugm.compat_bypass", false);
        return (caps.hasDirectDriveNode || caps.hasBypassCharge || compat)
                && UltraConf.getBool("persist.ugm.hw_bypass_gamebar", caps.hasDirectDriveNode);
    }

    private static boolean autoOffOnExit() {
        return UltraConf.getBool("persist.ugm.hw_bypass_auto_off_exit", false);
    }

    public static void hookGameCube(XposedModule mod, ClassLoader cl) {
        // Ensure GAME_DIRECT_CHARGE (Bypass Charging / Direct Power Supply) is always exposed in Vivo GameBar
        HookResolver.hookReturnTrue(mod, cl, "com.vivo.common.a", "I0",
                () -> hwGamebarRoutingOn() || UltraConf.getBool("persist.ugm.bypass_charge", true));

        // Resolve DirectChargeController safely (df.c in GameCube 15.0.08+, if.c in older builds)
        Class<?> dcCls = null;
        String dcName = null;
        for (String cand : new String[]{"df.c", "if.c"}) {
            Class<?> c = HookResolver.findClass(cl, cand);
            if (c != null
                    && HookResolver.findDeclaredMethod(c, "isOpen") != null
                    && HookResolver.findDeclaredMethod(c, "n0", boolean.class, boolean.class, boolean.class) != null) {
                dcCls = c;
                dcName = cand;
                break;
            }
        }
        if (dcCls == null) {
            HookResolver.log("BypassChargeHook: DirectChargeController (df.c/if.c) not found on this ROM, skipping.");
            return;
        }

        // 1. Intercept top-level GameBar Direct Charge icon tap: p0(boolean wantOpen, ai.e/fi.e callback)
        Class<?> cbCls = HookResolver.findFirstClass(cl, "ai.e", "fi.e");
        Method p0Method = cbCls != null
                ? HookResolver.findDeclaredMethod(dcCls, "p0", boolean.class, cbCls)
                : null;
        if (p0Method == null) {
            for (Method m : dcCls.getDeclaredMethods()) {
                if ("p0".equals(m.getName()) && m.getParameterCount() == 2
                        && m.getParameterTypes()[0] == boolean.class) {
                    if (HookResolver.isHookable(m)) {
                        m.setAccessible(true);
                        p0Method = m;
                        break;
                    }
                }
            }
        }
        if (p0Method != null) {
            HookResolver.hook(mod, p0Method, chain -> {
                if (!hwGamebarRoutingOn()) return chain.proceed();
                Object self = chain.getThisObject();
                boolean wantOpen = Boolean.TRUE.equals(chain.getArg(0));
                Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(self, "a"));
                if (ctx == null || IntegrityGuard.isTampered(ctx)) return chain.proceed();

                if (wantOpen) {
                    BatterySnapshot batt = readLiveBattery(ctx, self);
                    if (!batt.plugged) {
                        showMainToast(ctx, "Direct Drive refused: Plug in USB charger first");
                        publishGameBarIcon(cl, ctx, false);
                        return null;
                    }
                    if (batt.level >= 0 && batt.level < MIN_SAFE_BATTERY_PCT) {
                        showMainToast(ctx, "Direct Drive refused: Battery (" + batt.level + "%) below 25% safety floor");
                        publishGameBarIcon(cl, ctx, false);
                        return null;
                    }
                    publishGameBarIcon(cl, ctx, true);
                    sendHwBypassBroadcast(ctx, true, "gamebar");
                    HookResolver.log("GameBar Direct Charge -> Hardware Direct Drive ON (batt=" + batt.level + "%)");
                } else {
                    publishGameBarIcon(cl, ctx, false);
                    sendHwBypassBroadcast(ctx, false, "gamebar");
                    HookResolver.log("GameBar Direct Charge -> Hardware Direct Drive OFF");
                }
                return null;
            });
        }

        // 2. Intercept internal n0(boolean, boolean, boolean) and o0(boolean) so native software bypass doesn't fight hardware node
        HookResolver.hook(mod, cl, dcName, "n0", new Class<?>[]{boolean.class, boolean.class, boolean.class}, chain -> {
            if (!hwGamebarRoutingOn()) return chain.proceed();
            boolean isOpen = Boolean.TRUE.equals(chain.getArg(0));
            Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "a"));
            if (!isOpen && !autoOffOnExit()) {
                // Keep hardware bypass managed by our 5s BypassGuardService unless user opted into auto-off on game exit
                return null;
            }
            if (ctx != null) {
                publishGameBarIcon(cl, ctx, isOpen);
                sendHwBypassBroadcast(ctx, isOpen, "gamebar_internal");
            }
            return null;
        });

        HookResolver.hook(mod, cl, dcName, "o0", new Class<?>[]{boolean.class}, chain -> {
            if (!hwGamebarRoutingOn()) return chain.proceed();
            boolean isOpen = Boolean.TRUE.equals(chain.getArg(0));
            Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "a"));
            if (!isOpen && !autoOffOnExit()) {
                return null;
            }
            if (ctx != null) {
                publishGameBarIcon(cl, ctx, isOpen);
                sendHwBypassBroadcast(ctx, isOpen, "gamebar_global");
            }
            return null;
        });

        // 3. Synchronize GameBar icon state with live hardware Direct Drive status
        HookResolver.hook(mod, cl, dcName, "isOpen", new Class<?>[0], chain -> {
            if (!hwGamebarRoutingOn()) return chain.proceed();
            try {
                Context ctx = HookResolver.resolveAssistantCtx(cl, (Context) HookResolver.getField(chain.getThisObject(), "a"));
                if (ctx != null) {
                    int active = Settings.Global.getInt(ctx.getContentResolver(), GLOBAL_HW_BYPASS_ACTIVE, -1);
                    if (active == 1) return Boolean.TRUE;
                    if (active == 0) return Boolean.FALSE;
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });

        HookResolver.log("BypassChargeHook active on DirectChargeController (" + dcName + ").");
    }

    private static final class BatterySnapshot {
        final boolean plugged;
        final int level;
        BatterySnapshot(boolean plugged, int level) {
            this.plugged = plugged;
            this.level = level;
        }
    }

    private static BatterySnapshot readLiveBattery(Context ctx, Object controller) {
        try {
            Intent bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int pluggedInt = bi.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                int lvl = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int pct = (lvl >= 0 && scale > 0) ? Math.round((lvl * 100f) / scale) : -1;
                boolean isWiredOrAc = pluggedInt > 0 && pluggedInt != BatteryManager.BATTERY_PLUGGED_WIRELESS;
                return new BatterySnapshot(isWiredOrAc, pct);
            }
        } catch (Throwable ignored) {}
        boolean f = Boolean.TRUE.equals(HookResolver.getField(controller, "f"));
        int g = HookResolver.getIntField(controller, -1, "g");
        return new BatterySnapshot(f, g);
    }

    private static void publishGameBarIcon(ClassLoader cl, Context ctx, boolean on) {
        try {
            HookResolver.putGlobalIfChanged(ctx.getContentResolver(), GLOBAL_HW_BYPASS_ACTIVE, on ? "1" : "0");
            Class<?> spCls = HookResolver.findClass(cl, "com.vivo.common.b");
            if (spCls != null) {
                HookResolver.callStatic(spCls, "c",
                        new Class<?>[]{Context.class, String.class, String.class, Object.class},
                        ctx, "gamemode_status", "key_assistant_direct_charge_switch", Boolean.valueOf(on));
            }
            Class<?> evCls = HookResolver.findClass(cl, "com.vivo.gameassistant.entity.UpdateItemStateEvent");
            Class<?> typeCls = HookResolver.findClass(cl,
                    "com.vivo.gameassistant.homegui.sideslide.controlcenter.switches.model.QuickSwitchItemType");
            Class<?> busCls = null;
            for (String bName : new String[]{"rq.c", "iq.c"}) {
                Class<?> cand = HookResolver.findClass(cl, bName);
                Method cm = cand != null ? HookResolver.findDeclaredMethod(cand, "c") : null;
                if (cm != null && cm.getReturnType() == cand
                        && HookResolver.findDeclaredMethod(cand, "j", Object.class) != null) {
                    busCls = cand;
                    break;
                }
            }
            if (evCls != null && typeCls != null && busCls != null) {
                Object ev = HookResolver.newInstance(evCls, new Class<?>[0]);
                Object itemType = HookResolver.getStaticField(typeCls, "GAME_DIRECT_CHARGE");
                Object bus = HookResolver.callStaticNoArg(busCls, "c");
                if (ev != null && itemType != null && bus != null) {
                    HookResolver.call(ev, "setType", new Class<?>[]{typeCls}, itemType);
                    HookResolver.call(ev, "setState", new Class<?>[]{boolean.class}, Boolean.valueOf(on));
                    HookResolver.call(bus, "j", new Class<?>[]{Object.class}, ev);
                }
            }
        } catch (Throwable t) {
            HookResolver.warn("publishGameBarIcon skip", t);
        }
    }

    private static void sendHwBypassBroadcast(Context ctx, boolean enable, String source) {
        if (ctx == null || IntegrityGuard.isTampered(ctx)) return;
        try {
            Intent intent = new Intent(ACTION_HW_BYPASS);
            intent.setComponent(new ComponentName(
                    StrVault.s(StrVault.PKG_SELF), StrVault.s(StrVault.CLS_TRIGGER_RECEIVER)));
            intent.putExtra("enable", enable);
            intent.putExtra("source", source);
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable t) {
            HookResolver.warn("sendHwBypassBroadcast err", t);
        }
    }

    private static void showMainToast(Context ctx, String msg) {
        HookResolver.postMain(() -> {
            try {
                Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        }, 0L);
    }
}
