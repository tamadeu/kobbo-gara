package br.com.kobbo.gara.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Panel
import br.com.kobbo.gara.browser.Tab
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(vm: BrowserViewModel) {
    val tab = vm.current

    BackHandler(enabled = vm.panel != null) { vm.panel = null }
    BackHandler(enabled = vm.panel == null && tab?.canGoBack == true) { vm.goBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                GeckoContent(tab, onRefresh = vm::refresh)
                if (tab == null || tab.isHome) {
                    NewTabPage(vm, Modifier.fillMaxSize())
                }
            }
            BottomBar(vm)
        }

        when (vm.panel) {
            Panel.TABS -> TabsScreen(vm)
            Panel.HISTORY -> HistoryScreen(vm)
            Panel.BOOKMARKS -> BookmarksScreen(vm)
            Panel.DOWNLOADS -> DownloadsScreen(vm)
            Panel.LOGINS -> LoginsScreen(vm)
            null -> Unit
        }
    }

    if (vm.showMenu && tab != null) {
        MenuSheet(vm, tab, onDismiss = { vm.showMenu = false })
    }

    PromptHost(vm)
}

/**
 * Uma única GeckoView, dentro de um SwipeRefreshLayout para puxar e atualizar.
 * Trocar de aba troca a sessão presa à GeckoView.
 */
@Composable
private fun GeckoContent(tab: Tab?, onRefresh: () -> Unit) {
    val currentTab by rememberUpdatedState(tab)
    val refresh by rememberUpdatedState(onRefresh)
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            SwipeRefreshLayout(context).apply {
                addView(
                    GeckoView(context),
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
                setOnRefreshListener { refresh() }
                // Só puxa para atualizar quando a página está no topo.
                setOnChildScrollUpCallback { _, _ ->
                    val t = currentTab
                    t == null || t.isHome || t.scrollY > 0
                }
                setColorSchemeColors(accent)
                setProgressBackgroundColorSchemeColor(surface)
            }
        },
        update = { layout ->
            val view = layout.getChildAt(0) as GeckoView
            layout.isRefreshing = tab?.refreshing == true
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
        onRelease = { layout -> (layout.getChildAt(0) as GeckoView).releaseSession() },
    )
}
