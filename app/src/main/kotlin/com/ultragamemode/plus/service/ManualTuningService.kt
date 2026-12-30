/*
 * Ultra Game Mode+ Ultimate — Manual Tuning & Real-Temp Cutoff Watchdog Service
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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ultragamemode.plus.R
import com.ultragamemode.plus.UltraBridge
import com.ultragamemode.plus.core.HardwareTuner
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
import kotlin.math.max

/**
 * Runtime Manual Tuning Enforcement & Mandatory Real-Temp Thermal Cutoff Watchdog.
 *
 * Runs ONLY while Manual CPU/GPU Tuning or Manual Thermal Disable is active.
 * - Monitors genuine hardware CPU/GPU temperatures every 2 seconds.
 * - Forces emergency thermal restore + 50% clock reduction if peak >= cutoffC (default 105°C).
 * - Automatically pauses frequency enforcement while screen is OFF to avoid idle drain.
 * - One-tap "Stop & Restore Stock" right from the notification shade.
 */
class ManualTuningService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_AND_RESTORE) {
            scope.launch {
                HardwareTuner.stopAllAndRestoreStock(applicationContext)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val notif = buildNotif(0f, 0f, resolveCutoffC(), false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (watchJob?.isActive != true) {
            watchJob = scope.launch { watchdogLoop() }
        }
        return START_NOT_STICKY
    }

    private fun resolveCutoffC(): Int {
        val fromSpec = HardwareTuner.activeManualSpec.value?.thermalCutoffC
        if (fromSpec != null && fromSpec in 75..100) return fromSpec
        return UltraBridge.get("persist.ugm.thermal_cutoff_c", "90").toIntOrNull()?.coerceIn(75, 100) ?: 90
    }

    private suspend fun watchdogLoop() {
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        var tick = 0
        while (scope.isActive) {
            val active = HardwareTuner.manualActive.value || HardwareTuner.thermalBypassActive.value
            if (!active) {
                stopSelf()
                return
            }

            val cutoffC = resolveCutoffC()
            val recoveryC = (cutoffC - 10).coerceAtLeast(75)
            val (cpuC, gpuC) = HardwareTuner.readRealPeakTempC()
            val peak = max(cpuC, gpuC)

            if (peak >= cutoffC && !HardwareTuner.thermalCutoffTripped.value) {
                HardwareTuner.triggerThermalEmergencyCutoff(peak, cutoffC)
                postCutoffAlert(nm, peak, cutoffC)
            } else if (HardwareTuner.thermalCutoffTripped.value && peak > 0f && peak <= recoveryC) {
                val spec = HardwareTuner.activeManualSpec.value
                if (spec != null) {
                    HardwareTuner.applyManualTuning(spec)
                }
            } else if (!HardwareTuner.thermalCutoffTripped.value && HardwareTuner.manualActive.value) {
                val screenOn = pm?.isInteractive != false
                if (screenOn && tick % 2 == 0) {
                    HardwareTuner.reinforceActiveManualLocked()
                }
            }

            nm?.notify(NOTIF_ID, buildNotif(cpuC, gpuC, cutoffC, HardwareTuner.thermalCutoffTripped.value))
            tick++
            delay(2_000L)
        }
    }

    override fun onDestroy() {
        watchJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WATCH, getString(R.string.notif_mt_chan_watch), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.fgs_subtype_manual_tuning)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, getString(R.string.notif_mt_chan_alert), NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun buildNotif(cpuC: Float, gpuC: Float, cutoffC: Int, tripped: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 20,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 21,
            Intent(this, ManualTuningService::class.java).apply { action = ACTION_STOP_AND_RESTORE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            tripped -> getString(R.string.notif_mt_title_tripped)
            HardwareTuner.thermalBypassActive.value -> getString(R.string.notif_mt_title_thermal_off)
            else -> getString(R.string.notif_mt_title_active)
        }
        val body = getString(R.string.notif_mt_body_fmt, cpuC, gpuC, cutoffC)

        return NotificationCompat.Builder(this, CHANNEL_WATCH)
            .setSmallIcon(R.drawable.ic_qs_bypass)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_stop_restore), stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun postCutoffAlert(nm: NotificationManager?, peakC: Float, cutoffC: Int) {
        nm ?: return
        nm.notify(
            NOTIF_ID_ALERT,
            NotificationCompat.Builder(this, CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_qs_bypass)
                .setContentTitle(getString(R.string.notif_mt_cutoff_title_fmt, cutoffC))
                .setContentText(getString(R.string.notif_mt_cutoff_body_fmt, peakC))
                .setAutoCancel(true)
                .build()
        )
    }

    companion object {
        const val ACTION_STOP_AND_RESTORE = "com.ultragamemode.plus.action.STOP_MANUAL_RESTORE"
        private const val CHANNEL_WATCH = "ugm_manual_watchdog"
        private const val CHANNEL_ALERT = "ugm_thermal_alert"
        private const val NOTIF_ID = 2101
        private const val NOTIF_ID_ALERT = 2102

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context.applicationContext,
                Intent(context.applicationContext, ManualTuningService::class.java)
            )
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(
                Intent(context.applicationContext, ManualTuningService::class.java)
            )
        }
    }
}
