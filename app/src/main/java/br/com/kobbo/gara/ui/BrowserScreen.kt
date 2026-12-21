package br.com.kobbo.gara.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel
import br.com.kobbo.gara.browser.Tab
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(vm: BrowserViewModel) {
    val tab = vm.current
    val fullscreen = tab?.fullscreen == true
    val density = LocalDensity.current
    val activity = LocalContext.current as? Activity

    BackHandler(enabled = fullscreen) { vm.exitFullScreen() }
    BackHandler(enabled = !fullscreen && vm.panel != null) {
        vm.panel = if (vm.panel == Panel.SITE_PERMISSIONS) Panel.SETTINGS else null
    }
    BackHandler(enabled = !fullscreen && vm.panel == null && tab?.canGoBack == true) { vm.goBack() }

    FullscreenEffect(activity, fullscreen, landscape = tab?.let { it.fullscreen && it.videoLandscape } == true)

    // ---- Barra que se esconde ao rolar ----
    var barHeight by remember { mutableIntStateOf(0) }
    var barHidden by remember { mutableStateOf(false) }
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val imeBottom = WindowInsets.ime.getBottom(density)
    val canHide = vm.settings.hideToolbarOnScroll &&
        tab != null && !tab.isHome && !tab.loading && imeBottom == 0 && vm.panel == null

    LaunchedEffect(tab) {
        val t = tab ?: return@LaunchedEffect
        barHidden = false
        var last = t.scrollY
        snapshotFlow { t.scrollY }.collect { y ->
            val delta = y - last
            last = y
            when {
                y <= 0 -> barHidden = false
                delta > 12 -> barHidden = true
                delta < -12 -> barHidden = false
            }
        }
    }

    // Esconde só a parte da barra; a faixa da navegação do Android continua.
    val hideAmount = (barHeight - navBottom).coerceAtLeast(0)
    val barOffset by animateIntAsState(if (barHidden && canHide) hideAmount else 0, label = "barOffset")
    // Quanto da página fica atrás da barra (o Gecko recorta essa faixa para elementos fixos).
    val overlap = (barHeight - barOffset - imeBottom).coerceAtLeast(0)

    // ---- Deslizar entre abas ----
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val swipe = remember { Animatable(0f) }
    var barWidth by remember { mutableIntStateOf(0) }
    val swipeThreshold = with(density) { 96.dp.toPx() }
    var pastThreshold by remember { mutableStateOf(false) }

    fun onSwipe(dx: Float) {
        // Sem aba anterior, o arrasto para a direita resiste.
        val resist = swipe.value + dx > 0 && vm.neighbor(-1) == null
        val next = swipe.value + if (resist) dx * 0.25f else dx
        val crossed = abs(next) > swipeThreshold && !(next > 0 && vm.neighbor(-1) == null)
        if (crossed != pastThreshold) {
            pastThreshold = crossed
            if (crossed) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch { swipe.snapTo(next) }
    }

    fun onSwipeEnd(velocity: Float) {
        pastThreshold = false
        scope.launch {
            val offset = swipe.value
            val width = barWidth.toFloat().coerceAtLeast(swipeThreshold * 2)
            val fling = with(density) { 1000.dp.toPx() }
            val goNext = offset < -swipeThreshold || (offset < 0 && velocity < -fling)
            val goPrevious = vm.neighbor(-1) != null &&
                (offset > swipeThreshold || (offset > 0 && velocity > fling))
            when {
                goNext -> {
                    swipe.animateTo(-width, tween(140))
                    vm.switchTab(1)
                    swipe.snapTo(width)
                    swipe.animateTo(0f, tween(200))
                }
                goPrevious -> {
                    swipe.animateTo(width, tween(140))
                    vm.switchTab(-1)
                    swipe.snapTo(-width)
                    swipe.animateTo(0f, tween(200))
                }
                else -> swipe.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
        }
    }

    // ---- Miniaturas das abas ----
    var geckoView by remember { mutableStateOf<GeckoView?>(null) }

    fun capture(t: Tab) {
        val view = geckoView ?: return
        if (t.isHome || view.session !== t.session) return
        try {
            view.capturePixels().accept({ bitmap ->
                if (bitmap != null) {
                    val scaled = Bitmap.createScaledBitmap(bitmap, bitmap.width / 3, bitmap.height / 3, true)
                    if (scaled !== bitmap) bitmap.recycle()
                    t.thumbnail = scaled.asImageBitmap()
                }
            }, { })
        } catch (e: Exception) {
            // A GeckoView ainda não está pronta para capturar.
        }
    }

    LaunchedEffect(vm.panel) {
        if (vm.panel == Panel.TABS) tab?.let { capture(it) }
    }
    LaunchedEffect(tab?.id, tab?.loading) {
        val t = tab ?: return@LaunchedEffect
        if (!t.loading && !t.isHome) {
            delay(1200)
            capture(t)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (fullscreen) Modifier else Modifier.statusBarsPadding())
                .imePadding()
        ) {
            GeckoContent(
                tab = tab,
                toolbarMaxHeight = if (fullscreen) 0 else barHeight,
                clipping = if (fullscreen) 0 else -overlap,
                pullToRefresh = vm.settings.pullToRefresh,
                onRefresh = vm::refresh,
                onView = { geckoView = it },
            )
            if (tab == null || tab.isHome) {
                NewTabPage(
                    vm,
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = with(density) { overlap.toDp() }),
                )
            }
        }

        if (!fullscreen) {
            ReadAloudBar(
                vm.readAloud,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = with(density) { (barHeight - barOffset).coerceAtLeast(0).toDp() }),
            )
            BottomBar(
                vm,
                Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged {
                        barHeight = it.height
                        barWidth = it.width
                    }
                    .offset { IntOffset(0, barOffset) },
                swipeOffset = swipe.value,
                swipeThreshold = swipeThreshold,
                onSwipe = ::onSwipe,
                onSwipeEnd = ::onSwipeEnd,
            )

            when (vm.panel) {
                Panel.TABS -> TabsScreen(vm)
                Panel.HISTORY -> HistoryScreen(vm)
                Panel.BOOKMARKS -> BookmarksScreen(vm)
                Panel.DOWNLOADS -> DownloadsScreen(vm)
                Panel.LOGINS -> LoginsScreen(vm)
                Panel.SETTINGS -> SettingsScreen(vm)
                Panel.SITE_PERMISSIONS -> SitePermissionsScreen(vm)
                null -> Unit
            }
        }
    }

    if (vm.showMenu && tab != null && !fullscreen) {
        MenuSheet(vm, tab, onDismiss = { vm.showMenu = false })
    }

    PromptHost(vm)
    SitePermissionHost(vm)
    AndroidPermissionHost(vm)
}

