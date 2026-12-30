/*
 * Ultra Game Mode+ Ultimate — Direct Drive Power, Battery & RAM/UFS Page
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.BypassController
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.core.SysfsPaths
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.roundToInt

@Composable
fun PowerAndRamPage(
    state: UltraState,
    onOpenSettings: () -> Unit
) {
    val isDark = LocalIsDark.current
    val caps = state.capabilities
    val telemetry by BypassController.telemetry.collectAsState()
    val lastEvent by BypassController.lastEvent.collectAsState()
    val isBusy by BypassController.isBusy.collectAsState()
    val guardActive by BypassController.guardRunning.collectAsState()
    val ramProfile by HardwareTuner.activeRamProfile.collectAsState()
    val hw by HardwareTuner.hwState.collectAsState()

    UltraScreen(
        title = stringResource(R.string.pwr_title),
        subtitle = stringResource(R.string.pwr_subtitle),
        onSettingsClick = onOpenSettings
    ) {
        item(key = "pwr_hero") {
            DirectDriveHeroCard(
                telemetry = telemetry,
                guardActive = guardActive
            )
        }

        item(key = "pwr_banner") {
            AnimatedVisibility(visible = lastEvent != null) {
                lastEvent?.let { ev ->
                    val tint = if (ev.isWarning) UltraPalette.warn(isDark) else UltraPalette.good(isDark)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(tint.copy(alpha = 0.14f))
                            .border(0.75.dp, tint.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                            .clickable { BypassController.clearEvent() }
                            .padding(horizontal = 15.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(tint))
                        Text(
                            text = ev.message,
                            color = UltraPalette.title(isDark),
                            fontSize = 12.5.sp,
                            lineHeight = 16.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item(key = "pwr_direct_drive") {
            SectionHeader(stringResource(R.string.sec_direct_drive))
            SettingsGroupCard {
                val switchSummary = when {
                    isBusy -> stringResource(R.string.dd_sum_applying)
                    telemetry.bypassEnabled -> stringResource(R.string.dd_sum_active)
                    !telemetry.hasRoot -> stringResource(R.string.dd_sum_no_root)
                    !telemetry.usbOnline -> stringResource(R.string.dd_sum_unplugged)
                    !telemetry.meetsBatteryFloor -> stringResource(
                        R.string.dd_sum_low_batt_fmt,
                        telemetry.capacity,
                        SysfsPaths.MIN_SAFE_CAPACITY
                    )
                    else -> stringResource(R.string.dd_sum_ready)
                }
                DirectToggleRow(
                    checked = telemetry.bypassEnabled,
                    onCheckedChange = { if (!isBusy) state.toggleDirectDrive(it) },
                    title = stringResource(R.string.dd_title),
                    summary = switchSummary,
                    enabled = (telemetry.bypassEnabled || telemetry.canEnableBypass) && state.integrityReport.isUntampered(),
                    showDivider = false
                )

                RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuardStatusChip(
                        label = stringResource(R.string.guard_chip_usb),
                        value = if (telemetry.usbOnline) stringResource(R.string.guard_val_online) else stringResource(R.string.guard_val_offline),
                        ok = telemetry.usbOnline,
                        modifier = Modifier.weight(1f)
                    )
                    GuardStatusChip(
                        label = stringResource(R.string.guard_chip_floor),
                        value = if (telemetry.capacity >= 0) "${telemetry.capacity}%" else "--%",
                        ok = telemetry.meetsBatteryFloor,
                        modifier = Modifier.weight(1f)
                    )
                    GuardStatusChip(
                        label = stringResource(R.string.guard_chip_250ms),
                        value = if (guardActive) stringResource(R.string.guard_val_active) else stringResource(R.string.guard_val_standby),
                        ok = guardActive || !telemetry.bypassEnabled,
                        modifier = Modifier.weight(1f)
                    )
                }

                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.hw_bypass_gamebar",
                    defaultValue = caps.hasDirectDriveNode,
                    title = stringResource(R.string.dd_gamebar_title),
                    summary = stringResource(R.string.dd_gamebar_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.hw_bypass_auto_off_exit",
                    defaultValue = false,
                    title = stringResource(R.string.dd_auto_off_title),
                    summary = stringResource(R.string.dd_auto_off_summary)
                )
            }
        }

        item(key = "pwr_charge_limit") {
            SectionHeader(stringResource(R.string.sec_charge_limit))
            SettingsGroupCard {
                DirectToggleRow(
                    checked = state.chargeLimitEnabled,
                    onCheckedChange = { state.updateChargeLimit(it, state.chargeLimitPct) },
                    title = stringResource(R.string.cl_pause_title),
                    summary = if (state.chargeLimitEnabled) {
                        stringResource(
                            R.string.cl_sum_on_fmt,
                            state.chargeLimitPct,
                            (state.chargeLimitPct - 5).coerceAtLeast(25)
                        )
                    } else {
                        stringResource(R.string.cl_sum_off)
                    },
                    enabled = state.isRootAvailable && telemetry.nodePresent && state.integrityReport.isUntampered(),
                    showDivider = false
                )
                if (state.chargeLimitEnabled) {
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
                                text = stringResource(R.string.cl_threshold_label),
                                color = UltraPalette.title(isDark),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${state.chargeLimitPct}%",
                                color = UltraPalette.accent(isDark),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LiquidGlassSlider(
                            value = state.chargeLimitPct.toFloat(),
                            onValueChange = { state.chargeLimitPct = it.roundToInt().coerceIn(50, 95) },
                            onValueChangeFinished = { state.updateChargeLimit(true, state.chargeLimitPct) },
                            valueRange = 50f..95f,
                            surfaceColor = UltraPalette.cardBg(isDark),
                            isDark = isDark,
                            accentColor = UltraPalette.accent(isDark)
                        )
                    }
                }
            }
        }

        item(key = "pwr_ram_ufs") {
            SectionHeader(stringResource(R.string.sec_ram_bus_storage))
            SettingsGroupCard {
                DirectSegmentedRow(
                    selectedValue = ramProfile,
                    values = listOf("stock", "balanced", "gaming", "max_load"),
                    labels = listOf(
                        stringResource(R.string.ram_opt_stock),
                        stringResource(R.string.ram_opt_balanced),
                        stringResource(R.string.ram_opt_gaming),
                        stringResource(R.string.ram_opt_max_load)
                    ),
                    title = stringResource(R.string.ram_profile_title),
                    summary = stringResource(R.string.ram_profile_summary),
                    accentOverride = UltraPalette.accent(isDark),
                    onSelected = { state.applyRamUfsProfile(it) },
                    showDivider = false
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.ddr_bus_max",
                    defaultValue = true,
                    title = stringResource(R.string.ddr_bus_title),
                    summary = stringResource(R.string.ddr_bus_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.ufs_turbo",
                    defaultValue = true,
                    title = stringResource(R.string.ufs_boost_title),
                    summary = stringResource(R.string.ufs_boost_summary)
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.ram_clean_launch",
                    defaultValue = false,
                    title = stringResource(R.string.ram_clean_launch_title),
                    summary = stringResource(R.string.ram_clean_launch_summary)
                )
                UltraActionRow(
                    title = stringResource(R.string.ram_reclaim_now_title),
                    summary = if (hw.ramTotalGb > 0f) {
                        stringResource(R.string.ram_reclaim_used_fmt, hw.ramUsedGb, hw.ramTotalGb)
                    } else {
                        stringResource(R.string.ram_reclaim_default_sum)
                    },
                    badge = stringResource(R.string.action_clean),
                    badgeColor = UltraPalette.accent(isDark),
                    onClick = { state.reclaimPageCache() }
                )
            }
        }

        item(key = "pwr_footer") {
            SubtleFooter(stringResource(R.string.pwr_footer_note))
        }
    }
}

@Composable
private fun GuardStatusChip(
    label: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDark.current
    val tint = if (ok) UltraPalette.good(isDark) else UltraPalette.overdrive(isDark)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(tint.copy(alpha = 0.12f))
            .border(0.65.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(13.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = UltraPalette.summary(isDark), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
