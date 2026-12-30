/*
 * Ultra Game Mode+ Ultimate — Manual CPU/GPU, Thermal Cutoff & Core Affinity Page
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.CpuClusterInfo
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.core.ManualClusterTarget
import com.ultragamemode.plus.core.ManualTuningSpec
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualControlPage(
    state: UltraState,
    onOpenSettings: () -> Unit
) {
    val isDark = LocalIsDark.current
    val hw by HardwareTuner.hwState.collectAsState()
    val manualActive by HardwareTuner.manualActive.collectAsState()
    val thermalBypass by HardwareTuner.thermalBypassActive.collectAsState()
    val cutoffTripped by HardwareTuner.thermalCutoffTripped.collectAsState()

    val selMin = remember { mutableStateMapOf<String, Int>() }
    val selMax = remember { mutableStateMapOf<String, Int>() }
    val selGov = remember { mutableStateMapOf<String, String>() }

    var gpuMinMhz by remember { mutableIntStateOf(0) }
    var gpuMaxMhz by remember { mutableIntStateOf(0) }
    var gpuForceOn by remember { mutableStateOf(false) }
    var cpusetPreset by remember { mutableStateOf("stock") }
    var seeded by remember { mutableStateOf(false) }

    LaunchedEffect(hw.clusters, hw.gpu.available) {
        if (!seeded && hw.clusters.isNotEmpty()) {
            for (c in hw.clusters) {
                selMin[c.policyName] = c.infoMinKhz
                selMax[c.policyName] = c.curMaxKhz
                selGov[c.policyName] = c.governor
            }
            if (hw.gpu.available) {
                gpuMinMhz = hw.gpu.minMhz.takeIf { it > 0 } ?: hw.gpu.hwMinMhz
                gpuMaxMhz = hw.gpu.maxMhz.takeIf { it > 0 } ?: hw.gpu.hwMaxMhz
                gpuForceOn = hw.gpu.forceOn
            }
            seeded = true
        }
    }

    val showPicker = remember { mutableStateOf(false) }
    var pickerTitle by remember { mutableStateOf("") }
    var pickerOptions by remember { mutableStateOf<List<Pair<String, () -> Unit>>>(emptyList()) }

    val showBackupDialog = remember { mutableStateOf(false) }
    var backupSummaryText by remember { mutableStateOf("") }

    val cutoffC = state.getInt("persist.ugm.thermal_cutoff_c", 90).coerceIn(75, 100)

    UltraScreen(
        title = stringResource(R.string.cg_title),
        subtitle = if (manualActive) {
            stringResource(R.string.cg_sub_active_fmt, cutoffC)
        } else {
            stringResource(R.string.cg_sub_default)
        },
        onSettingsClick = onOpenSettings
    ) {
        item(key = "cg_thermal") {
            SectionHeader(stringResource(R.string.sec_thermal_control))
            SettingsGroupCard {
                DirectToggleRow(
                    checked = thermalBypass,
                    onCheckedChange = { state.toggleManualThermalBypass(it) },
                    title = stringResource(R.string.thermal_manual_title),
                    summary = when {
                        cutoffTripped -> stringResource(R.string.thermal_sum_tripped)
                        thermalBypass -> stringResource(R.string.thermal_sum_on_fmt, cutoffC)
                        else -> stringResource(R.string.thermal_sum_off_fmt, cutoffC)
                    },
                    accentOverride = UltraPalette.overdrive(isDark),
                    enabled = state.isRootAvailable && state.integrityReport.isUntampered(),
                    showDivider = false
                )
                UltraSliderRow(
                    state = state,
                    key = "persist.ugm.thermal_cutoff_c",
                    defaultValue = 90f,
                    valueRange = 75f..100f,
                    title = stringResource(R.string.thermal_cutoff_title),
                    summary = stringResource(R.string.thermal_cutoff_summary),
                    valueFormatter = { "${it.toInt()}°C" },
                    propFormatter = { it.toInt().toString() },
                    accentOverride = UltraPalette.overdrive(isDark)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.thermal_bypass",
                    defaultValue = true,
                    title = stringResource(R.string.thermal_auto_monster_title),
                    summary = stringResource(R.string.thermal_auto_monster_summary),
                    accentOverride = UltraPalette.overdrive(isDark)
                )
            }
        }

        item(key = "cg_monster_toggles") {
            SectionHeader(stringResource(R.string.sec_monster_cpugpu))
            SettingsGroupCard {
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.cpu_gov_perf",
                    defaultValue = true,
                    title = stringResource(R.string.cpu_lock_all_title),
                    summary = stringResource(R.string.cpu_lock_all_summary),
                    showDivider = false
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.gpu_max_lock",
                    defaultValue = true,
                    title = stringResource(R.string.gpu_peak_lock_title),
                    summary = stringResource(R.string.gpu_peak_lock_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.game_prio_boost",
                    defaultValue = true,
                    title = stringResource(R.string.game_prio_title),
                    summary = stringResource(R.string.game_prio_summary)
                )
            }
        }

        item(key = "cg_backup") {
            SectionHeader(stringResource(R.string.sec_orig_snapshot))
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (state.hasOriginalHwBackup) {
                            stringResource(R.string.snapshot_saved_desc)
                        } else {
                            stringResource(R.string.snapshot_empty_desc)
                        },
                        color = UltraPalette.summary(isDark),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallPillButton(
                            label = stringResource(R.string.action_backup),
                            accent = UltraPalette.good(isDark),
                            modifier = Modifier.weight(1f),
                            onClick = { state.saveOriginalHwSnapshot() }
                        )
                        SmallPillButton(
                            label = stringResource(R.string.action_restore),
                            accent = UltraPalette.accent(isDark),
                            modifier = Modifier.weight(1f),
                            onClick = { state.restoreOriginalHwSnapshot() }
                        )
                        SmallPillButton(
                            label = stringResource(R.string.action_view),
                            accent = UltraPalette.summary(isDark),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                backupSummaryText = HardwareTuner.getOriginalBackupSummary(state.appContext)
                                showBackupDialog.value = true
                            }
                        )
                    }
                }
            }
        }

        item(key = "cg_cpuset") {
            SectionHeader(stringResource(R.string.sec_cpuset))
            SettingsGroupCard {
                DirectSegmentedRow(
                    selectedValue = cpusetPreset,
                    values = listOf("stock", "sd8g3_gaming", "extreme_all"),
                    labels = listOf(
                        stringResource(R.string.cpuset_opt_stock),
                        stringResource(R.string.cpuset_opt_prime_big),
                        stringResource(R.string.cpuset_opt_all_top)
                    ),
                    title = stringResource(R.string.cpuset_title),
                    summary = stringResource(R.string.cpuset_summary),
                    onSelected = { cpusetPreset = it },
                    showDivider = false
                )
            }
        }

        if (hw.clusters.isNotEmpty()) {
            item(key = "cg_clusters_header") {
                SectionHeader(stringResource(R.string.sec_manual_clusters_fmt, hw.clusters.size))
            }
            items(hw.clusters.size, key = { "cluster_${hw.clusters[it].policyName}" }) { idx ->
                val c: CpuClusterInfo = hw.clusters[idx]
                val curMin = selMin[c.policyName] ?: c.infoMinKhz
                val curMax = selMax[c.policyName] ?: c.curMaxKhz
                val curGov = selGov[c.policyName] ?: c.governor
                val minPickerTitle = stringResource(R.string.picker_min_freq_fmt, c.label)
                val maxPickerTitle = stringResource(R.string.picker_max_freq_fmt, c.label)
                val govPickerTitle = stringResource(R.string.picker_gov_fmt, c.label)

                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = c.label,
                                    color = UltraPalette.title(isDark),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.range_mhz_fmt, c.hwMinMhz, c.hwMaxMhz),
                                    color = UltraPalette.summary(isDark),
                                    fontSize = 11.5.sp
                                )
                            }
                            StatusPill(label = "${c.curMhz} MHz", color = UltraPalette.accent(isDark))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PickerChip(
                                label = stringResource(R.string.chip_min),
                                value = "${curMin / 1000} MHz",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickerTitle = minPickerTitle
                                    pickerOptions = c.availFreqsKhz.map { f ->
                                        "${f / 1000} MHz" to {
                                            selMin[c.policyName] = f
                                            if ((selMax[c.policyName] ?: c.infoMaxKhz) < f) selMax[c.policyName] = f
                                        }
                                    }
                                    showPicker.value = true
                                }
                            )
                            PickerChip(
                                label = stringResource(R.string.chip_max),
                                value = "${curMax / 1000} MHz",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickerTitle = maxPickerTitle
                                    pickerOptions = c.availFreqsKhz.reversed().map { f ->
                                        "${f / 1000} MHz" to {
                                            selMax[c.policyName] = f
                                            if ((selMin[c.policyName] ?: c.infoMinKhz) > f) selMin[c.policyName] = f
                                        }
                                    }
                                    showPicker.value = true
                                }
                            )
                            PickerChip(
                                label = stringResource(R.string.chip_gov),
                                value = curGov,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickerTitle = govPickerTitle
                                    pickerOptions = c.availGovernors.map { g ->
                                        g to { selGov[c.policyName] = g }
                                    }
                                    showPicker.value = true
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SmallPillButton(
                                label = stringResource(R.string.btn_max_mhz_fmt, c.hwMaxMhz),
                                accent = UltraPalette.overdrive(isDark),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selMin[c.policyName] = c.infoMaxKhz
                                    selMax[c.policyName] = c.infoMaxKhz
                                    if (c.availGovernors.contains("performance")) selGov[c.policyName] = "performance"
                                }
                            )
                            SmallPillButton(
                                label = stringResource(R.string.btn_stock),
                                accent = UltraPalette.summary(isDark),
                                modifier = Modifier.weight(0.6f),
                                onClick = {
                                    selMin[c.policyName] = c.infoMinKhz
                                    selMax[c.policyName] = c.infoMaxKhz
                                    selGov[c.policyName] = if (c.availGovernors.contains("walt")) "walt" else "schedutil"
                                }
                            )
                        }
                    }
                }
            }
        }

        if (hw.gpu.available) {
            item(key = "cg_gpu") {
                val gpuMinTitle = stringResource(R.string.picker_gpu_min)
                val gpuMaxTitle = stringResource(R.string.picker_gpu_max)
                SectionHeader(stringResource(R.string.sec_manual_gpu_fmt, hw.gpu.vendor))
                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.gpu_kgsl_freq_fmt, hw.gpu.vendor),
                                    color = UltraPalette.title(isDark),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.gpu_range_load_fmt, hw.gpu.hwMinMhz, hw.gpu.hwMaxMhz, hw.gpu.loadPct),
                                    color = UltraPalette.summary(isDark),
                                    fontSize = 11.5.sp
                                )
                            }
                            StatusPill(label = "${hw.gpu.curMhz} MHz", color = UltraPalette.good(isDark))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PickerChip(
                                label = stringResource(R.string.chip_gpu_min),
                                value = "${if (gpuMinMhz > 0) gpuMinMhz else hw.gpu.hwMinMhz} MHz",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickerTitle = gpuMinTitle
                                    pickerOptions = hw.gpu.availFreqsMhz.map { f ->
                                        "$f MHz" to {
                                            gpuMinMhz = f
                                            if (gpuMaxMhz < f) gpuMaxMhz = f
                                        }
                                    }
                                    showPicker.value = true
                                }
                            )
                            PickerChip(
                                label = stringResource(R.string.chip_gpu_max),
                                value = "${if (gpuMaxMhz > 0) gpuMaxMhz else hw.gpu.hwMaxMhz} MHz",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickerTitle = gpuMaxTitle
                                    pickerOptions = hw.gpu.availFreqsMhz.reversed().map { f ->
                                        "$f MHz" to {
                                            gpuMaxMhz = f
                                            if (gpuMinMhz > f) gpuMinMhz = f
                                        }
                                    }
                                    showPicker.value = true
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SmallPillButton(
                                label = stringResource(R.string.btn_max_mhz_fmt, hw.gpu.hwMaxMhz),
                                accent = UltraPalette.overdrive(isDark),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    gpuMinMhz = hw.gpu.hwMaxMhz
                                    gpuMaxMhz = hw.gpu.hwMaxMhz
                                    gpuForceOn = true
                                }
                            )
                            SmallPillButton(
                                label = stringResource(R.string.btn_stock),
                                accent = UltraPalette.summary(isDark),
                                modifier = Modifier.weight(0.6f),
                                onClick = {
                                    gpuMinMhz = hw.gpu.hwMinMhz
                                    gpuMaxMhz = hw.gpu.hwMaxMhz
                                    gpuForceOn = false
                                }
                            )
                        }
                    }

                    DirectToggleRow(
                        checked = gpuForceOn,
                        onCheckedChange = { gpuForceOn = it },
                        title = stringResource(R.string.gpu_force_on_title),
                        summary = stringResource(R.string.gpu_force_on_summary),
                        accentOverride = UltraPalette.overdrive(isDark)
                    )
                }
            }
        }

        item(key = "cg_cores") {
            SectionHeader(stringResource(R.string.sec_active_cores))
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cores_help_desc),
                        color = UltraPalette.summary(isDark),
                        fontSize = 12.sp
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        hw.coreOnline.forEachIndexed { idx, online ->
                            val tint = when {
                                idx == 0 -> UltraPalette.accent(isDark)
                                online -> UltraPalette.good(isDark)
                                else -> UltraPalette.summary(isDark)
                            }
                            val coreLabel = when {
                                idx == 0 -> "CPU0 🔒"
                                online -> stringResource(R.string.core_on_fmt, idx)
                                else -> stringResource(R.string.core_off_fmt, idx)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tint.copy(alpha = if (online) 0.16f else 0.08f))
                                    .border(0.8.dp, tint.copy(alpha = if (online) 0.50f else 0.25f), RoundedCornerShape(12.dp))
                                    .clickable { state.setCpuCoreOnline(idx, !online) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = coreLabel,
                                    color = tint,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "cg_apply_buttons") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassButton(
                    onClick = {
                        val targets = hw.clusters.map { c ->
                            ManualClusterTarget(
                                policyName = c.policyName,
                                minKhz = selMin[c.policyName] ?: c.curMinKhz,
                                maxKhz = selMax[c.policyName] ?: c.curMaxKhz,
                                governor = selGov[c.policyName] ?: c.governor
                            )
                        }
                        state.applyManualTuning(
                            ManualTuningSpec(
                                clusters = targets,
                                gpuMinMhz = if (gpuMinMhz > 0) gpuMinMhz else hw.gpu.hwMinMhz,
                                gpuMaxMhz = if (gpuMaxMhz > 0) gpuMaxMhz else hw.gpu.hwMaxMhz,
                                gpuForceOn = gpuForceOn,
                                thermalBypass = thermalBypass,
                                thermalCutoffC = cutoffC,
                                cpusetPreset = cpusetPreset
                            )
                        )
                    },
                    tint = UltraPalette.accent(isDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.btn_apply_manual),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LiquidGlassButton(
                    onClick = { state.stopAllAndRestoreStock() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.btn_stop_overclock),
                        color = UltraPalette.overdrive(isDark),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    SuperDialog(
        title = pickerTitle,
        show = showPicker,
        onDismissRequest = { showPicker.value = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            pickerOptions.forEach { (label, onPick) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(UltraPalette.chipBg(isDark))
                        .clickable {
                            onPick()
                            showPicker.value = false
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = label,
                        color = UltraPalette.title(isDark),
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    SuperDialog(
        title = stringResource(R.string.dlg_orig_snapshot_title),
        show = showBackupDialog,
        onDismissRequest = { showBackupDialog.value = false }
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(UltraPalette.chipBg(isDark))
                    .padding(14.dp)
            ) {
                Text(
                    text = backupSummaryText,
                    color = UltraPalette.title(isDark),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp
                )
            }
            Button(
                onClick = { showBackupDialog.value = false },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary()
            ) {
                Text(text = stringResource(R.string.action_close), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PickerChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isDark = LocalIsDark.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(UltraPalette.chipBg(isDark))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = UltraPalette.summary(isDark), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = UltraPalette.accent(isDark),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun SmallPillButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.15f))
            .border(0.6.dp, accent.copy(alpha = 0.35f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
