/*
 * Ultra Game Mode+ Ultimate — Settings, Live Language Switcher, Integrity Audit & Credits Screen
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultragamemode.plus.BuildConfig
import com.ultragamemode.plus.R
import com.ultragamemode.plus.UltraBridge
import com.ultragamemode.plus.core.ActivityLog
import com.ultragamemode.plus.core.HardwareTuner
import com.ultragamemode.plus.core.LocaleHelper
import com.ultragamemode.plus.security.NativeShield
import com.ultragamemode.plus.security.StrVault
import com.ultragamemode.plus.service.OverlayHudService
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    state: UltraState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDark.current
    val caps = state.capabilities
    val hudMode by OverlayHudService.activeMode.collectAsState()
    val fpsSessions by HardwareTuner.fpsSessions.collectAsState()
    val logEntries by ActivityLog.entries.collectAsState()

    val showDiag = remember { mutableStateOf(false) }
    val loadingDiagStr = stringResource(R.string.hook_diag_loading)
    var diagText by remember { mutableStateOf(loadingDiagStr) }
    val showActivityLog = remember { mutableStateOf(false) }
    val showFpsStats = remember { mutableStateOf(false) }
    val showLangDialog = remember { mutableStateOf(false) }

    val langOptions = listOf(
        LocaleHelper.TAG_SYSTEM to stringResource(R.string.lang_system),
        LocaleHelper.TAG_EN to stringResource(R.string.lang_en),
        LocaleHelper.TAG_ZH_CN to stringResource(R.string.lang_zh_cn),
        LocaleHelper.TAG_VI to stringResource(R.string.lang_vi),
        LocaleHelper.TAG_RU to stringResource(R.string.lang_ru)
    )
    val currentLangLabel = langOptions.firstOrNull { it.first == state.selectedLanguageTag }?.second
        ?: stringResource(R.string.lang_system)

    val integrityOk = state.integrityReport.isUntampered()

    UltraScreen(
        title = stringResource(R.string.settings_title),
        subtitle = stringResource(R.string.settings_subtitle),
        onBackClick = onBack,
        bottomPaddingExtra = 32f
    ) {
        if (!integrityOk) {
            item(key = "set_integrity_alert") {
                IntegrityAlertBanner(report = state.integrityReport)
            }
        }

        // 1. Floating HUD & FPS Stats
        item(key = "set_hud") {
            SectionHeader(stringResource(R.string.sec_hud_fps))
            SettingsGroupCard {
                DirectSegmentedRow(
                    selectedValue = hudMode,
                    values = listOf("off", "fps", "compact", "gaming"),
                    labels = listOf(
                        stringResource(R.string.hud_mode_off),
                        stringResource(R.string.hud_mode_fps),
                        stringResource(R.string.hud_mode_compact),
                        stringResource(R.string.hud_mode_gaming)
                    ),
                    title = stringResource(R.string.quick_hud_title),
                    summary = stringResource(R.string.hud_settings_summary),
                    accentOverride = UltraPalette.accent(isDark),
                    onSelected = { state.setHudMode(it) },
                    showDivider = false
                )
                RowDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.hud_opacity_title), color = UltraPalette.title(isDark), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("${(state.hudOpacity * 100).toInt()}%", color = UltraPalette.accent(isDark), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LiquidGlassSlider(
                        value = state.hudOpacity,
                        onValueChange = { state.updateHudOpacity(it) },
                        onValueChangeFinished = { state.updateHudOpacity(state.hudOpacity) },
                        valueRange = 0.35f..0.96f,
                        surfaceColor = UltraPalette.cardBg(isDark),
                        isDark = isDark,
                        accentColor = UltraPalette.accent(isDark)
                    )
                }
                UltraActionRow(
                    title = stringResource(R.string.fps_history_title),
                    summary = if (fpsSessions.isEmpty()) {
                        stringResource(R.string.fps_history_empty)
                    } else {
                        stringResource(R.string.fps_history_count_fmt, fpsSessions.size)
                    },
                    badge = "${fpsSessions.size}",
                    badgeColor = UltraPalette.accent(isDark),
                    onClick = { showFpsStats.value = true }
                )
            }
        }

        // 2. Language, Appearance & Compatibility
        item(key = "set_appearance") {
            SectionHeader(stringResource(R.string.sec_appearance_lang))
            SettingsGroupCard {
                UltraActionRow(
                    title = stringResource(R.string.lang_title),
                    summary = stringResource(R.string.lang_summary),
                    badge = currentLangLabel,
                    badgeColor = UltraPalette.accent(isDark),
                    showDivider = false,
                    onClick = { showLangDialog.value = true }
                )
                UltraSegmentedRow(
                    state = state,
                    key = "persist.ugm.theme_mode",
                    defaultValue = "system",
                    title = stringResource(R.string.theme_title),
                    values = listOf("system", "light", "dark"),
                    labels = listOf(
                        stringResource(R.string.theme_system),
                        stringResource(R.string.theme_light),
                        stringResource(R.string.theme_dark)
                    )
                )
                UltraToggleRow(
                    state = state,
                    key = "persist.ugm.compat_bypass",
                    defaultValue = false,
                    title = stringResource(R.string.compat_bypass_title),
                    summary = stringResource(R.string.compat_bypass_summary),
                    accentOverride = UltraPalette.warn(isDark)
                )
            }
        }

        // 3. Environment & Security
        item(key = "set_env") {
            SectionHeader(stringResource(R.string.sec_environment))
            SettingsGroupCard {
                UltraActionRow(
                    title = stringResource(R.string.env_lsposed_title),
                    summary = stringResource(R.string.env_lsposed_summary),
                    badge = state.frameworkInfo,
                    badgeColor = if (state.isLspActive) UltraPalette.good(isDark) else UltraPalette.warn(isDark),
                    showDivider = false,
                    onClick = { state.refreshBridgeStatus() }
                )
                UltraActionRow(
                    title = stringResource(R.string.env_root_title),
                    summary = stringResource(R.string.env_root_summary),
                    badge = state.rootLabel,
                    badgeColor = if (state.isRootAvailable) UltraPalette.good(isDark) else UltraPalette.warn(isDark),
                    onClick = { state.recheckRoot() }
                )
                val ddTag = if (caps.hasDirectDriveNode) " · " + stringResource(R.string.env_direct_drive_hw_tag) else ""
                UltraActionRow(
                    title = stringResource(R.string.env_hw_profile_title),
                    summary = caps.summaryLine() + ddTag,
                    badge = caps.platform,
                    badgeColor = UltraPalette.accent(isDark),
                    onClick = { state.toast(caps.summaryLine()) }
                )
                UltraActionRow(
                    title = stringResource(R.string.env_integrity_title),
                    summary = if (integrityOk) {
                        stringResource(R.string.sec_status_verified)
                    } else {
                        stringResource(R.string.sec_status_tampered)
                    },
                    badge = if (integrityOk) stringResource(R.string.env_badge_verified) else stringResource(R.string.env_badge_tampered),
                    badgeColor = if (integrityOk) UltraPalette.good(isDark) else Color(0xFFEF4444),
                    onClick = { state.refreshNow() }
                )
            }
        }

        // 4. Restart GameBar & GameWatch Hooks & Logs
        item(key = "set_services_logs") {
            SectionHeader(stringResource(R.string.sec_hooks_logs))
            SettingsGroupCard {
                UltraActionRow(
                    title = stringResource(R.string.restart_gc_title),
                    summary = stringResource(R.string.restart_gc_summary),
                    badge = stringResource(R.string.action_restart),
                    showDivider = false,
                    onClick = {
                        state.restartTarget(
                            "cmd_restart_gamecube",
                            StrVault.s(StrVault.CMD_RESTART_GAMECUBE),
                            "GameCube"
                        )
                    }
                )
                UltraActionRow(
                    title = stringResource(R.string.restart_gw_title),
                    summary = stringResource(R.string.restart_gw_summary),
                    badge = stringResource(R.string.action_restart),
                    onClick = {
                        state.restartTarget(
                            "cmd_restart_gamewatch",
                            StrVault.s(StrVault.CMD_RESTART_GAMEWATCH),
                            "GameWatch"
                        )
                    }
                )
                UltraActionRow(
                    title = stringResource(R.string.restart_all_title),
                    summary = stringResource(R.string.restart_all_summary),
                    onClick = {
                        state.restartTarget(
                            "cmd_restart_all",
                            StrVault.s(StrVault.CMD_RESTART_ALL),
                            "GameCube & GameWatch"
                        )
                    }
                )
                UltraActionRow(
                    title = stringResource(R.string.hook_diag_title),
                    summary = stringResource(R.string.hook_diag_summary),
                    badge = stringResource(R.string.hook_diag_badge),
                    onClick = {
                        diagText = loadingDiagStr
                        showDiag.value = true
                        UltraBridge.readDiagnosticsAsync { diagText = it }
                    }
                )
                UltraActionRow(
                    title = stringResource(R.string.activity_log_title),
                    summary = stringResource(R.string.activity_log_summary_fmt, logEntries.size),
                    badge = stringResource(R.string.action_view),
                    onClick = { showActivityLog.value = true }
                )
            }
        }

        // 5. Export / Import & Factory Reset
        item(key = "set_backup") {
            SectionHeader(stringResource(R.string.sec_backup_restore))
            SettingsGroupCard {
                UltraActionRow(
                    title = stringResource(R.string.export_backup_title),
                    summary = stringResource(R.string.export_backup_summary),
                    showDivider = false,
                    onClick = { state.backupConfig() }
                )
                UltraActionRow(
                    title = stringResource(R.string.import_backup_title),
                    summary = stringResource(R.string.import_backup_summary),
                    onClick = { state.restoreConfig() }
                )
                UltraActionRow(
                    title = stringResource(R.string.reset_all_title),
                    summary = stringResource(R.string.reset_all_summary),
                    badge = stringResource(R.string.action_reset),
                    badgeColor = UltraPalette.overdrive(isDark),
                    onClick = { state.resetAll() }
                )
            }
        }

        // 6. About & Credits — Author: Rakibul Islam Rifat / Black Rose
        item(key = "set_about") {
            val authorDisplay = NativeShield.author().ifBlank { BuildConfig.AUTHOR_NAME }
            val sigPrefix = BuildConfig.APP_SIGNATURE_HASH.take(12).uppercase(Locale.US)
            val shieldTag = if (NativeShield.isNativeLoaded()) "libugm_shield.so" else "JVM"
            SectionHeader(stringResource(R.string.sec_about_credits))
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            color = UltraPalette.title(isDark),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusPill(
                            label = stringResource(R.string.about_version_badge),
                            color = UltraPalette.accent(isDark)
                        )
                    }
                    Text(
                        text = stringResource(R.string.about_author_label, authorDisplay),
                        color = UltraPalette.title(isDark).copy(alpha = 0.92f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.about_credits_detail),
                        color = UltraPalette.summary(isDark),
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp
                    )
                    Text(
                        text = stringResource(R.string.about_native_shield_fmt, shieldTag, sigPrefix),
                        color = UltraPalette.good(isDark).copy(alpha = 0.90f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    // Live Per-App Language Switcher Dialog
    SuperDialog(
        title = stringResource(R.string.lang_title),
        summary = stringResource(R.string.lang_summary),
        show = showLangDialog,
        onDismissRequest = { showLangDialog.value = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            langOptions.forEach { (tag, label) ->
                val selected = state.selectedLanguageTag == tag
                val accent = UltraPalette.accent(isDark)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accent.copy(alpha = 0.16f) else UltraPalette.chipBg(isDark))
                        .then(
                            if (selected) Modifier.border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            else Modifier
                        )
                        .clickable {
                            showLangDialog.value = false
                            state.changeLanguage(context, tag)
                        }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        color = if (selected) accent else UltraPalette.title(isDark),
                        fontSize = 14.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                    if (selected) {
                        Text(
                            text = "✓",
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = { showLangDialog.value = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_close), color = UltraPalette.title(isDark))
            }
        }
    }

    SuperDialog(
        title = stringResource(R.string.hook_diag_title),
        show = showDiag,
        onDismissRequest = { showDiag.value = false }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(UltraPalette.chipBg(isDark))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = diagText,
                    color = UltraPalette.title(isDark),
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 15.5.sp
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = { showDiag.value = false },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary()
            ) {
                Text(stringResource(R.string.action_close), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    SuperDialog(
        title = stringResource(R.string.activity_log_title),
        show = showActivityLog,
        onDismissRequest = { showActivityLog.value = false }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(UltraPalette.chipBg(isDark))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = if (logEntries.isEmpty()) stringResource(R.string.activity_log_empty) else logEntries.reversed().joinToString("\n"),
                    color = UltraPalette.title(isDark),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 15.5.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { ActivityLog.clear() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_clear), color = UltraPalette.title(isDark))
                }
                Button(
                    onClick = { showActivityLog.value = false },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary()
                ) {
                    Text(stringResource(R.string.action_close), color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    SuperDialog(
        title = stringResource(R.string.fps_history_title),
        show = showFpsStats,
        onDismissRequest = { showFpsStats.value = false }
    ) {
        val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (fpsSessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.fps_dialog_empty_help),
                        color = UltraPalette.summary(isDark),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                } else {
                    fpsSessions.forEach { rec ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(UltraPalette.chipBg(isDark))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = String.format(Locale.US, "Avg %.1f FPS · 1%% Low %.1f", rec.avgFps, rec.low1PctFps),
                                    color = UltraPalette.good(isDark),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(text = "${rec.durationSec}s", color = UltraPalette.summary(isDark), fontSize = 11.5.sp)
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%s · Min %d / Max %d · Peak CPU %.0f°C / Batt %.1f°C",
                                    dateFmt.format(Date(rec.startedAt)), rec.minFps, rec.maxFps, rec.peakCpuC, rec.peakBattC
                                ),
                                color = UltraPalette.summary(isDark),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { HardwareTuner.clearFpsSessions(state.appContext) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_clear), color = UltraPalette.title(isDark))
                }
                Button(
                    onClick = { showFpsStats.value = false },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary()
                ) {
                    Text(stringResource(R.string.action_close), color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
