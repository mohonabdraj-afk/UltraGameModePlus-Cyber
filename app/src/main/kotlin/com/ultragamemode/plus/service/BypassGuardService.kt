/*
 * Ultra Game Mode+ Ultimate — Direct Drive 250ms Safety Watchdog Service
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.BypassController
import com.ultragamemode.plus.core.BypassVerificationState
import com.ultragamemode.plus.core.PowerTelemetry
import com.ultragamemode.plus.core.SysfsPaths
import com.ultragamemode.plus.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Lightweight 5-second safety watchdog for Direct Drive Hardware Bypass & optional Charge Limit.
 * Runs ONLY while bypass or charge limit is active; NEVER starts at boot.
 */
class BypassGuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISABLE_BYPASS) {
            scope.launch {
                BypassController.setBypassEnabled(applicationContext, false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val initialNotif = buildOngoingNotification(BypassController.telemetry.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID_GUARD,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID_GUARD, initialNotif)
        }

        BypassController.setGuardRunning(true)

        if (monitorJob?.isActive != true) {
            monitorJob = scope.launch { runSafetyWatchdogLoop() }
        }
        return START_NOT_STICKY
    }

    private suspend fun runSafetyWatchdogLoop() {
        val nm = getSystemService(NotificationManager::class.java)
        var tick = 0
        while (scope.isActive) {
            val isFullTick = (tick % SysfsPaths.GUARD_NOTIF_TICKS == 0)
            tick++

            if (!isFullTick && BypassController.manualBypassDesired.value) {
                val (usbOnline, cap) = BypassController.fastGuardTick()
                if (!usbOnline) {
                    val reason = getString(R.string.notif_dd_reason_unplugged)
                    BypassController.forceSafeDisable(applicationContext, reason)
                    postSafetyAlert(nm, reason)
                    stopSelf()
                    return
                }
                if (cap in 0 until SysfsPaths.MIN_SAFE_CAPACITY) {
                    val reason = getString(R.string.notif_dd_reason_low_batt_fmt, cap, SysfsPaths.MIN_SAFE_CAPACITY)
                    BypassController.forceSafeDisable(applicationContext, reason)
                    postSafetyAlert(nm, reason)
                    stopSelf()
                    return
                }
                delay(SysfsPaths.GUARD_CHECK_INTERVAL_MS)
                continue
            }

            val t = BypassController.readTelemetry()
            val limitEnabled = BypassController.isChargeLimitEnabled(applicationContext)
            val limitPct = BypassController.getChargeLimitPct(applicationContext)
            val resumeMargin = BypassController.getChargeResumeMargin(applicationContext)

            // Guardrail 1: Charger unplugged
            if (!t.usbOnline) {
                if (t.bypassEnabled) {
                    val reason = getString(R.string.notif_dd_reason_unplugged)
                    BypassController.forceSafeDisable(applicationContext, reason)
                    postSafetyAlert(nm, reason)
                }
                stopSelf()
                return
            }

            // Guardrail 2: Battery capacity < 25%
            if (t.bypassEnabled && t.capacity in 0 until SysfsPaths.MIN_SAFE_CAPACITY) {
                val reason = getString(R.string.notif_dd_reason_low_batt_fmt, t.capacity, SysfsPaths.MIN_SAFE_CAPACITY)
                BypassController.forceSafeDisable(applicationContext, reason)
                postSafetyAlert(nm, reason)
                stopSelf()
                return
            }

            if (BypassController.manualBypassDesired.value && !t.bypassEnabled && t.capacity >= SysfsPaths.MIN_SAFE_CAPACITY) {
                BypassController.reinforceBypassIfNeeded()
            } else if (limitEnabled && !BypassController.manualBypassDesired.value && t.capacity >= SysfsPaths.MIN_SAFE_CAPACITY) {
                if (t.capacity >= limitPct && !t.bypassEnabled) {
                    BypassController.setBypassEnabled(applicationContext, true, fromChargeLimit = true)
                } else if (t.capacity <= (limitPct - resumeMargin) && t.bypassEnabled) {
                    BypassController.setBypassEnabled(applicationContext, false, fromChargeLimit = true)
                }
            } else if (!t.bypassEnabled && !limitEnabled && !BypassController.manualBypassDesired.value) {
                stopSelf()
                return
            }

            nm?.notify(NOTIF_ID_GUARD, buildOngoingNotification(BypassController.telemetry.value))
            delay(SysfsPaths.GUARD_CHECK_INTERVAL_MS)
        }
    }

    override fun onDestroy() {
        BypassController.setGuardRunning(false)
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_GUARD, getString(R.string.notif_dd_chan_guard), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.fgs_subtype_bypass_guard)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, getString(R.string.notif_dd_chan_alert), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun buildOngoingNotification(t: PowerTelemetry): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 11,
            Intent(this, BypassGuardService::class.java).apply { action = ACTION_DISABLE_BYPASS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusTag = when {
            !t.bypassEnabled && BypassController.isChargeLimitEnabled(applicationContext) ->
                getString(R.string.notif_dd_charge_limit_fmt, BypassController.getChargeLimitPct(applicationContext))
            t.verificationState == BypassVerificationState.VERIFIED_BYPASS -> getString(R.string.pwr_status_verified)
            else -> getString(R.string.pwr_status_active)
        }
        val wattsStr = String.format(Locale.US, "%.1fW", t.batteryWatts)
        val maStr = String.format(Locale.US, "%.0f mA", t.absCurrentMa)
        val tempStr = String.format(Locale.US, "%.1f°C", t.tempC)
        val capStr = if (t.capacity >= 0) "${t.capacity}%" else "--%"

        return NotificationCompat.Builder(this, CHANNEL_GUARD)
            .setSmallIcon(R.drawable.ic_qs_bypass)
            .setContentTitle("$statusTag • $wattsStr ($maStr)")
            .setContentText(getString(R.string.notif_dd_body_fmt, capStr, tempStr))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_turn_off), stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun postSafetyAlert(nm: NotificationManager?, reason: String) {
        nm ?: return
        val openIntent = PendingIntent.getActivity(
            this, 12,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        nm.notify(
            NOTIF_ID_ALERT,
            NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_qs_bypass)
                .setContentTitle(getString(R.string.notif_dd_auto_disabled))
                .setContentText(reason)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
        )
    }

    companion object {
        const val ACTION_DISABLE_BYPASS = "com.ultragamemode.plus.action.DISABLE_BYPASS"
        private const val CHANNEL_GUARD = "ugm_bypass_guard"
        private const val CHANNEL_ALERT = "ugm_bypass_alert"
        private const val NOTIF_ID_GUARD = 2001
        private const val NOTIF_ID_ALERT = 2002

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context.applicationContext,
                Intent(context.applicationContext, BypassGuardService::class.java)
            )
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(
                Intent(context.applicationContext, BypassGuardService::class.java)
            )
        }
    }
}
