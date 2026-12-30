/*
 * Ultra Game Mode+ Ultimate — Unified Direct Drive Hardware Bypass & Charge Limit Controller
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.core

import android.content.Context
import android.widget.Toast
import com.topjohnwu.superuser.Shell
import com.ultragamemode.plus.R
import com.ultragamemode.plus.hooks.BypassChargeHook
import com.ultragamemode.plus.security.IntegrityGuard
import com.ultragamemode.plus.service.BypassGuardService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Unified Direct Drive Hardware Bypass & Charge Limit Controller (v10.0 Ultimate).
 *
 * Uses libsu Shell.cmd exclusively on Dispatchers.IO with mandatory safety guardrails:
 *  - Refuses to enable bypass unless usb/online == 1 AND battery capacity >= 25%.
 *  - Starts BypassGuardService ONLY while active (never at boot).
 *  - Syncs Settings.Global ugm_hw_bypass_active so Vivo GameBar icon mirrors true hardware state.
 */
object BypassController {

    private const val MAX_HISTORY = 48
    private const val PREF_NAME = "ugm_power_prefs"
    private const val KEY_CHARGE_LIMIT_ENABLED = "charge_limit_enabled"
    private const val KEY_CHARGE_LIMIT_PCT = "charge_limit_pct"
    private const val KEY_CHARGE_RESUME_MARGIN = "charge_resume_margin"

    private val ioMutex = Mutex()
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _telemetry = MutableStateFlow(PowerTelemetry())
    val telemetry: StateFlow<PowerTelemetry> = _telemetry.asStateFlow()

    private val _history = MutableStateFlow<List<TelemetrySample>>(emptyList())
    val history: StateFlow<List<TelemetrySample>> = _history.asStateFlow()

    private val _lastEvent = MutableStateFlow<GuardEvent?>(null)
    val lastEvent: StateFlow<GuardEvent?> = _lastEvent.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _guardRunning = MutableStateFlow(false)
    val guardRunning: StateFlow<Boolean> = _guardRunning.asStateFlow()

    private val _manualBypassDesired = MutableStateFlow(false)
    val manualBypassDesired: StateFlow<Boolean> = _manualBypassDesired.asStateFlow()

    internal fun setGuardRunning(running: Boolean) {
        _guardRunning.value = running
    }

    fun clearEvent() {
        _lastEvent.value = null
    }

