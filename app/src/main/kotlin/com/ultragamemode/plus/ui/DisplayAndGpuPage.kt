/*
 * Ultra Game Mode+ Ultimate — Display Refresh Rate, Touch Hz, Q-Chip & Adreno GPU Page
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.HardwareTuner
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperDialog
import java.util.Locale

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DisplayAndGpuPage(
    state: UltraState,
    onOpenSettings: () -> Unit
) {
    val isDark = LocalIsDark.current
    val caps = state.capabilities
    val bypass = state.isBypassMode()
    val hasAdreno = caps.canUseAdrenoQgl()
    val hw by HardwareTuner.hwState.collectAsState()
    val hzLock by HardwareTuner.activeDisplayHzLock.collectAsState()
    val touchTier by HardwareTuner.activeTouchTier.collectAsState()
    val curSat by HardwareTuner.saturation.collectAsState()
    val isCustomGpu = state.getString("persist.ugm.gpu_preset", "balanced").equals("custom", ignoreCase = true)

    var localSat by remember(curSat) { mutableFloatStateOf(curSat) }
    val showTouchTester = remember { mutableStateOf(false) }

    val hzList = remember(hw.supportedDisplayModes) {
        val detected = hw.supportedDisplayModes.map { it.hz }.distinct().sorted()
        if (detected.isNotEmpty()) listOf(0) + detected else listOf(0, 60, 90, 120, 144)
    }
    val autoLabel = stringResource(R.string.opt_auto)

    UltraScreen(
        title = stringResource(R.string.disp_title),
        subtitle = stringResource(R.string.disp_subtitle_fmt, hw.activeDisplayHz, caps.gpuVendor, state.telemetry.syncedGames),
        onSettingsClick = onOpenSettings
    ) {
        item(key = "disp_hz_section") {
            SectionHeader(stringResource(R.string.sec_disp_hz_color))
            SettingsGroupCard {
                DirectSegmentedRow(
                    selectedValue = hzLock.toString(),
                    values = hzList.map { it.toString() },
                    labels = hzList.map { if (it == 0) autoLabel else "${it}Hz" },
                    title = stringResource(R.string.hz_unlock_title),
                    summary = stringResource(R.string.hz_unlock_summary_fmt, hw.activeDisplayHz),
                    accentOverride = UltraPalette.accent(isDark),
                    onSelected = { v -> state.applyDisplayRefreshRate(v.toIntOrNull() ?: 0) },
                    showDivider = false
                )

                RowDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.color_sat_title),
                            color = UltraPalette.title(isDark),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2fx", localSat),
                                color = UltraPalette.accent(isDark),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (kotlin.math.abs(localSat - 1.0f) > 0.02f) {
                                Text(
                                    text = stringResource(R.string.action_reset),
                                    color = UltraPalette.warn(isDark),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        localSat = 1.0f
                                        state.applyDisplaySaturation(1.0f)
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.color_sat_summary),
                        color = UltraPalette.summary(isDark),
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LiquidGlassSlider(
                        value = localSat,
                        onValueChange = { localSat = it },
                        onValueChangeFinished = { state.applyDisplaySaturation(localSat) },
                        valueRange = 0.80f..1.50f,
                        surfaceColor = UltraPalette.cardBg(isDark),
                        isDark = isDark,
                        accentColor = UltraPalette.accent(isDark)
                    )
                }

                DirectToggleRow(
                    checked = state.keepScreenOn,
                    onCheckedChange = { state.keepScreenOn = it },
                    title = stringResource(R.string.keep_screen_on_title),
                    summary = stringResource(R.string.keep_screen_on_summary)
                )
            }
        }

        item(key = "touch_section") {
            SectionHeader(stringResource(R.string.sec_touch_sampling))
            SettingsGroupCard {
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.max_touch_rate",
                    defaultValue = caps.hasTouchBoost,
                    title = stringResource(R.string.touch_gc_unlock_title),
                    summary = stringResource(R.string.touch_gc_unlock_summary),
                    enabled = caps.canUseTouchBoost(bypass),
                    disabledNote = stringResource(R.string.touch_disabled_note),
                    showDivider = false
                )
                DirectSegmentedRow(
                    selectedValue = touchTier,
                    values = listOf("stock", "esports", "ultra"),
                    labels = listOf(
                        stringResource(R.string.touch_opt_stock),
                        stringResource(R.string.touch_opt_esports),
                        stringResource(R.string.touch_opt_ultra)
                    ),
                    title = stringResource(R.string.touch_runtime_title),
                    summary = stringResource(R.string.touch_runtime_summary),
                    accentOverride = UltraPalette.overdrive(isDark),
                    onSelected = { state.applyTouchTier(it) }
                )
                UltraActionRow(
                    title = stringResource(R.string.touch_tester_title),
                    summary = stringResource(R.string.touch_tester_summary),
                    badge = stringResource(R.string.touch_tester_badge),
                    badgeColor = UltraPalette.good(isDark),
                    onClick = { showTouchTester.value = true }
                )
            }
        }

        item(key = "qchip_section") {
            SectionHeader(stringResource(R.string.sec_qchip_engine))
            SettingsGroupCard {
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.memc_enable",
                    defaultValue = caps.hasQChip,
                    title = stringResource(R.string.memc_title),
                    summary = stringResource(R.string.memc_summary),
                    enabled = caps.canUseMemc(bypass),
                    disabledNote = stringResource(R.string.memc_disabled_note),
                    showDivider = false
                )
                UltraSegmentedRow(
                    state = state,
                    key = "persist.ugm.memc_target_fps",
                    defaultValue = "144",
                    title = stringResource(R.string.memc_target_title),
                    summary = stringResource(R.string.memc_target_summary),
                    values = listOf("90", "120", "144"),
                    labels = listOf("90 FPS", "120 FPS", "144 FPS"),
                    enabled = caps.canUseMemc(bypass) && state.getBool("persist.ugm.memc_enable", caps.hasQChip)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.sr_enable",
                    defaultValue = caps.hasSuperRes,
                    title = stringResource(R.string.sr_title),
                    summary = stringResource(R.string.sr_summary),
                    enabled = caps.canUseSuperRes(bypass)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.vaa_enable",
                    defaultValue = caps.hasVaa,
                    title = stringResource(R.string.vaa_title),
                    summary = stringResource(R.string.vaa_summary),
                    enabled = caps.canUseVaa(bypass)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.native_rt_only",
                    defaultValue = false,
                    title = stringResource(R.string.rt_title),
                    summary = stringResource(R.string.rt_summary),
                    enabled = caps.canUseNativeRt(bypass)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.monster_3mode",
                    defaultValue = true,
                    title = stringResource(R.string.monster_3mode_title),
                    summary = stringResource(R.string.monster_3mode_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.kpl_skin",
                    defaultValue = true,
                    title = stringResource(R.string.kpl_skin_title),
                    summary = stringResource(R.string.kpl_skin_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.shock_4d",
                    defaultValue = caps.has4DShock,
                    title = stringResource(R.string.shock_4d_title),
                    summary = stringResource(R.string.shock_4d_summary),
                    enabled = caps.canUse4DShock(bypass)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.sidebar_tools",
                    defaultValue = true,
                    title = stringResource(R.string.sidebar_tools_title),
                    summary = stringResource(R.string.sidebar_tools_summary)
                )
            }
        }

        item(key = "gpu_section") {
            SectionHeader(stringResource(R.string.sec_adreno_gpu))
            SettingsGroupCard {
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_panel_unlock",
                    defaultValue = true,
                    title = stringResource(R.string.gpu_panel_title),
                    summary = stringResource(R.string.gpu_panel_summary),
                    enabled = caps.canUseGpuPanel(bypass),
                    showDivider = false
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_override_enable",
                    defaultValue = hasAdreno,
                    title = stringResource(R.string.gpu_sync_title),
                    summary = stringResource(R.string.gpu_sync_summary),
                    enabled = hasAdreno,
                    disabledNote = stringResource(R.string.gpu_adreno_required)
                )
                UltraSegmentedRow(
                    state = state,
                    key = "persist.ugm.gpu_preset",
                    defaultValue = "balanced",
                    title = stringResource(R.string.gpu_preset_title),
                    summary = stringResource(R.string.gpu_preset_summary),
                    values = listOf("balanced", "quality", "performance", "custom"),
                    labels = listOf(
                        stringResource(R.string.gpu_preset_balanced),
                        stringResource(R.string.gpu_preset_quality),
                        stringResource(R.string.gpu_preset_max_fps),
                        stringResource(R.string.gpu_preset_custom)
                    ),
                    enabled = hasAdreno && state.getBool("persist.ugm.gpu_override_enable", hasAdreno),
                    onSelected = { state.applyGpuPreset(it) }
                )
                UltraSegmentedRow(
                    state = state,
                    key = "persist.ugm.gpu_downscale",
                    defaultValue = "off",
                    title = stringResource(R.string.gpu_downscale_title),
                    summary = stringResource(R.string.gpu_downscale_summary),
                    values = listOf("off", "0.90", "0.85", "0.75"),
                    labels = listOf(stringResource(R.string.gpu_downscale_native), "90%", "85%", "75%")
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_skip_param_val",
                    defaultValue = true,
                    title = stringResource(R.string.gpu_skip_val_title),
                    summary = stringResource(R.string.gpu_skip_val_summary),
                    enabled = hasAdreno
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_autovrs",
                    defaultValue = true,
                    title = stringResource(R.string.gpu_autovrs_title),
                    summary = stringResource(R.string.gpu_autovrs_summary),
                    enabled = hasAdreno
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_disable_vsync",
                    defaultValue = false,
                    title = stringResource(R.string.gpu_vsync_title),
                    summary = stringResource(R.string.gpu_vsync_summary),
                    enabled = hasAdreno
                )
            }
        }

        if (hasAdreno && isCustomGpu) {
            item(key = "gpu_custom_qgl") {
                val msaaName = stringResource(R.string.qgl_msaa_title)
                val anisoName = stringResource(R.string.qgl_aniso_title)
                val texqName = stringResource(R.string.qgl_texq_title)
                SectionHeader(stringResource(R.string.sec_custom_qgl))
                SettingsGroupCard {
                    UltraSegmentedRow(
                        state = state,
                        key = "persist.ugm.gpu_msaa",
                        defaultValue = "off",
                        title = msaaName,
                        values = listOf("off", "1", "2", "4"),
                        labels = listOf(
                            stringResource(R.string.qgl_opt_app),
                            stringResource(R.string.qgl_opt_1x_off),
                            "2x",
                            "4x"
                        ),
                        enabled = hasAdreno,
                        onSelected = {
                            state.applyBatch(
                                linkedMapOf("persist.ugm.gpu_preset" to "custom", "persist.ugm.gpu_msaa" to it),
                                state.str(R.string.toast_qgl_param_set_fmt, msaaName, it)
                            )
                        },
                        showDivider = false
                    )
                    UltraSegmentedRow(
                        state = state,
                        key = "persist.ugm.gpu_aniso",
                        defaultValue = "off",
                        title = anisoName,
                        values = listOf("off", "1.0", "4.0", "8.0", "16.0"),
                        labels = listOf(stringResource(R.string.qgl_opt_app), "1x", "4x", "8x", "16x"),
                        enabled = hasAdreno,
                        onSelected = {
                            state.applyBatch(
                                linkedMapOf("persist.ugm.gpu_preset" to "custom", "persist.ugm.gpu_aniso" to it),
                                state.str(R.string.toast_qgl_param_set_fmt, anisoName, it)
                            )
                        }
                    )
                    UltraSegmentedRow(
                        state = state,
                        key = "persist.ugm.gpu_texq",
                        defaultValue = "Default",
                        title = texqName,
                        values = listOf("Default", "Balanced", "Fastest"),
                        labels = listOf(
                            stringResource(R.string.qgl_texq_default),
                            stringResource(R.string.qgl_texq_balanced),
                            stringResource(R.string.qgl_texq_fastest)
                        ),
                        enabled = hasAdreno,
                        onSelected = {
                            state.applyBatch(
                                linkedMapOf("persist.ugm.gpu_preset" to "custom", "persist.ugm.gpu_texq" to it),
                                state.str(R.string.toast_qgl_param_set_fmt, texqName, it)
                            )
                        }
                    )
                    UltraSliderRow(
                        state = state,
                        key = "persist.ugm.gpu_lod",
                        defaultValue = 0.0f,
                        valueRange = -4.0f..4.0f,
                        title = stringResource(R.string.qgl_lod_title),
                        summary = stringResource(R.string.qgl_lod_summary),
                        valueFormatter = { String.format(Locale.US, "%+.1f", it) },
                        propFormatter = { String.format(Locale.US, "%.1f", it) },
                        enabled = hasAdreno
                    )
                }
            }
        }
    }

    TouchHzTesterDialog(show = showTouchTester)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TouchHzTesterDialog(show: androidx.compose.runtime.MutableState<Boolean>) {
    val isDark = LocalIsDark.current
    var curHz by remember { mutableIntStateOf(0) }
    var peakHz by remember { mutableIntStateOf(0) }
    var avgMs by remember { mutableFloatStateOf(0f) }
    val timestamps = remember { ArrayDeque<Long>(64) }

    SuperDialog(
        title = stringResource(R.string.dlg_touch_title),
        summary = stringResource(R.string.dlg_touch_summary),
        show = show,
        onDismissRequest = { show.value = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(UltraPalette.chipBg(isDark))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.dlg_touch_current), color = UltraPalette.summary(isDark), fontSize = 10.sp)
                        Text(
                            "$curHz Hz",
                            color = UltraPalette.good(isDark),
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(UltraPalette.chipBg(isDark))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.dlg_touch_peak), color = UltraPalette.summary(isDark), fontSize = 10.sp)
                        Text(
                            "$peakHz Hz",
                            color = UltraPalette.accent(isDark),
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(UltraPalette.chipBg(isDark))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.dlg_touch_interval), color = UltraPalette.summary(isDark), fontSize = 10.sp)
                        Text(
                            String.format(Locale.US, "%.1fms", avgMs),
                            color = UltraPalette.title(isDark),
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UltraPalette.accent(isDark).copy(alpha = 0.12f))
                    .border(1.dp, UltraPalette.accent(isDark).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .pointerInteropFilter { ev ->
                        when (ev.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> {
                                timestamps.clear()
                                timestamps.addLast(ev.eventTime)
                                true
                            }
                            android.view.MotionEvent.ACTION_MOVE -> {
                                for (i in 0 until ev.historySize) {
                                    timestamps.addLast(ev.getHistoricalEventTime(i))
                                }
                                timestamps.addLast(ev.eventTime)
                                while (timestamps.size > 48) timestamps.removeFirst()
                                if (timestamps.size >= 6) {
                                    val spanMs = (timestamps.last() - timestamps.first()).coerceAtLeast(1L)
                                    val intervals = timestamps.size - 1
                                    val hz = ((intervals * 1000f) / spanMs).toInt().coerceIn(1, 2400)
                                    curHz = hz
                                    if (hz > peakHz) peakHz = hz
                                    avgMs = spanMs.toFloat() / intervals
                                }
                                true
                            }
                            else -> true
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.dlg_touch_swipe_here),
                    color = UltraPalette.accent(isDark),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { curHz = 0; peakHz = 0; avgMs = 0f; timestamps.clear() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_reset), color = UltraPalette.title(isDark))
                }
                Button(
                    onClick = { show.value = false },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary()
                ) {
                    Text(stringResource(R.string.action_close), color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
