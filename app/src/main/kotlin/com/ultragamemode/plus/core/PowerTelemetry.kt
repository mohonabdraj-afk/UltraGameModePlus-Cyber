/*
 * Ultra Game Mode+ Ultimate — Immutable Power Telemetry & Verification Models
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.core

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.ultragamemode.plus.R
import kotlin.math.abs

enum class BypassVerificationState {
    INITIALIZING,
    NO_ROOT,
    NODE_MISSING,
    VERIFIED_BYPASS,
    BYPASS_SETTLING,
    BYPASS_UNSAFE,
    NORMAL_CHARGING,
    ON_BATTERY
}

@Immutable
data class TelemetrySample(
    val timestampMs: Long,
    val batteryWatts: Float,
    val absCurrentMa: Float,
    val tempC: Float,
    val bypassOn: Boolean
)

@Immutable
data class GuardEvent(
    val message: String,
    val isWarning: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class PowerTelemetry(
    val initialized: Boolean = false,
    val hasRoot: Boolean = false,
    val nodePresent: Boolean = false,
    val disableChargeRaw: String = "--",
    val usbOnlineRaw: String = "--",
    val currentNowUa: Long = 0L,
    val voltageNowUv: Long = 0L,
    val capacity: Int = -1,
    val tempTenthsC: Int = 0,
    val batteryStatus: String = "Unknown",
    val usbVoltageNowUv: Long? = null,
    val usbCurrentNowUa: Long? = null,
    val timestampMs: Long = 0L
) {
    val bypassEnabled: Boolean
        get() = disableChargeRaw == "1"

    val usbOnline: Boolean
        get() = usbOnlineRaw == "1"

    val currentMa: Double
        get() = currentNowUa / 1000.0

    val absCurrentMa: Double
        get() = abs(currentMa)

    val voltageV: Double
        get() = when {
            voltageNowUv == 0L -> 0.0
            abs(voltageNowUv) > 100_000L -> voltageNowUv / 1_000_000.0
            else -> voltageNowUv / 1000.0
        }

    val batteryWatts: Double
        get() = if (voltageV > 0.0) abs(voltageV * currentMa / 1000.0) else 0.0

    val usbVoltageV: Double?
        get() = usbVoltageNowUv?.takeIf { it > 0L }?.let {
            if (it > 100_000L) it / 1_000_000.0 else it / 1000.0
        }

    val usbCurrentMa: Double?
        get() = usbCurrentNowUa?.takeIf { it != 0L }?.let { abs(it) / 1000.0 }

    val usbInputWatts: Double?
        get() {
            val v = usbVoltageV ?: return null
            val ma = usbCurrentMa ?: return null
            return v * ma / 1000.0
        }

    val tempC: Double
        get() = tempTenthsC / 10.0

    val meetsBatteryFloor: Boolean
        get() = capacity >= SysfsPaths.MIN_SAFE_CAPACITY

    val canEnableBypass: Boolean
        get() = hasRoot && nodePresent && usbOnline && meetsBatteryFloor

    val verificationState: BypassVerificationState
        get() = when {
            !initialized -> BypassVerificationState.INITIALIZING
            !hasRoot -> BypassVerificationState.NO_ROOT
            !nodePresent -> BypassVerificationState.NODE_MISSING
            bypassEnabled && (!usbOnline || !meetsBatteryFloor) -> BypassVerificationState.BYPASS_UNSAFE
            bypassEnabled && absCurrentMa <= SysfsPaths.BYPASS_VERIFIED_MAX_MA ->
                BypassVerificationState.VERIFIED_BYPASS
            bypassEnabled -> BypassVerificationState.BYPASS_SETTLING
            usbOnline -> BypassVerificationState.NORMAL_CHARGING
            else -> BypassVerificationState.ON_BATTERY
        }

    @get:StringRes
    val statusHeadlineRes: Int
        get() = when (verificationState) {
            BypassVerificationState.INITIALIZING -> R.string.pwr_status_reading
            BypassVerificationState.NO_ROOT -> R.string.pwr_status_no_root
            BypassVerificationState.NODE_MISSING -> R.string.pwr_status_node_missing
            BypassVerificationState.VERIFIED_BYPASS -> R.string.pwr_status_verified
            BypassVerificationState.BYPASS_SETTLING -> R.string.pwr_status_active
            BypassVerificationState.BYPASS_UNSAFE -> R.string.pwr_status_guard_triggered
            BypassVerificationState.NORMAL_CHARGING -> R.string.pwr_status_normal_charging
            BypassVerificationState.ON_BATTERY -> R.string.pwr_status_on_battery
        }

    @get:StringRes
    val flowDescriptionRes: Int
        get() = when (verificationState) {
            BypassVerificationState.VERIFIED_BYPASS -> R.string.pwr_flow_verified
            BypassVerificationState.BYPASS_SETTLING -> R.string.pwr_flow_settling
            BypassVerificationState.BYPASS_UNSAFE -> R.string.pwr_flow_unsafe
            BypassVerificationState.NORMAL_CHARGING ->
                if (batteryStatus.equals("Full", ignoreCase = true)) {
                    R.string.pwr_flow_full
                } else {
                    R.string.pwr_flow_charging
                }
            BypassVerificationState.ON_BATTERY -> R.string.pwr_flow_unplugged
            BypassVerificationState.NO_ROOT -> R.string.pwr_flow_grant_root
            BypassVerificationState.NODE_MISSING -> R.string.pwr_flow_node_missing
            BypassVerificationState.INITIALIZING -> R.string.pwr_flow_init
        }
}

sealed interface ToggleResult {
    data object Enabled : ToggleResult
    data object Disabled : ToggleResult
    data object NoRoot : ToggleResult
    data object NodeMissing : ToggleResult
    data object RefusedUnplugged : ToggleResult
    data class RefusedLowBattery(val capacity: Int) : ToggleResult
    data class WriteFailed(val detail: String) : ToggleResult
    data object TamperBlocked : ToggleResult
}
