package br.com.kobbo.gara.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import br.com.kobbo.gara.browser.BrowserViewModel
import br.com.kobbo.gara.browser.Tab
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(vm: BrowserViewModel) {
    val tab = vm.current

    BackHandler(enabled = vm.showTabs) { vm.showTabs = false }
    BackHandler(enabled = !vm.showTabs && tab?.canGoBack == true) { vm.goBack() }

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
                GeckoContent(tab)
                if (tab == null || tab.isHome) {
                    NewTabPage(vm, Modifier.fillMaxSize())
                }
            }
            BottomBar(vm)
        }

        if (vm.showTabs) {
            TabsScreen(vm)
        }
    }

    if (vm.showMenu && tab != null) {
        MenuSheet(vm, tab, onDismiss = { vm.showMenu = false })
    }
}

/** Uma única GeckoView; trocar de aba troca a sessão presa a ela. */
@Composable
private fun GeckoContent(tab: Tab?) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context -> GeckoView(context) },
        update = { view ->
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
        onRelease = { view -> view.releaseSession() },
    )
}
