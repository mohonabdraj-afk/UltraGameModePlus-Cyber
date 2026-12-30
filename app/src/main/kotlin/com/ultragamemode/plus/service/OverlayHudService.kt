/*
 * Ultra Game Mode+ Ultimate — Floating Performance HUD & FPS Session Recorder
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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.ActivityLog
import com.ultragamemode.plus.core.BypassController
import com.ultragamemode.plus.core.FpsSessionRecord
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight, draggable Floating Performance HUD & FPS Session Recorder.
 *
 * Modes:
 *  - "fps"     : Ultra-compact FPS + Rec indicator pill
 *  - "compact" : FPS • Temp • Direct Drive Power (W)
 *  - "gaming"  : FPS • CPU MHz • GPU MHz • Temp • RAM • Power (W)
 *
 * Double-tap the floating HUD pill to start/stop recording an FPS session!
 */
class OverlayHudService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wm: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var titleLine: TextView? = null
    private var detailLine: TextView? = null
    private var pollJob: Job? = null

    private var hudMode: String = "gaming"
    private var hudAlpha: Float = 0.82f

    // FPS Session recording state
    private var recording = false
    private var recStartMs = 0L
    private val fpsSamples = mutableListOf<Int>()
    private var peakCpuC = 0f
    private var peakBattC = 0f
    private var lastTapMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finalizeRecordingIfActive()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TOGGLE_RECORD) {
            toggleRecording()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        hudMode = intent?.getStringExtra(EXTRA_MODE) ?: hudMode
        hudAlpha = intent?.getFloatExtra(EXTRA_ALPHA, hudAlpha)?.coerceIn(0.35f, 0.96f) ?: hudAlpha
        _activeMode.value = hudMode

        val notif = buildNotif()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this, NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }

        attachOrUpdateOverlay()
        _running.value = true

        if (pollJob?.isActive != true) {
            pollJob = scope.launch { updateLoop() }
        }
        return START_NOT_STICKY
    }

    private fun attachOrUpdateOverlay() {
        val windowManager = getSystemService(WindowManager::class.java) ?: return
        wm = windowManager

        if (rootView == null) {
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 14, 24, 14)
                background = GradientDrawable().apply {
                    cornerRadius = 32f
                    setColor(Color.argb((hudAlpha * 235).toInt(), 12, 14, 20))
                    setStroke(2, Color.argb(90, 90, 165, 255))
                }
            }
            val tvTop = TextView(this).apply {
                setTextColor(Color.parseColor("#34D399"))
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                text = "HUD • -- FPS"
            }
            val tvSub = TextView(this).apply {
                setTextColor(Color.parseColor("#E5E7EB"))
                textSize = 10.5f
                typeface = Typeface.MONOSPACE
                text = "CPU -- • GPU -- • --°C"
            }
            container.addView(tvTop)
            container.addView(tvSub)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 28
                y = 130
            }

            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
            container.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY
                        startX = params.x; startY = params.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (abs(dx) > 6 || abs(dy) > 6) moved = true
                        params.x = startX + dx
                        params.y = startY + dy
                        runCatching { windowManager.updateViewLayout(container, params) }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapMs < 400L) {
                                toggleRecording()
                                lastTapMs = 0L
                            } else {
                                lastTapMs = now
                            }
                        }
                        true
                    }
                    else -> false
                }
            }

            runCatching { windowManager.addView(container, params) }
            rootView = container
            titleLine = tvTop
            detailLine = tvSub
        } else {
            (rootView?.background as? GradientDrawable)?.setColor(
                Color.argb((hudAlpha * 235).toInt(), 12, 14, 20)
            )
        }
        detailLine?.visibility = if (hudMode == "fps") android.view.View.GONE else android.view.View.VISIBLE
    }

    private fun toggleRecording() {
        if (!recording) {
            recording = true
            recStartMs = System.currentTimeMillis()
            fpsSamples.clear()
            peakCpuC = 0f
            peakBattC = 0f
            _isRecording.value = true
            ActivityLog.add("FPS", "Started FPS session recording (double-tap HUD to stop)")
        } else {
            finalizeRecordingIfActive()
        }
    }

    private fun finalizeRecordingIfActive() {
        if (!recording) return
        recording = false
        _isRecording.value = false
        val durSec = ((System.currentTimeMillis() - recStartMs) / 1000L).toInt().coerceAtLeast(1)
        val samples = fpsSamples.filter { it > 0 }
        if (samples.isNotEmpty()) {
            val sorted = samples.sorted()
            val avg = samples.average().toFloat()
            val low1Idx = (sorted.size * 0.01).toInt().coerceIn(0, sorted.lastIndex)
            val low1 = sorted.take((low1Idx + 1).coerceAtLeast(1)).average().toFloat()
            val rec = FpsSessionRecord(
                id = System.currentTimeMillis(),
                startedAt = recStartMs,
                durationSec = durSec,
                avgFps = avg,
                low1PctFps = low1,
                minFps = sorted.first(),
                maxFps = sorted.last(),
                peakCpuC = peakCpuC,
                peakBattC = peakBattC,
                sampleCount = samples.size
            )
            HardwareTuner.saveFpsSession(applicationContext, rec)
        }
        fpsSamples.clear()
    }

    private suspend fun updateLoop() {
        while (scope.isActive) {
            val hw = HardwareTuner.scanHardware(includeDisplayModes = false)
            val fps = HardwareTuner.sampleSurfaceFlingerFps()
            val pwr = BypassController.telemetry.value

            val displayFps = if (fps > 0) fps else hw.activeDisplayHz
            val topCpuMhz = hw.clusters.maxOfOrNull { it.curMhz } ?: 0
            val cpuC = hw.cpuTempC
            val battC = pwr.tempC.toFloat()

            if (recording) {
                if (fps > 0) fpsSamples += fps
                if (cpuC > peakCpuC) peakCpuC = cpuC
                if (battC > peakBattC) peakBattC = battC
            }

            val recTag = if (recording) " ●REC" else ""
            val bpTag = if (pwr.bypassEnabled) " ⚡DD" else ""
            val topText = when (hudMode) {
                "fps" -> "$displayFps FPS$recTag"
                "compact" -> String.format(Locale.US, "%d FPS • %.0f°C • %.1fW%s%s", displayFps, cpuC, pwr.batteryWatts, bpTag, recTag)
                else -> String.format(Locale.US, "%d FPS • %dHz • %.1fW%s%s", displayFps, hw.activeDisplayHz, pwr.batteryWatts, bpTag, recTag)
            }
            val subText = when (hudMode) {
                "compact" -> String.format(Locale.US, "CPU %dMHz • GPU %dMHz (%d%%)", topCpuMhz, hw.gpu.curMhz, hw.gpu.loadPct)
                else -> String.format(
                    Locale.US,
                    "CPU %dMHz • GPU %dMHz %d%%\n%.0f°C CPU • %.1f°C BAT • %.1fGB",
                    topCpuMhz, hw.gpu.curMhz, hw.gpu.loadPct, cpuC, battC, hw.ramUsedGb
                )
            }

            withContext(Dispatchers.Main) {
                titleLine?.text = topText
                titleLine?.setTextColor(
                    when {
                        recording -> Color.parseColor("#F87171")
                        cpuC >= 90f -> Color.parseColor("#FB923C")
                        else -> Color.parseColor("#34D399")
                    }
                )
                if (hudMode != "fps") {
                    detailLine?.text = subText
                }
            }
            delay(1_200L)
        }
    }

    override fun onDestroy() {
        finalizeRecordingIfActive()
        pollJob?.cancel()
        scope.cancel()
        rootView?.let { v -> runCatching { wm?.removeView(v) } }
        rootView = null
        _running.value = false
        _activeMode.value = "off"
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_hud_chan), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.fgs_subtype_overlay_hud)
                setShowBadge(false)
            }
        )
    }

    private fun buildNotif(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 30, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 31, Intent(this, OverlayHudService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val recIntent = PendingIntent.getService(
            this, 32, Intent(this, OverlayHudService::class.java).apply { action = ACTION_TOGGLE_RECORD },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_bypass)
            .setContentTitle(getString(R.string.notif_hud_title))
            .setContentText(getString(R.string.notif_hud_body))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_rec_fps), recIntent)
            .addAction(0, getString(R.string.notif_action_close_hud), stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.ultragamemode.plus.action.STOP_HUD"
        const val ACTION_TOGGLE_RECORD = "com.ultragamemode.plus.action.TOGGLE_REC_FPS"
        const val EXTRA_MODE = "hud_mode"
        const val EXTRA_ALPHA = "hud_alpha"
        private const val CHANNEL_ID = "ugm_hud_channel"
        private const val NOTIF_ID = 2201

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        private val _activeMode = MutableStateFlow("off")
        val activeMode: StateFlow<String> = _activeMode.asStateFlow()

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

        fun start(context: Context, mode: String, alpha: Float = 0.82f) {
            val intent = Intent(context.applicationContext, OverlayHudService::class.java).apply {
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_ALPHA, alpha)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(
                Intent(context.applicationContext, OverlayHudService::class.java)
            )
        }
    }
}