    fun isChargeLimitEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CHARGE_LIMIT_ENABLED, false)

    fun getChargeLimitPct(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CHARGE_LIMIT_PCT, 80).coerceIn(50, 95)

    fun getChargeResumeMargin(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CHARGE_RESUME_MARGIN, 5).coerceIn(3, 15)

    fun setChargeLimitConfig(context: Context, enabled: Boolean, limitPct: Int, resumeMargin: Int = 5) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CHARGE_LIMIT_ENABLED, enabled)
            .putInt(KEY_CHARGE_LIMIT_PCT, limitPct.coerceIn(50, 95))
            .putInt(KEY_CHARGE_RESUME_MARGIN, resumeMargin.coerceIn(3, 15))
            .apply()
        ActivityLog.add("Power", if (enabled) "Charge limit enabled at ${limitPct.coerceIn(50, 95)}%" else "Charge limit disabled")
        bgScope.launch {
            if (enabled) {
                val t = readTelemetry()
                if (t.usbOnline && t.hasRoot && t.nodePresent) {
                    BypassGuardService.start(appCtx)
                }
            } else if (!_manualBypassDesired.value && _telemetry.value.bypassEnabled) {
                setBypassEnabled(appCtx, false)
            }
        }
    }

    suspend fun readTelemetry(): PowerTelemetry = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            readTelemetryLocked()
        }
    }

    suspend fun setBypassEnabled(context: Context, enable: Boolean, fromChargeLimit: Boolean = false): ToggleResult =
        withContext(Dispatchers.IO) {
            _isBusy.value = true
            try {
                ioMutex.withLock {
                    val appCtx = context.applicationContext
                    if (IntegrityGuard.isTampered(appCtx)) {
                        _lastEvent.value = GuardEvent(appCtx.getString(R.string.toast_blocked_tamper), true)
                        return@withLock ToggleResult.TamperBlocked
                    }
                    val fresh = readTelemetryLocked()

                    if (!fresh.hasRoot) {
                        _lastEvent.value = GuardEvent(appCtx.getString(R.string.toast_root_required), true)
                        return@withLock ToggleResult.NoRoot
                    }

                    if (!fresh.nodePresent) {
                        _lastEvent.value = GuardEvent(appCtx.getString(R.string.toast_dd_node_missing), true)
                        return@withLock ToggleResult.NodeMissing
                    }

                    if (enable) {
                        if (!fresh.usbOnline) {
                            _lastEvent.value = GuardEvent(appCtx.getString(R.string.toast_dd_refused_unplugged), true)
                            syncGameBarGlobalState(false)
                            return@withLock ToggleResult.RefusedUnplugged
                        }

                        if (fresh.capacity < SysfsPaths.MIN_SAFE_CAPACITY) {
                            _lastEvent.value = GuardEvent(
                                appCtx.getString(R.string.toast_dd_refused_low_batt_fmt, fresh.capacity, SysfsPaths.MIN_SAFE_CAPACITY),
                                true
                            )
                            syncGameBarGlobalState(false)
                            return@withLock ToggleResult.RefusedLowBattery(fresh.capacity)
                        }

                        val writeRes = Shell.cmd(
                            "printf '1' > ${SysfsPaths.DISABLE_CHARGE} && ([ -w ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} ] && printf '1' > ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} || true)"
                        ).exec()
                        val verify = readTelemetryLocked()
                        val lc = LocaleHelper.wrapContext(appCtx)
                        if (verify.bypassEnabled) {
                            if (!fromChargeLimit) _manualBypassDesired.value = true
                            syncGameBarGlobalState(true)
                            BypassGuardService.start(appCtx)

                            val msg = if (fromChargeLimit) {
                                lc.getString(R.string.toast_charge_limit_on_fmt, verify.capacity)
                            } else {
                                lc.getString(R.string.toast_dd_on)
                            }
                            _lastEvent.value = GuardEvent(msg, false)
                            ActivityLog.add("DirectDrive", msg)
                            ToggleResult.Enabled
                        } else {
                            val err = writeRes.err.joinToString(" ").ifBlank { lc.getString(R.string.toast_write_failed) }
                            syncGameBarGlobalState(false)
                            _lastEvent.value = GuardEvent(lc.getString(R.string.toast_failed_fmt, err), true)
                            ActivityLog.add("DirectDrive", "Enable failed: $err")
                            ToggleResult.WriteFailed(err)
                        }
                    } else {
                        val lc = LocaleHelper.wrapContext(appCtx)
                        val writeRes = Shell.cmd(
                            "printf '0' > ${SysfsPaths.DISABLE_CHARGE} && ([ -w ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} ] && printf '0' > ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} || true)"
                        ).exec()
                        val verify = readTelemetryLocked()
                        if (!fromChargeLimit) _manualBypassDesired.value = false
                        syncGameBarGlobalState(false)
                        if (!isChargeLimitEnabled(appCtx) || !verify.usbOnline) {
                            BypassGuardService.stop(appCtx)
                        }

                        if (!verify.bypassEnabled) {
                            val msg = lc.getString(R.string.toast_dd_off)
                            _lastEvent.value = GuardEvent(msg, false)
                            ActivityLog.add("DirectDrive", msg)
                            ToggleResult.Disabled
                        } else {
                            val err = writeRes.err.joinToString(" ").ifBlank { lc.getString(R.string.toast_write_failed) }
                            _lastEvent.value = GuardEvent(lc.getString(R.string.toast_failed_fmt, err), true)
                            ToggleResult.WriteFailed(err)
                        }
                    }
                }
            } finally {
                _isBusy.value = false
            }
        }

    suspend fun forceSafeDisable(context: Context, reason: String) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val appCtx = context.applicationContext
            Shell.cmd(
                "printf '0' > ${SysfsPaths.DISABLE_CHARGE}; [ -w ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} ] && printf '0' > ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} || true"
            ).exec()
            _manualBypassDesired.value = false
            syncGameBarGlobalState(false)
            readTelemetryLocked()
            _lastEvent.value = GuardEvent(reason, true)
            ActivityLog.add("DirectDrive", reason)
            
        }
    }

    /**
     * Ultra-lightweight 250ms hardware lock tick:
     * Reads usb/online, capacity, disable_charge, and game_bypass_charge_flag in ONE shell call,
     * and immediately re-asserts both bypass nodes if OriginOS/CMS reset either one.
     * Returns Pair(usbOnline, capacity).
     */
    suspend fun fastGuardTick(): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val enforce = if (_manualBypassDesired.value) "1" else "0"
            val out = Shell.cmd(
                "U=\$(cat ${SysfsPaths.USB_ONLINE} 2>/dev/null); " +
                    "C=\$(cat ${SysfsPaths.BATTERY_CAPACITY} 2>/dev/null); " +
                    "D=\$(cat ${SysfsPaths.DISABLE_CHARGE} 2>/dev/null); " +
                    "G=\$(cat ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} 2>/dev/null); " +
                    "if [ \"$enforce\" = \"1\" ] && [ \"\${U:-0}\" = \"1\" ] && [ \"\${C:-0}\" -ge ${SysfsPaths.MIN_SAFE_CAPACITY} ]; then " +
                    "[ \"\${D:-0}\" != \"1\" ] && printf '1' > ${SysfsPaths.DISABLE_CHARGE} 2>/dev/null; " +
                    "[ -w ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} ] && [ \"\${G:-0}\" != \"1\" ] && printf '1' > ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} 2>/dev/null; " +
                    "fi; " +
                    "echo \"\${U:-0} \${C:--1}\""
            ).exec().out.firstOrNull().orEmpty().trim()
            val parts = out.split(Regex("\\s+"))
            val usbOn = parts.getOrNull(0) == "1"
            val cap = parts.getOrNull(1)?.toIntOrNull() ?: -1
            usbOn to cap
        }
    }

    suspend fun reinforceBypassIfNeeded() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (!_manualBypassDesired.value) return@withLock
            Shell.cmd(
                "printf '1' > ${SysfsPaths.DISABLE_CHARGE}; [ -w ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} ] && printf '1' > ${SysfsPaths.GAME_BYPASS_CHARGE_FLAG} || true"
            ).exec()
            readTelemetryLocked()
        }
    }

    suspend fun syncGuardIfNeeded(context: Context): PowerTelemetry = withContext(Dispatchers.IO) {
        val current = readTelemetry()
        val appCtx = context.applicationContext
        if (current.bypassEnabled) {
            when {
                !current.usbOnline -> {
                    forceSafeDisable(appCtx, "Safety cutoff: Charger unplugged")
                    BypassGuardService.stop(appCtx)
                }
                current.capacity < SysfsPaths.MIN_SAFE_CAPACITY -> {
                    forceSafeDisable(
                        appCtx,
                        "Safety cutoff: Battery below ${SysfsPaths.MIN_SAFE_CAPACITY}% (${current.capacity}%)"
                    )
                    BypassGuardService.stop(appCtx)
                }
                !_guardRunning.value -> {
                    syncGameBarGlobalState(true)
                    BypassGuardService.start(appCtx)
                }
            }
        } else {
            syncGameBarGlobalState(false)
            if (_guardRunning.value && !(isChargeLimitEnabled(appCtx) && current.usbOnline)) {
                BypassGuardService.stop(appCtx)
            }
        }
        _telemetry.value
    }

    private fun syncGameBarGlobalState(active: Boolean) {
        runCatching {
            Shell.cmd("settings put global ${BypassChargeHook.GLOBAL_HW_BYPASS_ACTIVE} ${if (active) 1 else 0}").exec()
        }
    }

    private fun readTelemetryLocked(): PowerTelemetry {
        val shell = try {
            Shell.getShell()
        } catch (_: Throwable) {
            val noRoot = PowerTelemetry(initialized = true, hasRoot = false, timestampMs = System.currentTimeMillis())
            _telemetry.value = noRoot
            return noRoot
        }

        if (!shell.isRoot) {
            val noRoot = PowerTelemetry(initialized = true, hasRoot = false, timestampMs = System.currentTimeMillis())
            _telemetry.value = noRoot
            return noRoot
        }

        val cmd = """
            [ -e ${SysfsPaths.DISABLE_CHARGE} ] && echo "EXISTS=1" || echo "EXISTS=0"
            echo "DISABLE=${'$'}(cat ${SysfsPaths.DISABLE_CHARGE} 2>/dev/null | tr -d '\r\n ')"
            echo "USB=${'$'}(cat ${SysfsPaths.USB_ONLINE} 2>/dev/null | tr -d '\r\n ')"
            echo "CURR=${'$'}(cat ${SysfsPaths.BATTERY_CURRENT_NOW} 2>/dev/null | tr -d '\r\n ')"
            echo "VOLT=${'$'}(cat ${SysfsPaths.BATTERY_VOLTAGE_NOW} 2>/dev/null | tr -d '\r\n ')"
            echo "CAP=${'$'}(cat ${SysfsPaths.BATTERY_CAPACITY} 2>/dev/null | tr -d '\r\n ')"
            echo "TEMP=${'$'}(cat ${SysfsPaths.BATTERY_TEMP} 2>/dev/null | tr -d '\r\n ')"
            echo "STAT=${'$'}(cat ${SysfsPaths.BATTERY_STATUS} 2>/dev/null | tr -d '\r\n')"
            echo "UVOLT=${'$'}(cat ${SysfsPaths.USB_VOLTAGE_NOW} 2>/dev/null | tr -d '\r\n ')"
            echo "UCURR=${'$'}(cat ${SysfsPaths.USB_CURRENT_NOW} 2>/dev/null | tr -d '\r\n ')"
        """.trimIndent()

        val result = Shell.cmd(cmd).exec()
        val map = HashMap<String, String>(12)
        for (line in result.out) {
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx)] = line.substring(idx + 1).trim()
            }
        }

        val now = System.currentTimeMillis()
        val parsed = PowerTelemetry(
            initialized = true,
            hasRoot = true,
            nodePresent = map["EXISTS"] == "1",
            disableChargeRaw = map["DISABLE"].orEmpty().ifEmpty { "--" },
            usbOnlineRaw = map["USB"].orEmpty().ifEmpty { "--" },
            currentNowUa = map["CURR"]?.toLongOrNull() ?: 0L,
            voltageNowUv = map["VOLT"]?.toLongOrNull() ?: 0L,
            capacity = map["CAP"]?.toIntOrNull() ?: -1,
            tempTenthsC = map["TEMP"]?.toIntOrNull() ?: 0,
            batteryStatus = map["STAT"].orEmpty().ifEmpty { "Unknown" },
            usbVoltageNowUv = map["UVOLT"]?.toLongOrNull(),
            usbCurrentNowUa = map["UCURR"]?.toLongOrNull(),
            timestampMs = now
        )

        _telemetry.value = parsed

        val sample = TelemetrySample(
            timestampMs = now,
            batteryWatts = parsed.batteryWatts.toFloat(),
            absCurrentMa = parsed.absCurrentMa.toFloat(),
            tempC = parsed.tempC.toFloat(),
            bypassOn = parsed.bypassEnabled
        )
        val currentList = _history.value
        _history.value = if (currentList.size >= MAX_HISTORY) {
            currentList.drop(currentList.size - MAX_HISTORY + 1) + sample
        } else {
            currentList + sample
        }

        return parsed
    }
}