/** Esconde as barras do sistema na tela cheia e gira a tela para vídeos deitados. */
@Composable
private fun FullscreenEffect(activity: Activity?, fullscreen: Boolean, landscape: Boolean) {
    val view = LocalView.current
    DisposableEffect(fullscreen) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            if (fullscreen) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
    DisposableEffect(landscape) {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { }
    }
}

/**
 * SwipeRefreshLayout com a GeckoView dentro. A referência fica guardada porque o
 * SwipeRefreshLayout também tem o círculo de carregamento como filho.
 */
private class GeckoRefreshLayout(context: Context) : SwipeRefreshLayout(context) {
    val gecko = GeckoView(context)

    init {
        addView(gecko, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}

/** Últimos valores passados à GeckoView, para não repetir chamadas a cada recomposição. */
private class GeckoViewState {
    var toolbarMaxHeight = -1
    var clipping = Int.MIN_VALUE
}

/**
 * Uma única GeckoView, dentro de um SwipeRefreshLayout para puxar e atualizar.
 * Trocar de aba troca a sessão presa à GeckoView.
 */
@Composable
private fun GeckoContent(
    tab: Tab?,
    toolbarMaxHeight: Int,
    clipping: Int,
    pullToRefresh: Boolean,
    onRefresh: () -> Unit,
    onView: (GeckoView) -> Unit,
) {
    val currentTab by rememberUpdatedState(tab)
    val refresh by rememberUpdatedState(onRefresh)
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val state = remember { GeckoViewState() }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            GeckoRefreshLayout(context).apply {
                onView(gecko)
                setOnRefreshListener { refresh() }
                // Só puxa para atualizar quando a página está no topo.
                setOnChildScrollUpCallback { _, _ ->
                    val t = currentTab
                    t == null || t.isHome || t.fullscreen || t.scrollY > 0
                }
                setColorSchemeColors(accent)
                setProgressBackgroundColorSchemeColor(surface)
            }
        },
        update = { layout ->
            val view = layout.gecko
            layout.isEnabled = pullToRefresh
            layout.isRefreshing = tab?.refreshing == true

            if (state.toolbarMaxHeight != toolbarMaxHeight) {
                state.toolbarMaxHeight = toolbarMaxHeight
                view.setDynamicToolbarMaxHeight(toolbarMaxHeight)
            }
            if (state.clipping != clipping) {
                state.clipping = clipping
                view.setVerticalClipping(clipping)
            }

            val session = tab?.session
            // Lido aqui para que o bloco rode de novo quando uma aba aberta por
            // target="_blank" carregar: só então a sessão dela está aberta.
            @Suppress("UNUSED_VARIABLE")
            val trigger = tab?.url to tab?.loading
            if (session != null && session.isOpen && view.session !== session) {
                view.releaseSession()
                view.setSession(session)
            }
        },
        onRelease = { layout -> layout.gecko.releaseSession() },
    )
}
