/*
 * Ultra Game Mode+ Ultimate — Passive Boot Asset Deployer
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.ultragamemode.plus.security.IntegrityGuard;

/**
 * Zero-Magisk boot receiver: deploys the engine script & config on boot/upgrade
 * without leaving a background daemon running. The hardware engine auto-starts
 * strictly when an Ultra Game Mode game starts, and stays OFF otherwise.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            Log.i(UltraConf.TAG, "BootReceiver triggered (" + action + ") — deploying engine assets (auto-standby)");
            final Context appCtx = context.getApplicationContext();
            if (IntegrityGuard.isTampered(appCtx)) {
                Log.w(UltraConf.TAG, "BootReceiver aborted: integrity verification failed.");
                return;
            }
            final PendingResult pending = goAsync();
            UltraBridge.initForBackground(appCtx);
            UltraBridge.deployAndSyncWithoutStartingAsync(appCtx, ok -> {
                Log.i(UltraConf.TAG, "Boot deploy & sync result=" + ok);
                try { pending.finish(); } catch (Throwable ignored) {}
            });
        }
    }
}
