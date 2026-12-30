/*
 * Ultra Game Mode+ Ultimate — Event-Driven Lifecycle & Direct Drive Trigger Receiver
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.ultragamemode.plus.core.BypassBridge;
import com.ultragamemode.plus.hooks.BypassChargeHook;
import com.ultragamemode.plus.security.IntegrityGuard;
import com.ultragamemode.plus.security.StrVault;

/**
 * Event-driven Ultra Game Mode+ lifecycle & GameBar Direct Drive trigger receiver.
 *
 * 1. ACTION_GAME_STATE: Auto-starts/stops root hardware engine when Ultra Game Mode games start/exit.
 * 2. ACTION_HW_BYPASS: Invoked by BypassChargeHook when user taps Bypass Charging in the GameBar,
 *    routing straight to true hardware Direct Drive (/sys/class/cms_class/disable_charge) with safety guardrails.
 */
public class EngineTriggerReceiver extends BroadcastReceiver {
    public static final String ACTION_GAME_STATE = StrVault.s(StrVault.ACTION_GAME_STATE);
    public static final String EXTRA_IN_GAME = "in_game";
    public static final String EXTRA_PKG = "pkg";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (action == null) return;

        final Context appCtx = context.getApplicationContext();
        if (IntegrityGuard.isTampered(appCtx)) {
            Log.w(UltraConf.TAG, "EngineTriggerReceiver blocked: integrity verification failed.");
            return;
        }
        final PendingResult pending = goAsync();
        UltraBridge.initForBackground(appCtx);

        if (BypassChargeHook.ACTION_HW_BYPASS.equals(action)) {
            final boolean enable = intent.getBooleanExtra("enable", false);
            final String source = intent.getStringExtra("source");
            Log.i(UltraConf.TAG, "GameBar Hardware Direct Drive request -> enable=" + enable + " (" + source + ")");
            BypassBridge.toggleFromBroadcast(appCtx, enable, () -> {
                try { pending.finish(); } catch (Throwable ignored) {}
            });
            return;
        }

        if (ACTION_GAME_STATE.equals(action)) {
            final boolean inGame = intent.getBooleanExtra(EXTRA_IN_GAME, false);
            final String pkg = intent.getStringExtra(EXTRA_PKG);
            if (inGame) {
                Log.i(UltraConf.TAG, "Ultra Game Mode entered (" + (pkg != null ? pkg : "unknown") + ") -> auto-starting engine");
                UltraBridge.autoStartEngineForGameAsync(appCtx, pkg, ok -> {
                    Log.i(UltraConf.TAG, "Auto-start engine result=" + ok);
                    try { pending.finish(); } catch (Throwable ignored) {}
                });
            } else {
                Log.i(UltraConf.TAG, "Ultra Game Mode exited -> auto-stopping engine");
                UltraBridge.autoStopEngineAsync(ok -> {
                    Log.i(UltraConf.TAG, "Auto-stop engine result=" + ok);
                    try { pending.finish(); } catch (Throwable ignored) {}
                });
            }
            return;
        }

        try { pending.finish(); } catch (Throwable ignored) {}
    }
}
