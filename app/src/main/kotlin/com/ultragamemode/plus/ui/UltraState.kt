/*
 * Ultra Game Mode+ Ultimate — Reactive UI State & Lifecycle-Safe Hardware Coordinator
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ultragamemode.plus.DeviceCapabilities
import com.ultragamemode.plus.R
import com.ultragamemode.plus.UltraBridge
import com.ultragamemode.plus.core.BypassController
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.core.LocaleHelper
import com.ultragamemode.plus.core.ManualTuningSpec
import com.ultragamemode.plus.core.SysfsPaths
import com.ultragamemode.plus.core.ToggleResult
import com.ultragamemode.plus.security.IntegrityGuard
import com.ultragamemode.plus.service.ManualTuningService
import com.ultragamemode.plus.service.OverlayHudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

@Stable
class UltraState(val appContext: Context) {

    val capabilities: DeviceCapabilities = DeviceCapabilities.detect(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var integrityReport by mutableStateOf(IntegrityGuard.verify(appContext))
        private set
    var selectedLanguageTag by mutableStateOf(LocaleHelper.getSelectedTag(appContext))
        private set

    var isLspActive by mutableStateOf(false)
        private set
    var frameworkInfo by mutableStateOf(str(R.string.env_not_active))
        private set
    var isRootChecked by mutableStateOf(false)
        private set
    var isRootAvailable by mutableStateOf(false)
        private set
    var rootLabel by mutableStateOf(str(R.string.env_root_checking))
        private set
    var revision by mutableIntStateOf(0)
        private set
    var keepScreenOn by mutableStateOf(false)
    var hudOpacity by mutableFloatStateOf(0.82f)
    var chargeLimitEnabled by mutableStateOf(false)
    var chargeLimitPct by mutableIntStateOf(80)
    var hasOriginalHwBackup by mutableStateOf(false)

    var telemetry by mutableStateOf(
        UltraBridge.TelemetrySnapshot(
            false, "", "OFF", "stock", "overdrive", false, "",
            0, "...", android.os.Build.MODEL, "OriginOS", "Auto",
            "", 0, 0, 34.0f, 40
        )
    )
        private set

    private val cache = mutableStateMapOf<String, String>()
    private val lastWriteAt = HashMap<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pollInFlight = AtomicBoolean(false)
    private var pollJob: Job? = null
    private var polling = false
    private var pollCount = 0

    private val pollTask = object : Runnable {
        override fun run() {
            if (!polling) return
            UltraBridge.readTelemetryAsync { snap -> telemetry = snap }
            if (pollInFlight.compareAndSet(false, true)) {
                val scanModes = (pollCount == 0)
                pollCount++
                pollJob = scope.launch {
                    try {
                        BypassController.readTelemetry()
                        HardwareTuner.scanHardware(includeDisplayModes = scanModes)
                    } finally {
                        pollInFlight.set(false)
                    }
                }
            }
            mainHandler.postDelayed(this, 2000L)
        }
    }

    init {
        try {
            val defs = UltraBridge.buildResetDefaults()
            for ((k, v) in defs) cache[k] = v
        } catch (_: Throwable) {}
        // Load persisted preferences strictly on Dispatchers.IO (zero main-thread disk I/O)
        scope.launch {
            val clEnabled = BypassController.isChargeLimitEnabled(appContext)
            val clPct = BypassController.getChargeLimitPct(appContext)
            val hasBkp = HardwareTuner.hasOriginalBackup(appContext)
            HardwareTuner.loadFpsSessions(appContext)
            val rep = IntegrityGuard.verify(appContext)
            withContext(Dispatchers.Main) {
                chargeLimitEnabled = clEnabled
                chargeLimitPct = clPct
                hasOriginalHwBackup = hasBkp
                integrityReport = rep
            }
        }
    }

    fun start() {
        selectedLanguageTag = LocaleHelper.getSelectedTag(appContext)
        UltraBridge.init(appContext) {
            val wasLsp = isLspActive
            refreshBridgeStatus()
            if (!wasLsp && isLspActive) reloadAll()
        }
        refreshBridgeStatus()
        reloadAll()
        scope.launch {
            val rep = IntegrityGuard.verify(appContext)
            withContext(Dispatchers.Main) { integrityReport = rep }
            if (rep.isUntampered()) {
                BypassController.syncGuardIfNeeded(appContext)
                HardwareTuner.scanHardware(includeDisplayModes = true)
            }
        }
        if (!polling) {
            polling = true
            pollCount = 0
            mainHandler.post(pollTask)
        }
    }

    fun stop() {
        polling = false
        mainHandler.removeCallbacks(pollTask)
        pollJob?.cancel()
        pollInFlight.set(false)
        UltraBridge.clearListener()
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    fun changeLanguage(activityOrCtx: Context, tag: String) {
        selectedLanguageTag = tag
        LocaleHelper.applyLanguage(activityOrCtx, tag)
    }

    fun refreshNow() {
        refreshBridgeStatus()
        scope.launch {
            val rep = IntegrityGuard.verify(appContext)
            withContext(Dispatchers.Main) { integrityReport = rep }
            if (rep.isUntampered()) {
                BypassController.syncGuardIfNeeded(appContext)
                HardwareTuner.scanHardware(includeDisplayModes = true)
            }
        }
    }

    fun refreshBridgeStatus() {
        isLspActive = UltraBridge.isLspActive()
        frameworkInfo = UltraBridge.getFrameworkInfo()
        isRootChecked = UltraBridge.isRootChecked()
        isRootAvailable = UltraBridge.isRootAvailable()
        rootLabel = UltraBridge.getRootLabel()
    }

    fun reloadAll() {
        val defs = UltraBridge.buildResetDefaults()
        for (k in UltraBridge.ALL_KEYS) {
            cache[k] = UltraBridge.get(k, defs[k] ?: "")
        }
        revision++
    }

    fun getString(key: String, def: String): String {
        val v = cache[key]
        return if (!v.isNullOrEmpty()) v else def
    }

    fun getBool(key: String, def: Boolean): Boolean {
        val s = getString(key, if (def) "1" else "0").trim()
        return !(s == "0" || s.equals("false", ignoreCase = true))
    }

    fun getFloat(key: String, def: Float): Float {
        val v = getString(key, def.toString()).trim().toFloatOrNull()
        return if (v == null || v.isNaN()) def else v
    }

    fun getInt(key: String, def: Int): Int =
        getString(key, def.toString()).trim().toIntOrNull() ?: def

    private fun checkIntegrityOrWarn(): Boolean {
        if (!integrityReport.isUntampered()) {
            toast(str(R.string.toast_blocked_tamper))
            return false
        }
        return true
    }

    fun setBool(key: String, value: Boolean): Boolean {
        if (!checkIntegrityOrWarn()) return false
        val strVal = if (value) "1" else "0"
        cache[key] = strVal
        val ok = UltraBridge.set(key, strVal)
        if (!ok) {
            cache[key] = if (value) "0" else "1"
            toast(str(R.string.toast_write_failed))
        } else if (key == "persist.ugm.max_touch_rate" && !value) {
            applyTouchTier("stock")
        }
        return ok
    }

    fun setString(key: String, value: String): Boolean {
        if (key != "persist.ugm.theme_mode" && !checkIntegrityOrWarn()) return false
        val prev = cache[key]
        cache[key] = value
        val ok = UltraBridge.set(key, value)
        if (!ok) {
            if (prev != null) cache[key] = prev
            toast(str(R.string.toast_write_failed))
        }
        return ok
    }

    fun setSliderValue(key: String, value: String, isFinal: Boolean) {
        if (!integrityReport.isUntampered()) return
        cache[key] = value
        val now = SystemClock.uptimeMillis()
        val last = lastWriteAt[key] ?: 0L
        if (isFinal || (isLspActive && now - last >= 35L)) {
            lastWriteAt[key] = now
            UltraBridge.set(key, value)
        }
    }

    fun applyBatch(entries: Map<String, String>, msg: String) {
        if (!checkIntegrityOrWarn()) return
        UltraBridge.applyBatch(entries)
        for ((k, v) in entries) cache[k] = v
        revision++
        toast(msg)
    }

    fun isBypassMode(): Boolean = getBool("persist.ugm.compat_bypass", false)

    fun toggleDirectDrive(enable: Boolean) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            val res = BypassController.setBypassEnabled(appContext, enable)
            withContext(Dispatchers.Main) {
                when (res) {
                    ToggleResult.Enabled -> toast(str(R.string.toast_dd_on))
                    ToggleResult.Disabled -> toast(str(R.string.toast_dd_off))
                    ToggleResult.RefusedUnplugged -> toast(str(R.string.toast_dd_refused_unplugged))
                    is ToggleResult.RefusedLowBattery ->
                        toast(str(R.string.toast_dd_refused_low_batt_fmt, res.capacity, SysfsPaths.MIN_SAFE_CAPACITY))
                    ToggleResult.NoRoot -> toast(str(R.string.toast_root_required))
                    ToggleResult.NodeMissing -> toast(str(R.string.toast_dd_node_missing))
                    is ToggleResult.WriteFailed -> toast(str(R.string.toast_failed_fmt, res.detail))
                    ToggleResult.TamperBlocked -> toast(str(R.string.toast_blocked_tamper))
                }
            }
        }
    }

    fun updateChargeLimit(enabled: Boolean, pct: Int) {
        if (!checkIntegrityOrWarn()) return
        chargeLimitEnabled = enabled
        chargeLimitPct = pct.coerceIn(50, 95)
        BypassController.setChargeLimitConfig(appContext, chargeLimitEnabled, chargeLimitPct)
        toast(if (enabled) str(R.string.toast_charge_limit_on_fmt, chargeLimitPct) else str(R.string.toast_charge_limit_off))
    }

    fun applyManualTuning(spec: ManualTuningSpec) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            val ok = HardwareTuner.applyManualTuning(spec)
            withContext(Dispatchers.Main) {
                if (ok) {
                    ManualTuningService.start(appContext)
                    toast(str(R.string.toast_manual_applied_fmt, spec.thermalCutoffC))
                } else {
                    toast(str(R.string.toast_root_required))
                }
            }
            HardwareTuner.scanHardware(includeDisplayModes = false)
        }
    }

    fun toggleManualThermalBypass(enable: Boolean) {
        if (!checkIntegrityOrWarn()) return
        val cutoff = getInt("persist.ugm.thermal_cutoff_c", 90).coerceIn(75, 100)
        scope.launch {
            HardwareTuner.setThermalBypassStandalone(enable, cutoff)
            withContext(Dispatchers.Main) {
                if (enable || HardwareTuner.manualActive.value) {
                    ManualTuningService.start(appContext)
                } else {
                    ManualTuningService.stop(appContext)
                }
                toast(if (enable) str(R.string.toast_thermal_off_fmt, cutoff) else str(R.string.toast_thermal_restored))
            }
        }
    }

    fun setCpuCoreOnline(coreIdx: Int, online: Boolean) {
        if (!checkIntegrityOrWarn()) return
        if (coreIdx == 0) {
            toast(str(R.string.toast_cpu0_protected))
            return
        }
        scope.launch {
            HardwareTuner.setCoreOnline(coreIdx, online)
        }
    }

    fun saveOriginalHwSnapshot() {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            val ok = HardwareTuner.saveOriginalBackup(appContext)
            val hasBkp = HardwareTuner.hasOriginalBackup(appContext)
            withContext(Dispatchers.Main) {
                hasOriginalHwBackup = hasBkp
                toast(if (ok) str(R.string.toast_snapshot_saved) else str(R.string.toast_snapshot_failed))
            }
        }
    }

    fun restoreOriginalHwSnapshot() {
        scope.launch {
            ManualTuningService.stop(appContext)
            val ok = HardwareTuner.restoreOriginalBackup(appContext)
            HardwareTuner.scanHardware(includeDisplayModes = false)
            withContext(Dispatchers.Main) {
                toast(if (ok) str(R.string.toast_snapshot_restored) else str(R.string.toast_restore_failed))
            }
        }
    }

    fun stopAllAndRestoreStock() {
        scope.launch {
            ManualTuningService.stop(appContext)
            HardwareTuner.stopAllAndRestoreStock(appContext)
            withContext(Dispatchers.Main) {
                toast(str(R.string.toast_stopped_all))
            }
        }
    }

    fun applyRamUfsProfile(profile: String) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            HardwareTuner.applyRamUfsProfile(appContext, profile)
            withContext(Dispatchers.Main) {
                toast(str(R.string.toast_ram_profile_fmt, profile.replace('_', ' ').uppercase()))
            }
        }
    }

    fun reclaimPageCache() {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            HardwareTuner.reclaimPageCache()
            HardwareTuner.scanHardware(includeDisplayModes = false)
            withContext(Dispatchers.Main) {
                toast(str(R.string.toast_ram_reclaimed))
            }
        }
    }

    fun applyDisplayRefreshRate(hz: Int) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            HardwareTuner.applyDisplayRefreshRate(hz)
            withContext(Dispatchers.Main) {
                toast(if (hz <= 0) str(R.string.toast_hz_auto) else str(R.string.toast_hz_locked_fmt, hz))
            }
        }
    }

    fun applyDisplaySaturation(sat: Float) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            HardwareTuner.applyDisplaySaturation(sat)
        }
    }

    fun applyTouchTier(tier: String) {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            HardwareTuner.applyTouchBoostTier(tier)
            withContext(Dispatchers.Main) {
                toast(str(R.string.toast_touch_tier_fmt, tier.uppercase()))
            }
        }
    }

    fun setHudMode(mode: String) {
        if (mode == "off") {
            OverlayHudService.stop(appContext)
            toast(str(R.string.toast_hud_closed))
            return
        }
        if (!Settings.canDrawOverlays(appContext)) {
            toast(str(R.string.toast_hud_perm_needed))
            runCatching {
                val i = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package", appContext.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(i)
            }
            return
        }
        OverlayHudService.start(appContext, mode, hudOpacity)
        toast(str(R.string.toast_hud_active))
    }

    fun updateHudOpacity(alpha: Float) {
        hudOpacity = alpha.coerceIn(0.35f, 0.96f)
        val curMode = OverlayHudService.activeMode.value
        if (OverlayHudService.running.value && curMode != "off") {
            OverlayHudService.start(appContext, curMode, hudOpacity)
        }
    }

    fun applyPerfProfile(profile: String) {
        when (profile) {
            "monster" -> applyBatch(
                linkedMapOf(
                    "persist.ugm.perf_profile" to "monster",
                    "persist.ugm.ddr_bus_max" to "1",
                    "persist.ugm.ufs_turbo" to "1",
                    "persist.ugm.game_prio_boost" to "1",
                    "persist.ugm.thermal_bypass" to "1"
                ),
                str(R.string.toast_monster_dynamic)
            )
            else -> applyBatch(
                linkedMapOf(
                    "persist.ugm.perf_profile" to "overdrive",
                    "persist.ugm.cpu_gov_perf" to "1",
                    "persist.ugm.gpu_max_lock" to "1",
                    "persist.ugm.ddr_bus_max" to "1",
                    "persist.ugm.ufs_turbo" to "1",
                    "persist.ugm.game_prio_boost" to "1",
                    "persist.ugm.thermal_bypass" to "1"
                ),
                str(R.string.toast_monster_overdrive)
            )
        }
    }

    fun applyGpuPreset(preset: String) {
        when (preset) {
            "quality" -> applyBatch(
                linkedMapOf(
                    "persist.ugm.gpu_override_enable" to "1",
                    "persist.ugm.gpu_preset" to "quality",
                    "persist.ugm.gpu_msaa" to "4",
                    "persist.ugm.gpu_aniso" to "8.0",
                    "persist.ugm.gpu_texq" to "Default",
                    "persist.ugm.gpu_lod" to "-1.0",
                    "persist.ugm.gpu_downscale" to "off"
                ),
                str(R.string.toast_gpu_quality)
            )
            "performance" -> applyBatch(
                linkedMapOf(
                    "persist.ugm.gpu_override_enable" to "1",
                    "persist.ugm.gpu_preset" to "performance",
                    "persist.ugm.gpu_msaa" to "1",
                    "persist.ugm.gpu_aniso" to "1.0",
                    "persist.ugm.gpu_texq" to "Fastest",
                    "persist.ugm.gpu_lod" to "1.0",
                    "persist.ugm.gpu_skip_param_val" to "1"
                ),
                str(R.string.toast_gpu_max_fps)
            )
            "custom" -> setString("persist.ugm.gpu_preset", "custom")
            else -> applyBatch(
                linkedMapOf(
                    "persist.ugm.gpu_override_enable" to "1",
                    "persist.ugm.gpu_preset" to "balanced",
                    "persist.ugm.gpu_msaa" to "off",
                    "persist.ugm.gpu_aniso" to "off",
                    "persist.ugm.gpu_texq" to "Default",
                    "persist.ugm.gpu_lod" to "0.0",
                    "persist.ugm.gpu_downscale" to "off"
                ),
                str(R.string.toast_gpu_balanced)
            )
        }
    }

    fun recheckRoot() {
        if (!checkIntegrityOrWarn()) return
        UltraBridge.probeRoot { ok ->
            refreshBridgeStatus()
            toast(if (ok) str(R.string.toast_root_verified) else str(R.string.toast_root_unavailable))
        }
    }

    fun restartTarget(cmdKey: String, rootCmd: String, label: String) {
        if (!checkIntegrityOrWarn()) return
        UltraBridge.restartTargetApps(cmdKey, rootCmd) { ok ->
            toast(if (ok) str(R.string.toast_restarted_fmt, label) else str(R.string.toast_restart_failed))
        }
    }

    fun backupConfig() {
        scope.launch {
            val ok = UltraBridge.saveBackup(appContext)
            withContext(Dispatchers.Main) {
                toast(
                    if (ok) str(R.string.toast_backup_saved_fmt, UltraBridge.backupFile(appContext).name)
                    else str(R.string.toast_backup_failed)
                )
            }
        }
    }

    fun restoreConfig() {
        if (!checkIntegrityOrWarn()) return
        scope.launch {
            val n = UltraBridge.loadBackup(appContext)
            withContext(Dispatchers.Main) {
                when {
                    n > 0 -> { reloadAll(); toast(str(R.string.toast_backup_restored_fmt, n)) }
                    n == -1 -> toast(str(R.string.toast_backup_not_found))
                    else -> toast(str(R.string.toast_restore_failed))
                }
            }
        }
    }

    fun resetAll() {
        applyBatch(UltraBridge.buildResetDefaults(), str(R.string.toast_reset_defaults))
        stopAllAndRestoreStock()
    }

    fun str(@StringRes id: Int, vararg args: Any): String {
        val lc = LocaleHelper.wrapContext(appContext)
        return if (args.isEmpty()) lc.getString(id) else lc.getString(id, *args)
    }

    fun toast(msg: String) {
        Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
    }
}
