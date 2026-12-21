package br.com.kobbo.gara.browser

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import br.com.kobbo.gara.BuildConfig
import br.com.kobbo.gara.GaraApp
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.ProgressDelegate.SecurityInformation
import org.mozilla.geckoview.GeckoSessionSettings

class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val runtime = (app as GaraApp).runtime

    val tabs = mutableStateListOf<Tab>()

    var currentId by mutableStateOf<Long?>(null)
        private set

    val current: Tab?
        get() = tabs.firstOrNull { it.id == currentId }

    var showTabs by mutableStateOf(false)
    var showMenu by mutableStateOf(false)

    init {
        newTab()
    }

    // ---- Abas ----

    fun newTab(isPrivate: Boolean = false, url: String? = null): Tab {
        val tab = createTab(isPrivate, open = true)
        tabs.add(tab)
        currentId = tab.id
        url?.let { tab.session.loadUri(it) }
        return tab
    }

    fun select(tab: Tab) {
        currentId = tab.id
        showTabs = false
    }

    fun close(tab: Tab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tabs.removeAt(index)
        if (currentId == tab.id) {
            val sameKind = tabs.filter { it.isPrivate == tab.isPrivate }
            currentId = (sameKind.lastOrNull() ?: tabs.lastOrNull())?.id
        }
        tab.session.close()
        if (tabs.none { !it.isPrivate } && current == null) newTab()
    }

    fun closeAll(isPrivate: Boolean) {
        val toClose = tabs.filter { it.isPrivate == isPrivate }
        tabs.removeAll(toClose)
        toClose.forEach { it.session.close() }
        if (current == null) currentId = tabs.lastOrNull()?.id
        if (tabs.none { !it.isPrivate }) newTab()
    }

    /** Link vindo de outro app (o Gara como navegador padrão). */
    fun openFromIntent(url: String) {
        val tab = current
        if (tab != null && tab.isHome && !tab.isPrivate) {
            tab.session.loadUri(url)
        } else {
            newTab(url = url)
        }
        showTabs = false
        showMenu = false
    }

    // ---- Navegação ----

    fun load(input: String) {
        val tab = current ?: newTab()
        tab.session.loadUri(UrlInput.toUrl(input, BuildConfig.SEARCH_URL))
    }

    fun goBack() = current?.session?.goBack()

    fun goForward() = current?.session?.goForward()

    fun reloadOrStop() {
        val tab = current ?: return
        if (tab.loading) tab.session.stop() else tab.session.reload()
    }

    fun goHome() {
        current?.session?.loadUri("about:blank")
    }

    fun setDesktopMode(tab: Tab, enabled: Boolean) {
        tab.desktopMode = enabled
        tab.session.settings.userAgentMode =
            if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        tab.session.settings.viewportMode =
            if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        tab.session.reload()
    }

    // ---- Sessões ----

    private fun createTab(isPrivate: Boolean, open: Boolean): Tab {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .build()
        val tab = Tab(GeckoSession(settings), isPrivate)
        attachDelegates(tab)
        if (open) tab.session.open(runtime)
        return tab
    }

    private fun attachDelegates(tab: Tab) {
        val session = tab.session

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                tab.url = url
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canGoForward = canGoForward
            }

            // Links com target="_blank" e window.open: abrem numa aba nova, do mesmo tipo.
            // O Gecko pede uma sessão ainda fechada e a abre ele mesmo.
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val child = createTab(tab.isPrivate, open = false)
                val index = tabs.indexOf(tab)
                tabs.add(if (index >= 0) index + 1 else tabs.size, child)
                currentId = child.id
                return GeckoResult.fromValue(child.session)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.loading = true
                tab.progress = 5
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.loading = false
                tab.progress = 100
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
            }

            override fun onSecurityChange(session: GeckoSession, securityInfo: SecurityInformation) {
                tab.isSecure = securityInfo.isSecure
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                tab.title = title.orEmpty()
            }

            override fun onCloseRequest(session: GeckoSession) {
                close(tab)
            }
        }
    }

    override fun onCleared() {
        tabs.forEach { it.session.close() }
        tabs.clear()
    }
}
