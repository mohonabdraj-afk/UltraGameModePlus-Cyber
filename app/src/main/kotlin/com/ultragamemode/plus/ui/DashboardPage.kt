/*
 * Ultra Game Mode+ Ultimate — Live Telemetry Dashboard Page
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.BypassController
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.service.OverlayHudService
import top.yukonga.miuix.kmp.basic.Text
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardPage(
    state: UltraState,
    onOpenSettings: () -> Unit
) {
    val isDark = LocalIsDark.current
    val snap = state.telemetry
    val caps = state.capabilities
    val hw by HardwareTuner.hwState.collectAsState()
    val pwr by BypassController.telemetry.collectAsState()
    val history by BypassController.history.collectAsState()
    val manualActive by HardwareTuner.manualActive.collectAsState()
    val thermalBypass by HardwareTuner.thermalBypassActive.collectAsState()
    val cutoffTripped by HardwareTuner.thermalCutoffTripped.collectAsState()
    val hzLock by HardwareTuner.activeDisplayHzLock.collectAsState()
    val hudRunning by OverlayHudService.running.collectAsState()
    var showWatts by rememberSaveable { mutableStateOf(true) }

    val isGameBoosted = snap.daemonRunning && (snap.state == "OVERDRIVE" || snap.state == "MONSTER_PLUS")
    val anyActiveTuning = manualActive || thermalBypass || hzLock > 0 || isGameBoosted
    val maxSupportedHz = hw.supportedDisplayModes.maxOfOrNull { it.hz } ?: 144

    UltraScreen(
        title = stringResource(R.string.app_name),
        subtitle = stringResource(R.string.dash_subtitle),
        onSettingsClick = onOpenSettings
    ) {
        if (!state.integrityReport.isUntampered()) {
            item(key = "dash_integrity_alert") {
                IntegrityAlertBanner(report = state.integrityReport)
            }
        }

        // 1. Live Hardware Telemetry Hero Card
        item(key = "dash_hero") {
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${snap.model} · ${snap.soc}",
                                color = UltraPalette.title(isDark),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${snap.osVer} · ${caps.gpuVendor} · ${hw.activeDisplayHz}Hz",
                                color = UltraPalette.summary(isDark),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val (stateLabel, stateColor) = when {
                            cutoffTripped -> stringResource(R.string.pill_thermal_guard) to UltraPalette.warn(isDark)
                            manualActive -> stringResource(R.string.pill_manual) to UltraPalette.overdrive(isDark)
                            snap.daemonRunning && snap.state == "OVERDRIVE" -> stringResource(R.string.pill_overdrive) to UltraPalette.overdrive(isDark)
                            snap.daemonRunning && snap.state == "MONSTER_PLUS" -> stringResource(R.string.pill_monster_plus) to UltraPalette.accent(isDark)
                            snap.daemonRunning && snap.state == "BATTERY_LOW" -> stringResource(R.string.pill_battery) to UltraPalette.good(isDark)
                            else -> stringResource(R.string.pill_standby) to UltraPalette.summary(isDark)
                        }
                        StatusPill(label = stateLabel, color = stateColor)
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            label = if (state.isRootAvailable) stringResource(R.string.pill_root_ready) else stringResource(R.string.pill_no_root),
                            color = if (state.isRootAvailable) UltraPalette.good(isDark) else UltraPalette.warn(isDark)
                        )
                        StatusPill(
                            label = if (state.isLspActive) stringResource(R.string.pill_lsposed_active) else stringResource(R.string.pill_lsposed_off),
                            color = if (state.isLspActive) UltraPalette.good(isDark) else UltraPalette.warn(isDark)
                        )
                        if (caps.hasQChip && caps.qChipLabel.isNotEmpty()) {
                            StatusPill(label = caps.qChipLabel, color = UltraPalette.accent(isDark))
                        }
                        if (pwr.bypassEnabled) {
                            StatusPill(label = stringResource(R.string.pill_direct_drive_on), color = UltraPalette.good(isDark))
                        }
                        StatusPill(
                            label = stringResource(R.string.pill_games_count_fmt, snap.syncedGames),
                            color = UltraPalette.accent(isDark)
                        )
                    }

                    val topCpuMhz = hw.clusters.maxOfOrNull { it.curMhz } ?: 0
                    val cpuC = if (hw.cpuTempC > 0f) hw.cpuTempC else snap.cpuTempC.toFloat()
                    val gpuMhz = if (hw.gpu.curMhz > 0) hw.gpu.curMhz else snap.gpuMhz
                    val gpuLoad = if (hw.gpu.available) hw.gpu.loadPct else snap.gpuLoad

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashMetricTile(
                            label = stringResource(R.string.metric_cpu_peak),
                            value = if (topCpuMhz > 0) "$topCpuMhz MHz" else "--",
                            sub = stringResource(R.string.metric_clusters_fmt, hw.clusters.size.coerceAtLeast(4)),
                            highlight = false,
                            modifier = Modifier.weight(1f)
                        )
                        DashMetricTile(
                            label = stringResource(R.string.metric_gpu),
                            value = if (gpuMhz > 0) "$gpuMhz MHz" else stringResource(R.string.metric_idle),
                            sub = stringResource(R.string.metric_load_fmt, gpuLoad),
                            highlight = false,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashMetricTile(
                            label = stringResource(R.string.metric_ram_used),
                            value = if (hw.ramTotalGb > 0f) {
                                String.format(Locale.US, "%.1f GB", hw.ramUsedGb)
                            } else "--",
                            sub = if (hw.ramTotalGb > 0f) String.format(Locale.US, "/ %.0f GB", hw.ramTotalGb) else null,
                            highlight = false,
                            modifier = Modifier.weight(1f)
                        )
                        DashMetricTile(
                            label = stringResource(R.string.metric_temp_cpu_batt),
                            value = String.format(Locale.US, "%.1f°C", cpuC),
                            sub = stringResource(R.string.metric_batt_sub_fmt, pwr.tempC, pwr.batteryWatts),
                            highlight = cpuC >= 88f || pwr.tempC >= 45.0,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (hw.clusters.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(UltraPalette.chipBg(isDark))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            val line = hw.clusters.joinToString("  ·  ") { c ->
                                val short = c.label.substringBefore(" ")
                                "$short ${c.curMhz}MHz"
                            }
                            Text(
                                text = line,
                                color = UltraPalette.title(isDark).copy(alpha = 0.9f),
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2
                            )
                        }
                    }

                    if (anyActiveTuning) {
                        val manualTag = stringResource(R.string.dash_tag_manual_cpugpu)
                        val thermalOffTag = stringResource(R.string.dash_tag_thermal_off)
                        val hzLockTag = if (hzLock > 0) stringResource(R.string.dash_tag_hz_lock_fmt, hzLock) else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(UltraPalette.overdrive(isDark).copy(alpha = 0.14f))
                                .border(0.7.dp, UltraPalette.overdrive(isDark).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.dash_active_tuning),
                                    color = UltraPalette.overdrive(isDark),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val parts = buildList {
                                    if (manualActive) add(manualTag)
                                    if (thermalBypass) add(thermalOffTag)
                                    if (hzLock > 0) add(hzLockTag)
                                    if (isGameBoosted) add(snap.state)
                                }
                                Text(
                                    text = parts.joinToString(" · "),
                                    color = UltraPalette.summary(isDark),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(UltraPalette.overdrive(isDark))
                                    .clickable { state.stopAllAndRestoreStock() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_stop_all),
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.dash_standby_safe_note),
                            color = UltraPalette.summary(isDark),
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp
                        )
                    }
                }
            }
        }

        // 2. Live Power Telemetry
        item(key = "dash_power_waveform") {
            SectionHeader(stringResource(R.string.sec_live_power_telemetry))
            PowerWaveformCard(
                samples = history,
                showWatts = showWatts,
                onToggleMode = { showWatts = it }
            )
        }

        // 3. MONSTER+ Auto Mode Profile
        item(key = "dash_monster_tier") {
            SectionHeader(stringResource(R.string.sec_originos_auto_mode))
            SettingsGroupCard {
                UltraSegmentedRow(
                    state = state,
                    key = "persist.ugm.perf_profile",
                    defaultValue = "overdrive",
                    title = stringResource(R.string.monster_tier_title),
                    summary = stringResource(R.string.monster_tier_summary),
                    values = listOf("monster", "overdrive"),
                    labels = listOf(
                        stringResource(R.string.monster_tier_dynamic),
                        stringResource(R.string.monster_tier_overdrive)
                    ),
                    onSelected = { state.applyPerfProfile(it) },
                    showDivider = false
                )
            }
        }

        // 4. Quick Toggles
        item(key = "dash_quick_switches") {
            SectionHeader(stringResource(R.string.sec_quick_toggles))
            SettingsGroupCard {
                DirectToggleRow(
                    checked = hzLock >= maxSupportedHz,
                    onCheckedChange = { enable ->
                        state.applyDisplayRefreshRate(if (enable) maxSupportedHz else 0)
                    },
                    title = stringResource(R.string.quick_hz_title_fmt, maxSupportedHz),
                    summary = if (hzLock > 0) {
                        stringResource(R.string.quick_hz_locked_fmt, hzLock)
                    } else {
                        stringResource(R.string.quick_hz_auto_fmt, hw.activeDisplayHz, maxSupportedHz)
                    },
                    enabled = state.isRootAvailable && state.integrityReport.isUntampered(),
                    showDivider = false
                )
                DirectToggleRow(
                    checked = hudRunning,
                    onCheckedChange = { enable ->
                        state.setHudMode(if (enable) "gaming" else "off")
                    },
                    title = stringResource(R.string.quick_hud_title),
                    summary = if (hudRunning) {
                        stringResource(R.string.quick_hud_active_sum)
                    } else {
                        stringResource(R.string.quick_hud_idle_sum)
                    }
                )
            }
        }

        item(key = "dash_footer") {
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DashMetricTile(
    label: String,
    value: String,
    sub: String? = null,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDark.current
    val tileBorder = if (highlight) {
        UltraPalette.overdrive(isDark).copy(alpha = 0.65f)
    } else {
        UltraPalette.accent(isDark).copy(alpha = if (isDark) 0.22f else 0.18f)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(UltraPalette.chipBg(isDark))
            .border(0.8.dp, tileBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = UltraPalette.summary(isDark), fontSize = 11.sp, maxLines = 1)
        Text(
            text = value,
            color = if (highlight) UltraPalette.overdrive(isDark) else UltraPalette.title(isDark),
            fontSize = 16.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (!sub.isNullOrEmpty()) {
            Text(
                text = sub,
                color = UltraPalette.summary(isDark),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
