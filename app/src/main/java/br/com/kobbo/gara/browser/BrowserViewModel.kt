package br.com.kobbo.gara.browser

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import br.com.kobbo.gara.BuildConfig
import br.com.kobbo.gara.GaraApp
import br.com.kobbo.gara.data.Bookmark
import br.com.kobbo.gara.data.DownloadItem
import br.com.kobbo.gara.data.DownloadWriter
import br.com.kobbo.gara.data.HistoryItem
import br.com.kobbo.gara.data.DataSaverMode
import br.com.kobbo.gara.data.TabsStore
import br.com.kobbo.gara.data.ThemeMode
import br.com.kobbo.gara.data.TrackingLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.io.InputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.Autocomplete.LoginEntry
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource
import org.mozilla.geckoview.GeckoSession.ProgressDelegate.SecurityInformation
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AlertPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AuthPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AutocompleteRequest
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BasePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BeforeUnloadPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ButtonPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ColorPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PopupPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptInstanceDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import org.mozilla.geckoview.GeckoSession.PromptDelegate.RepostConfirmPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.TextPrompt
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequest
import org.json.JSONObject
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebResponse

class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val garaApp = app as GaraApp
    private val runtime = garaApp.runtime
    private val library = garaApp.library
    private val logins = garaApp.logins
    private val downloadNotifier = garaApp.downloadNotifier
    val account = garaApp.account

    /** Aba em que a pessoa está entrando na Conta Kobbo. */
    private var loginTabId: Long? = null
    val extension = garaApp.extension
    private val tabsStore = TabsStore(app)

    val tabs = mutableStateListOf<Tab>()

    var currentId by mutableStateOf<Long?>(null)
        private set

    val current: Tab?
        get() = tabs.firstOrNull { it.id == currentId }

    var panel by mutableStateOf<Panel?>(null)
    var showMenu by mutableStateOf(false)

    /** Pedidos da página esperando resposta; a interface mostra o primeiro. */
    val prompts = mutableStateListOf<PendingPrompt>()

    val bookmarks = mutableStateListOf<Bookmark>()
    val history = mutableStateListOf<HistoryItem>()
    val downloads = mutableStateListOf<DownloadItem>()
    val savedLogins = mutableStateListOf<LoginEntry>()

    /** Sites pedindo acesso a algo; a interface pergunta um de cada vez. */
    val sitePermissions = mutableStateListOf<SitePermissionRequest>()

    /** Permissões do Android a pedir pela Activity. */
    val androidPermissions = mutableStateListOf<AndroidPermissionRequest>()

    private var saveJob: Job? = null

    init {
        restoreTabs()
        refreshBookmarks()
        // Downloads que estavam rodando quando o app fechou ficam pausados.
        viewModelScope.launch(Dispatchers.IO) {
            library.pauseInterrupted { DownloadWriter.sizeOf(getApplication(), Uri.parse(it)) }
        }
    }

    // ---- Abas ----

    fun newTab(isPrivate: Boolean = false, url: String? = null): Tab {
        val tab = createTab(isPrivate, open = true)
        tabs.add(tab)
        setCurrent(tab)
        url?.let { tab.session.loadUri(it) }
        return tab
    }

    /** Aba vizinha da atual, entre as do mesmo tipo (normais ou privadas). */
    fun neighbor(step: Int): Tab? {
        val tab = current ?: return null
        val list = tabs.filter { it.isPrivate == tab.isPrivate }
        val index = list.indexOf(tab)
        return if (index < 0) null else list.getOrNull(index + step)
    }

    /** Vai para a próxima aba (step 1) ou a anterior (-1). Depois da última, abre uma nova. */
    fun switchTab(step: Int) {
        val target = neighbor(step)
        when {
            target != null -> setCurrent(target)
            step > 0 -> newTab(isPrivate = current?.isPrivate == true)
        }
    }

    fun select(tab: Tab) {
        setCurrent(tab)
        panel = null
    }

    /** A última aba fechada, para desfazer. */
    private var lastClosed: ClosedTab? = null

    private class ClosedTab(
        val index: Int,
        val url: String?,
        val title: String,
        val state: String?,
        val isPrivate: Boolean,
        val thumbnail: ImageBitmap?,
    )

    /** Reabre a última aba fechada, no mesmo lugar e com o histórico dela. */
    fun undoClose() {
        val closed = lastClosed ?: return
        lastClosed = null
        val tab = createTab(closed.isPrivate, open = false).apply {
            url = closed.url
            title = closed.title
            sessionState = closed.state
            thumbnail = closed.thumbnail
            needsRestore = true
        }
        tabs.add(closed.index.coerceIn(0, tabs.size), tab)
        scheduleSave()
    }

    fun close(tab: Tab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        lastClosed = ClosedTab(
            index = index,
            url = if (tab.isHome) null else tab.url,
            title = tab.title,
            state = tab.sessionState,
            isPrivate = tab.isPrivate,
            thumbnail = tab.thumbnail,
        )
        tabs.removeAt(index)
        if (currentId == tab.id) {
            val next = tabs.lastOrNull { it.isPrivate == tab.isPrivate } ?: tabs.lastOrNull()
            setCurrent(next)
        }
        closeSessionLater(tab)
        if (tabs.none { !it.isPrivate } && current == null) newTab()
        scheduleSave()
    }

    fun closeAll(isPrivate: Boolean) {
        val toClose = tabs.filter { it.isPrivate == isPrivate }
        tabs.removeAll(toClose)
        toClose.forEach { closeSessionLater(it) }
        if (current == null) setCurrent(tabs.lastOrNull())
        if (tabs.none { !it.isPrivate }) newTab()
        scheduleSave()
    }

    /** Link vindo de outro app (o Gara como navegador padrão). */
    fun openFromIntent(url: String) {
        val tab = current
        if (tab != null && tab.isHome && !tab.isPrivate) {
            tab.session.loadUri(url)
        } else {
            newTab(url = url)
        }
        panel = null
        showMenu = false
    }

    private fun setCurrent(tab: Tab?) {
        if (tab != null) activate(tab)
        currentId = tab?.id
        scheduleSave()
    }

    /** Abre de verdade uma aba restaurada, com o histórico de navegação dela. */
    private fun activate(tab: Tab) {
        if (!tab.needsRestore) return
        tab.needsRestore = false
        tab.session.open(runtime)
        val state = tab.sessionState?.let { GeckoSession.SessionState.fromString(it) }
        val url = tab.url
        when {
            state != null -> tab.session.restoreState(state)
            url != null && !tab.isHome -> tab.session.loadUri(url)
        }
    }

    // Fecha a sessão depois que a GeckoView já trocou para outra aba.
    private fun closeSessionLater(tab: Tab) {
        viewModelScope.launch {
            delay(300)
            if (tab.session.isOpen) tab.session.close()
        }
    }

    // ---- Restaurar abas ----

    private fun restoreTabs() {
        val (saved, selected) = tabsStore.load()
        if (saved.isEmpty()) {
            newTab()
            return
        }
        saved.forEach { s ->
            val tab = createTab(isPrivate = false, open = false)
            tab.url = s.url
            tab.title = s.title
            tab.sessionState = s.state
            tab.needsRestore = true
            tabs.add(tab)
        }
        setCurrent(tabs.getOrNull(selected) ?: tabs.last())
    }

    fun saveTabsNow() {
        saveJob?.cancel()
        val normal = tabs.filter { !it.isPrivate }
        val saved = normal.map {
            TabsStore.SavedTab(url = if (it.isHome) null else it.url, title = it.title, state = it.sessionState)
        }
        val index = normal.indexOfFirst { it.id == currentId }.let { if (it < 0) normal.lastIndex else it }
        viewModelScope.launch(Dispatchers.IO) { tabsStore.save(saved, index.coerceAtLeast(0)) }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(1500)
            saveTabsNow()
        }
    }

    // ---- Navegação ----

    fun load(input: String) {
        val tab = current ?: newTab()
        tab.session.loadUri(UrlInput.toUrl(input, settings.searchEngine.template))
    }

    /** Abre um endereço da biblioteca (histórico, favoritos) na aba atual. */
    fun openUrl(url: String) {
        load(url)
        panel = null
    }

    fun goBack() = current?.session?.goBack()

    fun goForward() = current?.session?.goForward()

    fun reloadOrStop() {
        val tab = current ?: return
        if (tab.loading) tab.session.stop() else tab.session.reload()
    }

    /** Puxar para atualizar. */
    fun refresh() {
        val tab = current ?: return
        if (tab.isHome) {
            tab.refreshing = false
            return
        }
        tab.refreshing = true
        tab.session.reload()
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

    fun openPanel(target: Panel) {
        panel = target
        showMenu = false
        when (target) {
            Panel.HISTORY -> refreshHistory()
            Panel.BOOKMARKS -> refreshBookmarks()
            Panel.DOWNLOADS -> refreshDownloads()
            Panel.LOGINS -> refreshLogins()
            Panel.SITE_PERMISSIONS -> refreshSitePermissions()
            Panel.TABS, Panel.SETTINGS -> Unit
        }
    }

    // ---- Favoritos ----

    fun isBookmarked(url: String?): Boolean = url != null && bookmarks.any { it.url == url }

    fun toggleBookmark(tab: Tab) {
        val url = tab.url ?: return
        if (tab.isHome) return
        val remove = isBookmarked(url)
        val title = tab.label
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (remove) library.removeBookmark(url) else library.addBookmark(url, title)
            }
            refreshBookmarks()
            toast(if (remove) "Removido dos favoritos" else "Salvo nos favoritos")
        }
    }

    fun removeBookmark(url: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { library.removeBookmark(url) }
            refreshBookmarks()
        }
    }

    private fun refreshBookmarks() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { library.bookmarks() }
            bookmarks.clear()
            bookmarks.addAll(list)
        }
    }

    // ---- Histórico ----

    fun refreshHistory(query: String = "") {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { library.history(query) }
            history.clear()
            history.addAll(list)
        }
    }

    fun deleteHistory(url: String) {
        history.removeAll { it.url == url }
        viewModelScope.launch(Dispatchers.IO) { library.deleteHistory(url) }
    }

    fun clearHistory() {
        history.clear()
        viewModelScope.launch(Dispatchers.IO) { library.clearHistory() }
    }

    // ---- Downloads ----

    /** Bytes já gravados de cada download em andamento, para a barra de progresso. */
    val downloadProgress = mutableStateMapOf<Long, Long>()
    private val downloadJobs = HashMap<Long, Job>()
    private val removingDownloads = HashSet<Long>()

    fun refreshDownloads() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { library.downloads() }
            downloads.clear()
            downloads.addAll(list)
        }
    }

    /** Tira da lista. Se o download não terminou, apaga também o arquivo incompleto. */
    fun removeDownload(item: DownloadItem) {
        removingDownloads.add(item.id)
        downloadJobs.remove(item.id)?.cancel()
        downloads.remove(item)
        downloadProgress.remove(item.id)
        downloadNotifier.cancel(item.id)
        val incomplete = item.status != DownloadItem.DONE
        viewModelScope.launch(Dispatchers.IO) {
            if (incomplete) item.uri?.let { DownloadWriter.delete(getApplication(), Uri.parse(it)) }
            library.deleteDownload(item.id)
        }
    }

    fun pauseDownload(item: DownloadItem) {
        downloadJobs[item.id]?.cancel()
    }

    /** Continua de onde parou, se o servidor permitir; senão, recomeça do zero. */
    fun resumeDownload(item: DownloadItem) {
        if (downloadJobs.containsKey(item.id)) return
        val url = item.url
        val uri = item.uri?.let(Uri::parse)
        if (url == null || uri == null) {
            toast("Este download não pode ser retomado")
            return
        }
        val request = WebRequest.Builder(url)
            .apply { if (item.bytes > 0) addHeader("Range", "bytes=${item.bytes}-") }
            .build()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { library.updateDownload(item.id, DownloadItem.RUNNING, item.bytes) }
            refreshDownloads()
            val response = runCatching { GeckoWebExecutor(runtime).fetch(request).awaitResult() }.getOrNull()
            val body = response?.body
            if (response == null || body == null || response.statusCode !in 200..299) {
                withContext(Dispatchers.IO) { library.updateDownload(item.id, DownloadItem.FAILED, item.bytes) }
                refreshDownloads()
                toast("Não foi possível retomar ${item.name}")
                return@launch
            }
            val partial = response.statusCode == 206
            val start = if (partial) item.bytes else 0L
            val total = if (partial) item.total else response.header("Content-Length")?.toLongOrNull() ?: item.total
            runDownload(item.id, item.name, item.mime, uri, body, start, total)
        }
    }

    fun openDownload(item: DownloadItem) {
        val uri = item.uri ?: return
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(uri), item.mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            getApplication<Application>().startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("Nenhum app abre esse tipo de arquivo")
        }
    }

    private fun startDownload(response: WebResponse) {
        val mime = response.header("Content-Type")?.substringBefore(';')?.trim()?.ifEmpty { null }
        val name = URLUtil.guessFileName(response.uri, response.header("Content-Disposition"), mime)
        val total = response.header("Content-Length")?.toLongOrNull() ?: -1L
        val body = response.body
        if (body == null) {
            toast("Não foi possível baixar $name")
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestAndroidPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) {}
        }
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = DownloadWriter.create(getApplication(), name, mime)
                    uri to library.insertDownload(name, mime, response.uri, total, uri.toString())
                }
            }
            val (uri, id) = created.getOrElse {
                runCatching { body.close() }
                toast("Não foi possível baixar $name")
                return@launch
            }
            refreshDownloads()
            toast("Baixando $name")
            runDownload(id, name, mime, uri, body, 0L, total)
        }
    }

    private fun runDownload(id: Long, name: String, mime: String?, uri: Uri, body: InputStream, start: Long, total: Long) {
        val job = viewModelScope.launch {
            downloadProgress[id] = start
            var written = start
            var lastUiUpdate = 0L
            try {
                val size = withContext(Dispatchers.IO) {
                    val context = coroutineContext
                    DownloadWriter.write(getApplication(), uri, body, start) { bytes ->
                        context.ensureActive()
                        written = bytes
                        downloadNotifier.progress(id, name, bytes, total)
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdate > 300) {
                            lastUiUpdate = now
                            downloadProgress[id] = bytes
                        }
                    }
                }
                withContext(Dispatchers.IO) {
                    DownloadWriter.finish(getApplication(), uri)
                    library.finishDownload(id, DownloadItem.DONE, size, null)
                }
                downloadNotifier.done(id, name, uri, mime)
                toast("Download concluído: $name")
            } catch (e: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { body.close() }
                    if (id !in removingDownloads) library.updateDownload(id, DownloadItem.PAUSED, written)
                }
                if (id !in removingDownloads) downloadNotifier.paused(id, name, written, total)
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.IO) { library.updateDownload(id, DownloadItem.FAILED, written) }
                downloadNotifier.failed(id, name)
                toast("O download de $name falhou")
            } finally {
                downloadJobs.remove(id)
                downloadProgress.remove(id)
                removingDownloads.remove(id)
                refreshDownloads()
            }
        }
        downloadJobs[id] = job
    }

    // ---- Senhas salvas ----

    fun refreshLogins() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { logins.all() }
            savedLogins.clear()
            savedLogins.addAll(list)
        }
    }

    fun deleteLogin(entry: LoginEntry) {
        savedLogins.remove(entry)
        viewModelScope.launch(Dispatchers.IO) { logins.delete(entry.guid) }
    }

    // ---- Conta Kobbo ----

    /** Abre o login da Conta Kobbo numa aba do Gara. */
    fun signIn() {
        viewModelScope.launch {
            val url = runCatching { account.beginLogin() }.getOrElse {
                toast("Não foi possível falar com a Conta Kobbo. Confira a internet.")
                return@launch
            }
            panel = null
            showMenu = false
            loginTabId = newTab(url = url).id
        }
    }

    /**
     * Desconecta o Gara da Conta Kobbo. Com [everywhere], também encerra a sessão da conta
     * no navegador, saindo dos sites Kobbo abertos no Gara.
     */
    fun signOut(everywhere: Boolean) {
        viewModelScope.launch {
            val logoutUrl = account.signOut()
            if (everywhere && logoutUrl != null) {
                panel = null
                newTab(url = logoutUrl)
            } else {
                toast("Você saiu da Conta Kobbo no Gara")
            }
        }
    }

    // O retorno do login (ou da saída) chega como navegação para o esquema do Gara.
    private fun handleAccountRedirect(tab: Tab, uri: String) {
        if (account.isLogoutRedirect(uri)) {
            close(tab)
            toast("Você saiu da Conta Kobbo")
            return
        }
        viewModelScope.launch {
            val result = account.completeLogin(uri)
            if (loginTabId == tab.id || tab.isHome || tab.url?.startsWith(BuildConfig.KOBBO_ISSUER) == true) close(tab)
            loginTabId = null
            result.fold(
                onSuccess = { toast("Olá, ${it.displayName.substringBefore(' ')}! Você entrou com a Conta Kobbo.") },
                onFailure = { toast(it.message ?: "Não foi possível entrar com a Conta Kobbo") },
            )
        }
    }

    // ---- Configurações ----

    val settings = garaApp.settings

    fun setTracking(level: TrackingLevel) {
        settings.updateTracking(level)
        garaApp.applyTracking(level)
    }

    val readAloud = ReadAloud(app).also { it.onMessage = { message -> toast(message) } }

    /** Lê a página da aba em voz alta. */
    fun listen(tab: Tab) {
        val port = tab.readerPort
        if (port == null) {
            toast("Não dá para ouvir esta página")
            return
        }
        readAloud.prepare()
        port.postMessage(JSONObject().put("action", "paragraphs"))
        showMenu = false
    }

    fun setAdBlock(enabled: Boolean) {
        settings.updateAdBlock(enabled)
        extension.setAdBlock(enabled, settings.adBlockAllowed)
    }

    /** Liga ou desliga o bloqueador só para o site da aba. */
    fun setAdBlockForSite(host: String, blockAds: Boolean) {
        settings.setAdBlockAllowed(host, allowed = !blockAds)
        extension.setAdBlock(settings.adBlock, settings.adBlockAllowed)
        current?.session?.reload()
    }

    fun setDataSaver(mode: DataSaverMode) {
        settings.updateDataSaver(mode)
        extension.setDataSaverMode(mode)
    }

    /** Liga ou desliga o leitor de página na aba. */
    fun toggleReader(tab: Tab) {
        val port = tab.readerPort
        if (port == null) {
            toast("O leitor não está disponível nesta página")
            return
        }
        port.postMessage(JSONObject().put("action", "toggle"))
    }

    fun setTheme(mode: ThemeMode) {
        settings.updateTheme(mode)
        garaApp.applyTheme(mode)
    }

    /** Permissões que a pessoa já deu ou negou a cada site. */
    val savedSitePermissions = mutableStateListOf<ContentPermission>()

    fun refreshSitePermissions() {
        runtime.storageController.allPermissions.accept({ list ->
            savedSitePermissions.clear()
            savedSitePermissions.addAll(
                list.orEmpty().filter {
                    !it.privateMode && it.permission in MANAGED_PERMISSIONS &&
                        (it.value == ContentPermission.VALUE_ALLOW || it.value == ContentPermission.VALUE_DENY)
                }
            )
        }, { })
    }

    /** VALUE_ALLOW, VALUE_DENY, ou VALUE_PROMPT para esquecer a decisão. */
    fun setSitePermission(permission: ContentPermission, value: Int) {
        runtime.storageController.setPermission(permission, value)
        refreshSitePermissions()
    }

    fun clearBrowsingData(
        history: Boolean,
        siteData: Boolean,
        cache: Boolean,
        permissions: Boolean,
        downloadList: Boolean,
        openTabs: Boolean,
    ) {
        var flags = 0L
        if (siteData) {
            flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES or
                StorageController.ClearFlags.SITE_DATA or StorageController.ClearFlags.AUTH_SESSIONS
        }
        if (cache) flags = flags or StorageController.ClearFlags.ALL_CACHES
        if (permissions) flags = flags or StorageController.ClearFlags.PERMISSIONS or StorageController.ClearFlags.SITE_SETTINGS
        if (flags != 0L) runtime.storageController.clearData(flags)
        if (openTabs) {
            closeAll(isPrivate = true)
            closeAll(isPrivate = false)
            lastClosed = null
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (history) library.clearHistory()
                if (downloadList) library.clearFinishedDownloads()
            }
            if (history) this@BrowserViewModel.history.clear()
            if (downloadList) refreshDownloads()
            if (permissions) refreshSitePermissions()
            toast("Dados apagados")
        }
    }

    // ---- Permissões ----

    fun requestAndroidPermissions(permissions: Array<String>, onResult: (Boolean) -> Unit) {
        val app = getApplication<Application>()
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(app, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) onResult(true) else androidPermissions.add(AndroidPermissionRequest(missing.toTypedArray(), onResult))
    }

    fun finishAndroidPermissions(request: AndroidPermissionRequest, granted: Boolean) {
        if (androidPermissions.remove(request)) request.onResult(granted)
    }

    fun answerContentPermission(request: SitePermissionRequest.Content, allow: Boolean) {
        if (!sitePermissions.remove(request)) return
        val isNotification =
            request.permission.permission == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION
        if (allow && isNotification && Build.VERSION.SDK_INT >= 33) {
            // O site só consegue avisar se o Android também deixar o Gara notificar.
            requestAndroidPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) { granted ->
                request.result.complete(
                    if (granted) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY
                )
            }
            return
        }
        request.result.complete(if (allow) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
    }

    fun answerMediaPermission(request: SitePermissionRequest.Media, allow: Boolean) {
        if (!sitePermissions.remove(request)) return
        if (!allow) {
            request.callback.reject()
            return
        }
        val video = request.video?.let { sources ->
            sources.firstOrNull { it.source == MediaSource.SOURCE_CAMERA && it.name?.contains("front", true) == true }
                ?: sources.firstOrNull()
        }
        val audio = request.audio?.firstOrNull()
        request.callback.grant(video, audio)
    }

    fun exitFullScreen() {
        current?.session?.exitFullScreen()
    }

    // ---- Pedidos da página ----

    fun answer(pending: PendingPrompt, response: PromptResponse) {
        if (!prompts.remove(pending)) return
        pending.result.complete(response)
    }

    private fun enqueue(prompt: BasePrompt, make: (GeckoResult<PromptResponse>) -> PendingPrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val pending = make(result)
        // Se a página fechar o pedido sozinha (navegou, fechou a aba), o diálogo some.
        prompt.setDelegate(object : PromptInstanceDelegate {
            override fun onPromptDismiss(prompt: BasePrompt) {
                prompts.remove(pending)
            }
        })
        prompts.add(pending)
        return result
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

        // Leitor de página: cada página carregada abre uma porta com o app.
        extension.whenReady { ext ->
            session.webExtensionController.setMessageDelegate(ext, object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    tab.readerPort = port
                    tab.readerable = false
                    tab.readerActive = false
                    port.setDelegate(object : WebExtension.PortDelegate {
                        override fun onPortMessage(message: Any, port: WebExtension.Port) {
                            val json = message as? JSONObject ?: return
                            if (BuildConfig.DEBUG) Log.d("Gara", "Leitor: $json")
                            when (json.optString("type")) {
                                "readerable" -> tab.readerable = json.optBoolean("value")
                                "paragraphs" -> {
                                    val items = json.optJSONArray("items")
                                    val blocks = List(items?.length() ?: 0) { items!!.optString(it) }
                                    readAloud.start(json.optString("title"), json.optString("lang"), blocks)
                                }
                                "reader" -> {
                                    tab.readerActive = json.optBoolean("active")
                                    if (json.optBoolean("failed")) toast("Não achei um texto para o leitor nesta página")
                                }
                            }
                        }

                        override fun onDisconnect(port: WebExtension.Port) {
                            if (tab.readerPort === port) {
                                tab.readerPort = null
                                tab.readerable = false
                                tab.readerActive = false
                            }
                        }
                    })
                }
            }, GaraExtension.NATIVE_APP)
        }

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

            // Links para apps (mailto:, tel:, intent:, whatsapp:…) abrem o app certo.
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny>? {
                if (account.isRedirect(request.uri)) {
                    handleAccountRedirect(tab, request.uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val scheme = request.uri.substringBefore(':').lowercase()
                if (scheme in WEB_SCHEMES) return null
                openExternal(tab, request.uri)
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }

            // Links com target="_blank" e window.open: abrem numa aba nova, do mesmo tipo.
            // O Gecko pede uma sessão ainda fechada e a abre ele mesmo.
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val child = createTab(tab.isPrivate, open = false)
                val index = tabs.indexOf(tab)
                tabs.add(if (index >= 0) index + 1 else tabs.size, child)
                currentId = child.id
                scheduleSave()
                return GeckoResult.fromValue(child.session)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.loading = true
                tab.progress = 5
                tab.scrollY = 0
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.loading = false
                tab.refreshing = false
                tab.progress = 100
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
            }

            override fun onSecurityChange(session: GeckoSession, securityInfo: SecurityInformation) {
                tab.isSecure = securityInfo.isSecure
            }

            override fun onSessionStateChange(session: GeckoSession, sessionState: GeckoSession.SessionState) {
                tab.sessionState = sessionState.toString()
                if (!tab.isPrivate) scheduleSave()
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                tab.title = title.orEmpty()
                val url = tab.url
                if (!tab.isPrivate && !tab.isHome && url != null && !title.isNullOrBlank()) {
                    viewModelScope.launch(Dispatchers.IO) { library.setTitle(url, title) }
                }
            }

            override fun onCloseRequest(session: GeckoSession) {
                close(tab)
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                tab.fullscreen = fullScreen
                if (!fullScreen) tab.videoLandscape = false
            }

            // Respostas que a página não mostra (arquivos para baixar).
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                startDownload(response)
            }
        }

        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                tab.scrollY = scrollY
            }
        }

        session.historyDelegate = object : GeckoSession.HistoryDelegate {
            override fun onVisited(
                session: GeckoSession,
                url: String,
                lastVisitedURL: String?,
                flags: Int,
            ): GeckoResult<Boolean>? {
                val skip = GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE or
                    GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE_PERMANENT or
                    GeckoSession.HistoryDelegate.VISIT_UNRECOVERABLE_ERROR
                val topLevel = flags and GeckoSession.HistoryDelegate.VISIT_TOP_LEVEL != 0
                val isWeb = url.startsWith("http://") || url.startsWith("https://")
                if (tab.isPrivate || !topLevel || flags and skip != 0 || !isWeb) {
                    return GeckoResult.fromValue(false)
                }
                viewModelScope.launch(Dispatchers.IO) { library.recordVisit(url) }
                return GeckoResult.fromValue(true)
            }

            override fun getVisited(session: GeckoSession, urls: Array<String>): GeckoResult<BooleanArray>? {
                if (tab.isPrivate) return null
                val result = GeckoResult<BooleanArray>()
                viewModelScope.launch {
                    result.complete(withContext(Dispatchers.IO) { library.visited(urls) })
                }
                return result
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<String>?,
                callback: GeckoSession.PermissionDelegate.Callback,
            ) {
                requestAndroidPermissions(permissions ?: emptyArray()) { granted ->
                    if (granted) callback.grant() else callback.reject()
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: ContentPermission,
            ): GeckoResult<Int>? {
                val allow = GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
                val deny = GeckoResult.fromValue(ContentPermission.VALUE_DENY)
                return when (perm.permission) {
                    // Decididos sem perguntar, como no Firefox.
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> allow
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> deny
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION,
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION,
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> {
                        val result = GeckoResult<Int>()
                        sitePermissions.add(SitePermissionRequest.Content(perm, result))
                        result
                    }
                    else -> deny
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<MediaSource>?,
                audio: Array<MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback,
            ) {
                sitePermissions.add(SitePermissionRequest.Media(uri, video, audio, callback))
            }
        }

        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onFullscreen(
                session: GeckoSession,
                mediaSession: MediaSession,
                enabled: Boolean,
                meta: MediaSession.ElementMetadata?,
            ) {
                tab.videoLandscape = enabled && meta != null && meta.width > meta.height
            }
        }

        session.promptDelegate = object : PromptDelegate {
            override fun onAlertPrompt(session: GeckoSession, prompt: AlertPrompt) =
                enqueue(prompt) { PendingPrompt.Alert(prompt, it) }

            override fun onButtonPrompt(session: GeckoSession, prompt: ButtonPrompt) =
                enqueue(prompt) { PendingPrompt.Button(prompt, it) }

            override fun onTextPrompt(session: GeckoSession, prompt: TextPrompt) =
                enqueue(prompt) { PendingPrompt.Text(prompt, it) }

            override fun onAuthPrompt(session: GeckoSession, prompt: AuthPrompt) =
                enqueue(prompt) { PendingPrompt.Auth(prompt, it) }

            override fun onChoicePrompt(session: GeckoSession, prompt: ChoicePrompt) =
                enqueue(prompt) { PendingPrompt.Choice(prompt, it) }

            override fun onColorPrompt(session: GeckoSession, prompt: ColorPrompt) =
                enqueue(prompt) { PendingPrompt.Color(prompt, it) }

            override fun onDateTimePrompt(session: GeckoSession, prompt: DateTimePrompt) =
                enqueue(prompt) { PendingPrompt.DateTime(prompt, it) }

            override fun onFilePrompt(session: GeckoSession, prompt: FilePrompt) =
                enqueue(prompt) { PendingPrompt.File(prompt, it) }

            override fun onRepostConfirmPrompt(session: GeckoSession, prompt: RepostConfirmPrompt) =
                enqueue(prompt) { PendingPrompt.Repost(prompt, it) }

            override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: BeforeUnloadPrompt) =
                enqueue(prompt) { PendingPrompt.BeforeUnload(prompt, it) }

            // Janelas abertas sem toque da pessoa: bloqueadas, como no Firefox.
            override fun onPopupPrompt(session: GeckoSession, prompt: PopupPrompt): GeckoResult<PromptResponse> =
                GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))

            override fun onLoginSave(
                session: GeckoSession,
                request: AutocompleteRequest<Autocomplete.LoginSaveOption>,
            ) = enqueue(request) { PendingPrompt.LoginSave(request, it) }

            override fun onLoginSelect(
                session: GeckoSession,
                request: AutocompleteRequest<Autocomplete.LoginSelectOption>,
            ) = enqueue(request) { PendingPrompt.LoginSelect(request, it) }
        }
    }

    private fun openExternal(tab: Tab, uri: String) {
        val context = getApplication<Application>()
        try {
            val intent = if (uri.startsWith("intent:", ignoreCase = true)) {
                Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            }
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                val fallback = intent.getStringExtra("browser_fallback_url")
                if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                    tab.session.loadUri(fallback)
                } else {
                    toast("Nenhum app abre este link")
                }
            }
        } catch (e: Exception) {
            toast("Não foi possível abrir este link")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onCleared() {
        readAloud.release()
        prompts.toList().forEach { it.result.complete(null) }
        tabs.forEach { if (it.session.isOpen) it.session.close() }
        tabs.clear()
    }

    private companion object {
        val MANAGED_PERMISSIONS = setOf(
            GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION,
            GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION,
            GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
        )

        val WEB_SCHEMES = setOf(
            "http", "https", "about", "data", "blob", "file", "resource", "javascript",
            "moz-extension", "view-source", "chrome",
        )
    }
}

private fun WebResponse.header(name: String): String? =
    headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

private suspend fun <T> GeckoResult<T>.awaitResult(): T? = suspendCancellableCoroutine { continuation ->
    accept(
        { value -> if (continuation.isActive) continuation.resume(value) },
        { error -> if (continuation.isActive) continuation.resumeWithException(error ?: IllegalStateException()) },
    )
}