/** Java-callable bridge for EngineTriggerReceiver GameBar broadcasts. */
object BypassBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @JvmStatic
    fun toggleFromBroadcast(context: Context, enable: Boolean, onDone: Runnable) {
        scope.launch {
            val res = BypassController.setBypassEnabled(context, enable)
            withContext(Dispatchers.Main) {
                val lc = LocaleHelper.wrapContext(context.applicationContext)
                val toastMsg = when (res) {
                    ToggleResult.Enabled -> lc.getString(R.string.toast_dd_on)
                    ToggleResult.Disabled -> lc.getString(R.string.toast_dd_off)
                    ToggleResult.RefusedUnplugged -> lc.getString(R.string.toast_dd_refused_unplugged)
                    is ToggleResult.RefusedLowBattery -> lc.getString(
                        R.string.toast_dd_refused_low_batt_fmt, res.capacity, SysfsPaths.MIN_SAFE_CAPACITY
                    )
                    ToggleResult.NoRoot -> lc.getString(R.string.toast_root_required)
                    ToggleResult.NodeMissing -> lc.getString(R.string.toast_dd_node_missing)
                    is ToggleResult.WriteFailed -> lc.getString(R.string.toast_failed_fmt, res.detail)
                    ToggleResult.TamperBlocked -> lc.getString(R.string.toast_blocked_tamper)
                }
                Toast.makeText(context.applicationContext, toastMsg, Toast.LENGTH_SHORT).show()
                onDone.run()
            }
        }
    }
}
