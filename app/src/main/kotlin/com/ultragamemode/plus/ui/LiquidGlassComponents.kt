/*
 * Ultra Game Mode+ Ultimate — Liquid Glass UI Components
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.ultragamemode.plus.R
import com.ultragamemode.plus.security.IntegrityGuard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

val LocalLiquidBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalIsDark = compositionLocalOf { true }
internal val LocalLiquidBottomTabScale = staticCompositionLocalOf { { 1f } }

object UltraPalette {
    fun screenBg(isDark: Boolean): Color = if (isDark) Color(0xFF05070E) else Color(0xFFF1F4FA)
    fun cardBg(isDark: Boolean): Color = if (isDark) Color(0xFF0E1424) else Color(0xFFFFFFFF)
    fun cardBorderStart(isDark: Boolean): Color = if (isDark) Color(0x4000E5FF) else Color(0x300284C7)
    fun cardBorderEnd(isDark: Boolean): Color = if (isDark) Color(0x35B537FF) else Color(0x226366F1)
    fun title(isDark: Boolean): Color = if (isDark) Color(0xFFF4F8FF) else Color(0xFF0D1321)
    fun summary(isDark: Boolean): Color = if (isDark) Color(0xFF8C9BB8) else Color(0xFF5A6782)
    fun section(isDark: Boolean): Color = if (isDark) Color(0xFF38E8FF) else Color(0xFF0284C7)
    fun divider(isDark: Boolean): Color = if (isDark) Color(0xFF223152).copy(alpha = 0.72f) else Color(0xFFCBD5E1).copy(alpha = 0.65f)
    fun accent(isDark: Boolean): Color = if (isDark) Color(0xFF00E5FF) else Color(0xFF0284C7)
    fun iosGreen(isDark: Boolean): Color = if (isDark) Color(0xFF00F5A0) else Color(0xFF059669)
    fun overdrive(isDark: Boolean): Color = if (isDark) Color(0xFFFF3D6E) else Color(0xFFE11D48)
    fun good(isDark: Boolean): Color = if (isDark) Color(0xFF00F5A0) else Color(0xFF059669)
    fun warn(isDark: Boolean): Color = if (isDark) Color(0xFFFFC940) else Color(0xFFD97706)
    fun chipBg(isDark: Boolean): Color = if (isDark) Color(0xFF161F36) else Color(0xFFE8EEF8)
}

@Composable
fun UltraScreen(
    title: String,
    subtitle: String? = null,
    onSettingsClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    bottomPaddingExtra: Float = 114f,
    content: LazyListScope.() -> Unit
) {
    val isDark = LocalIsDark.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(UltraPalette.screenBg(isDark))
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(Color(0x2800E5FF), Color(0x14B537FF), Color.Transparent)
                        } else {
                            listOf(Color(0x1C0284C7), Color(0x106366F1), Color.Transparent)
                        },
                        center = Offset(size.width * 0.18f, 0f),
                        radius = size.width * 0.92f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(Color(0x1EFF3D6E), Color.Transparent)
                        } else {
                            listOf(Color(0x12E11D48), Color.Transparent)
                        },
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.72f
                    )
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (onBackClick != null) 8.dp else 20.dp, top = topInset + 12.dp, end = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBackClick != null) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            modifier = Modifier.size(22.dp),
                            tint = UltraPalette.title(isDark)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = UltraPalette.title(isDark),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            text = subtitle,
                            color = UltraPalette.summary(isDark),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (onSettingsClick != null) {
                IconButton(onClick = onSettingsClick) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        modifier = Modifier.size(23.dp),
                        tint = UltraPalette.title(isDark).copy(alpha = 0.85f)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical(),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset + bottomPaddingExtra.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    val isDark = LocalIsDark.current
    Row(
        modifier = modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.5.dp, height = 13.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(UltraPalette.accent(isDark), UltraPalette.overdrive(isDark))
                    )
                )
        )
        Text(
            text = title.uppercase(),
            color = UltraPalette.section(isDark),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        )
    }
}

@Composable
fun SubtleFooter(text: String) {
    val isDark = LocalIsDark.current
    Text(
        text = text,
        color = UltraPalette.summary(isDark),
        fontSize = 12.sp,
        lineHeight = 16.5.sp,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
    )
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDark.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (isDark) listOf(Color(0xFF121A2E), Color(0xFF0C1120))
                    else listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFF))
                )
            )
            .border(
                width = 0.85.dp,
                brush = Brush.linearGradient(
                    listOf(UltraPalette.cardBorderStart(isDark), UltraPalette.cardBorderEnd(isDark))
                ),
                shape = shape
            ),
        content = content
    )
}

@Composable
fun RowDivider() {
    val isDark = LocalIsDark.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(0.5.dp)
            .background(UltraPalette.divider(isDark))
    )
}

@Composable
fun UltraToggleRow(
    state: UltraState,
    key: String,
    defaultValue: Boolean,
    title: String,
    summary: String? = null,
    accentOverride: Color? = null,
    enabled: Boolean = true,
    disabledNote: String? = null,
    showDivider: Boolean = true
) {
    val isDark = LocalIsDark.current
    val checked = if (enabled) state.getBool(key, defaultValue) else false
    val accent = accentOverride ?: UltraPalette.iosGreen(isDark)
    val contentAlpha = if (enabled) 1f else 0.45f
    if (showDivider) RowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable { state.setBool(key, !checked) } else Modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = UltraPalette.title(isDark).copy(alpha = contentAlpha),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            val displaySummary = if (!enabled && !disabledNote.isNullOrEmpty()) disabledNote else summary
            if (!displaySummary.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = displaySummary,
                    color = UltraPalette.summary(isDark).copy(alpha = if (enabled) 1f else 0.75f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
        Box(modifier = Modifier.graphicsLayer { alpha = contentAlpha }) {
            LiquidGlassSwitch(
                checked = checked,
                onCheckedChange = { if (enabled) state.setBool(key, it) },
                surfaceColor = UltraPalette.cardBg(isDark),
                isDark = isDark,
                accentColor = accent
            )
        }
    }
}

@Composable
fun UltraSliderRow(
    state: UltraState,
    key: String,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    title: String,
    summary: String? = null,
    valueFormatter: (Float) -> String,
    propFormatter: (Float) -> String,
    accentOverride: Color? = null,
    enabled: Boolean = true,
    disabledNote: String? = null,
    showDivider: Boolean = true
) {
    val isDark = LocalIsDark.current
    val accent = accentOverride ?: UltraPalette.accent(isDark)
    val contentAlpha = if (enabled) 1f else 0.45f
    val persisted = state.getFloat(key, defaultValue).coerceIn(valueRange.start, valueRange.endInclusive)
    var localVal by remember(key, state.revision) { mutableFloatStateOf(persisted) }
    val syncEps = ((valueRange.endInclusive - valueRange.start) * 0.015f).coerceAtLeast(0.006f)
    LaunchedEffect(persisted) {
        if (abs(localVal - persisted) > syncEps) {
            localVal = persisted
        }
    }

    if (showDivider) RowDivider()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 13.dp)
            .graphicsLayer { alpha = contentAlpha }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = UltraPalette.title(isDark),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (enabled) valueFormatter(localVal) else stringResource(R.string.label_unavailable),
                color = if (enabled) accent else UltraPalette.summary(isDark),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        val displaySummary = if (!enabled && !disabledNote.isNullOrEmpty()) disabledNote else summary
        if (!displaySummary.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = displaySummary,
                color = UltraPalette.summary(isDark),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LiquidGlassSlider(
            value = localVal,
            onValueChange = { v ->
                if (enabled) {
                    localVal = v
                    state.setSliderValue(key, propFormatter(v), isFinal = false)
                }
            },
            onValueChangeFinished = {
                if (enabled) {
                    state.setSliderValue(key, propFormatter(localVal), isFinal = true)
                }
            },
            valueRange = valueRange,
            surfaceColor = UltraPalette.cardBg(isDark),
            isDark = isDark,
            accentColor = accent
        )
    }
}

@Composable
fun UltraSegmentedRow(
    state: UltraState,
    key: String,
    defaultValue: String,
    title: String,
    summary: String? = null,
    values: List<String>,
    labels: List<String>,
    accentOverride: Color? = null,
    enabled: Boolean = true,
    disabledNote: String? = null,
    onSelected: ((String) -> Unit)? = null,
    showDivider: Boolean = true
) {
    val isDark = LocalIsDark.current
    val current = state.getString(key, defaultValue)
    val accent = accentOverride ?: UltraPalette.accent(isDark)
    val contentAlpha = if (enabled) 1f else 0.45f

    if (showDivider) RowDivider()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 13.dp)
            .graphicsLayer { alpha = contentAlpha }
    ) {
        Text(
            text = title,
            color = UltraPalette.title(isDark),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        val displaySummary = if (!enabled && !disabledNote.isNullOrEmpty()) disabledNote else summary
        if (!displaySummary.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = displaySummary,
                color = UltraPalette.summary(isDark),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(UltraPalette.chipBg(isDark))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            values.forEachIndexed { idx, v ->
                val selected = current.equals(v, ignoreCase = true)
                val chipAccent = if (selected && v.equals("overdrive", ignoreCase = true)) {
                    UltraPalette.overdrive(isDark)
                } else accent
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) chipAccent else Color.Transparent)
                        .then(
                            if (enabled) Modifier.clickable {
                                if (onSelected != null) onSelected(v) else state.setString(key, v)
                            } else Modifier
                        )
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labels[idx],
                        color = if (selected) Color.White else UltraPalette.title(isDark).copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun UltraActionRow(
    title: String,
    summary: String? = null,
    badge: String? = null,
    badgeColor: Color? = null,
    showDivider: Boolean = true,
    onClick: () -> Unit
) {
    val isDark = LocalIsDark.current
    if (showDivider) RowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = UltraPalette.title(isDark),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (!summary.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = UltraPalette.summary(isDark),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
        if (!badge.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background((badgeColor ?: UltraPalette.accent(isDark)).copy(alpha = 0.16f))
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(
                    text = badge,
                    color = badgeColor ?: UltraPalette.accent(isDark),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun StatusPill(label: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .border(0.75.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun IntegrityAlertBanner(report: IntegrityGuard.Report, modifier: Modifier = Modifier) {
    if (report.isUntampered()) return
    val isDark = LocalIsDark.current
    val alertColor = Color(0xFFEF4444)
    val reasonRes = when (report.status) {
        IntegrityGuard.Status.SIGNATURE_MISMATCH -> R.string.sec_reason_sig_mismatch
        IntegrityGuard.Status.PACKAGE_RENAMED -> R.string.sec_reason_pkg_renamed
        IntegrityGuard.Status.DEBUGGER_ATTACHED -> R.string.sec_reason_debugger
        IntegrityGuard.Status.HOOK_TAMPER_DETECTED -> R.string.sec_reason_hook_tamper
        IntegrityGuard.Status.PATCHER_INSTALLER -> R.string.sec_reason_patcher
        else -> R.string.sec_reason_sig_mismatch
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(alertColor.copy(alpha = 0.14f))
            .border(1.dp, alertColor.copy(alpha = 0.50f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.sec_alert_title),
            color = alertColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(reasonRes),
            color = UltraPalette.title(isDark),
            fontSize = 12.sp,
            lineHeight = 16.5.sp
        )
    }
}

/**
 * Authentic Kyant0 AndroidLiquidGlass Button (Surface & Tinted Capsule styles).
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit
) {
    val isDark = LocalIsDark.current
    val activeBackdrop = rememberCanvasBackdrop {
        drawRect(UltraPalette.screenBg(isDark))
        if (tint.isSpecified) drawRect(tint.copy(alpha = 0.28f))
    }
    val scope = rememberCoroutineScope()
    val interactiveHighlight = remember(scope) { InteractiveHighlight(scope) }

    val defaultSurface = if (tint.isSpecified) Color.Unspecified else {
        if (isDark) Color(0xFF28282D).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.78f)
    }
    val resolvedSurface = if (surfaceColor.isSpecified) surfaceColor else defaultSurface

    Row(
        modifier = modifier
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(3.dp.toPx())
                    val minDim = size.minDimension
                    if (minDim > 8f) {
                        val maxR = minDim * 0.45f
                        lens(
                            refractionHeight = 10.dp.toPx().coerceAtMost(maxR),
                            refractionAmount = 18.dp.toPx().coerceAtMost(maxR)
                        )
                    }
                },
                highlight = { Highlight.Default.copy(alpha = if (isDark) 0.55f else 0.75f) },
                shadow = { Shadow(radius = 8.dp, color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.12f)) },
                layerBlock = {
                    val width = size.width.coerceAtLeast(1f)
                    val height = size.height.coerceAtLeast(1f)
                    val progress = interactiveHighlight.pressProgress
                    val s = lerp(1f, 1f + 4.dp.toPx() / height, progress)
                    val maxOff = size.minDimension.coerceAtLeast(1f)
                    val off = interactiveHighlight.offset
                    translationX = maxOff * tanh(0.05f * off.x / maxOff)
                    translationY = maxOff * tanh(0.05f * off.y / maxOff)
                    val maxDragScale = 4.dp.toPx() / height
                    val angle = atan2(off.y, off.x)
                    scaleX = s + maxDragScale * abs(cos(angle) * off.x / size.maxDimension.coerceAtLeast(1f)) * (width / height).coerceAtMost(1f)
                    scaleY = s + maxDragScale * abs(sin(angle) * off.y / size.maxDimension.coerceAtLeast(1f)) * (height / width).coerceAtMost(1f)
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.78f))
                    }
                    if (resolvedSurface.isSpecified) {
                        drawRect(resolvedSurface)
                    }
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier)
            .height(48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        content = content
    )
}

/**
 * Authentic Kyant0 iOS 26 Liquid Glass Bottom Tab Bar.
 * Uses real 3-layer combined refraction (screen backdrop + tinted tabs backdrop + moving glass lens pill),
 * chromatic aberration, AGSL touch highlight, and spring velocity jelly squash-stretch BOTH when
 * dragging side-to-side AND when tapping between tabs.
 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val latestOnSelect by rememberUpdatedState(onTabSelected)

    val containerColor = if (isDark) Color(0xFF141418).copy(alpha = 0.56f) else Color(0xFFFAFAFC).copy(alpha = 0.62f)
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    BoxWithConstraints(
        modifier = modifier
            .height(64.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val padPx = with(density) { 4.dp.toPx() }
        val innerWidthPx = (totalWidthPx - padPx * 2f).coerceAtLeast(1f)
        val tabWidthPx = innerWidthPx / tabsCount.coerceAtLeast(1)

        val offsetAnimation = remember { Animatable(0f) }
        val maxPanelShiftPx = with(density) { 4.dp.toPx() }
        val computePanelOffsetPx: () -> Float = {
            val frac = (offsetAnimation.value / totalWidthPx.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            maxPanelShiftPx * frac.sign * EaseOut.transform(abs(frac))
        }

        var currentIndex by remember { mutableIntStateOf(selectedTabIndex()) }
        val dampedDrag = remember(scope, tabsCount, tabWidthPx) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).coerceAtLeast(1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val target = targetValue.roundToInt().coerceIn(0, tabsCount - 1)
                    if (target != currentIndex) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    currentIndex = target
                    animateToValue(target.toFloat())
                    scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { _, dragAmount ->
                    val delta = (dragAmount.x / tabWidthPx) * if (isLtr) 1f else -1f
                    updateValue((targetValue + delta).coerceIn(0f, (tabsCount - 1).toFloat()))
                    scope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                }
            )
        }

        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { idx ->
                    if (idx != currentIndex) {
                        currentIndex = idx
                        dampedDrag.animateToValue(idx.toFloat())
                    }
                }
        }
        LaunchedEffect(dampedDrag) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { idx -> latestOnSelect(idx) }
        }

        val interactiveHighlight = remember(scope, tabWidthPx, isLtr) {
            InteractiveHighlight(
                animationScope = scope,
                position = { sz, _ ->
                    val panelShift = computePanelOffsetPx()
                    Offset(
                        x = if (isLtr) (dampedDrag.value + 0.5f) * tabWidthPx + panelShift
                        else sz.width - (dampedDrag.value + 0.5f) * tabWidthPx + panelShift,
                        y = sz.height / 2f
                    )
                }
            )
        }

        // Layer 1: Base frosted liquid glass capsule containing all tabs
        Row(
            modifier = Modifier
                .graphicsLayer { translationX = computePanelOffsetPx() }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(8.dp.toPx())
                        val minDim = size.minDimension
                        if (minDim > 8f) {
                            val maxR = minDim * 0.45f
                            lens(
                                refractionHeight = 24.dp.toPx().coerceAtMost(maxR),
                                refractionAmount = 24.dp.toPx().coerceAtMost(maxR),
                                depthEffect = true
                            )
                        }
                    },
                    highlight = { Highlight.Default.copy(alpha = if (isDark) 0.58f else 0.80f) },
                    shadow = { Shadow(radius = 14.dp, color = Color.Black.copy(alpha = if (isDark) 0.45f else 0.14f)) },
                    layerBlock = {
                        val p = dampedDrag.pressProgress
                        val s = lerp(1f, 1f + 14.dp.toPx() / size.width.coerceAtLeast(1f), p)
                        scaleX = s
                        scaleY = s
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(64.dp)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        // Layer 2: Hidden accent-tinted tab backdrop captured for real glass lens magnification!
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides { lerp(1f, 1.18f, dampedDrag.pressProgress) }
        ) {
            Row(
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = computePanelOffsetPx() }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = {
                            val p = dampedDrag.pressProgress
                            vibrancy()
                            blur(8.dp.toPx())
                            val minDim = size.minDimension
                            if (minDim > 8f) {
                                val maxR = minDim * 0.45f
                                lens(
                                    refractionHeight = (24.dp.toPx() * p).coerceAtMost(maxR),
                                    refractionAmount = (24.dp.toPx() * p).coerceAtMost(maxR)
                                )
                            }
                        },
                        highlight = { Highlight.Default.copy(alpha = dampedDrag.pressProgress) },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(56.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        // Layer 3: Draggable refractive liquid glass selector pill (iOS 26 style)
        val pillWidthDp = with(density) { tabWidthPx.toDp() }
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    val panelShift = computePanelOffsetPx()
                    translationX = if (isLtr) {
                        dampedDrag.value * tabWidthPx + panelShift
                    } else {
                        size.width - (dampedDrag.value + 1f) * tabWidthPx + panelShift
                    }
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDrag.modifier)
                .drawBackdrop(
                    backdrop = combinedBackdrop,
                    shape = { CircleShape },
                    effects = {
                        val p = dampedDrag.pressProgress
                        val minDim = size.minDimension
                        if (minDim > 8f && p > 0.01f) {
                            val maxR = minDim * 0.45f
                            lens(
                                refractionHeight = (10.dp.toPx() * p).coerceAtMost(maxR),
                                refractionAmount = (14.dp.toPx() * p).coerceAtMost(maxR),
                                chromaticAberration = true
                            )
                        }
                    },
                    highlight = { Highlight.Default.copy(alpha = dampedDrag.pressProgress) },
                    shadow = { Shadow(radius = 8.dp, color = Color.Black.copy(alpha = 0.22f * dampedDrag.pressProgress)) },
                    innerShadow = {
                        val p = dampedDrag.pressProgress
                        InnerShadow(radius = (8f * p).dp, alpha = p)
                    },
                    layerBlock = {
                        scaleX = dampedDrag.scaleX
                        scaleY = dampedDrag.scaleY
                        val vel = (dampedDrag.velocity / 10f).coerceIn(-0.22f, 0.22f)
                        scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val p = dampedDrag.pressProgress
                        drawRect(
                            if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                            alpha = 1f - p
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * p))
                    }
                )
                .height(56.dp)
                .width(pillWidthDp)
        )
    }
}

/**
 * Authentic Kyant0 iOS 26 Liquid Glass Toggle Switch (matching github.com/Kyant0/AndroidLiquidGlass).
 * 64x28dp capsule track + 40x24dp wide pill thumb that swells into a crystal-clear magnifying
 * refractive glass lens with chromatic aberration & jelly squash-stretch when pressed/dragged/toggled.
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    surfaceColor: Color,
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)

    val trackOff = if (isDark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.20f)
    val dragWidthPx = with(density) { 20f.dp.toPx() }
    val padPx = with(density) { 2f.dp.toPx() }

    var didDrag by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }

    val damped = remember(scope, dragWidthPx) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = if (checked) 1f else 0f,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.48f,
            onDragStarted = {},
            onDragStopped = {
                val target = if (didDrag) targetValue >= 0.5f else !latestChecked
                didDrag = false
                fraction = if (target) 1f else 0f
                animateToValue(fraction)
                if (target != latestChecked) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    latestOnChange(target)
                }
            },
            onDrag = { _, dragAmount ->
                if (!didDrag && abs(dragAmount.x) > 0.25f) didDrag = true
                val delta = dragAmount.x / dragWidthPx.coerceAtLeast(1f)
                fraction = (if (isLtr) fraction + delta else fraction - delta).coerceIn(0f, 1f)
            }
        )
    }

    LaunchedEffect(fraction) { damped.updateValue(fraction) }
    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (target != fraction) {
            fraction = target
            damped.animateToValue(target)
        }
    }

    val trackBackdrop = rememberLayerBackdrop()
    val baseSurfaceBackdrop = rememberCanvasBackdrop { drawRect(surfaceColor) }
    val combinedThumbBackdrop = rememberCombinedBackdrop(
        baseSurfaceBackdrop,
        rememberBackdrop(trackBackdrop) { drawBd ->
            val p = damped.pressProgress
            val sx = lerp(2f / 3f, 0.78f, p)
            val sy = lerp(0f, 0.78f, p)
            scale(sx, sy) { drawBd() }
        }
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        // Capsule Track (64x28dp)
        Box(
            modifier = Modifier
                .layerBackdrop(trackBackdrop)
                .clip(CircleShape)
                .drawBehind {
                    val f = damped.value.coerceIn(0f, 1f)
                    drawRect(androidx.compose.ui.graphics.lerp(trackOff, accentColor, f))
                }
                .pointerInput(Unit) {
                    detectTapGestures {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnChange(!latestChecked)
                    }
                }
                .size(64.dp, 28.dp)
        )

        // Wide iOS 26 Liquid Glass Pill Thumb (40x24dp)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val f = damped.value.coerceIn(0f, 1f)
                    translationX = if (isLtr) {
                        lerp(padPx, padPx + dragWidthPx, f)
                    } else {
                        lerp(-padPx, -(padPx + dragWidthPx), f)
                    }
                }
                .then(damped.modifier)
                .drawBackdrop(
                    backdrop = combinedThumbBackdrop,
                    shape = { CircleShape },
                    effects = {
                        val p = damped.pressProgress
                        blur(8.dp.toPx() * (1f - p))
                        val minDim = size.minDimension
                        if (minDim > 8f && p > 0.01f) {
                            val maxR = minDim * 0.45f
                            lens(
                                refractionHeight = (5.dp.toPx() * p).coerceAtMost(maxR),
                                refractionAmount = (10.dp.toPx() * p).coerceAtMost(maxR),
                                chromaticAberration = true
                            )
                        }
                    },
                    highlight = {
                        val p = damped.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = p
                        )
                    },
                    shadow = {
                        Shadow(radius = 4.dp, color = Color.Black.copy(alpha = 0.08f))
                    },
                    innerShadow = {
                        val p = damped.pressProgress
                        InnerShadow(radius = (4f * p).dp, alpha = p)
                    },
                    layerBlock = {
                        scaleX = damped.scaleX
                        scaleY = damped.scaleY
                        val vel = (damped.velocity / 50f).coerceIn(-0.2f, 0.2f)
                        scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val p = damped.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - p))
                    }
                )
                .size(40.dp, 24.dp)
        )
    }
}

@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    surfaceColor: Color,
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)

    val trackOff = if (isDark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.20f)
    val thumbW = 40.dp
    val thumbH = 24.dp
    val trackBackdrop = rememberLayerBackdrop()
    val baseSurfaceBackdrop = rememberCanvasBackdrop { drawRect(surfaceColor) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val thumbWPx = with(density) { thumbW.toPx() }
        val travelPx = (totalPx - thumbWPx).coerceAtLeast(1f)

        var didDrag by remember { mutableStateOf(false) }
        val damped = remember(scope, travelPx, valueRange) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = latestValue.coerceIn(valueRange.start, valueRange.endInclusive),
                valueRange = valueRange,
                visibilityThreshold = span * 0.002f,
                initialScale = 1f,
                pressedScale = 1.48f,
                onDragStarted = {},
                onDragStopped = {
                    if (didDrag) {
                        didDrag = false
                        latestOnChange(targetValue)
                    }
                    latestOnFinish()
                },
                onDrag = { _, dragAmount ->
                    if (!didDrag && abs(dragAmount.x) > 0.2f) didDrag = true
                    val delta = span * (dragAmount.x / travelPx) * (if (isLtr) 1f else -1f)
                    val next = (targetValue + delta).coerceIn(valueRange.start, valueRange.endInclusive)
                    updateValue(next)
                    latestOnChange(next)
                }
            )
        }

        LaunchedEffect(latestValue) {
            if (!didDrag && abs(damped.targetValue - latestValue) > span * 0.005f) {
                damped.animateToValue(latestValue.coerceIn(valueRange.start, valueRange.endInclusive))
            }
        }

        val combinedThumbBackdrop = rememberCombinedBackdrop(
            baseSurfaceBackdrop,
            rememberBackdrop(trackBackdrop) { drawBd ->
                val p = damped.pressProgress
                val sx = lerp(2f / 3f, 1f, p)
                val sy = lerp(0f, 1f, p)
                scale(sx, sy) { drawBd() }
            }
        )

        val progress = ((damped.value - valueRange.start) / span).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layerBackdrop(trackBackdrop),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(trackOff)
                    .pointerInput(travelPx, valueRange) {
                        detectTapGestures { offset ->
                            val frac = ((offset.x - thumbWPx / 2f) / travelPx).coerceIn(0f, 1f)
                            val target = (if (isLtr) valueRange.start + frac * span else valueRange.endInclusive - frac * span)
                                .coerceIn(valueRange.start, valueRange.endInclusive)
                            damped.animateToValue(target)
                            latestOnChange(target)
                            latestOnFinish()
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }

        val xPx = (progress * travelPx).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(if (isLtr) xPx else -xPx, 0) }
                .then(damped.modifier)
                .drawBackdrop(
                    backdrop = combinedThumbBackdrop,
                    shape = { CircleShape },
                    effects = {
                        val p = damped.pressProgress
                        blur(8.dp.toPx() * (1f - p))
                        val minDim = size.minDimension
                        if (minDim > 8f && p > 0.01f) {
                            val maxR = minDim * 0.45f
                            lens(
                                refractionHeight = (8.dp.toPx() * p).coerceAtMost(maxR),
                                refractionAmount = (12.dp.toPx() * p).coerceAtMost(maxR),
                                chromaticAberration = true
                            )
                        }
                    },
                    highlight = {
                        val p = damped.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = p
                        )
                    },
                    shadow = { Shadow(radius = 4.dp, color = Color.Black.copy(alpha = 0.08f)) },
                    innerShadow = {
                        val p = damped.pressProgress
                        InnerShadow(radius = (4f * p).dp, alpha = p)
                    },
                    layerBlock = {
                        scaleX = damped.scaleX
                        scaleY = damped.scaleY
                        val vel = (damped.velocity / 10f).coerceIn(-0.2f, 0.2f)
                        scaleX /= 1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val p = damped.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - p))
                    }
                )
                .size(thumbW, thumbH)
        )
    }
}
