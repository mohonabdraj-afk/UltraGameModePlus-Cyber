/*
 * Ultra Game Mode+ Ultimate — Main Activity & Liquid Glass Navigation Root
 * Author: Rakibul Islam Rifat / Black Rose
 */
package com.ultragamemode.plus.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.ultragamemode.plus.R
import com.ultragamemode.plus.core.LocaleHelper
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

private data class UltraTab(@param:StringRes val labelRes: Int, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private lateinit var state: UltraState

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        state = UltraState(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        setContent {
            val themeMode = state.getString("persist.ugm.theme_mode", "dark").lowercase()
            val isDark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                )
            }
            LaunchedEffect(state.keepScreenOn) {
                if (state.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            val colors = if (isDark) darkColorScheme() else lightColorScheme()
            MiuixTheme(colors = colors) {
                UltraControlRoot(state = state, isDark = isDark)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        state.start()
    }

    override fun onStop() {
        super.onStop()
        state.stop()
    }

    override fun onDestroy() {
        state.destroy()
        super.onDestroy()
    }
}

private fun buildDashIcon(): ImageVector =
    ImageVector.Builder("Dash", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 4f); lineTo(10.5f, 4f); lineTo(10.5f, 11f); lineTo(4f, 11f); close()
            moveTo(13.5f, 4f); lineTo(20f, 4f); lineTo(20f, 8.5f); lineTo(13.5f, 8.5f); close()
            moveTo(13.5f, 11.5f); lineTo(20f, 11.5f); lineTo(20f, 20f); lineTo(13.5f, 20f); close()
            moveTo(4f, 14f); lineTo(10.5f, 14f); lineTo(10.5f, 20f); lineTo(4f, 20f); close()
        }
    }.build()

private fun buildCpuGpuIcon(): ImageVector =
    ImageVector.Builder("CpuGpu", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7f, 7f); lineTo(17f, 7f); lineTo(17f, 17f); lineTo(7f, 17f); close()
            moveTo(9.5f, 3.5f); lineTo(9.5f, 7f)
            moveTo(14.5f, 3.5f); lineTo(14.5f, 7f)
            moveTo(9.5f, 17f); lineTo(9.5f, 20.5f)
            moveTo(14.5f, 17f); lineTo(14.5f, 20.5f)
            moveTo(3.5f, 9.5f); lineTo(7f, 9.5f)
            moveTo(3.5f, 14.5f); lineTo(7f, 14.5f)
            moveTo(17f, 9.5f); lineTo(20.5f, 9.5f)
            moveTo(17f, 14.5f); lineTo(20.5f, 14.5f)
        }
    }.build()

private fun buildBoltIcon(): ImageVector =
    ImageVector.Builder("Power", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(13.2f, 2.5f)
            lineTo(5.5f, 13.2f)
            lineTo(11.8f, 13.2f)
            lineTo(10.6f, 21.5f)
            lineTo(18.5f, 10.6f)
            lineTo(12.2f, 10.6f)
            close()
        }
    }.build()

private fun buildDisplayIcon(): ImageVector =
    ImageVector.Builder("Display", 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(3.5f, 5.5f); lineTo(20.5f, 5.5f); lineTo(20.5f, 16.5f); lineTo(3.5f, 16.5f); close()
            moveTo(8.5f, 20f); lineTo(15.5f, 20f)
            moveTo(12f, 16.5f); lineTo(12f, 20f)
        }
    }.build()

@Composable
private fun UltraControlRoot(state: UltraState, isDark: Boolean) {
    val tabs = remember {
        listOf(
            UltraTab(R.string.tab_dashboard, buildDashIcon()),
            UltraTab(R.string.tab_cpu_gpu, buildCpuGpuIcon()),
            UltraTab(R.string.tab_power, buildBoltIcon()),
            UltraTab(R.string.tab_display, buildDisplayIcon())
        )
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()
    var showSettings by remember { mutableStateOf(false) }
    val accent = UltraPalette.accent(isDark)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    CompositionLocalProvider(
        LocalLiquidBackdrop provides backdrop,
        LocalIsDark provides isDark
    ) {
        Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                    beyondViewportPageCount = 1,
                    userScrollEnabled = true
                ) { page ->
                    when (page) {
                        0 -> DashboardPage(state = state, onOpenSettings = { showSettings = true })
                        1 -> ManualControlPage(state = state, onOpenSettings = { showSettings = true })
                        2 -> PowerAndRamPage(state = state, onOpenSettings = { showSettings = true })
                        else -> DisplayAndGpuPage(state = state, onOpenSettings = { showSettings = true })
                    }
                }

                // Authentic Kyant0 iOS 26 4-Tab Liquid Glass Bar
                LiquidBottomTabs(
                    selectedTabIndex = { pagerState.currentPage },
                    onTabSelected = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                    backdrop = backdrop,
                    tabsCount = tabs.size,
                    isDark = isDark,
                    accentColor = accent,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp)
                        .padding(bottom = navBottom + 14.dp)
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val selected = pagerState.currentPage == idx
                        val tint = if (selected) accent else UltraPalette.title(isDark).copy(alpha = 0.72f)
                        val tabLabel = stringResource(tab.labelRes)
                        LiquidBottomTab(
                            onClick = { scope.launch { pagerState.animateScrollToPage(idx) } }
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tabLabel,
                                modifier = Modifier.size(20.dp),
                                tint = tint
                            )
                            Text(
                                text = tabLabel,
                                color = tint,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Dedicated Settings Screen opened from top-right gear icon
                AnimatedVisibility(
                    visible = showSettings,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    SettingsScreen(
                        state = state,
                        onBack = { showSettings = false }
                    )
                }
            }
        }
    }
}
